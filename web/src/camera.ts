export type CameraStart = 'started' | 'failed' | 'abandoned';

function stopTracks(stream: MediaStream): void {
  stream.getTracks().forEach((track) => track.stop());
}

export function stopCamera(video: HTMLVideoElement): void {
  const stream = video.srcObject;
  video.srcObject = null;
  if (stream instanceof MediaStream) {
    stopTracks(stream);
    console.info('[camera] stopped');
  }
}

export async function startRearCamera(
  video: HTMLVideoElement,
  stillWanted: () => boolean,
  onStarted: (stream: MediaStream) => void,
): Promise<CameraStart> {
  if (typeof navigator.mediaDevices?.getUserMedia !== 'function') return 'failed';
  let stream: MediaStream;
  try {
    stream = await navigator.mediaDevices.getUserMedia({
      audio: false,
      video: { facingMode: { ideal: 'environment' }, width: { ideal: 1920 }, height: { ideal: 1080 } },
    });
  } catch (error) {
    console.warn('[camera] getUserMedia failed', error);
    return 'failed';
  }
  if (!stillWanted()) {
    stopTracks(stream);
    console.info('[camera] stream arrived after the page was hidden; stopped it');
    return 'abandoned';
  }
  video.srcObject = stream;
  try {
    await video.play();
  } catch (error) {
    if (video.srcObject === stream) video.srcObject = null;
    stopTracks(stream);
    if (!stillWanted()) {
      console.info('[camera] play() stopped because the page was hidden', error);
      return 'abandoned';
    }
    console.warn('[camera] play() was refused; stopped the stream', error);
    return 'failed';
  }
  const settings = stream.getVideoTracks()[0]?.getSettings();
  console.info(
    `[camera] started facingMode=${settings?.facingMode ?? 'unknown'} size=${settings?.width}x${settings?.height}`,
  );
  onStarted(stream);
  return 'started';
}

export interface PictureFollower {
  started(widthPx: number, heightPx: number): void;
  shown(widthPx: number, heightPx: number, capturedAtMs: number, shownAtMs: number): void;
}

export function followPicture(video: HTMLVideoElement, follower: PictureFollower): () => void {
  const noteSize = () => {
    console.info(`dewidebug [camera] picture size=${video.videoWidth}x${video.videoHeight}`);
    follower.started(video.videoWidth, video.videoHeight);
  };
  noteSize();
  if (typeof video.requestVideoFrameCallback !== 'function') {
    console.info('dewidebug [camera] this browser does not say when a picture was taken');
    video.addEventListener('resize', noteSize);
    return () => video.removeEventListener('resize', noteSize);
  }
  let described = false;
  const onFrame = (nowMs: number, frame: VideoFrameCallbackMetadata) => {
    handle = video.requestVideoFrameCallback(onFrame);
    if (!described) {
      described = true;
      console.info(`dewidebug [camera] first picture now=${nowMs.toFixed(1)} details=${JSON.stringify(frame)}`);
    }
    follower.shown(video.videoWidth, video.videoHeight, frame.captureTime ?? Number.NaN, nowMs);
  };
  let handle = video.requestVideoFrameCallback(onFrame);
  return () => video.cancelVideoFrameCallback(handle);
}
