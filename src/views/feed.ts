import { fetchJson, type Ctx } from "../app";
import { annotate } from "../core/annotate";
import { h } from "../core/dom";
import { searchFeed, type FeedEntry, type FeedFilter, type FeedHit } from "../core/feed";
import { onlineFeed, refreshOnlineFeed } from "../core/feed-online";
import { dueCount } from "../core/review";
import { safeExternalUrl } from "../core/url";
import { replacePendingView } from "../router";
import { reader } from "./read";
import { shell } from "./shell";
import "./feed.css";

interface FeedListState {
  source: string;
  topic: string;
  limit: number;
}

interface ReadingPosition {
  returnTo: string;
  href: string;
  id: string;
  y: number;
  query: string;
  list: FeedListState;
}

const PAGE_SIZE = 24;
const TITLES = { all: "英文资讯", news: "英文新闻", forum: "英文论坛" };
const MONTH = new Intl.DateTimeFormat("zh-CN", { year: "numeric", month: "long", timeZone: "UTC" });
let corpus: FeedEntry[] | undefined;
let loading: Promise<void> | undefined;
let lastFilter: FeedFilter = "all";
let readingPosition: ReadingPosition | undefined;
const listState = {
  all: { source: "", topic: "", limit: PAGE_SIZE },
  news: { source: "", topic: "", limit: PAGE_SIZE },
  forum: { source: "", topic: "", limit: PAGE_SIZE },
};
let query = "";

function listRoute(filter: FeedFilter): string {
  return filter === "all" ? "#/feed" : `#/feed/${filter}`;
}

