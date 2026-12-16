/**
 * 将项目单源数据（词书、词卡详情、双语例句、720 篇小说、1,083 条资讯、6 册 144 路线 Galgame 剧情、
 * 雨夜来信番外、143 种立绘清单与全部 WebP 立绘/背景/封面）导出到 `android/app/src/main/assets/`。
 *
 * 特点：
 * - 先导出到临时 staging 目录并做完整性核验，全部通过后再原子替换目标目录，失败时不破坏原有可用资产；
 * - 不在 Git 中重复存 25+ MB 二进制资源，`android/app/src/main/assets/` 已加入 `.gitignore`。
 */
import fs from "node:fs";
import path from "node:path";
import { pathToFileURL } from "node:url";
import { build } from "esbuild";

const ROOT = process.cwd();
const OUT_DIR = path.join(ROOT, "android", "app", "src", "main", "assets");
const STAGE_DIR = path.join(ROOT, "android", "app", "src", "main", "assets.staging");
const STAGE_DATA = path.join(STAGE_DIR, "data");
const STAGE_STORIES = path.join(STAGE_DATA, "stories");
const STAGE_ART = path.join(STAGE_DIR, "art");
const TMP_BUNDLE = path.join(ROOT, ".tmp", "android-asset-exporter.mjs");

const BOOKS = ["zk", "gk", "cet4", "cet6", "cet6_full", "ielts", "toefl"];

function copyDir(src, dst, skipDirs = new Set()) {
  fs.mkdirSync(dst, { recursive: true });
  for (const entry of fs.readdirSync(src, { withFileTypes: true })) {
    if (entry.isSymbolicLink()) {
      throw new Error(`Refusing to follow symlink during asset export: ${path.join(src, entry.name)}`);
    }
    if (entry.name.endsWith(".md")) continue;
    if (entry.isDirectory() && skipDirs.has(entry.name)) continue;
    const s = path.join(src, entry.name);
    const d = path.join(dst, entry.name);
    if (entry.isDirectory()) copyDir(s, d);
    else if (entry.isFile()) fs.copyFileSync(s, d);
  }
}

async function loadTsExports() {
  fs.mkdirSync(path.dirname(TMP_BUNDLE), { recursive: true });
  const entryCode = `
    export { loadBookStory } from "./src/core/book-story.ts";
    export { SPRITE_CATALOG, CHARACTER_META, LENA_OUTFITS } from "./src/core/sprites.ts";
    export { CHAPTERS, GLOSSARY, ENDINGS, STORY_START, STORY } from "./src/core/story-script.ts";
    export { COVER_GIDS } from "./src/core/covers.ts";
  `;
  await build({
    stdin: { contents: entryCode, resolveDir: ROOT, loader: "ts" },
    bundle: true,
    format: "esm",
    platform: "node",
    outfile: TMP_BUNDLE,
    logLevel: "silent",
  });
  return import(pathToFileURL(TMP_BUNDLE).href + `?t=${Date.now()}`);
}

function readWebpDimensions(filePath) {
  const buf = fs.readFileSync(filePath);
  if (buf.length < 30 || buf.toString("ascii", 0, 4) !== "RIFF" || buf.toString("ascii", 8, 12) !== "WEBP") {
    throw new Error(`Invalid WebP header: ${filePath}`);
  }
  const chunk = buf.toString("ascii", 12, 16);
  if (chunk === "VP8X") {
    const w = 1 + (buf[24] | (buf[25] << 8) | (buf[26] << 16));
    const h = 1 + (buf[27] | (buf[28] << 8) | (buf[29] << 16));
    return [w, h];
  }
  if (chunk === "VP8 ") {
    const w = buf.readUInt16LE(26) & 0x3fff;
    const h = buf.readUInt16LE(28) & 0x3fff;
    return [w, h];
  }
  if (chunk === "VP8L") {
    const bits = buf.readUInt32LE(21);
    const w = 1 + (bits & 0x3fff);
    const h = 1 + ((bits >> 14) & 0x3fff);
    return [w, h];
  }
  throw new Error(`Unsupported WebP chunk ${chunk}: ${filePath}`);
}

