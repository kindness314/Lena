import "./style.css";
import { fetchJson, getImportedList, makeCtx, mergeLookup, type Ctx } from "./app";
import { bookPath, readBookCampaign } from "./core/book-campaign";
import { cachedBookStory, hasLoadedBookChapters, loadBookChapters } from "./core/book-story";
import { unpackChatContexts, type ChatContextExample, type PackedChatExamples } from "./core/chat-context";
import { h } from "./core/dom";
import { loadState } from "./core/storage";
import type { Article, Lookup, Sentences, Word } from "./core/types";
import type { WordDetails } from "./core/word-details";
import { activeBookId, DEFAULT_BOOK, loadWordbooks, type BookId, type Wordbooks } from "./core/wordbooks";
import { replacePendingView, route, start } from "./router";
import type { renderCampaign } from "./views/campaign";
import { renderChat } from "./views/chat";
import { renderFeed } from "./views/feed";
import { renderGame } from "./views/game";
import { renderGoals } from "./views/goals";
import { renderRead } from "./views/read";
import { renderReview } from "./views/review";
import { renderSettings } from "./views/settings";
import { shell } from "./views/shell";
import { renderStory } from "./views/story";
import { renderVoice } from "./views/voice";
import { renderWordbooks } from "./views/wordbooks";

let campaignView: typeof renderCampaign | undefined;
const chatExamples = new Map<BookId, ReadonlyMap<string, ChatContextExample>>();
const chatExampleRequests = new Map<BookId, Promise<ReadonlyMap<string, ChatContextExample>>>();
let novels: Promise<Article[]> | undefined;
let fullLookupLoaded = false;
let fullLookupRequest: Promise<void> | undefined;
let wordDetailsLoaded = false;
let wordDetailsRequest: Promise<void> | undefined;
const loadedBookSentences = new Set<BookId>([DEFAULT_BOOK]);
const sentenceRequests = new Map<BookId, Promise<void>>();

function ensureFullLookup(ctx: Ctx, baseWords: Word[], books?: Wordbooks): Promise<void> {
  if (fullLookupLoaded) return Promise.resolve();
  fullLookupRequest ??= fetchJson<Record<string, Lookup>>("lookup.json")
    .then(full => {
      Object.assign(ctx.lookup, full);
      mergeLookup(ctx.lookup, baseWords, books, ctx.forms);
      fullLookupLoaded = true;
    })
    .catch(() => {
      // 离线且未缓存全量词典时，保留已内置的 ~11,000 条词书词典，不阻断页面打开
    })
    .finally(() => {
      fullLookupRequest = undefined;
    });
  return fullLookupRequest;
}

function ensureWordDetails(ctx: Ctx): Promise<void> {
  if (wordDetailsLoaded) return Promise.resolve();
  wordDetailsRequest ??= fetchJson<WordDetails>("word-details.json")
    .then(data => {
      Object.assign(ctx.details, data);
      wordDetailsLoaded = true;
    })
    .catch(() => {
      // 离线且未缓存详表时静默回退到 lookup.json 多义展示
    })
    .finally(() => {
      wordDetailsRequest = undefined;
    });
  return wordDetailsRequest;
}

function ensureBookSentences(ctx: Ctx, book: BookId): Promise<void> {
  if (loadedBookSentences.has(book)) return Promise.resolve();
  let pending = sentenceRequests.get(book);
  if (!pending) {
    pending = fetchJson<Sentences>(`sentences/${book}.json`)
      .then(extra => {
        for (const word in extra) {
          if (!Object.hasOwn(extra, word)) continue;
          if (!Object.hasOwn(ctx.sentences, word)) ctx.sentences[word] = extra[word];
        }
        loadedBookSentences.add(book);
      })
      .catch(() => {
        // 离线未缓存增量例句包时静默降级，不阻断页面打开
      })
      .finally(() => {
        sentenceRequests.delete(book);
      });
    sentenceRequests.set(book, pending);
  }
  return pending;
}

function loadChatExamples(book: BookId): Promise<ReadonlyMap<string, ChatContextExample>> {
  const cached = chatExamples.get(book);
  if (cached) return Promise.resolve(cached);
  let pending = chatExampleRequests.get(book);
  if (!pending) {
    pending = fetchJson<PackedChatExamples>(`chat-examples/${book}.json`)
      .then(packed => {
        const map = unpackChatContexts(packed);
        chatExamples.set(book, map);
        return map;
      })
      .finally(() => {
        chatExampleRequests.delete(book);
      });
    chatExampleRequests.set(book, pending);
  }
  return pending;
}

