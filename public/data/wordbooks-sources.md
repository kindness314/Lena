# Lena 词书来源

中考、高考、四级、全六级（`cet6_full`）、雅思和托福采用 [ECDICT](https://github.com/skywind3000/ECDICT) 社区词典在 `tag` 字段里的 `zk`、`gk`、`cet4`、`cet6`、`ielts` 和 `toefl` 标签。标签可以重叠，考试分类属于第三方整理。详见 ECDICT 的[数据格式](https://github.com/skywind3000/ECDICT#数据格式)和[选词说明](https://github.com/skywind3000/ECDICT/wiki/选词)。六级精简版（`cet6`）沿用 Lena 的 2,636 词及其顺序和词条 ID。

| 词书 | 词数 | 与六级重合 |
| --- | ---: | ---: |
| 中考 | 1,600 | 0 |
| 高考 | 3,674 | 0 |
| 四级 | 3,844 | 1,630 |
| 六级（精简） | 2,636 | 2,636 |
| 全六级（`cet6_full`） | 5,406 | 2,636 |
| 雅思 | 5,038 | 1,634 |
| 托福 | 6,970 | 1,730 |

七册合计 11,344 个去重词条（含 2,636 基础词与 8,708 扩展词）。中考与高考重合 1,552 词，雅思与托福重合 2,910 词。学习记录按词条拼写共享，所以重合词保有同一份复习进度。六级精简版沿用早期选词时排除中考与高考标签的规则。

生成器按空白分隔的完整标签取词，保留有中文释义的单个英文词条，包括带连字符或撇号的词，以及源词典单独标注的部分变形。多词短语和已知拼写误录 `reservior`、`uptodate` 不入书。排序依据是 BNC 与当代语料库中较靠前的正数词频名次。释义取自 ECDICT，显示简短的中文义项。教材和考试范围以各主办方的当期说明为准。

生成器只读本地的 `.data-sandbox/raw/ecdict.csv`，并与 `scripts/sources/raw.json` 校验 SHA-256。该快照记录于 2026-10-24，SHA-256 为 `1a6947e04785db63613a92e14903cdae7954f7e84860b10e68e5c7cbb3f9c3cf`。 [ECDICT CSV](https://raw.githubusercontent.com/skywind3000/ECDICT/master/ecdict.csv)

- `node scripts/build-wordbooks.mjs` 从固定快照重新生成词书。
- `node scripts/build-wordbooks.mjs --check` 对照本地原始快照检验词书内容。
- `node scripts/check-wordbooks.mjs` 独立检查已发布数据的来源、数量、重合、释义和六级快照。

## ECDICT license

MIT License

Copyright (c) 2025 Linwei

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
