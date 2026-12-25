import { screenAngle } from '../sensors/screenAngle';

const PERMISSIONS = ['camera', 'geolocation', 'accelerometer', 'gyroscope', 'magnetometer'];
const STANDALONE_MODES = ['fullscreen', 'standalone', 'minimal-ui'];

export type NoteFact = (group: string, name: string, value: string) => void;

export function displayMode(): string {
  const mode = STANDALONE_MODES.find((name) => window.matchMedia(`(display-mode: ${name})`).matches);
  if (mode) return mode;
  return (navigator as Navigator & { standalone?: boolean }).standalone === true ? 'standalone' : 'browser tab';
}

export function noteBrowser(note: NoteFact): void {
  note('browser', 'userAgent', navigator.userAgent);
  note('browser', 'openedAs', displayMode());
  note('browser', 'touchPoints', String(navigator.maxTouchPoints));
  note('browser', 'reducedMotion', String(window.matchMedia('(prefers-reduced-motion: reduce)').matches));
  note('screen', 'screenCssPixels', `${window.screen.width}x${window.screen.height}`);
  note('screen', 'viewportCssPixels', `${window.innerWidth}x${window.innerHeight}`);
  note('screen', 'pixelRatio', String(window.devicePixelRatio));
  note('screen', 'angle', String(screenAngle()));
}

export async function notePermissions(note: NoteFact): Promise<void> {
  if (typeof navigator.permissions?.query !== 'function') {
    note('permissions', 'readable', 'false');
    return;
  }
  await Promise.all(
    PERMISSIONS.map(async (name) => {
      try {
        const status = await navigator.permissions.query({ name: name as PermissionName });
        note('permissions', name, status.state);
      } catch {
        note('permissions', name, 'cannot be read');
      }
    }),
  );
}

export function noteCamera(note: NoteFact, stream: MediaStream): void {
  const settings = stream.getVideoTracks()[0]?.getSettings();
  if (!settings) return;
  for (const [name, value] of Object.entries(settings)) {
    if (name === 'deviceId' || name === 'groupId') continue;
    note('camera', name, String(value));
  }
}
