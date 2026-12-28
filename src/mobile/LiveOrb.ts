/**
 * Voice stage: reference-video particle orb (Perplexity/Claude style).
 *
 * Renderer, deliberately simple so it is smooth on a mid phone:
 *  - ONE WebGL program, two draw calls per frame total: a fullscreen
 *    glow quad (subtle radial amber/teal, in-shader) + one POINTS draw.
 *  - Particles precomputed once; per frame only uniforms change.
 *  - No CSS gradients, no backdrop blur, no DOM writes in the frame loop.
 *  - Geometry is in CSS pixels of the host element exactly, and the
 *    projection divides x by width and y by height with the SAME pixel
 *    radius on both axes, so the sphere is round at any viewport/DPR.
 *  - All motion is delta-time springs: identical at 60/90/120 Hz.
 */

export type LiveOrbState =
  | 'idle' | 'connecting' | 'listening' | 'thinking'
  | 'speaking' | 'reconnecting' | 'error';

export interface LiveOrbTarget {
  centerY: number; // fraction of viewport height
  radius: number;  // fraction of viewport WIDTH (same px on both axes)
  ring: number;    // 0 sphere, 1 thin dotted ring
  warm: number;    // 1 amber, 0 teal
  alpha: number;
  status: string;
}

/** Pure state -> visual target, matched to the reference video frames. */
export function liveOrbTarget(state: LiveOrbState, width: number, height: number): LiveOrbTarget {
  const bottomCenterY = height > 0 ? Math.max(0.72, (height - 64) / height) : 0.9;
  switch (state) {
    case 'connecting':
      return { centerY: 0.44, radius: 0.17, ring: 1, warm: 1, alpha: 0.6, status: 'Connecting' };
    case 'reconnecting':
      return { centerY: 0.44, radius: 0.19, ring: 1, warm: 1, alpha: 0.7, status: 'Reconnecting...' };
    case 'error':
      return { centerY: 0.44, radius: 0.19, ring: 1, warm: 1, alpha: 0.7, status: 'Something went wrong' };
    case 'thinking':
      return { centerY: 0.44, radius: 0.24, ring: 1, warm: 0.55, alpha: 0.95, status: 'Thinking...' };
    case 'speaking':
      return { centerY: bottomCenterY, radius: 0.085, ring: 0, warm: 0, alpha: 1, status: '' };
    case 'idle':
    case 'listening':
    default: {
      // Reference: round sphere ~58% of width, centre slightly above
      // middle. Cap by height so it always fits short screens too.
      const byHeight = width > 0 && height > 0 ? (height * 0.36) / width : 0.29;
      return { centerY: 0.44, radius: Math.min(0.29, byHeight), ring: 0, warm: 1, alpha: 1, status: 'Say something...' };
    }
  }
}

export interface Spring { value: number; velocity: number }

/** Delta-time spring step, sub-stepped; frame-rate independent. */
export function springStep(spring: Spring, target: number, dt: number, stiffness: number, damping: number): Spring {
  const clamped = Math.min(Math.max(dt, 0), 0.05);
  const steps = Math.max(1, Math.ceil(clamped / (1 / 240)));
  const h = clamped / steps;
  for (let i = 0; i < steps; i++) {
    const accel = stiffness * (target - spring.value) - damping * spring.velocity;
    spring.velocity += accel * h;
    spring.value += spring.velocity * h;
  }
  return spring;
}

/**
 * Fibonacci-sphere directions. Ring angle uses a golden-ratio sequence
 * (frac(i * phi)) so ANY prefix of the buffer - i.e. any quality tier's
 * draw count - spreads evenly around the full circle. (The old
 * i/count angle drew only tier/total of the ring: a crescent arc.)
 */
export function buildParticles(count: number): Float32Array {
  const out = new Float32Array(count * 5); // dir.xyz, seed, ringAngle
  const golden = Math.PI * (3 - Math.sqrt(5));
  for (let i = 0; i < count; i++) {
    const y = count === 1 ? 0 : 1 - (i / (count - 1)) * 2;
    const r = Math.sqrt(Math.max(0, 1 - y * y));
    const theta = golden * i;
    const o = i * 5;
    out[o] = Math.cos(theta) * r;
    out[o + 1] = y;
    out[o + 2] = Math.sin(theta) * r;
    const s = Math.sin(i * 127.1 + 311.7) * 43758.5453;
    out[o + 3] = s - Math.floor(s);
    out[o + 4] = ((i * 0.6180339887498949) % 1) * Math.PI * 2;
  }
  // CRITICAL: Fibonacci y decreases monotonically with index, so drawing
  // a quality-tier PREFIX of the unshuffled buffer slices the sphere
  // horizontally (flat cut, top half missing - seen on device at the
  // 2600-particle tier, cut at d.y ~= -0.12). Deterministically shuffle
  // so ANY prefix is a uniform sample of the whole sphere.
  let rngState = 0x9e3779b9;
  const rand = () => {
    rngState ^= rngState << 13; rngState ^= rngState >>> 17; rngState ^= rngState << 5;
    return (rngState >>> 0) / 4294967296;
  };
  for (let i = count - 1; i > 0; i--) {
    const j = Math.floor(rand() * (i + 1));
    if (j === i) continue;
    for (let k = 0; k < 5; k++) {
      const tmp = out[i * 5 + k];
      out[i * 5 + k] = out[j * 5 + k];
      out[j * 5 + k] = tmp;
    }
  }
  return out;
}

/**
 * CSS-pixel point -> clip space. The orb radius is the same pixel count
 * on x and y, and each axis is divided by its own viewport dimension,
 * so a circle in pixels stays a circle on screen at any aspect/DPR.
 */
export function projectToClip(xPx: number, yPx: number, width: number, height: number): [number, number] {
  return [(xPx / width) * 2 - 1, 1 - (yPx / height) * 2];
}

/** Streaming word splitter (Bengali-safe: splits on whitespace only). */
export class WordRevealBuffer {
  private pending = '';
  push(chunk: string): string[] {
    if (!chunk) return [];
    this.pending += chunk;
    const words: string[] = [];
    let match: RegExpExecArray | null;
    const re = /^(\s*)(\S+)(\s+)/;
    while ((match = re.exec(this.pending)) !== null) {
      words.push(match[2]);
      this.pending = this.pending.slice(match[0].length);
    }
    return words;
  }
  flush(): string[] {
    const rest = this.pending.trim();
    this.pending = '';
    return rest ? rest.split(/\s+/) : [];
  }
  reset(): void { this.pending = ''; }
  get hasPending(): boolean { return this.pending.trim().length > 0; }
}

