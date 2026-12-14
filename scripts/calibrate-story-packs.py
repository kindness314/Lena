#!/usr/bin/env python3
"""
Calibrate & sanitize all 6 anime story pack specs against actual story JSONs:
1. Strip 1-char CJK, <=2-char ASCII, and generic stopword/mood keywords that cause false-positive jumps.
2. Clear fragile hardcoded beatHint indices that misalign when expansion paragraphs are inserted,
   keeping beatHint=0 ONLY when the CG genuinely depicts Beat 0 of the actual merged chapter.
3. Verify every chapter-assigned CG/scene has concrete distinctive keywords present in its chapter.
4. Repack all 6 .tmp/story-packs/lena-story-pack-<book>.zip with version=4 cg_manifest.json.
"""
from __future__ import annotations

import json
import re
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
BOOKS = ["cet6", "zk", "gk", "cet4", "ielts", "toefl"]

STOPWORDS_EN = {
    "a", "an", "the", "and", "or", "but", "if", "in", "on", "at", "to", "of", "by", "as", "for", "from", "with",
    "into", "onto", "over", "under", "above", "below", "between", "through", "across", "around", "about",
    "is", "are", "was", "were", "be", "been", "being", "have", "has", "had", "do", "does", "did",
    "go", "goes", "went", "gone", "going", "get", "got", "make", "made", "take", "took", "give", "gave",
    "come", "came", "keep", "kept", "put", "set", "let", "run", "ran", "see", "saw", "say", "said",
    "ask", "asked", "tell", "told", "talk", "speak", "call", "called", "look", "watch", "hear", "listen",
    "know", "knew", "think", "thought", "find", "found", "use", "used", "try", "tried", "need", "want",
    "move", "moved", "turn", "turned", "hold", "held", "wait", "walk", "stand", "standing", "sit", "stay",
    "work", "play", "open", "close", "closed", "start", "stop", "end", "begin", "continue", "leave", "left",
    "read", "write", "written", "check", "checked", "notice", "noticed", "clear", "clean", "pass", "push",
    "pull", "carry", "bring", "send", "help", "assist", "care", "save", "meet", "show", "follow", "reach",
    "who", "what", "when", "where", "why", "how", "this", "that", "these", "those", "here", "there",
    "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "first", "second", "last",
    "next", "other", "another", "same", "different", "new", "old", "young", "good", "bad", "great", "small",
    "large", "big", "little", "long", "short", "high", "low", "early", "late", "fast", "slow", "hard", "easy",
    "far", "near", "full", "empty", "free", "real", "true", "safe", "sure", "ready", "still", "again", "already",
    "out", "up", "down", "off", "away", "back", "front", "side", "top", "inside", "outside", "own", "all",
    "any", "some", "many", "much", "few", "more", "most", "every", "each", "both", "very", "just", "only",
    "now", "then", "today", "tomorrow", "yesterday", "before", "after", "while", "during", "until", "since",
    "day", "time", "year", "hour", "minute", "moment", "morning", "afternoon", "evening", "night", "dusk",
    "way", "place", "part", "thing", "point", "area", "group", "team", "world", "life", "home", "house",
    "room", "door", "wall", "floor", "window", "light", "dark", "bright", "warm", "cold", "cool", "dry", "wet",
    "quiet", "silent", "calm", "soft", "gentle", "kind", "glad", "happy", "smile", "smiling", "laugh", "sad",
    "worry", "worried", "angry", "hope", "relief", "thank", "thanks", "peace", "comfort", "surprise", "suddenly",
    "people", "person", "man", "woman", "men", "women", "child", "children", "boy", "girl", "family", "friend",
    "neighbor", "neighbour", "everyone", "somebody", "someone", "nobody", "hand", "eye", "eyes", "face", "voice",
    "head", "word", "words", "name", "names", "line", "page", "paper", "note", "list", "copy", "form", "mark",
    "sign", "signed", "file", "record", "plan", "air", "sky", "water", "rain", "wind", "sun", "lena",
}

STOPWORDS_ZH = {
    "微笑", "温暖", "安静", "清晨", "黄昏", "夜晚", "时间", "记录", "核对", "阅读", "翻看", "等待",
    "希望", "感谢", "发现", "突然", "沉默", "担心", "离开", "出发", "回来", "进入", "打开", "关门",
    "大家", "人们", "朋友", "家人", "这里", "那里", "开始", "结束", "最后", "第一", "孩子", "妇人",
    "路线", "道路", "工作", "办法", "事情", "地方", "问题", "回答", "声音", "今天", "明天", "昨天",
    "欣慰", "陪伴", "倾听", "平静", "晴朗", "晴天", "平安", "协助", "人手", "出门", "时刻", "期限",
    "名字", "姓名", "名单", "副本", "文件", "纸张", "窗户", "门口", "房间", "屋里", "外面", "里面",
    "五点", "四个人", "两个时间", "早上", "晚上", "下午", "中午",
}


