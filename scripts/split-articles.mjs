import { mkdirSync, readFileSync, rmSync, writeFileSync } from "node:fs";

const DATA_DIR = new URL("../public/data/", import.meta.url);
const OUT_DIR = new URL("articles/", DATA_DIR);

export const CATEGORY_SLUG = {
  "童话": "fairytale",
  "科幻": "scifi",
  "文学": "literature",
  "成长": "growth",
  "冒险": "adventure",
  "社会": "society",
  "思想": "thought",
  "历史": "history",
  "侦探": "detective",
  "科学": "science",
};

const articles = JSON.parse(readFileSync(new URL("articles.json", DATA_DIR), "utf8"));
mkdirSync(OUT_DIR, { recursive: true });

const bySlug = new Map();
const index = [];

for (const art of articles) {
  const slug = CATEGORY_SLUG[art.category] ?? "other";
  if (!bySlug.has(slug)) bySlug.set(slug, []);
  bySlug.get(slug).push(art);
  const { paragraphs: _p, paragraphsZh, translation, ...meta } = art;
  index.push({
    ...meta,
    catFile: slug,
    hasTranslation: Boolean(paragraphsZh?.length === art.paragraphs.length && translation),
  });
}

writeFileSync(new URL("articles-index.json", DATA_DIR), JSON.stringify(index));
for (const [slug, list] of bySlug) {
  writeFileSync(new URL(`${slug}.json`, OUT_DIR), JSON.stringify(list));
}
if (!process.argv.includes("--keep-monolith")) {
  rmSync(new URL("articles.json", DATA_DIR), { force: true });
}

console.log(
  `Split ${articles.length} articles -> articles-index.json (${(JSON.stringify(index).length / 1024).toFixed(1)} KB) + ${bySlug.size} category chunks`,
);
