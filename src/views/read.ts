import { h } from "../core/dom";
import type { Ctx } from "../app";
import { addImported, getImportedList, removeImported, setImported } from "../app";
import { annotate, normalizeForm, resolveWord } from "../core/annotate";
import type { ArticleSummary } from "../core/articles";
import { articleCoverFile } from "../core/covers";
import { removeWordContextsBySource } from "../core/contexts";
import { isCrossTabStale } from "../core/cross-tab";
import type { FeedMatch } from "../core/feed";
import { isImportedArticleId } from "../core/imports";
import { isSafeDictKey } from "../core/json-guard";
import {
  fetchOnlineBookChapters,
  fetchOnlineNovelChapter,
  listCuratedOnlineBooks,
  ONLINE_BOOK_CATEGORIES,
  searchOnlineNovels,
  translateParagraphsWithByok,
  type OnlineNovelHit,
  type OnlineZhHint,
} from "../core/novels-online";
import { stageOf } from "../core/progress";
import { dueCount } from "../core/review";
import { enqueueWords } from "../core/session";
import type { Article } from "../core/types";
import { safeExternalUrl } from "../core/url";
import { createVoiceClient, loadVoiceConfig, saveVoiceConfig } from "../core/voice";
import { activeBookId, DEFAULT_BOOK } from "../core/wordbooks";
import { SHARED_SPEC } from "../shared/spec";
import { STORAGE_KEYS } from "../core/storage-keys";
import { shell } from "./shell";
import { openWordModal } from "./word-modal";

const ALL = "全部";
const OWN = "我的导入";
type EraFilter = "all" | "现代" | "经典";
type LengthFilter = "all" | "short" | "medium" | "long";
type StatusFilter = "all" | "unread" | "reading" | "done";
type ShelfSortMode = "modern" | "fit" | "reading" | "level_asc" | "len_asc";

const LEVEL_RANK: Record<string, number> = { 轻松: 0, 适中: 1, 挑战: 2 };
const SORT_LABELS: Record<ShelfSortMode, string> = {
  modern: "现代优先",
  fit: "最适合我",
  reading: "在读优先",
  level_asc: "从易到难",
  len_asc: "从短到长",
};

let activeFilter = ALL;
let activeEra: EraFilter = "all";
let activeLevel = ALL;
let activeLength: LengthFilter = "all";
let activeStatus: StatusFilter = "all";
let onlyTranslated = false;
let shelfSort: ShelfSortMode = "modern";
let shelfGroupByBook = true;
let filterDrawerOpen = false;
let shelfPage = 1;
let shelfQuery = "";
const SHELF_PAGE = 30;
let showTranslation = false;
let onlyUnmasteredHighlight: boolean = SHARED_SPEC.readOnlyUnknownDefault;

// 仅在 #/read 路由内复用本会话翻译令牌；离开 #/read 或 pagehide 立即清空，不入本地存储
let readSessionTranslateToken = "";
let readSessionCleanupBound = false;
function clearReadSessionToken(): void {
  readSessionTranslateToken = "";
}
function ensureReadSessionTokenGuard(): void {
  if (readSessionCleanupBound || typeof window === "undefined") return;
  readSessionCleanupBound = true;
  window.addEventListener("pagehide", clearReadSessionToken);
  window.addEventListener("route:before", () => {
    if (!location.hash.startsWith("#/read")) clearReadSessionToken();
  });
}

function splitLongImportParagraphs(raw: string): string[] {
  const normalized = raw.replace(/\r\n/g, "\n").trim();
  if (!normalized) return [];
  let blocks = normalized.split(/\n\s*\n/).map((s) => s.trim()).filter(Boolean);
  // 若全文只用单个换行分隔导致巨大单块，则按单换行拆段
  if (blocks.length === 1 && blocks[0]!.length > SHARED_SPEC.importParagraphMaxChars && normalized.includes("\n")) {
    blocks = normalized.split(/\n+/).map((s) => s.trim()).filter(Boolean);
  }
  const out: string[] = [];
  const maxChars = SHARED_SPEC.importParagraphMaxChars;
  const targetChars = SHARED_SPEC.importParagraphTargetChars;
  for (const block of blocks) {
    if (block.length <= maxChars) {
      out.push(block);
      continue;
    }
    const sentences = block.split(/(?<=[.!?。！？])\s+/);
    let buf = "";
    for (const s of sentences) {
      if (buf && buf.length + 1 + s.length > targetChars) {
        out.push(buf.trim());
        buf = s;
      } else {
        buf = buf ? `${buf} ${s}` : s;
      }
      while (buf.length > maxChars) {
        out.push(buf.slice(0, targetChars).trim());
        buf = buf.slice(targetChars).trim();
      }
    }
    if (buf.trim()) out.push(buf.trim());
  }
  return out.filter(Boolean);
}

const READER_PREFS_KEY = STORAGE_KEYS.readerPrefs;
const READER_PROGRESS_KEY = STORAGE_KEYS.readerProgress;
const READER_LAST_KEY = STORAGE_KEYS.readerLast;
const SIZES = [16, 18, 21];
const LEADINGS = [1.7, 1.95, 2.2];

interface ReaderPrefs {
  size: number;
  leading: number;
}

function readPrefs(): ReaderPrefs {
  const fallback: ReaderPrefs = { size: 1, leading: 1 };
  try {
    const raw = localStorage.getItem(READER_PREFS_KEY);
    if (!raw) return fallback;
    const parsed = JSON.parse(raw) as Partial<ReaderPrefs>;
    const size = typeof parsed.size === "number" ? Math.min(SIZES.length - 1, Math.max(0, parsed.size)) : 1;
    const leading = typeof parsed.leading === "number" ? Math.min(LEADINGS.length - 1, Math.max(0, parsed.leading)) : 1;
    return { size, leading };
  } catch {
    return fallback;
  }
}

function savePrefs(prefs: ReaderPrefs): void {
  if (isCrossTabStale()) return;
  try {
    localStorage.setItem(READER_PREFS_KEY, JSON.stringify(prefs));
  } catch {
    /* 存不上就只作用这一屏 */
  }
}

/** 书库里的进度条只作展示：正文滚动位置本身存在 state.reads 里，能精确续读。 */
function readProgress(): Record<string, number> {
  try {
    const raw = localStorage.getItem(READER_PROGRESS_KEY);
    const parsed: unknown = raw ? JSON.parse(raw) : null;
    if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) return {};
    const clean: Record<string, number> = {};
    let count = 0;
    for (const k in parsed as Record<string, unknown>) {
      if (!Object.hasOwn(parsed, k)) continue;
      if (!isSafeDictKey(k, 64)) continue;
      const v = (parsed as Record<string, unknown>)[k];
      if (typeof v === "number" && Number.isFinite(v) && v >= 0 && v <= 100) {
        clean[k] = Math.round(v);
        if (++count >= 5000) break;
      }
    }
    return clean;
  } catch {
    return {};
  }
}

function clearProgress(id: string): void {
  if (isCrossTabStale()) return;
  try {
    const map = readProgress();
    if (Object.hasOwn(map, id)) {
      delete map[id];
      localStorage.setItem(READER_PROGRESS_KEY, JSON.stringify(map));
    }
    if (localStorage.getItem(READER_LAST_KEY) === id) localStorage.removeItem(READER_LAST_KEY);
  } catch {
    /* ignore */
  }
}

function writeProgress(id: string, pct: number): void {
  if (isCrossTabStale() || !isSafeDictKey(id, 64)) return;
  const safePct = Number.isFinite(pct) ? Math.min(100, Math.max(0, Math.round(pct))) : 0;
  try {
    const map = readProgress();
    map[id] = safePct;
    localStorage.setItem(READER_PROGRESS_KEY, JSON.stringify(map));
    localStorage.setItem(READER_LAST_KEY, id);
  } catch {
    /* 忽略 */
  }
}

function lastReadId(): string | null {
  try {
    return localStorage.getItem(READER_LAST_KEY);
  } catch {
    return null;
  }
}

function wordCount(article: Article | ArticleSummary): number {
  if (typeof article.wordCount === "number") return article.wordCount;
  return (article.paragraphs ?? []).join(" ").split(/\s+/).filter(Boolean).length;
}

function articleStats(article: Article | ArticleSummary): string {
  const bits = [`${wordCount(article)} 词`];
  if (article.keyWords?.length) bits.push(`${article.keyWords.length} 个重点词`);
  else if (article.targetWords) bits.push(`${article.targetWords} 个学习词`);
  return bits.join(" · ");
}

function articleMeta(article: Article | ArticleSummary): string {
  const bits: string[] = [];
  if (article.category) bits.push(article.category);
  if (article.level) bits.push(article.level);
  bits.push(articleStats(article));
  return bits.join(" · ");
}

function fitScore(ctx: Ctx, article: Article | ArticleSummary): { unseen: number; due: number; score: number } {
  const keys = article.keyWords ?? [];
  const now = Date.now();
  let unseen = 0;
  let due = 0;
  for (const w of keys) {
    if (!ctx.targets.has(w)) continue;
    const st = Object.hasOwn(ctx.state.words, w) ? ctx.state.words[w] : undefined;
    if (!st || st.seen + st.wrong === 0) unseen++;
    else if (st.due <= now) due++;
  }
  return { unseen, due, score: due * 3 + unseen };
}

