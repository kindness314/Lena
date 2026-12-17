// @vitest-environment happy-dom
import { beforeEach, describe, expect, it, vi } from "vitest";
import { addImported, getImportedList, makeCtx, removeImported, setImported } from "../src/app";
import { newBookCampaign, writeBookCampaign } from "../src/core/book-campaign";
import type { BookStory } from "../src/core/book-story-types";
import { makeMsg } from "../src/core/messages";
import { localDay } from "../src/core/random";
import { defaultState } from "../src/core/state";
import type { Article, Sentences, Word } from "../src/core/types";
import { renderCampaign } from "../src/views/campaign";
import { renderCampaignJournal } from "../src/views/campaign-journal";
import { renderChat } from "../src/views/chat";
import { renderGame } from "../src/views/game";
import { renderGoals } from "../src/views/goals";
import { renderRead } from "../src/views/read";
import { renderReview } from "../src/views/review";
import { renderSettings } from "../src/views/settings";
import { renderStory } from "../src/views/story";
import { renderWordbooks } from "../src/views/wordbooks";

const makeWord = (w: string, zh: string, freq: number): Word => ({
  id: w,
  w,
  ph: "test",
  pos: "n",
  zh,
  freq,
});

const baseWords: Word[] = [
  makeWord("harbor", "港口", 1),
  makeWord("lantern", "灯笼", 2),
  makeWord("compass", "指南针", 3),
  makeWord("anchor", "锚", 4),
];

const sampleSentences: Sentences = {
  harbor: [["The boat entered the quiet harbor.", "小船驶进了安静的港口。", "tatoeba"]],
};

const sampleArticles: Article[] = [
  {
    id: "a1",
    title: "Harbor Walk",
    source: "Test",
    url: "",
    license: "PD",
    paragraphs: ["The lantern hung near the harbor."],
    category: "文学",
    level: "轻松",
    wordCount: 6,
  },
];

function createTestCtx(book: "cet6" | "toefl" = "cet6") {
  const state = defaultState();
  state.settings.book = book;
  const books = {
    source: { url: "", sha256: "", license: "MIT" },
    books: {
      zk: ["harbor"],
      gk: ["harbor"],
      cet4: ["harbor", "lantern"],
      cet6_full: ["harbor", "lantern"],
      ielts: ["harbor", "lantern"],
      toefl: ["harbor", "lantern", "compass", "anchor"],
    },
    entries: {
      harbor: ["ˈhɑːrbər", "n", "港口", 100] as [string, string, string, number],
      lantern: ["ˈlæntərn", "n", "灯笼", 200] as [string, string, string, number],
      compass: ["ˈkʌmpəs", "n", "指南针", 300] as [string, string, string, number],
      anchor: ["ˈæŋkər", "n", "锚", 400] as [string, string, string, number],
    },
  };
  const ctx = makeCtx(state, baseWords, {}, {}, { ...sampleSentences }, [...sampleArticles], books);
  return ctx;
}

