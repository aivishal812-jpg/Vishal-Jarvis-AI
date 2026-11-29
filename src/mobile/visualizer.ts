export type StageActivityState = 'idle' | 'thinking' | 'listening' | 'speaking';

/** Crisp inline SVG icon library (100% offline, CSP-safe). */
export const ICONS = {
  reactor: `<svg viewBox="0 0 28 28" width="22" height="22" aria-hidden="true" fill="none">
    <polygon points="14,2 24.4,8 24.4,20 14,26 3.6,20 3.6,8" stroke="currentColor" stroke-width="1.5" opacity="0.72"/>
    <circle cx="14" cy="14" r="6.2" stroke="currentColor" stroke-width="1.5" stroke-dasharray="6 3"/>
    <circle cx="14" cy="14" r="2.7" fill="currentColor"/>
  </svg>`,
  memory: `<svg viewBox="0 0 24 24" width="19" height="19" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round">
    <path d="M12 3l1.9 4.6L18.5 9.5l-4.6 1.9L12 16l-1.9-4.6L5.5 9.5l4.6-1.9L12 3z"/>
    <path d="M19 15l.9 2.1L22 18l-2.1.9L19 21l-.9-2.1L16 18l2.1-.9L19 15z" opacity="0.75"/>
  </svg>`,
  theme: `<svg viewBox="0 0 24 24" width="19" height="19" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round">
    <circle cx="12" cy="12" r="4"/>
    <path d="M12 2v2.2M12 19.8V22M4.93 4.93l1.55 1.55M17.52 17.52l1.55 1.55M2 12h2.2M19.8 12H22M4.93 19.07l1.55-1.55M17.52 6.48l1.55-1.55"/>
  </svg>`,
  settings: `<svg viewBox="0 0 24 24" width="19" height="19" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.75" stroke-linecap="round" stroke-linejoin="round">
    <circle cx="12" cy="12" r="3"/>
    <path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09a1.65 1.65 0 0 0-1-1.51 1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09a1.65 1.65 0 0 0 1.51-1 1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33h.08a1.65 1.65 0 0 0 1-1.51V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82v.08a1.65 1.65 0 0 0 1.51 1H21a2 2 0 1 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1z"/>
  </svg>`,
  close: `<svg viewBox="0 0 24 24" width="18" height="18" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M6 6l12 12M18 6L6 18"/></svg>`,
  send: `<svg viewBox="0 0 24 24" width="19" height="19" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 19V5"/><path d="M5.5 11.5L12 5l6.5 6.5"/></svg>`,
  mic: `<svg viewBox="0 0 24 24" width="18" height="18" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><rect x="9" y="2.5" width="6" height="11.5" rx="3"/><path d="M5 10.5v1.5a7 7 0 0 0 14 0v-1.5M12 19v3M8.5 22h7"/></svg>`,
  camera: `<svg viewBox="0 0 24 24" width="18" height="18" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M4 8.5h3l1.8-3h6.4l1.8 3h3a1.5 1.5 0 0 1 1.5 1.5v8.5A1.5 1.5 0 0 1 20 20H4a1.5 1.5 0 0 1-1.5-1.5V10A1.5 1.5 0 0 1 4 8.5z"/><circle cx="12" cy="14" r="3.2"/></svg>`,
  search: `<svg viewBox="0 0 24 24" width="14" height="14" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><circle cx="11" cy="11" r="7"/><path d="M20 20l-3.8-3.8"/></svg>`,
  history: `<svg viewBox="0 0 24 24" width="14" height="14" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M3 12a9 9 0 1 0 3-6.7L3 8"/><path d="M3 3v5h5"/><path d="M12 7v5l3 2"/></svg>`,
  stop: `<svg viewBox="0 0 24 24" width="12" height="12" aria-hidden="true" fill="currentColor"><rect x="5" y="5" width="14" height="14" rx="3"/></svg>`,
  speaker: `<svg viewBox="0 0 24 24" width="13" height="13" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polygon points="11 5 6 9 2 9 2 15 6 15 11 19 11 5"/><path d="M15.5 8.5a5 5 0 0 1 0 7"/><path d="M18.8 5.5a9 9 0 0 1 0 13"/></svg>`,
  copy: `<svg viewBox="0 0 24 24" width="12" height="12" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="9" y="9" width="13" height="13" rx="2.5"/><path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1"/></svg>`,
  retry: `<svg viewBox="0 0 24 24" width="12" height="12" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M21 12a9 9 0 1 1-2.64-6.36"/><polyline points="21 3 21 9 15 9"/></svg>`,
  wave: `<svg viewBox="0 0 24 24" width="13" height="13" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M18 11V6a2 2 0 0 0-4 0v4"/><path d="M14 10V4a2 2 0 0 0-4 0v6"/><path d="M10 10.5V6a2 2 0 0 0-4 0v8a6 6 0 0 0 12 0v-3"/></svg>`,
  sit: `<svg viewBox="0 0 24 24" width="13" height="13" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><circle cx="10" cy="5" r="2"/><path d="M9 9v5h6l2 5"/><path d="M6 12v6h7"/></svg>`,
  stand: `<svg viewBox="0 0 24 24" width="13" height="13" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="4.5" r="2"/><path d="M12 8v7m0-5l-4 3m4-3l4 3m-4 2l-2.5 6m2.5-6l2.5 6"/></svg>`,
  smile: `<svg viewBox="0 0 24 24" width="13" height="13" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round"><circle cx="12" cy="12" r="9"/><path d="M8.5 14.5a4 4 0 0 0 7 0"/><circle cx="9" cy="10" r="1" fill="currentColor" stroke="none"/><circle cx="15" cy="10" r="1" fill="currentColor" stroke="none"/></svg>`,
  frame: `<svg viewBox="0 0 24 24" width="13" height="13" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round"><path d="M4 9V6a2 2 0 0 1 2-2h3M15 4h3a2 2 0 0 1 2 2v3M20 15v3a2 2 0 0 1-2 2h-3M9 20H6a2 2 0 0 1-2-2v-3"/><circle cx="12" cy="12" r="2.5"/></svg>`,
  torch: `<svg viewBox="0 0 24 24" width="13" height="13" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><polygon points="13 2 4 14 11.5 14 10.5 22 20 10 12.5 10 13 2"/></svg>`,
  wifi: `<svg viewBox="0 0 24 24" width="13" height="13" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round"><path d="M5 12.55a11 11 0 0 1 14.08 0"/><path d="M8.53 16.11a6 6 0 0 1 6.95 0"/><circle cx="12" cy="19.5" r="1.1" fill="currentColor" stroke="none"/></svg>`,
  chat: `<svg viewBox="0 0 24 24" width="13" height="13" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M21 11.5a8.38 8.38 0 0 1-.9 3.8 8.5 8.5 0 0 1-7.6 4.7 8.38 8.38 0 0 1-3.8-.9L3 21l1.9-5.7a8.38 8.38 0 0 1-.9-3.8 8.5 8.5 0 0 1 4.7-7.6 8.38 8.38 0 0 1 3.8-.9h.5a8.48 8.48 0 0 1 8 8v.5z"/></svg>`,
  battery: `<svg viewBox="0 0 24 24" width="13" height="13" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><rect x="2" y="7" width="17" height="10" rx="2"/><path d="M22 10.5v3"/><path d="M6 12h7"/></svg>`,
  alarm: `<svg viewBox="0 0 24 24" width="13" height="13" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="13" r="8"/><path d="M12 9v4l2.5 2"/><path d="M5 3L2 6M19 3l3 3"/></svg>`,
  trash: `<svg viewBox="0 0 24 24" width="13" height="13" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M6 6l12 12M18 6L6 18"/></svg>`,
  hudRings: `<svg class="hud-rings" viewBox="0 0 320 320" aria-hidden="true" fill="none">
    <defs>
      <linearGradient id="vj-arc-a" x1="0%" y1="0%" x2="100%" y2="100%">
        <stop offset="0%" stop-color="#00E5FF" stop-opacity="0.72"/>
        <stop offset="50%" stop-color="#3B82F6" stop-opacity="0.22"/>
        <stop offset="100%" stop-color="#00E5FF" stop-opacity="0.05"/>
      </linearGradient>
      <linearGradient id="vj-arc-b" x1="100%" y1="0%" x2="0%" y2="100%">
        <stop offset="0%" stop-color="#38BDF8" stop-opacity="0.65"/>
        <stop offset="100%" stop-color="#00E5FF" stop-opacity="0.08"/>
      </linearGradient>
    </defs>
    <g class="hud-ring-outer">
      <circle cx="160" cy="160" r="144" stroke="url(#vj-arc-a)" stroke-width="1.2" stroke-dasharray="14 8 3 8"/>
      <circle cx="160" cy="160" r="136" stroke="currentColor" stroke-opacity="0.14" stroke-width="0.8"/>
    </g>
    <g class="hud-ring-mid">
      <circle cx="160" cy="160" r="114" stroke="url(#vj-arc-b)" stroke-width="1.8" stroke-dasharray="48 26 18 26"/>
      <circle cx="160" cy="160" r="96" stroke="currentColor" stroke-opacity="0.16" stroke-width="0.9" stroke-dasharray="2 10"/>
    </g>
    <circle class="hud-sonar hud-sonar-1" cx="160" cy="160" r="88" stroke="#00E5FF" stroke-width="1.2"/>
    <circle class="hud-sonar hud-sonar-2" cx="160" cy="160" r="88" stroke="#38BDF8" stroke-width="1"/>
  </svg>`,
} as const;

