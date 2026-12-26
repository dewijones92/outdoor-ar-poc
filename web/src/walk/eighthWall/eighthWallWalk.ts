import { WebPose, type WebEighthWall, type WebWalk } from '../../brain';
import type { OpenedWalk, PlayingWalk, WalkPicture } from '../walkFrames';
import type { CameraCanvas } from './cameraCanvas';
import type { Xr8, Xr8CameraStatus, Xr8CanvasSize, Xr8PipelineModule, Xr8Update } from './xr8Types';

const NOT_TURNED = { w: 1, x: 0, y: 0, z: 0 };

export class EighthWallWalk implements OpenedWalk, PlayingWalk {
  readonly ended: Promise<string | null>;
  private tellEnded: (problem: string | null) => void = () => {};
  private picture: WalkPicture | null = null;
  private stream: MediaStream | null = null;
  private hasRun = false;
  private isOver = false;

  constructor(
    private readonly xr8: Xr8,
    private readonly wall: WebEighthWall,
    private readonly walk: WebWalk,
    private readonly canvas: CameraCanvas,
  ) {
    this.ended = new Promise((resolve) => (this.tellEnded = resolve));
  }

  prepare(picture: WalkPicture): Promise<PlayingWalk> {
    this.picture = picture;
    this.graphics?.addEventListener('webglcontextlost', this.onGraphicsLost);
    return Promise.resolve(this);
  }

  run(): void {
    if (this.isOver) return;
    this.hasRun = true;
    try {
      const canvas = this.canvas.show(this.onGraphicsLost);
      this.xr8.XrController.configure({
        scale: 'absolute',
        leftHandedAxes: false,
        mirroredDisplay: false,
        disableWorldTracking: false,
      });
      this.xr8.clearCameraPipelineModules();
      this.xr8.addCameraPipelineModules([
        this.xr8.GlTextureRenderer.pipelineModule(),
        this.xr8.XrController.pipelineModule(),
        this.module(),
      ]);
      this.xr8.run({ canvas, allowedDevices: this.xr8.XrConfig.device().MOBILE });
    } catch (error) {
      console.error('dewidebug [walk] the engine did not start', error);
      this.finish(this.wall.broken);
    }
  }

  stop(): void {
    this.finish(null);
  }

  end(): void {
    this.finish(null);
  }

  startAgain(): void {
    if (this.isOver) return;
    console.info('dewidebug [walk] the person starts the tracking again');
    this.walk.spaceMoved();
    try {
      this.xr8.XrController.recenter();
    } catch (error) {
      console.error('dewidebug [walk] the engine could not start its tracking again', error);
      this.finish(this.wall.broken);
    }
  }

  private get graphics(): EventTarget | undefined {
    return this.picture?.gl.canvas;
  }

  private module(): Xr8PipelineModule {
    return {
      name: 'outdoor-ar',
      onCameraStatusChange: (change) => this.cameraChanged(change),
      onStart: (size) => this.fitCamera(size),
      onCanvasSizeChange: (size) => this.fitCamera(size),
      onUpdate: (update) => this.follow(update),
      onRender: () => this.draw(),
      onException: (error) => {
        console.error('dewidebug [walk] the engine reported an error', error);
        this.finishSoon(this.wall.broken);
      },
    };
  }

  // Without this the engine puts its camera two metres up and makes a projection for other near and far distances.
  private fitCamera({ canvasWidth, canvasHeight }: Xr8CanvasSize): void {
    if (this.isOver) return;
    this.xr8.XrController.updateCameraProjectionMatrix({
      cam: {
        pixelRectWidth: canvasWidth,
        pixelRectHeight: canvasHeight,
        nearClipPlane: this.wall.nearClip,
        farClipPlane: this.wall.farClip,
      },
      origin: { x: 0, y: this.wall.startHeight, z: 0 },
      facing: NOT_TURNED,
    });
  }

  private cameraChanged({ status, stream }: Xr8CameraStatus): void {
    console.info(`dewidebug [walk] engine camera status=${status} over=${this.isOver}`);
    if (stream && stream !== this.stream) {
      this.stream = stream;
      if (this.isOver) this.letGoOfTheCamera();
      else stream.getVideoTracks()[0]?.addEventListener('ended', () => this.finish(null));
    }
    if (status === 'failed') this.finishSoon(this.wall.cameraRefused);
  }

  private follow({ processCpuResult }: Xr8Update): void {
    if (this.isOver) return;
    const nowMs = performance.now();
    const { rotation, position, intrinsics, trackingStatus, trackingReason } = processCpuResult?.reality ?? {};
    if (!rotation || !position || !intrinsics) {
      this.walk.frameWithoutPose(nowMs);
      return;
    }
    this.wall.frame(
      new WebPose(position.x, position.y, position.z, rotation.x, rotation.y, rotation.z, rotation.w),
      new Float32Array(intrinsics),
      trackingStatus ?? 'UNSPECIFIED',
      trackingReason ?? 'UNSPECIFIED',
      nowMs,
    );
  }

  private draw(): void {
    if (this.isOver || !this.picture) return;
    const { width, height } = this.picture.gl.canvas;
    const viewport = { x: 0, y: 0, width, height };
    this.picture.draw({ framebuffer: null, viewport, realDepth: null }, performance.now());
  }

  private readonly onGraphicsLost = (): void => {
    console.warn('dewidebug [walk] the graphics were lost while walking');
    this.finishSoon(null);
  };

  // The engine calls us from the middle of its own frame, and is only safe to stop once that frame is over.
  private finishSoon(problem: string | null): void {
    window.setTimeout(() => this.finish(problem), 0);
  }

  private finish(problem: string | null): void {
    if (this.isOver) return;
    this.isOver = true;
    this.graphics?.removeEventListener('webglcontextlost', this.onGraphicsLost);
    this.letGoOfTheCamera();
    this.canvas.hide();
    console.info(`dewidebug [walk] engine stopped hadRun=${this.hasRun} problem=${problem ?? 'none'}`);
    this.tellEnded(problem);
  }

  // The camera may only open after the walk is over. The engine still tells us then, and this runs once more.
  private letGoOfTheCamera(): void {
    if (this.hasRun) {
      try {
        this.xr8.stop();
      } catch (error) {
        console.warn('dewidebug [walk] the engine did not stop cleanly', error);
      }
    }
    this.stream?.getTracks().forEach((track) => track.stop());
  }
}
