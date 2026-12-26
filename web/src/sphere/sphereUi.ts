import {
  builtInSpheres,
  sphereLabels,
  sphereTextureSize,
  type WebBuiltInSphere,
  type WebSphere,
  type WebSphereDraw,
} from '../brain';
import type { Diagnostics } from '../diagnostics/diagnostics';
import { button, element } from '../dom';
import { errorName } from '../errorName';
import type { SceneRenderer } from '../render/sceneRenderer';
import { openSheet } from '../sheets';
import { PictureNotFetched, builtInPicture } from './builtInPictures';
import { copyToKeep, drawPicture, release, type DrawnPicture } from './pictureFile';
import { SphereStore } from './sphereStore';

export interface SphereSurroundings {
  readonly renderer: () => SceneRenderer | null;
  readonly diagnostics: Pick<Diagnostics, 'event' | 'fact'>;
  readonly onChanged: () => void;
  readonly onKept: () => void;
  readonly openOtherApp: (action: () => void) => void;
}

export class SphereUi {
  readonly actions: Record<string, () => void> = {
    'show-sphere': () => this.show(),
    'change-sphere': () => this.showSheet(),
    'show-first-sphere': () => this.showFirst(),
    'close-sphere-controls': () => this.change(() => this.sphere.closeControls()),
    'turn-sphere-left': () => this.change(() => this.sphere.turn('LEFT')),
    'turn-sphere-right': () => this.change(() => this.sphere.turn('RIGHT')),
    'put-sphere-middle': () => this.change(() => this.sphere.putMiddleHere()),
    'remove-sphere': () => this.remove(),
    'choose-sphere-file': () => this.around.openOtherApp(() => this.chooseFile()),
    'show-kept-sphere': () => void this.present(this.sphere.openKept(), () => this.store.read()),
    'forget-kept-sphere': () => {
      this.change(() => this.sphere.forgetKept());
      void this.forget();
    },
  };
  private readonly store = new SphereStore();
  private readonly dialog = element<HTMLDialogElement>('sphere-dialog');
  private readonly file = element<HTMLInputElement>('sphere-file');
  private readonly slider = element<HTMLInputElement>('sphere-opacity');
  private readonly builtIns = builtInSpheres();
  private readonly offeredFirst = this.builtIns.find((picture) => picture.isOfferedFirst);
  private picture: Blob | null = null;
  private lastRequest = 0;
  private noted = '';

  constructor(
    private readonly sphere: WebSphere,
    private readonly around: SphereSurroundings,
  ) {}

  bind(): void {
    for (const label of sphereLabels()) {
      const places = document.querySelectorAll(`[data-sphere-text="${label.id}"]`);
      places.forEach((place) => (place.textContent = label.text));
    }
    element('sphere-first').textContent = this.offeredFirst?.name ?? '';
    element('sphere-built-in').replaceChildren(
      ...this.builtIns.map((picture) =>
        button(picture.name, () => {
          this.around.diagnostics.event('button', `built-in 360 picture ${picture.id}`);
          this.showBuiltIn(picture);
        }),
      ),
    );
    this.file.addEventListener('change', () => {
      const file = this.file.files?.[0];
      if (file) void this.present(this.sphere.openFile(file.size), () => Promise.resolve(file), true);
    });
    this.slider.addEventListener('input', () => {
      this.sphere.setOpacityPercent(this.slider.valueAsNumber);
      this.renderControls();
    });
    this.slider.addEventListener('change', () => {
      this.noteForRecording();
      const view = this.sphere.view();
      if (view.isChosen) void this.store.saveOpacity(view.opacityPercent);
    });
    this.noteForRecording();
  }

  async findKept(): Promise<void> {
    const opacityPercent = await this.store.findOpacity();
    console.info(`dewidebug [sphere] kept picture found=${opacityPercent !== null}`);
    if (opacityPercent !== null) this.change(() => this.sphere.keptFound(opacityPercent));
  }

  directionLost(): void {
    this.change(() => this.sphere.directionLost());
  }

  draw(): WebSphereDraw | null {
    return this.sphere.draw() ?? null;
  }

  render(mayHaveTheBar: boolean): boolean {
    const hasTheBar = mayHaveTheBar && this.sphere.view().controlsOpen;
    element('sphere-bar').hidden = !hasTheBar;
    this.renderControls();
    return hasTheBar;
  }

  async redraw(): Promise<void> {
    const picture = this.picture;
    const renderer = this.around.renderer();
    if (!picture || !renderer) return;
    let drawn: DrawnPicture | null = null;
    try {
      drawn = await drawPicture(picture, (width, height) => sphereTextureSize(width, height, renderer.maxTextureSide));
      if (this.picture !== picture) return;
      if (!drawn) throw new Error('The picture has no size');
      renderer.showSphere(drawn.canvas);
      console.info('dewidebug [sphere] the picture is back after the graphics context was lost');
    } catch (error) {
      console.warn(`dewidebug [sphere] could not bring the picture back reason=${errorName(error)}`);
      if (this.picture !== picture) return;
      this.takeDown();
      this.change(() => this.sphere.vanished());
      this.openSheetToExplain();
    } finally {
      if (drawn) release(drawn.canvas);
    }
  }