/**
 * Lightweight, zero-idle-CPU glowing voice waveform renderer.
 * Reads live audio frequency bins from Web Audio AnalyserNode when available,
 * and falls back to a smooth harmonic wave during TTS or thinking states.
 */
export class VoiceWaveform {
  private readonly ctx: CanvasRenderingContext2D | null;
  private raf = 0;
  private state: StageActivityState = 'idle';
  private inputAnalyser: AnalyserNode | null = null;
  private outputAnalyser: AnalyserNode | null = null;
  private bins: Uint8Array<ArrayBuffer> | null = null;
  private readonly bars = 28;
  private readonly levels = new Float32Array(28);
  private phase = 0;

  constructor(private readonly canvas: HTMLCanvasElement, private readonly host: HTMLElement) {
    this.ctx = canvas.getContext('2d');
  }

  update(
    state: StageActivityState,
    inputAnalyser?: AnalyserNode | null,
    outputAnalyser?: AnalyserNode | null,
  ): void {
    this.state = state;
    if (inputAnalyser !== undefined) this.inputAnalyser = inputAnalyser;
    if (outputAnalyser !== undefined) this.outputAnalyser = outputAnalyser;
    const active = state !== 'idle';
    this.host.classList.toggle('active', active);
    if (active) this.start();
    else this.stop();
  }

