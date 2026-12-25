import { describe, expect, it, vi } from 'vitest';
import { LocalDatabase } from '../../src/localDatabase';
import { copyToKeep, type DrawnPicture } from '../../src/sphere/pictureFile';
import { SphereStore } from '../../src/sphere/sphereStore';

interface FakeConnection {
  isClosed: boolean;
  transaction: () => unknown;
}

class FakePhoneStorage {
  readonly records = new Map<string, unknown>();
  timesOpened = 0;
  refusesToOpen = false;
  refusesToWrite = false;
  private readonly connections: FakeConnection[] = [];

  store(): SphereStore {
    const factory = { open: () => this.open() } as unknown as IDBFactory;
    return new SphereStore(new LocalDatabase('test', () => {}, () => factory));
  }

  closeConnections(): void {
    this.connections.forEach((connection) => (connection.isClosed = true));
  }

  private open(): unknown {
    this.timesOpened++;
    const connection: FakeConnection = { isClosed: false, transaction: () => this.transaction(connection) };
    this.connections.push(connection);
    const request = {
      result: connection,
      error: new DOMException('no', 'SecurityError'),
      onsuccess: () => {},
      onerror: () => {},
    };
    queueMicrotask(() => (this.refusesToOpen ? request.onerror() : request.onsuccess()));
    return request;
  }

  private transaction(connection: FakeConnection): unknown {
    if (connection.isClosed) throw new DOMException('The connection is closing', 'InvalidStateError');
    const transaction = { oncomplete: () => {}, error: null, objectStore: () => this.objectStore() };
    queueMicrotask(() => transaction.oncomplete());
    return transaction;
  }

  private objectStore(): unknown {
    return {
      get: (key: string) => {
        const request = { result: this.records.get(key), onsuccess: () => {} };
        queueMicrotask(() => request.onsuccess());
        return request;
      },
      put: (value: unknown, key: string) => {
        if (this.refusesToWrite) throw new DOMException('full', 'QuotaExceededError');
        this.records.set(key, value);
      },
      clear: () => this.records.clear(),
    };
  }
}

function picture(text = 'pixels'): Blob {
  return new Blob([text], { type: 'image/png' });
}

describe('keeping the chosen 360 picture', () => {
  it('gives the same picture and opacity back later, until it is deleted', async () => {
    const phone = new FakePhoneStorage();
    expect(await phone.store().keep(picture(), 85)).toBe(true);
    expect(await phone.store().saveOpacity(40)).toBe(true);

    const nextTime = phone.store();
    expect(await nextTime.findOpacity()).toBe(40);
    const kept = await nextTime.read();
    expect(await kept?.text()).toBe('pixels');
    expect(kept?.type).toBe('image/png');

    expect(await nextTime.forget()).toBe(true);
    expect(phone.records.size).toBe(0);
    expect(await phone.store().findOpacity()).toBeNull();
    expect(await phone.store().read()).toBeNull();
  });

  it('works in the order it was asked, so a removed picture does not come back', async () => {
    const phone = new FakePhoneStorage();
    const store = phone.store();

    await Promise.all([store.keep(picture(), 85), store.forget(), store.saveOpacity(20)]);

    expect(phone.records.size).toBe(0);
  });

  it('opens the database again after the phone closed it in the background', async () => {
    const phone = new FakePhoneStorage();
    const store = phone.store();
    await store.keep(picture('first'), 85);
    phone.closeConnections();

    expect(await store.keep(picture('second'), 60)).toBe(true);

    expect(phone.timesOpened).toBe(2);
    expect(await (await store.read())?.text()).toBe('second');
  });

  it('says so when the phone refuses, and leaves no older picture behind', async () => {
    const phone = new FakePhoneStorage();
    const store = phone.store();
    await store.keep(picture('old'), 85);

    phone.refusesToWrite = true;
    expect(await store.keep(picture('new'), 85)).toBe(false);
    expect(phone.records.size).toBe(0);

    phone.closeConnections();
    phone.refusesToOpen = true;
    expect(await store.keep(picture(), 85)).toBe(false);
    expect(await store.findOpacity()).toBeNull();
    await expect(store.read()).rejects.toThrow();
  });
});

describe('the copy of a picture that is kept', () => {
  const smaller = new Blob(['smaller']);

  function drawn(isShrunk: boolean, encoded: Blob | null = smaller) {
    const toBlob = vi.fn((done: (blob: Blob | null) => void) => done(encoded));
    return { picture: { canvas: { toBlob }, isShrunk } as unknown as DrawnPicture, toBlob };
  }

  it('is the shrunk one for a big picture, as a PNG unless it was a JPEG', async () => {
    const big = drawn(true);

    expect(await copyToKeep(picture(), big.picture)).toBe(smaller);
    expect(await copyToKeep(new Blob(['x'], { type: 'image/jpeg' }), big.picture)).toBe(smaller);

    expect(big.toBlob.mock.calls.map((call: unknown[]) => call[1])).toEqual(['image/png', 'image/jpeg']);
  });

  it('is otherwise the picture itself without its file name', async () => {
    const small = drawn(false);
    const file = new File(['pixels'], 'Secret place.png', { type: 'image/png' });

    const kept = await copyToKeep(file, small.picture);

    expect(kept).not.toBeInstanceOf(File);
    expect(await kept.text()).toBe('pixels');
    expect(small.toBlob).not.toHaveBeenCalled();
    expect(await (await copyToKeep(file, drawn(true, null).picture)).text()).toBe('pixels');
  });
});
