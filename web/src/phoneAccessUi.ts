import { WebPhoneAccess } from './brain';
import { element } from './dom';

export class PhoneAccessUi {
  private readonly access = new WebPhoneAccess();
  private readonly card = element('access-card');

  readonly actions: Record<string, () => void>;

  constructor(tryAgain: () => void) {
    element('camera-opening').textContent = this.access.opening;
    element('access-try-again').textContent = this.access.tryAgain;
    element('access-carry-on').textContent = this.access.carryOn;
    this.actions = {
      'access-try-again': tryAgain,
      'access-carry-on': () => {
        this.access.carryOnWithout();
        this.render();
      },
    };
  }

  cameraOpening(): void {
    this.access.cameraOpening();
    this.render();
  }

  cameraShown(): void {
    this.access.cameraShown(performance.now());
    this.render();
  }

  cameraFailed(errorName: string | null): void {
    this.access.cameraFailed(errorName ?? this.access.notOffered);
    this.render();
  }

  cameraTaken(): boolean {
    const openAgain = this.access.cameraTaken(performance.now());
    console.warn(`dewidebug [camera] the phone took the camera away openAgain=${openAgain}`);
    this.render();
    return openAgain;
  }

  cameraPutAway(): void {
    this.access.cameraPutAway();
    this.render();
  }

  motionAnswered(isRefused: boolean): void {
    this.access.motionAnswered(isRefused);
    this.render();
  }

  private render(): void {
    const card = this.access.card() ?? null;
    element('camera-opening').hidden = !this.access.isOpening() || card !== null;
    this.card.hidden = card === null;
    element('access-title').textContent = card?.title ?? '';
    element('access-words').textContent = card?.words ?? '';
  }
}
