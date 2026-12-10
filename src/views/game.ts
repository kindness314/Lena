import { h } from "../core/dom";
import type { Ctx } from "../app";
import { spellHint, spellOk } from "../core/game";
import { contextQuestion, nextGameRound, scoreRecall, type ContextQuestion, type GameMode as Mode } from "../core/game-modes";
import { activeBookId } from "../core/wordbooks";
import { answerBox } from "../core/srs";
import { SENTENCE_SOURCE_LABEL, type Word } from "../core/types";
import { dueCount } from "../core/review";
import { shell } from "./shell";
import "./game.css";

const ROUND = 5;
const POS_LABEL: Record<string, string> = { n: "名", v: "动", a: "形", r: "副", p: "介", c: "连" };

const MODE_TITLE: Record<Mode, string> = { match: "配对", spell: "拼写", context: "例句填空", sprint: "词义连击" };

function shuffle<T>(items: T[]): T[] {
  const out = items.slice();
  for (let i = out.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    const tmp = out[i];
    out[i] = out[j];
    out[j] = tmp;
  }
  return out;
}

function rerender(ctx: Ctx, mode: Mode, practiced?: Set<string>): void {
  const app = document.getElementById("app");
  if (app) app.replaceChildren(renderRound(ctx, mode, practiced));
}

function fmtTime(ms: number): string {
  const s = ms / 1000;
  return s < 60 ? `${s.toFixed(1)}s` : `${Math.floor(s / 60)}:${(s % 60).toFixed(0).padStart(2, "0")}`;
}

/** 最佳成绩只影响展示，存 localStorage 单独一个键（进不了备份，也就不进 schema）。 */
const BEST_KEY = "cet6.game.best";

function readBest(): Record<string, number> {
  try {
    const raw = localStorage.getItem(BEST_KEY);
    const parsed: unknown = raw ? JSON.parse(raw) : null;
    return parsed && typeof parsed === "object" ? (parsed as Record<string, number>) : {};
  } catch {
    return {};
  }
}

function bestTimeMessage(ctx: Ctx, mode: "match" | "spell", value: number, total: number): string {
  const review = "这些词已经安排复习了。";
  if (total !== ROUND) return review;
  const best = readBest();
  const book = activeBookId(ctx.state);
  const key = book === "cet6" ? mode : `${book}:${mode}`;
  const prev = best[key];
  if (typeof prev === "number" && prev <= value) return `最佳用时 ${fmtTime(prev)}。${review}`;
  best[key] = value;
  try {
    localStorage.setItem(BEST_KEY, JSON.stringify(best));
  } catch {
    return review;
  }
  return "新的最佳用时，记在设备上了。";
}

function emptyRound(ctx: Ctx, mode: Mode, practiced?: Set<string>): HTMLElement {
  const canRestart = practiced !== undefined && practiced.size > 0;
  return gameShell(ctx, mode, h("section", { class: "card" },
    h("h2", { text: canRestart ? "词义连击练完了" : mode === "context" ? "暂时没有可填空的例句" : "这会儿没有可练的词" }),
    h("p", { class: "muted", text: mode === "context"
      ? "填空只用当前词书里有原始例句、且暂未到期的词。其他词可以用拼写或词义连击练习。"
      : "当前词书的到期词可以在复习页练习。" }),
    h("div", { class: "row" },
      canRestart ? gameButton("重新练习", () => rerender(ctx, mode)) : null,
      mode === "context" ? h("a", { class: "chip", text: "去拼写", attrs: { href: "#/game/spell" } }) : null,
      h("a", { class: "chip quiet", text: "看复习", attrs: { href: "#/review" } }),
    ),
  ));
}

function gameShell(ctx: Ctx, mode: Mode, ...content: HTMLElement[]): HTMLElement {
  return shell({ title: "小游戏", eyebrow: MODE_TITLE[mode], tab: "game", due: dueCount(ctx),
    body: h("div", { class: "page game-page" }, ...content) });
}

export function renderGame(ctx: Ctx, param?: string): HTMLElement {
  const mode: Mode = param === "spell" || param === "context" || param === "sprint" ? param : "match";
  return renderRound(ctx, mode);
}

