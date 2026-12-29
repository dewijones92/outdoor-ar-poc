import { combineBannerText } from './bannerText';
import {
  WebCameraMatch,
  WebEngine,
  WebSceneLight,
  WebShellTexts,
  WebSphere,
  assetCatalog,
  type WebDraw,
  type WebSceneFile,
  type WebSceneSummary,
} from './brain';
import { followPicture, startRearCamera, stopCamera } from './camera';
import { CameraMatchUi } from './cameraMatch';
import {
  COMPASS_TYPES,
  CapabilityIds,
  MOTION_TYPES,
  isCompassReading,
  isMotionReading,
  waitForEvent,
} from './capabilities/detect';
import type { CapabilityNotices } from './capabilities/noticeView';
import type { Diagnostics } from './diagnostics/diagnostics';
import { button, element } from './dom';
import { buzz } from './haptics';
import { askToKeepStorage } from './keepStorage';
import { LensUi } from './lensUi';
import { OffscreenUi } from './offscreenUi';
import { PhoneAccessUi } from './phoneAccessUi';
import { PhotoUi } from './photo/photoUi';
import { drawAssetPictures } from './render/assetPictures';
import { SceneRenderer, type DrawTarget } from './render/sceneRenderer';
import { SlowestPicture } from './render/slowestPicture';
import { askForNewName, askToDelete } from './sceneSheets';
import { SCENE_KEY_PREFIX, SceneStore } from './sceneStore';
import { openSheet } from './sheets';
import { LocationPermission } from './sensors/locationPermission';
import {
  requestMotionPermission,
  startOrientation,
  type MotionAnswer,
  type OrientationFeed,
} from './sensors/orientation';
import { SurveyRun } from './sensors/survey';
import { SphereUi } from './sphere/sphereUi';
import { ScreenAwake } from './wakeLock';
import type { OtherApps } from './walk/otherApps';
import { WalkUi, type WalkParts } from './walk/walkUi';

const MOTION_PROBE_MS = 2_500;
const COMPASS_PROBE_MS = 4_000;
const TAP_SLOP_CSS_PX = 10;
const WRITE_RETRY_MS = 3_000;

type WriteOutcome = 'saved' | 'unchanged' | 'conflict' | 'failed';

interface QueuedRemoval {
  baseline: string | null;
  draftJson: string | null;
}

const browserTimers = {
  setTimeout: (callback: () => void, ms: number) => window.setTimeout(callback, ms),
  clearTimeout: (handle: unknown) => window.clearTimeout(handle as number),
};

export class App {
  private readonly engine = new WebEngine();
  private readonly texts = new WebShellTexts();
  private readonly store: SceneStore;
  private readonly video = element<HTMLVideoElement>('camera');
  private readonly canvas = element<HTMLCanvasElement>('scene');
  private readonly awake = new ScreenAwake(navigator.wakeLock);
  private readonly light = new WebSceneLight(this.engine);
  private readonly cameraMatch = new CameraMatchUi(new WebCameraMatch(this.engine), this.light, this.video);
  private readonly offscreen = new OffscreenUi();
  private readonly access = new PhoneAccessUi(() => void this.askAgain());
  private readonly lens: LensUi;
  private readonly sphere: SphereUi;
  private readonly walk: WalkUi;
  private readonly photo: PhotoUi;
  private readonly location = new LocationPermission();
  private readonly assetImages = new Map<string, HTMLImageElement>();
  private assetPicturesAsked = false;
  private keepStorageAsked = false;
  private stopFollowingPicture: (() => void) | null = null;
  private renderer: SceneRenderer | null = null;
  private readonly slowestPicture = new SlowestPicture();
  private survey: SurveyRun | null = null;
  private orientation: OrientationFeed | null = null;
  private motion: MotionAnswer | null = null;
  private cameraGeneration = 0;
  private suspended = false;
  private stopped = false;
  private lastChange = -1;
  private orientationReadings = 0;
  private readonly knownJson = new Map<string, string>();
  private readonly pendingWrites = new Map<string, WebSceneFile>();
  private readonly pendingRemovals = new Map<string, QueuedRemoval>();
  private lastFailedWriteMs = Number.NEGATIVE_INFINITY;
  private lastFailedRemovalMs = Number.NEGATIVE_INFINITY;
  // The "not saved" warning lives here on its own: it describes queued
  // work, so nothing else may overwrite it while a queue is non-empty.
  private storageMessage: string | null = null;
  // The stale-scene notice (changed/deleted elsewhere) has its own slot
  // so it can be shown alongside the warning instead of replacing it.
  private noticeMessage: string | null = null;

