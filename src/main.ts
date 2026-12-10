import "./style.css";
import { fetchJson, getImported, makeCtx, type Ctx } from "./app";
import { loadBookStory } from "./core/book-story";
import { chatStoryExamples } from "./core/chat-context";
import type { BookStory } from "./core/book-story-types";
import { h } from "./core/dom";
import { loadState } from "./core/storage";
import type { Article, Lookup, Sentences, Word } from "./core/types";
import { activeBookId, loadWordbooks, type BookId } from "./core/wordbooks";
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
const campaignStories = new Map<BookId, BookStory>();
const chatExamples = new Map<BookId, ReadonlyMap<string, string>>();
let novels: Promise<Article[]> | undefined;

function showRead(ctx: Ctx, id?: string): HTMLElement {
  if (ctx.articles.length || id === "import" || (id === "own" && getImported())) return renderRead(ctx, id);
  const status = h("p", { class: "muted", attrs: { role: "status", tabindex: "-1" } });
  const pending = shell({ title: "书架", body: status, tab: "read" });
  const load = () => {
    const retrying = status.contains(document.activeElement);
    status.textContent = "正在打开书架…";
    if (retrying) status.focus({ preventScroll: true });
    novels ??= fetchJson<Article[]>("articles.json").catch(error => {
      novels = undefined;
      throw error;
    });
    void novels.then(articles => {
      ctx.articles = articles;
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

function showChat(ctx: Ctx): HTMLElement {
  const book = activeBookId(ctx.state);
  const examples = chatExamples.get(book);
  if (examples) return renderChat(ctx, examples);
  const status = h("p", { class: "page muted", attrs: { role: "status", tabindex: "-1" } });
  const pending = shell({ title: "Lena", body: status, tab: "chat" });
  const load = () => {
    const restoreFocus = status.contains(document.activeElement);
    status.textContent = "正在打开聊天…";
    if (restoreFocus) status.focus({ preventScroll: true });
    const story = campaignStories.get(book);
    void (story ? Promise.resolve(story) : loadBookStory(book)).then(loaded => {
      if (!pending.isConnected) return;
      campaignStories.set(book, loaded);
      const contexts = chatStoryExamples(loaded, ctx.words, ctx.forms, ctx.lookup);
      chatExamples.set(book, contexts);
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

function showCampaign(ctx: Ctx, part?: string): HTMLElement {
  const book = activeBookId(ctx.state);
  const story = campaignStories.get(book);
  if (campaignView && story) return campaignView(ctx, story, part);
  const status = h("p", { class: "muted", text: "正在打开剧情…", attrs: { role: "status" } });
  const pending = shell({ title: part === "journal" ? "任务簿" : "剧情", body: status, tab: "story" });
  const view = campaignView ?? import("./views/campaign").then(module => module.renderCampaign);
  void Promise.all([view, story ?? loadBookStory(book)]).then(([renderCampaign, story]) => {
    campaignView = renderCampaign;
    campaignStories.set(book, story);
    if (pending.isConnected) replacePendingView(pending, renderCampaign(ctx, story, part));
  }).catch(() => {
    status.textContent = "剧情加载失败，请刷新后重试。";
  });
  return pending;
}

async function boot(): Promise<void> {
  const app = document.getElementById("app");
  if (!app) return;
  try {
    const [words, lookup, forms, sentences, books] = await Promise.all([
      fetchJson<Word[]>("words.json"),
      fetchJson<Record<string, Lookup>>("lookup.json"),
      fetchJson<Record<string, string>>("forms.json"),
      fetchJson<Sentences>("sentences.json"),
      loadWordbooks(),
    ]);
    const state = loadState();
    const ctx = makeCtx(state, words, lookup, forms, sentences, [], books);

    route("chat", () => showChat(ctx));
    route("voice", () => renderVoice(ctx));
    route("story", (part) => part === "letters" ? renderStory(ctx) : showCampaign(ctx, part));
    route("books", () => renderWordbooks(ctx));
    route("read", (id) => showRead(ctx, id));
    route("feed", (id) => renderFeed(ctx, id));
    route("game", (mode) => renderGame(ctx, mode));
    route("review", () => renderReview(ctx));
    route("goals", () => renderGoals(ctx));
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
