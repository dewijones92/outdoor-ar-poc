import { WebLightUniforms, WebRealDepthShaders, WebShaders, meshFor, type WebDraw, type WebLight } from '../brain';
import { buildProgram } from './glProgram';
import { RealDepthTexture, type RealDepth } from './realDepthTexture';
import type { DrawArea } from './sceneRenderer';

interface MeshBuffers {
  readonly vao: WebGLVertexArrayObject;
  readonly vertexCount: number;
}

interface ObjectProgram {
  readonly program: WebGLProgram;
  readonly mvp: WebGLUniformLocation | null;
  readonly model: WebGLUniformLocation | null;
  readonly highlight: WebGLUniformLocation | null;
  readonly light: Readonly<Record<keyof WebLight, WebGLUniformLocation | null>>;
}

interface HidingProgram extends ObjectProgram {
  readonly texture: RealDepthTexture;
  readonly realDepth: WebGLUniformLocation | null;
  readonly depthFromView: WebGLUniformLocation | null;
  readonly viewport: WebGLUniformLocation | null;
  readonly metersPerUnit: WebGLUniformLocation | null;
}

export class MeshPainter {
  private readonly shaders = new WebShaders();
  private readonly lightUniforms = new WebLightUniforms();
  private readonly plain: ObjectProgram;
  private hiding: HidingProgram | null = null;
  private cannotHide = false;
  private readonly attributes: { position: number; normal: number; color: number };
  private readonly meshes = new Map<string, MeshBuffers | null>();

  constructor(private readonly gl: WebGL2RenderingContext) {
    const { shaders } = this;
    this.plain = this.objectProgram(buildProgram(gl, shaders.vertex, shaders.fragment));
    this.attributes = {
      position: gl.getAttribLocation(this.plain.program, shaders.positionAttribute),
      normal: gl.getAttribLocation(this.plain.program, shaders.normalAttribute),
      color: gl.getAttribLocation(this.plain.program, shaders.colorAttribute),
    };
  }

  draw(draws: readonly WebDraw[], light: WebLight): void {
    if (draws.length === 0) return;
    this.gl.disable(this.gl.BLEND);
    this.gl.useProgram(this.plain.program);
    this.drawMeshes(draws, light, this.plain);
  }

  // The colours are premultiplied, so an object that is half hidden lets half of what is behind it through.
  drawBehind(draws: readonly WebDraw[], light: WebLight, realDepth: RealDepth, area: DrawArea): void {
    if (draws.length === 0) return;
    const gl = this.gl;
    const hiding = this.hidingOrNull();
    if (!hiding) {
      this.draw(draws, light);
      return;
    }
    gl.enable(gl.BLEND);
    gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
    gl.useProgram(hiding.program);
    gl.activeTexture(gl.TEXTURE0);
    hiding.texture.bind(realDepth);
    gl.uniform1i(hiding.realDepth, 0);
    gl.uniformMatrix4fv(hiding.depthFromView, false, realDepth.fromView);
    gl.uniform4f(hiding.viewport, area.x, area.y, area.width, area.height);
    gl.uniform1f(hiding.metersPerUnit, realDepth.metersPerUnit);
    this.drawMeshes(draws, light, hiding);
    gl.bindTexture(gl.TEXTURE_2D, null);
    gl.disable(gl.BLEND);
  }

  private drawMeshes(draws: readonly WebDraw[], light: WebLight, program: ObjectProgram): void {
    const gl = this.gl;
    const { mvp, model, highlight } = program;
    gl.uniform3fv(program.light.towardsLight, light.towardsLight);
    gl.uniform3fv(program.light.sun, light.sun);
    gl.uniform3fv(program.light.sky, light.sky);
    gl.uniform3fv(program.light.ground, light.ground);
    gl.enable(gl.DEPTH_TEST);
    gl.disable(gl.CULL_FACE);
    for (const draw of draws) {
      const mesh = this.meshFor(draw.meshKey);
      if (!mesh) continue;
      gl.uniformMatrix4fv(mvp, false, draw.mvpMatrix);
      gl.uniformMatrix4fv(model, false, draw.modelMatrix);
      gl.uniform1f(highlight, draw.highlight);
      gl.bindVertexArray(mesh.vao);
      gl.drawArrays(gl.TRIANGLES, 0, mesh.vertexCount);
    }
    gl.bindVertexArray(null);
    gl.disable(gl.DEPTH_TEST);
  }

  private objectProgram(program: WebGLProgram): ObjectProgram {
    const { lightUniforms } = this;
    const place = (name: string) => this.gl.getUniformLocation(program, name);
    return {
      program,
      mvp: place(this.shaders.mvpUniform),
      model: place(this.shaders.modelUniform),
      highlight: place(this.shaders.highlightUniform),
      light: {
        towardsLight: place(lightUniforms.towardsLight),
        sun: place(lightUniforms.sun),
        sky: place(lightUniforms.sky),
        ground: place(lightUniforms.ground),
      },
    };
  }

  private hidingOrNull(): HidingProgram | null {
    if (this.hiding || this.cannotHide) return this.hiding;
    try {
      this.hiding = this.hidingProgram();
    } catch (error) {
      this.cannotHide = true;
      console.error('dewidebug [render] real things cannot hide objects here', error);
    }
    return this.hiding;
  }

  // Both programs draw from the same buffers, so their attributes have to be in the same places.
  private hidingProgram(): HidingProgram {
    const gl = this.gl;
    const names = new WebRealDepthShaders();
    const program = buildProgram(gl, this.shaders.vertex, names.fragment, {
      [this.shaders.positionAttribute]: this.attributes.position,
      [this.shaders.normalAttribute]: this.attributes.normal,
      [this.shaders.colorAttribute]: this.attributes.color,
    });
    return {
      ...this.objectProgram(program),
      texture: new RealDepthTexture(gl),
      realDepth: gl.getUniformLocation(program, names.realDepthUniform),
      depthFromView: gl.getUniformLocation(program, names.depthFromViewUniform),
      viewport: gl.getUniformLocation(program, names.viewportUniform),
      metersPerUnit: gl.getUniformLocation(program, names.metersPerUnitUniform),
    };
  }

  private meshFor(key: string): MeshBuffers | null {
    if (this.meshes.has(key)) return this.meshes.get(key) ?? null;
    const data = meshFor(key);
    const buffers = data ? this.upload(data.positions, data.normals, data.colors, data.vertexCount) : null;
    if (!buffers) console.warn(`[render] no mesh for key=${key}`);
    this.meshes.set(key, buffers);
    return buffers;
  }

  private upload(
    positions: Float32Array,
    normals: Float32Array,
    colors: Float32Array,
    vertexCount: number,
  ): MeshBuffers | null {
    const gl = this.gl;
    const vao = gl.createVertexArray();
    if (!vao) return null;
    gl.bindVertexArray(vao);
    attribute(gl, this.attributes.position, positions);
    attribute(gl, this.attributes.normal, normals);
    attribute(gl, this.attributes.color, colors);
    gl.bindVertexArray(null);
    return { vao, vertexCount };
  }
}

function attribute(gl: WebGL2RenderingContext, location: number, data: Float32Array): void {
  if (location < 0) return;
  const buffer = gl.createBuffer();
  gl.bindBuffer(gl.ARRAY_BUFFER, buffer);
  gl.bufferData(gl.ARRAY_BUFFER, data, gl.STATIC_DRAW);
  gl.enableVertexAttribArray(location);
  gl.vertexAttribPointer(location, 3, gl.FLOAT, false, 0, 0);
}
