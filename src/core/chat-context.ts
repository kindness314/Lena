import { annotate } from "./annotate";
import { bookScene } from "./book-story";
import type { BookStory, Passage } from "./book-story-types";
import type { Lookup, Word } from "./types";

const SENTENCE_BREAK = /(?<!\b(?:Mr|Ms|Mrs|Dr)\.)(?<=[.!?][”’"]?)\s+(?=[A-Z“‘"])/u;

export function chatStoryExamples(
  story: BookStory,
  words: readonly Word[],
  forms: Record<string, string>,
  lookup: Record<string, Lookup>,
): ReadonlyMap<string, string> {
  const examples = new Map<string, string>();
  const targets = new Set(words.map(word => word.w));
  const opening = [story.opening.text, story.briefing.text];
  const passages = new Set<Passage>([...opening.flat(), ...story.expansion.flat()]);
  const route = [0, 0, 0, 0, 0];
  for (let depth = 2; depth <= route.length; depth++) {
    for (const passage of bookScene(story, route.slice(0, depth)).text) passages.add(passage);
  }
  for (const [paragraph] of passages) {
    for (const sentence of paragraph.split(SENTENCE_BREAK)) {
      const line = sentence.trim();
      if (!line || line.includes("{{")) continue;
      for (const { word, target } of annotate(line, forms, lookup, targets)) {
        if (!word || !target) continue;
        const previous = examples.get(word);
        if (!previous || (previous.length > 140 && line.length < previous.length)) examples.set(word, line);
      }
    }
  }
  return examples;
}
