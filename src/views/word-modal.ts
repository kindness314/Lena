import type { Ctx } from "../app";
import { resolveWord } from "../core/annotate";
import { saveWordContext, type ContextSourceType } from "../core/contexts";
import { h } from "../core/dom";
import { isImportedArticleId } from "../core/imports";
import { describeProgress } from "../core/progress";
import { enqueueGame, enqueueInbox, enqueueWord } from "../core/session";
import { resolveWordEntry } from "../core/word-resolver";
import { isLeech } from "../core/srs";
import { SENTENCE_SOURCE_LABEL, type Word } from "../core/types";
import { getWordInfo, resolveEntryKey } from "../core/word-details";
import { highlight } from "./parts";

export interface WordModalOptions {
  word: string;
  surface?: string;
  contextEn?: string;
  contextZh?: string;
  sourceType?: ContextSourceType;
  sourceId?: string;
  sourceTitle?: string;
  opener?: HTMLElement | null;
}

function speak(text: string, localOnly = false): void {
  if (typeof speechSynthesis === "undefined") return;
  const u = new SpeechSynthesisUtterance(text);
  u.lang = "en-US";
  const voices = typeof speechSynthesis.getVoices === "function" ? speechSynthesis.getVoices() : [];
  const localEn = voices.find((v) => v.localService && /^en([-_]|$)/i.test(v.lang));
  if (localEn) {
    u.voice = localEn;
  } else if (localOnly && typeof speechSynthesis.getVoices === "function") {
    return;
  }
  speechSynthesis.cancel();
  speechSynthesis.speak(u);
}

/**
 * 全站统一的结构化词条抽屉（原生 <dialog>）：
 * 供剧情、番外、小说、资讯、口语等全部模块共用，展示分词性多义、高频可点读短语、
 * 词形变化、语料例句、学习进度，并支持一键加入今日聊天或小游戏。
 */
