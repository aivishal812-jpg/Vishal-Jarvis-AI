/**
 * Auto-fetch asset resolver: if Jarvis cannot make/render something itself,
 * find a free CC0 asset on the web, fetch it in the background (cache-first),
 * and hand the caller a ready-to-load URL/blob — the user only sees the
 * result. No paid or API-key sources, ever.
 *
 * Sources and how each is treated (verified 2026-12-28):
 *  - Poly Haven (CC0, no key): AUTO. Public API
 *    https://api.polyhaven.com/assets?t=models lists models;
 *    https://api.polyhaven.com/files/<id> gives per-resolution files, where
 *    gltf -> "1k" -> gltf is { url, size, include: { relpath: {url,size} } }
 *    on dl.polyhaven.org. We always take the smallest (1k) glTF and check
 *    the TOTAL size (gltf + .bin + textures) against the byte budget
 *    BEFORE downloading. Note Poly Haven nature scans can be enormous
 *    (full trees are hundreds of MB / millions of polys), so search also
 *    caps polycount for the POCO F6.
 *  - ambientCG (CC0): AUTO via the direct 1K-JPG zip URL pattern already in
 *    realism.ts (https://ambientcg.com/get?file=<Id>_1K-JPG.zip).
 *  - Kenney / Quaternius / KayKit (CC0 packs): MANUAL. Their downloads are
 *    pack zips behind a download page (kenney.nl asset page, Google Drive /
 *    itch.io signed URLs), so there is no stable direct file URL to fetch
 *    from the WebView. Catalog entries carry only the official pack page as
 *    `searchUrl` and `manual: true`; the resolver ranks them but
 *    fetchAsset() refuses them (returns null) instead of inventing a broken
 *    direct URL. A human/parent step can pre-seed such a pack once.
 *  - Procedural: ALWAYS available, ALWAYS ranked last. Descriptors name the
 *    builder the caller should run (e.g. WorldTaste.createRain); this module
 *    deliberately does not import worldTaste/THREE so it stays light and
 *    unit-testable headless.
 *
 * Trust boundary: fetchAsset() only fetches https URLs on the CSP-allowlisted
 * hosts (dl.polyhaven.org, cdn.polyhaven.com, api.polyhaven.com,
 * ambientcg.com) — matching MainActivity's CSP connect-src/img-src and
 * isTrusted3dStudioHost. Anything else is refused, never fetched.
 */

import { CC0_MANIFEST, fetchCc0Cached, resolveCc0Url } from './realism';

export type AssetCategory =
  | 'car' | 'house' | 'tree' | 'vegetation' | 'rock' | 'character'
  | 'hdri' | 'texture' | 'rain' | 'ground' | 'prop';

export type AssetSource = 'polyhaven' | 'ambientcg' | 'kenney' | 'quaternius' | 'kaykit' | 'procedural';
export type AssetFormat = 'gltf' | 'glb' | 'hdr' | 'zip' | 'pack' | 'procedural';
export type AssetLod = 'low' | 'medium' | 'high';

export interface ProceduralDescriptor {
  /** Builder the caller runs, e.g. 'WorldTaste.createRain' or 'procedural-tree'. */
  builder: string;
  params: Record<string, number | string | boolean>;
}

export interface AssetCatalogEntry {
  id: string;
  label: string;
  category: AssetCategory;
  keywords: string[];
  source: AssetSource;
  license: 'CC0';
  /** Direct downloadable file URL (auto-fetchable entries only). */
  url?: string;
  /** Official pack/download page for manual entries. Never auto-fetched. */
  searchUrl?: string;
  /** True when a human must download the pack; fetchAsset returns null. */
  manual?: boolean;
  format: AssetFormat;
  /** Estimated total download bytes (all included files). Undefined = unknown until fetched. */
  approxBytes?: number;
  /** Default uniform scale when no bounding box is known. */
  scale: number;
  /** Extra Y offset (metres, post-scale) so the asset sits on the ground. */
  groundOffsetY: number;
  /** Desired real-world height in metres, used by normalizeTransform. */
  targetHeightM?: number;
  lod: AssetLod;
  procedural?: ProceduralDescriptor;
}

export interface AssetCandidate extends AssetCatalogEntry {
  score: number;
}

export interface AssetNeed {
  category?: AssetCategory;
  /** Free-text description, e.g. "red sports car" or "pine tree". */
  query?: string;
}

export interface ResolveOptions {
  /** Default: navigator.onLine when available, else true. Offline => procedural only. */
  online?: boolean;
  /** Byte budget per asset. Default 8 MiB (POCO F6 download/GPU budget). */
  maxBytes?: number;
  /** Injectable catalog (tests / parent extensions). Default ASSET_CATALOG. */
  catalog?: readonly AssetCatalogEntry[];
  /** Max non-procedural candidates returned. Procedural fallback is always appended. */
  limit?: number;
  /** Include manual pack entries in ranking. Default true. */
  includeManual?: boolean;
}

export type AssetStatusPhase = 'searching' | 'downloading' | 'cached' | 'fallback' | 'ready';
export interface AssetStatus {
  phase: AssetStatusPhase;
  label: string;
  candidateId?: string;
}
export type AssetStatusCallback = (status: AssetStatus) => void;