export interface PlaybackClock { position: number; duration: number; complete: boolean; active: boolean }

/**
 * Karaoke pacing: how many queued words should be visible at a given
 * playback position. Words are weighted by character length (longer words
 * take longer to say), and the revealed fraction tracks
 * position/duration of the audio actually scheduled — so a word appears
 * as it is spoken, not when its transcription chunk arrived. Before any
 * audio is scheduled nothing reveals; once the turn is complete and
 * playback is within 150 ms of the end, everything (incl. the last line)
 * is visible while the tail is still sounding, never after it.
 */
export function karaokeRevealCount(
  wordChars: number[], alreadyRevealed: number, clock: PlaybackClock | null,
  fallbackElapsedSec: number,
): number {
  const total = wordChars.reduce((a, b) => a + b, 0);
  if (!total) return alreadyRevealed;
  let fraction: number;
  if (clock && clock.duration > 0) {
    fraction = clock.position / clock.duration;
    if (clock.complete && clock.duration - clock.position <= 0.15) fraction = 1;
  } else if (clock && clock.active) {
    fraction = 0; // audio scheduled but not started (pre-buffer)
  } else {
    // No playback clock (native TTS path): pace by elapsed time at a
    // natural Bengali speaking rate of ~14 chars/sec.
    fraction = Math.min(1, (fallbackElapsedSec * 14) / total);
  }
  const targetChars = total * Math.max(0, Math.min(1, fraction));
  let chars = 0;
  let count = 0;
  for (const w of wordChars) {
    if (chars + w / 2 > targetChars && count >= alreadyRevealed) break;
    chars += w;
    count += 1;
  }
  return Math.max(alreadyRevealed, Math.min(wordChars.length, count));
}

/** Adaptive tiers: fewer particles + lower DPR cap as load is shed. */
export const LIVE_ORB_TIERS = [
  { particles: 4500, dpr: 1.5 },
  { particles: 3500, dpr: 1.35 },
  { particles: 2600, dpr: 1.2 },
  { particles: 1800, dpr: 1.0 },
] as const;

/** Camera capability ladder: each phone runs at its own maximum. */
export interface CameraRung { width: number; height: number; frameRate: number; label: string }
export const CAMERA_LADDER: CameraRung[] = [
  { width: 3840, height: 2160, frameRate: 60, label: '4K' },
  { width: 3840, height: 2160, frameRate: 30, label: '4K' },
  { width: 2560, height: 1440, frameRate: 60, label: '1440p' },
  { width: 1920, height: 1080, frameRate: 60, label: '1080p' },
  { width: 1920, height: 1080, frameRate: 30, label: '1080p' },
  { width: 1280, height: 720, frameRate: 30, label: '720p' },
];

export interface CameraCapabilities {
  maxWidth?: number; maxHeight?: number; maxFrameRate?: number;
}

/** Highest ladder rung the device capabilities can sustain. */
export function pickCameraRung(caps: CameraCapabilities | null | undefined): number {
  if (!caps || (!caps.maxWidth && !caps.maxHeight && !caps.maxFrameRate)) return 0;
  const maxW = Math.max(caps.maxWidth || 0, caps.maxHeight || 0);
  const maxH = Math.min(caps.maxWidth || Infinity, caps.maxHeight || Infinity);
  const maxFps = caps.maxFrameRate || 0;
  for (let i = 0; i < CAMERA_LADDER.length; i++) {
    const rung = CAMERA_LADDER[i];
    if (maxW >= rung.width && maxH >= rung.height && (maxFps === 0 || maxFps >= rung.frameRate)) return i;
  }
  return CAMERA_LADDER.length - 1;
}

/** Badge text from actual negotiated track settings, e.g. '4K · 60fps'. */
export function cameraQualityLabel(width: number, height: number, frameRate?: number): string {
  const long = Math.max(width || 0, height || 0);
  const name = long >= 3600 ? '4K' : long >= 2400 ? '1440p' : long >= 1800 ? '1080p'
    : long >= 1200 ? '720p' : long > 0 ? `${long}p` : 'Camera';
  const fps = frameRate && frameRate > 0 ? Math.round(frameRate) : 0;
  return fps ? `${name} \u00b7 ${fps}fps` : name;
}

export function cameraFrameSize(videoWidth: number, videoHeight: number, maxSide = 768): { width: number; height: number } {
  const w = Math.max(1, Math.round(videoWidth || 0));
  const h = Math.max(1, Math.round(videoHeight || 0));
  const scale = Math.min(1, maxSide / Math.max(w, h));
  return { width: Math.max(1, Math.round(w * scale)), height: Math.max(1, Math.round(h * scale)) };
}

/** Refresh-aware tier decision with hysteresis (no oscillation). */
export function nextQualityTier(tier: number, frameMsEma: number, refreshMs = 1000 / 60): number {
  const budget = Math.min(1000 / 60, Math.max(1000 / 144, refreshMs || 1000 / 60));
  if (frameMsEma > budget * 1.35 && tier < LIVE_ORB_TIERS.length - 1) return tier + 1;
  if (frameMsEma < budget * 0.62 && tier > 0) return tier - 1;
  return tier;
}

/** Hard clamp: whole sphere (incl. overshoot) always inside the stage. */
export function clampOrbGeometry(
  centerX: number, centerY: number, radiusPx: number,
  width: number, height: number, margin = 10,
): { centerX: number; centerY: number; radiusPx: number } {
  const maxRadius = Math.max(8, Math.min(width, height) / 2 - margin);
  const r = Math.min(Math.max(8, radiusPx), maxRadius);
  const clamp = (v: number, lo: number, hi: number) => Math.min(hi, Math.max(lo, v));
  return {
    centerX: clamp(centerX, r + margin, Math.max(r + margin, width - r - margin)),
    centerY: clamp(centerY, r + margin, Math.max(r + margin, height - r - margin)),
    radiusPx: r,
  };
}

