import assert from "node:assert/strict";
import { ROOT, RAW_MANIFEST, readJson, sha256File } from "./lib/sources.mjs";

const LEGACY = new URL("public/data/words.json", ROOT);
const ARTIFACT = new URL("public/data/wordbooks.json", ROOT);
const EXPECTED = { zk: 1600, gk: 3674, cet4: 3844, cet6_full: 5406, ielts: 5038, toefl: 6970 };
const OVERLAP_WITH_LEGACY = { zk: 0, gk: 0, cet4: 1630, cet6_full: 2542, ielts: 1634, toefl: 1730 };
const SAFE_WORD = /^[A-Za-z]+(?:['-][A-Za-z]+)*$/;

assert.equal(await sha256File(LEGACY), "479bed314398ec4d6a9d19088cbe105c76901230bd0f4fd7c212212d462561a2", "original CET6 data bytes");
const legacy = new Set(readJson(LEGACY).map(({ id }) => id));
assert.equal(legacy.size, 2636);

const { source, books, entries } = readJson(ARTIFACT);
const { url, sha256, license } = readJson(RAW_MANIFEST).find(({ name }) => name === "ecdict.csv");
assert.deepEqual(source, { url, sha256, license }, "ECDICT source does not match the pinned manifest");
assert.deepEqual(Object.keys(books), Object.keys(EXPECTED), "unexpected wordbook keys");

const used = new Set();
for (const [id, words] of Object.entries(books)) {
  assert.equal(words.length, EXPECTED[id], `${id}: count`);
  assert.equal(new Set(words).size, words.length, `${id}: duplicate headword`);
  assert.equal(words.filter((word) => legacy.has(word)).length, OVERLAP_WITH_LEGACY[id], `${id}: legacy overlap`);
  for (const word of words) {
    assert.match(word, SAFE_WORD, `${id}: invalid headword`);
    if (legacy.has(word)) continue;
    assert(Object.hasOwn(entries, word), `${id}: ${word} has no glossary entry`);
    used.add(word);
  }
}

assert.equal(used.size, 8708, "new unique words");
assert.equal(Object.keys(entries).length, used.size, "unused or duplicate glossary entries");
for (const [word, [phonetic, pos, gloss, rank, forms = []]] of Object.entries(entries)) {
  assert.equal(typeof phonetic, "string", `${word}: missing phonetic field`);
  assert.match(pos, /^(?:[a-z]+|\?)$/i, `${word}: missing part of speech`);
  assert.match(gloss, /\p{Script=Han}/u, `${word}: missing Chinese definition`);
  assert.doesNotMatch(gloss, /[<>\ufffd\n]/u, `${word}: bad definition`);
  assert(Number.isInteger(rank) && rank >= 0, `${word}: invalid corpus rank`);
  assert(forms.every((form) => SAFE_WORD.test(form)), `${word}: invalid word form`);
}

// Verify split per-book Web artifacts stay in sync with wordbooks.json
const splitIndex = readJson(new URL("public/data/wordbooks/index.json", ROOT));
assert.deepEqual(splitIndex.source, source, "wordbooks/index.json source mismatch");
assert.equal(splitIndex.counts.cet6, legacy.size, "wordbooks/index.json cet6 count mismatch");
for (const [id, words] of Object.entries(books)) {
  assert.equal(splitIndex.counts[id], words.length, `wordbooks/index.json ${id} count mismatch`);
  const splitBook = readJson(new URL(`public/data/wordbooks/${id}.json`, ROOT));
  assert.deepEqual(splitBook.words, words, `wordbooks/${id}.json words mismatch`);
  for (const word of words) {
    if (legacy.has(word)) continue;
    assert.deepEqual(splitBook.entries[word], entries[word], `wordbooks/${id}.json entry mismatch for ${word}`);
  }
}

console.log(`Wordbooks verified: cet6=${legacy.size} ${Object.entries(EXPECTED).map(([id, count]) => `${id}=${count}`).join(" ")} extra=${used.size}`);
