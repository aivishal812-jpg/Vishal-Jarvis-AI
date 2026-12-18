/**
 * Claude-style Voice Live screen: a dotted particle sphere on a near-black
 * stage, serif word-by-word transcript, and quiet circular chrome.
 *
 * Rendering is a single WebGL POINTS draw. Particle positions are
 * precomputed once (Fibonacci sphere); every frame only uniforms change.
 * All motion is delta-time spring integration, so the same animation is
 * correct at 60 / 90 / 120 Hz and simply gets smoother as the display
 * rate rises. No allocations inside the frame loop.
 */

export type LiveOrbState =
  | 'idle'
  | 'connecting'
  | 'listening'
  | 'thinking'
  | 'speaking'
  | 'reconnecting'
  | 'error';

export interface LiveOrbTarget {
  /** Sphere centre, fraction of viewport height (0 top, 1 bottom). */
  centerY: number;
  /** Sphere radius, fraction of viewport width. */
  radius: number;
  /** 0 = full sphere, 1 = collapsed thin dotted ring. */
  ring: number;
  /** 1 = warm amber glow, 0 = cool teal-grey glow. */
  warm: number;
  /** Overall particle alpha multiplier. */
  alpha: number;
  status: string;
}

/** Pure state -> visual target mapping (unit-tested). */
export function liveOrbTarget(state: LiveOrbState, width: number, height: number): LiveOrbTarget {
  // Button centres sit 64px above the bottom edge (34px offset + 30px radius).
  const bottomCenterY = height > 0 ? Math.max(0.72, (height - 64) / height) : 0.9;
  switch (state) {
    case 'connecting':
      return { centerY: 0.46, radius: 0.16, ring: 1, warm: 1, alpha: 0.55, status: 'Connecting' };
    case 'reconnecting':
      return { centerY: 0.46, radius: 0.2, ring: 1, warm: 1, alpha: 0.7, status: 'Reconnecting...' };
    case 'error':
      return { centerY: 0.46, radius: 0.2, ring: 1, warm: 1, alpha: 0.7, status: 'Something went wrong' };
    case 'thinking':
      return { centerY: 0.46, radius: 0.27, ring: 1, warm: 0.55, alpha: 0.9, status: 'Thinking...' };
    case 'speaking':
      // Small dense sphere parked bottom-centre, between the two buttons.
      return { centerY: bottomCenterY, radius: 0.09, ring: 0, warm: 0, alpha: 1, status: '' };
    case 'idle':
    case 'listening':
    default: {
      // Radius is a fraction of width, but on short screens (keyboard,
      // landscape, split-screen) that would push the top of the sphere
      // off-screen: cap it so the whole orb always fits the height too.
      const byHeight = width > 0 && height > 0 ? (height * 0.38) / width : 0.325;
      return { centerY: 0.46, radius: Math.min(0.325, byHeight), ring: 0, warm: 1, alpha: 1, status: 'Say something...' };
    }
  }
}

export interface Spring {
  value: number;
  velocity: number;
}

/**
 * One delta-time spring step (semi-implicit Euler, sub-stepped so a long
 * frame at 60 Hz behaves like several short frames at 120 Hz).
 * Returns the same spring object; allocates nothing.
 */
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

/** Fibonacci-sphere particle directions + per-particle seed/ring angle. */
export function buildParticles(count: number): Float32Array {
  // Layout per particle: dir.xyz, seed, ringAngle  (5 floats)
  const out = new Float32Array(count * 5);
  const golden = Math.PI * (3 - Math.sqrt(5));
  for (let i = 0; i < count; i++) {
    const y = count === 1 ? 0 : 1 - (i / (count - 1)) * 2;
    const r = Math.sqrt(Math.max(0, 1 - y * y));
    const theta = golden * i;
    const o = i * 5;
    out[o] = Math.cos(theta) * r;
    out[o + 1] = y;
    out[o + 2] = Math.sin(theta) * r;
    // Deterministic pseudo-random seed (stable across reloads).
    const s = Math.sin(i * 127.1 + 311.7) * 43758.5453;
    out[o + 3] = s - Math.floor(s);
    out[o + 4] = (i / count) * Math.PI * 2;
  }
  return out;
}

