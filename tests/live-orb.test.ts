/**
 * Voice Live particle-orb screen: state->visual mapping, delta-time
 * springs (60Hz vs 120Hz equivalence), transcript word buffering,
 * particle generation, and adaptive quality tiers.
 */
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import {
  liveOrbTarget,
  springStep,
  buildParticles,
  WordRevealBuffer,
  karaokeRevealCount,
  nextQualityTier,
  LIVE_ORB_TIERS,
  cameraFrameSize,
  projectToClip,
  clampOrbGeometry,
  CAMERA_LADDER,
  pickCameraRung,
  cameraQualityLabel,
  type Spring,
} from '../src/mobile/LiveOrb';

// ---- state mapping (faithful to the reference video) --------------------
{
  const listening = liveOrbTarget('listening', 400, 800);
  assert.equal(listening.status, 'Say something...');
  assert.equal(listening.ring, 0);
  assert.equal(listening.warm, 1);
  assert.ok(listening.radius >= 0.27 && listening.radius <= 0.31, 'listening sphere ~58% width (reference)');

  const speaking = liveOrbTarget('speaking', 400, 800);
  assert.equal(speaking.warm, 0, 'speaking is cool teal-grey');
  assert.ok(speaking.radius <= 0.1, 'speaking sphere small');
  assert.ok(Math.abs(speaking.centerY * 800 - (800 - 64)) < 1, 'speaking orb sits between bottom buttons');

  const thinking = liveOrbTarget('thinking', 400, 800);
  assert.equal(thinking.ring, 1, 'thinking collapses to a ring');
  assert.equal(thinking.status, 'Thinking...');

  const connecting = liveOrbTarget('connecting', 400, 800);
  assert.equal(connecting.ring, 1);
  assert.equal(connecting.status, 'Connecting');
  assert.ok(connecting.alpha < 1, 'connecting ring is faint');

  // Home idle is the same large amber sphere as listening (one stage).
  const idle = liveOrbTarget('idle', 400, 800);
  assert.equal(idle.status, 'Say something...');
  assert.equal(idle.ring, 0);
  assert.equal(idle.warm, 1);
  assert.equal(idle.radius, listening.radius);
  assert.equal(idle.centerY, listening.centerY);

  assert.equal(liveOrbTarget('reconnecting', 400, 800).status, 'Reconnecting...');
  assert.equal(liveOrbTarget('error', 400, 800).ring, 1);
}

// ---- springs: frame-rate independence -----------------------------------
function runSpring(fps: number, seconds: number): Spring {
  const spring: Spring = { value: 0.16, velocity: 0 };
  const dt = 1 / fps;
  for (let t = 0; t < seconds; t += dt) springStep(spring, 0.325, dt, 42, 11.5);
  return spring;
}
{
  const at60 = runSpring(60, 1.2);
  const at120 = runSpring(120, 1.2);
  const at30 = runSpring(30, 1.2);
  assert.ok(Math.abs(at60.value - 0.325) < 0.005, 'spring settles on target');
  assert.ok(Math.abs(at60.value - at120.value) < 0.004, `60Hz vs 120Hz agree (${at60.value} vs ${at120.value})`);
  assert.ok(Math.abs(at30.value - at120.value) < 0.01, '30Hz still close');
  // No wild overshoot beyond a gentle spring settle.
  const spring: Spring = { value: 0, velocity: 0 };
  let peak = 0;
  for (let i = 0; i < 240; i++) {
    springStep(spring, 1, 1 / 120, 42, 11.5);
    peak = Math.max(peak, spring.value);
  }
  assert.ok(peak < 1.12, `overshoot bounded (${peak})`);
  assert.ok(Math.abs(spring.value - 1) < 0.01);
}

// ---- transcript word buffer ---------------------------------------------
{
  const buf = new WordRevealBuffer();
  assert.deepEqual(buf.push('Hello wor'), ['Hello']);
  assert.deepEqual(buf.push('ld, how are'), ['world,', 'how']);
  assert.deepEqual(buf.flush(), ['are']);
  assert.deepEqual(buf.flush(), []);

  // Bengali combining marks stay attached to their word.
  const bn = new WordRevealBuffer();
  assert.deepEqual(bn.push('আমি ভালো আছি। তুমি'), ['আমি', 'ভালো', 'আছি।']);
  assert.deepEqual(bn.flush(), ['তুমি']);
  bn.push('partial');
  bn.reset();
  assert.deepEqual(bn.flush(), []);
}