export function renderFeed(ctx: Ctx, param?: string): HTMLElement {
  if (!corpus) return loadFeed(ctx, param);
  const all = corpus;
  if (param && param !== "all" && param !== "news" && param !== "forum") {
    const separator = param.indexOf("?");
    const id = separator < 0 ? param : param.slice(0, separator);
    const params = new URLSearchParams(separator < 0 ? "" : param.slice(separator + 1));
    const entry = all.find((item) => item.id === id) ?? onlineFeed().entries.find((item) => item.id === id);
    const previous = readingPosition?.href === location.hash ? readingPosition : undefined;
    const from = params.get("from");
    const back = previous?.returnTo ?? listRoute(from === "all" || from === "news" || from === "forum" ? from : lastFilter);
    if (entry) {
      if (previous) {
        window.addEventListener("route:before", () => {
          if (location.hash !== back && readingPosition === previous) readingPosition = undefined;
        }, { once: true });
      } else {
        readingPosition = undefined;
      }
      const rawMatchQuery = params.get("q");
      const matchQuery = rawMatchQuery ? rawMatchQuery.slice(0, 100) : null;
      const match = matchQuery ? searchFeed([entry], matchQuery, "all", ctx.forms, ctx.lookup)[0]?.match : undefined;
      return reader(ctx, { ...entry, category: TITLES[entry.kind] }, "feed", back, match);
    }
    readingPosition = undefined;
    const body = h("section", { class: "card stack" }, h("p", { text: "这篇原文已不在本机的资讯库中。" }), h("a", { class: "chip quiet", text: "返回资讯列表", attrs: { href: back } }));
    return shell({ title: TITLES.all, back, body, tab: "read", localHref: "#/feed", due: dueCount(ctx) });
  }

  const filter = param === "news" || param === "forum" ? param : "all";
  lastFilter = filter;
  const state = listState[filter];
  const previous = readingPosition?.returnTo === location.hash ? readingPosition : undefined;
  readingPosition = undefined;
  if (previous) {
    query = previous.query;
    Object.assign(state, previous.list);
  }
  const list = h("div", { class: "feed-stream" });
  const status = h("p", { class: "feed-status", attrs: { role: "status" } });
  const matches = h("p", { class: "feed-match-count", attrs: { role: "status" } });
  const search = h("input", {
    attrs: { type: "search", inputmode: "search", enterkeyhint: "search", maxlength: "100", placeholder: "例如 satellite 或 growing", "aria-label": "搜索英文原文", spellcheck: "false" },
  });
  search.value = query;
  let timer: number | undefined;
  const source = h("select", { class: "feed-source-select", attrs: { "aria-label": "筛选来源" } });
  const topic = h("select", { class: "feed-topic-select", attrs: { "aria-label": "筛选主题" } });
  const reset = h("button", {
    text: "清除筛选", class: "feed-reset", attrs: { type: "button" },
    on: { click: () => {
      query = search.value = source.value = state.source = state.topic = "";
      updateTopics();
      state.limit = PAGE_SIZE;
      window.clearTimeout(timer);
      paint();
      search.focus();
    } },
  });
  let lastResults: FeedHit[] = [];
  let lastRenderedCount = 0;
  let lastMonth = "";
  let lastSearching = false;
  let lastSnapshot: Pick<ReadingPosition, "query" | "list" | "returnTo"> = {
    query: "",
    list: { ...state },
    returnTo: location.hash,
  };

  function appendFeedSlice(startIdx: number, endIdx: number): void {
    const content = document.createDocumentFragment();
    for (let index = startIdx; index < endIdx && index < lastResults.length; index++) {
      const hit = lastResults[index]!;
      const next = hit.entry.date.slice(0, 7);
      if (next !== lastMonth) {
        lastMonth = next;
        let monthLabel = lastMonth;
        try {
          const parsed = new Date(`${lastMonth}-01T00:00:00Z`);
          if (!Number.isNaN(parsed.getTime())) monthLabel = MONTH.format(parsed);
        } catch {
          monthLabel = lastMonth;
        }
        content.append(h("h2", { class: "feed-month" },
          h("time", { text: monthLabel, attrs: { datetime: lastMonth } }),
        ));
      }
      content.append(feedPost(ctx, hit, !lastSearching && index === 0, filter, lastSnapshot));
    }
    list.append(content);
    lastRenderedCount = Math.min(endIdx, lastResults.length);
    more.hidden = lastResults.length <= lastRenderedCount;
    more.textContent = `再看 ${Math.min(PAGE_SIZE, Math.max(0, lastResults.length - lastRenderedCount))} 篇`;
  }

  const more = h("button", {
    class: "feed-more", attrs: { type: "button" },
    on: { click: () => {
      const firstNew = lastRenderedCount;
      state.limit += PAGE_SIZE;
      lastSnapshot.list = { ...state };
      appendFeedSlice(firstNew, state.limit);
      list.querySelectorAll<HTMLElement>(".feed-title")[firstNew]?.focus();
    } },
  });
  let entries: FeedEntry[] = [];
  function updateSources(): void {
    const byId = new Map(all.map((entry) => [entry.id, entry]));
    for (const entry of onlineFeed().entries) if (!byId.has(entry.id)) byId.set(entry.id, entry);
    entries = [...byId.values()]
      .filter((entry) => filter === "all" || entry.kind === filter)
      .sort((a, b) => b.date.localeCompare(a.date));
    const counts = new Map<string, number>();
    for (const entry of entries) counts.set(entry.source, (counts.get(entry.source) ?? 0) + 1);
    source.replaceChildren(h("option", { text: "全部来源", attrs: { value: "" } }));
    for (const [name, count] of [...counts].sort(([a], [b]) => a.localeCompare(b))) {
      source.append(h("option", { text: `${name}（${count}）`, attrs: { value: name } }));
    }
    if (!counts.has(state.source)) state.source = "";
    source.value = state.source;
    updateTopics();
  }

  function updateTopics(): void {
    const topics = new Set<string>();
    for (const entry of entries) {
      if (!state.source || entry.source === state.source) topics.add(entry.topic);
    }
    topic.replaceChildren(h("option", { text: "全部主题", attrs: { value: "" } }));
    for (const name of [...topics].sort((a, b) => a.localeCompare(b))) {
      topic.append(h("option", { text: name, attrs: { value: name } }));
    }
    if (!topics.has(state.topic)) state.topic = "";
    topic.value = state.topic;
  }

  const refresh = h("button", {
    text: "联网更新", class: "feed-refresh",
    attrs: { type: "button", "aria-label": "联网更新科学资讯和英语论坛" },
    on: { click: async () => {
      if (Date.now() < onlineFeed().refreshAfter) {
        const mins = Math.max(1, Math.ceil((onlineFeed().refreshAfter - Date.now()) / 60_000));
        status.textContent = `刚更新过，请约 ${mins} 分钟后再试。`;
        return;
      }
      refresh.disabled = true;
      status.textContent = "正在检查最新的科学资讯和论坛帖子…";
      const known = new Set([...all, ...onlineFeed().entries].map((entry) => entry.id));
      try {
        const { failed } = await refreshOnlineFeed();
        if (!list.isConnected) return;
        const added = onlineFeed().entries.filter((entry) => !known.has(entry.id)).length;
        status.textContent = failed === 2 ? "暂时无法连接来源，仍可阅读本机原文。" :
          (added ? `已收录 ${added} 篇新原文。` : "暂时没有符合收录条件的新原文。") +
          (failed ? " 有一个来源暂时不可用。" : "");
        updateSources();
        paint();
      } catch {
        status.textContent = "暂时无法更新，仍可阅读本机原文。";
      } finally {
        refresh.disabled = false;
      }
    } },
  });

  function paint(): void {
    const selected = state.source || state.topic
      ? entries.filter((entry) => (!state.source || entry.source === state.source) && (!state.topic || entry.topic === state.topic))
      : entries;
    lastResults = searchFeed(selected, query, "all", ctx.forms, ctx.lookup);
    lastSearching = Boolean(query.trim());
    lastSnapshot = { query, list: { ...state }, returnTo: location.hash };
    lastMonth = "";
    lastRenderedCount = 0;
    matches.textContent = `${lastResults.length.toLocaleString("zh-CN")} 篇${lastSearching ? "匹配原文" : "原文"}`;
    reset.hidden = !lastSearching && !state.source && !state.topic;
    list.replaceChildren();
    if (!lastResults.length) {
      list.append(h("p", { class: "feed-empty", text: "没有匹配的原文。试试其他单词或短语，也可以清除筛选。" }));
      more.hidden = true;
      return;
    }
    appendFeedSlice(0, state.limit);
  }

  search.addEventListener("input", () => {
    query = search.value;
    state.limit = PAGE_SIZE;
    window.clearTimeout(timer);
    timer = window.setTimeout(() => { if (list.isConnected) paint(); }, 160);
  });
  source.addEventListener("change", () => {
    state.source = source.value;
    updateTopics();
    state.limit = PAGE_SIZE;
    window.clearTimeout(timer);
    paint();
  });
  topic.addEventListener("change", () => {
    state.topic = topic.value;
    state.limit = PAGE_SIZE;
    window.clearTimeout(timer);
    paint();
  });
  updateSources();
  paint();
  if (previous) {
    requestAnimationFrame(() => {
      if (!list.isConnected) return;
      document.getElementById(`feed-entry-${previous.id}`)?.focus({ preventScroll: true });
      window.scrollTo(0, previous.y);
    });
  }
  const channelTabs = h(
    "nav",
    { class: "feed-channels", attrs: { "aria-label": "资讯栏目" } },
    ...([
      ["all", "全部", "#/feed"],
      ["forum", "论坛", "#/feed/forum"],
      ["news", "新闻", "#/feed/news"],
    ] as const).map(([key, label, href]) =>
      h("a", {
        class: filter === key ? "filter-chip active" : "filter-chip",
        text: label,
        attrs: { href, ...(filter === key ? { "aria-current": "page" } : {}) },
      }),
    ),
  );
  return shell({
    title: TITLES[filter], action: refresh, tab: "read", localHref: "#/feed", due: dueCount(ctx),
    body: h("section", { class: "feed-page", attrs: { "aria-label": "英文原文" } },
      channelTabs,
      h("div", { class: "feed-tools" },
        h("label", { class: "feed-search" }, h("span", { text: "查找单词或短语" }), search),
        h("label", {}, h("span", { text: "按来源浏览" }), source),
        h("label", {}, h("span", { text: "按主题浏览" }), topic),
      ),
      status,
      h("div", { class: "feed-result-bar" }, matches, reset),
      list, more,
    ),
  });
}

