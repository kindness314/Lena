import { mkdirSync, readFileSync, writeFileSync } from "node:fs";
import * as OpenCC from "opencc-js";

const mode = process.argv[2] ?? "finalize";
const DATA = "public/data";
const TMP = ".tmp";
mkdirSync(TMP, { recursive: true });

const GLOSS_STOP = new Set([
  "的", "地", "得", "了", "是", "在", "有", "和", "与", "或", "等", "及",
  "把", "被", "给", "对", "为", "以", "于", "从", "到", "使", "让", "令",
  "做", "进行", "表示", "某人", "某物", "事物", "东西", "一个", "一种",
  "上", "下", "中", "里", "外", "这", "那", "他", "她", "它", "我", "你",
  "以及", "等等", "什么", "怎么", "我们", "他们", "她们", "它们",
]);

function glossTerms(zh) {
  const cleaned = String(zh ?? "")
    .replace(/[a-zA-Z]+\./g, " ")
    .replace(/[（(][^）)]*[）)]/g, " ");
  const out = [];
  for (const part of cleaned.split(/[\s,，;；、/|]+/)) {
    let term = part.replace(/[^\u4e00-\u9fa5]/g, "");
    if (term.length > 2 && /[的地得]$/.test(term)) term = term.slice(0, -1);
    if (!term || term.length > 8 || GLOSS_STOP.has(term) || out.includes(term)) continue;
    out.push(term);
  }
  return out;
}

if (mode === "prepare") {
  const s2t = OpenCC.Converter({ from: "cn", to: "t" });
  const existing = JSON.parse(readFileSync(`${DATA}/sentences.json`, "utf8"));
  const wordbooks = JSON.parse(readFileSync(`${DATA}/wordbooks.json`, "utf8"));
  const lookup = JSON.parse(readFileSync(`${DATA}/lookup.json`, "utf8"));
  const needed = new Set();
  for (const list of Object.values(wordbooks.books)) {
    for (const w of list) if (!Object.hasOwn(existing, w)) needed.add(w);
  }
  const variants = {};
  for (const w of needed) {
    const raw = lookup[w]?.zh ?? lookup[w.toLowerCase()]?.zh ?? wordbooks.entries[w]?.[2] ?? "";
    const terms = glossTerms(raw);
    const expanded = [];
    for (const term of terms) {
      if (!expanded.includes(term)) expanded.push(term);
      const trad = s2t(term);
      if (trad && !expanded.includes(trad)) expanded.push(trad);
    }
    if (expanded.length) variants[w] = expanded;
  }
  writeFileSync(`${TMP}/gloss-variants.json`, JSON.stringify(variants), "utf8");
  console.log(`Prepared gloss variants for ${Object.keys(variants).length} words`);
} else {
  const t2s = OpenCC.Converter({ from: "t", to: "cn" });
  const existing = JSON.parse(readFileSync(`${DATA}/sentences.json`, "utf8"));
  const wordbooks = JSON.parse(readFileSync(`${DATA}/wordbooks.json`, "utf8"));
  const raw = JSON.parse(readFileSync(`${TMP}/book-sentences-raw.json`, "utf8"));

  // Convert traditional -> simplified for Tatoeba & WikiMatrix
  const normalized = {};
  for (const [word, pairs] of Object.entries(raw)) {
    normalized[word] = pairs.map(([en, zh, src]) => [en, src === "unpc" ? zh : t2s(zh), src]);
  }

  const outDir = `${DATA}/sentences`;
  mkdirSync(outDir, { recursive: true });
  for (const [bookId, list] of Object.entries(wordbooks.books)) {
    const pack = {};
    let totalCovered = 0;
    for (const w of list) {
      if (Object.hasOwn(existing, w)) {
        totalCovered++;
      } else if (Object.hasOwn(normalized, w)) {
        pack[w] = normalized[w];
        totalCovered++;
      }
    }
    const json = JSON.stringify(pack);
    writeFileSync(`${outDir}/${bookId}.json`, json, "utf8");
    const pct = ((totalCovered / list.length) * 100).toFixed(1);
    console.log(`${bookId.padEnd(6)} extra=${Object.keys(pack).length} total=${totalCovered}/${list.length} (${pct}%) bytes=${json.length}`);
  }
}