export type AssetFetchFn = (
  url: string,
  init?: { signal?: AbortSignal }
) => Promise<Response>;

export const DEFAULT_MAX_BYTES = 8 * 1024 * 1024;
export const POLYHAVEN_MODELS_URL = 'https://api.polyhaven.com/assets?t=models';
export const polyHavenFilesUrl = (id: string): string =>
  `https://api.polyhaven.com/files/${encodeURIComponent(id)}`;

const TRUSTED_FETCH_HOSTS = new Set([
  'dl.polyhaven.org',
  'cdn.polyhaven.com',
  'api.polyhaven.com',
  'ambientcg.com',
]);

export function isTrustedAssetUrl(url: string): boolean {
  try {
    const u = new URL(url);
    return u.protocol === 'https:' && TRUSTED_FETCH_HOSTS.has(u.hostname.toLowerCase());
  } catch {
    return false;
  }
}

// ---------------------------------------------------------------------------
// Catalog
// ---------------------------------------------------------------------------

const MB = 1024 * 1024;

/**
 * HDRI + PBR entries derived from realism.ts CC0_MANIFEST so there is one
 * source of truth for ids/URLs. approxBytes are rough 1k estimates only;
 * fetchAsset enforces the real size (content-length / blob) at download.
 */
const GROUND_PBR_IDS = new Set(['Asphalt012', 'PavingStones036', 'Grass001', 'Ground037']);
const derivedCc0: AssetCatalogEntry[] = CC0_MANIFEST.map((a) => {
  const isHdri = a.kind === 'hdri';
  const category: AssetCategory = isHdri ? 'hdri' : GROUND_PBR_IDS.has(a.id) ? 'ground' : 'texture';
  return {
    id: a.id,
    label: a.id.replace(/_/g, ' '),
    category,
    keywords: tokenize(`${a.id} ${a.use} ${a.pairsWith ?? ''} ${isHdri ? 'hdri sky environment lighting' : 'texture pbr material ground floor wall'}`),
    source: a.source,
    license: 'CC0' as const,
    url: resolveCc0Url(a) ?? undefined,
    format: isHdri ? ('hdr' as const) : ('zip' as const),
    approxBytes: isHdri ? Math.round(1.6 * MB) : 5 * MB,
    scale: 1,
    groundOffsetY: 0,
    lod: 'low' as const,
  };
});

/** Poly Haven models: no direct url stored; resolved via files API at fetch. */
const polyHavenModels: AssetCatalogEntry[] = [
  { id: 'boulder_01', label: 'Boulder 01', category: 'rock', keywords: ['rock', 'boulder', 'stone', 'cliff', 'landscape', 'geology'], source: 'polyhaven', license: 'CC0', format: 'gltf', approxBytes: 5_771_986, scale: 1, groundOffsetY: 0, targetHeightM: 1.2, lod: 'medium' },
  { id: 'dead_quiver_trunk', label: 'Dead Quiver Trunk', category: 'tree', keywords: ['dead', 'tree', 'trunk', 'stump', 'desert', 'dry', 'log'], source: 'polyhaven', license: 'CC0', format: 'gltf', scale: 1, groundOffsetY: 0, targetHeightM: 2, lod: 'medium' },
  { id: 'nettle_plant', label: 'Nettle Plant', category: 'vegetation', keywords: ['plant', 'nettle', 'shrub', 'bush', 'foliage', 'leaves', 'garden'], source: 'polyhaven', license: 'CC0', format: 'gltf', scale: 1, groundOffsetY: 0, targetHeightM: 0.6, lod: 'medium' },
  { id: 'periwinkle_plant', label: 'Periwinkle Plant', category: 'vegetation', keywords: ['plant', 'flower', 'shrub', 'bush', 'foliage', 'garden', 'groundcover'], source: 'polyhaven', license: 'CC0', format: 'gltf', scale: 1, groundOffsetY: 0, targetHeightM: 0.35, lod: 'medium' },
  { id: 'street_lamp_01', label: 'Street Lamp 01', category: 'prop', keywords: ['street', 'lamp', 'light', 'pole', 'city', 'road'], source: 'polyhaven', license: 'CC0', format: 'gltf', scale: 1, groundOffsetY: 0, targetHeightM: 3.6, lod: 'medium' },
  { id: 'metal_trash_can', label: 'Metal Trash Can', category: 'prop', keywords: ['trash', 'can', 'bin', 'garbage', 'street', 'metal'], source: 'polyhaven', license: 'CC0', format: 'gltf', scale: 1, groundOffsetY: 0, targetHeightM: 0.9, lod: 'medium' },
  { id: 'Lantern_01', label: 'Lantern 01', category: 'prop', keywords: ['lantern', 'lamp', 'light', 'candle'], source: 'polyhaven', license: 'CC0', format: 'gltf', scale: 1, groundOffsetY: 0, targetHeightM: 0.35, lod: 'medium' },
  { id: 'WoodenChair_01', label: 'Wooden Chair 01', category: 'prop', keywords: ['chair', 'wooden', 'seat', 'furniture', 'wood'], source: 'polyhaven', license: 'CC0', format: 'gltf', scale: 1, groundOffsetY: 0, targetHeightM: 0.9, lod: 'medium' },
  { id: 'Barrel_01', label: 'Barrel 01', category: 'prop', keywords: ['barrel', 'oil', 'drum', 'container', 'industrial', 'metal'], source: 'polyhaven', license: 'CC0', format: 'gltf', scale: 1, groundOffsetY: 0, targetHeightM: 0.88, lod: 'low' },
];

