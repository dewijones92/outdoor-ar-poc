import { WebPhoto, photoLabels, type WebDraw, type WebEngine } from '../brain';
import { saveToPhone, shareOrSave } from '../diagnostics/sendFile';
import { element } from '../dom';
import type { SceneRenderer } from '../render/sceneRenderer';
import { openSheet } from '../sheets';
import { PhotoPicture, whenNextPictureShows } from './photoPicture';

export interface PhotoSurroundings {
  readonly video: HTMLVideoElement;
  readonly scene: HTMLCanvasElement;
  readonly renderer: () => SceneRenderer | null;
  readonly isWalking: () => boolean;
  readonly draw: (draws: WebDraw[], nowMs: number) => void;
  readonly putScreenBack: () => void;
  readonly openOtherApp: (action: () => void) => void;
}

export class PhotoUi {
  readonly actions: Record<string, () => void> = {
    'take-photo': () => this.ask(),
    'share-photo': () => this.around.openOtherApp(() => void this.share()),
    'save-photo': () => this.around.openOtherApp(() => this.save()),
    'delete-photo': () => this.sheet.close(),
  };
  private readonly photo: WebPhoto;
  private readonly sheet = element<HTMLDialogElement>('photo-dialog');
  private readonly picture = element<HTMLImageElement>('photo-picture');
  private file: File | null = null;
  private address: string | null = null;
  private clock: number | null = null;

  constructor(
    engine: WebEngine,
    private readonly around: PhotoSurroundings,
  ) {
    this.photo = new WebPhoto(engine);
  }

  bind(): void {
    for (const label of photoLabels()) {
      const places = document.querySelectorAll(`[data-photo-text="${label.id}"]`);
      places.forEach((place) => (place.textContent = label.text));
    }
    this.picture.alt = element('photo-title').textContent ?? '';
    this.sheet.addEventListener('close', () => {
      this.forget();
      this.photo.sheetClosed();
    });
    element('overlay').addEventListener('pointerdown', this.keepFromTheApp, { capture: true });
    element('overlay').addEventListener('click', this.bringBack, { capture: true });
  }

  interrupt(): void {
    this.photo.interrupted();
    this.render();
  }

  walkChanged(): void {
    if (this.clock !== null && !this.around.isWalking()) this.interrupt();
  }

  private ask(): void {
    const { video } = this.around;
    const hasCameraPicture = video.srcObject !== null && video.videoWidth > 0;
    this.photo.ask(this.around.isWalking(), hasCameraPicture, performance.now());
    this.render();
    if (this.photo.view().isWaiting) whenNextPictureShows(video, () => void this.take());
  }

  private async take(): Promise<void> {
    if (!this.photo.view().isWaiting) return;
    try {
      const file = await this.photograph().toFile(this.photo.fileName(Date.now()));
      if (!this.photo.view().isWaiting) return;
      this.keep(file);
      this.photo.made();
    } catch (error) {
      console.warn('dewidebug [photo] could not be made', error);
      this.photo.failed();
    }
    this.render();
  }

  // The scene's canvas forgets its picture when the browser shows it, so everything up to the copy has to happen in one
  // go. For that moment it has the size of the photo.
  private photograph(): PhotoPicture {
    const { video, scene, renderer } = this.around;
    const frame = this.photo.frameFor(video.videoWidth, video.videoHeight);
    const painter = renderer();
    if (!frame) throw new Error('The camera has no picture');
    if (painter?.gl.isContextLost()) throw new Error('The graphics are gone for the moment');
    const picture = new PhotoPicture(frame);
    picture.addCamera(video);
    if (!painter) return picture;
    const startedAt = performance.now();
    try {
      painter.resize(frame.width, frame.height);
      this.around.draw(this.photo.draws(startedAt), startedAt);
      picture.addScene(scene);
    } finally {
      this.around.putScreenBack();
    }
    const tookMs = (performance.now() - startedAt).toFixed(0);
    console.info(`dewidebug [photo] taken size=${frame.width}x${frame.height} tookMs=${tookMs}`);
    return picture;
  }

  private keep(file: File): void {
    this.forget();
    this.file = file;
    this.address = URL.createObjectURL(file);
    this.picture.src = this.address;
  }

  private forget(): void {
    this.file = null;
    this.picture.removeAttribute('src');
    if (this.address) URL.revokeObjectURL(this.address);
    this.address = null;
  }

  private async share(): Promise<void> {
    if (!this.file) return;
    this.sent(await shareOrSave(this.file, navigator, saveToPhone));
  }

  private save(): void {
    if (!this.file) return;
    saveToPhone(this.file);
    this.sent('saved');
  }

  private sent(outcome: string): void {
    this.photo.sent(outcome);
    this.render();
  }

  private render(): void {
    const view = this.photo.view();
    const status = element('photo-status');
    status.textContent = view.message ?? '';
    status.hidden = !view.message;
    this.sheet.querySelectorAll<HTMLElement>('[data-needs-photo]').forEach((part) => (part.hidden = !view.hasPhoto));
    const advice = element('photo-advice');
    advice.textContent = view.screenshotAdvice ?? '';
    advice.hidden = !view.screenshotAdvice;
    document.documentElement.classList.toggle('is-for-screenshot', view.hidesControls);
    if (view.isSheetOpen) openSheet(this.sheet);
    this.comeBackAt(view.changesAtMs ?? null);
  }

  // A clock of its own brings the controls back, so that it works even when no more pictures are drawn.
  private comeBackAt(atMs: number | null): void {
    if (this.clock !== null) window.clearTimeout(this.clock);
    this.clock = null;
    if (atMs === null) return;
    this.clock = window.setTimeout(() => {
      this.clock = null;
      this.photo.timePassed(performance.now());
      this.render();
    }, Math.max(0, atMs - performance.now()));
  }

  private readonly keepFromTheApp = (event: Event): boolean => {
    if (!this.photo.view().hidesControls) return false;
    event.preventDefault();
    event.stopPropagation();
    return true;
  };

  // A click comes after the finger has left. Controls that came back any sooner would be pressed by that same tap.
  private readonly bringBack = (event: Event): void => {
    if (!this.keepFromTheApp(event)) return;
    this.photo.screenTouched();
    this.render();
  };
}
