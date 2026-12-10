import type { Article, Lookup, Sentences, State, Word } from "./core/types";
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
  articles: Article[];
  targets: Set<string>;
  books: WordbookOption[];
  selectBook(id: BookId): void;
  save(): void;
  regen(day?: string): void;
}

export const IMPORT_KEY = "cet6.import.v1";

export function getImported(): Article | null {
  try {
    const raw = localStorage.getItem(IMPORT_KEY);
    if (!raw) return null;
    const a = JSON.parse(raw) as Partial<Article>;
    if (!a || typeof a.title !== "string" || !Array.isArray(a.paragraphs)) return null;
    const paragraphs = a.paragraphs.filter((p): p is string => typeof p === "string" && p.trim().length > 0);
    if (paragraphs.length === 0) return null;
    return {
      id: "own",
      title: a.title.trim() || "我导入的文章",
      source: "我的导入",
      url: "",
      license: "",
      paragraphs,
      category: "我的导入",
      level: "自定",
      wordCount: paragraphs.join(" ").split(/\s+/).filter(Boolean).length,
    };
  } catch {
    return null;
  }
}

export function setImported(article: Article): void {
  localStorage.setItem(IMPORT_KEY, JSON.stringify(article));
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

export function makeCtx(
  state: State,
  words: Word[],
  lookup: Record<string, Lookup>,
  forms: Record<string, string>,
  sentences: Sentences,
  articles: Article[],
  books?: Wordbooks,
): Ctx {
  const active = activeBookId(state);
  if (books) addWordbookLookup(books, lookup, forms);
  const selected = bookWords(active, words, books);
  const ctx: Ctx = {
    state,
    words: selected,
    lookup,
    forms,
    sentences,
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
      ctx.regen(day);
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

export async function fetchJson<T>(file: string): Promise<T> {
  const res = await fetch(`${import.meta.env.BASE_URL}data/${file}`);
  if (!res.ok) throw new Error(`加载 ${file} 失败 (${res.status})`);
  return (await res.json()) as T;
}
