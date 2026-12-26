import { describe, expect, it, vi } from 'vitest';
import { followPicture } from '../../src/camera';
import { buzz } from '../../src/haptics';
import { isAppleSafari, isAppleTouchDevice } from '../../src/install';
import { askToKeepStorage } from '../../src/keepStorage';
import { ScreenAwake, type AwakeHandle } from '../../src/wakeLock';

function awakeHandle() {
  const listeners: Array<() => void> = [];
  const handle = {
    release: vi.fn(() => Promise.resolve()),
    addEventListener: (_type: 'release', listener: () => void) => {
      listeners.push(listener);
    },
  } satisfies AwakeHandle;
  return { handle, dropByBrowser: () => listeners.forEach((listener) => listener()) };
}

describe('keeping the screen on', () => {
  it('asks again when the page comes back', async () => {
    const first = awakeHandle();
    const second = awakeHandle();
    const request = vi.fn().mockResolvedValueOnce(first.handle).mockResolvedValueOnce(second.handle);
    const awake = new ScreenAwake({ request });

    await awake.keep();
    first.dropByBrowser();
    await awake.letGo();
    await awake.keep();
    await awake.letGo();

    expect(request).toHaveBeenCalledTimes(2);
    expect(first.handle.release).not.toHaveBeenCalled();
    expect(second.handle.release).toHaveBeenCalledTimes(1);
  });

  it('lets go of a lock that arrives after the page was hidden', async () => {
    const late = awakeHandle();
    const awake = new ScreenAwake({ request: () => Promise.resolve(late.handle) });

    const asked = awake.keep();
    await awake.letGo();
    await asked;

    expect(late.handle.release).toHaveBeenCalledTimes(1);
  });

  it('does no harm where it is missing or refused', async () => {
    await new ScreenAwake(undefined).keep();
    await new ScreenAwake({ request: () => Promise.reject(new Error('low battery')) }).keep();
  });
});

describe('the short buzz', () => {
  it('answers an edit, stays quiet for anything else and where phones cannot buzz', () => {
    const vibrate = vi.fn(() => true);

    buzz('placed', { vibrate });
    buzz('none', { vibrate });
    buzz('lens-point', { vibrate });
    buzz('deleted', {});

    expect(vibrate).toHaveBeenCalledTimes(1);
  });
});

describe('asking the browser to keep scenes', () => {
  it('never throws, whatever the browser says', async () => {
    const persist = vi.fn(() => Promise.resolve(false));

    await askToKeepStorage({ persist });
    await askToKeepStorage(undefined);
    await askToKeepStorage({ persist: () => Promise.reject(new Error('no')) });

    expect(persist).toHaveBeenCalledTimes(1);
  });
});

describe('spotting Safari on an iPhone or iPad', () => {
  const safari = 'Version/18.6 Mobile/15E148 Safari/604.1';

  it('knows iPhones and iPads, and leaves other browsers and computers alone', () => {
    expect(isAppleSafari(`Mozilla/5.0 (iPhone; CPU iPhone OS 18_6 like Mac OS X) ${safari}`, 5)).toBe(true);
    expect(isAppleSafari(`Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) ${safari}`, 5)).toBe(true);
    expect(isAppleSafari(`Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) ${safari}`, 0)).toBe(false);
    expect(isAppleSafari('Mozilla/5.0 (iPhone; CPU iPhone OS 18_6) CriOS/140.0 Mobile Safari/604.1', 5)).toBe(false);
    expect(isAppleSafari('Mozilla/5.0 (Linux; Android 16; Pixel 7) Chrome/140.0 Mobile Safari/537.36', 5)).toBe(false);
  });
});

describe('spotting an iPhone or iPad in any browser', () => {
  it('also knows the app on the home screen, which leaves the word Safari out', () => {
    const homeScreen = 'AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148';
    expect(isAppleTouchDevice(`Mozilla/5.0 (iPhone; CPU iPhone OS 18_6 like Mac OS X) ${homeScreen}`, 5)).toBe(true);
    expect(isAppleTouchDevice(`Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) ${homeScreen}`, 5)).toBe(true);
    expect(isAppleTouchDevice(`Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) ${homeScreen}`, 0)).toBe(false);
    expect(isAppleTouchDevice('Mozilla/5.0 (Linux; Android 16; Pixel 7) Chrome/140.0 Mobile', 5)).toBe(false);
  });
});

describe('following the camera picture', () => {
  it('passes on when each picture was taken, and says when that is not known', () => {
    const waiting: VideoFrameRequestCallback[] = [];
    const cancel = vi.fn();
    const video = {
      videoWidth: 1080,
      videoHeight: 1920,
      requestVideoFrameCallback: (callback: VideoFrameRequestCallback) => waiting.push(callback),
      cancelVideoFrameCallback: cancel,
    } as unknown as HTMLVideoElement;
    const follower = { started: vi.fn(), shown: vi.fn() };

    const stop = followPicture(video, follower);
    waiting[0](100, { captureTime: 55 } as VideoFrameCallbackMetadata);
    waiting[1](133, {} as VideoFrameCallbackMetadata);
    stop();

    expect(follower.started).toHaveBeenCalledWith(1080, 1920);
    expect(follower.shown.mock.calls).toEqual([
      [1080, 1920, 55, 100],
      [1080, 1920, Number.NaN, 133],
    ]);
    expect(cancel).toHaveBeenCalledWith(3);
  });

  it('still learns the size from a browser that does not announce pictures', () => {
    const listeners = new Map<string, () => void>();
    const video = {
      videoWidth: 640,
      videoHeight: 480,
      addEventListener: (type: string, listener: () => void) => listeners.set(type, listener),
      removeEventListener: (type: string) => listeners.delete(type),
    } as unknown as HTMLVideoElement;
    const follower = { started: vi.fn(), shown: vi.fn() };

    const stop = followPicture(video, follower);
    listeners.get('resize')?.();
    stop();

    expect(follower.started).toHaveBeenCalledTimes(2);
    expect(listeners.size).toBe(0);
  });
});
