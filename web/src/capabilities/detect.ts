export const CapabilityIds = {
  secureContext: 'secure-context',
  webgl2: 'webgl2',
  camera: 'camera',
  motionSensors: 'motion-sensors',
  compass: 'compass',
  location: 'location',
  walkAroundAr: 'walk-around-ar',
} as const;

export type CapabilityId = (typeof CapabilityIds)[keyof typeof CapabilityIds];

export interface StartupEnvironment {
  readonly isSecureContext: boolean;
  readonly hasCameraApi: boolean;
  readonly hasGeolocationApi: boolean;
  readonly hasOrientationApi: boolean;
  supportsWebGl2(): boolean;
  supportsImmersiveAr(): Promise<boolean>;
}

export async function missingAtStartup(env: StartupEnvironment): Promise<CapabilityId[]> {
  const missing: CapabilityId[] = [];
  if (!env.isSecureContext) {
    missing.push(CapabilityIds.secureContext);
    if (!env.supportsWebGl2()) missing.push(CapabilityIds.webgl2);
    return missing;
  }
  if (!(await safely(() => env.supportsImmersiveAr()))) missing.push(CapabilityIds.walkAroundAr);
  if (!env.supportsWebGl2()) missing.push(CapabilityIds.webgl2);
  if (!env.hasCameraApi) missing.push(CapabilityIds.camera);
  if (!env.hasOrientationApi) missing.push(CapabilityIds.motionSensors);
  if (!env.hasGeolocationApi) missing.push(CapabilityIds.location);
  return missing;
}

export async function safely(check: () => Promise<boolean>): Promise<boolean> {
  try {
    return await check();
  } catch {
    return false;
  }
}

export interface ListenerTarget {
  addEventListener(type: string, listener: (event: Event) => void): void;
  removeEventListener(type: string, listener: (event: Event) => void): void;
}

export interface Timers {
  setTimeout(callback: () => void, ms: number): unknown;
  clearTimeout(handle: unknown): void;
}

export function waitForEvent(
  source: ListenerTarget,
  types: readonly string[],
  accept: (event: Event) => boolean,
  timeoutMs: number,
  timers: Timers,
): Promise<boolean> {
  return new Promise((resolve) => {
    const listener = (event: Event) => {
      if (accept(event)) finish(true);
    };
    const finish = (seen: boolean) => {
      timers.clearTimeout(handle);
      types.forEach((type) => source.removeEventListener(type, listener));
      resolve(seen);
    };
    types.forEach((type) => source.addEventListener(type, listener));
    const handle = timers.setTimeout(() => finish(false), timeoutMs);
  });
}

export function isMotionReading(event: Event): boolean {
  const orientation = event as DeviceOrientationEvent;
  return (
    orientation.absolute !== true &&
    typeof orientation.alpha === 'number' &&
    typeof orientation.beta === 'number' &&
    typeof orientation.gamma === 'number'
  );
}

export function isCompassReading(event: Event): boolean {
  const orientation = event as DeviceOrientationEvent & { webkitCompassHeading?: number };
  if (typeof orientation.webkitCompassHeading === 'number') return true;
  return orientation.absolute === true && typeof orientation.alpha === 'number';
}

export const MOTION_TYPES = ['deviceorientation'] as const;
export const COMPASS_TYPES = ['deviceorientationabsolute', 'deviceorientation'] as const;

export function browserEnvironment(win: Window): StartupEnvironment {
  const nav = win.navigator as Navigator & {
    xr?: { isSessionSupported(mode: string): Promise<boolean> };
  };
  return {
    isSecureContext: win.isSecureContext,
    hasCameraApi: typeof nav.mediaDevices?.getUserMedia === 'function',
    hasGeolocationApi: 'geolocation' in nav,
    hasOrientationApi: 'DeviceOrientationEvent' in win || 'RelativeOrientationSensor' in win,
    supportsWebGl2: () => {
      const gl = win.document.createElement('canvas').getContext('webgl2');
      gl?.getExtension('WEBGL_lose_context')?.loseContext();
      return gl !== null;
    },
    supportsImmersiveAr: async () => (nav.xr ? nav.xr.isSessionSupported('immersive-ar') : false),
  };
}
