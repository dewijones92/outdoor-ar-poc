import { expect, type Page } from '@playwright/test';

export interface FakeWorld {
  x: number;
  y: number;
  z: number;
  yaw: number;
  pitch: number;
  groundHeight: number;
  isTracked: boolean;
  isPlaceGuessed: boolean;
  refusal: string | null;
  answerAfterMs: number;
  restartsGraphics: boolean;
  pausesPage: boolean;
  realThings: { left: number; right: number } | null;
}

interface FakeXrState {
  readonly world: FakeWorld;
  readonly requests: string[][];
  readonly wishes: string[][];
  readonly cameraOnWhenGranted: boolean[];
  selects: number;
  sessionsOpen: number;
  startSpaceAgain: () => void;
  endSession: () => void;
}

type FakeWindow = Window & { fakeXr: FakeXrState; XRWebGLLayer: unknown };

const START: FakeWorld = {
  x: 0,
  y: 0,
  z: 0,
  yaw: 0,
  pitch: 0,
  groundHeight: -1.4,
  isTracked: true,
  isPlaceGuessed: false,
  refusal: null,
  answerAfterMs: 0,
  restartsGraphics: false,
  pausesPage: false,
  realThings: null,
};

// A stand-in for the browser's WebXR, which has no device on a computer. It keeps to the parts of the standard that
// the app relies on: a tap is needed, one session at a time, only features that were asked for, no pictures before
// there is a layer or while hidden, no pose at first, and an overlay in the top layer. A browser may also stop the
// page's own pictures during a session, which `pausesPage` does. It draws on the page's canvas. `realThings` says how
// many metres away the real things on the left and the right half of the picture are, with 0 for not measured. Like a
// phone held upright, it hands them out in a buffer that lies on its side.
export async function installFakeXr(page: Page, changes: Partial<FakeWorld> = {}): Promise<void> {
  await page.addInitScript((world: FakeWorld) => {
    const win = window as unknown as FakeWindow;
    const radians = Math.PI / 180;
    const state: FakeXrState = {
      world,
      requests: [],
      wishes: [],
      cameraOnWhenGranted: [],
      selects: 0,
      sessionsOpen: 0,
      startSpaceAgain: () => {},
      endSession: () => {},
    };
    win.fakeXr = state;
    let isBusy = false;

    const nextPicture = window.requestAnimationFrame.bind(window);
    let heldBack: FrameRequestCallback[] = [];
    window.requestAnimationFrame = (callback) =>
      world.pausesPage && state.sessionsOpen > 0 ? -heldBack.push(callback) : nextPicture(callback);
    const letThePageGoOn = () => {
      const callbacks = heldBack;
      heldBack = [];
      callbacks.forEach((callback) => nextPicture(callback));
    };

    const refuse = (name: string) => new DOMException('The fake said no', name);

    const orientation = () => {
      const turn = (-world.yaw * radians) / 2;
      const tilt = (world.pitch * radians) / 2;
      return {
        x: Math.cos(turn) * Math.sin(tilt),
        y: Math.sin(turn) * Math.cos(tilt),
        z: -Math.sin(turn) * Math.sin(tilt),
        w: Math.cos(turn) * Math.cos(tilt),
      };
    };

    const projection = (width: number, height: number) => {
      const near = 0.1;
      const far = 1_000;
      const focal = 1 / Math.tan(33 * radians);
      const matrix = new Float32Array(16);
      matrix[0] = (focal * height) / width;
      matrix[5] = focal;
      matrix[10] = (far + near) / (near - far);
      matrix[11] = -1;
      matrix[14] = (2 * far * near) / (near - far);
      return matrix;
    };

    const groundAhead = () => {
      const down = Math.sin(world.pitch * radians);
      if (!world.isTracked || down >= 0) return [];
      const along = (world.groundHeight - world.y) / down;
      const ahead = along * Math.cos(world.pitch * radians);
      const position = {
        x: world.x + Math.sin(world.yaw * radians) * ahead,
        y: world.groundHeight,
        z: world.z - Math.cos(world.yaw * radians) * ahead,
      };
      const transform = { position, orientation: { x: 0, y: 0, z: 0, w: 1 } };
      return [{ getPose: () => ({ transform, emulatedPosition: false }) }];
    };

    const depthInformation = () => {
      const { realThings } = world;
      if (!realThings) return null;
      const width = 80;
      const height = 60;
      const units = new Uint16Array(width * height);
      for (let index = 0; index < units.length; index++) {
        const fromTheLeft = 1 - (Math.floor(index / width) + 0.5) / height;
        units[index] = Math.round((fromTheLeft < 0.5 ? realThings.left : realThings.right) * 1_000);
      }
      const matrix = new Float32Array([0, -1, 0, 0, 1, 0, 0, 0, 0, 0, 1, 0, 0, 1, 0, 1]);
      const normDepthBufferFromNormView = { matrix };
      return { width, height, data: units.buffer, rawValueToMeters: 0.001, normDepthBufferFromNormView };
    };

    const showOverlay = (root: HTMLElement) => {
      root.setAttribute('popover', 'manual');
      root.style.cssText =
        'position: fixed; inset: 0; width: 100%; height: 100%; max-width: none; max-height: none; margin: 0; ' +
        'padding: 0; border: 0; overflow: visible; background: transparent; contain: paint';
      root.showPopover();
      const offerSelect = (event: Event) => {
        const offer = new Event('beforexrselect', { bubbles: true, cancelable: true });
        if (event.target?.dispatchEvent(offer)) state.selects++;
      };
      root.addEventListener('pointerdown', offerSelect);
      return () => {
        root.removeEventListener('pointerdown', offerSelect);
        root.removeAttribute('popover');
        root.removeAttribute('style');
      };
    };

    const openSession = (features: readonly string[], root: HTMLElement, measuresDepth: boolean) => {
      let layer: { framebufferWidth: number; framebufferHeight: number } | null = null;
      let waiting: Array<(timeMs: number, frame: unknown) => void> = [];
      let picturesWithoutPose = 2;
      let isOver = false;
      const space = new EventTarget();
      const hideOverlay = showOverlay(root);
      const happenings = new EventTarget();
      const session = Object.assign(happenings, {
        visibilityState: 'visible',
        requestReferenceSpace: async (type: string) => (type === 'local' ? space : new EventTarget()),
        requestHitTestSource: async () => {
          if (!features.includes('hit-test')) throw refuse('NotSupportedError');
          return { cancel: () => {} };
        },
        requestAnimationFrame: (callback: (timeMs: number, frame: unknown) => void) => waiting.push(callback),
        updateRenderState: (next: { baseLayer: { framebufferWidth: number; framebufferHeight: number } }) => {
          if (isOver) throw refuse('InvalidStateError');
          layer = next.baseLayer;
        },
        end: async (): Promise<void> => {
          if (isOver) throw refuse('InvalidStateError');
          isOver = true;
          await new Promise((resolve) => setTimeout(resolve, 0));
          hideOverlay();
          state.sessionsOpen--;
          isBusy = false;
          letThePageGoOn();
          happenings.dispatchEvent(new Event('end'));
        },
      });
      const viewerPose = () => {
        if (picturesWithoutPose > 0) {
          picturesWithoutPose--;
          return null;
        }
        if (!world.isTracked) return null;
        const position = { x: world.x, y: world.y, z: world.z };
        const transform = { position, orientation: orientation() };
        const width = layer?.framebufferWidth ?? 1;
        const height = layer?.framebufferHeight ?? 1;
        return {
          transform,
          emulatedPosition: world.isPlaceGuessed,
          views: [{ transform, projectionMatrix: projection(width, height) }],
        };
      };
      const showPictures = (timeMs: number) => {
        if (isOver) return;
        nextPicture(showPictures);
        if (!layer || session.visibilityState === 'hidden') return;
        const callbacks = waiting;
        waiting = [];
        let isOnTime = true;
        const getDepthInformation = () => {
          if (!measuresDepth) throw refuse('NotSupportedError');
          if (!isOnTime) throw refuse('InvalidStateError');
          return depthInformation();
        };
        const frame = { getViewerPose: viewerPose, getHitTestResults: groundAhead, getDepthInformation };
        callbacks.forEach((callback) => callback(timeMs, frame));
        isOnTime = false;
      };
      nextPicture(showPictures);
      state.sessionsOpen++;
      state.startSpaceAgain = () => space.dispatchEvent(new Event('reset'));
      state.endSession = () => void session.end();
      return Object.assign(session, { isOver: () => isOver });
    };

    const requestSession = async (
      mode: string,
      options: {
        requiredFeatures: string[];
        optionalFeatures?: string[];
        depthSensing?: { usagePreference: string[] };
        domOverlay?: { root: HTMLElement };
      },
    ) => {
      if (mode !== 'immersive-ar') throw refuse('NotSupportedError');
      if (!navigator.userActivation.isActive) throw refuse('SecurityError');
      if (isBusy) throw refuse('InvalidStateError');
      isBusy = true;
      state.requests.push([...options.requiredFeatures]);
      state.wishes.push([...(options.optionalFeatures ?? [])]);
      await new Promise((resolve) => setTimeout(resolve, world.answerAfterMs));
      const root = options.domOverlay?.root;
      if (world.refusal || !root) {
        isBusy = false;
        throw refuse(world.refusal ?? 'NotSupportedError');
      }
      state.cameraOnWhenGranted.push(document.querySelector<HTMLVideoElement>('#camera')?.srcObject != null);
      const asksForDepth =
        options.optionalFeatures?.includes('depth-sensing') === true &&
        options.depthSensing?.usagePreference.includes('cpu-optimized') === true;
      return openSession(options.requiredFeatures, root, asksForDepth && world.realThings !== null);
    };

    Object.defineProperty(navigator, 'xr', {
      configurable: true,
      value: { isSessionSupported: async (mode: string) => mode === 'immersive-ar', requestSession },
    });

    win.XRWebGLLayer = function fakeLayer(session: { isOver: () => boolean }, gl: WebGL2RenderingContext) {
      if (session.isOver() || gl.isContextLost()) throw refuse('InvalidStateError');
      return {
        framebuffer: null,
        get framebufferWidth() {
          return gl.canvas.width;
        },
        get framebufferHeight() {
          return gl.canvas.height;
        },
        getViewport: () => ({ x: 0, y: 0, width: gl.canvas.width, height: gl.canvas.height }),
      };
    };

    Object.defineProperty(WebGL2RenderingContext.prototype, 'makeXRCompatible', {
      configurable: true,
      value: async function makeXRCompatible(this: WebGL2RenderingContext) {
        if (this.isContextLost()) throw refuse('InvalidStateError');
        const extension = world.restartsGraphics ? this.getExtension('WEBGL_lose_context') : null;
        if (!extension) return;
        const canvas: EventTarget = this.canvas;
        const happened = (type: string) =>
          new Promise((resolve) => canvas.addEventListener(type, resolve, { once: true }));
        const lost = happened('webglcontextlost');
        extension.loseContext();
        await lost;
        const back = happened('webglcontextrestored');
        setTimeout(() => extension.restoreContext(), 50);
        await back;
      },
    });
  }, { ...START, ...changes });
}

