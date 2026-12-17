import { isCrossTabStale, verifyAndBumpCrossTabRev } from "./cross-tab";
import { evictRegenerableCache, STORAGE_KEYS } from "./storage-keys";
import type { Article } from "./types";

export const IMPORT_KEY = STORAGE_KEYS.importLegacy;
export const IMPORTS_KEY = STORAGE_KEYS.importsV2;
export const MAX_IMPORTS = 30;
export const MAX_IMPORT_CHARS = 50_000;
export const MAX_IMPORTS_TOTAL_CHARS = 900_000;

function safeTakeChars(text: string, maxChars: number): string {
  if (text.length <= maxChars) return text;
  let cut = maxChars;
  if (cut > 0) {
    const code = text.charCodeAt(cut - 1);
    if (code >= 0xd800 && code <= 0xdbff) cut--;
  }
  return text.slice(0, cut);
}

export function isImportedArticleId(id: string): boolean {
  return id.startsWith("own") || id.startsWith("user_");
}

export function sanitizeImportedArticle(raw: unknown, fallbackId: string): Article | null {
  if (!raw || typeof raw !== "object" || Array.isArray(raw)) return null;
  const a = raw as Partial<Article>;
  if (typeof a.title !== "string" || !Array.isArray(a.paragraphs)) return null;
  const rawParas = a.paragraphs.filter((p): p is string => typeof p === "string" && p.trim().length > 0);
  if (rawParas.length === 0) return null;
  // 与 Android 端保持一致：超出单篇上限时按段裁剪而非静默整篇丢弃（兼容 Android 120 KB 跨端导入）
  const paragraphs: string[] = [];
  let totalChars = 0;
  for (const p of rawParas) {
    const sep = paragraphs.length > 0 ? 1 : 0;
    const remain = MAX_IMPORT_CHARS - totalChars - sep;
    if (remain <= 0) break;
    const clipped = p.length > remain ? p.slice(0, remain).trim() : p;
    if (!clipped) break;
    paragraphs.push(clipped);
    totalChars += sep + clipped.length;
  }
  if (paragraphs.length === 0) return null;
  const safeImportId = typeof a.id === "string" && /^(?:own|user_)[A-Za-z0-9_-]{0,58}$/.test(a.id);
  const id = safeImportId ? a.id! : fallbackId;
  const rawZh = Array.isArray(a.paragraphsZh) ? a.paragraphsZh : undefined;
  const paragraphsZh =
    rawZh && rawZh.length > 0
      ? paragraphs.map((_, idx) => {
          const item = rawZh[idx];
          return typeof item === "string" ? safeTakeChars(item.trim(), 4000) : "";
        })
      : undefined;
  return {
    id,
    title: a.title.trim().slice(0, 120) || "我导入的文章",
    source: "我的导入",
    url: "",
    license: "",
    paragraphs,
    ...(paragraphsZh && paragraphsZh.some(Boolean) ? { paragraphsZh } : {}),
    category: "我的导入",
    level: "自定",
    wordCount: paragraphs.join(" ").split(/\s+/).filter(Boolean).length,
  };
}

export function sanitizeImportedArticles(raw: unknown): { items: Article[]; dropped: number } {
  if (!Array.isArray(raw)) return { items: [], dropped: 0 };
  const list: Article[] = [];
  const seen = new Set<string>();
  let dropped = 0;
  let sum = 0;
  for (let i = 0; i < raw.length; i++) {
    if (list.length >= MAX_IMPORTS) {
      dropped += raw.length - i;
      break;
    }
    const item = sanitizeImportedArticle(raw[i], `own-${i}`);
    if (!item || seen.has(item.id)) {
      dropped++;
      continue;
    }
    const len = item.paragraphs.join("\n").length;
    if (list.length > 0 && sum + len > MAX_IMPORTS_TOTAL_CHARS) {
      dropped++;
      continue;
    }
    seen.add(item.id);
    sum += len;
    list.push(item);
  }
  return { items: list, dropped };
}

export function readImportedArticles(): Article[] {
  if (typeof localStorage === "undefined") return [];
  try {
    const rawV2 = localStorage.getItem(IMPORTS_KEY);
    if (rawV2 !== null) {
      const parsed: unknown = JSON.parse(rawV2);
      if (Array.isArray(parsed)) return sanitizeImportedArticles(parsed).items;
    }
    const rawLegacy = localStorage.getItem(IMPORT_KEY);
    if (!rawLegacy) return [];
    const legacy = sanitizeImportedArticle(JSON.parse(rawLegacy), "own");
    return legacy ? [legacy] : [];
  } catch {
    return [];
  }
}

export function writeImportedArticles(items: readonly Article[], opts?: { force?: boolean }): boolean {
  if (typeof localStorage === "undefined") return false;
  if (!opts?.force && (isCrossTabStale() || !verifyAndBumpCrossTabRev())) return false;
  const clean = sanitizeImportedArticles(items).items;
  const writeOnce = (): void => {
    if (clean.length === 0) {
      localStorage.removeItem(IMPORTS_KEY);
      localStorage.removeItem(IMPORT_KEY);
      return;
    }
    const prevImports = localStorage.getItem(IMPORTS_KEY);
    localStorage.setItem(IMPORTS_KEY, JSON.stringify(clean));
    const legacyOwn = clean.find((item) => item.id === "own");
    try {
      if (legacyOwn) localStorage.setItem(IMPORT_KEY, JSON.stringify(legacyOwn));
      else localStorage.removeItem(IMPORT_KEY);
    } catch (err) {
      try {
        if (prevImports === null) localStorage.removeItem(IMPORTS_KEY);
        else localStorage.setItem(IMPORTS_KEY, prevImports);
      } catch {
        /* ignore rollback failure */
      }
      throw err;
    }
  };
  try {
    writeOnce();
    return true;
  } catch {
    if (evictRegenerableCache()) {
      try {
        writeOnce();
        return true;
      } catch {
        return false;
      }
    }
    return false;
  }
}
