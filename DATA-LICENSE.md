# Lena 数据与内容许可说明

本文件说明 `public/data/` 与 `public/art/` 下派生数据与第三方素材的来源和许可边界。

> 仓库源代码许可（根目录 `LICENSE`）待仓库维护者最终选定后补充；在明确开源许可前，源代码默认保留所有权利，不代表公有领域。

## 1. 数据产物许可矩阵（`public/data/`）

| 文件 / 目录 | 来源与上游许可 | 再分发说明 |
| --- | --- | --- |
| `words.json`、`lookup.json`、`forms.json`、`wordbooks.json`、`wordbooks/*.json`、`word-details.json` | [ECDICT](https://github.com/skywind3000/ECDICT)（MIT）；见 [wordbooks-sources.md](public/data/wordbooks-sources.md) | 保留 MIT 声明；不冒充官方考试大纲 |
| `sentences.json`、`sentences/*.json` | [Tatoeba](https://tatoeba.org/)（CC BY 2.0 FR）、[UNPC](https://conferences.unite.un.org/uncorpus)（UN Parallel Corpus terms，须署名联合国并引用 Ziemski et al., 2016，不得暗示背书）、[WikiMatrix](https://opus.nlpl.eu/datasets/WikiMatrix)（**CC BY-SA 4.0**，引用 Schwenk et al., 2019）、[OpenSubtitles v2024](https://opus.nlpl.eu/datasets/OpenSubtitles)（ODC-BY），以及少量标注为 `story` 的本项目原创剧情回退例句 | 因包含 WikiMatrix 句对，含 WikiMatrix 条目的派生例句文件整体按 **CC BY-SA 4.0** 以相同方式共享，并保留各上游署名与来源标记 |
| `stories/<book>/<1..6>.json` | 本项目原创 7 册词书分支英文/双语剧情扩张段落 | 随项目源码许可管理，不冒充第三方开源语料 |
| `chat-examples/*.json` | 来源于上述例句池与本项目原创英文词书剧情句段 | 其中复用 WikiMatrix 的条目仍适用 **CC BY-SA 4.0** |
| `articles-index.json`、`articles/*.json` | 英文正文来自 [Project Gutenberg](https://www.gutenberg.org/)（美国公有领域，不保证其他司法辖区状态一致）；前 600 篇附逐段中文机器译文（Google Translate / Microsoft Translator / Argos Translate，按篇记录 `translation.provider`） | 机器译文仅作阅读辅助，保留原书链接、作者与译文提供方标注 |
| `feed.json` | 507 篇 [NASA Earth Observatory](https://sti.nasa.gov/disclaimers/) 报道 + 576 篇 [Stack Exchange](https://stackoverflow.com/help/licensing) 原帖（**CC BY-SA 2.5 / 3.0 / 4.0**） | Stack Exchange 条目须保留原作者署名、原帖链接与对应版本的 **CC BY-SA** 相同方式共享条款 |

## 2. 美术资产许可（`public/art/`）

- 剧情立绘、经典背景与二次元/Live2D 资产：详见 [public/art/story/CREDITS.md](public/art/story/CREDITS.md)，分别归属 LisadiKaprio（CC BY 4.0）、Aeihu（CC BY 3.0）、YunaRoe（署名使用）、きまぐれアフター（利用规约）、OpenGameArt CC BY 3.0 多位作者，以及项目自制/AI 生成资产。
- 书籍历史封面：详见 [public/art/covers/CREDITS.md](public/art/covers/CREDITS.md)（Project Gutenberg / Wikimedia 公有领域封面）。

## 3. Android 端可选离线模型与原生依赖

- Sherpa-ONNX（Apache 2.0）与 Kokoro 离线语音模型按需下载至用户设备本地存储，不提交进 Git 仓库。
