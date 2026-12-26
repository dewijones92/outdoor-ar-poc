import { WebRealThings, WebWalk, WebWalkTexts, type WebEngine } from '../brain';
import { browserEnvironment } from '../capabilities/detect';
import type { Diagnostics } from '../diagnostics/diagnostics';
import { element } from '../dom';
import { errorName } from '../errorName';
import type { DrawTarget, SceneRenderer } from '../render/sceneRenderer';
import { WalkSession, askForSession, endSession } from './walkSession';
import { xrSystemOf, type XrSession, type XrSystem } from './xrTypes';

const MESSAGE_MS = 8_000;
const PREPARING_FAILED = 'PreparingFailed';

export interface WalkSurroundings {
  readonly renderer: () => SceneRenderer | null;
  readonly diagnostics: Pick<Diagnostics, 'event' | 'isRecordingVideo'>;
  readonly draw: (target: DrawTarget) => void;
  readonly releaseCamera: () => void;
  readonly backToLookingAround: () => void;
  readonly onChanged: () => void;
}

export class WalkUi {
  readonly actions: Record<string, () => void> = {
    'walk-start': () => this.start(),
    'walk-stop': () => this.leave(() => this.walk.requestStop()),
    'walk-ground-again': () => this.walk.findGroundAgain(),
    'walk-real-things': () => {
      this.realThings.switched();
      this.around.onChanged();
    },
  };
  private readonly walk: WebWalk;
  private readonly realThings = new WebRealThings();
  private readonly texts = new WebWalkTexts();
  private readonly root = element('overlay');
  private isSupported = false;
  private session: XrSession | null = null;
  private run: Promise<void> | null = null;
  private playing: WalkSession | null = null;
  private messageTimer: number | null = null;
  private sawRealThings = false;

  constructor(
    engine: WebEngine,
    private readonly around: WalkSurroundings,
  ) {
    this.walk = new WebWalk(engine);
  }

  bind(): void {
    element('walk-start').textContent = this.texts.start;
    element('walk-stop').textContent = this.texts.stop;
    element('walk-ground-again').textContent = this.texts.groundAgain;
    element('walk-video').textContent = this.texts.videoPaused;
    void this.findSupport();
  }

  get isOff(): boolean {
    return this.run === null;
  }

  get isDrawing(): boolean {
    return this.playing !== null;
  }

  render(): void {
    const view = this.walk.view();
    const message = view.message ?? '';
    const words = element('walk-message');
    if (words.textContent !== message) words.textContent = message;
    element('walk-row').hidden = !this.isSupported && view.isOff && message === '';
    element('walk-start').hidden = !this.isSupported || !view.isOff;
    element('walk-stop').hidden = !view.mayStop;
    element('walk-ground-again').hidden = !view.mayFindGroundAgain;
    element('walk-video').hidden = view.isOff;
    this.renderRealThings(view.mayStop && this.realThings.areMeasured());
    element('lens-button').hidden = !view.isOff;
    this.forgetMessageLater(view.isOff && message !== '');
  }

  private renderRealThings(isOffered: boolean): void {
    const control = element('walk-real-things');
    control.hidden = !isOffered;
    control.textContent = this.realThings.switchLabel();
    control.setAttribute('aria-pressed', String(this.realThings.hideObjects()));
  }

  interrupt(): void {
    if (!this.isOff) this.leave(() => this.walk.interrupted());
  }

  leaveForOtherApp(): Promise<void> | null {
    if (!this.run) return null;
    this.leave(() => this.walk.requestStopForOtherApp());
    return this.run;
  }

  private async findSupport(): Promise<void> {
    try {
      this.isSupported = this.around.renderer() !== null && (await browserEnvironment(window).supportsImmersiveAr());
    } catch (error) {
      console.info(`dewidebug [walk] could not ask for support reason=${errorName(error)}`);
    }
    console.info(`dewidebug [walk] offered=${this.isSupported}`);
    this.around.onChanged();
  }

