import type { Goal, InboxItem, InboxSource, Msg, ReviewLogEntry, State, WordState } from "./types";
import { SHARED_SPEC } from "../shared/spec";
import { isSafeDictKey, validateJsonStructureBounds } from "./json-guard";
import { freshStory, sanitizeStory } from "./story-model";
import { STORAGE_KEYS } from "./storage-keys";
import { BOOK_IDS, DEFAULT_BOOK, isBookId } from "./wordbooks";

export const STORAGE_KEY: string = STORAGE_KEYS.state;

export interface StateTruncationReport {
  words: number;
  reads: number;
  tasks: number;
  goals: number;
  visitDays: number;
  gameQueue: number;
  inbox: number;
  log: number;
}

export function defaultState(): State {
  return {
    v: 1,
    words: {},
    chat: { day: "", msgs: [], idx: 0 },
    storySeen: 0,
    storySceneId: "",
    story: freshStory(),
    goals: [],
    settings: { quota: 12, newCap: 8, sound: true },
    reads: {},
    tasks: {},
    gameQueue: [],
  };
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return Boolean(value) && typeof value === "object" && !Array.isArray(value);
}

function numberIn(value: unknown, min: number, max: number, fallback: number): number {
  if (typeof value !== "number" || !Number.isFinite(value)) return fallback;
  return Math.min(max, Math.max(min, Math.trunc(value)));
}

const MAX_CHAT_MSGS = 200;
const MAX_MSG_OPTS = 8;
const MAX_EPOCH_MS = 4_102_444_800_000; // 2100-01-01T00:00:00Z
const MAX_COUNTER = 1_000_000;

function sanitizeMsg(value: unknown, index: number): Msg | null {
  if (!isRecord(value) || typeof value.w !== "string" || !value.w.trim()) return null;
  if (!Array.isArray(value.opts) || value.opts.length < 2) return null;
  const rawOpts = value.opts.slice(0, MAX_MSG_OPTS);
  if (!rawOpts.every((opt) => typeof opt === "string")) return null;
  if (typeof value.zh !== "string" || !value.zh) return null;
  if (
    typeof value.correct !== "number" ||
    !Number.isInteger(value.correct) ||
    value.correct < 0 ||
    value.correct >= rawOpts.length
  ) {
    return null;
  }
  const opts = rawOpts.map((opt) => (opt as string).slice(0, 200));
  const correct = value.correct;
  const w = value.w.trim().slice(0, 80);
  if (!isSafeDictKey(w, 80)) return null;
  const msg: Msg = {
    id: typeof value.id === "string" && value.id ? value.id.slice(0, 120) : `${w}:import:${index}`,
    w,
    en: typeof value.en === "string" ? value.en.slice(0, 500) : "",
    zh: value.zh.slice(0, 300),
    opts,
    correct,
  };
  if (typeof value.ph === "string") msg.ph = value.ph.slice(0, 80);
  if (msg.en && typeof value.exampleZh === "string" && value.exampleZh.trim()) msg.exampleZh = value.exampleZh.slice(0, 500);
  if (typeof value.picked === "number" && Number.isInteger(value.picked) && value.picked >= 0 && value.picked < msg.opts.length) {
    msg.picked = value.picked;
  }
  return msg;
}

const MAX_WORDS = 30_000;
const MAX_READS = 5_000;
const MAX_TASKS = 5_000;
const MAX_GOALS = 200;
const MAX_VISIT_DAYS = 400;
const MAX_INBOX = SHARED_SPEC.inboxMax;
export const MAX_REVIEW_LOG = 5_000;
const VALID_INBOX_SOURCES = new Set<InboxSource>(["read", "chat", "voice", "game", "manual"]);

