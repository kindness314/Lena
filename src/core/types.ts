import type { BookId } from "./wordbooks";

export interface Word {
  id: string;
  w: string;
  ph: string;
  pos: string;
  zh: string;
  freq: number;
  tier?: "foundation" | "core" | "advanced";
  sourceRank?: number;
  forms?: string[];
}

export interface Lookup {
  ph: string;
  pos: string;
  zh: string;
}

export interface Msg {
  id: string;
  w: string;
  ph?: string;
  en: string;
  exampleZh?: string;
  zh: string;
  opts: string[];
  correct: number;
  picked?: number;
}

export interface Goal {
  id: string;
  name: string;
  date: string;
}

export type SentenceSource = "tatoeba" | "unpc" | "wikimatrix" | "opensubtitles" | "story";

export type SentencePair = [string, string, SentenceSource?];

export type Sentences = Record<string, SentencePair[]>;

export const SENTENCE_SOURCE_LABEL: Record<SentenceSource, string> = {
  tatoeba: "Tatoeba",
  unpc: "UNPC",
  wikimatrix: "WikiMatrix",
  opensubtitles: "OpenSubtitles",
  story: "剧情语境",
};

export interface ArticleTranslation {
  provider: string;
  kind: "machine";
  retrieved: string;
}

export interface Article {
  id: string;
  title: string;
  bookKey?: string;
  bookTitle?: string;
  bookTitleZh?: string;
  source: string;
  url: string;
  license: string;
  paragraphs: string[];
  paragraphsZh?: string[];
  translation?: ArticleTranslation;
  author?: string;
  category?: string;
  era?: "现代" | "经典";
  level?: string;
  wordCount?: number;
  targetWords?: number;
  keyWords?: string[];
  retrieved?: string;
}

export interface WordState {
  box: number;
  due: number;
  seen: number;
  wrong: number;
  /** 轻量 FSRS 稳定度（天），缺省时由 box 推导，完全向后兼容 v1 存档。 */
  s?: number;
  /** 轻量 FSRS 难度（1–10）。 */
  d?: number;
  /** 熟词遗忘次数（用于顽固词 Leech 识别与软衰减）。 */
  lapses?: number;
  /** 上次复习时间戳（毫秒）。 */
  last?: number;
}

export type Quota = number;
export type ThemeMode = "auto" | "light" | "dark";

export type InboxSource = "read" | "chat" | "voice" | "game" | "manual";

export interface InboxItem {
  w: string;
  addedAt: number;
  source?: InboxSource;
  ctxEn?: string;
  ctxZh?: string;
}

export type StoryEnding = "exchange" | "archive" | "return";

export interface StoryProgress {
  scene: string;
  page: number;
  decisions: string[];
  endings: StoryEnding[];
}

/** 单次作答日志四元组：[wordKey, tsMs, ratingCode(0=again,1=hard,2=good,3=easy), intervalDays]。 */
export type ReviewLogEntry = [word: string, ts: number, rating: 0 | 1 | 2 | 3, intervalDays: number];

export interface State {
  v: 1;
  words: Record<string, WordState>;
  chat: { day: string; msgs: Msg[]; idx: number };
  /** 当天切换词书时暂存的聊天进度。 */
  bookChats?: Partial<Record<BookId, { chat: State["chat"]; storySeen: number }>>;
  storySeen: number;
  storySceneId: string;
  story: StoryProgress;
  goals: Goal[];
  settings: {
    quota: Quota;
    newCap: number;
    sound: boolean;
    /** 游戏与交互合成音效开关（缺省时继承 sound）。 */
    sfx?: boolean;
    /** 外观主题：跟随系统 / 浅色 / 深色。 */
    theme?: ThemeMode;
    /** 聊天盲听气泡模式（先播音再揭晓英文）。 */
    blindChat?: boolean;
    book?: BookId;
  };
  reads: Record<string, number>;
  tasks: Record<string, boolean>;
  /** 近期来访足迹日期（YYYY-MM-DD，用于无压足迹点阵，只记录来过的日子）。 */
  visitDays?: string[];
  /** 小说里点进小游戏的词，下一轮优先出题。 */
  gameQueue: string[];
  /** 持久生词本（跨天保留，优先进入每日新词；一旦学过自动移出）。 */
  inbox?: InboxItem[];
  /** 环形作答日志（最多保留最近 5,000 条），用于本地计算真实记忆保持率与后续调度评估。 */
  log?: ReviewLogEntry[];
}
