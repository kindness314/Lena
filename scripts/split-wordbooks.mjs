import { mkdirSync, readFileSync, writeFileSync } from "node:fs";
import { ROOT, readJson } from "./lib/sources.mjs";

const WORDS_FILE = new URL("public/data/words.json", ROOT);
const WORDBOOKS_FILE = new URL("public/data/wordbooks.json", ROOT);
const OUT_DIR = new URL("public/data/wordbooks/", ROOT);

const legacy = readJson(WORDS_FILE);
const wb = readJson(WORDBOOKS_FILE);

const counts = {
  zk: wb.books.zk.length,
  gk: wb.books.gk.length,
  cet4: wb.books.cet4.length,
  cet6: legacy.length,
  cet6_full: wb.books.cet6_full.length,
  ielts: wb.books.ielts.length,
  toefl: wb.books.toefl.length,
};

const files = new Map();
files.set("index.json", `${JSON.stringify({ source: wb.source, counts }, null, 2)}\n`);

for (const [id, words] of Object.entries(wb.books)) {
  const entries = {};
  for (const word of words) {
    if (Object.hasOwn(wb.entries, word)) {
      entries[word] = wb.entries[word];
    }
  }
  files.set(`${id}.json`, `${JSON.stringify({ words, entries })}\n`);
}

const checkOnly = process.argv.includes("--check");
if (!checkOnly) mkdirSync(OUT_DIR, { recursive: true });

for (const [name, content] of files) {
  const target = new URL(name, OUT_DIR);
  if (checkOnly) {
    const actual = readFileSync(target, "utf8");
    if (actual !== content) throw new Error(`public/data/wordbooks/${name} is out of sync with wordbooks.json`);
  } else {
    writeFileSync(target, content, "utf8");
  }
}

const summary = [...files.entries()]
  .map(([name, content]) => `${name}:${(Buffer.byteLength(content) / 1024).toFixed(1)}KB`)
  .join(" ");
console.log(`${checkOnly ? "Checked" : "Split"} wordbooks -> ${summary}`);
