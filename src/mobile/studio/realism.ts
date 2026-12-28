/**
 * CC0 realism asset kit: Poly Haven HDRIs (IBL) + ambientCG PBR sets.
 *
 * Zero budget / free only: every asset below is CC0 (public domain, no
 * attribution required). Assets are fetched at runtime (1k only — POCO F6
 * bandwidth/GPU budget) and cached cache-first in the Cache Storage API, so
 * a scene works offline after its first successful load. Nothing is bundled
 * into the APK.
 *
 * URL patterns (verified against public sources 2026-12-28; the repo had no
 * prior Poly Haven/ambientCG usage to copy):
 *   Poly Haven HDRI: https://dl.polyhaven.org/file/ph-assets/HDRIs/hdr/1k/<id>_1k.hdr
 *   ambientCG PBR:   https://ambientcg.com/get?file=<Id>_1K-JPG.zip
 * TODO-verify on device: each manifest id once over the network (a 404 must
 * fall back to the procedural WorldTaste sky / flat materials, never break
 * the scene), and whether ambientcg.com /get redirects to another host
 * (ambientcg.com itself is in the preview CSP connect-src/img-src and the
 * isTrusted3dStudioHost allowlist; a redirect target would need adding too).
 * Model/pack resolution on top of this manifest lives in assetResolver.ts.
 */

export type Cc0Source = 'polyhaven' | 'ambientcg';

export interface Cc0Asset {
  /** Source-native id: Poly Haven slug or ambientCG asset id (case-sensitive). */
  id: string;
  source: Cc0Source;
  kind: 'hdri' | 'pbr';
  license: 'CC0';
  /** What it is for, in scene terms. */
  use: string;
  /** Realism preset / art direction this pairs with, when applicable. */
  pairsWith?: string;
}

/** Curated starter kit — small on purpose; expand only with verified ids. */
export const CC0_MANIFEST: readonly Cc0Asset[] = [
  // Poly Haven HDRIs (1k .hdr via RGBELoader + PMREM)
  { id: 'venice_sunset', source: 'polyhaven', kind: 'hdri', license: 'CC0', use: 'warm golden-hour IBL + reflections', pairsWith: 'goldenHour' },
  { id: 'shanghai_bund', source: 'polyhaven', kind: 'hdri', license: 'CC0', use: 'night city skyline IBL for wet neon streets', pairsWith: 'rainyStreet' },
  { id: 'potsdamer_platz', source: 'polyhaven', kind: 'hdri', license: 'CC0', use: 'overcast city square, soft daylight IBL', pairsWith: 'rainyStreet' },
  { id: 'sunset_jhbcentral', source: 'polyhaven', kind: 'hdri', license: 'CC0', use: 'city sunset IBL', pairsWith: 'goldenHour' },
  { id: 'kloppenheim_06_puresky', source: 'polyhaven', kind: 'hdri', license: 'CC0', use: 'clean daylight sky (no foreground) IBL' },
  { id: 'kloofendal_48d_partly_cloudy_puresky', source: 'polyhaven', kind: 'hdri', license: 'CC0', use: 'partly cloudy sky IBL' },
  { id: 'satara_night', source: 'polyhaven', kind: 'hdri', license: 'CC0', use: 'night sky IBL' },
  { id: 'studio_small_09', source: 'polyhaven', kind: 'hdri', license: 'CC0', use: 'neutral studio IBL for product/character shots' },
  // ambientCG PBR sets (1K JPG zip: Color/NormalGL/Roughness/AO/Displacement)
  { id: 'Asphalt012', source: 'ambientcg', kind: 'pbr', license: 'CC0', use: 'cracked asphalt road/street ground', pairsWith: 'rainyStreet' },
  { id: 'PavingStones036', source: 'ambientcg', kind: 'pbr', license: 'CC0', use: 'paving-stone sidewalk/plaza ground', pairsWith: 'rainyStreet' },
  { id: 'Concrete034', source: 'ambientcg', kind: 'pbr', license: 'CC0', use: 'matte concrete walls/floors' },
  { id: 'Bricks059', source: 'ambientcg', kind: 'pbr', license: 'CC0', use: 'brick facade walls' },
  { id: 'Planks012', source: 'ambientcg', kind: 'pbr', license: 'CC0', use: 'weathered wood planks' },
  { id: 'WoodFloor051', source: 'ambientcg', kind: 'pbr', license: 'CC0', use: 'hardwood interior floor' },
  { id: 'MetalPlates006', source: 'ambientcg', kind: 'pbr', license: 'CC0', use: 'industrial metal plates' },
  { id: 'Grass001', source: 'ambientcg', kind: 'pbr', license: 'CC0', use: 'grass ground cover' },
  { id: 'Ground037', source: 'ambientcg', kind: 'pbr', license: 'CC0', use: 'dirt/earth ground' },
  { id: 'Fabric030', source: 'ambientcg', kind: 'pbr', license: 'CC0', use: 'woven fabric upholstery' },
];

export function findCc0Asset(id: string): Cc0Asset | null {
  return CC0_MANIFEST.find((a) => a.id === id) ?? null;
}

/**
 * Resolve a manifest asset (or bare id + source) to its 1k download URL.
 * Returns null for unknown ids so callers fall back instead of fetching junk.
 */
