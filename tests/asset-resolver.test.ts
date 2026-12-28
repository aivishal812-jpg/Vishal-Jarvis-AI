/**
 * Unit tests for the auto-fetch asset resolver: ranking, CC0 + byte-budget
 * filters, offline/procedural fallback, grounding math, Poly Haven parsing
 * with a fake fetch, and fetch timeout/failure fallback. Run via `npm test`.
 */
import assert from 'node:assert/strict';
import {
  ASSET_CATALOG,
  DEFAULT_MAX_BYTES,
  fetchAsset,
  fetchBestAsset,
  inferCategory,
  isTrustedAssetUrl,
  normalizeTransform,
  parsePolyHavenAssets,
  pickPolyHavenGltf,
  proceduralFallback,
  resolveAsset,
  resolveAssetOnline,
  searchPolyHaven,
  type AssetCandidate,
  type AssetCatalogEntry,
  type AssetStatus,
} from '../src/mobile/studio/assetResolver';

// --- Catalog sanity: CC0 only, every core category covered, no invented
// direct URLs for manual packs ---
{
  const categories = new Set(ASSET_CATALOG.map((e) => e.category));
  for (const c of ['car', 'house', 'tree', 'vegetation', 'rock', 'character', 'hdri', 'texture', 'ground', 'prop'] as const) {
    assert.ok(categories.has(c), `catalog covers ${c}`);
  }
  for (const e of ASSET_CATALOG) {
    assert.equal(e.license, 'CC0', `${e.id} CC0`);
    assert.ok(e.keywords.length > 0 && e.scale > 0 && e.lod, `${e.id} has keywords/scale/lod`);
    if (e.manual) {
      assert.ok(e.searchUrl?.startsWith('https://'), `${e.id} manual pack page`);
      assert.equal(e.url, undefined, `${e.id} manual pack must not invent a direct URL`);
    }
    if (e.url) assert.ok(isTrustedAssetUrl(e.url), `${e.id} url on trusted host: ${e.url}`);
  }
  assert.equal(isTrustedAssetUrl('https://dl.polyhaven.org/file/x.gltf'), true);
  assert.equal(isTrustedAssetUrl('https://ambientcg.com/get?file=X.zip'), true);
  assert.equal(isTrustedAssetUrl('https://evil.example.com/x.gltf'), false);
  assert.equal(isTrustedAssetUrl('http://dl.polyhaven.org/x.gltf'), false);
}

// --- Ranking: exact prop first, procedural always last ---
{
  const lamp = resolveAsset({ category: 'prop', query: 'street lamp' }, { online: true });
  assert.equal(lamp[0].id, 'street_lamp_01');
  assert.equal(lamp[lamp.length - 1].source, 'procedural');
  assert.ok(lamp.slice(0, -1).every((c) => c.score >= lamp[lamp.length - 2].score - 1e9));
  const scores = lamp.slice(0, -1).map((c) => c.score);
  assert.deepEqual(scores, [...scores].sort((a, b) => b - a), 'descending score');

  const car = resolveAsset('red sports car', { online: true });
  assert.equal(inferCategory('red sports car'), 'car');
  assert.equal(car[0].category, 'car');
  assert.equal(car[0].manual, true, 'cars are manual CC0 packs (no direct URL)');
  assert.equal(car[car.length - 1].procedural?.builder, 'procedural-car');

  const rain = resolveAsset({ category: 'rain' }, { online: true });
  assert.equal(rain[rain.length - 1].procedural?.builder, 'WorldTaste.createRain');
  assert.ok(Number(rain[rain.length - 1].procedural?.params.count) <= 1400, 'rain within F6 cap');

  const tree = resolveAsset({ category: 'tree', query: 'pine tree' }, { online: true });
  assert.equal(tree[0].id, 'kenney-nature-kit', 'pine query beats dead-trunk scan on keywords');
  assert.equal(tree[tree.length - 1].procedural?.builder, 'procedural-tree');
  const house = resolveAsset({ category: 'house' }, { online: true });
  assert.equal(house[house.length - 1].procedural?.builder, 'procedural-house');
  assert.ok(house.some((c) => c.source === 'kaykit' && c.manual));
}

