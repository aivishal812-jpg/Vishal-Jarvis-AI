/**
 * Self-test-before-delivery loop tests: verdict rules (incl. the dark-menu
 * false-positive guard) and the bounded fix/retest state machine.
 * Run via `npm test`.
 */
import assert from 'node:assert/strict';
import { buildSelfCheckReport, type PixelFrame } from '../src/mobile/studio/selfCheck';
import {
  SelfTestController, evaluateSelfTest, isCaptureUsable, selfTestContentKey,
  type SelfTestSample, type SelfTestState,
} from '../src/mobile/studio/selfTest';
import { t } from '../src/mobile/studio/strings';

function frame(fill: (x: number, y: number) => [number, number, number, number]): PixelFrame {
  const width = 40;
  const height = 40;
  const data = new Uint8ClampedArray(width * height * 4);
  for (let y = 0; y < height; y++) {
    for (let x = 0; x < width; x++) {
      const [r, g, b, a] = fill(x, y);
      const i = (y * width + x) * 4;
      data[i] = r; data[i + 1] = g; data[i + 2] = b; data[i + 3] = a;
    }
  }
  return { data, width, height };
}

const colorful = frame((x, y) => [(x * 6) % 256, (y * 6) % 256, ((x + y) * 3) % 256, 255]);
const blankBlack = frame(() => [0, 0, 0, 255]);
const blankWhite = frame(() => [255, 255, 255, 255]);
const flatGrey = frame(() => [90, 90, 90, 255]);
// Dark menu: near-all black background, but bright title/buttons rendered.
const darkMenu = frame((x, y) => (y > 8 && y < 14 && x > 6 && x < 34 ? [240, 200, 80, 255] : [4, 4, 8, 255]));
const transparent = frame(() => [0, 0, 0, 0]);

const report = (pixels: PixelFrame) => buildSelfCheckReport({ pixels });

// --- evaluateSelfTest: pass ---
{
  const verdict = evaluateSelfTest({ report: report(colorful), errors: [], fps: 60 });
  assert.equal(verdict.pass, true);
  assert.deepEqual(verdict.reasons, []);
  assert.equal(verdict.fixPrompt, '');
}

// --- False-positive guard: dark-but-rendered must not trigger a fix ---
{
  const analysis = report(darkMenu).analysis!;
  assert.ok(analysis.blackRatio > 0.85, 'dark menu is mostly black');
  assert.equal(analysis.blank, false, 'dark menu is not blank (UI rendered)');
  const verdict = evaluateSelfTest({ report: report(darkMenu), errors: [], fps: 60 });
  assert.equal(verdict.pass, true, 'merely dark scene passes');
  assert.ok(verdict.warnings.length > 0, 'dark scene still warns');
  // Flat non-black/white colour: blank alone is not enough to auto-fix.
  assert.equal(evaluateSelfTest({ report: report(flatGrey), errors: [], fps: 60 }).pass, true);
  // No capture + no errors: unavailable is not a failure.
  const noCapture = evaluateSelfTest({ report: null, errors: [], fps: 60 });
  assert.equal(noCapture.pass, true);
  assert.ok(noCapture.warnings.some(w => w.includes('unavailable')));
  // FPS 0 alone (hidden/throttled/static) warns, does not fail.
  assert.equal(evaluateSelfTest({ report: report(colorful), errors: [], fps: 0 }).pass, true);
}

// --- evaluateSelfTest: failures ---
{
  const black = evaluateSelfTest({ report: report(blankBlack), errors: [], fps: 60 });
  assert.equal(black.pass, false, 'blank+black fails');
  assert.ok(black.reasons[0].includes('blank and black'));
  assert.ok(black.fixPrompt.includes('SELF-TEST FAILED'));
  assert.ok(black.fixPrompt.includes('targeted patch'));

  assert.equal(evaluateSelfTest({ report: report(blankWhite), errors: [], fps: 60 }).pass, false);

  const errored = evaluateSelfTest({
    report: report(colorful), errors: ['TypeError: x is not a function'], fps: 60,
  });
  assert.equal(errored.pass, false, 'console error fails even with a good frame');
  assert.ok(errored.reasons[0].includes('TypeError'));

  const slow = evaluateSelfTest({ report: report(colorful), errors: [], fps: 9 });
  assert.equal(slow.pass, false, 'unplayable FPS fails');
  assert.ok(slow.reasons[0].includes('FPS is 9'));
}

// --- Capture usability + content identity ---
assert.equal(isCaptureUsable(colorful), true);
assert.equal(isCaptureUsable(blankBlack), true, 'opaque black is a real frame');
assert.equal(isCaptureUsable(transparent), false, 'transparent readback is an artifact');
assert.equal(isCaptureUsable(null), false);
assert.equal(selfTestContentKey('Game', '<html>a</html>'), selfTestContentKey('Game', '<html>a</html>'));
assert.notEqual(selfTestContentKey('Game', '<html>a</html>'), selfTestContentKey('Game', '<html>b</html>'));

