import { WebWalkOffer } from '../brain';
import { browserEnvironment, safely } from '../capabilities/detect';
import { isAppleTouchDevice } from '../install';
import { remember, remembered } from '../preferences';

const KEY = 'outdoor-ar.walk-experiment';

// The smallest WebAssembly module that uses the 128-bit instructions ("SIMD"). Only validating it can tell whether a
// browser has them.
const SIMD_MODULE = new Uint8Array([
  0, 97, 115, 109, 1, 0, 0, 0, 1, 5, 1, 96, 0, 1, 123, 3, 2, 1, 0, 10, 10, 1, 8, 0, 65, 0, 253, 15, 253, 98, 11,
]);

function hasWasmSimd(): boolean {
  try {
    return WebAssembly.validate(SIMD_MODULE);
  } catch {
    return false;
  }
}

export interface KeptEngine {
  forgetAll(): Promise<void>;
  forgetOldVersions(): Promise<void>;
}

export class WalkChoice {
  readonly ready: Promise<WebWalkOffer>;
  private found: WebWalkOffer | null = null;
  private readonly listeners: Array<() => void> = [];

  constructor(
    win: Window,
    private readonly keptEngine: KeptEngine,
  ) {
    this.ready = this.look(win);
  }

  get offer(): WebWalkOffer | null {
    return this.found;
  }

  turn(isOn: boolean): void {
    if (!this.found) return;
    remember(KEY, this.found.turn(isOn) ?? null);
    console.info(`dewidebug [walk] experiment on=${isOn}`);
    this.listeners.forEach((listener) => listener());
    if (!isOn) void this.keptEngine.forgetAll();
  }

  whenChanged(listener: () => void): void {
    this.listeners.push(listener);
  }

  private async look(win: Window): Promise<WebWalkOffer> {
    const environment = browserEnvironment(win);
    const found = new WebWalkOffer(
      environment.isSecureContext && (await safely(() => environment.supportsImmersiveAr())),
      isAppleTouchDevice(win.navigator.userAgent, win.navigator.maxTouchPoints),
      environment.isSecureContext && environment.hasCameraApi,
      'DeviceOrientationEvent' in win && 'DeviceMotionEvent' in win,
      environment.supportsWebGl2(),
      hasWasmSimd(),
      remembered(KEY),
    );
    this.found = found;
    console.info(`dewidebug [walk] source=${found.sourceId} experiment=${found.isExperiment}`);
    if (found.usesEighthWall) void this.keptEngine.forgetOldVersions();
    else if (found.isExperiment) void this.keptEngine.forgetAll();
    return found;
  }
}