  private change(action: () => void): void {
    action();
    this.changed();
  }

  private changed(): void {
    this.noteForRecording();
    this.renderSheet();
    this.around.onChanged();
  }

  private show(): void {
    if (this.sphere.openControls()) this.changed();
    else this.showSheet();
  }

  private showFirst(): void {
    if (this.offeredFirst) this.showBuiltIn(this.offeredFirst);
  }

  private showBuiltIn(picture: WebBuiltInSphere): void {
    void this.present(this.sphere.openBuiltIn(picture.id), () => builtInPicture(picture.fileName));
  }

  private showSheet(): void {
    this.change(() => this.sphere.problemSeen());
    openSheet(this.dialog);
  }

  private chooseFile(): void {
    this.file.value = '';
    this.file.click();
  }

  private async present(request: number, read: () => Promise<Blob | null>, isNew = false): Promise<void> {
    this.changed();
    if (request === 0) return;
    this.lastRequest = request;
    const startedAt = performance.now();
    let drawn: DrawnPicture | null = null;
    try {
      const renderer = this.around.renderer();
      if (!renderer) {
        this.sphere.failed(request, 'cannot-show');
        return;
      }
      const file = await read();
      if (!file) {
        this.sphere.failed(request, 'kept-gone');
        return;
      }
      drawn = await drawPicture(file, (width, height) =>
        this.sphere.measured(request, width, height, renderer.maxTextureSide),
      );
      if (!drawn) return;
      const picture = await copyToKeep(file, drawn);
      if (!this.sphere.isOpening(request)) return;
      if (!this.putUp(renderer, drawn.canvas)) {
        this.takeDown();
        this.sphere.failed(request, 'cannot-show');
        return;
      }
      this.picture = picture;
      this.sphere.opened(request);
      this.dialog.close();
      console.info(
        `dewidebug [sphere] picture ready size=${drawn.canvas.width}x${drawn.canvas.height} shrunk=${drawn.isShrunk} ` +
          `tookMs=${(performance.now() - startedAt).toFixed(0)}`,
      );
      if (isNew) void this.keep(request, picture);
    } catch (error) {
      console.warn(`dewidebug [sphere] could not open a picture reason=${errorName(error)}`);
      this.sphere.failed(request, error instanceof PictureNotFetched ? 'not-fetched' : 'unreadable');
    } finally {
      if (drawn) release(drawn.canvas);
      this.changed();
      if (request === this.lastRequest) this.openSheetToExplain();
    }
  }

  private putUp(renderer: SceneRenderer, canvas: HTMLCanvasElement): boolean {
    try {
      renderer.showSphere(canvas);
      return true;
    } catch (error) {
      console.error('dewidebug [sphere] the graphics refused the picture', error);
      return false;
    }
  }

  private takeDown(): void {
    this.picture = null;
    this.around.renderer()?.hideSphere();
  }

  private remove(): void {
    const wasChosen = this.sphere.remove();
    this.takeDown();
    this.changed();
    if (wasChosen) void this.forget();
  }

  private async keep(request: number, picture: Blob): Promise<void> {
    const worked = await this.store.keep(picture, this.sphere.view().opacityPercent);
    this.change(() => this.sphere.keepFinished(request, worked));
    console.info(`dewidebug [sphere] picture kept on this phone=${worked}`);
    if (worked) this.around.onKept();
  }

  private async forget(): Promise<void> {
    const worked = await this.store.forget();
    console.info(`dewidebug [sphere] picture deleted from this phone=${worked}`);
    this.change(() => this.sphere.forgetFinished(worked));
    if (!worked) this.openSheetToExplain();
  }

  private openSheetToExplain(): void {
    if (this.sphere.view().message) openSheet(this.dialog);
  }

  private renderSheet(): void {
    const view = this.sphere.view();
    const message = element('sphere-message');
    const isNews = !!view.message && message.textContent !== view.message;
    message.textContent = view.message ?? '';
    message.hidden = !view.message;
    if (isNews) message.scrollIntoView({ block: 'nearest' });
    element('sphere-kept').hidden = !view.offersKept;
  }

  private renderControls(): void {
    const view = this.sphere.view();
    const hint = element('sphere-hint');
    if (hint.textContent !== view.hint) hint.textContent = view.hint;
    element('sphere-opacity-text').textContent = view.opacityText;
    this.slider.value = String(view.opacityPercent);
    element('sphere-opening').hidden = !view.isOpening;
    element('sphere-first').hidden = !this.sphere.isOff() || this.offeredFirst === undefined;
  }

  private noteForRecording(): void {
    const text = this.sphere.recordingText();
    if (text === this.noted) return;
    this.noted = text;
    this.around.diagnostics.fact('sphere', 'state', text);
    this.around.diagnostics.event('sphere', text);
  }
}
