import type { WebCapabilityText } from '../brain';
import { NOTICE_MAX_VISIBLE, NOTICE_VISIBLE_MS, NoticeQueue } from './noticeQueue';

export function infoPageUrl(baseUrl: string, id: string): string {
  return `${baseUrl}capabilities.html#${encodeURIComponent(id)}`;
}

export class CapabilityNotices {
  private readonly queue: NoticeQueue;
  private readonly texts: Map<string, WebCapabilityText>;

  constructor(
    private readonly host: HTMLElement,
    texts: readonly WebCapabilityText[],
    private readonly baseUrl: string,
    private readonly onMissing: (id: string) => void = () => {},
  ) {
    this.texts = new Map(texts.map((text) => [text.id, text]));
    this.queue = new NoticeQueue({
      maxVisible: NOTICE_MAX_VISIBLE,
      visibleMs: NOTICE_VISIBLE_MS,
      timers: {
        setTimeout: (callback, ms) => window.setTimeout(callback, ms),
        clearTimeout: (handle) => window.clearTimeout(handle as number),
      },
      onShow: (id) => this.render(id),
      onHide: (id) => this.remove(id),
    });
  }

  report(id: string): void {
    if (!this.texts.has(id)) {
      console.warn(`[capabilities] notice skipped: unknown id=${id}`);
      return;
    }
    console.info(`[capabilities] missing: id=${id}`);
    this.onMissing(id);
    this.queue.add(id);
  }

  private render(id: string): void {
    const text = this.texts.get(id);
    if (!text) return;
    const notice = document.createElement('div');
    notice.className = 'notice';
    notice.dataset.capability = id;
    notice.setAttribute('role', 'status');

    const link = document.createElement('a');
    link.className = 'notice-link';
    link.href = infoPageUrl(this.baseUrl, id);
    link.target = '_blank';
    link.rel = 'noopener';
    const title = document.createElement('strong');
    title.textContent = text.title;
    const body = document.createElement('span');
    body.textContent = `${text.missing} ${text.meaning}`;
    const more = document.createElement('span');
    more.className = 'notice-more';
    more.textContent = 'Tap for more';
    link.append(title, body, more);

    const close = document.createElement('button');
    close.type = 'button';
    close.className = 'notice-close';
    close.setAttribute('aria-label', `Close: ${text.title}`);
    close.textContent = '×';
    close.addEventListener('click', (event) => {
      event.stopPropagation();
      console.info(`[capabilities] notice closed by user: id=${id}`);
      this.queue.dismiss(id);
    });

    notice.append(link, close);
    this.host.append(notice);
  }

  private remove(id: string): void {
    this.host.querySelector(`[data-capability="${CSS.escape(id)}"]`)?.remove();
  }
}
