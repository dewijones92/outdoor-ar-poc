import { afterEach, describe, expect, it, vi } from 'vitest';
import { EngineFiles } from '../../src/walk/eighthWall/engineFiles';

const BUILD = {
  version: '1.0.0',
  folder: 'engine/8thwall-1.0.0/',
  cachePrefix: 'test-engine-',
  files: [
    { name: 'xr.js', bytes: 4 },
    { name: 'xr-slam.js', bytes: 6 },
  ],
};
const APP = 'https://example.test/app/';

class FakeCaches {
  readonly kept = new Map<string, Map<string, Response>>();

  asStorage(): CacheStorage {
    return {
      open: async (name: string) => {
        const files = this.kept.get(name) ?? new Map<string, Response>();
        this.kept.set(name, files);
        return {
          match: async (url: string) => files.get(url),
          put: async (url: string, response: Response) => void files.set(url, response),
        };
      },
      keys: async () => [...this.kept.keys()],
      delete: async (name: string) => this.kept.delete(name),
    } as unknown as CacheStorage;
  }
}

function serve(body: (url: string) => Response) {
  const fetched = vi.fn(async (url: string, _options: RequestInit) => body(url));
  vi.stubGlobal('fetch', fetched);
  return fetched;
}

function script(url: string): Response {
  return new Response(url.endsWith('xr.js') ? 'four' : 'sixsix', { headers: { 'Content-Type': 'text/javascript' } });
}

const nobodyStops = () => new AbortController().signal;

describe('the files of the walk-around engine', () => {
  afterEach(() => vi.unstubAllGlobals());

  it('are downloaded once, counted, and kept for later under a name with the version', async () => {
    const caches = new FakeCaches();
    const files = new EngineFiles(BUILD, APP, caches.asStorage());
    const fetched = serve(script);
    const progress = vi.fn();

    await files.download(progress, nobodyStops());
    await files.download(progress, nobodyStops());

    expect(fetched.mock.calls.map(([url]) => url)).toEqual([
      'https://example.test/app/engine/8thwall-1.0.0/xr.js',
      'https://example.test/app/engine/8thwall-1.0.0/xr-slam.js',
    ]);
    expect(files.scriptUrl).toBe('https://example.test/app/engine/8thwall-1.0.0/xr.js');
    expect(progress.mock.calls).toEqual([
      [0, 10],
      [4, 10],
      [4, 10],
      [10, 10],
    ]);
    expect([...caches.kept.keys()]).toEqual(['test-engine-1.0.0']);
  });

  it('are not kept when the server answers with a web page or an error', async () => {
    const caches = new FakeCaches();
    const files = new EngineFiles(BUILD, APP, caches.asStorage());

    serve(() => new Response('<html>', { headers: { 'Content-Type': 'text/html' } }));
    await expect(files.download(() => {}, nobodyStops())).rejects.toThrow('No script');
    serve(() => new Response('gone', { status: 404, headers: { 'Content-Type': 'text/javascript' } }));
    await expect(files.download(() => {}, nobodyStops())).rejects.toThrow('status=404');

    expect(caches.kept.get('test-engine-1.0.0')?.size).toBe(0);
  });

  it('stop downloading when the person stops', async () => {
    const files = new EngineFiles(BUILD, APP, undefined);
    const stop = new AbortController();
    const fetched = vi.fn(
      (_url: string, { signal }: { signal: AbortSignal }) =>
        new Promise((_resolve, reject) => signal.addEventListener('abort', () => reject(new Error('stopped')))),
    );
    vi.stubGlobal('fetch', fetched);

    const downloading = files.download(() => {}, stop.signal);
    const outcome = expect(downloading).rejects.toThrow('stopped');
    await vi.waitFor(() => expect(fetched).toHaveBeenCalled());
    stop.abort();

    await outcome;
  });

  it('are deleted when the version is old or the experiment is off, and nothing else is', async () => {
    const caches = new FakeCaches();
    const files = new EngineFiles(BUILD, APP, caches.asStorage());
    for (const name of ['test-engine-0.9.0', 'test-engine-1.0.0', 'the-app']) caches.kept.set(name, new Map());

    await files.forgetOldVersions();
    expect([...caches.kept.keys()]).toEqual(['test-engine-1.0.0', 'the-app']);
    await files.forgetAll();
    expect([...caches.kept.keys()]).toEqual(['the-app']);
  });

  it('still arrive in a browser that cannot keep them', async () => {
    const files = new EngineFiles(BUILD, APP, {
      open: () => Promise.reject(new Error('private window')),
      keys: () => Promise.reject(new Error('private window')),
    } as unknown as CacheStorage);
    const fetched = serve(script);

    await files.download(() => {}, nobodyStops());
    await files.forgetAll();

    expect(fetched).toHaveBeenCalledTimes(2);
  });
});
