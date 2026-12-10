import { describe, expect, it } from "vitest";
import { contextQuestion, nextGameRound, scoreRecall } from "../src/core/game-modes";
import { sceneWordSet } from "../src/core/game";
import type { Word } from "../src/core/types";

const word = (w: string, freq = 1): Word => ({ id: w, w, freq, zh: w, ph: "", pos: "" });

describe("context questions", () => {
  it("masks the exact attested inflection and retains source punctuation and attribution", () => {
    expect(contextQuestion({ ...word("run"), forms: ["ran"] }, {
      run: [["She ran home.", "她跑回家了。", "tatoeba"]],
    })).toEqual({ before: "She ", answer: "ran", after: " home.", source: "tatoeba", translation: "她跑回家了。" });
  });

  it("skips substrings and examples that reveal another form of the answer", () => {
    expect(contextQuestion({ ...word("run"), forms: ["runs"] }, {
      run: [["He is a runner.", ""], ["I run more than she runs.", ""]],
    })).toBeUndefined();
  });

  it("selects source-backed active words with priority and excludes due words", () => {
    const words = [word("zebra"), word("elephant", 2), word("gazelle", 3), word("lion", 4)];
    const examples = {
      elephant: [["She saw an elephant.", ""]],
      gazelle: [["He spotted a gazelle.", ""]],
      lion: [["I saw a lion.", ""]],
      tiger: [["There is a tiger.", ""]],
    } satisfies Parameters<typeof nextGameRound>[2];
    expect(nextGameRound("context", words, examples, { elephant: { box: 0, due: 90, seen: 1, wrong: 0 } }, 5, {
      now: 100, priority: ["tiger", "lion"],
    }).map((entry) => entry.w)).toEqual(["lion", "gazelle"]);
  });
});

it("retains the old primary match pool and permits a standalone scene-only book", () => {
  const themed = word([...sceneWordSet()][0]);
  const plain = word("quokka", 2);
  expect(nextGameRound("match", [themed, plain], {}, {}, 5, {
    includeSceneWords: true, priority: [themed.w],
  }).map((entry) => entry.w)).toEqual([themed.w, plain.w]);
  expect(nextGameRound("match", [themed, plain], {}, {}, 5).map((entry) => entry.w)).toEqual([plain.w]);
  expect(nextGameRound("match", [themed], {}, {}, 5).map((entry) => entry.w)).toEqual([themed.w]);
});

it("counts successful recalls and resets only the current streak on a miss", () => {
  const score = [true, true, false, true].reduce(scoreRecall, { right: 0, streak: 0, best: 0 });
  expect(score).toEqual({ right: 3, streak: 1, best: 2 });
});