  constructor(
    private readonly notices: CapabilityNotices,
    private readonly diagnostics: Diagnostics,
    private readonly otherApps: OtherApps,
    walkParts: WalkParts,
  ) {
    this.store = new SceneStore(window.localStorage);
    this.lens = new LensUi(this.engine, this.texts, this.cameraMatch, diagnostics.fact, () => this.renderHud());
    this.sphere = new SphereUi(new WebSphere(this.engine), {
      renderer: () => this.renderer,
      diagnostics,
      onChanged: () => this.renderHud(),
      onKept: () => this.askOnceToKeepStorage(),
      openOtherApp: (action) => otherApps.open(action),
    });
    this.walk = new WalkUi(this.engine, walkParts, {
      scene: this.canvas,
      renderer: () => this.renderer,
      light: this.light,
      diagnostics,
      draw: (target) => this.drawWalk(target),
      releaseCamera: () => this.releaseCamera(),
      backToLookingAround: () => this.backToLookingAround(),
      onChanged: () => this.renderHud(),
    });
    this.photo = new PhotoUi(this.engine, {
      video: this.video,
      scene: this.canvas,
      renderer: () => this.renderer,
      isWalking: () => !this.walk.isOff,
      draw: (draws, nowMs) => this.paint(draws, nowMs, null),
      putScreenBack: () => {
        this.resize();
        this.draw(null);
      },
      openOtherApp: (action) => otherApps.open(action),
    });
    otherApps.leaveFirstWith(() => this.walk.leaveForOtherApp());
  }

  async start(): Promise<void> {
    this.bindLifecycle();
    const motion = await this.askForMotion();
    this.refreshFromStorage('start');
    this.lens.restore();
    element('start').hidden = true;
    element('ar').hidden = false;
    document.documentElement.classList.add('in-ar');

    this.renderer = SceneRenderer.create(this.canvas, () => void this.sphere.redraw());
    if (!this.renderer) this.notices.report(CapabilityIds.webgl2);

    this.watchMotion(motion === 'allowed');
    this.watchCompass();
    if (document.hidden) {
      // The page was hidden while permission was pending: stay suspended, and let the
      // lifecycle handler start the sensors when the page becomes visible again.
      this.suspended = true;
      this.engine.pause();
    } else {
      this.engine.resume();
      this.startSensors();
    }

    this.bindControls();
    this.bindGestures();
    this.resize();
    window.addEventListener('resize', () => this.resize());
    requestAnimationFrame(this.frame);
    this.walk.bind();
    void this.location.watch();
    void this.sphere.findKept();
  }

  stop(): void {
    this.suspend('stopped');
    this.stopped = true;
  }

  private bindLifecycle(): void {
    document.addEventListener('visibilitychange', () => {
      if (document.hidden) this.suspend('hidden');
      else this.resumeAfterHide('visible');
    });
    window.addEventListener('pagehide', () => this.suspend('pagehide'));
    window.addEventListener('pageshow', (event) => {
      if (event.persisted && !document.hidden) this.resumeAfterHide('pageshow');
    });
    window.addEventListener('storage', (event) => {
      if (event.key !== null && !event.key.startsWith(SCENE_KEY_PREFIX)) return;
      this.refreshFromStorage(`storage-event key=${event.key ?? 'cleared'}`);
      this.renderHud();
    });
  }

  private startSensors(): void {
    // A hide/show during the motion-permission wait can already have started a
    // feed; never leave a replaced feed running.
    this.startMotion();
    void this.awake.keep();
    if (this.walk.isOff) this.startCamera();
  }

  private startMotion(): void {
    this.orientation?.stop();
    this.orientation = startOrientation(this.engine, this.diagnostics.motion, () => this.motionRead());
  }

