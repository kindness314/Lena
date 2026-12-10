import { existsSync } from "node:fs";
import { BOOK_DIR, RAW_DIR, ARTICLE_MANIFEST, ARTICLE_EXTENSION_MANIFEST, RAW_MANIFEST, isSha256, readJson, sourceUrl } from "./lib/sources.mjs";

const raw = readJson(RAW_MANIFEST);
const original = readJson(ARTICLE_MANIFEST);
const extension = readJson(ARTICLE_EXTENSION_MANIFEST);
const articles = [...original, ...extension];
const originalBooks = new Set(original.map((item) => item.gid));
const newBooks = new Map();
const bookFiles = new Map();
const fail = [];
const names = new Set();
const ids = new Set();
const categories = new Map();

for (const item of raw) {
  if (!/^[a-z0-9._-]+$/i.test(item.name)) fail.push(`raw: unsafe name ${item.name}`);
  if (names.has(item.name)) fail.push(`raw: duplicate ${item.name}`);
  names.add(item.name);
  if (!isSha256(item.sha256)) fail.push(`${item.name}: bad sha256`);
  if (!Number.isInteger(item.bytes) || item.bytes <= 0) fail.push(`${item.name}: bad bytes`);
  try { sourceUrl(item.url, "raw"); } catch (err) { fail.push(`${item.name}: ${err.message}`); }
  if (!existsSync(new URL(item.name, RAW_DIR))) fail.push(`${item.name}: not downloaded`);
}

for (const item of articles) {
  const title = item.chapter ? `${item.bookTitle} · ${item.chapter}` : item.title;
  if (!Number.isInteger(item.gid) || item.gid <= 0) fail.push(`${title}: bad gid`);
  const id = typeof item.id === "string" && item.id ? item.id : String(item.gid);
  if (ids.has(id)) fail.push(`${title}: duplicate id ${id}`);
  ids.add(id);
  if (!isSha256(item.sha256)) fail.push(`${title}: bad sha256`);
  if (!Number.isInteger(item.bytes) || item.bytes <= 0) fail.push(`${title}: bad bytes`);
  if (item.chapter) {
    if (!item.id || !item.bookTitle || !item.heading || originalBooks.has(item.gid)) {
      fail.push(`${title}: invalid chapter metadata or previously used book`);
    }
    if (![item.headingLine, item.startLine, item.endLine].every(Number.isInteger) ||
        item.headingLine < 1 || item.startLine <= item.headingLine || item.endLine <= item.startLine) {
      fail.push(`${title}: invalid excerpt line range`);
    }
    const selections = newBooks.get(item.gid) ?? [];
    selections.push(item);
    newBooks.set(item.gid, selections);
  } else if (!Number.isInteger(item.start) || !Number.isInteger(item.end) || item.start < 0 || item.end < item.start) {
    fail.push(`${title}: bad paragraph range ${item.start}-${item.end}`);
  }
  if (!item.category || !item.level) fail.push(`${title}: category/level missing`);
  if (!title || !item.author) fail.push(`${title}: title/author missing`);
  if (item.license !== "公有领域（美国）" || !/^\d{4}-\d{2}-\d{2}$/.test(item.retrieved)) {
    fail.push(`${title}: invalid license or retrieval date`);
  }
  try {
    const parsed = sourceUrl(item.textUrl, "gutenberg");
    if (parsed.gid !== item.gid) fail.push(`${title}: url gid mismatch`);
    if (item.sourceUrl !== `https://www.gutenberg.org/ebooks/${item.gid}`) fail.push(`${title}: sourceUrl mismatch`);
  } catch (err) { fail.push(`${title}: ${err.message}`); }
  const existing = bookFiles.get(item.gid);
  if (existing) {
    if (item.sha256 !== existing.sha256 || item.bytes !== existing.bytes || item.textUrl !== existing.textUrl) {
      fail.push(`${title}: conflicting source file for pg${item.gid}`);
    }
  } else {
    bookFiles.set(item.gid, item);
    if (!existsSync(new URL(`pg${item.gid}.txt`, BOOK_DIR))) fail.push(`pg${item.gid}.txt: not downloaded`);
  }
  categories.set(item.category, (categories.get(item.category) ?? 0) + 1);
}

if (original.length !== 600) fail.push(`expected 600 original selections, got ${original.length}`);
if (extension.length < 100 || newBooks.size < 20) {
  fail.push(`need at least 100 new excerpts from 20 new books, got ${extension.length} from ${newBooks.size}`);
}
for (const [gid, selections] of newBooks) {
  selections.sort((a, b) => a.headingLine - b.headingLine);
  for (let i = 1; i < selections.length; i++) {
    if (selections[i - 1].endLine >= selections[i].headingLine) {
      fail.push(`pg${gid}: ${selections[i - 1].chapter} crosses the next selected chapter boundary`);
    }
  }
}
for (const [cat, n] of categories) if (n < 2) fail.push(`category ${cat}: only ${n} article(s)`);
for (const cat of ["童话", "成长", "冒险", "侦探", "文学", "科幻", "历史", "思想", "科学", "社会"]) {
  if (!categories.has(cat)) fail.push(`missing category ${cat}`);
}

if (fail.length) {
  console.error(`source check failed:\n- ${fail.join("\n- ")}`);
  process.exit(1);
}
console.log(`source manifests ok: ${raw.length} raw, ${articles.length} articles, ${categories.size} categories`);