export async function changeWorld(page: Page, changes: Partial<FakeWorld>): Promise<void> {
  await page.evaluate((next) => {
    Object.assign((window as unknown as FakeWindow).fakeXr.world, next);
  }, changes);
}

export async function fakeXrFacts(page: Page) {
  return page.evaluate(() => {
    const { requests, wishes, cameraOnWhenGranted, selects, sessionsOpen } = (window as unknown as FakeWindow).fakeXr;
    return { requests, wishes, cameraOnWhenGranted, selects, sessionsOpen };
  });
}

export async function endSessionFromOutside(page: Page): Promise<void> {
  await page.evaluate(() => (window as unknown as FakeWindow).fakeXr.endSession());
}

export async function startSpaceAgainAt(page: Page, place: Partial<FakeWorld>): Promise<void> {
  await page.evaluate((next) => {
    const { fakeXr } = window as unknown as FakeWindow;
    Object.assign(fakeXr.world, next);
    fakeXr.startSpaceAgain();
  }, place);
}

export async function startWalking(page: Page): Promise<void> {
  await page.locator('#walk-start').click();
  await expect(page.locator('#walk-message')).toHaveText('Move the phone slowly and point it at the ground.');
}

export async function findTheGround(page: Page): Promise<void> {
  await changeWorld(page, { pitch: -45 });
  await expect(page.locator('#walk-message')).toContainText('The ground is found');
  await changeWorld(page, { pitch: 0 });
}
