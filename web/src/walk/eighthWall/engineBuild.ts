export interface EngineBuild {
  readonly version: string;
  readonly folder: string;
  readonly cachePrefix: string;
  readonly files: ReadonlyArray<{ readonly name: string; readonly bytes: number }>;
}

declare const __WALK_ENGINE__: EngineBuild;

export const engineBuild: EngineBuild = __WALK_ENGINE__;