function feedPost(
  ctx: Ctx,
  { entry, match }: FeedHit,
  lead: boolean,
  filter: FeedFilter,
  snapshot: Pick<ReadingPosition, "query" | "list" | "returnTo">,
): HTMLElement {
  const params = match ? `?${new URLSearchParams({ q: snapshot.query, from: filter })}` : "";
  const href = `#/feed/${entry.id}${params}`;
  const isRead = Object.hasOwn(ctx.state.reads, entry.id);
  const sampleText = `${entry.title} ${entry.paragraphs[0] ?? ""}`;
  const unseenHits = new Set(
    annotate(sampleText, ctx.forms, ctx.lookup, ctx.targets)
      .filter((t) => t.target && t.word && !Object.hasOwn(ctx.state.words, t.word))
      .map((t) => t.word!),
  ).size;
  const safeHref = safeExternalUrl(entry.url);
  const title = h("a", {
    class: "feed-title", text: entry.title,
    attrs: { href, id: `feed-entry-${entry.id}`, lang: "en" },
    on: { click: (event) => {
      const { button, ctrlKey, metaKey, shiftKey, altKey } = event as MouseEvent;
      if (!event.defaultPrevented && !button && !ctrlKey && !metaKey && !shiftKey && !altKey) {
        const position = { ...snapshot, href, id: entry.id, y: window.scrollY };
        readingPosition = position;
        window.addEventListener("route:before", () => {
          if (location.hash !== href && readingPosition === position) readingPosition = undefined;
        }, { once: true });
      }
    } },
  });
  const snippet = match?.excerpt ?? entry.paragraphs.find((paragraph) => paragraph.trim())?.trim() ?? "";
  const line = h("p", { class: "feed-excerpt", attrs: { lang: "en" } });
  if (match) {
    const { offset, surface } = match;
    const before = snippet.slice(0, offset);
    const after = snippet.slice(offset + surface.length);
    const start = before.length > 95 ? `…${before.slice(-95).replace(/^\S+\s*/, "").trimStart()}` : before;
    line.append(start, h("mark", { text: surface }), clipExcerpt(after, 145));
  } else {
    line.textContent = clipExcerpt(snippet, lead ? 300 : 195);
  }
  return h("article", { class: lead ? "feed-post feed-lead" : "feed-post" },
    h("div", { class: "feed-attribution" },
      h("span", { class: "feed-source", text: entry.source, attrs: { lang: "en" } }),
      h("span", { class: "feed-meta-right" },
        isRead ? h("span", { class: "feed-read-pill", text: "已读" }) : null,
        unseenHits > 0 ? h("span", { class: "feed-fit-pill", text: `含 ${unseenHits}+ 生词` }) : null,
        h("time", { text: entry.date.slice(5), attrs: { datetime: entry.date } }),
      ),
    ),
    h("h3", {}, title), snippet ? line : null,
    h("div", { class: "feed-post-foot" },
      h("span", { text: entry.topic, attrs: { lang: "en" } }),
      safeHref
        ? h("a", { text: "访问原站", attrs: { href: safeHref, target: "_blank", rel: "noreferrer", "aria-label": `打开原站：${entry.title}` } })
        : null,
    ),
  );
}

