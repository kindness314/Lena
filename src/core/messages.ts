import type { Lookup, Msg, Sentences, State, Word, WordState } from "./types";
import { isTouched } from "./progress";
import { makeRng, shuffled } from "./random";

export function cleanZh(zh: string): string {
  const first = zh.split(/[\n;；]/)[0].trim();
  return first.replace(/^[a-z]+\.\s*/i, "").trim() || zh.trim();
}

/** 将词典里的多义释义（以 ; / ； / 换行 分隔）解析为去重后的义项列表。 */
export function parseWordSenses(rawZh?: string): string[] {
  if (!rawZh) return [];
  const seen = new Set<string>();
  const out: string[] = [];
  for (const part of rawZh.split(/[\n;；]+/)) {
    const cleaned = part.replace(/^[a-z]+\.\s*/i, "").trim();
    if (!cleaned || seen.has(cleaned)) continue;
    seen.add(cleaned);
    out.push(cleaned);
  }
  return out;
}

/** 返回某个单词的全部去重中文义项（融合 lookup 全量多义、人工校订释义与回退释义）。 */
export function wordAllSenses(
  word: string,
  lookup: Record<string, Lookup>,
  fallbackZh?: string,
): string[] {
  const seen = new Set<string>();
  const out: string[] = [];
  const add = (raw?: string) => {
    for (const sense of parseWordSenses(raw)) {
      if (seen.has(sense)) continue;
      seen.add(sense);
      out.push(sense);
    }
  };
  add(reviewedDefinitions.get(word));
  if (Object.hasOwn(lookup, word)) add(lookup[word]?.zh);
  add(fallbackZh);
  return out;
}

/** 返回除当前考查主释义 `primaryZh` 之外的其他义项，用于在聊天反馈中展示“一词多义”。 */
export function extraWordSenses(
  word: string,
  primaryZh: string,
  lookup: Record<string, Lookup>,
  fallbackZh?: string,
): string[] {
  const primaryParts = new Set(
    primaryZh
      .split(/[，、,；;\s]+/)
      .map(s => s.trim())
      .filter(Boolean),
  );
  const primaryClean = primaryZh.trim();
  return wordAllSenses(word, lookup, fallbackZh).filter(sense => {
    if (sense === primaryClean) return false;
    const parts = sense.split(/[，、,]+/).map(s => s.trim()).filter(Boolean);
    if (parts.length > 0 && parts.every(p => primaryParts.has(p))) return false;
    return true;
  });
}

/**
 * 从真语料例句库中挑选一句“中文译文命中当前词书主释义（≥2 汉字）”的展示例句，
 * 避免多义词在展示时优先落到语义完全不同的例句上。
 */
export function findSenseMatchedExample(
  word: string,
  targetZh: string,
  sentences: Sentences,
): { en: string; zh: string } | undefined {
  if (!Object.hasOwn(sentences, word)) return undefined;
  const list = sentences[word];
  if (!list?.length) return undefined;
  const glosses = targetZh
    .split(/[，、,；;（(）)\s]+/)
    .map(s => s.trim())
    .filter(s => /^[\u4e00-\u9fa5]{2,}$/.test(s));
  if (!glosses.length) return undefined;
  for (const [en, zh] of list) {
    if (!en || !zh) continue;
    if (glosses.some(g => zh.includes(g))) return { en, zh };
  }
  return undefined;
}

function posKey(w: Word): string {
  return (w.pos || "").split(":")[0].trim() || "?";
}

interface PoolPosIndex {
  len: number;
  first: Word | undefined;
  last: Word | undefined;
  byPos: Map<string, Word[]>;
}

const poolPosIndexCache = new WeakMap<Word[], PoolPosIndex>();

