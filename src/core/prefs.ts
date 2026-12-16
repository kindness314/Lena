import { isCrossTabStale, verifyAndBumpCrossTabRev } from "./cross-tab";
import { isSafeDictKey } from "./json-guard";
import { STORAGE_KEYS } from "./storage-keys";
import type { ThemeMode } from "./types";

export const PREF_KEYS = {
  readerPrefs: STORAGE_KEYS.readerPrefs,
  readerProgress: STORAGE_KEYS.readerProgress,
  readerLast: STORAGE_KEYS.readerLast,
  reviewStyle: STORAGE_KEYS.reviewStyle,
  arcadeBest: STORAGE_KEYS.arcadeBest,
  wordleDaily: STORAGE_KEYS.wordleDaily,
  galSprite: STORAGE_KEYS.galSprite,
  galAnimeSprite: STORAGE_KEYS.galAnimeSprite,
  galAnimeCast: STORAGE_KEYS.galAnimeCast,
  galWardrobe: STORAGE_KEYS.galWardrobe,
  galArtStyle: STORAGE_KEYS.galArtStyle,
  galBoxOpacity: STORAGE_KEYS.galBoxOpacity,
} as const;

export interface WorkspacePrefs {
  readerPrefs?: { size: number; leading: number };
  readerProgress?: Record<string, number>;
  readerLast?: string;
  reviewStyle?: "flashcard" | "quiz";
  arcadeBest?: Record<string, number>;
  wordleDaily?: Record<string, true>;
  galSprite?: boolean;
  galAnimeSprite?: boolean;
  galAnimeCast?: "auto" | "lena";
  galWardrobe?: Record<string, unknown>;
  galArtStyle?: "classic" | "anime" | "live2d";
  galBoxOpacity?: number;
}

const WARDROBE_KEYS = new Set(["cast", "lenaOutfit", "lenaPose", "pinnedId"]);

function safeJson(raw: string | null): unknown {
  if (!raw) return undefined;
  try {
    return JSON.parse(raw);
  } catch {
    return undefined;
  }
}

function readBoolFlag(raw: string | null): boolean | undefined {
  return raw === "0" ? false : raw === "1" ? true : undefined;
}

export function sanitizeWorkspacePrefs(raw: unknown): WorkspacePrefs {
  if (!raw || typeof raw !== "object" || Array.isArray(raw)) return {};
  const src = raw as Record<string, unknown>;
  const out: WorkspacePrefs = {};

  if (src.readerPrefs && typeof src.readerPrefs === "object" && !Array.isArray(src.readerPrefs)) {
    const p = src.readerPrefs as Record<string, unknown>;
    const size = typeof p.size === "number" && Number.isFinite(p.size) ? Math.min(2, Math.max(0, Math.trunc(p.size))) : 1;
    const leading = typeof p.leading === "number" && Number.isFinite(p.leading) ? Math.min(2, Math.max(0, Math.trunc(p.leading))) : 1;
    out.readerPrefs = { size, leading };
  }

  if (src.readerProgress && typeof src.readerProgress === "object" && !Array.isArray(src.readerProgress)) {
    const clean: Record<string, number> = {};
    let count = 0;
    for (const k in src.readerProgress as Record<string, unknown>) {
      if (!Object.hasOwn(src.readerProgress, k)) continue;
      if (!isSafeDictKey(k, 64)) continue;
      const v = (src.readerProgress as Record<string, unknown>)[k];
      if (typeof v === "number" && Number.isFinite(v) && v >= 0 && v <= 100) {
        clean[k] = Math.round(v);
        if (++count >= 5000) break;
      }
    }
    if (count > 0) out.readerProgress = clean;
  }

  if (typeof src.readerLast === "string" && src.readerLast.trim() && src.readerLast.length <= 64) {
    out.readerLast = src.readerLast.trim();
  }

  if (src.reviewStyle === "flashcard" || src.reviewStyle === "quiz") {
    out.reviewStyle = src.reviewStyle;
  }

  if (src.arcadeBest && typeof src.arcadeBest === "object" && !Array.isArray(src.arcadeBest)) {
    const clean: Record<string, number> = {};
    let count = 0;
    for (const k in src.arcadeBest as Record<string, unknown>) {
      if (!Object.hasOwn(src.arcadeBest, k)) continue;
      if (!isSafeDictKey(k, 48)) continue;
      const v = (src.arcadeBest as Record<string, unknown>)[k];
      if (typeof v === "number" && Number.isFinite(v) && v >= 0) {
        clean[k] = Math.min(1_000_000, Math.trunc(v));
        if (++count >= 200) break;
      }
    }
    if (count > 0) out.arcadeBest = clean;
  }

  if (src.wordleDaily && typeof src.wordleDaily === "object" && !Array.isArray(src.wordleDaily)) {
    const clean: Record<string, true> = {};
    let count = 0;
    for (const k in src.wordleDaily as Record<string, unknown>) {
      if (!Object.hasOwn(src.wordleDaily, k)) continue;
      if (!isSafeDictKey(k, 48)) continue;
      const v = (src.wordleDaily as Record<string, unknown>)[k];
      if (v === true) {
        clean[k] = true;
        if (++count >= 800) break;
      }
    }
    if (count > 0) out.wordleDaily = clean;
  }

  if (typeof src.galSprite === "boolean") {
    out.galSprite = src.galSprite;
  }

  if (typeof src.galAnimeSprite === "boolean") {
    out.galAnimeSprite = src.galAnimeSprite;
  }

  if (src.galAnimeCast === "auto" || src.galAnimeCast === "lena") {
    out.galAnimeCast = src.galAnimeCast;
  }

  if (src.galWardrobe && typeof src.galWardrobe === "object" && !Array.isArray(src.galWardrobe)) {
    const clean: Record<string, unknown> = {};
    let count = 0;
    for (const k in src.galWardrobe as Record<string, unknown>) {
      if (!Object.hasOwn(src.galWardrobe, k)) continue;
      if (!WARDROBE_KEYS.has(k)) continue;
      const v = (src.galWardrobe as Record<string, unknown>)[k];
      if ((typeof v === "string" && v.length <= 64) || (k === "pinnedId" && v === null)) {
        clean[k] = v;
        if (++count >= 4) break;
      }
    }
    if (count > 0) out.galWardrobe = clean;
  }

  if (src.galArtStyle === "classic" || src.galArtStyle === "anime" || src.galArtStyle === "live2d") {
    out.galArtStyle = src.galArtStyle;
  }

  if (typeof src.galBoxOpacity === "number" && Number.isFinite(src.galBoxOpacity)) {
    const clamped = Math.max(0.15, Math.min(0.9, src.galBoxOpacity));
    out.galBoxOpacity = Number(clamped.toFixed(2));
  }

  return out;
}