describe("view interactions", () => {
  beforeEach(() => {
    localStorage.clear();
    document.body.innerHTML = '<div id="app"></div>';
    location.hash = "#/chat";
  });

  it("shows bilingual story translation and speech button after answering in chat", () => {
    const speak = vi.fn();
    const cancel = vi.fn();
    vi.stubGlobal("speechSynthesis", { speak, cancel });
    vi.stubGlobal("SpeechSynthesisUtterance", class {
      text: string;
      lang = "";
      constructor(text: string) { this.text = text; }
    });
    try {
      const ctx = createTestCtx("toefl");
      const day = localDay(Date.now());
      const msg = makeMsg(baseWords[0], baseWords, {}, "chat-view");
      ctx.state.chat = { day, msgs: [msg], idx: 0 };
      const contexts = new Map([["harbor", { en: "We walked down to the harbor at dusk.", zh: "黄昏时我们走到港口边。" }]]);

      const el = renderChat(ctx, contexts);
      document.body.append(el);
      const choiceBtn = [...el.querySelectorAll<HTMLButtonElement>(".chat-replies .choice")][msg.correct]!;
      choiceBtn.click();

      expect(el.textContent).toContain("黄昏时我们走到港口边。");
      const speakBtn = el.querySelector<HTMLButtonElement>(".chat-note .chat-speak");
      expect(speakBtn).not.toBeNull();
      speakBtn!.click();
      expect(cancel).toHaveBeenCalledTimes(1);
      expect(speak).toHaveBeenCalledTimes(1);
    } finally {
      vi.unstubAllGlobals();
    }
  });

  it("supports WeChat-style live word lookup and casual chat in the composer input", () => {
    const ctx = createTestCtx("toefl");
    const day = localDay(Date.now());
    ctx.state.chat = { day, msgs: [], idx: 0 };
    const el = renderChat(ctx, new Map());
    document.body.append(el);

    const form = el.querySelector<HTMLFormElement>(".wx-input-bar")!;
    const input = el.querySelector<HTMLInputElement>(".wx-input")!;
    expect(form).not.toBeNull();
    expect(input).not.toBeNull();

    // 发送英文词查义
    input.value = "harbor";
    input.dispatchEvent(new Event("input"));
    form.dispatchEvent(new Event("submit", { cancelable: true }));
    expect(el.textContent).toContain("港口");
    expect(el.textContent).toContain("The boat entered the quiet harbor.");

    // 发送日常寒暄
    input.value = "在吗";
    form.dispatchEvent(new Event("submit", { cancelable: true }));
    expect(el.textContent).toContain("在呢");
  });

  it("displays collapsible structured senses, collocations/phrases, and inflections in chat without misleading glosses", () => {
    const nowSpy = vi.spyOn(Date, "now").mockReturnValue(Date.now() + 2000);
    try {
      const ctx = createTestCtx("toefl");
      const day = localDay(Date.now());
      const currentWord = makeWord("current", "涌流，趋势", 5);
      ctx.words = [currentWord, ...ctx.words];
      ctx.lookup.current = { ph: "'kʌrənt", pos: "n", zh: "涌流，趋势；流通的，现在的" };
      ctx.details.current = {
        s: [["n.", "涌流，趋势，流"], ["adj.", "流通的，现在的，当前的"]],
        p: [["current events", "时事"], ["electric current", "电流"]],
        x: ["复数 currents"],
      };
      const msg = makeMsg(currentWord, ctx.words, {}, "polysemy-test");
      ctx.state.chat = { day, msgs: [msg], idx: 0 };
      const contexts = new Map([
        ["current", { en: "She looked through her current list.", zh: "她翻看手里当前的名单。" }],
      ]);

      const el = renderChat(ctx, contexts);
      document.body.append(el);
      // 剧情句用的是“当前”而非“涌流，趋势”，提问必须明确提醒“一词多义 + 词书常考释义”
      expect(el.textContent).toContain("一词多义");
      expect(el.textContent).not.toContain("这句里的「current」是什么意思");

      const choiceBtn = [...el.querySelectorAll<HTMLButtonElement>(".chat-replies .choice")][msg.correct]!;
      choiceBtn.click();

      // 答完后默认折叠展示结构化摘要，展开内容包含多义、常见短语搭配与词形变化
      const answerFold = el.querySelector<HTMLDetailsElement>(".chat-note .wx-detail-fold")!;
      expect(answerFold).not.toBeNull();
      expect(answerFold.hasAttribute("open")).toBe(false);
      expect(el.textContent).toContain("词书常考义");
      expect(answerFold.textContent).toContain("流通的，现在的，当前的");
      expect(answerFold.textContent).toContain("current events");
      expect(answerFold.textContent).toContain("复数 currents");

      // 底部输入框主动查词：默认展开且可折叠，展示分词性多义与常见搭配短语
      const input = el.querySelector<HTMLInputElement>(".wx-input")!;
      const form = el.querySelector<HTMLFormElement>(".wx-input-bar")!;
      input.value = "current";
      form.dispatchEvent(new Event("submit", { cancelable: true }));
      const lookupFold = el.querySelector<HTMLDetailsElement>(".wx-lookup-card .wx-detail-fold")!;
      expect(lookupFold).not.toBeNull();
      expect(lookupFold.hasAttribute("open")).toBe(true);
      const senseRows = [...lookupFold.querySelectorAll(".wx-sense-row")].map((row) => row.textContent);
      expect(senseRows).toHaveLength(2);
      expect(senseRows[0]).toContain("n.");
      expect(senseRows[1]).toContain("adj.");
      const phrases = [...lookupFold.querySelectorAll(".wx-phrase-row")].map((row) => row.textContent);
      expect(phrases.join(" ")).toContain("current events");
      expect(phrases.join(" ")).toContain("electric current");
    } finally {
      nowSpy.mockRestore();
    }
  });

  it("lets non-CET6 reader add any active word to chat via delegated click", () => {
    const ctx = createTestCtx("toefl");
    const day = localDay(Date.now());
    ctx.state.chat = { day, msgs: [], idx: 0 };
    const saveSpy = vi.spyOn(ctx, "save");

    const view = renderRead(ctx, "a1");
    document.body.append(view);
    const wordSpan = [...view.querySelectorAll<HTMLElement>(".reader .w")].find(s => s.dataset.word === "harbor");
    expect(wordSpan).toBeDefined();
    wordSpan!.click();

    const addBtn = [...document.querySelectorAll<HTMLButtonElement>(".sheet button")].find(b => b.textContent?.includes("加进聊天"));
    expect(addBtn).toBeDefined();
    addBtn!.click();
    expect(addBtn!.textContent).toBe("已加进聊天与生词本");
    expect(ctx.state.chat.msgs.some(m => m.w === "harbor")).toBe(true);
    expect(ctx.state.inbox?.some(item => item.w === "harbor")).toBe(true);
    const savesAfterFirst = saveSpy.mock.calls.length;
    addBtn!.click();
    expect(saveSpy.mock.calls.length).toBe(savesAfterFirst);
  });

  it("supports multiple imported articles and two-step deletion", () => {
    const ctx = createTestCtx("cet6");
    const first = addImported("First Essay", ["The harbor is calm today."]);
    const second = addImported("Second Essay", ["A bright lantern guides us."]);
    expect(getImportedList()).toHaveLength(2);

    const shelf = renderRead(ctx);
    document.body.append(shelf);
    const ownTab = [...shelf.querySelectorAll<HTMLButtonElement>(".shelf-tabs button")].find(b => b.textContent?.includes("我的导入"));
    expect(ownTab?.textContent).toContain("2");

    const readerView = renderRead(ctx, first.id);
    document.body.replaceChildren(readerView);
    const delBtn = [...readerView.querySelectorAll<HTMLButtonElement>("button")].find(b => b.textContent === "删除这篇文章");
    expect(delBtn).toBeDefined();
    delBtn!.click();
    expect(delBtn!.textContent).toBe("再次点击确认删除");
    expect(getImportedList()).toHaveLength(2);
    delBtn!.click();
    expect(getImportedList().map(a => a.id)).toEqual([second.id]);
    removeImported(second.id);
    expect(getImportedList()).toHaveLength(0);
  });

  it("hides CET6 scene/game split on goals page for non-CET6 books", () => {
    const cet6Goals = renderGoals(createTestCtx("cet6"));
    expect(cet6Goals.textContent).toContain("剧情池");

    const toeflGoals = renderGoals(createTestCtx("toefl"));
    expect(toeflGoals.textContent).not.toContain("剧情池");
    expect(toeflGoals.textContent).toContain("当前词书：托福");
  });

  it("clamps newCap when quota shrinks and shows non-CET6 exam in settings", () => {
    const ctx = createTestCtx("toefl");
    ctx.state.settings.quota = 12;
    ctx.state.settings.newCap = 8;
    ctx.state.goals = [{ id: "g1", name: "托福首考", date: "2027-06-15T09:00:00+08:00" }];

    const view = renderSettings(ctx);
    document.body.append(view);
    expect(view.textContent).toContain("托福首考");
    expect(view.textContent).not.toContain("六级聊天主题");
    expect(view.textContent).toContain("离线资源包");

    const quotaSelect = view.querySelector<HTMLSelectElement>('select[aria-label="每天默认几条"]')!;
    quotaSelect.value = "5";
    quotaSelect.dispatchEvent(new Event("change"));
    expect(ctx.state.settings.quota).toBe(5);
    expect(ctx.state.settings.newCap).toBeLessThanOrEqual(5);
  });

  it("supports flashcard recall with 4-grade rating, wrong-word requeue, and fallback corpus example in review", () => {
    const ctx = createTestCtx("cet6");
    ctx.state.words.harbor = { box: 0, due: Date.now() - 1000, seen: 1, wrong: 0 };
    ctx.details.harbor = {
      s: [["n.", "港，避难所"], ["v.", "庇护，停泊"]],
      p: [["safe harbor", "安全港；避风港"]],
    };
    const view = renderReview(ctx);
    document.body.append(view);

    // 默认主动回忆闪卡：翻面后显示结构化多义、搭配与 Tatoeba 例句
    const revealBtn = view.querySelector<HTMLButtonElement>(".review-reveal-btn")!;
    expect(revealBtn).not.toBeNull();
    revealBtn.click();
    expect(view.textContent).toContain("safe harbor");
    expect(view.textContent).toContain("The boat entered the quiet harbor.");
    expect(view.textContent).toContain("Tatoeba");

    // 点击“忘了”后本轮自动回流重考（队列长度增加，不会直接结束）
    const againBtn = view.querySelector<HTMLButtonElement>(".rate-again")!;
    againBtn.click();
    expect(view.textContent).toContain("本轮错词重考");
    expect(ctx.state.words.harbor.wrong).toBe(1);
  });

  it("renders all 4 upgraded arcade game modes without errors", () => {
    const ctx = createTestCtx("cet6");
    ctx.details.harbor = { p: [["safe harbor", "避风港"]] };
    for (const mode of ["match", "spell", "context", "sprint"] as const) {
      const view = renderGame(ctx, mode);
      expect(view.querySelector(".game-page")).not.toBeNull();
    }
  });

  it("removes answered journal word from today's pending chat and updates review badge", () => {
    const ctx = createTestCtx("toefl");
    const day = localDay(Date.now());
    const msg = makeMsg(baseWords[0], baseWords, {}, "journal-sync");
    ctx.state.chat = { day, msgs: [msg], idx: 0 };
    ctx.state.words.harbor = { box: 0, due: Date.now() - 1000, seen: 1, wrong: 0 };
    writeBookCampaign(newBookCampaign());

    const stubChoice = { label: ["Go", "走"] as const, consequence: ["Done", "完成"] as const };
    const stubChapter = { title: ["Ch", "章"] as const, text: [["We saw the harbor.", "我们看见了港口。"]] as const };
    const stubApproach = {
      choice: stubChoice,
      hearing: stubChapter.text,
      proceed: stubChoice,
      decisionLead: stubChapter.text[0],
      aftermath: stubChapter.text[0],
      outcomes: [
        [stubChapter.text[0], stubChapter.text[0]],
        [stubChapter.text[0], stubChapter.text[0]],
        [stubChapter.text[0], stubChapter.text[0]],
      ] as const,
    };
    const stubMission = { choice: stubChoice, chapter: stubChapter, approaches: [stubApproach, stubApproach] as const };
    const stubStory: BookStory = {
      title: ["Test", "测试"],
      opening: stubChapter,
      openingChoice: stubChoice,
      briefing: stubChapter,
      missions: [stubMission, stubMission, stubMission, stubMission],
      hearingTitle: ["H", "听证"],
      decision: stubChapter,
      resolutions: [stubChoice, stubChoice, stubChoice],
      endings: [
        [stubChapter, stubChapter, stubChapter],
        [stubChapter, stubChapter, stubChapter],
        [stubChapter, stubChapter, stubChapter],
        [stubChapter, stubChapter, stubChapter],
      ],
      expansion: [[], [], [], [], [], []],
    };

    const nav = document.createElement("nav");
    nav.className = "shell-links";
    const reviewLink = document.createElement("a");
    reviewLink.setAttribute("data-review", "");
    nav.append(reviewLink);
    document.body.append(nav);

    const journal = renderCampaignJournal(ctx, stubStory);
    document.body.append(journal);
    const wordBtn = [...journal.querySelectorAll<HTMLButtonElement>(".campaign-word")].find(b => b.textContent?.includes("harbor"));
    expect(wordBtn).toBeDefined();
    wordBtn!.click();

    const input = journal.querySelector<HTMLInputElement>("#campaign-answer")!;
    input.value = "harbor";
    journal.querySelector<HTMLFormElement>("form.campaign-answer")!.dispatchEvent(new Event("submit", { cancelable: true }));

    expect(ctx.state.chat.msgs.some(m => m.w === "harbor")).toBe(false);
    expect(reviewLink.getAttribute("aria-label")).toBe("复习");
  });

  it("updates review badge when switching wordbooks", () => {
    const ctx = createTestCtx("cet6");
    ctx.state.words.anchor = { box: 0, due: Date.now() - 1000, seen: 1, wrong: 0 };
    const view = renderWordbooks(ctx);
    document.body.append(view);

    const zkRadio = view.querySelector<HTMLInputElement>('input[value="zk"]')!;
    zkRadio.checked = true;
    zkRadio.dispatchEvent(new Event("change"));
    const reviewLink = view.querySelector<HTMLAnchorElement>(".shell-links [data-review]")!;
    // 全局复习池：切到 zk 后，其他词书已学到期的 anchor 仍保留在到期角标中
    expect(reviewLink.getAttribute("aria-label")).toBe("复习（1 个到期）");

    const toeflRadio = view.querySelector<HTMLInputElement>('input[value="toefl"]')!;
    toeflRadio.checked = true;
    toeflRadio.dispatchEvent(new Event("change"));
    expect(reviewLink.getAttribute("aria-label")).toBe("复习（1 个到期）");
  });

  it("drives Galgame stage beats, filters mastered highlights, adds word to chat, and advances choices", () => {
    const ctx = createTestCtx("toefl");
    const day = localDay(Date.now());
    ctx.state.chat = { day, msgs: [], idx: 0 };
    // 将 lantern 设为已掌握（box 4），harbor 为新词
    ctx.state.words.lantern = { box: 4, due: Date.now() + 86_400_000, seen: 5, wrong: 0 };
    writeBookCampaign(newBookCampaign());

    const stubChoice = { label: ["Continue", "继续"] as const, consequence: ["Move on.", "继续前进。"] as const };
    const stubChapter = {
      title: ["First Light", "初光"] as const,
      text: [
        ["The lantern glowed beside the harbor. Nobody spoke yet.", "灯笼在港口旁亮着。还没人说话。"],
        ["She smiled and handed over the compass.", "她笑着递过指南针。"],
      ] as const,
    };
    const stubApproach = {
      choice: stubChoice,
      hearing: stubChapter.text,
      proceed: stubChoice,
      decisionLead: stubChapter.text[0],
      aftermath: stubChapter.text[0],
      outcomes: [
        [stubChapter.text[0], stubChapter.text[0]],
        [stubChapter.text[0], stubChapter.text[0]],
        [stubChapter.text[0], stubChapter.text[0]],
      ] as const,
    };
    const stubMission = { choice: stubChoice, chapter: stubChapter, approaches: [stubApproach, stubApproach] as const };
    const stubStory: BookStory = {
      title: ["Salt Tale", "盐线物语"],
      opening: stubChapter,
      openingChoice: stubChoice,
      briefing: stubChapter,
      missions: [stubMission, stubMission, stubMission, stubMission],
      hearingTitle: ["Hearing", "听证"],
      decision: stubChapter,
      resolutions: [stubChoice, stubChoice, stubChoice],
      endings: [
        [stubChapter, stubChapter, stubChapter],
        [stubChapter, stubChapter, stubChapter],
        [stubChapter, stubChapter, stubChapter],
        [stubChapter, stubChapter, stubChapter],
      ],
      expansion: [
        [["An anchor rested on the pier.", "一只锚搁在码头上。"]],
        [],
        [],
        [],
        [],
        [],
      ],
    };

    const view = renderCampaign(ctx, stubStory);
    document.body.append(view);

    // 默认仅标生词：harbor 高亮，已掌握的 lantern 不高亮
    const harborSpan = [...view.querySelectorAll<HTMLElement>(".gal-en [data-word]")].find(s => s.dataset.word === "harbor")!;
    const lanternSpan = [...view.querySelectorAll<HTMLElement>(".gal-en [data-word]")].find(s => s.dataset.word === "lantern")!;
    expect(harborSpan.classList.contains("campaign-word-hit")).toBe(true);
    expect(lanternSpan.classList.contains("campaign-word-hit")).toBe(false);

    // 点台词中单词弹统一词卡弹窗并加进聊天
    harborSpan.click();
    const modal = document.querySelector<HTMLDialogElement>("dialog.word-modal");
    expect(modal).not.toBeNull();
    const addBtn = [...modal!.querySelectorAll<HTMLButtonElement>("button")].find(b => b.textContent?.includes("加进聊天"));
    expect(addBtn).toBeDefined();
    addBtn!.click();
    expect(ctx.state.chat.msgs.some(m => m.w === "harbor")).toBe(true);
    modal?.remove();

    // 推进到末拍，浮现分支选项
    const nextBtn = view.querySelector<HTMLButtonElement>(".gal-next-btn")!;
    while (!nextBtn.hidden) nextBtn.click();
    expect(view.querySelector<HTMLElement>(".gal-climax-overlay")?.hidden).toBe(false);
    expect(view.querySelectorAll(".gal-choice").length).toBeGreaterThan(0);
  });

  it("filters and sorts bookshelf by era, level, length, translation, groups by book, and opens chapter directory", () => {
    const ctx = createTestCtx("cet6");
    const index = [
      {
        id: "mod-1",
        title: "Little Fuzzy · Chapter I",
        bookKey: "pg18137",
        bookTitle: "Little Fuzzy",
        bookTitleZh: "毛茸茸的小家伙",
        author: "H. Beam Piper",
        source: "Project Gutenberg · H. Beam Piper",
        url: "https://www.gutenberg.org/ebooks/18137",
        license: "公有领域（美国）",
        category: "科幻",
        era: "现代" as const,
        level: "轻松",
        wordCount: 460,
        targetWords: 12,
        keyWords: ["harbor"],
        catFile: "scifi",
        hasTranslation: false,
      },
      {
        id: "mod-2",
        title: "Little Fuzzy · Chapter II",
        bookKey: "pg18137",
        bookTitle: "Little Fuzzy",
        bookTitleZh: "毛茸茸的小家伙",
        author: "H. Beam Piper",
        source: "Project Gutenberg · H. Beam Piper",
        url: "https://www.gutenberg.org/ebooks/18137",
        license: "公有领域（美国）",
        category: "科幻",
        era: "现代" as const,
        level: "轻松",
        wordCount: 510,
        targetWords: 12,
        keyWords: ["harbor"],
        catFile: "scifi",
        hasTranslation: false,
      },
      {
        id: "cls-1",
        title: "Pride and Prejudice",
        bookKey: "pg1342",
        bookTitle: "Pride and Prejudice",
        bookTitleZh: "傲慢与偏见",
        author: "Jane Austen",
        source: "Project Gutenberg · Jane Austen",
        url: "https://www.gutenberg.org/ebooks/1342",
        license: "公有领域（美国）",
        category: "文学",
        era: "经典" as const,
        level: "挑战",
        wordCount: 840,
        targetWords: 15,
        keyWords: ["lantern"],
        catFile: "literature",
        hasTranslation: true,
      },
    ];
    const view = renderRead(ctx, undefined, index);
    document.body.append(view);

    // 默认按书聚合：3 个分段聚合为 2 本书，且现代故事优先并展示中文书名
    expect(view.querySelectorAll(".shelf-book")).toHaveLength(2);
    expect(view.querySelector(".shelf-book .shelf-title")?.textContent).toBe("毛茸茸的小家伙");
    expect(view.querySelector(".shelf-book .shelf-subtitle")?.textContent).toBe("Little Fuzzy");

    // 切换「现代故事」筛选 -> 1 本书
    const modernBtn = [...view.querySelectorAll<HTMLButtonElement>(".shelf-era-bar button")].find(b => b.textContent?.includes("现代故事"))!;
    modernBtn.click();
    expect(view.querySelectorAll(".shelf-book")).toHaveLength(1);

    // 展开筛选面板并勾选「仅有中译」-> 0 匹配 -> 点击「重置筛选」恢复 2 本
    const drawerBtn = [...view.querySelectorAll<HTMLButtonElement>(".shelf-era-bar button")].find(b => b.textContent?.includes("筛选与排序"))!;
    drawerBtn.click();
    const transBtn = [...view.querySelectorAll<HTMLButtonElement>(".shelf-filter-panel button")].find(b => b.textContent === "仅有中译")!;
    transBtn.click();
    expect(view.querySelectorAll(".shelf-book")).toHaveLength(0);

    const resetBtn = [...view.querySelectorAll<HTMLButtonElement>(".shelf-section button")].find(b => b.textContent === "重置筛选")!;
    resetBtn.click();
    expect(view.querySelectorAll(".shelf-book")).toHaveLength(2);

    // 打开本书目录（选分段视图）：展示该书全部 2 节及中文书名
    const dirView = renderRead(ctx, "book:pg18137", index);
    expect(dirView.textContent).toContain("毛茸茸的小家伙");
    expect(dirView.querySelectorAll(".book-dir-item")).toHaveLength(2);
  });

  it("keeps anime standee hidden across consecutive same-backdrop beats after leaving Event CG until bgImg loads (P1-01) and sets inert in hide-UI mode (P1-05)", () => {
    const ctx = createTestCtx("cet6");
    writeBookCampaign(newBookCampaign());
    const choice = { label: ["Continue", "继续"] as const, consequence: ["Next", "下一步"] as const };
    const padCh = { title: ["Pad", "占位"] as const, text: [["Pad.", "占位。"] as const] as const };
    const padAp = {
      choice,
      hearing: padCh.text,
      proceed: choice,
      decisionLead: padCh.text[0],
      aftermath: padCh.text[0],
      outcomes: [[padCh.text[0], padCh.text[0]], [padCh.text[0], padCh.text[0]], [padCh.text[0], padCh.text[0]]] as const,
    };
    const padM = { choice, chapter: padCh, approaches: [padAp, padAp] as const };
    const miniStory: BookStory = {
      title: ["North of the Salt Line", "盐线以北"],
      opening: {
        title: ["Ch 1", "第 1 章"],
        text: [
          // Beat 0: opens on pure characterless anime backdrop (NO early baked Beat-0 CG!)
          ["The first freezing rain of December found every loose seam in Nanbu Station.", "十二月的第一场冻雨钻进南埠站屋顶。"],
          // Beat 1: hits climax Event CG cg_cet6_02_tide_paper
          ["Su broke the lead seal on the dispatch desk and unfolded the tide paper beside the porridge bowl.", "苏婶拆开调度台铅封，在白粥旁摊开潮纸。"],
          // Beat 2 & Beat 3: same non-CG scene backdrop (no Event CG), Su dialogue so standee wants to appear
          ["\"Sit down first,\" Su said quietly beside the quiet hallway.", "“先坐下，”苏婶在安静的门厅旁轻声说。"],
          ["\"Drink it warm,\" Su added softly.", "“趁热喝，”苏婶又轻声补充。"],
        ],
      },
      openingChoice: choice,
      briefing: padCh,
      missions: [padM, padM, padM, padM],
      hearingTitle: ["Hearing", "听证"],
      decision: padCh,
      resolutions: [choice, choice, choice],
      endings: [
        [padCh, padCh, padCh],
        [padCh, padCh, padCh],
        [padCh, padCh, padCh],
        [padCh, padCh, padCh],
      ],
      expansion: [[], [], [], [], [], []],
    };

    const view = renderCampaign(ctx, miniStory);
    document.body.append(view);
    const bgImg = view.querySelector<HTMLImageElement>(".gal-bg")!;
    const spriteImg = view.querySelector<HTMLImageElement>(".gal-sprite")!;
    const nextBtn = view.querySelector<HTMLButtonElement>(".gal-next-btn")!;
    const canvas = view.querySelector<HTMLElement>(".gal-canvas")!;
    const topbar = view.querySelector<HTMLElement>(".gal-topbar")!;
    const climaxOverlay = view.querySelector<HTMLElement>(".gal-climax-overlay")!;
    const hideUiBtn = [...view.querySelectorAll<HTMLButtonElement>(".gal-hud-btn")].find(b => b.textContent === "赏图")!;

    // 模拟图片尚未完成解码（complete=false, naturalWidth=0）
    let bgLoaded = false;
    Object.defineProperty(bgImg, "complete", { get: () => bgLoaded, configurable: true });
    Object.defineProperty(bgImg, "naturalWidth", { get: () => (bgLoaded ? 1280 : 0), configurable: true });

    // Beat 0: 纯无人物二次元底图开场（绝不显示旧开篇整图），主角 Lena 透明立绘伴读出场
    expect(bgImg.classList.contains("is-cg")).toBe(false);
    expect(bgImg.getAttribute("src")).toContain("anime_bgs/salt-station-rain.webp");
    expect(spriteImg.classList.contains("is-hidden")).toBe(false);
    expect(spriteImg.getAttribute("src")).toContain("anime_sprites/lena_winter_sad.webp");

    // Beat 0 -> Beat 1: 高潮事件 CG -> 立绘强制隐藏
    nextBtn.click();
    expect(bgImg.classList.contains("is-cg")).toBe(true);
    expect(spriteImg.classList.contains("is-hidden")).toBe(true);

    // Beat 1 -> Beat 2 (CG -> 普通背景 B，尚未加载)：立绘必须继续隐藏
    nextBtn.click();
    expect(bgImg.classList.contains("is-cg")).toBe(false);
    expect(spriteImg.classList.contains("is-hidden")).toBe(true);

    // Beat 2 -> Beat 3 (连续切拍仍使用未加载完成的同一背景 B)：立绘仍必须保持隐藏！
    nextBtn.click();
    expect(spriteImg.classList.contains("is-hidden")).toBe(true);

    // 背景 B 真正 load 完成后，立绘才解除门控并显示
    bgLoaded = true;
    bgImg.dispatchEvent(new Event("load"));
    expect(spriteImg.classList.contains("is-hidden")).toBe(false);
    expect(spriteImg.getAttribute("src")).toContain("anime_sprites/");

    // P1-05: 点击赏图隐藏界面后，顶部/对话/抉择浮层均设置 inert；点击画布恢复界面并解除 inert
    hideUiBtn.click();
    expect(canvas.classList.contains("is-ui-hidden")).toBe(true);
    expect(topbar.hasAttribute("inert")).toBe(true);
    expect(climaxOverlay.hasAttribute("inert")).toBe(true);

    canvas.click();
    expect(canvas.classList.contains("is-ui-hidden")).toBe(false);
    expect(topbar.hasAttribute("inert")).toBe(false);
    expect(climaxOverlay.hasAttribute("inert")).toBe(false);
  });

  it("does not prematurely cut off long TTS speech past 36s while speaking and cancels cleanly on stopAuto (P2-02)", () => {
    vi.useFakeTimers();
    let isSpeaking = false;
    type FakeUtterance = { onend: (() => void) | null; onerror: ((ev: unknown) => void) | null };
    const utterances: FakeUtterance[] = [];
    const cancel = vi.fn(() => { isSpeaking = false; });
    const speak = vi.fn((u: FakeUtterance) => {
      utterances.push(u);
      isSpeaking = true;
    });
    vi.stubGlobal("speechSynthesis", {
      get speaking() { return isSpeaking; },
      speak,
      cancel,
    });
    vi.stubGlobal("SpeechSynthesisUtterance", class {
      text: string;
      lang = "";
      onend: (() => void) | null = null;
      onerror: ((ev: unknown) => void) | null = null;
      constructor(text: string) { this.text = text; }
    });
    try {
      const ctx = createTestCtx("cet6");
      ctx.state.settings.sound = true;
      writeBookCampaign(newBookCampaign());
      const choice = { label: ["Continue", "继续"] as const, consequence: ["Next", "下一步"] as const };
      const padCh = { title: ["Pad", "占位"] as const, text: [["Pad.", "占位。"] as const] as const };
      const padAp = {
        choice,
        hearing: padCh.text,
        proceed: choice,
        decisionLead: padCh.text[0],
        aftermath: padCh.text[0],
        outcomes: [[padCh.text[0], padCh.text[0]], [padCh.text[0], padCh.text[0]], [padCh.text[0], padCh.text[0]]] as const,
      };
      const padM = { choice, chapter: padCh, approaches: [padAp, padAp] as const };
      const miniStory: BookStory = {
        title: ["North of the Salt Line", "盐线以北"],
        opening: {
          title: ["Ch 1", "第 1 章"],
          text: [
            ["First long sentence for testing slow browser synthesis playback.", "第一句长句用于测试慢速朗读。"],
            ["Second sentence that should not appear early.", "第二句不应提前出现。"],
          ],
        },
        openingChoice: choice,
        briefing: padCh,
        missions: [padM, padM, padM, padM],
        hearingTitle: ["Hearing", "听证"],
        decision: padCh,
        resolutions: [choice, choice, choice],
        endings: [
          [padCh, padCh, padCh],
          [padCh, padCh, padCh],
          [padCh, padCh, padCh],
          [padCh, padCh, padCh],
        ],
        expansion: [[], [], [], [], [], []],
      };
      const view = renderCampaign(ctx, miniStory);
      document.body.append(view);
      const autoBtn = [...view.querySelectorAll<HTMLButtonElement>(".gal-mini-btn")].find(b => b.textContent === "自动")!;
      const enBox = view.querySelector<HTMLElement>(".gal-en")!;

      autoBtn.click();
      expect(speak).toHaveBeenCalledTimes(1);

      // 推进 45 秒（远超原 36s 上限），只要 speaking 仍为 true 绝不提前切到第 2 句
      vi.advanceTimersByTime(45_000);
      expect(enBox.textContent).toContain("First long sentence");

      // 正常播完触发 onend -> 650ms 后推进第 2 句
      isSpeaking = false;
      utterances.at(-1)?.onend?.();
      vi.advanceTimersByTime(700);
      expect(enBox.textContent).toContain("Second sentence");

      // 点停止后取消一切待执行定时器，不再触发推进或抉择浮层
      autoBtn.click();
      const climaxOverlay = view.querySelector<HTMLElement>(".gal-climax-overlay")!;
      vi.advanceTimersByTime(60_000);
      expect(climaxOverlay.hidden).toBe(true);
    } finally {
      vi.useRealTimers();
      vi.unstubAllGlobals();
    }
  });

  it("syncs auto-play button state on every stopAuto path and keeps ch1 reread button when beatIdx > 0", () => {
    vi.useFakeTimers();
    const cancel = vi.fn();
    const speak = vi.fn();
    vi.stubGlobal("speechSynthesis", { speaking: false, speak, cancel });
    vi.stubGlobal("SpeechSynthesisUtterance", class {
      text: string;
      lang = "";
      onend: (() => void) | null = null;
      onerror: ((ev: unknown) => void) | null = null;
      constructor(text: string) { this.text = text; }
    });
    try {
      const ctx = createTestCtx("cet6");
      ctx.state.settings.sound = true;
      writeBookCampaign(newBookCampaign());
      const choice = { label: ["Continue", "继续"] as const, consequence: ["Next", "下一步"] as const };
      const padCh = { title: ["Pad", "占位"] as const, text: [["Pad.", "占位。"] as const] as const };
      const padAp = {
        choice,
        hearing: padCh.text,
        proceed: choice,
        decisionLead: padCh.text[0],
        aftermath: padCh.text[0],
        outcomes: [[padCh.text[0], padCh.text[0]], [padCh.text[0], padCh.text[0]], [padCh.text[0], padCh.text[0]]] as const,
      };
      const padM = { choice, chapter: padCh, approaches: [padAp, padAp] as const };
      const miniStory: BookStory = {
        title: ["North of the Salt Line", "盐线以北"],
        opening: {
          title: ["Ch 1", "第 1 章"],
          text: [
            ["First beat in chapter one.", "第一章第一句。"],
            ["Second beat in chapter one.", "第一章第二句。"],
          ],
        },
        openingChoice: choice,
        briefing: padCh,
        missions: [padM, padM, padM, padM],
        hearingTitle: ["Hearing", "听证"],
        decision: padCh,
        resolutions: [choice, choice, choice],
        endings: [
          [padCh, padCh, padCh],
          [padCh, padCh, padCh],
          [padCh, padCh, padCh],
          [padCh, padCh, padCh],
        ],
        expansion: [[], [], [], [], [], []],
      };

      const view = renderCampaign(ctx, miniStory);
      document.body.append(view);
      const autoBtn = [...view.querySelectorAll<HTMLButtonElement>(".gal-mini-btn")].find(b => b.textContent === "自动")!;
      const logBtn = [...view.querySelectorAll<HTMLButtonElement>(".gal-hud-btn")].find(b => b.textContent === "记录")!;
      const chapterPill = view.querySelector<HTMLButtonElement>(".gal-hud-pill")!;

      // 开启自动推进 -> 按钮应切到「停止」态
      autoBtn.click();
      expect(autoBtn.getAttribute("aria-pressed")).toBe("true");
      expect(autoBtn.textContent).toBe("停止");

      // 打开对话记录会触发 stopAuto()，必须自动恢复按钮文案与 aria-pressed
      logBtn.click();
      expect(autoBtn.getAttribute("aria-pressed")).toBe("false");
      expect(autoBtn.textContent).toBe("自动");
      view.querySelector<HTMLDialogElement>(".gal-log-dialog")?.removeAttribute("open");

      // 再次开启自动推进，通过键盘 ArrowRight 推进（同时停掉自动），按钮同步恢复并推进到第 2 句
      autoBtn.click();
      expect(autoBtn.getAttribute("aria-pressed")).toBe("true");
      window.dispatchEvent(new KeyboardEvent("keydown", { key: "ArrowRight", cancelable: true }));
      expect(autoBtn.getAttribute("aria-pressed")).toBe("false");
      expect(autoBtn.textContent).toBe("自动");
      expect(view.querySelector(".gal-en")?.textContent).toContain("Second beat");

      // 第一章 beatIdx > 0 打开菜单时，保留「从第一章重读」按钮
      chapterPill.click();
      const menuDialog = view.querySelector<HTMLDialogElement>(".gal-menu-dialog")!;
      const rereadBtn = [...menuDialog.querySelectorAll<HTMLButtonElement>("button")].find(b => b.textContent?.includes("从第一章重读"));
      expect(rereadBtn).toBeDefined();
    } finally {
      window.dispatchEvent(new Event("route:before"));
      vi.useRealTimers();
      vi.unstubAllGlobals();
    }
  });

  it("supports dual art style switching, epilogue later backdrops, ending rewind, and speech cancel in Story Letters", () => {
    const cancel = vi.fn();
    const speak = vi.fn();
    vi.stubGlobal("speechSynthesis", { speak, cancel });
    vi.stubGlobal("SpeechSynthesisUtterance", class {
      text: string;
      lang = "";
      constructor(text: string) { this.text = text; }
    });
    try {
      const ctx = createTestCtx("cet6");
      ctx.state.settings.sound = true;
      // 定位到第 1 章 Lena 登场句（door page 4）
      ctx.state.story = { scene: "door", page: 4, decisions: [], endings: [] };

      const view = renderStory(ctx);
      document.body.append(view);
      const bg = view.querySelector<HTMLImageElement>(".vn-bg")!;
      const sprite = view.querySelector<HTMLImageElement>(".vn-sprite")!;
      const styleBtn = view.querySelector<HTMLButtonElement>(".vn-style-btn")!;

      // 默认精致二次元模式 -> 点击切换为 Live2D Pro 模式
      expect(styleBtn.textContent).toBe("二次元");
      expect(styleBtn.getAttribute("aria-pressed")).toBe("true");
      expect(bg.getAttribute("src")).toContain("bg_letters_entry_night.webp");
      expect(sprite.hidden).toBe(false);
      expect(sprite.getAttribute("src")).toContain("anime_sprites/lena_winter_neutral.webp");

      styleBtn.click();
      expect(localStorage.getItem("lena.gal.artStyle")).toBe("live2d");
      expect(styleBtn.textContent).toBe("Live2D");
      expect(styleBtn.getAttribute("aria-pressed")).toBe("true");
      expect(sprite.hidden).toBe(true); // Live2D Pro 由 WebGL 网格画布接管，隐藏静态 img

      // 再点击切换为兜底漫画式并持久化到 lena.gal.artStyle
      styleBtn.click();
      expect(localStorage.getItem("lena.gal.artStyle")).toBe("classic");
      expect(styleBtn.textContent).toBe("漫画式");
      expect(styleBtn.getAttribute("aria-pressed")).toBe("false");
      expect(bg.getAttribute("src")).toMatch(/\/night\.webp$/);
      expect(sprite.hidden).toBe(false);
      expect(sprite.getAttribute("src")).toContain("lena-calm.webp");

      // 再点击回到二次元升级版，翻页时应调用 speechSynthesis.cancel()
      styleBtn.click();
      expect(localStorage.getItem("lena.gal.artStyle")).toBe("anime");
      const nextBtn = view.querySelector<HTMLButtonElement>(".vn-next")!;
      cancel.mockClear();
      nextBtn.click();
      expect(cancel).toHaveBeenCalledTimes(1);

      // 验证尾声 return 结局末页：「后来」背景切换为 bg_home_kitchen_warm.webp、隐藏立绘、提供「回看上一句」
      ctx.state.story = {
        scene: "return",
        page: 5,
        decisions: ["tell", "consent", "return"],
        endings: ["return"],
      };
      const endingView = renderStory(ctx);
      document.body.replaceChildren(endingView);
      const endBg = endingView.querySelector<HTMLImageElement>(".vn-bg")!;
      const endSprite = endingView.querySelector<HTMLImageElement>(".vn-sprite")!;
      expect(endBg.getAttribute("src")).toContain("bg_home_kitchen_warm.webp");
      expect(endSprite.hidden).toBe(true);
      expect(endingView.querySelector(".vn-place")?.textContent).toBe("后来");

      const rewindEndingBtn = [...endingView.querySelectorAll<HTMLButtonElement>("button")].find(b => b.textContent === "回看上一句");
      expect(rewindEndingBtn).toBeDefined();
      cancel.mockClear();
      rewindEndingBtn!.click();
      expect(ctx.state.story.page).toBe(4);
      expect(cancel).toHaveBeenCalledTimes(1);

      // 切页（route:before）时停止朗读
      cancel.mockClear();
      window.dispatchEvent(new Event("route:before"));
      expect(cancel).toHaveBeenCalled();
    } finally {
      vi.unstubAllGlobals();
    }
  });

  it("lazily mounts Live2D Pro Core B inside an isolated sandbox iframe, enforces budgets, and guards destroyed state", async () => {
    const { WebLive2dProController } = await import("../src/core/live2d-stage");
    const ctrl = new WebLive2dProController(null);
    // 默认未导入模型时不创建任何 iframe，且隐藏宿主容器
    expect(ctrl.cubismFrame.hidden).toBe(true);
    expect(ctrl.cubismFrame.querySelector("iframe")).toBeNull();
    expect(ctrl.hasCubismCore()).toBe(false);
    expect(ctrl.hasLoadedCubismModel()).toBe(false);
    expect(ctrl.isCubismReady()).toBe(false);

    // 拒绝非法核心脚本（体积过小或缺少官方标识）
    const badCore = new File(["alert(1)"], "bad.js", { type: "application/javascript" });
    await expect(ctrl.loadCubismCoreFile(badCore)).rejects.toThrow();

    // 未导入核心前拒绝导入模型包（模型包严禁自带并执行 JS）
    const modelJson = new File([JSON.stringify({ FileReferences: { Moc: "a.moc3", Textures: ["t.png"] } })], "a.model3.json");
    await expect(ctrl.loadCubismModelFiles([modelJson])).rejects.toThrow();

    // 导入合法体积核心脚本后，destroy() 必须阻止延迟到达的 updateState 重建沙盒
    const validCore = new File(
      ["var Live2DCubismCore={csmGetVersion:function(){return 1;}};\n" + " ".repeat(12_000)],
      "live2dcubismcore.min.js",
      { type: "application/javascript" },
    );
    await ctrl.loadCubismCoreFile(validCore);
    expect(ctrl.hasCubismCore()).toBe(true);

    ctrl.destroy();
    ctrl.updateState({ enabled: true, useCubismForCurrent: true, spriteSrc: "/art/story/anime_sprites/lena_winter_neutral.webp" });
    expect(ctrl.cubismFrame.querySelector("iframe")).toBeNull();
  });

  it("prevents Letter Puzzle double scoring after solving or revealing the answer", () => {
    const ctx = createTestCtx("cet6");
    ctx.words = [makeWord("harbor", "港口", 1)];
    const view = renderGame(ctx, "spell");
    document.body.append(view);

    const submitBtn = [...view.querySelectorAll<HTMLButtonElement>(".wordle-key")].find((b) => b.textContent === "提交")!;
    expect(submitBtn).toBeDefined();

    // 1. 正常拼对后，即使强行再次点击提交也不得重复加分或重复记录 SRS
    for (const ch of "harbor") {
      const btn = [...view.querySelectorAll<HTMLButtonElement>(".wordle-key")].find((b) => b.textContent === ch)!;
      btn.click();
    }
    const scoreAfterSolve = view.querySelectorAll(".arcade-stat strong")[1]?.textContent;
    const seenAfterSolve = ctx.state.words.harbor?.seen ?? 0;
    expect(Number(scoreAfterSolve)).toBeGreaterThan(0);
    expect(seenAfterSolve).toBe(1);

    submitBtn.click();
    submitBtn.click();
    expect(view.querySelectorAll(".arcade-stat strong")[1]?.textContent).toBe(scoreAfterSolve);
    expect(ctx.state.words.harbor?.seen).toBe(1);

    // 2. 点击「看答案」后，强行点提交也不得把已揭晓槽位判对加分
    const view2 = renderGame(ctx, "spell");
    document.body.append(view2);
    const revealBtn = [...view2.querySelectorAll<HTMLButtonElement>(".scramble-actions button")].find((b) => b.textContent === "看答案")!;
    const submitBtn2 = [...view2.querySelectorAll<HTMLButtonElement>(".wordle-key")].find((b) => b.textContent === "提交")!;
    revealBtn.click();
    const scoreAfterReveal = view2.querySelectorAll(".arcade-stat strong")[1]?.textContent;
    const wrongAfterReveal = ctx.state.words.harbor?.wrong ?? 0;
    submitBtn2.click();
    expect(view2.querySelectorAll(".arcade-stat strong")[1]?.textContent).toBe(scoreAfterReveal);
    expect(ctx.state.words.harbor?.wrong).toBe(wrongAfterReveal);

    // 3. 14 字母长词必须均衡分为 7+7 两行槽位
    ctx.words = [makeWord("administration", "行政管理", 1)];
    const viewLong = renderGame(ctx, "spell");
    document.body.append(viewLong);
    const slotRows = [...viewLong.querySelectorAll(".scramble-slot-row")];
    expect(slotRows).toHaveLength(2);
    expect(slotRows[0]!.querySelectorAll(".scramble-slot")).toHaveLength(7);
    expect(slotRows[1]!.querySelectorAll(".scramble-slot")).toHaveLength(7);
  });

  it("cancels stale Web online book requests, restores cancelled pull buttons, and blocks late imports", async () => {
    const ctx = createTestCtx("cet6");
    let resolvePull1!: (value: Response) => void;
    let resolvePull2!: (value: Response) => void;
    const pullPromise1 = new Promise<Response>((r) => { resolvePull1 = r; });
    const pullPromise2 = new Promise<Response>((r) => { resolvePull2 = r; });

    vi.stubGlobal(
      "fetch",
      vi.fn(async (url: string) => {
        if (url.includes("list=allpages")) {
          const bytes = new TextEncoder().encode(
            JSON.stringify({
              query: {
                allpages: [
                  { title: "Pride and Prejudice/Chapter 1" },
                  { title: "Pride and Prejudice/Chapter 2" },
                ],
              },
            }),
          );
          return new Response(bytes, { status: 200, headers: { "content-type": "application/json" } });
        }
        return url.includes("Chapter+1") || url.includes("Chapter%201") ? pullPromise1 : pullPromise2;
      }),
    );

    try {
      const view = renderRead(ctx, "import", [
        {
          id: "moby_1",
          title: "Moby-Dick",
          bookTitle: "Moby-Dick",
          bookTitleZh: "白鲸",
          author: "Herman Melville",
          url: "https://www.gutenberg.org/ebooks/2701",
          wordCount: 500,
          catFile: "classic.json",
          source: "Project Gutenberg",
          license: "Public Domain",
        },
      ]);
      document.body.append(view);

      // 点击「看目录」进入傲慢与偏见目录
      const firstDirBtn = [...view.querySelectorAll<HTMLButtonElement>("button")].find((b) => b.textContent === "看目录")!;
      firstDirBtn.click();
      await vi.waitFor(() => {
        expect([...view.querySelectorAll<HTMLButtonElement>("button")].filter((b) => b.textContent === "拉取本章").length).toBe(2);
      });

      const pullBtns = [...view.querySelectorAll<HTMLButtonElement>("button")].filter((b) => b.textContent === "拉取本章");
      const pullBtn1 = pullBtns[0]!;
      const pullBtn2 = pullBtns[1]!;
      const backBtn = [...view.querySelectorAll<HTMLButtonElement>("button")].find((b) => b.textContent === "← 返回书目列表")!;
      const beforeImports = getImportedList().length;

      // 先点第 1 章拉取，再立刻改点第 2 章拉取：第 1 章被取消后按钮必须立刻恢复可点
      pullBtn1.click();
      expect(pullBtn1.disabled).toBe(true);
      pullBtn2.click();

      const htmlBytes = new TextEncoder().encode(
        JSON.stringify({ parse: { title: "Pride and Prejudice/Chapter 1", text: { "*": "<p>It is a truth universally acknowledged.</p>" } } }),
      );
      resolvePull1(new Response(htmlBytes, { status: 200, headers: { "content-type": "application/json" } }));
      await vi.waitFor(() => {
        expect(pullBtn1.disabled).toBe(false);
        expect(pullBtn1.textContent).toBe("拉取本章");
      });

      // 第 2 章尚未返回前点击「← 返回书目列表」，延迟到达后严禁写入书架
      backBtn.click();
      resolvePull2(new Response(htmlBytes, { status: 200, headers: { "content-type": "application/json" } }));
      await new Promise((r) => setTimeout(r, 20));
      expect(getImportedList().length).toBe(beforeImports);
    } finally {
      vi.unstubAllGlobals();
    }
  });

  it("aborts in-flight Web BYOK translation when user cancels dialog and drops late completion (J-04)", async () => {
    const ctx = createTestCtx("cet6");
    let capturedSignal: AbortSignal | undefined;
    let resolveFetch!: (value: Response) => void;
    const pendingFetch = new Promise<Response>((r) => { resolveFetch = r; });

    vi.stubGlobal(
      "fetch",
      vi.fn(async (_url: string, init?: RequestInit) => {
        capturedSignal = init?.signal ?? undefined;
        return pendingFetch;
      }),
    );

    try {
      const article = {
        id: "own-tr-cancel",
        title: "Cancel Test",
        source: "我的导入",
        url: "",
        license: "",
        paragraphs: ["A calm harbor greets every returning ship."],
        category: "我的导入",
        level: "自定",
        wordCount: 7,
      };
      setImported(article);
      const view = renderRead(ctx, "own-tr-cancel");
      document.body.append(view);

      const zhBtn = [...view.querySelectorAll<HTMLButtonElement>("button")].find((b) => b.textContent === "AI 双语翻译")!;
      zhBtn.click();
      const dlg = view.querySelector<HTMLDialogElement>("dialog")!;
      const inputs = [...dlg.querySelectorAll<HTMLInputElement>("input")];
      inputs[0]!.value = "https://api.example.com/v1";
      inputs[1]!.value = "gpt-4o-mini";
      inputs[2]!.value = "sk-test-token";

      const runBtn = [...dlg.querySelectorAll<HTMLButtonElement>("button")].find((b) => b.textContent === "开始翻译本篇")!;
      const cancelBtn = [...dlg.querySelectorAll<HTMLButtonElement>("button")].find((b) => b.textContent === "取消")!;
      runBtn.click();

      await vi.waitFor(() => {
        expect(capturedSignal).toBeDefined();
      });
      expect(capturedSignal!.aborted).toBe(false);

      // 点击「取消」必须立即中止 fetch，且迟到响应不得渲染或落盘译文
      cancelBtn.click();
      expect(capturedSignal!.aborted).toBe(true);
      expect(zhBtn.disabled).toBe(false);

      const lateBytes = new TextEncoder().encode(
        JSON.stringify({ choices: [{ message: { content: "[[[0]]] 迟到的译文" } }] }),
      );
      resolveFetch(new Response(lateBytes, { status: 200, headers: { "content-type": "application/json" } }));
      await new Promise((r) => setTimeout(r, 20));
      expect(view.querySelectorAll(".reader-zh")).toHaveLength(0);
    } finally {
      vi.unstubAllGlobals();
    }
  });
});