def book_scene(story: dict, path: list[int]) -> list[list[str]]:
    if len(path) == 0:
        base = story["opening"]["text"]
    elif len(path) == 1:
        base = story["briefing"]["text"]
    elif len(path) == 2:
        base = story["missions"][path[1]]["chapter"]["text"]
    elif len(path) == 3:
        base = story["missions"][path[1]]["approaches"][path[2]]["hearing"]
    elif len(path) == 4:
        app = story["missions"][path[1]]["approaches"][path[2]]
        lead = [app["decisionLead"]] if app.get("decisionLead") else []
        base = lead + story["decision"]["text"]
    else:
        m_idx, a_idx, r_idx = path[1], path[2], path[4]
        app = story["missions"][m_idx]["approaches"][a_idx]
        end = story["endings"][m_idx][r_idx]["text"]
        aft = [app["aftermath"]] if app.get("aftermath") else []
        out = app["outcomes"][r_idx]
        base = (end + aft + out) if story.get("aftermathPosition") == "after" else (aft + end + out)

    extra = story.get("expansion", [])
    exp = extra[len(path)] if len(path) < len(extra) else []
    if not exp:
        return base
    boundaries = [1, max(0, len(base) - 1), 0, len(base), 0, len(base)]
    at = min(max(0, boundaries[len(path)]), len(base))
    return list(base[:at]) + list(exp) + list(base[at:])


def is_ascii_word(s: str) -> bool:
    return all(ord(c) < 128 for c in s)


def clean_keyword(raw: str) -> str | None:
    k = raw.strip().lower()
    if not k:
        return None
    if is_ascii_word(k):
        if " " not in k:
            if len(k) < 3 or k in STOPWORDS_EN:
                return None
        else:
            toks = [t for t in re.split(r"[^a-z0-9]+", k) if t]
            if not toks or all(t in STOPWORDS_EN or len(t) <= 2 for t in toks):
                return None
    else:
        # CJK: must be >= 2 characters and not a generic stopword
        if len(k) < 2 or k in STOPWORDS_ZH:
            return None
    return k


def build_word_rx(k: str) -> re.Pattern[str] | None:
    if is_ascii_word(k):
        if " " not in k and "-" not in k:
            if len(k) < 3 or k in STOPWORDS_EN:
                return None
            if len(k) >= 4 and k.endswith("y") and k[-2] not in "aeiou":
                return re.compile(r"\b" + re.escape(k[:-1]) + r"(?:y|ies|ied|ying)\b")
            if len(k) >= 4 and k.endswith("e") and not k.endswith("ee"):
                return re.compile(r"\b" + re.escape(k[:-1]) + r"(?:e|es|ed|ing)\b")
            return re.compile(r"\b" + re.escape(k) + r"(?:s|es|ed|ing)?\b")
        parts = [p for p in re.split(r"[\s-]+", k) if p]
        expr = r"[\s-]+".join(
            (re.escape(p) + r"(?:s|es)?") if idx == len(parts) - 1 else re.escape(p)
            for idx, p in enumerate(parts)
        )
        return re.compile(r"\b" + expr + r"\b")
    return None


def kw_matches_corpus(k: str, corpus: str) -> bool:
    rx = build_word_rx(k)
    if rx is not None:
        return rx.search(corpus) is not None
    return len(k) >= 2 and k in corpus


def extract_distinctive_terms(title_en: str, title_zh: str, caption_zh: str, chapter_corpus: str) -> list[str]:
    extras: list[str] = []
    for tok in re.findall(r"[a-zA-Z]{4,}", title_en.lower()):
        if tok not in STOPWORDS_EN and kw_matches_corpus(tok, chapter_corpus):
            extras.append(tok)
    zh_src = f"{title_zh} {caption_zh}"
    for m in re.findall(r"[\u4e00-\u9fa5]{2,4}", zh_src):
        if m not in STOPWORDS_ZH and m in chapter_corpus:
            extras.append(m)
    return extras


def first_beat_text(paras: list[list[str]]) -> str:
    if not paras:
        return ""
    en, zh = paras[0][0].strip(), paras[0][1].strip()
    en0 = re.split(r'(?<=[.!?])\s+(?=[A-Z“‘"])', en)[0] if en else ""
    zh0 = re.split(r'(?<=[。！？])(?![”’"」』])', zh)[0] if zh else ""
    return f"{en0} {zh0}".lower()


def chapter_corpora(story: dict) -> tuple[dict[tuple[int, int], str], dict[int, list[str]]]:
    """Walk ALL 24 routes to build exact (chapterIdx, missionIdx) corpora and ALL route Beat-0 texts."""
    full: dict[tuple[int, int], list[str]] = {}
    beat0: dict[int, list[str]] = {}

    def add_paras(ch: int, m: int, paras: list[list[str]]) -> None:
        txt = " ".join(f"{en} {zh}" for en, zh in paras).lower()
        full.setdefault((ch, m), []).append(txt)
        full.setdefault((ch, -1), []).append(txt)
        b0 = first_beat_text(paras)
        lst = beat0.setdefault(ch, [])
        if b0 and b0 not in lst:
            lst.append(b0)

    add_paras(0, -1, book_scene(story, []))
    add_paras(1, -1, book_scene(story, [0]))
    for m in range(4):
        add_paras(2, m, book_scene(story, [0, m]))
        for a in range(2):
            add_paras(3, m, book_scene(story, [0, m, a]))
            add_paras(4, m, book_scene(story, [0, m, a, 0]))
            for r in range(3):
                add_paras(5, m, book_scene(story, [0, m, a, 0, r]))
    return ({k: " ".join(v) for k, v in full.items()}, beat0)


