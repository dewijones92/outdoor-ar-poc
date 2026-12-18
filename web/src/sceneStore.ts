import type { WebSceneFile } from './brain';

const PREFIX = 'outdoor-ar.scene.';

export interface KeyValueStorage {
  readonly length: number;
  key(index: number): string | null;
  getItem(key: string): string | null;
  setItem(key: string, value: string): void;
  removeItem(key: string): void;
}

export class SceneStore {
  constructor(private readonly storage: KeyValueStorage) {}

  loadAll(): string[] {
    const files: string[] = [];
    for (let index = 0; index < this.storage.length; index++) {
      const key = this.storage.key(index);
      if (!key?.startsWith(PREFIX)) continue;
      const json = this.storage.getItem(key);
      if (json) files.push(json);
    }
    return files;
  }

  save(file: WebSceneFile): void {
    try {
      this.storage.setItem(PREFIX + file.id, file.json);
    } catch (error) {
      console.error(`[scenes] save failed id=${file.id} bytes=${file.json.length}`, error);
      throw error;
    }
  }

  remove(id: string): void {
    this.storage.removeItem(PREFIX + id);
  }
}
