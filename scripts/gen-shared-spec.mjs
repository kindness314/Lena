import { readFileSync, writeFileSync } from "node:fs";
import path from "node:path";

const root = process.cwd();
const specPath = path.join(root, "src", "shared", "spec.json");
const tsOutPath = path.join(root, "src", "shared", "spec.ts");
const ktOutPath = path.join(root, "android", "app", "src", "main", "java", "com", "lena", "study", "core", "SharedSpec.kt");

const spec = JSON.parse(readFileSync(specPath, "utf8"));

const tsContent = `// AUTO-GENERATED from src/shared/spec.json by scripts/gen-shared-spec.mjs. DO NOT EDIT DIRECTLY.

export const SHARED_SPEC = {
  quotaMin: ${spec.quotaMin},
  quotaMax: ${spec.quotaMax},
  quotaPresets: [${spec.quotaPresets.join(", ")}] as readonly number[],
  visitDaysMax: ${spec.visitDaysMax},
  inboxMax: ${spec.inboxMax},
  reviewRetryMax: ${spec.reviewRetryMax},
  blitzWavePairs: ${spec.blitzWavePairs},
  blitzTotalSec: ${spec.blitzTotalSec},
  blitzComboBonusMinStreak: ${spec.blitzComboBonusMinStreak},
  blitzComboBonusSec: ${spec.blitzComboBonusSec},
  blitzClearBonusSec: ${spec.blitzClearBonusSec},
  agentQuestionSec: ${spec.agentQuestionSec},
  wordleGoodMaxAttempts: ${spec.wordleGoodMaxAttempts},
  wordleGoodMaxHints: ${spec.wordleGoodMaxHints},
  readOnlyUnknownDefault: ${spec.readOnlyUnknownDefault},
  importParagraphMaxChars: ${spec.importParagraphMaxChars},
  importParagraphTargetChars: ${spec.importParagraphTargetChars},
} as const;
`;

const ktContent = `// AUTO-GENERATED from src/shared/spec.json by scripts/gen-shared-spec.mjs. DO NOT EDIT DIRECTLY.
package com.lena.study.core

object SharedSpec {
    const val QUOTA_MIN = ${spec.quotaMin}
    const val QUOTA_MAX = ${spec.quotaMax}
    val QUOTA_PRESETS = listOf(${spec.quotaPresets.join(", ")})
    const val VISIT_DAYS_MAX = ${spec.visitDaysMax}
    const val INBOX_MAX = ${spec.inboxMax}
    const val REVIEW_RETRY_MAX = ${spec.reviewRetryMax}
    const val BLITZ_WAVE_PAIRS = ${spec.blitzWavePairs}
    const val BLITZ_TOTAL_SEC = ${spec.blitzTotalSec}
    const val BLITZ_COMBO_BONUS_MIN_STREAK = ${spec.blitzComboBonusMinStreak}
    const val BLITZ_COMBO_BONUS_SEC = ${spec.blitzComboBonusSec}
    const val BLITZ_CLEAR_BONUS_SEC = ${spec.blitzClearBonusSec}
    const val AGENT_QUESTION_SEC = ${spec.agentQuestionSec}
    const val WORDLE_GOOD_MAX_ATTEMPTS = ${spec.wordleGoodMaxAttempts}
    const val WORDLE_GOOD_MAX_HINTS = ${spec.wordleGoodMaxHints}
    const val READ_ONLY_UNKNOWN_DEFAULT = ${spec.readOnlyUnknownDefault}
    const val IMPORT_PARAGRAPH_MAX_CHARS = ${spec.importParagraphMaxChars}
    const val IMPORT_PARAGRAPH_TARGET_CHARS = ${spec.importParagraphTargetChars}
}
`;

const checkOnly = process.argv.includes("--check");
const targets = [
  [tsOutPath, tsContent],
  [ktOutPath, ktContent],
];

if (checkOnly) {
  let ok = true;
  for (const [file, expected] of targets) {
    let actual = "";
    try {
      actual = readFileSync(file, "utf8").replace(/\r\n/g, "\n");
    } catch {
      actual = "";
    }
    if (actual !== expected.replace(/\r\n/g, "\n")) {
      console.error(`Shared spec drift detected in ${path.relative(root, file)}. Run: node scripts/gen-shared-spec.mjs`);
      ok = false;
    }
  }
  if (!ok) process.exit(1);
  console.log("shared-spec check ok");
} else {
  for (const [file, content] of targets) {
    writeFileSync(file, content, "utf8");
  }
  console.log("Generated src/shared/spec.ts and SharedSpec.kt");
}