// --- Offline: procedural only ---
{
  const offline = resolveAsset({ category: 'rock', query: 'boulder' }, { online: false });
  assert.equal(offline.length, 1);
  assert.equal(offline[0].source, 'procedural');
  assert.equal(offline[0].category, 'rock');
}

// --- License + budget filters (injected catalog) ---
{
  const mk = (over: Partial<AssetCatalogEntry>): AssetCatalogEntry => ({
    id: 'x', label: 'X', category: 'rock', keywords: ['rock'], source: 'polyhaven',
    license: 'CC0', format: 'gltf', scale: 1, groundOffsetY: 0, lod: 'low', ...over,
  });
  const catalog = [
    mk({ id: 'small-rock', approxBytes: 1_000_000 }),
    mk({ id: 'huge-rock', approxBytes: DEFAULT_MAX_BYTES + 1 }),
    mk({ id: 'paid-rock', license: 'CC-BY' as never, approxBytes: 1000 }),
    mk({ id: 'unknown-size-rock' }),
  ];
  const ranked = resolveAsset({ category: 'rock' }, { online: true, catalog });
  const ids = ranked.map((c) => c.id);
  assert.ok(ids.includes('small-rock'));
  assert.ok(ids.includes('unknown-size-rock'), 'unknown size kept, enforced at fetch');
  assert.ok(!ids.includes('huge-rock'), 'over 8MB budget filtered');
  assert.ok(!ids.includes('paid-rock'), 'non-CC0 filtered');
  assert.equal(ranked[ranked.length - 1].source, 'procedural');

  const tight = resolveAsset({ category: 'rock' }, { online: true, catalog, maxBytes: 500_000 });
  assert.ok(!tight.some((c) => c.id === 'small-rock'), 'custom budget respected');
}

// --- normalizeTransform grounding math ---
{
  const cand = { scale: 2, groundOffsetY: 0.1, targetHeightM: 3 };
  // No bbox -> curated defaults.
  assert.deepEqual(normalizeTransform(cand), { scale: 2, groundOffsetY: 0.1 });
  assert.deepEqual(normalizeTransform(cand, null), { scale: 2, groundOffsetY: 0.1 });
  // Bbox height 1.5, base at y=-0.5: scale to 3m tall => 2; origin y = 0.5*2+0.1.
  const n = normalizeTransform(cand, { min: { x: -1, y: -0.5, z: -1 }, max: { x: 1, y: 1, z: 1 } });
  assert.equal(n.scale, 2);
  assert.ok(Math.abs(n.groundOffsetY - 1.1) < 1e-9);
  // Base already on ground, size form.
  const g = normalizeTransform(cand, { size: { x: 2, y: 6, z: 2 }, minY: 0 });
  assert.equal(g.scale, 0.5);
  assert.ok(Math.abs(g.groundOffsetY - 0.1) < 1e-9);
  // Degenerate bbox -> defaults; explicit target/ground override.
  assert.deepEqual(normalizeTransform(cand, { size: { x: 0, y: 0, z: 0 } }), { scale: 2, groundOffsetY: 0.1 });
  const o = normalizeTransform(cand, { height: 2, minY: 0.25 }, { targetHeightM: 4, groundY: 0.5 });
  assert.equal(o.scale, 2);
  assert.ok(Math.abs(o.groundOffsetY - 0.1) < 1e-9); // 0.5 - 0.25*2 + 0.1
}

