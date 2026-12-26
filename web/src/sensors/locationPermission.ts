export class LocationPermission {
  private status: PermissionStatus | null = null;

  async watch(): Promise<void> {
    try {
      this.status = (await navigator.permissions?.query({ name: 'geolocation' })) ?? null;
    } catch (error) {
      console.info('dewidebug [location] this browser does not say whether it would ask', error);
    }
  }

  get wouldAsk(): boolean {
    return this.status?.state === 'prompt';
  }
}
