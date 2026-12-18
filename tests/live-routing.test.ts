import assert from 'node:assert/strict';
import {
  cameraContextNote,
  isScreenReadToolCall,
  liveToolsForCamera,
  screenReadGuard,
  visualRoutingInstruction,
} from '../src/mobile/liveRouting';
import { LIVE_TOOLS } from '../src/mobile/actions';
import { clampOrbGeometry, liveOrbTarget, nextQualityTier } from '../src/mobile/LiveOrb';

// --- screen-read detection ---
assert.equal(isScreenReadToolCall('mobile_action', { action: 'read_screen' }), true);
assert.equal(isScreenReadToolCall('mobile_action', { action: 'read_screen', url: 'https://example.com' }), false, 'webpage read is not screen read');
assert.equal(isScreenReadToolCall('mobile_action', { action: 'screen_action', operation: 'inspect' }), true);
assert.equal(isScreenReadToolCall('mobile_action', { action: 'screen_action' }), true, 'inspect is the default');
assert.equal(isScreenReadToolCall('mobile_action', { action: 'screen_action', operation: 'tap' }), false);
assert.equal(isScreenReadToolCall('mobile_action', { action: 'open_app', app: 'youtube' }), false);
assert.equal(isScreenReadToolCall('remember_fact', { fact: 'x' }), false);

// --- guard: camera on redirects, camera off allows ---
const redirect = screenReadGuard(true, 'mobile_action', { action: 'read_screen' });
assert.ok(redirect, 'camera on + read_screen must be redirected');
assert.equal(redirect?.status, 'camera_mode');
assert.match(String(redirect?.message), /video frames/);
assert.match(String(redirect?.message), /do not mention accessibility/i);
assert.ok(screenReadGuard(true, 'mobile_action', { action: 'screen_action', operation: 'inspect' }));
assert.equal(screenReadGuard(false, 'mobile_action', { action: 'read_screen' }), null, 'camera off: screen read allowed');
assert.equal(screenReadGuard(true, 'mobile_action', { action: 'open_app', app: 'youtube' }), null, 'other actions unaffected');
assert.equal(screenReadGuard(true, 'mobile_action', { action: 'read_screen', url: 'https://example.com' }), null);

// --- instruction builder ---
const on = visualRoutingInstruction(true);
assert.match(on, /LIVE CAMERA/);
assert.match(on, /NEVER call read_screen/);
assert.match(on, /camera is ON right now/);
const off = visualRoutingInstruction(false);
assert.match(off, /camera is currently OFF/);
assert.match(off, /explicitly asks about the phone screen/);
assert.match(cameraContextNote(true), /LIVE CAMERA ON/);
assert.match(cameraContextNote(true), /Do not call read_screen/);
assert.match(cameraContextNote(false), /camera OFF/);
assert.match(cameraContextNote(false), /read_screen/);

// --- tool declarations: screen actions removed only in camera mode ---
const camTools = liveToolsForCamera(true, LIVE_TOOLS);
const camEnum = (camTools[0] as any).parameters.properties.action.enum as string[];
assert.ok(!camEnum.includes('read_screen'), 'read_screen omitted in camera mode');
assert.ok(!camEnum.includes('screen_action'), 'screen_action omitted in camera mode');
assert.ok(camEnum.includes('open_app'), 'other actions remain');
const plainTools = liveToolsForCamera(false, LIVE_TOOLS);
const plainEnum = (plainTools[0] as any).parameters.properties.action.enum as string[];
assert.ok(plainEnum.includes('read_screen') && plainEnum.includes('screen_action'));
// Original declarations untouched (reconnect with camera off must restore them).
const origEnum = (LIVE_TOOLS[0] as any).parameters.properties.action.enum as string[];
assert.ok(origEnum.includes('read_screen'), 'source tools not mutated');

// --- orb clamp: top never cut off ---
for (const [w, h] of [[390, 844], [390, 420], [844, 390], [320, 480], [412, 300]] as const) {
  const g = clampOrbGeometry(w / 2, h * 0.2, w * 0.4, w, h, 12);
  assert.ok(g.centerY - g.radiusPx >= 11.9, `top inside ${w}x${h}: ${g.centerY - g.radiusPx}`);
  assert.ok(g.centerY + g.radiusPx <= h - 11.9, `bottom inside ${w}x${h}`);
  assert.ok(g.centerX - g.radiusPx >= 11.9 && g.centerX + g.radiusPx <= w - 11.9, `sides inside ${w}x${h}`);
}
const drifted = clampOrbGeometry(-50, -80, 120, 390, 844, 12);
assert.ok(drifted.centerX >= 132 && drifted.centerY >= 132, 'drifted centre pulled back on stage');
// Short screen: listening radius shrinks to fit height.
assert.ok(liveOrbTarget('listening', 390, 420).radius * 390 <= 420 * 0.38 + 0.01, 'radius capped by height');
assert.equal(liveOrbTarget('listening', 390, 844).radius, 0.325, 'tall screen keeps reference radius');

// --- refresh-aware tiers ---
assert.equal(nextQualityTier(0, 25), 1, 'slow frames drop a tier (60Hz default)');
assert.equal(nextQualityTier(1, 14), 1, 'mid frame time holds tier');
assert.equal(nextQualityTier(2, 7), 1, 'clear headroom climbs at 60Hz');
// 120Hz panel: 12ms intervals mean dropped frames -> shed load.
assert.equal(nextQualityTier(0, 12, 1000 / 120), 1, '120Hz budget enforced');
assert.equal(nextQualityTier(1, 8.3, 1000 / 120), 1, 'on-budget 120Hz holds');
assert.equal(nextQualityTier(1, 4.5, 1000 / 120), 0, 'deep headroom climbs at 120Hz');

console.log('live-routing tests passed');
