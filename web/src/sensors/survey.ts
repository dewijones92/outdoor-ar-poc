import type { WebEngine } from '../brain';
import { screenAngle } from './screenAngle';

const SURVEY_TIMEOUT_MS = 20_000;
const UPRIGHT_BETA_DEGREES = 90;

type CompassEvent = DeviceOrientationEvent & {
  webkitCompassHeading?: number;
  webkitCompassAccuracy?: number;
};

export interface SurveyCallbacks {
  readonly mayUseLocation: () => boolean;
  readonly onChanged: () => void;
  readonly onLocationDenied: () => void;
  readonly onFix: (coords: GeolocationCoordinates, ageMs: number) => void;
}

export class SurveyRun {
  private watchId: number | null = null;
  private timeoutHandle: number | null = null;
  private compassSamples = 0;
  private pastUprightSamples = 0;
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
    if (!this.callbacks.mayUseLocation()) {
      console.info(`dewidebug [survey] location not asked for while walking around id=${this.surveyId}`);
      this.fail('PermissionMissing');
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

  private isCurrent(): boolean {
    if (this.finished) return false;
    const current = this.engine.surveyId();
    if (current === this.surveyId) return true;
    this.finished = true;
    this.stop();
    console.info(`[survey] stale run stopped id=${this.surveyId} current=${current}`);
    return false;
  }

  private readonly onAbsolute = (event: DeviceOrientationEvent) => {
    if (!event.absolute || event.alpha === null || event.beta === null || event.gamma === null) return;
    if (!this.isCurrent()) return;
    this.compassSamples++;
    const done = this.engine.surveyCompassEuler(
      this.surveyId,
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
    if (!this.isCurrent()) return;
    this.compassSamples++;
    if (Math.abs(event.beta) > UPRIGHT_BETA_DEGREES) this.notePastUpright(compass.webkitCompassHeading, event.beta);
    const done = this.engine.surveyCompassHeading(
      this.surveyId,
      compass.webkitCompassHeading,
      event.beta,
      event.gamma,
      screenAngle(),
      event.timeStamp,
      compass.webkitCompassAccuracy ?? Number.NaN,
    );
    if (done) this.finish('complete');
  };

  private notePastUpright(heading: number, beta: number): void {
    this.pastUprightSamples++;
    if (this.pastUprightSamples > 1) return;
    console.warn(
      `[survey] webkitCompassHeading read with the phone tilted past upright heading=${heading.toFixed(1)} ` +
        `beta=${beta.toFixed(1)}: Safari's heading reference beyond beta 90 is unverified on an iPhone, ` +
        'so north from this pose may be 180 degrees out',
    );
  }

  private readonly onPosition = (position: GeolocationPosition) => {
    if (!this.isCurrent()) return;
    this.fixes++;
    this.callbacks.onFix(position.coords, Date.now() - position.timestamp);
    const { latitude, longitude, altitude, accuracy } = position.coords;
    console.info(
      `[survey] fix #${this.fixes} accuracyMeters=${accuracy.toFixed(1)} ageMs=${(Date.now() - position.timestamp).toFixed(0)}`,
    );
    const done = this.engine.surveyFix(
      this.surveyId,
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
    console.warn(`[survey] location error id=${this.surveyId} code=${error.code} message=${error.message}`);
    if (!this.isCurrent()) return;
    if (error.code === error.PERMISSION_DENIED) {
      this.callbacks.onLocationDenied();
      this.fail('PermissionMissing');
    } else if (error.code === error.POSITION_UNAVAILABLE) {
      if (this.fixes > 0) {
        console.info(`dewidebug [survey] location gap id=${this.surveyId} fixes=${this.fixes}; still measuring`);
        return;
      }
      this.fail('LocationOff');
    }
  };

  private fail(problem: string): void {
    if (!this.isCurrent()) return;
    this.finished = true;
    this.stop();
    console.info(`[survey] failed id=${this.surveyId} problem=${problem}`);
    this.engine.failSurvey(this.surveyId, problem, Date.now());
    this.callbacks.onChanged();
  }

  private finish(reason: 'complete' | 'timeout'): void {
    if (!this.isCurrent()) return;
    this.finished = true;
    this.stop();
    console.info(
      `[survey] finished id=${this.surveyId} reason=${reason} fixes=${this.fixes} ` +
        `compassSamples=${this.compassSamples} pastUprightSamples=${this.pastUprightSamples}`,
    );
    this.engine.finishSurvey(this.surveyId, Date.now());
    this.callbacks.onChanged();
  }
}
