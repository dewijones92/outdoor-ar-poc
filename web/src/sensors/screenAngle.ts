export function screenAngle(): number {
  const angle = window.screen.orientation?.angle;
  if (typeof angle === 'number') return angle;
  const legacy = (window as Window & { orientation?: number }).orientation;
  return typeof legacy === 'number' ? legacy : 0;
}
