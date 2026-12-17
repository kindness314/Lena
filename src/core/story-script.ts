import type { StoryEnding } from "./types";

export const CHAPTERS = ["门缝里的信", "蓝柜的钥匙", "谁能替你落款", "雨停以前", "尾声"];

export const GLOSSARY = {
  return: ["退回；归还", "Return to sender 是邮务用语，意思是‘退回寄件人’。"],
  shelter: ["躲避风雨；避雨处", "Shelter from the rain 在这句中作动词，指找地方避雨。"],
  hold: ["暂留；推迟处理", "On hold 在分拣中表示暂缓寄送，等进一步指示。"],
  deliver: ["递送；送达", "Deliver a letter 强调把信送到目的地。"],
  remain: ["留下；仍然是", "Remain sealed 表示信应保持密封。"],
  withdraw: ["撤回；收回", "Withdraw permission 表示撤回之前给出的许可。"],
  receipt: ["收据；签收凭据", "A receipt 能证明交接已经发生。"],
  forward: ["转寄；转发", "Forward the mail 指把邮件从旧地址转到新地址。"],
  address: ["地址；收件人所在的地方", "An address to write to 是一个可以寄信的地址。"],
  hesitate: ["犹豫；迟疑", "Hesitate to ask 指想问却迟迟开不了口。"],
  witness: ["见证人", "Sign as a witness 是以见证人的身份签字。"],
  otherwise: ["否则；不然", "Unless she tells us otherwise 表示除非她另外给出指示。"],
  spare: ["备用的；多出来的", "A spare key 是备用钥匙。"],
  expect: ["预期；期待", "Don't expect an answer 表示别指望会收到答复。"],
} as const;

export type GlossaryWord = keyof typeof GLOSSARY;
export type StorySpeaker = "旁白" | "我" | "Lena" | "信纸";
export type StoryExpression = "calm" | "down" | "smile" | "think";
export type StoryLine = readonly [StorySpeaker, string, (StoryExpression | null)?];
export interface StoryChoice {
  label: string;
  to: string;
  requires?: readonly string[];
}
interface SceneText {
  chapter: number;
  backdrop: "night" | "day";
  location: string;
  lines: readonly StoryLine[];
}
export type StoryScene = SceneText & (
  | { next: string; choices?: never; ending?: never }
  | { choices: readonly StoryChoice[]; next?: never; ending?: never }
  | { ending: StoryEnding; next?: never; choices?: never }
);

export const ENDINGS: Record<StoryEnding, string> = {
  exchange: "可以写信的地方",
  archive: "留一盏灯",
  return: "寄件人自取",
};

