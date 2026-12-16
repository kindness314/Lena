import { isCrossTabStale, verifyAndBumpCrossTabRev } from "./cross-tab";
import { isSafeDictKey } from "./json-guard";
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
  const addedAt =
    typeof r.addedAt === "number" && Number.isFinite(r.addedAt) && r.addedAt >= 0
      ? Math.min(4_102_444_800_000, Math.trunc(r.addedAt))
      : 0;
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
  let dropped = 0;
  const collected: { word: string; list: SavedWordContext[]; newestAt: number }[] = [];
  const byLower = new Map<string, number>();
  for (const rawWord in raw as Record<string, unknown>) {
    if (!Object.hasOwn(raw, rawWord)) continue;
    const list = (raw as Record<string, unknown>)[rawWord];
    const word = rawWord.trim();
    if (!isSafeDictKey(word, 80) || !Array.isArray(list)) {
      dropped++;
      continue;
    }
    const clean: SavedWordContext[] = [];
    const seenSentences = new Set<string>();
    for (let i = 0; i < list.length; i++) {
      if (clean.length >= MAX_CONTEXTS_PER_WORD) {
        dropped += list.length - i;
        break;
      }
      const entry = sanitizeEntry(list[i]);
      if (!entry) {
        dropped++;
        continue;
      }
      const key = entry.sentence.toLowerCase();
      if (seenSentences.has(key)) {
        dropped++;
        continue;
      }
      seenSentences.add(key);
      clean.push(entry);
    }
    if (clean.length === 0) continue;
    const lower = word.toLowerCase();
    const existingIdx = byLower.get(lower);
    if (existingIdx !== undefined) {
      const target = collected[existingIdx]!;
      const merged = [...target.list, ...clean]
        .sort((a, b) => b.addedAt - a.addedAt);
      const deduped: SavedWordContext[] = [];
      const seen = new Set<string>();
      for (const e of merged) {
        const k = e.sentence.toLowerCase();
        if (seen.has(k) || deduped.length >= MAX_CONTEXTS_PER_WORD) {
          dropped++;
          continue;
        }
        seen.add(k);
        deduped.push(e);
      }
      target.list = deduped;
      target.newestAt = deduped.reduce((m, e) => Math.max(m, e.addedAt), 0);
    } else {
      const newestAt = clean.reduce((m, e) => Math.max(m, e.addedAt), 0);
      byLower.set(lower, collected.length);
      collected.push({ word, list: clean, newestAt });
    }
  }
  // 超过上限时按最近收藏时间淘汰最旧词条，而非截断尾部丢弃新收藏
  if (collected.length > MAX_CONTEXT_WORDS) {
    collected.sort((a, b) => b.newestAt - a.newestAt);
    dropped += collected.length - MAX_CONTEXT_WORDS;
    collected.length = MAX_CONTEXT_WORDS;
  }
  const map: WordContextMap = {};
  for (const item of collected) {
    map[item.word] = item.list;
  }
  return { map, dropped };
}

let cachedContextsRaw: string | null | undefined = undefined;
let cachedContextsMap: WordContextMap = {};
let cachedContextsLower = new Map<string, SavedWordContext[]>();

function loadCachedContexts(): { map: WordContextMap; lower: Map<string, SavedWordContext[]> } {
  if (typeof localStorage === "undefined") {
    return { map: {}, lower: new Map() };
  }
  let raw: string | null = null;
  try {
    raw = localStorage.getItem(STORAGE_KEYS.wordContexts);
  } catch {
    return { map: {}, lower: new Map() };
  }
  if (raw === cachedContextsRaw) {
    return { map: cachedContextsMap, lower: cachedContextsLower };
  }
  cachedContextsRaw = raw;
  if (!raw) {
    cachedContextsMap = {};
    cachedContextsLower = new Map();
    return { map: cachedContextsMap, lower: cachedContextsLower };
  }
  try {
    cachedContextsMap = sanitizeWordContexts(JSON.parse(raw)).map;
  } catch {
    cachedContextsMap = {};
  }
  cachedContextsLower = new Map();
  for (const [k, list] of Object.entries(cachedContextsMap)) {
    cachedContextsLower.set(k.toLowerCase(), list);
  }
  return { map: cachedContextsMap, lower: cachedContextsLower };
}

export function readWordContexts(): WordContextMap {
  const { map } = loadCachedContexts();
  const copy: WordContextMap = {};
  for (const [k, list] of Object.entries(map)) {
    copy[k] = list.slice();
  }
  return copy;
}