  private start(): void {
    if (this.raf) return;
    if (document.documentElement.dataset.motion === 'reduced') {
      this.drawStatic();
      return;
    }
    this.raf = requestAnimationFrame(this.tick);
  }

  stop(): void {
    if (this.raf) cancelAnimationFrame(this.raf);
    this.raf = 0;
    this.clear();
  }

  private resizeIfNeeded(): { w: number; h: number } {
    const rect = this.canvas.getBoundingClientRect();
    const w = Math.max(120, Math.round(rect.width || 220));
    const h = Math.max(28, Math.round(rect.height || 34));
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    const pw = Math.round(w * dpr);
    const ph = Math.round(h * dpr);
    if (this.canvas.width !== pw || this.canvas.height !== ph) {
      this.canvas.width = pw;
      this.canvas.height = ph;
    }
    if (this.ctx) this.ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    return { w, h };
  }

  private clear(): void {
    if (!this.ctx) return;
    const { w, h } = this.resizeIfNeeded();
    this.ctx.clearRect(0, 0, w, h);
  }

  private drawStatic(): void {
    for (let i = 0; i < this.bars; i++) {
      const center = 1 - Math.abs((i / (this.bars - 1)) * 2 - 1);
      this.levels[i] = 0.25 + center * 0.45;
    }
    this.renderBars();
  }

