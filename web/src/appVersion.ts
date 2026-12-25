export async function switchToWaitingVersion(isIdle: () => boolean): Promise<void> {
  const workers = navigator.serviceWorker as ServiceWorkerContainer | undefined;
  if (!workers?.controller) return;
  try {
    const waiting = (await workers.getRegistration())?.waiting;
    if (!waiting || !isIdle()) return;
    console.info('dewidebug [version] a newer version is ready; switching before anything is started');
    workers.addEventListener(
      'controllerchange',
      () => {
        if (isIdle()) window.location.reload();
      },
      { once: true },
    );
    waiting.postMessage({ type: 'SKIP_WAITING' });
  } catch (error) {
    console.warn('dewidebug [version] could not look for a newer version', error);
  }
}
