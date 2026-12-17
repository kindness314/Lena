import fs from "node:fs";
import path from "node:path";
import { describe, expect, it } from "vitest";
import {
  agentRank,
  buildAgentQuestion,
  buildBlitzPairs,
  clueLeaksAnswer,
  comboMultiplier,
  evaluateWordleGuess,
  isValidAgentPhrase,
  isValidEnglishGuess,
  pickWordleCandidate,
  scrambleWord,
} from "../src/core/game-arcade";
import type { Sentences, Word } from "../src/core/types";
import type { WordDetails } from "../src/core/word-details";
import { BOOK_IDS, bookWords, createPartialWordbooks, DEFAULT_BOOK, mergeSingleWordbook, type ExtraBookId } from "../src/core/wordbooks";

const makeWord = (w: string, zh: string, pos = "n"): Word => ({
  id: w,
  w,
  ph: "test",
  pos,
  zh,
  freq: 1,
});

const pool: Word[] = [
  makeWord("charge", "指控，费用", "n"),
  makeWord("scale", "刻度，衡量", "n"),
  makeWord("harbor", "港口", "n"),
  makeWord("anchor", "锚", "n"),
  makeWord("lantern", "灯笼", "n"),
];

describe("arcade word games engine", () => {
  it("evaluates Wordle guesses accurately including duplicate letters", () => {
    // target = "apple", guess = "allee" -> a(correct), l(present), l(absent), e(present? wait e at 4 is green!)
    expect(evaluateWordleGuess("allee", "apple")).toEqual(["correct", "present", "absent", "absent", "correct"]);
    expect(evaluateWordleGuess("scale", "scale")).toEqual(["correct", "correct", "correct", "correct", "correct"]);
    expect(evaluateWordleGuess("zzzzz", "scale")).toEqual(["absent", "absent", "absent", "absent", "absent"]);
  });

  it("picks 5-7 letter Wordle candidates and scrambles letters without keeping original order", () => {
    const picked = pickWordleCandidate(pool, new Set(["charge"]));
    expect(picked).toBeDefined();
    expect(picked!.w).not.toBe("charge");
    expect(picked!.w.length).toBeGreaterThanOrEqual(5);

    const scrambled = scrambleWord("lantern");
    expect(scrambled.slice().sort().join("")).toBe("aelnnrt");
    expect(scrambled.join("")).not.toBe("lantern");
  });

  it("builds whole-phrase questions for Phrase Agent and blocks proper-name blanks", () => {
    const details = {
      charge: { p: [["take charge of", "掌管，负责"]] as [string, string][] },
      scale: { p: [["scale back", "按比例缩减"]] as [string, string][] },
      harbor: { p: [["in the harbor", "在港湾里"]] as [string, string][] },
      anchor: { p: [["drop anchor", "抛锚"]] as [string, string][] },
      lantern: { p: [["paper lantern", "纸灯笼"]] as [string, string][] },
    };
    const qInSentence = buildAgentQuestion(
      pool[0]!,
      pool,
      { charge: [["She decided to take charge of the whole team.", "她决定掌管整个团队。", "tatoeba"]] },
      details,
    );
    expect(qInSentence).toBeDefined();
    expect(qInSentence!.kind).toBe("phrase-sentence");
    expect(qInSentence!.before).toBe("She decided to ");
    expect(qInSentence!.answer).toBe("take charge of");
    expect(qInSentence!.after).toBe(" the whole team.");
    expect(qInSentence!.options).toHaveLength(4);
    expect(new Set(qInSentence!.options).size).toBe(4);
    expect(qInSentence!.options[qInSentence!.correctIndex]).toBe("take charge of");

    const qPhraseOnly = buildAgentQuestion(pool[0]!, pool, {}, details);
    expect(qPhraseOnly).toBeDefined();
    expect(qPhraseOnly!.kind).toBe("phrase");
    expect(qPhraseOnly!.answer).toBe("take charge of");
    expect(qPhraseOnly!.options).toHaveLength(4);
    expect(qPhraseOnly!.options[qPhraseOnly!.correctIndex]).toBe("take charge of");

    // 严禁把句中人名 Mark / Bill 当作普通词抠空
    const markWord = makeWord("mark", "标记", "n");
    const qNameBlocked = buildAgentQuestion(
      markWord,
      [markWord, ...pool],
      { mark: [["I asked Mark to bring the report.", "我让马克把报告带来。", "tatoeba"]] },
      {},
    );
    expect(qNameBlocked).toBeUndefined();
  });

  it("mixes phrases into Word Blitz pairs without colliding Chinese labels", () => {
    const pairs = buildBlitzPairs(pool, {
      scale: { p: [["scale back", "按比例缩减"]] },
    });
    expect(pairs.length).toBe(pool.length);
    expect(pairs.some((p) => p.isPhrase && p.en === "scale back")).toBe(true);
    expect(new Set(pairs.map((p) => p.zh)).size).toBe(pairs.length);
  });

  it("scales combo multipliers and agent ranks monotonically", () => {
    expect(comboMultiplier(1)).toBe(1);
    expect(comboMultiplier(3)).toBe(2);
    expect(comboMultiplier(6)).toBe(3);
    expect(comboMultiplier(10)).toBe(4);
    expect(agentRank(0)).toBe("见习特工");
    expect(agentRank(20)).toBe("词海宗师");
  });

  it("supports deterministic Daily Wordle seeds and validates English guesses against the dictionary", () => {
    const a = pickWordleCandidate(pool, new Set(), "daily:2026-12-12");
    const b = pickWordleCandidate(pool, new Set(), "daily:2026-12-12");
    expect(a?.w).toBeDefined();
    expect(a?.w).toBe(b?.w);

    const lookup = { scale: { ph: "", pos: "n", zh: "刻度" }, harbor: { ph: "", pos: "n", zh: "港口" } };
    const forms = { scaled: "scale" };
    expect(isValidEnglishGuess("scale", "harbor", lookup, forms, pool)).toBe(true);
    expect(isValidEnglishGuess("scaled", "harbor", lookup, forms, pool)).toBe(true);
    expect(isValidEnglishGuess("harbor", "harbor", lookup, forms, pool)).toBe(true);
    expect(isValidEnglishGuess("qqqqq", "scale", lookup, forms, pool)).toBe(false);
  });

  it("synchronizes sentence-start capitalization, blocks clue leaks, and avoids half-idiom / proper-name mis-cuts", () => {
    const details: WordDetails = {
      result: { p: [["as a result", "结果"]] },
      factor: { p: [["factor in", "把…计算在内"]] },
      face: { p: [["face with", "使面临"]] },
      accord: { p: [["accord with", "与…一致"], ["in accord with", "与…一致"]] },
      sack: { p: [["get the sack", "被解雇"]] },
      white: { p: [["white house", "白房子"]] },
      scale: { p: [["scale back", "按比例缩减"]] },
      harbor: { p: [["in the harbor", "在港湾里"]] },
      anchor: { p: [["drop anchor", "抛锚"]] },
    };
    const resWord = makeWord("result", "结果", "n");
    // 完整句首短语：全部 4 个选项统一首字母大写
    const qStart = buildAgentQuestion(
      resWord,
      [resWord, ...pool],
      { result: [["As a result, the port closed for two days.", "结果港口关闭了两天。", "tatoeba"]] },
      details,
    );
    expect(qStart).toBeDefined();
    expect(qStart!.kind).toBe("phrase-sentence");
    expect(qStart!.answer).toBe("As a result");
    expect(qStart!.options.every((opt) => /^[A-Z]/.test(opt))).toBe(true);

    // 禁止把 "As a result of the war..." 半截切出 "As a result"
    const qHalfResult = buildAgentQuestion(
      resWord,
      [resWord, ...pool],
      { result: [["As a result of the war, many people died.", "那场战争死了很多人。", "tatoeba"]] },
      details,
    );
    expect(qHalfResult).toBeDefined();
    expect(qHalfResult!.kind).toBe("phrase");

    // P1-01：中文例句直接泄露英文答案（get the sack / lorry）不得出现在最终线索中
    const sackWord = makeWord("sack", "解雇", "n");
    const qSack = buildAgentQuestion(
      sackWord,
      [sackWord, ...pool],
      { sack: [['In British English, "to get the sack" means to be fired from your job.', "英式英语的「to get the sack」是被解雇的意思。", "tatoeba"]] },
      details,
    );
    expect(qSack).toBeDefined();
    expect(clueLeaksAnswer(qSack!.clueZh, qSack!.answer)).toBe(false);

    const lorryWord = makeWord("lorry", "卡车", "n");
    const qLorry = buildAgentQuestion(
      lorryWord,
      [lorryWord, ...pool],
      { lorry: [["In Britain a truck is referred to as a lorry.", "英国人把货车叫作 'lorry'。", "tatoeba"]] },
      {},
    );
    expect(qLorry).toBeUndefined();
    expect(clueLeaksAnswer("英式英语的 ‘get the sack’ 表示被解雇。", "get the sack")).toBe(true);

    // P2-01："Repetition is the mother of memory." 不应误判为人名；"White House ..." 应被内部大写规则拦截
    const repWord = makeWord("repetition", "重复", "n");
    const qRep = buildAgentQuestion(
      repWord,
      [repWord, ...pool],
      { repetition: [["Repetition is the mother of memory.", "重复是记忆之母。", "tatoeba"]] },
      {},
    );
    expect(qRep).toBeDefined();
    expect(qRep!.kind).toBe("sentence");
    expect(qRep!.answer).toBe("Repetition");

    const whiteWord = makeWord("white", "白色的", "adj");
    const qWhiteHouse = buildAgentQuestion(
      whiteWord,
      [whiteWord, ...pool],
      { white: [["White House officials announced the decision today.", "白宫官员今天宣布了决定。", "tatoeba"]] },
      details,
    );
    expect(qWhiteHouse).toBeDefined();
    expect(qWhiteHouse!.kind).toBe("phrase");

    // 拦截跨词性误切：名词短语 "the most important factor in" 不能按动词短语 "factor in" 抠空
    const factorWord = makeWord("factor", "因素", "n");
    const qFactor = buildAgentQuestion(
      factorWord,
      [factorWord, ...pool],
      { factor: [["Honesty was the most important factor in his success.", "诚实是他成功最重要的因素。", "tatoeba"]] },
      details,
    );
    expect(qFactor).toBeDefined();
    expect(qFactor!.kind).toBe("phrase");

    // 最长短语优先：优先整条抠 "in accord with" 而非半截 "accord with"
    const accordWord = makeWord("accord", "一致", "n");
    const qAccord = buildAgentQuestion(
      accordWord,
      [accordWord, ...pool],
      { accord: [["The story is not in accord with the facts.", "这个故事与事实不符。", "tatoeba"]] },
      details,
    );
    expect(qAccord).toBeDefined();
    expect(qAccord!.kind).toBe("phrase-sentence");
    expect(qAccord!.answer).toBe("in accord with");

    // 过滤功能词脏短语与占位符短语
    expect(isValidAgentPhrase("he is", "他是")).toBe(false);
    expect(isValidAgentPhrase("not a", "一个也不")).toBe(false);
    expect(isValidAgentPhrase("attach oneself to", "依附，参与")).toBe(false);
    expect(isValidAgentPhrase("in charge of", "负责，掌管")).toBe(true);
  });

  it("audits all 7 real wordbooks for zero capitalization/inflection spoilers and zero dirty phrases", () => {
    const dataDir = path.resolve(process.cwd(), "public/data");
    const legacyWords: Word[] = JSON.parse(fs.readFileSync(path.join(dataDir, "words.json"), "utf8"));
    const details: WordDetails = JSON.parse(fs.readFileSync(path.join(dataDir, "word-details.json"), "utf8"));
    const baseSentences: Sentences = JSON.parse(fs.readFileSync(path.join(dataDir, "sentences.json"), "utf8"));
    const wb = createPartialWordbooks();
    for (const id of BOOK_IDS) {
      if (id === DEFAULT_BOOK) continue;
      const pack = JSON.parse(fs.readFileSync(path.join(dataDir, "wordbooks", `${id}.json`), "utf8"));
      mergeSingleWordbook(wb, id as ExtraBookId, pack);
    }

    const honorificRe = /\b(?:Mr|Mrs|Ms|Dr|Prof|Sir|Lord|Lady|King|Queen|Prince|Princess|Captain|Uncle|Aunt|Saint|President|Mayor)\.?$/i;
    const placeholderRe = /\b(?:sb|sth|oneself|one's|somebody|something)\b/i;

    for (const bookId of BOOK_IDS) {
      const words = bookWords(bookId, legacyWords, wb);
      let sents: Sentences = { ...baseSentences };
      const extraPath = path.join(dataDir, "sentences", `${bookId}.json`);
      if (fs.existsSync(extraPath)) {
        sents = { ...sents, ...JSON.parse(fs.readFileSync(extraPath, "utf8")) };
      }

      let totalBuilt = 0;
      for (const w of words) {
        const q = buildAgentQuestion(w, words, sents, details);
        if (!q) continue;
        totalBuilt++;
        expect(q.options).toHaveLength(4);
        expect(new Set(q.options.map((o) => o.toLowerCase())).size).toBe(4);
        expect(q.options[q.correctIndex]).toBe(q.answer);

        // 1. 0 大小写泄题：4 个选项首字母大小写必须完全一致
        const ansUpper = /^[A-Z]/.test(q.answer);
        expect(q.options.every((o) => /^[A-Z]/.test(o) === ansUpper)).toBe(true);

        // 2. 0 词形屈折泄题：单句模式必须匹配原形词
        if (q.kind === "sentence") {
          expect(q.answer.toLowerCase()).toBe(w.w.toLowerCase());
        }

        // 3. 0 占位符 / 无中文脏短语
        if (q.kind === "phrase" || q.kind === "phrase-sentence") {
          expect(placeholderRe.test(q.answer)).toBe(false);
          expect((q.clueZh.match(/[\u4e00-\u9fff]/g) ?? []).length).toBeGreaterThanOrEqual(2);
        }

        // 4. 0 称谓人名误抠、0 全大写缩写误抠、0 中文线索直泄答案（独立正则校验，不依赖被测函数自身）
        const normAns = q.answer.toLowerCase().replace(/[’‘`]/g, "'").replace(/\s+/g, " ").trim();
        const normClue = q.clueZh.toLowerCase().replace(/[’‘`]/g, "'").replace(/\s+/g, " ").trim();
        const escAns = normAns.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
        expect(new RegExp(`(?<![a-z0-9-])${escAns}(?![a-z0-9-])`, "i").test(normClue)).toBe(false);
        if (q.kind === "sentence" || q.kind === "phrase-sentence") {
          expect(honorificRe.test(q.before.trimEnd())).toBe(false);
          expect(/^[A-Z]{2,}$/.test(q.answer)).toBe(false);
        }
      }
      expect(totalBuilt).toBeGreaterThan(1000);
    }
  }, 60_000);
});
