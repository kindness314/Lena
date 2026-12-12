import type { Ctx } from "../app";
import { makeMsg } from "./messages";
import { wordHome } from "./game";
import { recordWordOutcome, removePendingChat } from "./review";
import { sceneForState } from "./scenes";
import { localDay } from "./random";
import type { Msg, Word } from "./types";
import { activeBookId, DEFAULT_BOOK } from "./wordbooks";

export function currentMsg(ctx: Ctx): Msg | undefined {
  return ctx.state.chat.msgs[ctx.state.chat.idx];
}

/** 两次作答之间的最短间隔；答完会立刻重渲染，下一题的选项常落在同一坐标，连点会替下一题作答。 */
const TAP_GUARD_MS = 400;
let lastAnswerTap = 0;

export function answerTapAllowed(now = Date.now()): boolean {
  if (now - lastAnswerTap < TAP_GUARD_MS) return false;
  lastAnswerTap = now;
  return true;
}

export function answerCurrent(
  ctx: Ctx,
  pick: number,
  expectId?: string,
): { msg: Msg; correct: boolean } | null {
  const st = ctx.state;
  const msg = currentMsg(ctx);
  if (!msg) return null;
  // 闭包里的题已经被答掉时不再作答，避免陈旧点击落到下一题
  if (expectId !== undefined && msg.id !== expectId) return null;

  const now = Date.now();
  const correct = pick === msg.correct;
  msg.picked = pick;
  st.chat.idx++;
  if (st.chat.idx >= st.chat.msgs.length) st.tasks[st.chat.day] = true;
  // 先同步清理其他词书暂存的同名待答词与 gameQueue，再由 recordWordOutcome 统一落盘
  if (ctx.state.bookChats) {
    removePendingChat({ ...ctx, state: { ...ctx.state, chat: { day: "", msgs: [], idx: 0 } } }, msg.w);
  } else {
    const qIdx = ctx.state.gameQueue.indexOf(msg.w);
    if (qIdx >= 0) ctx.state.gameQueue.splice(qIdx, 1);
  }
  recordWordOutcome(ctx, msg.w, correct, now, { keepChat: true });
  return { msg, correct };
}

export function feedbackText(msg: Msg): string {
  const answer = `「${msg.zh}」`;
  if (msg.picked === undefined) return `是${answer}。`;
  if (msg.picked === msg.correct) return `对，就是${answer}。`;
  return `这个词是${answer}。你选的「${msg.opts[msg.picked] ?? "?"}」是别的意思。`;
}

export function addMore(ctx: Ctx, count = 5): number {
  const st = ctx.state;
  const seen = new Set(st.chat.msgs.map((m) => m.w));
  const pool = activeBookId(st) === DEFAULT_BOOK ? new Set(sceneForState(st, st.chat.day).theme) : undefined;
  let added = 0;
  for (const word of ctx.words) {
    if (added >= count) break;
    if (Object.hasOwn(st.words, word.w) || seen.has(word.w) || (pool && !pool.has(word.w))) continue;
    st.chat.msgs.push(makeMsg(word, ctx.words, ctx.sentences, `${st.chat.day}:more:${word.w}`));
    added++;
  }
  if (added > 0) ctx.save();
  return added;
}

export function enqueueWord(ctx: Ctx, word: Word, forceAnyPool = false): boolean {
  const st = ctx.state;
  if (!ctx.targets.has(word.id)) return false;
  if (!forceAnyPool && activeBookId(st) === DEFAULT_BOOK && wordHome(word.w) !== "story") return false;
  if (st.chat.day !== localDay(Date.now())) ctx.regen();
  if (st.chat.msgs.some((m) => m.w === word.w)) return false;
  st.chat.msgs.push(makeMsg(word, ctx.words, ctx.sentences, `${st.chat.day}:read:${word.w}`));
  ctx.save();
  return true;
}

export function enqueueGame(ctx: Ctx, word: Word, forceAnyPool = false): boolean {
  const st = ctx.state;
  if (!ctx.targets.has(word.id)) return false;
  if (!forceAnyPool && activeBookId(st) === DEFAULT_BOOK && wordHome(word.w) !== "game") return false;
  if (st.gameQueue.includes(word.w)) return false;
  st.gameQueue.push(word.w);
  if (st.gameQueue.length > 200) st.gameQueue.splice(0, st.gameQueue.length - 200);
  ctx.save();
  return true;
}
