import type { Goal, Msg, State, WordState } from "./types";
import { freshStory, sanitizeStory } from "./story-model";
import { BOOK_IDS, DEFAULT_BOOK, isBookId } from "./wordbooks";

export const STORAGE_KEY = "cet6.state.v1";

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

function sanitizeMsg(value: unknown, index: number): Msg | null {
  if (!isRecord(value) || typeof value.w !== "string" || !value.w.trim()) return null;
  if (!Array.isArray(value.opts) || value.opts.length < 2) return null;
  if (!value.opts.every((opt) => typeof opt === "string")) return null;
  if (typeof value.zh !== "string" || !value.zh) return null;
  if (
    typeof value.correct !== "number" ||
    !Number.isInteger(value.correct) ||
    value.correct < 0 ||
    value.correct >= value.opts.length
  ) {
    return null;
  }
  const correct = value.correct;
  const msg: Msg = {
    id: typeof value.id === "string" && value.id ? value.id : `${value.w}:import:${index}`,
    w: value.w,
    en: typeof value.en === "string" ? value.en : "",
    zh: value.zh,
    opts: value.opts as string[],
    correct,
  };
  if (typeof value.ph === "string") msg.ph = value.ph;
  if (msg.en && typeof value.exampleZh === "string" && value.exampleZh.trim()) msg.exampleZh = value.exampleZh;
  if (typeof value.picked === "number" && Number.isInteger(value.picked) && value.picked >= 0 && value.picked < msg.opts.length) {
    msg.picked = value.picked;
  }
  return msg;
}

const FORBIDDEN_KEYS = new Set(["__proto__", "constructor", "prototype"]);
const MAX_WORDS = 30_000;
const MAX_READS = 5_000;
const MAX_TASKS = 5_000;
const MAX_GOALS = 200;
const MAX_VISIT_DAYS = 400;

function sanitizeWordState(value: unknown): WordState | null {
  if (!isRecord(value)) return null;
  if (typeof value.due !== "number" || !Number.isFinite(value.due)) return null;
  const out: WordState = {
    box: numberIn(value.box, 0, 5, 0),
    due: Math.max(0, Math.trunc(value.due)),
    seen: numberIn(value.seen, 0, Number.MAX_SAFE_INTEGER, 0),
    wrong: numberIn(value.wrong, 0, Number.MAX_SAFE_INTEGER, 0),
  };
  if (typeof value.s === "number" && Number.isFinite(value.s) && value.s > 0) {
    out.s = Math.min(365, Math.round(value.s * 10) / 10);
  }
  if (typeof value.d === "number" && Number.isFinite(value.d)) {
    out.d = Math.min(10, Math.max(1, Math.round(value.d * 10) / 10));
  }
  if (typeof value.lapses === "number" && Number.isFinite(value.lapses) && value.lapses >= 0) {
    out.lapses = Math.trunc(value.lapses);
  }
  if (typeof value.last === "number" && Number.isFinite(value.last) && value.last >= 0) {
    out.last = Math.trunc(value.last);
  }
  return out;
}

function sanitizeGoal(value: unknown, index: number): Goal | null {
  if (!isRecord(value)) return null;
  if (typeof value.name !== "string" || !value.name.trim()) return null;
  if (typeof value.date !== "string" || Number.isNaN(+new Date(value.date))) return null;
  return {
    id: typeof value.id === "string" && value.id ? value.id : `goal:${index}`,
    name: value.name.trim(),
    date: value.date,
  };
}

function sanitizeChat(chat: Record<string, unknown> & { msgs: unknown[] }, fallbackDay: string): State["chat"] {
  const msgs = chat.msgs.map(sanitizeMsg).filter((msg): msg is Msg => msg !== null);
  return {
    day: typeof chat.day === "string" ? chat.day : fallbackDay,
    msgs,
    idx: numberIn(chat.idx, 0, msgs.length, 0),
  };
}

function hasChat(value: unknown): value is Record<string, unknown> & { msgs: unknown[] } {
  return isRecord(value) && Array.isArray(value.msgs);
}

