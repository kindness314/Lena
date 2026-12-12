/**
 * 将项目单源数据（词书、词卡详情、双语例句、720 篇小说、1,083 条资讯、6 册 144 路线 Galgame 剧情、
 * 雨夜来信番外、143 种立绘清单与全部 WebP 立绘/背景/封面）导出到 `android/app/src/main/assets/`。
 *
 * 特点：
 * - 不在 Git 中重复存 25+ MB 二进制资源，`android/app/src/main/assets/` 已加入 `.gitignore`；
 * - 本地或 GitHub Actions 构建 APK 前执行 `npm run android:assets` 即可零误差同步最新数据。
 */
import fs from "node:fs";
import path from "node:path";
import { pathToFileURL } from "node:url";
import { build } from "esbuild";

const ROOT = process.cwd();
const OUT_DIR = path.join(ROOT, "android", "app", "src", "main", "assets");
const OUT_DATA = path.join(OUT_DIR, "data");
const OUT_STORIES = path.join(OUT_DATA, "stories");
const OUT_ART = path.join(OUT_DIR, "art");
const TMP_BUNDLE = path.join(ROOT, ".tmp", "android-asset-exporter.mjs");

const BOOKS = ["zk", "gk", "cet4", "cet6", "ielts", "toefl"];

function copyDir(src, dst) {
  fs.mkdirSync(dst, { recursive: true });
  for (const entry of fs.readdirSync(src, { withFileTypes: true })) {
    if (entry.name.endsWith(".md")) continue;
    const s = path.join(src, entry.name);
    const d = path.join(dst, entry.name);
    if (entry.isDirectory()) copyDir(s, d);
    else fs.copyFileSync(s, d);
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

async function main() {
  fs.rmSync(OUT_DIR, { recursive: true, force: true });
  fs.mkdirSync(OUT_STORIES, { recursive: true });
  fs.mkdirSync(OUT_ART, { recursive: true });

  // 1. 复制 public/data 与 public/art 静态资产
  copyDir(path.join(ROOT, "public", "data"), OUT_DATA);
  copyDir(path.join(ROOT, "public", "art"), OUT_ART);

  // 2. 导出 TypeScript 中内置的 6 册主线剧情、雨夜来信、143 立绘清单与封面索引
  const mod = await loadTsExports();

  for (const book of BOOKS) {
    const story = await mod.loadBookStory(book);
    fs.writeFileSync(
      path.join(OUT_STORIES, `${book}.json`),
      JSON.stringify(story),
      "utf8",
    );
  }

  fs.writeFileSync(
    path.join(OUT_DATA, "story-letters.json"),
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
    path.join(OUT_DATA, "sprites.json"),
    JSON.stringify({
      catalog: mod.SPRITE_CATALOG,
      characters: mod.CHARACTER_META,
      lenaOutfits: mod.LENA_OUTFITS,
    }),
    "utf8",
  );

  fs.writeFileSync(
    path.join(OUT_DATA, "covers-index.json"),
    JSON.stringify([...mod.COVER_GIDS]),
    "utf8",
  );

  fs.rmSync(TMP_BUNDLE, { force: true });

  // 统计导出体积与文件数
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
