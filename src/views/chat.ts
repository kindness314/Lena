import { h } from "../core/dom";
import type { Ctx } from "../app";
import { render as renderRoute } from "../router";
import { normalizeForm, resolveWord } from "../core/annotate";
import { localDay } from "../core/random";
import type { ChatContextExample } from "../core/chat-context";
import {
  extraWordSenses,
  findSenseMatchedExample,
  isVerifiedChatExample,
} from "../core/messages";
import { getWordInfo } from "../core/word-details";
import type { Msg, Word } from "../core/types";
import { dueCount, recordWordOutcome } from "../core/review";
import { addMore, answerCurrent, answerTapAllowed, enqueueWord } from "../core/session";
import { highlight } from "./parts";
import { shell, updateReviewBadge } from "./shell";
import "./chat.css";

function portrait(): HTMLImageElement {
  return h("img", {
    class: "chat-portrait",
    attrs: { src: `${import.meta.env.BASE_URL}art/story/lena-avatar.webp`, alt: "", draggable: "false" },
  });
}

function lenaRow(...children: (Node | string | null)[]): HTMLElement {
  return h(
    "div",
    { class: "mrow lena" },
    h("div", { class: "mini", attrs: { "aria-hidden": "true" } }, portrait()),
    h("div", { class: "bub" }, ...children),
  );
}

function meRow(text: string, fresh = false): HTMLElement {
  const row = h(
    "div",
    { class: fresh ? "mrow me wx-fresh" : "mrow me" },
    h("div", { class: "bub me" }, h("span", { class: "sr-only", text: "你：" }), text),
    h("div", { class: "mini chat-self", text: "我", attrs: { "aria-hidden": "true" } }),
  );
  return row;
}

function noteRow(fresh: boolean, ...parts: (Node | string)[]): HTMLElement {
  const row = lenaRow(h("span", { class: "sr-only", text: "Lena：" }), ...parts);
  row.classList.add("chat-note");
  if (fresh) row.classList.add("wx-fresh");
  return row;
}

function speakWord(term: string): void {
  if (typeof speechSynthesis === "undefined") return;
  const u = new SpeechSynthesisUtterance(term);
  u.lang = "en-US";
  speechSynthesis.cancel();
  speechSynthesis.speak(u);
}

function normalizeContext(raw?: ChatContextExample | string): ChatContextExample | undefined {
  if (!raw) return undefined;
  return typeof raw === "string" ? { en: raw } : raw;
}

function hashText(s: string): number {
  let acc = 0;
  for (let i = 0; i < s.length; i++) acc = (acc * 31 + s.charCodeAt(i)) >>> 0;
  return acc;
}

function formatTimeStamp(): string {
  const now = new Date();
  const hh = String(now.getHours()).padStart(2, "0");
  const mm = String(now.getMinutes()).padStart(2, "0");
  return `今天 ${hh}:${mm}`;
}

function greetingText(total: number): string {
  const hour = new Date().getHours();
  const hi = hour < 6 ? "还没睡呀" : hour < 11 ? "早安" : hour < 14 ? "中午好" : hour < 19 ? "下午好" : "晚上好";
  if (!total) return `${hi}，今天没有待练的词，想查哪个英文词直接发我就行。`;
  return `${hi}，挑了 ${total} 个词发你，像平时聊天那样点下面回复就好，也可以直接打英文词问我。`;
}

type DisplayExampleKind = "verified" | "matched" | "story-ref" | "bare";

interface DisplayExample {
  en: string;
  zh?: string;
  kind: DisplayExampleKind;
}

function zhMatchesGloss(zh: string | undefined, targetZh: string): boolean {
  if (!zh) return false;
  const glosses = targetZh
    .split(/[，、,；;（(）)\s]+/)
    .map((s) => s.trim())
    .filter((s) => /^[\u4e00-\u9fa5]{2,}$/.test(s));
  return glosses.some((g) => zh.includes(g));
}

function resolveDisplayExample(ctx: Ctx, msg: Msg, storyContext?: ChatContextExample): DisplayExample {
  if (msg.en) return { en: msg.en, zh: msg.exampleZh, kind: "verified" };
  if (storyContext?.en && zhMatchesGloss(storyContext.zh, msg.zh)) {
    return { en: storyContext.en, zh: storyContext.zh, kind: "matched" };
  }
  const corpus = findSenseMatchedExample(msg.w, msg.zh, ctx.sentences);
  if (corpus) return { en: corpus.en, zh: corpus.zh, kind: "matched" };
  if (storyContext?.en) return { en: storyContext.en, zh: storyContext.zh, kind: "story-ref" };
  return { en: "", kind: "bare" };
}

