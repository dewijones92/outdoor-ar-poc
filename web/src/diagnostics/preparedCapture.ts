import { WebZip, type WebCapture } from '../brain';
import type { RecordedVideo } from './cameraVideo';

interface Entry {
  readonly name: string;
  readonly bytes: Uint8Array;
}

function signed(bytes: Uint8Array): Int8Array {
  return new Int8Array(bytes.buffer, bytes.byteOffset, bytes.byteLength);
}

export class PreparedCapture {
  private readonly encoder = new TextEncoder();
  private readonly data: Entry[];

  constructor(
    private readonly capture: WebCapture,
    private readonly videos: readonly RecordedVideo[],
    private readonly now: () => number = Date.now,
  ) {
    this.data = capture.dataFiles().map((file) => ({ name: file.name, bytes: this.encoder.encode(file.text) }));
    this.data.push(...videos);
  }

  get hasVideo(): boolean {
    return this.videos.length > 0;
  }

  get lengthText(): string {
    return this.capture.lengthText;
  }

  file(note: string): File {
    const nowMs = this.now();
    const videoNames = this.videos.map((video) => video.name).join(', ');
    const metadata = this.capture.metadataFile(note, videoNames || null);
    const zip = new WebZip(nowMs);
    const pieces: BlobPart[] = [];
    for (const entry of [{ name: metadata.name, bytes: this.encoder.encode(metadata.text) }, ...this.data]) {
      pieces.push(zip.header(entry.name, signed(entry.bytes)), entry.bytes);
    }
    pieces.push(zip.ending());
    return new File(pieces, this.capture.fileName(nowMs), { type: 'application/zip' });
  }
}
