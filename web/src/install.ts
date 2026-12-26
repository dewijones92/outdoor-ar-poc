import { installAdvice } from './brain';
import { displayMode } from './diagnostics/facts';
import { element } from './dom';
import { remember, remembered } from './preferences';

const DISMISSED_KEY = 'outdoor-ar.install-dismissed';
const OTHER_APPLE_BROWSERS = /CriOS|FxiOS|EdgiOS|OPiOS|GSA|DuckDuckGo/;

interface InstallPromptEvent extends Event {
  prompt(): Promise<unknown>;
}

// An iPad says that it is a Mac, but no Mac has a touch screen.
export function isAppleTouchDevice(userAgent: string, touchPoints: number): boolean {
  return /iPhone|iPod|iPad/.test(userAgent) || (/Macintosh/.test(userAgent) && touchPoints > 1);
}

export function isAppleSafari(userAgent: string, touchPoints: number): boolean {
  return isAppleTouchDevice(userAgent, touchPoints) && /Safari/.test(userAgent) && !OTHER_APPLE_BROWSERS.test(userAgent);
}

export class InstallCard {
  private readonly card = element('install');
  private readonly installButton = element<HTMLButtonElement>('install-button');
  private offered: InstallPromptEvent | null = null;
  private installed = displayMode() !== 'browser tab';

  bind(): void {
    window.addEventListener('beforeinstallprompt', (event) => {
      event.preventDefault();
      this.offered = event as InstallPromptEvent;
      console.info('dewidebug [install] this browser offers to install');
      this.render();
    });
    window.addEventListener('appinstalled', () => {
      console.info('dewidebug [install] installed');
      this.installed = true;
      this.render();
    });
    this.installButton.addEventListener('click', () => void this.install());
    element('install-dismiss').addEventListener('click', () => {
      remember(DISMISSED_KEY, 'yes');
      this.render();
    });
    this.render();
  }

  private render(): void {
    const advice = installAdvice(
      this.offered !== null,
      this.installed,
      isAppleSafari(navigator.userAgent, navigator.maxTouchPoints),
      remembered(DISMISSED_KEY) !== null,
    );
    this.card.hidden = advice.id === 'none';
    this.installButton.hidden = advice.id !== 'offer';
    element('install-text').textContent = advice.text;
  }

  private async install(): Promise<void> {
    const offered = this.offered;
    this.offered = null;
    try {
      await offered?.prompt();
    } catch (error) {
      console.warn('dewidebug [install] the browser refused', error);
    }
    this.render();
  }
}
