export type LeaveWalk = () => Promise<void> | null;

export class OtherApps {
  private leaveWalk: LeaveWalk = () => null;

  leaveFirstWith(leaveWalk: LeaveWalk): void {
    this.leaveWalk = leaveWalk;
  }

  open(action: () => void): void {
    const leaving = this.leaveWalk();
    if (leaving) void leaving.then(action);
    else action();
  }
}
