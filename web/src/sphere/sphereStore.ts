import { errorName } from '../errorName';
import { LocalDatabase, answer, finished } from '../localDatabase';

const DATABASE = 'outdoor-ar-360-picture';
const STORE = 'chosen';
const PICTURE = 'picture';
const SETTINGS = 'settings';

interface StoredPicture {
  readonly bytes: ArrayBuffer;
  readonly type: string;
}

interface StoredSettings {
  readonly opacityPercent: number;
}

export class SphereStore {
  private queue: Promise<unknown> = Promise.resolve();

  constructor(
    private readonly database = new LocalDatabase(DATABASE, (created) => {
      created.createObjectStore(STORE);
    }),
  ) {}

  async findOpacity(): Promise<number | null> {
    try {
      return await this.inTurn(async () => (await this.get<StoredSettings>(SETTINGS))?.opacityPercent ?? null);
    } catch (error) {
      this.note('looking for a kept picture', error);
      return null;
    }
  }

  read(): Promise<Blob | null> {
    return this.inTurn(async () => {
      const stored = await this.get<StoredPicture>(PICTURE);
      return stored ? new Blob([stored.bytes], { type: stored.type }) : null;
    });
  }

  keep(picture: Blob, opacityPercent: number): Promise<boolean> {
    return this.worked('keeping a picture', async () => {
      const bytes = await picture.arrayBuffer();
      try {
        await this.write((store) => {
          store.put({ bytes, type: picture.type } satisfies StoredPicture, PICTURE);
          store.put({ opacityPercent } satisfies StoredSettings, SETTINGS);
        });
      } catch (error) {
        await this.clear().catch(() => undefined);
        throw error;
      }
    });
  }

  saveOpacity(opacityPercent: number): Promise<boolean> {
    return this.worked('keeping the opacity', async () => {
      if (!(await this.get<StoredSettings>(SETTINGS))) return;
      await this.write((store) => store.put({ opacityPercent } satisfies StoredSettings, SETTINGS));
    });
  }

  forget(): Promise<boolean> {
    return this.worked('deleting a picture', () => this.clear());
  }

  private clear(): Promise<void> {
    return this.write((store) => store.clear());
  }

  private get<T>(key: string): Promise<T | undefined> {
    return this.database.use((database) => {
      const request = database.transaction(STORE).objectStore(STORE).get(key);
      return answer(request as IDBRequest<T | undefined>);
    });
  }

  private write(change: (store: IDBObjectStore) => void): Promise<void> {
    return this.database.use((database) => {
      const transaction = database.transaction(STORE, 'readwrite');
      const done = finished(transaction);
      change(transaction.objectStore(STORE));
      return done;
    });
  }

  private async worked(what: string, work: () => Promise<void>): Promise<boolean> {
    try {
      await this.inTurn(work);
      return true;
    } catch (error) {
      this.note(what, error);
      return false;
    }
  }

  private inTurn<T>(work: () => Promise<T>): Promise<T> {
    const result = this.queue.then(work);
    this.queue = result.catch(() => undefined);
    return result;
  }

  private note(what: string, error: unknown): void {
    console.warn(`dewidebug [sphere] ${what} failed reason=${errorName(error)}`);
  }
}
