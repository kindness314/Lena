import type { Article, Lookup, Sentences, State, Word } from "./core/types";
import type { WordDetails } from "./core/word-details";
import { saveState } from "./core/storage";
import { buildDay, refreshPendingChatExamples } from "./core/messages";
import { ensureDay } from "./core/state";
import { localDay } from "./core/random";
import { sceneForState } from "./core/scenes";
import { activeBookId, addWordbookLookup, bookWords, DEFAULT_BOOK, wordbookOptions, type BookId, type WordbookOption, type Wordbooks } from "./core/wordbooks";

export interface Ctx {
  state: State;
  words: Word[];
  lookup: Record<string, Lookup>;
  forms: Record<string, string>;
  sentences: Sentences;
  details: WordDetails;
  articles: Article[];
  targets: Set<string>;
  books: WordbookOption[];
  selectBook(id: BookId): void;
  save(): void;
  regen(day?: string): void;
}

export const IMPORT_KEY = "cet6.import.v1";
export const IMPORTS_KEY = "cet6.imports.v2";
const MAX_IMPORTS = 30;
const MAX_IMPORT_CHARS = 50_000;
const MAX_IMPORTS_TOTAL_CHARS = 900_000;

function sanitizeImportedArticle(raw: unknown, fallbackId: string): Article | null {
  if (!raw || typeof raw !== "object") return null;
  const a = raw as Partial<Article>;
  if (typeof a.title !== "string" || !Array.isArray(a.paragraphs)) return null;
  const paragraphs = a.paragraphs.filter((p): p is string => typeof p === "string" && p.trim().length > 0);
  if (paragraphs.length === 0) return null;
  const id = typeof a.id === "string" && a.id.startsWith("own") ? a.id : fallbackId;
  return {
    id,
    title: a.title.trim() || "我导入的文章",
    source: "我的导入",
    url: "",
    license: "",
    paragraphs,
    category: "我的导入",
    level: "自定",
    wordCount: paragraphs.join(" ").split(/\s+/).filter(Boolean).length,
  };
}

export function getImportedList(): Article[] {
  try {
    const rawV2 = localStorage.getItem(IMPORTS_KEY);
    if (rawV2 !== null) {
      const parsed: unknown = JSON.parse(rawV2);
      if (Array.isArray(parsed)) {
        const list: Article[] = [];
        const seen = new Set<string>();
        for (let i = 0; i < parsed.length; i++) {
          const item = sanitizeImportedArticle(parsed[i], `own-${i}`);
          if (!item || seen.has(item.id)) continue;
          seen.add(item.id);
          list.push(item);
          if (list.length >= MAX_IMPORTS) break;
        }
        return list;
      }
    }
    const rawLegacy = localStorage.getItem(IMPORT_KEY);
    if (!rawLegacy) return [];
    const legacy = sanitizeImportedArticle(JSON.parse(rawLegacy), "own");
    return legacy ? [legacy] : [];
  } catch {
    return [];
  }
}

export function getImported(): Article | null {
  return getImportedList()[0] ?? null;
}

export function setImported(article: Article): void {
  const totalArticleChars = article.paragraphs.join("\n").length;
  if (totalArticleChars > MAX_IMPORT_CHARS) {
    throw new Error(`单篇文章上限 ${MAX_IMPORT_CHARS.toLocaleString("zh-CN")} 字符，请拆分后导入。`);
  }
  const existing = getImportedList().filter(item => item.id !== article.id);
  const next = [article, ...existing].slice(0, MAX_IMPORTS);
  let sum = 0;
  const bounded: Article[] = [];
  for (const item of next) {
    const len = item.paragraphs.join("\n").length;
    if (bounded.length > 0 && sum + len > MAX_IMPORTS_TOTAL_CHARS) break;
    sum += len;
    bounded.push(item);
  }
  try {
    localStorage.setItem(IMPORTS_KEY, JSON.stringify(bounded));
    if (article.id === "own") localStorage.setItem(IMPORT_KEY, JSON.stringify(article));
  } catch {
    throw new Error("本机存储空间不足，请先删除几篇旧导入文章再试。");
  }
}

