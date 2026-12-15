# Lena

从 Lena 的私聊练习英语词汇，读小说和英文资讯，或体验分支视觉小说《雨夜来信》。英语语音对话使用自己配置的供应商。

在线使用：<https://kindness314.github.io/Lena/>（手机 Chrome 打开后可「添加到主屏幕」）。

## 内容

- **7 册学习词书**：精编六级 `cet6`（2,636 词：636 基础 + 1,500 核心 + 500 进阶）、全量六级 `cet6_full`（5,406 词）、中考 `zk`（1,600 词）、高考 `gk`（3,674 词）、四级 `cet4`（3,844 词）、雅思 `ielts`（5,038 词）、托福 `toefl`（6,970 词）。学习记录按词条拼写共享。词条来自第三方 ECDICT 词典，**不是官方考试大纲**；详情见 [词书来源说明](public/data/wordbooks-sources.md)。
- **2,575 个核心词有真人例句**：核心词库含 4,469 对中英句子，来自 Tatoeba、联合国平行语料（UNPC）、WikiMatrix 和 OpenSubtitles，每句标注来源；其余各册另配独立例句池 `sentences/*.json`。优先 1:1 翻译对，缺少时回退到多对多链接。没有合适例句的词只显示裸词卡，不补写。
- **304 本书 / 2,194 节 Gutenberg 英文原文**（共 27,436 段、覆盖 10 类）：含 243 本现代英文作品（1,679 节）与 515 节经典名著，配 296 张原著历史封面与双语书名。其中 600 节附逐段中文机器译文，其余提供英文原文。
- **1,083 篇现代英文原文资讯**，包括 507 篇 NASA Earth Observatory 报道和 576 篇 Stack Exchange 原帖。通过主题与内容筛选排除政治资讯。
- 阅读器支持按书聚合书架与书内选节、多维筛选，点任意单词查看释义、音标、本文语境和例句；在学习词表里的词可以加进当天队列；也可以导入自己的英文文章，只存在本机。

**词汇范围**：[2016 修订版四、六级大纲](https://cet.neea.edu.cn/res/Home/1704/55b02330ac17274664f06d9d3db8249d.pdf)词表共 **5418 个词目**，分四级和六级两个级别，六级词用 ★ 标出；这是累计词表，不是 5418 个六级新增词。本项目不复制官方词表：ECDICT 的 `cet6` 标签有 5407 条，排除高中词后剩 3291 条候选，从中取 1500 个核心词 + 500 个进阶词；再补上原 2000 词之外缺失的 636 个 CET4 非基础词（另 2 条是 ECDICT 拼写错误，已排除），合计 2636 个每日学习词。阅读器另有 27,705 条查词索引，不需要先背完 2636 词才能查词。

## 功能

- **词汇练习**。各册词书的聊天都配英文语境。已标明句中词义的例句按语境提问，答完可看整句译文。其余词引用该册英文剧情片段，按词书释义练习。聊天支持离线续答和错词重练，同一板块也可切换到「英语口语」。
- **剧情**。各册词书配有长篇英语分支故事（逐段可看中文对照，每部六章、12 种主要结局、24 条路线，覆盖整册词汇），支持经典漫画、二次元立绘与 2.5D Live2D 三档画风，以及外部按需剧情图包。下一章开头会提示刚才的选择及影响，回档走完另一条路线后可在结局页对照不同结局。六级沿用《盐线以北》的旧进度，《雨夜来信》保留为独立番外。
- **小说**。支持按书聚合/按节平铺、时代/题材/难度/篇幅/译文多维筛选、搜索、续读、查词和导入自己的文章。学习词可按归属加进聊天或小游戏。
- **Android 原生端**：`android/` 目录提供 Kotlin + Jetpack Compose 原生客户端，与 Web 端共用同一套词库/剧情/书库资产（通过 `npm run android:assets` 单源导出）和备份格式，额外支持 Sherpa-ONNX 离线 Kokoro 神经语音朗读、按需下载剧情图包与桌面小组件。
- **英文资讯**。分论坛与资讯，按单词原形或词形匹配原文正文，从原句进入阅读器。内置资料可离线阅读。点击「联网更新」会检查 NASA Earth Observatory 和 Seasoned Advice。
- **语音**。在「英语口语」配置支持浏览器 CORS 的 OpenAI 兼容 HTTPS 供应商、模型和音色。可先测试对话接口，测试只发送页面注明的固定句子和接口参数。按住说话，松手转写，上滑取消。转写可编辑，也可直接键入英文。
- **小游戏**。支持配对、拼写、语境和速记。配对首试正确才推进复习间隔，错后配对成功仍按错题安排复习。速记揭晓后的自评想起计入本轮成绩。
- **复习**。按到期时间出题。作答后显示解析和下次复习时间，由你决定何时继续。
- **目标**。显示实际作答数、今日手动标记和重要日期。日期可以增删。
- **设置**。可导出 JSON 学习备份。导入先显示覆盖范围与记录数，确认后才替换本机进度。自导入的文章已纳入学习备份，语音配置与访问令牌不在备份内。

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
| `public/data/words.json` | 2,636 个精编六级学习词（636 基础 + 1,500 核心 + 500 进阶） |
| `public/data/wordbooks.json`、`wordbooks/*.json` | 其余 6 册词书列表（`zk` / `gk` / `cet4` / `cet6_full` / `ielts` / `toefl`）与 8,708 条扩展词条（Web 端按册拆分按需加载） |
| `public/data/word-details.json` | 10,875 条详细词典释义（按需加载） |
| `public/data/lookup.json` | 27,705 条点词查词索引；多词性义项合并，文章专用词由 glossary 补齐 |
| `public/data/forms.json` | 22,467 条词形映射（studies → study） |
| `public/data/sentences.json`、`sentences/*.json` | 核心 2,575 词（4,469 对）与其余各册中英例句；每对带 `tatoeba` / `unpc` / `wikimatrix` / `opensubtitles` 来源 |
| `public/data/chat-examples/*.json` | 7 册词书聊天双语语境例句池 |
| `public/data/stories/<book>/<1..6>.json` | 7 册词书 42 章剧情扩张双语正文（Web 端按章按需加载与离线核验） |
| `public/data/articles-index.json`、`articles/*.json` | 304 本书 / 2,194 节选段索引与按 10 类拆分的正文（27,436 段，600 节附中译） |
| `public/data/feed.json` | 1,083 篇带原文链接、署名和许可的新闻或论坛问答 |

原始数据、来源链接和选段范围见 [数据质量说明](docs/data-quality.md) 与 [数据许可说明](DATA-LICENSE.md)。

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
- 剧情美术来源涵盖多位作者与自制资产：LisadiKaprio（CC BY 4.0）、Aeihu（CC BY 3.0）、YunaRoe（署名使用）、きまぐれアフター（利用规约）、OpenGameArt CC BY 3.0 多位作者，以及项目自制/AI 生成的二次元立绘、CG 与 Live2D 分件。完整名单与条款见 [剧情美术署名](public/art/story/CREDITS.md)，书籍封面见 [封面署名](public/art/covers/CREDITS.md)，数据许可边界见 [DATA-LICENSE.md](DATA-LICENSE.md)。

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
  core/     纯逻辑：SRS、消息生成、场景、状态、存储、词形、Live2D 舞台
  views/    chat / story / campaign / read / feed / game / review / goals / settings / voice
  app.ts    启动、数据加载、Ctx
android/    Kotlin + Jetpack Compose 原生 Android 客户端
scripts/    数据下载、校验、构建、Android 资产导出与图标生成
tests/      vitest
docs/       数据来源与质量说明
```
