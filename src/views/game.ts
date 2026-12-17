import { h } from "../core/dom";
import type { Ctx } from "../app";
import {
  agentRank,
  buildAgentQuestion,
  buildBlitzPairs,
  comboMultiplier,
  evaluateWordleGuess,
  hasValidAgentPhrases,
  isValidEnglishGuess,
  pickWordleCandidate,
  type AgentQuestion,
  type WordleMark,
} from "../core/game-arcade";
import { isCrossTabStale } from "../core/cross-tab";
import { isSafeDictKey } from "../core/json-guard";
import { nextGameRound, type GameMode as Mode } from "../core/game-modes";
import { cleanZh } from "../core/messages";
import { localDay } from "../core/random";
import { dueCount, dueWords, pendingChatWords, recordWordOutcome } from "../core/review";
import { playSfx } from "../core/sfx";
import type { RecallRating } from "../core/srs";
import type { Word } from "../core/types";
import { getWordInfo } from "../core/word-details";
import { activeBookId } from "../core/wordbooks";
import { shell, updateReviewBadge } from "./shell";
import { SHARED_SPEC } from "../shared/spec";
import { STORAGE_KEYS } from "../core/storage-keys";
import "./game.css";

const MODE_TITLE: Record<Mode, string> = {
  match: "词海连消",
  spell: "字母拼图",
  context: "短语特工",
  sprint: "猜词破译",
};

const BEST_KEY = STORAGE_KEYS.arcadeBest;
const DAILY_WORDLE_KEY = STORAGE_KEYS.wordleDaily;
let activeGameCleanup: (() => void) | null = null;
let wordleDailyMode = true;

function isDailyWordleDone(key: string): boolean {
  try {
    const raw = localStorage.getItem(DAILY_WORDLE_KEY);
    const parsed: unknown = raw ? JSON.parse(raw) : null;
    return Boolean(parsed && typeof parsed === "object" && Object.hasOwn(parsed, key));
  } catch {
    return false;
  }
}

function markDailyWordleDone(key: string): void {
  if (isCrossTabStale() || !isSafeDictKey(key, 48)) return;
  try {
    const raw = localStorage.getItem(DAILY_WORDLE_KEY);
    const parsed: unknown = raw ? JSON.parse(raw) : null;
    const map: Record<string, true> = {};
    if (parsed && typeof parsed === "object" && !Array.isArray(parsed)) {
      let count = 0;
      for (const k in parsed as Record<string, unknown>) {
        if (!Object.hasOwn(parsed, k)) continue;
        if (!isSafeDictKey(k, 48)) continue;
        if ((parsed as Record<string, unknown>)[k] === true) {
          map[k] = true;
          if (++count >= 800) break;
        }
      }
    }
    map[key] = true;
    localStorage.setItem(DAILY_WORDLE_KEY, JSON.stringify(map));
  } catch {
    /* ignore */
  }
}

function registerGameCleanup(fn: () => void): void {
  activeGameCleanup?.();
  let done = false;
  const run = () => {
    if (done) return;
    done = true;
    window.removeEventListener("route:before", run);
    fn();
  };
  activeGameCleanup = run;
  window.addEventListener("route:before", run, { once: true });
}

function sfxEnabled(ctx: Ctx): boolean {
  return ctx.state.settings.sfx ?? ctx.state.settings.sound;
}

function canHandleGameKey(e: KeyboardEvent): boolean {
  if (e.ctrlKey || e.metaKey || e.altKey) return false;
  if (document.querySelector("dialog[open]")) return false;
  const tag = (e.target as HTMLElement | null)?.tagName;
  if (tag === "INPUT" || tag === "TEXTAREA" || tag === "SELECT") return false;
  if (e.key === "Enter" && (tag === "A" || tag === "BUTTON")) return false;
  return true;
}

function readBest(): Record<string, number> {
  try {
    const raw = localStorage.getItem(BEST_KEY);
    const parsed: unknown = raw ? JSON.parse(raw) : null;
    if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) return {};
    const clean: Record<string, number> = {};
    let count = 0;
    for (const k in parsed as Record<string, unknown>) {
      if (!Object.hasOwn(parsed, k)) continue;
      if (!isSafeDictKey(k, 48)) continue;
      const v = (parsed as Record<string, unknown>)[k];
      if (typeof v === "number" && Number.isFinite(v) && v >= 0) {
        clean[k] = Math.min(1_000_000, Math.trunc(v));
        if (++count >= 200) break;
      }
    }
    return clean;
  } catch {
    return {};
  }
}

function updateHighScore(ctx: Ctx, mode: Mode, score: number): { best: number; isNew: boolean } {
  const map = readBest();
  const key = `${activeBookId(ctx.state)}:${mode}`;
  const prev = Object.hasOwn(map, key) ? map[key]! : 0;
  if (score > prev) {
    if (!isCrossTabStale()) {
      map[key] = Math.min(1_000_000, Math.trunc(score));
      try {
        localStorage.setItem(BEST_KEY, JSON.stringify(map));
      } catch {
        /* ignore */
      }
    }
    return { best: score, isNew: true };
  }
  return { best: prev, isNew: false };
}

function speakWord(term: string, enabled: boolean): void {
  if (!enabled || typeof speechSynthesis === "undefined") return;
  const u = new SpeechSynthesisUtterance(term);
  u.lang = "en-US";
  speechSynthesis.cancel();
  speechSynthesis.speak(u);
}

function shuffle<T>(items: readonly T[]): T[] {
  const out = items.slice();
  for (let i = out.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1));
    [out[i], out[j]] = [out[j]!, out[i]!];
  }
  return out;
}

function recordSrs(ctx: Ctx, word: Word, outcome: RecallRating | boolean, softLapse = true): void {
  const now = Date.now();
  recordWordOutcome(ctx, word.w, outcome, now, { softLapse });
  updateReviewBadge(dueCount(ctx, now));
}

function rerender(ctx: Ctx, mode: Mode): void {
  activeGameCleanup?.();
  activeGameCleanup = null;
  if (typeof speechSynthesis !== "undefined") speechSynthesis.cancel();
  const app = document.getElementById("app");
  if (app) {
    app.replaceChildren(renderGame(ctx, mode));
    app.scrollTop = 0;
  }
}

function gameShell(ctx: Ctx, mode: Mode, ...content: HTMLElement[]): HTMLElement {
  return shell({
    title: "词汇游乐场",
    eyebrow: MODE_TITLE[mode],
    tab: "game",
    due: dueCount(ctx),
    body: h("div", { class: "page game-page" }, ...content),
  });
}

