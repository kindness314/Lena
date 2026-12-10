import type { State } from "./types";
import { defaultState, sanitizeState, STORAGE_KEY } from "./state";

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
  if (loadBlocked) return;
  let failed = false;
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
  } catch {
    failed = true;
  }
  if (failed === saveFailed) return;
  saveFailed = failed;
  if (typeof window !== "undefined") window.dispatchEvent(new Event(STATE_SAVE_STATUS));
}