/**
 * Manual CC0 packs: official download pages only (verified 2026-12-28).
 * No direct file URL exists that is stable enough to auto-fetch.
 */
const manualPacks: AssetCatalogEntry[] = [
  { id: 'kenney-car-kit', label: 'Kenney Car Kit', category: 'car', keywords: ['car', 'vehicle', 'sedan', 'taxi', 'police', 'truck', 'van', 'lowpoly'], source: 'kenney', license: 'CC0', searchUrl: 'https://kenney.nl/assets/car-kit', manual: true, format: 'pack', scale: 1, groundOffsetY: 0, targetHeightM: 1.45, lod: 'low' },
  { id: 'quaternius-cars', label: 'Quaternius Cars', category: 'car', keywords: ['car', 'vehicle', 'sedan', 'lowpoly', 'stylized'], source: 'quaternius', license: 'CC0', searchUrl: 'https://quaternius.com/packs/cars.html', manual: true, format: 'pack', scale: 1, groundOffsetY: 0, targetHeightM: 1.45, lod: 'low' },
  { id: 'kaykit-medieval-builder', label: 'KayKit Medieval Builder Pack', category: 'house', keywords: ['house', 'home', 'building', 'medieval', 'cottage', 'village'], source: 'kaykit', license: 'CC0', searchUrl: 'https://kaylousberg.itch.io/kaykit-medieval-builder-pack', manual: true, format: 'pack', scale: 1, groundOffsetY: 0, targetHeightM: 4, lod: 'low' },
  { id: 'kenney-city-kit-industrial', label: 'Kenney City Kit (Industrial)', category: 'house', keywords: ['house', 'building', 'factory', 'warehouse', 'city', 'industrial'], source: 'kenney', license: 'CC0', searchUrl: 'https://kenney.nl/assets/city-kit-industrial', manual: true, format: 'pack', scale: 1, groundOffsetY: 0, targetHeightM: 5, lod: 'low' },
  { id: 'kenney-nature-kit', label: 'Kenney Nature Kit', category: 'tree', keywords: ['tree', 'pine', 'oak', 'forest', 'nature', 'rock', 'plant', 'bush'], source: 'kenney', license: 'CC0', searchUrl: 'https://kenney.nl/assets/nature-kit', manual: true, format: 'pack', scale: 1, groundOffsetY: 0, targetHeightM: 4, lod: 'low' },
  { id: 'quaternius-stylized-nature', label: 'Quaternius Stylized Nature MegaKit', category: 'vegetation', keywords: ['tree', 'nature', 'plant', 'rock', 'forest', 'bush', 'stylized'], source: 'quaternius', license: 'CC0', searchUrl: 'https://quaternius.com/', manual: true, format: 'pack', scale: 1, groundOffsetY: 0, targetHeightM: 3, lod: 'low' },
  { id: 'kaykit-adventurers', label: 'KayKit Character Pack: Adventurers', category: 'character', keywords: ['character', 'person', 'hero', 'adventurer', 'knight', 'mage', 'barbarian', 'animated'], source: 'kaykit', license: 'CC0', searchUrl: 'https://kaylousberg.itch.io/kaykit-adventurers', manual: true, format: 'pack', scale: 1, groundOffsetY: 0, targetHeightM: 1.75, lod: 'low' },
  { id: 'quaternius-universal-base-characters', label: 'Quaternius Universal Base Characters', category: 'character', keywords: ['character', 'person', 'human', 'hero', 'rigged', 'animated'], source: 'quaternius', license: 'CC0', searchUrl: 'https://quaternius.com/', manual: true, format: 'pack', scale: 1, groundOffsetY: 0, targetHeightM: 1.75, lod: 'low' },
];

