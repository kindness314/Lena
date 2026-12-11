import { describe, expect, it } from "vitest";
import { allowsCookingQuestion, allowsEarthArticle, searchFeed, type FeedEntry } from "../src/core/feed";

const source = { author: "A Reader", date: "2026-01-04", source: "Source", url: "https://example.org/", license: "CC BY 4.0", topic: "Nature" };
const articles: FeedEntry[] = [
  { ...source, id: "title-only", kind: "news", title: "Sustainable materials", paragraphs: ["The sample was evaluated twice."] },
  { ...source, id: "forum", kind: "forum", title: "Rainwater for a garden", paragraphs: ["Rain was scarce.", "  The previous system failed.   The new design sustained the garden. It lasted all summer."] },
];
const lookup = { sustain: { zh: "维持", ph: "", pos: "v" }, evaluate: { zh: "评估", ph: "", pos: "v" } };
const forms = { sustained: "sustain", evaluated: "evaluate" };

describe("feed source-text search", () => {
  it("takes learners to an actual sentence for either a headword or its inflection", () => {
    for (const input of ["sustain", "  SUSTAINED "]) {
      const [hit] = searchFeed(articles, input, "all", forms, lookup);
      expect(hit?.entry.id).toBe("forum");
      expect(hit?.match?.excerpt).toBe("The new design sustained the garden.");
      expect(hit?.match?.paragraphIndex).toBe(1);
      expect(hit?.match?.paragraphOffset).toBe(47);
      expect(hit?.entry.paragraphs[1].slice(47, 56)).toBe("sustained");
    }
  });

  it("keeps the exact source range for a phrase after a Unicode character", () => {
    const paragraph = "   İstanbul measured rain twice.   THE GARDEN held water.";
    const entry = { ...articles[0], paragraphs: [paragraph] };
    const [match] = searchFeed([entry], "measured rain", "all", forms, lookup);
    expect(match?.match?.offset).toBe(9);
    expect(match?.match?.paragraphOffset).toBe(12);
    expect(match?.match?.surface).toBe("measured rain");
  });

  it("keeps title-only phrase results as ordinary article links", () => {
    expect(searchFeed(articles, "sustainable materials", "all", forms, lookup)).toEqual([{ entry: articles[0] }]);
  });

  it("keeps source filters and does not report substrings as word hits", () => {
    expect(searchFeed(articles, "sustain", "news", forms, lookup)).toEqual([]);
    expect(searchFeed(articles, "tain", "all", forms, lookup)).toEqual([]);
    expect(searchFeed(articles, "", "news", forms, lookup).map(({ entry }) => entry.id)).toEqual(["title-only"]);
  });

  it("finds capitalized lemmas and keeps accented word boundaries intact", () => {
    const entry = { ...articles[0], paragraphs: ["The route crosses both poles. Santarém lies in Brazil."] };
    const localForms = { poles: "Pole" };
    const localLookup = { Pole: { zh: "极", ph: "", pos: "n" } };
    expect(searchFeed([entry], "pole", "all", localForms, localLookup)[0]?.match?.surface).toBe("poles");
    expect(searchFeed([entry], "santarém", "all", localForms, localLookup)[0]?.match?.surface).toBe("Santarém");
    expect(searchFeed([entry], "santar", "all", localForms, localLookup)).toEqual([]);
  });
  it("handles prototype property names safely during search and scanning", () => {
    const entry = { ...articles[0], paragraphs: ["The constructor built a wooden bridge and toString stayed unused."] };
    expect(searchFeed([entry], "constructor", "all", forms, lookup)[0]?.match?.surface).toBe("constructor");
    expect(searchFeed([entry], "toString", "all", forms, lookup)[0]?.match?.surface).toBe("toString");
    expect(searchFeed([entry], "valueOf", "all", forms, lookup)).toEqual([]);
  });
});

describe("live cooking feed eligibility", () => {
  const topic = { tags: ["baking", "bread"], score: 2, answered: true };
  it("accepts a common cooking question and excludes political or unapproved topics", () => {
    expect(allowsCookingQuestion(topic, "Keeping rolls soft", "The rolls dry before lunch.")).toBe(true);
    expect(allowsCookingQuestion(topic, "Why did the Senate vote on bread?", "Here is my question.")).toBe(false);
    expect(allowsCookingQuestion(topic, "Sourdough starter", "The next election changed the rules.")).toBe(false);
    expect(allowsCookingQuestion({ ...topic, tags: ["politics"] }, "Cooking question", "I baked this yesterday.")).toBe(false);
    expect(allowsCookingQuestion({ ...topic, answered: false }, "Keeping rolls soft", "The rolls dry before lunch.")).toBe(false);
    expect(allowsCookingQuestion(topic, "How to wire an oven", "This question is about mains wiring.")).toBe(false);
    expect(allowsCookingQuestion({ ...topic, tags: ["baking", "species-identification"] }, "Keeping rolls soft", "The rolls dry before lunch.")).toBe(false);
  });
});

describe("live Earth Observatory selection", () => {
  it("requires an approved NASA author and excludes political and guest material", () => {
    const editor = { author: 824, categories: [2151] };
    const prose = ["Rain fell over the river for three days.", "The satellite measured the changes after the storm.", "NASA Earth Observatory image by its staff."];
    expect(allowsEarthArticle(editor, "A swollen river", prose)).toBe(true);
    expect(allowsEarthArticle({ ...editor, author: 123 }, "A swollen river", prose)).toBe(false);
    expect(allowsEarthArticle(editor, "A change in government policy", prose)).toBe(false);
    expect(allowsEarthArticle(editor, "A swollen river", [...prose, "Story by an outside research foundation."])).toBe(false);
  });
});