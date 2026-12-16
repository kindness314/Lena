import { allowsCookingQuestion, allowsEarthArticle, type FeedEntry } from "./feed";
import { STORAGE_KEYS } from "./storage-keys";

const QUESTIONS_URL = "https://api.stackexchange.com/2.3/questions?site=cooking&pagesize=40&order=desc&sort=creation&filter=withbody";
const EARTH_URL = "https://science.nasa.gov/wp-json/wp/v2/posts?categories=2151&per_page=8&_fields=id,link,date,title,author,content,categories";
const STORAGE_KEY = STORAGE_KEYS.feedOnline;
const LIMIT = 60;
const MIN_INTERVAL = 60_000;
const MAX_RESPONSE_BYTES = 2 * 1024 * 1024;
const EARTH_SOURCE = "NASA Earth Observatory";
const EARTH_LICENSE = "NASA Earth Observatory reuse terms";
const EARTH_URL_PATTERN = /^https:\/\/science\.nasa\.gov\/earth\/earth-observatory\/[a-z0-9-]+\/$/;
const MEDIA_CREDIT = /^(?:NASA(?: Earth Observatory)? (?:images?|animation|photographs?|maps?|video|visualization)|Astronaut (?:photographs?|images?)|(?:Images?|Photos?|Maps?|Animation|Video|Illustration) (?:by|courtesy|credit)|Image Credit|(?:Primary )?References\b|(?:Story|Text) by\b)/i;
const DATE = /^\d{4}-\d{2}-\d{2}$/;

interface LiveFeed {
  entries: FeedEntry[];
  refreshAfter: number;
}

interface ForumQuestion {
  question_id?: unknown;
  title?: unknown;
  body?: unknown;
  link?: unknown;
  tags?: unknown;
  score?: unknown;
  is_answered?: unknown;
  creation_date?: unknown;
  content_license?: unknown;
  owner?: { display_name?: unknown };
}

interface EarthArticle {
  id?: unknown;
  date?: unknown;
  title?: { rendered?: unknown };
  content?: { rendered?: unknown };
  link?: unknown;
  author?: unknown;
  categories?: unknown;
}

let snapshot: LiveFeed | undefined;
let pending: Promise<{ failed: number }> | undefined;

const MAX_BACKOFF_SECONDS = 3600;

export function onlineFeed(): LiveFeed {
  if (snapshot) return snapshot;
  try {
    const saved = JSON.parse(localStorage.getItem(STORAGE_KEY) ?? "null") as Partial<LiveFeed> | null;
    if (saved && Array.isArray(saved.entries) && typeof saved.refreshAfter === "number" && Number.isFinite(saved.refreshAfter)) {
      const clampedAfter = Math.max(0, Math.min(saved.refreshAfter, Date.now() + MAX_BACKOFF_SECONDS * 1000));
      return snapshot = { entries: saved.entries.filter(isCachedEntry).slice(0, LIMIT), refreshAfter: clampedAfter };
    }
  } catch {
    // Storage may be disabled, or the optional local cache may be damaged.
  }
  return snapshot = { entries: [], refreshAfter: 0 };
}

function isCachedEntry(value: unknown): value is FeedEntry {
  if (!value || typeof value !== "object") return false;
  const item = value as Partial<FeedEntry>;
  if (typeof item.id !== "string" || typeof item.title !== "string" || typeof item.date !== "string" || !DATE.test(item.date) ||
      typeof item.author !== "string" || typeof item.url !== "string" || !Array.isArray(item.paragraphs) ||
      !item.paragraphs.every((paragraph) => typeof paragraph === "string")) return false;
  if (item.kind === "news") return /^nasa-eo-\d+$/.test(item.id) && EARTH_URL_PATTERN.test(item.url) &&
    item.license === EARTH_LICENSE && item.source === EARTH_SOURCE && item.topic === "Earth Science";
  return item.kind === "forum" && /^se-cooking-\d+$/.test(item.id) && isCookingLink(item.url, item.id.slice("se-cooking-".length)) &&
    item.license === "CC BY-SA 4.0" && item.source === "Seasoned Advice" && item.topic === "Cooking";
}

function isCookingLink(url: string, id: string): boolean {
  return new RegExp(`^https://cooking\\.stackexchange\\.com/questions/${id}(?:/[a-z0-9-]+)?/?$`).test(url);
}

function save(value: LiveFeed): void {
  snapshot = value;
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(value));
  } catch {
    // The current tab can still read the downloaded content.
  }
}

function safeText(html: string, selector?: string): string[] {
  const template = document.createElement("template");
  template.innerHTML = html;
  template.content.querySelectorAll("img,video,audio,iframe,script,style,pre,code,blockquote,svg,object,embed,figure,table").forEach((element) => element.remove());
  const content = template.content;
  content.querySelectorAll("br").forEach((element) => element.replaceWith(" "));
  if (selector) return Array.from(content.querySelectorAll(selector), (element) => cleanText(element.textContent ?? "")).filter(Boolean);
  content.querySelectorAll("p,div,li,h1,h2,h3,h4").forEach((element) => element.after("\n"));
  return (content.textContent ?? "").split(/\n+/).map(cleanText).filter(Boolean);
}

function cleanText(text: string): string {
  return text.replace(/[\u0000-\u0008\u000e-\u001f\u007f-\u009f\u202a-\u202e\u2066-\u2069]/g, "").replace(/\s+/g, " ").trim();
}