const PROCEDURAL: Record<AssetCategory, { label: string; keywords: string[]; targetHeightM?: number; descriptor: ProceduralDescriptor }> = {
  car: { label: 'Procedural car', keywords: ['car', 'vehicle'], targetHeightM: 1.45, descriptor: { builder: 'procedural-car', params: { lengthM: 4.2, widthM: 1.8, heightM: 1.45, wheels: 4 } } },
  house: { label: 'Procedural house', keywords: ['house', 'home', 'building'], targetHeightM: 3.2, descriptor: { builder: 'procedural-house', params: { widthM: 6, depthM: 5, heightM: 3.2, roof: 'gable' } } },
  tree: { label: 'Procedural tree', keywords: ['tree', 'pine', 'oak'], targetHeightM: 4, descriptor: { builder: 'procedural-tree', params: { trunkHeightM: 2.2, canopyRadiusM: 1.6, branches: 7 } } },
  vegetation: { label: 'Procedural foliage', keywords: ['plant', 'bush', 'grass', 'foliage'], targetHeightM: 0.8, descriptor: { builder: 'WorldTaste.createFoliage', params: { instances: 120 } } },
  rock: { label: 'Procedural rock', keywords: ['rock', 'boulder', 'stone'], targetHeightM: 1, descriptor: { builder: 'procedural-rock', params: { radiusM: 0.8, detail: 1, displacement: 0.35 } } },
  character: { label: 'Procedural character', keywords: ['character', 'person'], targetHeightM: 1.75, descriptor: { builder: 'procedural-character', params: { heightM: 1.75 } } },
  hdri: { label: 'Procedural sky', keywords: ['hdri', 'sky', 'environment'], descriptor: { builder: 'WorldTaste.createSkyDome', params: { gradient: true } } },
  texture: { label: 'Procedural material', keywords: ['texture', 'material', 'pbr'], descriptor: { builder: 'procedural-material', params: { pattern: 'noise', repeat: 4 } } },
  rain: { label: 'Procedural rain', keywords: ['rain', 'storm', 'wet'], descriptor: { builder: 'WorldTaste.createRain', params: { count: 900, intensity: 0.7 } } },
  ground: { label: 'Procedural terrain', keywords: ['ground', 'terrain', 'floor'], descriptor: { builder: 'WorldTaste.createTerrain', params: { sizeM: 40 } } },
  prop: { label: 'Procedural prop', keywords: ['prop', 'object'], targetHeightM: 1, descriptor: { builder: 'procedural-prop', params: { shape: 'box', sizeM: 1 } } },
};

export function proceduralFallback(category: AssetCategory): AssetCandidate {
  const p = PROCEDURAL[category] ?? PROCEDURAL.prop;
  return {
    id: `procedural-${category}`,
    label: p.label,
    category,
    keywords: [...p.keywords],
    source: 'procedural',
    license: 'CC0',
    format: 'procedural',
    approxBytes: 0,
    scale: 1,
    groundOffsetY: 0,
    targetHeightM: p.targetHeightM,
    lod: 'low',
    procedural: { builder: p.descriptor.builder, params: { ...p.descriptor.params } },
    score: -Infinity,
  };
}

export const ASSET_CATALOG: readonly AssetCatalogEntry[] = [
  ...polyHavenModels,
  ...derivedCc0,
  ...manualPacks,
];

// ---------------------------------------------------------------------------
// Ranking / resolution (pure, sync)
// ---------------------------------------------------------------------------

export function tokenize(text: string): string[] {
  return [...new Set(text.toLowerCase().split(/[^a-z0-9]+/).filter((t) => t.length > 1))];
}

const CATEGORY_SYNONYMS: Record<AssetCategory, string[]> = {
  car: ['car', 'vehicle', 'automobile', 'sedan', 'taxi', 'truck'],
  house: ['house', 'home', 'building', 'cottage', 'hut', 'villa'],
  tree: ['tree', 'pine', 'oak', 'forest', 'fir', 'palm'],
  vegetation: ['plant', 'bush', 'shrub', 'grass', 'fern', 'foliage', 'flower', 'vegetation'],
  rock: ['rock', 'boulder', 'stone', 'cliff'],
  character: ['character', 'person', 'hero', 'human', 'knight', 'adventurer', 'man', 'woman'],
  hdri: ['hdri', 'sky', 'environment', 'sunset', 'night', 'lighting'],
  texture: ['texture', 'pbr', 'material', 'brick', 'wood', 'concrete', 'fabric', 'metal'],
  rain: ['rain', 'storm', 'rainy', 'wet'],
  ground: ['ground', 'terrain', 'asphalt', 'road', 'dirt', 'floor', 'paving'],
  prop: ['prop', 'lamp', 'chair', 'barrel', 'lantern', 'object'],
};

export function inferCategory(query: string): AssetCategory | null {
  const tokens = new Set(tokenize(query));
  for (const [category, synonyms] of Object.entries(CATEGORY_SYNONYMS) as [AssetCategory, string[]][]) {
    if (synonyms.some((s) => tokens.has(s))) return category;
  }
  return null;
}

function isAutoFetchable(e: AssetCatalogEntry): boolean {
  return !e.manual && e.source !== 'procedural' && (Boolean(e.url) || e.source === 'polyhaven');
}

function scoreEntry(e: AssetCatalogEntry, category: AssetCategory | null, queryTokens: string[], phrase: string): number {
  let score = 0;
  if (category && e.category === category) score += 50;
  const haystack = new Set([...e.keywords, ...tokenize(`${e.id} ${e.label}`)]);
  let matched = 0;
  for (const t of queryTokens) if (haystack.has(t)) matched += 1;
  score += Math.min(matched, 4) * 15;
  if (phrase && `${e.id} ${e.label}`.toLowerCase().replace(/_/g, ' ').includes(phrase)) score += 20;
  if (isAutoFetchable(e)) score += 18;
  score += e.lod === 'low' ? 6 : e.lod === 'medium' ? 2 : -10;
  if (typeof e.approxBytes === 'number') score += Math.max(0, 8 - e.approxBytes / MB);
  else score -= 2; // unknown size: verified later against budget at fetch time
  return score;
}

