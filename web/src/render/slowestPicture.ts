const REPORT_EVERY_MS = 30_000;
const LONGEST_REAL_GAP_MS = 1_000;

export class SlowestPicture {
  private lastMs: number | null = null;
  private sinceMs: number | null = null;
  private slowestMs = 0;
  private pictures = 0;

  drawn(nowMs: number): void {
    const gapMs = this.lastMs === null ? 0 : nowMs - this.lastMs;
    this.lastMs = nowMs;
    if (this.sinceMs === null || gapMs > LONGEST_REAL_GAP_MS) {
      this.startAgain(nowMs);
      return;
    }
    if (gapMs <= 0) return;
    this.pictures++;
    this.slowestMs = Math.max(this.slowestMs, gapMs);
    const spentMs = nowMs - this.sinceMs;
    if (spentMs < REPORT_EVERY_MS) return;
    const perSecond = (this.pictures * 1_000) / spentMs;
    console.info(
      `dewidebug [render] pictures_per_second=${perSecond.toFixed(0)} slowest_ms=${this.slowestMs.toFixed(0)}`,
    );
    this.startAgain(nowMs);
  }

  private startAgain(nowMs: number): void {
    this.sinceMs = nowMs;
    this.slowestMs = 0;
    this.pictures = 0;
  }
}
