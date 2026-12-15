import { isCrossTabStale } from "./cross-tab";
import { evictRegenerableCache, STORAGE_KEYS } from "./storage-keys";

export type ContextSourceType = "read" | "feed" | "story";

export interface SavedWordContext {
  sentence: string;
  surface?: string;
  sourceType: ContextSourceType;
  sourceId: string;
  sourceTitle?: string;
  addedAt: number;
}

export type WordContextMap = Record<string, SavedWordContext[]>;

const FORBIDDEN_KEYS = new Set(["__proto__", "constructor", "prototype"]);
export const MAX_CONTEXTS_PER_WORD = 3;
export const MAX_CONTEXT_WORDS = 1_000;
const MAX_SENTENCE_CHARS = 280;

function sanitizeEntry(raw: unknown): SavedWordContext | null {
  if (!raw || typeof raw !== "object" || Array.isArray(raw)) return null;
  const r = raw as Partial<SavedWordContext>;
  if (typeof r.sentence !== "string") return null;
  const sentence = r.sentence.trim().replace(/\s+/g, " ").slice(0, MAX_SENTENCE_CHARS);
  if (sentence.length < 6) return null;
  if (r.sourceType !== "read" && r.sourceType !== "feed" && r.sourceType !== "story") return null;
  if (typeof r.sourceId !== "string" || !r.sourceId.trim() || r.sourceId.length > 96) return null;
  const addedAt = typeof r.addedAt === "number" && Number.isFinite(r.addedAt) && r.addedAt >= 0 ? Math.trunc(r.addedAt) : 0;
  const out: SavedWordContext = {
    sentence,
    sourceType: r.sourceType,
    sourceId: r.sourceId.trim(),
    addedAt,
  };
  if (typeof r.surface === "string" && r.surface.trim() && r.surface.length <= 64) {
    out.surface = r.surface.trim();
  }
  if (typeof r.sourceTitle === "string" && r.sourceTitle.trim()) {
    out.sourceTitle = r.sourceTitle.trim().slice(0, 80);
  }
  return out;
}

export function sanitizeWordContexts(raw: unknown): { map: WordContextMap; dropped: number } {
  if (!raw || typeof raw !== "object" || Array.isArray(raw)) return { map: {}, dropped: 0 };
  const map: WordContextMap = {};
  let dropped = 0;
  let wordCount = 0;
  const entries = Object.entries(raw as Record<string, unknown>);
  for (let i = 0; i < entries.length; i++) {
    const [rawWord, list] = entries[i]!;
    if (wordCount >= MAX_CONTEXT_WORDS) {
      dropped += entries.length - i;
      break;
    }
    const word = rawWord.trim();
    if (!word || word.length > 80 || FORBIDDEN_KEYS.has(word) || !Array.isArray(list)) {
      dropped++;
      continue;
    }
    const clean: SavedWordContext[] = [];
    const seenSentences = new Set<string>();
    for (const item of list) {
      const entry = sanitizeEntry(item);
      if (!entry) {
        dropped++;
        continue;
      }
      const key = entry.sentence.toLowerCase();
      if (seenSentences.has(key) || clean.length >= MAX_CONTEXTS_PER_WORD) {
        dropped++;
        continue;
      }
      seenSentences.add(key);
      clean.push(entry);
    }
    if (clean.length > 0) {
      map[word] = clean;
      wordCount++;
    }
  }
  return { map, dropped };
}

export function readWordContexts(): WordContextMap {
  if (typeof localStorage === "undefined") return {};
  try {
    const raw = localStorage.getItem(STORAGE_KEYS.wordContexts);
    if (!raw) return {};
    return sanitizeWordContexts(JSON.parse(raw)).map;
  } catch {
    return {};
  }
}

export function writeWordContexts(map: WordContextMap, opts?: { force?: boolean }): boolean {
  if (typeof localStorage === "undefined") return false;
  if (!opts?.force && isCrossTabStale()) return false;
  const clean = sanitizeWordContexts(map).map;
  const persist = (): void => {
    if (Object.keys(clean).length === 0) {
      localStorage.removeItem(STORAGE_KEYS.wordContexts);
      return;
    }
    localStorage.setItem(STORAGE_KEYS.wordContexts, JSON.stringify(clean));
  };
  try {
    persist();
    return true;
  } catch {
    if (evictRegenerableCache()) {
      try {
        persist();
        return true;
      } catch {
        return false;
      }
    }
    return false;
  }
}

export function getWordContexts(word: string): SavedWordContext[] {
  const all = readWordContexts();
  if (Object.hasOwn(all, word)) return all[word]!;
  const lower = word.toLowerCase();
  if (Object.hasOwn(all, lower)) return all[lower]!;
  return [];
}

export function saveWordContext(word: string, entry: SavedWordContext): boolean {
  const cleanEntry = sanitizeEntry(entry);
  const key = word.trim();
  if (!cleanEntry || !key || key.length > 80 || FORBIDDEN_KEYS.has(key)) return false;
  const all = readWordContexts();
  const prev = Object.hasOwn(all, key) ? all[key]! : [];
  const normNew = cleanEntry.sentence.toLowerCase();
  const nextList = [cleanEntry, ...prev.filter((item) => item.sentence.toLowerCase() !== normNew)].slice(
    0,
    MAX_CONTEXTS_PER_WORD,
  );
  all[key] = nextList;
  return writeWordContexts(all);
}

function escapeRegExp(s: string): string {
  return s.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
}

export interface ClozePrompt {
  masked: string;
  answer: string;
  hint: string;
}

/** 从阅读原句构造挖空填空题，优先匹配文中实际词形，其次匹配词目原形。 */
export function buildClozeFromContext(sentence: string, headword: string, surface?: string): ClozePrompt | null {
  const candidates = [surface?.trim(), headword.trim()].filter((x): x is string => Boolean(x));
  for (const cand of candidates) {
    const rx = new RegExp(`(?<![A-Za-z])${escapeRegExp(cand)}(?![A-Za-z])`, "i");
    const m = rx.exec(sentence);
    if (!m) continue;
    const answer = m[0];
    const masked = `${sentence.slice(0, m.index)}____${sentence.slice(m.index + answer.length)}`;
    const first = answer[0] ?? "";
    const hint = answer.length <= 2 ? `${answer.length} 个字母` : `${first}${"_".repeat(Math.min(6, answer.length - 1))}（${answer.length} 字母）`;
    return { masked, answer, hint };
  }
  return null;
}

export function scoreClozeAnswer(input: string, answer: string, headword: string): boolean {
  const norm = (s: string) => s.trim().toLowerCase().replace(/[\s'-]+/g, "");
  const clean = norm(input);
  if (!clean) return false;
  return clean === norm(answer) || clean === norm(headword);
}

export function contextHref(entry: SavedWordContext): string {
  if (entry.sourceType === "feed") return `#/feed/${entry.sourceId}`;
  if (entry.sourceType === "read") return `#/read/${entry.sourceId}`;
  return "#/story";
}
