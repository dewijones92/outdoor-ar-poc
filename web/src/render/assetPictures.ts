import { assetPicture, assetPictureLight } from '../brain';
import { SceneRenderer } from './sceneRenderer';

const SIZE_PX = 192;
const PICTURES_PER_FRAME = 2;

export function drawAssetPictures(images: ReadonlyMap<string, HTMLImageElement>): void {
  const canvas = document.createElement('canvas');
  const renderer = SceneRenderer.create(canvas);
  if (!renderer) return;
  renderer.resize(SIZE_PX, SIZE_PX);
  const waiting = [...images];
  const light = assetPictureLight();
  const startedAt = performance.now();
  const drawSome = () => {
    for (const [assetId, image] of waiting.splice(0, PICTURES_PER_FRAME)) {
      const draw = assetPicture(assetId);
      if (!draw) continue;
      renderer.draw({ draws: [draw], light, shadows: null, sphere: null });
      image.src = canvas.toDataURL('image/png');
      image.hidden = false;
    }
    if (waiting.length > 0) {
      requestAnimationFrame(drawSome);
      return;
    }
    renderer.dispose();
    console.info(`dewidebug [render] object pictures=${images.size} tookMs=${(performance.now() - startedAt).toFixed(0)}`);
  };
  requestAnimationFrame(drawSome);
}