function posBucketsForPool(pool: Word[]): Map<string, Word[]> {
  const cached = poolPosIndexCache.get(pool);
  if (cached && cached.len === pool.length && cached.first === pool[0] && cached.last === pool[pool.length - 1]) {
    return cached.byPos;
  }
  const byPos = new Map<string, Word[]>();
  for (const w of pool) {
    const k = posKey(w);
    let bucket = byPos.get(k);
    if (!bucket) {
      bucket = [];
      byPos.set(k, bucket);
    }
    bucket.push(w);
  }
  poolPosIndexCache.set(pool, { len: pool.length, first: pool[0], last: pool[pool.length - 1], byPos });
  return byPos;
}

function pickDistractors(word: Word, pool: Word[], count: number, seed: string, answer: string): string[] {
  const key = posKey(word);
  const answerParts = new Set(answer.split(/[，、,；;]/).map(s => s.trim()).filter(Boolean));
  const seen = new Set<string>([answer]);
  const out: string[] = [];

  const tryAdd = (cand: Word): boolean => {
    if (cand.w === word.w) return false;
    const zh = cleanZh(cand.zh);
    if (!zh || seen.has(zh)) return false;
    if (zh.split(/[，、,；;]/).some(part => { const p = part.trim(); return p === answer || answerParts.has(p); })) return false;
    seen.add(zh);
    out.push(zh);
    return out.length >= count;
  };

  const sampleFrom = (list: Word[], subSeed: string): boolean => {
    const n = list.length;
    if (n === 0) return false;
    const rand = makeRng(subSeed);
    if (n <= 48) {
      for (const cand of shuffled(list, subSeed)) {
        if (tryAdd(cand)) return true;
      }
      return false;
    }
    const probes = Math.min(n, Math.max(count * 12, 36));
    const tried = new Set<number>();
    for (let p = 0; p < probes; p++) {
      const idx = Math.floor(rand() * n);
      if (tried.has(idx)) continue;
      tried.add(idx);
      if (tryAdd(list[idx]!)) return true;
    }
    // 极罕见冲突下从确定性起点线性补齐，保证绝不少选
    const start = Math.floor(rand() * n);
    for (let step = 0; step < n; step++) {
      const idx = (start + step) % n;
      if (tried.has(idx)) continue;
      if (tryAdd(list[idx]!)) return true;
    }
    return false;
  };

  const sameBucket = posBucketsForPool(pool).get(key) ?? [];
  if (!sampleFrom(sameBucket, seed + ":same")) {
    sampleFrom(pool, seed + ":other");
  }
  return out;
}

type ContextExample = readonly [english: string, chinese: string, sense: string];

