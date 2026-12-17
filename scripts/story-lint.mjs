import { readFileSync, readdirSync } from "node:fs";
import path from "node:path";

const root = process.cwd();
const storiesDir = path.join(root, "public", "data", "stories");
const books = ["zk", "gk", "cet4", "cet6", "cet6_full", "ielts", "toefl"];
const listPattern = /(\b[\w'-]+(?: [\w'-]+)?, ){3,}(?:and |or )?[\w'-]+/;
const variantBlacklist = /\b(vitamine|cigaret|accessary|programed|judgement)\b/i;

console.log("=== Lena Story Baseline Lint Report (read-only) ===\n");
console.log("Book       | Passages | EN Words | Avg EN Chars | List-like | Variant | >750ch");
console.log("-----------|----------|----------|--------------|-----------|---------|-------");

for (const book of books) {
  const dir = path.join(storiesDir, book);
  let files = [];
  try {
    files = readdirSync(dir).filter((f) => f.endsWith(".json")).sort();
  } catch {
    continue;
  }
  let passages = 0;
  let enWords = 0;
  let enChars = 0;
  let listLike = 0;
  let variantHits = 0;
  let over750 = 0;

  for (const file of files) {
    const data = JSON.parse(readFileSync(path.join(dir, file), "utf8"));
    for (const [en] of data) {
      passages++;
      enChars += en.length;
      enWords += en.trim().split(/\s+/).filter(Boolean).length;
      if (listPattern.test(en)) listLike++;
      if (variantBlacklist.test(en)) variantHits++;
      if (en.length > 750) over750++;
    }
  }
  const avgChars = passages ? Math.round(enChars / passages) : 0;
  console.log(
    `${book.padEnd(10)} | ${String(passages).padStart(8)} | ${String(enWords).padStart(8)} | ${String(avgChars).padStart(12)} | ${String(listLike).padStart(9)} | ${String(variantHits).padStart(7)} | ${String(over750).padStart(6)}`,
  );
}
