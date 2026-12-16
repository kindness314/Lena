#!/usr/bin/env python3
"""拉取并筛选 88 本 Project Gutenberg 公版书封面，转为轻量 WebP 存入 public/art/covers/。"""
from __future__ import annotations

import io
import json
import os
import re
import time
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor, as_completed
from pathlib import Path

from PIL import Image, ImageFilter, ImageStat

Image.MAX_IMAGE_PIXELS = 25_000_000
MAX_COVER_BYTES = 10 * 1024 * 1024
ALLOWED_COVER_HOSTS = {"www.gutenberg.org", "gutenberg.org"}


class _SafeGutenbergRedirectHandler(urllib.request.HTTPRedirectHandler):
    max_redirections = 3

    def redirect_request(self, req, fp, code, msg, headers, newurl):
        parsed = urllib.parse.urlparse(newurl)
        if parsed.scheme != "https" or (parsed.hostname or "").lower() not in ALLOWED_COVER_HOSTS:
            raise ValueError(f"blocked redirect target: {newurl}")
        return super().redirect_request(req, fp, code, msg, headers, newurl)


_OPENER = urllib.request.build_opener(_SafeGutenbergRedirectHandler())

ROOT = Path(__file__).resolve().parent.parent
ARTICLES_PATH = ROOT / "public" / "data" / "articles.json"
RAW_DIR = ROOT / ".data-sandbox" / "covers"
OUT_DIR = ROOT / "public" / "art" / "covers"
MANIFEST_PATH = ROOT / "public" / "art" / "covers" / "manifest.json"


def fetch_bytes(url: str, retries: int = 4) -> bytes | None:
    parsed = urllib.parse.urlparse(url)
    if parsed.scheme != "https" or (parsed.hostname or "").lower() not in ALLOWED_COVER_HOSTS:
        raise ValueError(f"blocked cover url: {url}")
    for attempt in range(retries):
        try:
            req = urllib.request.Request(
                url,
                headers={"User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64)", "Connection": "close"},
            )
            with _OPENER.open(req, timeout=20) as resp:
                if resp.status != 200:
                    continue
                ct = (resp.headers.get("Content-Type") or "").lower()
                if not ct.startswith("image/"):
                    continue
                buf = bytearray()
                while True:
                    chunk = resp.read(65536)
                    if not chunk:
                        break
                    buf.extend(chunk)
                    if len(buf) > MAX_COVER_BYTES:
                        raise ValueError("cover exceeds 10 MB limit")
                return bytes(buf)
        except Exception:
            if attempt == retries - 1:
                return None
            time.sleep(1.2 * (attempt + 1))
    return None


def analyze_cover(im: Image.Image) -> dict:
    """区分真实插画/装帧封面与 Gutenberg 纯色文字自动生成封面。"""
    rgb = im.convert("RGB")
    small = rgb.resize((64, 96), Image.Resampling.BILINEAR)
    # 统计量化色彩数量（将 RGB 量化到 5-bit 以屏蔽 JPEG 噪点）
    quant = small.quantize(colors=64).convert("RGB")
    hist = quant.getcolors(maxcolors=256) or []
    total = 64 * 96
    hist.sort(reverse=True)
    top1_ratio = hist[0][0] / total if hist else 1.0
    top3_ratio = sum(c for c, _ in hist[:3]) / total if hist else 1.0
    # 中心 60% 区域的边缘丰富度（文字封面通常只有稀疏水平细线，插画封面边缘更丰富）
    w, h = rgb.size
    crop = rgb.crop((int(w * 0.12), int(h * 0.12), int(w * 0.88), int(h * 0.88)))
    edges = crop.convert("L").filter(ImageFilter.FIND_EDGES)
    edge_mean = ImageStat.Stat(edges).mean[0]
    hsv = small.convert("HSV")
    sat_std = ImageStat.Stat(hsv).stddev[1]
    val_std = ImageStat.Stat(hsv).stddev[2]
    # Gutenberg 自动生成的旧封面典型特征：单色背景占比极高（top1 > 0.65 或 top3 > 0.86）且亮度/饱和度分布极单一
    is_auto_plain = (top1_ratio > 0.66 and top3_ratio > 0.86 and sat_std < 28) or (
        top3_ratio > 0.92 and edge_mean < 18
    )
    return {
        "width": w,
        "height": h,
        "top1": round(top1_ratio, 3),
        "top3": round(top3_ratio, 3),
        "edge": round(edge_mean, 1),
        "sat_std": round(sat_std, 1),
        "val_std": round(val_std, 1),
        "plain": is_auto_plain,
    }


