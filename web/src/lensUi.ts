import type { WebEngine, WebShellTexts } from './brain';
import type { NoteFact } from './diagnostics/facts';
import { element } from './dom';
import { remember, remembered } from './preferences';
import { openSheet } from './sheets';

const LENS_KEY = 'outdoor-ar.lens';
const MESSAGE_MS = 3_500;

export class LensUi {
  private readonly dialog = element<HTMLDialogElement>('lens-dialog');
  private message: string | null = null;
  private messageTimer: number | undefined;

  constructor(
    private readonly engine: WebEngine,
    private readonly texts: WebShellTexts,
    private readonly note: NoteFact,
    private readonly onChanged: () => void,
  ) {}

  restore(): void {
    const stored = remembered(LENS_KEY);
    const used = stored !== null && this.engine.useLensDegrees(Number.parseFloat(stored));
    console.info(`dewidebug [lens] degrees=${this.engine.lensDegrees()} measuredOnThisPhone=${used}`);
    this.noteLens(used);
  }

  open(): void {
    element('lens-reset').hidden = remembered(LENS_KEY) === null;
    openSheet(this.dialog);
  }

  start(): void {
    this.dialog.close();
    this.engine.startLensSetup();
  }

  reset(): void {
    this.dialog.close();
    this.engine.resetLens();
    remember(LENS_KEY, null);
    this.noteLens(false);
    this.say(this.texts.lensReset);
  }

  measured(): void {
    remember(LENS_KEY, String(this.engine.lensDegrees()));
    this.noteLens(true);
    this.say(this.texts.lensMeasured);
  }

  render(): boolean {
    const prompt = this.engine.lensPrompt() ?? null;
    const text = prompt ?? this.message;
    const words = element('lens-words');
    if (words.textContent !== (text ?? '')) words.textContent = text ?? '';
    element('lens-bar').hidden = text === null;
    element('lens-cancel').hidden = prompt === null;
    return text !== null;
  }

  private say(message: string): void {
    this.message = message;
    window.clearTimeout(this.messageTimer);
    this.messageTimer = window.setTimeout(() => {
      this.message = null;
      this.onChanged();
    }, MESSAGE_MS);
    this.onChanged();
  }

  private noteLens(measured: boolean): void {
    const origin = measured ? 'measured on this phone' : 'standard';
    this.note('camera', 'lensDegrees', `${this.engine.lensDegrees()} ${origin}`);
  }
}