function parseQuestion(raw: unknown): FeedEntry | undefined {
  if (!raw || typeof raw !== "object") return undefined;
  const question = raw as ForumQuestion;
  const id = question.question_id;
  if (typeof id !== "number" || !Number.isSafeInteger(id) || id <= 0 || typeof question.title !== "string" ||
      typeof question.body !== "string" || question.body.length > 20_000 || /<(?:img|pre|table)\b/i.test(question.body) ||
      typeof question.link !== "string" || !isCookingLink(question.link, String(id)) || !Array.isArray(question.tags) ||
      typeof question.score !== "number" || typeof question.creation_date !== "number" || !Number.isFinite(question.creation_date) ||
      question.creation_date <= 0 || question.creation_date > Date.now() / 1000 || question.content_license !== "CC BY-SA 4.0" ||
      typeof question.owner?.display_name !== "string") return undefined;
  const title = safeText(question.title).join(" ").slice(0, 300);
  const author = safeText(question.owner.display_name).join(" ").slice(0, 100);
  const paragraphs = safeText(question.body);
  const body = paragraphs.join(" ");
  if (!title || !author || body.split(/\s+/).length < 65 || !allowsCookingQuestion({
    tags: question.tags,
    score: question.score,
    answered: question.is_answered === true,
  }, title, body)) return undefined;
  return {
    id: `se-cooking-${id}`, title, author, kind: "forum", source: "Seasoned Advice",
    date: new Date(question.creation_date * 1000).toISOString().slice(0, 10),
    url: question.link, license: question.content_license, paragraphs, topic: "Cooking",
  };
}

function parseEarth(raw: unknown): FeedEntry | undefined {
  if (!raw || typeof raw !== "object") return undefined;
  const article = raw as EarthArticle;
  if (typeof article.id !== "number" || !Number.isSafeInteger(article.id) || article.id <= 0 ||
      typeof article.link !== "string" || !EARTH_URL_PATTERN.test(article.link) || typeof article.date !== "string" ||
      typeof article.title?.rendered !== "string" || typeof article.content?.rendered !== "string" ||
      article.content.rendered.length > 80_000 ||
      typeof article.author !== "number" || !Array.isArray(article.categories)) return undefined;
  const date = article.date.slice(0, 10);
  const title = safeText(article.title.rendered).join(" ").slice(0, 300);
  const prose = safeText(article.content.rendered, "p.wp-block-paragraph");
  if (!title || !DATE.test(date) || !allowsEarthArticle({ author: article.author, categories: article.categories }, title, prose)) return undefined;
  const paragraphs = prose.filter((paragraph) => !MEDIA_CREDIT.test(paragraph));
  if (paragraphs.length < 2 || paragraphs.join(" ").split(/\s+/).length < 100) return undefined;
  return { id: `nasa-eo-${article.id}`, title, author: EARTH_SOURCE, source: EARTH_SOURCE, kind: "news", date,
    url: article.link, license: EARTH_LICENSE, paragraphs, topic: "Earth Science" };
}

async function fetchPublicJson(url: string): Promise<unknown> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 12_000);
  try {
    const response = await fetch(url, {
      credentials: "omit",
      redirect: "error",
      referrerPolicy: "no-referrer",
      signal: controller.signal,
    });
    if (!response.ok || !response.body || !response.headers.get("content-type")?.toLowerCase().includes("application/json")) {
      void response.body?.cancel().catch(() => undefined);
      throw new Error(`来源返回 HTTP ${response.status}`);
    }
    const reader = response.body.getReader();
    const decoder = new TextDecoder();
    let json = "";
    let bytes = 0;
    try {
      for (;;) {
        const { done, value } = await reader.read();
        if (done) return JSON.parse(json + decoder.decode());
        bytes += value.byteLength;
        if (bytes > MAX_RESPONSE_BYTES) {
          await reader.cancel();
          throw new Error("来源响应超过大小上限");
        }
        json += decoder.decode(value, { stream: true });
      }
    } finally {
      reader.releaseLock();
    }
  } finally {
    clearTimeout(timer);
  }
}

export function refreshOnlineFeed(): Promise<{ failed: number }> {
  if (pending) return pending;
  const previous = onlineFeed();
  if (Date.now() < previous.refreshAfter) return Promise.resolve({ failed: 0 });
  const refreshAfter = Date.now() + MIN_INTERVAL;
  save({ ...previous, refreshAfter });
  pending = (async () => {
    const [forum, earth] = await Promise.allSettled([fetchPublicJson(QUESTIONS_URL), fetchPublicJson(EARTH_URL)]);
    const entries = new Map(previous.entries.map((entry) => [entry.id, entry]));
    let nextRefresh = refreshAfter;
    let failed = 0;
    const forumData = forum.status === "fulfilled" ? forum.value as { backoff?: unknown; items?: unknown } | null : null;
    if (typeof forumData?.backoff === "number" && Number.isFinite(forumData.backoff) && forumData.backoff > 0) {
      const safeBackoffMs = Math.min(forumData.backoff, MAX_BACKOFF_SECONDS) * 1000;
      nextRefresh = Math.max(refreshAfter, Date.now() + safeBackoffMs);
    }
    const append = (rows: unknown, parse: (raw: unknown) => FeedEntry | undefined) => {
      if (!Array.isArray(rows)) { failed++; return; }
      for (const raw of rows) {
        const entry = parse(raw);
        if (entry) entries.set(entry.id, entry);
      }
    };
    append(forumData?.items, parseQuestion);
    append(earth.status === "fulfilled" ? earth.value : null, parseEarth);
    const sorted = [...entries.values()].sort((a, b) => b.date.localeCompare(a.date));
    save({ entries: sorted.slice(0, LIMIT), refreshAfter: nextRefresh });
    return { failed };
  })().finally(() => { pending = undefined; });
  return pending;
}
