export interface RealDepth {
  readonly width: number;
  readonly height: number;
  readonly units: Uint16Array;
  readonly metersPerUnit: number;
  readonly fromView: Float32Array;
}

export class RealDepthTexture {
  private texture: WebGLTexture | null = null;

  constructor(private readonly gl: WebGL2RenderingContext) {}

  // Rows of 16-bit numbers may end on an odd one, so they are not padded to 4 bytes as WebGL expects by default. Whole
  // numbers cannot be filtered, and a texture that asks for it counts as incomplete and reads as 0.
  bind({ width, height, units }: RealDepth): void {
    const gl = this.gl;
    if (!this.texture) {
      this.texture = gl.createTexture();
      gl.bindTexture(gl.TEXTURE_2D, this.texture);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.NEAREST);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.NEAREST);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
    }
    gl.bindTexture(gl.TEXTURE_2D, this.texture);
    gl.pixelStorei(gl.UNPACK_ALIGNMENT, 2);
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.R16UI, width, height, 0, gl.RED_INTEGER, gl.UNSIGNED_SHORT, units);
    gl.pixelStorei(gl.UNPACK_ALIGNMENT, 4);
  }
}