// ---- shaders ------------------------------------------------------------
// aKind: 0 = glow-quad vertex (position in aDir.xy clip space),
//        1 = particle (aDir = sphere direction).
const VERTEX_SHADER = `
attribute vec3 aDir;
attribute vec2 aSeedRing;
attribute float aKind;
uniform vec2 uViewport;
uniform vec2 uCenter;
uniform float uRadius;
uniform float uRing;
uniform float uTime;
uniform float uEnergy;
uniform float uWarm;
uniform float uAlpha;
uniform float uPointSize;
uniform float uRot;
uniform float uSpeak;
varying vec4 vColor;
varying vec2 vGlowUv;
varying float vKind;

void main() {
  vKind = aKind;
  if (aKind < 0.5) {
    // Fullscreen glow quad; fragment does the radial falloff.
    vGlowUv = aDir.xy * 0.5 + 0.5;
    vColor = vec4(0.0);
    gl_Position = vec4(aDir.xy, 0.0, 1.0);
    gl_PointSize = 1.0;
    return;
  }
  vGlowUv = vec2(0.0);
  float seed = aSeedRing.x;
  float cy = cos(uRot), sy = sin(uRot);
  vec3 d = vec3(aDir.x * cy + aDir.z * sy, aDir.y, -aDir.x * sy + aDir.z * cy);
  float tilt = 0.30;
  float cx = cos(tilt), sx = sin(tilt);
  d = vec3(d.x, d.y * cx - d.z * sx, d.y * sx + d.z * cx);

  float breath = 1.0 + sin(uTime * 0.9 + seed * 6.2831) * 0.006;
  float wave = sin(aDir.y * 7.0 - uTime * 5.2 + seed * 12.566)
             * sin(aDir.x * 5.0 + uTime * 3.7);
  float pulse = 1.0 + uEnergy * (0.02 + seed * 0.045)
              + uSpeak * (0.012 + uEnergy * 0.06) * wave;
  vec2 spherePos = uCenter + d.xy * uRadius * breath * pulse;

  float ringAngle = aSeedRing.y + uTime * 0.04;
  float ringRadius = uRadius * (0.995 + (seed - 0.5) * 0.02);
  vec2 ringPos = uCenter + vec2(cos(ringAngle), sin(ringAngle)) * ringRadius;

  vec2 pos = mix(spherePos, ringPos, uRing);
  vec2 clip = vec2((pos.x / uViewport.x) * 2.0 - 1.0,
                   1.0 - (pos.y / uViewport.y) * 2.0);
  gl_Position = vec4(clip, 0.0, 1.0);

  // Bright pale dots like the reference: front bright, back visible but
  // fainter, so the centre stays see-through and the limb reads dense.
  float depth = d.z * 0.5 + 0.5;
  float sphereAlpha = mix(0.30, 1.0, pow(depth, 1.15));
  float alpha = mix(sphereAlpha, 0.9, uRing) * uAlpha;
  vec3 warmCol = vec3(1.0, 0.92, 0.80);
  vec3 coolCol = vec3(0.86, 0.96, 0.96);
  vec3 col = mix(coolCol, warmCol, uWarm);
  col *= 0.85 + depth * 0.25 + uEnergy * 0.18
       + uSpeak * uEnergy * 0.18 * (0.5 + 0.5 * wave);
  vColor = vec4(col, alpha);
  gl_PointSize = uPointSize * mix(0.72 + depth * 0.55, 1.0, uRing)
               * (0.82 + seed * 0.4)
               * (1.0 + uSpeak * uEnergy * 0.3 * (0.5 + 0.5 * wave));
}
`;

const FRAGMENT_SHADER = `
precision mediump float;
uniform vec2 uViewport;
uniform vec2 uCenter;
uniform float uRadius;
uniform float uWarm;
uniform float uAlpha;
uniform float uGlow;   // 0 = camera mode (transparent), 1 = charcoal+glow
varying vec4 vColor;
varying vec2 vGlowUv;
varying float vKind;

void main() {
  if (vKind < 0.5) {
    if (uGlow < 0.5) discard;
    vec2 px = vGlowUv * uViewport;
    px.y = uViewport.y - px.y;
    float dist = length(px - uCenter) / max(uRadius, 1.0);
    // Subtle halo hugging the sphere only - never a full-screen wash.
    float halo = exp(-dist * dist * 1.35) * 0.20;
    vec3 warmGlow = vec3(0.78, 0.52, 0.24);
    vec3 coolGlow = vec3(0.30, 0.52, 0.52);
    vec3 glowCol = mix(coolGlow, warmGlow, uWarm);
    vec3 bg = vec3(0.098, 0.098, 0.098); // #191919 charcoal
    gl_FragColor = vec4(bg + glowCol * halo * uAlpha, 1.0);
    return;
  }
  vec2 p = gl_PointCoord - 0.5;
  float falloff = smoothstep(0.25, 0.03, dot(p, p));
  if (falloff <= 0.004) discard;
  gl_FragColor = vec4(vColor.rgb, vColor.a * falloff);
}
`;

export interface LiveOrbCallbacks {
  onClose(): void;
  onToggleMute(): void;
  onStartLive?(): void;
  onToggleCamera?(): void;
  onFlipCamera?(): void;
  onHide?(): void;
}

const MIC_ICON = `<svg viewBox="0 0 24 24" width="22" height="22" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="9" y="2.5" width="6" height="11.5" rx="3"/><path d="M5 10.5v1.5a7 7 0 0 0 14 0v-1.5M12 19v3M8.5 22h7"/></svg>`;
const MIC_OFF_ICON = `<svg viewBox="0 0 24 24" width="22" height="22" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="9" y="2.5" width="6" height="11.5" rx="3"/><path d="M5 10.5v1.5a7 7 0 0 0 14 0v-1.5M12 19v3M8.5 22h7"/><line x1="4" y1="4" x2="20" y2="20"/></svg>`;
const CLOSE_ICON = `<svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M6 6l12 12M18 6L6 18"/></svg>`;
const VIDEO_ICON = `<svg viewBox="0 0 24 24" width="22" height="22" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="2.5" y="6" width="13" height="12" rx="2.5"/><path d="M15.5 10.5 21.5 7v10l-6-3.5"/></svg>`;
const VIDEO_OFF_ICON = `<svg viewBox="0 0 24 24" width="22" height="22" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect x="2.5" y="6" width="13" height="12" rx="2.5"/><path d="M15.5 10.5 21.5 7v10l-6-3.5"/><line x1="3" y1="3" x2="21" y2="21"/></svg>`;
const FLIP_ICON = `<svg viewBox="0 0 24 24" width="19" height="19" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M4 9a8 8 0 0 1 14-3l2 2M20 15a8 8 0 0 1-14 3l-2-2"/><path d="M20 3v5h-5M4 21v-5h5"/></svg>`;

const QUAD_VERTICES = 6; // two triangles, aKind=0, clip-space corners

