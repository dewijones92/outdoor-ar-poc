import type { WebEngine } from '../brain';
import { screenAngle } from './screenAngle';

const SURVEY_TIMEOUT_MS = 20_000;

type CompassEvent = DeviceOrientationEvent & {
  webkitCompassHeading?: number;
  webkitCompassAccuracy?: number;
};

export interface SurveyCallbacks {
  readonly onChanged: () => void;
  readonly onLocationDenied: () => void;
}

export class SurveyRun {
  private watchId: number | null = null;
  private timeoutHandle: number | null = null;
  private compassSamples = 0;
  private fixes = 0;
  private finished = false;

  constructor(
    private readonly engine: WebEngine,
    readonly surveyId: number,
    private readonly callbacks: SurveyCallbacks,
  ) {}

  start(): void {
    console.info(`[survey] start id=${this.surveyId} hasOrientation=${this.engine.hasOrientation()}`);
    if (!this.engine.hasOrientation()) {
      this.fail('NotTracking');
      return;
    }
    window.addEventListener('deviceorientationabsolute', this.onAbsolute);
    window.addEventListener('deviceorientation', this.onRelative);
    this.timeoutHandle = window.setTimeout(() => this.finish('timeout'), SURVEY_TIMEOUT_MS);
    if (!('geolocation' in navigator)) {
      this.fail('LocationOff');
      return;
    }
    this.watchId = navigator.geolocation.watchPosition(this.onPosition, this.onPositionError, {
      enableHighAccuracy: true,
      maximumAge: 0,
      timeout: SURVEY_TIMEOUT_MS,
    });
  }

  stop(): void {
    if (this.watchId !== null) navigator.geolocation.clearWatch(this.watchId);
    if (this.timeoutHandle !== null) window.clearTimeout(this.timeoutHandle);
    window.removeEventListener('deviceorientationabsolute', this.onAbsolute);
    window.removeEventListener('deviceorientation', this.onRelative);
    this.watchId = null;
    this.timeoutHandle = null;
  }

  private readonly onAbsolute = (event: DeviceOrientationEvent) => {
    if (!event.absolute || event.alpha === null || event.beta === null || event.gamma === null) return;
    this.compassSamples++;
    const done = this.engine.surveyCompassEuler(
      event.alpha,
      event.beta,
      event.gamma,
      screenAngle(),
      event.timeStamp,
      Number.NaN,
    );
    if (done) this.finish('complete');
  };

  private readonly onRelative = (event: DeviceOrientationEvent) => {
    const compass = event as CompassEvent;
    if (typeof compass.webkitCompassHeading !== 'number' || event.beta === null || event.gamma === null) return;
    this.compassSamples++;
    const done = this.engine.surveyCompassHeading(
      compass.webkitCompassHeading,
      event.beta,
      event.gamma,
      screenAngle(),
      event.timeStamp,
      compass.webkitCompassAccuracy ?? Number.NaN,
    );
    if (done) this.finish('complete');
  };

  private readonly onPosition = (position: GeolocationPosition) => {
    this.fixes++;
    const { latitude, longitude, altitude, accuracy } = position.coords;
    console.info(
      `[survey] fix #${this.fixes} accuracyMeters=${accuracy.toFixed(1)} ageMs=${(Date.now() - position.timestamp).toFixed(0)}`,
    );
    const done = this.engine.surveyFix(
      latitude,
      longitude,
      altitude ?? Number.NaN,
      accuracy,
      position.timestamp,
      Date.now(),
    );
    if (done) this.finish('complete');
  };

  private readonly onPositionError = (error: GeolocationPositionError) => {
    console.warn(`[survey] location error code=${error.code} message=${error.message}`);
    if (error.code === error.PERMISSION_DENIED) {
      this.callbacks.onLocationDenied();
      this.fail('PermissionMissing');
    } else if (error.code === error.POSITION_UNAVAILABLE) {
      this.fail('LocationOff');
    }
  };

  private fail(problem: string): void {
    if (this.finished) return;
    this.finished = true;
    this.stop();
    console.info(`[survey] failed id=${this.surveyId} problem=${problem}`);
    this.engine.failSurvey(problem, Date.now());
    this.callbacks.onChanged();
  }

  private finish(reason: 'complete' | 'timeout'): void {
    if (this.finished) return;
    this.finished = true;
    this.stop();
    console.info(
      `[survey] finished id=${this.surveyId} reason=${reason} fixes=${this.fixes} compassSamples=${this.compassSamples}`,
    );
    this.engine.finishSurvey(Date.now());
    this.callbacks.onChanged();
  }
}
