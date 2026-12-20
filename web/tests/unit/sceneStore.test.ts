import { describe, expect, it } from 'vitest';
import { SceneStore, type KeyValueStorage } from '../../src/sceneStore';

class MemoryStorage implements KeyValueStorage {
  private readonly values = new Map<string, string>();
  refuseWrites = false;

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
    if (this.refuseWrites) throw new DOMException('full', 'QuotaExceededError');
    this.values.set(key, value);
  }

  removeItem(key: string): void {
    if (this.refuseWrites) throw new DOMException('full', 'QuotaExceededError');
    this.values.delete(key);
  }
}

function file(id: string, json: string) {
  return { id, json } as never;
}

describe('SceneStore', () => {
  it('keeps scenes under their own prefix and ignores other keys', () => {
    const storage = new MemoryStorage();
    storage.setItem('something-else', '{}');
    const store = new SceneStore(storage);

    expect(store.saveIfUnchanged(file('scene_1', '{"id":"scene_1"}'), null)).toEqual({ kind: 'saved' });
    expect(store.saveIfUnchanged(file('scene_2', '{"id":"scene_2"}'), null)).toEqual({ kind: 'saved' });
    expect(store.remove('scene_1')).toBe(true);

    expect(store.loadAll()).toEqual([{ id: 'scene_2', json: '{"id":"scene_2"}' }]);
    expect(storage.getItem('outdoor-ar.scene.scene_2')).toBe('{"id":"scene_2"}');
  });

  it('replaces a record only when it is still the revision the editor started from', () => {
    const storage = new MemoryStorage();
    const store = new SceneStore(storage);
    store.saveIfUnchanged(file('scene_1', 'v1'), null);

    expect(store.saveIfUnchanged(file('scene_1', 'v2'), 'v1')).toEqual({ kind: 'saved' });
    expect(store.saveIfUnchanged(file('scene_1', 'stale'), 'v1')).toEqual({ kind: 'conflict', stored: 'v2' });
    expect(storage.getItem('outdoor-ar.scene.scene_1')).toBe('v2');
  });

  it('does not bring back a record another tab deleted', () => {
    const storage = new MemoryStorage();
    const store = new SceneStore(storage);
    store.saveIfUnchanged(file('scene_1', 'v1'), null);
    store.remove('scene_1');

    expect(store.saveIfUnchanged(file('scene_1', 'v2'), 'v1')).toEqual({ kind: 'conflict', stored: null });
    expect(store.loadAll()).toEqual([]);
  });

  it('reports a refused write instead of throwing', () => {
    const storage = new MemoryStorage();
    const store = new SceneStore(storage);
    storage.refuseWrites = true;

    expect(store.saveIfUnchanged(file('scene_1', 'v1'), null).kind).toBe('failed');
    expect(store.loadAll()).toEqual([]);
  });

  it('removes a record only when it is still the expected revision', () => {
    const storage = new MemoryStorage();
    const store = new SceneStore(storage);
    store.saveIfUnchanged(file('scene_1', 'v1'), null);

    expect(store.removeIfUnchanged('scene_1', 'v0')).toEqual({ kind: 'changed', stored: 'v1' });
    expect(store.loadAll()).toEqual([{ id: 'scene_1', json: 'v1' }]);

    expect(store.removeIfUnchanged('scene_1', 'v1')).toEqual({ kind: 'removed' });
    expect(store.loadAll()).toEqual([]);
    expect(store.removeIfUnchanged('scene_1', null)).toEqual({ kind: 'removed' });
  });

  it('reports a refused removal instead of throwing', () => {
    const storage = new MemoryStorage();
    const store = new SceneStore(storage);
    store.saveIfUnchanged(file('scene_1', 'v1'), null);
    storage.refuseWrites = true;

    expect(store.removeIfUnchanged('scene_1', 'v1').kind).toBe('failed');
    expect(store.loadAll()).toEqual([{ id: 'scene_1', json: 'v1' }]);
  });
});