function extractSentenceFromParagraph(paragraph: string, surface: string, hit: RegExp): string | null {
  if (!paragraph.toLowerCase().includes(surface.toLowerCase())) return null;
  // 按句末标点切分，跳过常见缩写如 Mr./Dr./Mrs./U.S.
  const sentences = paragraph.split(/(?<=[.!?]["'”’)]?)\s+(?=[A-Z“"'(])/).map((s) => s.trim()).filter(Boolean);
  const candidates = sentences.length > 0 ? sentences : [paragraph.trim()];
  const found = candidates.find((part) => hit.test(part));
  return found ?? null;
}

function contextSentence(article: Article, surface: string, preferredParagraph?: string | null): string | null {
  const escaped = surface.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
  const hit = new RegExp(`(^|[^A-Za-z])${escaped}(?![A-Za-z])`, "i");
  const clip = (s: string): string => (s.length > 320 ? `${s.slice(0, 319).trimEnd()}…` : s);
  if (preferredParagraph) {
    const fromCurrent = extractSentenceFromParagraph(preferredParagraph, surface, hit);
    if (fromCurrent) return clip(fromCurrent);
  }
  for (const paragraph of article.paragraphs) {
    const sentence = extractSentenceFromParagraph(paragraph, surface, hit);
    if (sentence) return clip(sentence);
  }
  return null;
}

function appendMatchText(parent: HTMLElement, text: string, offset: number, match?: FeedMatch): void {
  if (match) {
    const start = Math.max(0, match.paragraphOffset - offset);
    const end = Math.min(text.length, match.paragraphOffset + match.surface.length - offset);
    if (start < end) {
      parent.append(text.slice(0, start), h("mark", { text: text.slice(start, end) }), text.slice(end));
      return;
    }
  }
  parent.append(text);
}

export function reader(
  ctx: Ctx,
  article: Article,
  from: "read" | "feed" = "read",
  returnTo = `#/${from}`,
  match?: FeedMatch,
): HTMLElement {
  const paras = article.paragraphs;
  const id = article.id;
  const ac = new AbortController();
  let positioned = false;
  const pctOf = (): number => {
    const max = document.documentElement.scrollHeight - window.innerHeight;
    if (max <= 0) return 100;
    return Math.min(100, Math.max(0, Math.round((window.scrollY / max) * 100)));
  };
  const savePos = () => {
    if (!positioned) return;
    // 搜索命中跳转不覆盖已有滚动进度，但仍记录已读状态以便资讯列表显示「已读」
    if (match) {
      if (!Object.hasOwn(ctx.state.reads, id)) {
        ctx.state.reads[id] = 1;
        ctx.save();
      }
      return;
    }
    ctx.state.reads[id] = Math.round(window.scrollY);
    ctx.save();
    if (from === "read") writeProgress(id, pctOf());
  };
  window.addEventListener(
    "route:before",
    () => {
      savePos();
      ac.abort();
    },
    { signal: ac.signal },
  );
  window.addEventListener("pagehide", savePos, { signal: ac.signal });
  const saved = Object.hasOwn(ctx.state.reads, id) ? ctx.state.reads[id]! : 0;
  const prefs = readPrefs();
  const container = h("div", { class: "reader" });
  const applyPrefs = (): void => {
    container.style.setProperty("--reader-size", `${SIZES[prefs.size]}px`);
    container.style.setProperty("--reader-leading", String(LEADINGS[prefs.leading]));
  };
  applyPrefs();
  const zhParas = article.paragraphsZh ?? [];
  const zhEls: HTMLElement[] = [];
  const usePrecomputedKeys = activeBookId(ctx.state) === DEFAULT_BOOK && Boolean(article.keyWords?.length);
  const baseHighlight = usePrecomputedKeys ? new Set(article.keyWords!) : ctx.targets;
  const highlight = onlyUnmasteredHighlight
    ? new Set([...baseHighlight].filter((w) => stageOf(Object.hasOwn(ctx.state.words, w) ? ctx.state.words[w] : undefined) !== "mastered"))
    : baseHighlight;
  const open = (word: string, surface: string, trigger: HTMLElement | null) => {
    const preferredParagraph = trigger?.closest("p")?.textContent ?? null;
    openWordModal(ctx, {
      word,
      surface,
      contextEn: contextSentence(article, surface, preferredParagraph) ?? undefined,
      sourceType: from,
      sourceId: id,
      sourceTitle: article.title,
      opener: trigger,
    });
  };
  // 容器级事件委托：避免给整篇文章数百上千个词逐一绑定事件监听器
  container.addEventListener("click", (event) => {
    const target = event.target instanceof Element ? event.target.closest<HTMLElement>(".w[data-word]") : null;
    if (!target || !container.contains(target)) return;
    const word = target.dataset.word;
    if (word) open(word, target.textContent ?? word, target);
  });
  container.addEventListener("keydown", (event) => {
    if (event.key !== "Enter" && event.key !== " ") return;
    const target = event.target instanceof Element ? event.target.closest<HTMLElement>(".w.target[data-word]") : null;
    if (!target || !container.contains(target)) return;
    event.preventDefault();
    const word = target.dataset.word;
    if (word) open(word, target.textContent ?? word, target);
  });
  const pEls: HTMLElement[] = [];
  let matchParagraph: HTMLElement | undefined;
  const renderParagraphAt = (index: number): void => {
    const p = paras[index]!;
    const tokens = annotate(p, ctx.forms, ctx.lookup, highlight);
    const pEl = h("p", { class: index === 0 ? "reader-lead" : "", attrs: { lang: "en" } });
    pEls[index] = pEl;
    const paragraphMatch = match?.paragraphIndex === index ? match : undefined;
    if (paragraphMatch) {
      pEl.tabIndex = -1;
      matchParagraph = pEl;
    }
    // Keep the decorative initial inside the same clickable word.
    let capDone = index !== 0;
    let offset = 0;
    for (const t of tokens) {
      if (t.word || /^\p{L}/u.test(t.text)) {
        const resolved = t.word ?? normalizeForm(t.text);
        const span = h("span", {
          class: "w" + (t.target ? " target" : ""),
          attrs: t.target
            ? { role: "button", tabindex: "0", "aria-label": `${t.text}，查看释义`, "data-word": resolved }
            : { "data-word": resolved },
        });
        const initial = !capDone ? /^\p{L}/u.exec(t.text)?.[0] : undefined;
        if (initial) {
          capDone = true;
          const cap = h("span", { class: "reader-cap" });
          appendMatchText(cap, initial, offset, paragraphMatch);
          span.append(cap);
          appendMatchText(span, t.text.slice(initial.length), offset + initial.length, paragraphMatch);
        } else if (paragraphMatch) {
          appendMatchText(span, t.text, offset, paragraphMatch);
        } else {
          span.textContent = t.text;
        }
        pEl.append(span);
      } else if (paragraphMatch) {
        appendMatchText(pEl, t.text, offset, paragraphMatch);
      } else {
        pEl.append(t.text);
      }
      offset += t.text.length;
    }
    container.append(pEl);
    if (zhParas[index]) {
      const zhEl = h("p", { class: "reader-zh", text: zhParas[index], attrs: { lang: "zh-CN" } });
      zhEl.hidden = !showTranslation;
      container.append(zhEl);
      zhEls.push(zhEl);
    }
  };

  // 长文档按段懒渲染（首批立即可见，滚动时用 IntersectionObserver 分批追加，避免首屏生成数万 span 卡顿）
  const INITIAL_PARAS = Math.max(18, match ? match.paragraphIndex + 6 : 18);
  const canLazyRender = typeof IntersectionObserver !== "undefined" && paras.length > INITIAL_PARAS;
  let renderedCount = 0;
  const appendBatch = (limit: number) => {
    const end = Math.min(paras.length, limit);
    while (renderedCount < end) {
      renderParagraphAt(renderedCount++);
    }
  };
  appendBatch(canLazyRender ? INITIAL_PARAS : paras.length);
  let lazyObserver: IntersectionObserver | null = null;
  if (canLazyRender && renderedCount < paras.length) {
    const sentinel = h("div", { class: "muted tiny", text: "继续下滑加载后续段落…" });
    container.append(sentinel);
    lazyObserver = new IntersectionObserver((entries) => {
      if (!entries.some((e) => e.isIntersecting)) return;
      sentinel.remove();
      appendBatch(renderedCount + 16);
      if (renderedCount < paras.length) {
        container.append(sentinel);
      } else {
        lazyObserver?.disconnect();
        lazyObserver = null;
      }
    }, { rootMargin: "320px 0px" });
    lazyObserver.observe(sentinel);
    window.addEventListener("route:before", () => {
      lazyObserver?.disconnect();
      lazyObserver = null;
    }, { once: true });
  }
  let hasZh = Boolean(article.paragraphsZh?.length);
  const zhButton = h("button", {
    class: "chip quiet reader-zh-toggle",
    text: hasZh ? (showTranslation ? "隐藏译文" : "显示译文") : "AI 双语翻译",
    attrs: { type: "button", "aria-pressed": String(hasZh && showTranslation) },
  }) as HTMLButtonElement;

  ensureReadSessionTokenGuard();
  const translateDlg = h("dialog", { class: "sheet", attrs: { "aria-label": "AI 双语翻译设置" } }) as HTMLDialogElement;
  const savedVoice = loadVoiceConfig();
  const trBase = h("input", {
    attrs: { type: "url", placeholder: "https://api.openai.com/v1", value: savedVoice?.baseUrl ?? "", autocomplete: "off" },
  }) as HTMLInputElement;
  const trModel = h("input", {
    attrs: { type: "text", placeholder: "gpt-4o-mini / deepseek-chat", value: savedVoice?.chatModel ?? "", autocomplete: "off" },
  }) as HTMLInputElement;
  const trToken = h("input", {
    attrs: {
      type: "password",
      placeholder: readSessionTranslateToken ? "已沿用本阅读会话令牌（留空即可继续使用）" : "本次阅读会话 API Key（离页即清，不入本地存储）",
      autocomplete: "new-password",
      "data-1p-ignore": "true",
    },
  }) as HTMLInputElement;
  const trStatus = h("p", { class: "muted tiny", attrs: { role: "status" } });
  const trRunBtn = h("button", { class: "chip", text: "开始翻译本篇", attrs: { type: "button" } }) as HTMLButtonElement;
  let translating = false;
  let translateSeq = 0;
  let translateAc: AbortController | null = null;
  const cancelTranslation = (clearStatus = false): void => {
    translateSeq++;
    translateAc?.abort();
    translateAc = null;
    trToken.value = "";
    if (translating) {
      translating = false;
      trRunBtn.disabled = false;
      zhButton.disabled = false;
      zhButton.textContent = hasZh ? (showTranslation ? "隐藏译文" : "显示译文") : "AI 双语翻译";
      if (clearStatus && trStatus.isConnected) trStatus.textContent = "已取消翻译。";
    }
  };
  const trCancelBtn = h("button", {
    class: "chip quiet",
    text: "取消",
    attrs: { type: "button" },
    on: {
      click: () => {
        cancelTranslation(true);
        translateDlg.close();
      },
    },
  });
  translateDlg.addEventListener("cancel", () => cancelTranslation(true));
  translateDlg.addEventListener("close", () => {
    if (translating) cancelTranslation(false);
    else trToken.value = "";
  });
  translateDlg.append(
    h(
      "div",
      { class: "stack" },
      h("h3", { text: "BYOK AI 双语对照翻译" }),
      h("p", { class: "muted tiny", text: "使用你自己的 OpenAI 兼容对话接口逐段翻译本篇；令牌仅存内存，离页自动清除，零内置密钥。" }),
      h("label", { class: "muted tiny", text: "HTTPS API 基础地址" }),
      trBase,
      h("label", { class: "muted tiny", text: "对话模型名称" }),
      trModel,
      h("label", { class: "muted tiny", text: "访问令牌（可选，视供应商而定）" }),
      trToken,
      trStatus,
      h("div", { class: "row" }, trRunBtn, trCancelBtn),
    ),
  );
  const cleanupTranslateOnLeave = (): void => {
    cancelTranslation(false);
    if (translateDlg.open) translateDlg.close();
  };
  ac.signal.addEventListener("abort", cleanupTranslateOnLeave, { once: true });
  window.addEventListener("pagehide", cleanupTranslateOnLeave, { signal: ac.signal });

  const applyTranslatedZh = (list: string[]): void => {
    zhParas.length = 0;
    zhParas.push(...list);
    zhEls.forEach((el) => el.remove());
    zhEls.length = 0;
    showTranslation = true;
    hasZh = true;
    for (let i = 0; i < pEls.length; i++) {
      const pEl = pEls[i];
      const zh = list[i];
      if (!pEl || !zh) continue;
      const zhEl = h("p", { class: "reader-zh", text: zh, attrs: { lang: "zh-CN" } });
      pEl.after(zhEl);
      zhEls.push(zhEl);
    }
    article.paragraphsZh = list;
    if (isImportedArticleId(id)) {
      try { setImported({ ...article, paragraphsZh: list }); } catch { /* ignore quota */ }
    }
    zhButton.textContent = "隐藏译文";
    zhButton.setAttribute("aria-pressed", "true");
  };

  trRunBtn.addEventListener("click", async () => {
    if (translating) return;
    const baseUrl = trBase.value.trim();
    const chatModel = trModel.value.trim();
    const enteredToken = trToken.value.trim();
    const token = enteredToken || readSessionTranslateToken;
    if (!baseUrl || !chatModel) {
      trStatus.textContent = "请填写 HTTPS API 基础地址和对话模型名称。";
      return;
    }
    if (enteredToken) {
      readSessionTranslateToken = enteredToken;
      trToken.placeholder = "已沿用本阅读会话令牌（留空即可继续使用）";
    }
    const mySeq = ++translateSeq;
    const myAc = new AbortController();
    translateAc = myAc;
    const onParentAbort = () => myAc.abort();
    if (ac.signal.aborted) myAc.abort();
    else ac.signal.addEventListener("abort", onParentAbort, { once: true });

    translating = true;
    trRunBtn.disabled = true;
    zhButton.disabled = true;
    trStatus.textContent = "正在连接 AI 翻译…";
    try {
      const cfg = {
        baseUrl,
        chatModel,
        sttModel: savedVoice?.sttModel || "whisper-1",
        ttsModel: savedVoice?.ttsModel || "tts-1",
        voice: savedVoice?.voice || "alloy",
      };
      const client = createVoiceClient(cfg, token);
      saveVoiceConfig(cfg);
      const translated = await translateParagraphsWithByok(
        paras,
        client,
        (done, total) => {
          if (translateSeq !== mySeq || myAc.signal.aborted || !trStatus.isConnected) return;
          trStatus.textContent = `正在翻译第 ${done} / ${total} 段…`;
          zhButton.textContent = `翻译中 ${done}/${total}`;
        },
        myAc.signal,
      );
      if (translateSeq !== mySeq || myAc.signal.aborted || !container.isConnected) return;
      applyTranslatedZh(translated);
      trToken.value = "";
      if (translateDlg.open) translateDlg.close();
    } catch (err) {
      if (translateSeq !== mySeq || myAc.signal.aborted) return;
      trStatus.textContent = err instanceof Error ? err.message : "翻译失败，请检查接口配置。";
      zhButton.textContent = hasZh ? (showTranslation ? "隐藏译文" : "显示译文") : "AI 双语翻译";
    } finally {
      ac.signal.removeEventListener("abort", onParentAbort);
      if (translateSeq === mySeq) {
        if (translateAc === myAc) translateAc = null;
        translating = false;
        trRunBtn.disabled = false;
        zhButton.disabled = false;
      }
    }
  });

  zhButton.addEventListener("click", () => {
    if (!hasZh) {
      trStatus.textContent = "";
      if (typeof translateDlg.showModal === "function") {
        if (!translateDlg.open) translateDlg.showModal();
      } else {
        translateDlg.setAttribute("open", "");
      }
      return;
    }
    showTranslation = !showTranslation;
    for (const el of zhEls) el.hidden = !showTranslation;
    zhButton.textContent = showTranslation ? "隐藏译文" : "显示译文";
    zhButton.setAttribute("aria-pressed", String(showTranslation));
  });

  const readerNote = article.keyWords?.length
    ? "虚线词是本文重点；点任意单词可查释义，少数专名可能未收录。" + (hasZh ? " 可点「显示译文」对照中文。" : " 可点底栏「AI 双语翻译」生成中文对照。")
    : "点英文单词可查释义。" + (hasZh ? " 可点「显示译文」对照中文。" : " 可点底栏「AI 双语翻译」生成中文对照。");
  const lookupInput = h("input", {
    attrs: { id: "reader-lookup", type: "text", lang: "en", required: "", autocomplete: "off", spellcheck: "false", enterkeyhint: "search" },
    on: { input: () => lookupInput.setCustomValidity("") },
  });
  lookupInput.style.flex = "1";
  const lookupButton = h("button", { class: "chip", text: "查词", attrs: { type: "submit" } });
  const lookupForm = h("form", {
    class: "reader-tools row",
    on: { submit: (event) => {
      event.preventDefault();
      const surface = lookupInput.value.trim();
      if (!/^\p{L}+(?:['’\-]\p{L}+)*$/u.test(surface)) {
        lookupInput.setCustomValidity("请输入一个英文单词。");
        lookupInput.reportValidity();
        return;
      }
      const word = resolveWord(surface, ctx.forms, ctx.lookup) ?? normalizeForm(surface);
      open(word, surface, document.activeElement === lookupButton ? lookupButton : lookupInput);
    } },
  }, h("label", { text: "输入英文单词", attrs: { for: lookupInput.id } }), lookupInput, lookupButton);
  // 阅读器底栏：进度 + 字号/行距；像阅读软件一样随时可调，不占正文宽度
  const fill = h("i");
  const pct = h("span", { class: "reader-pct", text: "0%" });
  const typePanel = h("div", { class: "reader-type" });
  const typeRow = (label: string, options: string[], index: number, pick: (i: number) => void): HTMLElement => {
    const row = h("div", { class: "reader-type-row" }, h("span", { class: "muted", text: label }));
    options.forEach((text, i) => {
      const chip = h("button", {
        class: i === index ? "filter-chip active" : "filter-chip",
        text,
        attrs: { type: "button", "aria-pressed": String(i === index) },
        on: {
          click: () => {
            pick(i);
            for (const btn of [...row.querySelectorAll("button")]) {
              const on = btn === chip;
              btn.classList.toggle("active", on);
              btn.setAttribute("aria-pressed", String(on));
            }
          },
        },
      });
      row.append(chip);
    });
    return row;
  };
  // 改字号/行距会把内容重排，按百分比回位，眼睛不用重新找地方
  const reflow = (): void => {
    const keep = pctOf();
    applyPrefs();
    savePrefs(prefs);
    window.scrollTo(0, Math.round((document.documentElement.scrollHeight - window.innerHeight) * (keep / 100)));
  };
  typePanel.append(
    typeRow("字号", ["小", "标准", "大"], prefs.size, (i) => {
      prefs.size = i;
      reflow();
    }),
    typeRow("行距", ["紧", "标准", "松"], prefs.leading, (i) => {
      prefs.leading = i;
      reflow();
    }),
  );
  typePanel.hidden = true;
  const typeBtn = h("button", {
    class: "chip quiet reader-aa",
    text: "Aa",
    attrs: { type: "button", "aria-expanded": "false", "aria-label": "排版设置" },
    on: {
      click: () => {
        typePanel.hidden = !typePanel.hidden;
        typeBtn.setAttribute("aria-expanded", String(!typePanel.hidden));
      },
    },
  });
  const trackEl = h("div", {
    class: "reader-bar-track",
    attrs: { role: "progressbar", "aria-label": "阅读进度", "aria-valuemin": "0", "aria-valuemax": "100", "aria-valuenow": "0" },
  }, fill);

  // 本篇生词本快速收集按钮（一键把未掌握重点词收进今日聊天）
  const vocabListBtn = h("button", {
    class: "chip quiet",
    text: "收生词",
    attrs: { type: "button", title: "把本篇未掌握重点词加入今日聊天" },
    on: {
      click: () => {
        const wordsInArticle = usePrecomputedKeys
          ? article.keyWords!
          : [...new Set(paras.flatMap((p) => annotate(p, ctx.forms, ctx.lookup, ctx.targets).filter((t) => t.target && t.word).map((t) => t.word!)))];
        const wordsByKey = new Map(ctx.words.map((item) => [item.w, item]));
        const inChat = new Set(ctx.state.chat.msgs.map((m) => m.w));
        const batch: typeof ctx.words = [];
        for (const w of wordsInArticle) {
          if (inChat.has(w)) continue;
          const st = Object.hasOwn(ctx.state.words, w) ? ctx.state.words[w] : undefined;
          if (stageOf(st) === "mastered") continue;
          const wObj = wordsByKey.get(w);
          if (wObj) {
            batch.push(wObj);
            if (batch.length >= 6) break;
          }
        }
        const added = enqueueWords(ctx, batch, true);
        vocabListBtn.textContent = added > 0 ? `已收 ${added} 词` : "都已收过";
        vocabListBtn.disabled = true;
      },
    },
  });

  const filterUnmasteredBtn = h("button", {
    class: onlyUnmasteredHighlight ? "filter-chip active" : "filter-chip",
    text: onlyUnmasteredHighlight ? "只标生词：开" : "只标生词：关",
    attrs: { type: "button", "aria-pressed": String(onlyUnmasteredHighlight) },
    on: {
      click: () => {
        onlyUnmasteredHighlight = !onlyUnmasteredHighlight;
        filterUnmasteredBtn.classList.toggle("active", onlyUnmasteredHighlight);
        filterUnmasteredBtn.setAttribute("aria-pressed", String(onlyUnmasteredHighlight));
        filterUnmasteredBtn.textContent = onlyUnmasteredHighlight ? "只标生词：开" : "只标生词：关";
        container.querySelectorAll<HTMLElement>(".w[data-word]").forEach((el) => {
          const w = el.dataset.word;
          if (!w) return;
          const isBase = baseHighlight.has(w);
          const isMastered = stageOf(Object.hasOwn(ctx.state.words, w) ? ctx.state.words[w] : undefined) === "mastered";
          const active = isBase && (!onlyUnmasteredHighlight || !isMastered);
          el.classList.toggle("target", active);
          if (active) {
            el.setAttribute("role", "button");
            el.setAttribute("tabindex", "0");
            el.setAttribute("aria-label", `查看 ${el.textContent ?? w} 释义`);
          } else {
            el.removeAttribute("role");
            el.removeAttribute("tabindex");
            el.removeAttribute("aria-label");
          }
        });
      },
    },
  });
  typePanel.append(h("div", { class: "reader-type-row" }, h("span", { class: "muted", text: "高亮" }), filterUnmasteredBtn));

  const bar = h(
    "div",
    { class: "reader-bar" },
    typePanel,
    h(
      "div",
      { class: "reader-bar-main" },
      trackEl,
      pct,
      zhButton,
      vocabListBtn,
      typeBtn,
    ),
    translateDlg,
  );
  const paint = (): void => {
    const value = pctOf();
    fill.style.width = `${value}%`;
    pct.textContent = `${value}%`;
    trackEl.setAttribute("aria-valuenow", String(value));
  };
  let scrollRafPending = false;
  window.addEventListener(
    "scroll",
    () => {
      if (ac.signal.aborted || scrollRafPending) return;
      scrollRafPending = true;
      requestAnimationFrame(() => {
        scrollRafPending = false;
        if (!ac.signal.aborted) paint();
      });
    },
    { passive: true, signal: ac.signal },
  );
  requestAnimationFrame(() => {
    if (ac.signal.aborted || !container.isConnected) return;
    if (matchParagraph) {
      matchParagraph.focus({ preventScroll: true });
      (matchParagraph.querySelector("mark") ?? matchParagraph).scrollIntoView({ block: "center" });
    } else if (saved > 0) {
      window.scrollTo(0, saved);
    }
    positioned = true;
    paint();
  });

  const body = h(
    "div",
    { class: "reader-page" },
    h(
      "div",
      { class: "reader-head" },
      from === "feed" ? h("h2", { class: "feed-reader-title", text: article.title, attrs: { lang: "en" } }) : null,
      h("div", { class: "reader-kicker", text: articleMeta(article) }),
      h("p", { class: "reader-note", text: `${readerNote} 也可输入单词后按回车查词。` }),
      lookupForm,
    ),
    container,
    bar,
    h(
      "div",
      { class: "reader-foot muted" },
      h("span", { text: [article.author && !article.source.includes(article.author) ? article.author : null, article.source, article.license].filter(Boolean).join(" · ") }),
      from === "feed" ? h("span", { text: "保留原文措辞，整理排版并省略部分媒体或引文。" }) : null,
      /^CC BY-SA (2\.5|3\.0|4\.0)$/.test(article.license) ? h("a", {
        class: "plain", text: "许可条款", attrs: { href: `https://creativecommons.org/licenses/by-sa/${article.license.slice(-3)}/`, target: "_blank", rel: "noreferrer" },
      }) : null,
      article.translation
        ? h("span", {
            class: "reader-translation-note",
            text: `译文：${article.translation.provider} 机器翻译，仅作阅读辅助（${article.translation.retrieved}）`,
          })
        : null,
      safeExternalUrl(article.url)
        ? h("a", { class: "plain", text: "原文链接", attrs: { href: safeExternalUrl(article.url)!, target: "_blank", rel: "noreferrer" } })
        : null,
      from === "read" && isImportedArticleId(id)
        ? (() => {
            let armed = false;
            const del = h("button", {
              class: "plain tiny danger-quiet",
              text: "删除这篇文章",
              attrs: { type: "button" },
              on: {
                click: () => {
                  if (!armed) {
                    armed = true;
                    del.textContent = "再次点击确认删除";
                    return;
                  }
                  if (!removeImported(id)) {
                    del.textContent = "暂时无法删除，请刷新后重试";
                    armed = false;
                    return;
                  }
                  // 先停用保存回调再跳转，防止 route:before 的 savePos() 复活已删除文章的阅读记录
                  positioned = false;
                  ac.abort();
                  delete ctx.state.reads[id];
                  clearProgress(id);
                  removeWordContextsBySource("read", id);
                  ctx.save();
                  location.hash = "#/read";
                },
              },
            });
            return del;
          })()
        : null,
    ),
  );
  return shell({ title: article.title, eyebrow: article.category ?? "阅读", back: returnTo, body, tab: "read", localHref: returnTo, due: dueCount(ctx) });
}

function importer(ctx: Ctx, articleIndex?: ArticleSummary[]): HTMLElement {
  const title = h("input", { attrs: { id: "import-title", type: "text", placeholder: "标题（可选）" } });
  const text = h("textarea", { attrs: { id: "import-body", rows: "12", placeholder: "粘贴英文文章，段落之间空一行；也可直接上传 .txt / .md 文件" } });
  const statsPreview = h("p", { class: "muted tiny", attrs: { role: "status" } });
  const note = h("div", { class: "muted", attrs: { role: "status" } });

  let previewTimer: number | undefined;
  const updatePreview = () => {
    const raw = text.value.trim();
    if (!raw) { statsPreview.textContent = ""; return; }
    const words = raw.split(/\s+/).filter(Boolean).length;
    const sample = raw.length > 50_000 ? raw.slice(0, 50_000) : raw;
    const hits = new Set(annotate(sample, ctx.forms, ctx.lookup, ctx.targets).filter((t) => t.target && t.word).map((t) => t.word!)).size;
    statsPreview.textContent =
      raw.length > 50_000
        ? `约 ${words} 词 · 前 5 万字命中当前词书 ${hits} 个学习词`
        : `约 ${words} 词 · 命中当前词书 ${hits} 个学习词`;
  };
  const schedulePreview = () => {
    if (previewTimer !== undefined) window.clearTimeout(previewTimer);
    previewTimer = window.setTimeout(() => {
      previewTimer = undefined;
      if (text.isConnected) updatePreview();
    }, 250);
  };
  text.addEventListener("input", schedulePreview);
  window.addEventListener(
    "route:before",
    () => {
      if (previewTimer !== undefined) {
        window.clearTimeout(previewTimer);
        previewTimer = undefined;
      }
    },
    { once: true },
  );

  const fileInput = h("input", {
    class: "file-input",
    attrs: { type: "file", accept: ".txt,.md,text/plain,text/markdown" },
    on: {
      change: () => {
        const f = fileInput.files?.[0];
        fileInput.value = "";
        if (!f) return;
        if (f.size > 200_000) {
          note.textContent = "文件超过 200 KB，建议截取章节后导入。";
          return;
        }
        void f.text().then((content) => {
          if (!title.value.trim()) title.value = f.name.replace(/\.(txt|md)$/i, "");
          text.value = content.replace(/\r\n/g, "\n");
          updatePreview();
          note.textContent = `已读入「${f.name}」，确认后点击「保存并阅读」。`;
        });
      },
    },
  });
  const uploadBtn = h("button", {
    class: "chip quiet",
    text: "导入 .txt / .md 文件",
    attrs: { type: "button" },
    on: { click: () => fileInput.click() },
  });

  const save = h("button", {
    class: "chip",
    text: "保存并阅读",
    attrs: { type: "button" },
    on: {
      click: () => {
        const paragraphs = splitLongImportParagraphs(text.value);
        if (paragraphs.length === 0) {
          note.textContent = "先粘贴一段英文。";
          return;
        }
        const cleanTitle = title.value.trim() || "我导入的文章";
        const bodyKey = paragraphs.join("\n");
        const dup = getImportedList().find(
          (item) => item.title.trim() === cleanTitle && item.paragraphs.join("\n") === bodyKey,
        );
        if (dup) {
          note.textContent = "检测到相同内容的已导入文档，已为你直接打开。";
          location.hash = `#/read/${dup.id}`;
          return;
        }
        let article: Article;
        try {
          article = addImported(title.value, paragraphs);
        } catch (err) {
          note.textContent = err instanceof Error ? err.message : "文章保存失败。请检查浏览器的本机存储后重试。";
          return;
        }
        delete ctx.state.reads[article.id];
        writeProgress(article.id, 0);
        ctx.save();
        location.hash = `#/read/${article.id}`;
      },
    },
  });
  const onlineSearchBtn = h("button", { class: "chip", text: "搜索书库", attrs: { type: "button" } }) as HTMLButtonElement;
  const onlineAc = new AbortController();
  let activeReqAc: AbortController | null = null;
  let onlineReqSeq = 0;
  const cancelActiveOnlineRequest = () => {
    onlineReqSeq++;
    activeReqAc?.abort();
    activeReqAc = null;
    if (onlineSearchBtn.isConnected) onlineSearchBtn.disabled = false;
  };
  const startOnlineRequest = (): { seq: number; signal: AbortSignal } => {
    cancelActiveOnlineRequest();
    const seq = onlineReqSeq;
    const child = new AbortController();
    activeReqAc = child;
    const onParentAbort = () => child.abort();
    if (onlineAc.signal.aborted) child.abort();
    else onlineAc.signal.addEventListener("abort", onParentAbort, { once: true });
    child.signal.addEventListener("abort", () => onlineAc.signal.removeEventListener("abort", onParentAbort), { once: true });
    return { seq, signal: child.signal };
  };
  window.addEventListener("route:before", () => {
    onlineReqSeq++;
    activeReqAc?.abort();
    onlineAc.abort();
  }, { once: true });
  const extraHints: OnlineZhHint[] = [];
  const seenHintTitle = new Set<string>();
  const hintSource: readonly (Article | ArticleSummary)[] = articleIndex?.length ? articleIndex : ctx.articles;
  for (const a of hintSource) {
    const enTitle = a.bookTitle || a.title;
    if (!a.bookTitleZh || !enTitle || seenHintTitle.has(enTitle)) continue;
    seenHintTitle.add(enTitle);
    const gid = a.url?.match(/gutenberg\.org\/ebooks\/(\d+)/)?.[1];
    extraHints.push({ titleEn: enTitle, titleZh: a.bookTitleZh, author: a.author, gutenbergId: gid });
  }

  let onlineCat: string = ONLINE_BOOK_CATEGORIES[0];
  let currentBookList: OnlineNovelHit[] = listCuratedOnlineBooks(onlineCat);
  let selectedBook: OnlineNovelHit | null = null;

  const onlineInput = h("input", {
    attrs: {
      type: "search",
      placeholder: "搜中/英文书名或作者（如 傲慢与偏见 / 福尔摩斯 / Dickens）",
      autocomplete: "off",
    },
  }) as HTMLInputElement;
  const onlineStatus = h("p", {
    class: "muted tiny",
    text: "支持中英文混搜公版名著与作者，点击「看目录」可浏览全书章节并按章拉取，进阅读页后可一键 AI 双语翻译。",
    attrs: { role: "status" },
  });
  const catRow = h("div", { class: "row" });
  const onlineResults = h("div", { class: "stack" });

  const renderBookList = (hits: readonly OnlineNovelHit[]) => {
    selectedBook = null;
    onlineResults.replaceChildren();
    if (hits.length === 0) {
      onlineResults.append(h("p", { class: "muted tiny", text: "暂无匹配书目，可尝试输入中文名著、英文书名或作者名。" }));
      return;
    }
    for (const hit of hits) {
      const displayTitle = hit.titleZh ? `${hit.titleZh} · ${hit.title}` : hit.title;
      const meta = [hit.author, hit.source, hit.snippet].filter(Boolean).join(" · ");
      const dirBtn = h("button", {
        class: "chip quiet",
        text: "看目录",
        attrs: { type: "button" },
        on: {
          click: () => {
            void openBookDirectory(hit);
          },
        },
      }) as HTMLButtonElement;
      onlineResults.append(
        h(
          "div",
          { class: "source-row" },
          h(
            "div",
            {},
            h("div", { class: "source-name", text: displayTitle }),
            meta ? h("div", { class: "muted tiny", text: meta }) : null,
          ),
          dirBtn,
        ),
      );
    }
  };

  const openBookDirectory = async (book: OnlineNovelHit) => {
    const { seq, signal } = startOnlineRequest();
    selectedBook = book;
    const label = book.titleZh ? `《${book.titleZh}》（${book.title}）` : `《${book.title}》`;
    onlineStatus.textContent = `正在加载 ${label} 的章节目录…`;
    onlineResults.replaceChildren();
    try {
      const dir = await fetchOnlineBookChapters(book.wikisourceRoot || book.title, signal);
      if (onlineReqSeq !== seq || signal.aborted || !onlineResults.isConnected || selectedBook?.id !== book.id) return;
      const chapters = dir.chapters;
      const suffix = dir.note ? `（${dir.note}）` : "";
      onlineStatus.textContent = `${label} · 共找到 ${chapters.length} 节${suffix}，点选任意章节拉取并阅读：`;
      const backBtn = h("button", {
        class: "chip quiet",
        text: "← 返回书目列表",
        attrs: { type: "button" },
        on: {
          click: () => {
            cancelActiveOnlineRequest();
            onlineStatus.textContent = "已返回双语书目列表，点击任意书目查看章节目录。";
            renderBookList(currentBookList);
          },
        },
      });
      onlineResults.append(h("div", { class: "row" }, backBtn));
      for (const ch of chapters) {
        const pullBtn = h("button", {
          class: "chip quiet",
          text: "拉取本章",
          attrs: { type: "button" },
          on: {
            click: async () => {
              const pullReq = startOnlineRequest();
              pullBtn.disabled = true;
              pullBtn.textContent = "拉取中…";
              onlineStatus.textContent = `正在拉取 ${label} · ${ch.label}…`;
              try {
                const pulled = await fetchOnlineNovelChapter(ch.pageTitle, pullReq.signal);
                if (onlineReqSeq !== pullReq.seq || pullReq.signal.aborted) return;
                const baseSavedTitle = book.titleZh ? `${book.titleZh} · ${ch.label}` : `${book.title} · ${ch.title}`;
                const savedTitle = pulled.truncated ? `${baseSavedTitle.slice(0, 108)}（节选）` : baseSavedTitle.slice(0, 118);
                const article = addImported(savedTitle, pulled.paragraphs);
                delete ctx.state.reads[article.id];
                writeProgress(article.id, 0);
                ctx.save();
                location.hash = `#/read/${article.id}`;
              } catch (err) {
                if (onlineReqSeq !== pullReq.seq || pullReq.signal.aborted || !pullBtn.isConnected) return;
                onlineStatus.textContent = err instanceof Error ? err.message : "拉取章节失败，请尝试其他章节。";
              } finally {
                // 无论失败还是被新章节请求取消，按钮必须恢复可点击，避免永久锁死在「拉取中…」
                if (pullBtn.isConnected) {
                  pullBtn.disabled = false;
                  pullBtn.textContent = "拉取本章";
                }
              }
            },
          },
        }) as HTMLButtonElement;
        onlineResults.append(
          h(
            "div",
            { class: "source-row" },
            h("div", {}, h("div", { class: "source-name", text: ch.label })),
            pullBtn,
          ),
        );
      }
    } catch (err) {
      if (onlineReqSeq !== seq || signal.aborted || !onlineResults.isConnected) return;
      onlineStatus.textContent = err instanceof Error ? err.message : "加载章节目录失败，请稍后重试。";
      renderBookList(currentBookList);
    }
  };

  const renderCategoryChips = () => {
    catRow.replaceChildren(
      ...ONLINE_BOOK_CATEGORIES.map((cat) =>
        h("button", {
          class: `filter-chip${onlineCat === cat && !onlineInput.value.trim() ? " active" : ""}`,
          text: cat,
          attrs: { type: "button" },
          on: {
            click: () => {
              cancelActiveOnlineRequest();
              onlineCat = cat;
              onlineInput.value = "";
              currentBookList = listCuratedOnlineBooks(cat);
              onlineStatus.textContent = `精选双语公版书目 · ${cat}（${currentBookList.length} 本），点击「看目录」按章拉取：`;
              renderCategoryChips();
              renderBookList(currentBookList);
            },
          },
        }),
      ),
    );
  };

  const runOnlineSearch = async (queryText: string) => {
    const q = queryText.trim();
    if (!q) {
      cancelActiveOnlineRequest();
      currentBookList = listCuratedOnlineBooks(onlineCat);
      onlineStatus.textContent = `精选双语公版书目 · ${onlineCat}（${currentBookList.length} 本），点击「看目录」按章拉取：`;
      renderCategoryChips();
      renderBookList(currentBookList);
      return;
    }
    const { seq, signal } = startOnlineRequest();
    onlineInput.value = q;
    onlineSearchBtn.disabled = true;
    onlineStatus.textContent = `正在中英双语检索「${q}」…`;
    onlineResults.replaceChildren();
    renderCategoryChips();
    try {
      const hits = await searchOnlineNovels(q, signal, extraHints);
      if (onlineReqSeq !== seq || signal.aborted || !onlineResults.isConnected) return;
      currentBookList = hits;
      if (hits.length === 0) {
        onlineStatus.textContent = "未找到匹配的公版书目，建议换中文名著名、英文书名或作者名重试。";
        renderBookList([]);
        return;
      }
      onlineStatus.textContent = `找到 ${hits.length} 本公版书目（配中英双语标题），点「看目录」选章拉取：`;
      renderBookList(hits);
    } catch (err) {
      if (onlineReqSeq !== seq || signal.aborted || !onlineStatus.isConnected) return;
      onlineStatus.textContent = err instanceof Error ? err.message : "搜索失败，请检查网络连接。";
    } finally {
      if (onlineReqSeq === seq && onlineSearchBtn.isConnected) onlineSearchBtn.disabled = false;
    }
  };
  onlineSearchBtn.addEventListener("click", () => void runOnlineSearch(onlineInput.value));
  onlineInput.addEventListener("keydown", (e) => {
    if (e.key === "Enter") {
      e.preventDefault();
      void runOnlineSearch(onlineInput.value);
    }
  });
  const quickKeywords = ["傲慢与偏见", "福尔摩斯", "爱丽丝", "狄更斯", "王尔德", "阿加莎"];
  renderCategoryChips();
  renderBookList(currentBookList);
  const onlineCard = h(
    "div",
    { class: "card stack" },
    h("h2", { text: "在线公版双语书库（书目与分章拉取）" }),
    h("div", { class: "row" }, onlineInput, onlineSearchBtn),
    h(
      "div",
      { class: "row" },
      ...quickKeywords.map((kw) =>
        h("button", { class: "filter-chip", text: kw, attrs: { type: "button" }, on: { click: () => void runOnlineSearch(kw) } }),
      ),
    ),
    catRow,
    onlineStatus,
    onlineResults,
  );

  return shell({
    title: "导入与在线书库",
    body: h(
      "div",
      { class: "stack" },
      onlineCard,
      h(
        "div",
        { class: "card stack" },
        h("h2", { text: "本地导入英文材料" }),
        h("label", { class: "muted tiny", text: "文章标题", attrs: { for: "import-title" } }),
        title,
        h("label", { class: "muted tiny", text: "英文正文", attrs: { for: "import-body" } }),
        text,
        statsPreview,
        note,
        h("div", { class: "row" }, save, uploadBtn, fileInput),
      ),
      h("p", { class: "muted", text: "在线拉取与本地导入的文章都只保存在这台设备上（最多 30 篇，单篇上限 5 万字），随时可在文章底部删除。" }),
    ),
    tab: "read",
    localHref: "#/read/import",
    due: dueCount(ctx),
  });
}

function bookKeyOf(article: Article | ArticleSummary): string {
  if (article.bookKey) return article.bookKey;
  if (isImportedArticleId(article.id)) return `own:${article.id}`;
  const m = /ebooks\/(\d+)/.exec(article.url ?? "");
  return m ? `pg${m[1]}` : `id:${article.id}`;
}

function bookTitleOf(article: Article | ArticleSummary): string {
  if (article.bookTitle) return article.bookTitle;
  return article.title.split(" · ")[0]!.replace(/\s*·\s*选段\s*\d+$/u, "").trim() || article.title;
}

function chapterShortLabel(article: Article | ArticleSummary, idx: number): string {
  const bt = bookTitleOf(article);
  const raw = article.title.trim();
  if (raw.startsWith(bt) && raw.length > bt.length) {
    const rest = raw.slice(bt.length).trim().replace(/^[·\-]\s*/, "").trim();
    if (rest) return rest;
  }
  return idx === 0 ? "开篇选段" : `选段 ${idx + 1}`;
}

interface WebBookGroup {
  bookKey: string;
  bookTitle: string;
  bookTitleZh: string;
  author: string;
  category: string;
  era: string;
  level: string;
  chapters: Array<Article | ArticleSummary>;
  totalWords: number;
  avgWords: number;
  translatedCount: number;
  readingCount: number;
  completedCount: number;
  nextChapterId: string;
  fitScore: number;
  statusBucket: number;
}

function renderBookDirectory(ctx: Ctx, chapters: Array<Article | ArticleSummary>, progress: Record<string, number>): HTMLElement {
  const first = chapters[0]!;
  const bookTitle = bookTitleOf(first);
  const titleZh = first.bookTitleZh || bookTitle;
  const totalWords = chapters.reduce((n, ch) => n + wordCount(ch), 0);
  const readingCount = chapters.filter((ch) => shelfGroup(progress[ch.id]) === 0).length;
  const completedCount = chapters.filter((ch) => shelfGroup(progress[ch.id]) === 2).length;
  let nextIdx = chapters.findIndex((ch) => shelfGroup(progress[ch.id]) === 0);
  if (nextIdx < 0) nextIdx = chapters.findIndex((ch) => shelfGroup(progress[ch.id]) === 1);
  if (nextIdx < 0) nextIdx = 0;
  const nextCh = chapters[nextIdx]!;
  const ctaText = completedCount >= chapters.length
    ? "从第 1 节重读"
    : readingCount > 0 || completedCount > 0
      ? `继续阅读 · 第 ${nextIdx + 1} 节`
      : "从第 1 节开始阅读";

  const hero = h(
    "div",
    { class: "card book-dir-hero" },
    h(
      "div",
      { class: "book-dir-top" },
      bookCover(first),
      h(
        "div",
        { class: "book-dir-info" },
        h("h2", { class: "book-dir-zh", text: titleZh }),
        first.bookTitleZh && bookTitle ? h("p", { class: "muted book-dir-en", text: bookTitle }) : null,
        first.author ? h("p", { class: "muted tiny", text: `作者：${first.author}` }) : null,
        h("p", { class: "muted tiny", text: `${first.era ?? "经典"} · ${first.category ?? ""} · 共 ${chapters.length} 节 · 约 ${totalWords} 词 · 已完成 ${completedCount}/${chapters.length}` }),
      ),
    ),
    h("a", {
      class: "chip book-dir-cta",
      text: ctaText,
      attrs: { href: `#/read/${nextCh.id}` },
    }),
  );

  const chapterList = h(
    "div",
    { class: "stack book-dir-list" },
    ...chapters.map((ch, idx) => {
      const pct = progress[ch.id];
      const grp = shelfGroup(pct);
      const stateText = grp === 2 ? "已读完" : grp === 0 ? `${pct}%` : "未读";
      const hasTr = ("hasTranslation" in ch && ch.hasTranslation) || Boolean(ch.paragraphsZh?.length);
      return h(
        "a",
        { class: "card book-dir-item", attrs: { href: `#/read/${ch.id}` } },
        h(
          "div",
          { class: "book-dir-item-body" },
          h("strong", { text: `第 ${idx + 1} 节 · ${chapterShortLabel(ch, idx)}` }),
          h("span", { class: "muted tiny", text: `${wordCount(ch)} 词 · ${ch.level ?? ""}${hasTr ? " · 含中译" : ""}` }),
        ),
        h("span", { class: `book-dir-status s-${grp}`, text: stateText }),
      );
    }),
  );

  return shell({
    title: titleZh,
    eyebrow: `本书目录 · ${chapters.length} 节`,
    back: "#/read",
    body: h("div", { class: "page stack" }, hero, chapterList),
    tab: "read",
    localHref: `#/read/book:${bookKeyOf(first)}`,
    due: dueCount(ctx),
  });
}

export function renderRead(ctx: Ctx, param?: string, articleIndex?: ArticleSummary[]): HTMLElement {
  if (param === "import") return importer(ctx, articleIndex);
  const imported = getImportedList();
  const catalog: Array<Article | ArticleSummary> = articleIndex?.length ? articleIndex : ctx.articles;
  const all: Array<Article | ArticleSummary> = imported.length ? [...imported, ...catalog] : catalog;
  const progress = readProgress();
  let missingNotice: string | null = null;
  if (param?.startsWith("book:")) {
    const key = param.slice(5);
    const chapters = all.filter((a) => bookKeyOf(a) === key);
    if (chapters.length) return renderBookDirectory(ctx, chapters, progress);
    missingNotice = `未找到该书目，已回到书架。`;
  } else if (param) {
    const full = [...imported, ...ctx.articles].find((a) => a.id === param);
    if (full) {
      const bk = bookKeyOf(full);
      const siblings = !isImportedArticleId(full.id) ? all.filter((a) => bookKeyOf(a) === bk).length : 0;
      const returnTo = siblings > 1 ? `#/read/book:${bk}` : "#/read";
      return reader(ctx, full, "read", returnTo);
    }
    missingNotice = `未找到编号为「${param}」的文章，已回到书架。`;
  }

  if (activeFilter !== ALL && activeFilter !== OWN && !all.some((a) => a.category === activeFilter)) activeFilter = ALL;
  if (activeFilter === OWN && imported.length === 0) activeFilter = ALL;
  const categories = new Map<string, number>();
  for (const article of catalog) {
    if (article.category) categories.set(article.category, (categories.get(article.category) ?? 0) + 1);
  }

  const tabs = h("div", { class: "shelf-tabs", attrs: { role: "tablist", "aria-label": "文章分类" } });
  const tabButtons: HTMLButtonElement[] = [];
  const addTab = (name: string, count: number) => {
    const active = activeFilter === name;
    const button = h(
      "button",
      {
        class: "filter-chip" + (active ? " active" : ""),
        attrs: { type: "button", role: "tab", "aria-selected": String(active) },
        on: {
          click: () => {
            if (activeFilter === name) return;
            activeFilter = name;
            shelfPage = 1;
            syncFilterControls();
            paint();
            window.scrollTo({ top: 0 });
          },
        },
      },
      h("span", { text: name }),
      h("small", { text: String(count) }),
    );
    tabButtons.push(button);
    tabs.append(button);
  };
  addTab(ALL, all.length);
  if (imported.length) addTab(OWN, imported.length);
  // 分类按篇数从多到少，常用分类不用横滑才找得到
  for (const [name, count] of [...categories.entries()].sort((a, b) => b[1] - a[1])) addTab(name, count);

  const last = lastReadId();
  const resume = last ? all.find((article) => article.id === last) : null;
  const list = h("div", { class: "page shelf-page" });

  const search = h("input", {
    attrs: {
      type: "search",
      placeholder: "搜中文/英文书名、作者、题材",
      "aria-label": "搜索文章",
      enterkeyhint: "search",
      autocomplete: "off",
    },
  });
  search.value = shelfQuery;
  let searchTimer: number | undefined;
  search.addEventListener("input", () => {
    shelfQuery = search.value;
    shelfPage = 1;
    syncFilterControls();
    window.clearTimeout(searchTimer);
    searchTimer = window.setTimeout(() => { if (grid.isConnected) paint(); }, 150);
  });
  if (missingNotice) list.append(h("p", { class: "muted tiny", text: missingNotice, attrs: { role: "status" } }));
  list.append(h("label", { class: "shelf-search" }, h("i", { attrs: { "aria-hidden": "true" } }), search));

  if (resume && (progress[resume.id] ?? 0) > 0) {
    const pct = progress[resume.id];
    list.append(
      h(
        "a",
        { class: "card resume-card", attrs: { href: `#/read/${resume.id}`, "aria-label": `继续阅读 ${resume.title}` } },
        bookCover(resume),
        h(
          "div",
          { class: "resume-body" },
          h("div", { class: "article-kicker", text: pct >= 97 ? "读完了，再看一遍" : "接着读 · 上次读到" }),
          h("h3", { text: resume.title }),
          h(
            "div",
            { class: "article-progress", attrs: { role: "progressbar", "aria-valuenow": String(pct), "aria-valuemin": "0", "aria-valuemax": "100" } },
            h("i", { attrs: { style: `width:${pct}%` } }),
          ),
          h("p", { class: "muted", text: `${pct}% · ${articleStats(resume)}` }),
        ),
      ),
    );
  }

  const eraBar = h("div", { class: "shelf-tabs shelf-era-bar", attrs: { role: "group", "aria-label": "时代风格与多维筛选" } });
  const totalBookCount = new Set(all.map(bookKeyOf)).size;
  const modernCount = catalog.filter((a) => a.era === "现代").length;
  const classicCount = catalog.length - modernCount;
  const modernBookCount = new Set(catalog.filter((a) => a.era === "现代").map(bookKeyOf)).size;
  const classicBookCount = new Set(catalog.filter((a) => a.era !== "现代").map(bookKeyOf)).size;

  const groupToggleBtn = h("button", {
    class: "filter-chip",
    attrs: { type: "button", "aria-pressed": String(shelfGroupByBook) },
    on: {
      click: () => {
        shelfGroupByBook = !shelfGroupByBook;
        shelfPage = 1;
        syncFilterControls();
        paint();
      },
    },
  });
  eraBar.append(groupToggleBtn);

  const filterDrawer = h("div", { class: "card shelf-filter-panel" });
  filterDrawer.hidden = !filterDrawerOpen;

  const activeFilterCount = (): number => {
    let n = 0;
    if (activeEra !== "all") n++;
    if (activeFilter !== ALL) n++;
    if (activeLevel !== ALL) n++;
    if (activeLength !== "all") n++;
    if (activeStatus !== "all") n++;
    if (onlyTranslated) n++;
    if (shelfSort !== "modern") n++;
    return n;
  };

  const resetAllFilters = (): void => {
    activeFilter = ALL;
    activeEra = "all";
    activeLevel = ALL;
    activeLength = "all";
    activeStatus = "all";
    onlyTranslated = false;
    shelfSort = "modern";
    shelfQuery = "";
    search.value = "";
    shelfPage = 1;
    syncFilterControls();
    paint();
  };

  const eraDefs: Array<[EraFilter, string, number]> = [
    ["all", "全部", all.length],
    ["现代", "现代故事", modernCount],
    ["经典", "经典名著", classicCount],
  ];
  const eraBtns = eraDefs.map(([key, label, cnt]) => {
    const btn = h(
      "button",
      {
        class: "filter-chip",
        attrs: { type: "button", "aria-pressed": String(activeEra === key) },
        on: {
          click: () => {
            activeEra = key;
            shelfPage = 1;
            syncFilterControls();
            paint();
          },
        },
      },
      h("span", { text: label }),
      h("small", { text: String(cnt) }),
    );
    eraBar.append(btn);
    return { key, btn };
  });

  const drawerToggleBtn = h("button", {
    class: "filter-chip",
    attrs: { type: "button", "aria-expanded": String(filterDrawerOpen) },
    on: {
      click: () => {
        filterDrawerOpen = !filterDrawerOpen;
        filterDrawer.hidden = !filterDrawerOpen;
        syncFilterControls();
      },
    },
  });
  const fitQuickBtn = h("button", {
    class: "filter-chip",
    text: "最适合我",
    attrs: { type: "button", "aria-pressed": String(shelfSort === "fit") },
    on: {
      click: () => {
        shelfSort = shelfSort === "fit" ? "modern" : "fit";
        shelfPage = 1;
        syncFilterControls();
        paint();
      },
    },
  });
  eraBar.append(drawerToggleBtn, fitQuickBtn);

  const makeRow = (label: string, items: Array<{ label: string; isActive: () => boolean; onClick: () => void }>) => {
    const row = h("div", { class: "shelf-filter-group" });
    row.append(h("span", { class: "muted tiny", text: label }));
    const chips = h("div", { class: "shelf-filter-chips" });
    const btns = items.map((it) => {
      const b = h("button", {
        class: "filter-chip",
        text: it.label,
        attrs: { type: "button" },
        on: {
          click: () => {
            it.onClick();
            shelfPage = 1;
            syncFilterControls();
            paint();
          },
        },
      });
      chips.append(b);
      return { b, isActive: it.isActive };
    });
    row.append(chips);
    filterDrawer.append(row);
    return btns;
  };

  const drawerButtons = [
    ...makeRow("难度与译文", [
      ...[ALL, "轻松", "适中", "挑战"].map((lvl) => ({
        label: lvl,
        isActive: () => activeLevel === lvl,
        onClick: () => { activeLevel = lvl; },
      })),
      {
        label: "仅有中译",
        isActive: () => onlyTranslated,
        onClick: () => { onlyTranslated = !onlyTranslated; },
      },
    ]),
    ...makeRow("篇幅", [
      { label: "全部", isActive: () => activeLength === "all", onClick: () => { activeLength = "all"; } },
      { label: "短篇 <550词", isActive: () => activeLength === "short", onClick: () => { activeLength = "short"; } },
      { label: "中篇 550-750词", isActive: () => activeLength === "medium", onClick: () => { activeLength = "medium"; } },
      { label: "长篇 >750词", isActive: () => activeLength === "long", onClick: () => { activeLength = "long"; } },
    ]),
    ...makeRow("阅读状态", [
      { label: "全部", isActive: () => activeStatus === "all", onClick: () => { activeStatus = "all"; } },
      { label: "未读", isActive: () => activeStatus === "unread", onClick: () => { activeStatus = "unread"; } },
      { label: "在读", isActive: () => activeStatus === "reading", onClick: () => { activeStatus = "reading"; } },
      { label: "已读完", isActive: () => activeStatus === "done", onClick: () => { activeStatus = "done"; } },
    ]),
    ...makeRow("排序", (Object.keys(SORT_LABELS) as ShelfSortMode[]).map((mode) => ({
      label: SORT_LABELS[mode],
      isActive: () => shelfSort === mode,
      onClick: () => { shelfSort = mode; },
    }))),
  ];

  list.append(eraBar, tabs, filterDrawer);

  const count = h("span", { class: "shelf-count" });
  const resetBtn = h("button", {
    class: "plain tiny",
    text: "重置筛选",
    attrs: { type: "button" },
    on: { click: resetAllFilters },
  });
  const grid = h("div", { class: "shelf-grid" });
  const empty = h("p", { class: "muted empty-note", text: "没有符合当前筛选条件的文章，点击「重置筛选」即可查看全部。", attrs: { role: "status" } });
  const sentinel = h("div", { class: "shelf-sentinel", attrs: { "aria-hidden": "true" } });
  const more = h("button", { class: "chip quiet shelf-more", attrs: { type: "button" } });
  list.append(h("div", { class: "shelf-section" }, count, resetBtn), grid, empty, sentinel, more);

  function syncFilterControls(): void {
    groupToggleBtn.textContent = shelfGroupByBook ? "按书聚合" : "按节平铺";
    groupToggleBtn.classList.toggle("active", shelfGroupByBook);
    groupToggleBtn.setAttribute("aria-pressed", String(shelfGroupByBook));
    for (const { key, btn } of eraBtns) {
      const on = activeEra === key;
      btn.classList.toggle("active", on);
      btn.setAttribute("aria-pressed", String(on));
      const small = btn.querySelector("small");
      if (small) {
        if (key === "all") small.textContent = String(shelfGroupByBook ? totalBookCount : all.length);
        else if (key === "现代") small.textContent = String(shelfGroupByBook ? modernBookCount : modernCount);
        else small.textContent = String(shelfGroupByBook ? classicBookCount : classicCount);
      }
    }
    const n = activeFilterCount();
    drawerToggleBtn.textContent = n > 0 ? (filterDrawerOpen ? `收起筛选 · ${n}` : `筛选与排序 · ${n}`) : (filterDrawerOpen ? "收起筛选" : "筛选与排序");
    drawerToggleBtn.classList.toggle("active", filterDrawerOpen);
    drawerToggleBtn.setAttribute("aria-expanded", String(filterDrawerOpen));
    fitQuickBtn.classList.toggle("active", shelfSort === "fit");
    fitQuickBtn.setAttribute("aria-pressed", String(shelfSort === "fit"));
    for (const item of drawerButtons) {
      const on = item.isActive();
      item.b.classList.toggle("active", on);
      item.b.setAttribute("aria-pressed", String(on));
    }
    // 随时代与聚合模式动态刷新分类计数
    const eraPool = all.filter((a) => {
      if (activeEra === "现代") return a.era === "现代";
      if (activeEra === "经典") return a.era !== "现代" && !isImportedArticleId(a.id);
      return true;
    });
    const catCounts = new Map<string, number>();
    if (shelfGroupByBook) {
      const catBooks = new Map<string, Set<string>>();
      const allBooks = new Set<string>();
      for (const a of eraPool) {
        const bk = bookKeyOf(a);
        allBooks.add(bk);
        if (a.category) {
          let set = catBooks.get(a.category);
          if (!set) { set = new Set(); catBooks.set(a.category, set); }
          set.add(bk);
        }
      }
      catCounts.set(ALL, allBooks.size);
      for (const [k, s] of catBooks) catCounts.set(k, s.size);
    } else {
      catCounts.set(ALL, eraPool.length);
      for (const a of eraPool) {
        if (a.category) catCounts.set(a.category, (catCounts.get(a.category) ?? 0) + 1);
      }
    }
    tabButtons.forEach((other, i) => {
      const name = i === 0 ? ALL : (other.querySelector("span")?.textContent ?? "");
      const on = activeFilter === name;
      other.classList.toggle("active", on);
      other.setAttribute("aria-selected", String(on));
      const small = other.querySelector("small");
      if (small) {
        small.textContent = String(catCounts.get(name) ?? 0);
      }
    });
    resetBtn.hidden = n === 0 && !shelfQuery.trim();
  }

  function hasTrans(article: Article | ArticleSummary): boolean {
    if ("hasTranslation" in article && typeof article.hasTranslation === "boolean") return article.hasTranslation;
    return Boolean(article.paragraphsZh?.length);
  }

  const originalIndex = new Map<string, number>();
  all.forEach((a, i) => originalIndex.set(a.id, i));

  let currentSorted: Array<Article | ArticleSummary> = [];
  let currentBooks: WebBookGroup[] = [];
  let renderedCount = 0;

  function renderMoreSlice(): void {
    const totalLen = shelfGroupByBook ? currentBooks.length : currentSorted.length;
    const targetCount = Math.min(totalLen, shelfPage * SHELF_PAGE);
    if (targetCount > renderedCount) {
      const frag = document.createDocumentFragment();
      if (shelfGroupByBook) {
        for (let i = renderedCount; i < targetCount; i++) {
          frag.append(shelfBookGroupCard(currentBooks[i]!));
        }
      } else {
        for (let i = renderedCount; i < targetCount; i++) {
          const art = currentSorted[i]!;
          frag.append(shelfBook(ctx, art, progress[art.id]));
        }
      }
      grid.append(frag);
      renderedCount = targetCount;
    }
    const left = totalLen - renderedCount;
    more.hidden = left <= 0;
    more.textContent = `加载更多（已显示 ${renderedCount} / ${totalLen}）`;
  }

  const fullBookMap = new Map<string, Array<Article | ArticleSummary>>();
  for (const a of all) {
    const bk = bookKeyOf(a);
    let arr = fullBookMap.get(bk);
    if (!arr) { arr = []; fullBookMap.set(bk, arr); }
    arr.push(a);
  }

  function buildBookGroups(pool: Array<Article | ArticleSummary>): WebBookGroup[] {
    const map = new Map<string, Array<Article | ArticleSummary>>();
    for (const art of pool) {
      const k = bookKeyOf(art);
      let arr = map.get(k);
      if (!arr) { arr = []; map.set(k, arr); }
      arr.push(art);
    }
    const groups: WebBookGroup[] = [];
    for (const [key, matchedList] of map) {
      const list = [...(fullBookMap.get(key) ?? matchedList)];
      list.sort((a, b) => (originalIndex.get(a.id) ?? 0) - (originalIndex.get(b.id) ?? 0));
      const first = list[0]!;
      let totalWords = 0;
      let translatedCount = 0;
      let readingCount = 0;
      let completedCount = 0;
      let maxFit = 0;
      let firstReading: string | undefined;
      let firstUnread: string | undefined;
      for (const ch of list) {
        totalWords += wordCount(ch);
        if (hasTrans(ch)) translatedCount++;
        const grp = shelfGroup(progress[ch.id]);
        if (grp === 2) completedCount++;
        else if (grp === 0) { readingCount++; firstReading ??= ch.id; }
        else { firstUnread ??= ch.id; }
      }
      for (const ch of matchedList) {
        const sc = fitScore(ctx, ch).score;
        if (sc > maxFit) maxFit = sc;
      }
      const statusBucket = readingCount > 0 || (completedCount > 0 && completedCount < list.length)
        ? 0
        : completedCount >= list.length
          ? 2
          : 1;
      groups.push({
        bookKey: key,
        bookTitle: bookTitleOf(first),
        bookTitleZh: first.bookTitleZh || bookTitleOf(first),
        author: first.author ?? "",
        category: first.category ?? "",
        era: first.era ?? "经典",
        level: first.level ?? "",
        chapters: list,
        totalWords,
        avgWords: Math.round(totalWords / Math.max(1, list.length)),
        translatedCount,
        readingCount,
        completedCount,
        nextChapterId: firstReading ?? firstUnread ?? first.id,
        fitScore: maxFit,
        statusBucket,
      });
    }
    if (shelfSort === "fit") {
      groups.sort((a, b) => b.fitScore - a.fitScore || a.statusBucket - b.statusBucket || (a.era === "现代" ? 0 : 1) - (b.era === "现代" ? 0 : 1));
    } else if (shelfSort === "reading") {
      groups.sort((a, b) => a.statusBucket - b.statusBucket || (a.era === "现代" ? 0 : 1) - (b.era === "现代" ? 0 : 1));
    } else if (shelfSort === "level_asc") {
      groups.sort((a, b) => (LEVEL_RANK[a.level] ?? 3) - (LEVEL_RANK[b.level] ?? 3) || (a.era === "现代" ? 0 : 1) - (b.era === "现代" ? 0 : 1) || a.avgWords - b.avgWords);
    } else if (shelfSort === "len_asc") {
      groups.sort((a, b) => a.avgWords - b.avgWords || (a.era === "现代" ? 0 : 1) - (b.era === "现代" ? 0 : 1));
    } else {
      groups.sort((a, b) => a.statusBucket - b.statusBucket || (a.era === "现代" ? 0 : 1) - (b.era === "现代" ? 0 : 1) || a.bookTitle.localeCompare(b.bookTitle));
    }
    return groups;
  }

  function paint(): void {
    const pool = all.filter((article) => {
      if (activeFilter !== ALL && article.category !== activeFilter) return false;
      if (activeEra === "现代" && article.era !== "现代") return false;
      if (activeEra === "经典" && (article.era === "现代" || isImportedArticleId(article.id))) return false;
      if (activeLevel !== ALL && article.level !== activeLevel) return false;
      const wc = wordCount(article);
      if (activeLength === "short" && wc >= 550) return false;
      if (activeLength === "medium" && (wc < 550 || wc > 750)) return false;
      if (activeLength === "long" && wc <= 750) return false;
      if (onlyTranslated && !hasTrans(article)) return false;
      if (activeStatus !== "all") {
        const g = shelfGroup(progress[article.id]);
        if (activeStatus === "unread" && g !== 1) return false;
        if (activeStatus === "reading" && g !== 0) return false;
        if (activeStatus === "done" && g !== 2) return false;
      }
      return matchesQuery(article, shelfQuery);
    });

    if (shelfSort === "fit") {
      const scoreMap = new Map<string, number>();
      for (const a of pool) scoreMap.set(a.id, fitScore(ctx, a).score);
      currentSorted = [...pool].sort(
        (x, y) =>
          (scoreMap.get(y.id) ?? 0) - (scoreMap.get(x.id) ?? 0) ||
          shelfGroup(progress[x.id]) - shelfGroup(progress[y.id]) ||
          (x.era === "现代" ? 0 : 1) - (y.era === "现代" ? 0 : 1),
      );
    } else if (shelfSort === "reading") {
      currentSorted = [...pool].sort((x, y) => shelfGroup(progress[x.id]) - shelfGroup(progress[y.id]));
    } else if (shelfSort === "level_asc") {
      currentSorted = [...pool].sort(
        (x, y) =>
          (LEVEL_RANK[x.level ?? ""] ?? 3) - (LEVEL_RANK[y.level ?? ""] ?? 3) ||
          (x.era === "现代" ? 0 : 1) - (y.era === "现代" ? 0 : 1) ||
          wordCount(x) - wordCount(y),
      );
    } else if (shelfSort === "len_asc") {
      currentSorted = [...pool].sort(
        (x, y) => wordCount(x) - wordCount(y) || (x.era === "现代" ? 0 : 1) - (y.era === "现代" ? 0 : 1),
      );
    } else {
      currentSorted = [...pool].sort(
        (x, y) =>
          shelfGroup(progress[x.id]) - shelfGroup(progress[y.id]) ||
          (x.era === "现代" ? 0 : 1) - (y.era === "现代" ? 0 : 1),
      );
    }
    currentBooks = shelfGroupByBook ? buildBookGroups(pool) : [];

    const totalLen = shelfGroupByBook ? currentBooks.length : currentSorted.length;
    const pages = Math.max(1, Math.ceil(totalLen / SHELF_PAGE));
    if (shelfPage > pages) shelfPage = pages;
    grid.replaceChildren();
    renderedCount = 0;
    grid.hidden = totalLen === 0;
    empty.hidden = totalLen > 0;
    const query = shelfQuery.trim();
    const labelHead = query ? `搜索「${query}」` : activeFilter === ALL ? "全部" : activeFilter;
    count.textContent = shelfGroupByBook
      ? `${labelHead} · ${currentBooks.length} / ${totalBookCount} 本（${pool.length} 节）· ${SORT_LABELS[shelfSort]}`
      : `${labelHead} · ${currentSorted.length} / ${all.length} 节 · ${SORT_LABELS[shelfSort]}`;
    renderMoreSlice();
  }

  const ac = new AbortController();
  const maybeMore = (): void => {
    if (more.hidden || ac.signal.aborted) return;
    if (sentinel.getBoundingClientRect().top > window.innerHeight + 400) return;
    shelfPage += 1;
    renderMoreSlice();
  };
  window.addEventListener("scroll", maybeMore, { passive: true, signal: ac.signal });
  window.addEventListener("route:before", () => { window.clearTimeout(searchTimer); ac.abort(); }, { signal: ac.signal });
  more.addEventListener("click", () => {
    if (more.hidden || ac.signal.aborted) return;
    shelfPage += 1;
    renderMoreSlice();
  });

  shelfPage = 1;
  syncFilterControls();
  paint();
  return shell({
    title: "书架",
    eyebrow: "阅读空间",
    body: list,
    tab: "read",
    localHref: "#/read",
    due: dueCount(ctx),
  });
}

const COVER_BASE = `${import.meta.env.BASE_URL}art/covers/`;

function bookCover(article: Article | ArticleSummary): HTMLElement {
  const letter = (article.title.match(/[A-Za-z\u4e00-\u9fa5]/)?.[0] ?? "R").toUpperCase();
  const makeFallback = () => [
    h("span", { text: letter }),
    h("i", { text: article.category ?? "READ" }),
  ];
  const file = articleCoverFile(article.url);
  if (!file) {
    return h("div", { class: "book-cover", attrs: { "aria-hidden": "true" } }, ...makeFallback());
  }
  const box = h("div", { class: "book-cover has-image", attrs: { "aria-hidden": "true" } });
  const img = h("img", {
    class: "book-cover-img",
    attrs: { src: `${COVER_BASE}${file}`, alt: "", loading: "lazy", decoding: "async" },
    on: {
      error: () => {
        box.classList.remove("has-image");
        img.remove();
        box.prepend(...makeFallback());
      },
    },
  });
  box.append(img);
  return box;
}

function shelfGroup(pct?: number): number {
  if (typeof pct !== "number" || pct <= 0) return 1;
  return pct >= 97 ? 2 : 0;
}

function shelfBookGroupCard(group: WebBookGroup): HTMLElement {
  const first = group.chapters[0]!;
  const isSingleOwn = group.chapters.length === 1 && isImportedArticleId(first.id);
  const href = isSingleOwn ? `#/read/${first.id}` : `#/read/book:${group.bookKey}`;
  const cover = bookCover(first);
  if (group.era === "现代") cover.append(h("em", { class: "book-badge era", text: "现代" }));
  cover.append(h("em", { class: "book-badge count", text: `${group.chapters.length}节` }));
  const progressText = group.completedCount >= group.chapters.length
    ? "已读完"
    : group.readingCount > 0 || group.completedCount > 0
      ? `已读 ${group.completedCount}/${group.chapters.length} 节`
      : `${group.chapters.length} 节 · ${group.level}`;
  return h(
    "a",
    {
      class: "shelf-book",
      attrs: { href, "aria-label": `${group.bookTitleZh}（${group.bookTitle}），共 ${group.chapters.length} 节` },
    },
    cover,
    h("h3", { class: "shelf-title", text: group.bookTitleZh }),
    group.bookTitleZh !== group.bookTitle ? h("p", { class: "shelf-subtitle", text: group.bookTitle }) : null,
    h("p", { class: "shelf-meta", text: progressText }),
  );
}

function shelfBook(ctx: Ctx, article: Article | ArticleSummary, pct?: number): HTMLElement {
  const group = shelfGroup(pct);
  const state = group === 2 ? "读完" : group === 0 ? `${pct}%` : "未读";
  const fit = fitScore(ctx, article);
  const fitTag = fit.due > 0 ? ` · ${fit.due} 到期` : fit.unseen > 0 ? ` · ${fit.unseen} 生词` : "";
  const titleZh = article.bookTitleZh || article.title;
  return h(
    "a",
    {
      class: "shelf-book",
      attrs: { href: `#/read/${article.id}`, "aria-label": `阅读 ${titleZh}，${wordCount(article)} 词，${state}` },
    },
    bookCover(article),
    h("h3", { class: "shelf-title", text: titleZh }),
    article.bookTitleZh ? h("p", { class: "shelf-subtitle", text: chapterShortLabel(article, 0) }) : null,
    h("p", { class: "shelf-meta", text: `${wordCount(article)} 词 · ${state}${fitTag}` }),
  );
}

function matchesQuery(article: Article | ArticleSummary, query: string): boolean {
  const needle = query.trim().toLowerCase();
  if (!needle) return true;
  return [article.title, article.bookTitle, article.bookTitleZh, article.author, article.category, article.era, article.level].some(
    (value) => typeof value === "string" && value.toLowerCase().includes(needle),
  );
}