function showRead(ctx: Ctx, baseWords: Word[], books: Wordbooks | undefined, id?: string): HTMLElement {
  const book = activeBookId(ctx.state);
  const importedHit = id ? getImportedList().some(item => item.id === id) : false;
  if ((ctx.articles.length || id === "import" || importedHit) && fullLookupLoaded && loadedBookSentences.has(book)) {
    return renderRead(ctx, id);
  }
  if (id === "import" && fullLookupLoaded) return renderRead(ctx, id);
  const status = h("p", { class: "muted", attrs: { role: "status", tabindex: "-1" } });
  const pending = shell({ title: "书架", body: status, tab: "read" });
  const load = () => {
    const retrying = status.contains(document.activeElement);
    status.textContent = "正在打开书架…";
    if (retrying) status.focus({ preventScroll: true });
    const needArticles = !ctx.articles.length && id !== "import" && !importedHit;
    const articlesPromise = needArticles
      ? (novels ??= fetchJson<Article[]>("articles.json").catch(error => {
          novels = undefined;
          throw error;
        }))
      : Promise.resolve(ctx.articles);
    void Promise.all([articlesPromise, ensureFullLookup(ctx, baseWords, books), ensureBookSentences(ctx, book)]).then(([articles]) => {
      if (articles.length) ctx.articles = articles;
      if (pending.isConnected) replacePendingView(pending, renderRead(ctx, id));
    }, () => {
      if (!pending.isConnected) return;
      status.textContent = "暂时无法读取小说库。 ";
      status.append(h("button", { class: "chip", text: "重试", attrs: { type: "button" }, on: { click: load } }));
    });
  };
  load();
  return pending;
}

function showFeed(ctx: Ctx, baseWords: Word[], books: Wordbooks | undefined, id?: string): HTMLElement {
  const book = activeBookId(ctx.state);
  if (fullLookupLoaded && loadedBookSentences.has(book)) return renderFeed(ctx, id);
  const status = h("p", { class: "muted", text: "正在准备英文资讯…", attrs: { role: "status", tabindex: "-1" } });
  const pending = shell({ title: "英文资讯", body: status, tab: "read", localHref: "#/feed" });
  void Promise.all([ensureFullLookup(ctx, baseWords, books), ensureBookSentences(ctx, book)]).then(() => {
    if (pending.isConnected) replacePendingView(pending, renderFeed(ctx, id));
  });
  return pending;
}

function showChat(ctx: Ctx, baseWords: Word[], books: Wordbooks | undefined): HTMLElement {
  const book = activeBookId(ctx.state);
  const examples = chatExamples.get(book);
  if (examples && fullLookupLoaded && wordDetailsLoaded && loadedBookSentences.has(book)) return renderChat(ctx, examples);
  const status = h("p", { class: "page muted", attrs: { role: "status", tabindex: "-1" } });
  const pending = shell({ title: "Lena", body: status, tab: "chat" });
  const load = () => {
    const restoreFocus = status.contains(document.activeElement);
    status.textContent = "正在打开聊天…";
    if (restoreFocus) status.focus({ preventScroll: true });
    void Promise.all([
      loadChatExamples(book),
      ensureFullLookup(ctx, baseWords, books),
      ensureWordDetails(ctx),
      ensureBookSentences(ctx, book),
    ]).then(([contexts]) => {
      if (!pending.isConnected) return;
      replacePendingView(pending, renderChat(ctx, contexts));
    }).catch(() => {
      if (!pending.isConnected) return;
      status.textContent = "暂时无法读取聊天语境。 ";
      status.append(h("button", { class: "chip", text: "重试", attrs: { type: "button" }, on: { click: load } }));
    });
  };
  load();
  return pending;
}

function showGame(ctx: Ctx, baseWords: Word[], books: Wordbooks | undefined, mode?: string): HTMLElement {
  const book = activeBookId(ctx.state);
  if (fullLookupLoaded && wordDetailsLoaded && loadedBookSentences.has(book)) return renderGame(ctx, mode);
  const status = h("p", { class: "page muted", text: "正在准备词汇游戏…", attrs: { role: "status", tabindex: "-1" } });
  const pending = shell({ title: "小游戏", body: status, tab: "game" });
  void Promise.all([
    ensureFullLookup(ctx, baseWords, books),
    ensureWordDetails(ctx),
    ensureBookSentences(ctx, book),
  ]).then(() => {
    if (pending.isConnected) replacePendingView(pending, renderGame(ctx, mode));
  });
  return pending;
}