  // Some versions of Chrome answer "denied" and still send readings. Then the view does follow the phone.
  private motionRead(): void {
    this.orientationReadings++;
    if (this.motion !== 'refused') return;
    this.motion = 'allowed';
    this.access.motionAnswered(false);
    console.info('dewidebug [orientation] readings arrive although the answer was a refusal');
  }

  private async askForMotion(): Promise<MotionAnswer> {
    this.motion = await requestMotionPermission();
    this.access.motionAnswered(this.motion === 'refused');
    return this.motion;
  }

  private async askAgain(): Promise<void> {
    const wasRefused = this.motion === 'refused';
    const motion = await this.askForMotion();
    if (this.suspended || this.stopped || !this.walk.isOff) return;
    if (wasRefused && motion === 'allowed') this.startMotion();
    if (!this.video.srcObject) this.startCamera();
  }

  private startCamera(): void {
    const generation = ++this.cameraGeneration;
    this.access.cameraOpening();
    void startRearCamera(
      this.video,
      () => !this.suspended && generation === this.cameraGeneration,
      (stream) => {
        this.access.cameraShown();
        stream.getVideoTracks()[0]?.addEventListener('ended', () => this.cameraTaken(generation));
        this.diagnostics.cameraStarted(stream);
        this.stopFollowingPicture = followPicture(this.video, {
          started: (width, height) => this.engine.pictureStarted(width, height),
          shown: (width, height, capturedAtMs, shownAtMs) => {
            this.engine.pictureShown(width, height, capturedAtMs, shownAtMs);
            this.cameraMatch.pictureShown();
          },
        });
      },
    ).then((result) => {
      console.info(`[camera] start result=${result.kind} generation=${generation}`);
      if (result.kind !== 'failed') return;
      this.notices.report(CapabilityIds.camera);
      if (generation === this.cameraGeneration) this.access.cameraFailed(result.errorName);
    });
  }

  private cameraTaken(generation: number): void {
    if (generation !== this.cameraGeneration) return;
    const openAgain = this.access.cameraTaken();
    this.putCameraDown();
    if (openAgain) this.startCamera();
  }

  private stopSensors(): void {
    this.orientation?.stop();
    this.orientation = null;
    void this.awake.letGo();
    this.releaseCamera();
    this.diagnostics.framesPaused();
    if (this.survey) {
      console.info(`[survey] paused id=${this.survey.surveyId}`);
      this.survey.stop();
      this.survey = null;
    }
  }

  private releaseCamera(): void {
    this.access.cameraPutAway();
    this.putCameraDown();
  }

  private putCameraDown(): void {
    this.cameraGeneration++;
    this.stopFollowingPicture?.();
    this.stopFollowingPicture = null;
    this.engine.pictureStopped();
    stopCamera(this.video);
    this.diagnostics.cameraStopped();
  }

  private backToLookingAround(): void {
    this.resize();
    if (!this.suspended && !this.stopped && !this.video.srcObject) this.startCamera();
  }

  private suspend(reason: string): void {
    if (this.suspended || this.stopped) return;
    this.suspended = true;
    console.info(`[app] suspend reason=${reason} pendingWrites=${this.pendingWrites.size}`);
    this.persistActiveScene(true);
    this.photo.interrupt();
    this.walk.interrupt();
    this.offscreen.clear();
    this.stopSensors();
    this.engine.pause();
  }

  private resumeAfterHide(reason: string): void {
    if (!this.suspended || this.stopped) return;
    this.suspended = false;
    console.info(`[app] resume reason=${reason}`);
    this.engine.resume();
    this.startSensors();
    this.sphere.directionLost();
  }

  private watchMotion(allowed: boolean): void {
    if (!allowed) {
      this.notices.report(CapabilityIds.motionSensors);
      return;
    }
    void waitForEvent(window, MOTION_TYPES, isMotionReading, MOTION_PROBE_MS, browserTimers).then((seen) => {
      const sensorReadings = this.orientationReadings > 0;
      console.info(`[capabilities] motion probe seenEvent=${seen} orientationReadings=${this.orientationReadings}`);
      if (!seen && !sensorReadings) this.notices.report(CapabilityIds.motionSensors);
    });
  }