// --- Poly Haven parse with fake fetch: license/type/polycount filters ---
const fakeAssetsPayload = {
  street_lamp_01: { name: 'Street Lamp 01', type: 2, categories: ['lighting'], tags: ['street', 'lamp'], polycount: 12000, dimensions: [400, 400, 3600], description: 'Free (CC0) lamp' },
  huge_tree: { name: 'Huge Tree', type: 2, categories: ['trees'], tags: ['tree', 'pine'], polycount: 7_000_000, dimensions: [6000, 6000, 19000] },
  paid_prop: { name: 'Paid Prop', type: 2, categories: ['props'], tags: ['lamp'], license: 'CC-BY', polycount: 100 },
  some_hdri: { name: 'Some HDRI', type: 0, categories: ['skies'], tags: ['lamp'], polycount: 0 },
  rock_thing: { name: 'Rock Thing', type: 2, categories: ['rocks', 'nature'], tags: ['rock', 'boulder'], polycount: 5000, dimensions: [1000, 900, 800] },
};
{
  const parsed = parsePolyHavenAssets(fakeAssetsPayload, 'lamp');
  assert.deepEqual(parsed.map((c) => c.id), ['street_lamp_01'], 'license + type filters');
  assert.equal(parsed[0].license, 'CC0');
  assert.equal(parsed[0].targetHeightM, 3.6);
  assert.equal(parsed[0].lod, 'low');

  const trees = parsePolyHavenAssets(fakeAssetsPayload, 'tree');
  assert.equal(trees.length, 0, 'million-poly tree excluded for F6');
  const treesAllowed = parsePolyHavenAssets(fakeAssetsPayload, 'tree', { maxPolycount: 10_000_000 });
  assert.equal(treesAllowed[0].category, 'tree');
  assert.equal(treesAllowed[0].lod, 'high');

  assert.deepEqual(parsePolyHavenAssets(null, 'lamp'), []);
  assert.deepEqual(parsePolyHavenAssets('junk', 'lamp'), []);

  const statuses: AssetStatus[] = [];
  const found = await searchPolyHaven('rock', async (url) => {
    assert.equal(url, 'https://api.polyhaven.com/assets?t=models');
    return new Response(JSON.stringify(fakeAssetsPayload), { status: 200 });
  }, { onStatus: (s) => statuses.push(s) });
  assert.equal(found[0].id, 'rock_thing');
  assert.equal(found[0].category, 'rock');
  assert.equal(statuses[0].phase, 'searching');

  // Search failure -> [] (never throws).
  assert.deepEqual(await searchPolyHaven('rock', async () => { throw new Error('offline'); }), []);
  assert.deepEqual(await searchPolyHaven('rock', async () => new Response('no', { status: 500 })), []);
}

// --- pickPolyHavenGltf: smallest resolution, total incl. includes, budget ---
{
  const files = {
    gltf: {
      '8k': { gltf: { url: 'https://dl.polyhaven.org/file/ph-assets/Models/gltf/8k/x/x_8k.gltf', size: 3000, include: { 'x.bin': { url: 'https://dl.polyhaven.org/file/ph-assets/Models/gltf/8k/x/x.bin', size: 90_000_000 } } } },
      '1k': { gltf: { url: 'https://dl.polyhaven.org/file/ph-assets/Models/gltf/1k/x/x_1k.gltf', size: 2773, include: {
        'x.bin': { url: 'https://dl.polyhaven.org/file/ph-assets/Models/gltf/8k/x/x.bin', size: 2_938_808 },
        'textures/x_diff_1k.jpg': { url: 'https://dl.polyhaven.org/file/ph-assets/Models/jpg/1k/x/x_diff_1k.jpg', size: 987_467 },
      } } },
    },
  };
  const pick = pickPolyHavenGltf(files);
  assert.equal(pick?.resolution, '1k');
  assert.equal(pick?.totalBytes, 2773 + 2_938_808 + 987_467);
  assert.equal(pick?.includeUrls.length, 2);
  assert.equal(pickPolyHavenGltf(files, 1_000_000), null, 'smallest over budget -> null');
  assert.equal(pickPolyHavenGltf({ gltf: { '1k': { gltf: { url: 'https://evil.example.com/x.gltf', size: 1 } } } }), null, 'untrusted host rejected');
  assert.equal(pickPolyHavenGltf(null), null);
  assert.equal(pickPolyHavenGltf({}), null);
}

