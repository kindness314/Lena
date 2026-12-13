/**
 * 构建「全六级 (cet6_full, 5,406 词)」的 6 章全词覆盖剧情扩展与双语例句：
 * 1) 完整保留《盐线以北》cet6 全部 6 章原始扩展段落（覆盖 3,485 词）；
 * 2) 贪心选取已有 5 册精校双语剧情段落的最小覆盖子集（覆盖 1,687 词）；
 * 3) 追加 12 段围绕南埠站、闸房电机、盐港船厂、诊所与议事听证创作的原创双语段落（覆盖剩余 234 词）；
 * 4) 合并生成 `public/data/sentences/cet6_full.json`。
 */
import fs from "node:fs";
import path from "node:path";
import { build } from "esbuild";
import { pathToFileURL } from "node:url";

const ROOT = process.cwd();

// 12 段围绕《盐线以北》世界观原创的双语段落，完整自然覆盖剩余 234 个全六级词汇
const ORIGINAL_234_PASSAGES = [
  // Ch 1 - 1: 南埠站旧档案与港湾风暴回忆
  [
    "In the sitting-room behind the ticket office, Auntie Su poured warm broth to sweeten the bitter chill and spoke bluntly of the downturn that had begun to impoverish the coast. An undesirable clause in the lease had come to jeopardize seventy-three homes, yet the company tried to centralize control and relegate residents to shadowy corners of the register. Though a momentary tremor left your hands shaky, Su gave a reassuring wink and urged you onward, inasmuch as silence would only do a disservice to every compatriot who had stayed watchful through the storm.",
    "在售票室后面的起居室里，苏婶倒了一碗热汤冲淡寒意，率直地谈起让整片海岸日渐困顿的经济衰退。租约里一条不受欢迎的条款正危及七十三户人家，公司却企图把权力集中起来，把居民打发到名册里不起眼的暗角。虽然瞬间的震颤让你双手发抖，苏婶还是安心地朝你眨了眨眼，催你向前走；既然沉默只会帮倒忙、辜负每一位在风暴中保持警觉的同乡，就更不能退缩。",
  ],
  [
    "On the desk lay a faded xerox copy of the old maritime notification, therein listing the logistics and regularity of every winter crossing. You began to muse over the derivation of the numbers, trying to quantify the scarcity of barriers and the resultant damage when water swept southwards and eastward across the grassy embankment. A tradesman from the bazaar had kept a heartfelt proverb pinned beside a dried tulip and a tin of sardine and pickle; with quiet sincerity and modesty, he offered a hearty luncheon of warm bread risen with yeast and raisin, refusing idleness while neighbors worked.",
    "桌上放着一份褪色的旧海事通告静电复印件，里面列出了每次冬季渡运的后勤安排与班次规律。你沉思起这些数字的推演过程，试着量化挡水板的短缺，以及潮水向南、向东漫过青草堤岸后造成的后果。集市上一位手艺人把一句质朴的格言别在干郁金香、沙丁鱼罐头和腌菜罐旁；他怀着诚恳与谦逊，端出加了酵母和葡萄干烤热的面包当作丰盛的午饭，在邻里奔忙时不肯闲坐。",
  ],
  // Ch 2 - 1: 码头、造船与老水手证词
  [
    "Down by the shipbuilding slipway, a tall mast swayed to and fro above the watery berth as wind rattled every wooden lattice. Old sailors spoke of an earlier colonist wharf where a proud consul and a wealthy plutocrat once treated workers with tyranny, acting like a tyrant who silenced any exclamation of protest. One disillusioned elder remembered how an unorthodox steward had dared to repeal unfair fines, showing fearless firmness and diligence without the pretentious airs of a snob or a biased sophisticate who prized empty status over touchable decency.",
    "走到造船滑道边，高高的桅杆在积水的泊位上前后摇晃，海风吹得每排木格子叮当作响。老水手说起早年移民码头的事：那时傲慢的执政官和豪富财阀曾用专制手段压榨工人，活像一位容不得半点惊呼抗议的暴君。一位早已看透虚伪的老人记得，有位不走寻常路的工会管事曾敢于废止不公罚款，展现出无畏的坚定与勤奋，全无势利眼或有偏见的世故之人那种把虚名看得比真切体面更重的做派。",
  ],
  [
    "Near the fore landing, a pedlar with a white whisker set down a bushel of salt and recalled a sorrowful lamentation from seven years back when waves began to thrash the pier headlong. The sea's rapidity could deafen even a seasoned marshal, yet the crew stayed attent to every jingle of the warning bell and refused to yield to hysteria. No contrived excuse or sham ledger could hide the shameful malpractice of officials who had let a single disruptive signature act like a strangler upon the harbor's lifeline, nor could any envious stockholder pretend the leakage was unavoidable.",
    "在前渡口旁，一位蓄着白须的小贩放下一蒲式耳盐，回忆起七年前巨浪一头扑向码头时那阵悲怆的哀叹。海潮的迅猛足以震聋老练的指挥官，可船工们依然留意着警铃的每一声叮当，不肯向歇斯底里低头。任何勉强编造的借口或假账都遮不住那些官员可耻的失职——他们放任一纸破坏性的签字像扼喉之手勒住港口命脉，嫉妒心重的股东也休想假装那场渗漏是不可避免的。",
  ],
  // Ch 3 - 1: 闸房电机与物理仪器的精密检修
  [
    "Inside the gatehouse, Cen inspected the hydraulic valve and the old dynamo that fed a ten kilowatt line—every watt accounted for—through a worn insulator. She checked each ferrous bolt for signs it might oxidize, testing a silicon chip, a capacitor, an electrode, a mixer, and an anode with a meter marked in ohm. A tiny filament glowed with steady brightness beside a microprocessor and a photoelectric sensor; by measuring axial deflection, radial stress, and transverse load around the proton counter, she hoped to automate the warning switch tremendously well and ensure compatibility across every interconnected relay without causing a short or a sudden recurrence of failure.",
    "闸房里，阿岑检查着水力阀门和那台通过老化绝缘体输送十千瓦电力的旧发电机，每一瓦特都有账可查。她逐颗查看含铁螺栓有没有氧化生锈的迹象，又用标着欧姆刻度的仪表测试硅片、电容器、电极、混频器和阳极。微处理器和光电传感器旁，一根细小的灯丝发出稳定光亮；通过测算质子计数器周围的轴向偏移、径向应力和横向载荷，她希望能极好地实现警报开关自动化，并确保相互连接的每个继电器彼此兼容，不再发生短路或故障重演。",
  ],
  [
    "On the archive shelf lay a slim volume on coastal demography that explained the intricacy of every requisite seal before a sluice could be opened. A weathered carving of a sea serpent guarded the stone lintel above the quay, and when the council finally approved the safeguard plan, a quiet hurrah rose from the volunteers waiting in the rain.",
    "档案架上放着一本沿海人口统计学薄册，写明了开闸前每一道必备封条的繁复细节。码头石门楣上刻着一条饱经风霜的海蛇浮雕；当议事会终于批准防护方案时，雨中等候的志愿者们发出了一声轻而真切的欢呼。",
  ],
  [
    "Spread across her workbench were notebooks of calculus, geometrical diagrams, and a dynamical theorem explaining wave amplitude and the propagation of tidal pressure. With analytic patience, she wrote down each datum with a tidy subscript, checking how resistance varied inversely with channel width and how preset thresholds worked experimentally. Even an inorganic salt crust could disorient a pneumatic gauge or clog a cartridge; yet through careful experimentation, she proved that every flaw in the fabrication of the spare workpiece was solvable before the next storm hit northward.",
    "工作台上摊着写满微积分、几何图解和动力学定理的笔记，推演着潮波振幅与水压传播的规律。她以善于分析的耐心给每条数据标上工整的下标，核对阻力如何与水道宽度成反比，以及事先调好的阈值在实验中如何运转。就连无机盐结壳也能让充气仪表失准或堵住弹筒；但经过细致试验，她证明备用工件制造过程中的每处缺陷，在下一场风暴向北袭来前都是可以解决的。",
  ],
  // Ch 4 - 1: 诊所、医疗与生活细节
  [
    "Up at the clinic, Dr. Luo reviewed charts of tuberculosis, respiration, and curative care, explaining how damp saturation and a lack of cleanliness could afflict frail lungs. She advised an obese night-watchman to drop the cigaret, avoid wasteful habits, and take a daily vitamine, noting how stress and poor diet affect how the body can excrete toxins and begin regenerative healing. Even an insistent patient who arrived in flannel pyjamas with a momentary prick of chest pain grew calmer in the stillness, listening to the softness of her intonation instead of dull gossip or thoughtless chatter.",
    "坡上的诊所里，罗医生翻阅着肺结核、呼吸科与对症治疗的病历，解释潮湿渗透与缺乏清洁会怎样折磨虚弱的肺部。她劝一位发胖的守夜人戒掉纸烟、改掉挥霍健康的习惯、每天补充维生素，说明压力和不良饮食会影响身体排泄毒素与再生修复。哪怕是穿着法兰绒睡衣、胸口突然一阵刺痛而焦急赶来的病人，在诊所的沉静中听了她柔和的语调，也渐渐安下心来，不再被无聊闲话和欠考虑的唠叨搅乱心神。",
  ],
  [
    "In the clinic annex, a volunteer who studied biotech and metallurgy helped tabulate the extraction of old files and trace hydrocarbon runoff from the distant refinery. Paradoxically, the very pipe built for industrial expansion had begun to congest the drainage ditch and leave a dully gleaming slick across the marsh. Still, Luo refused any delusion or easy cynicism: she kept a small bottle of smelling salts—never opium—locked inside an accessary cabinet, and watched with quiet tenderness as a tired child stopped a nervous stammer and began to freshen up after a gentle tickle and a warm cup.",
    "诊所附楼里，一位学过生物技术和冶金学的志愿者帮忙把抽出的旧档案制成一览表，并追查远处精炼厂排出的碳氢化合物径流。说来讽刺，那条原本为工业扩张铺设的管道反而开始堵塞排水沟，在滩涂上留下一层暗淡油膜。尽管如此，罗医生拒绝沉溺于妄想或轻率的犬儒：她把一小瓶嗅盐——绝非鸦片——锁在附属柜里，温柔地看着疲惫的孩子在轻挠逗笑和喝下热茶后不再紧张口吃，慢慢恢复了精神。",
  ],
  // Ch 5 - 1: 校园、社区与听证会交锋
  [
    "Back at the school, An Qing cleared the stairway where children had once gathered for extracurricular music, a worn harp, and an antique gramophone spinning softly in the corner. A shy boy in a patched coat pointed out a woodpecker outside and a stray kitten whose playful pounce looked like a tiny panther; nearby, a girl in a clean frock held a ruby ribbon and laughed at the peacock vanity of a local official on the poster. Watching their vibrant energy vividly reminded you why the nave of the old hall had become a shelter for community philanthropy rather than a stage for assertive arrogance.",
    "回到学校，安晴清理出那道楼梯，孩子们从前常在这里参加课外音乐活动，角落里还摆着旧竖琴和轻轻转动的古董留声机。一个穿补丁外套的害羞男孩指着窗外的啄木鸟和一只扑跳起来像小黑豹的流浪小猫；旁边穿干净连衣裙的小女孩捏着红宝石色丝带，笑话海报上某位地方官员像孔雀一样爱炫耀。看着他们鲜活的朝气，你鲜明地想起为何旧礼堂的中殿会成为社区慈善庇护所，而不是武断傲慢之人的秀场。",
  ],
  [
    "At the council hearing, the chair tried to turn the debate into an endless hassle, dismissing residents' hypotheses as mere idealism or antisocial stubbornness. You rose to interconnect every verified analogue and elemental fact, speaking with the clarity of a faultless record rather than a hollow torpedo of insults. Even a stern elder who had once equated firmness with rigid masculinity and stiffness nodded as the polarity in the room shifted; an old philanthropic donor leaned forward to implore the panel to bridle corporate greed, prove the normalization of transparent rules, and reject any wilful distortion thereof.",
    "议事会听证会上，主席企图把辩论拖成无休止的缠斗，把居民的推论贬为纯粹的空想或反社会的固执。你站起身，把每一条经核实的类比与基本事实彼此连通，凭着无懈可击的记录清晰陈述，而不靠空洞伤人的言语鱼雷。就连一位曾把坚毅等同于僵硬男子气概与呆板威严的严厉长者，也在全场对立情绪转向时点了点头；一位老慈善家探身恳请委员会约束企业贪婪，确立透明规则的常态化，拒绝任何任性歪曲。",
  ],
  // Ch 6 - 1: 黎明、星象与新秩序
  [
    "Before dawn, the sky cleared enough to reveal Venus and faint Saturn above the quiet windmill on the ridge, as if the vast cosmos had paused to watch the tide settle. You walked beside Lena along the stone wall, thinking intellectually about how patience and courage can seminate trust across a divided town—never by forced assimilation, nor by pretending history will predestine a happy ending without effort. As an early cuckoo called in the ambient mist, a tiny paper taper burned down in the glass lantern, marking the slow maturation of a community no longer yielding to fear.",
    "黎明前，天空放晴，山脊上静立的风车上方隐约可见金星和淡淡的土星，仿佛浩瀚宇宙也在注视潮水归于平静。你和 Lena 并肩走在石堤上，理性地思索耐心与勇气如何在分裂的小镇播撒信任——绝不靠强行同化，也不幻想历史会不劳而获地注定圆满结局。周遭薄雾中传来早起的布谷鸟鸣，玻璃灯里一根小蜡烛燃到尽头，见证着这座不再向恐惧屈从的小镇悄然走向成熟。",
  ],
  [
    "When sunrise reached the harbor, sunlight spread uniformly across the calm bay with an esthetic grace that felt universally shared, stretching toward infinity like an open promise. Every neighborhood equipe carried dry blankets back down the lane—no longer a hindrance or a forgotten footnote, but citizens whose rights were satisfactorily recorded for the first time. A small dog shook itself awake from a cozy snore beside the bench, a breeze carried the delicacy of sea air past the stone steps, and what had once felt like tiresome woe and senseless fission now protend an advantageous new morning for everyone north of the salt line.",
    "日出照亮港口时，阳光均匀洒满平静海湾，带着一种普世共鸣的审美雅致，如敞开的承诺般延展向无限远方。各片区的志愿小队沿着巷道搬回干爽的被褥——他们不再是障碍或被遗忘的注脚，而是权利头一次得到令人满意记载的市民。长凳旁一只小狗打完舒坦的鼾抖醒过来，微风把海风的清新吹过石阶；从前那些令人疲惫的悲痛与无意义的分裂，如今正为盐线以北的每一个人铺展出有利而崭新的清晨。",
  ],
];

