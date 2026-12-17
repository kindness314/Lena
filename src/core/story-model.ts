import type { StoryEnding, StoryProgress } from "./types";
import {
  ENDINGS, GLOSSARY, STORY, STORY_START,
  type GlossaryWord, type StoryChoice, type StoryExpression, type StoryLine, type StoryScene,
} from "./story-script";

export function freshStory(): StoryProgress {
  return { scene: STORY_START, page: 0, decisions: [], endings: [] };
}

export function restartStory(progress: StoryProgress): StoryProgress {
  return { ...freshStory(), endings: progress.endings };
}

export function currentStory(progress: StoryProgress): {
  scene: StoryScene;
  line: StoryLine;
  expression: StoryExpression | null;
  choices?: readonly StoryChoice[];
  lockedChoices?: readonly StoryChoice[];
  ending?: StoryEnding;
} {
  const scene = Object.hasOwn(STORY, progress.scene) ? STORY[progress.scene] : STORY[STORY_START];
  const safePage = Number.isInteger(progress.page) && progress.page >= 0 && progress.page < scene.lines.length ? progress.page : 0;
  const line = scene.lines[safePage];
  let expression: StoryExpression | null = null;
  for (let i = safePage; i >= 0; i--) {
    const specified = scene.lines[i][2];
    if (specified !== undefined) {
      expression = specified;
      break;
    }
  }
  if (safePage < scene.lines.length - 1) return { scene, line, expression };
  const choices = scene.choices?.filter(({ requires }) =>
    !requires || requires.every((choice) => progress.decisions.includes(choice)),
  );
  const lockedChoices = scene.choices?.filter(({ requires }) =>
    Boolean(requires && !requires.every((choice) => progress.decisions.includes(choice))),
  );
  return {
    scene,
    line,
    expression,
    choices,
    ...(lockedChoices?.length ? { lockedChoices } : {}),
    ending: scene.ending,
  };
}

export function advanceStory(progress: StoryProgress, choice?: number): StoryProgress {
  const { scene, choices, ending } = currentStory(progress);
  if (ending) return progress;
  let next: StoryProgress;
  if (choices) {
    if (choice === undefined || !Number.isInteger(choice) || !choices[choice]) return progress;
    const target = choices[choice].to;
    next = { ...progress, scene: target, page: 0, decisions: [...progress.decisions, target] };
  } else {
    if (choice !== undefined) return progress;
    next = progress.page < scene.lines.length - 1
      ? { ...progress, page: progress.page + 1 }
      : { ...progress, scene: scene.next!, page: 0 };
  }
  const reached = currentStory(next).ending;
  if (reached && !next.endings.includes(reached)) next.endings = [...next.endings, reached];
  return next;
}

export function sanitizeStory(raw: unknown): StoryProgress {
  if (!raw || typeof raw !== "object") return freshStory();
  const { scene, page, decisions, endings } = raw as Partial<StoryProgress>;
  const seen = Array.isArray(endings)
    ? [...new Set(endings.filter((ending) => typeof ending === "string" && Object.hasOwn(ENDINGS, ending)))]
    : [];
  let progress = { ...freshStory(), endings: seen };
  if (!Array.isArray(decisions)) return progress;

  // Replay the authored graph so a stale or inconsistent save cannot bypass a choice.
  while (true) {
    if (progress.scene === scene && progress.page === page && progress.decisions.length === decisions.length) {
      return progress;
    }
    const choice = currentStory(progress).choices?.findIndex(({ to }) => to === decisions[progress.decisions.length]);
    const next = advanceStory(progress, choice);
    if (next === progress) return { ...freshStory(), endings: seen };
    progress = next;
  }
}

export function storyText(text: string): { text: string; word?: GlossaryWord }[] {
  return text.split(/\[([a-z]+)\]/g).flatMap((part, index) => {
    if (!part) return [];
    if (index % 2 === 0) return [{ text: part }];
    return Object.hasOwn(GLOSSARY, part)
      ? [{ text: part, word: part as GlossaryWord }]
      : [{ text: `[${part}]` }];
  });
}
