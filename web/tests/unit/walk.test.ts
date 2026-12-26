import { describe, expect, it, vi } from 'vitest';
import { OtherApps } from '../../src/walk/otherApps';

describe('opening another app', () => {
  it('happens at once when nobody is walking, so the browser still sees the tap', () => {
    const action = vi.fn();

    new OtherApps().open(action);

    expect(action).toHaveBeenCalledTimes(1);
  });

  it('waits until walk-around is over', async () => {
    const otherApps = new OtherApps();
    const action = vi.fn();
    let over = () => {};
    const walk = new Promise<void>((resolve) => (over = resolve));
    otherApps.leaveFirstWith(() => walk);

    otherApps.open(action);
    await Promise.resolve();
    expect(action).not.toHaveBeenCalled();
    over();
    await walk;
    await Promise.resolve();

    expect(action).toHaveBeenCalledTimes(1);
  });
});
