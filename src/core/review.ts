import type { Ctx } from "../app";
import { isSafeDictKey } from "./json-guard";
import { makeMsg } from "./messages";
import { isTouched } from "./progress";
import { localDay } from "./random";
import { answerBox, rateBox, type RateOptions, type RecallRating } from "./srs";
import { MAX_REVIEW_LOG } from "./state";
import type { Msg, ReviewLogEntry, State, Word, WordState } from "./types";
import { BOOK_IDS } from "./wordbooks";

export type ReviewMode = "due" | "mistakes" | "recent";

/** 记录今日来访足迹（无断签惩罚，只保留最近 90 天来过的日期）。 */
export function touchVisitDay(state: State, now = Date.now()): void {
  const day = localDay(now);
  const list = state.visitDays ?? (state.visitDays = []);
  if (list[list.length - 1] === day || list.includes(day)) return;
  list.push(day);
  if (list.length > 90) list.splice(0, list.length - 90);
}

export function dueWords(
  words: Word[],
  wordsState: Record<string, WordState>,
  now: number,
): Word[] {
  const byWord = new Map<string, Word>();
  for (const word of words) {
    const state = Object.hasOwn(wordsState, word.w) ? wordsState[word.w] : undefined;
    if (state && isTouched(state) && state.due <= now) byWord.set(word.w, word);
  }
  return [...byWord.values()].sort((a, b) => {
    const da = wordsState[a.w].due;
    const db = wordsState[b.w].due;
    return da - db || a.freq - b.freq || a.w.localeCompare(b.w);
  });
}

/** 错词攻坚池：按历史错误率与错次降序，且自动让已稳定掌握（box >= 4 且错率 < 35%）的词“毕业”。 */
export function mistakeWords(
  words: Word[],
  wordsState: Record<string, WordState>,
): Word[] {
  const byWord = new Map<string, Word>();
  for (const word of words) {
    const state = Object.hasOwn(wordsState, word.w) ? wordsState[word.w] : undefined;
    if (!state || state.wrong <= 0) continue;
    const errRate = state.wrong / Math.max(1, state.seen + state.wrong);
    if (state.box >= 4 && errRate < 0.35) continue;
    byWord.set(word.w, word);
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

export function pendingChatWords(ctx: Ctx, now = Date.now()): Set<string> {
  if (ctx.state.chat.day && ctx.state.chat.day !== localDay(now)) return new Set();
  return new Set(ctx.state.chat.msgs.slice(ctx.state.chat.idx).map((msg) => msg.w));
}

/** 90 秒微批次复习默认题量：先轻松刷完 8 个词，随时可再来一组或无压停下。 */
export const REVIEW_BATCH = 8;

export function dueCount(ctx: Ctx, now = Date.now()): number {
  const wordsState = ctx.state.words;
  const seen = new Set<string>();
  let count = 0;
  for (const word of ctx.words) {
    if (seen.has(word.w)) continue;
    const state = Object.hasOwn(wordsState, word.w) ? wordsState[word.w] : undefined;
    if (state && isTouched(state) && state.due <= now) {
      seen.add(word.w);
      count++;
    }
  }
  return count;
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

function stripFromChat(chat: State["chat"], word: string): number {
  let removed = 0;
  for (let i = chat.idx; i < chat.msgs.length; i++) {
    if (chat.msgs[i]!.w !== word) continue;
    chat.msgs.splice(i, 1);
    removed++;
    i--;
  }
  return removed;
}

/**
 * 清理当前聊天队列、其他词书暂存的今日 `bookChats` 待答队列，以及 `gameQueue` 中的重复词，
 * 确保跨词书/跨模块学习同一共享词时不会重复记账。
 */
export { formatDue } from "./format";

export function removePendingChat(
  ctx: Ctx,
  word: string,
  opts?: { skipCurrentChat?: boolean },
): number {
  let removed = opts?.skipCurrentChat ? 0 : stripFromChat(ctx.state.chat, word);
  if (ctx.state.bookChats) {
    for (const id of BOOK_IDS) {
      const saved = ctx.state.bookChats[id];
      if (saved) removed += stripFromChat(saved.chat, word);
    }
  }
  const qIdx = ctx.state.gameQueue.indexOf(word);
  if (qIdx >= 0) ctx.state.gameQueue.splice(qIdx, 1);
  return removed;
}

/**
 * 全站统一词汇作答写入入口（供聊天 / 复习 / 游戏 / 任务簿共用）：
 * 同步处理到期与提前巩固、跨词书排重、足迹记录与存档。
 */
export function recordWordOutcome(
  ctx: Ctx,
  word: string,
  outcome: RecallRating | boolean,
  now = Date.now(),
  opts?: RateOptions & { keepChat?: boolean },
): { correct: boolean; state: WordState; prev?: WordState } {
  if (!isSafeDictKey(word, 80)) {
    return { correct: false, state: { box: 0, due: now, seen: 0, wrong: 0 }, prev: undefined };
  }
  const prev = Object.hasOwn(ctx.state.words, word) ? ctx.state.words[word] : undefined;
  const base: WordState = prev ?? { box: 0, due: now, seen: 0, wrong: 0 };
  const isEarly = opts?.early ?? Boolean(prev && isTouched(prev) && prev.due > now);
  let next: WordState;
  let correct: boolean;

  if (typeof outcome === "boolean") {
    correct = outcome;
    if (outcome && isEarly) {
      next = rateBox(base, "good", now, { ...opts, early: true });
    } else if (!outcome && opts?.softLapse) {
      next = rateBox(base, "again", now, { ...opts, softLapse: true });
    } else {
      next = answerBox(base, outcome, now);
    }
  } else {
    correct = outcome !== "again";
    next = rateBox(base, outcome, now, { ...opts, early: isEarly });
  }

  ctx.state.words[word] = next;
  const ratingCode: 0 | 1 | 2 | 3 =
    outcome === false || outcome === "again"
      ? 0
      : outcome === "hard"
        ? 1
        : outcome === "easy"
          ? 3
          : 2;
  const intervalDays =
    prev?.last !== undefined && prev.last > 0 && now >= prev.last
      ? Math.min(3650, Math.round(((now - prev.last) / 86_400_000) * 10) / 10)
      : 0;
  const log = (ctx.state.log ??= []);
  const entry: ReviewLogEntry = [word, Math.trunc(now), ratingCode, intervalDays];
  log.push(entry);
  if (log.length > MAX_REVIEW_LOG) log.splice(0, log.length - MAX_REVIEW_LOG);

  touchVisitDay(ctx.state, now);
  if (!opts?.keepChat) removePendingChat(ctx, word);
  ctx.save();
  return { correct, state: next, prev };
}

export function answerReview(
  ctx: Ctx,
  msg: Msg,
  pick: number,
  now = Date.now(),
): { correct: boolean; state: WordState; prev?: WordState } {
  const correct = pick === msg.correct;
  return recordWordOutcome(ctx, msg.w, correct, now);
}

/** 闪卡四档回忆评分：记录 SRS 间隔，并在到期/错词复习时同步清理今日重复聊天词。 */
export function rateReview(
  ctx: Ctx,
  msg: Msg,
  rating: RecallRating,
  now = Date.now(),
): { rating: RecallRating; correct: boolean; state: WordState; prev?: WordState } {
  const res = recordWordOutcome(ctx, msg.w, rating, now);
  return { rating, ...res };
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
    if (state && isTouched(state) && state.due > now) next = Math.min(next, state.due);
  }
  return Number.isFinite(next) ? next : null;
}
