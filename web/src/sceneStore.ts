import type { WebSceneFile } from './brain';

export const SCENE_KEY_PREFIX = 'outdoor-ar.scene.';

export interface KeyValueStorage {
  readonly length: number;
  key(index: number): string | null;
  getItem(key: string): string | null;
  setItem(key: string, value: string): void;
  removeItem(key: string): void;
}

export interface StoredScene {
  readonly id: string;
  readonly json: string;
}

export type SaveResult =
  | { readonly kind: 'saved' }
  | { readonly kind: 'conflict'; readonly stored: string | null }
  | { readonly kind: 'failed'; readonly error: unknown };

export type RemoveResult =
  | { readonly kind: 'removed' }
  | { readonly kind: 'changed'; readonly stored: string | null }
  | { readonly kind: 'failed'; readonly error: unknown };

export class SceneStore {
  constructor(private readonly storage: KeyValueStorage) {}

  loadAll(): StoredScene[] {
    const scenes: StoredScene[] = [];
    for (let index = 0; index < this.storage.length; index++) {
      const key = this.storage.key(index);
      if (!key?.startsWith(SCENE_KEY_PREFIX)) continue;
      const json = this.storage.getItem(key);
      if (json) scenes.push({ id: key.slice(SCENE_KEY_PREFIX.length), json });
    }
    return scenes;
  }

  saveIfUnchanged(file: WebSceneFile, expectedJson: string | null): SaveResult {
    const key = SCENE_KEY_PREFIX + file.id;
    try {
      const stored = this.storage.getItem(key);
      if (stored === file.json) return { kind: 'saved' };
      if (stored !== expectedJson) {
        console.warn(
          `[scenes] save rejected id=${file.id} stored=${stored === null ? 'deleted' : 'changed'} ` +
            `expected=${expectedJson === null ? 'none' : 'previous'}`,
        );
        return { kind: 'conflict', stored };
      }
      this.storage.setItem(key, file.json);
      return { kind: 'saved' };
    } catch (error) {
      console.error(`[scenes] save failed id=${file.id} bytes=${file.json.length}`, error);
      return { kind: 'failed', error };
    }
  }

  remove(id: string): boolean {
    try {
      this.storage.removeItem(SCENE_KEY_PREFIX + id);
      return true;
    } catch (error) {
      console.error(`[scenes] remove failed id=${id}`, error);
      return false;
    }
  }

  removeIfUnchanged(id: string, expectedJson: string | null): RemoveResult {
    const key = SCENE_KEY_PREFIX + id;
    try {
      const stored = this.storage.getItem(key);
      if (stored !== expectedJson) {
        console.warn(
          `[scenes] remove rejected id=${id} stored=${stored === null ? 'deleted' : 'changed'} ` +
            `expected=${expectedJson === null ? 'none' : 'previous'}`,
        );
        return { kind: 'changed', stored };
      }
      this.storage.removeItem(key);
      return { kind: 'removed' };
    } catch (error) {
      console.error(`[scenes] remove failed id=${id}`, error);
      return { kind: 'failed', error };
    }
  }
}