export class LiveOrbScreen {
  private host: HTMLElement;
  private callbacks: LiveOrbCallbacks;
  private canvas: HTMLCanvasElement;
  private transcriptEl: HTMLElement;
  private userCaptionEl: HTMLElement;
  private toolPillEl: HTMLElement;
  private toolPillTimer: ReturnType<typeof setTimeout> | undefined;
  private statusEl: HTMLElement;
  private micBtn: HTMLButtonElement;
  private cameraBtn: HTMLButtonElement;
  private flipBtn: HTMLButtonElement;
  private videoEl: HTMLVideoElement;
  private cameraActive = false;
  private captureCanvas: HTMLCanvasElement | null = null;
  private captionTimer: ReturnType<typeof setTimeout> | undefined;
  private pendingCaption: string | null = null;

  private gl: WebGLRenderingContext | null = null;
  private ctx2d: CanvasRenderingContext2D | null = null;
  private program: WebGLProgram | null = null;
  private buffer: WebGLBuffer | null = null;
  private uniforms: Record<string, WebGLUniformLocation | null> = {};
  private particles: Float32Array;

  private state: LiveOrbState = 'idle';
  private paused = false;
  private visible = false;
  private raf = 0;
  private lastTs = 0;
  /** Timestamp of the last actually-rendered frame (60 fps cap). */
  private lastRenderTs = 0;
  private simTime = 0;
  private tier = 0;
  private frameMsEma = 8;
  private framesSinceTierChange = 0;
  private refreshMs = 1000 / 60;
  private width = 360;
  private height = 640;
  private dpr = 1;

  private centerY: Spring = { value: 0.44, velocity: 0 };
  private radius: Spring = { value: 0.17, velocity: 0 };
  private ring: Spring = { value: 1, velocity: 0 };
  private warm: Spring = { value: 1, velocity: 0 };
  private alpha: Spring = { value: 0, velocity: 0 };
  private energy: Spring = { value: 0, velocity: 0 };
  private speak: Spring = { value: 0, velocity: 0 };
  private rotation = 0;

  private inputAnalyser: AnalyserNode | null = null;
  private outputAnalyser: AnalyserNode | null = null;
  private audioBuf = new Uint8Array(128);
  private wordBuffer = new WordRevealBuffer();
  /** Karaoke queue: every word received this turn + how many are shown. */
  private turnWords: string[] = [];
  private revealedWords = 0;
  private turnStartedAtMs = 0;
  private playbackClockFn: (() => PlaybackClock | null) | null = null;
  private revealRaf = 0;
  private lastRevealTs = 0;
  private wordCount = 0;
  private errorTimer: ReturnType<typeof setTimeout> | undefined;
  private resizeObserver: ResizeObserver | null = null;

  private onVisibility = () => {
    if (document.hidden) this.stopLoop();
    else if (this.visible && !this.paused) { this.measure(); this.startLoop(); }
  };
  private onViewportChange = () => this.measure();

  constructor(host: HTMLElement, callbacks: LiveOrbCallbacks) {
    this.host = host;
    this.callbacks = callbacks;
    host.classList.add('live-orb-screen');
    host.innerHTML = `
      <video class="live-orb-video" autoplay muted playsinline aria-hidden="true" hidden></video>
      <div class="live-orb-video-scrim" aria-hidden="true" hidden></div>
      <canvas class="live-orb-canvas" aria-hidden="true"></canvas>
      <div class="live-orb-transcript" role="log" aria-live="polite" aria-label="Assistant transcript"></div>
      <div class="live-orb-tool-pill" role="status" aria-live="polite" hidden></div>
      <div class="live-orb-user-caption" aria-live="polite"></div>
      <div class="live-orb-status" role="status" aria-live="polite"></div>
      <button type="button" class="live-orb-btn live-orb-close" aria-label="End voice session">${CLOSE_ICON}</button>
      <button type="button" class="live-orb-btn live-orb-camera" aria-label="Turn on live camera" aria-pressed="false">${VIDEO_ICON}</button>
      <button type="button" class="live-orb-btn live-orb-flip" aria-label="Flip camera" hidden>${FLIP_ICON}</button>
      <div class="live-orb-camera-dot" aria-hidden="true" hidden></div>
      <div class="live-orb-camera-badge" aria-hidden="true" hidden></div>
      <button type="button" class="live-orb-btn live-orb-mic" aria-label="Mute microphone" aria-pressed="false">${MIC_ICON}</button>
    `;
    this.canvas = host.querySelector('.live-orb-canvas') as HTMLCanvasElement;
    this.transcriptEl = host.querySelector('.live-orb-transcript') as HTMLElement;
    this.userCaptionEl = host.querySelector('.live-orb-user-caption') as HTMLElement;
    this.toolPillEl = host.querySelector('.live-orb-tool-pill') as HTMLElement;
    this.statusEl = host.querySelector('.live-orb-status') as HTMLElement;
    this.micBtn = host.querySelector('.live-orb-mic') as HTMLButtonElement;
    this.cameraBtn = host.querySelector('.live-orb-camera') as HTMLButtonElement;
    this.flipBtn = host.querySelector('.live-orb-flip') as HTMLButtonElement;
    this.videoEl = host.querySelector('.live-orb-video') as HTMLVideoElement;
    this.cameraBtn.onclick = () => callbacks.onToggleCamera?.();
    this.flipBtn.onclick = () => callbacks.onFlipCamera?.();
    (host.querySelector('.live-orb-close') as HTMLButtonElement).onclick = () => callbacks.onClose();
    this.micBtn.onclick = () => {
      if (this.state === 'idle') callbacks.onStartLive?.();
      else callbacks.onToggleMute();
    };
    host.addEventListener('click', event => {
      if (this.state !== 'idle') return;
      if ((event.target as HTMLElement).closest('button')) return;
      callbacks.onStartLive?.();
    });

    this.particles = buildParticles(LIVE_ORB_TIERS[0].particles);
    this.initRenderer();
    this.measure();
    this.resizeObserver = new ResizeObserver(() => this.measure());
    this.resizeObserver.observe(host);
    document.addEventListener('visibilitychange', this.onVisibility);
    window.addEventListener('resize', this.onViewportChange);
    window.addEventListener('orientationchange', this.onViewportChange);
  }

  // ---- public API -------------------------------------------------------

  show(state: LiveOrbState) {
    clearTimeout(this.errorTimer);
    if (!this.visible) {
      this.visible = true;
      this.host.hidden = false;
      this.centerY = { value: 0.44, velocity: 0 };
      this.radius = { value: 0.17, velocity: 0 };
      this.ring = { value: 1, velocity: 0 };
      this.alpha = { value: 0, velocity: 0 };
      this.measure();
    }
    this.setState(state);
    if (!document.hidden && !this.paused) this.startLoop();
  }