/**
 * Incremental transcript word splitter. Streaming chunks may split a word
 * in the middle; only whitespace-terminated words are released, the tail
 * is held until more text (or flush) arrives. Splitting on whitespace
 * keeps Bengali combining marks attached to their base characters.
 */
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

  reset(): void {
    this.pending = '';
  }
}

/** Adaptive quality tiers: particle count + DPR cap per tier. */
export const LIVE_ORB_TIERS = [
  { particles: 7000, dpr: 1.75 },
  { particles: 5000, dpr: 1.5 },
  { particles: 3200, dpr: 1.35 },
  { particles: 2000, dpr: 1.15 },
] as const;

/** Frame size for a Live camera JPEG: longest side capped, aspect kept. */
export function cameraFrameSize(videoWidth: number, videoHeight: number, maxSide = 768): { width: number; height: number } {
  const w = Math.max(1, Math.round(videoWidth || 0));
  const h = Math.max(1, Math.round(videoHeight || 0));
  const scale = Math.min(1, maxSide / Math.max(w, h));
  return { width: Math.max(1, Math.round(w * scale)), height: Math.max(1, Math.round(h * scale)) };
}

/**
 * Given the current tier and a smoothed frame time, decide the next tier.
 * Drops fast when frames are slow; only climbs back when there is clear
 * headroom, so it never oscillates visibly.
 */
export function nextQualityTier(tier: number, frameMsEma: number, refreshMs = 1000 / 60): number {
  // Refresh-aware frame budget: on a 120Hz panel a frame must land inside
  // ~8.3ms, on 60Hz inside ~16.7ms. Sustained intervals well past the
  // budget mean dropped frames: shed load. Climb back only with clear
  // headroom (well under budget), so tiers never oscillate.
  const budget = Math.min(1000 / 60, Math.max(1000 / 144, refreshMs || 1000 / 60));
  if (frameMsEma > budget * 1.35 && tier < LIVE_ORB_TIERS.length - 1) return tier + 1;
  if (frameMsEma < budget * 0.62 && tier > 0) return tier - 1;
  return tier;
}

/**
 * Clamp orb geometry so the full sphere (incl. pulse/wave overshoot and
 * speaking drift) always stays inside the stage with a margin. This is
 * the hard guarantee against the top of the orb being cut off, whatever
 * the springs, drift, keyboard or viewport size do.
 */
