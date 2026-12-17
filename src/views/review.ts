import { h } from "../core/dom";
import type { Ctx } from "../app";
import { buildClozeFromContext, contextHref, getWordContexts, scoreClozeAnswer } from "../core/contexts";
import { isCrossTabStale } from "../core/cross-tab";
import {
  answerReview,
  dueCount,
  formatDue,
  mistakeWords,
  nextDueAt,
  pendingChatWords,
  rateReview,
  recentWords,
  requeuePosition,
  REVIEW_BATCH,
  reviewQueueForMode,
  type ReviewMode,
  type ReviewScope,
} from "../core/review";
import { describeProgress, isTouched, progressStats } from "../core/progress";
import { feedbackText } from "../core/session";
import { isLeech, previewRatingDue, type RecallRating } from "../core/srs";
import { STORAGE_KEYS } from "../core/storage-keys";
import { SENTENCE_SOURCE_LABEL, type Msg, type ReviewLogEntry, type WordState } from "../core/types";
import { getWordInfo, pickAdvancedHook, resolveEntryKey } from "../core/word-details";
import { highlight } from "./parts";
import { shell, updateReviewBadge } from "./shell";
import "./review.css";

type ReviewStyle = "flashcard" | "quiz";

const STYLE_KEY = STORAGE_KEYS.reviewStyle;
let activeMode: ReviewMode | null = null;
let activeScope: ReviewScope = "all";
let audioOnlyMode = false;
let activeReviewAc: AbortController | null = null;

function readStyle(): ReviewStyle {
  try {
    return localStorage.getItem(STYLE_KEY) === "quiz" ? "quiz" : "flashcard";
  } catch {
    return "flashcard";
  }
}

function writeStyle(style: ReviewStyle): void {
  if (isCrossTabStale()) return;
  try {
    localStorage.setItem(STYLE_KEY, style);
  } catch {
    /* ignore */
  }
}

function speakText(text: string): void {
  if (typeof speechSynthesis === "undefined") return;
  const u = new SpeechSynthesisUtterance(text);
  u.lang = "en-US";
  speechSynthesis.cancel();
  speechSynthesis.speak(u);
}

interface ReviewItem {
  msg: Msg;
  isRetry: boolean;
}

interface UndoEntry {
  word: string;
  prev?: WordState;
  prevPos: number;
  wasMastered: boolean;
  wasMissed: boolean;
  requeuedAt?: number;
  prevChatMsgs: Msg[];
  prevBookChatMsgs?: Record<string, Msg[]>;
  prevGameQueue: string[];
  prevLog?: ReviewLogEntry[];
}

function snapshotBookChatMsgs(bookChats: Ctx["state"]["bookChats"]): Record<string, Msg[]> | undefined {
  if (!bookChats) return undefined;
  const out: Record<string, Msg[]> = {};
  let hasAny = false;
  for (const [id, entry] of Object.entries(bookChats)) {
    if (!entry) continue;
    out[id] = entry.chat.msgs.slice();
    hasAny = true;
  }
  return hasAny ? out : undefined;
}

function renderStructuredBreakdown(ctx: Ctx, msg: Msg): HTMLElement {
  const info = getWordInfo(msg.w, ctx.lookup, ctx.details, msg.zh);
  const canSpeak = ctx.state.settings.sound && typeof speechSynthesis !== "undefined";
  const box = h("div", { class: "review-answer-panel" });

  if (info.senses.length) {
    box.append(
      h(
        "div",
        {},
        h("div", { class: "review-sec-hd", text: "词性与释义" }),
        h(
          "ul",
          { class: "review-sense-list" },
          ...info.senses.map(([pos, zh]) =>
            h(
              "li",
              { class: "review-sense-item" },
              pos ? h("span", { class: "review-pos", text: pos, attrs: { lang: "en" } }) : null,
              h("span", { text: zh }),
            ),
          ),
        ),
      ),
    );
  }

  if (info.phrases.length) {
    box.append(
      h(
        "div",
        {},
        h("div", { class: "review-sec-hd", text: "常见搭配与短语" }),
        h(
          "ul",
          { class: "review-phrase-list" },
          ...info.phrases.map(([en, zh]) =>
            h(
              "li",
              { class: "review-phrase-item" },
              h("button", {
                class: "review-phrase-btn",
                text: en,
                attrs: { type: "button", lang: "en", title: canSpeak ? `朗读 ${en}` : en },
                on: { click: () => { if (canSpeak) speakText(en); } },
              }),
              h("span", { class: "muted", text: zh }),
            ),
          ),
        ),
      ),
    );
  }

  if (info.forms.length) {
    box.append(
      h(
        "div",
        {},
        h("div", { class: "review-sec-hd", text: "词形变化" }),
        h(
          "div",
          { class: "review-forms" },
          ...info.forms.map((f) => h("span", { class: "review-form-pill", text: f })),
        ),
      ),
    );
  }

  const sentKey = resolveEntryKey(ctx.sentences, msg.w);
  const sentPair = sentKey ? ctx.sentences[sentKey]?.[0] : undefined;
  const usesCorpusSent = !msg.en && Boolean(sentPair?.[0]);
  const exEn = msg.en || sentPair?.[0];
  const exZh = msg.en ? msg.exampleZh : sentPair?.[1];
  const exSrc = usesCorpusSent && sentPair?.[2] ? SENTENCE_SOURCE_LABEL[sentPair[2]] : undefined;
  if (exEn) {
    box.append(
      h(
        "div",
        { class: "chat-example" },
        h("div", { class: "chat-ex-en", attrs: { lang: "en" } }, ...highlight(ctx, exEn, msg.w)),
        exZh ? h("div", { class: "chat-ex-zh", text: exSrc ? `${exZh}（${exSrc}）` : exZh }) : null,
      ),
    );
  }

  return box;
}

