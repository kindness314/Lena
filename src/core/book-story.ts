import type { BookPath } from "./book-campaign";
import type { BookStory, Chapter, StoryChoice } from "./book-story-types";
import type { BookId } from "./wordbooks";
const loaders = {
  zk: () => import("./book-stories/zk"),
  gk: () => import("./book-stories/gk"),
  cet4: () => import("./book-stories/cet4"),
  cet6: () => import("./book-stories/cet6"),
  ielts: () => import("./book-stories/ielts"),
  toefl: () => import("./book-stories/toefl"),
} satisfies Record<BookId, () => Promise<{ default: BookStory }>>;

export async function loadBookStory(book: BookId): Promise<BookStory> {
  return (await loaders[book]()).default;
}

export type BookScene = Chapter & { choices: readonly StoryChoice[] };

export function bookScene(story: BookStory, path: BookPath): BookScene {
  const scene = originalScene(story, path);
  const extra = story.expansion[path.length];
  if (!extra?.length) return scene;

  // Continue before the next decision, with the opening scene and briefing
  // retaining the paragraphs that introduce and conclude them.
  const boundaries = [1, scene.text.length - 1, 0, scene.text.length, 0, scene.text.length];
  const at = boundaries[path.length];
  return { ...scene, text: [...scene.text.slice(0, at), ...extra, ...scene.text.slice(at)] };
}

function originalScene(story: BookStory, path: BookPath): BookScene {
  if (path.length === 0) return { ...story.opening, choices: [story.openingChoice] };
  if (path.length === 1) return { ...story.briefing, choices: story.missions.map(mission => mission.choice) };
  const mission = story.missions[path[1]!]!;
  if (path.length === 2) return { ...mission.chapter, choices: mission.approaches.map(approach => approach.choice) };
  const approach = mission.approaches[path[2]!]!;
  if (path.length === 3) return { title: story.hearingTitle, text: approach.hearing, choices: [approach.proceed] };
  if (path.length === 4) {
    const resolution = approach.resolution;
    const choices = resolution
      ? story.resolutions.map((choice, index) => index === resolution.index ? resolution.choice : choice)
      : story.resolutions;
    return { ...story.decision, text: [approach.decisionLead, ...story.decision.text], choices };
  }
  const resolution = path[4]! as 0 | 1 | 2;
  const ending = story.endings[path[1]!]![resolution];
  const text = story.aftermathPosition === "after"
    ? [...ending.text, approach.aftermath]
    : [approach.aftermath, ...ending.text];
  return { ...ending, text: [...text, ...approach.outcomes[resolution]], choices: [] };
}
