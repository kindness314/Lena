import { isCrossTabStale, verifyAndBumpCrossTabRev } from "./cross-tab";
import { defaultState, sanitizeState, STORAGE_KEY } from "./state";
import { evictRegenerableCache, requestStoragePersistenceOnce } from "./storage-keys";
import type { State } from "./types";

let saveFailed = false;
let loadBlocked = false;

export const STATE_SAVE_STATUS = "state:save-status";
export const hasUnsavedState = (): boolean => saveFailed;
export const hasBlockedStateLoad = (): boolean => loadBlocked;

export function loadState(): State {
  loadBlocked = false;
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (raw === null) return defaultState();
    const parsed: unknown = JSON.parse(raw);
    return sanitizeState(parsed);
  } catch {
    loadBlocked = true;
    return defaultState();
  }
}

export function saveState(state: State): void {
  if (loadBlocked || isCrossTabStale() || !verifyAndBumpCrossTabRev()) return;
  requestStoragePersistenceOnce();
  const payload = JSON.stringify(state);
  let failed = false;
  try {
    localStorage.setItem(STORAGE_KEY, payload);
  } catch {
    if (evictRegenerableCache()) {
      try {
        localStorage.setItem(STORAGE_KEY, payload);
      } catch {
        failed = true;
      }
    } else {
      failed = true;
    }
  }
  if (failed === saveFailed) return;
  saveFailed = failed;
  if (typeof window !== "undefined") window.dispatchEvent(new Event(STATE_SAVE_STATUS));
}
