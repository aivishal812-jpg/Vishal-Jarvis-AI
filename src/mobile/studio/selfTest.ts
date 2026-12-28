/**
 * Self-test-before-delivery loop (pure logic; wiring lives in JarvisCanvas).
 *
 * A generated HTML game/app is not presented as "Ready" until it has been
 * run and checked: console/runtime errors, a captured frame (blank /
 * not-rendering), and FPS. A failure triggers a targeted patch-mode
 * auto-fix, the fixed build is retested on redelivery, and retries are
 * bounded (max 2 fixes). If it still fails, the verdict says so honestly
 * instead of claiming success.
 *
 * False-positive guard: a merely dark scene (dark menu, night level) must
 * NOT trigger a fix. The visual check only fails a frame that is blank
 * (near-uniform) AND near-all black (or near-all white) — or when a real
 * console/runtime error corroborates the problem. Softer signals from
 * buildSelfCheckReport (grey, low contrast, very dark) are warnings only.
 * A missing capture (no canvas, capture timeout) is "unavailable", never
 * a failure by itself.
 */
import type { PixelFrame, SelfCheckReport } from './selfCheck';

export const SELF_TEST_MAX_FIXES = 2;
/** Below this a running game is unplayable on POCO F6: fail + auto-fix. */
export const SELF_TEST_MIN_FPS = 15;

export interface SelfTestInput {
  /** Visual self-check report, or null when no frame could be captured. */
  report: SelfCheckReport | null;
  /** Console/runtime errors observed since the preview loaded. */
  errors?: readonly string[];
  /** Latest FPS sample, or null when unknown / not measurable right now. */
  fps?: number | null;
}

export interface SelfTestVerdict {
  pass: boolean;
  /** Hard failures that justify an auto-fix patch. Empty when pass. */
  reasons: string[];
  /** Soft signals worth logging, never enough to trigger a fix alone. */
  warnings: string[];
  /** Targeted patch instruction for the model; '' when pass. */
  fixPrompt: string;
}

export function evaluateSelfTest(input: SelfTestInput): SelfTestVerdict {
  const reasons: string[] = [];
  const warnings: string[] = [];

  const errors = [...new Set(
    (input.errors ?? []).map(e => (typeof e === 'string' ? e.trim() : '')).filter(Boolean),
  )].slice(0, 5);
  for (const err of errors) reasons.push(`Console/runtime error: ${err.slice(0, 300)}`);

  const analysis = input.report?.analysis ?? null;
  if (!input.report || !analysis) {
    warnings.push('Visual check unavailable (no frame captured); judged on console errors and FPS only.');
  } else if (analysis.blank && analysis.blackRatio > 0.9) {
    reasons.push(
      `Preview is blank and black (blank=${analysis.blank}, ${Math.round(analysis.blackRatio * 100)}% near-black pixels): ` +
      'nothing rendered — check JS errors before first frame, renderer size, camera framing and lights.',
    );
  } else if (analysis.blank && analysis.whiteRatio > 0.9) {
    reasons.push(
      `Preview is blank and white (blank=${analysis.blank}, ${Math.round(analysis.whiteRatio * 100)}% near-white pixels): ` +
      'page rendered but the scene is missing or fully overexposed.',
    );
  } else {
    // Dark/grey/low-contrast but visibly rendered: warn, never auto-fix.
    for (const issue of input.report.issues) {
      if (!warnings.includes(issue)) warnings.push(issue);
    }
  }

  const fps = input.fps;
  if (typeof fps === 'number' && Number.isFinite(fps)) {
    if (fps > 0 && fps < SELF_TEST_MIN_FPS) {
      reasons.push(
        `FPS is ${Math.round(fps)} (below ${SELF_TEST_MIN_FPS}): unplayable on POCO F6 — cap pixel ratio, ` +
        'shadow map size, instance counts and per-frame allocations.',
      );
    } else if (fps === 0) {
      // A static page or a throttled/hidden preview can report 0; only a
      // corroborating error/blank frame (already a reason above) fails it.
      warnings.push('FPS sample is 0: render loop may not be running, or the preview was hidden/throttled.');
    } else if (fps < 20) {
      warnings.push(`FPS is low (${Math.round(fps)}); playable but worth optimising for POCO F6.`);
    }
  }

  const pass = reasons.length === 0;
  const metrics = analysis
    ? `meanLuma=${analysis.meanLuma.toFixed(3)}, black=${Math.round(analysis.blackRatio * 100)}%, ` +
      `white=${Math.round(analysis.whiteRatio * 100)}%, colorfulness=${analysis.colorfulness.toFixed(1)}, blank=${analysis.blank}`
    : 'no frame captured';
  const fixPrompt = pass ? '' : [
    'SELF-TEST FAILED for the current preview. Apply a targeted patch that fixes only the problems below; ' +
      'preserve everything that already works and do not rewrite the whole game.',
    `Frame metrics: ${metrics}${typeof fps === 'number' && Number.isFinite(fps) ? `, fps=${Math.round(fps)}` : ''}.`,
    'Problems detected by running the preview:',
    ...reasons.map((reason, i) => `${i + 1}. ${reason}`),
    'Fix checklist: no JS errors on load, renderer sized to the viewport, camera framing the subject, ' +
      'lights + exposure sane (not a black frame), preserveDrawingBuffer:true for WebGL, ' +
      'capped instances/pixel-ratio for smooth FPS on POCO F6.',
  ].join('\n');

  return { pass, reasons, warnings, fixPrompt };
}

