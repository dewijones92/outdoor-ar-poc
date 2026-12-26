import './styles.css';
import { App } from './app';
import { switchToWaitingVersion } from './appVersion';
import { WebShellTexts, capabilityTexts, startModeText } from './brain';
import { CapabilityIds, browserEnvironment, missingAtStartup } from './capabilities/detect';
import { CapabilityNotices } from './capabilities/noticeView';
import { Diagnostics } from './diagnostics/diagnostics';
import { RecordingUi } from './diagnostics/recordingUi';
import { element } from './dom';
import { InstallCard } from './install';
import { letZoomedPagesBePinchedBack } from './pageZoom';
import { bindSheets } from './sheets';
import { OtherApps } from './walk/otherApps';

const diagnostics = new Diagnostics();
diagnostics.listen();
capabilityTexts().forEach((text) => diagnostics.fact('capabilities', text.id, 'no problem seen'));

const notices = new CapabilityNotices(element('notices'), capabilityTexts(), import.meta.env.BASE_URL, (id) =>
  diagnostics.fact('capabilities', id, 'missing'),
);
const otherApps = new OtherApps();
const recordingUi = new RecordingUi(diagnostics, otherApps);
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
    app = new App(notices, diagnostics, otherApps);
    await app.start();
    console.info('[app] started');
  } catch (error) {
    console.error('[app] start failed', error);
    app?.stop();
    document.documentElement.classList.remove('in-ar');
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

function isIdle(): boolean {
  return !startButton.disabled && !diagnostics.isRecording && document.querySelector('dialog[open]') === null;
}

// Safari on iPhone shows a button as pressed only when something listens for touches.
document.addEventListener('touchstart', () => {}, { passive: true });
letZoomedPagesBePinchedBack(window.visualViewport);
bindSheets();
new InstallCard().bind();
void switchToWaitingVersion(isIdle);
recordingUi.bind();
void recordingUi.offerUnfinished();
void checkCapabilities();