function isOnline(opts?: ResolveOptions): boolean {
  if (typeof opts?.online === 'boolean') return opts.online;
  const nav = (globalThis as { navigator?: { onLine?: boolean } }).navigator;
  return typeof nav?.onLine === 'boolean' ? nav.onLine : true;
}

/**
 * Ranked candidates for a need. CC0-only, byte-budget filtered, manual packs
 * flagged, procedural fallback always last (and the only result offline).
 */
export function resolveAsset(need: AssetNeed | AssetCategory | string, opts?: ResolveOptions): AssetCandidate[] {
  const normalized: AssetNeed = typeof need === 'string'
    ? (need in PROCEDURAL ? { category: need as AssetCategory } : { query: need })
    : need;
  const query = (normalized.query ?? '').trim().toLowerCase();
  const category = normalized.category ?? (query ? inferCategory(query) : null) ?? 'prop';
  const fallback = proceduralFallback(category);
  if (!isOnline(opts)) return [fallback];

  const maxBytes = opts?.maxBytes ?? DEFAULT_MAX_BYTES;
  const catalog = opts?.catalog ?? ASSET_CATALOG;
  const queryTokens = tokenize(query);
  const seen = new Set<string>();
  const ranked: AssetCandidate[] = [];

  for (const entry of catalog) {
    if ((entry.license as string) !== 'CC0') continue;
    if (entry.source === 'procedural') continue; // generated fallback handles this
    if (entry.manual && opts?.includeManual === false) continue;
    if (typeof entry.approxBytes === 'number' && entry.approxBytes > maxBytes) continue;
    const key = `${entry.source}:${entry.id}`;
    if (seen.has(key)) continue;
    const categoryMatch = entry.category === category;
    const keywordMatch = queryTokens.some((t) => entry.keywords.includes(t) || tokenize(entry.id).includes(t));
    if (!categoryMatch && !keywordMatch) continue;
    if (!categoryMatch && queryTokens.length === 0) continue;
    seen.add(key);
    ranked.push({ ...entry, keywords: [...entry.keywords], score: scoreEntry(entry, category, queryTokens, query) });
  }

  ranked.sort((a, b) => b.score - a.score || a.id.localeCompare(b.id));
  const limit = Math.max(0, opts?.limit ?? 8);
  return [...ranked.slice(0, limit), fallback];
}

// ---------------------------------------------------------------------------
// Poly Haven live search (injectable fetch)
// ---------------------------------------------------------------------------

export function estimateLod(polycount: number | undefined): AssetLod {
  if (typeof polycount !== 'number' || !Number.isFinite(polycount)) return 'medium';
  return polycount <= 20_000 ? 'low' : polycount <= 80_000 ? 'medium' : 'high';
}

interface PolyHavenAssetMeta {
  name?: unknown;
  type?: unknown;
  categories?: unknown;
  tags?: unknown;
  license?: unknown;
  polycount?: unknown;
  dimensions?: unknown;
  description?: unknown;
}

function inferPolyHavenCategory(meta: PolyHavenAssetMeta, slug: string): AssetCategory {
  const words = new Set(tokenize([
    slug,
    typeof meta.name === 'string' ? meta.name : '',
    ...(Array.isArray(meta.categories) ? meta.categories.filter((c): c is string => typeof c === 'string') : []),
    ...(Array.isArray(meta.tags) ? meta.tags.filter((c): c is string => typeof c === 'string') : []),
  ].join(' ')));
  if (words.has('rocks') || words.has('rock') || words.has('boulder')) return 'rock';
  if (words.has('trees') || words.has('tree')) return 'tree';
  if (words.has('plants') || words.has('grass') || words.has('flowers') || words.has('plant')) return 'vegetation';
  if (words.has('vehicle') || words.has('car')) return 'car';
  if (words.has('building') || words.has('house')) return 'house';
  if (words.has('creature') || words.has('character')) return 'character';
  return 'prop';
}

