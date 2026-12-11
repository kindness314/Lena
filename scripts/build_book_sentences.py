#!/usr/bin/env python3
"""Stream-build supplemental sentences for non-CET6 wordbooks directly from
compressed archives in .data-sandbox/raw/ (Tatoeba -> UNPC -> WikiMatrix).

Outputs an intermediate candidate map to .tmp/book-sentences-raw.json, which
scripts/finalize-book-sentences.mjs converts via opencc-js (t2s) and splits into
public/data/sentences/{zk,gk,cet4,ielts,toefl}.json.
"""

import bz2
import io
import json
import os
import re
import sys
import zipfile
from collections import defaultdict

RAW = os.path.join(".data-sandbox", "raw")
DATA = os.path.join("public", "data")
TMP_OUT = os.path.join(".tmp", "book-sentences-raw.json")

TOKEN_RE = re.compile(r"[A-Za-z]+(?:['’-][A-Za-z]+)*")
END_PUNCT_RE = re.compile(r"""[.!?]["'”’)]?$""")
BAD_EN_RE = re.compile(r"[<>\[\]{}|\\]|https?://|www\.|@", re.I)
ALL_CAPS4_RE = re.compile(r"\b[A-Z]{4,}\b")
ALL_CAPS3_RE = re.compile(r"\b[A-Z]{3,}\b")
STRICT_EN_BAD = re.compile(r"[\u4e00-\u9fa5]|&[a-z]+;|&#\d+;|[#*{}|<>~`]|^\s*[-–—:;]|\.{3,}|[\u202a-\u202e\u200e\u200f]", re.I)
ENUM_PREFIX_RE = re.compile(r"^(?:\(?[ivxlcdm]+\)|\(?[a-z]\)|\d+(?:\.\d+)+[.)]?)\s+", re.I)
SPEAKER_PREFIX_RE = re.compile(r"^[A-Z][a-z]+:\s")
STRIP_NUM_RE = re.compile(r"^\s*\d{1,4}[.)]?\s+")

HAN_RE = re.compile(r"[\u4e00-\u9fa5]")
CANTONESE_RE = re.compile(r"[嘅係唔咗啲佢哋呢嗰咁咩喺嚟睇噉冇]")
STRICT_ZH_BAD = re.compile(r"[\\]|&[a-z]+;|&#\d+;|^\s*[-–—]|\.{3,}|[\u202a-\u202e\u200e\u200f]|^\s*[」』】”’）)]", re.I)
ZH_ENUM_RE = re.compile(r"^\s*(?:[（(]?[ivxlcdm]+[）)]|[㈠-㈩]|[①-⑳]|\d{1,4}[．.]|\d+(?:\.\d+)+[.)]?|[*•·])\s*", re.I)
LATIN_RE = re.compile(r"[A-Za-z]")
DIGIT_RE = re.compile(r"\d")
LOWER_RE = re.compile(r"[a-z]")

GLOSS_STOP = {
    "的", "地", "得", "了", "是", "在", "有", "和", "与", "或", "等", "及",
    "把", "被", "给", "对", "为", "以", "于", "从", "到", "使", "让", "令",
    "做", "进行", "表示", "某人", "某物", "事物", "东西", "一个", "一种",
    "上", "下", "中", "里", "外", "这", "那", "他", "她", "它", "我", "你",
    "以及", "等等", "什么", "怎么", "我们", "他们", "她们", "它们",
}


def strip_entities(text: str) -> str:
    return (
        text.replace("&apos;", "'")
        .replace("&#39;", "'")
        .replace("&quot;", '"')
        .replace("&#34;", '"')
        .replace("&nbsp;", " ")
    )