function missedReviewList(ctx: Ctx, words: readonly Word[]): HTMLElement | null {
  if (!words.length) return null;
  const unique = [...new Map(words.map((w) => [w.w, w])).values()];
  return h(
    "div",
    { class: "stack" },
    h("p", { class: "muted tiny", text: `本局漏网词（${unique.length} 个，已自动安排进复习错词本）：` }),
    h(
      "ul",
      { class: "arcade-miss-list" },
      ...unique.map((w) => {
        const info = getWordInfo(w.w, ctx.lookup, ctx.details, w.zh);
        const topPhrase = info.phrases[0];
        return h(
          "li",
          { class: "arcade-miss-item" },
          h(
            "div",
            { class: "row" },
            h("strong", { text: w.w, attrs: { lang: "en" } }),
            w.ph ? h("span", { class: "muted tiny", text: `/${w.ph}/` }) : null,
            h("span", { text: info.senses.map(([p, z]) => (p ? `${p} ${z}` : z)).slice(0, 2).join("；") || cleanZh(w.zh) }),
          ),
          topPhrase ? h("span", { class: "muted tiny", text: `搭配：${topPhrase[0]}（${topPhrase[1]}）` }) : null,
        );
      }),
    ),
  );
}

function drawWords(ctx: Ctx, mode: Mode, count: number, exclude: ReadonlySet<string>): Word[] {
  const now = Date.now();
  const chatPending = pendingChatWords(ctx, now);
  const dueSet = new Set(dueWords(ctx.words, ctx.state.words, now).map((w) => w.w));
  const ex = [...chatPending, ...exclude];
  let list = nextGameRound(mode, ctx.words, ctx.sentences, ctx.state.words, count, {
    exclude: ex,
    priority: ctx.state.gameQueue,
    includeSceneWords: true,
  });
  if (list.length < count) {
    const cleanFallback = shuffle(ctx.words.filter((w) => !exclude.has(w.w) && !chatPending.has(w.w) && !dueSet.has(w.w)));
    const broadFallback = shuffle(ctx.words.filter((w) => !exclude.has(w.w)));
    const seen = new Set(list.map((w) => w.w));
    for (const cand of [...cleanFallback, ...broadFallback]) {
      if (list.length >= count) break;
      if (seen.has(cand.w)) continue;
      seen.add(cand.w);
      list.push(cand);
    }
    if (!list.length) list = shuffle(ctx.words).slice(0, count);
  }
  return list;
}

/* ============================================================================
 * 模式 1：词海连消（60 秒限时 + 连击倍率 + 消完无缝补波 + 混入高频短语卡）
 * ========================================================================== */
