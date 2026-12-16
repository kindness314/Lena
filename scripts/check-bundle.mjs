import { existsSync, readdirSync, readFileSync, statSync } from "node:fs";
import path from "node:path";

const DIST = path.join(process.cwd(), "dist");
const ASSETS = path.join(DIST, "assets");
const INDEX_HTML = path.join(DIST, "index.html");
const SW_JS = path.join(DIST, "sw.js");

const MAX_ENTRY_JS_KB = 140;
const MAX_ENTRY_CSS_KB = 55;
const MAX_PRECACHE_KB = 3_100;

if (!existsSync(INDEX_HTML) || !existsSync(ASSETS)) {
  console.error("dist/ missing; run `npm run build` first.");
  process.exit(1);
}

const html = readFileSync(INDEX_HTML, "utf8");
const failures = [];

  // 1. 首屏禁止 modulepreload 任何懒视图 chunk，防止回退到冷启动全量拉取（不依赖属性顺序）
const preloads = [...html.matchAll(/<link\b[^>]*\brel="modulepreload"[^>]*>/gi)].map((m) => m[0]);
if (preloads.length > 0) {
  failures.push(`index.html unexpectedly modulepreloads chunks: ${preloads.join(", ")}`);
}

// 2. 禁止剧情扩张回退成巨型 JS chunk
const assetFiles = readdirSync(ASSETS);
const storyJsChunks = assetFiles.filter((f) => /^story-[a-z0-9_]+-[1-6]-.+\.js$/.test(f));
if (storyJsChunks.length > 0) {
  failures.push(`unexpected story expansion JS chunks emitted: ${storyJsChunks.join(", ")}`);
}

// 3. 入口 JS / CSS 体积预算
const entryJs = assetFiles.find((f) => /^index-.+\.js$/.test(f));
const entryCss = assetFiles.find((f) => /^index-.+\.css$/.test(f));
if (!entryJs) {
  failures.push("missing index-*.js entry chunk");
} else {
  const kb = statSync(path.join(ASSETS, entryJs)).size / 1024;
  if (kb > MAX_ENTRY_JS_KB) {
    failures.push(`entry JS ${entryJs} is ${kb.toFixed(1)} KB (budget <= ${MAX_ENTRY_JS_KB} KB)`);
  }
}
if (!entryCss) {
  failures.push("missing index-*.css entry stylesheet");
} else {
  const kb = statSync(path.join(ASSETS, entryCss)).size / 1024;
  if (kb > MAX_ENTRY_CSS_KB) {
    failures.push(`entry CSS ${entryCss} is ${kb.toFixed(1)} KB (budget <= ${MAX_ENTRY_CSS_KB} KB)`);
  }
}

// 4. Workbox precache 总体积预算与隔离断言（从 dist/sw.js 解析预缓存清单，缺失或 0 匹配均直接失败）
let precacheKb = 0;
if (!existsSync(SW_JS)) {
  failures.push("dist/sw.js missing; PWA service worker was not generated");
} else {
  const sw = readFileSync(SW_JS, "utf8");
  const urls = [...sw.matchAll(/url\s*:\s*["']([^"']+)["']/g)].map((m) => m[1]);
  const seen = new Set();
  for (const rel of urls) {
    if (seen.has(rel)) continue;
    seen.add(rel);
    if (/^assets\/live2d-stage-.+\.js$/.test(rel)) {
      failures.push(`live2d-stage lazy chunk must not be precached: ${rel}`);
    }
    const full = path.join(DIST, rel);
    if (existsSync(full)) precacheKb += statSync(full).size / 1024;
  }
  if (seen.size === 0) {
    failures.push("parsed 0 precache entries from dist/sw.js; check Workbox output format");
  }
  if (precacheKb > MAX_PRECACHE_KB) {
    failures.push(`PWA precache is ${precacheKb.toFixed(1)} KB (budget <= ${MAX_PRECACHE_KB} KB)`);
  }
}

if (failures.length > 0) {
  console.error(`BUNDLE BUDGET FAILED:\n- ${failures.join("\n- ")}`);
  process.exit(1);
}

const jsKb = (statSync(path.join(ASSETS, entryJs)).size / 1024).toFixed(1);
const cssKb = (statSync(path.join(ASSETS, entryCss)).size / 1024).toFixed(1);
console.log(
  `Bundle budget OK: entry JS=${jsKb} KB (<= ${MAX_ENTRY_JS_KB}), entry CSS=${cssKb} KB (<= ${MAX_ENTRY_CSS_KB}), precache=${precacheKb.toFixed(1)} KB (<= ${MAX_PRECACHE_KB}), preloads=0, storyJsChunks=0`,
);
