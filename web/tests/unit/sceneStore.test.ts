import { describe, expect, it } from 'vitest';
import { SceneStore, type KeyValueStorage } from '../../src/sceneStore';

class MemoryStorage implements KeyValueStorage {
  private readonly values = new Map<string, string>();

  get length(): number {
    return this.values.size;
  }

  key(index: number): string | null {
    return [...this.values.keys()][index] ?? null;
  }

  getItem(key: string): string | null {
    return this.values.get(key) ?? null;
  }

  setItem(key: string, value: string): void {
    this.values.set(key, value);
  }

  removeItem(key: string): void {
    this.values.delete(key);
  }
}

describe('SceneStore', () => {
  it('keeps scenes under their own prefix and ignores other keys', () => {
    const storage = new MemoryStorage();
    storage.setItem('something-else', '{}');
    const store = new SceneStore(storage);

    store.save({ id: 'scene_1', json: '{"id":"scene_1"}' } as never);
    store.save({ id: 'scene_2', json: '{"id":"scene_2"}' } as never);
    store.remove('scene_1');

    expect(store.loadAll()).toEqual(['{"id":"scene_2"}']);
    expect(storage.getItem('outdoor-ar.scene.scene_2')).toBe('{"id":"scene_2"}');
  });
});