function blitzMatchGame(ctx: Ctx): HTMLElement {
  const sound = sfxEnabled(ctx);
  const TOTAL_SEC: number = SHARED_SPEC.blitzTotalSec;
  let timeLeft: number = TOTAL_SEC;
  let score = 0;
  let streak = 0;
  let bestStreak = 0;
  let wave = 1;
  let clearedTotal = 0;
  let started = false;
  let pausedByVisibility = false;
  let finished = false;
  const usedWords = new Set<string>();
  const missedWords: Word[] = [];
  const mismatchedWordKeys = new Set<string>();
  const recordedWords = new Set<string>();
  let timerId: number | undefined;

  const scoreEl = h("strong", { text: "0" });
  const timeEl = h("strong", { text: `${TOTAL_SEC}s` });
  const waveEl = h("strong", { text: "第 1 波" });
  const comboEl = h("span", { class: "arcade-combo", text: "×1" });
  const timerFill = h("div", { class: "arcade-timer-fill" });
  const toast = h("div", { class: "arcade-toast", text: "点击任意一对英汉（含高频短语）立即开始 60 秒连消！", attrs: { role: "status" } });
  const stage = h("div", { class: "stack" });

  const stopTimer = () => {
    if (timerId !== undefined) {
      window.clearInterval(timerId);
      timerId = undefined;
    }
  };

  const onVisChange = () => {
    if (document.hidden && started && !finished) {
      stopTimer();
      pausedByVisibility = true;
      toast.className = "arcade-toast";
      toast.textContent = "切后台已自动暂停倒计时，点任意卡片继续";
    }
  };
  document.addEventListener("visibilitychange", onVisChange);

  registerGameCleanup(() => {
    stopTimer();
    document.removeEventListener("visibilitychange", onVisChange);
  });

  const finish = () => {
    if (finished) return;
    finished = true;
    stopTimer();
    document.removeEventListener("visibilitychange", onVisChange);
    // 将本局配错且最终未能配对成功的词按软降档记入 SRS，与下方结算文案保持一致
    for (const w of missedWords) {
      if (!recordedWords.has(w.w)) {
        recordedWords.add(w.w);
        recordSrs(ctx, w, "again", true);
      }
    }
    playSfx("win", sound);
    const { best, isNew } = updateHighScore(ctx, "match", score);
    toast.className = "arcade-toast good";
    toast.textContent = isNew && score > 0 ? "刷新最高分纪录！" : `历史最高分：${best}`;
    stage.replaceChildren(
      h(
        "section",
        { class: "card arcade-summary" },
        h("div", { class: "arcade-score-big", text: `${score} 分` }),
        h("p", {
          class: "muted",
          text: `共消除 ${clearedTotal} 组 · 通关 ${wave - 1} 波 · 最长连击 ${bestStreak} · 历史最高 ${best}`,
        }),
        missedReviewList(ctx, missedWords),
        h(
          "div",
          { class: "row" },
          h("button", { class: "chip", text: "再来一局", attrs: { type: "button" }, on: { click: () => rerender(ctx, "match") } }),
          h("a", { class: "chip quiet", text: "去猜词破译", attrs: { href: "#/game/sprint" } }),
          h("a", { class: "chip quiet", text: "去复习", attrs: { href: "#/review" } }),
        ),
      ),
    );
  };

  const ensureStarted = () => {
    if (finished) return;
    if (started && !pausedByVisibility) return;
    started = true;
    pausedByVisibility = false;
    stopTimer();
    timerId = window.setInterval(() => {
      if (!stage.isConnected) {
        stopTimer();
        return;
      }
      timeLeft = Math.max(0, +(timeLeft - 0.2).toFixed(1));
      timeEl.textContent = `${Math.ceil(timeLeft)}s`;
      const pct = Math.min(100, (timeLeft / TOTAL_SEC) * 100);
      timerFill.style.width = `${pct}%`;
      timerFill.classList.toggle("is-low", timeLeft <= 12);
      if (timeLeft <= 0) finish();
    }, 200);
  };

  const renderWave = () => {
    const batch = drawWords(ctx, "match", SHARED_SPEC.blitzWavePairs, usedWords);
    const pairs = buildBlitzPairs(batch, ctx.details);
    for (const p of pairs) usedWords.add(p.word.w);

    const leftCol = h("div", { class: "blitz-col" });
    const rightCol = h("div", { class: "blitz-col" });
    let activeEn: { pair: (typeof pairs)[number]; el: HTMLButtonElement } | null = null;
    let activeZh: { pair: (typeof pairs)[number]; el: HTMLButtonElement } | null = null;
    let remaining = pairs.length;

    const tryResolve = () => {
      if (!activeEn || !activeZh) return;
      const enPick = activeEn;
      const zhPick = activeZh;
      activeEn = null;
      activeZh = null;
      enPick.el.classList.remove("active");
      zhPick.el.classList.remove("active");

      if (enPick.pair.id === zhPick.pair.id) {
        enPick.el.classList.add("matched");
        zhPick.el.classList.add("matched");
        enPick.el.disabled = true;
        zhPick.el.disabled = true;
        streak += 1;
        bestStreak = Math.max(bestStreak, streak);
        clearedTotal += 1;
        remaining -= 1;
        const mult = comboMultiplier(streak);
        const pts = 10 * mult;
        score += pts;
        if (streak >= SHARED_SPEC.blitzComboBonusMinStreak) {
          timeLeft = Math.min(TOTAL_SEC, +(timeLeft + SHARED_SPEC.blitzComboBonusSec).toFixed(1));
        }
        scoreEl.textContent = String(score);
        comboEl.textContent = `×${mult} · ${streak} 连击`;
        playSfx(streak >= SHARED_SPEC.blitzComboBonusMinStreak ? "combo" : "good", sound, streak);
        toast.className = "arcade-toast good";
        toast.textContent = streak >= SHARED_SPEC.blitzComboBonusMinStreak
          ? `+${pts} 分 · 连击回时 +${SHARED_SPEC.blitzComboBonusSec}s！`
          : `+${pts} 分`;
        if (!recordedWords.has(enPick.pair.word.w)) {
          recordedWords.add(enPick.pair.word.w);
          // 先配错、后配对成功的词按 hard 记账，避免高估熟练度；与 Android 端保持一致
          recordSrs(ctx, enPick.pair.word, mismatchedWordKeys.has(enPick.pair.word.w) ? "hard" : "good");
        }
        if (remaining === 0 && !finished) {
          wave += 1;
          timeLeft = Math.min(TOTAL_SEC, +(timeLeft + SHARED_SPEC.blitzClearBonusSec).toFixed(1));
          waveEl.textContent = `第 ${wave} 波`;
          toast.textContent = `清盘！奖励 +${SHARED_SPEC.blitzClearBonusSec} 秒，进入第 ${wave} 波！`;
          window.setTimeout(() => {
            if (!finished && stage.isConnected) renderWave();
          }, 260);
        }
      } else {
        streak = 0;
        comboEl.textContent = "×1";
        playSfx("bad", sound);
        enPick.el.classList.add("wrong");
        zhPick.el.classList.add("wrong");
        missedWords.push(enPick.pair.word);
        mismatchedWordKeys.add(enPick.pair.word.w);
        toast.className = "arcade-toast bad";
        toast.textContent = `${enPick.pair.en} 的意思是「${enPick.pair.zh}」`;
        window.setTimeout(() => {
          enPick.el.classList.remove("wrong");
          zhPick.el.classList.remove("wrong");
        }, 300);
      }
    };

    for (const pair of shuffle(pairs)) {
      const btn = h(
        "button",
        {
          class: "blitz-tile",
          attrs: { type: "button", lang: "en" },
          on: {
            click: () => {
              if (finished) return;
              ensureStarted();
              playSfx("tap", sound);
              if (activeEn?.el === btn) {
                btn.classList.remove("active");
                activeEn = null;
                return;
              }
              activeEn?.el.classList.remove("active");
              activeEn = { pair, el: btn };
              btn.classList.add("active");
              tryResolve();
            },
          },
        },
        h("span", { text: pair.en }),
        pair.isPhrase ? h("span", { class: "blitz-phrase-tag", text: "短语" }) : null,
      );
      leftCol.append(btn);
    }

    for (const pair of shuffle(pairs)) {
      const btn = h("button", {
        class: "blitz-tile",
        text: pair.zh,
        attrs: { type: "button" },
        on: {
          click: () => {
            if (finished) return;
            ensureStarted();
            playSfx("tap", sound);
            if (activeZh?.el === btn) {
              btn.classList.remove("active");
              activeZh = null;
              return;
            }
            activeZh?.el.classList.remove("active");
            activeZh = { pair, el: btn };
            btn.classList.add("active");
            tryResolve();
          },
        },
      });
      rightCol.append(btn);
    }

    stage.replaceChildren(
      h("div", { class: "blitz-board" }, leftCol, rightCol),
      h(
        "div",
        { class: "row" },
        h("button", { class: "chip quiet", text: "提前结算", attrs: { type: "button" }, on: { click: finish } }),
      ),
    );
  };

  renderWave();

  const hud = h(
    "div",
    { class: "arcade-hud" },
    h(
      "div",
      { class: "arcade-stats" },
      h("span", { class: "arcade-stat" }, "得分 ", scoreEl),
      h("span", { class: "arcade-stat" }, "倒计时 ", timeEl),
      h("span", { class: "arcade-stat" }, waveEl),
    ),
    comboEl,
    h("div", { class: "arcade-timer-bar" }, timerFill),
  );

  return gameShell(ctx, "match", hud, toast, stage);
}

/* ============================================================================
 * 模式 2：字母拼图（纯键盘盲打拼词 + 听音拼词 + 逐位提示）
 * ========================================================================== */
