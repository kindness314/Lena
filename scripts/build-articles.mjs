import { existsSync, readdirSync, readFileSync, statSync, writeFileSync } from "node:fs";
import { BOOK_DIR, ARTICLE_MANIFEST, ARTICLE_EXTENSION_MANIFEST, readJson, sha256File } from "./lib/sources.mjs";

const OUT = new URL("../public/data/", import.meta.url);
const sources = [...readJson(ARTICLE_MANIFEST), ...readJson(ARTICLE_EXTENSION_MANIFEST)];
const words = JSON.parse(readFileSync(new URL("words.json", OUT), "utf8"));
const forms = JSON.parse(readFileSync(new URL("forms.json", OUT), "utf8"));
const sentences = JSON.parse(readFileSync(new URL("sentences.json", OUT), "utf8"));
const targets = new Set(words.map((w) => w.w));
const byWord = new Map(words.map((w) => [w.w, w]));
const TOKEN = /[\p{L}]+(?:['’-][\p{L}]+)*/gu;
const KEY_MIN = 6;
const KEY_MAX = 18;
// Article length drives the number of highlighted words: a short 380-word
// excerpt gets six, a full 980-word excerpt gets sixteen. The cap keeps the
// page from becoming a wall of dashes.
const keyTarget = (wordCount) => Math.min(KEY_MAX, Math.max(KEY_MIN, Math.round(wordCount / 60)));
const KEY_CANDIDATE = /^[a-z][a-z'-]*$/;
const HEADER = /\*\*\* ?START OF (THE|THIS) PROJECT GUTENBERG EBOOK[^\n]*\*\*\*/i;
const FOOTER = /\*\*\* ?END OF (THE|THIS) PROJECT GUTENBERG EBOOK[^\n]*\*\*\*/i;
const NUMBERED_HEADING = /^(?:chapter|stave|book|part|section)\s+(?:\d+|[ivxlcdm]+)\b/i;
const SHORT_HEADING = /^(?:[IVXLCDM]+\.?|0\d\s+[A-Z].*)$/;
const MAX_PARAGRAPH_WORDS = 320;
const sentenceSegmenter = new Intl.Segmenter("en", { granularity: "sentence" });

function body(text) {
  const start = text.search(HEADER);
  const end = text.search(FOOTER);
  let slice = start >= 0 ? text.slice(start) : text;
  if (end >= 0) slice = slice.slice(0, slice.search(FOOTER));
  return slice.replace(/\r\n/g, "\n");
}

function paragraphs(text) {
  return text
    .split(/\n\s*\n/)
    .map((p) => p.replace(/\s*\n\s*/g, " ").trim())
    .map((p) => p.replace(/_([^_]+)_/g, "$1"))
    .filter((p) => p.length >= 100 && p.length <= 2800)
    .filter((p) => !/^(CHAPTER|Chapter|BOOK|Book|PART|Part|SECTION|Section)\b/.test(p))
    .filter((p) => !/^\d+$/.test(p))
    .filter((p) => !/^\[\d+\]/.test(p))
    .filter((p) => (p.match(/[.!?](?:\s|$)/g) ?? []).length >= 1)
    .filter((p) => !/\[Illustration|\[Footnote|Project Gutenberg|Transcriber|www\.gutenberg/i.test(p))
    .filter((p) => {
      const letters = [...p].filter((c) => /[A-Za-z]/.test(c)).length;
      const nonSpace = [...p].filter((c) => !/\s/.test(c)).length;
      return nonSpace > 0 && letters / nonSpace >= 0.58;
    })
    .filter((p) => !/^[A-Z\s.,;:'"()-]+$/.test(p));
}

// Extension ranges are inclusive, one-based lines of the pinned UTF-8 text.
// Keep the contiguous prose, including short dialogue, between those boundaries.
function chapterParagraphs(lines, src, first, last) {
  const start = src.startLine - 1;
  const end = src.endLine;
  const heading = src.headingLine - 1;
  if (![start, end, heading].every(Number.isInteger) ||
      first < 0 || last < 0 || heading <= first || heading >= start ||
      start >= end || end > last || lines[heading]?.trim() !== src.heading ||
      (src.subtitle && lines.slice(heading + 1, start).find((line) => line.trim())?.trim() !== src.subtitle) ||
      !lines[start]?.trim() || !lines[end - 1]?.trim() ||
      lines[start - 1]?.trim() || lines[end]?.trim()) {
    throw new Error("invalid chapter heading or excerpt boundaries");
  }
  const shortHeadings = SHORT_HEADING.test(src.heading);
  for (let i = heading + 1; i < end; i++) {
    const line = lines[i].trim();
    if (!lines[i - 1].trim() && !lines[i + 1].trim() && (NUMBERED_HEADING.test(line) || (shortHeadings && SHORT_HEADING.test(line)))) {
      throw new Error(`excerpt crosses another chapter heading at line ${i + 1}`);
    }
  }
  return lines.slice(start, end).join("\n").split(/\n\s*\n/)
    .map((p) => p.replace(/\s*\n\s*/g, " ").trim().replace(/_([^_]+)_/g, "$1"))
    .flatMap(splitLongProse);
}

function splitLongProse(paragraph) {
  if (tokens(paragraph).length <= MAX_PARAGRAPH_WORDS) return [paragraph];
  const chunks = [];
  let chunk = "";
  let count = 0;
  for (const { segment } of sentenceSegmenter.segment(paragraph)) {
    const words = tokens(segment).length;
    if (count && count + words > MAX_PARAGRAPH_WORDS) {
      chunks.push(chunk.trim());
      chunk = "";
      count = 0;
    }
    chunk += segment;
    count += words;
  }
  if (chunk) chunks.push(chunk.trim());
  return chunks;
}

function tokens(p) {
  const out = [];
  for (const raw of p.match(TOKEN) ?? []) {
    let t = raw.toLowerCase().replace(/’/g, "'");
    if (t.endsWith("'s")) t = t.slice(0, -2);
    out.push(forms[t] ?? t);
  }
  return out;
}

// Dated/offensive terms stay readable but are not promoted as study targets.
const KEY_EXCLUDE = new Set(["negro", "oriental"]);

function keyWords(picked, found, limit) {
  const occurrences = new Map();
  const firstSeen = new Map();
  let index = 0;
  for (const p of picked) {
    for (const word of tokens(p)) {
      if (!found.has(word) || !KEY_CANDIDATE.test(word)) continue;
      occurrences.set(word, (occurrences.get(word) ?? 0) + 1);
      if (!firstSeen.has(word)) firstSeen.set(word, index);
      index += 1;
    }
  }
  const ranked = [...occurrences]
    .filter(([word]) => !KEY_EXCLUDE.has(word))
    .map(([word, count]) => {
      const meta = byWord.get(word);
      // Advanced words first; within a tier, rarer sourceRank wins.
      // Occurrences and a real example only act as tie-breakers.
      const score =
        (meta?.tier === "advanced" ? 1000 : 0) +
        Math.min(meta?.sourceRank ?? 0, 9000) +
        Math.min(count, 4) * 20 +
        (sentences[word]?.length ? 10 : 0);
      return { word, score, count };
    });
  ranked.sort(
    (a, b) =>
      b.score - a.score ||
      b.count - a.count ||
      (firstSeen.get(a.word) ?? 0) - (firstSeen.get(b.word) ?? 0),
  );
  return ranked
    .slice(0, limit)
    .sort((a, b) => (firstSeen.get(a.word) ?? 0) - (firstSeen.get(b.word) ?? 0))
    .map((x) => x.word);
}

// Existing 20th-century works in the base catalog are also tagged "现代" alongside newly added modern books.
const MODERN_LEGACY_GIDS = new Set([16, 45, 47, 62, 139, 140, 146, 204, 215, 219, 233, 289, 408, 451, 541, 558, 775, 780, 863, 1155, 1162, 1596, 1695, 2376, 5200, 25420, 64317]);
const BOOK_TITLES_ZH_PATH = new URL("./sources/book-titles-zh.json", import.meta.url);
if (!existsSync(BOOK_TITLES_ZH_PATH)) {
  throw new Error("Missing required Chinese book title mapping: scripts/sources/book-titles-zh.json");
}
const bookTitlesZh = JSON.parse(readFileSync(BOOK_TITLES_ZH_PATH, "utf8"));
const articles = [];
const fail = [];
let previousById = new Map();
const shardsDir = new URL("articles/", OUT);
if (existsSync(shardsDir)) {
  for (const file of readdirSync(shardsDir).filter((f) => f.endsWith(".json")).sort()) {
    const chunk = JSON.parse(readFileSync(new URL(file, shardsDir), "utf8"));
    if (!Array.isArray(chunk)) throw new Error(`Invalid article shard: articles/${file}`);
    for (const a of chunk) previousById.set(a.id, a);
  }
}
const monolithicPath = new URL("articles.json", OUT);
if (existsSync(monolithicPath)) {
  const previous = JSON.parse(readFileSync(monolithicPath, "utf8"));
  if (!Array.isArray(previous)) throw new Error("Invalid articles.json");
  // 若 articles.json 存在（例如 translate-articles.mjs 刚写入的新译文），优先保留其更新的译文
  for (const a of previous) {
    if (a.paragraphsZh?.length && a.translation) previousById.set(a.id, a);
    else if (!previousById.has(a.id)) previousById.set(a.id, a);
  }
}
let book;
for (const src of sources) {
  const title = src.chapter ? `${src.bookTitle} · ${src.chapter}` : src.title;
  let picked;
  try {
    if (book?.gid !== src.gid || book.sha256 !== src.sha256 || book.bytes !== src.bytes) {
      const path = new URL(`pg${src.gid}.txt`, BOOK_DIR);
      if (statSync(path).size !== src.bytes) throw new Error("byte length mismatch");
      if ((await sha256File(path)) !== src.sha256) throw new Error("sha256 mismatch");
      const text = readFileSync(path, "utf8");
      if (src.chapter) {
        const lines = text.replace(/\r\n/g, "\n").split("\n");
        book = { gid: src.gid, sha256: src.sha256, bytes: src.bytes, lines,
          first: lines.findIndex((line) => HEADER.test(line)),
          last: lines.findIndex((line) => FOOTER.test(line)) };
      } else {
        book = { gid: src.gid, sha256: src.sha256, bytes: src.bytes, paragraphs: paragraphs(body(text)) };
      }
    }
    if (src.chapter) {
      picked = chapterParagraphs(book.lines, src, book.first, book.last);
    } else {
      if (src.end >= book.paragraphs.length) {
        throw new Error(`end=${src.end} but only ${book.paragraphs.length} paragraphs`);
      }
      picked = book.paragraphs.slice(src.start, src.end + 1);
    }
  } catch (err) {
    fail.push(`${title}: ${err.message}`);
    continue;
  }
  const wordCount = picked.reduce((n, p) => n + tokens(p).length, 0);
  if (picked.length < 3) fail.push(`${title}: only ${picked.length} paragraphs`);
  if (wordCount < 380 || wordCount > 980) fail.push(`${title}: ${wordCount} words outside 380-980`);
  if (picked.some((p) => tokens(p).length > MAX_PARAGRAPH_WORDS)) fail.push(`${title}: paragraph over ${MAX_PARAGRAPH_WORDS} words`);
  const found = new Set(picked.flatMap((p) => tokens(p)).filter((w) => targets.has(w)));
  const keyLimit = keyTarget(wordCount);
  const keys = keyWords(picked, found, keyLimit);
  // Every selection must expose at least 7 current target words. A few legacy
  // short works stay available after the gk filter and are intentionally kept
  // for reading continuity.
  if (found.size < 7) fail.push(`${title}: only ${found.size} target words`);
  if (keys.length < keyLimit) fail.push(`${title}: only ${keys.length}/${keyLimit} key words`);
  if (!src.category || !src.level) fail.push(`${title}: category/level missing`);

  const id = src.id ?? String(src.gid);
  const previous = previousById.get(id);
  const preserved =
    previous?.paragraphsZh?.length === picked.length &&
    previous.paragraphsZh.every((p) => /[\u4e00-\u9fa5]/.test(p)) &&
    previous.translation?.kind === "machine" && previous.translation.provider && previous.translation.retrieved &&
    previous.paragraphs?.length === picked.length &&
    previous.paragraphs.every((p, i) => p === picked[i])
      ? { paragraphsZh: previous.paragraphsZh, translation: previous.translation }
      : {};
  const bookKey = `pg${src.gid}`;
  const bookTitle = (src.bookTitle ?? src.title.replace(/\s*·\s*选段\s*\d+$/u, "")).trim();
  const bookTitleZh = typeof bookTitlesZh[String(src.gid)] === "string" ? bookTitlesZh[String(src.gid)].trim() : "";
  if (!bookTitleZh) fail.push(`${title}: missing Chinese title for pg${src.gid} in scripts/sources/book-titles-zh.json`);
  articles.push({
    id,
    title,
    bookKey,
    bookTitle,
    ...(bookTitleZh ? { bookTitleZh } : {}),
    ...(src.chapter ? { chapter: src.chapter } : {}),
    author: src.author,
    source: `Project Gutenberg · ${src.author}`,
    url: src.sourceUrl,
    license: src.license,
    retrieved: src.retrieved,
    category: src.category,
    era: src.era ?? (MODERN_LEGACY_GIDS.has(src.gid) ? "现代" : "经典"),
    level: src.level,
    wordCount,
    targetWords: found.size,
    keyWords: keys,
    paragraphs: picked,
    ...preserved,
  });
  console.log(`${src.category}/${src.level} ${title}: ${picked.length} paragraphs, ${wordCount} words, ${found.size} targets, ${keys.length} key words`);
}

if (fail.length) {
  console.error(`article build failed:\n- ${fail.join("\n- ")}`);
  process.exit(1);
}
writeFileSync(new URL("articles.json", OUT), JSON.stringify(articles));
console.log(`articles=${articles.length}`);
