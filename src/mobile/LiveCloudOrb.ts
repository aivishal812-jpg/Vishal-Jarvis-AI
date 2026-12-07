import type { StageActivityState } from './visualizer';

export interface OrbFrameInput {
  activity?: 'idle' | 'listening' | 'thinking' | 'talking';
  inputAnalyser?: AnalyserNode | null;
  outputAnalyser?: AnalyserNode | null;
}

export interface OrbOptions {
  safeMode?: boolean;
  quality?: string;
}

const VERTEX_SHADER = `
attribute vec2 aPos;
varying vec2 vUv;
void main() {
  vUv = aPos;
  gl_Position = vec4(aPos, 0.0, 1.0);
}
`;

// Exact 3D volumetric swirling cobalt-blue & luminous pearl-white cloud sphere
// with premultiplied alpha output and soft atmospheric glow halo.
const FRAGMENT_SHADER = `
#ifdef GL_FRAGMENT_PRECISION_HIGH
precision highp float;
#else
precision mediump float;
#endif
varying vec2 vUv;
uniform float uTime;
uniform float uEnergy;
uniform float uActive;
uniform float uTap;
uniform float uBrightness;

vec3 mod289(vec3 x) { return x - floor(x * (1.0 / 289.0)) * 289.0; }
vec4 mod289(vec4 x) { return x - floor(x * (1.0 / 289.0)) * 289.0; }
vec4 permute(vec4 x) { return mod289(((x * 34.0) + 1.0) * x); }
vec4 taylorInvSqrt(vec4 r) { return 1.79284291400159 - 0.85373472095314 * r; }

float snoise(vec3 v) {
  const vec2 C = vec2(1.0 / 6.0, 1.0 / 3.0);
  const vec4 D = vec4(0.0, 0.5, 1.0, 2.0);
  vec3 i  = floor(v + dot(v, C.yyy));
  vec3 x0 = v - i + dot(i, C.xxx);
  vec3 g = step(x0.yzx, x0.xyz);
  vec3 l = 1.0 - g;
  vec3 i1 = min(g.xyz, l.zxy);
  vec3 i2 = max(g.xyz, l.zxy);
  vec3 x1 = x0 - i1 + C.xxx;
  vec3 x2 = x0 - i2 + C.yyy;
  vec3 x3 = x0 - D.yyy;
  i = mod289(i);
  vec4 p = permute(permute(permute(
             i.z + vec4(0.0, i1.z, i2.z, 1.0))
           + i.y + vec4(0.0, i1.y, i2.y, 1.0))
           + i.x + vec4(0.0, i1.x, i2.x, 1.0));
  float n_ = 0.142857142857;
  vec3 ns = n_ * D.wyz - D.xzx;
  vec4 j = p - 49.0 * floor(p * ns.z * ns.z);
  vec4 x_ = floor(j * ns.z);
  vec4 y_ = floor(j - 7.0 * x_);
  vec4 x = x_ * ns.x + ns.yyyy;
  vec4 y = y_ * ns.x + ns.yyyy;
  vec4 h = 1.0 - abs(x) - abs(y);
  vec4 b0 = vec4(x.xy, y.xy);
  vec4 b1 = vec4(x.zw, y.zw);
  vec4 s0 = floor(b0) * 2.0 + 1.0;
  vec4 s1 = floor(b1) * 2.0 + 1.0;
  vec4 sh = -step(h, vec4(0.0));
  vec4 a0 = b0.xzyw + s0.xzyw * sh.xxyy;
  vec4 a1 = b1.xzyw + s1.xzyw * sh.zzww;
  vec3 p0 = vec3(a0.xy, h.x);
  vec3 p1 = vec3(a0.zw, h.y);
  vec3 p2 = vec3(a1.xy, h.z);
  vec3 p3 = vec3(a1.zw, h.w);
  vec4 norm = taylorInvSqrt(vec4(dot(p0,p0), dot(p1,p1), dot(p2,p2), dot(p3,p3)));
  p0 *= norm.x; p1 *= norm.y; p2 *= norm.z; p3 *= norm.w;
  vec4 m = max(0.6 - vec4(dot(x0,x0), dot(x1,x1), dot(x2,x2), dot(x3,x3)), 0.0);
  m = m * m;
  return 42.0 * dot(m * m, vec4(dot(p0,x0), dot(p1,x1), dot(p2,x2), dot(p3,x3)));
}

float fbm2(vec3 p) {
  return 0.62 * snoise(p) + 0.38 * snoise(p * 2.03 + vec3(13.7, -9.2, 5.4));
}

float fbm3(vec3 p) {
  float v = 0.54 * snoise(p);
  p = p * 2.02 + vec3(13.7, -9.2, 5.4);
  v += 0.28 * snoise(p);
  p = p * 2.04 + vec3(-7.3, 11.1, -4.8);
  v += 0.14 * snoise(p);
  return v;
}

void main() {
  // Smooth organic breathing + voice energy expansion + subtle tap spring
  float breath = 1.0 + sin(uTime * 1.45) * 0.012 + uEnergy * 0.055 - uTap * 0.05;
  vec2 p = vUv / (0.82 * breath);
  float r2 = dot(p, p);
  float r = sqrt(r2);

  // Crisp anti-aliased sphere mask and luminous atmospheric aura
  float sphereMask = smoothstep(1.010, 0.986, r);
  float haloEdgeFade = smoothstep(1.20, 0.98, r);
  float halo = exp(-max(r - 0.95, 0.0) * 5.2) * haloEdgeFade * (0.16 + uActive * 0.24 + uEnergy * 0.26);
  vec3 haloColor = vec3(0.32, 0.66, 1.0) * halo;

  if (sphereMask <= 0.0005 && halo <= 0.001) {
    gl_FragColor = vec4(0.0, 0.0, 0.0, 0.0);
    return;
  }

  // Project onto 3D hemisphere normal for true spherical cloud curvature
  float z = sqrt(max(0.0, 1.0 - min(r2, 0.9999)));
  vec3 n = vec3(p.x, p.y, z);

  // Smooth diagonal swirling motion matching the 3D volumetric cloud orb
  float t = uTime * 0.34;
  float ca = cos(t * 0.24), sa = sin(t * 0.24);
  vec3 sp = vec3(
    n.x * ca - n.z * sa,
    n.y,
    n.x * sa + n.z * ca
  );

  // Domain-warped billowing 3D cloud fluid currents
  vec3 flow1 = vec3(t * 0.56, -t * 0.34, t * 0.22);
  vec3 q = vec3(
    fbm2(sp * 1.32 + flow1),
    fbm2(sp * 1.32 - flow1 * 0.8 + vec3(4.1, 2.3, 1.7)),
    snoise(sp * 1.12 + vec3(-2.6, t * 0.30, 3.1))
  );

  vec3 flow2 = vec3(-t * 0.40, t * 0.46, -t * 0.20);
  float cloudNoise = fbm3(sp * 1.48 + q * (0.88 + uEnergy * 0.46) + flow2);
  float fineMist = snoise(sp * 2.85 - q * 0.55 + vec3(t * 0.52, t * 0.24, -t * 0.28));

  // Rich diagonal cobalt-sky blue upper-left -> billowing luminous white clouds lower-right
  float diag = clamp(0.46 + (p.x * 0.48 - p.y * 0.54), 0.0, 1.0);
  float cloudMix = clamp(diag * 0.82 + cloudNoise * 0.54 + fineMist * 0.14 + 0.08, 0.0, 1.0);
  float highlightBand = smoothstep(0.54, 0.93, cloudMix);
  float pureCrest = smoothstep(0.74, 1.0, cloudMix + uEnergy * 0.12);

  vec3 deepSky    = vec3(0.14, 0.44, 0.99);
  vec3 midSky     = vec3(0.34, 0.66, 1.00);
  vec3 softCloud  = vec3(0.74, 0.88, 1.00);
  vec3 whiteCloud = vec3(0.98, 0.995, 1.00);

  vec3 col = mix(deepSky, midSky, smoothstep(0.05, 0.48, cloudMix));
  col = mix(col, softCloud, smoothstep(0.34, 0.72, cloudMix));
  col = mix(col, whiteCloud, highlightBand);
  col += vec3(0.08, 0.10, 0.14) * pureCrest;

  // Soft 3D spherical depth shading & luminous translucent rim
  float limb = pow(1.0 - z, 2.1);
  col = mix(col, deepSky * 0.86, limb * 0.22 * (1.0 - diag));
  col += vec3(0.16, 0.30, 0.50) * limb * (0.18 + uActive * 0.22);

  col *= (0.95 + uActive * 0.08 + uEnergy * 0.14) * uBrightness;
  col = clamp(col, 0.0, 1.0);

  vec3 finalRgb = mix(haloColor, col, sphereMask);
  float finalAlpha = max(sphereMask, clamp(halo * 1.45, 0.0, 1.0));
  gl_FragColor = vec4(finalRgb * finalAlpha, finalAlpha);
}
`;

