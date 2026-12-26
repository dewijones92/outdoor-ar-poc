export class EngineProblem extends Error {
  constructor(name: string, cause: unknown) {
    super(`${name}: ${String(cause)}`, { cause });
    this.name = name;
  }
}