function sanitizeWordState(value: unknown): WordState | null {
  if (!isRecord(value)) return null;
  if (typeof value.due !== "number" || !Number.isFinite(value.due)) return null;
  const out: WordState = {
    box: numberIn(value.box, 0, 5, 0),
    due: Math.min(MAX_EPOCH_MS, Math.max(0, Math.trunc(value.due))),
    seen: numberIn(value.seen, 0, MAX_COUNTER, 0),
    wrong: numberIn(value.wrong, 0, MAX_COUNTER, 0),
  };
  if (typeof value.s === "number" && Number.isFinite(value.s) && value.s > 0) {
    out.s = Math.min(365, Math.round(value.s * 10) / 10);
  }
  if (typeof value.d === "number" && Number.isFinite(value.d)) {
    out.d = Math.min(10, Math.max(1, Math.round(value.d * 10) / 10));
  }
  if (typeof value.lapses === "number" && Number.isFinite(value.lapses) && value.lapses >= 0) {
    out.lapses = Math.min(MAX_COUNTER, Math.trunc(value.lapses));
  }
  if (typeof value.last === "number" && Number.isFinite(value.last) && value.last >= 0) {
    out.last = Math.min(MAX_EPOCH_MS, Math.trunc(value.last));
  }
  return out;
}

function sanitizeGoal(value: unknown, index: number): Goal | null {
  if (!isRecord(value)) return null;
  if (typeof value.name !== "string" || !value.name.trim()) return null;
  if (typeof value.date !== "string" || value.date.length > 32 || Number.isNaN(+new Date(value.date))) return null;
  return {
    id: typeof value.id === "string" && value.id ? value.id.slice(0, 64) : `goal:${index}`,
    name: value.name.trim().slice(0, 80),
    date: value.date.slice(0, 32),
  };
}

function sanitizeChat(chat: Record<string, unknown> & { msgs: unknown[] }, fallbackDay: string): State["chat"] {
  const msgs = chat.msgs.slice(0, MAX_CHAT_MSGS).map(sanitizeMsg).filter((msg): msg is Msg => msg !== null);
  const rawDay = typeof chat.day === "string" ? chat.day.trim() : "";
  const day = rawDay === "" || /^\d{4}-\d{2}-\d{2}$/.test(rawDay) ? rawDay : fallbackDay;
  return {
    day,
    msgs,
    idx: numberIn(chat.idx, 0, msgs.length, 0),
  };
}

function hasChat(value: unknown): value is Record<string, unknown> & { msgs: unknown[] } {
  return isRecord(value) && Array.isArray(value.msgs);
}

