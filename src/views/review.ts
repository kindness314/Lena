import { h } from "../core/dom";
import type { Ctx } from "../app";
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
} from "../core/review";
import { describeProgress, progressStats } from "../core/progress";
import { feedbackText } from "../core/session";
import { previewRatingDue, type RecallRating } from "../core/srs";
import { SENTENCE_SOURCE_LABEL, type Msg } from "../core/types";
import { getWordInfo } from "../core/word-details";
import { highlight } from "./parts";
import { shell, updateReviewBadge } from "./shell";
import "./review.css";

type ReviewStyle = "flashcard" | "quiz";

const STYLE_KEY = "lena.review.style";
let activeMode: ReviewMode | null = null;

function readStyle(): ReviewStyle {
  try {
    return localStorage.getItem(STYLE_KEY) === "quiz" ? "quiz" : "flashcard";
  } catch {
    return "flashcard";
  }
}

function writeStyle(style: ReviewStyle): void {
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
          ...info.phrases.map(([phrase, zh]) =>
            h(
              "li",
              { class: "review-phrase-item" },
              canSpeak
                ? h("button", {
                    class: "review-phrase-btn",
                    text: phrase,
                    attrs: { type: "button", lang: "en", "aria-label": `朗读短语 ${phrase}` },
                    on: { click: () => speakText(phrase) },
                  })
                : h("strong", { text: phrase, attrs: { lang: "en" } }),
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
        h("div", { class: "review-forms" }, ...info.forms.map((f) => h("span", { class: "review-form-pill", text: f }))),
      ),
    );
  }

  const fallbackExample = !msg.en && Object.hasOwn(ctx.sentences, msg.w) ? ctx.sentences[msg.w]?.[0] : undefined;
  if (msg.en && msg.exampleZh) {
    box.append(
      h(
        "div",
        { class: "sheet-example" },
        h("p", { attrs: { lang: "en" } }, ...highlight(ctx, msg.en, msg.w)),
        h("p", { class: "muted", text: msg.exampleZh }),
      ),
    );
  } else if (fallbackExample) {
    box.append(
      h(
        "div",
        { class: "sheet-example" },
        h("p", { attrs: { lang: "en" } }, ...highlight(ctx, fallbackExample[0], msg.w)),
        h("p", { class: "muted", text: `${fallbackExample[1]}（${SENTENCE_SOURCE_LABEL[fallbackExample[2] ?? "tatoeba"]}）` }),
      ),
    );
  }

  return box;
}

const MODE_META: Record<ReviewMode, { label: string; desc: string }> = {
  due: { label: "到期必刷", desc: "按遗忘曲线到期排程，答错会在本轮几题后回流巩固。" },
  mistakes: { label: "错词攻坚", desc: "集中反复攻克历史上错过的顽固词，随时可刷。" },
  recent: { label: "今日巩固", desc: "提前温习已学过但尚未到期的词，防止隔夜遗忘。" },
};

