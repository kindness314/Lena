import { isTouched, stageOf } from "./progress";
import { localDay } from "./random";
import { isLeech } from "./srs";
import type { ReviewLogEntry, Word, WordState } from "./types";

const DAY_MS = 86_400_000;

export interface RetentionBucket {
  label: string;
  total: number;
  passed: number;
  rate: number | null;
}

export interface DueForecastDay {
  day: string;
  label: string;
  count: number;
}

export interface LeechSummary {
  w: string;
  zh: string;
  seen: number;
  wrong: number;
  accuracy: number;
}

export interface LearningReport {
  totalReviews: number;
  retentionSamples: number;
  overallRetention: number | null;
  targetRetention: number;
  retentionBuckets: RetentionBucket[];
  forecast14Days: DueForecastDay[];
  leeches: LeechSummary[];
  mastery: {
    total: number;
    untouched: number;
    learning: number;
    familiar: number;
    mastered: number;
  };
}

const RETENTION_RANGES: readonly { label: string; test: (days: number) => boolean }[] = [
  { label: "<1天", test: (d) => d > 0 && d < 1 },
  { label: "1-3天", test: (d) => d >= 1 && d <= 3 },
  { label: "4-7天", test: (d) => d > 3 && d <= 7 },
  { label: "8-15天", test: (d) => d > 7 && d <= 15 },
  { label: "16天+", test: (d) => d > 15 },
];

function startOfLocalDayMs(now: number): number {
  const d = new Date(now);
  d.setHours(0, 0, 0, 0);
  return d.getTime();
}

export function computeLearningReport(
  words: readonly Word[],
  wordsState: Record<string, WordState>,
  log: readonly ReviewLogEntry[] | undefined,
  now = Date.now(),
): LearningReport {
  const entries = log ?? [];
  const buckets: RetentionBucket[] = RETENTION_RANGES.map((r) => ({
    label: r.label,
    total: 0,
    passed: 0,
    rate: null,
  }));

  let retentionSamples = 0;
  let retentionPassed = 0;
  for (const [, , rating, intervalDays] of entries) {
    if (!(intervalDays > 0)) continue;
    const passed = rating >= 1;
    retentionSamples++;
    if (passed) retentionPassed++;
    const idx = RETENTION_RANGES.findIndex((r) => r.test(intervalDays));
    if (idx >= 0) {
      const b = buckets[idx]!;
      b.total++;
      if (passed) b.passed++;
    }
  }
  for (const b of buckets) {
    b.rate = b.total > 0 ? b.passed / b.total : null;
  }

  const todayStart = startOfLocalDayMs(now);
  const forecast14Days: DueForecastDay[] = Array.from({ length: 14 }, (_, i) => {
    const dayTs = todayStart + i * DAY_MS;
    return {
      day: localDay(dayTs),
      label: i === 0 ? "今" : i === 1 ? "明" : `+${i}`,
      count: 0,
    };
  });

  const mastery = { total: words.length, untouched: 0, learning: 0, familiar: 0, mastered: 0 };
  const leeches: LeechSummary[] = [];

  for (const word of words) {
    const ws = Object.hasOwn(wordsState, word.w) ? wordsState[word.w] : undefined;
    if (!isTouched(ws)) {
      mastery.untouched++;
      continue;
    }
    const stage = stageOf(ws);
    if (stage === "learning") mastery.learning++;
    else if (stage === "familiar") mastery.familiar++;
    else if (stage === "mastered") mastery.mastered++;

    // 未来 14 天到期量预测（已过期和今天到期的归入第 0 桶）
    if (ws.due <= todayStart + DAY_MS) {
      forecast14Days[0]!.count++;
    } else {
      const offset = Math.floor((ws.due - todayStart) / DAY_MS);
      if (offset >= 1 && offset < 14) {
        forecast14Days[offset]!.count++;
      }
    }

    if (isLeech(ws)) {
      const total = ws.seen + ws.wrong;
      leeches.push({
        w: word.w,
        zh: word.zh,
        seen: ws.seen,
        wrong: ws.wrong,
        accuracy: total > 0 ? ws.seen / total : 0,
      });
    }
  }

  leeches.sort((a, b) => b.wrong - a.wrong || a.accuracy - b.accuracy || a.w.localeCompare(b.w));

  return {
    totalReviews: entries.length,
    retentionSamples,
    overallRetention: retentionSamples > 0 ? retentionPassed / retentionSamples : null,
    targetRetention: 0.9,
    retentionBuckets: buckets,
    forecast14Days,
    leeches: leeches.slice(0, 10),
    mastery,
  };
}
