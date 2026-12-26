import { WebCompassReading, WebDiagnostics, type WebCapture, type WebEngine } from '../brain';
import { buildInfo } from '../buildInfo';
import { screenAngle } from '../sensors/screenAngle';
import { CameraVideo, supportedVideoType, type RecordedVideo } from './cameraVideo';
import { describe, tapConsole } from './consoleTap';
import { noteBrowser, noteCamera, notePermissions } from './facts';
import { PreparedCapture } from './preparedCapture';
import { RecordingStore } from './recordingStore';

const SAVE_EVERY_MS = 3_000;
const QUIET_AFTER_FAILURES = 3;

type CompassEvent = DeviceOrientationEvent & {
  webkitCompassHeading?: number;
  webkitCompassAccuracy?: number;
};

export interface MotionTap {
  euler(event: DeviceOrientationEvent): void;
  quaternion(values: readonly number[], eventMs: number): void;
}

export class Diagnostics {
  readonly motion: MotionTap = {
    euler: (event) => this.guard(() => this.noteEuler(event)),
    quaternion: (values, eventMs) => this.guard(() => this.noteQuaternion(values, eventMs)),
  };
  private readonly core = new WebDiagnostics(buildInfo.version, buildInfo.commit, buildInfo.builtAt);
  private readonly store = new RecordingStore();
  private readonly originalWarn = console.warn.bind(console);
  private failures = 0;
  private motionSource = '';
  private compassListening = false;
  private stream: MediaStream | null = null;
  private video: CameraVideo | null = null;
  private saveTimer: number | null = null;

  listen(): void {
    tapConsole(console, (level, text) => this.event(`log-${level}`, text));
    window.addEventListener('error', (event) =>
      this.event('error', `${event.message} at ${event.filename}:${event.lineno}:${event.colno} ${describe(event.error)}`),
    );
    window.addEventListener('unhandledrejection', (event) => this.event('unhandled-rejection', describe(event.reason)));
    document.addEventListener('visibilitychange', () => {
      this.event('visibility', document.visibilityState);
      if (document.hidden) this.savePart();
    });
    window.addEventListener('pagehide', () => this.savePart());
    window.addEventListener('resize', () =>
      this.event('resize', `viewport=${window.innerWidth}x${window.innerHeight} angle=${screenAngle()}`),
    );
    this.noteSurroundings();
  }

  event(kind: string, detail: string): void {
    this.guard(() => this.core.event(performance.now(), kind, detail));
  }

  readonly fact = (group: string, name: string, value: string): void => {
    this.guard(() => this.core.fact(group, name, value));
  };

  frame(engine: WebEngine, surveying: boolean): void {
    this.guard(() => {
      this.core.frame(engine, performance.now());
      this.listenToCompass(surveying || this.core.isRecording());
    });
  }

  framesPaused(): void {
    this.guard(() => {
      this.core.framesPaused();
      this.listenToCompass(false);
    });
  }

  location(coords: GeolocationCoordinates, ageMs: number): void {
    this.guard(() =>
      this.core.locationFix(
        coords.latitude,
        coords.longitude,
        coords.altitude ?? Number.NaN,
        coords.accuracy,
        ageMs,
        performance.now(),
      ),
    );
  }

  cameraStarted(stream: MediaStream): void {
    this.stream = stream;
    this.guard(() => {
      noteCamera(this.fact, stream);
      if (this.isRecording) this.video?.cameraStarted(stream);
    });
  }

  cameraStopped(): void {
    this.stream = null;
    this.guard(() => this.video?.cameraStopped());
  }

  get isRecording(): boolean {
    return this.core.isRecording();
  }

  get isRecordingVideo(): boolean {
    return this.isRecording && this.video !== null;
  }

  get isAtTimeLimit(): boolean {
    return this.core.isAtTimeLimit(performance.now());
  }

  get elapsedText(): string {
    return this.core.elapsedText(performance.now());
  }

  startRecording(withVideo: boolean): void {
    if (this.isRecording) return;
    this.noteSurroundings();
    this.video = null;
    this.core.start(performance.now());
    console.info(`dewidebug [diagnostics] recording started cameraVideo=${withVideo}`);
    this.store.begin(this.core.factList());
    this.saveTimer = window.setInterval(() => this.savePart(), SAVE_EVERY_MS);
    if (withVideo) this.startVideo();
  }