/** Pure parser for the /assets?t=models payload (object map slug -> meta). */
export function parsePolyHavenAssets(
  payload: unknown,
  query: string,
  opts?: { limit?: number; maxPolycount?: number }
): AssetCandidate[] {
  if (!payload || typeof payload !== 'object') return [];
  const entries: [string, PolyHavenAssetMeta][] = Array.isArray(payload)
    ? payload.filter((v): v is { id: string } & PolyHavenAssetMeta =>
        Boolean(v) && typeof v === 'object' && typeof (v as { id?: unknown }).id === 'string')
        .map((v) => [v.id, v])
    : Object.entries(payload as Record<string, PolyHavenAssetMeta>);

  const queryTokens = tokenize(query);
  const maxPolycount = opts?.maxPolycount ?? 300_000;
  const out: AssetCandidate[] = [];

  for (const [slug, meta] of entries) {
    if (!meta || typeof meta !== 'object' || !/^[A-Za-z0-9_-]+$/.test(slug)) continue;
    // type 2 = models in the live API; tolerate the string form too.
    if (meta.type !== undefined && meta.type !== 2 && meta.type !== 'models') continue;
    // Poly Haven assets are CC0 by source guarantee; if a license field is
    // ever present and says otherwise, drop the asset.
    if (typeof meta.license === 'string' && !/cc0/i.test(meta.license)) continue;
    const polycount = typeof meta.polycount === 'number' ? meta.polycount : undefined;
    if (polycount !== undefined && polycount > maxPolycount) continue;

    const tags = Array.isArray(meta.tags) ? meta.tags.filter((t): t is string => typeof t === 'string') : [];
    const categories = Array.isArray(meta.categories)
      ? meta.categories.filter((t): t is string => typeof t === 'string') : [];
    const name = typeof meta.name === 'string' && meta.name ? meta.name : slug.replace(/_/g, ' ');
    const keywords = tokenize(`${slug} ${name} ${tags.join(' ')} ${categories.join(' ')}`).slice(0, 32);
    const matched = queryTokens.filter((t) => keywords.includes(t)).length;
    if (queryTokens.length > 0 && matched === 0) continue;

    const dims = Array.isArray(meta.dimensions) ? meta.dimensions : [];
    const heightMm = typeof dims[2] === 'number' ? dims[2] : undefined;
    const targetHeightM = heightMm && heightMm > 10 && heightMm < 50_000 ? heightMm / 1000 : undefined;
    const category = inferPolyHavenCategory(meta, slug);
    const entry: AssetCatalogEntry = {
      id: slug,
      label: name,
      category,
      keywords,
      source: 'polyhaven',
      license: 'CC0',
      format: 'gltf',
      scale: 1,
      groundOffsetY: 0,
      targetHeightM,
      lod: estimateLod(polycount),
    };
    out.push({ ...entry, score: scoreEntry(entry, category, queryTokens, query.trim().toLowerCase()) });
  }

  out.sort((a, b) => b.score - a.score || a.id.localeCompare(b.id));
  return out.slice(0, Math.max(0, opts?.limit ?? 12));
}

/**
 * Live Poly Haven model search. Never throws: any network/parse failure
 * returns [] so the caller keeps catalog + procedural candidates.
 */
export async function searchPolyHaven(
  query: string,
  fetchFn?: AssetFetchFn,
  opts?: { limit?: number; maxPolycount?: number; timeoutMs?: number; onStatus?: AssetStatusCallback }
): Promise<AssetCandidate[]> {
  const doFetch = fetchFn ?? defaultFetch;
  if (!doFetch) return [];
  opts?.onStatus?.({ phase: 'searching', label: `Searching Poly Haven for “${query}”` });
  try {
    const response = await withTimeout(
      (signal) => doFetch(POLYHAVEN_MODELS_URL, { signal }),
      opts?.timeoutMs ?? 12_000
    );
    if (!response || !response.ok) return [];
    const payload: unknown = await response.json();
    return parsePolyHavenAssets(payload, query, opts);
  } catch {
    return [];
  }
}

/**
 * Catalog ranking + live Poly Haven search merged (dedupe by source:id),
 * procedural last. This is the background "go find it on the web" path;
 * HUD status is reported through onStatus for the parent to wire.
 */
export async function resolveAssetOnline(
  need: AssetNeed | AssetCategory | string,
  opts?: ResolveOptions & { fetchFn?: AssetFetchFn; onStatus?: AssetStatusCallback; timeoutMs?: number }
): Promise<AssetCandidate[]> {
  const base = resolveAsset(need, opts);
  if (!isOnline(opts)) {
    opts?.onStatus?.({ phase: 'fallback', label: 'Offline — using procedural fallback' });
    return base;
  }
  const query = typeof need === 'string'
    ? (need in PROCEDURAL ? need : need)
    : (need.query ?? need.category ?? 'prop');
  const found = await searchPolyHaven(query, opts?.fetchFn, {
    limit: 12,
    timeoutMs: opts?.timeoutMs,
    onStatus: opts?.onStatus,
  });
  if (found.length === 0) return base;
  const fallback = base[base.length - 1];
  const merged = new Map<string, AssetCandidate>();
  for (const c of [...base.slice(0, -1), ...found]) {
    const key = `${c.source}:${c.id}`;
    const prev = merged.get(key);
    if (!prev || c.score > prev.score) merged.set(key, c);
  }
  const maxBytes = opts?.maxBytes ?? DEFAULT_MAX_BYTES;
  const ranked = [...merged.values()]
    .filter((c) => (c.license as string) === 'CC0')
    .filter((c) => typeof c.approxBytes !== 'number' || c.approxBytes <= maxBytes)
    .sort((a, b) => b.score - a.score || a.id.localeCompare(b.id))
    .slice(0, Math.max(0, opts?.limit ?? 8));
  return [...ranked, fallback];
}

// ---------------------------------------------------------------------------
// Fetching (cache-first, timed out, never throws)
// ---------------------------------------------------------------------------

const defaultFetch: AssetFetchFn | undefined =
  typeof fetch === 'function' ? (url, init) => fetch(url, init) : undefined;

