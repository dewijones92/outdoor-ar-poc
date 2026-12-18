import type { WebEngine } from '../brain';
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

export type OrientationSource = 'relative-orientation-sensor' | 'deviceorientation';

export interface OrientationFeed {
  readonly source: OrientationSource;
  stop(): void;
}

export async function requestMotionPermission(): Promise<boolean> {
  const request = (DeviceOrientationEvent as unknown as { requestPermission?: () => Promise<string> })
    .requestPermission;
  if (typeof request !== 'function') return true;
  try {
    const answer = await request.call(DeviceOrientationEvent);
    console.info(`[orientation] iOS motion permission answer=${answer}`);
    return answer === 'granted';
  } catch (error) {
    console.warn('[orientation] iOS motion permission request failed', error);
    return false;
  }
}

export function startOrientation(engine: WebEngine, onReading: () => void): OrientationFeed {
  const sensorType = (window as Window & { RelativeOrientationSensor?: OrientationSensorConstructor })
    .RelativeOrientationSensor;
  const euler = startEulerFeed(engine, onReading);
  if (!sensorType) return euler;

  try {
    const sensor = new sensorType({ frequency: 60, referenceFrame: 'device' });
    let usingSensor = false;
    sensor.addEventListener('reading', () => {
      const q = sensor.quaternion;
      if (!q || q.length < 4) return;
      if (!usingSensor) {
        usingSensor = true;
        euler.stop();
        console.info('[orientation] using RelativeOrientationSensor');
      }
      engine.updateOrientationQuaternion(q[0], q[1], q[2], q[3], screenAngle(), sensor.timestamp ?? performance.now());
      onReading();
    });
    sensor.addEventListener('error', (event) => {
      console.warn('[orientation] RelativeOrientationSensor failed, staying on deviceorientation', event);
    });
    sensor.start();
    return {
      get source(): OrientationSource {
        return usingSensor ? 'relative-orientation-sensor' : 'deviceorientation';
      },
      stop: () => {
        sensor.stop();
        euler.stop();
      },
    };
  } catch (error) {
    console.warn('[orientation] RelativeOrientationSensor could not start, using deviceorientation', error);
    return euler;
  }
}

function startEulerFeed(engine: WebEngine, onReading: () => void): OrientationFeed {
  const listener = (event: DeviceOrientationEvent) => {
    if (event.alpha === null || event.beta === null || event.gamma === null) return;
    engine.updateOrientationEuler(event.alpha, event.beta, event.gamma, screenAngle(), event.timeStamp);
    onReading();
  };
  window.addEventListener('deviceorientation', listener);
  return {
    source: 'deviceorientation',
    stop: () => window.removeEventListener('deviceorientation', listener),
  };
}