function scrambleSpellGame(ctx: Ctx): HTMLElement {
  const sound = sfxEnabled(ctx);
  const ttsSound = ctx.state.settings.sound;
  const ROUND = 5;
  const round = drawWords(ctx, "spell", ROUND, new Set()).filter((w) => /^[a-zA-Z]{3,14}$/.test(w.w));
  const list = round.length ? round : ctx.words.filter((w) => /^[a-zA-Z]{3,14}$/.test(w.w)).slice(0, ROUND);
  if (!list.length) {
    return gameShell(ctx, "spell", h("section", { class: "card" }, h("h2", { text: "当前词书暂无可拼写词汇" })));
  }

  let idx = 0;
  let score = 0;
  let streak = 0;
  const missedWords: Word[] = [];
  const ac = new AbortController();
  registerGameCleanup(() => ac.abort());

  const progressEl = h("strong", { text: `1 / ${list.length}` });
  const scoreEl = h("strong", { text: "0" });
  const comboEl = h("span", { class: "arcade-combo", text: "0 连击" });
  const toast = h("div", { class: "arcade-toast", text: "直接用键盘输入完整英文拼写，点已填格位或按退格修改", attrs: { role: "status" } });
  const stage = h("div", { class: "stack" });

  let keyHandler: ((e: KeyboardEvent) => void) | null = null;
  window.addEventListener("keydown", (e) => keyHandler?.(e), { signal: ac.signal });

  const KB_ROWS = [
    ["q", "w", "e", "r", "t", "y", "u", "i", "o", "p"],
    ["a", "s", "d", "f", "g", "h", "j", "k", "l"],
    ["ENTER", "z", "x", "c", "v", "b", "n", "m", "⌫"],
  ];

  const finish = () => {
    keyHandler = null;
    playSfx("win", sound);
    const { best, isNew } = updateHighScore(ctx, "spell", score);
    stage.replaceChildren(
      h(
        "section",
        { class: "card arcade-summary" },
        h("div", { class: "arcade-score-big", text: `${score} 分` }),
        h("p", {
          class: "muted",
          text: `${isNew && score > 0 ? "刷新纪录！" : ""}完成 ${list.length} 词拼写 · 历史最高 ${best}`,
        }),
        missedReviewList(ctx, missedWords),
        h(
          "div",
          { class: "row" },
          h("button", { class: "chip", text: "下一组拼写", attrs: { type: "button" }, on: { click: () => rerender(ctx, "spell") } }),
          h("a", { class: "chip quiet", text: "去短语特工", attrs: { href: "#/game/context" } }),
          h("a", { class: "chip quiet", text: "去复习", attrs: { href: "#/review" } }),
        ),
      ),
    );
  };

  const renderWord = () => {
    const word = list[idx];
    if (!word) {
      finish();
      return;
    }
    progressEl.textContent = `${idx + 1} / ${list.length}`;
    const target = word.w.toLowerCase();
    const info = getWordInfo(word.w, ctx.lookup, ctx.details, word.zh);
    const slots: Array<{ ch: string; locked: boolean }> = Array.from({ length: target.length }, () => ({
      ch: "",
      locked: false,
    }));
    let solved = false;
    let usedHint = false;
    let hadWrong = false;

    const slotsWrap = h("div", { class: "scramble-slots" });
    const kbWrap = h("div", { class: "wordle-kb" });
    const actionRow = h("div", { class: "scramble-actions" });

    const paint = () => {
      const makeSlotBtn = (slot: { ch: string; locked: boolean }) => {
        const cls =
          "scramble-slot" +
          (solved ? " good" : slot.locked ? " locked" : slot.ch ? " filled" : "");
        return h("button", {
          class: cls,
          text: slot.ch,
          attrs: { type: "button", ...(slot.locked || solved ? { disabled: "" } : {}) },
          on: {
            click: () => {
              if (solved || slot.locked || !slot.ch) return;
              playSfx("tap", sound);
              slot.ch = "";
              paint();
            },
          },
        });
      };
      if (slots.length > 9) {
        const firstCount = Math.ceil(slots.length / 2);
        slotsWrap.replaceChildren(
          h("div", { class: "scramble-slot-row" }, ...slots.slice(0, firstCount).map(makeSlotBtn)),
          h("div", { class: "scramble-slot-row" }, ...slots.slice(firstCount).map(makeSlotBtn)),
        );
      } else {
        slotsWrap.replaceChildren(h("div", { class: "scramble-slot-row" }, ...slots.map(makeSlotBtn)));
      }
      kbWrap.hidden = solved;
    };

    const advance = () => {
      idx += 1;
      toast.className = "arcade-toast";
      toast.textContent = "直接用键盘输入完整英文拼写";
      renderWord();
    };

    const checkComplete = (fromSubmit = false) => {
      if (solved) return;
      if (slots.some((s) => !s.ch)) {
        if (fromSubmit) {
          playSfx("bad", sound);
          toast.className = "arcade-toast bad";
          toast.textContent = `还差 ${slots.filter((s) => !s.ch).length} 个字母未填`;
        }
        return;
      }
      const attempt = slots.map((s) => s.ch).join("");
      if (attempt === target) {
        solved = true;
        streak += 1;
        const pts = usedHint || hadWrong ? 12 : 20 * comboMultiplier(streak);
        score += pts;
        scoreEl.textContent = String(score);
        comboEl.textContent = `${streak} 连击`;
        playSfx(streak >= 3 ? "combo" : "good", sound, streak);
        speakWord(word.w, ctx.state.settings.sound);
        recordSrs(ctx, word, usedHint || hadWrong ? "hard" : "good");
        const phraseHint = info.phrases[0] ? ` · 搭配：${info.phrases[0][0]}（${info.phrases[0][1]}）` : "";
        toast.className = "arcade-toast good";
        toast.textContent = `拼对了！+${pts} 分${phraseHint}`;
        paint();
        const nextBtn = h("button", {
          class: "chip",
          text: idx + 1 < list.length ? "下一个词 ›" : "查看结算",
          attrs: { type: "button" },
          on: { click: advance },
        });
        actionRow.replaceChildren(nextBtn);
        nextBtn.focus();
      } else {
        hadWrong = true;
        streak = 0;
        comboEl.textContent = "0 连击";
        playSfx("bad", sound);
        toast.className = "arcade-toast bad";
        toast.textContent = "拼写还差一点，按退格或点槽位修改，也可点「提示一位」";
        slotsWrap.querySelectorAll(".scramble-slot").forEach((el) => el.classList.add("wrong"));
        window.setTimeout(() => {
          slotsWrap.querySelectorAll(".scramble-slot").forEach((el) => el.classList.remove("wrong"));
        }, 300);
      }
    };

    const typeChar = (ch: string) => {
      if (solved) return;
      const empty = slots.find((s) => !s.ch);
      if (!empty) return;
      playSfx("tap", sound);
      empty.ch = ch.toLowerCase();
      paint();
      checkComplete(false);
    };

    const backspace = () => {
      if (solved) return;
      for (let i = slots.length - 1; i >= 0; i--) {
        if (!slots[i]!.locked && slots[i]!.ch) {
          slots[i]!.ch = "";
          playSfx("tap", sound);
          paint();
          break;
        }
      }
    };

    const giveHint = () => {
      if (solved) return;
      usedHint = true;
      const targetIdx = slots.findIndex((s, i) => !s.locked && s.ch !== target[i]);
      if (targetIdx < 0) return;
      slots[targetIdx] = { ch: target[targetIdx]!, locked: true };
      playSfx("tap", sound);
      paint();
      checkComplete(false);
    };

    const revealAnswer = () => {
      if (solved) return;
      solved = true;
      streak = 0;
      comboEl.textContent = "0 连击";
      missedWords.push(word);
      recordSrs(ctx, word, false);
      for (let i = 0; i < target.length; i++) {
        slots[i] = { ch: target[i]!, locked: true };
      }
      speakWord(word.w, ttsSound);
      toast.className = "arcade-toast bad";
      toast.textContent = `正确答案是 ${word.w}（已记入复习错词本）`;
      paint();
      const nextBtn = h("button", {
        class: "chip",
        text: idx + 1 < list.length ? "下一个词 ›" : "查看结算",
        attrs: { type: "button" },
        on: { click: advance },
      });
      actionRow.replaceChildren(nextBtn);
      nextBtn.focus();
    };

    kbWrap.replaceChildren(
      ...KB_ROWS.map((row) =>
        h(
          "div",
          { class: "wordle-kb-row" },
          ...row.map((k) => {
            const isWide = k === "ENTER" || k === "⌫";
            return h("button", {
              class: `wordle-key${isWide ? " wide" : ""}`,
              text: k === "ENTER" ? "提交" : k,
              attrs: { type: "button" },
              on: {
                click: () => {
                  if (k === "ENTER") checkComplete(true);
                  else if (k === "⌫") backspace();
                  else typeChar(k);
                },
              },
            });
          }),
        ),
      ),
    );

    keyHandler = (e: KeyboardEvent) => {
      if (!stage.isConnected || !canHandleGameKey(e)) return;
      if (solved && e.key === "Enter") {
        e.preventDefault();
        advance();
        return;
      }
      if (solved) return;
      if (e.key === "Enter") {
        e.preventDefault();
        checkComplete(true);
        return;
      }
      if (e.key === "Backspace") {
        e.preventDefault();
        backspace();
        return;
      }
      if (/^[a-zA-Z]$/.test(e.key)) {
        e.preventDefault();
        typeChar(e.key);
      }
    };

    if (ttsSound) {
      actionRow.append(
        h("button", { class: "chip quiet", text: "听发音", attrs: { type: "button" }, on: { click: () => speakWord(word.w, ttsSound) } }),
      );
    }
    actionRow.append(
      h("button", { class: "chip quiet", text: "提示一位", attrs: { type: "button" }, on: { click: giveHint } }),
      h("button", { class: "chip quiet", text: "看答案", attrs: { type: "button" }, on: { click: revealAnswer } }),
    );

    paint();
    stage.replaceChildren(
      h(
        "div",
        { class: "wordle-wrap scramble-wrap" },
        h(
          "section",
          { class: "card scramble-card" },
          h(
            "div",
            { class: "scramble-clue" },
            h("span", { class: "muted tiny", text: `${word.pos || "词"} · ${target.length} 个字母` }),
            h("h3", { class: "scramble-zh", text: info.senses[0]?.[1] ?? cleanZh(word.zh) }),
          ),
          slotsWrap,
        ),
        actionRow,
        kbWrap,
      ),
    );
  };

  renderWord();

  const hud = h(
    "div",
    { class: "arcade-hud" },
    h(
      "div",
      { class: "arcade-stats" },
      h("span", { class: "arcade-stat" }, "进度 ", progressEl),
      h("span", { class: "arcade-stat" }, "得分 ", scoreEl),
    ),
    comboEl,
  );

  return gameShell(ctx, "spell", hud, toast, stage);
}