  private watchCompass(): void {
    void waitForEvent(window, COMPASS_TYPES, isCompassReading, COMPASS_PROBE_MS, browserTimers).then((seen) => {
      console.info(`[capabilities] compass probe seen=${seen}`);
      if (!seen) this.notices.report(CapabilityIds.compass);
    });
  }

  private readonly frame = () => {
    requestAnimationFrame(this.frame);
    if (this.suspended) return;
    this.keepUp();
    if (!this.walk.isDrawing) this.draw(null);
  };

  private keepUp(): void {
    this.syncSurvey();
    this.retryPendingWrites();
    this.retryPendingRemovals();
    const change = this.engine.changeCount();
    if (change !== this.lastChange) {
      this.lastChange = change;
      this.engine.drainLog().forEach((line) => console.info(`[placement] ${line}`));
      this.persistActiveScene();
      this.renderHud();
    }
  }

  private drawWalk(target: DrawTarget): void {
    if (!this.suspended) this.keepUp();
    this.draw(target);
  }

  private draw(target: DrawTarget | null): void {
    const nowMs = performance.now();
    this.paint(this.engine.draws(nowMs), nowMs, target);
    this.offscreen.render(this.engine.offScreenIndicators());
    this.slowestPicture.drawn(nowMs);
    this.light.drainNews().forEach((line) => console.info(line));
    this.lens.noteLens();
    this.diagnostics.frame(this.engine, this.survey !== null);
  }

  private paint(draws: WebDraw[], nowMs: number, target: DrawTarget | null): void {
    const light = this.light.at(nowMs);
    const shadows = this.light.shadows() ?? null;
    this.renderer?.draw({ draws, light, shadows, sphere: this.sphere.draw() }, target);
  }

  private resize(): void {
    const ratio = window.devicePixelRatio || 1;
    const width = Math.max(1, Math.round(this.canvas.clientWidth * ratio));
    const height = Math.max(1, Math.round(this.canvas.clientHeight * ratio));
    this.renderer?.resize(width, height);
    this.engine.resize(width, height);
  }

  private syncSurvey(): void {
    const id = this.engine.surveyId();
    if (this.survey && this.survey.surveyId !== id) {
      this.survey.stop();
      this.survey = null;
    }
    if (id !== 0 && !this.survey) {
      this.survey = new SurveyRun(this.engine, id, {
        mayUseLocation: () => !this.walk.coversThePhone || !this.location.wouldAsk,
        onChanged: () => {
          this.persistActiveScene(true);
          this.renderHud();
        },
        onLocationDenied: () => this.notices.report(CapabilityIds.location),
        onFix: (coords, ageMs) => this.diagnostics.location(coords, ageMs),
      });
      this.survey.start();
    }
  }

  private refreshFromStorage(reason: string): void {
    const records = this.store.loadAll();
    const active = this.engine.activeSceneFile();
    if (active) {
      const known = this.knownJson.get(active.id);
      const stored = records.find((record) => record.id === active.id)?.json ?? null;
      if (known !== undefined && stored !== known) this.closeStale(active.id, stored);
    }
    const previous = new Map(this.knownJson);
    this.knownJson.clear();
    records.forEach((record) => this.knownJson.set(record.id, record.json));
    this.pendingWrites.forEach((_, id) => {
      const before = previous.get(id);
      if (before === undefined) this.knownJson.delete(id);
      else this.knownJson.set(id, before);
    });
    const files = new Map(records.map((record) => [record.id, record.json]));
    this.pendingWrites.forEach((file, id) => files.set(id, file.json));
    const loaded = this.engine.loadScenes([...files.values()]);
    console.info(
      `[scenes] refreshed reason=${reason} stored=${records.length} pending=${this.pendingWrites.size} loaded=${loaded}`,
    );
  }

  private closeStale(id: string, stored: string | null): void {
    const deleted = stored === null;
    this.pendingWrites.delete(id);
    this.pendingRemovals.delete(id);
    this.clearSettledStorageMessage();
    const wasActive = this.engine.activeSceneFile()?.id === id;
    console.warn(`[scenes] stale scene id=${id} ${deleted ? 'deleted' : 'changed'} elsewhere closedHere=${wasActive}`);
    if (!wasActive) return;
    this.engine.closeScene();
    this.noticeMessage = deleted ? this.texts.deletedElsewhere : this.texts.changedElsewhere;
  }

