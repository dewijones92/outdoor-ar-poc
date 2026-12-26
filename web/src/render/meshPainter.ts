import {
  WebLightUniforms,
  WebRealDepthShaders,
  WebShaders,
  WebShadowShaders,
  type WebDraw,
  type WebLight,
  type WebShadows,
} from '../brain';
import { buildProgram } from './glProgram';
import { GroundPainter } from './groundPainter';
import { MeshStore } from './meshStore';
import { RealDepthTexture, type RealDepth } from './realDepthTexture';
import type { DrawArea } from './sceneRenderer';
import { ShadowMap } from './shadowMap';
import { bindShadowMap, releaseShadowMap, shadowPlaces, type ShadowPlaces } from './shadowPlaces';

type Place = WebGLUniformLocation | null;

const REAL_DEPTH_UNIT = 0;

interface ObjectProgram {
  readonly program: WebGLProgram;
  readonly mvp: Place;
  readonly model: Place;
  readonly highlight: Place;
  readonly light: Readonly<Record<keyof WebLight, Place>>;
  readonly shadow: ShadowPlaces;
}

interface HidingPlaces {
  readonly realDepth: Place;
  readonly depthFromView: Place;
  readonly viewport: Place;
  readonly metersPerUnit: Place;
}

interface HidingPrograms {
  readonly texture: RealDepthTexture;
  readonly objects: ObjectProgram;
  readonly objectsHiding: HidingPlaces;
  readonly ground: GroundPainter;
  readonly groundHiding: HidingPlaces;
}

export interface Scenery {
  readonly draws: readonly WebDraw[];
  readonly light: WebLight;
  readonly shadows: WebShadows | null;
}

export class MeshPainter {
  private readonly shaders = new WebShaders();
  private readonly shadowNames = new WebShadowShaders();
  private readonly realDepthNames = new WebRealDepthShaders();
  private readonly meshes: MeshStore;
  private readonly shadowMap: ShadowMap;
  private readonly objects: ObjectProgram;
  private readonly ground: GroundPainter;
  private shadowTexture: WebGLTexture | null = null;
  private hiding: HidingPrograms | null = null;
  private cannotHide = false;

  constructor(private readonly gl: WebGL2RenderingContext) {
    this.meshes = new MeshStore(gl);
    this.shadowMap = new ShadowMap(gl, this.shadowNames, this.shaders.mvpUniform, this.meshes);
    this.objects = this.objectProgram(this.shaders.fragment);
    this.ground = this.groundPainter(this.shadowNames.groundFragment);
  }

  prepare(shadows: WebShadows | null): void {
    this.shadowTexture = shadows ? this.shadowMap.prepare(shadows) : null;
  }

  draw(scenery: Scenery): void {
    if (scenery.draws.length === 0) return;
    this.gl.disable(this.gl.BLEND);
    this.drawObjects(scenery, this.objects);
    if (scenery.shadows) this.ground.draw(scenery.shadows, this.shadowTexture);
  }

  // The colours are premultiplied, so an object that is half hidden lets half of what is behind it through.
  drawBehind(scenery: Scenery, realDepth: RealDepth, area: DrawArea): void {
    if (scenery.draws.length === 0) return;
    const gl = this.gl;
    const hiding = this.hidingOrNull();
    if (!hiding) {
      this.draw(scenery);
      return;
    }
    gl.activeTexture(gl.TEXTURE0 + REAL_DEPTH_UNIT);
    hiding.texture.bind(realDepth);
    gl.useProgram(hiding.ground.program);
    this.hideBehind(hiding.groundHiding, realDepth, area);
    gl.useProgram(hiding.objects.program);
    this.hideBehind(hiding.objectsHiding, realDepth, area);
    gl.enable(gl.BLEND);
    gl.blendFunc(gl.ONE, gl.ONE_MINUS_SRC_ALPHA);
    this.drawObjects(scenery, hiding.objects);
    if (scenery.shadows) hiding.ground.draw(scenery.shadows, this.shadowTexture);
    gl.disable(gl.BLEND);
    gl.activeTexture(gl.TEXTURE0 + REAL_DEPTH_UNIT);
    gl.bindTexture(gl.TEXTURE_2D, null);
  }

