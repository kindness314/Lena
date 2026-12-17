import "./style.css";
import { fetchJson, getImportedList, makeCtx, mergeLookup, type Ctx } from "./app";
import { cachedArticle, cachedArticleIndex, loadArticleById, loadArticleIndex } from "./core/articles";
import { initCrossTabGuard } from "./core/cross-tab";
import { bookPath, readBookCampaign } from "./core/book-campaign";
import { cachedBookStory, hasLoadedBookChapters, loadBookChapters } from "./core/book-story";
import { unpackChatContexts, type ChatContextExample, type PackedChatExamples } from "./core/chat-context";
import { h } from "./core/dom";
import { isSafeDictKey } from "./core/json-guard";
import { refreshPendingChatExamples } from "./core/messages";
import { applyTheme } from "./core/prefs";
import { localDay } from "./core/random";
import { loadState } from "./core/storage";
import type { Lookup, Sentences, Word } from "./core/types";
import type { WordDetails } from "./core/word-details";
import {
  activeBookId,
  createPartialWordbooks,
  DEFAULT_BOOK,
  loadSingleWordbook,
  loadWordbookIndex,
  mergeSingleWordbook,
  type BookId,
  type ExtraBookId,
  type Wordbooks,
} from "./core/wordbooks";
import { replacePendingView, route, start } from "./router";
import type { renderCampaign } from "./views/campaign";
import { renderChat } from "./views/chat";
import { shell } from "./views/shell";

let campaignView: typeof renderCampaign | undefined;
let feedView: typeof import("./views/feed").renderFeed | undefined;
let gameView: typeof import("./views/game").renderGame | undefined;
let goalsView: typeof import("./views/goals").renderGoals | undefined;
let readView: typeof import("./views/read").renderRead | undefined;
let reviewView: typeof import("./views/review").renderReview | undefined;
let settingsView: typeof import("./views/settings").renderSettings | undefined;
let storyView: typeof import("./views/story").renderStory | undefined;
let voiceView: typeof import("./views/voice").renderVoice | undefined;
let wordbooksView: typeof import("./views/wordbooks").renderWordbooks | undefined;

const chatExamples = new Map<BookId, ReadonlyMap<string, ChatContextExample>>();
const chatExampleRequests = new Map<BookId, Promise<ReadonlyMap<string, ChatContextExample>>>();
let fullLookupLoaded = false;
let fullLookupCooldownUntil = 0;
let fullLookupRequest: Promise<void> | undefined;
let coreFormsLoaded = false;
let coreFormsCooldownUntil = 0;
let coreFormsRequest: Promise<void> | undefined;
let coreSentencesLoaded = false;
let coreSentencesCooldownUntil = 0;
let coreSentencesRequest: Promise<void> | undefined;
let wordDetailsLoaded = false;
let wordDetailsCooldownUntil = 0;
let wordDetailsRequest: Promise<void> | undefined;
const loadedBookSentences = new Set<BookId>([DEFAULT_BOOK]);
const sentenceCooldown = new Map<BookId, number>();
const sentenceRequests = new Map<BookId, Promise<void>>();
const wordbookRequests = new Map<ExtraBookId, Promise<void>>();
const FAIL_COOLDOWN_MS = 30_000;
let themeListenerBound = false;
let currentStateRef: Ctx["state"] | null = null;

