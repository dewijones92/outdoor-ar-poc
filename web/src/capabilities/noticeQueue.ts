import type { Timers } from './detect';

export interface NoticeQueueOptions {
  readonly maxVisible: number;
  readonly visibleMs: number;
  readonly timers: Timers;
  readonly onShow: (id: string) => void;
  readonly onHide: (id: string) => void;
}

export const NOTICE_VISIBLE_MS = 5_000;
export const NOTICE_MAX_VISIBLE = 2;

export class NoticeQueue {
  private readonly waiting: string[] = [];
  private readonly visible = new Map<string, unknown>();
  private readonly seen = new Set<string>();

  constructor(private readonly options: NoticeQueueOptions) {}

  add(id: string): void {
    if (this.seen.has(id)) return;
    this.seen.add(id);
    this.waiting.push(id);
    this.showNext();
  }

  dismiss(id: string): void {
    const handle = this.visible.get(id);
    if (handle === undefined) {
      const index = this.waiting.indexOf(id);
      if (index >= 0) this.waiting.splice(index, 1);
      return;
    }
    this.options.timers.clearTimeout(handle);
    this.visible.delete(id);
    this.options.onHide(id);
    this.showNext();
  }

  visibleIds(): string[] {
    return [...this.visible.keys()];
  }

  waitingIds(): string[] {
    return [...this.waiting];
  }

  private showNext(): void {
    while (this.visible.size < this.options.maxVisible && this.waiting.length > 0) {
      const id = this.waiting.shift() as string;
      const handle = this.options.timers.setTimeout(() => this.dismiss(id), this.options.visibleMs);
      this.visible.set(id, handle);
      this.options.onShow(id);
    }
  }
}