// --- fetchAsset: direct, polyhaven files flow, manual/procedural refusal ---
{
  const hdri = resolveAsset({ category: 'hdri', query: 'venice sunset' }, { online: true })[0];
  assert.equal(hdri.id, 'venice_sunset');
  const statuses: string[] = [];
  const ok = await fetchAsset(hdri, {
    fetchImpl: async () => new Response(new Uint8Array([1, 2, 3]), { status: 200 }),
    onStatus: (s) => statuses.push(s.phase),
  });
  assert.ok(ok && ok.bytes === 3 && ok.blob);
  assert.ok(statuses.includes('downloading') && statuses.includes('ready'));

  // Manual + procedural never fetch.
  const car = resolveAsset({ category: 'car' }, { online: true })[0];
  let calls = 0;
  const counting = async () => { calls += 1; return new Response('x', { status: 200 }); };
  assert.equal(await fetchAsset(car, { fetchImpl: counting }), null);
  assert.equal(await fetchAsset(proceduralFallback('car'), { fetchImpl: counting }), null);
  assert.equal(calls, 0);

  // Poly Haven model: files API first, then the 1k gltf URL.
  const boulder = resolveAsset({ category: 'rock', query: 'boulder' }, { online: true })[0];
  assert.equal(boulder.id, 'boulder_01');
  const seen: string[] = [];
  const fetched = await fetchAsset(boulder, {
    fetchImpl: async (url) => {
      seen.push(url);
      if (url.startsWith('https://api.polyhaven.com/files/')) {
        return new Response(JSON.stringify({
          gltf: { '1k': { gltf: {
            url: 'https://dl.polyhaven.org/file/ph-assets/Models/gltf/1k/boulder_01/boulder_01_1k.gltf',
            size: 2773,
            include: { 'boulder_01.bin': { url: 'https://dl.polyhaven.org/file/ph-assets/Models/gltf/8k/boulder_01/boulder_01.bin', size: 1000 } },
          } } },
        }), { status: 200 });
      }
      return new Response('{"asset":{}}', { status: 200 });
    },
  });
  assert.ok(fetched);
  assert.equal(fetched.bytes, 3773, 'total includes .bin');
  assert.ok(seen[0].includes('/files/boulder_01'));
  assert.ok(seen[1].endsWith('boulder_01_1k.gltf'));
}

// --- fetchAsset failure/timeout/budget -> null, fetchBestAsset falls back ---
{
  const hdri = resolveAsset({ category: 'hdri' }, { online: true })[0];
  assert.equal(await fetchAsset(hdri, { fetchImpl: async () => { throw new Error('offline'); } }), null);
  assert.equal(await fetchAsset(hdri, { fetchImpl: async () => new Response('no', { status: 404 }) }), null);

  const hanging = () => new Promise<Response>(() => undefined);
  const started = Date.now();
  assert.equal(await fetchAsset(hdri, { fetchImpl: hanging, timeoutMs: 120 }), null);
  assert.ok(Date.now() - started < 2000, 'timeout returns promptly');

  // Over-budget body refused even if catalog estimate was small.
  const big = await fetchAsset(hdri, {
    fetchImpl: async () => new Response(new Uint8Array(2048), { status: 200 }),
    maxBytes: 1024,
  });
  assert.equal(big, null);

  // Untrusted direct URL refused without network.
  const evil: AssetCandidate = { ...hdri, id: 'evil', url: 'https://evil.example.com/x.hdr' };
  let calls = 0;
  assert.equal(await fetchAsset(evil, { fetchImpl: async () => { calls += 1; return new Response('x'); } }), null);
  assert.equal(calls, 0);

  const candidates = resolveAsset({ category: 'house' }, { online: true });
  const statuses: string[] = [];
  const best = await fetchBestAsset(candidates, {
    fetchImpl: async () => { throw new Error('offline'); },
    onStatus: (s) => statuses.push(s.phase),
  });
  assert.equal(best.fetched, null);
  assert.equal(best.fallback.procedural?.builder, 'procedural-house');
  assert.equal(statuses[statuses.length - 1], 'fallback');
}

// --- resolveAssetOnline merges live search, procedural still last ---
{
  const merged = await resolveAssetOnline({ category: 'prop', query: 'lamp' }, {
    online: true,
    fetchFn: async () => new Response(JSON.stringify(fakeAssetsPayload), { status: 200 }),
  });
  assert.ok(merged.some((c) => c.id === 'street_lamp_01'));
  assert.equal(merged[merged.length - 1].source, 'procedural');

  const offline = await resolveAssetOnline({ category: 'prop', query: 'lamp' }, {
    online: false,
    fetchFn: async () => { throw new Error('must not be called'); },
  });
  assert.equal(offline.length, 1);
  assert.equal(offline[0].source, 'procedural');
}

console.log('asset-resolver.test.ts: all checks passed');
