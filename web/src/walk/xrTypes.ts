export interface XrRigidTransform {
  readonly position: DOMPointReadOnly;
  readonly orientation: DOMPointReadOnly;
}

export interface XrView {
  readonly projectionMatrix: Float32Array;
  readonly transform: XrRigidTransform;
}

export interface XrPose {
  readonly transform: XrRigidTransform;
  readonly emulatedPosition: boolean;
}

export interface XrViewerPose extends XrPose {
  readonly views: readonly XrView[];
}

export type XrReferenceSpace = EventTarget;

export interface XrHitTestSource {
  cancel(): void;
}

export interface XrHitTestResult {
  getPose(baseSpace: XrReferenceSpace): XrPose | null | undefined;
}

// How far away the real things in the picture are, from the plane of the camera. It is only valid during its frame.
export interface XrDepthInformation {
  readonly width: number;
  readonly height: number;
  readonly data: ArrayBuffer;
  readonly rawValueToMeters: number;
  readonly normDepthBufferFromNormView: { readonly matrix: Float32Array };
}

export type XrLightProbe = EventTarget;

// The first three numbers are the light from all around, as red, green and blue.
export interface XrLightEstimate {
  readonly sphericalHarmonicsCoefficients: Float32Array;
  readonly primaryLightIntensity: DOMPointReadOnly;
}

export interface XrFrame {
  getLightEstimate?(probe: XrLightProbe): XrLightEstimate | null | undefined;
  getDepthInformation?(view: XrView): XrDepthInformation | null | undefined;
  getViewerPose(space: XrReferenceSpace): XrViewerPose | null | undefined;
  getHitTestResults(source: XrHitTestSource): readonly XrHitTestResult[];
}

export interface XrViewport {
  readonly x: number;
  readonly y: number;
  readonly width: number;
  readonly height: number;
}

export interface XrWebGlLayer {
  readonly framebuffer: WebGLFramebuffer | null;
  readonly framebufferWidth: number;
  readonly framebufferHeight: number;
  getViewport(view: XrView): XrViewport | null | undefined;
}

export type XrWebGlLayerConstructor = new (session: XrSession, gl: WebGL2RenderingContext) => XrWebGlLayer;

export interface XrSession extends EventTarget {
  readonly visibilityState: 'visible' | 'visible-blurred' | 'hidden';
  requestReferenceSpace(type: 'local' | 'viewer'): Promise<XrReferenceSpace>;
  requestHitTestSource(options: { space: XrReferenceSpace }): Promise<XrHitTestSource>;
  requestLightProbe?(): Promise<XrLightProbe>;
  requestAnimationFrame(callback: (timeMs: number, frame: XrFrame) => void): number;
  updateRenderState(state: { baseLayer: XrWebGlLayer }): void;
  end(): Promise<void>;
}

export interface XrSessionOptions {
  readonly requiredFeatures: readonly string[];
  readonly optionalFeatures: readonly string[];
  readonly depthSensing: {
    readonly usagePreference: readonly string[];
    readonly dataFormatPreference: readonly string[];
  };
  readonly domOverlay: { readonly root: Element };
}

export interface XrSystem {
  isSessionSupported(mode: string): Promise<boolean>;
  requestSession(mode: 'immersive-ar', options: XrSessionOptions): Promise<XrSession>;
}

export function xrSystemOf(nav: Navigator): XrSystem | null {
  return (nav as Navigator & { xr?: XrSystem }).xr ?? null;
}