  private write(file: WebSceneFile): WriteOutcome {
    this.noteWriteAgainstQueuedRemoval(file);
    const known = this.knownJson.get(file.id);
    if (known === file.json) {
      this.pendingWrites.delete(file.id);
      return 'unchanged';
    }
    const result = this.store.saveIfUnchanged(file, known ?? null);
    if (result.kind === 'saved') {
      this.knownJson.set(file.id, file.json);
      this.pendingWrites.delete(file.id);
      const queued = this.pendingRemovals.get(file.id);
      if (queued && file.json === queued.draftJson) queued.baseline = file.json;
      this.clearSettledStorageMessage();
      this.askOnceToKeepStorage();
      return 'saved';
    }
    if (result.kind === 'conflict') {
      this.closeStale(file.id, result.stored);
      this.refreshFromStorage('conflict');
      return 'conflict';
    }
    this.pendingWrites.set(file.id, file);
    this.lastFailedWriteMs = performance.now();
    this.storageMessage = this.texts.notSaved;
    console.warn(`[scenes] kept for retry id=${file.id} pendingWrites=${this.pendingWrites.size}`);
    return 'failed';
  }

  private askOnceToKeepStorage(): void {
    if (this.keepStorageAsked) return;
    this.keepStorageAsked = true;
    void askToKeepStorage(navigator.storage);
  }

  private noteWriteAgainstQueuedRemoval(file: WebSceneFile): void {
    const queued = this.pendingRemovals.get(file.id);
    if (!queued) return;
    if (file.json !== queued.draftJson) {
      // Edited again after the delete was confirmed: the delete no longer stands.
      this.pendingRemovals.delete(file.id);
      console.info(`[scenes] queued delete withdrawn id=${file.id}: edited again`);
      this.clearSettledStorageMessage();
    }
  }

  // The live scene is the newest draft there is: a queued write can lag
  // behind it (an edit that has not been persisted yet), so anywhere a
  // draft is captured or compared, the active scene wins and the queued
  // write is only the fallback for a scene that is not open.
  private newestDraftJson(id: string, fallback: string | null): string | null {
    const active = this.engine.activeSceneFile();
    if (active && active.id === id) return active.json;
    return this.pendingWrites.get(id)?.json ?? fallback;
  }

  // Once nothing is left queued, a "not saved" warning has nothing left to
  // warn about; every path that can empty the queues calls this so the
  // warning cannot outlive the state it described.
  private clearSettledStorageMessage(): void {
    if (
      this.pendingWrites.size === 0 &&
      this.pendingRemovals.size === 0 &&
      this.storageMessage === this.texts.notSaved
    ) {
      this.storageMessage = null;
    }
  }

  private writeAndRefresh(file: WebSceneFile, reason: string): void {
    if (this.write(file) === 'saved') this.refreshFromStorage(reason);
  }

  private deleteScene(id: string): void {
    const baseline = this.knownJson.get(id) ?? null;
    const result = this.store.removeIfUnchanged(id, baseline);
    if (result.kind === 'removed') {
      this.finishRemoval(id);
      this.refreshFromStorage('deleted');
      return;
    }
    if (result.kind === 'changed') {
      // Another tab saved a newer copy after our last refresh: keep it, and
      // let the refresh show the current record instead of deleting over it.
      console.warn(`[scenes] delete not done id=${id}: changed elsewhere`);
      this.refreshFromStorage('delete-changed');
      return;
    }
    // The browser refused the removal, so the durable record is still there.
    // Keep the scene open with its pending write untouched and retry the
    // removal alongside the pending writes until it goes through. The queued
    // entry keeps the revision it may delete and the draft as it stood when
    // the delete was confirmed, so a later change by anyone — another tab's
    // save, or a new edit here — stops the retry instead of being erased.
    const draftJson = this.newestDraftJson(id, baseline);
    this.pendingRemovals.set(id, { baseline, draftJson });
    this.lastFailedRemovalMs = performance.now();
    this.storageMessage = this.texts.notSaved;
    console.warn(`[scenes] delete kept for retry id=${id}`);
  }

