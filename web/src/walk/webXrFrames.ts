import type { WebRealThings, WebSceneLight, WebWalk } from '../brain';
import type { OpenedWalk, WalkFrames, WalkSetting } from './walkFrames';
import { WalkSession, askForSession, endSession } from './walkSession';
import type { XrSystem } from './xrTypes';

export class WebXrFrames implements WalkFrames {
  constructor(
    private readonly xr: XrSystem,
    private readonly walk: WebWalk,
    readonly realThings: WebRealThings,
    readonly light: WebSceneLight,
  ) {}

  async open({ root, releaseCamera }: WalkSetting): Promise<OpenedWalk> {
    releaseCamera();
    const session = await askForSession(this.xr, root);
    console.info('dewidebug [walk] session granted');
    return {
      ended: new Promise((resolve) => session.addEventListener('end', () => resolve(null), { once: true })),
      end: () => endSession(session),
      prepare: (picture) => WalkSession.prepare(session, this.walk, this, picture),
    };
  }
}