export class LiveCloudOrb {
  private host: HTMLElement;
  private canvas: HTMLCanvasElement;
  private gl: WebGLRenderingContext | null = null;
  private ctx2d: CanvasRenderingContext2D | null = null;
  private program: WebGLProgram | null = null;
  private buffer: WebGLBuffer | null = null;
  private uTime: WebGLUniformLocation | null = null;
  private uEnergy: WebGLUniformLocation | null = null;
  private uActive: WebGLUniformLocation | null = null;
  private uTap: WebGLUniformLocation | null = null;
  private uBrightness: WebGLUniformLocation | null = null;

  private safeMode: boolean;
  private quality: string;
  private raf = 0;
  private running = false;
  private lastTs = 0;
  private simTime = 0;
  private smoothEnergy = 0;
  private smoothActive = 0;
  private tapImpulse = 0;
  private brightness = 1.0;

  private stageState: StageActivityState = 'idle';
  private inputAnalyser: AnalyserNode | null = null;
  private outputAnalyser: AnalyserNode | null = null;
  private audioBuf = new Uint8Array(128);
  private cssWidth = 280;
  private cssHeight = 280;
  private width = 280;
  private height = 280;

  private onContextLost = (event: Event) => {
    event.preventDefault();
    this.safeMode = true;
    this.switchToCanvas2D();
  };