  private finishRemoval(id: string): void {
    this.pendingRemovals.delete(id);
    this.pendingWrites.delete(id);
    this.knownJson.delete(id);
    if (this.engine.activeSceneFile()?.id === id) this.engine.closeScene();
    this.clearSettledStorageMessage();
  }

  private retryPendingRemovals(): void {
    if (this.pendingRemovals.size === 0) return;
    if (performance.now() - this.lastFailedRemovalMs < WRITE_RETRY_MS) return;
    console.info(`[scenes] retrying pendingRemovals=${this.pendingRemovals.size}`);
    let settled = false;
    for (const [id, queued] of [...this.pendingRemovals]) {
      if (this.pendingRemovals.get(id) !== queued) continue;
      const draftJson = this.newestDraftJson(id, queued.draftJson);
      if (draftJson !== queued.draftJson) {
        // Edited again after the delete was confirmed: the delete no longer stands.
        this.pendingRemovals.delete(id);
        console.info(`[scenes] queued delete withdrawn id=${id}: edited again`);
        this.clearSettledStorageMessage();
        continue;
      }
      const result = this.store.removeIfUnchanged(id, queued.baseline);
      if (result.kind === 'removed') {
        this.finishRemoval(id);
        settled = true;
      } else if (result.kind === 'changed') {
        // Another tab saved a newer copy: a queued delete must never erase it.
        this.pendingRemovals.delete(id);
        console.warn(`[scenes] queued delete abandoned id=${id}: changed elsewhere`);
        this.clearSettledStorageMessage();
        settled = true;
      } else {
        this.lastFailedRemovalMs = performance.now();
      }
    }
    if (settled) {
      this.refreshFromStorage('delete-retry');
      if (element<HTMLDialogElement>('scenes-dialog').open) this.renderSceneList();
      this.renderHud();
    }
  }

  private retryDue(): boolean {
    return performance.now() - this.lastFailedWriteMs >= WRITE_RETRY_MS;
  }

  private persistActiveScene(force = false): void {
    const file = this.engine.activeSceneFile();
    if (!file) return;
    if (!force && this.pendingWrites.has(file.id) && !this.retryDue()) {
      this.pendingWrites.set(file.id, file);
      return;
    }
    this.writeAndRefresh(file, 'saved-active');
  }

  private retryPendingWrites(): void {
    if (this.pendingWrites.size === 0 || !this.retryDue()) return;
    console.info(`[scenes] retrying pendingWrites=${this.pendingWrites.size}`);
    let saved = false;
    for (const [id, file] of [...this.pendingWrites]) {
      // A conflict on an earlier entry refreshes from storage, which can drop
      // a later entry (its scene changed or deleted elsewhere); never submit
      // a draft that refresh has already discarded.
      if (this.pendingWrites.get(id) !== file) continue;
      const active = this.engine.activeSceneFile();
      const latest = active && active.id === id ? active : file;
      if (this.write(latest) === 'saved') saved = true;
    }
    if (saved) this.refreshFromStorage('retry');
    this.renderHud();
  }

  private beforeSceneSwitch(): void {
    this.persistActiveScene(true);
    this.noticeMessage = null;
    if (this.storageMessage !== this.texts.notSaved) this.storageMessage = null;
  }

  private renderHud(): void {
    const view = this.engine.view();
    const activeId = this.engine.activeSceneFile()?.id;
    const unsaved = activeId !== undefined && this.pendingWrites.has(activeId);
    const status = unsaved ? this.texts.notSaved : view.status ?? '';
    element('scene-name').textContent = view.sceneName ?? 'No scene open';
    element('scene-status').textContent = status;
    const warning = this.storageMessage !== status ? this.storageMessage : null;
    const bannerText = combineBannerText(view.banner, this.noticeMessage, warning);
    const banner = element('banner');
    banner.textContent = bannerText ?? '';
    banner.hidden = !bannerText;

    this.walk.render();
    this.photo.walkChanged();

    const open = view.sceneName != null;
    const aligning = view.tool === 'align';
    const lensHasTheBar = this.lens.render();
    const barIsTaken = this.sphere.render(!lensHasTheBar) || lensHasTheBar;
    element('toolbar-stack').hidden = barIsTaken;
    element('toolbar-closed').hidden = open || barIsTaken;
    element('toolbar-open').hidden = !open;
    element('toolbar-align').hidden = !open || !aligning;
    element('toolbar-selected').hidden = !open || aligning || view.selectedObjectName == null;
    element('selected-name').textContent = view.selectedObjectName ?? '';
    element('align-button').classList.toggle('active', aligning);
    element<HTMLButtonElement>('save-spot-button').disabled = !view.canSurvey;
    element<HTMLButtonElement>('locate-button').disabled = !view.canLocateAgain;
  }

