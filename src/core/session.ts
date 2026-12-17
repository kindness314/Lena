import type { Ctx } from "../app";
import { SHARED_SPEC } from "../shared/spec";
import { isSafeDictKey } from "./json-guard";
import { makeMsg } from "./messages";
import { wordHome } from "./game";
import { recordWordOutcome, removePendingChat } from "./review";
import { sceneForState } from "./scenes";
import { localDay } from "./random";
import type { InboxItem, InboxSource, Msg, Word } from "./types";
import { activeBookId, DEFAULT_BOOK } from "./wordbooks";
import { resolveWordEntry } from "./word-resolver";

export function currentMsg(ctx: Ctx): Msg | undefined {
  return ctx.state.chat.msgs[ctx.state.chat.idx];
}

/** 两次作答之间的最短间隔；答完会立刻重渲染，下一题的选项常落在同一坐标，连点会替下一题作答。 */
const TAP_GUARD_MS = 400;
let lastAnswerTap = 0;

export function answerTapAllowed(now = Date.now()): boolean {
  if (now >= lastAnswerTap && now - lastAnswerTap < TAP_GUARD_MS) return false;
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
  removePendingChat(ctx, msg.w, { skipCurrentChat: true });
  recordWordOutcome(ctx, msg.w, correct, now, { keepChat: true });
  return { msg, correct };
}

export function feedbackText(msg: Msg): string {
  const answer = `「${msg.zh}」`;
  if (msg.picked === undefined) return `是${answer}。`;
  if (msg.picked === msg.correct) return `对，就是${answer}。`;
  return `这个词是${answer}。你选的「${msg.opts[msg.picked] ?? "?"}」是别的意思。`;
}

const MAX_CHAT_MSGS = 200;

export function addMore(ctx: Ctx, count = 5): number {
  const st = ctx.state;
  const room = Math.max(0, MAX_CHAT_MSGS - st.chat.msgs.length);
  if (room === 0) return 0;
  const limit = Math.min(count, room);
  const seen = new Set(st.chat.msgs.map((m) => m.w));
  const pool = activeBookId(st) === DEFAULT_BOOK ? new Set(sceneForState(st, st.chat.day).theme) : undefined;
  let added = 0;
  const pushWord = (word: Word): void => {
    seen.add(word.w);
    st.chat.msgs.push(makeMsg(word, ctx.words, ctx.sentences, `${st.chat.day}:more:${word.w}`));
    added++;
  };
  for (const item of st.inbox ?? []) {
    if (added >= limit) break;
    if (Object.hasOwn(st.words, item.w) || seen.has(item.w)) continue;
    const resolved = resolveWordEntry(item.w, ctx.words, ctx.lookup);
    if (resolved) pushWord(resolved);
  }
  if (pool) {
    for (const word of ctx.words) {
      if (added >= limit) break;
      if (Object.hasOwn(st.words, word.w) || seen.has(word.w) || !pool.has(word.w)) continue;
      pushWord(word);
    }
  }
  for (const word of ctx.words) {
    if (added >= limit) break;
    if (Object.hasOwn(st.words, word.w) || seen.has(word.w)) continue;
    pushWord(word);
  }
  if (added > 0) ctx.save();
  return added;
}

/** 加入持久生词本（跨天保留，优先进入每日新词；上限 500 条 FIFO）。 */
export function enqueueInbox(
  ctx: Ctx,
  wordKey: string,
  opts?: { source?: InboxSource; ctxEn?: string; ctxZh?: string; now?: number },
): boolean {
  const clean = wordKey.trim().slice(0, 80);
  if (!clean || !isSafeDictKey(clean, 80)) return false;
  const st = ctx.state;
  const list = (st.inbox ??= []);
  if (list.some((item) => item.w === clean)) return false;
  const entry: InboxItem = {
    w: clean,
    addedAt: Math.trunc(opts?.now ?? Date.now()),
    ...(opts?.source ? { source: opts.source } : {}),
    ...(opts?.ctxEn?.trim() ? { ctxEn: opts.ctxEn.trim().slice(0, 500) } : {}),
    ...(opts?.ctxZh?.trim() ? { ctxZh: opts.ctxZh.trim().slice(0, 500) } : {}),
  };
  list.push(entry);
  if (list.length > SHARED_SPEC.inboxMax) list.splice(0, list.length - SHARED_SPEC.inboxMax);
  ctx.save();
  return true;
}

