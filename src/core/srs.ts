import type { WordState } from "./types";

const DAY_MS = 86_400_000;
const HOUR_MS = 3_600_000;

/** 基准复习阶梯（毫秒）：0=1d, 1=2d, 2=4d, 3=7d, 4=15d, 5=30d。熟词连续掌握后可经稳定度突破 30 天上限。 */
export const INTERVALS = [
  DAY_MS,
  2 * DAY_MS,
  4 * DAY_MS,
  7 * DAY_MS,
  15 * DAY_MS,
  30 * DAY_MS,
];

const BOX_DAYS = [1, 2, 4, 7, 15, 30];
const MAX_STABILITY_DAYS = 240;

export type RecallRating = "again" | "hard" | "good" | "easy";

export interface RateOptions {
  /** 是否处于“提前巩固”（未到期词）：不跳盒，仅轻微加固稳定度，杜绝 5 分钟刷满 box 5。 */
  early?: boolean;
  /** 游戏失误/提示等轻惩罚场景：对熟词做软降档而不一刀清零。 */
  softLapse?: boolean;
}

function clamp(n: number, min: number, max: number): number {
  return Math.min(max, Math.max(min, n));
}

function deriveStability(s: WordState): number {
  if (typeof s.s === "number" && Number.isFinite(s.s) && s.s > 0) return s.s;
  const idx = clamp(Math.trunc(s.box), 0, BOX_DAYS.length - 1);
  return BOX_DAYS[idx]!;
}

function deriveDifficulty(s: WordState): number {
  if (typeof s.d === "number" && Number.isFinite(s.d)) return clamp(s.d, 1, 10);
  const total = s.seen + s.wrong;
  if (total === 0) return 5;
  return clamp(Math.round((4.5 + (s.wrong / total) * 4.5) * 10) / 10, 1, 10);
}

/** 识别顽固词（Leech）：历史答错 >= 3 次且正确率低于 50%。 */
export function isLeech(s: WordState | undefined): boolean {
  if (!s || s.wrong < 3) return false;
  const total = s.seen + s.wrong;
  return total > 0 && s.seen / total < 0.5;
}

/**
 * 兼容旧二元作答接口（聊天 / 任务簿 / 四选一）：
 * - 对 box 0–2 答错回 0 盒（次日再来），对成熟词（box >= 3）按轻量 FSRS 软衰减降档而非一刀清零；
 * - 对 box 5 熟词继续答对时，按稳定度平滑拉长至 60/120/240 天，避免长期雪球。
 */
export function answerBox(s: WordState, correct: boolean, now: number): WordState {
  const prevS = deriveStability(s);
  const prevD = deriveDifficulty(s);
  const lapses = s.lapses ?? 0;

  if (!correct) {
    // 保留 box <= 2 直接回 0 盒；熟词 box >= 3 软衰减（box 5 -> 2, box 4 -> 1, box 3 -> 1），与闪卡 again 统一为 12h 复查
    const box = s.box >= 5 ? 2 : s.box >= 3 ? 1 : 0;
    const nextS = box === 0 ? 1 : clamp(Math.round(prevS * 0.35 * 10) / 10, 1.5, 6);
    return {
      box,
      due: now + 12 * HOUR_MS,
      seen: s.seen,
      wrong: s.wrong + 1,
      s: nextS,
      d: clamp(Math.round((prevD + 0.8) * 10) / 10, 1, 10),
      lapses: lapses + 1,
      last: now,
    };
  }

  // 新词首次答对保持在 box 0（次日复查 1 天），抑制四选一 25% 盲猜直接升盒；第二次答对再进入 box 1
  if (s.box === 0 && s.seen === 0 && s.wrong === 0) {
    return {
      box: 0,
      due: now + DAY_MS,
      seen: 1,
      wrong: 0,
      s: 1,
      d: clamp(Math.round((prevD - 0.15) * 10) / 10, 1, 10),
      lapses,
      last: now,
    };
  }

  const nextBox = Math.min(s.box + 1, INTERVALS.length - 1);
  // box 5 熟词继续答对：按稳定度倍增，突破 30 天上限最高至 240 天
  if (s.box >= INTERVALS.length - 1) {
    const factor = clamp(2.1 - (prevD - 5) * 0.08, 1.4, 2.3);
    const nextS = clamp(Math.round(Math.max(30, prevS) * factor), 30, MAX_STABILITY_DAYS);
    return {
      box: nextBox,
      due: now + nextS * DAY_MS,
      seen: s.seen + 1,
      wrong: s.wrong,
      s: nextS,
      d: clamp(Math.round((prevD - 0.15) * 10) / 10, 1, 10),
      lapses,
      last: now,
    };
  }

  const baseDays = BOX_DAYS[nextBox]!;
  return {
    box: nextBox,
    due: now + INTERVALS[nextBox],
    seen: s.seen + 1,
    wrong: s.wrong,
    s: Math.max(baseDays, Math.round(prevS * 1.4)),
    d: clamp(Math.round((prevD - 0.15) * 10) / 10, 1, 10),
    lapses,
    last: now,
  };
}

/**
 * 四档主动回忆反馈（轻量 FSRS + 单调间隔保证 + 提前巩固防刷盒）：
 * - 未触达封顶前严格保证 again < hard < good < easy；达到下一盒提前封顶或 240 天硬上限时满足 again < hard <= good <= easy <= cap；
 * - 提前巩固（s.due > now）时，积极评分只加固记忆而不跳盒，防止 5 分钟内把新词刷成 box 5。
 */