export function resolveCc0Url(assetOrId: Cc0Asset | string, source?: Cc0Source): string | null {
  const asset = typeof assetOrId === 'string' ? findCc0Asset(assetOrId) : assetOrId;
  if (!asset) {
    if (!source || typeof assetOrId !== 'string' || !/^[A-Za-z0-9_-]+$/.test(assetOrId)) return null;
    return source === 'polyhaven'
      ? `https://dl.polyhaven.org/file/ph-assets/HDRIs/hdr/1k/${assetOrId}_1k.hdr`
      : `https://ambientcg.com/get?file=${assetOrId}_1K-JPG.zip`;
  }
  return asset.source === 'polyhaven'
    ? `https://dl.polyhaven.org/file/ph-assets/HDRIs/hdr/1k/${asset.id}_1k.hdr`
    : `https://ambientcg.com/get?file=${asset.id}_1K-JPG.zip`;
}

export const REALISM_CACHE_NAME = 'jarvis-cc0-realism-v1';

type FetchLike = (input: string, init?: { signal?: AbortSignal }) => Promise<Response>;

/**
 * Cache-first fetch: Cache Storage hit returns immediately (offline-safe);
 * miss fetches, stores a clone, and returns. Any cache failure (WebView
 * without Cache Storage, quota, opaque response) degrades to plain fetch.
 * Returns null instead of throwing so scenes can fall back procedurally.
 */
export async function fetchCc0Cached(
  url: string,
  opts?: { cacheName?: string; fetchImpl?: FetchLike; signal?: AbortSignal }
): Promise<Response | null> {
  const doFetch: FetchLike | undefined =
    opts?.fetchImpl ?? (typeof fetch === 'function' ? (u: string, init) => fetch(u, init) : undefined);
  if (!doFetch) return null;

  let cache: Cache | null = null;
  try {
    if (typeof caches !== 'undefined') {
      cache = await caches.open(opts?.cacheName ?? REALISM_CACHE_NAME);
      const hit = await cache.match(url);
      if (hit) return hit;
    }
  } catch {
    cache = null;
  }

  let response: Response;
  try {
    response = await doFetch(url, opts?.signal ? { signal: opts.signal } : undefined);
  } catch {
    return null;
  }
  if (!response.ok) return null;

  if (cache) {
    try {
      await cache.put(url, response.clone());
    } catch {
      // Quota / opaque: serving the response matters, caching is best-effort.
    }
  }
  return response;
}

/** Minimal structural view of the bundled THREE namespace (canvas-three.js). */
export interface ThreeLike {
  RGBELoader?: new () => {
    load: (
      url: string,
      onLoad: (texture: unknown) => void,
      onProgress?: unknown,
      onError?: (err: unknown) => void
    ) => void;
    parse?: (buffer: ArrayBuffer) => unknown;
  };
  PMREMGenerator?: new (renderer: unknown) => {
    fromEquirectangular: (texture: unknown) => { texture: unknown; dispose?: () => void };
    dispose?: () => void;
  };
  EquirectangularReflectionMapping?: unknown;
}

export interface HdriApplyResult {
  ok: boolean;
  reason?: string;
  dispose: () => void;
}

/**
 * Load a 1k .hdr (cache-first) and install it as scene.environment via PMREM
 * IBL. Does not touch scene.background — the WorldTaste sky dome stays the
 * visible sky unless the caller opts in. Never throws: on any failure the
 * existing procedural environment is left untouched and ok=false.
 *
 * `three` is the bundled namespace object (window.THREE in previews, which
 * already carries RGBELoader from scripts/export-mobile-personality.ts).
 */
export async function applyHdriEnvironment(
  three: ThreeLike,
  scene: { environment: unknown; environmentIntensity?: number },
  renderer: unknown,
  url: string,
  opts?: { intensity?: number; fetchImpl?: FetchLike }
): Promise<HdriApplyResult> {
  const noop = () => undefined;
  if (!three?.RGBELoader || !three?.PMREMGenerator) {
    return { ok: false, reason: 'RGBELoader/PMREMGenerator not on THREE namespace', dispose: noop };
  }
  if (!scene || !renderer) return { ok: false, reason: 'scene/renderer missing', dispose: noop };

  const response = await fetchCc0Cached(url, { fetchImpl: opts?.fetchImpl });
  if (!response) return { ok: false, reason: `HDRI fetch failed: ${url}`, dispose: noop };

  let texture: { mapping?: unknown; dispose?: () => void };
  try {
    const buffer = await response.arrayBuffer();
    const loader = new three.RGBELoader();
    if (typeof loader.parse !== 'function') {
      return { ok: false, reason: 'RGBELoader.parse unavailable', dispose: noop };
    }
    texture = loader.parse(buffer) as typeof texture;
  } catch (err) {
    return { ok: false, reason: `HDRI parse failed: ${String(err)}`, dispose: noop };
  }
  if (three.EquirectangularReflectionMapping !== undefined) {
    texture.mapping = three.EquirectangularReflectionMapping;
  }

  try {
    const pmrem = new three.PMREMGenerator(renderer);
    const target = pmrem.fromEquirectangular(texture);
    const previous = scene.environment as { dispose?: () => void } | null;
    scene.environment = target.texture;
    if (typeof opts?.intensity === 'number' && 'environmentIntensity' in scene) {
      scene.environmentIntensity = opts.intensity;
    }
    pmrem.dispose?.();
    texture.dispose?.();
    return {
      ok: true,
      dispose: () => {
        if (scene.environment === target.texture) scene.environment = previous ?? null;
        target.dispose?.();
      },
    };
  } catch (err) {
    texture.dispose?.();
    return { ok: false, reason: `PMREM failed: ${String(err)}`, dispose: noop };
  }
}