  private hideBehind(places: HidingPlaces, realDepth: RealDepth, area: DrawArea): void {
    const gl = this.gl;
    gl.uniform1i(places.realDepth, REAL_DEPTH_UNIT);
    gl.uniformMatrix4fv(places.depthFromView, false, realDepth.fromView);
    gl.uniform4f(places.viewport, area.x, area.y, area.width, area.height);
    gl.uniform1f(places.metersPerUnit, realDepth.metersPerUnit);
  }

  // Where real shadows are drawn, the dark disc that a mesh starts with is left out.
  private drawObjects({ draws, light, shadows }: Scenery, places: ObjectProgram): void {
    const gl = this.gl;
    gl.useProgram(places.program);
    gl.uniform3fv(places.light.towardsLight, light.towardsLight);
    gl.uniform3fv(places.light.sun, light.sun);
    gl.uniform3fv(places.light.sky, light.sky);
    gl.uniform3fv(places.light.ground, light.ground);
    const texture = shadows ? this.shadowTexture : null;
    bindShadowMap(gl, places.shadow, shadows, texture);
    gl.enable(gl.DEPTH_TEST);
    gl.disable(gl.CULL_FACE);
    for (const draw of draws) {
      const mesh = this.meshes.buffersFor(draw.meshKey);
      if (!mesh) continue;
      const first = shadows ? mesh.shadowDiscVertices : 0;
      gl.uniformMatrix4fv(places.mvp, false, draw.mvpMatrix);
      gl.uniformMatrix4fv(places.model, false, draw.modelMatrix);
      gl.uniform1f(places.highlight, draw.highlight);
      gl.uniform1f(places.shadow.takesShadow, texture && draw.takesShadow ? 1 : 0);
      gl.bindVertexArray(mesh.vao);
      gl.drawArrays(gl.TRIANGLES, first, mesh.vertexCount - first);
    }
    gl.bindVertexArray(null);
    gl.disable(gl.DEPTH_TEST);
    releaseShadowMap(gl);
  }

  private objectProgram(fragment: string): ObjectProgram {
    const { gl, shaders } = this;
    const lightNames = new WebLightUniforms();
    const program = buildProgram(gl, shaders.vertex, fragment, this.meshes.places);
    const place = (name: string) => gl.getUniformLocation(program, name);
    return {
      program,
      mvp: place(shaders.mvpUniform),
      model: place(shaders.modelUniform),
      highlight: place(shaders.highlightUniform),
      light: {
        towardsLight: place(lightNames.towardsLight),
        sun: place(lightNames.sun),
        sky: place(lightNames.sky),
        ground: place(lightNames.ground),
      },
      shadow: shadowPlaces(gl, program, this.shadowNames),
    };
  }

  private groundPainter(fragment: string): GroundPainter {
    return new GroundPainter(this.gl, this.shaders, this.shadowNames, fragment, this.meshes.places);
  }

  private hidingOrNull(): HidingPrograms | null {
    if (this.hiding || this.cannotHide) return this.hiding;
    try {
      this.hiding = this.hidingPrograms();
    } catch (error) {
      this.cannotHide = true;
      console.error('dewidebug [render] real things cannot hide objects here', error);
    }
    return this.hiding;
  }

  private hidingPrograms(): HidingPrograms {
    const objects = this.objectProgram(this.realDepthNames.fragment);
    const ground = this.groundPainter(this.realDepthNames.groundFragment);
    return {
      texture: new RealDepthTexture(this.gl),
      objects,
      objectsHiding: this.hidingPlaces(objects.program),
      ground,
      groundHiding: this.hidingPlaces(ground.program),
    };
  }

  private hidingPlaces(program: WebGLProgram): HidingPlaces {
    const place = (name: string) => this.gl.getUniformLocation(program, name);
    return {
      realDepth: place(this.realDepthNames.realDepthUniform),
      depthFromView: place(this.realDepthNames.depthFromViewUniform),
      viewport: place(this.realDepthNames.viewportUniform),
      metersPerUnit: place(this.realDepthNames.metersPerUnitUniform),
    };
  }
}
