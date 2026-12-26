import type { WebDraw, WebLight, WebSphereDraw } from '../brain';
import { MeshPainter } from './meshPainter';
import type { RealDepth } from './realDepthTexture';
import { SpherePainter } from './spherePainter';

const SMALLEST_WEBGL2_LIMIT = 2_048;

export interface DrawArea {
  readonly x: number;
  readonly y: number;
  readonly width: number;
  readonly height: number;
}

export interface DrawTarget {
  readonly framebuffer: WebGLFramebuffer | null;
  readonly viewport: DrawArea;
  readonly realDepth: RealDepth | null;
}

export interface ScenePicture {
  readonly draws: readonly WebDraw[];
  readonly light: WebLight;
  readonly sphere: WebSphereDraw | null;
}

export class SceneRenderer {
  // With antialiasing the browser averages the colours at an edge, and that average is only right for premultiplied
  // colour: otherwise the edge of an object over nothing, or over a half see-through picture, comes out dark.
  static create(canvas: HTMLCanvasElement, onRebuilt: () => void = () => {}): SceneRenderer | null {
    const gl = canvas.getContext('webgl2', { alpha: true, antialias: true, premultipliedAlpha: true });
    if (!gl) return null;
    try {
      return new SceneRenderer(canvas, gl, new MeshPainter(gl), onRebuilt);
    } catch (error) {
      console.error('[render] could not set up WebGL2', error);
      return null;
    }
  }

  readonly maxTextureSide: number;
  private spherePainter: SpherePainter | null = null;

  private constructor(
    private readonly canvas: HTMLCanvasElement,
    readonly gl: WebGL2RenderingContext,
    private painter: MeshPainter | null,
    private readonly onRebuilt: () => void,
  ) {
    this.maxTextureSide = Number(gl.getParameter(gl.MAX_TEXTURE_SIZE)) || SMALLEST_WEBGL2_LIMIT;
    canvas.addEventListener('webglcontextlost', this.onLost);
    canvas.addEventListener('webglcontextrestored', this.onRestored);
  }

  resize(widthPx: number, heightPx: number): void {
    if (this.canvas.width !== widthPx || this.canvas.height !== heightPx) {
      this.canvas.width = widthPx;
      this.canvas.height = heightPx;
    }
  }

  showSphere(picture: HTMLCanvasElement): void {
    if (!this.painter || this.gl.isContextLost()) {
      console.info('dewidebug [render] the picture waits until the graphics context is back');
      return;
    }
    this.spherePainter ??= new SpherePainter(this.gl);
    this.spherePainter.show(picture);
  }

  hideSphere(): void {
    this.spherePainter?.hide();
  }

  draw({ draws, light, sphere }: ScenePicture, target: DrawTarget | null = null): void {
    if (!this.painter) return;
    const area = target?.viewport ?? this.wholeCanvas;
    this.startPicture(target?.framebuffer ?? null, area);
    if (sphere) this.spherePainter?.draw(sphere);
    if (target?.realDepth) this.painter.drawBehind(draws, light, target.realDepth, area);
    else this.painter.draw(draws, light);
  }

  clear(): void {
    this.startPicture(null, this.wholeCanvas);
  }

  private startPicture(framebuffer: WebGLFramebuffer | null, area: DrawArea): void {
    const gl = this.gl;
    gl.bindFramebuffer(gl.FRAMEBUFFER, framebuffer);
    gl.viewport(area.x, area.y, area.width, area.height);
    gl.clearColor(0, 0, 0, 0);
    gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
  }

  private get wholeCanvas(): DrawArea {
    return { x: 0, y: 0, width: this.canvas.width, height: this.canvas.height };
  }

  dispose(): void {
    this.canvas.removeEventListener('webglcontextlost', this.onLost);
    this.canvas.removeEventListener('webglcontextrestored', this.onRestored);
    this.painter = null;
    this.spherePainter = null;
    this.gl.getExtension('WEBGL_lose_context')?.loseContext();
  }

  // A browser only restores a lost context when the loss event was cancelled, and everything made in it is gone.
  private readonly onLost = (event: Event): void => {
    event.preventDefault();
    this.painter = null;
    this.spherePainter = null;
    console.warn('dewidebug [render] the graphics context was lost');
  };

  private readonly onRestored = (): void => {
    try {
      this.painter = new MeshPainter(this.gl);
      console.info('dewidebug [render] the graphics context is back and everything was built again');
    } catch (error) {
      console.error('dewidebug [render] could not build everything again', error);
      return;
    }
    this.onRebuilt();
  };
}
