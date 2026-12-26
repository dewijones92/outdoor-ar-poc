import type { WebSceneLight } from '../brain';
import { errorName } from '../errorName';
import type { XrFrame, XrLightProbe, XrSession } from './xrTypes';

export class LightReader {
  static async prepare(session: XrSession, light: WebSceneLight): Promise<LightReader> {
    try {
      const probe = (await session.requestLightProbe?.()) ?? null;
      console.info(`dewidebug [walk] the phone measures the light=${probe !== null}`);
      return new LightReader(light, probe);
    } catch (error) {
      console.info(`dewidebug [walk] the light is not measured reason=${errorName(error)}`);
      return new LightReader(light, null);
    }
  }

  private constructor(
    private readonly light: WebSceneLight,
    private probe: XrLightProbe | null,
  ) {}

  read(frame: XrFrame, nowMs: number): void {
    if (!this.probe || !this.light.wantsPhoneLight(nowMs)) return;
    try {
      const estimate = frame.getLightEstimate?.(this.probe);
      if (!estimate) return;
      const { x, y, z } = estimate.primaryLightIntensity;
      const around = estimate.sphericalHarmonicsCoefficients.slice(0, 3);
      this.light.phoneLight(around, new Float32Array([x, y, z]), nowMs);
    } catch (error) {
      this.probe = null;
      console.info(`dewidebug [walk] the light is no longer measured reason=${errorName(error)}`);
    }
  }

  stop(): void {
    this.light.phoneLightGone();
  }
}
