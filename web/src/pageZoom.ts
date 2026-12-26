const ZOOMED_SCALE = 1.01;

// The camera view turns pinching off. A page that was already zoomed must stay pinchable, or there is no way back out.
export function letZoomedPagesBePinchedBack(viewport: VisualViewport | null): void {
  if (!viewport) return;
  const note = () => document.documentElement.classList.toggle('is-zoomed', viewport.scale > ZOOMED_SCALE);
  note();
  viewport.addEventListener('resize', note);
}