function renderRound(ctx: Ctx, mode: Mode, practiced?: Set<string>): HTMLElement {
  const exclude = ctx.state.chat.msgs.map((m) => m.w);
  if (practiced) for (const word of practiced) exclude.push(word);
  const round = nextGameRound(mode, ctx.words, ctx.sentences, ctx.state.words, ROUND, {
    exclude,
    priority: ctx.state.gameQueue,
    includeSceneWords: activeBookId(ctx.state) !== "cet6",
  });
  if (!round.length) return emptyRound(ctx, mode, practiced);
  if (mode === "match") return matchGame(ctx, round);
  if (mode === "spell") return spellGame(ctx, round);
  return recallGame(ctx, mode, round, mode === "sprint" ? practiced ?? new Set<string>() : undefined);
}

function record(ctx: Ctx, word: Word, outcome: boolean | "self-rated-recall"): void {
  if (outcome !== "self-rated-recall") {
    const now = Date.now();
    const prev = ctx.state.words[word.w] ?? { box: 0, due: now, seen: 0, wrong: 0 };
    ctx.state.words[word.w] = answerBox(prev, outcome, now);
  }
  // 练过就不再需要优先出题
  const queued = ctx.state.gameQueue.indexOf(word.w);
  if (queued >= 0) ctx.state.gameQueue.splice(queued, 1);
  if (outcome !== "self-rated-recall" || queued >= 0) ctx.save();
}

function finishRow(mode: Mode, onNext: () => void): HTMLElement {
  return h(
    "div",
    { class: "match-foot" },
    h(
      "div",
      { class: "row" },
      h("button", {
        class: "chip",
        text: "下一轮",
        attrs: { type: "button" },
        on: { click: onNext },
      }),
      h("a", { class: "chip quiet", text: "看复习", attrs: { href: "#/review" } }),
      mode === "match" || mode === "spell" ? h("a", {
        class: "chip quiet",
        text: mode === "spell" ? "去配对" : "去拼写",
        attrs: { href: mode === "spell" ? "#/game" : "#/game/spell" },
      }) : null,
    ),
  );
}