export function writeWordContexts(map: WordContextMap, opts?: { force?: boolean }): boolean {
  if (typeof localStorage === "undefined") return false;
  if (!opts?.force && (isCrossTabStale() || !verifyAndBumpCrossTabRev())) return false;
  const clean = sanitizeWordContexts(map).map;
  const serialized = Object.keys(clean).length === 0 ? null : JSON.stringify(clean);
  const persist = (): void => {
    if (serialized === null) {
      localStorage.removeItem(STORAGE_KEYS.wordContexts);
      return;
    }
    localStorage.setItem(STORAGE_KEYS.wordContexts, serialized);
  };
  const updateCache = (): void => {
    cachedContextsRaw = serialized;
    cachedContextsMap = clean;
    cachedContextsLower = new Map();
    for (const [k, list] of Object.entries(clean)) {
      cachedContextsLower.set(k.toLowerCase(), list);
    }
  };
  try {
    persist();
    updateCache();
    return true;
  } catch {
    if (evictRegenerableCache()) {
      try {
        persist();
        updateCache();
        return true;
      } catch {
        return false;
      }
    }
    return false;
  }
}

export function getWordContexts(word: string): SavedWordContext[] {
  const { map, lower } = loadCachedContexts();
  if (Object.hasOwn(map, word)) return map[word]!.slice();
  const found = lower.get(word.toLowerCase());
  return found ? found.slice() : [];
}

export function saveWordContext(word: string, entry: SavedWordContext): boolean {
  const cleanEntry = sanitizeEntry(entry);
  const key = word.trim();
  if (!cleanEntry || !isSafeDictKey(key, 80)) return false;
  const all = readWordContexts();
  const lower = key.toLowerCase();
  const existingKey = Object.hasOwn(all, key)
    ? key
    : Object.keys(all).find((k) => k.toLowerCase() === lower) ?? key;
  const prev = Object.hasOwn(all, existingKey) ? all[existingKey]! : [];
  const normNew = cleanEntry.sentence.toLowerCase();
  const nextList = [cleanEntry, ...prev.filter((item) => item.sentence.toLowerCase() !== normNew)].slice(
    0,
    MAX_CONTEXTS_PER_WORD,
  );
  all[existingKey] = nextList;
  return writeWordContexts(all);
}

/** 删除指定来源文章/条目关联的所有阅读原句（用于删除自导入文章时彻底清除私密摘录）。 */
export function removeWordContextsBySource(sourceType: ContextSourceType, sourceId: string): boolean {
  const cleanId = sourceId.trim();
  if (!cleanId) return false;
  const all = readWordContexts();
  let changed = false;
  const next: WordContextMap = {};
  for (const word in all) {
    if (!Object.hasOwn(all, word)) continue;
    const filtered = all[word]!.filter((item) => !(item.sourceType === sourceType && item.sourceId === cleanId));
    if (filtered.length !== all[word]!.length) changed = true;
    if (filtered.length > 0) next[word] = filtered;
  }
  if (!changed) return true;
  return writeWordContexts(next);
}

function escapeRegExp(s: string): string {
  return s.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
}

export interface ClozePrompt {
  masked: string;
  answer: string;
  hint: string;
}

/** 从阅读原句构造挖空填空题，优先匹配文中实际词形，其次匹配词目原形；同句出现多次或连字符/撇号误切时跳过防剧透。 */
export function buildClozeFromContext(sentence: string, headword: string, surface?: string): ClozePrompt | null {
  const candidates = [surface?.trim(), headword.trim()].filter((x): x is string => Boolean(x));
  for (const cand of candidates) {
    const rx = new RegExp(`(?<![\\p{L}'’-])${escapeRegExp(cand)}(?![\\p{L}'’-])`, "giu");
    const matches = [...sentence.matchAll(rx)];
    if (matches.length !== 1) continue;
    const m = matches[0]!;
    if (m.index === undefined) continue;
    const answer = m[0];
    const masked = `${sentence.slice(0, m.index)}____${sentence.slice(m.index + answer.length)}`;
    const lettersOnly = answer.replace(/[^A-Za-z]/g, "");
    const len = lettersOnly.length || answer.length;
    const first = answer[0] ?? "";
    const hint = len <= 2 ? `${len} 个字母` : `${first}${"_".repeat(Math.min(6, len - 1))}（${len} 字母）`;
    return { masked, answer, hint };
  }
  return null;
}

export function scoreClozeAnswer(input: string, answer: string, headword: string): boolean {
  const norm = (s: string) => s.trim().toLowerCase().replace(/[\s'’-]+/g, "");
  const clean = norm(input);
  if (!clean) return false;
  return clean === norm(answer) || clean === norm(headword);
}

const RESERVED_READ_IDS = new Set(["import"]);
const RESERVED_FEED_IDS = new Set(["all", "news", "forum"]);

export function contextHref(entry: SavedWordContext): string {
  const id = entry.sourceId.trim();
  if (!id || /[/?#]/.test(id)) return entry.sourceType === "feed" ? "#/feed" : entry.sourceType === "read" ? "#/read" : "#/story";
  if (entry.sourceType === "feed") return RESERVED_FEED_IDS.has(id) ? "#/feed" : `#/feed/${encodeURIComponent(id)}`;
  if (entry.sourceType === "read") return RESERVED_READ_IDS.has(id) ? "#/read" : `#/read/${encodeURIComponent(id)}`;
  return "#/story";
}