  hide() {
    clearTimeout(this.errorTimer);
    this.visible = true;
    this.host.hidden = false;
    this.clearTranscript();
    this.setUserCaption('');
    this.hideToolPill();
    this.setMuted(false);
    this.setCameraActive(false);
    this.setState('idle');
    if (!document.hidden && !this.paused) this.startLoop();
  }

  setPaused(paused: boolean) {
    this.paused = paused;
    if (paused) this.stopLoop();
    else if (this.visible && !document.hidden) { this.measure(); this.startLoop(); }
  }

  get isVisible(): boolean { return this.visible; }

  setState(state: LiveOrbState) {
    this.state = state;
    const target = liveOrbTarget(state, this.width, this.height);
    if (this.statusEl.textContent !== target.status) {
      this.statusEl.textContent = target.status;
    }
    if (this.host.dataset.liveState !== state) this.host.dataset.liveState = state;
    if (state === 'idle') {
      this.micBtn.setAttribute('aria-label', 'Start voice session');
      this.micBtn.setAttribute('aria-pressed', 'false');
    }
  }

  showError(message: string) {
    this.show('error');
    const clean = (message || 'Something went wrong').trim();
    this.statusEl.textContent = clean.length > 90 ? `${clean.slice(0, 90)}…` : clean;
    clearTimeout(this.errorTimer);
    this.errorTimer = setTimeout(() => this.hide(), 2600);
  }

  setMuted(muted: boolean) {
    this.micBtn.innerHTML = muted ? MIC_OFF_ICON : MIC_ICON;
    this.micBtn.setAttribute('aria-pressed', String(muted));
    this.micBtn.setAttribute('aria-label', muted ? 'Unmute microphone' : 'Mute microphone');
    this.micBtn.classList.toggle('is-muted', muted);
  }

  setAnalysers(input: AnalyserNode | null, output: AnalyserNode | null) {
    this.inputAnalyser = input;
    this.outputAnalyser = output;
  }

  /** Wire the audio playback clock so words reveal as they are spoken. */
  setPlaybackClock(fn: (() => PlaybackClock | null) | null) {
    this.playbackClockFn = fn;
  }

  appendTranscript(chunk: string) {
    const words = this.wordBuffer.push(chunk);
    if (words.length) this.queueWords(words);
  }

  appendTranscriptFinal(text: string) {
    const words = [...this.wordBuffer.push(text), ...this.wordBuffer.flush()];
    if (words.length) this.queueWords(words);
  }

  flushTranscript() {
    const words = this.wordBuffer.flush();
    if (words.length) this.queueWords(words);
    this.revealAllWords();
  }

  clearTranscript() {
    this.turnWords = [];
    this.revealedWords = 0;
    this.turnStartedAtMs = 0;
    if (this.revealRaf) { cancelAnimationFrame(this.revealRaf); this.revealRaf = 0; }
    this.wordBuffer.reset();
    this.wordCount = 0;
    this.transcriptEl.replaceChildren();
  }

  setUserCaption(text: string) {
    const clean = (text || '').trim();
    const shown = clean.length > 140 ? `…${clean.slice(-140)}` : clean;
    if (!shown) {
      clearTimeout(this.captionTimer);
      this.pendingCaption = null;
      this.userCaptionEl.textContent = '';
      this.userCaptionEl.classList.remove('has-text');
      return;
    }
    this.pendingCaption = shown;
    if (this.captionTimer) return;
    const apply = () => {
      this.captionTimer = undefined;
      if (this.pendingCaption === null) return;
      this.userCaptionEl.textContent = this.pendingCaption;
      this.userCaptionEl.classList.add('has-text');
      this.pendingCaption = null;
    };
    apply();
    this.captionTimer = setTimeout(apply, 120);
  }

  showToolPill(label: string) {
    clearTimeout(this.toolPillTimer);
    this.toolPillEl.textContent = label;
    this.toolPillEl.hidden = false;
    this.toolPillTimer = setTimeout(() => { this.toolPillEl.hidden = true; }, 12000);
  }

  hideToolPill() {
    clearTimeout(this.toolPillTimer);
    this.toolPillEl.hidden = true;
  }

  // ---- live camera ------------------------------------------------------

  get isCameraActive(): boolean { return this.cameraActive; }

  setCameraPreview(stream: MediaStream | null) {
    this.videoEl.srcObject = stream;
    if (stream) void this.videoEl.play().catch(() => { /* muted autoplay */ });
  }

  setCameraActive(active: boolean) {
    this.cameraActive = active;
    this.host.dataset.camera = String(active);
    this.videoEl.hidden = !active;
    const scrim = this.host.querySelector('.live-orb-video-scrim') as HTMLElement | null;
    if (scrim) scrim.hidden = !active;
    const dot = this.host.querySelector('.live-orb-camera-dot') as HTMLElement | null;
    if (dot) dot.hidden = !active;
    this.flipBtn.hidden = !active;
    this.cameraBtn.innerHTML = active ? VIDEO_OFF_ICON : VIDEO_ICON;
    this.cameraBtn.setAttribute('aria-pressed', String(active));
    this.cameraBtn.setAttribute('aria-label', active ? 'Turn off live camera' : 'Turn on live camera');
    this.cameraBtn.classList.toggle('is-active', active);
    if (!active) { this.videoEl.srcObject = null; this.setCameraQuality(null); }
  }

  setCameraQuality(label: string | null) {
    const badge = this.host.querySelector('.live-orb-camera-badge') as HTMLElement | null;
    if (!badge) return;
    badge.hidden = !label;
    if (label) badge.textContent = label;
  }

