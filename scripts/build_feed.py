"""Build public/data/feed.json from snapshots created by acquire-feed.mjs.

Run python -B scripts/build_feed.py after acquisition. Only article prose and
question text are published. HTML formatting, embeds, and media are omitted.
"""
from datetime import datetime, timezone
from hashlib import sha256
from html import unescape
from html.parser import HTMLParser
import json
from pathlib import Path
import re

from feed_policy import FORUMS, FORUM_TAG_EXCLUSIONS, NASA, NASA_LICENSE, text_key, valid_entry

ROOT = Path(__file__).resolve().parent.parent
RAW = ROOT / '.data-sandbox' / 'feed'
OUTPUT = ROOT / 'public' / 'data' / 'feed.json'
NEWS_PARAGRAPH = re.compile(r'<p\b[^>]*\bclass="[^"]*\bwp-block-paragraph\b[^"]*"[^>]*>(.*?)</p>', re.I | re.S)
MEDIA_CREDIT = re.compile(r'^(?:NASA(?: Earth Observatory)? (?:images?|animation|photographs?|maps?|video|visualization)|Astronaut (?:photographs?|images?)|(?:Images?|Photos?|Maps?|Animation|Video|Illustration) (?:by|courtesy|credit)|Image Credit|(?:Primary )?References\b|(?:Story|Text) by\b)', re.I)
EXTERNAL_CREDIT = re.compile(
    r'(?:story|text|article) (?:by|courtesy of) [^.]{0,180}\b(?:university|institute|association|'
    r'foundation|nonprofit|corporation|laboratory|press office|retired|EarthRISE|Project Science Support)\b', re.I,
)
BLOCKED = {'script', 'style', 'blockquote', 'code', 'pre', 'figure', 'figcaption', 'iframe', 'svg', 'table'}


def clean(text):
    return ' '.join(text.split())


class Prose(HTMLParser):
    """Read HTML as text without instantiating external content."""

    def __init__(self, markup):
        super().__init__(convert_charrefs=True)
        self.skip = []
        self.parts = []
        self.paragraphs = []
        self.feed(markup)
        self.close()
        self.flush()

    def flush(self):
        paragraph = clean(''.join(self.parts))
        if paragraph:
            self.paragraphs.append(paragraph)
        self.parts.clear()

    def handle_starttag(self, tag, attrs):
        if tag in BLOCKED:
            if not self.skip:
                self.flush()
            self.skip.append(tag)
        elif not self.skip:
            if tag in {'p', 'li', 'div', 'hr', 'h1', 'h2', 'h3', 'h4', 'h5', 'h6'}:
                self.flush()
            elif tag == 'br':
                self.parts.append(' ')

    def handle_endtag(self, tag):
        if self.skip and self.skip[-1] == tag:
            self.skip.pop()
        elif not self.skip and tag in {'p', 'li', 'div', 'h1', 'h2', 'h3', 'h4', 'h5', 'h6'}:
            self.flush()

    def handle_data(self, data):
        if not self.skip:
            self.parts.append(data)


def news(raw):
    # This category mixes Earth Observatory's own reporting with occasional
    # contributed or promotional items. Require an editorial archive account.
    if 2151 not in raw['categories'] or raw['author'] not in {328, 809, 812, 816, 824}:
        return None
    markup = raw['content']['rendered']
    prose = [' '.join(Prose(p).paragraphs) for p in NEWS_PARAGRAPH.findall(markup)]
    if not any(p.startswith(('NASA Earth Observatory ', 'Astronaut photograph')) for p in prose):
        return None
    if any(EXTERNAL_CREDIT.search(p) for p in prose):
        return None
    paragraphs = [p for p in prose if p and not MEDIA_CREDIT.search(p)]
    return dict(id=f"nasa-eo-{raw['id']}", title=clean(unescape(raw['title']['rendered'])), kind='news',
                source=NASA, author=NASA, date=raw['date'][:10], url=raw['link'],
                license=NASA_LICENSE, paragraphs=paragraphs, topic='Earth Science')


def forum(raw, site):
    owner = raw.get('owner', {})
    if not (raw.get('is_answered') and raw.get('score', 0) >= 4 and owner.get('display_name')
            and owner.get('user_type') in {'registered', 'moderator'}
            and raw.get('tags') and not FORUM_TAG_EXCLUSIONS.intersection(raw['tags'])):
        return None
    body = raw.get('body', '')
    # Photo-only identification and code-heavy questions depend on omitted material.
    if re.search(r'<(?:img|pre|table)\b', body, re.I):
        return None
    source, topic = FORUMS[site]
    return dict(id=f"se-{site}-{raw['question_id']}", title=clean(unescape(raw['title'])),
                kind='forum', source=source, author=clean(unescape(owner['display_name'])),
                date=datetime.fromtimestamp(raw['creation_date'], timezone.utc).date().isoformat(),
                url=raw['link'], license=raw.get('content_license', ''),
                paragraphs=Prose(body).paragraphs, topic=topic)


def build():
    candidates = []
    index = json.loads((RAW / 'index.json').read_text(encoding='utf-8'))
    seen_pages = set()
    for page in index:
        source = page['source']
        page_num = page.get('page')
        if not isinstance(page_num, int) or isinstance(page_num, bool) or page_num < 1:
            raise ValueError(f'Invalid page number in snapshot index: {page_num!r}')
        name = f"{source}-{page_num}.json"
        if source not in {'nasa', *FORUMS} or page['file'] != name or name in seen_pages:
            raise ValueError(f'Unexpected source snapshot {name}')
        snap_path = (RAW / name).resolve()
        if snap_path.parent != RAW.resolve():
            raise ValueError(f'Snapshot path traversal rejected: {name}')
        seen_pages.add(name)
        content = snap_path.read_bytes()
        if sha256(content).hexdigest() != page['sha256']:
            raise ValueError(f'Snapshot checksum mismatch: {name}')
        data = json.loads(content)
        rows = (news(item) for item in data) if source == 'nasa' else (forum(item, source) for item in data['items'])
        candidates.extend(row for row in rows if row and valid_entry(row))
    result, ids, urls, titles, bodies = [], set(), set(), set(), set()
    for row in sorted(candidates, key=lambda row: (row['date'], row['id']), reverse=True):
        title, body = text_key(row['title']), text_key(' '.join(row['paragraphs']))
        if row['id'] in ids or row['url'] in urls or title in titles or body in bodies:
            continue
        result.append(row)
        ids.add(row['id'])
        urls.add(row['url'])
        titles.add(title)
        bodies.add(body)
    return result


if __name__ == '__main__':
    from check_feed import check

    rows = build()
    check(rows)
    pending = OUTPUT.with_suffix('.json.tmp')
    with pending.open('w', encoding='utf-8', newline='\n') as output:
        output.write('[\n')
        output.write(',\n'.join(json.dumps(row, ensure_ascii=False, separators=(',', ':')) for row in rows))
        output.write('\n]\n')
    pending.replace(OUTPUT)