function promptQuestion(msg: Msg, kind: DisplayExampleKind, hasMultiSenses: boolean): string {
  const k = hashText(msg.id + msg.w);
  if (kind === "verified") {
    const enPrompts = [
      `这句里的「${msg.w}」是什么意思呀？`,
      `顺手问下，这里的「${msg.w}」怎么翻？`,
      `刚翻到这句，「${msg.w}」还记得吗？`,
      `考你一下，这句里的「${msg.w}」指什么？`,
    ];
    return enPrompts[k % enPrompts.length]!;
  }
  if (kind === "matched") {
    const matchedPrompts = [
      `这句里用到了「${msg.w}」，下面哪个是它的释义？`,
      `顺手看看这句里的「${msg.w}」，还记得意思吗？`,
    ];
    return matchedPrompts[k % matchedPrompts.length]!;
  }
  if (kind === "story-ref") {
    if (hasMultiSenses) {
      return `故事里出现过「${msg.w}」（注意一词多义），它在词书里的常考释义是？`;
    }
    const storyPrompts = [
      `故事里刚见过「${msg.w}」，还记得它在词书里的释义吗？`,
      `顺手复习下剧情里的「${msg.w}」，你选哪个？`,
    ];
    return storyPrompts[k % storyPrompts.length]!;
  }
  const barePrompts = [
    `「${msg.w}」这个词，你第一反应是什么？`,
    `突然考你一个：「${msg.w}」是什么意思？`,
  ];
  return barePrompts[k % barePrompts.length]!;
}

function feedbackText(msg: Msg, right: boolean, isContextGraded: boolean): string {
  const k = hashText(msg.id + msg.zh);
  const label = isContextGraded ? "这句里就是" : "词书常考义是";
  if (right) {
    const ok = [
      `答对啦，${label}「${msg.zh}」。`,
      `没错，${label}「${msg.zh}」。`,
      `记得很稳，${label}「${msg.zh}」。`,
    ];
    return ok[k % ok.length]!;
  }
  const missLabel = isContextGraded ? "这句话里其实是" : "词书常考义是";
  const miss = [
    `差点就对了，${missLabel}「${msg.zh}」。`,
    `记一下哦，${missLabel}「${msg.zh}」。`,
    `没事，${missLabel}「${msg.zh}」。`,
  ];
  return miss[k % miss.length]!;
}

function renderStructuredDetail(
  ctx: Ctx,
  word: string,
  primaryZh: string | undefined,
  options: {
    defaultOpen: boolean;
    summaryTitle?: string;
    examples?: readonly { en: string; zh?: string }[];
    precomputedInfo?: ReturnType<typeof getWordInfo>;
  },
): HTMLDetailsElement | null {
  const info = options.precomputedInfo ?? getWordInfo(word, ctx.lookup, ctx.details, primaryZh);
  const hasSenses = info.senses.length > 0;
  const hasPhrases = info.phrases.length > 0;
  const hasForms = info.forms.length > 0;
  const examples = options.examples ?? [];
  if (!hasSenses && !hasPhrases && !hasForms && !examples.length) return null;

  // 若既无短语搭配、又无词形变化、且仅 1 条与主释义完全相同的释义，答后反馈无需多此一举折叠块
  if (!options.defaultOpen && !hasPhrases && !hasForms && !examples.length && info.senses.length <= 1) {
    const only = info.senses[0]?.[1]?.trim();
    if (!only || only === primaryZh?.trim()) return null;
  }

  const canSpeak = ctx.state.settings.sound && typeof speechSynthesis !== "undefined";
  const badges: string[] = [];
  if (info.senses.length > 1) badges.push(`${info.senses.length} 项词义`);
  else if (hasSenses) badges.push("释义");
  if (hasPhrases) badges.push(`${info.phrases.length} 条搭配短语`);
  if (hasForms) badges.push("词形");
  if (examples.length) badges.push(`${examples.length} 条例句`);

  const summary = h(
    "summary",
    { class: "wx-detail-summary" },
    h("span", { class: "wx-detail-title", text: options.summaryTitle ?? "释义与常见搭配" }),
    h("span", { class: "wx-detail-meta", text: badges.join(" · ") }),
  );

  const body = h("div", { class: "wx-detail-body" });

  if (hasSenses) {
    body.append(
      h(
        "div",
        { class: "wx-detail-sec" },
        h("div", { class: "wx-detail-sec-hd", text: "词性与释义" }),
        h(
          "ul",
          { class: "wx-sense-list" },
          ...info.senses.map(([pos, zh]) =>
            h(
              "li",
              { class: "wx-sense-row" },
              pos ? h("span", { class: "wx-pos-tag", text: pos, attrs: { lang: "en" } }) : null,
              h("span", { class: "wx-sense-text", text: zh }),
            ),
          ),
        ),
      ),
    );
  }

  if (hasPhrases) {
    body.append(
      h(
        "div",
        { class: "wx-detail-sec" },
        h("div", { class: "wx-detail-sec-hd", text: "常见搭配与短语" }),
        h(
          "ul",
          { class: "wx-phrase-list" },
          ...info.phrases.map(([phrase, zh]) =>
            h(
              "li",
              { class: "wx-phrase-row" },
              canSpeak
                ? h("button", {
                    class: "wx-phrase-en",
                    text: phrase,
                    attrs: { type: "button", lang: "en", "aria-label": `朗读短语 ${phrase}` },
                    on: { click: () => speakWord(phrase) },
                  })
                : h("strong", { class: "wx-phrase-en", text: phrase, attrs: { lang: "en" } }),
              h("span", { class: "wx-phrase-zh", text: zh }),
            ),
          ),
        ),
      ),
    );
  }

  if (hasForms) {
    body.append(
      h(
        "div",
        { class: "wx-detail-sec" },
        h("div", { class: "wx-detail-sec-hd", text: "词形变化" }),
        h(
          "div",
          { class: "wx-form-tags" },
          ...info.forms.map((f) => h("span", { class: "wx-form-tag", text: f })),
        ),
      ),
    );
  }

  if (examples.length) {
    body.append(
      h(
        "div",
        { class: "wx-detail-sec" },
        h("div", { class: "wx-detail-sec-hd", text: "双语例句" }),
        ...examples.map((ex) =>
          h(
            "div",
            { class: "wx-lookup-example" },
            h("p", { text: ex.en, attrs: { lang: "en" } }),
            ex.zh ? h("p", { text: ex.zh }) : null,
          ),
        ),
      ),
    );
  }

  return h("details", { class: "wx-detail-fold", attrs: options.defaultOpen ? { open: "" } : {} }, summary, body);
}

