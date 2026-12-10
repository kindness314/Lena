"""Shared acceptance rules for the offline feed builder and checker."""
import re
from datetime import date
from urllib.parse import urlsplit

FORUMS = {
    'cooking': ('Seasoned Advice', 'Cooking'),
    'gardening': ('Gardening & Landscaping Stack Exchange', 'Gardening'),
    'bicycles': ('Bicycles Stack Exchange', 'Cycling'),
    'diy': ('Home Improvement Stack Exchange', 'Home Improvement'),
    'woodworking': ('Woodworking Stack Exchange', 'Woodworking'),
    'photo': ('Photography Stack Exchange', 'Photography'),
    'astronomy': ('Astronomy Stack Exchange', 'Astronomy'),
}
NASA = 'NASA Earth Observatory'
# NASA Earth Observatory permits republication of its own materials where no
# copyright is indicated. Its original policy URL now redirects to the new site.
# https://earthobservatory.nasa.gov/image-use-policy
NASA_LICENSE = 'NASA Earth Observatory reuse terms'
FORUM_LICENSES = {'CC BY-SA 2.5', 'CC BY-SA 3.0', 'CC BY-SA 4.0'}
CUTOFF = '2026-12-10'
FIELDS = {'id', 'title', 'kind', 'source', 'author', 'date', 'url', 'license', 'paragraphs', 'topic'}
POLITICS = re.compile(
    r'\b(?:politic\w*|election\w*|electoral|campaign rallies|ballot\w*|voter\w*|polling stations?|'
    r'congress\w*|senator\w*|parliament\w*|white house|executive order|policy|policies|'
    r'president\w*|prime ministers?|legislat\w*|governors?|democrats?|republicans?|'
    r'geopolit\w*|immigration polic\w*|border polic\w*|federal polic\w*|'
    r'national polic\w*|lawmakers?|censorship|propaganda|sanctions?|geopolit\w*|'
    r'armed conflicts?|warfare|military|invasion|refugees?|humanitarian crisis|'
    r'civil war|world war|cold war|soviet|zelensky\w*|putin|trump|biden|'
    r'regime change|homestead act|territorial disputes?|armed forces|annexation|'
    r'civil rights|indigenous rights|sovereignty|protests?|diplomacy)\b', re.I,
)
ARTIFACT = re.compile(r'[\u0000-\u001f\u007f-\u009f\ufffd\u202a-\u202e\u2066-\u2069]|<\s*/?\s*[a-z][^>]*>|&(?:#\w+|[a-z]{2,12});|\{\{|\[/?(?:gallery|caption|embed)\b', re.I)
NEWS_EXCLUSIONS = re.compile(
    r'\b(?:satellite puzzler|answers? to (?:the |our )?puzzler|earth matters|'
    r'copyright(?:ed)?|all rights reserved|used with permission|reprinted|'
    r'reproduced from|adapted from|guest (?:author|post)|cross.posted|syndicated|'
    r'written by|external contributor|independently produced)\b', re.I,
)
FORUM_EXCLUSIONS = re.compile(r'\b(?:gunpowder|firearms?|rifle\w*|shotgun\w*|homemade explosives?|poisons?|pesticides?|rodenticides?|mains wiring|asbestos|bypass.*safety)\b', re.I)
FORUM_TAG_EXCLUSIONS = {'legal', 'law', 'laws', 'regulations', 'copyright', 'licensing', 'politics', 'shopping', 'recommendation', 'equipment-recommendation', 'identification', 'food-identification', 'plant-identification', 'species-identification', 'identify-this-bike'}
ENGLISH = re.compile(r'\b(?:the|of|and|that|is|with|on|was|from|have|has|are|can|for|there|would|how|when|what|this|which|it|you|they|its|but|into|than)\b', re.I)


def text_key(text):
    return re.sub(r'[^\w]+', ' ', text.casefold()).strip()


def valid_entry(row):
    if set(row) != FIELDS or any(not isinstance(row[field], str) or not row[field].strip()
                                 for field in FIELDS - {'paragraphs'}):
        return False
    paragraphs = row['paragraphs']
    if not isinstance(paragraphs, list) or not paragraphs or any(
            not isinstance(p, str) or not p.strip() for p in paragraphs):
        return False
    fields = [row['title'], row['author'], *paragraphs]
    if any(text != text.strip() or ARTIFACT.search(text) for text in fields):
        return False
    body = ' '.join(paragraphs)
    if len(ENGLISH.findall(body)) < 9 or len(re.findall(r"[A-Za-z][A-Za-z’'-]*", body)) < 45:
        return False
    content = f"{row['title']} {body}"
    if POLITICS.search(content):
        return False
    try:
        published = date.fromisoformat(row['date'])
        link = urlsplit(row['url'])
    except ValueError:
        return False
    if published.isoformat() != row['date'] or not '2000-01-01' <= row['date'] < CUTOFF:
        return False
    if link.scheme != 'https' or link.query or link.fragment:
        return False
    if row['kind'] == 'news':
        return (row['source'] == NASA and row['topic'] == 'Earth Science'
                and row['license'] == NASA_LICENSE and link.netloc == 'science.nasa.gov'
                and re.fullmatch(r'/earth/earth-observatory/[a-z0-9-]+/', link.path) is not None
                and re.fullmatch(r'nasa-eo-\d+', row['id']) is not None
                and len(paragraphs) >= 2 and not NEWS_EXCLUSIONS.search(content))
    forum = re.fullmatch(r'se-([a-z]+)-(\d+)', row['id'])
    if row['kind'] != 'forum' or not forum or forum[1] not in FORUMS or FORUM_EXCLUSIONS.search(content):
        return False
    host, question = forum.groups()
    return ((row['source'], row['topic']) == FORUMS[host] and row['license'] in FORUM_LICENSES
            and link.netloc == f'{host}.stackexchange.com'
            and re.fullmatch(rf'/questions/{question}/[a-z0-9-]+/?', link.path) is not None)
