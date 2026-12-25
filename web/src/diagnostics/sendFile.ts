export type SendOutcome = 'shared' | 'cancelled' | 'saved' | 'saved-instead';

export interface Sharer {
  canShare?(data: { files: File[] }): boolean;
  share?(data: { files: File[]; title?: string }): Promise<void>;
}

const LINK_LIFETIME_MS = 60_000;

export function saveToPhone(file: File): void {
  const url = URL.createObjectURL(file);
  const link = document.createElement('a');
  link.href = url;
  link.download = file.name;
  document.body.append(link);
  link.click();
  link.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), LINK_LIFETIME_MS);
}

function canShareFile(sharer: Sharer, file: File): boolean {
  return typeof sharer.share === 'function' && sharer.canShare?.({ files: [file] }) === true;
}

export async function shareOrSave(file: File, sharer: Sharer, save: (file: File) => void): Promise<SendOutcome> {
  if (!canShareFile(sharer, file)) {
    console.info(`dewidebug [diagnostics] this browser cannot share ${file.type}; saving instead bytes=${file.size}`);
    save(file);
    return 'saved-instead';
  }
  try {
    await sharer.share?.({ files: [file], title: file.name });
    return 'shared';
  } catch (error) {
    if ((error as { name?: string } | null)?.name === 'AbortError') return 'cancelled';
    console.warn('dewidebug [diagnostics] sharing was refused; saving instead', error);
    save(file);
    return 'saved-instead';
  }
}
