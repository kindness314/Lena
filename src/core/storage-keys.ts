/**
 * 全站 localStorage 键集中注册表。
 * 新增持久化键必须在此登记并标明分类，避免备份遗漏或跨标签页覆盖。
 */
export type StorageKeyCategory = "core" | "user" | "pref" | "cache" | "device";

export interface StorageKeySpec {
  readonly key: string;
  readonly category: StorageKeyCategory;
}

export const STORAGE_KEY_REGISTRY = {
  state: { key: "cet6.state.v1", category: "core" },
  campaign: { key: "lena.campaign", category: "core" },
  importsV2: { key: "cet6.imports.v2", category: "user" },
  importLegacy: { key: "cet6.import.v1", category: "user" },
  wordContexts: { key: "lena.contexts.v1", category: "user" },
  readerPrefs: { key: "cet6.reader.prefs", category: "pref" },
  readerProgress: { key: "cet6.reader.progress", category: "pref" },
  readerLast: { key: "cet6.reader.last", category: "pref" },
  reviewStyle: { key: "lena.review.style", category: "pref" },
  arcadeBest: { key: "lena.arcade.best.v1", category: "pref" },
  wordleDaily: { key: "lena.wordle.daily.v1", category: "pref" },
  galSprite: { key: "lena.gal.sprite", category: "pref" },
  galAnimeSprite: { key: "lena.gal.animeSprite", category: "pref" },
  galAnimeCast: { key: "lena.gal.animeCast", category: "pref" },
  galWardrobe: { key: "lena.gal.wardrobe", category: "pref" },
  galArtStyle: { key: "lena.gal.artStyle", category: "pref" },
  galBoxOpacity: { key: "lena.gal.boxOpacity", category: "pref" },
  feedOnline: { key: "lena.feed.online.v1", category: "cache" },
  offlineMarks: { key: "lena.offline.packs.v2", category: "device" },
  voiceProvider: { key: "lena.voice.provider.v1", category: "device" },
  syncRev: { key: "lena.rev.v1", category: "device" },
} as const satisfies Record<string, StorageKeySpec>;

export type StorageKeyName = keyof typeof STORAGE_KEY_REGISTRY;

export const STORAGE_KEYS = {
  state: STORAGE_KEY_REGISTRY.state.key,
  campaign: STORAGE_KEY_REGISTRY.campaign.key,
  importsV2: STORAGE_KEY_REGISTRY.importsV2.key,
  importLegacy: STORAGE_KEY_REGISTRY.importLegacy.key,
  wordContexts: STORAGE_KEY_REGISTRY.wordContexts.key,
  readerPrefs: STORAGE_KEY_REGISTRY.readerPrefs.key,
  readerProgress: STORAGE_KEY_REGISTRY.readerProgress.key,
  readerLast: STORAGE_KEY_REGISTRY.readerLast.key,
  reviewStyle: STORAGE_KEY_REGISTRY.reviewStyle.key,
  arcadeBest: STORAGE_KEY_REGISTRY.arcadeBest.key,
  wordleDaily: STORAGE_KEY_REGISTRY.wordleDaily.key,
  galSprite: STORAGE_KEY_REGISTRY.galSprite.key,
  galAnimeSprite: STORAGE_KEY_REGISTRY.galAnimeSprite.key,
  galAnimeCast: STORAGE_KEY_REGISTRY.galAnimeCast.key,
  galWardrobe: STORAGE_KEY_REGISTRY.galWardrobe.key,
  galArtStyle: STORAGE_KEY_REGISTRY.galArtStyle.key,
  galBoxOpacity: STORAGE_KEY_REGISTRY.galBoxOpacity.key,
  feedOnline: STORAGE_KEY_REGISTRY.feedOnline.key,
  offlineMarks: STORAGE_KEY_REGISTRY.offlineMarks.key,
  voiceProvider: STORAGE_KEY_REGISTRY.voiceProvider.key,
  syncRev: STORAGE_KEY_REGISTRY.syncRev.key,
} as const;

/** 损坏主线存档转存前缀（归属本机恢复副件，不纳入备份）。 */
export const CAMPAIGN_CORRUPT_PREFIX = "lena.campaign.corrupt.";

export function storageKeysByCategory(...categories: readonly StorageKeyCategory[]): string[] {
  const allowed = new Set<StorageKeyCategory>(categories);
  return Object.values(STORAGE_KEY_REGISTRY)
    .filter((entry) => allowed.has(entry.category))
    .map((entry) => entry.key);
}

export const ALL_REGISTERED_STORAGE_KEYS: ReadonlySet<string> = new Set(
  Object.values(STORAGE_KEY_REGISTRY).map((entry) => entry.key),
);

export const CROSS_TAB_GUARD_KEYS: ReadonlySet<string> = new Set(
  storageKeysByCategory("core", "user"),
);

export const CACHE_STORAGE_KEYS: readonly string[] = storageKeysByCategory("cache");

export function isRegisteredStorageKey(key: string): boolean {
  return ALL_REGISTERED_STORAGE_KEYS.has(key) || key.startsWith(CAMPAIGN_CORRUPT_PREFIX);
}

/** 清理可再生缓存（配额不足时优先腾出空间以保障核心学习进度落盘）。 */
export function evictRegenerableCache(): boolean {
  if (typeof localStorage === "undefined") return false;
  let freed = false;
  for (const key of CACHE_STORAGE_KEYS) {
    try {
      if (localStorage.getItem(key) !== null) {
        localStorage.removeItem(key);
        freed = true;
      }
    } catch {
      /* ignore */
    }
  }
  return freed;
}

let persistRequested = false;

/** 首次写入核心数据时静默请求持久化存储权限，降低浏览器回收风险。 */
export function requestStoragePersistenceOnce(): void {
  if (persistRequested) return;
  persistRequested = true;
  if (typeof navigator === "undefined") return;
  try {
    const persist = navigator.storage?.persist;
    if (typeof persist === "function") {
      void persist.call(navigator.storage).catch(() => undefined);
    }
  } catch {
    /* ignore */
  }
}
