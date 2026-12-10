// Run from any working directory with Node 20+: node scripts/acquire-feed.mjs
import { createHash } from 'node:crypto';
import { mkdir, rename, writeFile } from 'node:fs/promises';

const folder = new URL('../.data-sandbox/feed/', import.meta.url);
const before = '2026-12-10T00:00:00';
const todate = String(Date.parse(`${before}Z`) / 1000);
const plans = [
  ...Array.from({ length: 8 }, (_, i) => ['nasa', i + 1, new URL(`https://science.nasa.gov/wp-json/wp/v2/posts?categories=2151&per_page=75&page=${i + 1}&before=${before}&_fields=id,link,date,title,author,content,categories`)]),
  ...['cooking', 'gardening', 'bicycles', 'diy', 'woodworking', 'photo', 'astronomy'].flatMap(site =>
    [1, 2].map(page => [site, page, new URL(`https://api.stackexchange.com/2.3/questions?site=${site}&pagesize=75&page=${page}&todate=${todate}&min=4&sort=votes&order=desc&filter=withbody`)])),
];

await mkdir(folder, { recursive: true });
const index = [];
let forumBackoff = 0;
async function acquire(entries) {
  for (const [source, page, url] of entries) {
    if (source !== 'nasa' && Date.now() < forumBackoff) {
      await new Promise(resolve => setTimeout(resolve, forumBackoff - Date.now()));
    }
    const response = await fetch(url, { redirect: 'error', signal: AbortSignal.timeout(30_000) });
    if (!response.ok || !response.headers.get('content-type')?.includes('application/json')) {
      throw new Error(`${source} page ${page}: unexpected response ${response.status}`);
    }
    const chunks = [];
    let bytes = 0;
    for await (const chunk of response.body) {
      bytes += chunk.length;
      if (bytes > 16_000_000) throw new Error(`${source} page ${page}: response exceeded byte limit`);
      chunks.push(chunk);
    }
    const body = Buffer.concat(chunks, bytes);
    const json = JSON.parse(body.toString('utf8'));
    if (source === 'nasa' ? !Array.isArray(json) : !Array.isArray(json.items)) {
      throw new Error(`${source} page ${page}: unexpected payload`);
    }
    if (source !== 'nasa' && Number.isFinite(json.backoff) && json.backoff > 0) {
      if (json.backoff > 60) throw new Error('Stack Exchange requested a backoff greater than 60 seconds');
      forumBackoff = Math.max(forumBackoff, Date.now() + 1000 * json.backoff);
    }
    const file = `${source}-${page}.json`;
    await writeFile(new URL(file, folder), body);
    index.push({ source, page, file, url: url.href, sha256: createHash('sha256').update(body).digest('hex') });
    console.log(`${source} page ${page}: ${source === 'nasa' ? json.length : json.items.length}`);
  }
}
const nasa = plans.filter(([source]) => source === 'nasa');
await Promise.all([
  ...[0, 1, 2].map(worker => acquire(nasa.filter((_, index) => index % 3 === worker))),
  acquire(plans.filter(([source]) => source !== 'nasa')),
]);
index.sort((a, b) => a.source.localeCompare(b.source) || a.page - b.page);
await writeFile(new URL('index.tmp', folder), JSON.stringify(index, null, 2) + '\n');
await rename(new URL('index.tmp', folder), new URL('index.json', folder));
