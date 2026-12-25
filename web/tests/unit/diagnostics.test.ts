import { afterEach, describe as group, expect, it, vi } from 'vitest';
import { WebDiagnostics } from '../../src/brain';
import { chooseVideoType, videoFileName } from '../../src/diagnostics/cameraVideo';
import { describe, tapConsole, type TappableConsole } from '../../src/diagnostics/consoleTap';
import { PreparedCapture } from '../../src/diagnostics/preparedCapture';
import { RecordingStore, isLeftBehind } from '../../src/diagnostics/recordingStore';
import { shareOrSave } from '../../src/diagnostics/sendFile';

const NOW = Date.UTC(2026, 11, 25, 10, 30, 8);

function zipFile(): File {
  return new File(['x'], 'capture.zip', { type: 'application/zip' });
}

group('sending a recording', () => {
  it('saves the file when the browser cannot share a zip', async () => {
    const save = vi.fn();
    const share = vi.fn();
    const file = zipFile();

    expect(await shareOrSave(file, { canShare: () => false, share }, save)).toBe('saved-instead');
    expect(await shareOrSave(file, {}, save)).toBe('saved-instead');
    expect(share).not.toHaveBeenCalled();
    expect(save).toHaveBeenCalledTimes(2);
    expect(save).toHaveBeenCalledWith(file);
  });

  it('treats a cancelled share as a choice, not a failure', async () => {
    const save = vi.fn();
    const share = () => Promise.reject(new DOMException('no', 'AbortError'));

    expect(await shareOrSave(zipFile(), { canShare: () => true, share }, save)).toBe('cancelled');
    expect(save).not.toHaveBeenCalled();
  });

  it('shares when it can and saves when sharing is refused', async () => {
    const save = vi.fn();
    const refused = () => Promise.reject(new DOMException('no', 'NotAllowedError'));

    expect(await shareOrSave(zipFile(), { canShare: () => true, share: () => Promise.resolve() }, save)).toBe('shared');
    expect(save).not.toHaveBeenCalled();
    expect(await shareOrSave(zipFile(), { canShare: () => true, share: refused }, save)).toBe('saved-instead');
    expect(save).toHaveBeenCalledTimes(1);
  });
});

group('the camera video type', () => {
  it('prefers mp4 on Safari and webm elsewhere, and takes what is supported', () => {
    expect(chooseVideoType(true, () => true)).toBe('video/mp4;codecs=avc1');
    expect(chooseVideoType(false, () => true)).toBe('video/webm;codecs=vp8');
    expect(chooseVideoType(false, (type) => type === 'video/mp4')).toBe('video/mp4');
    expect(chooseVideoType(true, () => false)).toBeNull();
    expect(videoFileName('video/mp4;codecs=avc1', 1)).toBe('camera.mp4');
    expect(videoFileName('video/webm', 1)).toBe('camera.webm');
    expect(videoFileName('video/webm', 2)).toBe('camera-2.webm');
  });
});

group('the console tap', () => {
  it('passes every line on, notes it once and never throws into the caller', () => {
    const printed: string[] = [];
    const target: TappableConsole = {
      log: (...args) => printed.push(args.map(describe).join(' ')),
      info: (...args) => printed.push(args.map(describe).join(' ')),
      warn: (...args) => printed.push(args.map(describe).join(' ')),
      error: (...args) => printed.push(args.map(describe).join(' ')),
    };
    const noted: string[] = [];
    tapConsole(target, (level, text) => {
      noted.push(`${level}:${text}`);
      target.info('logged from inside the sink');
      if (text === 'boom') throw new Error('sink broke');
    });

    target.info('hello', 7);
    expect(() => target.warn('boom')).not.toThrow();

    expect(noted).toEqual(['info:hello 7', 'warn:boom']);
    expect(printed[0]).toBe('hello 7');
  });
});

group('an unfinished recording', () => {
  const header = { id: 'a', savedAtMs: 100_000, facts: [] };

  it('is offered to the tab that made it at once, and to others only when it has gone quiet', () => {
    expect(isLeftBehind(header, 'a', 100_001)).toBe(true);
    expect(isLeftBehind(header, 'b', 110_000)).toBe(false);
    expect(isLeftBehind(header, null, 120_000)).toBe(true);
  });
});

group('a phone that refuses to store anything', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('stops saving parts after three failures, but still deletes, and tries again for a new recording', async () => {
    const open = vi.fn(() => {
      const request = { error: new Error('refused'), onerror: () => {} };
      queueMicrotask(() => request.onerror());
      return request;
    });
    vi.stubGlobal('window', { indexedDB: { open }, sessionStorage: { getItem: () => null, setItem: () => {} } });
    const store = new RecordingStore();
    const savePart = () => store.addVideo(new Blob(['x']), 'camera.webm', []);

    store.begin([]);
    for (let part = 0; part < 5; part++) savePart();
    await store.findLeftBehind();
    expect(open).toHaveBeenCalledTimes(4);

    store.forget();
    await store.findLeftBehind();
    expect(open).toHaveBeenCalledTimes(6);

    store.begin([]);
    savePart();
    await store.findLeftBehind();
    expect(open).toHaveBeenCalledTimes(9);
  });
});

group('the packed file', () => {
  it('is a zip that starts with the metadata and carries every video as it is', async () => {
    const diagnostics = new WebDiagnostics('0.1.0', 'abc1234', '2026-12-25T10:00:00Z');
    diagnostics.start(0);
    diagnostics.event(5, 'button', 'new-scene');
    const capture = diagnostics.stop(10);
    if (!capture) throw new Error('No capture');
    const videos = [
      { name: 'camera.webm', bytes: new Uint8Array([1, 2, 3, 250]) },
      { name: 'camera-2.webm', bytes: new Uint8Array([4, 5]) },
    ];

    const file = new PreparedCapture(capture, videos, () => NOW).file('It jumped');
    const bytes = new Uint8Array(await file.arrayBuffer());
    const text = new TextDecoder('latin1').decode(bytes);

    expect(file.name).toBe('capture_20261225_103008_abc1234.zip');
    expect(file.type).toBe('application/zip');
    expect([...bytes.slice(0, 4)]).toEqual([0x50, 0x4b, 3, 4]);
    expect(text.indexOf('capture_metadata.json')).toBe(30);
    for (const name of ['telemetry.csv', 'sensor_trace.json', 'motion.csv', 'events.jsonl', 'camera.webm']) {
      expect(text).toContain(name);
    }
    expect(text).toContain('"userNote": "It jumped"');
    expect(text).toContain('"cameraVideo": "camera.webm, camera-2.webm"');
    expect(text).toContain('camera.webm\u0001\u0002\u0003\u00fa');
    expect(text).toContain('camera-2.webm\u0004\u0005');
  });
});