/* ============================================================================
 * 模式 3：短语特工（3 次生命生存挑战 + 15 秒限时 + 5,062 条真实短语搭配抢答）
 * ========================================================================== */
function phraseAgentGame(ctx: Ctx): HTMLElement {
  const sound = sfxEnabled(ctx);
  const ttsSound = ctx.state.settings.sound;
  const QUESTION_SEC = 15;
  let hearts = 3;
  let solved = 0;
  let score = 0;
  let streak = 0;
  let bestStreak = 0;
  let timeLeft = QUESTION_SEC;
  let timerId: number | undefined;
  const usedWords = new Set<string>();
  const missedWords: Word[] = [];
  const ac = new AbortController();

  const stopTimer = () => {
    if (timerId !== undefined) {
      window.clearInterval(timerId);
      timerId = undefined;
    }
  };
  registerGameCleanup(() => {
    stopTimer();
    ac.abort();
  });

  const heartsEl = h("span", { class: "arcade-hearts", attrs: { role: "img", "aria-label": "剩余 3 次机会" } });
  const renderHearts = () => {
    heartsEl.setAttribute("aria-label", `剩余 ${hearts} 次机会`);
    heartsEl.replaceChildren(
      ...Array.from({ length: 3 }, (_, i) =>
        h("span", { class: i < hearts ? "life-pip is-on" : "life-pip", attrs: { "aria-hidden": "true" } }),
      ),
    );
  };
  renderHearts();
  const scoreEl = h("strong", { text: "0" });
  const rankEl = h("span", { class: "arcade-rank", text: agentRank(0) });
  const timerFill = h("div", { class: "arcade-timer-fill" });
  const toast = h("div", { class: "arcade-toast", text: "根据中文意思飞速补全真实短语或语境（支持键盘 1-4）", attrs: { role: "status" } });
  const stage = h("div", { class: "stack" });

  let keyHandler: ((e: KeyboardEvent) => void) | null = null;
  window.addEventListener("keydown", (e) => keyHandler?.(e), { signal: ac.signal });

  // 每局预计算一次候选词池，避免每出一题全量过滤并打乱整本词书
  const precomputedCandidates: Word[] = (() => {
    const now = Date.now();
    const chatPending = pendingChatWords(ctx, now);
    const dueSet = new Set(dueWords(ctx.words, ctx.state.words, now).map((w) => w.w));
    const prioritySet = new Set(ctx.state.gameQueue);
    const eligible = ctx.words.filter((w) => !chatPending.has(w.w) && !dueSet.has(w.w));
    const primary = eligible.length >= 6 ? eligible : ctx.words;
    const queued = primary.filter((w) => prioritySet.has(w.w));
    const prioritized = shuffle(primary.filter((w) => !prioritySet.has(w.w) && hasValidAgentPhrases(w, ctx.details)));
    const rest = shuffle(primary.filter((w) => !prioritySet.has(w.w)));
    const broad = eligible.length >= 6 ? shuffle(ctx.words.filter((w) => chatPending.has(w.w) || dueSet.has(w.w))) : [];
    const seen = new Set<string>();
    const ordered: Word[] = [];
    for (const w of [...queued, ...prioritized, ...rest, ...broad]) {
      if (seen.has(w.w)) continue;
      seen.add(w.w);
      ordered.push(w);
    }
    return ordered;
  })();
  let candidateCursor = 0;

  const nextQuestionObj = (): AgentQuestion | undefined => {
    while (candidateCursor < precomputedCandidates.length) {
      const cand = precomputedCandidates[candidateCursor++]!;
      if (usedWords.has(cand.w)) continue;
      const q = buildAgentQuestion(cand, ctx.words, ctx.sentences, ctx.details);
      if (q) {
        usedWords.add(cand.w);
        return q;
      }
    }
    return undefined;
  };

  const finish = () => {
    stopTimer();
    keyHandler = null;
    playSfx("win", sound);
    const { best, isNew } = updateHighScore(ctx, "context", score);
    stage.replaceChildren(
      h(
        "section",
        { class: "card arcade-summary" },
        h("div", { class: "row" }, h("span", { class: "arcade-rank", text: `最终段位：${agentRank(solved)}` })),
        h("div", { class: "arcade-score-big", text: `${score} 分` }),
        h("p", {
          class: "muted",
          text: `${isNew && score > 0 ? "破纪录了！" : ""}共攻克 ${solved} 题 · 最长连击 ${bestStreak} · 历史最高 ${best}`,
        }),
        missedReviewList(ctx, missedWords),
        h(
          "div",
          { class: "row" },
          h("button", { class: "chip", text: "再闯一关", attrs: { type: "button" }, on: { click: () => rerender(ctx, "context") } }),
          h("a", { class: "chip quiet", text: "去猜词破译", attrs: { href: "#/game/sprint" } }),
          h("a", { class: "chip quiet", text: "去复习错词", attrs: { href: "#/review" } }),
        ),
      ),
    );
  };

  const renderQuestion = () => {
    stopTimer();
    const q = nextQuestionObj();
    if (!q) {
      finish();
      return;
    }

    let locked = false;
    timeLeft = QUESTION_SEC;
    timerFill.style.width = "100%";
    timerFill.classList.remove("is-low");

    const blankEl = h("span", { class: "agent-blank", text: "____" });
    const optsWrap = h("div", { class: "agent-opts" });
    const nextSlot = h("div", { class: "row" });

    const resolve = (pickIdx: number | null) => {
      if (locked) return;
      locked = true;
      stopTimer();
      const ok = pickIdx === q.correctIndex;
      blankEl.textContent = q.answer;

      optsWrap.querySelectorAll<HTMLButtonElement>("button").forEach((btn, i) => {
        btn.disabled = true;
        if (i === q.correctIndex) btn.classList.add("correct");
        else if (i === pickIdx) btn.classList.add("wrong");
      });

      if (ok) {
        solved += 1;
        streak += 1;
        bestStreak = Math.max(bestStreak, streak);
        const pts = 10 * comboMultiplier(streak) + Math.ceil(timeLeft);
        score += pts;
        scoreEl.textContent = String(score);
        rankEl.textContent = agentRank(solved);
        playSfx(streak >= 3 ? "combo" : "good", sound, streak);
        recordSrs(ctx, q.word, true);
        toast.className = "arcade-toast good";
        toast.textContent = `命中！+${pts} 分（${streak} 连击）`;
      } else {
        hearts = Math.max(0, hearts - 1);
        streak = 0;
        renderHearts();
        playSfx("bad", sound);
        missedWords.push(q.word);
        recordSrs(ctx, q.word, false);
        toast.className = "arcade-toast bad";
        toast.textContent =
          pickIdx === null
            ? `超时！正确答案是 ${q.answer}`
            : q.kind === "phrase"
              ? `答错了，正确短语是 ${q.answer}（${q.clueZh}）`
              : `答错了，完整表达是 ${q.before}${q.answer}${q.after}`;
      }

      const nextBtn = h("button", {
        class: "chip",
        text: hearts > 0 ? "下一题 ›" : "查看战绩",
        attrs: { type: "button" },
        on: { click: () => (hearts > 0 ? renderQuestion() : finish()) },
      });
      const nextBtns: HTMLElement[] = [nextBtn];
      if (ttsSound) {
        nextBtns.push(
          h("button", {
            class: "chip quiet",
            text: "朗读",
            attrs: { type: "button" },
            on: { click: () => speakWord(`${q.before}${q.answer}${q.after}`, ttsSound) },
          }),
        );
      }
      nextSlot.replaceChildren(...nextBtns);
      nextBtn.focus();
    };

    q.options.forEach((opt, i) => {
      optsWrap.append(
        h(
          "button",
          {
            class: "agent-opt",
            attrs: { type: "button", lang: "en" },
            on: { click: () => resolve(i) },
          },
          h("span", { class: "agent-opt-key", text: String(i + 1) }),
          h("span", { text: opt }),
        ),
      );
    });

    keyHandler = (e: KeyboardEvent) => {
      if (!stage.isConnected || !canHandleGameKey(e)) return;
      if (locked && e.key === "Enter") {
        e.preventDefault();
        if (hearts > 0) renderQuestion();
        else finish();
        return;
      }
      if (!locked && ["1", "2", "3", "4"].includes(e.key)) {
        const pick = Number(e.key) - 1;
        if (pick < q.options.length) {
          e.preventDefault();
          resolve(pick);
        }
      }
    };

    // 第 1 题为热身题不扣倒计时，让玩家从容看清规则，第 2 题起启动 15 秒限时
    if (solved > 0 || hearts < 3) {
      timerId = window.setInterval(() => {
        if (!stage.isConnected || locked) {
          stopTimer();
          return;
        }
        timeLeft = Math.max(0, +(timeLeft - 0.15).toFixed(2));
        const pct = (timeLeft / QUESTION_SEC) * 100;
        timerFill.style.width = `${pct}%`;
        timerFill.classList.toggle("is-low", timeLeft <= 4);
        if (timeLeft <= 0) resolve(null);
      }, 150);
    }

    const badgeLabel =
      q.kind === "phrase-sentence"
        ? "句中短语填空"
        : q.kind === "phrase"
          ? "短语释义速配"
          : "真实语境例句";
    const promptNode =
      q.kind === "phrase"
        ? h("p", { class: "agent-prompt" }, q.clueZh, " ", blankEl)
        : h("p", { class: "agent-prompt", attrs: { lang: "en" } }, q.before, blankEl, q.after);
    const clueNode =
      q.kind === "phrase"
        ? h("p", { class: "agent-clue", text: "根据中文意思选出对应的完整英文短语" })
        : h("p", { class: "agent-clue", text: `中文线索：${q.clueZh}` });

    stage.replaceChildren(
      h(
        "section",
        { class: "card agent-card" },
        h("span", { class: "agent-badge", text: badgeLabel }),
        promptNode,
        clueNode,
        optsWrap,
        nextSlot,
      ),
    );
  };

  renderQuestion();

  const hud = h(
    "div",
    { class: "arcade-hud" },
    h(
      "div",
      { class: "arcade-stats" },
      heartsEl,
      h("span", { class: "arcade-stat" }, "得分 ", scoreEl),
    ),
    rankEl,
    h("div", { class: "arcade-timer-bar" }, timerFill),
  );

  return gameShell(ctx, "context", hud, toast, stage);
}