  async captureJpegBase64Async(maxSide = 768, quality = 0.55): Promise<string | null> {
    const vw = this.videoEl.videoWidth;
    const vh = this.videoEl.videoHeight;
    if (!this.cameraActive || !vw || !vh || this.videoEl.readyState < 2) return null;
    const { width, height } = cameraFrameSize(vw, vh, maxSide);
    try {
      let blob: Blob | null = null;
      const Off = (window as unknown as { OffscreenCanvas?: typeof OffscreenCanvas }).OffscreenCanvas;
      if (Off) {
        const oc = new Off(width, height);
        const octx = oc.getContext('2d');
        if (octx) {
          octx.drawImage(this.videoEl, 0, 0, width, height);
          blob = await oc.convertToBlob({ type: 'image/jpeg', quality });
        }
      }
      if (!blob) {
        if (!this.captureCanvas) this.captureCanvas = document.createElement('canvas');
        const canvas = this.captureCanvas;
        if (canvas.width !== width) canvas.width = width;
        if (canvas.height !== height) canvas.height = height;
        const ctx = canvas.getContext('2d');
        if (!ctx) return null;
        ctx.drawImage(this.videoEl, 0, 0, width, height);
        blob = await new Promise<Blob | null>(resolve => canvas.toBlob(resolve, 'image/jpeg', quality));
      }
      if (!blob) return this.captureJpegBase64(maxSide, quality);
      const buf = new Uint8Array(await blob.arrayBuffer());
      let binary = '';
      const CHUNK = 0x8000;
      for (let i = 0; i < buf.length; i += CHUNK) {
        binary += String.fromCharCode(...buf.subarray(i, i + CHUNK));
      }
      return btoa(binary);
    } catch {
      return this.captureJpegBase64(maxSide, quality);
    }
  }

  captureJpegBase64(maxSide = 768, quality = 0.6): string | null {
    const vw = this.videoEl.videoWidth;
    const vh = this.videoEl.videoHeight;
    if (!this.cameraActive || !vw || !vh || this.videoEl.readyState < 2) return null;
    const { width, height } = cameraFrameSize(vw, vh, maxSide);
    if (!this.captureCanvas) this.captureCanvas = document.createElement('canvas');
    const canvas = this.captureCanvas;
    if (canvas.width !== width) canvas.width = width;
    if (canvas.height !== height) canvas.height = height;
    const ctx = canvas.getContext('2d');
    if (!ctx) return null;
    ctx.drawImage(this.videoEl, 0, 0, width, height);
    const url = canvas.toDataURL('image/jpeg', quality);
    const comma = url.indexOf(',');
    return comma >= 0 ? url.slice(comma + 1) : null;
  }

  dispose() {
    clearTimeout(this.errorTimer);
    this.visible = false;
    this.stopLoop();
    document.removeEventListener('visibilitychange', this.onVisibility);
    window.removeEventListener('resize', this.onViewportChange);
    window.removeEventListener('orientationchange', this.onViewportChange);
    this.resizeObserver?.disconnect();
    this.releaseWebGL();
  }

  // ---- transcript -------------------------------------------------------

  private queueWords(words: string[]) {
    if (!this.turnWords.length) this.turnStartedAtMs = performance.now();
    this.turnWords.push(...words);
    this.scheduleReveal();
  }

  /**
   * Karaoke loop: each frame, reveal exactly the words whose spoken moment
   * has arrived (playback position vs scheduled duration, char-weighted).
   * Near the end of a complete turn the held-back final word(s) are flushed
   * from the splitter too, so the last line is on screen while it is being
   * spoken — previously it only popped in after speech ended.
   */
  private scheduleReveal() {
    if (this.revealRaf) return;
    const step = () => {
      this.revealRaf = 0;
      const nowMs = performance.now();
      if (this.lastRevealTs && nowMs - this.lastRevealTs < 15) {
        this.revealRaf = requestAnimationFrame(step);
        return;
      }
      this.lastRevealTs = nowMs;
      const clock = this.playbackClockFn ? this.playbackClockFn() : null;
      if (clock?.complete && clock.duration > 0 && clock.duration - clock.position <= 0.6
        && this.wordBuffer.hasPending) {
        this.turnWords.push(...this.wordBuffer.flush());
      }
      const elapsed = this.turnStartedAtMs ? (performance.now() - this.turnStartedAtMs) / 1000 : 0;
      const target = karaokeRevealCount(
        this.turnWords.map(w => w.length + 1), this.revealedWords, clock, elapsed,
      );
      if (target > this.revealedWords) {
        const batch = this.turnWords.slice(this.revealedWords, target);
        this.revealedWords = target;
        this.revealWordsNow(batch);
      }
      if (this.revealedWords < this.turnWords.length || this.wordBuffer.hasPending) {
        this.revealRaf = requestAnimationFrame(step);
      }
    };
    this.revealRaf = requestAnimationFrame(step);
  }

  private revealAllWords() {
    if (this.revealRaf) { cancelAnimationFrame(this.revealRaf); this.revealRaf = 0; }
    if (this.revealedWords < this.turnWords.length) {
      const batch = this.turnWords.slice(this.revealedWords);
      this.revealedWords = this.turnWords.length;
      this.revealWordsNow(batch);
    }
  }

  private revealWordsNow(words: string[]) {
    const previous = this.transcriptEl.querySelector('.live-orb-word.is-current');
    if (previous) previous.classList.remove('is-current');
    const frag = document.createDocumentFragment();
    words.forEach((word, i) => {
      const span = document.createElement('span');
      span.className = 'live-orb-word';
      if (i === words.length - 1) span.classList.add('is-current');
      span.textContent = word;
      frag.append(span, document.createTextNode(' '));
    });
    this.transcriptEl.appendChild(frag);
    this.wordCount += words.length;
    while (this.wordCount > 140 && this.transcriptEl.firstChild) {
      const first = this.transcriptEl.firstChild;
      if (first instanceof HTMLElement && first.classList.contains('live-orb-word')) this.wordCount -= 1;
      first.remove();
    }
    this.transcriptEl.scrollTop = this.transcriptEl.scrollHeight;
  }

  // ---- renderer ---------------------------------------------------------