export function renderReview(ctx: Ctx, forcedMode?: ReviewMode): HTMLElement {
  const now = Date.now();
  const dueTotal = dueCount(ctx, now);
  const mistakeTotal = mistakeWords(ctx.words, ctx.state.words).length;
  const recentTotal = recentWords(ctx.words, ctx.state.words, now).length;
  const stats = progressStats(ctx.words, ctx.state.words, now);

  // 智能默认入口：优先到期词；没到期词时自动切错词攻坚或今日巩固，永不死胡同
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

  // 三模式队列切换 + 闪卡/四选一模式切换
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

  body.append(h("div", { class: "review-controls" }, tabBar, styleSwitch));

  const initialMsgs = reviewQueueForMode(ctx, mode, now, REVIEW_BATCH);
  if (initialMsgs.length === 0) {
    const seen = stats.touched;
    const next = nextDueAt(ctx.words, ctx.state.words, now);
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
          h("a", { class: "chip quiet", text: "去小说", attrs: { href: "#/read" } }),
        ),
      ),
    );
    return shell({ title: "复习", eyebrow: dueTotal > 0 ? `${dueTotal} 个词到期` : MODE_META[mode].label, body, tab: "review", due: dueTotal });
  }

  // 本轮工作队列：支持答错/忘了自动回流重考
  const queue: ReviewItem[] = initialMsgs.map((msg) => ({ msg, isRetry: false }));
  const totalUnique = initialMsgs.length;
  const masteredThisRound = new Set<string>();
  const missedThisRound = new Set<string>();
  const retryCount = new Map<string, number>();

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
  const canSpeak = ctx.state.settings.sound && typeof speechSynthesis !== "undefined";

  const drawSummary = () => {
    const doneNow = Date.now();
    const leftDue = dueCount(ctx, doneNow);
    const nextDue = leftDue === 0 ? nextDueAt(ctx.words, ctx.state.words, doneNow) : null;
    const secs = Math.max(1, Math.round((doneNow - started) / 1000));
    const firstTryRight = totalUnique - missedThisRound.size;
    const rate = Math.round((firstTryRight / Math.max(1, totalUnique)) * 100);
    const heading = h("h2", { text: `本轮 ${totalUnique} 个词全部巩固完成！`, attrs: { tabindex: "-1" } });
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
    fill.style.width = `${pct}%`;
    if (pos < queue.length) {
      counter.textContent = `${pos + 1} / ${queue.length}`;
      drawOne(true);
    } else {
      fill.style.width = "100%";
      drawSummary();
    }
  };

  const maybeRequeue = (msg: Msg): boolean => {
    const count = retryCount.get(msg.w) ?? 0;
    // 最多本轮重考 2 次，避免极端死循环，同时保证当场真正记住
    if (count >= 2) return false;
    retryCount.set(msg.w, count + 1);
    const insertAt = requeuePosition(pos, queue.length);
    queue.splice(insertAt, 0, { msg: { ...msg, picked: undefined }, isRetry: true });
    return true;
  };

  const drawOne = (focusWord = false) => {
    const item = queue[pos]!;
    const { msg, isRetry } = item;
    const inChat = pendingChatWords(ctx).has(msg.w);
    const wordState = Object.hasOwn(ctx.state.words, msg.w) ? ctx.state.words[msg.w] : undefined;

    const speakBtn = canSpeak
      ? h("button", {
          class: "review-speak-btn",
          text: "发音",
          attrs: { type: "button", "aria-label": `朗读 ${msg.w}` },
          on: { click: () => speakText(msg.w) },
        })
      : null;

    const topMeta = h(
      "div",
      { class: "review-card-top" },
      isRetry
        ? h("span", { class: "review-retry-badge", text: "本轮错词重考" })
        : h("span", { class: "muted tiny", text: describeProgress(wordState) }),
      speakBtn,
    );

    const card = h(
      "section",
      { class: "card review-card" },
      topMeta,
      h(
        "div",
        { class: "word-line" },
        h("div", { class: "word", text: msg.w, attrs: { tabindex: "-1", lang: "en" } }),
        msg.ph ? h("span", { class: "word-ph", text: `/${msg.ph}/` }) : null,
      ),
    );

    const chatHint = inChat ? h("p", { class: "muted review-hint", text: "这个词也在今天的聊天里，复习完会自动从聊天队列移除。" }) : null;

    if (style === "flashcard") {
      // 主动回忆闪卡：正面先看词 + 可选语境提示，翻面后看结构化多义/搭配 + 四档评分
      const corpusHint = msg.en || (Object.hasOwn(ctx.sentences, msg.w) ? ctx.sentences[msg.w]?.[0]?.[0] : undefined);
      if (corpusHint) {
        card.append(
          h(
            "details",
            { class: "review-clue-fold" },
            h("summary", { text: "需要一点提示？点看英文语境句" }),
            h("p", { attrs: { lang: "en" } }, ...highlight(ctx, corpusHint, msg.w)),
          ),
        );
      }

      const revealSlot = h("div", { class: "stack" });
      const revealBtn = h("button", {
        class: "chip review-reveal-btn",
        text: "想好了，显示释义与搭配",
        attrs: { type: "button" },
        on: {
          click: () => {
            const evalNow = Date.now();
            card.append(renderStructuredBreakdown(ctx, msg));

            const ratingSpec: readonly { rating: RecallRating; label: string; cls: string; hint?: string }[] = [
              { rating: "again", label: "忘了", cls: "rate-again", hint: "稍后重考" },
              { rating: "hard", label: "模糊", cls: "rate-hard" },
              { rating: "good", label: "认识", cls: "rate-good" },
              { rating: "easy", label: "秒懂", cls: "rate-easy" },
            ];

            const ratings = h(
              "div",
              { class: "review-ratings", attrs: { role: "group", "aria-label": "记忆程度评分" } },
              ...ratingSpec.map(({ rating, label, cls, hint }) =>
                h(
                  "button",
                  {
                    class: `review-rate ${cls}`,
                    attrs: { type: "button" },
                    on: {
                      click: () => {
                        const at = Date.now();
                        // 本轮重考题仅在通过时不再重复扣 wrong；首次作答正常写 SRS
                        if (!isRetry) {
                          rateReview(ctx, msg, rating, at);
                        } else if (rating !== "again") {
                          // 重考过关不再重复推高 box，保持明日巩固（box=0）
                          ctx.save();
                        }
                        if (rating === "again") {
                          missedThisRound.add(msg.w);
                          maybeRequeue(msg);
                        } else {
                          masteredThisRound.add(msg.w);
                        }
                        updateReviewBadge(dueCount(ctx, at));
                        advance();
                      },
                    },
                  },
                  h("strong", { text: label }),
                  h("small", { text: hint ?? formatDue(previewRatingDue(wordState, rating, evalNow), evalNow) }),
                ),
              ),
            );
            revealSlot.replaceChildren(ratings);
            ratings.querySelector<HTMLButtonElement>(".rate-good")?.focus({ preventScroll: true });
          },
        },
      });
      revealSlot.append(revealBtn);
      slot.replaceChildren(card, revealSlot, ...(chatHint ? [chatHint] : []));
    } else {
      // 四选一速刷模式（答错同样自动回流重考，答完展示完整结构化释义与搭配）
      if (msg.en) card.append(h("div", { class: "en" }, ...highlight(ctx, msg.en, msg.w)));
      card.append(h("div", { class: "ask", text: "它是什么意思？" }));
      const opts = h("div", { class: "opts" });
      const feedback = h("div", { class: "review-feedback", attrs: { id: "review-answer-feedback" } });
      let answered = false;

      const choose = (pick: number) => {
        if (answered) return;
        answered = true;
        const answeredAt = Date.now();
        const isCorrect = pick === msg.correct;
        const result = !isRetry
          ? answerReview(ctx, msg, pick, answeredAt)
          : {
              correct: isCorrect,
              state: ctx.state.words[msg.w] ?? { box: 0, due: answeredAt + 86_400_000, seen: 0, wrong: 1 },
            };
        msg.picked = pick;

        let requeued = false;
        if (isCorrect) {
          masteredThisRound.add(msg.w);
        } else {
          missedThisRound.add(msg.w);
          requeued = maybeRequeue(msg);
        }

        opts.querySelectorAll<HTMLButtonElement>("button").forEach((button, index) => {
          button.disabled = true;
          button.classList.toggle("correct", index === msg.correct);
          button.classList.toggle("picked", index === pick);
        });

        feedback.append(
          h("div", { class: isCorrect ? "review-result good" : "review-result bad", text: feedbackText(msg) }),
          ...(requeued ? [h("div", { class: "review-requeue-note", text: "已加入本轮重考队列，几题后会再次出现帮你记牢。" })] : []),
          renderStructuredBreakdown(ctx, msg),
          h("div", { class: "muted tiny", text: `下次复习 · ${formatDue(result.state.due, answeredAt)}` }),
        );
        updateReviewBadge(dueCount(ctx, answeredAt));
        chatHint?.remove();
        const next = h("button", {
          class: "chip",
          text: pos + 1 < queue.length ? "下一题" : "查看结果",
          attrs: { type: "button", "aria-describedby": feedback.id },
          on: { click: advance },
        });
        slot.append(h("div", { class: "row" }, next));
        next.focus();
      };

      msg.opts.forEach((text, i) => {
        opts.append(
          h(
            "button",
            {
              class: "choice",
              attrs: { type: "button" },
              on: { click: () => choose(i) },
            },
            h("span", { class: "num", text: "ABCD"[i] ?? String(i + 1), attrs: { "aria-hidden": "true" } }),
            h("span", { class: "choice-text", text }),
          ),
        );
      });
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
  const app = document.getElementById("app");
  if (!app) return;
  app.replaceChildren(renderReview(ctx, mode));
  (app.querySelector<HTMLElement>(".review-card .word") ?? app.querySelector<HTMLElement>(".review-page h2"))?.focus();
}