const MODE_META: Record<ReviewMode, { label: string; desc: string }> = {
  due: { label: "到期必刷", desc: "90 秒微批次到期复习，答错会在本轮几题后回流巩固。" },
  mistakes: { label: "错词攻坚", desc: "按历史出错率排序，稳定掌握后自动毕业；未到期词仅加固不跳盒。" },
  recent: { label: "今日巩固", desc: "趁热打铁巩固刚学新词，不额外跳级，随时可停。" },
};

export function renderReview(ctx: Ctx, forcedMode?: ReviewMode): HTMLElement {
  activeReviewAc?.abort();
  const ac = new AbortController();
  activeReviewAc = ac;
  window.addEventListener("route:before", () => ac.abort(), { once: true, signal: ac.signal });

  const now = Date.now();
  const scope = activeScope;
  const scopeLookup = scope === "all" ? ctx.lookup : undefined;
  const dueTotal = dueCount(ctx, now, scope);
  const mistakeTotal = mistakeWords(ctx.words, ctx.state.words, scopeLookup).length;
  const recentTotal = recentWords(ctx.words, ctx.state.words, now, scopeLookup).length;
  const stats = progressStats(ctx.words, ctx.state.words, now);

  let mode: ReviewMode = forcedMode ?? activeMode ?? (dueTotal > 0 ? "due" : mistakeTotal > 0 ? "mistakes" : recentTotal > 0 ? "recent" : "due");
  if (!forcedMode) {
    if (mode === "due" && dueTotal === 0) {
      if (mistakeTotal > 0) mode = "mistakes";
      else if (recentTotal > 0) mode = "recent";
    } else if (mode === "mistakes" && mistakeTotal === 0 && dueTotal > 0) {
      mode = "due";
    } else if (mode === "recent" && recentTotal === 0 && dueTotal > 0) {
      mode = "due";
    }
  }
  activeMode = mode;

  let style: ReviewStyle = readStyle();
  const body = h("div", { class: "page review-page" });
  const canSpeak = ctx.state.settings.sound && typeof speechSynthesis !== "undefined";

  const counts: Record<ReviewMode, number> = { due: dueTotal, mistakes: mistakeTotal, recent: recentTotal };
  const tabBar = h(
    "div",
    { class: "review-tabs", attrs: { role: "tablist", "aria-label": "复习队列模式" } },
    ...(["due", "mistakes", "recent"] as const).map((m) =>
      h(
        "button",
        {
          class: m === mode ? "review-tab active" : "review-tab",
          attrs: { type: "button", role: "tab", "aria-selected": String(m === mode) },
          on: {
            click: () => {
              if (mode === m) return;
              activeMode = m;
              rerender(ctx, m);
            },
          },
        },
        h("span", { text: MODE_META[m].label }),
        h("small", { text: String(counts[m]) }),
      ),
    ),
  );

  const styleSwitch = h(
    "div",
    { class: "review-style-switch", attrs: { role: "group", "aria-label": "复习方式" } },
    ...([
      ["flashcard", "闪卡回忆"],
      ["quiz", "四选一速刷"],
    ] as const).map(([s, label]) =>
      h("button", {
        class: s === style ? "review-style-btn active" : "review-style-btn",
        text: label,
        attrs: { type: "button", "aria-pressed": String(s === style) },
        on: {
          click: () => {
            if (style === s) return;
            style = s;
            writeStyle(s);
            rerender(ctx, mode);
          },
        },
      }),
    ),
  );

  const audioBtn = canSpeak && style === "flashcard"
    ? h("button", {
        class: audioOnlyMode ? "review-style-btn active" : "review-style-btn",
        text: audioOnlyMode ? "听音闪卡：开" : "听音闪卡",
        attrs: { type: "button", "aria-pressed": String(audioOnlyMode) },
        on: {
          click: () => {
            audioOnlyMode = !audioOnlyMode;
            rerender(ctx, mode);
          },
        },
      })
    : null;

  const scopeSwitch = h(
    "div",
    { class: "review-style-switch", attrs: { role: "group", "aria-label": "复习词库范围" } },
    ...([
      ["all", "全部已学"],
      ["book", "仅当前词书"],
    ] as const).map(([sc, label]) =>
      h("button", {
        class: sc === scope ? "review-style-btn active" : "review-style-btn",
        text: label,
        attrs: { type: "button", "aria-pressed": String(sc === scope) },
        on: {
          click: () => {
            if (activeScope === sc) return;
            activeScope = sc;
            rerender(ctx, mode);
          },
        },
      }),
    ),
  );

  body.append(
    h(
      "div",
      { class: "review-controls" },
      tabBar,
      h("div", { class: "review-mode-right" }, scopeSwitch, styleSwitch, audioBtn ? h("div", { class: "review-style-switch" }, audioBtn) : null),
    ),
  );

  const initialMsgs = reviewQueueForMode(ctx, mode, now, REVIEW_BATCH, scope);
  if (initialMsgs.length === 0) {
    const seen = scope === "all"
      ? Object.values(ctx.state.words).filter((ws) => isTouched(ws)).length
      : stats.touched;
    const next = nextDueAt(ctx.words, ctx.state.words, now, scopeLookup);
    const title =
      seen === 0
        ? "还没有复习记录。"
        : mode === "due"
          ? "现在没有到期的词。"
          : mode === "mistakes"
            ? "当前没有历史错词。"
            : "暂时没有可提前温习的新词。";
    const desc =
      seen === 0
        ? "先去聊天或小游戏刷几个词，之后就能在这里按遗忘曲线科学复习。"
        : mode === "due" && next !== null
          ? `下一个词将在 ${formatDue(next, now)}到期。你也可以切到上方「错词攻坚」或「今日巩固」随时开练。`
          : "去聊天或小游戏认识几个新词吧，练过的词会自动进入复习系统。";
    body.append(
      h(
        "section",
        { class: "card stack" },
        h("h2", { text: title, attrs: { tabindex: "-1" } }),
        h("p", { class: "muted", text: desc }),
        h(
          "div",
          { class: "row" },
          h("a", { class: "chip", text: "去聊天", attrs: { href: "#/chat" } }),
          h("a", { class: "chip quiet", text: "去小游戏", attrs: { href: "#/game" } }),
          h("a", { class: "chip quiet", text: "去阅读", attrs: { href: "#/read" } }),
        ),
      ),
    );
    return shell({ title: "复习", eyebrow: dueTotal > 0 ? `${dueTotal} 个词到期` : MODE_META[mode].label, body, tab: "review", due: dueTotal });
  }

  const queue: ReviewItem[] = initialMsgs.map((msg) => ({ msg, isRetry: false }));
  const totalUnique = initialMsgs.length;
  const masteredThisRound = new Set<string>();
  const missedThisRound = new Set<string>();
  const retryCount = new Map<string, number>();
  let lastUndo: UndoEntry | null = null;

  const counter = h("span", { class: "review-count", text: `1 / ${queue.length}` });
  const fill = h("div", { class: "meter-fill", attrs: { style: "width:0%" } });
  const head = h(
    "div",
    { class: "review-head" },
    h("h2", { text: `${MODE_META[mode].label} · ${totalUnique} 个词` }),
    h("p", { class: "muted", text: MODE_META[mode].desc }),
    h(
      "div",
      { class: "review-track" },
      counter,
      h("div", { class: "meter review-meter", attrs: { "aria-hidden": "true" } }, fill),
    ),
  );

  const slot = h("div", { class: "review-slot" });
  let pos = 0;
  const started = Date.now();
  let keyHandler: ((e: KeyboardEvent) => void) | null = null;

  window.addEventListener(
    "keydown",
    (e) => {
      if (e.ctrlKey || e.metaKey || e.altKey) return;
      if (document.querySelector("dialog[open]")) return;
      const tag = (e.target as HTMLElement | null)?.tagName;
      if (tag === "INPUT" || tag === "TEXTAREA" || tag === "SELECT") return;
      if ((tag === "BUTTON" || tag === "A" || tag === "SUMMARY") && (e.key === " " || e.key === "Enter")) return;
      keyHandler?.(e);
    },
    { signal: ac.signal },
  );

  const undoLast = () => {
    if (!lastUndo) return;
    const u = lastUndo;
    lastUndo = null;
    if (u.prev) ctx.state.words[u.word] = u.prev;
    else delete ctx.state.words[u.word];
    if (!u.wasMastered) masteredThisRound.delete(u.word);
    if (!u.wasMissed) missedThisRound.delete(u.word);
    if (u.requeuedAt !== undefined && queue[u.requeuedAt]?.msg.w === u.word && queue[u.requeuedAt]?.isRetry) {
      queue.splice(u.requeuedAt, 1);
      retryCount.set(u.word, Math.max(0, (retryCount.get(u.word) ?? 1) - 1));
    }
    ctx.state.chat.msgs = u.prevChatMsgs;
    if (u.prevBookChatMsgs && ctx.state.bookChats) {
      for (const [id, msgs] of Object.entries(u.prevBookChatMsgs)) {
        const saved = (ctx.state.bookChats as Record<string, { chat: { msgs: Msg[] } } | undefined>)[id];
        if (saved) saved.chat.msgs = msgs;
      }
    }
    ctx.state.gameQueue = u.prevGameQueue;
    if (u.prevLog !== undefined) ctx.state.log = u.prevLog;
    else delete ctx.state.log;
    ctx.save();
    updateReviewBadge(dueCount(ctx));
    pos = u.prevPos;
    counter.textContent = `${Math.min(pos + 1, queue.length)} / ${queue.length}`;
    const pct = Math.min(100, Math.round((masteredThisRound.size / Math.max(1, totalUnique)) * 100));
    fill.style.width = `${pct}%`;
    drawOne(true);
  };

  const drawSummary = () => {
    keyHandler = (e) => {
      if (e.key.toLowerCase() === "z" && lastUndo) {
        e.preventDefault();
        undoLast();
      }
    };
    const doneNow = Date.now();
    const leftDue = dueCount(ctx, doneNow);
    const nextDue = leftDue === 0 ? nextDueAt(ctx.words, ctx.state.words, doneNow) : null;
    const secs = Math.max(1, Math.round((doneNow - started) / 1000));
    const firstTryRight = totalUnique - missedThisRound.size;
    const rate = Math.round((firstTryRight / Math.max(1, totalUnique)) * 100);
    const unresolved = [...missedThisRound].filter((w) => !masteredThisRound.has(w)).length;
    const heading = h("h2", {
      text: unresolved > 0 ? `本轮 ${totalUnique} 个词已过完（${unresolved} 词留待明天继续）` : `本轮 ${totalUnique} 个词全部巩固完成！`,
      attrs: { tabindex: "-1" },
    });
    updateReviewBadge(leftDue);
    slot.replaceChildren(
      h(
        "section",
        { class: "card stack review-summary" },
        heading,
        h("p", {
          class: "muted",
          text: `一次过关 ${firstTryRight}/${totalUnique}（${rate}%）· 回流重考 ${missedThisRound.size} 个 · 用时 ${secs} 秒`,
        }),
        leftDue > 0
          ? h("p", { class: "muted", text: `还有 ${leftDue} 个到期词待复习，随时可以再来一批。` })
          : h("p", {
              class: "muted",
              text: nextDue === null ? "当前到期词已全部清空。" : `当前到期词已清空，下一个词将在 ${formatDue(nextDue, doneNow)}到期。`,
            }),
        h(
          "div",
          { class: "row" },
          leftDue > 0
            ? h("button", {
                class: "chip",
                text: `再刷一批到期词 · ${Math.min(leftDue, REVIEW_BATCH)} 个`,
                attrs: { type: "button" },
                on: { click: () => rerender(ctx, "due") },
              })
            : null,
          h("button", {
            class: leftDue > 0 ? "chip quiet" : "chip",
            text: "再来一轮",
            attrs: { type: "button" },
            on: { click: () => rerender(ctx, mode) },
          }),
          lastUndo
            ? h("button", {
                class: "chip quiet",
                text: `撤销上一题「${lastUndo.word}」(Z)`,
                attrs: { type: "button" },
                on: { click: undoLast },
              })
            : null,
          h("a", { class: "chip quiet", text: "去玩游戏", attrs: { href: "#/game" } }),
          h("a", { class: "chip quiet", text: "回聊天", attrs: { href: "#/chat" } }),
        ),
      ),
    );
    heading.focus();
  };

  const advance = () => {
    pos += 1;
    const pct = Math.min(100, Math.round((masteredThisRound.size / Math.max(1, totalUnique)) * 100));
    if (pos < queue.length) {
      fill.style.width = `${pct}%`;
      counter.textContent = `${pos + 1} / ${queue.length}`;
      drawOne(true);
    } else {
      fill.style.width = "100%";
      drawSummary();
    }
  };

  const maybeRequeue = (msg: Msg): number | undefined => {
    const count = retryCount.get(msg.w) ?? 0;
    if (count >= 2) return undefined;
    retryCount.set(msg.w, count + 1);
    const insertAt = requeuePosition(pos, queue.length);
    queue.splice(insertAt, 0, { msg: { ...msg, picked: undefined }, isRetry: true });
    return insertAt;
  };

  const drawOne = (focusWord = false) => {
    const item = queue[pos]!;
    const { msg, isRetry } = item;
    const nowCard = Date.now();
    const inChat = pendingChatWords(ctx, nowCard).has(msg.w);
    const wordState = Object.hasOwn(ctx.state.words, msg.w) ? ctx.state.words[msg.w] : undefined;
    const isEarly = Boolean(wordState && isTouched(wordState) && wordState.due > nowCard);
    const wordInfo = getWordInfo(msg.w, ctx.lookup, ctx.details, msg.zh);

    const speakBtn = canSpeak
      ? h("button", {
          class: "review-speak-btn",
          text: "发音",
          attrs: { type: "button", "aria-label": `朗读 ${msg.w}` },
          on: { click: () => speakText(msg.w) },
        })
      : null;

    const undoBtn = lastUndo
      ? h("button", {
          class: "review-speak-btn",
          text: "撤销",
          attrs: { type: "button", title: "撤销上一条评分（快捷键 Z）" },
          on: { click: undoLast },
        })
      : null;

    const topMeta = h(
      "div",
      { class: "review-card-top" },
      isRetry
        ? h("span", { class: "review-retry-badge", text: "本轮错词重考" })
        : h("span", { class: "muted tiny", text: isEarly ? `${describeProgress(wordState)} · 提前巩固` : describeProgress(wordState) }),
      h("div", { class: "review-card-top-right" }, undoBtn, speakBtn),
    );

    const savedCtx = style === "flashcard" ? getWordContexts(msg.w)[0] : undefined;
    const cloze = savedCtx ? buildClozeFromContext(savedCtx.sentence, msg.w, savedCtx.surface) : null;
    const hasCloze = Boolean(cloze && savedCtx);
    const isBlind = audioOnlyMode && style === "flashcard" && canSpeak && !hasCloze;
    const wordEl = h("div", {
      class: isBlind ? "word is-blind" : "word",
      text: hasCloze
        ? `阅读原句填空 · ${cloze!.hint}`
        : isBlind
          ? "先听发音回忆拼写与意思（点击显示词形）"
          : msg.w,
      attrs: { tabindex: "-1", lang: hasCloze || isBlind ? "zh-CN" : "en" },
      on: isBlind
        ? {
            click: () => {
              wordEl.classList.remove("is-blind");
              wordEl.textContent = msg.w;
              wordEl.setAttribute("lang", "en");
            },
          }
        : undefined,
    });
    if (isBlind) speakText(msg.w);

    const phEl = msg.ph ? h("span", { class: "word-ph", text: `/${msg.ph}/` }) : null;
    if (phEl && hasCloze) phEl.hidden = true;

    const card = h(
      "section",
      { class: "card review-card" },
      topMeta,
      h(
        "div",
        { class: "word-line" },
        wordEl,
        phEl,
      ),
    );

    // 顽固词（Leech）无压破冰提示：原句填空未揭晓前不展示搭配提示以免直接剧透答案
    let deferredHookBox: HTMLElement | null = null;
    if (isLeech(wordState)) {
      const hook = pickAdvancedHook(wordInfo);
      const box = h(
        "div",
        { class: "review-leech-box" },
        h("strong", { text: "换个角度记：" }),
        hook
          ? `试试结合搭配「${hook.text}」来回想，不必死背单个中文义。`
          : "这个词多见了几次，试着念出声并想象一个生活画面。",
      );
      if (hasCloze) deferredHookBox = box;
      else card.append(box);
    } else if (wordState && wordState.box >= 2 && style === "flashcard") {
      // 熟词进阶考法：提醒回忆高频搭配或第二义项
      const adv = pickAdvancedHook(wordInfo);
      if (adv) {
        const box = h(
          "div",
          { class: "review-adv-hook" },
          h("strong", { text: adv.kind === "phrase" ? "进阶抽查 · 常见搭配：" : "进阶抽查 · 多义延伸：" }),
          adv.kind === "phrase" ? `还能想起「${adv.text}」怎么用吗？` : `除了第一义，还记得它的 ${adv.text} 释义吗？`,
        );
        if (hasCloze) deferredHookBox = box;
        else card.append(box);
      }
    }

    const chatHint = inChat ? h("p", { class: "muted review-hint", text: "这个词也在今天的聊天里，复习完会自动从聊天队列移除。" }) : null;

    if (style === "flashcard") {
      const sentKey = resolveEntryKey(ctx.sentences, msg.w);
      const corpusHint = msg.en || (sentKey ? ctx.sentences[sentKey]?.[0]?.[0] : undefined);
      let clueFold: HTMLDetailsElement | null = null;
      let clozeFeedbackEl: HTMLElement | null = null;
      let clozeInputEl: HTMLInputElement | null = null;
      let clozeSubmitBtn: HTMLButtonElement | null = null;

      if (cloze && savedCtx) {
        const clozeInput = h("input", {
          class: "review-cloze-input",
          attrs: {
            type: "text",
            autocomplete: "off",
            autocapitalize: "none",
            spellcheck: "false",
            placeholder: "拼出挖空的英文词（回车核对）",
            "aria-label": "输入挖空的英文单词",
          },
        }) as HTMLInputElement;
        clozeInputEl = clozeInput;
        clozeSubmitBtn = h("button", { class: "chip", text: "核对", attrs: { type: "submit" } }) as HTMLButtonElement;
        clozeFeedbackEl = h("div", { class: "review-cloze-feedback muted tiny", attrs: { role: "status" } });
        const checkCloze = () => {
          if (revealed) return;
          const val = clozeInput.value.trim();
          if (!val) {
            reveal();
            return;
          }
          const ok = scoreClozeAnswer(val, cloze.answer, msg.w);
          clozeInput.disabled = true;
          if (clozeSubmitBtn) clozeSubmitBtn.disabled = true;
          clozeFeedbackEl!.textContent = ok
            ? `拼对了！原文词形：${cloze.answer}`
            : `差一点，原文是「${cloze.answer}」（词目：${msg.w}）`;
          clozeFeedbackEl!.classList.toggle("is-good", ok);
          reveal(ok ? "good" : "again");
        };
        const clozeForm = h(
          "form",
          {
            class: "review-cloze-form",
            on: {
              submit: (e) => {
                e.preventDefault();
                checkCloze();
              },
            },
          },
          clozeInput,
          clozeSubmitBtn,
        );
        card.append(
          h(
            "div",
            { class: "review-cloze-box stack" },
            h("div", { class: "review-sec-hd", text: savedCtx.sourceTitle ? `来自阅读 · ${savedCtx.sourceTitle}` : "来自阅读原句" }),
            h("p", { class: "review-cloze-sentence", text: cloze.masked, attrs: { lang: "en" } }),
            clozeForm,
            clozeFeedbackEl,
          ),
        );
      } else if (corpusHint) {
        clueFold = h(
          "details",
          { class: "review-clue-fold" },
          h("summary", { text: "需要一点提示？点看英文语境句" }),
          h("p", { attrs: { lang: "en" } }, ...highlight(ctx, corpusHint, msg.w)),
        ) as HTMLDetailsElement;
        card.append(clueFold);
      }

      const revealSlot = h("div", { class: "stack" });
      let revealed = false;
      const rateButtons: Partial<Record<RecallRating, HTMLButtonElement>> = {};

      const reveal = (focusRating: RecallRating = "good") => {
        if (revealed) return;
        revealed = true;
        if (clozeInputEl) clozeInputEl.disabled = true;
        if (clozeSubmitBtn) clozeSubmitBtn.disabled = true;
        if (phEl) phEl.hidden = false;
        if (hasCloze || wordEl.classList.contains("is-blind")) {
          wordEl.classList.remove("is-blind");
          wordEl.textContent = msg.w;
          wordEl.setAttribute("lang", "en");
        }
        const evalNow = Date.now();
        if (deferredHookBox) card.append(deferredHookBox);
        card.append(renderStructuredBreakdown(ctx, msg));
        if (savedCtx) {
          card.append(
            h(
              "div",
              { class: "review-source-box" },
              h("p", { class: "review-source-en", attrs: { lang: "en" } }, ...highlight(ctx, savedCtx.sentence, savedCtx.surface || msg.w)),
              h(
                "div",
                { class: "review-source-meta" },
                h("span", { class: "muted tiny", text: savedCtx.sourceTitle ? `出处：${savedCtx.sourceTitle}` : "阅读原文" }),
                h("a", { class: "plain tiny", text: "回到原文 →", attrs: { href: contextHref(savedCtx) } }),
              ),
            ),
          );
        }

        const ratingSpec: readonly { rating: RecallRating; label: string; cls: string; key: string }[] = [
          { rating: "again", label: "忘了", cls: "rate-again", key: "1" },
          { rating: "hard", label: "模糊", cls: "rate-hard", key: "2" },
          { rating: "good", label: "认识", cls: "rate-good", key: "3" },
          { rating: "easy", label: "秒懂", cls: "rate-easy", key: "4" },
        ];

        const ratings = h(
          "div",
          { class: "review-ratings", attrs: { role: "group", "aria-label": "记忆程度评分" } },
          ...ratingSpec.map(({ rating, label, cls }) => {
            const subtext = isRetry
              ? rating === "again"
                ? "稍后重考"
                : "本轮巩固通过"
              : rating === "again"
                ? "稍后重考"
                : isEarly
                  ? "提前巩固"
                  : formatDue(previewRatingDue(wordState, rating, evalNow, { early: isEarly }), evalNow);

            const btn = h(
              "button",
              {
                class: `review-rate ${cls}`,
                attrs: { type: "button" },
                on: {
                  click: () => {
                    const at = Date.now();
                    const prevSnap = wordState ? { ...wordState } : undefined;
                    const prevChatMsgs = ctx.state.chat.msgs.slice();
                    const prevBookChatMsgs = snapshotBookChatMsgs(ctx.state.bookChats);
                    const prevGameQueue = ctx.state.gameQueue.slice();
                    const prevLog = ctx.state.log ? ctx.state.log.slice() : undefined;
                    const wasMastered = masteredThisRound.has(msg.w);
                    const wasMissed = missedThisRound.has(msg.w);
                    let requeuedAt: number | undefined;

                    if (!isRetry) {
                      rateReview(ctx, msg, rating, at);
                    }
                    if (rating === "again") {
                      missedThisRound.add(msg.w);
                      requeuedAt = maybeRequeue(msg);
                    } else {
                      masteredThisRound.add(msg.w);
                    }
                    lastUndo = {
                      word: msg.w,
                      prev: prevSnap,
                      prevPos: pos,
                      wasMastered,
                      wasMissed,
                      requeuedAt,
                      prevChatMsgs,
                      prevBookChatMsgs,
                      prevGameQueue,
                      prevLog,
                    };
                    updateReviewBadge(dueCount(ctx, at));
                    advance();
                  },
                },
              },
              h("strong", { text: label }),
              h("small", { text: subtext }),
            );
            rateButtons[rating] = btn;
            return btn;
          }),
        );
        revealSlot.replaceChildren(ratings);
        rateButtons[focusRating]?.focus({ preventScroll: true });
      };

      const revealBtn = h("button", {
        class: "chip review-reveal-btn",
        text: cloze ? "直接看答案与原句" : "想好了，显示释义与搭配",
        attrs: { type: "button" },
        on: { click: () => reveal() },
      });
      revealSlot.append(revealBtn);

      const kbdHint = h(
        "div",
        { class: "review-kbd-hint" },
        h("span", { text: "快捷键：Space 翻面 · 1-4 评分 · R 朗读 · H 语境 · Z 撤销" }),
      );

      keyHandler = (e) => {
        const k = e.key.toLowerCase();
        if (k === "r" && canSpeak) { e.preventDefault(); speakText(msg.w); }
        else if (k === "h" && clueFold) { e.preventDefault(); clueFold.open = !clueFold.open; }
        else if (k === "z" && lastUndo) { e.preventDefault(); undoLast(); }
        else if (!revealed && (e.key === " " || e.key === "Enter")) { e.preventDefault(); reveal(); }
        else if (revealed && k === "1") { e.preventDefault(); rateButtons.again?.click(); }
        else if (revealed && k === "2") { e.preventDefault(); rateButtons.hard?.click(); }
        else if (revealed && k === "3") { e.preventDefault(); rateButtons.good?.click(); }
        else if (revealed && k === "4") { e.preventDefault(); rateButtons.easy?.click(); }
      };

      slot.replaceChildren(card, revealSlot, ...(chatHint ? [chatHint] : []), kbdHint);
    } else {
      if (msg.en) card.append(h("div", { class: "en", attrs: { lang: "en" } }, ...highlight(ctx, msg.en, msg.w)));
      card.append(h("div", { class: "ask", text: "它是什么意思？" }));
      const opts = h("div", { class: "opts" });
      const feedback = h("div", { class: "review-feedback", attrs: { id: "review-answer-feedback" } });
      let answered = false;
      let nextBtn: HTMLButtonElement | null = null;
      const choiceButtons: HTMLButtonElement[] = [];

      const choose = (pick: number) => {
        if (answered) return;
        answered = true;
        const answeredAt = Date.now();
        const isCorrect = pick === msg.correct;
        const prevSnap = wordState ? { ...wordState } : undefined;
        const prevChatMsgs = ctx.state.chat.msgs.slice();
        const prevBookChatMsgs = snapshotBookChatMsgs(ctx.state.bookChats);
        const prevGameQueue = ctx.state.gameQueue.slice();
        const prevLog = ctx.state.log ? ctx.state.log.slice() : undefined;
        const wasMastered = masteredThisRound.has(msg.w);
        const wasMissed = missedThisRound.has(msg.w);

        const result = !isRetry
          ? answerReview(ctx, msg, pick, answeredAt)
          : {
              correct: isCorrect,
              state: (Object.hasOwn(ctx.state.words, msg.w) ? ctx.state.words[msg.w] : undefined) ?? {
                box: 0,
                due: answeredAt + 86_400_000,
                seen: 0,
                wrong: 1,
              },
            };
        msg.picked = pick;

        let requeuedAt: number | undefined;
        if (isCorrect) {
          masteredThisRound.add(msg.w);
        } else {
          missedThisRound.add(msg.w);
          requeuedAt = maybeRequeue(msg);
        }
        lastUndo = {
          word: msg.w,
          prev: prevSnap,
          prevPos: pos,
          wasMastered,
          wasMissed,
          requeuedAt,
          prevChatMsgs,
          prevBookChatMsgs,
          prevGameQueue,
          prevLog,
        };

        opts.querySelectorAll<HTMLButtonElement>("button").forEach((button, index) => {
          button.disabled = true;
          button.classList.toggle("correct", index === msg.correct);
          button.classList.toggle("picked", index === pick);
        });

        feedback.append(
          h("div", { class: isCorrect ? "review-result good" : "review-result bad", text: feedbackText(msg) }),
          ...(requeuedAt !== undefined ? [h("div", { class: "review-requeue-note", text: "已加入本轮重考队列，几题后会再次出现帮你记牢。" })] : []),
          renderStructuredBreakdown(ctx, msg),
          h("div", {
            class: "muted tiny",
            text: isRetry ? "本轮重考已记录，不重复改动长期排程" : `下次复习 · ${formatDue(result.state.due, answeredAt)}`,
          }),
        );
        updateReviewBadge(dueCount(ctx, answeredAt));
        chatHint?.remove();
        nextBtn = h("button", {
          class: "chip",
          text: pos + 1 < queue.length ? "下一题" : "查看结果",
          attrs: { type: "button", "aria-describedby": feedback.id },
          on: { click: advance },
        });
        const quizUndoBtn = h("button", {
          class: "chip quiet",
          text: "撤销重选 (Z)",
          attrs: { type: "button" },
          on: { click: undoLast },
        });
        slot.append(h("div", { class: "row" }, nextBtn, quizUndoBtn));
        nextBtn.focus();
      };

      msg.opts.forEach((text, i) => {
        const btn = h(
          "button",
          {
            class: "choice",
            attrs: { type: "button" },
            on: { click: () => choose(i) },
          },
          h("span", { class: "num", text: "ABCD"[i] ?? String(i + 1), attrs: { "aria-hidden": "true" } }),
          h("span", { class: "choice-text", text }),
        );
        choiceButtons.push(btn);
        opts.append(btn);
      });

      keyHandler = (e) => {
        const k = e.key.toLowerCase();
        if (k === "r" && canSpeak) { e.preventDefault(); speakText(msg.w); }
        else if (k === "z" && lastUndo) { e.preventDefault(); undoLast(); }
        else if (!answered) {
          const map: Record<string, number> = { "1": 0, "2": 1, "3": 2, "4": 3, a: 0, b: 1, c: 2, d: 3 };
          if (k in map && choiceButtons[map[k]!]) {
            e.preventDefault();
            choose(map[k]!);
          }
        } else if (e.key === " " || e.key === "Enter") {
          e.preventDefault();
          nextBtn?.click();
        }
      };

      slot.replaceChildren(card, opts, feedback, ...(chatHint ? [chatHint] : []));
    }

    if (focusWord) card.querySelector<HTMLElement>(".word")?.focus({ preventScroll: true });
  };

  drawOne();
  body.append(head, slot);

  return shell({
    title: "复习",
    eyebrow: dueTotal > 0 ? `${dueTotal} 个词到期` : MODE_META[mode].label,
    body,
    tab: "review",
    due: dueTotal,
  });
}

function rerender(ctx: Ctx, mode?: ReviewMode): void {
  activeReviewAc?.abort();
  if (typeof speechSynthesis !== "undefined") speechSynthesis.cancel();
  const app = document.getElementById("app");
  if (!app) return;
  app.replaceChildren(renderReview(ctx, mode));
  app.scrollTop = 0;
  window.scrollTo(0, 0);
  (app.querySelector<HTMLElement>(".review-card .word") ?? app.querySelector<HTMLElement>(".review-page h2"))?.focus();
}
