import { expect, type Page } from '@playwright/test';

export interface EngineWorld {
  x: number;
  y: number;
  z: number;
  yaw: number;
  pitch: number;
  status: 'NORMAL' | 'LIMITED';
  motion: 'granted' | 'denied';
  camera: 'real' | 'none' | 'refused';
  failsInRun: boolean;
}

interface FakeModule {
  readonly name: string;
  onCameraStatusChange?: (change: { status: string; stream?: MediaStream }) => void;
  onStart?: (size: { canvasWidth: number; canvasHeight: number }) => void;
  onCanvasSizeChange?: (size: { canvasWidth: number; canvasHeight: number }) => void;
  onUpdate?: (update: unknown) => void;
  onRender?: () => void;
  onException?: (error: unknown) => void;
}

interface FakeSceneCamera {
  readonly cam: { pixelRectWidth: number; pixelRectHeight: number; nearClipPlane: number; farClipPlane: number };
  readonly origin: { x: number; y: number; z: number };
}

interface FakeEngineState {
  readonly world: EngineWorld;
  readonly appCameraOnAtRun: boolean[];
  readonly configured: unknown[];
  readonly chunks: string[];
  startHeight: number;
  isRunning: boolean;
  timesStopped: number;
  timesRecentred: number;
  stream: MediaStream | null;
  breakDown: () => void;
  loseTheCamera: () => void;
  make: () => unknown;
}

type FakeWindow = Window & { fake8thWall: FakeEngineState };

const START: EngineWorld = {
  x: 0,
  y: 1.4,
  z: 0,
  yaw: 0,
  pitch: 0,
  status: 'NORMAL',
  motion: 'granted',
  camera: 'real',
  failsInRun: false,
};

const FAKE_SCRIPT = `
  window.XR8 = window.fake8thWall.make();
  window.dispatchEvent(new Event('xrloaded'));
`;

