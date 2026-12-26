import type { EngineBuild } from './engineBuild';

const STALLED_AFTER_MS = 30_000;

export type DownloadProgress = (doneBytes: number, allBytes: number) => void;

export class EngineFiles {
  readonly scriptUrl: string;
  readonly allBytes: number;
  private readonly cacheName: string;

  constructor(
    private readonly build: EngineBuild,
    private readonly appUrl: string,
    private readonly stores: CacheStorage | undefined,
  ) {
    this.scriptUrl = this.urlOf(build.files[0].name);
    this.allBytes = build.files.reduce((total, file) => total + file.bytes, 0);
    this.cacheName = `${build.cachePrefix}${build.version}`;
  }

  get version(): string {
    return this.build.version;
  }

  async download(progress: DownloadProgress, abandoned: AbortSignal): Promise<void> {
    const cache = await this.openCache();
    let doneBefore = 0;
    for (const { name, bytes } of this.build.files) {
      const url = this.urlOf(name);
      if (!(await cache?.match(url))) {
        progress(doneBefore, this.allBytes);
        const script = await fetchScript(url, abandoned, (done) => progress(doneBefore + done, this.allBytes));
        await keep(cache, url, script);
        console.info(`dewidebug [walk] engine file downloaded name=${name} bytes=${script.size}`);
      }
      doneBefore += bytes;
    }
  }

  async forgetAll(): Promise<void> {
    await this.forget(() => true);
  }

  async forgetOldVersions(): Promise<void> {
    await this.forget((name) => name !== this.cacheName);
  }

  private urlOf(name: string): string {
    return new URL(`${this.build.folder}${name}`, this.appUrl).href;
  }

  private async openCache(): Promise<Cache | null> {
    try {
      return (await this.stores?.open(this.cacheName)) ?? null;
    } catch (error) {
      console.warn('dewidebug [walk] this browser keeps no engine files', error);
      return null;
    }
  }

  private async forget(isUnwanted: (name: string) => boolean): Promise<void> {
    if (!this.stores) return;
    try {
      const names = (await this.stores.keys()).filter((name) => name.startsWith(this.build.cachePrefix));
      const unwanted = names.filter(isUnwanted);
      await Promise.all(unwanted.map((name) => this.stores?.delete(name)));
      if (unwanted.length > 0) console.info(`dewidebug [walk] engine files deleted caches=${unwanted.join(',')}`);
    } catch (error) {
      console.warn('dewidebug [walk] could not delete the engine files', error);
    }
  }
}

async function keep(cache: Cache | null, url: string, script: Blob): Promise<void> {
  try {
    await cache?.put(url, new Response(script, { headers: { 'Content-Type': 'text/javascript' } }));
  } catch (error) {
    console.warn('dewidebug [walk] could not keep an engine file for later', error);
  }
}

async function fetchScript(url: string, abandoned: AbortSignal, progress: (done: number) => void): Promise<Blob> {
  const request = new AbortController();
  const giveUp = () => request.abort();
  let stalled = setTimeout(giveUp, STALLED_AFTER_MS);
  if (abandoned.aborted) giveUp();
  abandoned.addEventListener('abort', giveUp);
  try {
    const response = await fetch(url, { signal: request.signal });
    const type = response.headers.get('Content-Type') ?? '';
    // Some servers answer a missing file with a web page and "all is well".
    if (!response.ok || !type.includes('javascript') || !response.body) {
      throw new Error(`No script at ${url} status=${response.status} type=${type}`);
    }
    const pieces: BlobPart[] = [];
    const reader = response.body.getReader();
    let done = 0;
    for (let piece = await reader.read(); !piece.done; piece = await reader.read()) {
      clearTimeout(stalled);
      stalled = setTimeout(giveUp, STALLED_AFTER_MS);
      pieces.push(piece.value);
      done += piece.value.length;
      progress(done);
    }
    return new Blob(pieces);
  } finally {
    clearTimeout(stalled);
    abandoned.removeEventListener('abort', giveUp);
  }
}
