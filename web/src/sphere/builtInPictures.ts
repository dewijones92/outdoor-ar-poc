const files = import.meta.glob<string>('../../../app/src/main/assets/*_sphere.{png,jpg,webp}', {
  eager: true,
  query: '?url',
  import: 'default',
});

export async function builtInPicture(fileName: string): Promise<Blob> {
  const url = Object.entries(files).find(([path]) => path.endsWith(`/${fileName}`))?.[1];
  if (url === undefined) throw new Error('This picture was not built into the app');
  const response = await fetch(url);
  if (!response.ok) throw new Error(`The built-in picture answered ${response.status}`);
  return response.blob();
}
