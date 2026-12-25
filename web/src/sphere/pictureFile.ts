import type { WebSphereSize } from '../brain';

const JPEG = 'image/jpeg';
const PNG = 'image/png';
const JPEG_QUALITY = 0.92;

export interface DrawnPicture {
  readonly canvas: HTMLCanvasElement;
  readonly isShrunk: boolean;
}

export type SizeRule = (widthPx: number, heightPx: number) => WebSphereSize | null | undefined;

function loaded(image: HTMLImageElement, url: string): Promise<void> {
  return new Promise((resolve, reject) => {
    image.onload = () => resolve();
    image.onerror = () => reject(new Error('The browser cannot read this file as a picture'));
    image.src = url;
  });
}

// An image element gives its size before its pixels are unpacked, so a picture that is too big is refused first.
export async function drawPicture(file: Blob, sizeFor: SizeRule): Promise<DrawnPicture | null> {
  const image = new Image();
  const url = URL.createObjectURL(file);
  try {
    await loaded(image, url);
    const size = sizeFor(image.naturalWidth, image.naturalHeight);
    if (!size) return null;
    const canvas = document.createElement('canvas');
    canvas.width = size.width;
    canvas.height = size.height;
    const flat = canvas.getContext('2d');
    if (!flat) throw new Error('There is no 2D canvas');
    flat.imageSmoothingQuality = 'high';
    flat.drawImage(image, 0, 0, size.width, size.height);
    return { canvas, isShrunk: size.width !== image.naturalWidth || size.height !== image.naturalHeight };
  } finally {
    image.removeAttribute('src');
    URL.revokeObjectURL(url);
  }
}

// Safari keeps a canvas's memory until its size is taken away.
export function release(canvas: HTMLCanvasElement): void {
  canvas.width = 0;
  canvas.height = 0;
}

export async function copyToKeep(file: Blob, drawn: DrawnPicture): Promise<Blob> {
  if (drawn.isShrunk) {
    const type = file.type === JPEG ? JPEG : PNG;
    const smaller = await new Promise<Blob | null>((resolve) => drawn.canvas.toBlob(resolve, type, JPEG_QUALITY));
    if (smaller) return smaller;
  }
  return new Blob([await file.arrayBuffer()], { type: file.type });
}
