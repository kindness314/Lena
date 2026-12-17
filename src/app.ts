import type { Article, Lookup, Sentences, State, Word } from "./core/types";
import type { WordDetails } from "./core/word-details";
import { isCrossTabStale } from "./core/cross-tab";
import {
  IMPORT_KEY,
  IMPORTS_KEY,
  MAX_IMPORT_CHARS,
  MAX_IMPORTS,
  MAX_IMPORTS_TOTAL_CHARS,
  readImportedArticles,
  writeImportedArticles,
} from "./core/imports";
import { saveState } from "./core/storage";
import { buildDay, refreshPendingChatExamples } from "./core/messages";
import { ensureDay } from "./core/state";
import { localDay } from "./core/random";
import { sceneForState } from "./core/scenes";
import { activeBookId, addWordbookLookup, bookWords, DEFAULT_BOOK, wordbookOptions, type BookId, type WordbookOption, type Wordbooks } from "./core/wordbooks";
import { buildWordIndex, resolveWordEntry } from "./core/word-resolver";

export { IMPORT_KEY, IMPORTS_KEY };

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
  ensureBook?(id: BookId): Promise<void>;
  selectBook(id: BookId): void;
  save(): void;
  regen(day?: string): void;
}

export function getImportedList(): Article[] {
  return readImportedArticles();
}

export function getImported(): Article | null {
  return getImportedList()[0] ?? null;
}

export function setImported(article: Article): void {
  if (isCrossTabStale()) {
    throw new Error("学习数据已在其他标签页更新，请刷新当前页面后再导入文章。");
  }
  const totalArticleChars = article.paragraphs.join("\n").length;
  if (totalArticleChars > MAX_IMPORT_CHARS) {
    throw new Error(`单篇文章上限 ${MAX_IMPORT_CHARS.toLocaleString("zh-CN")} 字符，请拆分后导入。`);
  }
  const currentList = getImportedList();
  const isUpdate = currentList.some((item) => item.id === article.id);
  const existing = currentList.filter((item) => item.id !== article.id);
  if (!isUpdate && existing.length >= MAX_IMPORTS) {
    throw new Error(`本机自导入文章已达 ${MAX_IMPORTS} 篇上限，请先删除不需要的旧文章再导入。`);
  }
  const next = [article, ...existing];
  const totalCharsAll = next.reduce((acc, item) => acc + item.paragraphs.join("\n").length, 0);
  if (totalCharsAll > MAX_IMPORTS_TOTAL_CHARS) {
    throw new Error(`本机自导入文章总字数已达 ${MAX_IMPORTS_TOTAL_CHARS.toLocaleString("zh-CN")} 字符上限，请先删除几篇旧文章再导入。`);
  }
  if (!writeImportedArticles(next)) {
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
  if (isCrossTabStale()) return false;
  const current = getImportedList();
  const next = current.filter(item => item.id !== id);
  if (next.length === current.length) return false;
  return writeImportedArticles(next);
}

export function generate(
  state: State,
  words: Word[],
  sentences: Sentences,
  day = localDay(Date.now()),
  lookup: Record<string, Lookup> = {},
): void {
  ensureDay(state, day, () => {
    const idx = buildWordIndex(words);
    const inboxWords = (state.inbox ?? [])
      .map((item) => resolveWordEntry(item.w, words, lookup, idx))
      .filter((w): w is Word => w !== null);
    return buildDay({
      now: Date.now(),
      words,
      sentences,
      wordsState: state.words,
      quota: state.settings.quota,
      newCap: state.settings.newCap,
      seed: day,
      themeWords: activeBookId(state) === DEFAULT_BOOK ? sceneForState(state, day).theme : undefined,
      inboxWords,
    });
  });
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
  bookCounts?: Partial<Record<BookId, number>>,
  options?: { skipInitialSave?: boolean },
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
    books: wordbookOptions(words.length, books, bookCounts),
    selectBook(id) {
      const previous = activeBookId(state);
      if (id === previous || !books) return;
      if (id !== DEFAULT_BOOK && !books.books[id]) return;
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
      ctx.save();
    },
    save: () => saveState(state),
    regen: (day?: string) => {
      generate(state, ctx.words, sentences, day, lookup);
      ctx.save();
    },
  };
  if (state.chat.day === localDay(Date.now()) && refreshPendingChatExamples(state.chat, selected, sentences) && !options?.skipInitialSave) {
    ctx.save();
  }
  return ctx;
}

export async function fetchJson<T>(file: string, timeoutMs = 8_000, maxBytes = 12 * 1024 * 1024): Promise<T> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), timeoutMs);
  try {
    const res = await fetch(`${import.meta.env.BASE_URL}data/${file}`, {
      redirect: "error",
      signal: controller.signal,
    });
    if (!res.ok) throw new Error(`加载 ${file} 失败 (${res.status})`);
    const ct = res.headers?.get?.("content-type")?.toLowerCase() ?? "";
    if (ct && !ct.includes("json") && !ct.includes("octet-stream")) {
      throw new Error(`加载 ${file} 返回了非 JSON 响应`);
    }
    const lenHeader = Number(res.headers?.get?.("content-length") ?? 0);
    if (Number.isFinite(lenHeader) && lenHeader > maxBytes) {
      throw new Error(`加载 ${file} 体积超过安全上限`);
    }
    if (res.body && typeof res.body.getReader === "function") {
      const reader = res.body.getReader();
      const decoder = new TextDecoder("utf-8");
      const chunks: string[] = [];
      let total = 0;
      try {
        while (true) {
          const { done, value } = await reader.read();
          if (done) break;
          if (!value) continue;
          total += value.byteLength;
          if (total > maxBytes) {
            await reader.cancel().catch(() => undefined);
            throw new Error(`加载 ${file} 体积超过安全上限`);
          }
          chunks.push(decoder.decode(value, { stream: true }));
        }
        chunks.push(decoder.decode());
        return JSON.parse(chunks.join("")) as T;
      } finally {
        reader.releaseLock();
      }
    }
    if (typeof res.text === "function") {
      const text = await res.text();
      if (new TextEncoder().encode(text).byteLength > maxBytes) throw new Error(`加载 ${file} 体积超过安全上限`);
      return JSON.parse(text) as T;
    }
    return (await res.json()) as T;
  } finally {
    clearTimeout(timer);
  }
}
