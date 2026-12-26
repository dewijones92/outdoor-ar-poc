import { WebPose, type WebRealThings, type WebSceneLight, type WebWalk } from '../brain';
import type { RealDepth } from '../render/realDepthTexture';
import { errorName } from '../errorName';
import { DepthReader } from './depthReader';
import { LightReader } from './lightReader';
import type { PlayingWalk, WalkPicture } from './walkFrames';
import type {
  XrFrame,
  XrHitTestSource,
  XrReferenceSpace,
  XrRigidTransform,
  XrSession,
  XrSystem,
  XrViewport,
  XrWebGlLayer,
  XrWebGlLayerConstructor,
} from './xrTypes';

const REQUIRED_FEATURES = ['local', 'hit-test', 'dom-overlay'];
const OPTIONAL_FEATURES = ['depth-sensing', 'light-estimation'];

// The two formats are the same 16-bit numbers under two names, and phones with ARCore only hand them to the processor.
const DEPTH_SENSING = {
  usagePreference: ['cpu-optimized'],
  dataFormatPreference: ['unsigned-short', 'luminance-alpha'],
};

// The browser only grants a session while it handles the tap, so nothing may be awaited before this asks for it.
export async function askForSession(xr: XrSystem, root: Element): Promise<XrSession> {
  return xr.requestSession('immersive-ar', {
    requiredFeatures: REQUIRED_FEATURES,
    optionalFeatures: OPTIONAL_FEATURES,
    depthSensing: DEPTH_SENSING,
    domOverlay: { root },
  });
}

export function endSession(session: XrSession): void {
  session.end().catch((error: unknown) => {
    console.info(`dewidebug [walk] the session was already over reason=${errorName(error)}`);
  });
}

function toPose({ position, orientation }: XrRigidTransform): WebPose {
  return new WebPose(position.x, position.y, position.z, orientation.x, orientation.y, orientation.z, orientation.w);
}

async function layerFor(session: XrSession, gl: WebGL2RenderingContext): Promise<XrWebGlLayer> {
  // This may move the context to another graphics chip, which loses it first. The promise then waits until it is back.
  await (gl as WebGL2RenderingContext & { makeXRCompatible(): Promise<void> }).makeXRCompatible();
  const layerType = (window as Window & { XRWebGLLayer?: XrWebGlLayerConstructor }).XRWebGLLayer;
  if (!layerType) throw new Error('This browser has no XRWebGLLayer');
  return new layerType(session, gl);
}

export interface WalkSenses {
  readonly realThings: WebRealThings;
  readonly light: WebSceneLight;
}

export class WalkSession implements PlayingWalk {
  private viewport: XrViewport;
  private over = false;

  static async prepare(
    session: XrSession,
    walk: WebWalk,
    { realThings, light }: WalkSenses,
    picture: WalkPicture,
  ): Promise<WalkSession> {
    const layer = await layerFor(session, picture.gl);
    session.updateRenderState({ baseLayer: layer });
    const [space, viewer] = await Promise.all([
      session.requestReferenceSpace('local'),
      session.requestReferenceSpace('viewer'),
    ]);
    const hits = await session.requestHitTestSource({ space: viewer });
    const lightReader = await LightReader.prepare(session, light);
    return new WalkSession(session, walk, new DepthReader(realThings), lightReader, picture, layer, space, hits);
  }

  private constructor(
    private readonly session: XrSession,
    private readonly walk: WebWalk,
    private readonly depth: DepthReader,
    private readonly light: LightReader,
    private readonly picture: WalkPicture,
    private readonly layer: XrWebGlLayer,
    private readonly space: XrReferenceSpace,
    private readonly hits: XrHitTestSource,
  ) {
    this.viewport = { x: 0, y: 0, width: layer.framebufferWidth, height: layer.framebufferHeight };
  }

  run(): void {
    this.space.addEventListener('reset', this.onReset);
    this.session.addEventListener('visibilitychange', this.onVisibility);
    this.graphics.addEventListener('webglcontextlost', this.onGraphicsLost);
    this.session.requestAnimationFrame(this.onFrame);
  }

  stop(): void {
    this.over = true;
    this.light.stop();
    this.space.removeEventListener('reset', this.onReset);
    this.session.removeEventListener('visibilitychange', this.onVisibility);
    this.graphics.removeEventListener('webglcontextlost', this.onGraphicsLost);
    try {
      this.hits.cancel();
    } catch (error) {
      console.info(`dewidebug [walk] the ground search was already over reason=${errorName(error)}`);
    }
  }

  private get graphics(): EventTarget {
    return this.picture.gl.canvas;
  }

  // The session's own framebuffer does not come back with the graphics, so there is nothing left to draw on.
  private readonly onGraphicsLost = (): void => endSession(this.session);

  private readonly onFrame = (_timeMs: number, frame: XrFrame): void => {
    if (this.over) return;
    this.session.requestAnimationFrame(this.onFrame);
    const nowMs = performance.now();
    const realDepth = this.follow(frame, nowMs);
    this.light.read(frame, nowMs);
    this.picture.draw({ framebuffer: this.layer.framebuffer, viewport: this.viewport, realDepth }, nowMs);
  };

  private follow(frame: XrFrame, nowMs: number): RealDepth | null {
    const viewer = frame.getViewerPose(this.space);
    const view = viewer?.views[0];
    if (!viewer || !view) {
      this.walk.frameWithoutPose(nowMs);
      return null;
    }
    this.viewport = this.layer.getViewport(view) ?? this.viewport;
    this.walk.frame(toPose(view.transform), view.projectionMatrix, !viewer.emulatedPosition, nowMs);
    if (this.walk.wantsGround()) {
      const hit = frame.getHitTestResults(this.hits)[0]?.getPose(this.space);
      if (hit) this.walk.groundHit(toPose(hit.transform), nowMs);
    }
    return viewer.emulatedPosition ? null : this.depth.read(frame, view);
  }

  private readonly onReset = (): void => {
    console.info('dewidebug [walk] the phone started its own space again');
    this.walk.spaceMoved();
  };

  // While the session is hidden the browser gives no frames, so the place has to be given up from here.
  private readonly onVisibility = (): void => {
    console.info(`dewidebug [walk] session visibility=${this.session.visibilityState}`);
    if (this.session.visibilityState === 'hidden') this.walk.frameWithoutPose(performance.now());
  };
}
