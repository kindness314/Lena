import type { Ctx } from "../app";
import { makeMsg } from "./messages";
import { isTouched } from "./progress";
import { answerBox, rateBox, type RecallRating } from "./srs";
import type { Msg, Word, WordState } from "./types";

export type ReviewMode = "due" | "mistakes" | "recent";

export function dueWords(
  words: Word[],
  wordsState: Record<string, WordState>,
  now: number,
): Word[] {
  const byWord = new Map<string, Word>();
  for (const word of words) {
    const state = Object.hasOwn(wordsState, word.w) ? wordsState[word.w] : undefined;
    if (state && state.due <= now) byWord.set(word.w, word);
  }
  return [...byWord.values()].sort((a, b) => {
    const da = wordsState[a.w].due;
    const db = wordsState[b.w].due;
    return da - db || a.freq - b.freq || a.w.localeCompare(b.w);
  });
}

/** 错词攻坚池：按历史错误率与错次降序，随时可针对顽固词反复巩固。 */
export function mistakeWords(
  words: Word[],
  wordsState: Record<string, WordState>,
): Word[] {
  const byWord = new Map<string, Word>();
  for (const word of words) {
    const state = Object.hasOwn(wordsState, word.w) ? wordsState[word.w] : undefined;
    if (state && state.wrong > 0) byWord.set(word.w, word);
  }
  return [...byWord.values()].sort((a, b) => {
    const sa = wordsState[a.w]!;
    const sb = wordsState[b.w]!;
    const ra = sa.wrong / Math.max(1, sa.seen + sa.wrong);
    const rb = sb.wrong / Math.max(1, sb.seen + sb.wrong);
    return rb - ra || sb.wrong - sa.wrong || a.freq - b.freq || a.w.localeCompare(b.w);
  });
}

/** 今日巩固 / 提前温习池：已学过但尚未到期的词（按最近即将到期优先，涵盖刚学新词）。 */
export function recentWords(
  words: Word[],
  wordsState: Record<string, WordState>,
  now: number,
): Word[] {
  const byWord = new Map<string, Word>();
  for (const word of words) {
    const state = Object.hasOwn(wordsState, word.w) ? wordsState[word.w] : undefined;
    if (state && isTouched(state) && state.due > now) byWord.set(word.w, word);
  }
  return [...byWord.values()].sort((a, b) => {
    const sa = wordsState[a.w]!;
    const sb = wordsState[b.w]!;
    return sa.box - sb.box || sa.due - sb.due || a.freq - b.freq || a.w.localeCompare(b.w);
  });
}

export function pendingChatWords(ctx: Ctx): Set<string> {
  return new Set(ctx.state.chat.msgs.slice(ctx.state.chat.idx).map((msg) => msg.w));
}

/** 一轮连刷的题量：到期词多的时候分批处理，不逼人一次清空。 */
export const REVIEW_BATCH = 20;

export function dueCount(ctx: Ctx, now = Date.now()): number {
  return dueWords(ctx.words, ctx.state.words, now).length;
}

export function reviewQueue(ctx: Ctx, now = Date.now(), limit = REVIEW_BATCH): Msg[] {
  return reviewQueueForMode(ctx, "due", now, limit);
}

export function reviewQueueForMode(
  ctx: Ctx,
  mode: ReviewMode,
  now = Date.now(),
  limit = REVIEW_BATCH,
): Msg[] {
  const pool =
    mode === "mistakes"
      ? mistakeWords(ctx.words, ctx.state.words)
      : mode === "recent"
        ? recentWords(ctx.words, ctx.state.words, now)
        : dueWords(ctx.words, ctx.state.words, now);
  return pool
    .slice(0, limit)
    .map((word) =>
      makeMsg(word, ctx.words, ctx.sentences, `review:${mode}:${ctx.state.chat.day}:${word.w}`),
    );
}

// Review and chat share one queue. Answering a due word in review must remove
// the same word from today's remaining chat, otherwise the user sees it twice.
export function removePendingChat(ctx: Ctx, word: string): number {
  const chat = ctx.state.chat;
  let removed = 0;
  for (let i = chat.idx; i < chat.msgs.length; i++) {
    if (chat.msgs[i].w !== word) continue;
    chat.msgs.splice(i, 1);
    removed++;
    i--;
  }
  return removed;
}

export function answerReview(
  ctx: Ctx,
  msg: Msg,
  pick: number,
  now = Date.now(),
): { correct: boolean; state: WordState } {
  const correct = pick === msg.correct;
  const prev = Object.hasOwn(ctx.state.words, msg.w) ? ctx.state.words[msg.w] : { box: 0, due: now, seen: 0, wrong: 0 };
  const state = answerBox(prev, correct, now);
  ctx.state.words[msg.w] = state;
  removePendingChat(ctx, msg.w);
  ctx.save();
  return { correct, state };
}

/** 闪卡四档回忆评分：记录 SRS 间隔，并在到期/错词复习时同步清理今日重复聊天词。 */
export function rateReview(
  ctx: Ctx,
  msg: Msg,
  rating: RecallRating,
  now = Date.now(),
): { rating: RecallRating; correct: boolean; state: WordState } {
  const prev = Object.hasOwn(ctx.state.words, msg.w) ? ctx.state.words[msg.w] : { box: 0, due: now, seen: 0, wrong: 0 };
  const state = rateBox(prev, rating, now);
  ctx.state.words[msg.w] = state;
  removePendingChat(ctx, msg.w);
  ctx.save();
  return { rating, correct: rating !== "again", state };
}

/** 本轮答错/点“忘了”的词隔 2–3 题后重排回流，直到本轮巩固通过。 */
export function requeuePosition(currentPos: number, queueLength: number): number {
  return Math.min(queueLength, currentPos + 3);
}

export function nextDueAt(
  words: Word[],
  wordsState: Record<string, WordState>,
  now: number,
): number | null {
  let next = Infinity;
  for (const word of words) {
    const state = Object.hasOwn(wordsState, word.w) ? wordsState[word.w] : undefined;
    if (state && state.due > now) next = Math.min(next, state.due);
  }
  return Number.isFinite(next) ? next : null;
}

export function formatDue(ms: number, now = Date.now()): string {
  const diff = ms - now;
  if (diff <= 0) return "现在";
  const minutes = Math.ceil(diff / 60_000);
  if (minutes < 60) return `${minutes} 分钟后`;
  const hours = Math.ceil(diff / 3_600_000);
  if (hours < 36) return `${hours} 小时后`;
  const days = Math.ceil(diff / 86_400_000);
  if (days < 30) return `${days} 天后`;
  return new Date(ms).toLocaleDateString("zh-CN", { month: "numeric", day: "numeric" });
}
