import { WebWalkExperimentTexts } from '../brain';
import { element, listItems } from '../dom';
import { openSheet } from '../sheets';
import type { WalkChoice } from './walkChoice';

export class WalkExperimentUi {
  private readonly dialog = element<HTMLDialogElement>('walk-experiment-dialog');
  private readonly toggle = element<HTMLInputElement>('walk-experiment-on');
  private readonly openers = document.querySelectorAll<HTMLButtonElement>('[data-walk-experiment]');

  constructor(
    private readonly choice: WalkChoice,
    private readonly downloadBytes: number,
  ) {}

  bind(): void {
    const texts = new WebWalkExperimentTexts();
    element('walk-experiment-title').textContent = texts.title;
    element('walk-experiment-switch').textContent = texts.switchLabel;
    element('walk-experiment-explanation').replaceChildren(...listItems(texts.explanation(this.downloadBytes)));
    element('walk-experiment-notice').textContent = texts.notice;
    element('walk-experiment-terms').textContent = texts.terms;
    const licence = element<HTMLAnchorElement>('walk-experiment-licence');
    licence.textContent = texts.licenseLink;
    licence.href = texts.licenseAddress;
    this.openers.forEach((opener) => opener.addEventListener('click', () => openSheet(this.dialog)));
    this.toggle.addEventListener('change', () => this.choice.turn(this.toggle.checked));
    this.choice.whenChanged(() => this.render());
    void this.choice.ready.then(() => this.render());
  }

  private render(): void {
    const { offer } = this.choice;
    if (!offer) return;
    this.toggle.checked = offer.usesEighthWall;
    this.openers.forEach((opener) => {
      opener.hidden = !offer.isExperiment;
      opener.textContent = offer.openLabel;
    });
  }
}