function message(
  ctx: Ctx,
  msg: Msg,
  answered: boolean,
  storyContext?: ChatContextExample,
  fresh = false,
  precomputed?: {
    info: ReturnType<typeof getWordInfo>;
    display: ReturnType<typeof resolveDisplayExample>;
  },
): HTMLElement {
  const canSpeak = ctx.state.settings.sound && typeof speechSynthesis !== "undefined";
  const info = precomputed?.info ?? getWordInfo(msg.w, ctx.lookup, ctx.details, msg.zh);
  const hasMulti = info.senses.length > 1 || extraWordSenses(msg.w, msg.zh, ctx.lookup).length > 0;
  const panel = h(
    "div",
    { class: "chat-meaning", attrs: { hidden: "" } },
    h("strong", { text: msg.w, attrs: { lang: "en" } }),
    msg.ph ? h("span", { class: "word-ph", text: `/${msg.ph}/` }) : null,
    canSpeak
      ? h("button", {
          class: "chat-speak",
          text: "发音",
          attrs: { type: "button", "aria-label": `朗读 ${msg.w}` },
          on: { click: () => speakWord(msg.w) },
        })
      : null,
    answered
      ? h(
          "div",
          { class: "chat-definition" },
          ...info.senses.map(([pos, zh]) =>
            h("div", { class: "wx-sense-row" }, pos ? h("span", { class: "wx-pos-tag", text: pos, attrs: { lang: "en" } }) : null, h("span", { text: zh })),
          ),
        )
      : null,
  );
  const showWord = (term: string) =>
    msg.ph || answered || canSpeak
      ? h("button", {
          class: "chat-word-link",
          text: term,
          attrs: { type: "button", "aria-expanded": "false", "aria-label": `查看 ${msg.w} 的词卡`, lang: "en" },
          on: {
            click: (event) => {
              panel.hidden = !panel.hidden;
              (event.currentTarget as HTMLButtonElement).setAttribute("aria-expanded", String(!panel.hidden));
            },
          },
        })
      : h("strong", { text: term, attrs: { lang: "en" } });

  const display = precomputed?.display ?? resolveDisplayExample(ctx, msg, storyContext);
  const parts = display.en ? highlight(ctx, display.en, msg.w) : [];
  const inline = parts.map((part) => (part instanceof HTMLElement ? showWord(part.textContent ?? msg.w) : part));
  const askLine = promptQuestion(msg, display.kind, hasMulti);
  const blindActive = !answered && Boolean(ctx.state.settings.blindChat) && canSpeak;
  const textSpan = h(
    "span",
    { class: "wx-en-text", attrs: blindActive ? { hidden: "" } : {} },
    ...(display.en ? inline : [showWord(msg.w)]),
  );
  const veilBtn = blindActive
    ? h("button", {
        class: "wx-blind-veil",
        text: "盲听中 · 点击揭晓英文原句",
        attrs: { type: "button" },
        on: {
          click: () => {
            textSpan.hidden = false;
            veilBtn?.remove();
          },
        },
      })
    : null;
  if (blindActive) speakWord(display.en || msg.w);

  const row = lenaRow(
    h("span", { class: "sr-only", text: "Lena：" }),
    h(
      "div",
      { class: "chat-en", attrs: { lang: display.en ? "en" : "zh-CN", tabindex: "-1" } },
      veilBtn,
      textSpan,
      h(
        "p",
        { class: "chat-question", attrs: { lang: "zh-CN" } },
        h("span", { text: askLine }),
        canSpeak
          ? h("button", {
              class: "wx-audio-btn",
              text: "朗读",
              attrs: { type: "button", "aria-label": `朗读 ${display.en || msg.w}` },
              on: { click: () => speakWord(display.en || msg.w) },
            })
          : null,
      ),
    ),
    panel,
  );
  if (fresh) row.classList.add("wx-fresh");
  return row;
}