if (typeof window !== "undefined") {
  // 静态站点无法下发 HTTP frame-ancestors，补齐顶层窗口校验防点击劫持嵌套
  if (window.top && window.top !== window.self) {
    try {
      window.top.location.replace(window.location.href);
    } catch {
      document.documentElement.style.display = "none";
    }
  }
  window.addEventListener("online", () => {
    fullLookupCooldownUntil = 0;
    coreFormsCooldownUntil = 0;
    coreSentencesCooldownUntil = 0;
    wordDetailsCooldownUntil = 0;
    sentenceCooldown.clear();
  });
  // 定向清理已淘汰的旧版美术运行时缓存，保留当前 lena-art-v2 与其他缓存
  if ("caches" in window) {
    void window.caches.delete("lena-art-v1").catch(() => undefined);
  }
  if ("serviceWorker" in navigator) {
    let hadController = Boolean(navigator.serviceWorker.controller);
    let swUpdatePending = false;
    let swReloading = false;
    navigator.serviceWorker.addEventListener("controllerchange", () => {
      // 新 SW 接管后再次定向清理旧缓存，避免旧 SW 在卸载前重建 lena-art-v1
      if ("caches" in window) {
        void window.caches.delete("lena-art-v1").catch(() => undefined);
      }
      if (!hadController) {
        hadController = true;
        return;
      }
      swUpdatePending = true;
    });
    const isHashRoute = (hash: string, target: "voice" | "chat"): boolean => {
      const cleaned = hash.replace(/^#\/?/, "").split("?", 1)[0] ?? "";
      const seg = cleaned.split("/")[0] ?? "";
      if (target === "chat") return seg === "" || seg === "chat";
      return seg === "voice";
    };
    let prevRouteHash = location.hash;
    // 延迟至安全路由切换边界刷新一次，不打断正在进行的口语内存会话（含 #/voice <-> #/chat 往返）
    window.addEventListener("route:before", () => {
      const nextHash = location.hash;
      const inVoiceOrReturningToChat =
        isHashRoute(nextHash, "voice") ||
        (isHashRoute(prevRouteHash, "voice") && isHashRoute(nextHash, "chat"));
      prevRouteHash = nextHash;
      if (!swUpdatePending || swReloading) return;
      if (inVoiceOrReturningToChat) return;
      swReloading = true;
      window.location.reload();
    });
  }
}

function ensureCoreForms(ctx: Ctx, baseWords: Word[], books?: Wordbooks): Promise<void> {
  if (coreFormsLoaded || Date.now() < coreFormsCooldownUntil) return Promise.resolve();
  coreFormsRequest ??= fetchJson<Record<string, string>>("forms.json")
    .then(data => {
      const mergedForms: Record<string, string> = { ...data, ...ctx.forms };
      ctx.forms = mergedForms;
      mergeLookup(ctx.lookup, baseWords, books, ctx.forms);
      coreFormsLoaded = true;
    })
    .catch(() => {
      coreFormsCooldownUntil = Date.now() + FAIL_COOLDOWN_MS;
    })
    .finally(() => {
      coreFormsRequest = undefined;
    });
  return coreFormsRequest;
}

function ensureCoreSentences(ctx: Ctx): Promise<void> {
  if (coreSentencesLoaded || Date.now() < coreSentencesCooldownUntil) return Promise.resolve();
  coreSentencesRequest ??= fetchJson<Sentences>("sentences.json")
    .then(data => {
      for (const word in data) {
        if (!Object.hasOwn(data, word) || !isSafeDictKey(word, 80)) continue;
        if (!Object.hasOwn(ctx.sentences, word)) ctx.sentences[word] = data[word]!;
      }
      coreSentencesLoaded = true;
      if (ctx.state.chat.day === localDay(Date.now())) {
        if (refreshPendingChatExamples(ctx.state.chat, ctx.words, ctx.sentences)) ctx.save();
      }
    })
    .catch(() => {
      coreSentencesCooldownUntil = Date.now() + FAIL_COOLDOWN_MS;
    })
    .finally(() => {
      coreSentencesRequest = undefined;
    });
  return coreSentencesRequest;
}

function ensureWordbookLoaded(ctx: Ctx, baseWords: Word[], books: Wordbooks, id: BookId): Promise<void> {
  if (id === DEFAULT_BOOK || books.books[id]) return Promise.resolve();
  let pending = wordbookRequests.get(id);
  if (!pending) {
    pending = loadSingleWordbook(id)
      .then((pack) => {
        mergeSingleWordbook(books, id, pack);
        // 替换 lookup/forms 引用，确保 feed 与 campaign-journal 的 WeakMap 缓存感知新词书
        const nextLookup: Record<string, Lookup> = { ...ctx.lookup };
        const nextForms: Record<string, string> = { ...ctx.forms };
        mergeLookup(nextLookup, baseWords, books, nextForms);
        ctx.lookup = nextLookup;
        ctx.forms = nextForms;
      })
      .finally(() => {
        wordbookRequests.delete(id);
      });
    wordbookRequests.set(id, pending);
  }
  return pending;
}

function ensureFullLookup(ctx: Ctx, baseWords: Word[], books?: Wordbooks): Promise<void> {
  if (fullLookupLoaded || Date.now() < fullLookupCooldownUntil) return Promise.resolve();
  fullLookupRequest ??= fetchJson<Record<string, Lookup>>("lookup.json")
    .then(full => {
      // 替换引用，确保 feed / campaign-journal 中的 WeakMap 缓存自动失效并重建
      const merged: Record<string, Lookup> = { ...ctx.lookup, ...full };
      mergeLookup(merged, baseWords, books, ctx.forms);
      ctx.lookup = merged;
      fullLookupLoaded = true;
    })
    .catch(() => {
      fullLookupCooldownUntil = Date.now() + FAIL_COOLDOWN_MS;
    })
    .finally(() => {
      fullLookupRequest = undefined;
    });
  return fullLookupRequest;
}

function ensureWordDetails(ctx: Ctx): Promise<void> {
  if (wordDetailsLoaded || Date.now() < wordDetailsCooldownUntil) return Promise.resolve();
  wordDetailsRequest ??= fetchJson<WordDetails>("word-details.json")
    .then(data => {
      for (const key in data) {
        if (!Object.hasOwn(data, key) || !isSafeDictKey(key, 80)) continue;
        ctx.details[key] = data[key]!;
      }
      wordDetailsLoaded = true;
    })
    .catch(() => {
      wordDetailsCooldownUntil = Date.now() + FAIL_COOLDOWN_MS;
    })
    .finally(() => {
      wordDetailsRequest = undefined;
    });
  return wordDetailsRequest;
}

function ensureBookSentences(ctx: Ctx, book: BookId): Promise<void> {
  if (loadedBookSentences.has(book) || Date.now() < (sentenceCooldown.get(book) ?? 0)) return Promise.resolve();
  let pending = sentenceRequests.get(book);
  if (!pending) {
    pending = fetchJson<Sentences>(`sentences/${book}.json`)
      .then(extra => {
        for (const word in extra) {
          if (!Object.hasOwn(extra, word) || !isSafeDictKey(word, 80)) continue;
          if (!Object.hasOwn(ctx.sentences, word)) ctx.sentences[word] = extra[word];
        }
        loadedBookSentences.add(book);
        // 新书例句到达后，同步补全当日尚未作答的聊天例句
        if (activeBookId(ctx.state) === book && ctx.state.chat.day === localDay(Date.now())) {
          if (refreshPendingChatExamples(ctx.state.chat, ctx.words, ctx.sentences)) ctx.save();
        }
      })
      .catch(() => {
        sentenceCooldown.set(book, Date.now() + FAIL_COOLDOWN_MS);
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
      .catch(() => new Map<string, ChatContextExample>())
      .finally(() => {
        chatExampleRequests.delete(book);
      });
    chatExampleRequests.set(book, pending);
  }
  return pending;
}

function showLazyView(
  title: string,
  tab: "chat" | "review" | "game" | "story" | "read" | "me",
  loadFn: () => Promise<() => HTMLElement>,
  localHref?: string,
): HTMLElement {
  const status = h("p", { class: "muted", text: `正在打开${title}…`, attrs: { role: "status", tabindex: "-1" } });
  const pending = shell({ title, body: status, tab, localHref });
  let inFlight = false;
  const run = () => {
    if (inFlight) return;
    inFlight = true;
    void loadFn().then(
      (render) => {
        inFlight = false;
        // 在调用目标视图渲染器前校验挂载态，避免快切路由后残留幽灵监听与副作用
        if (!pending.isConnected) return;
        replacePendingView(pending, render());
      },
      () => {
        inFlight = false;
        if (!pending.isConnected) return;
        status.textContent = `暂时无法打开${title}。 `;
        const retryBtn = h("button", {
          class: "chip",
          text: "重试",
          attrs: { type: "button" },
          on: {
            click: () => {
              retryBtn.disabled = true;
              status.textContent = `正在打开${title}…`;
              run();
            },
          },
        }) as HTMLButtonElement;
        status.append(retryBtn);
      },
    );
  };
  run();
  return pending;
}

function showRead(ctx: Ctx, baseWords: Word[], books: Wordbooks | undefined, id?: string): HTMLElement {
  const book = activeBookId(ctx.state);
  const importedHit = id ? getImportedList().find(item => item.id === id) : undefined;
  void ensureCoreForms(ctx, baseWords, books);
  void ensureCoreSentences(ctx);
  void ensureFullLookup(ctx, baseWords, books);
  void ensureWordDetails(ctx);
  void ensureBookSentences(ctx, book);

  if (readView && coreFormsLoaded) {
    if (id === "import") {
      const idx = cachedArticleIndex();
      if (idx) return readView(ctx, "import", idx);
    }
    if (importedHit) return readView(ctx, id);
    if (id?.startsWith("book:")) {
      const idx = cachedArticleIndex();
      if (idx) return readView(ctx, id, idx);
    } else if (id) {
      const hit = cachedArticle(id) ?? ctx.articles.find(a => a.id === id);
      if (hit) {
        if (!ctx.articles.some(a => a.id === hit.id)) ctx.articles.push(hit);
        return readView(ctx, id);
      }
    } else {
      const idx = cachedArticleIndex();
      if (idx) return readView(ctx, undefined, idx);
    }
  }

  return showLazyView("书架", "read", async () => {
    const [view] = await Promise.all([
      readView ? Promise.resolve(readView) : import("./views/read").then((m) => (readView = m.renderRead)),
      ensureCoreForms(ctx, baseWords, books),
    ]);
    if (id === "import") {
      const idx = cachedArticleIndex() ?? await loadArticleIndex().catch(() => undefined);
      return () => view(ctx, "import", idx);
    }
    if (importedHit) return () => view(ctx, id);
    if (id?.startsWith("book:")) {
      const idx = cachedArticleIndex() ?? await loadArticleIndex();
      return () => view(ctx, id, idx);
    }
    if (id) {
      const loaded = await loadArticleById(id);
      if (loaded && !ctx.articles.some(a => a.id === loaded.id)) ctx.articles.push(loaded);
      const idx = cachedArticleIndex() ?? await loadArticleIndex();
      return () => view(ctx, id, idx);
    }
    const idx = await loadArticleIndex();
    return () => view(ctx, undefined, idx);
  }, id === "import" ? "#/read/import" : "#/read");
}

function showFeed(ctx: Ctx, baseWords: Word[], books: Wordbooks | undefined, id?: string): HTMLElement {
  const book = activeBookId(ctx.state);
  void ensureCoreForms(ctx, baseWords, books);
  void ensureCoreSentences(ctx);
  void ensureFullLookup(ctx, baseWords, books);
  void ensureWordDetails(ctx);
  void ensureBookSentences(ctx, book);
  if (feedView && coreFormsLoaded) return feedView(ctx, id);
  return showLazyView("英文资讯", "read", async () => {
    const [view] = await Promise.all([
      feedView ? Promise.resolve(feedView) : import("./views/feed").then((m) => (feedView = m.renderFeed)),
      ensureCoreForms(ctx, baseWords, books),
    ]);
    return () => view(ctx, id);
  }, "#/feed");
}

function showChat(ctx: Ctx, baseWords: Word[], books: Wordbooks | undefined): HTMLElement {
  const book = activeBookId(ctx.state);
  // 后台异步预热全量词典、词形与结构化短语详表，不阻塞聊天首屏打开
  void ensureCoreForms(ctx, baseWords, books);
  void ensureCoreSentences(ctx);
  void ensureFullLookup(ctx, baseWords, books);
  void ensureWordDetails(ctx);
  void ensureBookSentences(ctx, book);

  const examples = chatExamples.get(book);
  if (examples && coreSentencesLoaded) return renderChat(ctx, examples);

  const status = h("p", { class: "muted", text: "正在打开聊天…", attrs: { role: "status", tabindex: "-1" } });
  const pending = shell({ title: "Lena", body: status, tab: "chat" });
  const waitDetails = Promise.race([
    ensureWordDetails(ctx),
    new Promise<void>((r) => window.setTimeout(r, 450)),
  ]);
  void Promise.all([
    loadChatExamples(book),
    ensureCoreSentences(ctx),
    ensureBookSentences(ctx, book),
    waitDetails,
  ]).then(([contexts]) => {
    if (!pending.isConnected) return;
    replacePendingView(pending, renderChat(ctx, contexts));
  });
  return pending;
}

function showGame(ctx: Ctx, baseWords: Word[], books: Wordbooks | undefined, mode?: string): HTMLElement {
  const book = activeBookId(ctx.state);
  void ensureCoreForms(ctx, baseWords, books);
  void ensureFullLookup(ctx, baseWords, books);
  void ensureBookSentences(ctx, book);
  if (gameView && wordDetailsLoaded && coreSentencesLoaded) return gameView(ctx, mode);
  return showLazyView("词汇游乐场", "game", async () => {
    const [mod] = await Promise.all([
      gameView ? Promise.resolve({ renderGame: gameView }) : import("./views/game"),
      ensureCoreSentences(ctx),
      ensureWordDetails(ctx),
    ]);
    gameView = mod.renderGame;
    return () => gameView!(ctx, mode);
  });
}

function showReview(ctx: Ctx, baseWords: Word[], books: Wordbooks | undefined): HTMLElement {
  const book = activeBookId(ctx.state);
  void ensureCoreForms(ctx, baseWords, books);
  void ensureFullLookup(ctx, baseWords, books);
  void ensureBookSentences(ctx, book);
  if (reviewView && wordDetailsLoaded && coreSentencesLoaded) return reviewView(ctx);
  return showLazyView("复习", "review", async () => {
    const [mod] = await Promise.all([
      reviewView ? Promise.resolve({ renderReview: reviewView }) : import("./views/review"),
      ensureCoreSentences(ctx),
      ensureWordDetails(ctx),
    ]);
    reviewView = mod.renderReview;
    return () => reviewView!(ctx);
  });
}

function showCampaign(ctx: Ctx, baseWords: Word[], books: Wordbooks | undefined, part?: string): HTMLElement {
  const book = activeBookId(ctx.state);
  const [view] = (part ?? "").split("?", 2);
  const journal = view === "journal";
  const depth = bookPath(readBookCampaign(), book).length;
  const requiredDepths = journal ? Array.from({ length: depth + 1 }, (_, i) => i) : [depth];
  const cached = cachedBookStory(book);
  void ensureCoreForms(ctx, baseWords, books);
  void ensureCoreSentences(ctx);
  void ensureFullLookup(ctx, baseWords, books);
  void ensureWordDetails(ctx);
  void ensureBookSentences(ctx, book);

  if (campaignView && cached && hasLoadedBookChapters(book, requiredDepths)) {
    return campaignView(ctx, cached, part);
  }
  return showLazyView(journal ? "任务簿" : "剧情", "story", async () => {
    const [render, story] = await Promise.all([
      campaignView ? Promise.resolve(campaignView) : import("./views/campaign").then(m => m.renderCampaign),
      loadBookChapters(book, requiredDepths),
    ]);
    campaignView = render;
    return () => render(ctx, story, part);
  }, journal ? "#/story/journal" : "#/story");
}

async function boot(): Promise<void> {
  const app = document.getElementById("app");
  if (!app) return;
  try {
    initCrossTabGuard();
    const state = loadState();
    currentStateRef = state;
    applyTheme(state.settings.theme);
    if (!themeListenerBound && typeof window !== "undefined" && window.matchMedia) {
      themeListenerBound = true;
      window.matchMedia("(prefers-color-scheme: dark)").addEventListener("change", () => {
        if ((currentStateRef?.settings.theme ?? "auto") === "auto") applyTheme("auto");
      });
    }

    const active = activeBookId(state);
    const [words, wbIndex, activePack] = await Promise.all([
      fetchJson<Word[]>("words.json"),
      loadWordbookIndex().catch(() => undefined),
      active !== DEFAULT_BOOK ? loadSingleWordbook(active).catch(() => undefined) : Promise.resolve(undefined),
    ]);
    const books = createPartialWordbooks(wbIndex?.source);
    let offlineFallbackBook: BookId | null = null;
    let persistedBookChat: typeof state.chat | null = null;
    let persistedStorySeen = 0;
    let persistedStorySceneId = "";
    if (active !== DEFAULT_BOOK && activePack) {
      mergeSingleWordbook(books, active, activePack);
    } else if (active !== DEFAULT_BOOK && !activePack) {
      // 离线冷启动时若非默认词书未缓存，隔离原词书聊天进度并在内存中切到默认词书，保存时完整还原原词书配置与聊天
      offlineFallbackBook = active;
      persistedBookChat = structuredClone(state.chat);
      persistedStorySeen = state.storySeen;
      persistedStorySceneId = state.storySceneId;
      const savedDefaultChat = state.bookChats?.[DEFAULT_BOOK];
      state.settings.book = DEFAULT_BOOK;
      if (savedDefaultChat) {
        state.chat = structuredClone(savedDefaultChat.chat);
        state.storySeen = savedDefaultChat.storySeen;
      } else {
        state.chat = { day: "", msgs: [], idx: 0 };
        state.storySeen = 0;
      }
      state.storySceneId = "";
    }
    const ctx = makeCtx(state, words, {}, {}, {}, [], books, {}, wbIndex?.counts, {
      skipInitialSave: offlineFallbackBook !== null,
    });
    if (offlineFallbackBook) {
      const persistedBook = offlineFallbackBook;
      const origSave = ctx.save;
      const origSelectBook = ctx.selectBook;
      let userChangedBook = false;
      const restorePersistedIntoBookChats = (): void => {
        if (persistedBookChat && persistedBookChat.day) {
          state.bookChats = {
            ...(state.bookChats ?? {}),
            [persistedBook]: { chat: persistedBookChat, storySeen: persistedStorySeen },
          };
        }
      };
      ctx.selectBook = (id) => {
        if (userChangedBook) {
          origSelectBook(id);
          return;
        }
        if (id === DEFAULT_BOOK) {
          userChangedBook = true;
          restorePersistedIntoBookChats();
          state.settings.book = DEFAULT_BOOK;
          origSave();
          return;
        }
        const before = activeBookId(state);
        const prevBookChats = state.bookChats ? { ...state.bookChats } : undefined;
        // 切回原词书或其他非默认词书前先补回原词书聊天快照，防止 origSelectBook 找不到原聊天导致清空
        restorePersistedIntoBookChats();
        origSelectBook(id);
        if (activeBookId(state) !== before) {
          userChangedBook = true;
        } else {
          state.bookChats = prevBookChats;
        }
      };
      ctx.save = () => {
        if (userChangedBook) {
          origSave();
          return;
        }
        const prevBook = state.settings.book;
        const runtimeChat = state.chat;
        const runtimeStorySeen = state.storySeen;
        const runtimeSceneId = state.storySceneId;
        const runtimeBookChats = state.bookChats ? { ...state.bookChats } : undefined;
        // 落盘时还原原词书的 ID 与聊天队列，并把本次离线在默认词书的聊天暂存到 bookChats[cet6]
        state.settings.book = persistedBook;
        if (persistedBookChat) state.chat = persistedBookChat;
        state.storySeen = persistedStorySeen;
        state.storySceneId = persistedStorySceneId;
        if (runtimeChat.day) {
          state.bookChats = {
            ...(runtimeBookChats ?? {}),
            [DEFAULT_BOOK]: { chat: runtimeChat, storySeen: runtimeStorySeen },
          };
        }
        try {
          origSave();
        } finally {
          state.settings.book = prevBook;
          state.chat = runtimeChat;
          state.storySeen = runtimeStorySeen;
          state.storySceneId = runtimeSceneId;
          state.bookChats = runtimeBookChats;
        }
      };
    }
    ctx.ensureBook = (id) => ensureWordbookLoaded(ctx, words, books, id);
    // 词形与核心例句后台预热，不再阻塞应用冷启动
    void ensureCoreForms(ctx, words, books);
    void ensureCoreSentences(ctx);
    if (active !== DEFAULT_BOOK) void ensureBookSentences(ctx, active);

    // 非省流量模式下空闲预取当前词书正在阅读的剧情章节 JSON，保障首次访问后断网也能进入剧情
    const saveData = Boolean((navigator as { connection?: { saveData?: boolean } }).connection?.saveData);
    if (!saveData && typeof window !== "undefined") {
      const prefetchStory = (): void => {
        const depth = Math.min(5, bookPath(readBookCampaign(), active).length);
        void loadBookChapters(active, [depth]).catch(() => undefined);
      };
      const ric = (window as { requestIdleCallback?: (cb: () => void, opts?: { timeout: number }) => void }).requestIdleCallback;
      if (typeof ric === "function") ric(prefetchStory, { timeout: 3_000 });
      else window.setTimeout(prefetchStory, 1_500);
    }

    route("chat", () => showChat(ctx, words, books));
    route("voice", () => {
      const book = activeBookId(ctx.state);
      void ensureFullLookup(ctx, words, books);
      void ensureWordDetails(ctx);
      void ensureBookSentences(ctx, book);
      return voiceView
        ? voiceView(ctx)
        : showLazyView("英语口语", "chat", async () => {
            voiceView ??= (await import("./views/voice")).renderVoice;
            return () => voiceView!(ctx);
          }, "#/voice");
    });
    route("story", (part) => {
      if (part === "letters") {
        const book = activeBookId(ctx.state);
        void ensureFullLookup(ctx, words, books);
        void ensureWordDetails(ctx);
        void ensureBookSentences(ctx, book);
        return storyView
          ? storyView(ctx)
          : showLazyView("雨夜来信", "story", async () => {
              storyView ??= (await import("./views/story")).renderStory;
              return () => storyView!(ctx);
            }, "#/story/letters");
      }
      return showCampaign(ctx, words, books, part);
    });
    route("books", () => wordbooksView
      ? wordbooksView(ctx)
      : showLazyView("词书", "me", async () => {
          wordbooksView ??= (await import("./views/wordbooks")).renderWordbooks;
          return () => wordbooksView!(ctx);
        }, "#/books"));
    route("read", (id) => showRead(ctx, words, books, id));
    route("feed", (id) => showFeed(ctx, words, books, id));
    route("game", (mode) => showGame(ctx, words, books, mode));
    route("review", () => showReview(ctx, words, books));
    route("goals", () => goalsView
      ? goalsView(ctx)
      : showLazyView("学习进度", "me", async () => {
          goalsView ??= (await import("./views/goals")).renderGoals;
          return () => goalsView!(ctx);
        }, "#/goals"));
    route("me", () => goalsView
      ? goalsView(ctx)
      : showLazyView("学习进度", "me", async () => {
          goalsView ??= (await import("./views/goals")).renderGoals;
          return () => goalsView!(ctx);
        }, "#/goals"));
    route("settings", () => settingsView
      ? settingsView(ctx)
      : showLazyView("设置", "me", async () => {
          settingsView ??= (await import("./views/settings")).renderSettings;
          return () => settingsView!(ctx);
        }, "#/settings"));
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
