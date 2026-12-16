/**
 * Unit tests for WorldTaste 3D art-direction, terrain heightfield, instanced foliage,
 * animated water, camera director, and scene health diagnostics. Run via `npm test`.
 */
import assert from 'node:assert/strict';
import * as THREE from 'three';
import {
  ART_DIRECTIONS,
  WorldTaste,
  applyArtDirection,
  createCameraDirector,
  createFoliage,
  createSkyDome,
  createTerrain,
  createWater,
  declareWorld,
  normalizeDials,
  resolveArtDirection,
  validateSceneHealth,
} from '../src/mobile/worldTaste';

// 1. All 20 curated Art Directions must have unique IDs and valid ranges
assert.equal(ART_DIRECTIONS.length, 20, 'Must expose 20 curated art directions');
const ids = new Set<string>();
for (const preset of ART_DIRECTIONS) {
  assert.ok(preset.id.length > 2 && !ids.has(preset.id), `Duplicate or blank id: ${preset.id}`);
  ids.add(preset.id);
  assert.ok(preset.sunElevationDeg >= 1 && preset.sunElevationDeg <= 89);
  assert.ok(preset.exposure > 0.5 && preset.exposure < 2.0);
  assert.ok(preset.fogDensity >= 0);
  assert.equal(typeof preset.palette.skyZenith, 'number');
  assert.equal(typeof preset.palette.terrainMid, 'number');
  assert.equal(typeof preset.palette.waterDeep, 'number');
}

// 2. Resolver & fuzzy matching
assert.equal(resolveArtDirection('neon-rain-tokyo').id, 'neon-rain-tokyo');
assert.equal(resolveArtDirection('Alpine Dawn').id, 'alpine-dawn');
assert.equal(resolveArtDirection('unknown-xyz').id, 'golden-hour-valley');

// 3. Dials normalization & mobile budget clamping
const lowDials = normalizeDials({ realism: -5, density: 0, life: 99 });
assert.equal(lowDials.realism, 1);
assert.equal(lowDials.density, 1);
assert.equal(lowDials.life, 10);
const highDials = normalizeDials({ realism: 10, density: 10, life: 10 });
assert.ok(highDials.shadowMapSize >= lowDials.shadowMapSize);
assert.ok(highDials.grassCount > lowDials.grassCount);

// 4. World declaration
const decl = declareWorld({ preset: 'mojave-canyon', realism: 8, density: 7, life: 5, worldSize: 300 });
assert.equal(decl.preset.id, 'mojave-canyon');
assert.equal(decl.worldSize, 300);
assert.ok(decl.summary.includes('Mojave Red Canyon'));

// 5. Sky dome + Art Direction setup (headless Node-safe without WebGLRenderer)
const scene = new THREE.Scene();
const emptyHealth = validateSceneHealth(scene);
assert.equal(emptyHealth.ok, false, 'Empty scene with 0 lights/meshes should fail health check');
assert.ok(emptyHealth.issues.length >= 2);

const sky = createSkyDome('arctic-aurora', { radius: 400 });
assert.ok(sky.mesh.name.includes('arctic-aurora'));
sky.dispose();

const env = applyArtDirection(scene, null, 'golden-hour-valley', { realism: 7, density: 6, life: 6 });
assert.ok(scene.fog instanceof THREE.FogExp2);
assert.ok(env.sunLight.castShadow);
assert.ok(env.sunDirection.length() > 0.99);

// 6. Contoured terrain with heightAt, normalAt, flat hub & road corridor
const terrain = createTerrain({
  size: 160,
  segments: 48,
  maxHeight: 16,
  flatRadius: 10,
  preset: env.preset,
});
scene.add(terrain.mesh);
assert.equal(Math.abs(terrain.heightAt(0, 0)), 0, 'Center flat hub should sit cleanly at y=0');
const normal = terrain.normalAt(24, -18);
assert.ok(Math.abs(normal.length() - 1) < 1e-4, 'Terrain normal must be unit length');
assert.ok(terrain.geometry.getAttribute('color') !== undefined, 'Terrain must use biome vertex colors');

const roadTerrain = createTerrain({
  size: 180,
  segments: 48,
  maxHeight: 18,
  roadCorridorHalfWidth: 8,
  preset: 'mojave-canyon',
});
assert.equal(Math.abs(roadTerrain.heightAt(0, 55)), 0, 'Road corridor centerline must stay flat');
assert.equal(Math.abs(roadTerrain.heightAt(6.5, -40)), 0, 'Road corridor shoulders inside half-width stay flat');
roadTerrain.dispose();

// 7. Animated water & GPU-instanced foliage placement outside excluded zones
const water = createWater({ size: 160, level: -1.5, preset: env.preset, dials: env.dials });
scene.add(water.mesh);
water.update(1.25);
assert.ok(Math.abs(water.mesh.position.y - (-1.5)) < 0.1);

const foliage = createFoliage(terrain.heightAt, {
  areaSize: 140,
  waterLevel: -1.5,
  clearRadius: 10,
  preset: env.preset,
  dials: env.dials,
});
scene.add(foliage.group);
assert.ok(foliage.counts.grass > 0, 'Grass instances must be populated');
assert.ok(foliage.counts.trees > 0, 'Tree instances must be populated');
assert.ok(foliage.counts.rocks > 0, 'Rock instances must be populated');
foliage.update(0.8);

// 8. Camera director with terrain clearance safety
const cam = new THREE.PerspectiveCamera(60, 16 / 9, 0.1, 1000);
cam.position.set(18, -50, 18); // intentionally below ground
const director = createCameraDirector(cam, { heightAt: terrain.heightAt, minClearance: 1.5 });
director.orbit(2.0, 20, 6);
director.step(0.016);
assert.ok(cam.position.y >= terrain.heightAt(cam.position.x, cam.position.z) + 1.49);

// 9. Healthy composed scene passes validation
const goodHealth = validateSceneHealth(scene, null, cam, 0);
assert.equal(goodHealth.ok, true, `Expected healthy scene, got issues: ${goodHealth.issues.join('; ')}`);
assert.ok(goodHealth.score >= 95, `Expected high scene health score, got ${goodHealth.score}`);
assert.ok(goodHealth.metrics.lights >= 3);
assert.ok(goodHealth.metrics.instancedMeshes >= 4);

// Cleanup
foliage.dispose();
water.dispose();
terrain.dispose();
env.dispose();
assert.equal(typeof WorldTaste.applyArtDirection, 'function');
console.log('world-taste.test.ts: all checks passed');
