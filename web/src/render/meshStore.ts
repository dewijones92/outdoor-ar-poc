import { WebShaders, meshFor } from '../brain';
import type { AttributePlaces } from './glProgram';

export interface MeshBuffers {
  readonly vao: WebGLVertexArrayObject;
  readonly vertexCount: number;
  readonly shadowDiscVertices: number;
}

const POSITION = 0;
const NORMAL = 1;
const COLOR = 2;
const SURFACE = 3;

// Every program draws from the same buffers, so its attributes have to be in the same places.
export class MeshStore {
  readonly places: AttributePlaces;
  private readonly meshes = new Map<string, MeshBuffers | null>();

  constructor(private readonly gl: WebGL2RenderingContext) {
    const shaders = new WebShaders();
    this.places = {
      [shaders.positionAttribute]: POSITION,
      [shaders.normalAttribute]: NORMAL,
      [shaders.colorAttribute]: COLOR,
      [shaders.surfaceAttribute]: SURFACE,
    };
  }

  buffersFor(key: string): MeshBuffers | null {
    if (this.meshes.has(key)) return this.meshes.get(key) ?? null;
    const buffers = this.upload(key);
    if (!buffers) console.warn(`[render] no mesh for key=${key}`);
    this.meshes.set(key, buffers);
    return buffers;
  }

  private upload(key: string): MeshBuffers | null {
    const gl = this.gl;
    const mesh = meshFor(key);
    const vao = mesh ? gl.createVertexArray() : null;
    if (!mesh || !vao) return null;
    gl.bindVertexArray(vao);
    fillAttribute(gl, POSITION, mesh.positions, 3);
    fillAttribute(gl, NORMAL, mesh.normals, 3);
    fillAttribute(gl, COLOR, mesh.colors, 3);
    fillAttribute(gl, SURFACE, mesh.surfaces, 4);
    gl.bindVertexArray(null);
    return { vao, vertexCount: mesh.vertexCount, shadowDiscVertices: mesh.shadowDiscVertices };
  }
}

export function fillAttribute(gl: WebGL2RenderingContext, place: number, data: Float32Array, size: number): void {
  gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer());
  gl.bufferData(gl.ARRAY_BUFFER, data, gl.STATIC_DRAW);
  gl.enableVertexAttribArray(place);
  gl.vertexAttribPointer(place, size, gl.FLOAT, false, 0, 0);
}
