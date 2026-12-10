# Lena

从 Lena 的私聊练习英语词汇，读小说和英文资讯，或体验分支视觉小说《雨夜来信》。英语语音对话使用自己配置的供应商。

在线使用：<https://kindness314.github.io/lena-cet6/>（手机 Chrome 打开后可「添加到主屏幕」）。

## 内容

- **2636 个学习词**：636 个补齐的 CET4 基础词 + 1500 个高频核心词 + 500 个进阶词。前 848 个词按「3 个基础 + 1 个进阶」排列，先补四级缺口；之后按「3 个核心 + 1 个进阶」排列。词条来自第三方 ECDICT 词典，**不是官方考试大纲**。
- **2575 个词有真人例句**：共 4469 对中英句子，来自 Tatoeba、联合国平行语料（UNPC）、WikiMatrix 和 OpenSubtitles；每句标注来源。优先 1:1 翻译对，缺少时回退到多对多链接。没有合适例句的词只显示裸词卡，不补写。
- **720 篇 Gutenberg 选段**，来自 88 本书、覆盖 10 类。原有 600 篇附逐段中文机器译文，新增 24 本书中的 120 篇提供英文原文。
- **1,083 篇现代英文原文**，包括 507 篇 NASA Earth Observatory 报道和 576 篇 Stack Exchange 原帖。通过主题与内容筛选排除政治资讯。
- 阅读器可点任意单词查看释义、音标、本文语境和例句；在学习词表里的词可以加进当天队列；也可以导入自己的英文文章，只存在本机。

