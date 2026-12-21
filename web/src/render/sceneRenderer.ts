import { WebShaders, meshFor, type WebDraw } from '../brain';

interface MeshBuffers {
  readonly vao: WebGLVertexArrayObject;
  readonly vertexCount: number;
}

export class SceneRenderer {
  private readonly gl: WebGL2RenderingContext;
  private readonly program: WebGLProgram;
  private readonly mvpLocation: WebGLUniformLocation | null;
  private readonly modelLocation: WebGLUniformLocation | null;
  private readonly highlightLocation: WebGLUniformLocation | null;
  private readonly attributes: { position: number; normal: number; color: number };
  private readonly meshes = new Map<string, MeshBuffers | null>();

  static create(canvas: HTMLCanvasElement): SceneRenderer | null {
    const gl = canvas.getContext('webgl2', { alpha: true, antialias: true, premultipliedAlpha: false });
    if (!gl) return null;
    try {
      return new SceneRenderer(gl);
    } catch (error) {
      console.error('[render] could not set up WebGL2', error);
      return null;
    }
  }

  private constructor(gl: WebGL2RenderingContext) {
    this.gl = gl;
    const shaders = new WebShaders();
    this.program = link(gl, compile(gl, gl.VERTEX_SHADER, shaders.vertex), compile(gl, gl.FRAGMENT_SHADER, shaders.fragment));
    this.mvpLocation = gl.getUniformLocation(this.program, shaders.mvpUniform);
    this.modelLocation = gl.getUniformLocation(this.program, shaders.modelUniform);
    this.highlightLocation = gl.getUniformLocation(this.program, shaders.highlightUniform);
    this.attributes = {
      position: gl.getAttribLocation(this.program, shaders.positionAttribute),
      normal: gl.getAttribLocation(this.program, shaders.normalAttribute),
      color: gl.getAttribLocation(this.program, shaders.colorAttribute),
    };
  }

  resize(widthPx: number, heightPx: number): void {
    const canvas = this.gl.canvas as HTMLCanvasElement;
    if (canvas.width !== widthPx || canvas.height !== heightPx) {
      canvas.width = widthPx;
      canvas.height = heightPx;
    }
    this.gl.viewport(0, 0, widthPx, heightPx);
  }

  draw(draws: readonly WebDraw[]): void {
    const gl = this.gl;
    gl.clearColor(0, 0, 0, 0);
    gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
    if (draws.length === 0) return;
    gl.enable(gl.DEPTH_TEST);
    gl.disable(gl.BLEND);
    gl.disable(gl.CULL_FACE);
    gl.useProgram(this.program);
    for (const draw of draws) {
      const mesh = this.meshFor(draw.meshKey);
      if (!mesh) continue;
      gl.uniformMatrix4fv(this.mvpLocation, false, draw.mvpMatrix);
      gl.uniformMatrix4fv(this.modelLocation, false, draw.modelMatrix);
      gl.uniform1f(this.highlightLocation, draw.highlight);
      gl.bindVertexArray(mesh.vao);
      gl.drawArrays(gl.TRIANGLES, 0, mesh.vertexCount);
    }
    gl.bindVertexArray(null);
    gl.disable(gl.DEPTH_TEST);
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

function compile(gl: WebGL2RenderingContext, type: number, source: string): WebGLShader {
  const shader = gl.createShader(type);
  if (!shader) throw new Error('createShader returned null');
  gl.shaderSource(shader, source);
  gl.compileShader(shader);
  if (!gl.getShaderParameter(shader, gl.COMPILE_STATUS)) {
    throw new Error(`Shader did not compile: ${gl.getShaderInfoLog(shader) ?? 'no log'}`);
  }
  return shader;
}

function link(gl: WebGL2RenderingContext, vertex: WebGLShader, fragment: WebGLShader): WebGLProgram {
  const program = gl.createProgram();
  if (!program) throw new Error('createProgram returned null');
  gl.attachShader(program, vertex);
  gl.attachShader(program, fragment);
  gl.linkProgram(program);
  if (!gl.getProgramParameter(program, gl.LINK_STATUS)) {
    throw new Error(`Shader program did not link: ${gl.getProgramInfoLog(program) ?? 'no log'}`);
  }
  return program;
}
