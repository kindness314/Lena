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
from collections import Counter, defaultdict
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
    "could", "would", "should", "might", "must", "shall", "will", "something", "anything", "nothing",
    "everything", "public", "student", "teacher", "recording", "station", "panel", "rabbit", "mill",
}

STOPWORDS_ZH = {
    "微笑", "温暖", "安静", "清晨", "黄昏", "夜晚", "时间", "记录", "核对", "阅读", "翻看", "等待",
    "希望", "感谢", "发现", "突然", "沉默", "担心", "离开", "出发", "回来", "进入", "打开", "关门",
    "大家", "人们", "朋友", "家人", "这里", "那里", "开始", "结束", "最后", "第一", "孩子", "妇人",
    "路线", "道路", "工作", "办法", "事情", "地方", "问题", "回答", "声音", "今天", "明天", "昨天",
    "欣慰", "陪伴", "倾听", "平静", "晴朗", "晴天", "平安", "协助", "人手", "出门", "时刻", "期限",
    "名字", "姓名", "名单", "副本", "文件", "纸张", "窗户", "门口", "房间", "屋里", "外面", "里面",
    "五点", "四个人", "两个时间", "早上", "晚上", "下午", "中午", "师傅", "学生", "广播",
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
        if b0 not in lst:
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


SENT_SPLIT = re.compile(r'(?<=[.!?…])\s+(?=[A-Z"\'\u201c(])')
ZH_SPLIT = re.compile(r'(?<=[。！？…])')
ZH_SPEAKER_RE = re.compile(r'([A-Za-z\u4e00-\u9fa5]{1,8})(?:说道|问道|答道|低声道|轻声说|笑着说|叹了口气|解释道|提醒道|喊道|回应道|补充道|说|问|答)[：:]')
EN_SPEAKER_RE = re.compile(r'\b([A-Z][a-z]{1,14})\s+(?:said|asked|replied|answered|whispered|murmured|added|called|told|explained|noted|warned|insisted|laughed|sighed)\b')
MOOD_ANGRY = re.compile(r"\b(?:angry|furious|glared|shouted|snapped|refused|protest|accuse|accused|demanded|insisted)\b|愤怒|生气|质问|喝道|拒绝|拍桌")
MOOD_SAD = re.compile(r"\b(?:sad|tears|cried|wept|grief|sorry|mourned|sigh|sighed|quietly|funeral|ache)\b|难过|哭|泪|叹气|悲伤|沉默|遗憾|葬礼")
MOOD_SMILE = re.compile(r"\b(?:smiled|smiling|laughed|laughing|warmly|glad|happy|cheerful|relieved|grateful|gentle|kindly)\b|笑|温和|开心|高兴|欣慰|温暖|感激|松了口气")
MOOD_THINK = re.compile(r"\b(?:thought|wondered|checked|note|noted|studied|examined|read|reading|measured|record|ledger|clue|remembered|asked)\b|思考|想着|核对|查看|端详|笔记|线索|记起|问道")

BUILTIN_CET6_FOR_SIM = [
    {"id": "cg_cet6_01_station_rain", "chapterIdx": 0, "missionIdx": -1, "beatHint": 0, "kind": "cg", "keywords": ["nanbu station", "freezing rain", "seam", "five lines", "platform", "winter rain", "南埠站", "冻雨", "铁皮", "屋顶", "五条线路", "站台"]},
    {"id": "cg_cet6_02_tide_paper", "chapterIdx": 0, "missionIdx": -1, "beatHint": -1, "kind": "cg", "keywords": ["tide paper", "lead seal", "rice porridge", "porridge", "00:43", "dispatch", "su", "潮纸", "铅封", "白粥", "调度室", "苏婶", "黄铜钥匙", "铜钥匙"]},
    {"id": "cg_cet6_03_ferry_crossing", "chapterIdx": 2, "missionIdx": 0, "beatHint": -1, "kind": "cg", "keywords": ["ferry", "stern", "salt scale", "piling", "red lamp", "gangplank", "crossing", "wharf", "boat", "渡船", "盐秤", "船尾", "护桩", "码头", "渡口", "跳板"], "speakers": ["Wen Lu", "Qin"], "moods": ["sad", "neutral"]},
    {"id": "cg_cet6_04_gatehouse_lamp", "chapterIdx": 2, "missionIdx": 1, "beatHint": -1, "kind": "cg", "keywords": ["gatehouse", "wind-up lamp", "machine print", "rivet", "work notebook", "gauge", "cable trench", "sluice", "liang song", "闸房", "发条灯", "备用柜", "控制箱", "工作本", "开闸", "梁松"], "speakers": ["Cen", "Liang Song"], "moods": ["think", "sad"]},
    {"id": "cg_cet6_08_school_corridor", "chapterIdx": 2, "missionIdx": 2, "beatHint": -1, "kind": "cg", "keywords": ["school", "corridor", "classroom", "register", "roll call", "exercise book", "blackboard", "an qing", "学校", "走廊", "教室", "借读", "名册", "点名", "练习簿", "安晴"], "speakers": ["An Qing"], "moods": ["neutral", "think"]},
    {"id": "cg_cet6_07_clinic_cup", "chapterIdx": 2, "missionIdx": 3, "beatHint": -1, "kind": "cg", "keywords": ["clinic", "dr. luo", "patient", "oxygen", "teacup", "clean cup", "ward", "medicine", "hospital", "observation", "admission", "诊所", "医务室", "罗医生", "病人", "氧气", "茶杯", "留观"], "speakers": ["Luo"], "moods": ["neutral", "sad"]},
    {"id": "cg_cet6_05_cadastral_hearing", "chapterIdx": 3, "missionIdx": -1, "beatHint": -1, "kind": "cg", "keywords": ["hearing", "council", "cadastral", "clerk", "meeting minutes", "vote", "representative", "microphone", "manifest", "testimony", "听证", "议事会", "地籍图", "表决", "记录员", "证词"], "moods": ["angry", "think"]},
    {"id": "cg_cet6_06_salt_dawn_ending", "chapterIdx": 5, "missionIdx": -1, "beatHint": 0, "kind": "cg", "keywords": ["dawn", "sea wall", "bay", "salt pond", "sunlight", "relocation", "new keys", "horizon", "破晓", "海堤", "海湾", "盐池", "霞光", "结局"], "moods": ["smile", "neutral"]},
]


def _all_route_paths(story: dict) -> list[tuple[int, ...]]:
    paths = [(), (0,)]
    for m in range(len(story.get("missions", []))):
        paths.append((0, m))
        for a in range(len(story["missions"][m].get("approaches", []))):
            paths.append((0, m, a))
            paths.append((0, m, a, 0))
            for r in range(len(story.get("resolutions", []))):
                paths.append((0, m, a, 0, r))
    return paths


STRIP_EN_QUOTES = re.compile(r'"[^"]*"|“[^”]*”|(?:^|(?<=\s))‘[^’]*’')
STRIP_ZH_QUOTES = re.compile(r'“[^”]*”|‘[^’]*’|「[^」]*」|『[^』]*』|"[^"]*"')


def _book_scene_with_common(story: dict, path: list[int]) -> tuple[list[list[str]], int, int]:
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
        return list(base), 0, 0
    boundaries = [1, max(0, len(base) - 1), 0, len(base), 0, len(base)]
    at = min(max(0, boundaries[len(path)]), len(base))
    return list(base[:at]) + list(exp) + list(base[at:]), at, at + len(exp)


def _build_beats(story: dict, path: tuple[int, ...]) -> list[dict]:
    paras, c_start, c_end = _book_scene_with_common(story, list(path))
    beats = []
    for p_idx, pair in enumerate(paras):
        en, zh = pair[0].strip(), pair[1].strip()
        en_s = [s.strip() for s in SENT_SPLIT.split(en) if s.strip()] or [en]
        zh_s = [s.strip() for s in ZH_SPLIT.split(zh) if s.strip()]
        same_n = len(en_s) == len(zh_s)
        is_common = c_start <= p_idx < c_end
        for i, es in enumerate(en_s):
            zs = zh_s[i] if same_n else ""  # zhIsParagraph isolation: never leak full-paragraph zh into beat-level matching
            low = f"{es} {zs}".lower()
            narr_en = STRIP_EN_QUOTES.sub(" ", es)
            narr_zh = STRIP_ZH_QUOTES.sub(" ", zs)
            narr_low = f"{narr_en} {narr_zh}".lower()
            m_zh = ZH_SPEAKER_RE.search(zs)
            sp = m_zh.group(1).lower() if m_zh else ""
            if not sp:
                m_en = EN_SPEAKER_RE.search(es)
                if m_en:
                    sp = m_en.group(1).lower()
            if MOOD_ANGRY.search(low):
                mood = "angry"
            elif MOOD_SAD.search(low):
                mood = "sad"
            elif MOOD_SMILE.search(low):
                mood = "smile"
            elif MOOD_THINK.search(low):
                mood = "think"
            else:
                mood = "neutral"
            beats.append({
                "en": es,
                "zh": zs,
                "lower": low,
                "narrLower": narr_low,
                "pIdx": p_idx,
                "isCommon": is_common,
                "speaker": sp,
                "mood": mood,
            })
    return beats


def _compile_sim_entry(item: dict) -> dict:
    ascii_rxs = []
    cjk_kws = []
    seen = set()
    for raw in item.get("keywords", []):
        ck = clean_keyword(raw)
        if not ck or ck in seen:
            continue
        seen.add(ck)
        rx = build_word_rx(ck)
        if rx is not None:
            ascii_rxs.append(rx)
        elif not is_ascii_word(ck):
            cjk_kws.append(ck)
    return {
        "entry": item,
        "ascii": ascii_rxs,
        "cjk": cjk_kws,
        "speakers": {s.strip().lower() for s in item.get("speakers", []) if s.strip()},
        "moods": {m.strip().lower() for m in item.get("moods", []) if m.strip()},
    }


def _count_non_overlap_ascii(rxs, text_lower: str) -> int:
    spans = []
    for rx in rxs:
        m = rx.search(text_lower)
        if not m:
            continue
        a, b = m.start(), m.end() - 1
        if all(not (sa <= b and a <= sb) for sa, sb in spans):
            spans.append((a, b))
    return len(spans)


def _count_non_overlap_cjk(kws, text_lower: str) -> int:
    spans = []
    for kw in kws:
        idx = text_lower.find(kw)
        if idx < 0:
            continue
        a, b = idx, idx + len(kw) - 1
        if all(not (sa <= b and a <= sb) for sa, sb in spans):
            spans.append((a, b))
    return len(spans)


def _sim_plan_chapter(compiled_all: list[dict], path: tuple[int, ...], beats: list[dict]) -> list[str | None]:
    ch = len(path)
    m_idx = path[1] if len(path) > 1 else -1
    ch_entries = [
        c for c in compiled_all
        if c["entry"].get("kind") != "sprite"
        and c["entry"].get("chapterIdx") == ch
        and (c["entry"].get("missionIdx", -1) == -1 or (ch >= 2 and c["entry"].get("missionIdx") == m_idx))
    ]
    ch_scenes = [c for c in ch_entries if c["entry"].get("kind") == "scene"]
    g_scenes = [c for c in compiled_all if c["entry"].get("kind") == "scene" and c["entry"].get("chapterIdx") == -1 and c["entry"].get("missionIdx", -1) == -1]
    g_chars = [c for c in compiled_all if c["entry"].get("kind") == "char" and c["entry"].get("chapterIdx") == -1 and c["entry"].get("missionIdx", -1) == -1]
    if not ch_entries and not g_scenes and not g_chars:
        return [None] * len(beats)

    b0_ok = ch in {0, 1, 3, 5}
    res: list[str | None] = []
    last_used: dict[str, int] = {}
    current = None
    cur_para = -1
    seen_parts: list[str] = []

    for i, b in enumerate(beats):
        p_idx = b["pIdx"]
        same_para = p_idx == cur_para
        if not same_para:
            seen_parts = []
        if i > 0 and beats[i - 1]["isCommon"] and not b["isCommon"]:
            current = None
        bl = b["lower"]
        nl = b["narrLower"]
        seen_parts.append(bl)
        sl = " ".join(seen_parts)
        sp = b["speaker"]
        md = b["mood"]

        best = None
        best_sc = -10**9
        best_dh = 0
        cur_sc = -10**9

        for c in ch_entries:
            e = c["entry"]
            if b["isCommon"] and e.get("missionIdx", -1) != -1:
                continue
            bh = _count_non_overlap_ascii(c["ascii"], bl) + _count_non_overlap_cjk(c["cjk"], bl)
            nh = _count_non_overlap_ascii(c["ascii"], nl) + _count_non_overlap_cjk(c["cjk"], nl)
            quote_only = max(0, bh - nh)
            sh = (_count_non_overlap_ascii(c["ascii"], sl) + _count_non_overlap_cjk(c["cjk"], sl)) if same_para else bh
            is_b0 = (
                i == 0 and b0_ok and e.get("beatHint", -1) == 0 and e.get("missionIdx", -1) == -1
                and (bh > 0 or e["id"] in ("cg_cet6_01_station_rain", "cg_cet6_06_salt_dawn_ending"))
            )
            is_cont = same_para and current is not None and e["id"] == current["entry"]["id"] and sh > 0
            if bh == 0 and not is_cont and not is_b0:
                continue
            if not is_cont and not is_b0 and nh == 0 and quote_only < 2:
                continue
            sc = 16 if (e.get("missionIdx", -1) != -1 and e.get("missionIdx") == m_idx) else 10
            if e.get("kind") == "cg":
                sc += 6
            if is_b0:
                sc += 48
            if bh > 0:
                sc += min(62, 26 + (bh - 1) * 12)
            if sh > bh:
                sc += min(20, 10 + (sh - bh - 1) * 5)
            if sp and sp in c["speakers"]:
                sc += 10
            if md and md in c["moods"]:
                sc += 4
            if current is not None and e["id"] == current["entry"]["id"]:
                sc += 18 if same_para else 4
            else:
                prev = last_used.get(e["id"])
                if prev is not None and not same_para and i - prev <= 14:
                    sc -= 10
            if current is not None and e["id"] == current["entry"]["id"]:
                cur_sc = sc
            if sc > best_sc:
                best_sc = sc
                best = c
                best_dh = bh

        if best is None and g_chars:
            for c in g_chars:
                ah = _count_non_overlap_ascii(c["ascii"], bl)
                ch_h = _count_non_overlap_cjk(c["cjk"], bl)
                mono = max(ah, ch_h)
                tot = ah + ch_h
                sp_ok = bool(sp and sp in c["speakers"])
                md_ok = bool(md and md in c["moods"])
                if (sp_ok and tot >= 1) or (not sp and md_ok and mono >= 2):
                    prev = last_used.get(c["entry"]["id"])
                    if prev is not None and i - prev <= 16:
                        continue
                    sc = 20 + tot * 10 + mono * 4 + (12 if sp_ok else 0) + (4 if md_ok else 0)
                    if sc > best_sc:
                        best_sc = sc
                        best = c
                        best_dh = max(mono, tot)

        if best is None and g_scenes:
            for c in g_scenes:
                bh = _count_non_overlap_ascii(c["ascii"], bl) + _count_non_overlap_cjk(c["cjk"], bl)
                nh = _count_non_overlap_ascii(c["ascii"], nl) + _count_non_overlap_cjk(c["cjk"], nl)
                if nh >= 1 or bh >= 2:
                    prev = last_used.get(c["entry"]["id"])
                    if prev is not None and i - prev <= 12:
                        continue
                    sc = 14 + bh * 10
                    if sc > best_sc:
                        best_sc = sc
                        best = c
                        best_dh = bh

        cur_is_gc = current is not None and current["entry"].get("chapterIdx") == -1 and current["entry"].get("kind") == "char"
        if best is not None:
            if current is not None and same_para and not cur_is_gc and current["entry"]["id"] != best["entry"]["id"]:
                csc = 0 if cur_sc == -10**9 else cur_sc
                if best_dh >= 2 and best_sc >= csc + 12:
                    chosen = best
                elif current["entry"].get("kind") == "scene" and best["entry"].get("kind") == "cg" and best_dh >= 1:
                    chosen = best
                else:
                    chosen = current
            else:
                chosen = best
        elif same_para and current is not None and not cur_is_gc:
            chosen = current
        else:
            chosen = None

        current = chosen
        cur_para = p_idx
        if chosen is not None:
            last_used[chosen["entry"]["id"]] = i
        res.append(chosen["entry"]["id"] if chosen is not None else None)
    return res


def _extract_anchor_tokens(beat: dict, doc_freq: Counter[str], avoid: set[str], title_zh: str = "", caption_zh: str = "") -> list[str]:
    """Extract 2-3 clean concrete English words/phrases (never broken CJK n-grams) + verbatim title terms in `beat`."""
    en_words = [w for w in re.findall(r"[a-z]{4,}", beat["en"].lower()) if w not in STOPWORDS_EN and w not in avoid]
    en_phrases = []
    raw_toks = re.findall(r"[a-z]+", beat["en"].lower())
    for j in range(len(raw_toks) - 1):
        a, b = raw_toks[j], raw_toks[j + 1]
        if len(a) >= 4 and len(b) >= 4 and a not in STOPWORDS_EN and b not in STOPWORDS_EN:
            ph = f"{a} {b}"
            if ph not in avoid:
                en_phrases.append(ph)
    en_words_ranked = sorted(set(en_words), key=lambda w: (doc_freq[w], -len(w)))

    picked: list[str] = []
    if en_phrases:
        picked.append(en_phrases[0])
    for w in en_words_ranked:
        if len(picked) >= 3:
            break
        if all(w not in p for p in picked):
            picked.append(w)
    # Only add complete Chinese terms from titleZh/captionZh that actually appear verbatim in beat["zh"]
    zh_src = f"{title_zh} {caption_zh}"
    for m in re.findall(r"[\u4e00-\u9fa5]{2,4}", zh_src):
        if len(picked) >= 4:
            break
        if m not in STOPWORDS_ZH and m not in avoid and m in beat["zh"] and m not in picked:
            picked.append(m)
    return picked


def ensure_reachability(book: str, story: dict, spec: dict) -> tuple[int, int, int]:
    """Closed-loop 24-route production-rule reachability check + targeted keyword anchoring."""
    paths = _all_route_paths(story)
    route_beats = {p: _build_beats(story, p) for p in paths}
    doc_freq: Counter[str] = Counter()
    for beats in route_beats.values():
        for b in beats:
            for w in set(re.findall(r"[a-z]{4,}", b["en"].lower())):
                doc_freq[w] += 1
            for seg in re.findall(r"[\u4e00-\u9fa5]{2,}", b["zh"]):
                for n in (2, 3):
                    for k in range(0, len(seg) - n + 1):
                        doc_freq[seg[k : k + n]] += 1

    anchored_added = 0
    for _pass in range(4):
        sim_items = (BUILTIN_CET6_FOR_SIM if book == "cet6" else []) + spec["items"]
        compiled = [_compile_sim_entry(it) for it in sim_items]
        by_id_kind = {it["id"]: it.get("kind", "cg") for it in sim_items}

        counts: Counter[str] = Counter()
        plans: dict[tuple[int, ...], list[str | None]] = {}
        for p in paths:
            pl = _sim_plan_chapter(compiled, p, route_beats[p])
            plans[p] = pl
            for cid in pl:
                if cid:
                    counts[cid] += 1

        unreachable = [it for it in spec["items"] if it.get("kind") != "sprite" and counts[it["id"]] == 0]
        if not unreachable:
            break

        used_anchors: set[str] = set()
        for it in spec["items"]:
            for kw in it.get("keywords", []):
                used_anchors.add(kw.lower())

        for item in unreachable:
            ch = item.get("chapterIdx", -1)
            m_idx = item.get("missionIdx", -1)
            kind = item.get("kind", "cg")
            sem_src = f"{item.get('titleEn', '')} {item.get('titleZh', '')} {item.get('captionZh', '')} {' '.join(item.get('keywords', []))}".lower()
            sem_en = {w for w in re.findall(r"[a-z]{4,}", sem_src) if w not in STOPWORDS_EN}
            sem_zh = {
                seg[k : k + 2]
                for seg in re.findall(r"[\u4e00-\u9fa5]{2,}", sem_src)
                for k in range(len(seg) - 1)
            } - STOPWORDS_ZH
            item_speakers = {s.strip().lower() for s in item.get("speakers", []) if s.strip()}
            item_moods = {m.strip().lower() for m in item.get("moods", []) if m.strip()}

            best_cand = None
            best_score = -10**9
            for p in paths:
                if ch >= 0:
                    if len(p) != ch:
                        continue
                    if m_idx != -1 and (len(p) < 2 or p[1] != m_idx):
                        continue
                beats = route_beats[p]
                pl = plans[p]
                for bi, b in enumerate(beats):
                    if bi == 0 and len(p) in {0, 1, 3, 5}:
                        continue
                    if b["isCommon"] and m_idx != -1:
                        continue
                    if ch >= 0 and not b["narrLower"].strip():
                        continue
                    owner = pl[bi]
                    if owner is not None and counts[owner] <= 2:
                        continue  # Never steal the last/rare beat of another collectible
                    if ch == -1 and kind == "char":
                        if owner is not None and by_id_kind.get(owner) == "cg":
                            continue  # Global char only triggers when no chapter CG matched
                        # Respect P1-02 strict speaker/mood gate when choosing candidate beat!
                        sp_ok = bool(b["speaker"] and b["speaker"] in item_speakers)
                        md_ok = bool(not b["speaker"] and b["mood"] in item_moods)
                        if not (sp_ok or md_ok):
                            continue
                    sc = 0
                    if owner is None:
                        sc += 25
                    elif by_id_kind.get(owner) == "scene":
                        sc += 18
                    else:
                        sc += min(12, counts[owner] // 3)
                    # Semantic overlap with item title/caption/keywords
                    en_hit = sum(1 for w in sem_en if w in b["lower"])
                    zh_hit = sum(1 for z in sem_zh if z in b["zh"])
                    sc += en_hit * 14 + zh_hit * 9
                    if item_speakers and b["speaker"] in item_speakers:
                        sc += 20
                    if item_moods and b["mood"] in item_moods:
                        sc += 8
                    if sc > best_score:
                        best_score = sc
                        best_cand = b
            if best_cand is not None:
                new_toks = _extract_anchor_tokens(
                    best_cand, doc_freq, used_anchors,
                    title_zh=item.get("titleZh", ""),
                    caption_zh=item.get("captionZh", ""),
                )
                existing = set(item.get("keywords", []))
                for t in new_toks:
                    ck = clean_keyword(t)
                    if ck and ck not in existing:
                        item["keywords"].append(ck)
                        existing.add(ck)
                        used_anchors.add(ck)
                        anchored_added += 1

    # Final verification count
    sim_items = (BUILTIN_CET6_FOR_SIM if book == "cet6" else []) + spec["items"]
    compiled = [_compile_sim_entry(it) for it in sim_items]
    counts = Counter()
    for p in paths:
        for cid in _sim_plan_chapter(compiled, p, route_beats[p]):
            if cid:
                counts[cid] += 1
    collectibles = [it for it in spec["items"] if it.get("kind") != "sprite"]
    reached = sum(1 for it in collectibles if counts[it["id"]] > 0)
    return reached, len(collectibles), anchored_added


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

    reached, total_c, anchored_added = ensure_reachability(book, story, spec)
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
        f"| enriched={enriched:2d} | anchored={anchored_added:3d} | reachable={reached}/{total_c} "
        f"| beatHint kept={kept_hints} cleared={cleared_hints}"
    )


def main():
    for book in BOOKS:
        calibrate_book(book)


if __name__ == "__main__":
    main()
