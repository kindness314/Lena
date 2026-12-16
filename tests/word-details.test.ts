import { readFileSync } from "node:fs";
import { resolve } from "node:path";
import { describe, expect, it } from "vitest";
import { getWordInfo, pickAdvancedHook, resolveEntryKey, type WordDetails } from "../src/core/word-details";
import { safeExternalUrl } from "../src/core/url";

describe("word-details lookup & sanitization", () => {
  it("resolves capitalized lemmas and lowercase fallbacks via resolveEntryKey", () => {
    const details: WordDetails = {
      American: { s: [["adj.", "美国的"], ["n.", "美国人"]], p: [["American dream", "美国梦"]] },
      harbor: { s: [["n.", "港口"], ["v.", "心怀"]], p: [["safe harbor", "安全港"]] },
    };
    const lookup = {
      American: { ph: "əˈmerɪkən", pos: "adj", zh: "美国的" },
      harbor: { ph: "ˈhɑːrbər", pos: "n", zh: "港口" },
    };
    expect(resolveEntryKey(details, "American")).toBe("American");
    expect(resolveEntryKey(details, "american")).toBe("American");
    expect(resolveEntryKey(details, "HARBOR")).toBe("harbor");
    const info = getWordInfo("american", lookup, details);
    expect(info.phrases[0]?.[0]).toBe("American dream");
    expect(pickAdvancedHook(info)).toEqual({
      kind: "phrase",
      text: "American dream",
      zh: "美国梦",
    });
    expect(pickAdvancedHook({ senses: [["n.", "单义"]], phrases: [], forms: [] })).toBeNull();
  });

  it("ships clean, case-complete public/data/word-details.json without dictionary angle-bracket tags", () => {
    const raw = readFileSync(resolve("public/data/word-details.json"), "utf8");
    const details = JSON.parse(raw) as WordDetails;
    const keys = Object.keys(details);
    expect(keys.length).toBeGreaterThanOrEqual(10_800);
    // 确保专有名词（大写词头）已覆盖且不含未清洗的 <律>/<医> 等标签
    expect(resolveEntryKey(details, "American")).toBeDefined();
    expect(raw).not.toMatch(/<[\u4e00-\u9fff]{1,4}>/);
    const withPhrases = keys.filter((k) => (details[k]?.p?.length ?? 0) > 0).length;
    expect(withPhrases).toBeGreaterThanOrEqual(5_000);
  });
});

describe("safeExternalUrl", () => {
  it("accepts only https URLs without embedded credentials", () => {
    expect(safeExternalUrl("https://science.nasa.gov/earth/")).toBe("https://science.nasa.gov/earth/");
    expect(safeExternalUrl("http://example.com/a?b=1")).toBeNull();
    expect(safeExternalUrl("https://user:pass@example.com/")).toBeNull();
    expect(safeExternalUrl("javascript:alert(1)")).toBeNull();
    expect(safeExternalUrl("data:text/html,<script>alert(1)</script>")).toBeNull();
    expect(safeExternalUrl("vbscript:msgbox(1)")).toBeNull();
    expect(safeExternalUrl("/relative/path")).toBeNull();
    expect(safeExternalUrl("")).toBeNull();
  });
});
