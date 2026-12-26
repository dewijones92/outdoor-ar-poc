import type { Xr8, Xr8Window } from './xr8Types';

const LOAD_TIMEOUT_MS = 60_000;

let ready: Promise<Xr8> | null = null;

export async function loadEngine(scriptUrl: string, abandoned: AbortSignal): Promise<Xr8> {
  const loading = (ready ??= prepare(scriptUrl));
  const startOver = () => {
    if (ready === loading) ready = null;
  };
  loading.catch(startOver);
  try {
    return await orGiveUp(loading, abandoned);
  } catch (error) {
    if (!abandoned.aborted) startOver();
    throw error;
  }
}

async function prepare(scriptUrl: string): Promise<Xr8> {
  const xr8 = (window as Xr8Window).XR8 ?? (await runScript(scriptUrl));
  await xr8.loadChunk('slam');
  await xr8.initialize();
  console.info(`dewidebug [walk] engine ready version=${xr8.version()}`);
  return xr8;
}

function runScript(url: string): Promise<Xr8> {
  return new Promise((resolve, reject) => {
    const script = document.createElement('script');
    const settle = () => {
      const { XR8 } = window as Xr8Window;
      if (XR8) resolve(XR8);
    };
    window.addEventListener('xrloaded', settle, { once: true });
    script.addEventListener('load', settle);
    script.addEventListener('error', () => {
      script.remove();
      reject(new Error('The engine script did not load'));
    });
    script.async = true;
    script.src = url;
    document.head.append(script);
  });
}

function orGiveUp<T>(work: Promise<T>, abandoned: AbortSignal): Promise<T> {
  return new Promise((resolve, reject) => {
    const giveUp = () => reject(new Error(abandoned.aborted ? 'Stopped by the person' : 'The engine took too long'));
    const timer = setTimeout(giveUp, LOAD_TIMEOUT_MS);
    abandoned.addEventListener('abort', giveUp);
    if (abandoned.aborted) giveUp();
    work.then(resolve, reject).finally(() => {
      clearTimeout(timer);
      abandoned.removeEventListener('abort', giveUp);
    });
  });
}