// A stand-in for the closed 8th Wall engine, which needs a real camera and real movement to track. It keeps to what the
// public documentation says: a script that sets XR8, a chunk to load, modules that are called in turn, a camera that
// the engine opens itself, and one pose, projection and picture for each frame.
export async function installFake8thWall(page: Page, changes: Partial<EngineWorld> = {}): Promise<void> {
  await page.addInitScript((world: EngineWorld) => {
    const win = window as unknown as FakeWindow;
    const radians = Math.PI / 180;
    let modules: FakeModule[] = [];
    let sceneCamera: FakeSceneCamera | null = null;

    const tellAll = (tell: (module: FakeModule) => void) => modules.forEach(tell);

    const rotation = () => {
      const turn = (-world.yaw * radians) / 2;
      const tilt = (world.pitch * radians) / 2;
      return {
        x: Math.cos(turn) * Math.sin(tilt),
        y: Math.sin(turn) * Math.cos(tilt),
        z: -Math.sin(turn) * Math.sin(tilt),
        w: Math.cos(turn) * Math.cos(tilt),
      };
    };

    const intrinsics = () => {
      const { pixelRectWidth, pixelRectHeight, nearClipPlane: near, farClipPlane: far } = sceneCamera?.cam ?? {
        pixelRectWidth: 1,
        pixelRectHeight: 1,
        nearClipPlane: 0.1,
        farClipPlane: 1_000,
      };
      const focal = 1 / Math.tan(33 * radians);
      const matrix = new Float32Array(16);
      matrix[0] = (focal * pixelRectHeight) / pixelRectWidth;
      matrix[5] = focal;
      matrix[10] = (far + near) / (near - far);
      matrix[11] = -1;
      matrix[14] = (2 * far * near) / (near - far);
      return matrix;
    };

    const paintACameraPicture = (canvas: HTMLCanvasElement) => {
      const gl = canvas.getContext('webgl2');
      if (!gl) throw new Error('No graphics for the camera picture');
      const horizon = Math.min(1, Math.max(0, 0.5 - world.pitch / 66));
      gl.viewport(0, 0, canvas.width, canvas.height);
      gl.disable(gl.SCISSOR_TEST);
      gl.clearColor(0.72, 0.84, 0.95, 1);
      gl.clear(gl.COLOR_BUFFER_BIT);
      gl.enable(gl.SCISSOR_TEST);
      gl.scissor(0, 0, canvas.width, Math.round(canvas.height * horizon));
      gl.clearColor(0.47, 0.62, 0.36, 1);
      gl.clear(gl.COLOR_BUFFER_BIT);
    };

    const openCamera = async (): Promise<MediaStream | undefined> => {
      if (world.camera === 'refused') throw new DOMException('The fake said no', 'NotAllowedError');
      if (world.camera === 'none') return undefined;
      return navigator.mediaDevices.getUserMedia({ audio: false, video: true });
    };

    let runs = 0;
    const run = async ({ canvas }: { canvas: HTMLCanvasElement }) => {
      const thisRun = ++runs;
      const isOver = () => !state.isRunning || thisRun !== runs;
      let width = canvas.width;
      let height = canvas.height;
      tellAll((module) => module.onCameraStatusChange?.({ status: 'requesting' }));
      try {
        const stream = await openCamera();
        if (isOver()) {
          stream?.getTracks().forEach((track) => track.stop());
          return;
        }
        state.stream = stream ?? null;
        tellAll((module) => module.onCameraStatusChange?.({ status: 'hasStream', stream }));
      } catch {
        tellAll((module) => module.onCameraStatusChange?.({ status: 'failed' }));
        return;
      }
      tellAll((module) => module.onStart?.({ canvasWidth: width, canvasHeight: height }));
      const showPicture = () => {
        if (isOver()) return;
        requestAnimationFrame(showPicture);
        if (canvas.width !== width || canvas.height !== height) {
          width = canvas.width;
          height = canvas.height;
          tellAll((module) => module.onCanvasSizeChange?.({ canvasWidth: width, canvasHeight: height }));
        }
        const reality = {
          rotation: rotation(),
          position: { x: world.x, y: world.y, z: world.z },
          intrinsics: intrinsics(),
          trackingStatus: world.status,
          trackingReason: 'UNSPECIFIED',
        };
        tellAll((module) => module.onUpdate?.({ processCpuResult: { reality } }));
        paintACameraPicture(canvas);
        tellAll((module) => module.onRender?.());
      };
      requestAnimationFrame(showPicture);
    };

    const make = () => ({
      GlTextureRenderer: { pipelineModule: () => ({ name: 'gltexturerenderer' }) },
      XrController: {
        pipelineModule: () => ({ name: 'reality' }),
        configure: (options: unknown) => state.configured.push(options),
        updateCameraProjectionMatrix: (camera: FakeSceneCamera) => {
          sceneCamera = camera;
          state.startHeight = camera.origin.y;
        },
        recenter: () => {
          state.timesRecentred++;
          Object.assign(world, { x: 0, z: 0, yaw: 0, status: 'NORMAL' });
        },
      },
      XrConfig: { device: () => ({ MOBILE: 'mobile' }) },
      loadChunk: async (name: string) => state.chunks.push(name),
      initialize: async () => {},
      addCameraPipelineModules: (added: FakeModule[]) => {
        modules = [...modules, ...added];
      },
      clearCameraPipelineModules: () => {
        modules = [];
      },
      run: (options: { canvas: HTMLCanvasElement }) => {
        if (world.failsInRun) throw new Error('The fake engine broke down');
        state.appCameraOnAtRun.push(document.querySelector<HTMLVideoElement>('#camera')?.srcObject != null);
        state.isRunning = true;
        void run(options);
      },
      stop: () => {
        state.isRunning = false;
        state.timesStopped++;
        state.stream?.getTracks().forEach((track) => track.stop());
      },
      version: () => 'stand-in',
    });

    const state: FakeEngineState = {
      world,
      appCameraOnAtRun: [],
      configured: [],
      chunks: [],
      startHeight: 0,
      isRunning: false,
      timesStopped: 0,
      timesRecentred: 0,
      stream: null,
      breakDown: () => tellAll((module) => module.onException?.(new Error('The fake engine broke down'))),
      loseTheCamera: () => state.stream?.getVideoTracks()[0]?.dispatchEvent(new Event('ended')),
      make,
    };
    win.fake8thWall = state;

    const askForMotion = async () => {
      if (navigator.userActivation && !navigator.userActivation.isActive) {
        throw new DOMException('The fake wants a tap', 'NotAllowedError');
      }
      return world.motion;
    };
    for (const sensor of [window.DeviceOrientationEvent, window.DeviceMotionEvent]) {
      Object.defineProperty(sensor, 'requestPermission', { configurable: true, value: askForMotion });
    }
  }, { ...START, ...changes });
  await serveTheFake(page);
}