export function readWorkspacePrefs(): WorkspacePrefs {
  if (typeof localStorage === "undefined") return {};
  try {
    const opacityRaw = localStorage.getItem(PREF_KEYS.galBoxOpacity);
    const parsedOpacity = opacityRaw !== null && opacityRaw !== "" ? Number(opacityRaw) : undefined;
    return sanitizeWorkspacePrefs({
      readerPrefs: safeJson(localStorage.getItem(PREF_KEYS.readerPrefs)),
      readerProgress: safeJson(localStorage.getItem(PREF_KEYS.readerProgress)),
      readerLast: localStorage.getItem(PREF_KEYS.readerLast) ?? undefined,
      reviewStyle: localStorage.getItem(PREF_KEYS.reviewStyle) ?? undefined,
      arcadeBest: safeJson(localStorage.getItem(PREF_KEYS.arcadeBest)),
      wordleDaily: safeJson(localStorage.getItem(PREF_KEYS.wordleDaily)),
      galSprite: readBoolFlag(localStorage.getItem(PREF_KEYS.galSprite)),
      galAnimeSprite: readBoolFlag(localStorage.getItem(PREF_KEYS.galAnimeSprite)),
      galAnimeCast: localStorage.getItem(PREF_KEYS.galAnimeCast) ?? undefined,
      galWardrobe: safeJson(localStorage.getItem(PREF_KEYS.galWardrobe)),
      galArtStyle: localStorage.getItem(PREF_KEYS.galArtStyle) ?? undefined,
      galBoxOpacity: parsedOpacity,
    });
  } catch {
    return {};
  }
}

export function snapshotWorkspacePrefsRaw(): Record<string, string | null> {
  const snap: Record<string, string | null> = {};
  if (typeof localStorage === "undefined") return snap;
  for (const key of Object.values(PREF_KEYS)) {
    try {
      snap[key] = localStorage.getItem(key);
    } catch {
      snap[key] = null;
    }
  }
  return snap;
}

export function restoreWorkspacePrefsRaw(snapshot: Record<string, string | null>): boolean {
  if (typeof localStorage === "undefined") return false;
  let allOk = true;
  for (const [key, val] of Object.entries(snapshot)) {
    try {
      if (val === null) localStorage.removeItem(key);
      else localStorage.setItem(key, val);
    } catch {
      allOk = false;
    }
  }
  return allOk;
}