  private bindControls(): void {
    const actions: Record<string, () => void> = {
      'show-scenes': () => this.showScenes(),
      'new-scene': () => this.showScenes(true),
      'show-assets': () => this.showAssets(),
      'toggle-align': () => this.engine.toggleAlign(),
      'save-spot': () => this.withLocation(() => this.engine.saveSpot()),
      'locate-again': () => this.withLocation(() => this.engine.locateAgain()),
      'close-scene': () => {
        this.beforeSceneSwitch();
        this.engine.closeScene();
      },
      'duplicate-object': () => {
        this.engine.duplicateSelected(Date.now());
        buzz('placed');
      },
      'delete-object': () => {
        this.engine.deleteSelected(Date.now());
        buzz('deleted');
      },
      'clear-selection': () => this.engine.clearSelection(),
      'show-lens': () => this.lens.open(),
      'start-lens': () => this.lens.start(),
      'cancel-lens': () => this.engine.cancelLensSetup(),
      'reset-lens': () => this.lens.reset(),
      ...this.access.actions,
      ...this.sphere.actions,
      ...this.walk.actions,
      ...this.photo.actions,
    };
    document.querySelectorAll<HTMLButtonElement>('[data-action]').forEach((control) => {
      const action = control.dataset.action ?? '';
      control.addEventListener('click', () => {
        this.diagnostics.event('button', action);
        actions[action]?.();
      });
    });
    document.querySelectorAll<HTMLButtonElement>('[data-move]').forEach((control) => {
      const move = control.dataset.move ?? '';
      control.addEventListener('click', () => {
        this.diagnostics.event('button', `move ${move}`);
        this.engine.moveScene(move);
      });
    });
    element<HTMLFormElement>('new-scene-form').addEventListener('submit', (event) => {
      event.preventDefault();
      element<HTMLDialogElement>('scenes-dialog').close();
      this.withLocation(() => this.createScene());
    });
    this.renderAssetPicker();
    this.sphere.bind();
    this.photo.bind();
  }

  private withLocation(action: () => void): void {
    if (this.location.wouldAsk) this.otherApps.open(action);
    else action();
  }

  private createScene(): void {
    const input = element<HTMLInputElement>('new-scene-name');
    this.beforeSceneSwitch();
    const file = this.engine.createScene(input.value, Date.now());
    input.value = '';
    this.writeAndRefresh(file, 'created');
    this.renderHud();
  }

  private showScenes(focusName = false): void {
    this.renderSceneList();
    openSheet(element<HTMLDialogElement>('scenes-dialog'));
    if (focusName) element<HTMLInputElement>('new-scene-name').focus();
  }

  private renderSceneList(): void {
    const list = element('scene-list');
    list.replaceChildren();
    const scenes = this.engine.scenes();
    element('scene-list-empty').hidden = scenes.length > 0;
    for (const scene of scenes) {
      const item = document.createElement('li');
      const label = document.createElement('span');
      label.textContent = `${scene.name} (${scene.summary})`;
      item.append(
        label,
        button('Open', () => {
          this.beforeSceneSwitch();
          this.engine.openScene(scene.id);
          element<HTMLDialogElement>('scenes-dialog').close();
        }),
        button('Rename', () => void this.renameScene(scene)),
        button('Duplicate', () => {
          const copy = this.engine.duplicatedSceneFile(scene.id, Date.now());
          if (copy) this.writeAndRefresh(copy, 'duplicated');
          this.renderSceneList();
          this.renderHud();
        }),
        button('Delete', () => void this.confirmAndDelete(scene)),
      );
      list.append(item);
    }
  }

