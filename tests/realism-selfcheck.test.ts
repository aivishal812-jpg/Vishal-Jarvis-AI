/**
 * Unit tests for realism presets (rain/contact shadow), CC0 manifest +
 * resolver, and visual self-check pixel analysis. Run via `npm test`.
 */
import assert from 'node:assert/strict';
import * as THREE from 'three';
import { REALISM_PRESETS, WorldTaste, createContactShadow, createRain, resolveArtDirection, resolveRealismPreset } from '../src/mobile/worldTaste';
import { CC0_MANIFEST, applyHdriEnvironment, fetchCc0Cached, findCc0Asset, resolveCc0Url } from '../src/mobile/studio/realism';
import { analyzePreviewPixels, buildSelfCheckReport, capturePreviewFrame } from '../src/mobile/studio/selfCheck';

// --- Realism presets map onto existing art directions ---
assert.equal(REALISM_PRESETS.rainyStreet.artDirectionId, 'neon-rain-tokyo');
assert.equal(REALISM_PRESETS.goldenHour.artDirectionId, 'golden-hour-valley');
for (const preset of Object.values(REALISM_PRESETS)) {
  assert.equal(resolveArtDirection(preset.artDirectionId).id, preset.artDirectionId);
  assert.ok(preset.rain.count <= 1400, 'rain count within F6 cap');
  assert.ok(preset.wetness.amount >= 0 && preset.wetness.amount <= 1);
  assert.ok(findCc0Asset(preset.hdriId), `preset HDRI ${preset.hdriId} in CC0 manifest`);
}
assert.ok(REALISM_PRESETS.rainyStreet.rain.intensity > 0);
assert.ok(REALISM_PRESETS.rainyStreet.wetness.groundRoughness < REALISM_PRESETS.goldenHour.wetness.groundRoughness);
assert.equal(resolveRealismPreset('rainy-street').id, 'rainyStreet');
assert.equal(resolveRealismPreset(undefined).id, 'goldenHour');

// --- Rain + contact shadow exports work headless ---
assert.equal(typeof WorldTaste.createRain, 'function');
assert.equal(typeof WorldTaste.createContactShadow, 'function');
assert.equal(WorldTaste.REALISM_PRESETS, REALISM_PRESETS);

const rain = createRain({ count: 5000, intensity: 0.5 }); // over cap -> clamped
assert.equal(rain.count, 1400);
assert.ok(rain.mesh instanceof THREE.InstancedMesh);
const cam = new THREE.PerspectiveCamera(60, 1, 0.1, 100);
cam.position.set(40, 6, -25);
rain.update(0.016, cam);
assert.equal(rain.mesh.count, 700, 'intensity 0.5 draws half the instances');
rain.setIntensity(0);
rain.update(0.016, cam);
assert.equal(rain.mesh.count, 0);
rain.dispose();

const shadow = createContactShadow(1.6, 0.4);
assert.ok(shadow instanceof THREE.Mesh);
assert.equal(shadow.name, 'WorldTasteContactShadow');
assert.ok(Math.abs(shadow.rotation.x + Math.PI / 2) < 1e-9, 'blob shadow lies flat');
(shadow.userData.dispose as () => void)();

// --- CC0 manifest + resolver ---
assert.ok(CC0_MANIFEST.length >= 12);
for (const asset of CC0_MANIFEST) {
  assert.equal(asset.license, 'CC0', `${asset.id} must be CC0`);
  const url = resolveCc0Url(asset);
  assert.ok(url, `resolver returns URL for ${asset.id}`);
  if (asset.source === 'polyhaven') {
    assert.equal(url, `https://dl.polyhaven.org/file/ph-assets/HDRIs/hdr/1k/${asset.id}_1k.hdr`);
  } else {
    assert.equal(url, `https://ambientcg.com/get?file=${asset.id}_1K-JPG.zip`);
  }
}
assert.equal(resolveCc0Url('venice_sunset'), 'https://dl.polyhaven.org/file/ph-assets/HDRIs/hdr/1k/venice_sunset_1k.hdr');
assert.equal(resolveCc0Url('not-a-real-asset'), null);
assert.equal(resolveCc0Url('custom_slug', 'polyhaven'), 'https://dl.polyhaven.org/file/ph-assets/HDRIs/hdr/1k/custom_slug_1k.hdr');

