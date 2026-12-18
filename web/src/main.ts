import './styles.css';
import { App } from './app';
import { capabilityTexts } from './brain';
import { CapabilityIds, browserEnvironment, missingAtStartup } from './capabilities/detect';
import { CapabilityNotices } from './capabilities/noticeView';

const texts = capabilityTexts();
const notices = new CapabilityNotices(
  document.getElementById('notices') as HTMLElement,
  texts,
  import.meta.env.BASE_URL,
);

async function checkCapabilities(): Promise<void> {
  const missing = await missingAtStartup(browserEnvironment(window));
  console.info(`[capabilities] startup missing=[${missing.join(', ')}]`);
  const mode = document.getElementById('start-mode');
  const lookAround = texts.find((text) => text.id === CapabilityIds.walkAroundAr)?.meaning ?? '';
  if (mode) {
    mode.textContent = missing.includes(CapabilityIds.walkAroundAr)
      ? lookAround
      : `This browser supports walk-around AR, which this web version does not use yet. ${lookAround}`;
  }
  missing.forEach((id) => notices.report(id));
}

const startButton = document.getElementById('start-button') as HTMLButtonElement;
startButton.addEventListener('click', () => {
  startButton.disabled = true;
  new App(notices).start().catch((error: unknown) => {
    console.error('[app] start failed', error);
    startButton.disabled = false;
  });
});

void checkCapabilities();