def acceptable_en(text: str, tokens: list[str], strict: bool = False) -> bool:
    n = len(tokens)
    if n < 4 or n > 20:
        return False
    L = len(text)
    if L < 12 or L > 240:
        return False
    if not END_PUNCT_RE.search(text):
        return False
    if BAD_EN_RE.search(text):
        return False
    if ALL_CAPS4_RE.search(text):
        return False
    if text.count("!") + text.count("?") > 2:
        return False
    if DIGIT_RE.search(text) and n < 7:
        return False
    if not strict:
        return True
    if STRICT_EN_BAD.search(text):
        return False
    if ENUM_PREFIX_RE.search(text) or SPEAKER_PREFIX_RE.search(text):
        return False
    if not LOWER_RE.search(text) or ALL_CAPS3_RE.search(text):
        return False
    return True


def acceptable_zh(text: str, strict: bool = False) -> bool:
    L = len(text)
    if L < 4 or L > 80:
        return False
    if not HAN_RE.search(text):
        return False
    if "http://" in text or "https://" in text or "www." in text:
        return False
    if not strict:
        return True
    if CANTONESE_RE.search(text) or STRICT_ZH_BAD.search(text) or ZH_ENUM_RE.search(text):
        return False
    latin = len(LATIN_RE.findall(text))
    if latin > max(8, L * 0.25):
        return False
    return True


def gloss_terms(zh: str) -> list[str]:
    cleaned = re.sub(r"[a-zA-Z]+\.", " ", str(zh))
    cleaned = re.sub(r"[（(][^）)]*[）)]", " ", cleaned)
    out: list[str] = []
    for part in re.split(r"[\s,，;；、/|]+", cleaned):
        term = re.sub(r"[^\u4e00-\u9fa5]", "", part)
        if len(term) > 2 and term[-1] in "的地得":
            term = term[:-1]
        if not term or len(term) > 8 or term in GLOSS_STOP or term in out:
            continue
        out.append(term)
    return out


