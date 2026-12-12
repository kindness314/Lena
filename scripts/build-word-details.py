#!/usr/bin/env python3
"""从本地 ECDICT 与 Tatoeba 英文真语料构建结构化词条详情：
- s: 分词性释义 [[pos, zh], ...]
- p: 高频常见短语与搭配 [[phrase, zh], ...]（按 Tatoeba 真实使用频次排序，优先动词/介词短语与日常搭配）
- x: 词形变化（可选，如过去式/过去分词/现在分词/复数/比较级）
输出至 public/data/word-details.json（按需懒加载，不占 PWA 预缓存）。
"""
from __future__ import annotations

import bz2
import csv
import json
import re
from collections import Counter, defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ECDICT = ROOT / ".data-sandbox" / "raw" / "ecdict.csv"
TATOEBA_EN = ROOT / ".data-sandbox" / "raw" / "eng_sentences.tsv.bz2"
OUT = ROOT / "public" / "data" / "word-details.json"

POS_RE = re.compile(r"^(n|v|vt|vi|a|adj|ad|adv|prep|conj|pron|num|art|int|aux|det|pl)\.\s*(.+)$", re.I)
POS_NORM = {
    "n": "n.",
    "v": "v.",
    "vt": "vt.",
    "vi": "vi.",
    "a": "adj.",
    "adj": "adj.",
    "ad": "adv.",
    "adv": "adv.",
    "prep": "prep.",
    "conj": "conj.",
    "pron": "pron.",
    "num": "num.",
    "art": "art.",
    "int": "int.",
    "aux": "aux.",
    "det": "det.",
    "pl": "pl.",
}
BAD_DOMAIN = re.compile(
    r"\[(?:医|电|计|机|化|物|生|法|经|建|军|航|矿|农|林|水|地|天|数|音|体|网|网络|美|英|古|俚|方|宗|哲|心|商|财|印|纺|冶|船|铁|邮|汽|动|植|解|病|药|税|证|管|逻|语|史|艺|戏|影|摄|烹|服|体|棋|牌|澳|苏|爱|印|日|德|拉|希|圣)"
    r"|<[法古俚美英方俗罕废拉德意西日俄希圣]>"
    r"|\[网络\]"
)
PHRASE_OK = re.compile(r"^[a-z][a-z' -]{2,36}$")
WORD_RE = re.compile(r"[a-z]+(?:'[a-z]+)?")
PARTICLES = {
    "in", "on", "at", "to", "of", "for", "with", "from", "by", "out", "up", "down",
    "off", "back", "over", "into", "about", "away", "after", "through", "under", "as",
}
STOP_HEADS = {"the", "a", "an", "to", "of", "in", "on", "at", "for", "by", "with", "be", "is", "are", "was", "were", "do", "does", "did", "have", "has", "had"}
BIO_NOISE = re.compile(r"(?:菌|藻|藓|苔|蕨|蝉|蛾|蝶|蜂|蚁|蝇|蚊|蟹|螺|蛤|鳗|鳕|鲨|鸥|鹳|鹭|鹧|松鼠|灌木|乔木|草本|亚种|属植物|科植物|科动物|科鱼|踺子)")
PROPER_ADJ = {"arab", "american", "british", "chinese", "english", "french", "german", "greek", "indian", "irish", "italian", "japanese", "latin", "mexican", "polish", "roman", "russian", "scottish", "spanish", "turkish", "welsh"}
SELF_FORM_RE = re.compile(r"的过去式|的过去分词|的现在分词|的复数|的第三人称")
EXCHANGE_LABELS = {
    "p": "过去式",
    "d": "过去分词",
    "i": "现在分词",
    "3": "三单",
    "s": "复数",
    "r": "比较级",
    "t": "最高级",
}


def load_active_words() -> set[str]:
    legacy = json.loads((ROOT / "public" / "data" / "words.json").read_text(encoding="utf-8"))
    wb = json.loads((ROOT / "public" / "data" / "wordbooks.json").read_text(encoding="utf-8"))
    return {x["w"].lower() for x in legacy} | {k.lower() for k in wb["entries"].keys()}


def parse_senses(raw_tr: str) -> list[list[str]]:
    """解析 ECDICT 多行词性释义为 [[pos, zh], ...]，合并相同词性、裁剪过长条文。"""
    if not raw_tr:
        return []
    grouped: dict[str, list[str]] = {}
    order: list[str] = []
    for line in raw_tr.replace("\\n", "\n").splitlines():
        line = re.sub(r"<[^>]{1,6}>", "", line).strip()
        if not line or BAD_DOMAIN.search(line) or SELF_FORM_RE.search(line):
            continue
        m = POS_RE.match(line)
        if m:
            pos = POS_NORM.get(m.group(1).lower(), m.group(1).lower() + ".")
            body = m.group(2).strip()
        else:
            pos = ""
            body = line
        # 只保留每行前 4 个核心义项，避免单行冗长
        parts = [p.strip() for p in re.split(r"[,，;；]", body) if p.strip()]
        if not parts:
            continue
        short = "，".join(parts[:4])
        if pos not in grouped:
            grouped[pos] = []
            order.append(pos)
        if short not in grouped[pos]:
            grouped[pos].append(short)

    out: list[list[str]] = []
    for pos in order[:5]:
        merged = "；".join(grouped[pos][:2])
        if len(merged) > 48:
            merged = "，".join(re.split(r"[,，;；]", merged)[:4])
        out.append([pos, merged])
    return out