  constructor(host: HTMLElement, options: OrbOptions = {}) {
    this.host = host;
    this.safeMode = !!options.safeMode;
    this.quality = options.quality || 'low';
    this.canvas = this.mountFreshCanvas();
    this.initRenderer();
  }

  private mountFreshCanvas(): HTMLCanvasElement {
    const canvas = document.createElement('canvas');
    this.host.replaceChildren(canvas);
    return canvas;
  }

  private initRenderer() {
    this.releaseWebGL();
    this.ctx2d = null;
    if (this.safeMode) {
      this.ctx2d = this.canvas.getContext('2d', { alpha: true });
      return;
    }
    try {
      // Always prefer the exact 3D volumetric WebGL cloud orb.
      // Use antialias:false + premultipliedAlpha:true for Chromium WebView stability.
      const gl = this.canvas.getContext('webgl', {
        alpha: true,
        antialias: false,
        depth: false,
        stencil: false,
        premultipliedAlpha: true,
        powerPreference: 'default',
      });
      if (!gl) {
        this.switchToCanvas2D();
        return;
      }
      const vs = this.compile(gl, gl.VERTEX_SHADER, VERTEX_SHADER);
      const fs = this.compile(gl, gl.FRAGMENT_SHADER, FRAGMENT_SHADER);
      if (!vs || !fs) {
        if (vs) gl.deleteShader(vs);
        if (fs) gl.deleteShader(fs);
        this.switchToCanvas2D();
        return;
      }
      const prog = gl.createProgram();
      if (!prog) {
        gl.deleteShader(vs);
        gl.deleteShader(fs);
        this.switchToCanvas2D();
        return;
      }
      gl.attachShader(prog, vs);
      gl.attachShader(prog, fs);
      gl.linkProgram(prog);
      gl.deleteShader(vs);
      gl.deleteShader(fs);
      if (!gl.getProgramParameter(prog, gl.LINK_STATUS)) {
        gl.deleteProgram(prog);
        this.switchToCanvas2D();
        return;
      }
      const buf = gl.createBuffer();
      gl.bindBuffer(gl.ARRAY_BUFFER, buf);
      gl.bufferData(
        gl.ARRAY_BUFFER,
        new Float32Array([-1, -1, 1, -1, -1, 1, -1, 1, 1, -1, 1, 1]),
        gl.STATIC_DRAW
      );
      const aPos = gl.getAttribLocation(prog, 'aPos');
      gl.enableVertexAttribArray(aPos);
      gl.vertexAttribPointer(aPos, 2, gl.FLOAT, false, 0, 0);

      this.canvas.addEventListener('webglcontextlost', this.onContextLost, false);
      this.gl = gl;
      this.program = prog;
      this.buffer = buf;
      this.uTime = gl.getUniformLocation(prog, 'uTime');
      this.uEnergy = gl.getUniformLocation(prog, 'uEnergy');
      this.uActive = gl.getUniformLocation(prog, 'uActive');
      this.uTap = gl.getUniformLocation(prog, 'uTap');
      this.uBrightness = gl.getUniformLocation(prog, 'uBrightness');
    } catch {
      this.switchToCanvas2D();
    }
  }

  /** Replace the canvas before acquiring 2D context (HTML5 forbids getContext('2d') on a WebGL canvas). */
  private switchToCanvas2D() {
    this.releaseWebGL();
    this.canvas = this.mountFreshCanvas();
    this.ctx2d = this.canvas.getContext('2d', { alpha: true });
    this.applyCanvasSize();
  }

