import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { NOTICE_MAX_VISIBLE, NOTICE_VISIBLE_MS, NoticeQueue } from '../../src/capabilities/noticeQueue';

describe('NoticeQueue', () => {
  let shown: string[];
  let hidden: string[];
  let queue: NoticeQueue;

  beforeEach(() => {
    vi.useFakeTimers();
    shown = [];
    hidden = [];
    queue = new NoticeQueue({
      maxVisible: NOTICE_MAX_VISIBLE,
      visibleMs: NOTICE_VISIBLE_MS,
      timers: {
        setTimeout: (callback, ms) => setTimeout(callback, ms),
        clearTimeout: (handle) => clearTimeout(handle as ReturnType<typeof setTimeout>),
      },
      onShow: (id) => shown.push(id),
      onHide: (id) => hidden.push(id),
    });
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('shows a notice for about five seconds and then hides it by itself', () => {
    queue.add('walk-around-ar');
    expect(shown).toEqual(['walk-around-ar']);

    vi.advanceTimersByTime(NOTICE_VISIBLE_MS - 1);
    expect(hidden).toEqual([]);

    vi.advanceTimersByTime(1);
    expect(hidden).toEqual(['walk-around-ar']);
    expect(queue.visibleIds()).toEqual([]);
  });

  it('closes a notice straight away when its X is pressed', () => {
    queue.add('camera');
    queue.dismiss('camera');

    expect(hidden).toEqual(['camera']);
    vi.advanceTimersByTime(NOTICE_VISIBLE_MS);
    expect(hidden).toEqual(['camera']);
  });

  it('shows at most two at once and queues the rest', () => {
    queue.add('walk-around-ar');
    queue.add('motion-sensors');
    queue.add('compass');

    expect(queue.visibleIds()).toEqual(['walk-around-ar', 'motion-sensors']);
    expect(queue.waitingIds()).toEqual(['compass']);

    queue.dismiss('walk-around-ar');
    expect(queue.visibleIds()).toEqual(['motion-sensors', 'compass']);
  });

  it('gives a queued notice its full five seconds once it appears', () => {
    queue.add('walk-around-ar');
    queue.add('motion-sensors');
    vi.advanceTimersByTime(3_000);
    queue.add('compass');

    vi.advanceTimersByTime(2_000);
    expect(queue.visibleIds()).toEqual(['compass']);

    vi.advanceTimersByTime(NOTICE_VISIBLE_MS - 1);
    expect(queue.visibleIds()).toEqual(['compass']);
    vi.advanceTimersByTime(1);
    expect(queue.visibleIds()).toEqual([]);
  });

  it('shows each capability once per visit, even if reported again', () => {
    queue.add('compass');
    vi.advanceTimersByTime(NOTICE_VISIBLE_MS);
    queue.add('compass');

    expect(shown).toEqual(['compass']);
  });

  it('drops a waiting notice that is dismissed before it appears', () => {
    queue.add('a');
    queue.add('b');
    queue.add('c');
    queue.dismiss('c');
    queue.dismiss('a');

    expect(shown).toEqual(['a', 'b']);
    expect(queue.waitingIds()).toEqual([]);
  });
});