**词汇范围**：[2016 修订版四、六级大纲](https://cet.neea.edu.cn/res/Home/1704/55b02330ac17274664f06d9d3db8249d.pdf)词表共 **5418 个词目**，分四级和六级两个级别，六级词用 ★ 标出；这是累计词表，不是 5418 个六级新增词。本项目不复制官方词表：ECDICT 的 `cet6` 标签有 5407 条，排除高中词后剩 3291 条候选，从中取 1500 个核心词 + 500 个进阶词；再补上原 2000 词之外缺失的 636 个 CET4 非基础词（另 2 条是 ECDICT 拼写错误，已排除），合计 2636 个每日学习词。阅读器另有 27,705 条查词索引，不需要先背完 2636 词才能查词。

## 功能

- **词汇练习**。六册词书的聊天都配英文语境。已标明句中词义的例句按语境提问，答完可看整句译文。其余词引用该册英文剧情片段，按词书释义练习。聊天支持离线续答和错词重练，同一板块也可切换到「英语口语」。
- **剧情**。六册词书各有一部长篇英语故事，逐段可看中文对照。每部六章、12 种主要结局、24 条路线。每条路线的英文正文涵盖对应整册词汇，点词可用原句练习。正文中有场景插图，下一章开头会提示刚才的选择及影响。回档走完另一条路线后，可以在结局页对照不同选择及结局片段。刷新或切页后会保留各章阅读位置。剧情页更换词书会同时切换学习词书。六级沿用《盐线以北》的旧进度，《雨夜来信》保留为独立番外。
- **小说**。支持分类、搜索、续读、查词和导入自己的文章。学习词可按归属加进聊天或小游戏。
- **英文资讯**。分论坛与资讯，按单词原形或词形匹配原文正文，从原句进入阅读器。内置资料可离线阅读。点击「联网更新」会检查 NASA Earth Observatory 和 Seasoned Advice。
- **语音**。在「英语口语」配置支持浏览器 CORS 的 OpenAI 兼容 HTTPS 供应商、模型和音色。可先测试对话接口，测试只发送页面注明的固定句子和接口参数。按住说话，松手转写，上滑取消。转写可编辑，也可直接键入英文。
- **小游戏**。支持配对、拼写、语境和速记。配对首试正确才推进复习间隔，错后配对成功仍按错题安排复习。速记揭晓后的自评想起计入本轮成绩。
- **复习**。按到期时间出题。作答后显示解析和下次复习时间，由你决定何时继续。
- **目标**。显示实际作答数、今日手动标记和重要日期。日期可以增删。
- **设置**。可导出 JSON 学习备份。导入先显示覆盖范围与记录数，确认后才替换本机进度。自导入的文章正文和语音配置不在备份内。

聊天、小游戏及复习共用同一套间隔复习数据。词汇按主题归属进入聊天或小游戏。复习完当天聊天里同一个词时，会自动把它从待回队列移除。

学习进度保存在本机。语音供应商的地址、模型和音色会记在当前浏览器。令牌、已完成的语音对话和回放缓存只在聊天板块内保留于内存。发送消息、结束录音转写或播放未缓存的回复时，所需内容会发给选定的供应商。语音配置及内容与学习备份分开。

## 开发

```bash
npm install
npm run dev          # http://localhost:5173
npm test             # vitest
npm run build        # 产出 dist/（含 PWA）
npm run preview      # 预览构建结果，含 service worker
node scripts/check-data.mjs
python -B scripts/check_feed.py
```

需要 Node 20+。数据构建额外需要 Python 3。

## 生成数据

原始语料只放在被 gitignore 的 `.data-sandbox/`，不会提交；仓库里保留派生 JSON、来源清单和校验脚本。

```bash
npm run data:fetch   # HTTPS 白名单下载 -> .data-sandbox/，校验 SHA256 与字节数
npm run data         # verify -> source check -> extract -> build -> check-data
npm run data:translate # 可选：联网生成逐段中文机器译文（Google/Microsoft，按段缓存；在线不可用时用 Argos Translate 本地兜底）
```

英文资讯使用独立的轻量构建。运行 `node scripts/acquire-feed.mjs` 下载可信来源快照，再运行 `python -B scripts/build_feed.py` 生成原文数据。`python -B scripts/check_feed.py --against-snapshots` 逐条比对快照。

`npm run data:fetch` 只接受清单里的 ECDICT / Tatoeba / Gutenberg / OPUS 语料 URL，并校验固定哈希；三个 OPUS ZIP 约 2.2 GB，解压后占用更大。不会执行下载内容。`npm run data` 不负责下载，第一次运行前要先执行 `data:fetch`。

产物：

| 文件 | 内容 |
| --- | --- |
| `public/data/words.json` | 2636 个学习词（636 基础 + 1500 核心 + 500 进阶） |
| `public/data/lookup.json` | 27,705 条点词查词索引；多词性义项合并，文章专用词由 glossary 补齐 |
| `public/data/forms.json` | 22,467 条词形映射（studies → study） |
| `public/data/sentences.json` | 2575 个词、4469 对中英例句；每对带 `tatoeba` / `unpc` / `wikimatrix` / `opensubtitles` 来源 |
| `public/data/articles.json` | 720 篇选段、6,091 段、600 篇中英对照 |
| `public/data/feed.json` | 1,083 篇带原文链接、署名和许可的新闻或论坛问答 |

原始数据、来源链接和选段范围见 [数据质量说明](docs/data-quality.md)。

## 安装到手机

PWA 安装要求 HTTPS（localhost 除外）。把 `dist/` 部署到任意静态托管（Cloudflare Pages、Vercel、Netlify、GitHub Pages），用手机 Chrome 打开后选「添加到主屏幕」。

局域网 `npm run preview -- --host` 只能调试，不能安装。

## 数据来源与许可

- 词库：[ECDICT](https://github.com/skywind3000/ECDICT)，MIT。`cet6` / `frq` / `bnc` 是词典字段，不是官方词表；中文释义经过截断和清理。
- 例句：
  - [Tatoeba](https://tatoeba.org/)，CC BY 2.0 FR。优先 1:1 链接，缺失时回退多对多并做长度、标点和语言过滤。
  - [UNPC](https://conferences.unite.un.org/uncorpus)，须注明联合国为来源，并引用 Ziemski et al. (2016)；不得暗示联合国背书。
  - [WikiMatrix](https://opus.nlpl.eu/datasets/WikiMatrix)，CC BY-SA 4.0；引用 Schwenk et al. (2019)。以相同方式共享。
  - [OpenSubtitles v2024](https://opus.nlpl.eu/datasets/OpenSubtitles)，ODC-BY；字幕语料仅保留人工抽检通过的白名单词，来源链接 <https://www.opensubtitles.org/>。
  - 社区/自动对齐语料仍可能有错译；词卡逐句显示来源，便于判断。
- 文章：[Project Gutenberg](https://www.gutenberg.org/)，美国公有领域。选段做了删节；公有领域状态按美国法律说明，不保证在其他司法辖区同样适用。
- 剧情人物与背景均为 LisadiKaprio 的 CC BY 4.0 素材。[剧情美术署名](public/art/story/CREDITS.md)

## 已知边界

- 2575 / 2636 个词有例句；其余显示裸词卡，不编造句子。
- 选段可能从场景中间开始，也可能在段落中被截断；这是为了保持固定长度和可读性。
- 文章难度标签（轻松 / 适中 / 挑战）是编辑估计，不是 CEFR 或六级官方分级。
- 聊天、小游戏和复习共享学习进度。剧情分支由对话选择推进。
- 小游戏一轮只有 5 对，池里没学过、没到期的词都配完后，会用已学过但还没到期的词继续练，不会空转。
- 清理浏览器存储会丢失学习进度，换设备前请导出 JSON。

## 结构

```
src/
  core/     纯逻辑：SRS、消息生成、场景、状态、存储、词形
  views/    chat / story / read / game / review / goals / settings / 视觉组件
  app.ts    启动、数据加载、Ctx
scripts/    数据下载、校验、构建与图标生成
tests/      vitest
docs/       数据来源与质量说明
```