  private tick = (): void => {
    this.raf = 0;
    if (this.state === 'idle' || document.hidden) return;
    this.phase += this.state === 'speaking' ? 0.16 : this.state === 'listening' ? 0.1 : 0.08;

    const analyser = this.state === 'speaking' ? this.outputAnalyser : this.state === 'listening' ? this.inputAnalyser : null;
    let hasLiveSignal = false;
    if (analyser && analyser.frequencyBinCount > 0) {
      if (!this.bins || this.bins.length !== analyser.frequencyBinCount) {
        this.bins = new Uint8Array(new ArrayBuffer(analyser.frequencyBinCount));
      }
      analyser.getByteFrequencyData(this.bins);
      let energy = 0;
      const limit = Math.min(this.bins.length, 48);
      for (let i = 1; i < limit; i++) energy += this.bins[i];
      if (energy > 120) {
        hasLiveSignal = true;
        const half = this.bars / 2;
        for (let i = 0; i < this.bars; i++) {
          const dist = Math.abs(i - half + 0.5) / half;
          const binIndex = Math.min(this.bins.length - 1, Math.floor(2 + dist * 26));
          const raw = this.bins[binIndex] / 255;
          const target = Math.max(0.12, Math.min(1, raw * 1.25 * (1 - dist * 0.25)));
          this.levels[i] += (target - this.levels[i]) * 0.35;
        }
      }
    }

    if (!hasLiveSignal) {
      for (let i = 0; i < this.bars; i++) {
        const norm = (i / (this.bars - 1)) * 2 - 1;
        const envelope = Math.max(0.18, 1 - norm * norm * 0.85);
        const speed = this.state === 'speaking' ? 1.45 : this.state === 'listening' ? 0.8 : 0.65;
        const wave =
          Math.sin(this.phase * speed + i * 0.48) * 0.5 +
          Math.sin(this.phase * (speed * 1.7) - i * 0.31) * 0.3 +
          0.5;
        const amp = this.state === 'speaking' ? 0.88 : this.state === 'listening' ? 0.48 : 0.42;
        const target = Math.max(0.12, Math.min(1, 0.14 + wave * amp * envelope));
        this.levels[i] += (target - this.levels[i]) * 0.24;
      }
    }

    this.renderBars();
    this.raf = requestAnimationFrame(this.tick);
  };

  private renderBars(): void {
    const ctx = this.ctx;
    if (!ctx) return;
    const { w, h } = this.resizeIfNeeded();
    ctx.clearRect(0, 0, w, h);

    const isLight = document.documentElement.dataset.theme === 'light';
    const grad = ctx.createLinearGradient(0, 0, w, 0);
    if (this.state === 'speaking') {
      grad.addColorStop(0, isLight ? '#0284C7' : '#3B82F6');
      grad.addColorStop(0.5, isLight ? '#06B6D4' : '#00E5FF');
      grad.addColorStop(1, isLight ? '#0284C7' : '#3B82F6');
    } else if (this.state === 'thinking') {
      grad.addColorStop(0, isLight ? '#0369A1' : '#2563EB');
      grad.addColorStop(0.5, isLight ? '#0891B2' : '#38BDF8');
      grad.addColorStop(1, isLight ? '#0369A1' : '#2563EB');
    } else {
      grad.addColorStop(0, isLight ? '#0891B2' : '#0EA5E9');
      grad.addColorStop(0.5, isLight ? '#06B6D4' : '#00E5FF');
      grad.addColorStop(1, isLight ? '#0891B2' : '#0EA5E9');
    }

    const gap = 3;
    const barW = Math.max(2.2, (w - gap * (this.bars - 1)) / this.bars);
    const midY = h / 2;
    ctx.fillStyle = grad;
    ctx.shadowColor = isLight ? 'rgba(6, 182, 212, 0.28)' : 'rgba(0, 229, 255, 0.6)';
    ctx.shadowBlur = isLight ? 4 : 8;

    for (let i = 0; i < this.bars; i++) {
      const barH = Math.max(4, this.levels[i] * (h - 6));
      const x = i * (barW + gap);
      const y = midY - barH / 2;
      const r = barW / 2;
      ctx.beginPath();
      ctx.roundRect(x, y, barW, barH, r);
      ctx.fill();
    }
    ctx.shadowBlur = 0;
  }
}
