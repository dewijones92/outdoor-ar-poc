import './styles.css';
import { App } from './app';
import { switchToWaitingVersion } from './appVersion';
import { WebShellTexts, capabilityTexts } from './brain';
import { CapabilityIds, browserEnvironment, missingAtStartup } from './capabilities/detect';
import { CapabilityNotices } from './capabilities/noticeView';
import { Diagnostics } from './diagnostics/diagnostics';
import { RecordingUi } from './diagnostics/recordingUi';
import { element } from './dom';
import { InstallCard } from './install';
import { letZoomedPagesBePinchedBack } from './pageZoom';
import { bindSheets } from './sheets';
import { engineBuild } from './walk/eighthWall/engineBuild';
import { EngineFiles } from './walk/eighthWall/engineFiles';
import { OtherApps } from './walk/otherApps';
import { WalkChoice } from './walk/walkChoice';
import { WalkExperimentUi } from './walk/walkExperimentUi';

const diagnostics = new Diagnostics();
diagnostics.listen();
capabilityTexts().forEach((text) => diagnostics.fact('capabilities', text.id, 'no problem seen'));

const notices = new CapabilityNotices(element('notices'), capabilityTexts(), import.meta.env.BASE_URL, (id) =>
  diagnostics.fact('capabilities', id, 'missing'),
);
const otherApps = new OtherApps();
const recordingUi = new RecordingUi(diagnostics, otherApps);
const shellTexts = new WebShellTexts();
const engineFiles = new EngineFiles(engineBuild, new URL(import.meta.env.BASE_URL, location.href).href, window.caches);
const walkChoice = new WalkChoice(window, engineFiles);

function showStartMode(): void {
  if (walkChoice.offer) element('start-mode').textContent = walkChoice.offer.startModeText;
}

async function checkCapabilities(): Promise<void> {
  const [found, offer] = await Promise.all([missingAtStartup(browserEnvironment(window)), walkChoice.ready]);
  const missing = found.filter((id) => id !== CapabilityIds.walkAroundAr || !offer.mayWalk);
  console.info(`[capabilities] startup missing=[${missing.join(', ')}]`);
  showStartMode();
  missing.forEach((id) => notices.report(id));
}

const startButton = element<HTMLButtonElement>('start-button');
const startError = element('start-error');

async function startApp(): Promise<void> {
  startError.hidden = true;
  let app: App | null = null;
  try {
    app = new App(notices, diagnostics, otherApps, { choice: walkChoice, engineFiles });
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
walkChoice.whenChanged(showStartMode);
new WalkExperimentUi(walkChoice, engineFiles.allBytes).bind();
void switchToWaitingVersion(isIdle);
recordingUi.bind();
void recordingUi.offerUnfinished();
void checkCapabilities();
