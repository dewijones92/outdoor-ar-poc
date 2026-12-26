// The parts of the XR8 programming interface that this app uses, written from the public documentation at
// https://8thwall.org/docs. The engine's package has no type definitions of its own.
export interface Xr8Vector {
  readonly x: number;
  readonly y: number;
  readonly z: number;
}

export interface Xr8Quaternion extends Xr8Vector {
  readonly w: number;
}

export interface Xr8Reality {
  readonly rotation?: Xr8Quaternion;
  readonly position?: Xr8Vector;
  readonly intrinsics?: ArrayLike<number>;
  readonly trackingStatus?: string;
  readonly trackingReason?: string;
}

export interface Xr8CanvasSize {
  readonly canvasWidth: number;
  readonly canvasHeight: number;
}

export interface Xr8CameraStatus {
  readonly status: string;
  readonly stream?: MediaStream;
}

export interface Xr8Update {
  readonly processCpuResult?: { readonly reality?: Xr8Reality | null };
}

export interface Xr8PipelineModule {
  readonly name: string;
  readonly onCameraStatusChange?: (change: Xr8CameraStatus) => void;
  readonly onStart?: (size: Xr8CanvasSize) => void;
  readonly onCanvasSizeChange?: (size: Xr8CanvasSize) => void;
  readonly onUpdate?: (update: Xr8Update) => void;
  readonly onRender?: () => void;
  readonly onException?: (error: unknown) => void;
}

export interface Xr8ControllerOptions {
  readonly scale: 'absolute' | 'responsive';
  readonly leftHandedAxes: boolean;
  readonly mirroredDisplay: boolean;
  readonly disableWorldTracking: boolean;
}

export interface Xr8SceneCamera {
  readonly cam: {
    readonly pixelRectWidth: number;
    readonly pixelRectHeight: number;
    readonly nearClipPlane: number;
    readonly farClipPlane: number;
  };
  readonly origin: Xr8Vector;
  readonly facing: Xr8Quaternion;
}

export interface Xr8 {
  readonly GlTextureRenderer: { pipelineModule(): Xr8PipelineModule };
  readonly XrController: {
    pipelineModule(): Xr8PipelineModule;
    configure(options: Xr8ControllerOptions): void;
    updateCameraProjectionMatrix(camera: Xr8SceneCamera): void;
    recenter(): void;
  };
  readonly XrConfig: { device(): { readonly MOBILE: string } };
  loadChunk(name: 'slam'): Promise<unknown>;
  initialize(): Promise<unknown>;
  addCameraPipelineModules(modules: readonly Xr8PipelineModule[]): void;
  clearCameraPipelineModules(): void;
  run(options: { readonly canvas: HTMLCanvasElement; readonly allowedDevices: string }): void;
  stop(): void;
  version(): string;
}

export type Xr8Window = Window & { XR8?: Xr8 };
