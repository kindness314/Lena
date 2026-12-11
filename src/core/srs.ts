import type { WordState } from "./types";

/** 0 号位留给答错的词：当天不再出现，明天再来。 */
export const INTERVALS = [
  86_400_000,
  2 * 86_400_000,
  4 * 86_400_000,
  7 * 86_400_000,
  15 * 86_400_000,
  30 * 86_400_000,
];

export type RecallRating = "again" | "hard" | "good" | "easy";

export function answerBox(s: WordState, correct: boolean, now: number): WordState {
  const box = correct ? Math.min(s.box + 1, INTERVALS.length - 1) : 0;
  return {
    box,
    due: now + INTERVALS[box],
    seen: s.seen + (correct ? 1 : 0),
    wrong: s.wrong + (correct ? 0 : 1),
  };
}

/** 四档主动回忆反馈：忘了（重置+本轮回流）/ 模糊（缩短间隔巩固）/ 认识（正常推进）/ 秒懂（跳级）。 */
export function rateBox(s: WordState, rating: RecallRating, now: number): WordState {
  if (rating === "again") return answerBox(s, false, now);
  if (rating === "good") return answerBox(s, true, now);
  if (rating === "easy") {
    const box = Math.min(s.box + 2, INTERVALS.length - 1);
    return {
      box,
      due: now + INTERVALS[box],
      seen: s.seen + 1,
      wrong: s.wrong,
    };
  }
  // "hard" 模糊：保持当前盒位不跳级，缩短至约 60% 间隔（至少 12 小时）提前巩固
  const box = Math.min(Math.max(0, s.box), INTERVALS.length - 1);
  const interval = Math.max(12 * 3_600_000, Math.round(INTERVALS[box] * 0.6));
  return {
    box,
    due: now + interval,
    seen: s.seen + 1,
    wrong: s.wrong,
  };
}

export function previewRatingDue(s: WordState | undefined, rating: RecallRating, now: number): number {
  const base: WordState = s ?? { box: 0, due: now, seen: 0, wrong: 0 };
  return rateBox(base, rating, now).due;
}
