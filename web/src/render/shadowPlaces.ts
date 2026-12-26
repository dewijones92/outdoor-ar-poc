import type { WebShadowShaders, WebShadows } from '../brain';

const SHADOW_UNIT = 1;

export interface ShadowPlaces {
  readonly map: WebGLUniformLocation | null;
  readonly fromWorld: WebGLUniformLocation | null;
  readonly texelMeters: WebGLUniformLocation | null;
  readonly takesShadow: WebGLUniformLocation | null;
}

export function shadowPlaces(
  gl: WebGL2RenderingContext,
  program: WebGLProgram,
  names: WebShadowShaders,
): ShadowPlaces {
  return {
    map: gl.getUniformLocation(program, names.map),
    fromWorld: gl.getUniformLocation(program, names.fromWorld),
    texelMeters: gl.getUniformLocation(program, names.texelMeters),
    takesShadow: gl.getUniformLocation(program, names.takesShadow),
  };
}

// WebGL refuses to draw when two kinds of texture share a unit, so the map gets its own unit even when there is none.
export function bindShadowMap(
  gl: WebGL2RenderingContext,
  places: ShadowPlaces,
  shadows: WebShadows | null,
  texture: WebGLTexture | null,
): void {
  gl.uniform1i(places.map, SHADOW_UNIT);
  if (!shadows || !texture) return;
  gl.uniformMatrix4fv(places.fromWorld, false, shadows.textureFromWorld);
  gl.uniform1f(places.texelMeters, shadows.metersPerTexel);
  gl.activeTexture(gl.TEXTURE0 + SHADOW_UNIT);
  gl.bindTexture(gl.TEXTURE_2D, texture);
}

export function releaseShadowMap(gl: WebGL2RenderingContext): void {
  gl.activeTexture(gl.TEXTURE0 + SHADOW_UNIT);
  gl.bindTexture(gl.TEXTURE_2D, null);
  gl.activeTexture(gl.TEXTURE0);
}
