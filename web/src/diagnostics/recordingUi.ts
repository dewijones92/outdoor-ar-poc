import { WebDiagnosticsTexts } from '../brain';
import { element, listItems } from '../dom';
import { openSheet } from '../sheets';
import type { OtherApps } from '../walk/otherApps';
import type { Diagnostics } from './diagnostics';
import type { PreparedCapture } from './preparedCapture';
import { saveToPhone, shareOrSave, type SendOutcome } from './sendFile';
import { supportedVideoType } from './cameraVideo';

const CLOCK_MS = 250;

function painted(): Promise<void> {
  return new Promise((resolve) => window.setTimeout(resolve, 50));
}

export class RecordingUi {
  private readonly texts = new WebDiagnosticsTexts();
  private readonly menu = element<HTMLDialogElement>('record-dialog');
  private readonly result = element<HTMLDialogElement>('capture-dialog');
  private readonly leftOver = element<HTMLDialogElement>('unfinished-dialog');
  private readonly bar = element('recording-bar');
  private readonly openers = document.querySelectorAll<HTMLButtonElement>('[data-record="record-menu"]');
  private readonly videoTick = element<HTMLInputElement>('record-video');
  private readonly note = element<HTMLTextAreaElement>('capture-note');
  private readonly status = element('capture-status');
  private prepared: PreparedCapture | null = null;
  private shared = false;
  private busy = false;
  private clock: number | null = null;

  constructor(
    private readonly diagnostics: Diagnostics,
    private readonly otherApps: OtherApps,
  ) {}

  bind(): void {
    const actions: Record<string, () => void> = {
      'record-menu': () => this.openMenu(),
      'record-start': () => this.start(),
      'record-stop': () => void this.stop(null),
      'record-last-minute': () => void this.reportLastMinute(),
      'record-unsent': () => this.showResult(null),
      'capture-share': () => this.otherApps.open(() => void this.share()),
      'capture-save': () => this.otherApps.open(() => this.save()),
      'capture-delete': () => this.discard(),
      'unfinished-keep': () => {
        this.leftOver.close();
        this.showResult(null);
      },
      'unfinished-delete': () => {
        this.leftOver.close();
        this.discard();
      },
    };
    document.querySelectorAll<HTMLButtonElement>('[data-record]').forEach((control) => {
      const action = control.dataset.record ?? '';
      control.addEventListener('click', () => {
        this.diagnostics.event('button', action);
        actions[action]?.();
      });
    });
    this.videoTick.addEventListener('change', () => this.renderMenu());
    this.result.addEventListener('close', () => {
      if (this.shared) this.discard();
    });
  }

  async offerUnfinished(): Promise<void> {
    const found = await this.diagnostics.unfinished();
    if (!found || this.prepared || this.diagnostics.isRecording) return;
    this.keep(found);
    element('unfinished-text').textContent = this.texts.unfinished;
    openSheet(this.leftOver);
  }

  private get isOccupied(): boolean {
    return this.busy || this.diagnostics.isRecording;
  }

  private openMenu(): void {
    if (this.isOccupied) return;
    this.videoTick.checked = false;
    this.renderMenu();
    openSheet(this.menu);
  }

  private renderMenu(): void {
    element('record-contents').replaceChildren(...listItems([...this.texts.contents(this.videoTick.checked)]));
    const unsupported = this.videoTick.checked && supportedVideoType() === null;
    const warning = element('record-video-unsupported');
    warning.textContent = this.texts.videoUnsupported;
    warning.hidden = !unsupported;
    element('record-unsent').hidden = this.prepared === null;
  }

  private start(): void {
    this.menu.close();
    if (this.isOccupied) return;
    this.prepared = null;
    this.diagnostics.startRecording(this.videoTick.checked);
    this.videoTick.checked = false;
    this.renderBar();
    this.clock = window.setInterval(() => {
      if (this.diagnostics.isAtTimeLimit) void this.stop(this.texts.timeLimit);
      else this.renderBar();
    }, CLOCK_MS);
  }

  private renderBar(): void {
    const recording = this.diagnostics.isRecording;
    this.bar.hidden = !recording;
    document.body.classList.toggle('is-recording', recording);
    document.body.classList.toggle('is-recording-video', this.diagnostics.isRecordingVideo);
    this.openers.forEach((opener) => (opener.disabled = recording));
    if (recording) element('recording-time').textContent = this.diagnostics.elapsedText;
  }

  private async stop(why: string | null): Promise<void> {
    if (this.busy || !this.diagnostics.isRecording) return;
    if (this.clock !== null) window.clearInterval(this.clock);
    this.clock = null;
    await this.pack(() => this.diagnostics.stopRecording(), why);
  }

  private async reportLastMinute(): Promise<void> {
    this.menu.close();
    if (this.isOccupied) return;
    await this.pack(() => this.diagnostics.lastMinute(), null);
  }

  private async pack(make: () => Promise<PreparedCapture | null>, why: string | null): Promise<void> {
    this.busy = true;
    const packing = element('packing');
    packing.hidden = false;
    try {
      await painted();
      const made = await make();
      if (!made) throw new Error('There was nothing to pack');
      this.keep(made);
      this.showResult(why);
    } catch (error) {
      console.error('dewidebug [diagnostics] packing failed', error);
      this.prepared = null;
      this.showResult(this.texts.packingFailed);
    } finally {
      packing.hidden = true;
      this.busy = false;
      this.renderBar();
    }
  }

  private keep(made: PreparedCapture): void {
    this.prepared = made;
    this.shared = false;
    this.note.value = '';
  }

  private showResult(message: string | null): void {
    const prepared = this.prepared;
    const file = prepared?.file(this.note.value) ?? null;
    this.say(message ?? '');
    element('capture-contents').replaceChildren(
      ...listItems(prepared ? [...this.texts.contents(prepared.hasVideo)] : []),
    );
    element('capture-size').textContent =
      file && prepared ? `${file.name} (${this.texts.size(file.size)}, ${prepared.lengthText} long)` : '';
    this.result.querySelectorAll<HTMLElement>('[data-needs-capture]').forEach((part) => {
      part.hidden = prepared === null;
    });
    openSheet(this.result);
  }

  private say(message: string): void {
    this.status.textContent = message;
    this.status.hidden = message === '';
  }

  private async share(): Promise<void> {
    const file = this.prepared?.file(this.note.value);
    if (!file) return;
    this.finishSending(await shareOrSave(file, navigator, saveToPhone));
  }

  private save(): void {
    const file = this.prepared?.file(this.note.value);
    if (!file) return;
    saveToPhone(file);
    this.finishSending('saved');
  }

  private finishSending(outcome: SendOutcome): void {
    console.info(`dewidebug [diagnostics] sending outcome=${outcome}`);
    const messages: Record<SendOutcome, string> = {
      shared: this.texts.shared,
      cancelled: this.texts.shareCancelled,
      saved: this.texts.saved,
      'saved-instead': this.texts.savedInstead,
    };
    if (outcome === 'shared') {
      this.shared = true;
      this.diagnostics.forgetStored();
    }
    this.say(this.texts.withCopyNote(messages[outcome], this.shared));
  }

  private discard(): void {
    console.info(`dewidebug [diagnostics] recording removed from this phone shared=${this.shared}`);
    this.prepared = null;
    this.shared = false;
    this.diagnostics.forgetStored();
    if (this.result.open) this.result.close();
  }
}
