import type { Ctx } from "../app";
import { bookPath, readBookCampaign, writeBookCampaign, type BookCampaign, type JournalResult } from "../core/book-campaign";
import type { BookStory } from "../core/book-story-types";
import { JOURNAL_PAGE_SIZE, journalContext, journalEntries, journalExample, journalPage, routeVocabulary, submitJournalAnswer } from "../core/campaign-journal";
import { h } from "../core/dom";
import { isTouched, STAGE_LABEL, stageOf } from "../core/progress";
import { dueCount, recordWordOutcome } from "../core/review";
import { SENTENCE_SOURCE_LABEL, type Word } from "../core/types";
import { getWordInfo } from "../core/word-details";
import { activeBookId, BOOK_LABELS } from "../core/wordbooks";
import { updateReviewBadge } from "./shell";

export function renderCampaignJournal(ctx: Ctx, story: BookStory, selectedWord?: string): HTMLElement {
  const initial = readBookCampaign();
  const book = activeBookId(ctx.state);
  const path = bookPath(initial, book);
  const chapters = routeVocabulary(story, path, ctx.words, ctx.forms, ctx.lookup);
  const current = chapters[path.length]!;
  let chapter = current;
  let chapterWords = chapter.entries.map(entry => entry.word);
  let vocabulary = new Map(chapter.entries.map(entry => [entry.word.id, entry]));
  const actionLog = h("ol", { class: "campaign-log" });
  path.forEach((choice, index) => {
    const selected = chapters[index]!.scene.choices[choice]!;
    actionLog.append(h("li", {}, h("strong", { text: selected.label[0], attrs: { lang: "en" } }),
      initial.translation ? h("span", { text: selected.label[1] }) : null));
  });
  const field = h("input", {
    attrs: { type: "search", id: "campaign-word-search", placeholder: "输入英文或词义", enterkeyhint: "search" },
  });
  const count = h("p", { class: "campaign-meta", attrs: { role: "status" } });
  const stats = h("p", { class: "campaign-meta", attrs: { role: "status" } });
  const entries = h("ul", { class: "campaign-word-list", attrs: { "aria-label": "词目" } });
  const pageLabel = h("span", { class: "campaign-meta", attrs: { "aria-live": "polite" } });
  const empty = h("p", { class: "campaign-meta" });
  const exercise = h("section", { class: "campaign-exercise", attrs: { "aria-label": "词目练习", hidden: "" } });
  const study = h("section", { class: "campaign-vocab" });
  let chapterOnly = true;
  let results: readonly Word[] = chapterWords;
  let records = new Map<string, JournalResult>(initial.journal.map(row => [row[0], row]));
  let page = 0;

  function indexRecords(progress: BookCampaign): void {
    records = new Map(progress.journal.map(row => [row[0], row]));
  }

  function updateStats(): void {
    let attempted = 0;
    let solved = 0;
    for (const word of ctx.words) {
      const record = records.get(word.id);
      if (record) attempted++;
      if (record?.[2]) solved++;
    }
    stats.textContent = `${ctx.words.length} 个词 · 已答 ${attempted} · 答对过 ${solved}`;
  }

  function nextWord(after?: Word): Word | undefined {
    const remaining = (word: Word) => word.id !== after?.id && !records.get(word.id)?.[2];
    return results.find(remaining);
  }

  const first = h("button", {
    class: "chip", text: "练一个未答对的词", attrs: { type: "button" },
    on: { click: () => { const word = nextWord(); if (word) openWord(word); } },
  });
  const prev = h("button", {
    class: "chip quiet", text: "上一页", attrs: { type: "button" },
    on: { click: () => { page--; paintPage(); if (prev.disabled) next.focus(); } },
  });
  const next = h("button", {
    class: "chip quiet", text: "下一页", attrs: { type: "button" },
    on: { click: () => { page++; paintPage(); if (next.disabled) prev.focus(); } },
  });
  const pagination = h("div", { class: "campaign-pagination" }, prev, pageLabel, next);

  function paintPage(): void {
    const { total, entries: visible } = journalPage(results, page);
    pageLabel.textContent = `${page + 1} / ${total}`;
    pagination.hidden = total < 2;
    prev.disabled = page === 0;
    next.disabled = page + 1 >= total;
    empty.hidden = results.length > 0;
    empty.textContent = field.value.trim() ? "没有找到这个词，试试词的一部分或清空搜索。"
      : chapterOnly && ctx.words.length ? "本章没有分配词目。" : "当前词书没有词目。";
    count.textContent = field.value.trim() ? `整册找到 ${results.length} 个词` : "";
    switchScope.hidden = !!field.value.trim();
    first.disabled = !nextWord();
    first.textContent = chapterOnly && !field.value.trim() ? "练一个本章词" : "练一个未答对的词";
    entries.replaceChildren(...visible.map(word => {
      const tried = records.get(word.id);
      const srs = Object.hasOwn(ctx.state.words, word.w) ? ctx.state.words[word.w] : undefined;
      const status = tried?.[2] ? "答对过" : tried ? "已答" : isTouched(srs) ? STAGE_LABEL[stageOf(srs)] : "待练";
      const assignment = vocabulary.get(word.id);
      const label = assignment ? `${assignment.english ? "本章原句" : "本章补充词汇"} · ${status}` : status;
      return h("li", {}, h("button", {
        class: "campaign-word", attrs: { type: "button" }, on: { click: () => openWord(word) },
      }, h("strong", { text: word.w, attrs: { lang: "en" } }), h("span", { class: "campaign-meta", text: label })));
    }));
  }

  function closeWord(word: Word): void {
    exercise.replaceChildren();
    exercise.hidden = true;
    study.hidden = false;
    paintPage();
    const index = results.indexOf(word) - page * JOURNAL_PAGE_SIZE;
    const row = index >= 0 && index < JOURNAL_PAGE_SIZE ? entries.children[index]?.querySelector("button") : undefined;
    (row ?? field).focus();
  }

  function openWord(word: Word): void {
    study.hidden = true;
    exercise.hidden = false;
    const original = vocabulary.get(word.id)?.english;
    const [english, chinese, source] = original ? [original, undefined, undefined] as const : journalExample(word, ctx.sentences) ?? [];
    const provenance = original ? "本章原句" : english ? (source ? SENTENCE_SOURCE_LABEL[source] : "语料例句") : "词书释义";
    const context = english ? journalContext(english, word, ctx.forms, ctx.lookup) : undefined;
    const heading = h("h2", { text: context ? "语境拼写" : "词义拼写", attrs: { tabindex: "-1" } });
    const input = h("input", {
      attrs: { id: "campaign-answer", placeholder: "输入英文词目", spellcheck: "false", autocomplete: "off", autocapitalize: "none", enterkeyhint: "done", lang: "en" },
    });
    const status = h("p", { class: "campaign-meta", attrs: { role: "status" } });
    const back = h("button", {
      class: "chip quiet", text: "返回词目", attrs: { type: "button" }, on: { click: () => closeWord(word) },
    });
    const response = h("div");
    const form = h("form", { class: "campaign-answer" });
    const reveal = h("button", {
      class: "chip quiet", text: "看词卡", attrs: { type: "button" },
      on: { click: () => showAnswer(undefined) },
    });

    function showAnswer(correct: boolean | undefined, saved = true): void {
      form.hidden = true;
      const wordHeading = h("h3", { text: word.w, attrs: { lang: "en", tabindex: "-1" } });
      const forthcoming = nextWord(word);
      const info = getWordInfo(word.w, ctx.lookup, ctx.details, word.zh);
      const canSpeak = ctx.state.settings.sound && typeof speechSynthesis !== "undefined";
      status.textContent = correct === undefined ? "词卡 · 未计入复习" : correct ? "答对了" : "可以对照词卡再练一次";
      if (!saved) status.textContent += " · 任务簿暂存于本次会话";
      response.replaceChildren(h("div", { class: "stack" },
        h("div", { class: "row" },
          wordHeading,
          word.ph ? h("span", { class: "word-ph", text: `/${word.ph}/` }) : null,
          canSpeak
            ? h("button", {
                class: "chip quiet",
                text: "发音",
                attrs: { type: "button" },
                on: {
                  click: () => {
                    const u = new SpeechSynthesisUtterance(word.w);
                    u.lang = "en-US";
                    speechSynthesis.cancel();
                    speechSynthesis.speak(u);
                  },
                },
              })
            : null,
        ),
        info.senses.length
          ? h("div", { class: "stack" }, ...info.senses.slice(0, 3).map(([p, z]) => h("p", { class: "campaign-meta", text: p ? `${p} ${z}` : z })))
          : null,
        info.phrases.length
          ? h("p", { class: "campaign-meta", text: `常见搭配：${info.phrases.slice(0, 3).map(([p, z]) => `${p}（${z}）`).join(" · ")}` })
          : null,
        english ? h("figure", { class: "campaign-example" },
          h("blockquote", {}, h("p", { text: english, attrs: { lang: "en" } }), chinese ? h("p", { text: chinese }) : null),
          h("figcaption", { class: "campaign-meta", text: provenance }),
        ) : null,
        h("div", { class: "campaign-links" }, h("button", {
          class: "chip quiet", text: "再拼一次", attrs: { type: "button" }, on: { click: () => openWord(word) },
        }), forthcoming ? h("button", {
          class: "chip", text: "练下一个词", attrs: { type: "button" }, on: { click: () => openWord(forthcoming) },
        }) : null),
      ));
      wordHeading.focus();
    }

    form.append(h("p", { class: "campaign-meta", text: context ? provenance : "词书释义" }));
    if (context) form.append(h("p", { class: "campaign-clue", text: context, attrs: { lang: "en" } }));
    form.append(
      h("label", { class: "campaign-field-label", text: "英文词目原形", attrs: { for: input.id } }), input,
      h("div", { class: "campaign-links" }, h("button", { class: "chip", text: "提交答案", attrs: { type: "submit" } }), reveal),
    );
    form.addEventListener("submit", event => {
      event.preventDefault();
      if (form.hidden) return;
      const wordStates = ctx.state.words;
      const current = Object.hasOwn(wordStates, word.w) ? wordStates[word.w] : undefined;
      const result = submitJournalAnswer(readBookCampaign(), word, input.value, current, Date.now());
      if (!result) {
        status.textContent = "先输入英文拼写，或打开词卡查看。";
        input.focus();
        return;
      }
      const saved = writeBookCampaign(result.progress);
      // 走统一 recordWordOutcome：同步提前巩固防刷盒保护、来访足迹、待答队列清理与落盘
      recordWordOutcome(ctx, word.w, result.correct, Date.now());
      updateReviewBadge(dueCount(ctx));
      indexRecords(result.progress);
      updateStats();
      showAnswer(result.correct, saved);
    });
    const definition = [word.pos, word.zh].filter(Boolean).join(" ");
    exercise.replaceChildren(back, heading,
      h("p", { class: "campaign-definition", text: definition }), form, status, response,
    );
    heading.focus();
  }

  const switchScope = h("button", { class: "chip quiet", text: "查看整册", attrs: { type: "button" }, on: { click: () => {
    chapterOnly = !chapterOnly;
    switchScope.textContent = chapterOnly ? "查看整册" : "只看本章";
    filterWords();
  } } });
  function filterWords(): void {
    results = journalEntries(chapterOnly && !field.value.trim() ? chapterWords : ctx.words, field.value);
    page = 0;
    paintPage();
  }
  field.addEventListener("input", filterWords);
  const summary = h("p", { class: "campaign-meta", text: chapterSummary() });
  function chapterSummary(): string {
    return `正文词汇 ${chapter.sceneCount} · 补充词汇 ${chapter.entries.length - chapter.sceneCount}`;
  }
  const chapterPicker = h("select", { attrs: { id: "campaign-practice-chapter" }, on: { change: () => {
    chapter = chapters[Number(chapterPicker.value)]!;
    chapterWords = chapter.entries.map(entry => entry.word);
    vocabulary = new Map(chapter.entries.map(entry => [entry.word.id, entry]));
    summary.textContent = chapterSummary();
    chapterOnly = true;
    switchScope.textContent = "查看整册";
    field.value = "";
    filterWords();
  } } }, ...chapters.map(({ scene }, index) => h("option", {
    text: `第 ${index + 1} 章 · ${scene.title[1]}${index === path.length ? "（当前）" : ""}`,
    attrs: { value: String(index) },
  })));
  chapterPicker.value = String(path.length);
  study.append(h("label", { class: "campaign-field-label", text: "练习章节", attrs: { for: chapterPicker.id } }), chapterPicker, summary,
    h("div", { class: "campaign-links" }, first, switchScope),
    h("label", { class: "campaign-field-label", text: "查找整册词目", attrs: { for: field.id } }), field, count, empty, entries, pagination,
  );
  updateStats();
  paintPage();
  const selected = selectedWord ? ctx.words.find(word => word.w === selectedWord || word.id === selectedWord) : undefined;
  if (selected) queueMicrotask(() => { if (exercise.isConnected) openWord(selected); });
  return h("article", { class: "campaign-sheet campaign-journal" },
    h("details", { class: "campaign-history" },
      h("summary", { text: "主线行动记录" }),
      h("p", {}, `第 ${path.length + 1} 章 · `, h("span", { text: current.scene.title[0], attrs: { lang: "en" } })),
      path.length ? actionLog : h("p", { text: "你还没有在这册故事中做出选择。" }),
      h("a", { text: current.scene.choices.length ? "继续主线" : "回到结局", attrs: { href: "#/story" } }),
    ),
    h("header", { class: "campaign-journal-header" }, h("h2", { text: `词汇练习 · ${BOOK_LABELS[book]}` }), stats),
    study, exercise,
  );
}