  private initRenderer() {
    try {
      const gl = this.canvas.getContext('webgl', {
        alpha: true, antialias: false, depth: false, stencil: false,
        premultipliedAlpha: false, powerPreference: 'high-performance',
      }) as WebGLRenderingContext | null;
      if (!gl) throw new Error('no webgl');
      const vs = this.compile(gl, gl.VERTEX_SHADER, VERTEX_SHADER);
      const fs = this.compile(gl, gl.FRAGMENT_SHADER, FRAGMENT_SHADER);
      if (!vs || !fs) throw new Error('shader');
      const prog = gl.createProgram();
      if (!prog) throw new Error('program');
      gl.attachShader(prog, vs);
      gl.attachShader(prog, fs);
      gl.linkProgram(prog);
      gl.deleteShader(vs);
      gl.deleteShader(fs);
      if (!gl.getProgramParameter(prog, gl.LINK_STATUS)) throw new Error('link');

      // One buffer: 6 glow-quad vertices, then all particles.
      // Layout per vertex: dir.xyz, seed, ringAngle, kind (6 floats).
      const count = LIVE_ORB_TIERS[0].particles;
      const data = new Float32Array((QUAD_VERTICES + count) * 6);
      const corners = [[-1, -1], [1, -1], [-1, 1], [-1, 1], [1, -1], [1, 1]];
      corners.forEach(([x, y], i) => { data.set([x, y, 0, 0, 0, 0], i * 6); });
      for (let i = 0; i < count; i++) {
        const o = (QUAD_VERTICES + i) * 6;
        const p = i * 5;
        data[o] = this.particles[p];
        data[o + 1] = this.particles[p + 1];
        data[o + 2] = this.particles[p + 2];
        data[o + 3] = this.particles[p + 3];
        data[o + 4] = this.particles[p + 4];
        data[o + 5] = 1;
      }
      const buf = gl.createBuffer();
      gl.bindBuffer(gl.ARRAY_BUFFER, buf);
      gl.bufferData(gl.ARRAY_BUFFER, data, gl.STATIC_DRAW);
      const stride = 6 * 4;
      const bind = (name: string, size: number, offset: number) => {
        const loc = gl.getAttribLocation(prog, name);
        gl.enableVertexAttribArray(loc);
        gl.vertexAttribPointer(loc, size, gl.FLOAT, false, stride, offset);
      };
      bind('aDir', 3, 0);
      bind('aSeedRing', 2, 3 * 4);
      bind('aKind', 1, 5 * 4);
      gl.enable(gl.BLEND);
      gl.blendFunc(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA);
      this.gl = gl;
      this.program = prog;
      this.buffer = buf;
      for (const name of ['uViewport', 'uCenter', 'uRadius', 'uRing', 'uTime', 'uEnergy', 'uWarm', 'uAlpha', 'uPointSize', 'uRot', 'uSpeak', 'uGlow']) {
        this.uniforms[name] = gl.getUniformLocation(prog, name);
      }
      this.canvas.addEventListener('webglcontextlost', this.onContextLost, false);
    } catch {
      this.switchToCanvas2D();
    }
  }

  private onContextLost = (event: Event) => {
    event.preventDefault();
    this.switchToCanvas2D();
  };

  private switchToCanvas2D() {
    this.releaseWebGL();
    const fresh = document.createElement('canvas');
    fresh.className = 'live-orb-canvas';
    fresh.setAttribute('aria-hidden', 'true');
    this.canvas.replaceWith(fresh);
    this.canvas = fresh;
    this.ctx2d = fresh.getContext('2d', { alpha: true });
    this.measure();
  }

  private releaseWebGL() {
    if (this.canvas) this.canvas.removeEventListener('webglcontextlost', this.onContextLost, false);
    if (this.gl) {
      try {
        if (this.program) this.gl.deleteProgram(this.program);
        if (this.buffer) this.gl.deleteBuffer(this.buffer);
        this.gl.getExtension('WEBGL_lose_context')?.loseContext();
      } catch { /* ignore */ }
    }
    this.gl = null;
    this.program = null;
    this.buffer = null;
    this.uniforms = {};
  }

  private compile(gl: WebGLRenderingContext, type: number, source: string): WebGLShader | null {
    const shader = gl.createShader(type);
    if (!shader) return null;
    gl.shaderSource(shader, source);
    gl.compileShader(shader);
    if (!gl.getShaderParameter(shader, gl.COMPILE_STATUS)) {
      gl.deleteShader(shader);
      return null;
    }
    return shader;
  }

  private measure() {
    // Geometry = host element exactly. (Previously height was min()'d
    // with visualViewport while the canvas CSS stayed full-height, so
    // the projection no longer matched the displayed canvas and the
    // sphere squashed/stretched.)
    const rect = this.host.getBoundingClientRect();
    this.width = Math.max(200, rect.width || window.innerWidth || 360);
    this.height = Math.max(280, rect.height || window.innerHeight || 640);
    this.applyCanvasSize();
  }

  private applyCanvasSize() {
    this.dpr = Math.min(window.devicePixelRatio || 1, LIVE_ORB_TIERS[this.tier].dpr);
    const w = Math.round(this.width * this.dpr);
    const h = Math.round(this.height * this.dpr);
    if (this.canvas.width !== w || this.canvas.height !== h) {
      this.canvas.width = w;
      this.canvas.height = h;
    }
    if (this.gl && !this.gl.isContextLost()) this.gl.viewport(0, 0, w, h);
  }

  private startLoop() {
    if (this.raf) return;
    this.lastTs = performance.now();
    this.lastRenderTs = 0;
    this.raf = requestAnimationFrame(this.frame);
  }

  private stopLoop() {
    if (this.raf) cancelAnimationFrame(this.raf);
    this.raf = 0;
  }

  private sampleLevel(analyser: AnalyserNode | null): number {
    if (!analyser) return 0;
    try {
      analyser.getByteTimeDomainData(this.audioBuf);
      let sum = 0;
      for (let i = 0; i < this.audioBuf.length; i++) {
        const v = (this.audioBuf[i] - 128) / 128;
        sum += v * v;
      }
      return Math.min(1, Math.sqrt(sum / this.audioBuf.length) * 3.6);
    } catch {
      return 0;
    }
  }

