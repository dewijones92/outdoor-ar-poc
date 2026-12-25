import { WebRecordingPart, restoreCapture, type WebCapture } from '../brain';
import type { RecordedVideo } from './cameraVideo';

const DATABASE = 'outdoor-ar-diagnostics';
const HEADERS = 'headers';
const PARTS = 'parts';
const TAB_KEY = 'outdoor-ar.recording';
const STILL_RUNNING_MS = 15_000;
const GIVE_UP_AFTER = 3;

export interface RecordingHeader {
  readonly id: string;
  readonly savedAtMs: number;
  readonly facts: readonly string[];
}

type StoredPart =
  | {
      readonly kind: 'data';
      readonly startMs: number;
      readonly endMs: number;
      readonly frames: Float64Array;
      readonly readings: Float64Array;
      readonly eventTimes: Float64Array;
      readonly eventTexts: string[];
    }
  | { readonly kind: 'video'; readonly name: string; readonly bytes: ArrayBuffer };

export interface UnfinishedRecording {
  readonly capture: WebCapture;
  readonly videos: readonly RecordedVideo[];
}

export function isLeftBehind(header: RecordingHeader, thisTabsId: string | null, nowMs: number): boolean {
  return header.id === thisTabsId || nowMs - header.savedAtMs > STILL_RUNNING_MS;
}

function answer<T>(request: IDBRequest<T>): Promise<T> {
  return new Promise((resolve, reject) => {
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error);
  });
}

function finished(transaction: IDBTransaction): Promise<void> {
  return new Promise((resolve, reject) => {
    transaction.oncomplete = () => resolve();
    transaction.onerror = () => reject(transaction.error);
    transaction.onabort = () => reject(transaction.error);
  });
}

function partsOf(id: string): IDBKeyRange {
  return IDBKeyRange.bound([id], [id, []]);
}

export class RecordingStore {
  private database: Promise<IDBDatabase> | null = null;
  private queue: Promise<unknown> = Promise.resolve();
  private failures = 0;
  private current: { id: string; parts: number } | null = null;