export function rateBox(s: WordState, rating: RecallRating, now: number, opts?: RateOptions): WordState {
  const prevS = deriveStability(s);
  const prevD = deriveDifficulty(s);
  const lapses = s.lapses ?? 0;
  const isEarly = opts?.early ?? (s.seen + s.wrong > 0 && s.due > now);

  if (rating === "again") {
    // 软衰减：box 5 -> 2, box 4 -> 1, box 3 -> 1, box <= 2 -> 0；统一 12h 复查，确保任意盒位及提前巩固均严格满足 again < hard < good < easy
    const box = opts?.softLapse
      ? Math.max(0, s.box - 1)
      : s.box >= 5 ? 2 : s.box >= 3 ? 1 : 0;
    const nextS = box === 0 ? 0.5 : clamp(Math.round(prevS * 0.35 * 10) / 10, 1, 5);
    const interval = 12 * HOUR_MS;
    return {
      box,
      due: now + interval,
      seen: s.seen,
      wrong: s.wrong + 1,
      s: nextS,
      d: clamp(Math.round((prevD + 1.0) * 10) / 10, 1, 10),
      lapses: lapses + 1,
      last: now,
    };
  }

  // 提前巩固（尚未到期的词在错词攻坚/今日巩固中复习）：不跳盒、不刷高 seen，且 due 与稳定度均严格按下一盒上限 / 240 天封顶防刷
  if (isEarly) {
    const safeBox = clamp(s.box, 0, INTERVALS.length - 1);
    const maxDue = now + MAX_STABILITY_DAYS * DAY_MS;
    const boxCapMs = safeBox < INTERVALS.length - 1 ? INTERVALS[safeBox + 1]! : MAX_STABILITY_DAYS * DAY_MS;
    const earlyCapDue = Math.min(maxDue, now + boxCapMs);
    const keepDue = Math.min(earlyCapDue, Math.max(s.due, now + 18 * HOUR_MS));
    const bonusMs = rating === "easy" ? 12 * HOUR_MS : rating === "good" ? 4 * HOUR_MS : 0;
    const cappedDue = Math.min(earlyCapDue, keepDue + bonusMs);
    const maxEarlyS = safeBox < BOX_DAYS.length - 1 ? BOX_DAYS[safeBox + 1]! : MAX_STABILITY_DAYS;
    const dDelta = rating === "easy" ? -0.2 : rating === "good" ? -0.05 : 0.1;
    return {
      box: s.box,
      due: cappedDue,
      seen: s.seen,
      wrong: s.wrong,
      s: clamp(Math.round((prevS + (rating === "easy" ? 0.5 : 0.2)) * 10) / 10, 0.5, Math.min(MAX_STABILITY_DAYS, maxEarlyS)),
      d: clamp(Math.round((prevD + dDelta) * 10) / 10, 1, 10),
      lapses,
      last: now,
    };
  }

  if (rating === "hard") {
    // box 0 固定 18h（12h < 18h < 1d/2d）；高盒位按 max(盒位间隔, prevS) × 65% 平滑收缩，避免 240 天熟词断崖跌至 21 天
    const box = clamp(s.box, 0, INTERVALS.length - 1);
    const goodInterval = answerBox(s, true, now).due - now;
    const baseMs = Math.max(INTERVALS[box]!, Math.round(prevS * DAY_MS));
    const interval = box === 0
      ? 18 * HOUR_MS
      : Math.min(
          MAX_STABILITY_DAYS * DAY_MS,
          Math.max(DAY_MS, Math.min(Math.round(baseMs * 0.65), Math.max(DAY_MS, goodInterval - DAY_MS))),
        );
    return {
      box,
      due: now + interval,
      seen: s.seen + 1,
      wrong: s.wrong,
      s: clamp(Math.round((interval / DAY_MS) * 10) / 10, 0.75, MAX_STABILITY_DAYS),
      d: clamp(Math.round((prevD + 0.3) * 10) / 10, 1, 10),
      lapses,
      last: now,
    };
  }

  if (rating === "good") {
    return answerBox(s, true, now);
  }

  // "easy" 秒懂：跳 2 级（熟词突破 30 天上限最高 240 天），严格受 240 天封顶约束
  const goodNext = answerBox(s, true, now);
  const box = Math.min(s.box + 2, INTERVALS.length - 1);
  const maxInterval = MAX_STABILITY_DAYS * DAY_MS;
  let interval = INTERVALS[box]!;
  if (s.box >= INTERVALS.length - 2) {
    const factor = clamp(2.6 - (prevD - 5) * 0.08, 1.8, 2.8);
    const days = clamp(Math.round(Math.max(15, prevS) * factor), 30, MAX_STABILITY_DAYS);
    interval = Math.max(interval, days * DAY_MS);
  }
  interval = Math.min(maxInterval, Math.max(interval, goodNext.due - now + DAY_MS));
  return {
    box,
    due: now + interval,
    seen: s.seen + 1,
    wrong: s.wrong,
    s: clamp(Math.round(interval / DAY_MS), 2, MAX_STABILITY_DAYS),
    d: clamp(Math.round((prevD - 0.4) * 10) / 10, 1, 10),
    lapses,
    last: now,
  };
}

export function previewRatingDue(s: WordState | undefined, rating: RecallRating, now: number, opts?: RateOptions): number {
  const base: WordState = s ?? { box: 0, due: now, seen: 0, wrong: 0 };
  return rateBox(base, rating, now, opts).due;
}

