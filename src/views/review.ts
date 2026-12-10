import { h } from "../core/dom";
import type { Ctx } from "../app";
import {
  answerReview,
  dueCount,
  formatDue,
  nextDueAt,
  pendingChatWords,
  REVIEW_BATCH,
  reviewQueue,
} from "../core/review";
import { describeProgress, progressStats } from "../core/progress";
import { feedbackText } from "../core/session";
import type { Msg } from "../core/types";
import { highlight } from "./parts";
import { shell, updateReviewBadge } from "./shell";

function reviewCard(ctx: Ctx, msg: Msg): HTMLElement {
  const children: (Node | string)[] = [
    h(
      "div",
      { class: "word-line" },
      h("div", { class: "word", text: msg.w, attrs: { tabindex: "-1", lang: "en" } }),
      msg.ph ? h("span", { class: "word-ph", text: `/${msg.ph}/` }) : null,
    ),
  ];
  if (msg.en) children.push(h("div", { class: "en" }, ...highlight(ctx, msg.en, msg.w)));
  children.push(h("div", { class: "ask", text: "它是什么意思？" }));
  children.push(h("div", { class: "review-progress muted", text: describeProgress(ctx.state.words[msg.w]) }));
  return h("section", { class: "card review-card" }, ...children);
}

export function renderReview(ctx: Ctx): HTMLElement {
  const now = Date.now();
  const queue = reviewQueue(ctx, now);
  const totalDue = dueCount(ctx, now);
  const stats = progressStats(ctx.words, ctx.state.words, now);
  const body = h("div", { class: "page review-page" });

  if (queue.length === 0) {
    const seen = stats.touched;
    const next = nextDueAt(ctx.words, ctx.state.words, now);
    body.append(
      h(
        "section",
        { class: "card stack" },
        h("h2", { text: seen === 0 ? "还没有复习记录。" : "现在没有到期的词。", attrs: { tabindex: "-1" } }),
        h(
          "p",
          {
            class: "muted",
            text:
              seen === 0
                ? "先去聊天答几题，之后可以在这里复习。"
                : next !== null
                  ? `下一个词将在 ${formatDue(next, now)}到期。`
                  : "答过的词将在安排的时间回来。",
          },
        ),
        h("div", { class: "row" }, h("a", { class: "chip", text: "去聊天", attrs: { href: "#/chat" } }), h("a", { class: "chip quiet", text: "去小说", attrs: { href: "#/read" } })),
      ),
    );
    return shell({ title: "复习", eyebrow: "SPACED REVIEW", body, tab: "review", due: 0 });
  }

  const counter = h("span", { class: "review-count", text: `1 / ${queue.length}` });
  const fill = h("div", { class: "meter-fill", attrs: { style: "width:0%" } });
  const head = h(
    "div",
    { class: "review-head" },
    h("h2", { text: `这一轮复习 ${queue.length} 个词。` }),
    h(
      "p",
      {
        class: "muted",
        text: totalDue > queue.length
          ? `另有 ${totalDue - queue.length} 个词等下一批。答完可以先看解析。`
          : "答完可以先看解析，再继续。",
      },
    ),
    h(
      "div",
      { class: "review-track" },
      counter,
      h("div", { class: "meter review-meter", attrs: { "aria-hidden": "true" } }, fill),
    ),
  );

  const slot = h("div", { class: "review-slot" });
  let pos = 0;
  let right = 0;
  const started = Date.now();

  const drawSummary = () => {
    const now = Date.now();
    const left = dueCount(ctx, now);
    const nextDue = left === 0 ? nextDueAt(ctx.words, ctx.state.words, now) : null;
    const secs = Math.max(1, Math.round((now - started) / 1000));
    const rate = Math.round((right / queue.length) * 100);
    const heading = h("h2", { text: `这一轮 ${queue.length} 个词复习完了。`, attrs: { tabindex: "-1" } });
    updateReviewBadge(left);
    slot.replaceChildren(
      h(
        "section",
        { class: "card stack review-summary" },
        heading,
        h("p", { class: "muted", text: `答对 ${right} / 答错 ${queue.length - right} · 正确率 ${rate}% · 用时 ${secs} 秒` }),
        left > 0
          ? h("p", { class: "muted", text: `还有 ${left} 个词到期，随时可以再来一批。` })
          : h("p", { class: "muted", text: nextDue === null
            ? "复习完成，当前没有到期的词。"
            : `复习完成，下一个词将在 ${formatDue(nextDue, now)}到期。` }),
        h(
          "div",
          { class: "row" },
          left > 0 ? h("button", {
            class: "chip",
            text: `再刷一批 · ${Math.min(left, REVIEW_BATCH)} 个`,
            attrs: { type: "button" },
            on: { click: () => rerender(ctx) },
          }) : null,
          h("a", { class: left > 0 ? "chip quiet" : "chip", text: "回聊天", attrs: { href: "#/chat" } }),
        ),
      ),
    );
    heading.focus();
  };

  const drawOne = (focusWord = false) => {
    const msg = queue[pos];
    const inChat = pendingChatWords(ctx).has(msg.w);
    const card = reviewCard(ctx, msg);
    const opts = h("div", { class: "opts" });
    const feedback = h("div", { class: "review-feedback", attrs: { id: "review-answer-feedback" } });
    const chatHint = inChat ? h("p", { class: "muted review-hint", text: "这个词也在今天的聊天里，答完会从聊天队列移除。" }) : null;
    let answered = false;

    const choose = (pick: number) => {
      if (answered) return;
      answered = true;
      const answeredAt = Date.now();
      const result = answerReview(ctx, msg, pick, answeredAt);
      msg.picked = pick;
      if (result.correct) right += 1;
      opts.querySelectorAll<HTMLButtonElement>("button").forEach((button, index) => {
        button.disabled = true;
        button.classList.toggle("correct", index === msg.correct);
        button.classList.toggle("picked", index === pick);
      });
      card.querySelector(".review-progress")?.remove();
      feedback.append(
        h("div", { class: result.correct ? "review-result good" : "review-result bad", text: feedbackText(msg) }),
        h("div", { class: "muted", text: `下次复习 · ${formatDue(result.state.due, answeredAt)}` }),
      );
      fill.style.width = `${Math.round(((pos + 1) / queue.length) * 100)}%`;
      updateReviewBadge(dueCount(ctx, answeredAt));
      chatHint?.remove();
      const next = h("button", {
        class: "chip",
        text: pos + 1 < queue.length ? "下一题" : "查看结果",
        attrs: { type: "button", "aria-describedby": feedback.id },
        on: { click: () => {
          pos += 1;
          if (pos < queue.length) {
            counter.textContent = `${pos + 1} / ${queue.length}`;
            drawOne(true);
          } else drawSummary();
        } },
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

    slot.replaceChildren(
      card,
      opts,
      feedback,
      ...(chatHint ? [chatHint] : []),
    );
    if (focusWord) card.querySelector<HTMLElement>(".word")?.focus();
  };

  drawOne();
  body.append(head, slot);

  return shell({
    title: "复习",
    eyebrow: `REVIEW · ${totalDue} 个到期`,
    body,
    tab: "review",
    due: totalDue,
  });
}

function rerender(ctx: Ctx): void {
  const app = document.getElementById("app");
  if (!app) return;
  app.replaceChildren(renderReview(ctx));
  (app.querySelector<HTMLElement>(".review-card .word") ?? app.querySelector<HTMLElement>(".review-page h2"))?.focus();
}