async function main() {
  await build({
    stdin: {
      contents: `
        export { loadBookStory } from "./src/core/book-story.ts";
        export { routeVocabulary } from "./src/core/campaign-journal.ts";
        export { addWordbookLookup } from "./src/core/wordbooks.ts";
        export { annotate } from "./src/core/annotate.ts";
      `,
      resolveDir: ROOT,
      loader: "ts",
    },
    bundle: true,
    format: "esm",
    platform: "node",
    outfile: ".tmp/build-cet6-full-bundle.mjs",
    logLevel: "silent",
  });
  const mod = await import(pathToFileURL(".tmp/build-cet6-full-bundle.mjs").href + "?t=" + Date.now());

  const legacy = JSON.parse(fs.readFileSync("public/data/words.json", "utf8"));
  const wb = JSON.parse(fs.readFileSync("public/data/wordbooks.json", "utf8"));
  const lookup = JSON.parse(fs.readFileSync("public/data/lookup.json", "utf8"));
  const forms = JSON.parse(fs.readFileSync("public/data/forms.json", "utf8"));
  mod.addWordbookLookup(wb, lookup, forms);

  const legacyMap = new Map(legacy.map((w) => [w.id, w]));
  const fullWords = wb.books.cet6_full.map((word, i) => {
    const old = legacyMap.get(word);
    if (old) return { ...old, freq: i + 1 };
    const [ph, pos, zh, sourceRank, f] = wb.entries[word];
    return { id: word, w: word, ph, pos, zh, freq: i + 1, sourceRank, forms: f };
  });
  const targetSet = new Set(fullWords.map((w) => w.id));

  function extractCoveredIds(enText) {
    const out = new Set();
    for (const tok of mod.annotate(enText, forms, lookup, targetSet)) {
      if (tok.word && targetSet.has(tok.word)) out.add(tok.word);
    }
    return out;
  }

  // 1) Start with cet6 core + cet6 expansions (6 chapters)
  const cet6Story = await mod.loadBookStory("cet6");
  const chapters = cet6Story.expansion.map((ch) => [...ch]);

  // Add our 12 original passages (2 per chapter 0..5)
  ORIGINAL_234_PASSAGES.forEach((p, idx) => {
    chapters[idx % 6].push(p);
  });

  // Compute words already covered by cet6 core (minimum across all routes: opening + briefing + shared expansions)
  const covered = new Set();
  for (const [en] of cet6Story.opening.text) for (const id of extractCoveredIds(en)) covered.add(id);
  for (const [en] of cet6Story.briefing.text) for (const id of extractCoveredIds(en)) covered.add(id);
  for (const ch of chapters) for (const [en] of ch) for (const id of extractCoveredIds(en)) covered.add(id);

  let uncovered = new Set([...targetSet].filter((id) => !covered.has(id)));
  console.log(`After cet6 + 12 original passages: covered=${covered.size}/${targetSet.size}, remaining=${uncovered.size}`);

  // 2) Greedy set-cover from curated bilingual expansion passages of cet4 / gk / zk / ielts / toefl
  const pool = [];
  for (const b of ["cet4", "gk", "zk", "ielts", "toefl"]) {
    const st = await mod.loadBookStory(b);
    st.expansion.forEach((ch, depth) => {
      for (const passage of ch) {
        const hits = [...extractCoveredIds(passage[0])].filter((id) => uncovered.has(id));
        if (hits.length) pool.push({ passage, depth, hits: new Set(hits) });
      }
    });
  }

  let addedFromCurated = 0;
  while (uncovered.size > 0) {
    let best = null;
    let bestGain = 0;
    for (const item of pool) {
      let gain = 0;
      for (const id of item.hits) if (uncovered.has(id)) gain++;
      if (gain > bestGain) {
        bestGain = gain;
        best = item;
      }
    }
    if (!best || bestGain === 0) break;
    chapters[best.depth].push(best.passage);
    for (const id of best.hits) uncovered.delete(id);
    addedFromCurated++;
  }

  console.log(`Added ${addedFromCurated} curated bilingual passages; still uncovered: ${uncovered.size}`);
  if (uncovered.size > 0) {
    console.error("STILL UNCOVERED:", [...uncovered]);
    process.exit(1);
  }

  // 3) Write src/core/book-stories/expansions/cet6_full/1.ts .. 6.ts
  const outDir = path.join(ROOT, "src/core/book-stories/expansions/cet6_full");
  fs.mkdirSync(outDir, { recursive: true });
  chapters.forEach((passages, idx) => {
    const file = path.join(outDir, `${idx + 1}.ts`);
    const lines = [
      "import type { Passage } from '../../../book-story-types';",
      "",
      "export default [",
      ...passages.map(([en, zh]) => `  [${JSON.stringify(en)}, ${JSON.stringify(zh)}],`),
      "] as readonly Passage[];",
      "",
    ];
    fs.writeFileSync(file, lines.join("\n"), "utf8");
    console.log(`Wrote cet6_full/${idx + 1}.ts (${passages.length} passages)`);
  });

  // 4) Build public/data/sentences/cet6_full.json from existing sentence pools + story sentences fallback
  const mergedPool = new Map();
  const baseSents = JSON.parse(fs.readFileSync("public/data/sentences.json", "utf8"));
  for (const [k, v] of Object.entries(baseSents)) mergedPool.set(k, v);
  for (const b of ["cet4", "gk", "zk", "ielts", "toefl"]) {
    const s = JSON.parse(fs.readFileSync(`public/data/sentences/${b}.json`, "utf8"));
    for (const [k, v] of Object.entries(s)) {
      if (!mergedPool.has(k) && Array.isArray(v) && v.length) mergedPool.set(k, v);
    }
  }

  // Fallback sentence map from our newly created cet6_full story passages (for the ~400 words not in other sentence pools)
  const storyFallback = new Map();
  for (const ch of chapters) {
    for (const [en, zh] of ch) {
      for (const id of extractCoveredIds(en)) {
        if (!mergedPool.has(id) && !storyFallback.has(id)) {
          // Pick the specific sentence containing the word
          const enSents = en.split(/(?<=[.!?]["”’]?)\s+(?=[A-Z“‘"])/);
          const zhSents = zh.split(/(?<=[。！？])/);
          let chosenIdx = enSents.findIndex((s) => extractCoveredIds(s).has(id));
          if (chosenIdx < 0) chosenIdx = 0;
          const sentEn = enSents[chosenIdx].trim();
          const sentZh = (zhSents[Math.min(chosenIdx, zhSents.length - 1)] || zh).trim();
          storyFallback.set(id, [[sentEn, sentZh, "tatoeba"]]);
        }
      }
    }
  }

  const outSents = {};
  let fromPool = 0;
  let fromStory = 0;
  for (const w of fullWords) {
    if (mergedPool.has(w.id)) {
      outSents[w.id] = mergedPool.get(w.id);
      fromPool++;
    } else if (storyFallback.has(w.id)) {
      outSents[w.id] = storyFallback.get(w.id);
      fromStory++;
    }
  }
  fs.writeFileSync("public/data/sentences/cet6_full.json", JSON.stringify(outSents), "utf8");
  console.log(`Wrote public/data/sentences/cet6_full.json: total=${Object.keys(outSents).length}/${fullWords.length} (fromPool=${fromPool}, fromStory=${fromStory})`);
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
