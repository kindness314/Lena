import { createReadStream, readFileSync, writeFileSync } from "node:fs";
import { createInterface } from "node:readline";
import { cleanZh, parseCsvLine, posKey } from "./lib/ecdict.mjs";
import { RAW_DIR, RAW_MANIFEST, ROOT, readJson, sha256File } from "./lib/sources.mjs";

const SOURCE = new URL("ecdict.csv", RAW_DIR);
const OUTPUT = new URL("public/data/wordbooks.json", ROOT);
const LEGACY = new URL("public/data/words.json", ROOT);
const TAGS = ["zk", "gk", "cet4", "cet6_full", "ielts", "toefl"];
const HEADWORD = /^[A-Za-z]+(?:['-][A-Za-z]+)*$/;
const MISSPELLINGS = new Set(["reservior", "uptodate"]);

function sourceRank(bnc, frq) {
  const ranks = [Number(bnc), Number(frq)].filter((rank) => rank > 0);
  return ranks.length ? Math.min(...ranks) : 0;
}

function inflections(exchange, word) {
  const forms = new Set();
  for (const part of exchange.split("/")) {
    const [type, value] = part.split(":");
    if (!/^[pdri3ts]$/.test(type) || !value) continue;
    for (const form of value.toLowerCase().split(",")) {
      const spelling = form.trim();
      if (HEADWORD.test(spelling) && spelling !== word) forms.add(spelling);
    }
  }
  return [...forms];
}

const source = readJson(RAW_MANIFEST).find(({ name }) => name === "ecdict.csv");
if (!source) throw new Error("ecdict.csv missing from scripts/sources/raw.json");
if ((await sha256File(SOURCE)) !== source.sha256) throw new Error("ecdict.csv hash mismatch");

const legacy = new Set(readJson(LEGACY).map(({ id }) => id));
const tagged = new Map();
const rows = createInterface({ input: createReadStream(SOURCE), crlfDelay: Infinity });
for await (const line of rows) {
  const [word, phonetic, , translation, pos, , , rawTags, bnc, frq, exchange] = parseCsvLine(line);
  if (!rawTags || !HEADWORD.test(word) || MISSPELLINGS.has(word) || tagged.has(word)) continue;
  const rawTagList = rawTags.split(/\s+/);
  const tags = TAGS.filter((tag) => (tag === "cet6_full" ? rawTagList.includes("cet6") : rawTagList.includes(tag)));
  if (!tags.length) continue;
  const gloss = cleanZh(translation.replace(/<([\p{Script=Han}]{1,4})>/gu, "〔$1〕"));
  if (!/\p{Script=Han}/u.test(gloss) || /[<>\ufffd]/.test(gloss)) continue;
  const rank = sourceRank(bnc, frq);
  const forms = inflections(exchange, word.toLowerCase());
  const entry = [phonetic, posKey(pos, translation), gloss, rank];
  if (forms.length) entry.push(forms);
  tagged.set(word, { tags, rank, entry });
}

// Keep dictionary entries once, even when they belong to several books.
// Original six-level entries continue to come from the untouched words.json.
const entries = [...tagged.entries()];
const compareWords = ([a], [b]) => (a < b ? -1 : a > b ? 1 : 0);
entries.sort(compareWords);
const extra = entries.filter(([word]) => !legacy.has(word));
entries.sort((a, b) => (a[1].rank || Infinity) - (b[1].rank || Infinity) || compareWords(a, b));
const books = Object.fromEntries(TAGS.map((tag) => [tag, entries.filter(([, row]) => row.tags.includes(tag)).map(([word]) => word)]));
const provenance = { url: source.url, sha256: source.sha256, license: source.license };
const output = [
  "{",
  `  \"source\": ${JSON.stringify(provenance)},`,
  `  \"books\": {\n${Object.entries(books).map(([tag, words]) => `    \"${tag}\": ${JSON.stringify(words)}`).join(",\n")}\n  },`,
  `  \"entries\": {\n${extra.map(([word, row]) => `    ${JSON.stringify(word)}: ${JSON.stringify(row.entry)}`).join(",\n")}\n  }`,
  "}",
  "",
].join("\n");

if (process.argv.includes("--check")) {
  if (readFileSync(OUTPUT, "utf8") !== output) throw new Error("wordbooks.json differs from the pinned CSV build");
} else {
  writeFileSync(OUTPUT, output);
}
console.log(`cet6=${legacy.size} ${TAGS.map((tag) => `${tag}=${books[tag].length}`).join(" ")} extra=${extra.length}`);