// Cache-first fetch degrades gracefully (no Cache Storage in Node).
{
  const okFetch = async () => new Response(new Uint8Array([1, 2, 3]), { status: 200 });
  const res = await fetchCc0Cached('https://dl.polyhaven.org/x.hdr', { fetchImpl: okFetch });
  assert.ok(res && res.ok);
  const failFetch = async () => { throw new Error('offline'); };
  assert.equal(await fetchCc0Cached('https://dl.polyhaven.org/x.hdr', { fetchImpl: failFetch }), null);
  const notFound = async () => new Response('nope', { status: 404 });
  assert.equal(await fetchCc0Cached('https://dl.polyhaven.org/x.hdr', { fetchImpl: notFound }), null);
}

// applyHdriEnvironment: missing loader / failed fetch -> ok=false, no throw.
{
  const scene: { environment: unknown } = { environment: null };
  const noLoader = await applyHdriEnvironment({}, scene, {}, 'https://dl.polyhaven.org/x.hdr');
  assert.equal(noLoader.ok, false);

  class FakeLoader { parse() { return { dispose() {} }; } }
  class FakePmrem {
    fromEquirectangular() { return { texture: { fake: true }, dispose() {} }; }
    dispose() {}
  }
  const applied = await applyHdriEnvironment(
    { RGBELoader: FakeLoader as never, PMREMGenerator: FakePmrem as never },
    scene,
    {},
    'https://dl.polyhaven.org/x.hdr',
    { fetchImpl: async () => new Response(new Uint8Array([9]), { status: 200 }) }
  );
  assert.equal(applied.ok, true);
  assert.deepEqual(scene.environment, { fake: true });
  applied.dispose();
  assert.equal(scene.environment, null, 'dispose restores previous environment');
}

// --- Pixel analysis: blank / black / white / normal / grey ---
function frame(width: number, height: number, fill: (x: number, y: number) => [number, number, number]) {
  const data = new Uint8ClampedArray(width * height * 4);
  for (let y = 0; y < height; y++) {
    for (let x = 0; x < width; x++) {
      const [r, g, b] = fill(x, y);
      const i = (y * width + x) * 4;
      data[i] = r; data[i + 1] = g; data[i + 2] = b; data[i + 3] = 255;
    }
  }
  return { data, width, height };
}

const black = analyzePreviewPixels(frame(32, 32, () => [0, 0, 0]));
assert.equal(black.blank, true);
assert.equal(black.blackRatio, 1);
assert.ok(black.issues.some((i) => i.includes('blank/black')));

const white = analyzePreviewPixels(frame(32, 32, () => [255, 255, 255]));
assert.equal(white.blank, true);
assert.equal(white.whiteRatio, 1);
assert.ok(white.issues.some((i) => i.includes('blank/white')));

const normal = analyzePreviewPixels(frame(64, 64, (x, y) => [x * 4, y * 4, 200 - x * 2]));
assert.equal(normal.blank, false);
assert.ok(normal.meanLuma > 0.2 && normal.meanLuma < 0.8);
assert.ok(normal.colorfulness > 10, `colourful frame, got ${normal.colorfulness}`);
assert.equal(normal.issues.length, 0, `normal frame has no issues: ${normal.issues.join('; ')}`);

const grey = analyzePreviewPixels(frame(64, 64, (x) => { const v = 60 + x * 2; return [v, v, v]; }));
assert.equal(grey.blank, false);
assert.ok(grey.issues.some((i) => i.includes('grey')));

assert.equal(analyzePreviewPixels(null).blank, true);
assert.equal(analyzePreviewPixels({ data: [], width: 0, height: 0 }).sampledPixels, 0);

// --- Self-check report + auto-fix prompt ---
const bad = buildSelfCheckReport({
  pixels: frame(16, 16, () => [0, 0, 0]),
  fps: 8,
  errors: ['TypeError: scene is not defined'],
  sceneHealth: { ok: false, score: 40, issues: ['2 top-level object(s) deviate strongly from expected ground plane.'] },
});
assert.equal(bad.ok, false);
assert.ok(bad.issues.length >= 4);
assert.ok(bad.autoFixPrompt.includes('VISUAL SELF-CHECK FAILED'));
assert.ok(bad.autoFixPrompt.includes('TypeError'));
assert.ok(bad.autoFixPrompt.includes('ground'));

const good = buildSelfCheckReport({
  pixels: frame(64, 64, (x, y) => [x * 4, y * 4, 200 - x * 2]),
  fps: 60,
  errors: [],
  sceneHealth: { ok: true, score: 100, issues: [] },
});
assert.equal(good.ok, true);
assert.equal(good.autoFixPrompt, '');

// Capture with no iframe resolves null (never throws / hangs).
assert.equal(await capturePreviewFrame(null), null);
assert.equal(await capturePreviewFrame({ contentWindow: null }), null);

console.log('realism-selfcheck.test.ts: all checks passed');