function history(ctx: Ctx, msg: Msg, storyContext?: ChatContextExample, fresh = false): HTMLElement[] {
  const verified = !msg.en || isVerifiedChatExample(msg, ctx.sentences);
  const info = getWordInfo(msg.w, ctx.lookup, ctx.details, msg.zh);
  const display = resolveDisplayExample(ctx, msg, storyContext);
  const rows: HTMLElement[] = [message(ctx, msg, verified, storyContext, false, { info, display })];
  if (msg.picked !== undefined) {
    rows.push(meRow(msg.opts[msg.picked] ?? "", fresh));
    if (!verified) {
      rows.push(noteRow(fresh, "这道旧题的例句词义未核对，原作答已保留。"));
      return rows;
    }
    const judgment = feedbackText(msg, msg.picked === msg.correct, display.kind === "verified");
    const detailFold = renderStructuredDetail(ctx, msg.w, msg.zh, { defaultOpen: false, precomputedInfo: info });
    const translation = display.zh;
    const speakBtn =
      ctx.state.settings.sound && typeof speechSynthesis !== "undefined"
        ? h("button", {
            class: "chat-speak",
            text: "发音",
            attrs: { type: "button", "aria-label": `朗读 ${msg.w}` },
            on: { click: () => speakWord(msg.w) },
          })
        : null;
    rows.push(
      noteRow(
        fresh,
        judgment,
        ...(speakBtn ? [" ", speakBtn] : []),
        ...(translation ? [h("p", { class: "chat-example-translation", text: translation })] : []),
        ...(detailFold ? [detailFold] : []),
      ),
    );
  }
  return rows;
}

function smallTalkReply(raw: string): string | null {
  const text = raw.trim();
  if (/^(?:你好|哈喽|嗨|hi|hello|在吗|在么|在不在)[!！?？~～]*$/i.test(text)) {
    return "在呢，直接点下面的快捷回复，或者发个英文单词给我查意思都行。";
  }
  if (/^(?:早|早安|早上好|good morning)[!！~～]*$/i.test(text)) {
    return "早安！趁刚醒脑子清醒，顺手刷几个词吧。";
  }
  if (/^(?:晚安|睡了|good night)[!！~～]*$/i.test(text)) {
    return "晚安，今天练过的进度都存好了，明天继续。";
  }
  if (/^(?:谢谢|感谢|谢了|thanks|thank you)[!！~～]*$/i.test(text)) {
    return "不客气，有问题随时发消息。";
  }
  if (/累|不想背|歇会|休息/.test(text)) {
    return "累了就先歇会儿吧，不用硬撑，进度我都替你留着。";
  }
  return null;
}

function lookupReplyRow(
  ctx: Ctx,
  raw: string,
  storyExamples: ReadonlyMap<string, ChatContextExample | string>,
  onEnqueued?: () => void,
): HTMLElement {
  const canSpeak = ctx.state.settings.sound && typeof speechSynthesis !== "undefined";
  let start = 0;
  let end = raw.length;
  const isAsciiAlpha = (code: number) => (code >= 65 && code <= 90) || (code >= 97 && code <= 122);
  while (start < end && !isAsciiAlpha(raw.charCodeAt(start))) start++;
  while (end > start && !isAsciiAlpha(raw.charCodeAt(end - 1))) end--;
  const cleaned = raw.slice(start, end).trim();
  const targetInput = cleaned || raw;

  // 若输入包含空格，先在 word-details 的短语库里模糊检索常见搭配
  if (targetInput.includes(" ")) {
    const lowPhrase = targetInput.toLowerCase();
    for (const [lemma, det] of Object.entries(ctx.details)) {
      const hit = det.p?.find(([en]) => en.toLowerCase() === lowPhrase || en.toLowerCase().includes(lowPhrase));
      if (hit) {
        const card = h(
          "div",
          { class: "wx-lookup-card" },
          h(
            "div",
            { class: "wx-lookup-head" },
            h("strong", { text: hit[0], attrs: { lang: "en" } }),
            canSpeak
              ? h("button", {
                  class: "chat-speak",
                  text: "发音",
                  attrs: { type: "button" },
                  on: { click: () => speakWord(hit[0]) },
                })
              : null,
          ),
          h("p", { class: "muted", text: `${hit[1]}（核心词：${lemma}）` }),
        );
        return noteRow(true, card);
      }
    }
  }

  const resolved = resolveWord(targetInput, ctx.forms, ctx.lookup) ?? normalizeForm(targetInput);
  const lookupKey = Object.hasOwn(ctx.lookup, resolved)
    ? resolved
    : Object.hasOwn(ctx.lookup, targetInput)
      ? targetInput
      : resolved.toLowerCase();
  const entry = Object.hasOwn(ctx.lookup, lookupKey) ? ctx.lookup[lookupKey] : undefined;
  const wordObj = ctx.words.find((w) => w.w === resolved || w.w.toLowerCase() === lookupKey.toLowerCase());

  if (!entry && !wordObj) {
    return noteRow(true, `「${raw}」我手头词典里暂时没查到，看看是不是少打或多了字母？`);
  }

  const displayWord = wordObj?.w ?? lookupKey;
  const ph = entry?.ph ?? wordObj?.ph ?? "";
  const corpusPairs = Object.hasOwn(ctx.sentences, displayWord) ? ctx.sentences[displayWord] ?? [] : [];
  const storyEx = normalizeContext(storyExamples.get(displayWord));
  const examples: Array<{ en: string; zh?: string }> = [];
  for (const [en, zh] of corpusPairs.slice(0, 2)) {
    if (en) examples.push({ en, zh });
  }
  if (!examples.length && storyEx?.en) examples.push({ en: storyEx.en, zh: storyEx.zh });

  const isTarget = Boolean(wordObj && ctx.targets.has(wordObj.id));
  const alreadyQueued = ctx.state.chat.msgs.some((m) => m.w === displayWord);
  const addBtn =
    isTarget && wordObj
      ? h("button", {
          class: "wx-inline-add",
          text: alreadyQueued ? "今天列表里已有" : "+ 加进今天聊天",
          attrs: { type: "button", ...(alreadyQueued ? { disabled: "" } : {}) },
          on: {
            click: () => {
              const added = enqueueWord(ctx, wordObj, true);
              addBtn!.textContent = added ? "已加进今天聊天" : "今天列表里已有";
              addBtn!.setAttribute("disabled", "");
              if (added) onEnqueued?.();
            },
          },
        })
      : null;

  const detailFold = renderStructuredDetail(ctx, displayWord, wordObj?.zh, {
    defaultOpen: true,
    summaryTitle: "词条详情",
    examples,
  });

  const card = h(
    "div",
    { class: "wx-lookup-card" },
    h(
      "div",
      { class: "wx-lookup-head" },
      h("strong", { text: displayWord, attrs: { lang: "en" } }),
      ph ? h("span", { class: "word-ph", text: `/${ph}/` }) : null,
      canSpeak
        ? h("button", {
            class: "chat-speak",
            text: "发音",
            attrs: { type: "button", "aria-label": `朗读 ${displayWord}` },
            on: { click: () => speakWord(displayWord) },
          })
        : null,
    ),
    detailFold,
    addBtn,
  );
  return noteRow(true, card);
}