  private start(): void {
    const xr = xrSystemOf(navigator);
    const renderer = this.around.renderer();
    if (!xr || !renderer || !this.isOff || !this.walk.requestStart()) return;
    this.run = this.wholeWalk(xr, renderer).finally(() => {
      this.run = null;
      this.around.backToLookingAround();
      this.around.onChanged();
    });
    this.around.onChanged();
  }

  private leave(request: () => void): void {
    request();
    if (this.session) endSession(this.session);
    this.around.onChanged();
  }

  private async wholeWalk(xr: XrSystem, renderer: SceneRenderer): Promise<void> {
    this.around.releaseCamera();
    if (this.around.diagnostics.isRecordingVideo) {
      this.around.diagnostics.event('camera-video', this.texts.videoPaused);
    }
    try {
      const session = await askForSession(xr, this.root);
      console.info('dewidebug [walk] session granted');
      await this.untilTheEnd(session, renderer);
    } catch (error) {
      console.warn(`dewidebug [walk] not started reason=${errorName(error)}`, error);
      this.walk.refused(errorName(error));
    }
    this.note(this.walk.lastNote() ?? null);
  }

  private async untilTheEnd(session: XrSession, renderer: SceneRenderer): Promise<void> {
    const ended = new Promise<void>((resolve) => session.addEventListener('end', () => resolve(), { once: true }));
    const outcome = { hasFailed: false };
    this.enter(session);
    this.play(session, renderer).catch((error: unknown) => {
      if (this.session !== session) return;
      outcome.hasFailed = true;
      console.error(`dewidebug [walk] could not prepare the session reason=${errorName(error)}`, error);
      endSession(session);
    });
    await ended;
    this.exit();
    if (outcome.hasFailed) this.walk.refused(PREPARING_FAILED);
    else this.walk.ended();
    console.info(`dewidebug [walk] session over failed=${outcome.hasFailed}`);
  }

  private async play(session: XrSession, renderer: SceneRenderer): Promise<void> {
    if (!this.walk.isStarting()) {
      endSession(session);
      return;
    }
    const prepared = await WalkSession.prepare(session, this.walk, this.realThings, {
      gl: renderer.gl,
      draw: (target, nowMs) => {
        this.around.draw(target);
        this.noticeRealThings();
        this.note(this.walk.note(nowMs) ?? null);
      },
    });
    if (this.session !== session) {
      prepared.stop();
      return;
    }
    // The page's own canvas lies over the camera's picture, so its last look-around drawing has to go.
    renderer.draw([]);
    this.playing = prepared;
    prepared.run();
  }

  private enter(session: XrSession): void {
    this.session = session;
    this.realThings.walkStarted();
    this.sawRealThings = false;
    this.root.addEventListener('beforexrselect', this.keepTapsToThePage);
    document.documentElement.classList.add('is-walking');
    // A sheet that opened before the overlay went full screen lies underneath it, where nobody can reach it.
    document.querySelectorAll<HTMLDialogElement>('dialog[open]').forEach((dialog) => dialog.close());
  }

  private exit(): void {
    this.playing?.stop();
    this.playing = null;
    this.session = null;
    this.root.removeEventListener('beforexrselect', this.keepTapsToThePage);
    document.documentElement.classList.remove('is-walking');
  }

  private noticeRealThings(): void {
    if (this.sawRealThings || !this.realThings.areMeasured()) return;
    this.sawRealThings = true;
    this.around.diagnostics.event('walk', 'the phone measures how far away real things are');
    this.around.onChanged();
  }

  private note(text: string | null): void {
    if (text) this.around.diagnostics.event('walk', text);
  }

  private forgetMessageLater(isShown: boolean): void {
    if (!isShown || document.hidden) {
      if (this.messageTimer !== null) window.clearTimeout(this.messageTimer);
      this.messageTimer = null;
      return;
    }
    this.messageTimer ??= window.setTimeout(() => {
      this.messageTimer = null;
      this.walk.messageSeen();
      this.around.onChanged();
    }, MESSAGE_MS);
  }

  // Every tap already arrives as an ordinary pointer event. Without this the same tap would also come as an XR select.
  private readonly keepTapsToThePage = (event: Event): void => event.preventDefault();
}