  private async renameScene(scene: WebSceneSummary): Promise<void> {
    const name = await askForNewName(scene.name);
    const renamed = name ? this.engine.renamedSceneFile(scene.id, name, Date.now()) : null;
    if (!renamed) return;
    this.writeAndRefresh(renamed, 'renamed');
    this.showChangedSceneList();
  }

  private async confirmAndDelete(scene: WebSceneSummary): Promise<void> {
    if (!(await askToDelete(scene.name))) return;
    this.deleteScene(scene.id);
    buzz('deleted');
    this.showChangedSceneList();
  }

  private showChangedSceneList(): void {
    this.renderSceneList();
    this.renderHud();
    element('scenes-title').focus();
  }

  private showAssets(): void {
    openSheet(element<HTMLDialogElement>('assets-dialog'));
    if (this.assetPicturesAsked) return;
    this.assetPicturesAsked = true;
    drawAssetPictures(this.assetImages);
  }

  private renderAssetPicker(): void {
    const host = element('asset-groups');
    const groups = new Map<string, HTMLElement>();
    for (const asset of assetCatalog()) {
      let group = groups.get(asset.category);
      if (!group) {
        const section = document.createElement('section');
        const heading = document.createElement('h3');
        heading.textContent = asset.category;
        group = document.createElement('div');
        group.className = 'asset-grid';
        section.append(heading, group);
        host.append(section);
        groups.set(asset.category, group);
      }
      const choice = button(asset.name, () => {
        this.diagnostics.event('button', `place ${asset.id}`);
        this.engine.startPlacing(asset.id);
        element<HTMLDialogElement>('assets-dialog').close();
      });
      const image = document.createElement('img');
      image.alt = '';
      image.hidden = true;
      this.assetImages.set(asset.id, image);
      choice.prepend(image);
      group.append(choice);
    }
  }

  private bindGestures(): void {
    let pointerId: number | null = null;
    let startX = 0;
    let startY = 0;
    let lastX = 0;
    let movedFar = false;
    let draggingObject = false;
    const ratio = () => window.devicePixelRatio || 1;
    const local = (event: PointerEvent) => {
      const rect = this.canvas.getBoundingClientRect();
      return { x: (event.clientX - rect.left) * ratio(), y: (event.clientY - rect.top) * ratio() };
    };

    const place = (event: PointerEvent) => `at=${event.clientX.toFixed(0)},${event.clientY.toFixed(0)}`;

    this.canvas.addEventListener('pointerdown', (event) => {
      if (pointerId !== null) return;
      pointerId = event.pointerId;
      this.canvas.setPointerCapture(event.pointerId);
      startX = event.clientX;
      startY = event.clientY;
      lastX = event.clientX;
      movedFar = false;
      const point = local(event);
      draggingObject = this.engine.grab(point.x, point.y);
    });
    this.canvas.addEventListener('pointermove', (event) => {
      if (event.pointerId !== pointerId) return;
      if (!movedFar && Math.hypot(event.clientX - startX, event.clientY - startY) > TAP_SLOP_CSS_PX) {
        movedFar = true;
        this.diagnostics.event('drag-start', `${draggingObject ? 'object' : 'view'} ${place(event)}`);
      }
      if (!movedFar) return;
      if (draggingObject) {
        const point = local(event);
        this.engine.dragTo(point.x, point.y, Date.now());
      } else {
        this.engine.dragSideways((event.clientX - lastX) * ratio(), Date.now());
      }
      lastX = event.clientX;
    });
    const end = (event: PointerEvent, cancelled: boolean) => {
      if (event.pointerId !== pointerId) return;
      pointerId = null;
      this.engine.release();
      if (movedFar) this.diagnostics.event('drag-end', `${place(event)} cancelled=${cancelled}`);
      if (!cancelled && !movedFar) {
        const point = local(event);
        const outcome = this.engine.tap(point.x, point.y, Date.now());
        this.diagnostics.event('tap', `${place(event)} outcome=${outcome}`);
        buzz(outcome);
        if (outcome === 'lens-measured') this.lens.measured();
      }
    };
    this.canvas.addEventListener('pointerup', (event) => end(event, false));
    this.canvas.addEventListener('pointercancel', (event) => end(event, true));
  }
}
