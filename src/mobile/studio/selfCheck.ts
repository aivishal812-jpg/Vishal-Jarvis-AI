/**
 * Visual self-check basics: analyse a captured preview frame, detect the
 * classic broken-scene signatures (blank / black / washed-out / grey), and
 * turn pixels + fps + console errors + scene health into an auto-fix prompt
 * the model can act on without the user describing the screenshot.
 *
 * Pure functions only (unit-testable outside the WebView); the one impure
 * piece, capturePreviewFrame, talks to the preview iframe via postMessage.
 *
 * Wiring needed (other files, not here): the preview shim injected into
 * generated HTML must listen for {type:'jarvis-preview-capture', id} and
 * reply {type:'jarvis-preview-capture-result', id, width, height,
 * data: number[]|Uint8ClampedArray} by drawing its canvas (WebGL canvas
 * needs preserveDrawingBuffer or a same-frame toDataURL/readPixels) or
 * html2canvas-style DOM snapshot into a small (<=160px wide) ImageData.
 */

export interface PixelFrame {
  data: Uint8ClampedArray | Uint8Array | number[];
  width: number;
  height: number;
}

export interface PreviewPixelAnalysis {
  /** True when the frame is (near-)uniform: nothing visibly rendered. */
  blank: boolean;
  /** Fraction of sampled pixels that are near-black (luma < 12/255). */
  blackRatio: number;
  /** Fraction of sampled pixels that are near-white (luma > 243/255). */
  whiteRatio: number;
  /** Mean luma 0..1. */
  meanLuma: number;
  /** Luma standard deviation 0..1; near 0 = flat/blank frame. */
  lumaStdDev: number;
  /** Hasler & Süsstrunk colorfulness, roughly 0 (grey) .. ~100 (vivid). */
  colorfulness: number;
  sampledPixels: number;
  issues: string[];
}

/**
 * Analyse RGBA pixels (alpha ignored). Samples at most ~20k pixels so it is
 * cheap on POCO F6 even for full-res captures.
 */