/** Race a fetch against a timeout; aborts the signal and rejects on expiry. */
async function withTimeout<T>(run: (signal: AbortSignal) => Promise<T>, timeoutMs: number): Promise<T> {
  const ms = Math.min(60_000, Math.max(100, timeoutMs));
  const controller = typeof AbortController !== 'undefined' ? new AbortController() : null;
  let timer: ReturnType<typeof setTimeout> | undefined;
  try {
    return await Promise.race([
      run(controller?.signal as AbortSignal),
      new Promise<T>((_resolve, reject) => {
        timer = setTimeout(() => {
          try { controller?.abort(); } catch { /* ignore */ }
          reject(new Error(`asset fetch timed out after ${ms}ms`));
        }, ms);
      }),
    ]);
  } finally {
    if (timer) clearTimeout(timer);
  }
}

export interface PolyHavenGltfPick {
  url: string;
  resolution: string;
  /** gltf + every included file (.bin, textures) — the real download cost. */
  totalBytes: number;
  includeUrls: string[];
}

interface PolyHavenFileRef { url?: unknown; size?: unknown; include?: unknown }

/**
 * Pure picker for a /files/<id> payload: smallest glTF resolution (1k
 * preferred) whose TOTAL size fits the budget, on trusted hosts only.
 */
export function pickPolyHavenGltf(payload: unknown, maxBytes = DEFAULT_MAX_BYTES): PolyHavenGltfPick | null {
  if (!payload || typeof payload !== 'object') return null;
  const gltf = (payload as Record<string, unknown>).gltf;
  if (!gltf || typeof gltf !== 'object') return null;
  const resolutions = Object.keys(gltf as Record<string, unknown>)
    .sort((a, b) => (parseInt(a, 10) || 99) - (parseInt(b, 10) || 99));

  for (const resolution of resolutions) {
    const byFormat = (gltf as Record<string, unknown>)[resolution];
    if (!byFormat || typeof byFormat !== 'object') continue;
    const ref = (byFormat as Record<string, unknown>).gltf as PolyHavenFileRef | undefined;
    if (!ref || typeof ref.url !== 'string' || !isTrustedAssetUrl(ref.url)) continue;
    let total = typeof ref.size === 'number' ? ref.size : 0;
    const includeUrls: string[] = [];
    let valid = true;
    if (ref.include && typeof ref.include === 'object') {
      for (const inc of Object.values(ref.include as Record<string, PolyHavenFileRef>)) {
        if (!inc || typeof inc.url !== 'string' || !isTrustedAssetUrl(inc.url)) { valid = false; break; }
        includeUrls.push(inc.url);
        total += typeof inc.size === 'number' ? inc.size : 0;
      }
    }
    if (!valid) continue;
    if (total > maxBytes) {
      // Resolutions are ascending: if the smallest already busts the budget,
      // larger ones will too.
      if (resolution === resolutions[0]) return null;
      continue;
    }
    return { url: ref.url, resolution, totalBytes: total, includeUrls };
  }
  return null;
}

export interface AssetFetchResult {
  candidate: AssetCandidate;
  /** Loadable URL. For glTF load THIS (relative .bin/textures resolve against it). */
  url: string;
  /** Main file contents (gltf JSON / hdr / zip). Null if body could not be read. */
  blob: Blob | null;
  /** Total bytes incl. glTF includes, when known. */
  bytes: number;
  format: AssetFormat;
}

export interface FetchAssetOptions {
  fetchImpl?: AssetFetchFn;
  timeoutMs?: number;
  maxBytes?: number;
  onStatus?: AssetStatusCallback;
  cacheName?: string;
}

async function wasCached(url: string, cacheName?: string): Promise<boolean> {
  try {
    if (typeof caches === 'undefined') return false;
    const cache = await caches.open(cacheName ?? 'jarvis-cc0-realism-v1');
    return Boolean(await cache.match(url));
  } catch {
    return false;
  }
}

/**
 * Fetch one candidate cache-first (Cache Storage via fetchCc0Cached).
 * Manual packs, procedural entries, non-CC0, over-budget, untrusted hosts,
 * timeouts and network failures all return null — the caller then tries the
 * next candidate and finally the procedural fallback. Never throws.
 */
