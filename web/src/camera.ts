export async function startRearCamera(video: HTMLVideoElement): Promise<boolean> {
  if (typeof navigator.mediaDevices?.getUserMedia !== 'function') return false;
  try {
    const stream = await navigator.mediaDevices.getUserMedia({
      audio: false,
      video: { facingMode: { ideal: 'environment' }, width: { ideal: 1920 }, height: { ideal: 1080 } },
    });
    video.srcObject = stream;
    await video.play().catch((error: unknown) => console.warn('[camera] play() was refused', error));
    const settings = stream.getVideoTracks()[0]?.getSettings();
    console.info(
      `[camera] started facingMode=${settings?.facingMode ?? 'unknown'} size=${settings?.width}x${settings?.height}`,
    );
    return true;
  } catch (error) {
    console.warn('[camera] getUserMedia failed', error);
    return false;
  }
}