export function analyzePreviewPixels(frame: PixelFrame | null | undefined): PreviewPixelAnalysis {
  const empty: PreviewPixelAnalysis = {
    blank: true,
    blackRatio: 0,
    whiteRatio: 0,
    meanLuma: 0,
    lumaStdDev: 0,
    colorfulness: 0,
    sampledPixels: 0,
    issues: ['No preview frame captured (empty pixels).'],
  };
  if (!frame || !frame.data || frame.width <= 0 || frame.height <= 0) return empty;
  const totalPixels = Math.min(frame.width * frame.height, Math.floor(frame.data.length / 4));
  if (totalPixels <= 0) return empty;

  const step = Math.max(1, Math.floor(totalPixels / 20000));
  let sampled = 0;
  let black = 0;
  let white = 0;
  let lumaSum = 0;
  let lumaSqSum = 0;
  // Colorfulness accumulators (rg = R-G, yb = 0.5(R+G)-B).
  let rgSum = 0;
  let ybSum = 0;
  let rgSqSum = 0;
  let ybSqSum = 0;

  for (let p = 0; p < totalPixels; p += step) {
    const i = p * 4;
    const r = frame.data[i];
    const g = frame.data[i + 1];
    const b = frame.data[i + 2];
    const luma = (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255;
    lumaSum += luma;
    lumaSqSum += luma * luma;
    if (luma < 12 / 255) black++;
    if (luma > 243 / 255) white++;
    const rg = r - g;
    const yb = 0.5 * (r + g) - b;
    rgSum += rg;
    ybSum += yb;
    rgSqSum += rg * rg;
    ybSqSum += yb * yb;
    sampled++;
  }
  if (sampled === 0) return empty;

  const meanLuma = lumaSum / sampled;
  const variance = Math.max(0, lumaSqSum / sampled - meanLuma * meanLuma);
  const lumaStdDev = Math.sqrt(variance);
  const blackRatio = black / sampled;
  const whiteRatio = white / sampled;

  const rgMean = rgSum / sampled;
  const ybMean = ybSum / sampled;
  const rgStd = Math.sqrt(Math.max(0, rgSqSum / sampled - rgMean * rgMean));
  const ybStd = Math.sqrt(Math.max(0, ybSqSum / sampled - ybMean * ybMean));
  const colorfulness =
    Math.sqrt(rgStd * rgStd + ybStd * ybStd) + 0.3 * Math.sqrt(rgMean * rgMean + ybMean * ybMean);

  const blank = lumaStdDev < 0.01 && colorfulness < 4;
  const issues: string[] = [];
  if (blank) {
    issues.push(
      blackRatio > 0.9
        ? 'Preview is blank/black: nothing rendered (check JS errors, lights, camera position, renderer size).'
        : whiteRatio > 0.9
          ? 'Preview is blank/white: page rendered but scene is missing or overexposed.'
          : 'Preview is a flat uniform colour: scene content is missing or camera faces empty background.'
    );
  } else {
    if (blackRatio > 0.85) issues.push('Preview is mostly black (>85% near-black pixels): add lights / raise exposure.');
    if (whiteRatio > 0.85) issues.push('Preview is mostly white (>85% near-white pixels): exposure too high or background only.');
    if (meanLuma < 0.06) issues.push(`Preview is very dark (mean luma ${meanLuma.toFixed(3)}).`);
    if (meanLuma > 0.94) issues.push(`Preview is blown out (mean luma ${meanLuma.toFixed(3)}).`);
    if (colorfulness < 6) issues.push('Preview looks grey/desaturated: check material colours, fog and tone mapping.');
    if (lumaStdDev < 0.03) issues.push('Preview has almost no contrast/detail (low luma variance): subject may be missing or off-camera.');
  }

  return { blank, blackRatio, whiteRatio, meanLuma, lumaStdDev, colorfulness, sampledPixels: sampled, issues };
}

export const PREVIEW_CAPTURE_REQUEST = 'jarvis-preview-capture';
export const PREVIEW_CAPTURE_RESULT = 'jarvis-preview-capture-result';

interface CaptureReply {
  type?: string;
  id?: string;
  width?: number;
  height?: number;
  data?: number[] | Uint8ClampedArray;
}

let captureSeq = 0;

/**
 * Ask the preview iframe for a frame via postMessage. Resolves null on
 * timeout / missing iframe / malformed reply — callers treat null as
 * "self-check unavailable", never as a scene failure by itself.
 */
export function capturePreviewFrame(
  iframe: { contentWindow: { postMessage: (msg: unknown, targetOrigin: string) => void } | null } | null | undefined,
  opts?: { timeoutMs?: number; targetOrigin?: string }
): Promise<PixelFrame | null> {
  const target = iframe?.contentWindow;
  if (!target || typeof window === 'undefined') return Promise.resolve(null);
  const timeoutMs = Math.max(100, Math.min(10000, opts?.timeoutMs ?? 1500));
  const id = `capture-${++captureSeq}`;
  return new Promise<PixelFrame | null>((resolve) => {
    let done = false;
    const finish = (frame: PixelFrame | null) => {
      if (done) return;
      done = true;
      window.removeEventListener('message', onMessage);
      clearTimeout(timer);
      resolve(frame);
    };
    const onMessage = (event: MessageEvent) => {
      const msg = event.data as CaptureReply | null;
      if (!msg || msg.type !== PREVIEW_CAPTURE_RESULT || msg.id !== id) return;
      const width = Number(msg.width) || 0;
      const height = Number(msg.height) || 0;
      if (!msg.data || width <= 0 || height <= 0 || msg.data.length < width * height * 4) {
        finish(null);
        return;
      }
      finish({
        width,
        height,
        data: msg.data instanceof Uint8ClampedArray ? msg.data : Uint8ClampedArray.from(msg.data),
      });
    };
    const timer = setTimeout(() => finish(null), timeoutMs);
    window.addEventListener('message', onMessage);
    try {
      target.postMessage({ type: PREVIEW_CAPTURE_REQUEST, id }, opts?.targetOrigin ?? '*');
    } catch {
      finish(null);
    }
  });
}

export interface SelfCheckInput {
  pixels?: PixelFrame | PreviewPixelAnalysis | null;
  fps?: number | null;
  errors?: readonly string[];
  /** WorldTaste.validateSceneHealth result (or compatible shape). */
  sceneHealth?: { ok?: boolean; score?: number; issues?: readonly string[] } | null;
}

export interface SelfCheckReport {
  ok: boolean;
  issues: string[];
  analysis: PreviewPixelAnalysis | null;
  /** Ready-to-send instruction for the model to fix the scene; '' when ok. */
  autoFixPrompt: string;
}

function isAnalysis(p: PixelFrame | PreviewPixelAnalysis): p is PreviewPixelAnalysis {
  return 'meanLuma' in p && 'issues' in p;
}

/**
 * Combine pixel analysis + fps + console errors + scene health into one
 * report with an auto-fix prompt. Floating-object grounding comes from
 * sceneHealth (validateSceneHealth); blank/black from pixels.
 */
export function buildSelfCheckReport(input: SelfCheckInput): SelfCheckReport {
  const issues: string[] = [];
  let analysis: PreviewPixelAnalysis | null = null;
  if (input.pixels) {
    analysis = isAnalysis(input.pixels) ? input.pixels : analyzePreviewPixels(input.pixels);
    issues.push(...analysis.issues);
  }

  const errors = (input.errors ?? []).filter((e) => typeof e === 'string' && e.trim().length > 0);
  for (const err of errors.slice(0, 5)) issues.push(`Console/runtime error: ${err.slice(0, 300)}`);

  if (typeof input.fps === 'number' && Number.isFinite(input.fps)) {
    if (input.fps > 0 && input.fps < 20) {
      issues.push(`Low FPS (${Math.round(input.fps)}): reduce pixel ratio, shadow map size, instance counts or draw calls for POCO F6.`);
    } else if (input.fps === 0) {
      issues.push('FPS is 0: render loop may not be running (requestAnimationFrame missing or error before first frame).');
    }
  }

  if (input.sceneHealth) {
    for (const issue of input.sceneHealth.issues ?? []) issues.push(`Scene health: ${issue}`);
    if (input.sceneHealth.ok === false && !(input.sceneHealth.issues?.length)) {
      issues.push('Scene health check failed (validateSceneHealth ok=false).');
    }
  }

  const unique = [...new Set(issues)];
  const ok = unique.length === 0;
  const metrics = analysis
    ? `meanLuma=${analysis.meanLuma.toFixed(3)}, black=${Math.round(analysis.blackRatio * 100)}%, ` +
      `white=${Math.round(analysis.whiteRatio * 100)}%, colorfulness=${analysis.colorfulness.toFixed(1)}, blank=${analysis.blank}`
    : 'no frame captured';
  const autoFixPrompt = ok
    ? ''
    : [
        'VISUAL SELF-CHECK FAILED for the current preview. Fix the scene code and re-render; do not ask the user what is wrong.',
        `Frame metrics: ${metrics}${typeof input.fps === 'number' ? `, fps=${Math.round(input.fps)}` : ''}.`,
        'Problems detected:',
        ...unique.map((issue, i) => `${i + 1}. ${issue}`),
        'Fix checklist: ensure no JS errors, renderer sized to the viewport, camera framing the subject, ' +
          'lights + ACES exposure sane, objects grounded on the terrain (no floating), ' +
          'WorldTaste.applyArtDirection + contact shadows for grounding, capped instances/pixel-ratio for 60 FPS on POCO F6.',
      ].join('\n');

  return { ok, issues: unique, analysis, autoFixPrompt };
}