export const STORY_START = "door";
export const STORY: Readonly<Record<string, StoryScene>> = {
  door: {
    chapter: 0, backdrop: "night", location: "旧馆玄关 · 周五晚",
    lines: [
      ["旁白", "旧馆明早交钥匙。公告贴得太高，整整一周，还是有人照常往窄门底下塞英语练习信。"],
      ["旁白", "九点十七，我来替母亲取落在值班桌上的保温杯。玄关堆着几摞刚挪出来的旧信。我开门带进一阵风，一只信封贴上鞋底，抬脚时拖出了一道湿墨痕。"],
      ["信纸", "If nobody is here, [return] to sender."],
      ["旁白", "信封上是我的字。五年前，老师让我们给未来的自己写一封英文信，我写完就把它忘了。右下角还有一行陌生的钢笔小字：给那个每次把雨伞放反的人。"],
      ["Lena", "先把脚抬起来。你站在我今晚唯一一份能用的交接清单上。", "calm"],
      ["旁白", "Lena从我鞋底抽走清单，把信封放在挂钟下面晾着。清单顶上夹着根旧木夹，背面还有我当年随手画的一颗星。"],
      ["我", "你怎么知道伞是我的？"],
      ["Lena", "架子只有六格，你每次都能让另外五把跟着滴水。那会儿你说你只是来 [shelter] from the rain。后来第一个来开门的总是你。", "smile"],
      ["旁白", "她的笑只到这句为止。门边堆着三只纸箱，箱口全朝着我。她用自己名字的第一笔在每张封条上签了字，一个人签了三遍。", "calm"],
      ["Lena", "蓝柜里还压着一批没人领的信。明早物业只收空房间。你能帮我把柜子打开吗？", "calm"],
    ],
    next: "key",
  },
  key: {
    chapter: 1, backdrop: "night", location: "旧馆玄关 · 九点半",
    lines: [
      ["旁白", "第一只箱子贴着 DELIVER，第二只贴着 RETURN，第三只写着 ON [hold]。她把第三只转了半圈，里头只躺着一块干净的蓝布。", "calm"],
      ["Lena", "练习纸可以碎。封过口的，能 [deliver] 就送，能退就退。没问过人的信先放第三箱。明早我只来得及送一趟。", "calm"],
      ["我", "你一直知道钥匙在哪儿？"],
      ["Lena", "老师以为是我留着。我一直以为你带去了外地。", "down"],
      ["旁白", "我的手已经伸到旧挂钟背面。胶带一碰就碎，钥匙落进掌心，比记忆里轻。我那时兼管信箱，最后一晚赶车，把备用钥匙粘在那里，只发了一句‘我先走了’。"],
      ["旁白", "我想起离家那天，手机亮了三次。发信人是她。前两条问钥匙；第三条只问我有没有赶上车，我在车窗映出来的黑里看完了，连‘赶上了’也没回。"],
      ["Lena", "啊。原来在伸手就能摸到的地方。", "down"],
      ["旁白", "她把蓝布叠小了一圈。我可以先解释那晚为什么消失，也可以先把钥匙交给她，把剩下的时间留给这些等了更久的信。"],
    ],
    choices: [
      { label: "把钥匙放到她手里，说清当年为什么没告别", to: "tell" },
      { label: "先分拣信件，把自己的事留到以后", to: "sort" },
    ],
  },
  tell: {
    chapter: 1, backdrop: "night", location: "旧馆玄关 · 蓝柜前",
    lines: [
      ["我", "我爸临走前要我留下。我答应了，第二天还是走了。你来问钥匙，我怕再听见一句‘留下’，就把消息按掉了。后来你问我赶上没有，我更不知道该怎么解释。", "down"],
      ["Lena", "我倒想过要拦你。那天我煮了两碗面，第二碗一直泡着。等你回一句到了，我就能去把它倒掉。", "down"],
      ["我", "到了。晚了五年还是想告诉你。"],
      ["旁白", "她抬手，钥匙齿压进我的掌心。我以为她要把钥匙收回去，她却拉着我的手把它拧进锁里。"],
      ["Lena", "下次话不好说的时候，先告诉我这一句。", "calm"],
    ],
    next: "ledger",
  },
  sort: {
    chapter: 1, backdrop: "night", location: "旧馆玄关 · 蓝柜前",
    lines: [
      ["我", "把门边这些先排好吧，能找到人的先打电话。柜子我来开。", "down"],
      ["Lena", "好。记得最后看一眼背面。有些人把收件地址写错了，又在背面贴了一遍。", "calm"],
      ["旁白", "我们各拿一根晾袜子的木夹夹湿信。过了一会儿，她把清单上那根有星的递给了我，说弹簧比较松，轻一点。"],
      ["旁白", "那晚的事从嘴边退回去。门边的湿信渐渐有了次序，只要下一封还有事可做，我就知道手该放在哪里。"],
    ],
    next: "ledger",
  },
  ledger: {
    chapter: 2, backdrop: "night", location: "旧馆玄关 · 十点十二",
    lines: [
      ["旁白", "柜门开到一半就卡住了。我用母亲那只空保温杯垫着柜脚，里面一层倒下来的信被Lena接了个满怀。最上面一封是秋子的。记得她写得总是很慢，英文名字底下要描出两道平行线。", "calm"],
      ["信纸", "To my daughter. Please let this [remain] sealed until she asks for it."],
      ["旁白", "清单上却打着‘公开展出’的铅笔勾。五年前最后一个开放日是我登记的，活动老师说白色贴纸都是展品，我就一排勾了过去。白贴纸下，居然还有一小片红。"],
      ["Lena", "红色是本人撤回。她把信拿走，隔天又悄悄放了回来。我答应她只替她保管。", "down"],
      ["我", "你可以改清单。我给社区的人打电话。"],
      ["Lena", "先等一下。秋子留的是不接电话的号码，只收短信。她有权 [withdraw] permission，也有权暂时什么都不决定。", "think"],
      ["旁白", "Lena把她自己的信也从展出栏里抽出来。‘请签下想念的人’是我写在白贴纸上的班级游戏题。她当年在题目旁画了一个问号。我现在才看见，问号下面还有一行小得挤不下去的字：写了就要让大家看吗？"],
      ["Lena", "明早我去陌生的城市报到。今晚再不把这份清单交出去，我怕自己连离开一晚都要写申请。", "down"],
      ["旁白", "现在能做的有两件。可以一起写一份允许寄件人逐项确认的交接单，也可以先按已有的约定撤下全部待确认件，各自完成能做的交接。"],
    ],
    choices: [
      { label: "先问她要不要一起改交接单，再逐个向寄件人确认", to: "consent" },
      { label: "撤下待确认的信，交接单只登记已经获准的部分", to: "inventory" },
    ],
  },
  consent: {
    chapter: 2, backdrop: "night", location: "旧馆玄关 · 蓝柜前",
    lines: [
      ["我", "你要不要一起写？我来承认那一栏是谁填错的。你定下哪些问题值得问。", "down"],
      ["Lena", "我写第一条：可以不回答。第二条：不用说明理由。剩下的，你来写。", "calm"],
      ["旁白", "秋子回了两个字：等我。过了一分钟又发来一句：门口拿，不用进来。我们把她那栏空着，给她留了一张可签可不签的 [receipt]。"],
      ["Lena", "还有我的。你替我把旧清单上那行钩划掉就好。写给谁，等过了今晚我自己选。", "smile"],
    ],
    next: "morning",
  },
  inventory: {
    chapter: 2, backdrop: "night", location: "旧馆玄关 · 蓝柜前",
    lines: [
      ["我", "把红贴纸和拿不准的都拿下来，只数已经签过字的。今晚先让柜子空出来，我给待领的单独找地方。", "down"],
      ["Lena", "好。秋子的地址别抄。我给她发个领件时间，然后留张空的 [receipt] 给她。", "calm"],
      ["旁白", "Lena在临时清单底部签下自己的名字，夹好红签件。她把自己的信收回包里，那张曾经请人写下想念的白贴纸，被她沿折痕一点一点揭净。"],
      ["旁白", "我托着垫柜脚的保温杯，看她在锁坏了一半的蓝柜门上贴一小张纸：‘已清空。请勿投递。’"],
    ],
    next: "morning",
  },
  morning: {
    chapter: 3, backdrop: "day", location: "旧馆玄关 · 周六清晨",
    lines: [
      ["旁白", "雨细下去的时候，我趴在箱子上睡着了。醒来，玄关的灯已经换过一盏。Lena把保温杯搁在我手边，里面有温水，杯底那点昨夜留下的铁锈味没有洗掉。", "calm"],
      ["旁白", "秋子的红签信少了一封。清单上空着的那格多了两道平行的细线。她来过，没叫醒我。门一开一合，上面的铃都没响。"],
      ["Lena", "第一箱物业代寄。剩下的，邮局说可以 [forward]，但信封上不能只写‘到时候再说’。街角书店愿意借一个柜格，退件也还来得及送。", "calm"],
      ["旁白", "她在门内把外套扣到第二颗，留最上面那颗不扣。小时候也总这样，说那一颗一扣，坐车就想吐。"],
      ["Lena", "你那封信的名字被水洇了，雨伞那一行是我补的。你当年说到了新的地方再拆。雨停以前，我本来只打算问你的新 [address]，把它寄过去。", "down"],
      ["我", "你现在还想问吗？"],
      ["Lena", "我想先听听，你今天想把它带到哪里。", "think"],
      ["旁白", "交钥匙的人在门外踩了两下垫子。我把自己的信、待领的箱子和杯子排成一行，腾出桌上一块能写字的地方。"],
    ],
    choices: [
      { label: "问她愿不愿意交换新地址", to: "exchange", requires: ["tell", "consent"] },
      { label: "把信带回家，和她把这场告别说完", to: "return" },
      { label: "把待领箱送到书店，留下一个收件的地方", to: "archive" },
    ],
  },
  exchange: {
    chapter: 4, backdrop: "day", location: "旧馆玄关 · 交钥匙之前",
    lines: [
      ["我", "你愿意交换地址吗？我能写，也愿意收。哪天不想写了，告诉我就行。", "calm"],
      ["Lena", "我怕我会 [hesitate]，尤其是开头一句。你以前写 Dear 写得特别大，下面一个字都没有。", "smile"],
      ["我", "那就从‘到了’开始。书店的地址写在箱子上，你的写在给我的纸上。"],
      ["旁白", "她剪下交接单多出来的半条纸。写完各自的地址，她把纸合起来，纸沿正好盖住另一半地址。我那时才明白，她想和谁继续写信，跟这间房要不要空出来，是两件都能由她来决定的事。"],
      ["旁白", "十天后，信箱里有张车站卖的明信片。正面没有题词，背面只有一句：I got here. 第二天，我回了第一封信，老老实实写了三行，连错掉的日期也没涂。", null],
      ["旁白", "过了一个多月，她说周末有空回来，问我街角的面摊是不是还开着。我买了两份面，把第二份的汤分开装。她到的时候，面还没泡软。"],
    ],
    ending: "exchange",
  },
  archive: {
    chapter: 4, backdrop: "day", location: "旧馆玄关 · 交钥匙之前",
    lines: [
      ["我", "我想送待领箱去书店。我们俩的信都自己拿好，剩下这箱得有人说得清去哪里找。", "calm"],
      ["Lena", "那我签作 [witness]，你签接收人。书店周二关门，记得把营业时间写上。", "calm"],
      ["旁白", "书店老板要把柜格正面涂成蓝色。我求他留一角没上漆，方便红签的信条一眼看得见。头两周有人来问旧馆还开不开，我说开不了，柜子里的事可以在这里办。", null],
      ["旁白", "第三个周二，老板坐在门口换灯泡。我刚想提醒他今天不营业，看见秋子站在他的梯子下面，身边站了一个年轻女人。那个女人抱着一封信，问我有没有剪刀。"],
      ["旁白", "我递东西过去时，她已经用指甲慢慢划开了信口。秋子扶着梯子，没有催她。那天我第一次把打烊时间往后改了半小时。"],
      ["旁白", "我给Lena发了张灯亮起来的照片。她直到晚上才回：‘你也该回家了。钥匙带好。’我把那根画着星的木夹留在了柜格里。"],
    ],
    ending: "archive",
  },
  return: {
    chapter: 4, backdrop: "day", location: "旧馆玄关 · 交钥匙之前",
    lines: [
      ["我", "我想把这封带回家。你当年问我赶上车没有，我赶上了。今天也希望你赶得上。", "calm"],
      ["Lena", "那我替你把箱子送到书店。你不用追来，unless I tell you [otherwise]。还有，我讨厌赶车的时候被人看着跑。", "smile"],
      ["旁白", "我听懂了，往后退了一步。她走了两步又转回来，从我手里取过那把 [spare] key，系在公用的钥匙圈上。原来最后还有一件事可以一起做好。"],
      ["旁白", "回家后我把信拆在厨房。五年前的我用整页纸写一个愿望：有一天不必为了留下来而道歉。母亲坐在桌子对面，问我今晚吃不吃。", null],
      ["我", "吃。明天我还在。"],
      ["旁白", "后来有人给我看旧馆改造的照片，门缝让新门槛填上了。我在自己的信末尾加了两句：I don't [expect] an answer. I wanted you to know. 寄件人、收件人都写自己。这次我总算想好了往哪儿送。"],
    ],
    ending: "return",
  },
};