function clipExcerpt(text: string, max: number): string {
  if (text.length <= max) return text;
  const prefix = text.slice(0, max);
  const boundary = prefix.search(/\s\S*$/);
  return `${(boundary >= max * 0.75 ? prefix.slice(0, boundary) : prefix).trimEnd()}…`;
}

function loadFeed(ctx: Ctx, param?: string): HTMLElement {
  const status = h("p", { class: "muted", text: "正在打开英文资讯…", attrs: { role: "status" } });
  const retry = h("button", { class: "chip", text: "重试", attrs: { type: "button", hidden: "" }, on: { click: () => {
    if (retry.getAttribute("aria-disabled") === "true") return;
    retry.setAttribute("aria-disabled", "true");
    status.textContent = "正在重试…";
    load();
  } } });
  const root = shell({ title: TITLES.all, body: h("div", {}, status, retry), tab: "read", localHref: "#/feed", due: dueCount(ctx) });
  const load = () => {
    loading ??= fetchJson<FeedEntry[]>("feed.json").then((entries) => { corpus = entries; }).finally(() => { loading = undefined; });
    void loading.then(() => {
      if (root.isConnected) replacePendingView(root, renderFeed(ctx, param));
    }, () => {
      if (!root.isConnected) return;
      status.textContent = "资讯库暂时打不开。";
      retry.hidden = false;
      retry.removeAttribute("aria-disabled");
    });
  };
  load();
  return root;
}
