import type { WebCameraMatch, WebSceneLight } from './brain';
import { errorName } from './errorName';
import { remember, remembered } from './preferences';

const MATCH_KEY = 'outdoor-ar.camera-match';

export class CameraMatchUi {
  private readonly canvas = document.createElement('canvas');
  private flat: CanvasRenderingContext2D | null = null;
  private lastCostMs = 0;
  private hasFailed = false;

  constructor(
    private readonly match: WebCameraMatch,
    private readonly light: WebSceneLight,
    private readonly video: HTMLVideoElement,
  ) {}

  get isRemembered(): boolean {
    return remembered(MATCH_KEY) !== null;
  }

  get explanation(): string {
    return this.match.explanation();
  }

  restore(): void {
    const stored = remembered(MATCH_KEY);
    const used = stored !== null && this.match.remember(stored);
    console.info(`dewidebug [camera-match] remembered=${stored ?? 'nothing'} used=${used}`);
  }

  forget(): void {
    remember(MATCH_KEY, null);
  }

  pictureShown(): void {
    const startedAt = performance.now();
    if (this.hasFailed) return;
    const forMatch = this.match.wantsPicture(startedAt);
    const forLight = this.light.wantsPicture(startedAt);
    if (!forMatch && !forLight) return;
    try {
      this.look({ forMatch, forLight }, startedAt);
    } catch (error) {
      this.hasFailed = true;
      console.warn(`dewidebug [camera-match] stopped reason=${errorName(error)}`);
      return;
    }
    if (!forMatch) return;
    this.lastCostMs = performance.now() - startedAt;
    const news = this.match.drainNews();
    if (news.length === 0) return;
    news.forEach((line) => console.info(`${line} cost_ms=${this.lastCostMs.toFixed(1)}`));
    const memory = this.match.memory() ?? null;
    if (memory !== null && memory !== remembered(MATCH_KEY)) remember(MATCH_KEY, memory);
  }

  private look({ forMatch, forLight }: { forMatch: boolean; forLight: boolean }, nowMs: number): void {
    const { videoWidth, videoHeight } = this.video;
    const shrink = this.match.pictureLongSide / Math.max(videoWidth, videoHeight, 1);
    const width = Math.round(videoWidth * shrink);
    const height = Math.round(videoHeight * shrink);
    if (width === 0 || height === 0) return;
    if (this.canvas.width !== width || this.canvas.height !== height) {
      this.canvas.width = width;
      this.canvas.height = height;
    }
    this.flat ??= this.canvas.getContext('2d', { alpha: false, willReadFrequently: true });
    if (!this.flat) throw new Error('No 2D canvas');
    this.flat.drawImage(this.video, 0, 0, width, height);
    const { data } = this.flat.getImageData(0, 0, width, height);
    if (forLight) this.light.picture(new Int8Array(data.buffer), nowMs);
    if (forMatch) this.match.picture(width, height, greyLevels(data), this.lastCostMs, nowMs);
  }
}

function greyLevels(colours: Uint8ClampedArray): Int8Array {
  const levels = new Int8Array(colours.length / 4);
  for (let index = 0; index < levels.length; index++) {
    const at = index * 4;
    levels[index] = (77 * colours[at] + 150 * colours[at + 1] + 29 * colours[at + 2]) >> 8;
  }
  return levels;
}