function matchGame(ctx: Ctx, round: Word[]): HTMLElement {
  const enCol = h("div", { class: "match-col", attrs: { role: "group", "aria-label": "英文" } });
  const zhCol = h("div", { class: "match-col", attrs: { role: "group", "aria-label": "中文释义" } });
  const status = h("div", { class: "match-status", attrs: { "aria-live": "polite" } });
  const clock = h("span", { class: "match-status" });
  const feedback = h("div", { class: "spell-feedback", attrs: { role: "status" } });
  const footer = h("div", { class: "match-foot" });
  const total = round.length;
  const missedWords = new Set<string>();
  let active: { word: Word; el: HTMLButtonElement } | null = null;
  let matched = 0;
  let misses = 0;
  let streak = 0;
  let bestStreak = 0;
  let startedAt = 0;
  let timer = 0;

  const elapsed = (): number => (startedAt ? Date.now() - startedAt : 0);

  const updateStatus = (): void => {
    const bits = [`本轮 ${matched}/${total}`];
    if (streak > 1) bits.push(`连击 ${streak}`);
    if (misses > 0) bits.push(`失误 ${misses}`);
    status.textContent = bits.join(" · ");
  };

  const startClock = (): void => {
    if (startedAt) return;
    startedAt = Date.now();
    timer = window.setInterval(() => {
      if (!status.isConnected) {
        window.clearInterval(timer);
        return;
      }
      clock.textContent = fmtTime(elapsed());
    }, 200);
  };

  const finish = (): void => {
    window.clearInterval(timer);
    const ms = elapsed();
    const perfect = misses === 0;
    clock.textContent = fmtTime(ms);
    footer.append(
      h("div", {
        class: perfect ? "match-result good" : "match-result",
        text: `${perfect ? "全对" : `配对完成，失误 ${misses} 次`} · 用时 ${fmtTime(ms)} · 最长连击 ${bestStreak}`,
      }),
      h("div", { class: "match-tip", text: bestTimeMessage(ctx, "match", ms, total) }),
    );
    footer.append(finishRow("match", () => rerender(ctx, "match")));
    footer.querySelector("button")?.focus();
  };

  const makeCard = (label: string, kind: "en" | "zh", onTap: () => void): HTMLButtonElement => {
    const card = h("button", {
      class: `match-card ${kind}`,
      text: label,
      attrs: { type: "button" },
    });
    card.addEventListener("click", onTap);
    return card;
  };

  for (const word of shuffle(round)) {
    const card = makeCard(word.w, "en", () => {
      if (card.disabled) return;
      startClock();
      active?.el.classList.remove("selected");
      active?.el.setAttribute("aria-pressed", "false");
      active = active?.el === card ? null : { word, el: card };
      card.classList.toggle("selected", active !== null);
      card.setAttribute("aria-pressed", String(active !== null));
      feedback.textContent = active ? `已选 ${word.w}，请选择中文释义。` : "已取消选择。";
    });
    card.setAttribute("lang", "en");
    card.setAttribute("aria-pressed", "false");
    enCol.append(card);
  }

  for (const word of shuffle(round)) {
    const card = makeCard(word.zh, "zh", () => {
      if (card.disabled) return;
      const picked = active;
      if (!picked) {
        feedback.textContent = "请先选一个英文词。";
        return;
      }
      startClock();
      active = null;
      picked.el.setAttribute("aria-pressed", "false");
      picked.el.classList.remove("selected");
      if (picked.word.w === word.w) {
        const retried = missedWords.has(word.w);
        feedback.textContent = retried ? `重试配对成功，保留 ${word.w} 的复习安排。` : `配对正确，${word.w}。`;
        picked.el.classList.add("matched");
        card.classList.add("matched");
        picked.el.disabled = true;
        card.disabled = true;
        if (!retried) record(ctx, word, true);
        matched += 1;
        streak += 1;
        bestStreak = Math.max(bestStreak, streak);
        updateStatus();
        if (matched === total) finish();
        else enCol.querySelector<HTMLButtonElement>("button:not(:disabled)")?.focus();
      } else {
        misses += 1;
        streak = 0;
        if (!missedWords.has(picked.word.w)) {
          missedWords.add(picked.word.w);
          record(ctx, picked.word, false);
        }
        feedback.textContent = `配对有误，已为 ${picked.word.w} 安排复习。可以继续重试。`;
        picked.el.classList.add("wrong");
        card.classList.add("wrong");
        const en = picked.el;
        window.setTimeout(() => {
          en.classList.remove("wrong");
          card.classList.remove("wrong");
        }, 420);
        updateStatus();
      }
    });
    zhCol.append(card);
  }

  updateStatus();

  return gameShell(ctx, "match",
    h("div", { class: "game-head" }, h("h2", { text: "配对" }),
      h("p", { class: "muted", text: "先选英文，再选中文释义。第一次点击开始计时。" })),
    h("div", { class: "game-tally" }, status, clock),
    h("div", { class: "match-grid" }, enCol, zhCol),
    feedback,
    footer,
  );
}

