import { WebEngine, assetCatalog, type WebSceneFile } from './brain';
import { startRearCamera } from './camera';
import {
  COMPASS_TYPES,
  CapabilityIds,
  MOTION_TYPES,
  isCompassReading,
  isMotionReading,
  waitForEvent,
} from './capabilities/detect';
import type { CapabilityNotices } from './capabilities/noticeView';
import { SceneRenderer } from './render/sceneRenderer';
import { SceneStore } from './sceneStore';
import { requestMotionPermission, startOrientation } from './sensors/orientation';
import { SurveyRun } from './sensors/survey';

const MOTION_PROBE_MS = 2_500;
const COMPASS_PROBE_MS = 4_000;
const TAP_SLOP_CSS_PX = 10;

function element<T extends HTMLElement>(id: string): T {
  const found = document.getElementById(id);
  if (!found) throw new Error(`Missing element #${id}`);
  return found as T;
}

const browserTimers = {
  setTimeout: (callback: () => void, ms: number) => window.setTimeout(callback, ms),
  clearTimeout: (handle: unknown) => window.clearTimeout(handle as number),
};

export class App {
  private readonly engine = new WebEngine();
  private readonly store = new SceneStore(window.localStorage);
  private readonly video = element<HTMLVideoElement>('camera');
  private readonly canvas = element<HTMLCanvasElement>('scene');
  private renderer: SceneRenderer | null = null;
  private survey: SurveyRun | null = null;
  private lastChange = -1;
  private lastSavedJson = new Map<string, string>();
  private orientationReadings = 0;

  constructor(private readonly notices: CapabilityNotices) {}