export function writeWorkspacePrefs(prefs: WorkspacePrefs, opts?: { replace?: boolean; force?: boolean }): boolean {
  if (typeof localStorage === "undefined") return false;
  if (!opts?.force && (isCrossTabStale() || !verifyAndBumpCrossTabRev())) return false;
  const replace = opts?.replace ?? true;
  const clean = sanitizeWorkspacePrefs(prefs);
  const previousRaw = snapshotWorkspacePrefsRaw();
  const setOrRemove = (key: string, value: string | undefined): void => {
    if (value !== undefined) localStorage.setItem(key, value);
    else if (replace) localStorage.removeItem(key);
  };
  try {
    setOrRemove(PREF_KEYS.readerPrefs, clean.readerPrefs ? JSON.stringify(clean.readerPrefs) : undefined);
    setOrRemove(PREF_KEYS.readerProgress, clean.readerProgress ? JSON.stringify(clean.readerProgress) : undefined);
    setOrRemove(PREF_KEYS.readerLast, clean.readerLast);
    setOrRemove(PREF_KEYS.reviewStyle, clean.reviewStyle);
    setOrRemove(PREF_KEYS.arcadeBest, clean.arcadeBest ? JSON.stringify(clean.arcadeBest) : undefined);
    setOrRemove(PREF_KEYS.wordleDaily, clean.wordleDaily ? JSON.stringify(clean.wordleDaily) : undefined);
    setOrRemove(PREF_KEYS.galSprite, typeof clean.galSprite === "boolean" ? (clean.galSprite ? "1" : "0") : undefined);
    setOrRemove(
      PREF_KEYS.galAnimeSprite,
      typeof clean.galAnimeSprite === "boolean" ? (clean.galAnimeSprite ? "1" : "0") : undefined,
    );
    setOrRemove(PREF_KEYS.galAnimeCast, clean.galAnimeCast);
    setOrRemove(PREF_KEYS.galWardrobe, clean.galWardrobe ? JSON.stringify(clean.galWardrobe) : undefined);
    setOrRemove(PREF_KEYS.galArtStyle, clean.galArtStyle);
    setOrRemove(
      PREF_KEYS.galBoxOpacity,
      typeof clean.galBoxOpacity === "number" ? clean.galBoxOpacity.toFixed(2) : undefined,
    );
    return true;
  } catch {
    restoreWorkspacePrefsRaw(previousRaw);
    return false;
  }
}

/** 将用户外观主题（跟随系统 / 浅色 / 深色）同步到 <html> 与动态 theme-color。 */
export function applyTheme(mode: ThemeMode | undefined): void {
  if (typeof document === "undefined") return;
  const resolved: ThemeMode = mode === "light" || mode === "dark" ? mode : "auto";
  const root = document.documentElement;
  if (resolved === "auto") {
    root.removeAttribute("data-theme");
  } else {
    root.setAttribute("data-theme", resolved);
  }
  const prefersDark =
    resolved === "dark" ||
    (resolved === "auto" && typeof window !== "undefined" && window.matchMedia?.("(prefers-color-scheme: dark)").matches);
  const color = prefersDark ? "#0e0d12" : "#f6f1ea";
  const existing = document.head.querySelectorAll<HTMLMetaElement>('meta[name="theme-color"]');
  if (resolved === "auto") {
    let hasLight = false;
    let hasDark = false;
    existing.forEach((m) => {
      if (m.media.includes("light")) { m.content = "#f6f1ea"; hasLight = true; }
      else if (m.media.includes("dark")) { m.content = "#0e0d12"; hasDark = true; }
      else m.remove();
    });
    if (!hasLight) {
      const m = document.createElement("meta");
      m.name = "theme-color";
      m.media = "(prefers-color-scheme: light)";
      m.content = "#f6f1ea";
      document.head.prepend(m);
    }
    if (!hasDark) {
      const m = document.createElement("meta");
      m.name = "theme-color";
      m.media = "(prefers-color-scheme: dark)";
      m.content = "#0e0d12";
      document.head.prepend(m);
    }
  } else {
    let primary = existing[0];
    existing.forEach((m, i) => {
      if (i > 0) m.remove();
    });
    if (!primary) {
      primary = document.createElement("meta");
      primary.name = "theme-color";
      document.head.prepend(primary);
    }
    primary.removeAttribute("media");
    primary.content = color;
  }
}
