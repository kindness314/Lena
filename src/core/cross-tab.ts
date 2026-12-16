import { CROSS_TAB_GUARD_KEYS } from "./storage-keys";

export const CROSS_TAB_STALE_EVENT = "lena:cross-tab-stale";

let stale = false;
let staleKey: string | null = null;
let listenerBound = false;

export function isCrossTabStale(): boolean {
  return stale;
}

export function getCrossTabStaleKey(): string | null {
  return staleKey;
}

function markStale(key: string | null): void {
  if (stale) return;
  stale = true;
  staleKey = key;
  if (typeof window !== "undefined") {
    window.dispatchEvent(new Event(CROSS_TAB_STALE_EVENT));
  }
}

function handleStorageEvent(event: StorageEvent): void {
  if (typeof window !== "undefined" && event.storageArea && event.storageArea !== window.localStorage) {
    return;
  }
  if (event.key === null || CROSS_TAB_GUARD_KEYS.has(event.key)) {
    markStale(event.key);
  }
}

export function initCrossTabGuard(): void {
  if (listenerBound || typeof window === "undefined") return;
  listenerBound = true;
  window.addEventListener("storage", handleStorageEvent);
}

/** 仅供测试重置模块状态。 */
export function resetCrossTabGuardForTest(): void {
  stale = false;
  staleKey = null;
}