function showReview(ctx: Ctx, baseWords: Word[], books: Wordbooks | undefined): HTMLElement {
  const book = activeBookId(ctx.state);
  if (fullLookupLoaded && wordDetailsLoaded && loadedBookSentences.has(book)) return renderReview(ctx);
  const status = h("p", { class: "page muted", text: "正在打开复习…", attrs: { role: "status", tabindex: "-1" } });
  const pending = shell({ title: "复习", body: status, tab: "review" });
  void Promise.all([
    ensureFullLookup(ctx, baseWords, books),
    ensureWordDetails(ctx),
    ensureBookSentences(ctx, book),
  ]).then(() => {
    if (pending.isConnected) replacePendingView(pending, renderReview(ctx));
  });
  return pending;
}

function showCampaign(ctx: Ctx, baseWords: Word[], books: Wordbooks | undefined, part?: string): HTMLElement {
  const book = activeBookId(ctx.state);
  const [view] = (part ?? "").split("?", 2);
  const journal = view === "journal";
  const depth = bookPath(readBookCampaign(), book).length;
  const requiredDepths = journal ? Array.from({ length: depth + 1 }, (_, i) => i) : [depth];
  const cached = cachedBookStory(book);
  if (campaignView && cached && hasLoadedBookChapters(book, requiredDepths) && fullLookupLoaded && loadedBookSentences.has(book)) {
    return campaignView(ctx, cached, part);
  }
  const status = h("p", { class: "muted", attrs: { role: "status", tabindex: "-1" } });
  const pending = shell({ title: journal ? "任务簿" : "剧情", body: status, tab: "story" });
  const load = () => {
    const restoreFocus = status.contains(document.activeElement);
    status.textContent = "正在打开剧情…";
    if (restoreFocus) status.focus({ preventScroll: true });
    const viewPromise = campaignView ? Promise.resolve(campaignView) : import("./views/campaign").then(module => module.renderCampaign);
    void Promise.all([
      viewPromise,
      loadBookChapters(book, requiredDepths),
      ensureFullLookup(ctx, baseWords, books),
      ensureBookSentences(ctx, book),
    ]).then(([render, story]) => {
      campaignView = render;
      if (pending.isConnected) replacePendingView(pending, render(ctx, story, part));
    }).catch(() => {
      if (!pending.isConnected) return;
      status.textContent = "剧情加载失败，请重试。 ";
      status.append(h("button", { class: "chip", text: "重试", attrs: { type: "button" }, on: { click: load } }));
    });
  };
  load();
  return pending;
}

async function boot(): Promise<void> {
  const app = document.getElementById("app");
  if (!app) return;
  try {
    const [words, forms, sentences, books] = await Promise.all([
      fetchJson<Word[]>("words.json"),
      fetchJson<Record<string, string>>("forms.json"),
      fetchJson<Sentences>("sentences.json"),
      loadWordbooks(),
    ]);
    const state = loadState();
    const ctx = makeCtx(state, words, {}, forms, sentences, [], books);
    const active = activeBookId(state);
    if (active !== DEFAULT_BOOK) void ensureBookSentences(ctx, active);

    route("chat", () => showChat(ctx, words, books));
    route("voice", () => renderVoice(ctx));
    route("story", (part) => part === "letters" ? renderStory(ctx) : showCampaign(ctx, words, books, part));
    route("books", () => renderWordbooks(ctx));
    route("read", (id) => showRead(ctx, words, books, id));
    route("feed", (id) => showFeed(ctx, words, books, id));
    route("game", (mode) => showGame(ctx, words, books, mode));
    route("review", () => showReview(ctx, words, books));
    route("goals", () => renderGoals(ctx));
    route("me", () => renderGoals(ctx));
    route("settings", () => renderSettings(ctx));
    start();
  } catch {
    app.replaceChildren(h("main", { class: "page" }, h("section", { class: "card stack" },
      h("p", { text: "学习词库暂时打不开。检查网络后可以重试。", attrs: { role: "alert" } }),
      h("button", { class: "chip", text: "重试", attrs: { type: "button" }, on: { click: event => {
        (event.currentTarget as HTMLButtonElement).disabled = true;
        void boot();
      } } }),
    )));
  }
}

void boot();