def parse_exchange(raw_ex: str, headword: str) -> list[str]:
    """提取简明词形变化（仅在包含常见变化时返回，去重同形）。"""
    if not raw_ex:
        return []
    out: list[str] = []
    seen: set[str] = set()
    for part in raw_ex.split("/"):
        if ":" not in part:
            continue
        code, form = part.split(":", 1)
        form = form.strip()
        if code not in EXCHANGE_LABELS or not form or form == headword:
            continue
        key = f"{code}:{form}"
        if key in seen:
            continue
        seen.add(key)
        out.append(f"{EXCHANGE_LABELS[code]} {form}")
    # 若只是最常规的 s/3 规则复数且无不规则动词/比较级变化，精简保留最多 4 项
    return out[:4]


def clean_phrase_zh(raw_tr: str) -> str | None:
    if not raw_tr:
        return None
    for line in raw_tr.replace("\\n", "\n").splitlines():
        line = line.strip()
        if not line or BAD_DOMAIN.search(line) or BIO_NOISE.search(line):
            continue
        if "[" in line or "]" in line or "<" in line or ">" in line:
            continue
        line = POS_RE.sub(r"\2", line).strip()
        # 去掉冗长括号补充与末尾标点，统一中文逗号
        line = re.sub(r"[(（][^()（）]{8,}[)）]", "", line)
        line = re.sub(r"\s*,\s*", "，", line).rstrip("：:；;,，")
        parts = [p.strip() for p in re.split(r"[;；]", line) if p.strip()]
        if not parts:
            continue
        zh = "；".join(parts[:2])
        if len(zh) > 22:
            zh = "，".join(p.strip() for p in re.split(r"[,，;；]", zh)[:2] if p.strip())
        if 1 < len(zh) <= 24 and re.search(r"[\u4e00-\u9fa5]", zh):
            return zh
    return None


