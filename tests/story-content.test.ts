import { expect, it } from "vitest";
import { storyText } from "../src/core/story-model";
import { GLOSSARY, STORY } from "../src/core/story-script";

it("renders English prose as text and only marks bracketed terms as glossary controls", () => {
  expect(storyText("[return] the letter, then [forward] a copy.")).toEqual([
    { text: "return", word: "return" },
    { text: " the letter, then " },
    { text: "forward", word: "forward" },
    { text: " a copy." },
  ]);
  expect(storyText("forward[return]")).toEqual([{ text: "forward" }, { text: "return", word: "return" }]);
  expect(storyText("[address]")).toEqual([{ text: "address", word: "address" }]);
});

it("resolves every cue to a glossary entry and leaves no dead definitions", () => {
  const used = new Set<string>();
  for (const scene of Object.values(STORY)) {
    for (const [, line] of scene.lines) {
      const parts = storyText(line);
      expect(parts.map(({ text }) => text).join("")).not.toMatch(/\[[a-z]+\]/);
      for (const { word } of parts) {
        if (word) used.add(word);
      }
    }
  }
  expect(used).toEqual(new Set(Object.keys(GLOSSARY)));
});