function verifyStaging() {
  const rigIds = [
    "lena_winter_neutral",
    "lena_winter_smile",
    "lena_winter_think",
    "lena_winter_sad",
    "lena_school_smile",
    "lena_school_think",
    "lena_casual_calm",
    "elder_woman_warm",
    "elder_woman_serious",
    "gentle_woman_calm",
    "gentle_woman_smile",
    "young_woman_bright",
    "senior_man_steady",
    "doctor_man_calm",
    "youth_boy_bright",
    "youth_boy_serious",
  ];
  const required = [
    "data/words.json",
    "data/wordbooks.json",
    "data/forms.json",
    "data/lookup.json",
    "data/word-details.json",
    "data/sentences.json",
    "data/articles-index.json",
    "data/feed.json",
    "data/story-letters.json",
    "data/sprites.json",
    "data/covers-index.json",
    ...BOOKS.map((b) => `data/stories/${b}.json`),
    ...rigIds.flatMap((id) => [
      `art/story/live2d_rigs/${id}/rig.json`,
      `art/story/live2d_rigs/${id}/body.webp`,
      `art/story/live2d_rigs/${id}/head.webp`,
      `art/story/live2d_rigs/${id}/eyes_half.webp`,
      `art/story/live2d_rigs/${id}/eyes_closed.webp`,
      `art/story/live2d_rigs/${id}/mouth_mid.webp`,
      `art/story/live2d_rigs/${id}/mouth_open.webp`,
    ]),
  ];
  for (const rel of required) {
    const p = path.join(STAGE_DIR, rel);
    if (!fs.existsSync(p) || fs.statSync(p).size === 0) {
      throw new Error(`Missing or empty exported asset: ${rel}`);
    }
  }
  // 校验每套多层骨骼立绘包 WebP 实际尺寸与 rig.json 声明的 box 宽高完全一致
  for (const id of rigIds) {
    const dir = path.join(STAGE_DIR, "art", "story", "live2d_rigs", id);
    const rig = JSON.parse(fs.readFileSync(path.join(dir, "rig.json"), "utf8"));
    const layers = [
      rig.body,
      rig.head,
      rig.patches?.eyes_half,
      rig.patches?.eyes_closed,
      rig.patches?.mouth_mid,
      rig.patches?.mouth_open,
    ];
    if (rig.hair_back) layers.push(rig.hair_back);
    if (rig.eyes_gaze) {
      const leak = rig.eyes_gaze.maxLeak;
      if (typeof leak !== "number" || !Number.isFinite(leak) || leak < 0 || leak > 0.055) {
        throw new Error(`Invalid or missing eyes_gaze.maxLeak in ${id}/rig.json: ${leak}`);
      }
      const shift = rig.eyes_gaze.maxShiftPx;
      if (!Array.isArray(shift) || shift.length < 2 || !(shift[0] > 0.5 && shift[1] > 0.5)) {
        throw new Error(`Invalid eyes_gaze.maxShiftPx in ${id}/rig.json`);
      }
      layers.push(rig.eyes_gaze.sclera, rig.eyes_gaze.iris, rig.eyes_gaze.frame);
    }
    for (const layer of layers) {
      if (!layer?.file || typeof layer.file !== "string" || !/^[A-Za-z0-9._-]+\.webp$/.test(layer.file) || !Array.isArray(layer.box) || layer.box.length < 4) {
        throw new Error(`Invalid rig layer spec in ${id}/rig.json`);
      }
      const resolvedLayer = path.resolve(dir, layer.file);
      const resolvedDir = path.resolve(dir);
      if (!resolvedLayer.startsWith(resolvedDir + path.sep)) {
        throw new Error(`Path traversal detected in ${id}/rig.json: ${layer.file}`);
      }
      const [w, h] = readWebpDimensions(resolvedLayer);
      if (w !== layer.box[2] || h !== layer.box[3]) {
        throw new Error(`WebP dimension mismatch in ${id}/${layer.file}: got ${w}x${h}, expected ${layer.box[2]}x${layer.box[3]}`);
      }
    }
  }
}

async function main() {
  fs.rmSync(STAGE_DIR, { recursive: true, force: true });
  fs.mkdirSync(STAGE_STORIES, { recursive: true });
  fs.mkdirSync(STAGE_ART, { recursive: true });

  try {
    // 1. 复制 public/data 与 public/art 静态资产到 staging（跳过仅 Web 按需使用的 wordbooks / stories 拆分目录，避免 APK 重复打包）
    copyDir(path.join(ROOT, "public", "data"), STAGE_DATA, new Set(["wordbooks", "stories"]));
    copyDir(path.join(ROOT, "public", "art"), STAGE_ART);

    // 2. 导出 TypeScript 中内置的 6 册主线剧情、雨夜来信、143 立绘清单与封面索引
    const mod = await loadTsExports();

    for (const book of BOOKS) {
      const story = await mod.loadBookStory(book);
      fs.writeFileSync(
        path.join(STAGE_STORIES, `${book}.json`),
        JSON.stringify(story),
        "utf8",
      );
    }

    fs.writeFileSync(
      path.join(STAGE_DATA, "story-letters.json"),
      JSON.stringify({
        chapters: mod.CHAPTERS,
        glossary: mod.GLOSSARY,
        endings: mod.ENDINGS,
        start: mod.STORY_START,
        scenes: mod.STORY,
      }),
      "utf8",
    );

    fs.writeFileSync(
      path.join(STAGE_DATA, "sprites.json"),
      JSON.stringify({
        catalog: mod.SPRITE_CATALOG,
        characters: mod.CHARACTER_META,
        lenaOutfits: mod.LENA_OUTFITS,
      }),
      "utf8",
    );

    fs.writeFileSync(
      path.join(STAGE_DATA, "covers-index.json"),
      JSON.stringify([...mod.COVER_GIDS]),
      "utf8",
    );

    // 3. 核验全部核心资产非空后再安全替换（先暂存旧目录，替换失败可自动回滚）
    verifyStaging();

    const backupOld = OUT_DIR + ".old";
    fs.rmSync(backupOld, { recursive: true, force: true });
    const hadOld = fs.existsSync(OUT_DIR);
    if (hadOld) fs.renameSync(OUT_DIR, backupOld);
    try {
      fs.renameSync(STAGE_DIR, OUT_DIR);
      if (hadOld) fs.rmSync(backupOld, { recursive: true, force: true });
    } catch (swapErr) {
      if (hadOld && !fs.existsSync(OUT_DIR) && fs.existsSync(backupOld)) {
        fs.renameSync(backupOld, OUT_DIR);
      }
      throw swapErr;
    }
  } catch (err) {
    fs.rmSync(STAGE_DIR, { recursive: true, force: true });
    throw err;
  } finally {
    fs.rmSync(TMP_BUNDLE, { force: true });
  }

  let totalFiles = 0;
  let totalBytes = 0;
  function walk(dir) {
    for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
      const p = path.join(dir, entry.name);
      if (entry.isDirectory()) walk(p);
      else {
        totalFiles++;
        totalBytes += fs.statSync(p).size;
      }
    }
  }
  walk(OUT_DIR);
  console.log(
    `Android assets exported: ${totalFiles} files (${(totalBytes / 1024 / 1024).toFixed(2)} MB) -> android/app/src/main/assets/`,
  );
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