  private releaseWebGL() {
    if (this.canvas) {
      this.canvas.removeEventListener('webglcontextlost', this.onContextLost, false);
    }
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
    this.uTime = null;
    this.uEnergy = null;
    this.uActive = null;
    this.uTap = null;
    this.uBrightness = null;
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

  setQuality(quality: string, safeMode = this.safeMode) {
    const nextQuality = quality || 'low';
    const nextSafe = !!safeMode;
    const changedRenderer = nextSafe !== this.safeMode;
    this.quality = nextQuality;
    this.safeMode = nextSafe;
    if (changedRenderer) {
      const wasRunning = this.running;
      this.stop();
      this.canvas = this.mountFreshCanvas();
      this.initRenderer();
      this.applyCanvasSize();
      if (wasRunning) this.start();
    } else {
      this.applyCanvasSize();
    }
  }

  setBrightness(value: number) {
    this.brightness = Math.max(0.7, Math.min(1.25, value));
  }

  triggerTap() {
    this.tapImpulse = 1.0;
  }

  setState(state: StageActivityState, inputAnalyser?: AnalyserNode | null, outputAnalyser?: AnalyserNode | null) {
    this.stageState = state;
    if (inputAnalyser !== undefined) this.inputAnalyser = inputAnalyser;
    if (outputAnalyser !== undefined) this.outputAnalyser = outputAnalyser;
  }

  setFrameInput(input: OrbFrameInput) {
    if (input.activity === 'talking') this.stageState = 'speaking';
    else if (input.activity === 'listening') this.stageState = 'listening';
    else if (input.activity === 'thinking') this.stageState = 'thinking';
    else if (input.activity === 'idle') this.stageState = 'idle';
    if (input.inputAnalyser !== undefined) this.inputAnalyser = input.inputAnalyser;
    if (input.outputAnalyser !== undefined) this.outputAnalyser = input.outputAnalyser;
  }

  resize(cssWidth: number, cssHeight: number) {
    this.cssWidth = Math.max(120, cssWidth || 280);
    this.cssHeight = Math.max(120, cssHeight || 280);
    this.applyCanvasSize();
  }

  private applyCanvasSize() {
    const size = Math.max(120, Math.min(this.cssWidth, this.cssHeight));
    const maxDim = this.quality === 'high' ? 420 : this.quality === 'balanced' ? 352 : 300;
    const dpr = Math.min(window.devicePixelRatio || 1, 1.5);
    const dim = Math.min(maxDim, Math.round(size * dpr));
    this.width = dim;
    this.height = dim;
    if (this.canvas.width !== this.width || this.canvas.height !== this.height) {
      this.canvas.width = this.width;
      this.canvas.height = this.height;
    }
    if (this.gl && !this.gl.isContextLost()) {
      this.gl.viewport(0, 0, this.width, this.height);
    }
  }

  start() {
    if (this.running) return;
    this.running = true;
    this.lastTs = performance.now();
    this.raf = requestAnimationFrame(this.frame);
  }

  stop() {
    this.running = false;
    if (this.raf) {
      cancelAnimationFrame(this.raf);
      this.raf = 0;
    }
  }

  dispose() {
    this.stop();
    this.releaseWebGL();
    this.ctx2d = null;
  }

  get diagnostics() {
    return {
      renderer: this.gl ? 'webgl-3d-cloud-orb-60fps' : 'canvas2d-cloud-orb-fallback',
      safeMode: this.safeMode,
      quality: this.quality,
      state: this.stageState,
      width: this.width,
      height: this.height,
    };
  }

  private sampleAudioLevel(): number {
    const analyser = this.stageState === 'speaking'
      ? (this.outputAnalyser || this.inputAnalyser)
      : (this.inputAnalyser || this.outputAnalyser);
    if (analyser) {
      try {
        analyser.getByteTimeDomainData(this.audioBuf);
        let sum = 0;
        for (let i = 0; i < this.audioBuf.length; i++) {
          const v = (this.audioBuf[i] - 128) / 128;
          sum += v * v;
        }
        const rms = Math.sqrt(sum / this.audioBuf.length);
        return Math.min(1, rms * 3.8);
      } catch { /* fallback below */ }
    }
    if (this.stageState === 'speaking') {
      return 0.34 + 0.24 * Math.sin(this.simTime * 5.2) + 0.14 * Math.sin(this.simTime * 8.7);
    }
    if (this.stageState === 'listening') {
      return 0.18 + 0.08 * Math.sin(this.simTime * 3.1);
    }
    if (this.stageState === 'thinking') {
      return 0.26 + 0.10 * Math.sin(this.simTime * 4.4);
    }
    return 0.0;
  }

  private frame = (ts: number) => {
    if (!this.running) return;
    const dt = Math.min(0.05, Math.max(0.001, (ts - this.lastTs) / 1000));
    this.lastTs = ts;

    const reduced = document.documentElement.dataset.motion === 'reduced';
    const targetActive = this.stageState === 'idle' ? 0.0 : 1.0;
    const targetEnergy = reduced ? 0.0 : this.sampleAudioLevel();

    const speed = this.stageState === 'speaking' ? 1.85 : this.stageState === 'thinking' ? 1.65 : this.stageState === 'listening' ? 1.35 : 0.85;
    this.simTime += dt * (reduced ? 0.2 : speed);
    this.smoothActive += (targetActive - this.smoothActive) * Math.min(1, dt * 6.0);
    this.smoothEnergy += (targetEnergy - this.smoothEnergy) * Math.min(1, dt * 10.0);
    this.tapImpulse = Math.max(0, this.tapImpulse - dt * 5.2);

    if (this.gl && this.program) {
      if (this.gl.isContextLost()) {
        this.switchToCanvas2D();
      } else {
        const gl = this.gl;
        gl.clearColor(0, 0, 0, 0);
        gl.clear(gl.COLOR_BUFFER_BIT);
        gl.useProgram(this.program);
        gl.uniform1f(this.uTime, this.simTime);
        gl.uniform1f(this.uEnergy, this.smoothEnergy);
        gl.uniform1f(this.uActive, this.smoothActive);
        gl.uniform1f(this.uTap, this.tapImpulse);
        gl.uniform1f(this.uBrightness, this.brightness);
        gl.drawArrays(gl.TRIANGLES, 0, 6);
      }
    } else if (this.ctx2d) {
      this.drawFallback2D(this.ctx2d);
    }

    this.raf = requestAnimationFrame(this.frame);
  };

  /** Emergency 2D fallback used only if WebGL is unavailable or context is lost. */
  private drawFallback2D(ctx: CanvasRenderingContext2D) {
    const w = this.width;
    const h = this.height;
    const cx = w * 0.5;
    const cy = h * 0.5;
    const t = this.simTime;
    const energy = this.smoothEnergy;
    const active = this.smoothActive;

    const scale = 1 + Math.sin(t * 1.45) * 0.013 + energy * 0.052 - this.tapImpulse * 0.05;
    const radius = Math.min(w, h) * 0.42 * scale;
    ctx.clearRect(0, 0, w, h);

    const aura = ctx.createRadialGradient(cx, cy, radius * 0.92, cx, cy, radius * 1.18);
    aura.addColorStop(0, `rgba(74, 154, 255, ${(0.22 + active * 0.2).toFixed(3)})`);
    aura.addColorStop(1, 'rgba(41, 117, 252, 0)');
    ctx.fillStyle = aura;
    ctx.beginPath();
    ctx.arc(cx, cy, radius * 1.18, 0, Math.PI * 2);
    ctx.fill();

    ctx.save();
    ctx.beginPath();
    ctx.arc(cx, cy, radius, 0, Math.PI * 2);
    ctx.clip();

    const baseGrad = ctx.createLinearGradient(cx - radius, cy - radius, cx + radius, cy + radius);
    baseGrad.addColorStop(0.0, '#1f67fb');
    baseGrad.addColorStop(0.42, '#4794ff');
    baseGrad.addColorStop(0.75, '#c6e4ff');
    baseGrad.addColorStop(1.0, '#f9fcff');
    ctx.fillStyle = baseGrad;
    ctx.fillRect(cx - radius, cy - radius, radius * 2, radius * 2);

    for (let i = 0; i < 4; i++) {
      const ang = t * (0.45 + i * 0.14) + i * 1.7;
      const ox = cx + Math.cos(ang) * radius * 0.32;
      const oy = cy + Math.sin(ang * 0.85) * radius * 0.28 + radius * 0.14;
      const puff = ctx.createRadialGradient(ox, oy, radius * 0.05, ox, oy, radius * 0.72);
      puff.addColorStop(0, 'rgba(255,255,255,0.78)');
      puff.addColorStop(0.55, 'rgba(184,224,255,0.34)');
      puff.addColorStop(1, 'rgba(41,117,252,0)');
      ctx.fillStyle = puff;
      ctx.fillRect(cx - radius, cy - radius, radius * 2, radius * 2);
    }
    ctx.restore();
  }
}
