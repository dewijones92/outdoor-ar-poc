// The engine draws the camera's picture on a canvas of its own under ours. A browser allows a page only a few graphics
// contexts, so one canvas is kept from walk to walk until its graphics are lost.
export class CameraCanvas {
  private kept: HTMLCanvasElement | null = null;
  private shown: HTMLCanvasElement | null = null;
  private onGraphicsLost: () => void = () => {};

  constructor(private readonly scene: HTMLCanvasElement) {}

  show(onGraphicsLost: () => void): HTMLCanvasElement {
    const canvas = this.kept ?? this.create();
    this.kept = canvas;
    this.shown = canvas;
    this.onGraphicsLost = onGraphicsLost;
    this.fit();
    window.addEventListener('resize', this.fit);
    this.scene.before(canvas);
    return canvas;
  }

  hide(): void {
    window.removeEventListener('resize', this.fit);
    this.onGraphicsLost = () => {};
    this.shown?.remove();
    this.shown = null;
  }

  private create(): HTMLCanvasElement {
    const canvas = document.createElement('canvas');
    canvas.className = 'walk-camera';
    canvas.addEventListener('webglcontextlost', () => {
      if (this.kept === canvas) this.kept = null;
      this.onGraphicsLost();
    });
    return canvas;
  }

  private readonly fit = (): void => {
    if (!this.shown) return;
    this.shown.width = this.scene.width;
    this.shown.height = this.scene.height;
  };
}