def main() -> None:
    existing_sentences = json.load(open(os.path.join(DATA, "sentences.json"), encoding="utf8"))
    wordbooks = json.load(open(os.path.join(DATA, "wordbooks.json"), encoding="utf8"))
    forms = json.load(open(os.path.join(DATA, "forms.json"), encoding="utf8"))
    lookup = json.load(open(os.path.join(DATA, "lookup.json"), encoding="utf8"))

    # Merge wordbook inflections into forms
    entries = wordbooks["entries"]
    for w, row in entries.items():
        if len(row) > 4 and row[4]:
            for f in row[4]:
                fl = f.lower()
                if fl not in forms:
                    forms[fl] = w

    # Collect all non-CET6 words not already in sentences.json
    needed: set[str] = set()
    for book_id, word_list in wordbooks["books"].items():
        for w in word_list:
            if w not in existing_sentences:
                needed.add(w)

    target_by_lower = {w.lower(): w for w in needed}
    print(f"Target supplemental words: {len(needed)}", flush=True)

    # Load optional trad gloss variants if generated by helper
    gloss_variants_path = os.path.join(".tmp", "gloss-variants.json")
    gloss_by_word: dict[str, list[str]] = {}
    if os.path.exists(gloss_variants_path):
        gloss_by_word = json.load(open(gloss_variants_path, encoding="utf8"))
    else:
        for w in needed:
            g = lookup.get(w, {}).get("zh") or lookup.get(w.lower(), {}).get("zh") or (entries.get(w, ["", "", ""])[2])
            terms = gloss_terms(g)
            if terms:
                gloss_by_word[w] = terms

    def lemma_of(raw: str) -> str:
        low = raw.lower().replace("’", "'")
        if low.endswith("'s"):
            low = low[:-2]
        return forms.get(low, low)

    # --- Phase 1: Tatoeba ---
    print("Scanning Tatoeba...", flush=True)
    eng_links: dict[str, list[str]] = defaultdict(list)
    cmn_deg: dict[str, int] = defaultdict(int)
    eng_deg: dict[str, int] = defaultdict(int)
    with bz2.open(os.path.join(RAW, "cmn-eng_links.tsv.bz2"), "rt", encoding="utf8", errors="ignore") as f:
        for line in f:
            parts = line.rstrip("\n").split("\t")
            if len(parts) < 2:
                continue
            cid, eid = parts[0], parts[1]
            eng_links[eid].append(cid)
            cmn_deg[cid] += 1
            eng_deg[eid] += 1

    # Filter English sentences that appear in links AND match a target word
    eng_hit: dict[str, tuple[str, list[str], list[str]]] = {}
    needed_cmn_ids: set[str] = set()
    with bz2.open(os.path.join(RAW, "eng_sentences.tsv.bz2"), "rt", encoding="utf8", errors="ignore") as f:
        for line in f:
            parts = line.rstrip("\n").split("\t")
            if len(parts) < 3:
                continue
            eid = parts[0]
            if eid not in eng_links:
                continue
            text = parts[2].strip()
            tokens = TOKEN_RE.findall(text)
            if not acceptable_en(text, tokens, strict=False):
                continue
            matched = []
            seen_m = set()
            for tok in tokens:
                lem = lemma_of(tok)
                t = target_by_lower.get(lem) or target_by_lower.get(tok.lower())
                if t and t not in seen_m:
                    seen_m.add(t)
                    matched.append(t)
            if matched:
                eng_hit[eid] = (text, tokens, matched)
                for cid in eng_links[eid]:
                    needed_cmn_ids.add(cid)

    cmn_text: dict[str, str] = {}
    with bz2.open(os.path.join(RAW, "cmn_sentences.tsv.bz2"), "rt", encoding="utf8", errors="ignore") as f:
        for line in f:
            parts = line.rstrip("\n").split("\t")
            if len(parts) < 3:
                continue
            cid = parts[0]
            if cid not in needed_cmn_ids:
                continue
            text = parts[2].strip()
            if acceptable_zh(text, strict=False):
                cmn_text[cid] = text

    buckets: dict[str, dict[str, tuple[float, str, int, int]]] = defaultdict(dict)
    for eid, (en, tokens, matched) in eng_hit.items():
        ed = eng_deg[eid]
        best_zh = None
        best_tscore = -1e9
        best_cd = 99
        for cid in eng_links[eid]:
            zh = cmn_text.get(cid)
            if not zh:
                continue
            cd = cmn_deg[cid]
            tscore = (5 if ed == 1 and cd == 1 else (2 if ed == 1 or cd == 1 else 0)) - abs(len(zh) - 18) * 0.05
            if tscore > best_tscore:
                best_tscore = tscore
                best_zh = zh
                best_cd = cd
        if not best_zh:
            continue
        raw_lowers = [t.lower().replace("’", "'") for t in tokens]
        for target in matched:
            lem = target.lower()
            exact = lem in raw_lowers
            cnt = sum(1 for t in raw_lowers if lemma_of(t) == lem or t == lem)
            s = 0.0
            if exact:
                s += 6
            if 6 <= len(tokens) <= 12:
                s += 2
            if cnt == 1:
                s += 1
            if not DIGIT_RE.search(en):
                s += 1
            if ed == 1 and best_cd == 1:
                s += 5
            elif ed == 1 or best_cd == 1:
                s += 2
            s -= abs(len(tokens) - 9) * 0.15
            prev = buckets[target].get(en)
            if prev is None or s > prev[0]:
                buckets[target][en] = (s, best_zh, ed, best_cd)

    out: dict[str, list[list[str]]] = {}
    for target, mp in buckets.items():
        ranked = sorted(mp.items(), key=lambda kv: (-kv[1][0], len(kv[0]), kv[1][1]))[:2]
        out[target] = [[en, info[1], "tatoeba"] for en, info in ranked]

    print(f"Tatoeba covered: {len(out)} / {len(needed)}", flush=True)
    del eng_links, eng_hit, cmn_text, buckets

    # --- Phase 2: UNPC -> WikiMatrix ---
    missing = {w for w in needed if w not in out and w in gloss_by_word}
    print(f"Remaining missing (with gloss): {len(missing)}", flush=True)

    sources = [
        ("unpc", "UNPC.en-zh.txt.zip", "UNPC.en-zh.en", "UNPC.en-zh.zh", 5, 2_500_000),
        ("wikimatrix", "WikiMatrix.en-zh.txt.zip", "WikiMatrix.en-zh.en", "WikiMatrix.en-zh.zh", 4, 2_500_000),
    ]

    for src_id, zip_name, en_member, zh_member, bonus, max_lines in sources:
        if not missing:
            break
        zip_path = os.path.join(RAW, zip_name)
        if not os.path.exists(zip_path):
            print(f"Skip missing archive {zip_path}", flush=True)
            continue
        missing_lower = {w.lower(): w for w in missing}
        cands: dict[str, list[tuple[float, str, str]]] = defaultdict(list)
        saturated: set[str] = set()
        print(f"Scanning {src_id} for {len(missing)} words...", flush=True)
        with zipfile.ZipFile(zip_path) as zf:
            with io.TextIOWrapper(zf.open(en_member), encoding="utf8", errors="ignore") as fe, \
                 io.TextIOWrapper(zf.open(zh_member), encoding="utf8", errors="ignore") as fz:
                for line_no, (en_raw, zh_raw) in enumerate(zip(fe, fz), 1):
                    if line_no > max_lines:
                        break
                    if not missing_lower:
                        break
                    en = STRIP_NUM_RE.sub("", strip_entities(en_raw)).strip()
                    if len(en) < 12 or len(en) > 220:
                        continue
                    tokens = TOKEN_RE.findall(en)
                    if not (4 <= len(tokens) <= 20):
                        continue
                    hits = []
                    seen_h = set()
                    for tok in tokens:
                        low = tok.lower().replace("’", "'")
                        if low.endswith("'s"):
                            low = low[:-2]
                        t = missing_lower.get(low) or missing_lower.get(forms.get(low, ""))
                        if t and t not in seen_h:
                            seen_h.add(t)
                            hits.append(t)
                    if not hits:
                        continue
                    if not acceptable_en(en, tokens, strict=True):
                        continue
                    zh = STRIP_NUM_RE.sub("", strip_entities(zh_raw)).strip()
                    if not acceptable_zh(zh, strict=True):
                        continue
                    raw_lowers = [t.lower().replace("’", "'") for t in tokens]
                    for target in hits:
                        terms = gloss_by_word.get(target)
                        best_term = None
                        for term in terms or ():
                            if term in zh and (best_term is None or len(term) > len(best_term)):
                                best_term = term
                        if not best_term:
                            continue
                        lem = target.lower()
                        exact = lem in raw_lowers
                        s = float(bonus)
                        if exact:
                            s += 6
                        if 6 <= len(tokens) <= 14:
                            s += 2
                        if len(best_term) >= 2:
                            s += 2
                        if not DIGIT_RE.search(en):
                            s += 1
                        s -= abs(len(tokens) - 10) * 0.15
                        lst = cands[target]
                        if any(existing_en == en for _, existing_en, _ in lst):
                            continue
                        lst.append((s, en, zh))
                        if len(lst) >= 12:
                            lst.sort(key=lambda x: -x[0])
                            del lst[6:]
                            if lst[1][0] >= bonus + 9:
                                saturated.add(target)
                                missing_lower.pop(target.lower(), None)

        added = 0
        for target, lst in cands.items():
            lst.sort(key=lambda x: (-x[0], len(x[1]), x[2]))
            top = [[en, zh, src_id] for _, en, zh in lst[:2]]
            if top:
                out[target] = top
                missing.discard(target)
                added += 1
        print(f"{src_id} added: {added}, remaining: {len(missing)}", flush=True)

    os.makedirs(os.path.dirname(TMP_OUT), exist_ok=True)
    with open(TMP_OUT, "w", encoding="utf8") as f:
        json.dump(out, f, ensure_ascii=False)
    print(f"Total supplemental words covered: {len(out)} / {len(needed)}", flush=True)


if __name__ == "__main__":
    main()
