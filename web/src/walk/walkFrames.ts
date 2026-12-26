import type { DrawTarget } from '../render/sceneRenderer';

export interface WalkPicture {
  readonly gl: WebGL2RenderingContext;
  readonly draw: (target: DrawTarget, nowMs: number) => void;
}

export interface PlayingWalk {
  run(): void;
  stop(): void;
}

export interface OpenedWalk {
  readonly ended: Promise<string | null>;
  end(): void;
  prepare(picture: WalkPicture): Promise<PlayingWalk>;
  startAgain?(): void;
}

export interface WalkSetting {
  readonly root: HTMLElement;
  readonly releaseCamera: () => void;
  readonly abandoned: AbortSignal;
}

// Browsers only hand out AR sessions and motion sensors while they handle the tap, so `open` has to ask for them
// before it awaits anything.
export interface WalkFrames {
  open(setting: WalkSetting): Promise<OpenedWalk>;
}