function spellGame(ctx: Ctx, round: Word[]): HTMLElement {
  const total = round.length;
  const head = h("div", { class: "spell-prompt" });
  const status = h("div", { class: "match-status", attrs: { "aria-live": "polite" } });
  const feedback = h("div", { class: "spell-feedback", attrs: { "aria-live": "polite" } });
  const footer = h("div", { class: "match-foot" });

  const input = h("input", {
    class: "spell-input",
    attrs: {
      type: "text",
      inputmode: "text",
      autocapitalize: "off",
      autocomplete: "off",
      autocorrect: "off",
      spellcheck: "false",
      enterkeyhint: "done",
      placeholder: "拼出这个词",
      "aria-label": "拼写答案",
    },
  });

  const submit = h("button", {
    class: "chip spell-submit",
    text: "提交",
    attrs: { type: "button" },
  });
  const next = h("button", { class: "chip", text: "继续", attrs: { type: "button", hidden: "" } });

  let index = 0;
  let right = 0;
  let streak = 0;
  let bestStreak = 0;
  let attempts = 0;
  let locked = false;
  let questionStartedAt = 0;
  let answerTime = 0;

  const updateStatus = (): void => {
    const bits = [`本轮 ${index}/${total}`, `答对 ${right}`];
    if (streak > 1) bits.push(`连击 ${streak}`);
    status.textContent = bits.join(" · ");
  };

  const finish = (): void => {
    updateStatus();
    const ms = answerTime;
    const perfect = right === total;
    footer.append(
      h("div", {
        class: perfect || right * 2 >= total ? "match-result good" : "match-result",
        text: `拼对 ${right}/${total} · 最长连击 ${bestStreak} · 用时 ${fmtTime(ms)}`,
      }),
      h("div", { class: "match-tip", text: bestTimeMessage(ctx, "spell", ms, total) }),
      finishRow("spell", () => rerender(ctx, "spell")),
    );
    head.replaceChildren(h("p", { class: "spell-done", text: "这一轮拼完了。" }));
    input.remove();
    submit.remove();
    next.remove();
    footer.querySelector("button")?.focus();
  };

  const renderWord = (): void => {
    const word = round[index];
    if (!word) {
      finish();
      return;
    }
    const hint = spellHint(word.w);
    locked = false;
    attempts = 0;
    questionStartedAt = Date.now();
    input.value = "";
    input.disabled = false;
    submit.disabled = false;
    submit.hidden = false;
    next.hidden = true;
    feedback.textContent = "";
    feedback.className = "spell-feedback";
    head.replaceChildren(
      h(
        "div",
        { class: "spell-meaning" },
        word.pos ? h("span", { class: "word-pos", text: POS_LABEL[word.pos] ?? word.pos }) : null,
        h("span", { class: "spell-zh", text: word.zh }),
      ),
      h("div", { class: "spell-hint", text: `首字母 ${hint.letter} · 还有 ${hint.rest} 个字母` }),
    );
    if (word.ph) head.append(h("div", { class: "spell-ph", text: `/${word.ph}/` }));
    updateStatus();
    if (index > 0) input.focus();
  };

  const advance = (): void => {
    index += 1;
    if (index >= total) finish();
    else renderWord();
  };

  const check = (): void => {
    const word = round[index];
    if (!word || locked) return;
    const guess = input.value;
    if (!guess.trim()) {
      input.focus();
      return;
    }
    attempts += 1;
    if (spellOk(guess, word.w)) {
      locked = true;
      answerTime += Date.now() - questionStartedAt;
      record(ctx, word, true);
      right += 1;
      streak += 1;
      bestStreak = Math.max(bestStreak, streak);
      feedback.className = "spell-feedback good";
      feedback.textContent = attempts === 1 ? "对。" : `对，是 ${word.w}。`;
      input.disabled = true;
      submit.hidden = true;
      next.hidden = false;
      next.focus();
      return;
    }
    streak = 0;
    if (attempts === 1) {
      feedback.className = "spell-feedback";
      const hint = spellHint(word.w);
      feedback.textContent = `再试一次。首字母 ${hint.letter}，还有 ${hint.rest} 个字母。`;
      input.classList.add("wrong");
      window.setTimeout(() => input.classList.remove("wrong"), 380);
      input.select();
      return;
    }
    locked = true;
    answerTime += Date.now() - questionStartedAt;
    record(ctx, word, false);
    feedback.className = "spell-feedback bad";
    feedback.textContent = `这个词是 ${word.w}。`;
    input.disabled = true;
    submit.hidden = true;
    next.hidden = false;
    next.focus();
  };

  submit.addEventListener("click", check);
  next.addEventListener("click", advance);
  input.addEventListener("keydown", (event) => {
    if (event.key === "Enter" && !event.isComposing) {
      event.preventDefault();
      check();
    }
  });

  renderWord();
  return gameShell(ctx, "spell",
    h("div", { class: "game-head" }, h("h2", { text: "看释义，拼单词" }),
      h("p", { class: "muted", text: "每题可以试两次，第二次答错会显示答案。" })),
    status,
    h("div", { class: "card spell-card" }, head, h("div", { class: "spell-row" }, input, submit, next), feedback),
    footer,
  );
}

