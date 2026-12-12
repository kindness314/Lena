import type { ThemeMode } from "./types";

export const PREF_KEYS = {
  readerPrefs: "cet6.reader.prefs",
  readerProgress: "cet6.reader.progress",
  readerLast: "cet6.reader.last",
  reviewStyle: "lena.review.style",
  arcadeBest: "lena.arcade.best.v1",
  galSprite: "lena.gal.sprite",
  galWardrobe: "lena.gal.wardrobe",
} as const;

export interface WorkspacePrefs {
  readerPrefs?: { size: number; leading: number };
  readerProgress?: Record<string, number>;
  readerLast?: string;
  reviewStyle?: "flashcard" | "quiz";
  arcadeBest?: Record<string, number>;
  galSprite?: boolean;
  galWardrobe?: Record<string, unknown>;
}

const FORBIDDEN_KEYS = new Set(["__proto__", "constructor", "prototype"]);

function safeJson(raw: string | null): unknown {
  if (!raw) return undefined;
  try {
    return JSON.parse(raw);
  } catch {
    return undefined;
  }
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
    for (const [k, v] of Object.entries(src.readerProgress as Record<string, unknown>)) {
      if (FORBIDDEN_KEYS.has(k) || k.length > 64) continue;
      if (typeof v === "number" && Number.isFinite(v) && v >= 0 && v <= 100) {
        clean[k] = Math.round(v);
        if (++count >= 2000) break;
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
    for (const [k, v] of Object.entries(src.arcadeBest as Record<string, unknown>)) {
      if (FORBIDDEN_KEYS.has(k) || k.length > 48) continue;
      if (typeof v === "number" && Number.isFinite(v) && v >= 0) {
        clean[k] = Math.trunc(v);
        if (++count >= 200) break;
      }
    }
    if (count > 0) out.arcadeBest = clean;
  }

  if (typeof src.galSprite === "boolean") {
    out.galSprite = src.galSprite;
  }

  if (src.galWardrobe && typeof src.galWardrobe === "object" && !Array.isArray(src.galWardrobe)) {
    const clean: Record<string, unknown> = {};
    let count = 0;
    for (const [k, v] of Object.entries(src.galWardrobe as Record<string, unknown>)) {
      if (FORBIDDEN_KEYS.has(k) || k.length > 32) continue;
      if (typeof v === "string" && v.length <= 64) {
        clean[k] = v;
        if (++count >= 32) break;
      }
    }
    if (count > 0) out.galWardrobe = clean;
  }

  return out;
}

export function readWorkspacePrefs(): WorkspacePrefs {
  if (typeof localStorage === "undefined") return {};
  try {
    return sanitizeWorkspacePrefs({
      readerPrefs: safeJson(localStorage.getItem(PREF_KEYS.readerPrefs)),
      readerProgress: safeJson(localStorage.getItem(PREF_KEYS.readerProgress)),
      readerLast: localStorage.getItem(PREF_KEYS.readerLast) ?? undefined,
      reviewStyle: localStorage.getItem(PREF_KEYS.reviewStyle) ?? undefined,
      arcadeBest: safeJson(localStorage.getItem(PREF_KEYS.arcadeBest)),
      galSprite: (() => {
        const v = localStorage.getItem(PREF_KEYS.galSprite);
        return v === "0" ? false : v === "1" ? true : undefined;
      })(),
      galWardrobe: safeJson(localStorage.getItem(PREF_KEYS.galWardrobe)),
    });
  } catch {
    return {};
  }
}

export function writeWorkspacePrefs(prefs: WorkspacePrefs): void {
  if (typeof localStorage === "undefined") return;
  const clean = sanitizeWorkspacePrefs(prefs);
  try {
    if (clean.readerPrefs) localStorage.setItem(PREF_KEYS.readerPrefs, JSON.stringify(clean.readerPrefs));
    if (clean.readerProgress) localStorage.setItem(PREF_KEYS.readerProgress, JSON.stringify(clean.readerProgress));
    if (clean.readerLast) localStorage.setItem(PREF_KEYS.readerLast, clean.readerLast);
    if (clean.reviewStyle) localStorage.setItem(PREF_KEYS.reviewStyle, clean.reviewStyle);
    if (clean.arcadeBest) localStorage.setItem(PREF_KEYS.arcadeBest, JSON.stringify(clean.arcadeBest));
    if (typeof clean.galSprite === "boolean") localStorage.setItem(PREF_KEYS.galSprite, clean.galSprite ? "1" : "0");
    if (clean.galWardrobe) localStorage.setItem(PREF_KEYS.galWardrobe, JSON.stringify(clean.galWardrobe));
  } catch {
    /* ignore storage quota failures */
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
