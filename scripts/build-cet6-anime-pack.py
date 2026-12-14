#!/usr/bin/env python3
"""
将 Nano Banana 生成的 100 张六级 9:16 精致二次元插画批量压缩为 540x960 WebP（质量 84），
连同带完整语义标签（keywords / speakers / moods / chapterIdx / missionIdx / beatHint）的
cg_manifest.json 打包为可选下载图包 `.tmp/story-packs/lena-story-pack-cet6.zip`。
"""
from __future__ import annotations

import glob
import json
import os
import sys
import zipfile
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
SPEC_PATH = ROOT / "scripts" / "cet6-anime-pack-spec.json"
OUT_ROOT = ROOT / ".tmp" / "story-packs" / "cet6"
OUT_CG_DIR = OUT_ROOT / "cg"
ZIP_PATH = ROOT / ".tmp" / "story-packs" / "lena-story-pack-cet6.zip"

TARGET_W = 540
TARGET_H = 960
WEBP_QUALITY = 84


def find_source_image(art_dir: Path, stem: str) -> Path | None:
    patterns = [
        str(art_dir / f"{stem}_*.jpg"),
        str(art_dir / f"{stem}_*.png"),
        str(art_dir / f"{stem}_*.webp"),
        str(art_dir / f"{stem}.jpg"),
        str(art_dir / f"{stem}.png"),
        str(art_dir / f"{stem}.webp"),
    ]
    matches: list[Path] = []
    for pat in patterns:
        matches.extend(Path(p) for p in glob.glob(pat))
    if not matches:
        return None
    matches.sort(key=lambda p: p.stat().st_mtime, reverse=True)
    return matches[0]


def convert_to_vertical_webp(src: Path, dst: Path) -> tuple[int, int, int]:
    dst.parent.mkdir(parents=True, exist_ok=True)
    with Image.open(src) as img:
        im = img.convert("RGB")
        w, h = im.size
        # 居中贴顶等比缩放至 540x960（防止轻微比例偏差）
        target_ratio = TARGET_W / TARGET_H
        cur_ratio = w / h
        if abs(cur_ratio - target_ratio) > 0.04:
            if cur_ratio > target_ratio:
                new_w = int(h * target_ratio)
                left = (w - new_w) // 2
                im = im.crop((left, 0, left + new_w, h))
            else:
                new_h = int(w / target_ratio)
                im = im.crop((0, 0, w, new_h))
        im = im.resize((TARGET_W, TARGET_H), Image.Resampling.LANCZOS)
        im.save(dst, "WEBP", quality=WEBP_QUALITY, method=6)
    return TARGET_W, TARGET_H, dst.stat().st_size


def main() -> int:
    if len(sys.argv) < 2:
        print("Usage: python scripts/build-cet6-anime-pack.py <artifact_dir> [--partial]")
        return 2
    art_dir = Path(sys.argv[1])
    allow_partial = "--partial" in sys.argv[2:]

    spec = json.loads(SPEC_PATH.read_text(encoding="utf-8"))
    OUT_CG_DIR.mkdir(parents=True, exist_ok=True)

    manifest_items = []
    missing = []
    total_bytes = 0

    for item in spec["items"]:
        stem = item["id"]
        src = find_source_image(art_dir, stem)
        rel_path = f"cg/{stem}.webp"
        dst = OUT_ROOT / rel_path
        if src is None:
            if dst.exists() and dst.stat().st_size > 4096:
                total_bytes += dst.stat().st_size
            else:
                missing.append(stem)
                continue
        else:
            if not dst.exists() or dst.stat().st_mtime < src.stat().st_mtime:
                _, _, sz = convert_to_vertical_webp(src, dst)
                total_bytes += sz
            else:
                total_bytes += dst.stat().st_size

        manifest_items.append(
            {
                "id": stem,
                "chapterIdx": item.get("chapterIdx", -1),
                "missionIdx": item.get("missionIdx", -1),
                "beatHint": item.get("beatHint", -1),
                "kind": item.get("kind", "cg"),
                "titleZh": item["titleZh"],
                "titleEn": item.get("titleEn", ""),
                "captionZh": item.get("captionZh", ""),
                "filePath": rel_path,
                "unlockHint": item.get("unlockHint", "阅读六级主线剧情对应桥段自动解锁"),
                "keywords": item.get("keywords", []),
                "speakers": item.get("speakers", []),
                "moods": item.get("moods", []),
            }
        )

    print(f"Converted/verified: {len(manifest_items)} / {len(spec['items'])}, missing: {len(missing)}")
    if missing:
        print("Missing stems:", ", ".join(missing[:30]))
        if not allow_partial:
            return 1

    manifest = {
        "book": "cet6",
        "version": spec.get("version", 4),
        "cgs": manifest_items,
    }
    manifest_path = OUT_ROOT / "cg_manifest.json"
    manifest_path.write_text(json.dumps(manifest, ensure_ascii=False, indent=2), encoding="utf-8")

    ZIP_PATH.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(ZIP_PATH, "w", compression=zipfile.ZIP_STORED) as zf:
        zf.write(manifest_path, "cg_manifest.json")
        for entry in manifest_items:
            p = OUT_ROOT / entry["filePath"]
            zf.write(p, entry["filePath"])

    zip_mb = ZIP_PATH.stat().st_size / (1024 * 1024)
    print(f"Packed {ZIP_PATH} ({len(manifest_items)} images, {zip_mb:.2f} MB)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