export function renderChat(ctx: Ctx, storyExamples: ReadonlyMap<string, ChatContextExample | string>): HTMLElement {
  const st = ctx.state;
  const day = localDay(Date.now());
  if (st.chat.day !== day) ctx.regen(day);

  const msgs = st.chat.msgs;
  const idx = st.chat.idx;
  const flow = h("div", { class: "flow" });

  const msgsWrap = h("div", { class: "msgs", attrs: { role: "log", "aria-label": "与 Lena 的消息" } });
  msgsWrap.append(h("time", { class: "chat-date", text: formatTimeStamp(), attrs: { datetime: day } }));

  // 微信式每日自然开场白
  const greet = lenaRow(h("span", { class: "sr-only", text: "Lena：" }), greetingText(msgs.length));
  greet.classList.add("wx-greeting");
  msgsWrap.append(greet);

  const contextOf = (word: string) => normalizeContext(storyExamples.get(word));
  const HISTORY_WINDOW = 40;
  const totalHistory = Math.min(idx, msgs.length);
  let historyStart = Math.max(0, totalHistory - HISTORY_WINDOW);
  if (historyStart > 0) {
    const loadOlderBtn = h("button", {
      class: "chip quiet",
      text: `加载更早记录（还有 ${historyStart} 条）`,
      attrs: { type: "button", style: "align-self: center; margin: 4px 0 8px;" },
      on: {
        click: () => {
          const nextStart = Math.max(0, historyStart - HISTORY_WINDOW);
          const frag = document.createDocumentFragment();
          for (let i = nextStart; i < historyStart; i++) {
            for (const row of history(ctx, msgs[i]!, contextOf(msgs[i]!.w))) frag.append(row);
          }
          loadOlderBtn.after(frag);
          historyStart = nextStart;
          if (historyStart === 0) {
            loadOlderBtn.remove();
          } else {
            loadOlderBtn.textContent = `加载更早记录（还有 ${historyStart} 条）`;
          }
        },
      },
    });
    msgsWrap.append(loadOlderBtn);
  }
  for (let i = historyStart; i < totalHistory; i++) {
    for (const row of history(ctx, msgs[i]!, contextOf(msgs[i]!.w))) msgsWrap.append(row);
  }
  let current = idx < msgs.length ? message(ctx, msgs[idx], false, contextOf(msgs[idx].w)) : null;
  if (current) msgsWrap.append(current);
  flow.append(msgsWrap);

  const quickShelf = h("div", { class: "wx-quick-shelf" });
  const composer = h("div", { class: "opts chat-composer", attrs: { role: "group", "aria-label": "聊天输入与快捷回复" } });

  const progressPill = h("span", { class: "wx-progress-pill" });
  let statusEl: HTMLElement | null = null;
  let typingTimer: number | undefined;
  let activeAnswerHandler: ((pick: number) => void) | null = null;
  let activeCurrentMsg: Msg | undefined = msgs[st.chat.idx];
  let activeContinueHandler: (() => void) | null = null;
  let activeChallengeWord: Word | null = null;
  const ac = new AbortController();

  function statusSummary(): string {
    const left = Math.max(0, msgs.length - st.chat.idx);
    if (!msgs.length) return "在线 · 随时可发词查义";
    return left > 0 ? `在线 · 今天还有 ${left} 条` : "在线 · 今天聊完了";
  }

  function syncHeader(): void {
    const shown = Math.min(st.chat.idx + (st.chat.idx < msgs.length ? 1 : 0), msgs.length);
    progressPill.textContent = msgs.length ? `${shown}/${msgs.length}` : "空闲";
    if (statusEl) statusEl.textContent = statusSummary();
  }

  function flashTyping(): void {
    if (!statusEl) return;
    statusEl.textContent = "对方正在输入…";
    window.clearTimeout(typingTimer);
    typingTimer = window.setTimeout(() => {
      if (statusEl) statusEl.textContent = statusSummary();
    }, 450);
  }

  function scrollBottom(): void {
    requestAnimationFrame(() => {
      flow.scrollTop = flow.scrollHeight;
    });
  }

  function refreshDay(): boolean {
    if (st.chat.day === localDay(Date.now())) return false;
    renderRoute();
    return true;
  }

  function revisitMisses(misses: readonly Msg[]): void {
    let cursor = 0;
    const show = () => {
      activeAnswerHandler = null;
      activeContinueHandler = null;
      const original = misses[cursor];
      activeCurrentMsg = original;
      if (!original) {
        paintComposer(true);
        return;
      }
      const storyContext = contextOf(original.w);
      const prompt = message(ctx, original, false, storyContext, true);
      const label = h("div", { class: "chat-reply-label", text: `再过一遍错词 · ${cursor + 1} / ${misses.length}`, attrs: { tabindex: "-1" } });
      const choices = h("div", { class: "chat-replies" });
      msgsWrap.append(prompt);
      quickShelf.replaceChildren(label, choices);

      const submitMiss = (pick: number) => {
        if (refreshDay() || !prompt.isConnected) return;
        activeAnswerHandler = null;
        prompt.remove();
        const isRight = pick === original.correct;
        recordWordOutcome(ctx, original.w, isRight ? "hard" : "again", Date.now(), {
          softLapse: true,
          keepChat: true,
        });
        msgsWrap.append(...history(ctx, { ...original, picked: pick }, storyContext, true));
        flashTyping();
        cursor++;
        const goNext = () => {
          if (!refreshDay()) show();
        };
        activeContinueHandler = goNext;
        const next = h("button", {
          class: "chip wx-primary-btn",
          text: cursor < misses.length ? "下一个错词" : "回到聊天",
          attrs: { type: "button" },
          on: { click: goNext },
        });
        quickShelf.replaceChildren(h("div", { class: "chat-end-actions" }, next));
        next.focus({ preventScroll: true });
        scrollBottom();
      };

      activeAnswerHandler = submitMiss;
      original.opts.forEach((_, index) => {
        const pick = (index + cursor + 1) % original.opts.length;
        choices.append(
          h(
            "button",
            {
              class: "choice",
              attrs: { type: "button" },
              on: { click: () => submitMiss(pick) },
            },
            h("span", { class: "choice-text", text: original.opts[pick] }),
          ),
        );
      });
      prompt.querySelector<HTMLElement>(".chat-en")?.focus({ preventScroll: true });
      scrollBottom();
    };
    show();
  }

  function paintComposer(moveFocus: boolean): void {
    quickShelf.replaceChildren();
    activeAnswerHandler = null;
    activeContinueHandler = null;
    syncHeader();

    const msg = msgs[st.chat.idx];
    activeCurrentMsg = msg;
    if (msg) {
      const replies = h("div", { class: "chat-replies" });
      quickShelf.append(replies);

      const submitPick = (i: number) => {
        if (refreshDay() || !answerTapAllowed() || !answerCurrent(ctx, i, msg.id)) return;
        activeAnswerHandler = null;
        current?.remove();
        msgsWrap.append(...history(ctx, msg, contextOf(msg.w), true));
        current = null;
        updateReviewBadge(dueCount(ctx));
        syncHeader();
        flashTyping();

        const goNext = () => {
          if (refreshDay()) return;
          activeContinueHandler = null;
          const next = msgs[st.chat.idx];
          current = next ? message(ctx, next, false, contextOf(next.w), true) : null;
          if (current) msgsWrap.append(current);
          paintComposer(true);
        };
        activeContinueHandler = goNext;
        const actions = h("div", { class: "chat-end-actions" });
        const continueButton = h("button", {
          class: "chip wx-primary-btn",
          text: st.chat.idx < msgs.length ? "继续聊 ›" : "结束这组",
          attrs: { type: "button" },
          on: { click: goNext },
        });
        actions.append(continueButton);
        quickShelf.replaceChildren(actions);
        continueButton.focus({ preventScroll: true });
        scrollBottom();
      };

      activeAnswerHandler = submitPick;
      msg.opts.forEach((text, i) =>
        replies.append(
          h(
            "button",
            {
              class: "choice",
              attrs: { type: "button" },
              on: { click: () => submitPick(i) },
            },
            h("span", { class: "choice-text", text }),
          ),
        ),
      );
      if (moveFocus) current?.querySelector<HTMLElement>(".chat-en")?.focus({ preventScroll: true });
    } else {
      const note = noteRow(true, msgs.length ? "这组词都聊完啦，想再聊几句还是去看看小说？" : "这会儿没有待练的词，有不认识的词直接发给我就行。");
      note.tabIndex = -1;
      msgsWrap.append(note);
      const actions = h("div", { class: "chat-end-actions" });
      quickShelf.append(actions);
      const misses = msgs
        .slice(0, st.chat.idx)
        .filter((m) => m.picked !== undefined && m.picked !== m.correct && (!m.en || isVerifiedChatExample(m, ctx.sentences)));
      if (misses.length) {
        actions.append(
          h("button", {
            class: "chip wx-primary-btn",
            text: `再聊 ${misses.length} 个错词`,
            attrs: { type: "button" },
            on: {
              click: () => {
                if (refreshDay()) return;
                note.remove();
                revisitMisses(misses);
              },
            },
          }),
        );
      }
      if (msgs.length) {
        actions.append(
          h("button", {
            class: misses.length ? "chip quiet" : "chip wx-primary-btn",
            text: "再聊 5 个词",
            attrs: { type: "button" },
            on: {
              click: () => {
                if (refreshDay() || !answerTapAllowed()) return;
                activeChallengeWord = null;
                input.placeholder = "输入英文词/短语问 Lena…";
                if (addMore(ctx) === 0) {
                  actions.replaceChildren(
                    h("div", { class: "muted end-note", text: "今天这组已经全部聊完了。" }),
                    h("a", { class: "chip wx-primary-btn", text: "去玩一轮", attrs: { href: "#/game" } }),
                  );
                  actions.querySelector("a")?.focus();
                  return;
                }
                note.remove();
                const next = msgs[st.chat.idx]!;
                current = message(ctx, next, false, contextOf(next.w), true);
                msgsWrap.append(current);
                paintComposer(true);
              },
            },
          }),
        );
      }
      actions.append(h("a", { class: "chip quiet", text: "去阅读", attrs: { href: "#/read" } }));
      // 微输出：选一个今天聊过的词，邀请用户随便造一个短句/短语（完全可选，零压力）
      const recentAnswered = msgs.slice(0, st.chat.idx);
      const challengeMsg = recentAnswered[recentAnswered.length - 1];
      const challengeWord = challengeMsg ? ctx.words.find((w) => w.w === challengeMsg.w) : undefined;
      if (challengeWord) {
        actions.append(
          h("button", {
            class: "chip quiet",
            text: `用 ${challengeWord.w} 造个短句`,
            attrs: { type: "button" },
            on: {
              click: () => {
                activeChallengeWord = challengeWord;
                const info = getWordInfo(challengeWord.w, ctx.lookup, ctx.details, challengeWord.zh);
                const hintPhrase = info.phrases[0]?.[0];
                msgsWrap.append(
                  noteRow(
                    true,
                    h(
                      "div",
                      { class: "wx-sentence-challenge" },
                      h("p", {
                        text: `随便写一句包含「${challengeWord.w}」的英文短句发给我${hintPhrase ? `（也可以试试搭配 ${hintPhrase}）` : ""}，长短不限。`,
                      }),
                    ),
                  ),
                );
                input.placeholder = `用 ${challengeWord.w} 写一句英文发给 Lena…`;
                input.focus();
                scrollBottom();
              },
            },
          }),
        );
      }
      const due = dueCount(ctx);
      if (due > 0) {
        actions.append(h("a", { class: "chip quiet review-link", text: `去复习 · ${due} 个到期`, attrs: { href: "#/review" } }));
      }
      if (moveFocus) note.focus({ preventScroll: true });
    }
    scrollBottom();
  }

  // 微信底部输入栏：左盲听开关 + 真实输入框 + 右发送键
  const canSpeak = ctx.state.settings.sound && typeof speechSynthesis !== "undefined";
  const blindBtn = h("button", {
    class: "wx-tool-btn",
    text: "盲听",
    attrs: {
      type: "button",
      "aria-pressed": String(Boolean(ctx.state.settings.blindChat)),
      "aria-label": "切换盲听气泡模式（先听英文再点开看原文）",
      title: "盲听模式：新词先播音，点气泡揭晓英文",
    },
    on: {
      click: () => {
        ctx.state.settings.blindChat = !ctx.state.settings.blindChat;
        ctx.save();
        blindBtn.setAttribute("aria-pressed", String(Boolean(ctx.state.settings.blindChat)));
        msgsWrap.append(
          noteRow(
            true,
            ctx.state.settings.blindChat
              ? "已开启盲听气泡：下一题起我会先读英文，点气泡即可揭晓原文。"
              : "已关闭盲听气泡，恢复直接显示英文。",
          ),
        );
        scrollBottom();
      },
    },
  });
  if (!canSpeak) blindBtn.hidden = true;

  const input = h("input", {
    class: "wx-input",
    attrs: {
      type: "text",
      maxlength: "200",
      placeholder: "输入英文词/短语问 Lena…",
      "aria-label": "给 Lena 发消息或查词",
      enterkeyhint: "send",
      autocomplete: "off",
    },
  });

  const sendBtn = h("button", {
    class: "wx-send-btn",
    text: "发送",
    attrs: { type: "submit", disabled: "" },
  });

  const syncSendState = () => {
    sendBtn.disabled = input.value.trim().length === 0;
  };
  input.addEventListener("input", syncSendState);
  input.addEventListener("keydown", (event) => {
    if (event.key === "Enter" && !event.isComposing && input.value.trim().length === 0 && activeContinueHandler) {
      event.preventDefault();
      activeContinueHandler();
    }
  });

  const inputForm = h(
    "form",
    {
      class: "wx-input-bar",
      on: {
        submit: (event) => {
          event.preventDefault();
          const raw = input.value.trim();
          if (!raw) {
            if (activeContinueHandler) activeContinueHandler();
            return;
          }
          input.value = "";
          syncSendState();

          // 0. 若正在微造句挑战，本地校验目标词（含连字符/词形）命中并给温和正反馈；未命中则自动退出以免劫持后续查短语
          if (activeChallengeWord && /[A-Za-z]/.test(raw) && raw.includes(" ")) {
            const target = activeChallengeWord;
            const tokens = raw.toLowerCase().match(/[a-z]+(?:[-'][a-z]+)*/g) ?? [];
            const forms = new Set<string>([target.w.toLowerCase(), ...(target.forms ?? []).map((f) => f.toLowerCase())]);
            const hit = tokens.some(
              (tok) => forms.has(tok) || (Object.hasOwn(ctx.forms, tok) && ctx.forms[tok]?.toLowerCase() === target.w.toLowerCase()),
            );
            msgsWrap.append(meRow(raw, true));
            flashTyping();
            activeChallengeWord = null;
            input.placeholder = "输入英文词/短语问 Lena…";
            if (hit) {
              msgsWrap.append(noteRow(true, `很自然！成功把「${target.w}」用进句子里了，这种随手造句最容易形成长期记忆。`));
            } else {
              msgsWrap.append(noteRow(true, `句子不错，不过还没看到「${target.w}」（或它的词形变化）。如需再试可点上方造句按钮，现在也可以直接发词或短语查义。`));
            }
            scrollBottom();
            return;
          }

          // 1. 若输入与当前题选项精确匹配，或唯一子串命中，直接当作回复作答；命中多个选项时提醒避免误判
          const activeMsg = activeCurrentMsg ?? msgs[st.chat.idx];
          if (activeAnswerHandler && activeMsg) {
            const exactIdx = activeMsg.opts.findIndex((opt) => opt.trim() === raw);
            if (exactIdx >= 0) {
              activeAnswerHandler(exactIdx);
              return;
            }
            if (raw.length >= 2) {
              const matchedIndices = activeMsg.opts
                .map((opt, idx) => (opt.includes(raw) ? idx : -1))
                .filter((idx) => idx >= 0);
              if (matchedIndices.length === 1) {
                activeAnswerHandler(matchedIndices[0]!);
                return;
              }
              if (matchedIndices.length > 1) {
                msgsWrap.append(meRow(raw, true));
                msgsWrap.append(noteRow(true, `有 ${matchedIndices.length} 个选项都包含「${raw}」，可以打全一点，或直接点上方选项作答。`));
                scrollBottom();
                return;
              }
            }
          }

          // 2. 发出“我”的微信绿色气泡
          msgsWrap.append(meRow(raw, true));
          flashTyping();

          // 3. 寒暄回应或查词/短语回复
          const talk = smallTalkReply(raw);
          if (talk) {
            msgsWrap.append(noteRow(true, talk));
          } else if (/^[A-Za-z][A-Za-z'\s?!.,-]*$/.test(raw)) {
            msgsWrap.append(
              lookupReplyRow(ctx, raw, storyExamples, () => {
                syncHeader();
                // 如果原本今天已经聊完，加词后立刻把刚加的词推出来聊
                if (!activeAnswerHandler && st.chat.idx < st.chat.msgs.length) {
                  const next = st.chat.msgs[st.chat.idx]!;
                  current = message(ctx, next, false, contextOf(next.w), true);
                  msgsWrap.append(current);
                  paintComposer(false);
                }
              }),
            );
          } else {
            msgsWrap.append(noteRow(true, "发一个英文单词或常见短语给我，我立刻告诉你音标、意思和搭配；想继续刷词点下面按钮就行。"));
          }
          scrollBottom();
        },
      },
    },
    blindBtn,
    input,
    sendBtn,
  );

  composer.append(quickShelf, inputForm);
  paintComposer(false);

  window.addEventListener(
    "keydown",
    (e) => {
      if (e.ctrlKey || e.metaKey || e.altKey) return;
      if (document.querySelector("dialog[open]")) return;
      const tag = (e.target as HTMLElement | null)?.tagName;
      if (tag === "INPUT" || tag === "TEXTAREA" || tag === "SELECT") return;
      if ((tag === "BUTTON" || tag === "A" || tag === "SUMMARY") && (e.key === " " || e.key === "Enter")) return;
      if (activeAnswerHandler && ["1", "2", "3", "4"].includes(e.key)) {
        const idxPick = Number(e.key) - 1;
        const buttons = quickShelf.querySelectorAll<HTMLButtonElement>(".choice");
        if (buttons[idxPick]) {
          e.preventDefault();
          buttons[idxPick]!.click();
        }
      } else if (!activeAnswerHandler && activeContinueHandler && e.key === " ") {
        e.preventDefault();
        activeContinueHandler();
      }
    },
    { signal: ac.signal },
  );

  const body = h("div", { class: "chat-body" }, flow, composer);
  const root = shell({
    title: "Lena",
    eyebrow: statusSummary(),
    avatar: portrait(),
    action: progressPill,
    body,
    tab: "chat",
    flush: true,
    due: dueCount(ctx),
  });
  root.classList.add("chat-shell");
  statusEl = root.querySelector<HTMLElement>(".appbar .shell-subtitle");
  syncHeader();

  window.addEventListener(
    "route:before",
    () => {
      window.clearTimeout(typingTimer);
      ac.abort();
    },
    { once: true },
  );

  return root;
}