def calibrate_book(book: str) -> None:
    spec_path = (
        ROOT / "scripts" / "cet6-anime-pack-spec.json"
        if book == "cet6"
        else ROOT / "scripts" / "story-packs" / f"{book}-spec.json"
    )
    story = json.loads((ROOT / f"android/app/src/main/assets/data/stories/{book}.json").read_text(encoding="utf-8"))
    spec = json.loads(spec_path.read_text(encoding="utf-8"))
    corpora, beat0_texts = chapter_corpora(story)

    removed_total = 0
    cleared_hints = 0
    kept_hints = 0
    enriched = 0

    for item in spec["items"]:
        ch = item.get("chapterIdx", -1)
        m_idx = item.get("missionIdx", -1)
        orig_kws = item.get("keywords", [])
        cleaned: list[str] = []
        seen = set()
        for raw in orig_kws:
            ck = clean_keyword(raw)
            if ck and ck not in seen:
                seen.add(ck)
                cleaned.append(ck)
            else:
                removed_total += 1

        # Enrich ONLY from this exact (chapter, mission) corpus; never borrow from other missions when missionIdx >= 0
        corp_key = (ch, m_idx)
        if ch >= 0 and corp_key in corpora:
            corp = corpora[corp_key]
            hits_in_ch = [k for k in cleaned if kw_matches_corpus(k, corp)]
            if len(hits_in_ch) < 3:
                for extra in extract_distinctive_terms(
                    item.get("titleEn", ""),
                    item.get("titleZh", ""),
                    item.get("captionZh", ""),
                    corp,
                ):
                    ck = clean_keyword(extra)
                    if ck and ck not in seen:
                        seen.add(ck)
                        cleaned.append(ck)
                        enriched += 1

        item["keywords"] = cleaned

        # Fix beatHint: ONLY keep beatHint=0 if ch in (0, 1, 3, 5) where beat 0 is core opening
        # AND the item's cleaned keywords match Beat 0 across ALL routes of that chapter!
        old_bh = item.get("beatHint", -1)
        if old_bh >= 0:
            b0_list = beat0_texts.get(ch, [])
            if old_bh == 0 and ch in (0, 1, 3, 5) and m_idx == -1 and b0_list:
                if all(any(kw_matches_corpus(k, b0) for k in cleaned) for b0 in b0_list):
                    item["beatHint"] = 0
                    kept_hints += 1
                else:
                    item["beatHint"] = -1
                    cleared_hints += 1
            else:
                item["beatHint"] = -1
                cleared_hints += 1

    spec["version"] = 4
    spec_path.write_text(json.dumps(spec, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    # Repack zip using existing cached WebP images
    out_root = ROOT / ".tmp" / "story-packs" / book
    zip_path = ROOT / ".tmp" / "story-packs" / f"lena-story-pack-{book}.zip"
    manifest_items = []
    for item in spec["items"]:
        stem = item["id"]
        rel_path = f"cg/{stem}.webp"
        dst = out_root / rel_path
        if not dst.exists():
            raise FileNotFoundError(f"Missing cached image: {dst}")
        manifest_items.append({
            "id": stem,
            "chapterIdx": item.get("chapterIdx", -1),
            "missionIdx": item.get("missionIdx", -1),
            "beatHint": item.get("beatHint", -1),
            "kind": item.get("kind", "cg"),
            "titleZh": item["titleZh"],
            "titleEn": item.get("titleEn", ""),
            "captionZh": item.get("captionZh", ""),
            "filePath": rel_path,
            "unlockHint": item.get("unlockHint", f"阅读《{spec.get('bookLabel', book)}》剧情对应桥段自动解锁"),
            "keywords": item.get("keywords", []),
            "speakers": item.get("speakers", []),
            "moods": item.get("moods", []),
        })
    manifest = {"book": book, "version": 4, "cgs": manifest_items}
    manifest_path = out_root / "cg_manifest.json"
    manifest_path.write_text(json.dumps(manifest, ensure_ascii=False, indent=2), encoding="utf-8")

    with zipfile.ZipFile(zip_path, "w", compression=zipfile.ZIP_STORED) as zf:
        zf.write(manifest_path, "cg_manifest.json")
        for entry in manifest_items:
            zf.write(out_root / entry["filePath"], entry["filePath"])

    mb = zip_path.stat().st_size / (1024 * 1024)
    print(
        f"[{book:5s}] v4 repacked ({mb:.2f} MB) | stripped_noise_kws={removed_total:3d} "
        f"| enriched={enriched:2d} | beatHint kept={kept_hints} cleared={cleared_hints}"
    )


def main():
    for book in BOOKS:
        calibrate_book(book)


if __name__ == "__main__":
    main()
