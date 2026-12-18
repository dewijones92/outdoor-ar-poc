import { describe, expect, it, vi } from 'vitest';
import { capabilityTexts } from '../../src/brain';
import {
  CapabilityIds,
  isCompassReading,
  isMotionReading,
  missingAtStartup,
  waitForEvent,
  type StartupEnvironment,
} from '../../src/capabilities/detect';

function environment(overrides: Partial<StartupEnvironment> = {}): StartupEnvironment {
  return {
    isSecureContext: true,
    hasCameraApi: true,
    hasGeolocationApi: true,
    hasOrientationApi: true,
    supportsWebGl2: () => true,
    supportsImmersiveAr: async () => true,
    ...overrides,
  };
}

describe('missingAtStartup', () => {
  it('reports nothing when everything is there', async () => {
    expect(await missingAtStartup(environment())).toEqual([]);
  });

  it('reports walk-around AR when the browser has no immersive-ar session', async () => {
    expect(await missingAtStartup(environment({ supportsImmersiveAr: async () => false }))).toEqual([
      'walk-around-ar',
    ]);
  });

  it('treats a WebXR check that throws as missing', async () => {
    const env = environment({
      supportsImmersiveAr: () => Promise.reject(new Error('SecurityError')),
    });
    expect(await missingAtStartup(env)).toEqual(['walk-around-ar']);
  });

  it('reports every missing API, walk-around AR first because it decides the mode', async () => {
    const env = environment({
      supportsImmersiveAr: async () => false,
      supportsWebGl2: () => false,
      hasCameraApi: false,
      hasOrientationApi: false,
      hasGeolocationApi: false,
    });
    expect(await missingAtStartup(env)).toEqual([
      'walk-around-ar',
      'webgl2',
      'camera',
      'motion-sensors',
      'location',
    ]);
  });

  it('keeps it calm on an insecure page: only the cause, not every API it blocks', async () => {
    const env = environment({
      isSecureContext: false,
      hasCameraApi: false,
      hasGeolocationApi: false,
      supportsImmersiveAr: async () => false,
    });
    expect(await missingAtStartup(env)).toEqual(['secure-context']);
  });

  it('only uses ids that exist in the shared Kotlin capability list', () => {
    const shared = capabilityTexts().map((text) => text.id);
    expect(shared).toEqual(expect.arrayContaining(Object.values(CapabilityIds)));
    expect(Object.values(CapabilityIds)).toHaveLength(shared.length);
  });
});

describe('sensor probes', () => {
  it('counts a relative deviceorientation event with all three angles as a motion reading', () => {
    expect(isMotionReading({ absolute: false, alpha: 30, beta: 10, gamma: 2 } as unknown as Event)).toBe(true);
    expect(isMotionReading({ beta: null, gamma: null } as unknown as Event)).toBe(false);
  });

  it('does not count a reading the orientation feed would reject', () => {
    expect(isMotionReading({ absolute: false, alpha: null, beta: 10, gamma: 2 } as unknown as Event)).toBe(false);
    expect(isMotionReading({ absolute: true, alpha: 30, beta: 10, gamma: 2 } as unknown as Event)).toBe(false);
  });

  it('counts an absolute reading or an iOS compass heading as a compass reading', () => {
    expect(isCompassReading({ absolute: true, alpha: 40 } as unknown as Event)).toBe(true);
    expect(isCompassReading({ absolute: false, alpha: 40 } as unknown as Event)).toBe(false);
    expect(isCompassReading({ absolute: false, alpha: 0, webkitCompassHeading: 120 } as unknown as Event)).toBe(true);
  });

  it('resolves false after the timeout when no matching event arrives', async () => {
    vi.useFakeTimers();
    const target = new EventTarget();
    const result = waitForEvent(target, ['deviceorientation'], () => true, 2_000, {
      setTimeout: (callback, ms) => setTimeout(callback, ms),
      clearTimeout: (handle) => clearTimeout(handle as ReturnType<typeof setTimeout>),
    });
    vi.advanceTimersByTime(2_000);
    await expect(result).resolves.toBe(false);
    vi.useRealTimers();
  });

  it('resolves true on the first matching event and stops listening', async () => {
    const target = new EventTarget();
    const remove = vi.spyOn(target, 'removeEventListener');
    const result = waitForEvent(target, ['deviceorientation'], () => true, 2_000, {
      setTimeout: (callback, ms) => setTimeout(callback, ms),
      clearTimeout: (handle) => clearTimeout(handle as ReturnType<typeof setTimeout>),
    });
    target.dispatchEvent(new Event('deviceorientation'));
    await expect(result).resolves.toBe(true);
    expect(remove).toHaveBeenCalledWith('deviceorientation', expect.any(Function));
  });
});
