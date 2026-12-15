# 数据来源、构建与边界

这份文档说明 `public/data/` 里每个数字从哪里来、怎么复现，以及哪些说法**不能**由这些数据支持。

一句话边界：这是一套基于第三方词典、社区例句和公有领域选段的个人学习材料，**不是官方六级词表、不是真题、也不是经人工逐句审校的教材**。

## 1. 原始输入

所有原始文件只落在 `.data-sandbox/`（已 gitignore），由 `npm run data:fetch` 下载。下载器只接受下列白名单 URL，要求 HTTPS，限制重定向后的协议、超时和大小，并在落盘前校验字节数与 SHA256。

| 文件 | 来源 | 许可 | 字节 | SHA256 |
| --- | --- | --- | ---: | --- |
| `ecdict.csv` | [ECDICT](https://github.com/skywind3000/ECDICT) | MIT | 65,933,428 | `1a6947e04785db63613a92e14903cdae7954f7e84860b10e68e5c7cbb3f9c3cf` |
| `cmn-eng_links.tsv.bz2` | [Tatoeba](https://tatoeba.org/) | CC BY 2.0 FR | 481,442 | `7fb926b7ea92d0a9270b546a3f8aa89b523ff086b0b56bd938bac129ed3ff73b` |
| `cmn_sentences.tsv.bz2` | Tatoeba | CC BY 2.0 FR | 1,258,968 | `896eb1a6ef068fc0a501d0ab0d3059dd097bec0ea056c052e386f4491cdacab7` |
| `eng_sentences.tsv.bz2` | Tatoeba | CC BY 2.0 FR | 24,908,986 | `bb3dcc28a8984a26dc466ee14eb53c4210b0dd9bb111b9d686d1efc83ecf091c` |
| `WikiMatrix.en-zh.txt.zip` | [OPUS WikiMatrix](https://opus.nlpl.eu/datasets/WikiMatrix) | CC BY-SA 4.0 | 103,866,994 | `a7b99bd29d5b3445a2293a661b60f341f2fe9009540ef1662d1373481ac53bbf` |
| `UNPC.en-zh.txt.zip` | [OPUS UNPC](https://opus.nlpl.eu/datasets/UNPC) | UN Parallel Corpus terms; attribution required | 1,535,707,641 | `527313b09c3c4975c65c3424bb573da846f30b375aeb099117096e2c53769b2f` |
| `OpenSubtitles.en-zh_CN.txt.zip` | [OPUS OpenSubtitles v2024](https://opus.nlpl.eu/datasets/OpenSubtitles) | ODC-BY | 594,348,923 | `ac2fd8c041f3b03dde29a683d3c225587188ec70f61e85111d75463a8f9089fe` |

Gutenberg 共 304 本书、2,194 节选段（覆盖 10 类、27,436 段；其中 243 本为现代英文作品）。原始 64 本的 600 篇按 `scripts/sources/articles.json` 中的段落范围截取，其余扩展书目按 `scripts/sources/articles-extension.json` 中的章节和行号截取。两份清单均记录原始文本 URL、SHA256 和字节数。构建产物已按分类拆分为 `public/data/articles-index.json` 与 `public/data/articles/*.json`。

来源声明必须按实际情况表述：

- **ECDICT** 是第三方 MIT 许可词典，`cet6`、`frq`、`bnc` 都是它的字段；把它称为「官方六级词表」是不准确的。
- **Tatoeba** 是社区众包语料，许可为 CC BY 2.0 FR；翻译由志愿者贡献，不能保证每句都像考试例句。
- **UNPC** 是联合国平行语料；使用必须注明联合国为来源，引用 Ziemski et al. (2016)，且不得暗示联合国的认可或背书。
- **WikiMatrix** 是 CC BY-SA 4.0 的维基百科句对；引用 Schwenk et al. (2019)，再分发时以相同方式共享。自动对齐会有错译。
- **OpenSubtitles v2024** 是 ODC-BY 字幕语料；构建期只对人工抽检通过的白名单词取样，避免把字幕断句和错译带进词卡。
- **Project Gutenberg** 文本在美国属于公有领域；这不等于在所有司法辖区都无版权。应用内的许可文案写明「公有领域（美国）」。

## 2. 2636 个学习词

先划清口径：[2016 修订版《全国大学英语四、六级考试大纲》](https://cet.neea.edu.cn/res/Home/1704/55b02330ac17274664f06d9d3db8249d.pdf)的词表共 **5418 个词目**，分四级和六级两个级别，六级词用 ★ 标出；它是四级 + 六级的累计词表，不是 5418 个六级新增词。本项目不复制这份官方词表。

`scripts/build-words.mjs` 从 ECDICT 读取 `word, phonetic, translation, pos, tag, bnc, frq, exchange`。ECDICT 的 `cet6` 标签有 5407 条，与官方 5418 不是同一套计数；排除 `zk` / `gk` 后剩 3291 条候选。

1. 取带 `cet6` 标签、且不带 `zk` / `gk` 标签的纯字母词（允许 `-` 和 `'`）。`gk` 是 ECDICT 的高中及以下标记；保留它会把 `system`、`court`、`effect` 这类词占掉每日名额。
2. 按 `min(bnc, frq)` 排序，取前 1500 个作为 **core**。
3. 从剩余 `cet6` 词中排除仍带 `cet4` 或 `gk` 的词，取前 500 个作为 **advanced**。这一步是为了让进阶词更像「六级扩展」，而不是把四级基础词再算一遍。
4. 收集 ECDICT 中带 `cet4`、不带 `zk` / `gk`、且不在前两步 2000 词里的词。这样的词有 638 条；其中 `reservior` / `uptodate` 是已有标准词（`reservoir` / `up-to-date`）的拼写变体，排除后剩 636 条作为 **foundation**。这 636 条里有 94 条只带 `cet4`、不带 `cet6`，所以它们不在 3291 条候选内。
5. 排序时先按「3 个 foundation + 1 个 advanced」跑到 foundation 用完（共 636 个 foundation + 212 个 advanced），再按「3 个 core + 1 个 advanced」排列剩余词。这样四级缺口优先进入每日队列，同时保留六级进阶词的早期曝光。
6. `freq` 是 1–2636 的连续应用内优先级，不是词频排名。
7. `zh` 取 ECDICT 第一条非括号释义，去掉词性前缀，最多保留两个义项、28 个字符；`pos` 归一化为 `n` / `v` / `a` / `r` / `?` 等。
8. `forms` 取 ECDICT `exchange` 字段中的屈折形式，最多 10 个。
9. 音标以 ECDICT 为主；构建器对少数错误或缺失条目做显式修正，当前 2636 个词都有音标。

因此 `tier` 是**构建脚本的分层**，不是官方级别；`foundation` 表示「原 2000 词之外缺失的 CET4 非基础词」，不等于官方四级。2636 是每日学习子集，不声称覆盖 5418 个大纲词目；阅读器的查词索引另覆盖 27,705 条词形/词条。

`lookup.json` 另收 ECDICT 中 `zk` / `gk` / `cet4` / `cet6` / `ky` 标签词、常见系动词与缩写，以及 `min(bnc, frq) <= 20000` 的词，供阅读器点词。点词卡使用合并后的多词性释义（最多 4 个不同词性或词形说明，截到 48 字符），例如 `saw` 会同时显示「锯子」和「see 的过去式」；学习卡片的 `words[].zh` 仍是短释义。

`scripts/build-glossary.mjs` 在 `sentences` / `articles` 之后运行一次：它扫描文章正文，对前端解析后仍查不到的词补 ECDICT 条目，直接并入 `lookup.json`，因此前端不需要新增数据文件。全大写缩写、只有大写用法且缺名字标记的短词会被跳过，避免把 `Geo`、`Chas` 映射成技术义；ECDICT 没有的专名保持未收录。当前 600 篇共 457,946 个正文 token，4,592 个（1.00%）未收录，归并为 2,698 个唯一词形，主要是专名、古词和连字符复合词。`forms.json` 只保留 lookup 中真实存在的词形，避免把查不到的词形映射进来。

## 3. 例句：2575 / 2636

`scripts/build-sentences.mjs` 先构建 Tatoeba，再按固定优先级为仍缺例句的词补 UNPC、WikiMatrix、OpenSubtitles。所有来源使用同一套长度和噪声过滤，但新来源额外要求中文译文含 ECDICT 词条的中文义项，以减少同形异义错配。

1. 只读 Tatoeba 的 `cmn-eng` 链接表，以及英文、中文句子表；必须中英两侧都能解析出文本。
2. **优先 1:1 链接**：英文和中文各自只有这一个对应句；没有 1:1 句子时，回退到多对多链接。多对多更容易出现错配，所以只在覆盖率不足时使用，并在打分时降低权重。
3. 英文过滤：4–20 个 token、12–240 字符、以 `.` / `!` / `?` 结尾、不含 URL/邮箱/方括号、不含 4 个以上连续大写字母、`!`/`?` 不超过 2 个。
4. 中文过滤：含汉字、长度 4–80、不含 URL；用 OpenCC 在构建期做繁转简（`opencc-js` 不进入前端包）。
5. 把句子中的词形还原到目标词，按「含原形、长度接近 9 词、只出现一次、不含数字、1:1 加分」打分，每个词最多保留 2 句，同句去重。同一英文句有多个中文译法时，优先 1:1、长度接近 10 字的译文。
6. 对 Tatoeba 仍无例句的词，逐行读取 UNPC（奖励 5）→ WikiMatrix（奖励 4）→ OpenSubtitles（奖励 1）。新来源先做更严格的英文过滤：排除文档编号、列表项、方括号、HTML 实体、全大写缩写、RTL 控制符和字幕对话符；中文排除粤语字、列表编号、残留拉丁文本和长度异常。
7. 用一个词的 ECDICT 中文释义拆出可匹配词条，候选中文必须包含其中至少一个词条；再按「词条长度、来源奖励、是否含原形、6–14 token、中文 8–50 字、不含数字」打分。
8. 选中一个词时，按 UNPC → WikiMatrix → OpenSubtitles 的顺序取第一个有候选的来源，最多 2 句，且第二句只取同源；中文译文 Levenshtein 相似度 ≥ 0.9 视为重复。不同来源不混排，避免低质量来源污染高质量例句。
9. OpenSubtitles 字幕断句和错译较多，只对人工抽检通过的 36 个词开放；白名单外的词宁可保留裸词卡。

结果：**2575 个词有例句（98%），共 4469 对**。

| 来源 | 句对数 | 覆盖词数 |
| --- | ---: | ---: |
| Tatoeba | 3124 | 1864 |
| UNPC | 1222 | 636 |
| WikiMatrix | 61 | 39 |
| OpenSubtitles | 62 | 36 |
| 合计 | 4469 | 2575 |

剩余 61 个词在应用里显示**裸词卡**（只有单词、音标、词性、释义），不会自动生成例句。这是故意的：没有可靠句子时不编造。缺失词多为低频词、专名或过滤后无合格候选的词。

已知限制：

- 1:1 优先降低错配，但回退的多对多链接仍可能带来语气或词义偏差；例如个别译文可能把肯定/否定说反。
- WikiMatrix 是自动对齐语料，仍有少量错译；例如把 `masonic lodge` 译成「小屋」、把 `wool` 译成「棉布」。词卡逐句显示来源，便于识别；没有把这些句子伪装成 Tatoeba。
- UNPC 是联合国正式文件语域，句法偏长、偏公文；过滤后保留的句子语义通常更稳，但不代表口语或六级阅读风格。
- OpenSubtitles 只保留人工抽检白名单；白名单本身也可能有语境特殊的句子。
- 例句长度和标点规则会偏向短句，不能代表六级阅读的句法难度。
- 覆盖率从约 70% 提到 98% 来自新增平行语料和更宽的候选池，不是补写或机器翻译。

## 4. 小说原文（304 本 / 2,194 节 / 10 类 / 27,436 段）

原有 600 篇来自 64 本 Gutenberg 英文书，保留文章 ID、正文和原有译文。后续扩展收录至 304 本书、2,194 节选段（其中 243 本 / 1,679 节为现代英文作品，515 节为经典名著，配 296 张原著历史封面），均有可追溯的篇章标题、连续原文、稳定 ID 和原文链接。分类、时代和难度为编辑标注。

选段硬门槛是至少 7 个当前学习词；实际大多数选段有 20–60 个目标词。`scripts/build-articles.mjs` 会保留每篇的 `targetWords`（去重命中数），并按篇幅从这些词中选重点词：

```text
keyTarget(wordCount) = clamp(round(wordCount / 60), 6, 18)
```

380 词约 6 个、600 词约 10 个、800 词约 13 个、980 词约 16 个。优先 `advanced` 层，其次按 `sourceRank` 从高到低（更少见），出现次数和是否有真实例句只作同分排序；排除大写专名。阅读器只给 `keyWords` 加下划线，其他单词仍可点击查释义；文章卡显示重点词数。`targetWords` 仍保留原始命中数，供数据校验和选段使用。

分类数量为童话 67、成长 193、冒险 159、侦探 358、文学 415、科幻 452、历史 74、思想 156、科学 83、社会 237。

原有选段用 [`scripts/sources/articles.json`](../scripts/sources/articles.json) 中的段落范围定位，新选段用 [`scripts/sources/articles-extension.json`](../scripts/sources/articles-extension.json) 中的章节标题与行号定位。构建器校验源文件的字节数和 SHA256，并在句末拆分过长的段落。正文中的词可点查，仍可能遇到未收录的专名或古词。

### 中文译文

`scripts/translate-articles.mjs` 在构建期调用 Google Translate 或 Microsoft Translator（Bing），为前 600 篇各生成逐段中文译文，写入对应分类正文 JSON（`public/data/articles/*.json`）的 `paragraphsZh`，并与 `paragraphs` 一一对应；同时写入 `translation: { provider, kind: "machine", retrieved }`。早期缓存由 Google Translate 生成，新增和补译由 Microsoft Translator 生成，`provider` 按篇记录真实来源。在线服务持续失败（长时间返回空响应）的少数篇章用 Argos Translate（本地离线神经网络模型，en→zh，MIT/Apache 双许可的一部分随包分发）兜底，provider 标注为 `Argos Translate`。阅读器默认显示英文，点「显示译文」后在中英段落之间切换。

译文有两层边界：

- 这是**机器翻译，仅作阅读辅助**，不是出版译本，也没有经过逐句人工审校；文学对话、双关、古语和专名的处理可能不稳定。
- 原文仍是 Project Gutenberg 美国公有领域文本；译文由 Google Translate、Microsoft Translator 或 Argos Translate 生成，应用内按篇标注真实来源和生成日期。应用运行时不会联网请求翻译，译文已随数据打包。

已知限制：

- 2148 的选段位于合集 `The Works of Edgar Allan Poe` 内的 `The Thousand-and-Second Tale of Scheherazade`；文章标题使用实际故事名，来源链接仍指向 Gutenberg 合集。
- 部分选段从情节中间开始，或在句子中途以省略号截断；这是固定长度和来源段落范围的代价。
- `targetWords` 是去重后的目标词数；`keyWords` 是按上式算出的重点词数。正文里同一词可能出现多次，所以带下划线的 token 数可能多于重点词数。
- 重点词是构建期静态选择，不随用户的 SRS 状态变化；用户导入的文章没有 `keyWords`，回退为全部学习词高亮。
- 文章导入后只在浏览器本机保存；应用不会把用户文章上传。
- 扩展收录的 1,594 节暂提供英文原文。原有 600 篇继续提供逐段中文机器译文。

## 5. 可复现命令

```bash
npm run data:fetch        # 只下载清单内文件，校验 SHA256 / bytes
npm run data:verify       # 校验 .data-sandbox 中的原始文件
npm run data:sources      # 校验 manifest：URL、gid、范围、分类、哈希字段
npm run data:extract      # Python 解压 bz2 / zip，生成 work 语料
npm run data:build        # words / lookup / forms / sentences / articles / glossary
npm run data:translate    # 可选：联网生成逐段机器译文；已有译文会按原文哈希缓存
node scripts/check-data.mjs
npm test
```

## 英文资讯语料

资讯库含 507 篇 NASA Earth Observatory 报道和 576 篇 Stack Exchange 英文问题原帖，覆盖烹饪、园艺、骑行、家居、木工、摄影和天文。每条含来源、署名、原文链接、许可、发布日期和清理排版后的英文正文。问题答案在原站查看。新闻来源按 NASA Earth Observatory 的栏目和编辑账号筛选，排除外部供稿和版权保留标记。论坛按原帖许可证（CC BY-SA 2.5、3.0 或 4.0）署名。两类都通过题材和政治相关词过滤。

`node scripts/acquire-feed.mjs` 从可信 HTTPS 来源下载快照至 `.data-sandbox/feed/` 并记录哈希，`python -B scripts/build_feed.py` 生成派生数据。`python -B scripts/check_feed.py --against-snapshots` 检查许可、归属、内容、重复和快照一致性。运行时点「联网更新」只查 NASA Earth Observatory 和 Seasoned Advice 两个来源，筛选合格后保存到设备。词汇搜索在本地匹配，不把用户的查词内容发给来源站点。

[NASA 科研信息版权说明](https://sti.nasa.gov/disclaimers/) · [Stack Exchange 用户内容许可说明](https://stackoverflow.com/help/licensing)

`check-data.mjs` 校验词表与例句覆盖、两份书目清单与选段、目标词真实命中、重点词标注和原有 600 篇的中文译文。当前共 2,636 个精编六级学习词、4,469 对核心例句、304 本书 / 2,194 节小说原文和 27,436 段正文（另配 `check-wordbooks.mjs` 校验全部 7 册词书）。

## 6. 不能从数据得出的结论

- 不能声称这 2636 词覆盖了 5418 个大纲词目，或它们就是官方考纲。
- 不能声称 Tatoeba / UNPC / WikiMatrix / OpenSubtitles 例句经过考试机构审校，或足以代表真题难度；平行语料仍可能错译。
- 不能声称 Gutenberg 选段是完整作品，或公有领域状态全球一致。
- 不能用文章数量、句子数量推导「学习效果」；这些数字只描述材料规模。
