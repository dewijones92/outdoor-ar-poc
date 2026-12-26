import type { WebEngine } from '../brain';
import type { MotionTap } from '../diagnostics/diagnostics';
import { screenAngle } from './screenAngle';

interface OrientationSensorLike extends EventTarget {
  readonly quaternion?: readonly number[] | null;
  readonly timestamp?: number | null;
  start(): void;
  stop(): void;
}

type OrientationSensorConstructor = new (options: {
  frequency: number;
  referenceFrame: 'device' | 'screen';
}) => OrientationSensorLike;

type PermissionRequester = { requestPermission?: () => Promise<string> };

export type MotionAnswer = 'allowed' | 'refused' | 'not-offered';

export type OrientationSource = 'relative-orientation-sensor' | 'deviceorientation';

export interface OrientationFeed {
  readonly source: OrientationSource;
  stop(): void;
}

export async function requestMotionPermission(): Promise<MotionAnswer> {
  const orientationEvent = (window as Window & { DeviceOrientationEvent?: PermissionRequester })
    .DeviceOrientationEvent;
  if (orientationEvent === undefined) {
    console.info('[orientation] this browser has no DeviceOrientationEvent');
    return 'not-offered';
  }
  const request = orientationEvent.requestPermission;
  if (typeof request !== 'function') return 'allowed';
  try {
    const answer = await request.call(orientationEvent);
    console.info(`[orientation] iOS motion permission answer=${answer}`);
    return answer === 'granted' ? 'allowed' : 'refused';
  } catch (error) {
    console.warn('[orientation] iOS motion permission request failed', error);
    return 'refused';
  }
}

export function startOrientation(engine: WebEngine, tap: MotionTap, onReading: () => void): OrientationFeed {
  const sensorType = (window as Window & { RelativeOrientationSensor?: OrientationSensorConstructor })
    .RelativeOrientationSensor;
  let euler: OrientationFeed | null = startEulerFeed(engine, tap, onReading);
  let sensor: OrientationSensorLike | null = null;
  let usingSensor = false;
  let stopped = false;

  const fallBack = (why: string, detail: unknown) => {
    sensor?.stop();
    sensor = null;
    const wasUsingSensor = usingSensor;
    usingSensor = false;
    if (!euler && !stopped) euler = startEulerFeed(engine, tap, onReading);
    console.warn(
      `[orientation] RelativeOrientationSensor ${why}; using deviceorientation restored=${wasUsingSensor}`,
      detail,
    );
  };

  if (sensorType) {
    try {
      const created = new sensorType({ frequency: 60, referenceFrame: 'device' });
      sensor = created;
      created.addEventListener('reading', () => {
        if (sensor !== created) return;
        const q = created.quaternion;
        if (!q || q.length < 4) return;
        if (!usingSensor) {
          usingSensor = true;
          euler?.stop();
          euler = null;
          console.info('[orientation] using RelativeOrientationSensor');
        }
        const readAtMs = created.timestamp ?? performance.now();
        engine.updateOrientationQuaternion(q[0], q[1], q[2], q[3], screenAngle(), readAtMs);
        tap.quaternion(q, readAtMs);
        onReading();
      });
      created.addEventListener('error', (event) => {
        if (sensor === created) fallBack('failed', event);
      });
      created.start();
    } catch (error) {
      fallBack('could not start', error);
    }
  }

  return {
    get source(): OrientationSource {
      return usingSensor ? 'relative-orientation-sensor' : 'deviceorientation';
    },
    stop: () => {
      stopped = true;
      sensor?.stop();
      sensor = null;
      euler?.stop();
      euler = null;
      console.info('[orientation] feed stopped');
    },
  };
}

function startEulerFeed(engine: WebEngine, tap: MotionTap, onReading: () => void): OrientationFeed {
  let absoluteIgnored = 0;
  const listener = (event: DeviceOrientationEvent) => {
    tap.euler(event);
    if (event.absolute === true) {
      absoluteIgnored++;
      if (absoluteIgnored === 1) {
        console.warn('[orientation] ignoring compass-referenced deviceorientation readings for the camera');
      }
      return;
    }
    if (event.alpha === null || event.beta === null || event.gamma === null) return;
    engine.updateOrientationEuler(event.alpha, event.beta, event.gamma, screenAngle(), event.timeStamp);
    onReading();
  };
  window.addEventListener('deviceorientation', listener);
  return {
    source: 'deviceorientation',
    stop: () => {
      window.removeEventListener('deviceorientation', listener);
      if (absoluteIgnored > 0) console.info(`[orientation] absolute readings ignored count=${absoluteIgnored}`);
    },
  };
}