  private frame = (ts: number) => {
    this.raf = 0;
    if (!this.visible || document.hidden || this.paused) return;
    // Cap rendering at ~60 fps: on a 120 Hz panel (POCO F6) a fullscreen
    // WebGL draw every vsync doubles GPU/main-thread load during a reply
    // and starves audio scheduling. Skipped frames do NOT advance lastTs,
    // so the next rendered frame's dt covers the whole interval and the
    // delta-time springs/simTime are unchanged.
    if (this.lastRenderTs && ts - this.lastRenderTs < 15) {
      this.raf = requestAnimationFrame(this.frame);
      return;
    }
    this.lastRenderTs = ts;
    const rawDt = (ts - this.lastTs) / 1000;
    this.lastTs = ts;
    const dt = Math.min(0.05, Math.max(0.0001, rawDt));

    if (rawDt > 0 && rawDt < 0.25) {
      const frameMs = rawDt * 1000;
      this.frameMsEma += (frameMs - this.frameMsEma) * 0.04;
      if (frameMs >= 4 && frameMs < this.refreshMs) {
        this.refreshMs += (frameMs - this.refreshMs) * 0.25;
      } else if (frameMs > this.refreshMs && this.refreshMs < 1000 / 60) {
        this.refreshMs = Math.min(1000 / 60, this.refreshMs + 0.002);
      }
      this.framesSinceTierChange += 1;
      const next = nextQualityTier(this.tier, this.frameMsEma, this.refreshMs);
      const needed = next > this.tier ? 45 : 300;
      if (next !== this.tier && this.framesSinceTierChange > needed) {
        this.tier = next;
        this.framesSinceTierChange = 0;
        this.frameMsEma = this.refreshMs;
        this.applyCanvasSize();
      }
    }

    const reduced = document.documentElement.dataset.motion === 'reduced';
    const target = liveOrbTarget(this.state, this.width, this.height);
    if (this.cameraActive && this.state !== 'connecting' && this.state !== 'reconnecting' && this.state !== 'error') {
      target.centerY = liveOrbTarget('speaking', this.width, this.height).centerY;
      target.radius = 0.085;
      target.ring = this.state === 'thinking' ? 1 : 0;
    }
    // Near-critically-damped springs: smooth glide, no overshoot smear.
    const stiff = reduced ? 400 : 62;
    const damp = reduced ? 40 : 15.5;
    springStep(this.centerY, target.centerY, dt, stiff, damp);
    springStep(this.radius, target.radius, dt, stiff, damp);
    springStep(this.ring, target.ring, dt, reduced ? 400 : 48, reduced ? 40 : 13.5);
    springStep(this.warm, target.warm, dt, 7, 5.2);
    springStep(this.alpha, target.alpha, dt, 30, 11);

    const level = this.state === 'speaking'
      ? this.sampleLevel(this.outputAnalyser || this.inputAnalyser)
      : this.state === 'listening'
        ? this.sampleLevel(this.inputAnalyser || this.outputAnalyser)
        : 0;
    const idlePulse = this.state === 'thinking' ? 0.16 + 0.1 * Math.sin(this.simTime * 3.4) : 0;
    springStep(this.energy, reduced ? 0 : Math.max(level, idlePulse), dt, 90, 16);
    springStep(this.speak, !reduced && this.state === 'speaking' ? 1 : 0, dt, 30, 11);
    if (!reduced) {
      this.simTime += dt;
      this.rotation += dt * (0.12 + this.speak.value * (0.25 + this.energy.value * 0.9));
    }

    const driftAmt = reduced ? 0 : this.speak.value * (0.35 + this.energy.value);
    const rawCenterX = this.width / 2 + Math.sin(this.simTime * 0.83) * this.width * 0.024 * driftAmt;
    const rawCenterY = this.centerY.value * this.height
      + Math.cos(this.simTime * 1.07) * this.height * 0.01 * driftAmt;
    const clamped = clampOrbGeometry(
      rawCenterX, rawCenterY, this.radius.value * this.width * 1.12, this.width, this.height, 12,
    );
    const centerX = clamped.centerX;
    const centerYpx = clamped.centerY;
    const radiusPx = clamped.radiusPx / 1.12;

    if (this.gl && this.program) {
      if (this.gl.isContextLost()) {
        this.switchToCanvas2D();
      } else {
        const gl = this.gl;
        gl.clearColor(0, 0, 0, 0);
        gl.clear(gl.COLOR_BUFFER_BIT);
        gl.useProgram(this.program);
        gl.uniform2f(this.uniforms.uViewport, this.width, this.height);
        gl.uniform2f(this.uniforms.uCenter, centerX, centerYpx);
        gl.uniform1f(this.uniforms.uRadius, radiusPx);
        gl.uniform1f(this.uniforms.uRing, Math.min(1, Math.max(0, this.ring.value)));
        gl.uniform1f(this.uniforms.uTime, this.simTime);
        gl.uniform1f(this.uniforms.uEnergy, this.energy.value);
        gl.uniform1f(this.uniforms.uWarm, Math.min(1, Math.max(0, this.warm.value)));
        gl.uniform1f(this.uniforms.uAlpha, Math.min(1, Math.max(0, this.alpha.value)));
        gl.uniform1f(this.uniforms.uPointSize, 2.7 * this.dpr);
        gl.uniform1f(this.uniforms.uRot, this.rotation);
        gl.uniform1f(this.uniforms.uSpeak, Math.min(1, Math.max(0, this.speak.value)));
        gl.uniform1f(this.uniforms.uGlow, this.cameraActive ? 0 : 1);
        gl.drawArrays(gl.TRIANGLES, 0, QUAD_VERTICES);
        gl.drawArrays(gl.POINTS, QUAD_VERTICES, LIVE_ORB_TIERS[this.tier].particles);
      }
    } else if (this.ctx2d) {
      this.drawFallback2D(centerX, centerYpx, radiusPx);
    }

    this.raf = requestAnimationFrame(this.frame);
  };

  private drawFallback2D(centerX: number, centerY: number, radiusPx: number) {
    const ctx = this.ctx2d;
    if (!ctx) return;
    const scale = this.dpr;
    ctx.clearRect(0, 0, this.canvas.width, this.canvas.height);
    if (!this.cameraActive) {
      ctx.fillStyle = '#191919';
      ctx.fillRect(0, 0, this.canvas.width, this.canvas.height);
    }
    const count = Math.min(2400, LIVE_ORB_TIERS[this.tier].particles);
    const cy = Math.cos(this.rotation);
    const sy = Math.sin(this.rotation);
    const warm = Math.min(1, Math.max(0, this.warm.value));
    ctx.fillStyle = `rgb(${Math.round(219 + warm * 36)},${Math.round(245 - warm * 10)},${Math.round(245 - warm * 41)})`;
    const ringMix = Math.min(1, Math.max(0, this.ring.value));
    for (let i = 0; i < count; i++) {
      const o = i * 5;
      const dx = this.particles[o];
      const dy = this.particles[o + 1];
      const dz = this.particles[o + 2];
      const rx = dx * cy + dz * sy;
      const rz = -dx * sy + dz * cy;
      const sphereX = centerX + rx * radiusPx;
      const sphereY = centerY + dy * radiusPx;
      const ringAngle = this.particles[o + 4] + this.simTime * 0.04;
      const x = (sphereX + (centerX + Math.cos(ringAngle) * radiusPx - sphereX) * ringMix) * scale;
      const y = (sphereY + (centerY + Math.sin(ringAngle) * radiusPx - sphereY) * ringMix) * scale;
      const depth = rz * 0.5 + 0.5;
      ctx.globalAlpha = (0.3 + depth * 0.7) * this.alpha.value;
      const s = Math.max(1, 1.8 * scale);
      ctx.fillRect(x, y, s, s);
    }
    ctx.globalAlpha = 1;
  }
}
