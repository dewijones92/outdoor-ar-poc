// The banner line can carry three messages at once: the engine's own
// banner (for example which scene is active), the stale-scene notice
// and the "not saved" warning for queued work. None of them may
// replace the others — a queued write in a scene that is not open
// still has to stay visible next to the active scene's banner — so
// the banner text is the three joined together, and only a set with
// nothing in it hides the banner.
export function combineBannerText(
  engineBanner: string | null | undefined,
  notice: string | null,
  warning: string | null,
): string | null {
  const parts = [engineBanner, notice, warning].filter((part) => part);
  return parts.length === 0 ? null : parts.join(' ');
}
