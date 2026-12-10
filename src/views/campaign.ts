import type { Ctx } from "../app";
import { annotate, normalizeForm, resolveWord } from "../core/annotate";
import { chapterVocabulary } from "../core/campaign-journal";
import { advanceBook, bookPath, readBookCampaign, rewindBook, sameBookPath, writeBookCampaign, type BookCampaign, type BookPath } from "../core/book-campaign";
import { bookScene } from "../core/book-story";
import type { BookStory } from "../core/book-story-types";
import { h } from "../core/dom";
import { dueCount } from "../core/review";
import { activeBookId, isBookId, type BookId } from "../core/wordbooks";
import { render as renderRoute } from "../router";
import { chapterArt } from "./campaign-art";
import { renderCampaignJournal } from "./campaign-journal";
import { shell } from "./shell";
import "./campaign.css";

function translation<K extends "span" | "p">(tag: K, text: string): HTMLElementTagNameMap[K] {
  return h(tag, { class: "campaign-translation", text, attrs: { lang: "zh-CN" } });
}

const comparisonStages = [{ depth: 1, label: "任务" }, { depth: 2, label: "行动方式" }, { depth: 4, label: "最终决定" }];

function choiceAt(story: BookStory, path: BookPath, depth: number) {
  return bookScene(story, path.slice(0, depth)).choices[path[depth]];
}

function routeComparison(story: BookStory, path: BookPath, completed: readonly BookPath[]): HTMLDetailsElement {
  const others = completed.filter(saved => !sameBookPath(saved, path)).reverse();
  const body = h("div", { class: "campaign-comparison-body" });
  if (!others.length) {
    body.append(h("p", { class: "campaign-meta", text: "回档换一个选择，再读完一条路线，就能在这里对照。" }));
  } else {
    const selector = h("select", { attrs: { "aria-label": "选择一条已读路线" } }, ...others.map((saved, index) => h("option", {
      text: comparisonStages.map(({ depth }) => choiceAt(story, saved, depth).label[1]).join(" / "),
      attrs: { value: String(index) },
    })));
    const columns = h("div", { class: "campaign-comparison-columns" });
    const changed = h("p", { class: "campaign-meta", attrs: { role: "status" } });
    function paint(): void {
      const other = others[Number(selector.value)];
      const differences = comparisonStages.filter(({ depth }) => choiceAt(story, path, depth).label[0] !== choiceAt(story, other, depth).label[0]);
      changed.textContent = `不同的选择 · ${differences.map(({ label }) => label).join("、")}`;
      columns.replaceChildren(...[path, other].map((route, index) => {
        const outcome = story.missions[route[1]].approaches[route[2]].outcomes[route[4]];
        return h("section", { class: "campaign-comparison-route" },
          h("h3", { text: index ? "对照路线" : "当前路线" }),
          h("dl", {}, ...differences.flatMap(({ depth, label }) => {
            const choice = choiceAt(story, route, depth);
            return [h("dt", { text: label }), h("dd", {}, h("span", { text: choice.label[0], attrs: { lang: "en" } }), translation("span", choice.label[1]))];
          })),
          h("p", { class: "campaign-meta", text: "结局片段" }),
          ...outcome.map(([en, zh]) => h("div", {}, h("p", { text: en, attrs: { lang: "en" } }), translation("p", zh))),
        );
      }));
    }
    selector.addEventListener("change", paint);
    body.append(selector, changed, columns);
    paint();
  }
  return h("details", { class: "campaign-comparison" }, h("summary", { text: "路线对照" }), body);
}