  begin(facts: readonly string[]): void {
    const id = `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
    this.current = { id, parts: 0 };
    this.run('begin', async () => {
      this.failures = 0;
      await this.deleteLeftBehind();
      window.sessionStorage.setItem(TAB_KEY, id);
      await this.putHeader({ id, savedAtMs: Date.now(), facts });
    });
  }

  addData(part: WebRecordingPart, facts: readonly string[]): void {
    this.addPart(
      {
        kind: 'data',
        startMs: part.startMs,
        endMs: part.endMs,
        frames: part.frames,
        readings: part.readings,
        eventTimes: part.eventTimes,
        eventTexts: [...part.eventTexts],
      },
      facts,
    );
  }

  addVideo(chunk: Blob, name: string, facts: readonly string[]): void {
    const id = this.current?.id;
    this.write('video', async () => {
      const bytes = await chunk.arrayBuffer();
      if (id !== undefined && this.current?.id === id) {
        await this.writePart(id, this.current.parts++, { kind: 'video', name, bytes }, facts);
      }
    });
  }

  async findLeftBehind(): Promise<UnfinishedRecording | null> {
    const header = await this.run('find', async () => (await this.leftBehind())[0] ?? null);
    if (!header) return null;
    const stored = await this.run('read', async () => {
      const database = await this.open();
      const request = database.transaction(PARTS).objectStore(PARTS).getAll(partsOf(header.id));
      return answer(request as IDBRequest<StoredPart[]>);
    });
    if (!stored) return null;
    const parts: WebRecordingPart[] = [];
    const videoChunks = new Map<string, ArrayBuffer[]>();
    for (const part of stored) {
      if (part.kind === 'video') videoChunks.set(part.name, [...(videoChunks.get(part.name) ?? []), part.bytes]);
      else {
        parts.push(
          new WebRecordingPart(
            part.startMs,
            part.endMs,
            part.frames,
            part.readings,
            part.eventTimes,
            part.eventTexts,
          ),
        );
      }
    }
    const capture = restoreCapture(parts, [...header.facts]);
    console.info(
      `dewidebug [diagnostics] unfinished recording id=${header.id} parts=${parts.length} ` +
        `videos=${videoChunks.size} usable=${capture != null}`,
    );
    if (!capture) {
      this.forget();
      return null;
    }
    const videos = await Promise.all(
      [...videoChunks].map(async ([name, chunks]) => ({
        name,
        bytes: new Uint8Array(await new Blob(chunks).arrayBuffer()),
      })),
    );
    return { capture, videos };
  }

  forget(): void {
    const id = this.current?.id;
    this.current = null;
    this.run('forget', async () => {
      if (id !== undefined) await this.delete(id);
      await this.deleteLeftBehind();
    });
  }

  private addPart(part: StoredPart, facts: readonly string[]): void {
    const current = this.current;
    if (!current) return;
    const index = current.parts++;
    this.write('data', () => this.writePart(current.id, index, part, facts));
  }

  private async writePart(id: string, index: number, part: StoredPart, facts: readonly string[]): Promise<void> {
    const database = await this.open();
    const transaction = database.transaction([HEADERS, PARTS], 'readwrite');
    const done = finished(transaction);
    transaction.objectStore(PARTS).put(part, [id, index]);
    transaction.objectStore(HEADERS).put({ id, savedAtMs: Date.now(), facts } satisfies RecordingHeader);
    await done;
  }

  private async putHeader(header: RecordingHeader): Promise<void> {
    const database = await this.open();
    const transaction = database.transaction(HEADERS, 'readwrite');
    const done = finished(transaction);
    transaction.objectStore(HEADERS).put(header);
    await done;
  }

  private async leftBehind(): Promise<RecordingHeader[]> {
    const database = await this.open();
    const request = database.transaction(HEADERS).objectStore(HEADERS).getAll();
    const headers = await answer(request as IDBRequest<RecordingHeader[]>);
    const thisTabsId = window.sessionStorage.getItem(TAB_KEY);
    return headers
      .filter((header) => header.id !== this.current?.id && isLeftBehind(header, thisTabsId, Date.now()))
      .sort((a, b) => b.savedAtMs - a.savedAtMs);
  }

  private async deleteLeftBehind(): Promise<void> {
    for (const header of await this.leftBehind()) await this.delete(header.id);
  }

  private async delete(id: string): Promise<void> {
    const database = await this.open();
    const transaction = database.transaction([HEADERS, PARTS], 'readwrite');
    const done = finished(transaction);
    transaction.objectStore(HEADERS).delete(id);
    transaction.objectStore(PARTS).delete(partsOf(id));
    await done;
  }

  private open(): Promise<IDBDatabase> {
    this.database ??= new Promise<IDBDatabase>((resolve, reject) => {
      const request = window.indexedDB.open(DATABASE, 1);
      request.onupgradeneeded = () => {
        request.result.createObjectStore(HEADERS, { keyPath: 'id' });
        request.result.createObjectStore(PARTS);
      };
      request.onsuccess = () => resolve(request.result);
      request.onerror = () => reject(request.error);
    });
    return this.database;
  }

  private write(what: string, work: () => Promise<void>): void {
    void this.run(what, async () => {
      if (this.failures < GIVE_UP_AFTER) await work();
    });
  }

  private run<T>(what: string, work: () => Promise<T>): Promise<T | null> {
    const result = this.queue.then(work).catch((error: unknown) => {
      this.failures++;
      this.database = null;
      console.warn(
        `dewidebug [diagnostics] storage ${what} failed; the recording goes on in memory failures=${this.failures}`,
        error,
      );
      return null;
    });
    this.queue = result;
    return result;
  }
}