// ---- particles -----------------------------------------------------------
{
  const particles = buildParticles(900);
  assert.equal(particles.length, 900 * 5);
  for (let i = 0; i < 900; i++) {
    const o = i * 5;
    const len = Math.hypot(particles[o], particles[o + 1], particles[o + 2]);
    assert.ok(Math.abs(len - 1) < 0.001, 'unit sphere direction');
    assert.ok(particles[o + 3] >= 0 && particles[o + 3] < 1, 'seed in [0,1)');
  }
  // Deterministic across builds.
  assert.deepEqual(buildParticles(10), buildParticles(10));
}

// ---- adaptive quality -----------------------------------------------------
{
  assert.equal(nextQualityTier(0, 25), 1, 'slow frames drop a tier');
  assert.equal(nextQualityTier(1, 25), 2);
  assert.equal(nextQualityTier(LIVE_ORB_TIERS.length - 1, 40), LIVE_ORB_TIERS.length - 1, 'bottom tier sticks');
  assert.equal(nextQualityTier(2, 7), 1, 'clear headroom climbs back');
  assert.equal(nextQualityTier(0, 7), 0, 'top tier sticks');
  assert.equal(nextQualityTier(1, 14), 1, 'mid frame time holds tier (no oscillation)');
  for (const tier of LIVE_ORB_TIERS) { assert.ok(tier.dpr <= 1.5, 'DPR capped at 1.5'); assert.ok(tier.particles <= 5000, 'particle budget capped'); }
}

// ---- live camera frame sizing ---------------------------------------------
{
  assert.deepEqual(cameraFrameSize(1920, 1080), { width: 768, height: 432 });
  assert.deepEqual(cameraFrameSize(720, 1280), { width: 432, height: 768 });
  assert.deepEqual(cameraFrameSize(640, 480), { width: 640, height: 480 }, 'small frames untouched');
  assert.deepEqual(cameraFrameSize(0, 0), { width: 1, height: 1 }, 'degenerate input safe');
}

// ---- X button hit-area regression ------------------------------------------
// The invisible composer during Live must not intercept taps meant for X:
// .composer-bar re-enables pointer-events, so the live-active rule has to
// kill hit-testing on the whole composer subtree.
{
  const css = readFileSync(new URL('../src/mobile/mobile.css', import.meta.url), 'utf8');
  assert.match(css, /\[data-live-active="true"\] \.composer-dock,\s*\n:root\[data-live-active="true"\] \.composer-dock \*/,
    'live-active composer subtree pointer-events kill-switch present');
  assert.match(css, /\.live-orb-camera\{right:100px\}/, 'camera button beside mic, no overlap');
  assert.match(css, /\.live-orb-close\{left:28px\}/, 'X stays bottom-left');
}


// ---- roundness: projection + ring coverage (v2.2.0 rebuild) ---------------
// A circle of radius r CSS px must map to equal screen-pixel extents on
// both axes at any viewport aspect: clip extent * viewport/2 == r.
{
  for (const [w, h] of [[400, 800], [360, 740], [800, 400], [1080, 2400]] as const) {
    const r = 0.29 * w;
    const [cx0, cy0] = projectToClip(w / 2, h * 0.44, w, h);
    const [cx1] = projectToClip(w / 2 + r, h * 0.44, w, h);
    const [, cy1] = projectToClip(w / 2, h * 0.44 + r, w, h);
    const xPx = Math.abs(cx1 - cx0) * (w / 2);
    const yPx = Math.abs(cy1 - cy0) * (h / 2);
    assert.ok(Math.abs(xPx - r) < 0.001 && Math.abs(yPx - r) < 0.001,
      `sphere round at ${w}x${h}: x=${xPx} y=${yPx} r=${r}`);
  }
  // Ring angles: every tier prefix covers the FULL circle (no crescent).
  const all = buildParticles(LIVE_ORB_TIERS[0].particles);
  for (const tier of LIVE_ORB_TIERS) {
    const buckets = new Array(36).fill(0);
    for (let i = 0; i < tier.particles; i++) {
      const angle = all[i * 5 + 4];
      buckets[Math.floor(angle / (Math.PI * 2) * 36) % 36] += 1;
    }
    assert.ok(buckets.every(b => b > 0), `ring full circle at ${tier.particles} particles`);
  }
  // Clamp keeps the whole sphere on stage.
  const c = clampOrbGeometry(200, 40, 130, 400, 800, 12);
  assert.ok(c.centerY - c.radiusPx >= 12 - 0.001, 'top never clipped');
}

