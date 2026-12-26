import type { WebPhotoFrame } from '../brain';

const LONGEST_WAIT_MS = 500;
const QUALITY = 0.92;

// The callback runs while the browser shows a new picture, after the app has noted when that picture was taken. So the
// video still holds the very picture that the objects are drawn for. A paused or old browser never calls back.
export function whenNextPictureShows(video: HTMLVideoElement, take: () => void): void {
  if (typeof video.requestVideoFrameCallback !== 'function') {
    take();
    return;
  }
  const waiting = window.setTimeout(() => {
    video.cancelVideoFrameCallback(handle);
    take();
  }, LONGEST_WAIT_MS);
  const handle = video.requestVideoFrameCallback(() => {
    window.clearTimeout(waiting);
    take();
  });
}

export class PhotoPicture {
  private readonly canvas = document.createElement('canvas');
  private readonly flat: CanvasRenderingContext2D;

  constructor(private readonly frame: WebPhotoFrame) {
    this.canvas.width = frame.width;
    this.canvas.height = frame.height;
    const flat = this.canvas.getContext('2d', { alpha: false });
    if (!flat) throw new Error('No 2D canvas');
    this.flat = flat;
  }

  addCamera(video: HTMLVideoElement): void {
    const { left, top, partWidth, partHeight, width, height } = this.frame;
    this.flat.drawImage(video, left, top, partWidth, partHeight, 0, 0, width, height);
  }

  addScene(scene: HTMLCanvasElement): void {
    this.flat.drawImage(scene, 0, 0, this.frame.width, this.frame.height);
  }

  // A canvas knows only colours, so the file cannot say where or by whom it was made.
  async toFile(name: string): Promise<File> {
    try {
      const blob = await new Promise<Blob | null>((resolve) => this.canvas.toBlob(resolve, 'image/jpeg', QUALITY));
      if (!blob) throw new Error('The browser made no file of the photo');
      return new File([blob], name, { type: blob.type });
    } finally {
      this.letGo();
    }
  }

  // Safari on iPhone keeps the memory of a canvas until its size is gone.
  private letGo(): void {
    this.canvas.width = 0;
    this.canvas.height = 0;
  }
}