function recallGame(ctx: Ctx, mode: "context" | "sprint", round: Word[], practiced?: Set<string>): HTMLElement {
  const selfRated = mode === "sprint";
  const resultLabel = selfRated ? "自评想起" : "答对";
  const status = h("p", { class: "match-status", attrs: { role: "status" } });
  const board = h("section", { class: "card game-quiz" });
  const footer = h("div", { class: "match-foot" });
  let index = 0;
  let score = { right: 0, streak: 0, best: 0 };

  const showStatus = (): void => {
    status.textContent = `本轮 ${index}/${round.length} · ${resultLabel} ${score.right} · 连击 ${score.streak}`;
  };

  const showQuestion = (focusPrompt: boolean): void => {
    const word = round[index];
    if (!word) {
      board.replaceChildren(
        h("h3", { text: "本轮完成" }),
        h("p", { class: "match-result good", text: `${resultLabel} ${score.right}/${round.length} · 最长连击 ${score.best}` }),
      );
      footer.append(finishRow(mode, () => rerender(ctx, mode, practiced)));
      footer.querySelector("button")?.focus();
      return;
    }
    const prompt = h("h3", { class: "game-prompt", attrs: { tabindex: "-1", lang: "en" } });
    const detail = h("div", { class: "game-answer", attrs: { role: "status" } });
    const actions = h("div", { class: "row game-actions" });
    let answered = false;

    const answer = (correct: boolean, ...feedback: HTMLElement[]): void => {
      if (answered) return;
      answered = true;
      practiced?.add(word.w);
      record(ctx, word, selfRated && correct ? "self-rated-recall" : correct);
      score = scoreRecall(score, correct);
      index += 1;
      showStatus();
      detail.replaceChildren(...feedback, h("p", {
        class: correct ? "spell-feedback good" : "spell-feedback",
        text: correct
          ? selfRated ? "已计入本轮自评，复习间隔保持原样。" : "答对了。"
          : "已安排复习。",
      }));
      const next = gameButton(index === round.length ? "看结果" : "下一题", () => showQuestion(true));
      actions.replaceChildren(next);
      next.focus();
    };

    if (mode === "context") {
      const question = contextQuestion(word, ctx.sentences)!;
      renderContextQuestion(question, word, prompt, actions, answer);
    } else {
      prompt.textContent = word.w;
      actions.append(gameButton("显示释义", () => {
        const meaning = h("p", { class: "game-meaning", text: word.zh });
        detail.replaceChildren(meaning);
        const forgot = gameButton("没想起来", () => answer(false, meaning), true);
        actions.replaceChildren(gameButton("想起来了", () => answer(true, meaning)), forgot);
        forgot.focus();
      }));
    }

    board.replaceChildren(prompt, actions, detail);
    if (focusPrompt) prompt.focus();
  };

  showStatus();
  showQuestion(false);
  return gameShell(ctx, mode,
    h("div", { class: "game-head" }, h("h2", { text: MODE_TITLE[mode] }),
      h("p", { class: "muted", text: mode === "context"
        ? "根据原句和词义，填入句中实际使用的词形。"
        : "先回想中文释义，再揭晓并自评。想起来计入本轮连击，没想起来会安排复习。" })),
    status, board, footer,
  );
}

function gameButton(label: string, action: () => void, quiet = false): HTMLButtonElement {
  return h("button", {
    class: quiet ? "chip quiet" : "chip", text: label, attrs: { type: "button" }, on: { click: action },
  });
}

function renderContextQuestion(
  question: ContextQuestion,
  word: Word,
  prompt: HTMLElement,
  actions: HTMLElement,
  answer: (correct: boolean, ...feedback: HTMLElement[]) => void,
): void {
  prompt.append(question.before, h("span", { class: "game-blank", text: "____", attrs: { "aria-label": "blank" } }), question.after);
  const input = h("input", {
    class: "spell-input", attrs: {
      type: "text", inputmode: "text", autocapitalize: "off", autocomplete: "off", autocorrect: "off",
      spellcheck: "false", placeholder: "填入英文词形", "aria-label": "填空答案", enterkeyhint: "done",
    },
  });
  const reveal = (correct: boolean): void => answer(correct,
    h("p", { class: "game-original", attrs: { lang: "en" } }, question.before,
      h("strong", { text: question.answer }), question.after),
    h("p", { class: "muted", text: [question.translation, SENTENCE_SOURCE_LABEL[question.source]].filter(Boolean).join(" · ") }),
  );
  const check = (): void => {
    if (input.value.trim()) reveal(spellOk(input.value, question.answer));
    else input.focus();
  };
  input.addEventListener("keydown", (event) => {
    if (event.key === "Enter" && !event.isComposing) {
      event.preventDefault();
      check();
    }
  });
  actions.classList.add("game-context-actions");
  actions.append(
    h("p", { class: "game-context-clue", text: word.zh }),
    h("div", { class: "spell-row" }, input, gameButton("提交", check), gameButton("看答案", () => reveal(false), true)),
  );
}
