#!/usr/bin/env python3
"""
通用 9:16 精致二次元剧情扩展图包打包器（支持 zk / gk / cet4 / cet6 / ielts / toefl）。
从 scripts/story-packs/<book>-spec.json 读取语义清单，校验 .tmp/story-packs/<book>/cg/<id>.webp，
生成 cg_manifest.json 并打包为 .tmp/story-packs/lena-story-pack-<book>.zip。
"""
from __future__ import annotations

import json
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


def main() -> int:
    if len(sys.argv) < 2:
        print("Usage: python scripts/build-book-anime-pack.py <book> [--partial]")
        return 2
    book = sys.argv[1].lower()
    allow_partial = "--partial" in sys.argv[2:]

    spec_path = ROOT / "scripts" / "story-packs" / f"{book}-spec.json"
    out_root = ROOT / ".tmp" / "story-packs" / book
    zip_path = ROOT / ".tmp" / "story-packs" / f"lena-story-pack-{book}.zip"

    spec = json.loads(spec_path.read_text(encoding="utf-8"))
    items = spec["items"]
    manifest_items = []
    missing = []

    for item in items:
        stem = item["id"]
        rel_path = f"cg/{stem}.webp"
        dst = out_root / rel_path
        if not dst.exists() or dst.stat().st_size <= 4096:
            missing.append(stem)
            continue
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
                "unlockHint": item.get("unlockHint", f"阅读《{spec.get('bookLabel', book)}》剧情对应桥段自动解锁"),
                "keywords": item.get("keywords", []),
                "speakers": item.get("speakers", []),
                "moods": item.get("moods", []),
            }
        )

    print(f"[{book}] verified={len(manifest_items)}/{len(items)} missing={len(missing)}")
    if missing and not allow_partial:
        print("Missing:", ", ".join(missing[:20]))
        return 1

    out_root.mkdir(parents=True, exist_ok=True)
    manifest = {"book": book, "version": spec.get("version", 4), "cgs": manifest_items}
    manifest_path = out_root / "cg_manifest.json"
    manifest_path.write_text(json.dumps(manifest, ensure_ascii=False, indent=2), encoding="utf-8")

    zip_path.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(zip_path, "w", compression=zipfile.ZIP_STORED) as zf:
        zf.write(manifest_path, "cg_manifest.json")
        for entry in manifest_items:
            zf.write(out_root / entry["filePath"], entry["filePath"])

    mb = zip_path.stat().st_size / (1024 * 1024)
    print(f"[{book}] Packed {zip_path} ({len(manifest_items)} images, {mb:.2f} MB)")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
