import './styles.css';
import { App, element } from './app';
import { WebShellTexts, capabilityTexts, startModeText } from './brain';
import { CapabilityIds, browserEnvironment, missingAtStartup } from './capabilities/detect';
import { CapabilityNotices } from './capabilities/noticeView';

const notices = new CapabilityNotices(element('notices'), capabilityTexts(), import.meta.env.BASE_URL);
const shellTexts = new WebShellTexts();

async function checkCapabilities(): Promise<void> {
  const missing = await missingAtStartup(browserEnvironment(window));
  console.info(`[capabilities] startup missing=[${missing.join(', ')}]`);
  element('start-mode').textContent = startModeText(!missing.includes(CapabilityIds.walkAroundAr));
  missing.forEach((id) => notices.report(id));
}

const startButton = element<HTMLButtonElement>('start-button');
const startError = element('start-error');

async function startApp(): Promise<void> {
  startError.hidden = true;
  let app: App | null = null;
  try {
    app = new App(notices);
    await app.start();
    console.info('[app] started');
  } catch (error) {
    console.error('[app] start failed', error);
    app?.stop();
    element('ar').hidden = true;
    element('start').hidden = false;
    startError.textContent = shellTexts.startFailed;
    startError.hidden = false;
    startButton.disabled = false;
  }
}

startButton.addEventListener('click', () => {
  startButton.disabled = true;
  void startApp();
});

void checkCapabilities();