def load_books() -> dict[str, dict]:
    articles = json.loads(ARTICLES_PATH.read_text(encoding="utf-8"))
    books: dict[str, dict] = {}
    for a in articles:
        m = re.search(r"ebooks/(\d+)", a.get("url") or "")
        if not m:
            continue
        gid = m.group(1)
        if gid not in books:
            # 去掉章节后缀，尽量还原书名
            raw_title = a.get("title") or ""
            book_title = re.split(r"\s*[·—–:]\s*Chapter\b|\s*·\s*Part\b|\s*·\s*第", raw_title, maxsplit=1)[0].strip()
            books[gid] = {
                "gid": gid,
                "title": book_title,
                "author": a.get("author") or "",
                "category": a.get("category") or "",
                "source": a.get("source") or "",
            }
    return books


def process_one(book: dict) -> dict:
    gid = book["gid"]
    raw_file = RAW_DIR / f"pg{gid}.jpg"
    if raw_file.exists() and raw_file.stat().st_size > 1000:
        data = raw_file.read_bytes()
    else:
        url = f"https://www.gutenberg.org/cache/epub/{gid}/pg{gid}.cover.medium.jpg"
        data = fetch_bytes(url)
        if not data:
            return {**book, "status": "missing"}
        raw_file.write_bytes(data)

    try:
        im = Image.open(io.BytesIO(data))
        im.load()
    except Exception as exc:
        return {**book, "status": f"invalid:{exc}"}

    stats = analyze_cover(im)
    rgb = im.convert("RGB")
    if rgb.width > 300:
        nh = round(rgb.height * 300 / rgb.width)
        rgb = rgb.resize((300, nh), Image.Resampling.LANCZOS)

    out_file = OUT_DIR / f"{gid}.webp"
    rgb.save(out_file, format="WEBP", quality=82, method=6)
    return {
        **book,
        "status": "plain" if stats["plain"] else "illustrated",
        "bytes": out_file.stat().st_size,
        **stats,
    }


def main() -> None:
    RAW_DIR.mkdir(parents=True, exist_ok=True)
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    books = load_books()
    results: list[dict] = []
    with ThreadPoolExecutor(max_workers=4) as pool:
        futs = [pool.submit(process_one, b) for b in books.values()]
        for fut in as_completed(futs):
            results.append(fut.result())

    results.sort(key=lambda r: int(r["gid"]))
    illus = [r for r in results if r["status"] == "illustrated"]
    plain = [r for r in results if r["status"] == "plain"]
    miss = [r for r in results if r["status"] not in ("illustrated", "plain")]
    total_bytes = sum(r.get("bytes", 0) for r in results)

    print(f"Total books: {len(results)} | illustrated: {len(illus)} | plain-detected: {len(plain)} | missing/err: {len(miss)}")
    print(f"Total WebP size: {total_bytes / 1024:.1f} KB (avg {total_bytes / max(1, len(results)) / 1024:.1f} KB)")
    if plain:
        print("Plain-detected samples:")
        for r in plain[:15]:
            print(f"  pg{r['gid']:>5} | {r['width']}x{r['height']} | top1={r['top1']} top3={r['top3']} edge={r['edge']} sat={r['sat_std']} | {r['title'][:36]}")
    if miss:
        print("Missing:", [(r["gid"], r["status"], r["title"]) for r in miss])

    tmp_manifest = MANIFEST_PATH.with_suffix(".json.tmp")
    tmp_manifest.write_text(json.dumps(results, ensure_ascii=False, indent=2), encoding="utf-8")
    os.replace(tmp_manifest, MANIFEST_PATH)


if __name__ == "__main__":
    main()