  async start(): Promise<void> {
    const motionAllowed = await requestMotionPermission();
    element('start').hidden = true;
    element('ar').hidden = false;

    const loaded = this.engine.loadScenes(this.store.loadAll());
    console.info(`[scenes] loaded count=${loaded}`);
    this.renderer = SceneRenderer.create(this.canvas);
    if (!this.renderer) this.notices.report(CapabilityIds.webgl2);

    this.watchMotion(motionAllowed);
    this.watchCompass();
    startOrientation(this.engine, () => this.orientationReadings++);
    void startRearCamera(this.video).then((ok) => {
      if (!ok) this.notices.report(CapabilityIds.camera);
    });

    this.engine.resume();
    document.addEventListener('visibilitychange', () => {
      if (document.hidden) this.engine.pause();
      else this.engine.resume();
    });

    this.bindControls();
    this.bindGestures();
    this.resize();
    window.addEventListener('resize', () => this.resize());
    requestAnimationFrame(this.frame);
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
    this.syncSurvey();
    const change = this.engine.changeCount();
    if (change !== this.lastChange) {
      this.lastChange = change;
      this.engine.drainLog().forEach((line) => console.info(`[placement] ${line}`));
      this.persistActiveScene();
      this.renderHud();
    }
    this.renderer?.draw(this.engine.draws());
    requestAnimationFrame(this.frame);
  };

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
        onChanged: () => this.renderHud(),
        onLocationDenied: () => this.notices.report(CapabilityIds.location),
      });
      this.survey.start();
    }
  }

  private persistActiveScene(): void {
    const file = this.engine.activeSceneFile();
    if (file) this.save(file);
  }

  private save(file: WebSceneFile): void {
    if (this.lastSavedJson.get(file.id) === file.json) return;
    this.store.save(file);
    this.lastSavedJson.set(file.id, file.json);
    this.engine.loadScenes(this.store.loadAll());
  }

  private renderHud(): void {
    const view = this.engine.view();
    element('scene-name').textContent = view.sceneName ?? 'No scene open';
    element('scene-status').textContent = view.status ?? '';
    const banner = element('banner');
    banner.textContent = view.banner ?? '';
    banner.hidden = !view.banner;

    const open = view.sceneName != null;
    element('toolbar-closed').hidden = open;
    element('toolbar-open').hidden = !open;
    element('toolbar-align').hidden = !open || view.tool !== 'align';
    element('toolbar-selected').hidden = !open || view.selectedObjectName == null;
    element('selected-name').textContent = view.selectedObjectName ?? '';
    element('align-button').classList.toggle('active', view.tool === 'align');
    element<HTMLButtonElement>('save-spot-button').disabled = !view.canSurvey;
    element<HTMLButtonElement>('locate-button').disabled = !view.canLocateAgain;
  }

  private bindControls(): void {
    const actions: Record<string, () => void> = {
      'show-scenes': () => this.showScenes(),
      'new-scene': () => this.showScenes(true),
      'show-assets': () => this.showAssets(),
      'toggle-align': () => this.engine.toggleAlign(),
      'save-spot': () => this.engine.saveSpot(),
      'locate-again': () => this.engine.locateAgain(),
      'close-scene': () => this.engine.closeScene(),
      'duplicate-object': () => this.engine.duplicateSelected(Date.now()),
      'delete-object': () => this.engine.deleteSelected(Date.now()),
      'clear-selection': () => this.engine.clearSelection(),
    };
    document.querySelectorAll<HTMLButtonElement>('[data-action]').forEach((button) => {
      button.addEventListener('click', () => actions[button.dataset.action ?? '']?.());
    });
    document.querySelectorAll<HTMLButtonElement>('[data-move]').forEach((button) => {
      button.addEventListener('click', () => this.engine.moveScene(button.dataset.move ?? ''));
    });
    document.querySelectorAll<HTMLButtonElement>('dialog [data-close]').forEach((button) => {
      button.addEventListener('click', () => button.closest('dialog')?.close());
    });
    element<HTMLFormElement>('new-scene-form').addEventListener('submit', (event) => {
      event.preventDefault();
      const input = element<HTMLInputElement>('new-scene-name');
      const file = this.engine.createScene(input.value, Date.now());
      input.value = '';
      this.save(file);
      element<HTMLDialogElement>('scenes-dialog').close();
    });
    this.renderAssetPicker();
  }

  private showScenes(focusName = false): void {
    this.renderSceneList();
    const dialog = element<HTMLDialogElement>('scenes-dialog');
    dialog.showModal();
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
      const spot = scene.hasSavedSpot ? 'saved spot' : 'no saved spot';
      label.textContent = `${scene.name} (${scene.objectCount} objects, ${spot})`;
      item.append(
        label,
        this.button('Open', () => {
          this.engine.openScene(scene.id);
          element<HTMLDialogElement>('scenes-dialog').close();
        }),
        this.button('Rename', () => {
          const name = window.prompt('New name', scene.name);
          const renamed = name ? this.engine.renamedSceneFile(scene.id, name, Date.now()) : null;
          if (renamed) this.save(renamed);
          this.renderSceneList();
        }),
        this.button('Duplicate', () => {
          const copy = this.engine.duplicatedSceneFile(scene.id, Date.now());
          if (copy) this.save(copy);
          this.renderSceneList();
        }),
        this.button('Delete', () => {
          if (!window.confirm(`Delete ${scene.name}?`)) return;
          if (scene.isActive) this.engine.closeScene();
          this.store.remove(scene.id);
          this.lastSavedJson.delete(scene.id);
          this.engine.loadScenes(this.store.loadAll());
          this.renderSceneList();
        }),
      );
      list.append(item);
    }
  }

  private showAssets(): void {
    element<HTMLDialogElement>('assets-dialog').showModal();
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
      group.append(
        this.button(asset.name, () => {
          this.engine.startPlacing(asset.id);
          element<HTMLDialogElement>('assets-dialog').close();
        }),
      );
    }
  }

  private button(label: string, onClick: () => void): HTMLButtonElement {
    const button = document.createElement('button');
    button.type = 'button';
    button.textContent = label;
    button.addEventListener('click', onClick);
    return button;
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
      if (Math.hypot(event.clientX - startX, event.clientY - startY) > TAP_SLOP_CSS_PX) movedFar = true;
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
      if (!cancelled && !movedFar) {
        const point = local(event);
        this.engine.tap(point.x, point.y, Date.now());
      }
    };
    this.canvas.addEventListener('pointerup', (event) => end(event, false));
    this.canvas.addEventListener('pointercancel', (event) => end(event, true));
  }
}