const writtenExamples = new Map<string, ContextExample>([
  ["the", ["You left a notebook here. I put the notebook beside your bag.", "你有本笔记本落在这儿了。我把那本笔记本放在你包旁边了。", "特指前面提过的事物"]],
  ["be", ["The hall looks empty now, but it will be busy after school.", "礼堂现在空着，不过放学后会很热闹。", "表示处于某种状态"]],
  ["and", ["I brought some paper and a box of crayons. Want to help me make a sign?", "我带了些纸和一盒彩色蜡笔。要帮我做块牌子吗？", "和，连接并列项"]],
  ["of", ["The lid of the paint box is still wet. Hold it by the edges.", "颜料盒的盖子还湿着。拿的时候捏住边缘。", "……的，表示所属关系"]],
  ["a", ["Could you bring me a pencil? Any pencil will do.", "能给我拿一支铅笔吗？哪支都行。", "表示任意一个同类事物"]],
  ["in", ["Your ticket is in the front pocket of your bag. I put it there so you wouldn't lose it.", "你的票在包的前袋里。我把它放在那里，免得你弄丢。", "在……里面"]],
  ["to", ["I'm walking to the library. Want to come with me?", "我正走去图书馆。要一起吗？", "表示朝向某个地方"]],
  ["have", ["I have a spare ticket if you want to see the show with us.", "如果你想和我们一起看演出，我还有一张多出来的票。", "有"]],
  ["government", ["The local government paid for the new bus shelter. We asked the council about it last winter.", "新公交候车亭是当地政府出资建的。去年冬天我们就向议会问过这件事。", "政府"]],
  ["system", ["The library's new booking system lets you reserve a desk on your phone.", "有了图书馆新的预约系统，你可以用手机预约座位。", "系统"]],
  ["state", ["I rang the landlord about the state of the stairs. Two of the steps were loose.", "我打电话跟房东说了楼梯的状况，有两级台阶松了。", "状况"]],
  ["might", ["The last bus might be late. Can we wait inside until it comes?", "末班车也许会晚点。我们能在里面等它来吗？", "可能，也许"]],
  ["part", ["I missed the first part of the talk. Did she say why the station had closed?", "我错过了讲座开头那部分。她有没有说车站为什么关了？", "部分"]],
  ["however", ["The seats by the window looked great. However, the sun was in our eyes the whole way.", "靠窗的座位看起来不错。不过，一路上阳光都照得我们睁不开眼。", "然而，不过"]],
  ["area", ["The back room is our quiet study area. If you need to talk, let's sit out here.", "后面那间是安静的自习区。要聊天的话，我们就坐外面吧。", "区域"]],
  ["against", ["I left your bike leaning against the wall. It kept falling over by the door.", "我把你的自行车靠墙放了。放门口它老是倒。", "靠着，贴着"]],
  ["on", ["I left my passport on the counter. Could you hand it to me before we go?", "我把护照落在柜台上了。出发前你能递给我吗？", "在……上面"]],
  ["say", ["What did the driver say about the shuttle? I couldn't hear him over the traffic.", "司机怎么说接驳车的事？路上太吵，我没听见他说什么。", "说"]],
  ["as", ["I used my jacket as a pillow on the train. It was more comfortable than I expected.", "在火车上我拿外套当枕头，比预想的舒服。", "作为，当作"]],
  ["go", ["If we go now, we'll be at the pier before the ferry leaves.", "要是现在走，渡轮出发前我们就能到码头。", "去，出发"]],
  ["all", ["I checked all three departure boards. None of them mentions the late ferry.", "三块出发信息板我都看过了，没有一块提到晚点的渡轮。", "全部，所有"]],
  ["get", ["Could you get two tickets while I find out which platform we need?", "我去问要去哪个站台，你能买两张票吗？", "取得，买到"]],
  ["make", ["Let's make a list of the places we can reach without a car.", "我们列个清单吧，看看不开车能去哪些地方。", "制作，写出"]],
  ["can", ["I can read the handwritten notes, but I need you to check the dates.", "我能看懂手写笔记，不过得请你核对日期。", "能，可以"]],
  ["way", ["Is there a quicker way to scan these pages? The feeder keeps getting stuck.", "有没有更快的办法扫描这些纸？进纸器总是卡住。", "方法"]],
  ["well", ["You explained the results really well. I finally see why the second number is lower.", "你把结果解释得真好。我终于明白第二个数字为什么更低了。", "好，出色地"]],
  ["down", ["The reading room is just down the stairs. Wait there and I'll bring the folder.", "阅览室就在楼梯下边。你到那儿等，我把文件夹带来。", "向下，往下"]],
  ["even", ["I brought the whole box. I even saved the envelopes with nothing inside.", "我把整箱都带来了，连里面空空的信封都留着。", "甚至，连……都"]],
  ["still", ["Are you still using the scanner? I'll need it when you're done.", "你还在用扫描仪吗？你用完我也要用。", "仍然，还"]],
  ["mean", ["What do you mean by ‘restricted’? Am I allowed to read the letters here?", "你说的‘限制查阅’是什么意思？我能在这里看这些信吗？", "意思是，指的是"]],
  ["house", ["The donor kept these letters in her house for forty years before she gave them to us.", "捐赠者把这些信放在自己家里四十年，后来才交给我们。", "房子，住宅"]],
  ["hymn", ["I stopped at the record shop on my way home. They were playing an old hymn I hadn't heard since I was a kid.", "我回家路上去了趟唱片店。他们在放一首老圣歌，我从小到大就没再听过那首。", "圣歌"]],
  ["orchestra", ["I thought it was just a piano at first. Then the whole orchestra came in.", "起初我以为只有钢琴。后来整个管弦乐团都加入了。", "管弦乐团"]],
  ["vowel", ["I can make out most of the lyrics, but she holds that last vowel for so long I lose the word.", "歌词大多听得清，但她把最后那个元音拖得太长，我听不出那个词了。", "元音"]],
  ["articulate", ["The owner could hear something wrong with the recording, but he couldn't articulate what it was.", "店主听得出录音有问题，却说不清到底哪里不对。", "清楚表达"]],
  ["publicity", ["The band put up a handwritten sign. That was all the publicity they could afford.", "乐队贴了张手写告示。他们只负担得起这种宣传。", "宣传"]],
  ["fame", ["She found fame years later, but the owner still remembers her playing to five people in the shop.", "她多年后才出了名，但店主还记得她在店里给五个人演奏的样子。", "名声"]],
  ["popularity", ["The song's popularity surprised the owner. He'd only ordered two copies, and both sold before lunch.", "那首歌这么受欢迎，店主也没想到。他只订了两张，中午前就都卖掉了。", "受欢迎程度"]],
  ["entertain", ["The guitarist told stories to entertain everyone while the owner looked for a spare cable.", "店主去找备用线时，吉他手给大家讲故事逗乐。", "逗乐"]],
]);

