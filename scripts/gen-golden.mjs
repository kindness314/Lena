import { mkdirSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import path from "node:path";
import { pathToFileURL } from "node:url";
import { build } from "esbuild";

const ROOT = process.cwd();
const OUT_DIR = path.join(ROOT, "tests", "golden");
const TMP_BUNDLE = path.join(ROOT, ".tmp", "gen-golden-bundle.mjs");

async function loadCore() {
  mkdirSync(path.dirname(TMP_BUNDLE), { recursive: true });
  const entry = `
    export { answerBox, isLeech, rateBox } from "./src/core/srs.ts";
    export { formatDue } from "./src/core/review.ts";
    export { advanceBook, importLegacyCampaign, newBookCampaign, rewindBook, sanitizeBookCampaign } from "./src/core/book-campaign.ts";
    export { defaultState } from "./src/core/state.ts";
    export { exportWorkspaceBackup, parseWorkspaceBackup } from "./src/core/workspace-backup.ts";
    export { voiceBase } from "./src/core/voice.ts";
  `;
  await build({
    stdin: { contents: entry, resolveDir: ROOT, loader: "ts" },
    bundle: true,
    format: "esm",
    platform: "node",
    outfile: TMP_BUNDLE,
    logLevel: "silent",
  });
  const mod = await import(pathToFileURL(TMP_BUNDLE).href + `?t=${Date.now()}`);
  rmSync(TMP_BUNDLE, { force: true });
  return mod;
}

function buildSrsGolden(core) {
  const now = 1_760_000_000_000;
  const HOUR = 3_600_000;
  const DAY = 86_400_000;

  const rateCases = [];
  const ratings = ["again", "hard", "good", "easy"];
  for (let box = 0; box <= 5; box++) {
    const base = { box, due: now, seen: box + 2, wrong: box === 0 ? 1 : 0, s: [1, 2, 4, 7, 15, 30][box], d: 5.2, lapses: box >= 3 ? 1 : 0 };
    for (const rating of ratings) {
      rateCases.push({
        label: `due:box${box}:${rating}`,
        input: base,
        rating,
        now,
        early: false,
        softLapse: false,
        expected: core.rateBox(base, rating, now, { early: false, softLapse: false }),
      });
    }
    const earlyState = { ...base, due: now + 6 * HOUR };
    for (const rating of ratings) {
      rateCases.push({
        label: `early:box${box}:${rating}`,
        input: earlyState,
        rating,
        now,
        early: true,
        softLapse: false,
        expected: core.rateBox(earlyState, rating, now, { early: true, softLapse: false }),
      });
    }
    rateCases.push({
      label: `softLapse:box${box}:again`,
      input: base,
      rating: "again",
      now,
      early: false,
      softLapse: true,
      expected: core.rateBox(base, "again", now, { early: false, softLapse: true }),
    });
  }

  const answerCases = [];
  for (let box = 0; box <= 5; box++) {
    const base = { box, due: now, seen: box + 3, wrong: 1, s: [1, 2, 4, 7, 15, 45][box], d: 4.8, lapses: 0 };
    for (const correct of [true, false]) {
      answerCases.push({
        label: `box${box}:${correct ? "ok" : "wrong"}`,
        input: base,
        correct,
        now,
        expected: core.answerBox(base, correct, now),
      });
    }
  }

  const leechCases = [
    { input: { box: 0, due: now, seen: 2, wrong: 3 }, expected: core.isLeech({ box: 0, due: now, seen: 2, wrong: 3 }) },
    { input: { box: 2, due: now, seen: 3, wrong: 3 }, expected: core.isLeech({ box: 2, due: now, seen: 3, wrong: 3 }) },
    { input: { box: 1, due: now, seen: 4, wrong: 2 }, expected: core.isLeech({ box: 1, due: now, seen: 4, wrong: 2 }) },
    { input: { box: 3, due: now, seen: 1, wrong: 5 }, expected: core.isLeech({ box: 3, due: now, seen: 1, wrong: 5 }) },
  ];

  const formatDueDiffs = [
    -5_000,
    0,
    1_000,
    60_000,
    59 * 60_000,
    60 * 60_000,
    12 * HOUR,
    18 * HOUR,
    24 * HOUR,
    35 * HOUR,
    36 * HOUR,
    2 * DAY,
    7 * DAY,
    29 * DAY,
  ];
  const formatDueCases = formatDueDiffs.map((diffMs) => ({
    diffMs,
    now,
    expected: core.formatDue(now + diffMs, now),
  }));

  return { now, rateCases, answerCases, leechCases, formatDueCases };
}

function buildCampaignGolden(core) {
  let camp = core.newBookCampaign();
  for (const choice of [0, 3, 1, 0, 2]) camp = core.advanceBook(camp, "cet6", choice);
  camp = core.advanceBook(camp, "ielts", 0);
  const rewound = core.rewindBook(camp, "cet6", [0, 3]);

  const legacyBase = core.advanceBook(core.newBookCampaign(), "toefl", 0);
  const legacyRaw = {
    version: 1,
    choices: ["unseal", "clinic", "protect", "testify", "retreat"],
    journal: [["perch", 2, 1]],
  };
  const legacyMigrated = core.importLegacyCampaign(legacyBase, legacyRaw);

  const dirtyRaw = {
    version: 2,
    translation: false,
    journal: [["perch", 3, 2], ["bad", 1, 5]],
    books: {
      cet6: {
        path: [0, 99, 1],
        forks: [[0], [0, 1, 0], [0, 2], [0, 2]],
        completed: [[0, 1], [0, 3, 1, 0, 2]],
      },
      unknown_book: { path: [0], forks: [] },
    },
  };
  const sanitizedDirty = core.sanitizeBookCampaign(dirtyRaw);

  return {
    advancedAndRewound: { afterAdvance: camp, afterRewind: rewound },
    legacyMigration: { base: legacyBase, legacyRaw, expected: legacyMigrated },
    sanitizeDirty: { raw: dirtyRaw, expected: sanitizedDirty },
  };
}

function buildBackupGolden(core) {
  const st = core.defaultState();
  st.settings.book = "ielts";
  st.settings.quota = 8;
  st.settings.newCap = 5;
  st.words.perch = { box: 2, due: 1_760_100_000_000, seen: 4, wrong: 1, s: 4.5, d: 5.1, lapses: 0 };
  st.goals = [{ id: "g1", name: "六级", date: "2026-12-20" }];
  st.reads = { "11": 5 };
  st.tasks = { "2026-12-15": true };
  st.visitDays = ["2026-12-14", "2026-12-15"];

  let camp = core.newBookCampaign();
  camp = core.advanceBook(camp, "ielts", 0);
  camp = { ...camp, journal: [["perch", 2, 1]] };

  const exportedRaw = core.exportWorkspaceBackup(st, camp, {}, []);
  const parsed = core.parseWorkspaceBackup(exportedRaw);

  const legacyPayload = JSON.stringify({
    ...st,
    campaign: { version: 1, choices: ["unseal", "ferry", "publish"] },
  });
  const existingForLegacy = core.advanceBook(core.newBookCampaign(), "toefl", 0);
  const parsedLegacy = core.parseWorkspaceBackup(legacyPayload, existingForLegacy);

  const invalidPayloads = [
    "{",
    "{}",
    JSON.stringify({ v: 2, words: {}, chat: { day: "", msgs: [], idx: 0 }, goals: [], settings: { quota: 12 } }),
    JSON.stringify({ v: 1, words: {}, goals: [], settings: { quota: 12 } }),
    JSON.stringify({ v: 1, words: [], chat: { day: "", msgs: [], idx: 0 }, goals: [], settings: { quota: 12 } }),
  ];

  return {
    roundTrip: {
      raw: exportedRaw,
      expectedWordsCount: Object.keys(parsed.state.words).length,
      expectedBook: parsed.state.settings.book,
      expectedQuota: parsed.state.settings.quota,
      expectedIeltsPath: parsed.campaign?.books.ielts?.path ?? [],
      expectedJournalCount: parsed.campaign?.journal.length ?? 0,
    },
    legacyBackup: {
      raw: legacyPayload,
      existingCampaign: existingForLegacy,
      expectedCet6Path: parsedLegacy.campaign?.books.cet6?.path ?? [],
      expectedToeflPath: parsedLegacy.campaign?.books.toefl?.path ?? [],
    },
    invalidPayloads,
  };
}

function buildVoiceUrlsGolden(core) {
  const validHttps = [
    "https://api.openai.com/v1/",
    "  https://provider.example:8443/api/v1///  ",
    "https://relay.example.org/openai",
  ].map((raw) => ({ raw, expected: core.voiceBase(raw) }));

  const rejectedBoth = [
    "",
    "http://api.openai.com/v1",
    "http://8.8.8.8:8000/v1",
    "ftp://provider.example/v1",
    "https://user:pass@provider.example/v1",
    "https://provider.example/v1?key=secret",
    "https://provider.example/v1#frag",
  ];

  return { validHttps, rejectedBoth };
}

async function main() {
  const core = await loadCore();
  const files = new Map([
    ["srs.json", `${JSON.stringify(buildSrsGolden(core), null, 2)}\n`],
    ["campaign.json", `${JSON.stringify(buildCampaignGolden(core), null, 2)}\n`],
    ["backup.json", `${JSON.stringify(buildBackupGolden(core), null, 2)}\n`],
    ["voice-urls.json", `${JSON.stringify(buildVoiceUrlsGolden(core), null, 2)}\n`],
  ]);

  const checkOnly = process.argv.includes("--check");
  if (!checkOnly) mkdirSync(OUT_DIR, { recursive: true });

  for (const [name, content] of files) {
    const target = path.join(OUT_DIR, name);
    if (checkOnly) {
      const actual = readFileSync(target, "utf8").replace(/\r\n/g, "\n");
      if (actual !== content) {
        throw new Error(`Golden fixture tests/golden/${name} is out of sync. Run: node scripts/gen-golden.mjs`);
      }
    } else {
      writeFileSync(target, content, "utf8");
    }
  }
  console.log(`${checkOnly ? "Verified" : "Generated"} ${files.size} golden fixture files in tests/golden/`);
}

await main();
