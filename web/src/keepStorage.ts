export async function askToKeepStorage(storage: Pick<Partial<StorageManager>, 'persist'> | undefined): Promise<void> {
  if (typeof storage?.persist !== 'function') {
    console.info('dewidebug [storage] this browser cannot promise to keep what is stored');
    return;
  }
  try {
    console.info(`dewidebug [storage] asked to keep what is stored, granted=${await storage.persist()}`);
  } catch (error) {
    console.warn('dewidebug [storage] asking to keep what is stored failed', error);
  }
}
