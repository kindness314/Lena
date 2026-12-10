"""Run python -B scripts/check_feed.py [--against-snapshots] [--sample]."""
import argparse
from collections import Counter
import json
from pathlib import Path

from feed_policy import text_key, valid_entry


def check(rows):
    if not isinstance(rows, list):
        raise ValueError('feed must contain a JSON array')
    ids, urls, titles, bodies = set(), set(), set(), set()
    counts, sources = Counter(), Counter()
    previous = None
    for i, row in enumerate(rows):
        if not isinstance(row, dict) or not valid_entry(row):
            raise ValueError(f'invalid feed entry at index {i}')
        key = row['date'], row['id']
        if previous is not None and key >= previous:
            raise ValueError(f"feed entry out of order: {row['id']}")
        previous = key
        values = (row['id'], row['url'], text_key(row['title']), text_key(' '.join(row['paragraphs'])))
        for seen, value, field in zip((ids, urls, titles, bodies), values, ('id', 'url', 'title', 'body')):
            if not value or value in seen:
                raise ValueError(f"missing or duplicate {field}: {row['id']}")
            seen.add(value)
        counts[row['kind']] += 1
        sources[row['source']] += 1
    if len(rows) < 501 or min(counts['news'], counts['forum']) < 200 or len(sources) < 5:
        raise ValueError(f'insufficient corpus coverage: {len(rows)} entries, {dict(counts)}, {dict(sources)}')
    print(f"{len(rows)} unique entries ({counts['news']} news, {counts['forum']} forum)")
    for source, count in sorted(sources.items()):
        print(f'  {source}: {count}')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--against-snapshots', action='store_true', help='rebuild in memory and compare every entry')
    parser.add_argument('--sample', action='store_true', help='print a chronological sample from each source')
    options = parser.parse_args()
    target = Path(__file__).resolve().parent.parent / 'public/data/feed.json'
    rows = json.loads(target.read_text(encoding='utf-8'))
    check(rows)
    if options.against_snapshots:
        from build_feed import build

        if rows != build():
            raise ValueError('published feed differs from the local source snapshots')
        print('Every entry matches the checksum-verified source snapshots')
    if options.sample:
        for source in sorted({row['source'] for row in rows}):
            group = [row for row in rows if row['source'] == source]
            for index in sorted({0, len(group) // 4, len(group) // 2, 3 * len(group) // 4, len(group) - 1}):
                row = group[index]
                print(f"{row['date']} {row['source']} | {row['title']} | {row['url']}")
                print('  ' + row['paragraphs'][0][:180])
