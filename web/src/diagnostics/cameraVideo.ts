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

export function videoFileName(type: string, clip: number): string {
  const ending = type.startsWith('video/mp4') ? 'mp4' : 'webm';
  return clip === 1 ? `camera.${ending}` : `camera-${clip}.${ending}`;
}

export function supportedVideoType(): string | null {
  if (typeof MediaRecorder === 'undefined' || typeof MediaRecorder.isTypeSupported !== 'function') return null;
  return chooseVideoType(navigator.vendor.startsWith('Apple'), (type) => MediaRecorder.isTypeSupported(type));
}

export interface RecordedVideo {
  readonly name: string;
  readonly bytes: Uint8Array;
}

type OnVideoChunk = (chunk: Blob, name: string) => void;

class CameraClip {
  private readonly chunks: Blob[] = [];
  private readonly ended: Promise<void>;
  private bytes = 0;

  private constructor(
    private readonly recorder: MediaRecorder,
    private readonly type: string,
    private readonly name: string,
    maxBytes: number,
    onChunk: OnVideoChunk,
  ) {
    this.ended = new Promise((resolve) => recorder.addEventListener('stop', () => resolve(), { once: true }));
    recorder.addEventListener('dataavailable', (event) => {
      if (event.data.size === 0) return;
      this.chunks.push(event.data);
      this.bytes += event.data.size;
      onChunk(event.data, name);
      if (this.bytes > maxBytes && this.recorder.state === 'recording') {
        console.info(`dewidebug [diagnostics] camera video stopped at its size limit name=${name} bytes=${this.bytes}`);
        this.recorder.stop();
      }
    });
    recorder.addEventListener('error', (event) => console.warn('[diagnostics] camera video failed', event));
  }

  static start(
    stream: MediaStream,
    type: string,
    name: string,
    maxBytes: number,
    onChunk: OnVideoChunk,
  ): CameraClip | null {
    try {
      const recorder = new MediaRecorder(stream, { mimeType: type, videoBitsPerSecond: BITS_PER_SECOND });
      const clip = new CameraClip(recorder, type, name, maxBytes, onChunk);
      recorder.start(CHUNK_MS);
      console.info(`dewidebug [diagnostics] camera video started name=${name} type=${type}`);
      return clip;
    } catch (error) {
      console.warn('[diagnostics] camera video could not start', error);
      return null;
    }
  }

  get size(): number {
    return this.bytes;
  }

  stop(): void {
    if (this.recorder.state !== 'inactive') this.recorder.stop();
  }

  async finish(): Promise<RecordedVideo | null> {
    this.stop();
    await Promise.race([this.ended, new Promise((resolve) => setTimeout(resolve, STOP_WAIT_MS))]);
    if (this.chunks.length === 0) return null;
    const joined = await new Blob(this.chunks, { type: this.type }).arrayBuffer();
    return { name: this.name, bytes: new Uint8Array(joined) };
  }
}

export class CameraVideo {
  private readonly clips: CameraClip[] = [];

  constructor(
    private readonly type: string,
    private readonly onChunk: OnVideoChunk,
  ) {}

  cameraStarted(stream: MediaStream): void {
    this.cameraStopped();
    const left = MAX_BYTES - this.clips.reduce((total, clip) => total + clip.size, 0);
    if (left <= 0) return;
    const name = videoFileName(this.type, this.clips.length + 1);
    const clip = CameraClip.start(stream, this.type, name, left, this.onChunk);
    if (clip) this.clips.push(clip);
  }

  cameraStopped(): void {
    this.clips.at(-1)?.stop();
  }

  async finish(): Promise<RecordedVideo[]> {
    const finished = await Promise.all(this.clips.map((clip) => clip.finish()));
    return finished.filter((clip) => clip !== null);
  }
}
