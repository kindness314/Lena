#!/usr/bin/env python3
"""将 .data-sandbox/story/packs/ 下已核验许可的日系立绘素材转为轻量 WebP，输出至 public/art/story/chars/。"""
from __future__ import annotations

import io
import json
import zipfile
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
PACKS = ROOT / ".data-sandbox" / "story" / "packs"
OUT = ROOT / "public" / "art" / "story" / "chars"
MAX_H = 720
QUALITY = 82


def save_webp(im: Image.Image, dest: Path, max_h: int = MAX_H) -> int:
    rgba = im.convert("RGBA")
    # 裁去顶部/左右多余全透明留白，保留底部贴齐舞台底边
    bbox = rgba.getbbox()
    if bbox:
        l, t, r, b = bbox
        rgba = rgba.crop((max(0, l - 4), max(0, t - 4), min(rgba.width, r + 4), min(rgba.height, b)))
    if rgba.height > max_h:
        nw = max(1, round(rgba.width * max_h / rgba.height))
        rgba = rgba.resize((nw, max_h), Image.Resampling.LANCZOS)
    dest.parent.mkdir(parents=True, exist_ok=True)
    rgba.save(dest, format="WEBP", quality=QUALITY, method=6)
    return dest.stat().st_size


def build_lena() -> list[dict]:
    """LisadiKaprio Kuudere (CC BY 4.0): 6 服装 × 2 姿态 × 5 干净表情 = 60 组合。"""
    outfits = {
        "casual": "casual",
        "dress": "dress",
        "jacket pants": "jacket-pants",
        "jacket school uniform": "jacket-school",
        "jacket skirt": "jacket-skirt",
        "school uniform": "school-uniform",
    }
    poses = {"HEAD UP": "up", "HEAD DOWN": "down"}
    exprs = {
        "neutral": "neutral",
        "neutral blush": "neutral-blush",
        "smile": "smile",
        "smile blush": "smile-blush",
        "pissed": "pissed",
    }
    records = []
    with zipfile.ZipFile(PACKS / "kuudere_lisadikaprio.zip") as z:
        for p_raw, p_id in poses.items():
            for o_raw, o_id in outfits.items():
                for e_raw, e_id in exprs.items():
                    entry = f"KUUDERE LisadiKaprio/{p_raw}/{o_raw}/{e_raw}.png"
                    im = Image.open(io.BytesIO(z.read(entry)))
                    rel = f"lena/{o_id}_{p_id}_{e_id}.webp"
                    sz = save_webp(im, OUT / rel)
                    records.append({"char": "lena", "outfit": o_id, "pose": p_id, "expr": e_id, "file": rel, "bytes": sz})
    return records


def build_codel() -> list[dict]:
    """LisadiKaprio Codel (CC BY 4.0): 高领毛衣短裙前辈 12 表情姿态。"""
    mapping = {
        "Codel1.png": "smile-blush",
        "Codel2.png": "blush",
        "Codel3.png": "neutral",
        "Codel4.png": "glance",
        "Codel5.png": "closed-sigh",
        "Codel6.png": "closed-calm",
        "Codel7.png": "worried",
        "Codel8.png": "annoyed",
        "Codel9.png": "smile",
        "Codel10.png": "flustered",
        "Codel11.png": "closed-blush",
        "Codel12.png": "shy",
    }
    records = []
    with zipfile.ZipFile(PACKS / "codel_lisadikaprio.zip") as z:
        for png, expr in mapping.items():
            im = Image.open(io.BytesIO(z.read(png)))
            rel = f"codel/sweater_{expr}.webp"
            sz = save_webp(im, OUT / rel)
            records.append({"char": "codel", "outfit": "sweater", "pose": "arms-crossed", "expr": expr, "file": rel, "bytes": sz})
    return records


def build_mustafa() -> list[dict]:
    """LisadiKaprio Mustafa (CC BY 4.0): 仅收录着装完好的 3 组姿态表情（剔除赤膊素材）。"""
    mapping = {
        "mustafa/mustafa0.png": ("pocket", "smile"),
        "mustafa/mustafa1.png": ("pocket", "weary"),
        "mustafa/mustafa2.png": ("chin", "think"),
    }
    records = []
    with zipfile.ZipFile(PACKS / "mustafa_lisadikaprio.zip") as z:
        for png, (pose, expr) in mapping.items():
            im = Image.open(io.BytesIO(z.read(png)))
            rel = f"mustafa/tee_{pose}_{expr}.webp"
            sz = save_webp(im, OUT / rel)
            records.append({"char": "mustafa", "outfit": "tee", "pose": pose, "expr": expr, "file": rel, "bytes": sz})
    return records