let importSeq = 0;

export function addImported(title: string, paragraphs: string[]): Article {
  const existingIds = new Set(getImportedList().map(item => item.id));
  let id = `own-${Date.now().toString(36)}`;
  while (existingIds.has(id)) {
    importSeq++;
    id = `own-${Date.now().toString(36)}-${importSeq}`;
  }
  const article: Article = {
    id,
    title: title.trim() || "我导入的文章",
    source: "我的导入",
    url: "",
    license: "",
    paragraphs,
    category: "我的导入",
    level: "自定",
    wordCount: paragraphs.join(" ").split(/\s+/).filter(Boolean).length,
  };
  setImported(article);
  return article;
}

export function removeImported(id: string): boolean {
  const current = getImportedList();
  const next = current.filter(item => item.id !== id);
  if (next.length === current.length) return false;
  try {
    localStorage.setItem(IMPORTS_KEY, JSON.stringify(next));
    if (id === "own") localStorage.removeItem(IMPORT_KEY);
  } catch {
    return false;
  }
  return true;
}

export function generate(state: State, words: Word[], sentences: Sentences, day = localDay(Date.now())): void {
  ensureDay(state, day, () =>
    buildDay({
      now: Date.now(),
      words,
      sentences,
      wordsState: state.words,
      quota: state.settings.quota,
      newCap: state.settings.newCap,
      seed: day,
      themeWords: activeBookId(state) === DEFAULT_BOOK ? sceneForState(state, day).theme : undefined,
    }),
  );
  refreshPendingChatExamples(state.chat, words, sentences);
}

export function mergeLookup(lookup: Record<string, Lookup>, words: readonly Word[], books?: Wordbooks, forms?: Record<string, string>): void {
  for (const word of words) {
    if (!Object.hasOwn(lookup, word.w)) {
      lookup[word.w] = { ph: word.ph, pos: word.pos, zh: word.zh };
    }
  }
  if (books && forms) addWordbookLookup(books, lookup, forms);
}

export function makeCtx(
  state: State,
  words: Word[],
  lookup: Record<string, Lookup>,
  forms: Record<string, string>,
  sentences: Sentences,
  articles: Article[],
  books?: Wordbooks,
  details: WordDetails = {},
): Ctx {
  const active = activeBookId(state);
  mergeLookup(lookup, words, books, forms);
  const selected = bookWords(active, words, books);
  const ctx: Ctx = {
    state,
    words: selected,
    lookup,
    forms,
    sentences,
    details,
    articles,
    targets: new Set(selected.map((w) => w.id)),
    books: wordbookOptions(words.length, books),
    selectBook(id) {
      const previous = activeBookId(state);
      if (id === previous || !books) return;
      const day = localDay(Date.now());
      const chats = state.bookChats ??= {};
      if (state.chat.day === day) chats[previous] = { chat: state.chat, storySeen: state.storySeen };
      const saved = chats[id];
      delete chats[id];
      state.settings.book = id;
      ctx.words = bookWords(id, words, books);
      ctx.targets = new Set(ctx.words.map((w) => w.id));
      state.chat = saved?.chat.day === day ? saved.chat : { day: "", msgs: [], idx: 0 };
      state.storySeen = saved?.chat.day === day ? saved.storySeen : 0;
      saveState(state);
    },
    save: () => saveState(state),
    regen: (day?: string) => {
      generate(state, ctx.words, sentences, day);
      saveState(state);
    },
  };
  if (state.chat.day === localDay(Date.now()) && refreshPendingChatExamples(state.chat, selected, sentences)) ctx.save();
  return ctx;
}

export async function fetchJson<T>(file: string, timeoutMs = 8_000): Promise<T> {
  const signal = typeof AbortSignal !== "undefined" && "timeout" in AbortSignal
    ? AbortSignal.timeout(timeoutMs)
    : undefined;
  const res = await fetch(`${import.meta.env.BASE_URL}data/${file}`, signal ? { signal } : undefined);
  if (!res.ok) throw new Error(`加载 ${file} 失败 (${res.status})`);
  return (await res.json()) as T;
}