/* ============================================================================
 * 模式 4：猜词破译（Wordle 6 次推理 + 中文/搭配渐进提示 + 实体/虚拟双键盘）
 * ========================================================================== */
function wordleGame(ctx: Ctx): HTMLElement {
  const sound = sfxEnabled(ctx);
  const ttsSound = ctx.state.settings.sound;
  const today = localDay(Date.now());
  const book = activeBookId(ctx.state);
  const dailyKey = `${book}:${today}`;
  const dailyAlreadyDone = wordleDailyMode && isDailyWordleDone(dailyKey);
  const effectiveDaily = wordleDailyMode && !dailyAlreadyDone;
  if (dailyAlreadyDone) wordleDailyMode = false;
  const dailySeed = effectiveDaily ? `daily-wordle:${dailyKey}` : undefined;
  const chatPending = pendingChatWords(ctx, Date.now());
  const word = pickWordleCandidate(ctx.words, effectiveDaily ? new Set() : chatPending, dailySeed);
  if (!word) {
    return gameShell(
      ctx,
      "sprint",
      h("section", { class: "card" }, h("h2", { text: "暂时没有合适的猜词题目" })),
    );
  }

  const target = word.w.toLowerCase();
  const len = target.length;
  const MAX_ROWS = 6;
  const info = getWordInfo(word.w, ctx.lookup, ctx.details, word.zh);
  const ac = new AbortController();
  registerGameCleanup(() => ac.abort());

  const guesses: string[] = [];
  const marks: WordleMark[][] = [];
  const keyRank: Record<string, WordleMark> = {};
  const rankWeight: Record<WordleMark, number> = { absent: 1, present: 2, correct: 3 };
  let current = "";
  let done = false;
  let hintLevel = 0;

  const toast = h("div", {
    class: "arcade-toast",
    text: `猜一个 ${len} 个字母的英文词：绿=全对 · 黄=字母对位置错 · 灰=不含`,
    attrs: { role: "status" },
  });
  const hintBox = h("div", { class: "wordle-hint-box", attrs: { hidden: "" } });
  const grid = h("div", { class: "wordle-grid" });
  const kb = h("div", { class: "wordle-kb" });
  const resultSlot = h("div", { class: "stack" });

  const KB_ROWS = [
    ["q", "w", "e", "r", "t", "y", "u", "i", "o", "p"],
    ["a", "s", "d", "f", "g", "h", "j", "k", "l"],
    ["ENTER", "z", "x", "c", "v", "b", "n", "m", "⌫"],
  ];

  const paintGrid = () => {
    grid.replaceChildren(
      ...Array.from({ length: MAX_ROWS }, (_, r) => {
        const rowWord = r < guesses.length ? guesses[r]! : r === guesses.length ? current : "";
        const rowMarks = r < marks.length ? marks[r] : undefined;
        const rowEl = h("div", {
          class: "wordle-row",
          attrs: { style: `grid-template-columns: repeat(${len}, minmax(0, 1fr)); --wordle-row-max: ${len * 54}px` },
        });
        for (let c = 0; c < len; c++) {
          const ch = rowWord[c] ?? "";
          const m = rowMarks?.[c];
          const cls = "wordle-cell" + (m ? ` ${m}` : ch ? " filled" : "");
          rowEl.append(h("div", { class: cls, text: ch }));
        }
        return rowEl;
      }),
    );
  };

  const paintKb = () => {
    kb.replaceChildren(
      ...KB_ROWS.map((row) =>
        h(
          "div",
          { class: "wordle-kb-row" },
          ...row.map((k) => {
            const isWide = k === "ENTER" || k === "⌫";
            const stateCls = !isWide && keyRank[k] ? ` ${keyRank[k]}` : "";
            return h("button", {
              class: `wordle-key${isWide ? " wide" : ""}${stateCls}`,
              text: k === "ENTER" ? "提交" : k,
              attrs: { type: "button" },
              on: { click: () => handleKey(k) },
            });
          }),
        ),
      ),
    );
  };

  const showEndCard = (won: boolean) => {
    if (effectiveDaily) markDailyWordleDone(dailyKey);
    const score = won ? Math.max(10, (MAX_ROWS - guesses.length + 1) * 20 - hintLevel * 10) : 0;
    const { best, isNew } = updateHighScore(ctx, "sprint", score);
    if (won) {
      const strongRecall =
        guesses.length <= SHARED_SPEC.wordleGoodMaxAttempts && hintLevel <= SHARED_SPEC.wordleGoodMaxHints;
      recordSrs(ctx, word, strongRecall ? "good" : "hard");
    } else {
      recordSrs(ctx, word, false, true);
    }
    speakWord(word.w, ttsSound);
    const playNextWord = () => {
      if (effectiveDaily) wordleDailyMode = false;
      rerender(ctx, "sprint");
    };
    resultSlot.replaceChildren(
      h(
        "section",
        { class: "card arcade-summary" },
        h("div", { class: "row" }, h("strong", { text: word.w, attrs: { lang: "en", style: "font-size:20px" } }), word.ph ? h("span", { class: "muted", text: `/${word.ph}/` }) : null),
        h("p", {
          class: "muted",
          text: won
            ? `第 ${guesses.length} 次破译成功！本局 ${score} 分${isNew ? "（新纪录）" : ""} · 历史最高 ${best}`
            : `差一点！答案是 ${word.w}，已加入复习错词本`,
        }),
        ...info.senses.slice(0, 3).map(([pos, zh]) =>
          h("div", { class: "row" }, pos ? h("span", { class: "arcade-rank", text: pos }) : null, h("span", { text: zh })),
        ),
        info.phrases.length
          ? h("p", { class: "muted tiny", text: `常见搭配：${info.phrases.slice(0, 3).map(([p, z]) => `${p}（${z}）`).join(" · ")}` })
          : null,
        h(
          "div",
          { class: "row" },
          h("button", { class: "chip", text: effectiveDaily ? "继续自由刷词" : "再猜一词", attrs: { type: "button" }, on: { click: playNextWord } }),
          h("a", { class: "chip quiet", text: "去词海连消", attrs: { href: "#/game" } }),
          h("a", { class: "chip quiet", text: "去复习", attrs: { href: "#/review" } }),
        ),
      ),
    );
  };

  const submitGuess = () => {
    if (done) return;
    if (current.length < len) {
      playSfx("bad", sound);
      toast.className = "arcade-toast bad";
      toast.textContent = `需要填满 ${len} 个字母再提交`;
      const activeRow = grid.children[guesses.length];
      activeRow?.classList.add("shake");
      window.setTimeout(() => activeRow?.classList.remove("shake"), 300);
      return;
    }
    if (!isValidEnglishGuess(current, target, ctx.lookup, ctx.forms, ctx.words)) {
      playSfx("bad", sound);
      toast.className = "arcade-toast bad";
      toast.textContent = `「${current}」不在词典里，请输入真实英文单词`;
      const activeRow = grid.children[guesses.length];
      activeRow?.classList.add("shake");
      window.setTimeout(() => activeRow?.classList.remove("shake"), 300);
      return;
    }
    const evalMarks = evaluateWordleGuess(current, target);
    guesses.push(current);
    marks.push(evalMarks);
    for (let i = 0; i < len; i++) {
      const ch = current[i]!;
      const m = evalMarks[i]!;
      if (!keyRank[ch] || rankWeight[m] > rankWeight[keyRank[ch]!]) keyRank[ch] = m;
    }
    const won = current === target;
    current = "";
    paintGrid();
    paintKb();

    if (won) {
      done = true;
      playSfx("win", sound);
      toast.className = "arcade-toast good";
      toast.textContent = `破译成功！答案正是 ${word.w}`;
      showEndCard(true);
    } else if (guesses.length >= MAX_ROWS) {
      done = true;
      playSfx("bad", sound);
      toast.className = "arcade-toast bad";
      toast.textContent = `机会用完，答案是 ${word.w}`;
      showEndCard(false);
    } else {
      const greenCount = evalMarks.filter((m) => m === "correct").length;
      playSfx(greenCount > 0 ? "good" : "tap", sound, greenCount + 1);
      toast.className = "arcade-toast";
      toast.textContent = `还有 ${MAX_ROWS - guesses.length} 次机会`;
    }
  };

  const handleKey = (key: string) => {
    if (done) {
      if (key === "ENTER") {
        if (effectiveDaily) wordleDailyMode = false;
        rerender(ctx, "sprint");
      }
      return;
    }
    if (key === "ENTER") {
      submitGuess();
    } else if (key === "⌫" || key === "Backspace") {
      if (current.length > 0) {
        current = current.slice(0, -1);
        playSfx("tap", sound);
        paintGrid();
      }
    } else if (/^[a-zA-Z]$/.test(key) && current.length < len) {
      current += key.toLowerCase();
      playSfx("tap", sound);
      paintGrid();
    }
  };

  window.addEventListener(
    "keydown",
    (e) => {
      if (!grid.isConnected || !canHandleGameKey(e)) return;
      if (e.key === "Enter") {
        e.preventDefault();
        handleKey("ENTER");
      } else if (e.key === "Backspace") {
        e.preventDefault();
        handleKey("Backspace");
      } else if (/^[a-zA-Z]$/.test(e.key)) {
        handleKey(e.key);
      }
    },
    { signal: ac.signal },
  );

  const unlockHint = () => {
    if (done) return;
    hintLevel += 1;
    hintBox.hidden = false;
    const lines: HTMLElement[] = [];
    if (hintLevel >= 1) {
      lines.push(h("span", { text: `提示 1 · 释义：${info.senses[0]?.[1] ?? cleanZh(word.zh)}` }));
    }
    if (hintLevel >= 2) {
      const phrase = info.phrases[0];
      const safeWordRe = new RegExp(`(?<![A-Za-z])${word.w.replace(/[.*+?^${}()|[\]\\]/g, "\\$&")}(?![A-Za-z])`, "i");
      const extra = phrase
        ? `搭配「${phrase[0].replace(safeWordRe, "____")}」（${phrase[1]}）· 首字母 ${target[0]!.toLowerCase()}`
        : `首字母 ${target[0]!.toLowerCase()}，末字母 ${target[len - 1]!.toLowerCase()}`;
      lines.push(h("span", { text: `提示 2 · ${extra}` }));
      hintBtn.disabled = true;
      hintBtn.textContent = "提示已全开";
    } else {
      hintBtn.textContent = "再来一条提示";
    }
    hintBox.replaceChildren(...lines);
  };

  const hintBtn = h("button", {
    class: "chip quiet",
    text: "中文提示",
    attrs: { type: "button" },
    on: { click: unlockHint },
  });

  const dailyDoneNow = isDailyWordleDone(dailyKey);
  const modeBtn = h("button", {
    class: "chip quiet",
    text: effectiveDaily
      ? "切换：自由刷词"
      : dailyDoneNow
        ? "今日挑战已完成，明天再来"
        : "切换：每日一词",
    attrs: { type: "button", ...(dailyDoneNow && !effectiveDaily ? { disabled: "" } : {}) },
    on: {
      click: () => {
        if (!effectiveDaily && isDailyWordleDone(dailyKey)) return;
        wordleDailyMode = !wordleDailyMode;
        rerender(ctx, "sprint");
      },
    },
  });

  paintGrid();
  paintKb();

  const wrap = h(
    "section",
    { class: "card wordle-wrap" },
    h(
      "div",
      { class: "wordle-hints" },
      h("span", { class: "arcade-rank", text: `${wordleDailyMode ? "每日挑战 · " : ""}${len} 个字母 · ${word.pos || "单词"}` }),
      h("div", { class: "row" }, modeBtn, hintBtn),
    ),
    hintBox,
    grid,
    kb,
  );

  return gameShell(ctx, "sprint", toast, wrap, resultSlot);
}

export function renderGame(ctx: Ctx, param?: string): HTMLElement {
  const mode: Mode = param === "spell" || param === "context" || param === "sprint" ? param : "match";
  if (mode === "match") return blitzMatchGame(ctx);
  if (mode === "spell") return scrambleSpellGame(ctx);
  if (mode === "context") return phraseAgentGame(ctx);
  return wordleGame(ctx);
}
