const MP4_TYPES = ['video/mp4;codecs=avc1', 'video/mp4'];
const WEBM_TYPES = ['video/webm;codecs=vp8', 'video/webm'];
const CHUNK_MS = 2_000;
const BITS_PER_SECOND = 1_500_000;
const MAX_BYTES = 60_000_000;
const STOP_WAIT_MS = 3_000;

export function chooseVideoType(prefersMp4: boolean, isSupported: (type: string) => boolean): string | null {
  const inOrder = prefersMp4 ? [...MP4_TYPES, ...WEBM_TYPES] : [...WEBM_TYPES, ...MP4_TYPES];
  return inOrder.find((type) => isSupported(type)) ?? null;
}

export function videoFileName(type: string): string {
  return type.startsWith('video/mp4') ? 'camera.mp4' : 'camera.webm';
}

export function supportedVideoType(): string | null {
  if (typeof MediaRecorder === 'undefined' || typeof MediaRecorder.isTypeSupported !== 'function') return null;
  return chooseVideoType(navigator.vendor.startsWith('Apple'), (type) => MediaRecorder.isTypeSupported(type));
}

export interface RecordedVideo {
  readonly name: string;
  readonly bytes: Uint8Array;
}

export class CameraVideo {
  private readonly chunks: Blob[] = [];
  private size = 0;

  private constructor(
    private readonly recorder: MediaRecorder,
    private readonly type: string,
    onChunk: (chunk: Blob) => void,
  ) {
    recorder.addEventListener('dataavailable', (event) => {
      if (event.data.size === 0) return;
      this.chunks.push(event.data);
      this.size += event.data.size;
      onChunk(event.data);
      if (this.size > MAX_BYTES && this.recorder.state === 'recording') {
        console.info(`dewidebug [diagnostics] camera video stopped at its size limit bytes=${this.size}`);
        this.recorder.stop();
      }
    });
    recorder.addEventListener('error', (event) => console.warn('[diagnostics] camera video failed', event));
  }

  static start(stream: MediaStream, type: string, onChunk: (chunk: Blob) => void): CameraVideo | null {
    try {
      const recorder = new MediaRecorder(stream, { mimeType: type, videoBitsPerSecond: BITS_PER_SECOND });
      const video = new CameraVideo(recorder, type, onChunk);
      recorder.start(CHUNK_MS);
      console.info(`dewidebug [diagnostics] camera video started type=${type}`);
      return video;
    } catch (error) {
      console.warn('[diagnostics] camera video could not start', error);
      return null;
    }
  }

  async finish(): Promise<RecordedVideo | null> {
    if (this.recorder.state !== 'inactive') {
      const stopped = new Promise<void>((resolve) => {
        this.recorder.addEventListener('stop', () => resolve(), { once: true });
        window.setTimeout(resolve, STOP_WAIT_MS);
      });
      this.recorder.stop();
      await stopped;
    }
    if (this.chunks.length === 0) return null;
    const joined = await new Blob(this.chunks, { type: this.type }).arrayBuffer();
    return { name: videoFileName(this.type), bytes: new Uint8Array(joined) };
  }
}