export function sanitizeState(value: unknown, fallback = defaultState()): State {
  if (!isRecord(value) || value.v !== 1) throw new Error("版本不匹配，需要 v1 数据");
  if (!isRecord(value.words)) throw new Error("words 字段缺失");
  if (!hasChat(value.chat)) throw new Error("chat 字段缺失");
  if (!Array.isArray(value.goals)) throw new Error("goals 字段缺失");
  if (!isRecord(value.settings) || typeof value.settings.quota !== "number") throw new Error("settings 字段缺失");

  const words: Record<string, WordState> = {};
  let wordCount = 0;
  for (const [key, raw] of Object.entries(value.words)) {
    if (FORBIDDEN_KEYS.has(key) || !key || key.length > 80) continue;
    const state = sanitizeWordState(raw);
    if (state) {
      words[key] = state;
      if (++wordCount >= MAX_WORDS) break;
    }
  }

  const chat = sanitizeChat(value.chat, fallback.chat.day);
  if (value.chat.msgs.length > 0 && chat.msgs.length === 0) throw new Error("chat.msgs 没有有效记录");
  const goals = value.goals
    .slice(0, MAX_GOALS)
    .map((goal, index) => sanitizeGoal(goal, index))
    .filter((goal): goal is Goal => goal !== null);

  const reads: Record<string, number> = {};
  if (isRecord(value.reads)) {
    let readCount = 0;
    for (const [key, raw] of Object.entries(value.reads)) {
      if (FORBIDDEN_KEYS.has(key) || !key || key.length > 96) continue;
      if (typeof raw === "number" && Number.isFinite(raw) && raw >= 0) {
        reads[key] = Math.trunc(raw);
        if (++readCount >= MAX_READS) break;
      }
    }
  }

  const gameQueue: string[] = [];
  if (Array.isArray(value.gameQueue)) {
    for (const raw of value.gameQueue) {
      if (typeof raw !== "string" || !raw || raw.length > 80 || gameQueue.includes(raw)) continue;
      gameQueue.push(raw);
      if (gameQueue.length >= 200) break;
    }
  }

  const tasks: Record<string, boolean> = {};
  if (isRecord(value.tasks)) {
    let taskCount = 0;
    for (const [key, raw] of Object.entries(value.tasks)) {
      if (FORBIDDEN_KEYS.has(key) || !key || key.length > 32) continue;
      if (typeof raw === "boolean") {
        tasks[key] = raw;
        if (++taskCount >= MAX_TASKS) break;
      }
    }
  }

  const visitDays: string[] = [];
  if (Array.isArray(value.visitDays)) {
    const seenDays = new Set<string>();
    for (const raw of value.visitDays) {
      if (typeof raw !== "string" || !/^\d{4}-\d{2}-\d{2}$/.test(raw) || seenDays.has(raw)) continue;
      seenDays.add(raw);
      visitDays.push(raw);
      if (visitDays.length >= MAX_VISIT_DAYS) break;
    }
  }

  const rawQuota = value.settings.quota;
  const quota = rawQuota === 5 || rawQuota === 8 || rawQuota === 12 ? rawQuota : fallback.settings.quota;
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
      if (!isRecord(saved) || !hasChat(saved.chat) || saved.chat.day !== chat.day || id === activeBook) continue;
      const savedChat = sanitizeChat(saved.chat, "");
      bookChats[id] = { chat: savedChat, storySeen: numberIn(saved.storySeen, 0, savedChat.msgs.length, 0) };
    }
  }

  return {
    v: 1,
    words,
    chat,
    ...(Object.keys(bookChats).length > 0 ? { bookChats } : {}),
    storySeen: numberIn(value.storySeen, 0, chat.msgs.length, 0),
    storySceneId: typeof value.storySceneId === "string" ? value.storySceneId : "",
    story: sanitizeStory(value.story),
    goals,
    settings,
    reads,
    tasks,
    ...(visitDays.length > 0 ? { visitDays } : {}),
    gameQueue,
  };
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
  return JSON.stringify(state, null, 2);
}

export function importJson(raw: string): State {
  if (raw.length > 6 * 1024 * 1024) throw new Error("备份文件过大（超过 6 MB）");
  let parsed: unknown;
  try {
    parsed = JSON.parse(raw);
  } catch {
    throw new Error("不是合法的 JSON");
  }
  return sanitizeState(parsed);
}