  async stopRecording(): Promise<PreparedCapture | null> {
    if (!this.isRecording) return null;
    console.info('dewidebug [diagnostics] recording stopped');
    this.noteSurroundings();
    this.savePart();
    if (this.saveTimer !== null) window.clearInterval(this.saveTimer);
    this.saveTimer = null;
    const capture = this.core.stop(performance.now());
    const videos = (await this.video?.finish()) ?? [];
    this.video = null;
    return capture ? this.prepare(capture, videos) : null;
  }

  async lastMinute(): Promise<PreparedCapture> {
    this.noteSurroundings();
    const capture = this.core.lastMinute(performance.now());
    this.store.begin(this.core.factList());
    this.store.addData(capture.wholePart(), this.core.factList());
    return this.prepare(capture, []);
  }

  async unfinished(): Promise<PreparedCapture | null> {
    const found = await this.store.findLeftBehind();
    return found ? this.prepare(found.capture, found.videos) : null;
  }

  forgetStored(): void {
    this.store.forget();
  }

  private prepare(capture: WebCapture, videos: readonly RecordedVideo[]): PreparedCapture {
    const startedAt = performance.now();
    const prepared = new PreparedCapture(capture, videos);
    console.info(
      `dewidebug [diagnostics] prepared the file videos=${videos.length} tookMs=${(performance.now() - startedAt).toFixed(0)}`,
    );
    return prepared;
  }

  private noteSurroundings(): void {
    this.guard(() => noteBrowser(this.fact));
    void notePermissions(this.fact);
  }

  private startVideo(): void {
    const type = supportedVideoType();
    if (!type) {
      console.info('dewidebug [diagnostics] this browser has no video recorder; going on without the camera');
      return;
    }
    this.video = new CameraVideo(type, (chunk, name) => this.store.addVideo(chunk, name, this.core.factList()));
    if (this.stream) this.video.cameraStarted(this.stream);
    else this.event('camera-video', 'the camera is not on, so its picture starts when it is');
  }

  private savePart(): void {
    this.guard(() => {
      const part = this.core.nextPart(performance.now());
      if (part) this.store.addData(part, this.core.factList());
    });
  }

  private noteEuler(event: DeviceOrientationEvent): void {
    const { webkitCompassHeading, webkitCompassAccuracy } = event as CompassEvent;
    this.noteSource(event.absolute === true ? 'deviceorientation (absolute, not used)' : 'deviceorientation');
    this.core.eulerReading(
      event.alpha ?? Number.NaN,
      event.beta ?? Number.NaN,
      event.gamma ?? Number.NaN,
      event.timeStamp,
      performance.now(),
      screenAngle(),
      new WebCompassReading(
        event.absolute === true,
        webkitCompassHeading ?? Number.NaN,
        webkitCompassAccuracy ?? Number.NaN,
      ),
    );
  }

  private noteQuaternion(values: readonly number[], eventMs: number): void {
    this.noteSource('RelativeOrientationSensor');
    this.core.quaternionReading(
      values[0],
      values[1],
      values[2],
      values[3],
      eventMs,
      performance.now(),
      screenAngle(),
    );
  }

  private noteSource(source: string): void {
    if (source === this.motionSource) return;
    this.motionSource = source;
    this.core.fact('motion', 'source', source);
    this.event('motion-source', source);
  }

  private listenToCompass(wanted: boolean): void {
    if (wanted === this.compassListening) return;
    this.compassListening = wanted;
    if (wanted) window.addEventListener('deviceorientationabsolute', this.onCompass);
    else window.removeEventListener('deviceorientationabsolute', this.onCompass);
  }

  private readonly onCompass = (event: DeviceOrientationEvent): void => {
    this.guard(() => {
      this.core.eulerReading(
        event.alpha ?? Number.NaN,
        event.beta ?? Number.NaN,
        event.gamma ?? Number.NaN,
        event.timeStamp,
        performance.now(),
        screenAngle(),
        new WebCompassReading(true, Number.NaN, Number.NaN),
      );
    });
  };

  private guard(action: () => void): void {
    try {
      action();
    } catch (error) {
      this.failures++;
      if (this.failures <= QUIET_AFTER_FAILURES) this.originalWarn('[diagnostics] could not note something', error);
    }
  }
}
