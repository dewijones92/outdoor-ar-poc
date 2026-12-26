import { afterEach, expect, it, vi } from 'vitest';
import { SlowestPicture } from '../../src/render/slowestPicture';

afterEach(() => vi.restoreAllMocks());

it('leaves out the time that the app was hidden', () => {
  const log = vi.spyOn(console, 'info').mockImplementation(() => {});
  const pictures = new SlowestPicture();
  const drawFor = (fromMs: number, seconds: number) => {
    for (let at = fromMs; at <= fromMs + seconds * 1_000; at += 20) pictures.drawn(at);
  };

  drawFor(0, 10);
  drawFor(310_000, 29);
  expect(log).not.toHaveBeenCalled();

  drawFor(339_020, 2);
  expect(log).toHaveBeenCalledOnce();
  expect(log).toHaveBeenCalledWith('dewidebug [render] pictures_per_second=50 slowest_ms=20');
});