export async function fetchAsset(
  candidate: AssetCandidate,
  opts?: FetchAssetOptions
): Promise<AssetFetchResult | null> {
  const label = candidate?.label ?? 'asset';
  const fail = (): null => {
    opts?.onStatus?.({ phase: 'fallback', label: `Could not fetch ${label} — falling back`, candidateId: candidate?.id });
    return null;
  };
  try {
    if (!candidate || (candidate.license as string) !== 'CC0') return fail();
    if (candidate.manual || candidate.source === 'procedural') return fail();
    const maxBytes = opts?.maxBytes ?? DEFAULT_MAX_BYTES;
    if (typeof candidate.approxBytes === 'number' && candidate.approxBytes > maxBytes) return fail();
    const timeoutMs = opts?.timeoutMs ?? 15_000;
    const fetchImpl = opts?.fetchImpl ?? defaultFetch;
    if (!fetchImpl) return fail();

    let url = candidate.url;
    let knownTotal: number | undefined;

    if (!url && candidate.source === 'polyhaven') {
      opts?.onStatus?.({ phase: 'searching', label: `Finding ${label} on Poly Haven`, candidateId: candidate.id });
      const filesResponse = await withTimeout(
        (signal) => fetchCc0Cached(polyHavenFilesUrl(candidate.id), {
          cacheName: opts?.cacheName,
          fetchImpl: (u: string) => fetchImpl(u, { signal }),
        }),
        timeoutMs
      );
      if (!filesResponse) return fail();
      const pick = pickPolyHavenGltf(await filesResponse.json(), maxBytes);
      if (!pick) return fail();
      url = pick.url;
      knownTotal = pick.totalBytes;
    }
    if (!url || !isTrustedAssetUrl(url)) return fail();

    const cached = await wasCached(url, opts?.cacheName);
    opts?.onStatus?.({
      phase: cached ? 'cached' : 'downloading',
      label: cached ? `${label} ready from cache` : `Downloading ${label}`,
      candidateId: candidate.id,
    });

    const response = await withTimeout(
      (signal) => fetchCc0Cached(url as string, {
        cacheName: opts?.cacheName,
        fetchImpl: (u: string) => fetchImpl(u, { signal }),
      }),
      timeoutMs
    );
    if (!response) return fail();

    const contentLength = Number(response.headers?.get?.('content-length'));
    if (Number.isFinite(contentLength) && contentLength > maxBytes) return fail();

    let blob: Blob | null = null;
    try {
      blob = await response.clone().blob();
    } catch {
      try { blob = await response.blob(); } catch { blob = null; }
    }
    const bytes = knownTotal ?? blob?.size ?? (Number.isFinite(contentLength) ? contentLength : 0);
    if (bytes > maxBytes) return fail();
    if (!blob && candidate.format !== 'gltf') return fail();

    opts?.onStatus?.({ phase: 'ready', label: `${label} ready`, candidateId: candidate.id });
    return { candidate, url, blob, bytes, format: candidate.format };
  } catch {
    return fail();
  }
}

/**
 * Try candidates in rank order until one fetches; returns the fetch result
 * or, when only the procedural fallback remains, that candidate so the
 * caller builds it locally. The user sees a result either way.
 */
export async function fetchBestAsset(
  candidates: readonly AssetCandidate[],
  opts?: FetchAssetOptions
): Promise<{ fetched: AssetFetchResult | null; fallback: AssetCandidate }> {
  const fallback = candidates.find((c) => c.source === 'procedural')
    ?? proceduralFallback(candidates[0]?.category ?? 'prop');
  for (const candidate of candidates) {
    if (candidate.source === 'procedural' || candidate.manual) continue;
    const fetched = await fetchAsset(candidate, opts);
    if (fetched) return { fetched, fallback };
  }
  opts?.onStatus?.({ phase: 'fallback', label: `Using ${fallback.label}`, candidateId: fallback.id });
  return { fetched: null, fallback };
}

// ---------------------------------------------------------------------------
// Grounding / scale normalization (pure)
// ---------------------------------------------------------------------------

export interface AssetBBox {
  min?: { x: number; y: number; z: number };
  max?: { x: number; y: number; z: number };
  size?: { x: number; y: number; z: number };
  minY?: number;
  height?: number;
}

export interface NormalizedTransform {
  scale: number;
  /** Y position to place the (scaled) asset origin at so its base sits on groundY. */
  groundOffsetY: number;
}

/**
 * Scale an asset to its target height and ground it: after applying
 * `scale`, position the origin at `groundOffsetY` and the bounding-box base
 * rests exactly on groundY (default 0). Without a usable bbox, the
 * candidate's curated scale/offset are returned unchanged.
 */
export function normalizeTransform(
  candidate: Pick<AssetCatalogEntry, 'scale' | 'groundOffsetY' | 'targetHeightM'>,
  bbox?: AssetBBox | null,
  opts?: { targetHeightM?: number; groundY?: number }
): NormalizedTransform {
  const baseScale = Number.isFinite(candidate.scale) && candidate.scale > 0 ? candidate.scale : 1;
  const baseOffset = Number.isFinite(candidate.groundOffsetY) ? candidate.groundOffsetY : 0;
  if (!bbox) return { scale: baseScale, groundOffsetY: baseOffset };

  const height = bbox.size?.y
    ?? (bbox.min && bbox.max ? bbox.max.y - bbox.min.y : undefined)
    ?? bbox.height;
  const minY = bbox.min?.y ?? bbox.minY ?? 0;
  if (typeof height !== 'number' || !Number.isFinite(height) || height <= 0 || !Number.isFinite(minY)) {
    return { scale: baseScale, groundOffsetY: baseOffset };
  }
  const target = opts?.targetHeightM ?? candidate.targetHeightM;
  const scale = typeof target === 'number' && Number.isFinite(target) && target > 0
    ? Math.min(100, Math.max(0.0001, target / height))
    : baseScale;
  const groundY = typeof opts?.groundY === 'number' && Number.isFinite(opts.groundY) ? opts.groundY : 0;
  return { scale, groundOffsetY: groundY - minY * scale + baseOffset };
}