// Safari's engine on a computer has no camera, and may leave out the names of the motion sensors and the camera.
export async function pretendToBeAWholePhone(page: Page): Promise<void> {
  await page.addInitScript(() => {
    const names = window as unknown as Record<string, unknown>;
    names.DeviceOrientationEvent ??= class extends Event {};
    names.DeviceMotionEvent ??= class extends Event {};
    if (typeof navigator.mediaDevices?.getUserMedia === 'function') return;
    const getUserMedia = () => Promise.reject(new DOMException('No camera here', 'NotFoundError'));
    Object.defineProperty(navigator, 'mediaDevices', { configurable: true, value: { getUserMedia } });
  });
}

export async function serveTheFake(page: Page): Promise<void> {
  await page.unroute('**/engine/8thwall-*/*.js');
  await page.route('**/engine/8thwall-*/*.js', (route) => {
    const body = route.request().url().endsWith('/xr.js') ? FAKE_SCRIPT : '// The stand-in needs no second file.';
    return route.fulfill({ contentType: 'text/javascript', body });
  });
}

export async function changeEngineWorld(page: Page, changes: Partial<EngineWorld>): Promise<void> {
  await page.evaluate((next) => {
    Object.assign((window as unknown as FakeWindow).fake8thWall.world, next);
  }, changes);
}

export async function engineFacts(page: Page) {
  return page.evaluate(() => {
    const { appCameraOnAtRun, configured, chunks, startHeight, isRunning, timesStopped, timesRecentred, stream } = (
      window as unknown as FakeWindow
    ).fake8thWall;
    const cameraIsOn = stream?.getTracks().some((track) => track.readyState === 'live') ?? false;
    return { appCameraOnAtRun, configured, chunks, startHeight, isRunning, timesStopped, timesRecentred, cameraIsOn };
  });
}

export async function breakTheEngine(page: Page, how: 'breakDown' | 'loseTheCamera'): Promise<void> {
  await page.evaluate((what) => (window as unknown as FakeWindow).fake8thWall[what](), how);
}

export function engineRequests(page: Page): string[] {
  const urls: string[] = [];
  page.on('request', (request) => {
    if (new URL(request.url()).pathname.includes('/engine/')) urls.push(request.url());
  });
  return urls;
}

export async function keptEngineCaches(page: Page): Promise<string[]> {
  return page.evaluate(async () => (await caches.keys()).filter((name) => name.includes('walk-engine')));
}

export async function turnExperiment(page: Page, isOn: boolean): Promise<void> {
  await page.locator('[data-walk-experiment]:visible').click();
  await page.locator('#walk-experiment-on').setChecked(isOn);
  await page.locator('#walk-experiment-dialog [data-close]').click();
  await expect(page.locator('#walk-experiment-dialog')).toBeHidden();
}

export async function startWalkingWithTheEngine(page: Page): Promise<void> {
  await page.locator('#walk-start').click();
  await expect(page.locator('#walk-message')).toHaveText('Move the phone slowly and point it at the ground.');
}

export async function findTheEnginesGround(page: Page): Promise<void> {
  await changeEngineWorld(page, { pitch: -45 });
  await expect(page.locator('#walk-message')).toContainText('The ground is found');
  await changeEngineWorld(page, { pitch: 0 });
}
