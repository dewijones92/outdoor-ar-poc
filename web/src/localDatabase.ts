import { errorName } from './errorName';

export function answer<T>(request: IDBRequest<T>): Promise<T> {
  return new Promise((resolve, reject) => {
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error);
  });
}

export function finished(transaction: IDBTransaction): Promise<void> {
  return new Promise((resolve, reject) => {
    transaction.oncomplete = () => resolve();
    transaction.onerror = () => reject(transaction.error);
    transaction.onabort = () => reject(transaction.error);
  });
}

export class LocalDatabase {
  private connection: Promise<IDBDatabase> | null = null;

  constructor(
    private readonly name: string,
    private readonly create: (database: IDBDatabase) => void,
    private readonly factory: () => IDBFactory = () => window.indexedDB,
  ) {}

  open(): Promise<IDBDatabase> {
    if (this.connection) return this.connection;
    const opening = new Promise<IDBDatabase>((resolve, reject) => {
      const request = this.factory().open(this.name, 1);
      request.onupgradeneeded = () => this.create(request.result);
      request.onsuccess = () => {
        request.result.onclose = () => {
          if (this.connection === opening) this.connection = null;
        };
        resolve(request.result);
      };
      request.onerror = () => reject(request.error);
    });
    this.connection = opening;
    return opening;
  }

  forget(): void {
    this.connection = null;
  }

  // Safari on iPhone closes a connection while the app is in the background and only says so on the next use.
  async use<T>(work: (database: IDBDatabase) => Promise<T>): Promise<T> {
    try {
      return await work(await this.open());
    } catch (error) {
      console.info(`dewidebug [storage] opening ${this.name} again after ${errorName(error)}`);
      this.forget();
      return work(await this.open());
    }
  }
}
