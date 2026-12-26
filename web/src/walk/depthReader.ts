import type { WebRealThings } from '../brain';
import { errorName } from '../errorName';
import type { RealDepth } from '../render/realDepthTexture';
import type { XrFrame, XrView } from './xrTypes';

const BYTES_PER_UNIT = 2;

export class DepthReader {
  private isPossible = true;
  private wasSeen = false;

  constructor(private readonly realThings: WebRealThings) {}

  read(frame: XrFrame, view: XrView): RealDepth | null {
    if (!this.isPossible || !this.realThings.shouldBeMeasured()) return null;
    try {
      return this.latest(frame, view);
    } catch (error) {
      // A browser that did not grant the feature says so by throwing, every time it is asked.
      this.isPossible = false;
      console.info(`dewidebug [walk] real things are not measured reason=${errorName(error)}`);
      return null;
    }
  }

  private latest(frame: XrFrame, view: XrView): RealDepth | null {
    if (!frame.getDepthInformation) throw new Error('This browser does not measure real things');
    const depth = frame.getDepthInformation(view);
    if (!depth) return null;
    const { width, height, data, rawValueToMeters } = depth;
    if (width * height === 0 || data.byteLength < width * height * BYTES_PER_UNIT) return null;
    if (!this.wasSeen) {
      this.wasSeen = true;
      this.realThings.depthSeen();
      console.info(`dewidebug [walk] real things are measured size=${width}x${height} unit_m=${rawValueToMeters}`);
    }
    if (!this.realThings.hideObjects()) return null;
    return {
      width,
      height,
      units: new Uint16Array(data, 0, width * height),
      metersPerUnit: rawValueToMeters,
      fromView: depth.normDepthBufferFromNormView.matrix,
    };
  }
}