function renderNovel(ctx: Ctx, book: BookId, story: BookStory): HTMLElement {
  const body = h("article", { class: "campaign-sheet campaign-novel" });
  let snapshot = readBookCampaign();
  const books = h("select", { attrs: { "aria-label": "全局学习词书", "aria-describedby": "campaign-book-help" } }, ...ctx.books.map(({ id, label }) =>
    h("option", { text: label, attrs: { value: id, ...(id === book ? { selected: "" } : {}) } })));
  books.addEventListener("change", () => {
    if (!isBookId(books.value)) return;
    ctx.selectBook(books.value);
    renderRoute();
    document.querySelector<HTMLSelectElement>(".campaign-toolbar select")?.focus();
  });

  const translate = h("button", { class: "chip quiet", text: "中文对照", attrs: { type: "button" }, on: {
    click: () => {
      const current = readBookCampaign();
      const next = { ...current, translation: !current.translation };
      persist(next);
      syncTranslation();
    },
  } });
  const status = h("p", { class: "campaign-save-status", attrs: { role: "status" } });

  function persist(next: BookCampaign): void {
    snapshot = next;
    status.textContent = writeBookCampaign(next) ? "" : "浏览器暂时无法保存剧情。当前进度会保留到页面关闭。";
  }

  function syncTranslation(): void {
    body.dataset.translation = String(snapshot.translation);
    translate.setAttribute("aria-pressed", String(snapshot.translation));
  }

  const storyPage = h("div", { class: "campaign-story-page" });
  const readingEvents = new AbortController();
  let readingKey: string | undefined;
  let positioned = false;

  function saveReadingPosition(): void {
    if (!positioned || !readingKey) return;
    const position = Math.round(window.scrollY);
    if ((ctx.state.reads[readingKey] ?? 0) === position) return;
    ctx.state.reads[readingKey] = position;
    ctx.save();
  }

  window.addEventListener("route:before", () => {
    saveReadingPosition();
    readingEvents.abort();
  }, { once: true, signal: readingEvents.signal });
  window.addEventListener("pagehide", saveReadingPosition, { signal: readingEvents.signal });
  body.append(h("div", { class: "campaign-toolbar" }, books, translate),
    h("p", { class: "campaign-meta", text: "更换词书也会切换词汇练习、游戏和复习的词汇范围。", attrs: { id: "campaign-book-help" } }), status, storyPage);

  function render(focus: boolean): void {
    const path = bookPath(snapshot, book);
    const key = `story:${book}:${path.join(".")}`;
    positioned = false;
    readingKey = key;
    const scene = bookScene(story, path);
    const chapters = chapterVocabulary(scene.text, ctx.words, ctx.forms, ctx.lookup);
    const card = h("dialog", { class: "campaign-word-card", attrs: { "aria-labelledby": "chapter-word-title" } });
    const input = h("input", { attrs: { type: "search", lang: "en", autocapitalize: "off", spellcheck: "false", placeholder: "输入英文单词", "aria-label": "输入要查询的单词" } });
    const lookupForm = h("form", { class: "campaign-lookup", on: { submit: event => {
      event.preventDefault();
      const word = input.value.trim();
      if (word) openWord(resolveWord(word, ctx.forms, ctx.lookup) ?? normalizeForm(word), word);
    } } }, input, h("button", { class: "chip quiet", text: "查词", attrs: { type: "submit" } }));

    function openWord(word: string, surface: string): void {
      const entry = Object.hasOwn(ctx.lookup, word) ? ctx.lookup[word] : undefined;
      const example = chapters.get(word);
      const close = h("button", { class: "chip quiet", text: "关闭", attrs: { type: "button", autofocus: "" }, on: { click: () => card.close() } });
      card.replaceChildren(
        h("h3", { text: word, attrs: { id: "chapter-word-title", lang: "en" } }),
        ...(surface.toLowerCase() !== word.toLowerCase() ? [h("p", { class: "campaign-meta", text: `正文词形：${surface}` })] : []),
        h("p", { text: entry ? [entry.pos, entry.zh].filter(Boolean).join(" ") : "词典暂未收录这个词。" }),
        ...(entry?.ph ? [h("p", { class: "campaign-meta", text: `/${entry.ph}/` })] : []),
        ...(example ? [h("p", { class: "campaign-clue", text: example.english, attrs: { lang: "en" } })] : []),
        h("div", { class: "campaign-links" }, close, example ? h("a", { text: "用本章原句练习", attrs: { href: `#/story/journal?${new URLSearchParams({ word })}` } }) : null),
      );
      card.showModal();
    }

    const markedWords = new Set<string>();
    const prose: HTMLElement[] = scene.text.map(([en, zh]) => h("div", { class: "campaign-passage" },
      h("p", { attrs: { lang: "en" } }, ...annotate(en, ctx.forms, ctx.lookup, ctx.targets).map(token => {
        const word = token.word;
        if (!word) return token.text;
        const inChapter = chapters.has(word) && !markedWords.has(word);
        if (inChapter) markedWords.add(word);
        return h("span", { class: inChapter ? "campaign-word-hit" : "campaign-word-lookup", text: token.text,
          attrs: inChapter ? { role: "button", tabindex: "0", "aria-label": `${token.text}，查看释义` } : {},
          on: { click: () => openWord(word, token.text), keydown: event => {
            if (inChapter && event instanceof KeyboardEvent && (event.key === "Enter" || event.key === " ")) {
              event.preventDefault();
              openWord(word, token.text);
            }
          } } });
      })), translation("p", zh)));
    const heading = h("h2", { text: scene.title[0], attrs: { lang: "en", tabindex: "-1" } });
    const choices = h("div", { class: "campaign-options" }, ...scene.choices.map((choice, index) =>
      h("button", { class: "campaign-choice", attrs: { type: "button" }, on: {
        click: () => change(path, current => advanceBook(current, book, index)),
      } }, h("strong", { text: choice.label[0], attrs: { lang: "en" } }), translation("span", choice.label[1]),
      h("small", { class: "campaign-consequence", text: choice.consequence[0], attrs: { lang: "en" } }),
      translation("span", choice.consequence[1]))));
    const previous = comparisonStages.some(({ depth }) => depth === path.length - 1) ? choiceAt(story, path, path.length - 1) : undefined;
    const art = chapterArt(book, path);
    const artwork = art.cover ? h("img", {
      class: "campaign-scene-art", attrs: { src: `${import.meta.env.BASE_URL}art/story/${art.cover.file}`, alt: art.cover.description, decoding: "async" },
    }) : null;
    const paragraphCount = prose.length;
    art.scenes.forEach(({ file, description }, index) => {
      const position = Math.floor(paragraphCount * (index + 1) / (art.scenes.length + 1));
      prose.splice(position + index, 0, h("figure", { class: "campaign-inline-art" }, h("img", {
        attrs: { src: `${import.meta.env.BASE_URL}art/story/${file}`, alt: description, loading: "lazy", decoding: "async" },
      })));
    });
    const checkpoints = path.length || snapshot.books[book]?.forks.length ? rewindMenu(path) : null;
    const endingRewind = checkpoints && !scene.choices.length ? h("button", {
      class: "chip quiet", text: "回档重选", attrs: { type: "button" }, on: { click: () => {
        checkpoints.open = true;
        checkpoints.querySelector("summary")?.focus();
      } },
    }) : null;

    storyPage.replaceChildren(
      ...(checkpoints ? [checkpoints] : []),
      h("header", { class: "campaign-scene-header" },
        h("p", { class: "campaign-act" }, h("span", { text: story.title[0], attrs: { lang: "en" } }), ` · 第 ${path.length + 1} 章`),
        heading, translation("p", scene.title[1]), artwork,
      ),
      ...(previous ? [h("aside", { class: "campaign-previous-choice", attrs: { "aria-label": "上一章的选择" } },
        h("p", { class: "campaign-meta", text: "刚才的选择" }),
        h("strong", { text: previous.label[0], attrs: { lang: "en" } }), translation("p", previous.label[1]),
        h("p", { text: previous.consequence[0], attrs: { lang: "en" } }), translation("p", previous.consequence[1]),
      )] : []),
      ...(scene.choices.length ? [] : [routeComparison(story, path, snapshot.books[book]?.completed ?? [])]),
      lookupForm,
      ...(scene.choices.length ? [h("button", {
        class: "chip quiet", text: "跳到本章选择", attrs: { type: "button" },
        on: { click: () => choices.querySelector("button")?.focus() },
      })] : []),
      h("div", { class: "campaign-prose" }, ...prose),
      card,
      scene.choices.length ? choices : h("p", { class: "campaign-close", text: "本路线完" }),
      h("footer", { class: "campaign-links" }, endingRewind,
        h("a", { text: "练本章词汇", attrs: { href: "#/story/journal" } }),
        art.cover || art.scenes.length ? h("a", { text: "美术署名", attrs: { href: `${import.meta.env.BASE_URL}art/story/CREDITS.md` } }) : null,
      ),
    );
    syncTranslation();
    if (focus) heading.focus({ preventScroll: true });
    requestAnimationFrame(() => {
      if (!storyPage.isConnected || readingKey !== key) return;
      window.scrollTo(0, ctx.state.reads[key] ?? 0);
      positioned = true;
    });
  }

  function change(expected: BookPath, update: (current: BookCampaign) => BookCampaign): void {
    saveReadingPosition();
    const current = readBookCampaign();
    snapshot = current;
    if (sameBookPath(expected, bookPath(current, book))) {
      const next = update(current);
      if (next !== current) persist(next);
    }
    render(true);
  }

  function rewindMenu(path: BookPath): HTMLDetailsElement {
    const points = [[], ...(snapshot.books[book]?.forks ?? [])];
    const list = h("ul", { class: "campaign-checkpoints" });
    for (const point of points) {
      if (sameBookPath(point, path)) continue;
      const scene = bookScene(story, point);
      const trail = point.flatMap((choice, at) => at === 1 || at === 2
        ? [bookScene(story, point.slice(0, at)).choices[choice]!.label] : []);
      const label = point.length ? `回到第 ${point.length + 1} 章` : "从第一章重读";
      list.append(h("li", {}, h("button", { class: "campaign-choice", attrs: { type: "button" }, on: {
        click: () => change(path, current => rewindBook(current, book, point)),
      } }, h("strong", { text: label }), h("small", { class: "campaign-consequence", text: scene.title[0], attrs: { lang: "en" } }),
      translation("span", scene.title[1]),
      trail.length ? h("small", { class: "campaign-consequence", text: trail.map(([en]) => en).join(" / "), attrs: { lang: "en" } }) : null,
      trail.length ? translation("span", trail.map(([, zh]) => zh).join(" / ")) : null)));
    }
    return h("details", { class: "campaign-rewind" }, h("summary", { text: "回档" }), list);
  }

  render(false);
  return body;
}

export function renderCampaign(ctx: Ctx, story: BookStory, param?: string): HTMLElement {
  const [view, query = ""] = (param ?? "").split("?", 2);
  const journal = view === "journal";
  const selectedWord = new URLSearchParams(query).get("word") ?? undefined;
  const book = activeBookId(ctx.state);
  return shell({
    title: journal ? "任务簿" : story.title[1],
    action: h("a", { class: "chip quiet", text: journal ? "返回主线" : "任务簿", attrs: { href: journal ? "#/story" : "#/story/journal" } }),
    tab: "story", localHref: journal ? "#/story/journal" : undefined,
    due: dueCount(ctx),
    body: journal ? renderCampaignJournal(ctx, story, selectedWord) : renderNovel(ctx, book, story),
  });
}