// An approved sense belongs to an exact sentence. A gloss appearing somewhere
// in its translation says nothing about which English word it translates.
const reviewedSenses = new Map<string, Readonly<Record<string, string>>>([
  ["advanced", { "The military power of this country is very advanced.": "先进" }],
  ["bank", { "We sat on the bank.": "堤岸" }],
  ["crack", { "I can crack the password of this box.": "破译" }],
  ["interpret", { "How do you interpret these words?": "解释" }],
  ["interpretation", { "It is subject to interpretation.": "解释" }],
  ["magnificent", { "Life is a magnificent gown full of lice.": "华美" }],
  ["pastime", { "Playing cards is a popular pastime.": "消遣" }],
  ["perch", {
    "Should we order the steamed perch or the beef with oyster sauce?": "鲈鱼",
    "The blue bird is perched on a branch, singing cheerfully.": "栖息",
  }],
  ["propose", {
    "The young man decided to propose to her.": "求婚",
    "I'm going to propose to her.": "求婚",
  }],
  ["rap", { "Do you like rap?": "饶舌音乐" }],
  ["soar", { "The birds soar in the air.": "飞翔", "The value of the yen has soared.": "大幅上升" }],
]);

const reviewedDefinitions = new Map([
  ["propose", "提出，提议；求婚"],
  ["whereby", "借此，通过这种方式"],
]);

function findExample(word: string, sentences: Sentences, original?: string): ContextExample | undefined {
  const written = writtenExamples.get(word);
  if (written && (original === undefined || original === written[0])) return written;
  const reviewed = reviewedSenses.get(word);
  if (!reviewed || !Object.hasOwn(sentences, word)) return undefined;
  for (const [english, chinese, source] of sentences[word]) {
    if (source && source !== "tatoeba") continue;
    if (original !== undefined && english !== original) continue;
    if (chinese.trim() && Object.hasOwn(reviewed, english)) return [english, chinese, reviewed[english]];
  }
  return undefined;
}

export function isVerifiedChatExample(msg: Msg, sentences: Sentences): boolean {
  if (!msg.en || !msg.exampleZh) return false;
  const example = findExample(msg.w, sentences, msg.en);
  return example?.[1] === msg.exampleZh && example[2] === msg.zh;
}

function questionContent(word: Word, sentences: Sentences): Pick<Msg, "en" | "exampleZh" | "zh"> {
  const example = findExample(word.w, sentences);
  if (example) return { en: example[0], exampleZh: example[1], zh: example[2] };
  return { en: "", zh: cleanZh(reviewedDefinitions.get(word.w) ?? word.zh) };
}

