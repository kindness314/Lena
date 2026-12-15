type Live2dStageModule = typeof import("./live2d-stage");

let modulePromise: Promise<Live2dStageModule> | null = null;
let loadedModule: Live2dStageModule | null = null;

export function getLoadedLive2dModule(): Live2dStageModule | null {
  return loadedModule;
}

export function loadLive2dModule(): Promise<Live2dStageModule> {
  if (loadedModule) return Promise.resolve(loadedModule);
  modulePromise ??= import("./live2d-stage")
    .then((mod) => {
      loadedModule = mod;
      return mod;
    })
    .catch((err) => {
      modulePromise = null;
      throw err;
    });
  return modulePromise;
}
