import { CROSS_TAB_GUARD_KEYS, evictRegenerableCache, STORAGE_KEYS } from "./storage-keys";

export const CROSS_TAB_STALE_EVENT = "lena:cross-tab-stale";

let stale = false;
let staleKey: string | null = null;
let listenerBound = false;
let revGuardActive = false;
let knownRev: string | null = null;
let revCounter = 0;
const tabInstanceId = `${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 8)}`;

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

function safeLocalStorage(): Storage | null {
  try {
    return typeof localStorage !== "undefined" ? localStorage : null;
  } catch {
    return null;
  }
}

/**
 * 写入前单调修订号比对（弥合双标签页几乎同时打开并发写入时 `storage` 事件尚未投递的窗口）。
 * 仅在 `initCrossTabGuard()` 激活后执行比对；若磁盘修订号被其他标签页推进则立即转入陈旧只读态。
 */
export function verifyAndBumpCrossTabRev(): boolean {
  if (stale) return false;
  const store = safeLocalStorage();
  if (!revGuardActive || !store) return true;
  try {
    const diskRev = store.getItem(STORAGE_KEYS.syncRev);
    if (diskRev !== null && diskRev !== knownRev) {
      markStale(STORAGE_KEYS.syncRev);
      return false;
    }
    const nextRev = `${tabInstanceId}:${++revCounter}`;
    try {
      store.setItem(STORAGE_KEYS.syncRev, nextRev);
      knownRev = nextRev;
    } catch {
      if (evictRegenerableCache()) {
        try {
          store.setItem(STORAGE_KEYS.syncRev, nextRev);
          knownRev = nextRev;
        } catch {
          /* best effort when storage completely full */
        }
      }
    }
    return true;
  } catch {
    return true;
  }
}

/** 强制推进跨标签页单调修订号（供备份导入等已校验非陈旧的全量覆盖事务完成后通知其他标签页）。 */
export function bumpCrossTabRevForce(): void {
  const store = safeLocalStorage();
  if (!store) return;
  const nextRev = `${tabInstanceId}:${++revCounter}`;
  try {
    store.setItem(STORAGE_KEYS.syncRev, nextRev);
    knownRev = nextRev;
  } catch {
    if (evictRegenerableCache()) {
      try {
        store.setItem(STORAGE_KEYS.syncRev, nextRev);
        knownRev = nextRev;
      } catch {
        /* ignore */
      }
    }
  }
}

function handleStorageEvent(event: StorageEvent): void {
  const store = safeLocalStorage();
  if (store && event.storageArea && event.storageArea !== store) {
    return;
  }
  if (event.key === null || event.key === STORAGE_KEYS.syncRev || CROSS_TAB_GUARD_KEYS.has(event.key)) {
    markStale(event.key);
  }
}

export function initCrossTabGuard(): void {
  const store = safeLocalStorage();
  if (store && !revGuardActive) {
    try {
      knownRev = store.getItem(STORAGE_KEYS.syncRev);
      revGuardActive = true;
    } catch {
      revGuardActive = false;
    }
  }
  if (listenerBound || typeof window === "undefined") return;
  listenerBound = true;
  window.addEventListener("storage", handleStorageEvent);
}

/** 仅供测试重置模块状态。 */
export function resetCrossTabGuardForTest(): void {
  stale = false;
  staleKey = null;
  revGuardActive = false;
  knownRev = null;
  revCounter = 0;
}
