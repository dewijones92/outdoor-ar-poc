import type { WebShadowShaders, WebShadows } from '../brain';
import { buildProgram } from './glProgram';
import type { MeshStore } from './meshStore';

interface Target {
  readonly size: number;
  readonly texture: WebGLTexture;
  readonly framebuffer: WebGLFramebuffer;
}

export class ShadowMap {
  private readonly program: WebGLProgram;
  private readonly mvp: WebGLUniformLocation | null;
  private target: Target | null = null;
  private drawnVersion: number | null = null;
  private isImpossible = false;

  constructor(
    private readonly gl: WebGL2RenderingContext,
    names: WebShadowShaders,
    mvpUniform: string,
    private readonly meshes: MeshStore,
  ) {
    this.program = buildProgram(gl, names.mapVertex, names.mapFragment, meshes.places);
    this.mvp = gl.getUniformLocation(this.program, mvpUniform);
  }

  // The map only changes when an object or the light does, so most pictures reuse it. This leaves its own framebuffer
  // bound: whoever draws next has to bind theirs.
  prepare(shadows: WebShadows): WebGLTexture | null {
    if (this.isImpossible) return null;
    if (this.target?.size !== shadows.mapSize) this.make(shadows.mapSize);
    if (!this.target) return null;
    if (this.drawnVersion !== shadows.version) {
      this.drawCasters(shadows, this.target);
      this.drawnVersion = shadows.version;
    }
    return this.target.texture;
  }

  private make(size: number): void {
    const gl = this.gl;
    if (this.target) {
      gl.deleteFramebuffer(this.target.framebuffer);
      gl.deleteTexture(this.target.texture);
    }
    this.target = null;
    this.drawnVersion = null;
    const texture = gl.createTexture();
    const framebuffer = gl.createFramebuffer();
    if (texture && framebuffer && this.fill(texture, framebuffer, size)) {
      this.target = { size, texture, framebuffer };
      console.info(`dewidebug [render] shadows technique=map size=${size}`);
      return;
    }
    gl.deleteFramebuffer(framebuffer);
    gl.deleteTexture(texture);
    this.isImpossible = true;
    console.warn(`dewidebug [render] shadows technique=soft-spots reason=no framebuffer of size ${size}`);
  }

  // A depth texture may only be read smoothly when it answers comparisons. Without a colour picture the framebuffer
  // has to be told that nothing is drawn or read there, or it does not count as complete.
  private fill(texture: WebGLTexture, framebuffer: WebGLFramebuffer, size: number): boolean {
    const gl = this.gl;
    gl.bindTexture(gl.TEXTURE_2D, texture);
    gl.texStorage2D(gl.TEXTURE_2D, 1, gl.DEPTH_COMPONENT24, size, size);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_COMPARE_MODE, gl.COMPARE_REF_TO_TEXTURE);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_COMPARE_FUNC, gl.LEQUAL);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
    gl.bindTexture(gl.TEXTURE_2D, null);
    gl.bindFramebuffer(gl.FRAMEBUFFER, framebuffer);
    gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.DEPTH_ATTACHMENT, gl.TEXTURE_2D, texture, 0);
    gl.drawBuffers([gl.NONE]);
    gl.readBuffer(gl.NONE);
    return gl.checkFramebufferStatus(gl.FRAMEBUFFER) === gl.FRAMEBUFFER_COMPLETE;
  }

  private drawCasters(shadows: WebShadows, { size, framebuffer }: Target): void {
    const gl = this.gl;
    gl.bindFramebuffer(gl.FRAMEBUFFER, framebuffer);
    gl.viewport(0, 0, size, size);
    gl.clear(gl.DEPTH_BUFFER_BIT);
    gl.enable(gl.DEPTH_TEST);
    gl.disable(gl.CULL_FACE);
    gl.disable(gl.BLEND);
    gl.enable(gl.POLYGON_OFFSET_FILL);
    gl.polygonOffset(1.5, 4);
    gl.useProgram(this.program);
    for (const caster of shadows.casters) {
      const mesh = this.meshes.buffersFor(caster.meshKey);
      if (!mesh) continue;
      gl.uniformMatrix4fv(this.mvp, false, caster.clipFromMesh);
      gl.bindVertexArray(mesh.vao);
      gl.drawArrays(gl.TRIANGLES, mesh.shadowDiscVertices, mesh.vertexCount - mesh.shadowDiscVertices);
    }
    gl.bindVertexArray(null);
    gl.disable(gl.POLYGON_OFFSET_FILL);
    gl.disable(gl.DEPTH_TEST);
  }
}