def build_sora() -> list[dict]:
    """OpenGameArt Boy (CC BY 3.0): 像素级精准合成 8 眼部姿态 × 6 嘴型 = 48 组合。"""
    eyes = {
        "se01": "closed",
        "se03": "bright",
        "se04": "serious",
        "se06": "happy",
        "se07": "gentle",
        "se08": "calm",
        "se09": "focused",
        "se10": "wink",
    }
    mouths = {
        "sm01": "tense",
        "sm03": "open",
        "sm04": "neutral",
        "sm06": "grin",
        "sm08": "quiet",
        "sm09": "soft",
    }
    records = []
    with zipfile.ZipFile(PACKS / "boy_ccby3.zip") as z:
        body = Image.open(io.BytesIO(z.read("Boy/body.png"))).convert("RGBA")
        eye_imgs = {
            eid: Image.open(io.BytesIO(z.read(f"Boy/face/{ef}.png"))).convert("RGBA").crop((0, 0, 356, 207))
            for ef, eid in eyes.items()
        }
        mouth_imgs = {
            mid: Image.open(io.BytesIO(z.read(f"Boy/face/{mf}.png"))).convert("RGBA").crop((0, 88, 146, 176))
            for mf, mid in mouths.items()
        }
        for eid, eim in eye_imgs.items():
            for mid, mim in mouth_imgs.items():
                comp = body.copy()
                comp.alpha_composite(eim, (159, 254))
                comp.alpha_composite(mim, (300, 458))
                # 取七分身构图（y=0..1720），与 Lena/Codel 舞台比例协调
                comp = comp.crop((0, 0, comp.width, 1720))
                rel = f"sora/hoodie_{eid}_{mid}.webp"
                sz = save_webp(comp, OUT / rel)
                records.append({"char": "sora", "outfit": "hoodie", "pose": eid, "expr": mid, "file": rel, "bytes": sz})
    return records


def build_kyuu() -> list[dict]:
    """YunaRoe / Kyuu (CC BY, OpenGameArt Lemmasoft): 4 位现代日系角色 × 5 表情 = 20 组合。"""
    specs = [
        ("ayano", "Ayano", "apron", "clasped", {
            "Default.png": "neutral",
            "Acknowledged.png": "smile",
            "Blush.png": "blush",
            "Sad.png": "sad",
            "Angry.png": "angry",
        }),
        ("manager", "Manager", "shirt", "glasses", {
            "Default.png": "neutral",
            "Smile.png": "smile",
            "Blush.png": "blush",
            "Sad.png": "sad",
            "Angry.png": "angry",
        }),
        ("ken", "Ken", "apron-tee", "casual", {
            "Default.png": "neutral",
            "Indifferemt.png": "calm",
            "Blush.png": "blush",
            "Sad.png": "sad",
            "Angry.png": "angry",
        }),
        ("minako", "Minako", "kimono", "serene", {
            "1_default.png": "neutral",
            "5_grin.png": "smile",
            "2_blush.png": "blush",
            "4_sad.png": "sad",
            "3_angry.png": "angry",
        }),
    ]
    records = []
    for cid, folder, outfit, pose, files in specs:
        base = PACKS / "kyuu" / folder
        for fn, expr in files.items():
            im = Image.open(base / fn)
            rel = f"{cid}/{outfit}_{expr}.webp"
            sz = save_webp(im, OUT / rel)
            records.append({"char": cid, "outfit": outfit, "pose": pose, "expr": expr, "file": rel, "bytes": sz})
    return records


def main() -> None:
    all_records = []
    for builder in (build_lena, build_codel, build_mustafa, build_sora, build_kyuu):
        recs = builder()
        total_kb = sum(r["bytes"] for r in recs) / 1024
        print(f"{builder.__name__:15}: {len(recs):3d} WebPs ({total_kb:6.1f} KB)")
        all_records.extend(recs)
    total_mb = sum(r["bytes"] for r in all_records) / (1024 * 1024)
    print(f"TOTAL SPRITES   : {len(all_records)} WebPs ({total_mb:.2f} MB)")
    (ROOT / ".tmp" / "sprites-manifest.json").write_text(
        json.dumps(all_records, ensure_ascii=False, indent=2), encoding="utf-8"
    )


if __name__ == "__main__":
    main()
