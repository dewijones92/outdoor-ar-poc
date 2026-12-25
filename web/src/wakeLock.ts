export interface AwakeHandle {
  release(): Promise<void>;
  addEventListener(type: 'release', listener: () => void): void;
}

export interface AwakeSource {
  request(type: 'screen'): Promise<AwakeHandle>;
}

export class ScreenAwake {
  private wanted = false;
  private handle: AwakeHandle | null = null;

  constructor(private readonly source: AwakeSource | undefined) {}

  async keep(): Promise<void> {
    if (this.wanted) return;
    this.wanted = true;
    if (!this.source) {
      console.info('dewidebug [wake-lock] this browser cannot keep the screen on');
      return;
    }
    try {
      const handle = await this.source.request('screen');
      if (!this.wanted || this.handle) {
        await handle.release();
        return;
      }
      this.handle = handle;
      handle.addEventListener('release', () => {
        if (this.handle === handle) this.handle = null;
        console.info(`dewidebug [wake-lock] released stillWanted=${this.wanted}`);
      });
      console.info('dewidebug [wake-lock] keeping the screen on');
    } catch (error) {
      console.warn('dewidebug [wake-lock] refused', error);
    }
  }

  async letGo(): Promise<void> {
    this.wanted = false;
    const handle = this.handle;
    this.handle = null;
    try {
      await handle?.release();
    } catch (error) {
      console.warn('dewidebug [wake-lock] could not release', error);
    }
  }
}