export function openWordModal(ctx: Ctx, opts: WordModalOptions): HTMLDialogElement {
  document.querySelectorAll<HTMLDialogElement>("dialog.word-modal[open]").forEach((d) => d.close());

  const resolvedLemma = resolveWord(opts.word, ctx.forms, ctx.lookup) ?? opts.word;
  const lookupKey = resolveEntryKey(ctx.lookup, resolvedLemma) ?? resolveEntryKey(ctx.lookup, opts.word) ?? resolvedLemma.toLowerCase();
  const entry = Object.hasOwn(ctx.lookup, lookupKey) ? ctx.lookup[lookupKey] : undefined;
  const targetWord: Word | undefined =
    ctx.words.find((w) => w.w === resolvedLemma || w.w === opts.word) ??
    ctx.words.find((w) => w.w.toLowerCase() === resolvedLemma.toLowerCase() || w.w.toLowerCase() === opts.word.toLowerCase());
  const headword = targetWord?.w ?? lookupKey;
  const ph = targetWord?.ph || entry?.ph || "";
  const info = getWordInfo(headword, ctx.lookup, ctx.details, targetWord?.zh ?? entry?.zh);
  const wordState = Object.hasOwn(ctx.state.words, headword) ? ctx.state.words[headword] : undefined;
  const canSpeak = ctx.state.settings.sound && typeof speechSynthesis !== "undefined";

  const dlg = h("dialog", {
    class: "word-modal sheet",
    attrs: { "aria-label": `${headword} 词条详情` },
  });

  const closeBtn = h("button", {
    class: "word-modal-close",
    text: "关闭",
    attrs: { type: "button" },
    on: { click: () => dlg.close() },
  });

  const isPrivateImported = Boolean(opts.sourceId && isImportedArticleId(opts.sourceId));
  const speakBtn = canSpeak
    ? h("button", {
        class: "chip quiet word-modal-speak",
        text: "发音",
        attrs: { type: "button", "aria-label": `朗读 ${headword}` },
        on: { click: () => speak(headword, isPrivateImported) },
      })
    : null;

  const header = h(
    "div",
    { class: "word-modal-head" },
    h(
      "div",
      { class: "word-modal-title-wrap" },
      h("h3", { class: "word-modal-word", text: headword, attrs: { lang: "en" } }),
      ph ? h("span", { class: "word-ph", text: `/${ph}/` }) : null,
      opts.surface && opts.surface.toLowerCase() !== headword.toLowerCase()
        ? h("span", { class: "muted tiny", text: `文中形式：${opts.surface}` })
        : null,
    ),
    h("div", { class: "word-modal-head-actions" }, speakBtn, closeBtn),
  );

  const body = h("div", { class: "word-modal-body stack" });

  // 进度与顽固词温柔提示
  const progRow = h("p", { class: "muted tiny word-modal-prog", text: describeProgress(wordState) });
  body.append(progRow);
  if (isLeech(wordState)) {
    body.append(
      h("p", {
        class: "word-modal-leech",
        text: "这个词已经多见了几回，试着先记下面一条常用搭配，比单背中文释义更容易留住。",
      }),
    );
  }

  // 分词性释义
  if (info.senses.length) {
    body.append(
      h(
        "div",
        { class: "word-modal-sec" },
        h("div", { class: "word-modal-sec-hd", text: "词性与释义" }),
        h(
          "ul",
          { class: "word-modal-senses" },
          ...info.senses.map(([pos, zh]) =>
            h(
              "li",
              {},
              pos ? h("span", { class: "word-modal-pos", text: pos, attrs: { lang: "en" } }) : null,
              h("span", { text: zh }),
            ),
          ),
        ),
      ),
    );
  } else {
    body.append(h("p", { class: "muted", text: "暂未收录该词的中文释义。" }));
  }

  // 高频短语与搭配
  if (info.phrases.length) {
    body.append(
      h(
        "div",
        { class: "word-modal-sec" },
        h("div", { class: "word-modal-sec-hd", text: "常见搭配与短语（点击朗读）" }),
        h(
          "ul",
          { class: "word-modal-phrases" },
          ...info.phrases.map(([en, zh]) =>
            h(
              "li",
              {},
              h("button", {
                class: "word-modal-phrase-btn",
                text: en,
                attrs: { type: "button", lang: "en", title: canSpeak ? `朗读 ${en}` : en },
                on: { click: () => { if (canSpeak) speak(en, isPrivateImported); } },
              }),
              h("span", { class: "muted", text: zh }),
            ),
          ),
        ),
      ),
    );
  }

  // 词形变化
  if (info.forms.length) {
    body.append(
      h(
        "div",
        { class: "word-modal-sec" },
        h("div", { class: "word-modal-sec-hd", text: "词形变化" }),
        h(
          "div",
          { class: "word-modal-forms" },
          ...info.forms.map((f) => h("span", { class: "word-modal-form-chip", text: f })),
        ),
      ),
    );
  }

  // 本文语境或真语料双语例句
  const sentKey = resolveEntryKey(ctx.sentences, headword);
  const sentPair = sentKey ? ctx.sentences[sentKey]?.[0] : undefined;
  const exEn = opts.contextEn || sentPair?.[0];
  const exZh = opts.contextZh || (!opts.contextEn ? sentPair?.[1] : undefined);
  const exSrc = !opts.contextEn && sentPair?.[2] ? SENTENCE_SOURCE_LABEL[sentPair[2]] : opts.contextEn ? "本文语境" : undefined;

  if (exEn) {
    body.append(
      h(
        "div",
        { class: "word-modal-ex" },
        h("div", { class: "word-modal-ex-en", attrs: { lang: "en" } }, ...highlight(ctx, exEn, opts.surface || headword)),
        exZh ? h("div", { class: "muted word-modal-ex-zh", text: exSrc ? `${exZh}（${exSrc}）` : exZh }) : null,
      ),
    );
  }

  // 操作按钮：统一支持一键加入今天聊天 / 小游戏
  const statusEl = h("p", { class: "muted tiny", attrs: { role: "status" } });
  const actions = h("div", { class: "row word-modal-actions" });
  const captureReadingContext = (): boolean => {
    if (!opts.contextEn || !opts.sourceType || !opts.sourceId) return false;
    return saveWordContext(headword, {
      sentence: opts.contextEn,
      surface: opts.surface,
      sourceType: opts.sourceType,
      sourceId: opts.sourceId,
      sourceTitle: opts.sourceTitle,
      addedAt: Date.now(),
    });
  };

  const resolvedForQueue: Word | null = targetWord ?? resolveWordEntry(headword, ctx.words, ctx.lookup);
  const inboxMeta = {
    source: (opts.sourceType === "feed" || opts.sourceType === "read" ? "read" : "manual") as "read" | "manual",
    ctxEn: opts.contextEn,
    ctxZh: opts.contextZh,
  };

  if (!targetWord) {
    body.append(
      h("p", {
        class: "muted tiny",
        text: "该词不在当前词书中；加入生词本后会自动安排进每日新词与全局复习。",
      }),
    );
  }

  if (resolvedForQueue) {
    const addChatBtn = h("button", {
      class: "chip",
      text: targetWord ? "加进聊天" : "加入生词本并加进聊天",
      attrs: { type: "button" },
      on: {
        click: () => {
          const ok = enqueueWord(ctx, resolvedForQueue, true, inboxMeta);
          const ctxSaved = captureReadingContext();
          addChatBtn.textContent = ok ? "已加进聊天与生词本" : "今天列表里已有";
          addChatBtn.disabled = true;
          const ctxHint = ctxSaved ? "，已记住这句原文语境用于原句填空复习" : "";
          statusEl.textContent = ok
            ? `已把 ${headword} 排进今天聊天并写入生词本（跨天不丢失）${ctxHint}。`
            : `${headword} 已经在今天的聊天列表里${ctxHint}。`;
        },
      },
    });
    const addGameBtn = h("button", {
      class: "chip quiet",
      text: "加进小游戏",
      attrs: { type: "button" },
      on: {
        click: () => {
          const ok = enqueueGame(ctx, resolvedForQueue, true, inboxMeta);
          const ctxSaved = captureReadingContext();
          addGameBtn.textContent = ok ? "已加进小游戏" : "小游戏队列里已有";
          addGameBtn.disabled = true;
          const ctxHint = ctxSaved ? "，已记住原文语境" : "";
          statusEl.textContent = ok
            ? `下一轮词汇游戏会优先考 ${headword}${ctxHint}。`
            : `${headword} 已在小游戏优先队列里${ctxHint}。`;
        },
      },
    });
    actions.append(addChatBtn, addGameBtn);
  } else if (headword) {
    const addInboxBtn = h("button", {
      class: "chip",
      text: "加入生词本",
      attrs: { type: "button" },
      on: {
        click: () => {
          const ok = enqueueInbox(ctx, headword, inboxMeta);
          const ctxSaved = captureReadingContext();
          addInboxBtn.textContent = ok ? "已加入生词本" : "已在生词本里";
          addInboxBtn.disabled = true;
          const ctxHint = ctxSaved ? "，已记住原文语境" : "";
          statusEl.textContent = ok
            ? `已把 ${headword} 收入生词本${ctxHint}。`
            : `${headword} 已在你的生词本里${ctxHint}。`;
        },
      },
    });
    actions.append(addInboxBtn);
  }

  dlg.append(header, body);
  if (actions.childElementCount) dlg.append(actions);
  dlg.append(statusEl);
  document.body.append(dlg);

  const onRoute = () => {
    if (dlg.open) dlg.close();
  };
  window.addEventListener("route:before", onRoute, { once: true });

  let backdropDown = false;
  dlg.addEventListener("pointerdown", (e) => {
    backdropDown = e.target === dlg;
  });
  dlg.addEventListener("click", (e) => {
    if (backdropDown && e.target === dlg) dlg.close();
    backdropDown = false;
  });
  dlg.addEventListener("close", () => {
    window.removeEventListener("route:before", onRoute);
    if (typeof speechSynthesis !== "undefined") speechSynthesis.cancel();
    dlg.remove();
    if (opts.opener && opts.opener.isConnected) opts.opener.focus({ preventScroll: true });
  });

  if (typeof dlg.showModal === "function") dlg.showModal();
  else dlg.setAttribute("open", "");
  closeBtn.focus({ preventScroll: true });
  return dlg;
}