// --- HUD strings exist in both languages ---
for (const key of ['selfTesting', 'selfFixing', 'selfReady', 'selfTestFailed'] as const) {
  assert.ok(t('en', key).length > 0 && t('bn', key).length > 0, `${key} translated`);
}

const goodSample: SelfTestSample = { report: report(colorful), errors: [], fps: 60 };
const badSample: SelfTestSample = { report: report(blankBlack), errors: ['Boom'], fps: 60 };

// --- Controller: pass first time, no fix ---
{
  const states: SelfTestState[] = [];
  const controller = new SelfTestController();
  controller.begin('Game');
  let fixes = 0;
  const verdict = await controller.runOnce({
    capture: async () => goodSample,
    fix: () => { fixes++; },
    onState: state => states.push(state),
  });
  assert.equal(verdict?.pass, true);
  assert.equal(controller.state, 'ready');
  assert.equal(fixes, 0);
  assert.deepEqual(states, ['testing', 'ready']);
}

// --- Controller: fail -> fix -> redelivery -> pass ---
{
  const states: SelfTestState[] = [];
  const controller = new SelfTestController();
  const samples = [badSample, goodSample];
  const fixPrompts: string[] = [];
  const hooks = {
    capture: async () => samples.shift()!,
    fix: (verdict: { fixPrompt: string }) => { fixPrompts.push(verdict.fixPrompt); },
    onState: (state: SelfTestState) => states.push(state),
  };
  controller.begin('Game');
  const first = await controller.runOnce(hooks);
  assert.equal(first?.pass, false);
  assert.equal(controller.state, 'fixing');
  assert.equal(controller.fixAttempts, 1);
  assert.ok(fixPrompts[0].includes('Boom'), 'fix prompt carries the real error');

  // Fixed build redelivered under the same title: continuation, retest.
  assert.equal(controller.begin('Game'), true, 'redelivery is a continuation');
  assert.equal(controller.fixAttempts, 1, 'attempt count preserved across delivery');
  const second = await controller.runOnce(hooks);
  assert.equal(second?.pass, true);
  assert.equal(controller.state, 'ready');
  assert.deepEqual(states, ['testing', 'fixing', 'testing', 'ready']);
}

// --- Controller: retry cap -> honest failure, no third fix ---
{
  const controller = new SelfTestController();
  let fixes = 0;
  const hooks = {
    capture: async () => badSample,
    fix: () => { fixes++; },
  };
  controller.begin('Game');
  await controller.runOnce(hooks);
  controller.begin('Game');
  await controller.runOnce(hooks);
  assert.equal(controller.state, 'fixing');
  controller.begin('Game');
  const verdict = await controller.runOnce(hooks);
  assert.equal(verdict?.pass, false);
  assert.equal(controller.state, 'failed', 'cap reached: honest failed, not ready');
  assert.equal(controller.fixAttempts, 2);
  assert.equal(fixes, 2, 'exactly max 2 fixes');
  assert.ok(verdict!.reasons.length > 0, 'failure reasons kept for the report');

  // A different project starts a fresh cycle.
  assert.equal(controller.begin('Other Game'), false);
  assert.equal(controller.fixAttempts, 0);
}

// --- Controller: test-only mode (maxFixes 0) reports without fixing ---
{
  const controller = new SelfTestController();
  controller.begin('Old Game');
  let fixes = 0;
  const verdict = await controller.runOnce({
    capture: async () => badSample,
    fix: () => { fixes++; },
    maxFixes: 0,
  });
  assert.equal(verdict?.pass, false);
  assert.equal(controller.state, 'failed');
  assert.equal(fixes, 0);
}

// --- Controller: fix that cannot start -> failed, not stuck fixing ---
{
  const controller = new SelfTestController();
  controller.begin('Game');
  const verdict = await controller.runOnce({
    capture: async () => badSample,
    fix: () => { throw new Error('no bridge'); },
  });
  assert.equal(verdict?.pass, false);
  assert.equal(controller.state, 'failed');
}

// --- Controller: cancel during capture drops the result, starts no fix ---
{
  const controller = new SelfTestController();
  controller.begin('Game');
  let resolveCapture!: (sample: SelfTestSample) => void;
  let fixes = 0;
  const pending = controller.runOnce({
    capture: () => new Promise<SelfTestSample>(resolve => { resolveCapture = resolve; }),
    fix: () => { fixes++; },
  });
  assert.equal(controller.state, 'testing');
  controller.cancel(); // Studio closed mid-test
  resolveCapture(badSample);
  assert.equal(await pending, null, 'cancelled run yields no verdict');
  assert.equal(controller.state, 'cancelled');
  assert.equal(fixes, 0, 'no fix after close');
}

console.log('self-test.test.ts: all assertions passed');