def main() -> None:
    active = load_active_words()
    print(f"Active headwords: {len(active)}")

    senses_map: dict[str, list[list[str]]] = {}
    exchange_map: dict[str, list[str]] = {}
    # phrase_text -> (zh, bnc_frq_hint)
    phrase_zh: dict[str, str] = {}
    phrase_tokens_by_len: dict[int, set[str]] = {2: set(), 3: set(), 4: set()}
    word_to_phrases: dict[str, list[str]] = defaultdict(list)

    with open(ECDICT, encoding="utf-8", errors="replace") as f:
        for row in csv.DictReader(f):
            raw_w = (row.get("word") or "").strip()
            if not raw_w:
                continue
            low = raw_w.lower()
            tr = (row.get("translation") or "").strip()

            if low in active and (raw_w == low or low not in senses_map):
                s = parse_senses(tr)
                if s and (raw_w == low or low not in senses_map):
                    senses_map[low] = s
                ex = parse_exchange((row.get("exchange") or "").strip(), low)
                if ex and (raw_w == low or low not in exchange_map):
                    exchange_map[low] = ex
                if raw_w == low:
                    continue

            # 收集 2-4 词小写常见短语与搭配
            if " " not in raw_w or raw_w != low or not PHRASE_OK.match(low):
                continue
            toks = low.split()
            n = len(toks)
            if not (2 <= n <= 4):
                continue
            hits = [t for t in set(toks) if t in active and (len(t) >= 3 or t in active)]
            if not hits:
                continue
            zh = clean_phrase_zh(tr)
            if not zh:
                continue
            if low not in phrase_zh:
                phrase_zh[low] = zh
                phrase_tokens_by_len[n].add(low)
                for t in hits:
                    word_to_phrases[t].append(low)

    print(f"Structured senses: {len(senses_map)} | candidate clean phrases: {len(phrase_zh)}")

    # 扫描 Tatoeba 英文句子统计每个候选短语的真实日常出现频次
    freq: Counter[str] = Counter()
    p2, p3, p4 = phrase_tokens_by_len[2], phrase_tokens_by_len[3], phrase_tokens_by_len[4]
    sent_count = 0
    with bz2.open(TATOEBA_EN, "rt", encoding="utf-8", errors="replace") as f:
        for line in f:
            parts = line.split("\t", 2)
            if len(parts) < 3:
                continue
            sent_count += 1
            toks = WORD_RE.findall(parts[2].lower())
            L = len(toks)
            for i in range(L - 1):
                g2 = f"{toks[i]} {toks[i+1]}"
                if g2 in p2:
                    freq[g2] += 1
                if i + 2 < L:
                    g3 = f"{g2} {toks[i+2]}"
                    if g3 in p3:
                        freq[g3] += 1
                    if i + 3 < L:
                        g4 = f"{g3} {toks[i+3]}"
                        if g4 in p4:
                            freq[g4] += 1

    print(f"Scanned {sent_count} Tatoeba sentences | phrases attested in corpus: {len(freq)}")

    # 同时补充项目内置文章与故事里的短语频次，贴近本书真实阅读语境
    corpus_paths = [ROOT / "public" / "data" / "feed.json"]
    art_single = ROOT / "public" / "data" / "articles.json"
    art_dir = ROOT / "public" / "data" / "articles"
    if art_single.exists():
        corpus_paths.append(art_single)
    elif art_dir.exists():
        corpus_paths.extend(sorted(art_dir.glob("*.json")))
    for corpus_path in corpus_paths:
        if not corpus_path.exists():
            continue
        items = json.loads(corpus_path.read_text(encoding="utf-8"))
        for item in items:
            for para in item.get("paragraphs") or []:
                toks = WORD_RE.findall(para.lower())
                L = len(toks)
                for i in range(L - 1):
                    g2 = f"{toks[i]} {toks[i+1]}"
                    if g2 in p2:
                        freq[g2] += 1
                    if i + 2 < L:
                        g3 = f"{g2} {toks[i+2]}"
                        if g3 in p3:
                            freq[g3] += 1
                        if i + 3 < L:
                            g4 = f"{g3} {toks[i+3]}"
                            if g4 in p4:
                                freq[g4] += 1

    # 为每个词挑选最多 4 条最实用、最多样的短语与搭配
    details: dict[str, dict] = {}
    with_phrases = 0
    for w in sorted(active):
        cands = word_to_phrases.get(w, [])
        scored: list[tuple[float, str, str]] = []
        for p in cands:
            c = freq.get(p, 0)
            toks = p.split()
            if any(t in PROPER_ADJ for t in toks):
                continue
            has_particle = any(t in PARTICLES for t in toks)
            is_phrasal = has_particle and (toks[0] == w or toks[-1] == w or len(toks) >= 3)
            # 没在任何真实语料里出现过且不含常见介词/副词短语结构的冷僻名词词组直接过滤，防止生僻词条混入
            if c == 0 and not (is_phrasal and len(toks) == 2 and toks[0] == w and toks[1] in PARTICLES):
                continue
            # 过滤纯粹冠词+单名词的无信息搭配（如 "a harbor", "the scale"）
            if len(toks) == 2 and (toks[0] in {"a", "an", "the", "my", "your", "his", "her", "its", "our", "their", "this", "that"}):
                continue
            # 综合评分：真实频次为主，适度偏好动词/介词短语（phrasal verbs & idioms）
            score = c * (1.35 if is_phrasal else 1.0) + (2.0 if is_phrasal else 0.0) - (0.3 if len(toks) == 4 else 0.0)
            scored.append((score, p, phrase_zh[p]))

        scored.sort(key=lambda x: (-x[0], len(x[1]), x[1]))
        picked: list[list[str]] = []
        seen_zh: set[str] = set()
        for _, p, zh in scored:
            # 跳过高度重叠的冗余搭配（例如已有 "propose to" 又来 "propose to sb" 同义）
            if zh in seen_zh:
                continue
            if any(
                p.startswith(existing[0] + " ") or existing[0].startswith(p + " ")
                or (existing[1][:2] == zh[:2] and (p in existing[0] or existing[0] in p))
                for existing in picked
            ):
                continue
            seen_zh.add(zh)
            picked.append([p, zh])
            if len(picked) >= 4:
                break

        entry: dict = {}
        if w in senses_map:
            entry["s"] = senses_map[w]
        if picked:
            entry["p"] = picked
            with_phrases += 1
        if w in exchange_map:
            entry["x"] = exchange_map[w]
        if entry:
            details[w] = entry

    raw_json = json.dumps(details, ensure_ascii=False, separators=(",", ":"))
    OUT.write_text(raw_json, encoding="utf-8")
    print(f"Wrote {OUT.relative_to(ROOT)}: {len(details)} words, {with_phrases} with phrases/collocations ({with_phrases/len(active)*100:.1f}%), {len(raw_json)/1024:.1f} KB")

    # 抽检 15 个高频多义词
    print("\n=== Spot-check 15 polysemous words ===")
    for sw in ["current", "scale", "charge", "bear", "spring", "address", "issue", "propose", "light", "harbor", "swamp", "figure", "record", "run", "book"]:
        d = details.get(sw)
        print(f"\n[{sw}]")
        if d:
            print("  senses :", d.get("s"))
            print("  phrases:", d.get("p"))
            print("  forms  :", d.get("x"))


if __name__ == "__main__":
    main()
