function isOutside(dialog: HTMLDialogElement, event: MouseEvent): boolean {
  const box = dialog.getBoundingClientRect();
  return (
    event.clientX < box.left || event.clientX > box.right || event.clientY < box.top || event.clientY > box.bottom
  );
}

export function openSheet(dialog: HTMLDialogElement): void {
  if (dialog.open) return;
  dialog.showModal();
  dialog.scrollTop = 0;
}

export function bindSheets(): void {
  document.querySelectorAll<HTMLDialogElement>('dialog.panel').forEach((dialog) => {
    let pressedOutside = false;
    dialog.addEventListener('pointerdown', (event) => {
      pressedOutside = event.target === dialog && isOutside(dialog, event);
    });
    dialog.addEventListener('click', (event) => {
      if (pressedOutside && event.target === dialog && isOutside(dialog, event)) dialog.close();
      pressedOutside = false;
    });
    dialog.querySelectorAll<HTMLButtonElement>('[data-close]').forEach((closer) => {
      closer.addEventListener('click', () => dialog.close());
    });
  });
}