// ---- tier prefix = whole sphere, never a horizontal slice (v2.2.1) -------
// Regression: Fibonacci y is monotonic in index; drawing a reduced tier
// prefix of the unshuffled buffer cut the orb flat (top half missing on
// device). Every tier prefix must span the full y range, mean ~0.
{
  const all = buildParticles(LIVE_ORB_TIERS[0].particles);
  for (const tier of LIVE_ORB_TIERS) {
    let minY = 1, maxY = -1, sumY = 0;
    const octants = new Array(8).fill(0);
    for (let i = 0; i < tier.particles; i++) {
      const x = all[i * 5], y = all[i * 5 + 1], z = all[i * 5 + 2];
      minY = Math.min(minY, y); maxY = Math.max(maxY, y); sumY += y;
      octants[(x >= 0 ? 1 : 0) + (y >= 0 ? 2 : 0) + (z >= 0 ? 4 : 0)] += 1;
    }
    assert.ok(minY < -0.9 && maxY > 0.9, `tier ${tier.particles} spans full sphere y [${minY}, ${maxY}]`);
    assert.ok(Math.abs(sumY / tier.particles) < 0.05, `tier ${tier.particles} y mean ~0`);
    assert.ok(octants.every(n => n > tier.particles / 16), `tier ${tier.particles} all octants covered`);
  }
  // Simulate his viewport: idle sphere clip bounds inside canvas, full height.
  const [w, h] = [412, 915];
  const t = liveOrbTarget('idle', w, h);
  const r = t.radius * w;
  assert.ok(t.centerY * h - r > 0 && t.centerY * h + r < h, 'idle sphere fully on stage');
}

// ---- camera capability ladder: each phone at its maximum -----------------
{
  assert.equal(CAMERA_LADDER[pickCameraRung({ maxWidth: 3840, maxHeight: 2160, maxFrameRate: 60 })].label, '4K');
  assert.equal(pickCameraRung({ maxWidth: 3840, maxHeight: 2160, maxFrameRate: 60 }), 0, '4K60 phone -> top rung');
  assert.equal(pickCameraRung({ maxWidth: 3840, maxHeight: 2160, maxFrameRate: 30 }), 1, '4K30 phone -> 4K30');
  assert.equal(pickCameraRung({ maxWidth: 1920, maxHeight: 1080, maxFrameRate: 60 }), 3, '1080p60 phone -> 1080p60');
  assert.equal(pickCameraRung({ maxWidth: 1280, maxHeight: 720, maxFrameRate: 30 }), 5, '720p phone -> 720p');
  assert.equal(pickCameraRung(null), 0, 'unknown caps -> try maximum first');
  assert.equal(cameraQualityLabel(3840, 2160, 60), '4K \u00b7 60fps');
  assert.equal(cameraQualityLabel(1080, 1920, 59.94), '1080p \u00b7 60fps');
  assert.equal(cameraFrameSize(3840, 2160, 1024).width, 1024, 'AI frame downscaled from 4K stream');
}


// ---- karaoke transcript pacing (words appear as spoken) ------------------
{
  const chars = [5, 5, 5, 5]; // 4 equal words
  // Nothing before audio starts; half the words at half the audio.
  assert.equal(karaokeRevealCount(chars, 0, { position: 0, duration: 4, complete: false, active: true }, 0), 0);
  assert.equal(karaokeRevealCount(chars, 0, { position: 2, duration: 4, complete: false, active: true }, 0), 2);
  // Last line visible while tail still sounding (complete + <=150ms left).
  assert.equal(karaokeRevealCount(chars, 2, { position: 3.9, duration: 4, complete: true, active: true }, 0), 4);
  // Never goes backwards when more words arrive mid-turn.
  assert.equal(karaokeRevealCount([5,5,5,5,5,5], 3, { position: 1, duration: 6, complete: false, active: true }, 0), 3);
  // Native-TTS fallback paces by elapsed time (~14 chars/sec).
  assert.equal(karaokeRevealCount(chars, 0, null, 0.8), 2);
}

console.log('Live orb state/spring/transcript/particle/quality/camera tests passed.');
