import { WebSphereMesh, WebSphereShaders, type WebSphereDraw } from '../brain';
import { buildProgram } from './glProgram';

export class SpherePainter {
  private readonly program: WebGLProgram;
  private readonly mvpLocation: WebGLUniformLocation | null;
  private readonly opacityLocation: WebGLUniformLocation | null;
  private readonly textureLocation: WebGLUniformLocation | null;
  private readonly vao: WebGLVertexArrayObject | null;
  private readonly indexCount: number;
  private texture: WebGLTexture | null = null;

  constructor(private readonly gl: WebGL2RenderingContext) {
    const shaders = new WebSphereShaders();
    const mesh = new WebSphereMesh();
    this.program = buildProgram(gl, shaders.vertex, shaders.fragment);
    this.mvpLocation = gl.getUniformLocation(this.program, shaders.mvpUniform);
    this.opacityLocation = gl.getUniformLocation(this.program, shaders.opacityUniform);
    this.textureLocation = gl.getUniformLocation(this.program, shaders.textureUniform);
    this.indexCount = mesh.indices.length;

    this.vao = gl.createVertexArray();
    gl.bindVertexArray(this.vao);
    gl.bindBuffer(gl.ARRAY_BUFFER, gl.createBuffer());
    gl.bufferData(gl.ARRAY_BUFFER, mesh.vertices, gl.STATIC_DRAW);
    const position = gl.getAttribLocation(this.program, shaders.positionAttribute);
    gl.enableVertexAttribArray(position);
    gl.vertexAttribPointer(position, 3, gl.FLOAT, false, mesh.strideBytes, 0);
    const texCoord = gl.getAttribLocation(this.program, shaders.texCoordAttribute);
    gl.enableVertexAttribArray(texCoord);
    gl.vertexAttribPointer(texCoord, 2, gl.FLOAT, false, mesh.strideBytes, mesh.texCoordOffsetBytes);
    gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, gl.createBuffer());
    gl.bufferData(gl.ELEMENT_ARRAY_BUFFER, mesh.indices, gl.STATIC_DRAW);
    gl.bindVertexArray(null);
  }

  // The old texture goes first, so that two big ones are never held at once. A canvas holds premultiplied colour,
  // and asking for it that way keeps the hidden colour of see-through pixels out of the filtering. Repeating
  // sideways lets the filter blend the last column with the first, so the seam at u = 0 and 1 shows no line.
  show(picture: HTMLCanvasElement): void {
    const gl = this.gl;
    this.hide();
    this.texture = gl.createTexture();
    gl.bindTexture(gl.TEXTURE_2D, this.texture);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.REPEAT);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
    gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, true);
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA8, gl.RGBA, gl.UNSIGNED_BYTE, picture);
    gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, false);
    gl.bindTexture(gl.TEXTURE_2D, null);
    if (gl.getError() === gl.OUT_OF_MEMORY) {
      this.hide();
      throw new Error('There was no graphics memory left for the picture');
    }
  }

  hide(): void {
    this.gl.deleteTexture(this.texture);
    this.texture = null;
  }

  // Drawn first onto the cleared canvas, so it needs no blending, and without depth, so every object covers it.
  draw(sphere: WebSphereDraw): void {
    if (!this.texture) return;
    const gl = this.gl;
    gl.disable(gl.DEPTH_TEST);
    gl.disable(gl.BLEND);
    gl.disable(gl.CULL_FACE);
    gl.useProgram(this.program);
    gl.uniformMatrix4fv(this.mvpLocation, false, sphere.mvpMatrix);
    gl.uniform1f(this.opacityLocation, sphere.opacity);
    gl.uniform1i(this.textureLocation, 0);
    gl.activeTexture(gl.TEXTURE0);
    gl.bindTexture(gl.TEXTURE_2D, this.texture);
    gl.bindVertexArray(this.vao);
    gl.drawElements(gl.TRIANGLES, this.indexCount, gl.UNSIGNED_SHORT, 0);
    gl.bindVertexArray(null);
    gl.bindTexture(gl.TEXTURE_2D, null);
  }
}