export function clampOrbGeometry(
  centerX: number,
  centerY: number,
  radiusPx: number,
  width: number,
  height: number,
  margin = 10,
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

const VERTEX_SHADER = `
attribute vec3 aDir;
attribute vec2 aSeedRing;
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

void main() {
  float seed = aSeedRing.x;
  // Slow continuous rotation (Y) with a gentle fixed tilt (X).
  float rot = uRot;
  float cy = cos(rot), sy = sin(rot);
  vec3 d = vec3(aDir.x * cy + aDir.z * sy, aDir.y, -aDir.x * sy + aDir.z * cy);
  float tilt = 0.32;
  float cx = cos(tilt), sx = sin(tilt);
  d = vec3(d.x, d.y * cx - d.z * sx, d.y * sx + d.z * cx);

  // Breathing + audio-reactive displacement along the surface normal.
  float breath = 1.0 + sin(uTime * 0.9 + seed * 6.2831) * 0.008;
  // Speaking style: a voice-driven wave travels over the sphere surface,
  // so the orb ripples and shimmers with the voice instead of only
  // scaling uniformly. Amplitude is zero outside speaking (uSpeak).
  float wave = sin(aDir.y * 7.0 - uTime * 5.2 + seed * 12.566)
             * sin(aDir.x * 5.0 + uTime * 3.7);
  float pulse = 1.0 + uEnergy * (0.02 + seed * 0.05)
              + uSpeak * (0.015 + uEnergy * 0.075) * wave;
  vec2 spherePos = uCenter + d.xy * uRadius * breath * pulse;

  // Collapsed ring: every particle lands on a thin dotted circle.
  float ringAngle = aSeedRing.y + uTime * 0.05;
  float ringRadius = uRadius * (0.99 + (seed - 0.5) * 0.035);
  vec2 ringPos = uCenter + vec2(cos(ringAngle), sin(ringAngle)) * ringRadius;

  vec2 pos = mix(spherePos, ringPos, uRing);
  vec2 clip = (pos / uViewport) * 2.0 - 1.0;
  gl_Position = vec4(clip.x, -clip.y, 0.0, 1.0);

  // Depth shading: front particles bright, back particles faint, which
  // makes the centre see-through and the limb read denser.
  float depth = d.z * 0.5 + 0.5;
  float sphereAlpha = mix(0.10, 0.95, pow(depth, 1.6));
  float alpha = mix(sphereAlpha, 0.85, uRing) * uAlpha;

  vec3 warmCol = vec3(0.98, 0.88, 0.74);
  vec3 coolCol = vec3(0.82, 0.93, 0.94);
  vec3 col = mix(coolCol, warmCol, uWarm);
  col *= 0.75 + depth * 0.35 + uEnergy * 0.25 + uSpeak * uEnergy * 0.22 * (0.5 + 0.5 * wave);

  vColor = vec4(col, alpha);
  gl_PointSize = uPointSize * mix(0.75 + depth * 0.6, 1.0, uRing) * (0.8 + seed * 0.45)
               * (1.0 + uSpeak * uEnergy * 0.35 * (0.5 + 0.5 * wave));
}
`;

const FRAGMENT_SHADER = `
precision mediump float;
varying vec4 vColor;
void main() {
  vec2 p = gl_PointCoord - 0.5;
  float d2 = dot(p, p);
  float falloff = smoothstep(0.25, 0.02, d2);
  if (falloff <= 0.003) discard;
  gl_FragColor = vec4(vColor.rgb, vColor.a * falloff);
}
`;

export interface LiveOrbCallbacks {
  onClose(): void;
  onToggleMute(): void;
  onSettings(): void;
  /** Home idle: mic button / orb tap starts the Live session in place. */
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
const GEAR_ICON = `<svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="3.2"/><path d="M19.4 15a1.7 1.7 0 0 0 .34 1.87l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.7 1.7 0 0 0-1.87-.34 1.7 1.7 0 0 0-1 1.55V21a2 2 0 1 1-4 0v-.09a1.7 1.7 0 0 0-1.11-1.55 1.7 1.7 0 0 0-1.87.34l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06A1.7 1.7 0 0 0 4.6 15a1.7 1.7 0 0 0-1.55-1H3a2 2 0 1 1 0-4h.09A1.7 1.7 0 0 0 4.64 8.9a1.7 1.7 0 0 0-.34-1.87l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.7 1.7 0 0 0 1.87.34h.01A1.7 1.7 0 0 0 10 2.99V3a2 2 0 1 1 4 0v.09a1.7 1.7 0 0 0 1 1.51 1.7 1.7 0 0 0 1.87-.34l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.7 1.7 0 0 0-.34 1.87v.01a1.7 1.7 0 0 0 1.55 1H21a2 2 0 1 1 0 4h-.09a1.7 1.7 0 0 0-1.51 1z"/></svg>`;

export class LiveOrbScreen {
  private host: HTMLElement;
  private callbacks: LiveOrbCallbacks;
  private canvas: HTMLCanvasElement;
  private glowWarm: HTMLElement;
  private glowCool: HTMLElement;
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
  private simTime = 0;
  private tier = 1; // start at a tier that is smooth on most phones; climb if headroom
  private frameMsEma = 8;
  private framesSinceTierChange = 0;
  /** Estimated display refresh interval (ms), from the fastest rAF gaps. */
  private refreshMs = 1000 / 60;
  private glowCache = '';
  private width = 360;
  private height = 640;
  private dpr = 1;

  // Spring-driven visual parameters (never CSS transitions).
  private centerY: Spring = { value: 0.46, velocity: 0 };
  private radius: Spring = { value: 0.16, velocity: 0 };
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
  private pendingWords: string[] = [];
  private pendingStagger = false;
  private revealRaf = 0;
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
      <div class="live-orb-glow live-orb-glow-warm" aria-hidden="true"></div>
      <div class="live-orb-glow live-orb-glow-cool" aria-hidden="true"></div>
      <canvas class="live-orb-canvas" aria-hidden="true"></canvas>
      <div class="live-orb-transcript" role="log" aria-live="polite" aria-label="Assistant transcript"></div>
      <div class="live-orb-tool-pill" role="status" aria-live="polite" hidden></div>
      <div class="live-orb-user-caption" aria-live="polite"></div>
      <button type="button" class="live-orb-gear" aria-label="Settings">${GEAR_ICON}</button>
      <div class="live-orb-status" role="status" aria-live="polite"></div>
      <button type="button" class="live-orb-btn live-orb-close" aria-label="End voice session">${CLOSE_ICON}</button>
      <button type="button" class="live-orb-btn live-orb-camera" aria-label="Turn on live camera" aria-pressed="false">${VIDEO_ICON}</button>
      <button type="button" class="live-orb-btn live-orb-flip" aria-label="Flip camera" hidden>${FLIP_ICON}</button>
      <div class="live-orb-camera-dot" aria-hidden="true" hidden></div>
      <button type="button" class="live-orb-btn live-orb-mic" aria-label="Mute microphone" aria-pressed="false">${MIC_ICON}</button>
    `;
    this.canvas = host.querySelector('.live-orb-canvas') as HTMLCanvasElement;
    this.glowWarm = host.querySelector('.live-orb-glow-warm') as HTMLElement;
    this.glowCool = host.querySelector('.live-orb-glow-cool') as HTMLElement;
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
    (host.querySelector('.live-orb-gear') as HTMLButtonElement).onclick = () => callbacks.onSettings();
    this.micBtn.onclick = () => {
      if (this.state === 'idle') callbacks.onStartLive?.();
      else callbacks.onToggleMute();
    };
    // Tapping the orb itself on the home stage starts Live, seamlessly.
    host.addEventListener('click', event => {
      if (this.state !== 'idle') return;
      if ((event.target as HTMLElement).closest('button')) return;
      callbacks.onStartLive?.();
    });

    this.particles = buildParticles(LIVE_ORB_TIERS[0].particles); // buffer sized for top tier
    this.initRenderer();
    this.resizeObserver = new ResizeObserver(() => this.measure());
    this.resizeObserver.observe(host);
    document.addEventListener('visibilitychange', this.onVisibility);
    // Keyboard open/close and rotation shrink the visual viewport without
    // always resizing the fixed host the same way: re-measure on all of
    // them so the orb geometry (and its clamp) tracks the real stage.
    window.addEventListener('resize', this.onViewportChange);
    window.addEventListener('orientationchange', this.onViewportChange);
    window.visualViewport?.addEventListener('resize', this.onViewportChange);
  }

  // ---- public API -------------------------------------------------------

  show(state: LiveOrbState) {
    clearTimeout(this.errorTimer);
    if (!this.visible) {
      this.visible = true;
      this.host.hidden = false;
      // Enter from the connecting ring, whatever the first state is, so
      // the sphere always grows in instead of popping.
      this.centerY = { value: 0.46, velocity: 0 };
      this.radius = { value: 0.16, velocity: 0 };
      this.ring = { value: 1, velocity: 0 };
      this.alpha = { value: 0, velocity: 0 };
      this.measure();
    }
    this.setState(state);
    if (!document.hidden) this.startLoop();
  }

  /** Return to the idle home orb (the stage is permanent now). */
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

  /** Pause rendering while covered (chat sheet / canvas), resume after. */
  setPaused(paused: boolean) {
    this.paused = paused;
    if (paused) this.stopLoop();
    else if (this.visible && !document.hidden) this.startLoop();
  }

  get isVisible(): boolean {
    return this.visible;
  }

  setState(state: LiveOrbState) {
    this.state = state;
    const target = liveOrbTarget(state, this.width, this.height);
    if (this.statusEl.textContent !== target.status) {
      this.statusEl.textContent = target.status;
    }
    this.host.dataset.liveState = state;
    if (state === 'idle') {
      this.micBtn.setAttribute('aria-label', 'Start voice session');
      this.micBtn.setAttribute('aria-pressed', 'false');
    }
  }

  /** Error ring + message, then the screen dismisses itself. */
  showError(message: string) {
    this.show('error');
    const clean = (message || 'Something went wrong').trim();
    this.statusEl.textContent = clean.length > 90 ? `${clean.slice(0, 90)}…` : clean;
    clearTimeout(this.errorTimer);
    this.errorTimer = setTimeout(() => this.hide(), 2600); // back to idle home orb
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

  /** Append a streaming transcript chunk; words reveal as they complete. */
  appendTranscript(chunk: string) {
    const words = this.wordBuffer.push(chunk);
    if (words.length) this.revealWords(words, false);
  }

  /** Append a complete turn at once, revealed word by word. */
  appendTranscriptFinal(text: string) {
    const words = [...this.wordBuffer.push(text), ...this.wordBuffer.flush()];
    if (words.length) this.revealWords(words, true);
  }

  /** Separate subtle caption for the user's own words (extra, non-orb). */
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
    // Transcription chunks can arrive many times a second; coalesce DOM
    // writes to ~8/s so caption updates never compete with the orb loop.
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

  // ---- live camera ------------------------------------------------------

  get isCameraActive(): boolean { return this.cameraActive; }

  setCameraPreview(stream: MediaStream | null) {
    this.videoEl.srcObject = stream;
    if (stream) void this.videoEl.play().catch(() => { /* autoplay muted: should not fail */ });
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
    if (!active) this.videoEl.srcObject = null;
  }

  /**
   * Async JPEG frame: encode via toBlob/convertToBlob so JPEG compression
   * does not block the orb's rAF frame. Falls back to the sync path.
   */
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

  /** One JPEG frame (base64, no data: prefix) from the preview, or null. */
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

  /** Separate pill announcing a phone action in progress (extra, non-orb). */
  showToolPill(label: string) {
    clearTimeout(this.toolPillTimer);
    this.toolPillEl.textContent = label;
    this.toolPillEl.hidden = false;
    // Safety auto-hide so a lost result never leaves it stuck on screen.
    this.toolPillTimer = setTimeout(() => { this.toolPillEl.hidden = true; }, 12000);
  }

  hideToolPill() {
    clearTimeout(this.toolPillTimer);
    this.toolPillEl.hidden = true;
  }

  /** Release a trailing partial word at turn end. */
  flushTranscript() {
    const words = this.wordBuffer.flush();
    if (words.length) this.revealWords(words, false);
  }

  clearTranscript() {
    this.pendingWords = [];
    this.pendingStagger = false;
    if (this.revealRaf) { cancelAnimationFrame(this.revealRaf); this.revealRaf = 0; }
    this.wordBuffer.reset();
    this.wordCount = 0;
    this.transcriptEl.replaceChildren();
  }

  dispose() {
    clearTimeout(this.errorTimer);
    this.visible = false;
    this.stopLoop();
    document.removeEventListener('visibilitychange', this.onVisibility);
    window.removeEventListener('resize', this.onViewportChange);
    window.removeEventListener('orientationchange', this.onViewportChange);
    window.visualViewport?.removeEventListener('resize', this.onViewportChange);
    this.resizeObserver?.disconnect();
    this.releaseWebGL();
  }

  // ---- transcript -------------------------------------------------------

  private revealWords(words: string[], stagger: boolean) {
    // Batch DOM writes into one rAF so streaming transcript chunks never
    // force layout work inside the orb's frame.
    this.pendingWords.push(...words);
    this.pendingStagger = this.pendingStagger || stagger;
    if (this.revealRaf) return;
    this.revealRaf = requestAnimationFrame(() => {
      this.revealRaf = 0;
      const batch = this.pendingWords.splice(0);
      const stag = this.pendingStagger;
      this.pendingStagger = false;
      if (batch.length) this.revealWordsNow(batch, stag);
    });
  }

  private revealWordsNow(words: string[], stagger: boolean) {
    const reduced = document.documentElement.dataset.motion === 'reduced';
    const previous = this.transcriptEl.querySelector('.live-orb-word.is-current');
    if (previous) previous.classList.remove('is-current');
    const frag = document.createDocumentFragment();
    words.forEach((word, i) => {
      const span = document.createElement('span');
      span.className = 'live-orb-word';
      if (i === words.length - 1) span.classList.add('is-current');
      if (stagger && !reduced) {
        span.style.animationDelay = `${Math.min(i * 85, 4200)}ms`;
      }
      span.textContent = word;
      frag.append(span, document.createTextNode(' '));
    });
    this.transcriptEl.appendChild(frag);
    this.wordCount += words.length;
    // Keep the DOM bounded on long turns; oldest words scroll away.
    while (this.wordCount > 140 && this.transcriptEl.firstChild) {
      const first = this.transcriptEl.firstChild;
      if (first instanceof HTMLElement && first.classList.contains('live-orb-word')) this.wordCount -= 1;
      first.remove();
    }
    this.transcriptEl.scrollTop = this.transcriptEl.scrollHeight;
  }

  // ---- renderer setup ---------------------------------------------------

  private initRenderer() {
    try {
      const gl = this.canvas.getContext('webgl', {
        alpha: true,
        antialias: false,
        depth: false,
        stencil: false,
        premultipliedAlpha: false,
        powerPreference: 'high-performance',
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
      const buf = gl.createBuffer();
      gl.bindBuffer(gl.ARRAY_BUFFER, buf);
      gl.bufferData(gl.ARRAY_BUFFER, this.particles, gl.STATIC_DRAW);
      const stride = 5 * 4;
      const aDir = gl.getAttribLocation(prog, 'aDir');
      const aSeedRing = gl.getAttribLocation(prog, 'aSeedRing');
      gl.enableVertexAttribArray(aDir);
      gl.vertexAttribPointer(aDir, 3, gl.FLOAT, false, stride, 0);
      gl.enableVertexAttribArray(aSeedRing);
      gl.vertexAttribPointer(aSeedRing, 2, gl.FLOAT, false, stride, 3 * 4);
      gl.enable(gl.BLEND);
      gl.blendFunc(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA);
      this.gl = gl;
      this.program = prog;
      this.buffer = buf;
      for (const name of ['uViewport', 'uCenter', 'uRadius', 'uRing', 'uTime', 'uEnergy', 'uWarm', 'uAlpha', 'uPointSize', 'uRot', 'uSpeak']) {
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
    const rect = this.host.getBoundingClientRect();
    this.width = Math.max(200, rect.width || window.innerWidth || 360);
    const vvHeight = window.visualViewport?.height || 0;
    const hostHeight = rect.height || window.innerHeight || 640;
    // If the keyboard/visual viewport is shorter than the host, geometry
    // must fit the visible part or the orb top slides under chrome.
    this.height = Math.max(280, vvHeight > 0 ? Math.min(hostHeight, vvHeight) : hostHeight);
    this.applyCanvasSize();
  }

  private applyCanvasSize() {
    const tierDpr = LIVE_ORB_TIERS[this.tier].dpr;
    this.dpr = Math.min(window.devicePixelRatio || 1, tierDpr);
    const w = Math.round(this.width * this.dpr);
    const h = Math.round(this.height * this.dpr);
    if (this.canvas.width !== w || this.canvas.height !== h) {
      this.canvas.width = w;
      this.canvas.height = h;
    }
    if (this.gl && !this.gl.isContextLost()) this.gl.viewport(0, 0, w, h);
  }

  // ---- frame loop -------------------------------------------------------

  private startLoop() {
    if (this.raf) return;
    this.lastTs = performance.now();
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
    const rawDt = (ts - this.lastTs) / 1000;
    this.lastTs = ts;
    const dt = Math.min(0.05, Math.max(0.0001, rawDt));

    // Adaptive quality: judge by real frame interval, change at most
    // once every ~90 frames so the picture never visibly pops.
    if (rawDt > 0 && rawDt < 0.25) {
      const frameMs = rawDt * 1000;
      this.frameMsEma += (frameMs - this.frameMsEma) * 0.04;
      // Refresh estimate: fastest gaps reveal the panel rate (8.3ms at
      // 120Hz even if some frames drop to 16.7). Track down fast, up slow.
      if (frameMs >= 4 && frameMs < this.refreshMs) {
        this.refreshMs += (frameMs - this.refreshMs) * 0.25;
      } else if (frameMs > this.refreshMs && this.refreshMs < 1000 / 60) {
        this.refreshMs = Math.min(1000 / 60, this.refreshMs + 0.002);
      }
      this.framesSinceTierChange += 1;
      const next = nextQualityTier(this.tier, this.frameMsEma, this.refreshMs);
      // Shed load quickly (45 frames), climb only after ~5s of headroom
      // (300 frames): stable pacing, no tier oscillation/pop.
      const needed = next > this.tier ? 45 : 300;
      if (next !== this.tier && this.framesSinceTierChange > needed) {
        this.tier = next;
        this.framesSinceTierChange = 0;
        this.frameMsEma = this.refreshMs; // re-judge from the new tier
        this.applyCanvasSize();
      }
    }

    const reduced = document.documentElement.dataset.motion === 'reduced';
    const target = liveOrbTarget(this.state, this.width, this.height);
    if (this.cameraActive && this.state !== 'connecting' && this.state !== 'reconnecting' && this.state !== 'error') {
      // Camera mode: live video fills the stage, orb parks small at the
      // bottom centre (same spot as speaking) so the surface stays visible.
      target.centerY = liveOrbTarget('speaking', this.width, this.height).centerY;
      target.radius = 0.09;
      target.ring = this.state === 'thinking' ? 1 : 0;
    }
    // Spring tuning: position/radius glide, ring/warm crossfade slower.
    const stiff = reduced ? 260 : 42;
    const damp = reduced ? 34 : 11.5;
    springStep(this.centerY, target.centerY, dt, stiff, damp);
    springStep(this.radius, target.radius, dt, stiff, damp);
    springStep(this.ring, target.ring, dt, reduced ? 260 : 30, reduced ? 34 : 10.5);
    springStep(this.warm, target.warm, dt, 7, 5.2); // ~700ms colour crossfade
    springStep(this.alpha, target.alpha, dt, 26, 10);

    const level = this.state === 'speaking'
      ? this.sampleLevel(this.outputAnalyser || this.inputAnalyser)
      : this.state === 'listening'
        ? this.sampleLevel(this.inputAnalyser || this.outputAnalyser)
        : 0;
    const idlePulse = this.state === 'thinking' ? 0.16 + 0.1 * Math.sin(this.simTime * 3.4) : 0;
    springStep(this.energy, reduced ? 0 : Math.max(level, idlePulse), dt, 90, 16);

    springStep(this.speak, !reduced && this.state === 'speaking' ? 1 : 0, dt, 26, 10);
    if (!reduced) {
      this.simTime += dt;
      // Rotation quickens with the voice while speaking, calm otherwise.
      this.rotation += dt * (0.14 + this.speak.value * (0.3 + this.energy.value * 1.1));
    }

    // Gentle drift/orbit while speaking: the small orb wanders a slow
    // lissajous path, wider when the voice is stronger. Idle is still.
    const driftAmt = reduced ? 0 : this.speak.value * (0.35 + this.energy.value);
    const rawCenterX = this.width / 2 + Math.sin(this.simTime * 0.83) * this.width * 0.028 * driftAmt;
    const rawCenterY = this.centerY.value * this.height
      + Math.cos(this.simTime * 1.07) * this.height * 0.012 * driftAmt;
    // Hard clamp incl. pulse/wave overshoot (~+15%): the whole sphere,
    // top included, always stays on stage. No cumulative drift possible:
    // centre is recomputed from springs + bounded drift every frame.
    const clamped = clampOrbGeometry(
      rawCenterX, rawCenterY, this.radius.value * this.width * 1.15, this.width, this.height, 12,
    );
    const centerX = clamped.centerX;
    const centerYpx = clamped.centerY;
    const radiusPx = clamped.radiusPx / 1.15;

    // Glow follows the sphere via transform/opacity only (compositor).
    const glowScale = Math.max(0.2, (radiusPx * 4.4) / 420);
    // Rounded + cached: skip style writes that would not change a pixel,
    // so the compositor is not woken for sub-pixel glow movement.
    const glowKey = `${Math.round(centerX)}|${Math.round(centerYpx)}|${glowScale.toFixed(3)}|${(this.warm.value * this.alpha.value).toFixed(2)}`;
    if (glowKey !== this.glowCache) {
      this.glowCache = glowKey;
      const glowTransform = `translate3d(${Math.round(centerX - 210)}px, ${Math.round(centerYpx - 210)}px, 0) scale(${glowScale.toFixed(4)})`;
      this.glowWarm.style.transform = glowTransform;
      this.glowCool.style.transform = glowTransform;
      this.glowWarm.style.opacity = String(0.85 * this.warm.value * this.alpha.value);
      this.glowCool.style.opacity = String(0.85 * (1 - this.warm.value) * this.alpha.value);
    }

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
        gl.uniform1f(this.uniforms.uPointSize, 2.1 * this.dpr);
        gl.uniform1f(this.uniforms.uRot, this.rotation);
        gl.uniform1f(this.uniforms.uSpeak, Math.min(1, Math.max(0, this.speak.value)));
        gl.drawArrays(gl.POINTS, 0, LIVE_ORB_TIERS[this.tier].particles);
      }
    } else if (this.ctx2d) {
      this.drawFallback2D(centerX, centerYpx, radiusPx);
    }

    this.raf = requestAnimationFrame(this.frame);
  };

  /** Canvas2D fallback (WebGL unavailable): same layout, fewer points. */
  private drawFallback2D(centerX: number, centerY: number, radiusPx: number) {
    const ctx = this.ctx2d;
    if (!ctx) return;
    const w = this.canvas.width;
    const h = this.canvas.height;
    const scale = this.dpr;
    ctx.clearRect(0, 0, w, h);
    const count = Math.min(2400, LIVE_ORB_TIERS[this.tier].particles);
    const rot = this.rotation;
    const cy = Math.cos(rot);
    const sy = Math.sin(rot);
    const warm = Math.min(1, Math.max(0, this.warm.value));
    const rC = Math.round(209 + warm * 41);
    const gC = Math.round(237 - warm * 13);
    const bC = Math.round(240 - warm * 51);
    ctx.fillStyle = `rgb(${rC},${gC},${bC})`;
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
      const ringAngle = this.particles[o + 4] + this.simTime * 0.05;
      const ringX = centerX + Math.cos(ringAngle) * radiusPx;
      const ringY = centerY + Math.sin(ringAngle) * radiusPx;
      const x = (sphereX + (ringX - sphereX) * ringMix) * scale;
      const y = (sphereY + (ringY - sphereY) * ringMix) * scale;
      const depth = rz * 0.5 + 0.5;
      ctx.globalAlpha = (0.12 + depth * 0.8) * this.alpha.value;
      const s = Math.max(1, 1.6 * scale);
      ctx.fillRect(x, y, s, s);
    }
    ctx.globalAlpha = 1;
  }
}
