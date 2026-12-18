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
  nextQualityTier,
  LIVE_ORB_TIERS,
  cameraFrameSize,
  type Spring,
} from '../src/mobile/LiveOrb';

// ---- state mapping (faithful to the reference video) --------------------
{
  const listening = liveOrbTarget('listening', 400, 800);
  assert.equal(listening.status, 'Say something...');
  assert.equal(listening.ring, 0);
  assert.equal(listening.warm, 1);
  assert.ok(listening.radius >= 0.31 && listening.radius <= 0.34, 'listening sphere ~65% width');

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
  for (const tier of LIVE_ORB_TIERS) assert.ok(tier.dpr <= 2, 'DPR capped at 2');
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

console.log('Live orb state/spring/transcript/particle/quality/camera tests passed.');
