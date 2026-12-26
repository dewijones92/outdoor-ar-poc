import { WebEighthWall, type WebEngine, type WebWalk } from '../../brain';
import { requestMotionPermission } from '../../sensors/orientation';
import type { OpenedWalk, WalkFrames, WalkSetting } from '../walkFrames';
import { CameraCanvas } from './cameraCanvas';
import { EighthWallWalk } from './eighthWallWalk';
import type { EngineFiles } from './engineFiles';
import { loadEngine } from './engineLoader';
import { EngineProblem } from './engineProblem';
import type { Xr8 } from './xr8Types';

export class EighthWallFrames implements WalkFrames {
  private readonly wall: WebEighthWall;
  private readonly canvas: CameraCanvas;

  constructor(
    engine: WebEngine,
    private readonly walk: WebWalk,
    private readonly files: EngineFiles,
    scene: HTMLCanvasElement,
    private readonly noteVersion: (version: string) => void,
  ) {
    this.wall = new WebEighthWall(engine);
    this.canvas = new CameraCanvas(scene);
  }

  async open({ releaseCamera, abandoned }: WalkSetting): Promise<OpenedWalk> {
    const motion = await requestMotionPermission();
    if (motion !== 'allowed') throw new EngineProblem(this.wall.motionRefused, motion);
    const xr8 = await this.getEngine(abandoned);
    this.noteVersion(`package ${this.files.version}, says ${xr8.version()}`);
    releaseCamera();
    return new EighthWallWalk(xr8, this.wall, this.walk, this.canvas);
  }

  private async getEngine(abandoned: AbortSignal): Promise<Xr8> {
    try {
      await this.files.download((done, all) => this.wall.downloading(done, all), abandoned);
    } catch (error) {
      throw new EngineProblem(this.wall.notDownloaded, error);
    }
    this.wall.opening();
    try {
      return await loadEngine(this.files.scriptUrl, abandoned);
    } catch (error) {
      throw new EngineProblem(this.wall.broken, error);
    }
  }
}
