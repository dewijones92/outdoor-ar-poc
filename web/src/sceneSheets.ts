import { element } from './dom';
import { openSheet } from './sheets';

const CONFIRMED = 'yes';

function confirmed(dialog: HTMLDialogElement): Promise<boolean> {
  dialog.returnValue = '';
  return new Promise((resolve) => {
    dialog.addEventListener('close', () => resolve(dialog.returnValue === CONFIRMED), { once: true });
    openSheet(dialog);
  });
}

export async function askForNewName(currentName: string): Promise<string | null> {
  const input = element<HTMLInputElement>('rename-name');
  input.value = currentName;
  const answer = confirmed(element<HTMLDialogElement>('rename-dialog'));
  input.focus();
  input.select();
  return (await answer) ? input.value : null;
}

export function askToDelete(name: string): Promise<boolean> {
  element('delete-title').textContent = `Delete ${name}?`;
  return confirmed(element<HTMLDialogElement>('delete-dialog'));
}
