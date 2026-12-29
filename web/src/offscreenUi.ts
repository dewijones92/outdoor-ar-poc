import type { WebOffScreenIndicator } from './brain';
import { element } from './dom';

const SVG_NS = 'http://www.w3.org/2000/svg';
const EDGE_GAP_PX = 8;
const MIN_HOST_HEIGHT_PX = 48;

interface IndicatorSlot {
  readonly pill: HTMLDivElement;
  readonly arrow: SVGSVGElement;
  readonly text: HTMLSpanElement;
}

export class OffscreenUi {
  private readonly ar = element('ar');
  private readonly host = element('offscreen-indicators');
  private readonly hud = this.ar.querySelector<HTMLElement>('.hud');
  private readonly bottomBars: readonly HTMLElement[] = [
    element('toolbar-stack'),
    element('toolbar-closed'),
    element('sphere-bar'),
    element('lens-bar'),
  ];
  private readonly slots: IndicatorSlot[] = [];
  private lastTopPx: number | null = null;
  private lastBottomPx: number | null = null;

  render(indicators: readonly WebOffScreenIndicator[]): void {
    if (indicators.length > 0) this.syncBounds();
    while (this.slots.length < indicators.length) {
      const slot = this.createSlot();
      this.slots.push(slot);
      this.host.append(slot.pill);
    }
    for (let index = 0; index < this.slots.length; index++) {
      const slot = this.slots[index];
      const indicator = indicators[index];
      if (!indicator) {
        slot.pill.hidden = true;
        continue;
      }
      slot.pill.hidden = false;
      slot.pill.classList.toggle('is-selected', indicator.isSelected);
      slot.pill.classList.toggle('is-right', indicator.screenX > 0.5);
      slot.pill.dataset.edgeX = indicator.screenX.toFixed(3);
      slot.pill.dataset.edgeY = indicator.screenY.toFixed(3);
      slot.pill.style.left = `${(indicator.screenX * 100).toFixed(2)}%`;
      slot.pill.style.top = `${(indicator.screenY * 100).toFixed(2)}%`;
      slot.pill.style.transform = `translate(${(-indicator.screenX * 100).toFixed(2)}%, ${(-indicator.screenY * 100).toFixed(2)}%)`;
      slot.arrow.style.transform = `rotate(${indicator.angleDegrees.toFixed(1)}deg)`;
      if (slot.text.textContent !== indicator.label) slot.text.textContent = indicator.label;
    }
  }

  clear(): void {
    this.render([]);
  }

  private syncBounds(): void {
    const arRect = this.ar.getBoundingClientRect();
    if (arRect.height <= 0) return;
    let topPx = EDGE_GAP_PX;
    const hudRect = this.hud?.getBoundingClientRect();
    if (hudRect && hudRect.height > 0) topPx = Math.max(topPx, Math.ceil(hudRect.bottom - arRect.top) + EDGE_GAP_PX);
    let bottomPx = EDGE_GAP_PX;
    for (const bar of this.bottomBars) {
      if (bar.hidden) continue;
      const rect = bar.getBoundingClientRect();
      if (rect.height > 0) bottomPx = Math.max(bottomPx, Math.ceil(arRect.bottom - rect.top) + EDGE_GAP_PX);
    }
    const maxTotal = Math.max(0, Math.floor(arRect.height - MIN_HOST_HEIGHT_PX));
    if (topPx + bottomPx > maxTotal) {
      const overflow = topPx + bottomPx - maxTotal;
      topPx = Math.max(0, topPx - Math.ceil(overflow / 2));
      bottomPx = Math.max(0, bottomPx - Math.floor(overflow / 2));
    }
    if (topPx !== this.lastTopPx) {
      this.lastTopPx = topPx;
      this.host.style.top = `${topPx}px`;
    }
    if (bottomPx !== this.lastBottomPx) {
      this.lastBottomPx = bottomPx;
      this.host.style.bottom = `${bottomPx}px`;
    }
  }

  private createSlot(): IndicatorSlot {
    const pill = document.createElement('div');
    pill.className = 'offscreen-pill';
    pill.hidden = true;
    const arrow = document.createElementNS(SVG_NS, 'svg');
    arrow.setAttribute('viewBox', '0 0 16 16');
    arrow.setAttribute('class', 'offscreen-arrow');
    arrow.setAttribute('aria-hidden', 'true');
    const path = document.createElementNS(SVG_NS, 'path');
    path.setAttribute('d', 'M3 2.5L13.5 8L3 13.5L5.8 8Z');
    arrow.append(path);
    const text = document.createElement('span');
    text.className = 'offscreen-label';
    pill.append(arrow, text);
    return { pill, arrow, text };
  }
}
