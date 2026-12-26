const files = import.meta.glob<string>('../../../app/src/main/assets/*_sphere.{png,jpg,webp}', {
  eager: true,
  query: '?url',
  import: 'default',
});

export class PictureNotFetched extends Error {
  override readonly name = 'PictureNotFetched';
}

export async function builtInPicture(fileName: string): Promise<Blob> {
  const url = Object.entries(files).find(([path]) => path.endsWith(`/${fileName}`))?.[1];
  if (url === undefined) throw new Error('This picture was not built into the app');
  try {
    const response = await fetch(url);
    if (!response.ok) throw new Error(`The built-in picture answered ${response.status}`);
    return await response.blob();
  } catch (error) {
    throw new PictureNotFetched(error instanceof Error ? error.message : 'unknown');
  }
}
