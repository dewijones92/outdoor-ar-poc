import type { WebShaders, WebShadowShaders, WebShadows } from '../brain';
import { buildProgram, type AttributePlaces } from './glProgram';
import { fillAttribute } from './meshStore';
import { bindShadowMap, releaseShadowMap, shadowPlaces, type ShadowPlaces } from './shadowPlaces';

const CORNERS = new Float32Array([-1, 0, -1, -1, 0, 1, 1, 0, -1, 1, 0, 1]);

export class GroundPainter {
  readonly program: WebGLProgram;
  private readonly places: ShadowPlaces;
  private readonly mvp: WebGLUniformLocation | null;
  private readonly model: WebGLUniformLocation | null;
  private readonly darkness: WebGLUniformLocation | null;
  private readonly contactPlaces: WebGLUniformLocation | null;
  private readonly contactSizes: WebGLUniformLocation | null;
  private readonly contactCount: WebGLUniformLocation | null;
  private readonly rectangle: WebGLVertexArrayObject | null;

  constructor(
    private readonly gl: WebGL2RenderingContext,
    shaders: WebShaders,
    names: WebShadowShaders,
    fragment: string,
    attributes: AttributePlaces,
  ) {
    this.program = buildProgram(gl, names.groundVertex, fragment, attributes);
    const place = (name: string) => gl.getUniformLocation(this.program, name);
    this.places = shadowPlaces(gl, this.program, names);
    this.mvp = place(shaders.mvpUniform);
    this.model = place(shaders.modelUniform);
    this.darkness = place(names.darkness);
    this.contactPlaces = place(names.contactPlaces);
    this.contactSizes = place(names.contactSizes);
    this.contactCount = place(names.contactCount);
    this.rectangle = gl.createVertexArray();
    gl.bindVertexArray(this.rectangle);
    fillAttribute(gl, attributes[shaders.positionAttribute], CORNERS, 3);
    gl.bindVertexArray(null);
  }

  // The highest ground comes first and writes its depth, so ground just below it cannot add a second shadow.
  draw(shadows: WebShadows, texture: WebGLTexture | null): void {
    const gl = this.gl;
    gl.useProgram(this.program);
    bindShadowMap(gl, this.places, shadows, texture);
    gl.uniform1f(this.places.takesShadow, texture ? 1 : 0);
    gl.uniform1f(this.darkness, shadows.darkness);
    gl.enable(gl.DEPTH_TEST);
    gl.disable(gl.CULL_FACE);
    gl.enable(gl.BLEND);
    gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
    gl.bindVertexArray(this.rectangle);
    for (const ground of shadows.grounds) {
      gl.uniformMatrix4fv(this.mvp, false, ground.mvpMatrix);
      gl.uniformMatrix4fv(this.model, false, ground.modelMatrix);
      gl.uniform1i(this.contactCount, ground.contactCount);
      if (ground.contactCount > 0) {
        gl.uniform4fv(this.contactPlaces, ground.contactPlaces);
        gl.uniform3fv(this.contactSizes, ground.contactSizes);
      }
      gl.drawArrays(gl.TRIANGLE_STRIP, 0, CORNERS.length / 3);
    }
    gl.bindVertexArray(null);
    gl.disable(gl.BLEND);
    gl.disable(gl.DEPTH_TEST);
    releaseShadowMap(gl);
  }
}