export function removeInbox(ctx: Ctx, wordKey: string): boolean {
  const list = ctx.state.inbox;
  if (!list?.length) return false;
  const idx = list.findIndex((item) => item.w === wordKey);
  if (idx < 0) return false;
  list.splice(idx, 1);
  if (list.length === 0) delete ctx.state.inbox;
  ctx.save();
  return true;
}

export function enqueueWords(
  ctx: Ctx,
  words: readonly Word[],
  forceAnyPool = false,
  inboxMeta?: { source?: InboxSource; ctxEn?: string; ctxZh?: string },
): number {
  if (words.length === 0) return 0;
  const st = ctx.state;
  if (st.chat.day !== localDay(Date.now())) ctx.regen();
  const room = Math.max(0, MAX_CHAT_MSGS - st.chat.msgs.length);
  const existing = new Set(st.chat.msgs.map((m) => m.w));
  const isDefaultBook = activeBookId(st) === DEFAULT_BOOK;
  let added = 0;
  let inboxChanged = false;
  const now = Date.now();
  for (const word of words) {
    const allowed = forceAnyPool || ctx.targets.has(word.id);
    if (!allowed) continue;
    if (!forceAnyPool && isDefaultBook && wordHome(word.w) !== "story") continue;
    // 同步持久化到生词本（未学过时跨天不丢失）
    if (!Object.hasOwn(st.words, word.w)) {
      const list = (st.inbox ??= []);
      if (!list.some((item) => item.w === word.w)) {
        list.push({
          w: word.w,
          addedAt: now,
          source: inboxMeta?.source ?? "read",
          ...(inboxMeta?.ctxEn?.trim() ? { ctxEn: inboxMeta.ctxEn.trim().slice(0, 500) } : {}),
          ...(inboxMeta?.ctxZh?.trim() ? { ctxZh: inboxMeta.ctxZh.trim().slice(0, 500) } : {}),
        });
        if (list.length > SHARED_SPEC.inboxMax) list.splice(0, list.length - SHARED_SPEC.inboxMax);
        inboxChanged = true;
      }
    }
    if (added >= room || existing.has(word.w)) continue;
    existing.add(word.w);
    st.chat.msgs.push(makeMsg(word, ctx.words, ctx.sentences, `${st.chat.day}:read:${word.w}`));
    added++;
  }
  if (added > 0 || inboxChanged) ctx.save();
  return added;
}

export function enqueueWord(
  ctx: Ctx,
  word: Word,
  forceAnyPool = false,
  inboxMeta?: { source?: InboxSource; ctxEn?: string; ctxZh?: string },
): boolean {
  return enqueueWords(ctx, [word], forceAnyPool, inboxMeta) > 0;
}

export function enqueueGame(
  ctx: Ctx,
  word: Word,
  forceAnyPool = false,
  inboxMeta?: { source?: InboxSource; ctxEn?: string; ctxZh?: string },
): boolean {
  const st = ctx.state;
  if (!forceAnyPool && !ctx.targets.has(word.id)) return false;
  if (!forceAnyPool && activeBookId(st) === DEFAULT_BOOK && wordHome(word.w) !== "game") return false;
  let changed = false;
  if (!Object.hasOwn(st.words, word.w)) {
    const list = (st.inbox ??= []);
    if (!list.some((item) => item.w === word.w)) {
      list.push({
        w: word.w,
        addedAt: Date.now(),
        source: inboxMeta?.source ?? "game",
        ...(inboxMeta?.ctxEn?.trim() ? { ctxEn: inboxMeta.ctxEn.trim().slice(0, 500) } : {}),
        ...(inboxMeta?.ctxZh?.trim() ? { ctxZh: inboxMeta.ctxZh.trim().slice(0, 500) } : {}),
      });
      if (list.length > SHARED_SPEC.inboxMax) list.splice(0, list.length - SHARED_SPEC.inboxMax);
      changed = true;
    }
  }
  if (!st.gameQueue.includes(word.w)) {
    st.gameQueue.push(word.w);
    if (st.gameQueue.length > 200) st.gameQueue.splice(0, st.gameQueue.length - 200);
    changed = true;
    ctx.save();
    return true;
  }
  if (changed) ctx.save();
  return false;
}