function questionOptions(word: Word, pool: Word[], answer: string, seed: string): Pick<Msg, "opts" | "correct"> {
  const opts = shuffled([answer, ...pickDistractors(word, pool, 3, seed, answer)], seed + ":" + word.w);
  return { opts, correct: opts.indexOf(answer) };
}

export function makeMsg(
  word: Word,
  pool: Word[],
  sentences: Sentences,
  seed: string,
): Msg {
  const content = questionContent(word, sentences);
  return {
    id: `${word.w}:${seed}`,
    w: word.w,
    ph: word.ph,
    ...content,
    ...questionOptions(word, pool, content.zh, seed),
  };
}

export function refreshPendingChatExamples(chat: State["chat"], words: Word[], sentences: Sentences): boolean {
  let changed = false;
  for (let i = chat.idx; i < chat.msgs.length; i++) {
    const msg = chat.msgs[i];
    if (msg.picked !== undefined) continue;
    const word = words.find(candidate => candidate.w === msg.w);
    if (!word) {
      if (!msg.en && !msg.exampleZh) continue;
      msg.en = "";
      delete msg.exampleZh;
      changed = true;
      continue;
    }
    const content = questionContent(word, sentences);
    if (msg.en === content.en && msg.exampleZh === content.exampleZh && msg.zh === content.zh) continue;
    chat.msgs[i] = {
      id: msg.id, w: word.w, ph: word.ph,
      ...content,
      ...questionOptions(word, words, content.zh, msg.id),
    };
    changed = true;
  }
  return changed;
}

export interface BuildInput {
  now: number;
  words: Word[];
  sentences: Sentences;
  wordsState: Record<string, WordState>;
  quota: number;
  newCap: number;
  seed: string;
  /** 六级按聊天主题选词，其余词书使用整册词汇；主题池耗尽时回落到整本词书。 */
  themeWords?: string[];
  /** 持久生词本优先出词（未学过的新词优先占用每日新词名额）。 */
  inboxWords?: Word[];
}

export function buildDay(input: BuildInput): Msg[] {
  const { now, words, sentences, wordsState, quota, newCap, seed } = input;
  const wordState = (key: string): WordState | undefined => (Object.hasOwn(wordsState, key) ? wordsState[key] : undefined);
  const due = words
    .filter((w) => {
      const s = wordState(w.w);
      return s !== undefined && isTouched(s) && s.due <= now;
    })
    .sort((a, b) => wordState(a.w)!.due - wordState(b.w)!.due || a.w.localeCompare(b.w));

  const fresh: Word[] = [];
  const freshSet = new Set<string>();
  const tryAddFresh = (w: Word | undefined): void => {
    if (!w || fresh.length >= newCap || freshSet.has(w.w)) return;
    const s = wordState(w.w);
    if (!s || !isTouched(s)) {
      fresh.push(w);
      freshSet.add(w.w);
    }
  };

  for (const w of input.inboxWords ?? []) {
    tryAddFresh(w);
  }

  const theme = input.themeWords;
  if (theme) {
    const wordMap = new Map(words.map((w) => [w.w, w]));
    for (const key of theme) {
      if (fresh.length >= newCap) break;
      tryAddFresh(wordMap.get(key));
    }
  }
  // 主题池耗尽或未设主题池时，统一从当前词书补足每日新词名额
  for (const w of words) {
    if (fresh.length >= newCap) break;
    tryAddFresh(w);
  }

  // 新词先占住自己的名额，到期词只填剩下的位置；装不下的到期词交给复习页连刷。
  // 新词名额可能大于当日总条数（设置里 newCap 只受 1..20 约束），所以这里再按 quota 收口。
  const freshPick = fresh.slice(0, quota);
  const dueLimit = quota - freshPick.length;
  const picked: Word[] = [];
  for (const w of due) {
    if (picked.length >= dueLimit) break;
    picked.push(w);
  }
  picked.push(...freshPick);
  return picked.map((w) => makeMsg(w, words, sentences, seed));
}