export function sanitizeStateWithReport(
  value: unknown,
  fallback = defaultState(),
): { state: State; dropped: StateTruncationReport } {
  if (!isRecord(value) || value.v !== 1) throw new Error("版本不匹配，需要 v1 数据");
  if (!isRecord(value.words)) throw new Error("words 字段缺失");
  if (!hasChat(value.chat)) throw new Error("chat 字段缺失");
  if (!Array.isArray(value.goals)) throw new Error("goals 字段缺失");
  if (!isRecord(value.settings) || typeof value.settings.quota !== "number") throw new Error("settings 字段缺失");

  const dropped: StateTruncationReport = {
    words: 0,
    reads: 0,
    tasks: 0,
    goals: 0,
    visitDays: 0,
    gameQueue: 0,
    inbox: 0,
    log: 0,
  };

  const words: Record<string, WordState> = {};
  let wordCount = 0;
  for (const key in value.words) {
    if (!Object.hasOwn(value.words, key)) continue;
    if (wordCount >= MAX_WORDS) {
      dropped.words++;
      continue;
    }
    if (!isSafeDictKey(key, 80)) {
      dropped.words++;
      continue;
    }
    const state = sanitizeWordState(value.words[key]);
    if (state) {
      words[key] = state;
      wordCount++;
    } else {
      dropped.words++;
    }
  }

  const chat = sanitizeChat(value.chat, fallback.chat.day);
  if (value.chat.msgs.length > 0 && chat.msgs.length === 0) throw new Error("chat.msgs 没有有效记录");
  const goals = value.goals
    .slice(0, MAX_GOALS)
    .map((goal, index) => sanitizeGoal(goal, index))
    .filter((goal): goal is Goal => goal !== null);
  dropped.goals = Math.max(0, value.goals.length - goals.length);

  const reads: Record<string, number> = {};
  if (isRecord(value.reads)) {
    let readCount = 0;
    for (const key in value.reads) {
      if (!Object.hasOwn(value.reads, key)) continue;
      if (readCount >= MAX_READS) {
        dropped.reads++;
        continue;
      }
      if (!isSafeDictKey(key, 96)) {
        dropped.reads++;
        continue;
      }
      const raw = value.reads[key];
      if (typeof raw === "number" && Number.isFinite(raw) && raw >= 0) {
        reads[key] = Math.min(MAX_COUNTER, Math.trunc(raw));
        readCount++;
      } else {
        dropped.reads++;
      }
    }
  }

  const gameQueue: string[] = [];
  if (Array.isArray(value.gameQueue)) {
    for (let i = 0; i < value.gameQueue.length; i++) {
      const raw = value.gameQueue[i];
      if (gameQueue.length >= 200) {
        dropped.gameQueue += value.gameQueue.length - i;
        break;
      }
      if (typeof raw !== "string" || !isSafeDictKey(raw, 80) || gameQueue.includes(raw)) {
        dropped.gameQueue++;
        continue;
      }
      gameQueue.push(raw);
    }
  }

  const tasks: Record<string, boolean> = {};
  if (isRecord(value.tasks)) {
    let taskCount = 0;
    for (const key in value.tasks) {
      if (!Object.hasOwn(value.tasks, key)) continue;
      if (taskCount >= MAX_TASKS) {
        dropped.tasks++;
        continue;
      }
      if (!isSafeDictKey(key, 32)) {
        dropped.tasks++;
        continue;
      }
      const raw = value.tasks[key];
      if (typeof raw === "boolean") {
        tasks[key] = raw;
        taskCount++;
      } else {
        dropped.tasks++;
      }
    }
  }

  const visitDays: string[] = [];
  if (Array.isArray(value.visitDays)) {
    const seenDays = new Set<string>();
    for (let i = 0; i < value.visitDays.length; i++) {
      const raw = value.visitDays[i];
      if (visitDays.length >= MAX_VISIT_DAYS) {
        dropped.visitDays += value.visitDays.length - i;
        break;
      }
      if (typeof raw !== "string" || !/^\d{4}-\d{2}-\d{2}$/.test(raw) || seenDays.has(raw)) {
        dropped.visitDays++;
        continue;
      }
      seenDays.add(raw);
      visitDays.push(raw);
    }
  }

  const inbox: InboxItem[] = [];
  if (Array.isArray(value.inbox)) {
    const validInbox: InboxItem[] = [];
    const seenInbox = new Set<string>();
    for (const raw of value.inbox) {
      if (!isRecord(raw) || typeof raw.w !== "string") {
        dropped.inbox++;
        continue;
      }
      const w = raw.w.trim().slice(0, 80);
      if (!w || !isSafeDictKey(w, 80) || seenInbox.has(w)) {
        dropped.inbox++;
        continue;
      }
      seenInbox.add(w);
      const addedAt =
        typeof raw.addedAt === "number" && Number.isFinite(raw.addedAt) && raw.addedAt >= 0
          ? Math.min(MAX_EPOCH_MS, Math.trunc(raw.addedAt))
          : 0;
      const item: InboxItem = { w, addedAt };
      if (typeof raw.source === "string" && VALID_INBOX_SOURCES.has(raw.source as InboxSource)) {
        item.source = raw.source as InboxSource;
      }
      if (typeof raw.ctxEn === "string" && raw.ctxEn.trim()) item.ctxEn = raw.ctxEn.trim().slice(0, 500);
      if (typeof raw.ctxZh === "string" && raw.ctxZh.trim()) item.ctxZh = raw.ctxZh.trim().slice(0, 500);
      validInbox.push(item);
    }
    if (validInbox.length > MAX_INBOX) {
      dropped.inbox += validInbox.length - MAX_INBOX;
      inbox.push(...validInbox.slice(validInbox.length - MAX_INBOX));
    } else {
      inbox.push(...validInbox);
    }
  }

  const rawQuota = value.settings.quota;
  const quota = numberIn(rawQuota, SHARED_SPEC.quotaMin, SHARED_SPEC.quotaMax, fallback.settings.quota);
  const settings = {
    quota,
    newCap: numberIn(value.settings.newCap, 1, quota, Math.min(fallback.settings.newCap, quota)),
    sound: typeof value.settings.sound === "boolean" ? value.settings.sound : fallback.settings.sound,
  } as State["settings"];
  if (typeof value.settings.sfx === "boolean") settings.sfx = value.settings.sfx;
  if (value.settings.theme === "auto" || value.settings.theme === "light" || value.settings.theme === "dark") {
    settings.theme = value.settings.theme;
  }
  if (typeof value.settings.blindChat === "boolean") settings.blindChat = value.settings.blindChat;
  if (isBookId(value.settings.book)) settings.book = value.settings.book;

  const activeBook = settings.book ?? DEFAULT_BOOK;
  const bookChats: NonNullable<State["bookChats"]> = {};
  if (isRecord(value.bookChats)) {
    for (const id of BOOK_IDS) {
      const saved = value.bookChats[id];
      if (!isRecord(saved) || !hasChat(saved.chat) || id === activeBook) continue;
      if (typeof saved.chat.day !== "string" || !/^\d{4}-\d{2}-\d{2}$/.test(saved.chat.day)) continue;
      // 保留同日或更新日期（如离线回退默认词书在次日生成的新聊天）及 chat.day 为空时的有效当天暂存；更早过期项在加载或 ensureDay 清理
      if (chat.day && saved.chat.day < chat.day) continue;
      const savedChat = sanitizeChat(saved.chat, "");
      bookChats[id] = { chat: savedChat, storySeen: numberIn(saved.storySeen, 0, savedChat.msgs.length, 0) };
    }
  }

  const log: ReviewLogEntry[] = [];
  if (Array.isArray(value.log)) {
    const valid: ReviewLogEntry[] = [];
    for (const raw of value.log) {
      if (!Array.isArray(raw) || raw.length !== 4) {
        dropped.log++;
        continue;
      }
      const [w, ts, rating, intervalDays] = raw as unknown[];
      if (
        typeof w !== "string" ||
        !isSafeDictKey(w, 80) ||
        typeof ts !== "number" ||
        !Number.isFinite(ts) ||
        ts < 0 ||
        (rating !== 0 && rating !== 1 && rating !== 2 && rating !== 3) ||
        typeof intervalDays !== "number" ||
        !Number.isFinite(intervalDays) ||
        intervalDays < 0
      ) {
        dropped.log++;
        continue;
      }
      valid.push([w, Math.min(MAX_EPOCH_MS, Math.trunc(ts)), rating, Math.min(3650, Math.round(intervalDays * 10) / 10)]);
    }
    if (valid.length > MAX_REVIEW_LOG) {
      dropped.log += valid.length - MAX_REVIEW_LOG;
      log.push(...valid.slice(valid.length - MAX_REVIEW_LOG));
    } else {
      log.push(...valid);
    }
  }

  return {
    state: {
      v: 1,
      words,
      chat,
      ...(Object.keys(bookChats).length > 0 ? { bookChats } : {}),
      storySeen: numberIn(value.storySeen, 0, chat.msgs.length, 0),
      storySceneId: typeof value.storySceneId === "string" ? value.storySceneId.slice(0, 120) : "",
      story: sanitizeStory(value.story),
      goals,
      settings,
      reads,
      tasks,
      ...(visitDays.length > 0 ? { visitDays } : {}),
      gameQueue,
      ...(inbox.length > 0 ? { inbox } : {}),
      ...(log.length > 0 ? { log } : {}),
    },
    dropped,
  };
}

export function sanitizeState(value: unknown, fallback = defaultState()): State {
  return sanitizeStateWithReport(value, fallback).state;
}

export function ensureDay(state: State, day: string, gen: () => Msg[]): void {
  if (state.chat.day === day) return;
  state.chat = { day, msgs: gen(), idx: 0 };
  for (const id of BOOK_IDS) {
    if (state.bookChats?.[id]?.chat.day !== day) delete state.bookChats?.[id];
  }
  state.storySeen = 0;
}

export function exportJson(state: State): string {
  return JSON.stringify(state);
}

export function importJson(raw: string): State {
  if (new TextEncoder().encode(raw).byteLength > 6 * 1024 * 1024) throw new Error("备份文件过大（超过 6 MB）");
  validateJsonStructureBounds(raw);
  let parsed: unknown;
  try {
    parsed = JSON.parse(raw);
  } catch {
    throw new Error("不是合法的 JSON");
  }
  return sanitizeState(parsed);
}