/**
 * A captured frame whose pixels are (near-)all fully transparent is a
 * capture artifact (WebGL canvas without preserveDrawingBuffer reads back
 * transparent-black), not proof of a black scene. Treat it as unavailable.
 */
export function isCaptureUsable(frame: PixelFrame | null | undefined): boolean {
  if (!frame || !frame.data || frame.width <= 0 || frame.height <= 0) return false;
  const total = Math.min(frame.width * frame.height, Math.floor(frame.data.length / 4));
  if (total <= 0) return false;
  const step = Math.max(1, Math.floor(total / 4000));
  let sampled = 0;
  let opaque = 0;
  for (let p = 0; p < total; p += step) {
    sampled++;
    if (frame.data[p * 4 + 3] > 10) opaque++;
  }
  return sampled > 0 && opaque / sampled > 0.05;
}

/** Stable identity for one exact build, to avoid re-fixing identical content. */
export function selfTestContentKey(title: string, content: string): string {
  let hash = 5381;
  const text = `${title}\n${content}`;
  for (let i = 0; i < text.length; i++) {
    hash = ((hash << 5) + hash + text.charCodeAt(i)) | 0;
  }
  return `${title}:${content.length}:${(hash >>> 0).toString(36)}`;
}

export type SelfTestState = 'idle' | 'testing' | 'fixing' | 'ready' | 'failed' | 'cancelled';

export interface SelfTestSample {
  report: SelfCheckReport | null;
  errors: readonly string[];
  fps: number | null;
}

export interface SelfTestHooks {
  /** Capture one sample from the running preview. */
  capture: () => Promise<SelfTestSample>;
  /**
   * Start one targeted patch fix. May resolve immediately (fix runs as a
   * background coding job and the fixed build is retested when it is
   * redelivered via begin()+runOnce()) or when the fix is applied.
   * Throwing/rejecting means the fix could not start: verdict is failed.
   */
  fix: (verdict: SelfTestVerdict, attempt: number) => void | Promise<void>;
  onState?: (state: SelfTestState, verdict: SelfTestVerdict | null, fixAttempts: number) => void;
  /** Override the fix cap for this run (e.g. 0 = test/report only). */
  maxFixes?: number;
}

/**
 * State machine: idle -> testing -> ready
 *                          |-> fixing -> (redelivery) testing -> ready
 *                          |-> failed (fix cap reached / fix unavailable)
 * cancel() invalidates any in-flight capture/fix so a closed Studio never
 * starts a fix afterwards. Fix attempts survive redelivery of the same
 * project key (begin with the same key while fixing/cancelled), which is
 * what bounds the loop across coding-job deliveries.
 */
export class SelfTestController {
  state: SelfTestState = 'idle';
  fixAttempts = 0;
  lastVerdict: SelfTestVerdict | null = null;
  key = '';
  private generation = 0;
  private notify: SelfTestHooks['onState'] | null = null;
  private readonly maxFixes: number;

  constructor(maxFixes: number = SELF_TEST_MAX_FIXES) {
    this.maxFixes = Math.max(0, Math.floor(maxFixes));
  }

  private setState(state: SelfTestState, verdict: SelfTestVerdict | null = this.lastVerdict) {
    this.state = state;
    try { this.notify?.(state, verdict, this.fixAttempts); } catch { /* HUD is best-effort */ }
  }

  /**
   * Arm for a newly opened/delivered build. Returns true when this is the
   * retest of a fix already in flight for the same project (attempt count
   * preserved); otherwise resets to a fresh cycle.
   */
  begin(key: string): boolean {
    this.generation++;
    const continuation = key === this.key && this.fixAttempts > 0 &&
      (this.state === 'fixing' || this.state === 'cancelled');
    if (!continuation) {
      this.fixAttempts = 0;
      this.lastVerdict = null;
    }
    this.key = key;
    this.state = 'idle';
    return continuation;
  }

  /** Run one test (and, on failure within the cap, start one fix). */
  async runOnce(hooks: SelfTestHooks): Promise<SelfTestVerdict | null> {
    if (this.state === 'testing') return null; // never double-test one build
    this.notify = hooks.onState ?? this.notify;
    const gen = ++this.generation;
    this.setState('testing', null);

    let sample: SelfTestSample;
    try {
      sample = await hooks.capture();
    } catch {
      sample = { report: null, errors: [], fps: null };
    }
    if (gen !== this.generation || this.state === 'cancelled') return null;

    const verdict = evaluateSelfTest(sample);
    this.lastVerdict = verdict;
    if (verdict.pass) {
      this.setState('ready', verdict);
      return verdict;
    }

    const cap = hooks.maxFixes !== undefined
      ? Math.max(0, Math.floor(hooks.maxFixes))
      : this.maxFixes;
    if (this.fixAttempts >= cap) {
      this.setState('failed', verdict);
      return verdict;
    }

    this.fixAttempts++;
    this.setState('fixing', verdict);
    try {
      await hooks.fix(verdict, this.fixAttempts);
    } catch {
      if (gen === this.generation && this.state === 'fixing') this.setState('failed', verdict);
      return verdict;
    }
    // Fix is running (or applied); the next begin()+runOnce() retests.
    if (gen !== this.generation) return null;
    return verdict;
  }

  /** Close/teardown: in-flight results are dropped, no fix starts after. */
  cancel() {
    this.generation++;
    if (this.state === 'testing' || this.state === 'fixing' || this.state === 'idle') {
      this.setState('cancelled');
    }
  }

  reset() {
    this.generation++;
    this.fixAttempts = 0;
    this.lastVerdict = null;
    this.key = '';
    this.state = 'idle';
  }
}
