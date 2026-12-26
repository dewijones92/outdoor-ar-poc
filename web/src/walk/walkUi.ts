import { WebRealThings, WebWalk, WebWalkTexts, type WebEngine, type WebSceneLight } from '../brain';
import type { Diagnostics } from '../diagnostics/diagnostics';
import { element } from '../dom';
import { errorName } from '../errorName';
import type { DrawTarget, SceneRenderer } from '../render/sceneRenderer';
import type { EngineFiles } from './eighthWall/engineFiles';
import { EighthWallFrames } from './eighthWall/eighthWallFrames';
import type { WalkChoice } from './walkChoice';
import type { OpenedWalk, PlayingWalk, WalkFrames } from './walkFrames';
import { WebXrFrames } from './webXrFrames';
import { xrSystemOf } from './xrTypes';

const MESSAGE_MS = 8_000;
const PREPARING_FAILED = 'PreparingFailed';

export interface WalkParts {
  readonly choice: WalkChoice;
  readonly engineFiles: EngineFiles;
}

export interface WalkSurroundings {
  readonly scene: HTMLCanvasElement;
  readonly renderer: () => SceneRenderer | null;
  readonly light: WebSceneLight;
  readonly diagnostics: Pick<Diagnostics, 'event' | 'fact' | 'isRecordingVideo'>;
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
    'walk-start-again': () => this.opened?.startAgain?.(),
    'walk-real-things': () => {
      this.realThings.switched();
      this.around.onChanged();
    },
  };
  private readonly walk: WebWalk;
  private readonly realThings = new WebRealThings();
  private readonly texts = new WebWalkTexts();
  private readonly root = element('overlay');
  private readonly choice: WalkChoice;
  private readonly eighthWall: EighthWallFrames;
  private opened: OpenedWalk | null = null;
  private abandon: AbortController | null = null;
  private run: Promise<void> | null = null;
  private playing: PlayingWalk | null = null;
  private messageTimer: number | null = null;
  private sawRealThings = false;

  constructor(
    engine: WebEngine,
    { choice, engineFiles }: WalkParts,
    private readonly around: WalkSurroundings,
  ) {
    this.walk = new WebWalk(engine);
    this.choice = choice;
    this.eighthWall = new EighthWallFrames(engine, this.walk, engineFiles, around.scene, (version) =>
      around.diagnostics.fact('walk', 'engine', version),
    );
  }

  bind(): void {
    element('walk-stop').textContent = this.texts.stop;
    element('walk-ground-again').textContent = this.texts.groundAgain;
    element('walk-start-again').textContent = this.texts.startAgain;
    element('walk-video').textContent = this.texts.videoPaused;
    this.choice.whenChanged(() => this.choiceChanged());
    void this.choice.ready.then(() => {
      console.info(`dewidebug [walk] offered=${this.mayWalk}`);
      this.around.onChanged();
    });
  }

  get isOff(): boolean {
    return this.run === null;
  }

  get isDrawing(): boolean {
    return this.playing !== null;
  }

  get coversThePhone(): boolean {
    return !this.isOff && this.walk.coversThePhone;
  }

  private get mayWalk(): boolean {
    return this.around.renderer() !== null && this.choice.offer?.mayWalk === true;
  }

  render(): void {
    const view = this.walk.view();
    const message = view.message ?? '';
    const words = element('walk-message');
    if (words.textContent !== message) words.textContent = message;
    const isExperiment = this.choice.offer?.isExperiment === true;
    element('walk-row').hidden = !this.mayWalk && !isExperiment && view.isOff && message === '';
    element('walk-start').hidden = !this.mayWalk || !view.isOff;
    element('walk-start').textContent = view.startLabel;
    element('walk-stop').hidden = !view.mayStop;
    element('walk-ground-again').hidden = !view.mayFindGroundAgain;
    element('walk-start-again').hidden = !view.mayStartAgain;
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
    if (!this.run || !this.coversThePhone) return null;
    this.leave(() => this.walk.requestStopForOtherApp());
    return this.run;
  }

  private choiceChanged(): void {
    if (this.mayWalk) {
      this.around.onChanged();
      return;
    }
    if (!this.isOff) this.leave(() => this.walk.requestStop());
    this.walk.messageSeen();
    this.around.onChanged();
  }

  private framesOffered(): WalkFrames | null {
    if (this.choice.offer?.usesEighthWall) return this.eighthWall;
    const xr = xrSystemOf(navigator);
    return xr ? new WebXrFrames(xr, this.walk, this.realThings, this.around.light) : null;
  }

  private start(): void {
    const { offer } = this.choice;
    const frames = this.framesOffered();
    const renderer = this.around.renderer();
    if (!offer || !frames || !renderer || !this.isOff || !this.walk.requestStart(offer)) return;
    this.around.diagnostics.fact('walk', 'source', offer.sourceId);
    this.run = this.wholeWalk(frames, renderer).finally(() => {
      this.run = null;
      this.around.backToLookingAround();
      this.around.onChanged();
    });
    this.around.onChanged();
  }

  private leave(request: () => void): void {
    request();
    this.abandon?.abort();
    this.opened?.end();
    this.around.onChanged();
  }

  private async wholeWalk(frames: WalkFrames, renderer: SceneRenderer): Promise<void> {
    const abandon = new AbortController();
    this.abandon = abandon;
    const releaseCamera = () => this.releaseCamera();
    try {
      const opened = await frames.open({ root: this.root, releaseCamera, abandoned: abandon.signal });
      await this.untilTheEnd(opened, renderer);
    } catch (error) {
      console.warn(`dewidebug [walk] not started reason=${errorName(error)}`, error);
      this.walk.failed(errorName(error));
    }
    this.abandon = null;
    this.note(this.walk.lastNote() ?? null);
  }

  private releaseCamera(): void {
    this.around.releaseCamera();
    if (this.around.diagnostics.isRecordingVideo) {
      this.around.diagnostics.event('camera-video', this.texts.videoPaused);
    }
  }

  private async untilTheEnd(opened: OpenedWalk, renderer: SceneRenderer): Promise<void> {
    const preparing = { problem: null as string | null };
    this.enter(opened);
    this.play(opened, renderer).catch((error: unknown) => {
      if (this.opened !== opened) return;
      preparing.problem = PREPARING_FAILED;
      console.error(`dewidebug [walk] could not prepare the walk reason=${errorName(error)}`, error);
      opened.end();
    });
    const problem = (await opened.ended) ?? preparing.problem;
    this.exit();
    if (problem) this.walk.failed(problem);
    else this.walk.ended();
    console.info(`dewidebug [walk] walk over problem=${problem ?? 'none'}`);
  }

  private async play(opened: OpenedWalk, renderer: SceneRenderer): Promise<void> {
    if (!this.walk.isStarting()) {
      opened.end();
      return;
    }
    const prepared = await opened.prepare({
      gl: renderer.gl,
      draw: (target, nowMs) => {
        this.around.draw(target);
        this.noticeRealThings();
        this.note(this.walk.note(nowMs) ?? null);
      },
    });
    if (this.opened !== opened) {
      prepared.stop();
      return;
    }
    // The page's own canvas lies over the camera's picture, so its last look-around drawing has to go.
    renderer.clear();
    this.playing = prepared;
    prepared.run();
  }

  private enter(opened: OpenedWalk): void {
    this.opened = opened;
    this.realThings.walkStarted();
    this.sawRealThings = false;
    this.root.addEventListener('beforexrselect', this.keepTapsToThePage);
    document.documentElement.classList.add('is-walking');
    if (!this.walk.coversThePhone) return;
    // A sheet that opened before the overlay went full screen lies underneath it, where nobody can reach it.
    document.querySelectorAll<HTMLDialogElement>('dialog[open]').forEach((dialog) => dialog.close());
  }

  private exit(): void {
    this.playing?.stop();
    this.playing = null;
    this.opened = null;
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
