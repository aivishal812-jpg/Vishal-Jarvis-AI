import katex from 'katex';
import 'katex/dist/katex.min.css';
import mermaid from 'mermaid';
import { mountMathGrapher } from './MathGrapher';
import { ProjectVault } from './ProjectVault';
import { createStudioEditor, type StudioEditor } from './studio/editor';
import { DEVICE_PRESETS, fitStage, nextZoom, type DevicePreset } from './studio/previewMath';
import {
  parseFiles, serializeFiles, splitHtml, inlineFiles, fileLanguage, validFileName,
  type ProjectFile,
} from './studio/projectFiles';
import { t, uiLang, type UiLang } from './studio/strings';
import {
  PREVIEW_RESUME_MESSAGE, PREVIEW_SUSPEND_MESSAGE, injectPreviewAudioShim,
} from './studio/previewAudio';
import { buildSelfCheckReport, capturePreviewFrame, type SelfCheckReport } from './studio/selfCheck';
import {
  SelfTestController, isCaptureUsable, selfTestContentKey,
  type SelfTestState, type SelfTestVerdict,
} from './studio/selfTest';

export interface FlashcardItem { front: string; back: string }
export interface QuizItem { q: string; options: string[]; answer: number; explain?: string }
export interface ChartItem { label: string; value: number }

export interface CanvasPayload {
  kind: 'code' | 'html' | 'python' | 'diagram' | 'math' | 'graph' | 'flashcards' | 'quiz' | 'chart';
  title: string;
  language?: string;
  content?: string;
  previewUrl?: string;
  items?: unknown[];
  projectId?: string;
  versionNote?: string;
}

export interface CanvasActions {
  onCopy: (text: string) => void;
  onShare: (text: string) => void;
  onExportHtml?: (title: string, html: string) => void;
  onExportZip?: (title: string, html: string) => void;
  onStageHtml?: (html: string) => string;
  onStagePython?: (code: string) => string;
  onSavePng?: (dataUrl: string, filename: string) => void;
  onSaveVideo?: (dataUrl: string, filename: string) => void;
  onLaunchAr?: (glbUrl: string, title: string) => void;
  onStudio3dBridge?: (reqId: string, action: string, payload: Record<string, unknown>) => void;
  onAutoFix?: (title: string, html: string, errors: string[]) => void;
  /**
   * Self-test-before-delivery fix: targeted patch for the exact problems
   * found by running the preview. Falls back to onAutoFix when absent.
   */
  onSelfTestFix?: (title: string, html: string, prompt: string, reasons: string[]) => void;
  onModifyWithAi?: (title: string, html: string, instruction: string) => void;
  onArchitectBuild?: (title: string, prompt: string) => void;
  onCancelCoding?: () => void;
  onRetryCoding?: () => void;
  onTalkWhileCoding?: () => void;
  onProjectsChanged?: () => void;
  onOpenChange?: (open: boolean) => void;
  /** Selected app language (e.g. en-IN, bn-IN) for Studio UI strings. */
  getLanguage?: () => string;
}

interface ConsoleEntry {
  level: 'log' | 'warn' | 'error';
  message: string;
  time: string;
}

/**
 * Live Interactive HUD & Full-Stack Coding / 3D Game / Math Studio ("Jarvis Canvas").
 * Renders live runnable websites, WebGL2 Three.js 3D games, 2D rigid-body physics games,
 * interactive pan/zoom Math Grapher, live-editable Source Code with instant Re-Run,
 * built-in DevTools Console + FPS meter, Project Version History (v1/v2/v3),
 * Modify-with-AI bar, ZIP/HTML export, syntax-highlighted code, flashcards, quizzes, and charts.
 */
export class JarvisCanvas {
  private readonly dialog: HTMLDialogElement;
  private readonly titleEl: HTMLElement;
  private readonly badgeEl: HTMLElement;
  private readonly bodyEl: HTMLElement;
  private readonly toolbarEl: HTMLElement;
  private readonly actions: CanvasActions;
  private onRuntimeError: ((message: string, line: number) => void) | null = null;
  private onConsoleMessage: ((level: 'log' | 'warn' | 'error', message: string) => void) | null = null;
  private onFpsUpdate: ((fps: number) => void) | null = null;
  private onPreviewReady: (() => void) | null = null;
  private editors: StudioEditor[] = [];
  /** Latest visual self-check of the running preview (blank/black detection). */
  lastSelfCheck: SelfCheckReport | null = null;
  private selfCheckTimer: number | null = null;

  /**
   * Self-test-before-delivery: an HTML preview is run and checked (console
   * errors + captured frame + FPS) before the HUD may say Ready. Failure
   * starts a targeted patch auto-fix (max 2), the redelivered build is
   * retested, and a still-failing build is reported honestly. The
   * controller persists across deliveries of the same project so the
   * retry cap bounds the whole loop. HTML previews only; runs async and
   * never blocks chat or the game.
   */
  private readonly selfTest = new SelfTestController();
  /** Latest self-test verdict for the current/last HTML preview. */
  lastSelfTest: SelfTestVerdict | null = null;
  /** Exact build that already exhausted self-test fixes; never re-fix it. */
  private selfTestFailedKey: string | null = null;
  private selfTestCtx: {
    title: string;
    contentKey: string;
    /** One self-test per open/build: consumed by the first ready signal. */
    armed: boolean;
    fixEnabled: boolean;
    errors: () => string[];
    fps: () => number | null;
    html: () => string;
    setPill: (state: SelfTestState) => void;
    log: (level: 'log' | 'warn' | 'error', message: string) => void;
    showFailure: (verdict: SelfTestVerdict) => void;
  } | null = null;

  get selfTestState(): SelfTestState {
    return this.selfTest.state;
  }

  /**
   * Shortly after the preview reports ready, capture its canvas (via the
   * preview shim) and run the self-test. Reloads/restarts inside the same
   * open only refresh the warn-only visual self-check; auto-fix runs once
   * per open/build.
   */
  private scheduleSelfCheck() {
    const ctx = this.selfTestCtx;
    if (ctx?.armed) ctx.setPill('testing');
    if (this.selfCheckTimer !== null) window.clearTimeout(this.selfCheckTimer);
    this.selfCheckTimer = window.setTimeout(() => {
      this.selfCheckTimer = null;
      const frame = this.activeIframe;
      if (!frame || !this.dialog.open) return;
      const captureSample = async () => {
        const pixels = await capturePreviewFrame(frame).catch(() => null);
        const usable = isCaptureUsable(pixels) ? pixels : null;
        const errors = ctx ? ctx.errors() : [];
        // FPS is meaningless while hidden/code-mode (rAF throttled): omit.
        const fps = ctx && !this.previewInCodeMode && !document.hidden ? ctx.fps() : null;
        const report = usable ? buildSelfCheckReport({ pixels: usable, errors, fps }) : null;
        if (report) this.lastSelfCheck = report;
        return { report, errors, fps };
      };
      if (!ctx || !ctx.armed || this.selfTestCtx !== ctx) {
        // Warn-only refresh (reload/restart/version switch, non-HTML).
        void captureSample().then(sample => {
          if (this.activeIframe !== frame || !sample.report) return;
          if (!sample.report.ok && this.onConsoleMessage) {
            this.onConsoleMessage('warn', `Visual self-check: ${sample.report.issues.join(' ')}`);
          }
        }).catch(() => { /* self-check is best-effort */ });
        return;
      }
      ctx.armed = false;
      const canFix = ctx.fixEnabled && !!(this.actions.onSelfTestFix || this.actions.onAutoFix);
      void this.selfTest.runOnce({
        capture: captureSample,
        maxFixes: canFix ? undefined : 0,
        fix: verdict => {
          const html = ctx.html();
          if (this.actions.onSelfTestFix) {
            this.actions.onSelfTestFix(ctx.title, html, verdict.fixPrompt, [...verdict.reasons]);
          } else if (this.actions.onAutoFix) {
            this.actions.onAutoFix(ctx.title, html, [...verdict.reasons]);
          } else {
            throw new Error('No auto-fix action available');
          }
        },
        onState: (state, verdict, attempts) => {
          if (this.selfTestCtx !== ctx) return;
          ctx.setPill(state);
          if (verdict) this.lastSelfTest = verdict;
          if (state === 'ready' && verdict) {
            this.selfTestFailedKey = null;
            ctx.log('log', `Self-test passed${attempts ? ` after ${attempts} fix${attempts > 1 ? 'es' : ''}` : ''}: no console errors, frame rendering, FPS OK.`);
            for (const warning of verdict.warnings) ctx.log('warn', `Self-test warning: ${warning}`);
          } else if (state === 'fixing' && verdict) {
            ctx.log('warn', `Self-test failed (${verdict.reasons.join(' ')}). Auto-fixing with a targeted patch (attempt ${attempts}/2)…`);
          } else if (state === 'failed' && verdict) {
            this.selfTestFailedKey = ctx.contentKey;
            ctx.log('error', `Self-test still failing after ${attempts} auto-fix attempt${attempts === 1 ? '' : 's'}: ${verdict.reasons.join(' ')}`);
            ctx.showFailure(verdict);
          }
        },
      }).catch(() => { /* self-test is best-effort, never blocks chat */ });
    }, 1500);
  }

  private get lang(): UiLang {
    return uiLang(this.actions.getLanguage?.());
  }
  private activeIframe: HTMLIFrameElement | null = null;
  /** True while Studio shows Code instead of Preview: preview audio stays suspended. */
  private previewInCodeMode = false;
  private liveStream: {
    jobId: string;
    title: string;
    mode: string;
    stage: string;
    message: string;
    code: string;
    lines: number;
    chars: number;
    startedAt: number;
    active: boolean;
    followTail: boolean;
    preEl?: HTMLPreElement;
    codeEl?: HTMLElement;
    cursorEl?: HTMLElement;
    statusEl?: HTMLElement;
    metaEl?: HTMLElement;
    stagePillEl?: HTMLElement;
    followBtn?: HTMLButtonElement;
    stopBtn?: HTMLButtonElement;
    retryBtn?: HTMLButtonElement;
    errBoxEl?: HTMLElement;
    waitTimer?: number;
  } | null = null;

  constructor(dialog: HTMLDialogElement, actions: CanvasActions) {
    this.dialog = dialog;
    this.titleEl = dialog.querySelector('#canvas-title') as HTMLElement;
    this.badgeEl = dialog.querySelector('#canvas-badge') as HTMLElement;
    this.bodyEl = dialog.querySelector('#canvas-body') as HTMLElement;
    this.toolbarEl = dialog.querySelector('#canvas-toolbar') as HTMLElement;
    this.actions = actions;
    this.dialog.addEventListener('click', ev => {
      if (ev.target === this.dialog) this.close();
    });
    this.dialog.addEventListener('close', () => {
      this.resetListeners();
      this.actions.onOpenChange?.(false);
    });
    // Preview audio must not outlive visibility: backgrounding the app (even
    // when background-live voice keeps the WebView running) or hiding the
    // page suspends the game; returning resumes it if Studio is still open.
    document.addEventListener('visibilitychange', () => {
      if (document.hidden) this.suspendPreview();
      else this.resumePreview();
    });
    window.addEventListener('pagehide', () => this.suspendPreview());
    window.addEventListener('myraa:lifecycle', ev => {
      const detail = (ev as CustomEvent<{ active?: boolean }>).detail;
      if (detail?.active === false) this.suspendPreview();
      else if (detail?.active === true && this.dialog.open) this.resumePreview();
    });
    window.addEventListener('myraa:preview-suspend', () => this.suspendPreview());
    window.addEventListener('myraa:preview-resume', () => {
      if (this.dialog.open) this.resumePreview();
    });
    window.addEventListener('message', ev => {
      const data = ev.data as { type?: string; message?: string; line?: number; level?: string; fps?: number; dataUrl?: string; filename?: string; title?: string; prompt?: string; text?: string; glbUrl?: string; reqId?: string; action?: string; payload?: Record<string, unknown> } | null;
      if (!data || typeof data !== 'object') return;
      if (data.type === 'jarvis-canvas-error' && this.onRuntimeError) {
        this.onRuntimeError(String(data.message || 'Runtime error'), Number(data.line || 0));
      } else if (data.type === 'jarvis-canvas-console' && this.onConsoleMessage) {
        const lvl = data.level === 'error' ? 'error' : data.level === 'warn' ? 'warn' : 'log';
        // Native shim posts `text`; older payloads used `message`. Accept both.
        this.onConsoleMessage(lvl, String(data.text ?? data.message ?? ''));
      } else if (data.type === 'jarvis-canvas-ready' && this.onPreviewReady) {
        this.onPreviewReady();
        this.scheduleSelfCheck();
      } else if (data.type === 'jarvis-canvas-fps' && this.onFpsUpdate) {
        const fps = Number(data.fps);
        if (Number.isFinite(fps) && fps >= 0) this.onFpsUpdate(Math.round(fps));
      } else if (data.type === 'jarvis-canvas-screenshot' && this.actions.onSavePng && typeof data.dataUrl === 'string') {
        this.actions.onSavePng(data.dataUrl, String(data.filename || 'jarvis-3d-render.png'));
      } else if (data.type === 'jarvis-canvas-video' && this.actions.onSaveVideo && typeof data.dataUrl === 'string') {
        this.actions.onSaveVideo(data.dataUrl, String(data.filename || 'jarvis-360-render.webm'));
      } else if (data.type === 'jarvis-launch-ar' && this.actions.onLaunchAr && typeof data.glbUrl === 'string') {
        this.actions.onLaunchAr(data.glbUrl, String(data.title || 'Vishal Jarvis 3D AR'));
      } else if (data.type === 'jarvis-3d-bridge' && this.actions.onStudio3dBridge && typeof data.reqId === 'string' && typeof data.action === 'string') {
        this.actions.onStudio3dBridge(data.reqId, data.action, data.payload || {});
      } else if (data.type === 'jarvis-canvas-copy' && typeof data.text === 'string' && data.text.trim()) {
        this.actions.onCopy(data.text);
      } else if (data.type === 'jarvis-architect-build' && this.actions.onArchitectBuild && typeof data.prompt === 'string' && data.prompt.trim()) {
        this.actions.onArchitectBuild(String(data.title || 'Architect Project'), data.prompt);
      }
    });
  }

  deliver3dBridgeResult(reqId: string, result: unknown) {
    try {
      this.activeIframe?.contentWindow?.postMessage({ type: 'jarvis-3d-bridge-result', reqId, result }, '*');
    } catch { /* ignore cross-origin or closed frame */ }
  }

  /** Every live preview iframe (HTML game/app and Python runner alike). */
  private previewFrames(): HTMLIFrameElement[] {
    const frames = Array.from(this.bodyEl.querySelectorAll('iframe'));
    if (this.activeIframe && !frames.includes(this.activeIframe)) frames.push(this.activeIframe);
    return frames;
  }

  private postToPreview(type: string) {
    for (const frame of this.previewFrames()) {
      try {
        frame.contentWindow?.postMessage({ type }, '*');
      } catch { /* ignore cross-origin or closed frame */ }
    }
  }

  /** Silences preview audio (AudioContexts, Tone, media, speech) without unloading the game. */
  suspendPreview() {
    this.postToPreview(PREVIEW_SUSPEND_MESSAGE);
  }

  /** Restores preview audio suspended by suspendPreview(), only while Studio is showing it. */
  resumePreview() {
    if (!this.dialog.open || this.previewInCodeMode) return;
    this.postToPreview(PREVIEW_RESUME_MESSAGE);
  }

  /**
   * Definitively stops a preview: asks it to suspend audio, navigates it to
   * about:blank, strips srcdoc/src, and removes the element so its browsing
   * context (live AudioContext/Tone/media) is destroyed. The activeIframe
   * reference is kept until teardown finishes, then cleared.
   */
  private teardownPreview() {
    for (const frame of this.previewFrames()) {
      try {
        frame.contentWindow?.postMessage({ type: PREVIEW_SUSPEND_MESSAGE }, '*');
      } catch { /* ignore cross-origin or closed frame */ }
      try { frame.removeAttribute('srcdoc'); } catch { /* ignore */ }
      try { frame.src = 'about:blank'; } catch { /* ignore */ }
      try { frame.removeAttribute('src'); } catch { /* ignore */ }
      frame.remove();
    }
    this.activeIframe = null;
    this.previewInCodeMode = false;
  }

  private resetListeners() {
    // Cancel any pending self-test: closing/teardown must not start a fix
    // afterwards. Attempts survive for the same project (bounded loop).
    if (this.selfCheckTimer !== null) {
      window.clearTimeout(this.selfCheckTimer);
      this.selfCheckTimer = null;
    }
    this.selfTestCtx = null;
    this.selfTest.cancel();
    // Tear the preview down FIRST, while we still hold its reference;
    // nulling activeIframe alone left the iframe (and its sound) alive.
    this.teardownPreview();
    this.dialog.classList.remove('canvas-fullscreen', 'studio-immersive');
    this.onRuntimeError = null;
    this.onConsoleMessage = null;
    this.onFpsUpdate = null;
    this.onPreviewReady = null;
    for (const ed of this.editors) ed.destroy();
    this.editors = [];
  }

  open(raw: Partial<CanvasPayload>) {
    const allowedKinds = ['code', 'html', 'python', 'diagram', 'math', 'graph', 'flashcards', 'quiz', 'chart'];
    const kind = (allowedKinds.includes(String(raw.kind || ''))
      ? raw.kind
      : 'code') as CanvasPayload['kind'];
    const title = String(raw.title || 'Jarvis Canvas').trim();
    const language = String(raw.language || (kind === 'html' ? 'html' : kind === 'graph' || kind === 'math' ? 'math' : kind)).trim();
    const content = stripFences(String(raw.content || ''));
    const items = coerceItems(raw.items);

    const isRapier = kind === 'html' && /\bRAPIER\b/i.test(content);
    const isTone = kind === 'html' && /\bTone\./.test(content);
    const is3d = kind === 'html' && /\bTHREE\b|webgl/i.test(content);
    const isPhysics = kind === 'html' && /\bJarvisPhysics\b|PhysicsWorld/i.test(content);
    this.titleEl.textContent = title;
    this.badgeEl.textContent = kind === 'code' ? language.toUpperCase()
      : kind === 'html' ? (isRapier ? 'RAPIER 3D PHYSICS' : isTone ? 'TONE.JS MUSIC STUDIO' : is3d ? '3D WEBGL STUDIO' : isPhysics ? '2D PHYSICS STUDIO' : 'LIVE WEB STUDIO')
      : kind === 'python' ? 'PYODIDE PYTHON 3'
      : kind === 'diagram' ? 'MERMAID DIAGRAM'
      : kind === 'math' ? 'KATEX MATH'
      : kind === 'graph' ? 'MATH GRAPHER'
      : kind === 'flashcards' ? 'FLASHCARDS'
      : kind === 'quiz' ? 'QUIZ DRILL'
      : 'VISUAL CHART';

    this.resetListeners();
    this.toolbarEl.replaceChildren();
    this.bodyEl.replaceChildren();

    if (kind === 'code') this.renderCode(title, content, language, raw.projectId);
    else if (kind === 'html') {
      this.renderHtml(title, content, typeof raw.previewUrl === 'string' ? raw.previewUrl : undefined, raw.projectId, raw.versionNote);
    } else if (kind === 'python') {
      this.renderPython(title, content, typeof raw.previewUrl === 'string' ? raw.previewUrl : undefined, raw.projectId);
    } else if (kind === 'diagram') {
      this.renderDiagram(title, content, raw.projectId);
    } else if (kind === 'math') {
      this.renderMath(title, content, raw.projectId);
    } else if (kind === 'graph') {
      this.renderGraph(title, items, content, raw.projectId);
    } else if (kind === 'flashcards') {
      this.renderFlashcards(items.map(normalizeFlashcard).filter((x): x is FlashcardItem => !!x));
    } else if (kind === 'quiz') {
      this.renderQuiz(items.map(normalizeQuiz).filter((x): x is QuizItem => !!x));
    } else if (kind === 'chart') {
      this.renderChart(items.map(normalizeChart).filter((x): x is ChartItem => !!x));
    }

    if (!this.dialog.open) this.dialog.showModal();
    this.actions.onOpenChange?.(true);
  }

  close() {
    // Stop preview sound and destroy its iframe before the dialog goes away;
    // merely closing the dialog left the game running (and audible) behind it.
    this.teardownPreview();
    this.resetListeners();
    if (this.dialog.open) this.dialog.close();
  }

  isOpen(): boolean {
    return this.dialog.open;
  }

  hasActiveLiveCode(): boolean {
    return !!this.liveStream?.active;
  }

  /** Opens the always-visible Live Code Writer immediately when coding or auto-fixing starts. */
  startLiveCodeStream(jobId: string, title: string, mode: string, statusMessage?: string) {
    if (this.liveStream?.waitTimer) window.clearInterval(this.liveStream.waitTimer);
    this.liveStream = {
      jobId,
      title: title || 'Jarvis Live Studio',
      mode: mode || 'build',
      stage: mode === 'fix' ? 'fixing' : 'writing',
      message: statusMessage || (mode === 'fix' ? 'Auto-Fix streaming live…' : 'Writing live code…'),
      code: '',
      lines: 0,
      chars: 0,
      startedAt: Date.now(),
      active: true,
      followTail: true,
    };
    const timerId = window.setInterval(() => {
      const cur = this.liveStream;
      if (!cur || cur.jobId !== jobId || !cur.active || cur.chars > 0) {
        window.clearInterval(timerId);
        if (cur && cur.waitTimer === timerId) cur.waitTimer = undefined;
        return;
      }
      this.refreshLiveStreamHeader();
    }, 1000);
    this.liveStream.waitTimer = timerId;
    this.mountLiveCodeView(true);
  }

  /** Re-opens the live streaming code view if the user minimized it to talk to Jarvis. */
  reopenLiveCodeStream() {
    if (!this.liveStream) return;
    this.mountLiveCodeView(true);
  }

  updateLiveCodeStatus(jobId: string, stage: string, message: string) {
    const s = this.liveStream;
    if (!s || s.jobId !== jobId) return;
    s.stage = stage || s.stage;
    s.message = message || s.message;
    // When entering a repair/failover pass, show a clean separator in the live code stream
    if ((stage === 'repairing' || stage === 'failover') && s.code.length > 0) {
      s.code += `\n\n/* ─── ${message || stage} ─── */\n\n`;
      if (s.codeEl) s.codeEl.textContent = s.code;
    }
    this.refreshLiveStreamHeader();
  }

  appendLiveCodeChunk(jobId: string, delta: string, lines: number, chars: number) {
    const s = this.liveStream;
    if (!s || s.jobId !== jobId) return;
    if (s.waitTimer) {
      window.clearInterval(s.waitTimer);
      s.waitTimer = undefined;
    }
    if (delta) s.code += delta;
    s.lines = lines || s.code.split('\n').length;
    s.chars = chars || s.code.length;
    if (s.codeEl) {
      if (delta && s.codeEl.textContent !== undefined) {
        s.codeEl.append(document.createTextNode(delta));
      } else {
        s.codeEl.textContent = s.code;
      }
      if (s.followTail && s.preEl) {
        s.preEl.scrollTop = s.preEl.scrollHeight;
      }
    }
    this.refreshLiveStreamHeader();
  }

  finishLiveCodeStream(jobId: string, title: string, content: string, previewUrl: string, mode: string) {
    const s = this.liveStream;
    if (s && s.waitTimer) {
      window.clearInterval(s.waitTimer);
      s.waitTimer = undefined;
    }
    if (s && s.jobId === jobId) {
      s.active = false;
      s.code = content;
    }
    this.liveStream = null;
    this.open({
      kind: 'html',
      title: title || 'Jarvis Live Studio',
      language: 'html',
      content,
      previewUrl,
      versionNote: mode === 'fix' ? 'Auto-Fix' : mode === 'modify' ? 'AI Upgrade' : 'Live Build',
    });
  }

  failLiveCodeStream(jobId: string, message: string) {
    const s = this.liveStream;
    if (!s || s.jobId !== jobId) return;
    if (s.waitTimer) {
      window.clearInterval(s.waitTimer);
      s.waitTimer = undefined;
    }
    s.active = false;
    s.stage = 'error';
    s.message = message || 'Coding stopped due to an error.';
    this.refreshLiveStreamHeader();
    if (s.cursorEl) s.cursorEl.hidden = true;
    if (s.stopBtn) s.stopBtn.hidden = true;
    if (s.retryBtn) s.retryBtn.hidden = false;
    if (s.errBoxEl) {
      s.errBoxEl.textContent = s.message;
      s.errBoxEl.hidden = false;
    }
  }

  cancelLiveCodeStream(jobId: string, message?: string) {
    const s = this.liveStream;
    if (!s || (jobId && s.jobId !== jobId)) return;
    if (s.waitTimer) {
      window.clearInterval(s.waitTimer);
      s.waitTimer = undefined;
    }
    s.active = false;
    s.stage = 'stopped';
    s.message = message || 'Live coding stopped.';
    this.refreshLiveStreamHeader();
    if (s.cursorEl) s.cursorEl.hidden = true;
    if (s.stopBtn) s.stopBtn.hidden = true;
    if (s.retryBtn) s.retryBtn.hidden = false;
  }

  private refreshLiveStreamHeader() {
    const s = this.liveStream;
    if (!s) return;
    const elapsedSec = Math.max(0.4, (Date.now() - s.startedAt) / 1000);
    const speed = Math.round(s.chars / elapsedSec);
    if (s.statusEl) s.statusEl.textContent = s.message;
    if (s.stagePillEl) {
      const label = s.stage === 'fixing' ? 'AUTO-FIXING'
        : s.stage === 'auditing' ? 'AUDITING'
        : s.stage === 'repairing' ? 'SELF-REPAIR'
        : s.stage === 'failover' ? 'GEMINI MODEL SWITCH'
        : s.stage === 'error' ? 'ERROR'
        : s.stage === 'stopped' ? 'STOPPED'
        : 'LIVE CODING';
      s.stagePillEl.textContent = label;
      s.stagePillEl.className = `live-stage-pill stage-${s.stage}`;
    }
    if (s.metaEl) {
      s.metaEl.textContent = s.chars === 0 && s.active
        ? `HTML5 · waiting for stream (${Math.floor(elapsedSec)}s)…`
        : `HTML5 · ${s.lines} lines · ${(s.chars / 1024).toFixed(1)} KB · ${speed} ch/s`;
    }
  }

  private mountLiveCodeView(openModal: boolean) {
    const s = this.liveStream;
    if (!s) return;
    this.titleEl.textContent = s.title;
    this.badgeEl.textContent = s.mode === 'fix' ? 'LIVE AUTO-FIX' : 'LIVE CODE WRITER';
    this.resetListeners();
    this.toolbarEl.replaceChildren();
    this.bodyEl.replaceChildren();

    this.addToolbarBtn(t(this.lang, 'talk'), () => {
      this.close();
      this.actions.onTalkWhileCoding?.();
    }, true);

    const stopBtn = this.addToolbarBtn(t(this.lang, 'stopBuild'), () => {
      this.actions.onCancelCoding?.();
    });
    stopBtn.hidden = !s.active;
    s.stopBtn = stopBtn;

    const retryBtn = this.addToolbarBtn(t(this.lang, 'retryBuild'), () => {
      this.actions.onRetryCoding?.();
    }, true);
    retryBtn.hidden = s.active || (s.stage !== 'error' && s.stage !== 'stopped');
    s.retryBtn = retryBtn;

    this.addToolbarBtn('Copy Live Code', () => this.actions.onCopy(s.code));

    const followBtn = this.addToolbarBtn(t(this.lang, 'followLive'), () => {
      s.followTail = true;
      followBtn.hidden = true;
      if (s.preEl) s.preEl.scrollTop = s.preEl.scrollHeight;
    });
    followBtn.hidden = true;
    s.followBtn = followBtn;

    const statusBar = document.createElement('div');
    statusBar.className = 'live-stream-banner';
    const dot = document.createElement('span');
    dot.className = s.active ? 'live-pulse-dot active' : 'live-pulse-dot';
    const stagePill = document.createElement('span');
    stagePill.className = `live-stage-pill stage-${s.stage}`;
    const statusText = document.createElement('span');
    statusText.className = 'live-status-text';
    statusBar.append(dot, stagePill, statusText);

    const errBox = document.createElement('div');
    errBox.className = 'canvas-error-bar';
    errBox.hidden = s.stage !== 'error';
    if (s.stage === 'error') errBox.textContent = s.message;

    const wrap = document.createElement('div');
    wrap.className = 'canvas-code-wrap live-code-wrap';
    const meta = document.createElement('div');
    meta.className = 'canvas-code-meta live-code-meta';
    const pre = document.createElement('pre');
    pre.className = 'canvas-code live-code-pre';
    const codeEl = document.createElement('code');
    codeEl.textContent = s.code;
    const cursor = document.createElement('span');
    cursor.className = 'live-cursor';
    cursor.textContent = '▍';
    cursor.hidden = !s.active;
    pre.append(codeEl, cursor);

    pre.addEventListener('scroll', () => {
      const distFromBottom = pre.scrollHeight - pre.scrollTop - pre.clientHeight;
      s.followTail = distFromBottom < 48;
      followBtn.hidden = s.followTail;
    }, { passive: true });

    const tip = document.createElement('div');
    tip.className = 'live-code-tip';
    tip.textContent = 'Live code is streaming in the background. Tap "🎤 Talk to Jarvis" anytime to chat while coding continues!';

    wrap.append(meta, pre);
    this.bodyEl.append(statusBar, errBox, wrap, tip);

    s.preEl = pre;
    s.codeEl = codeEl;
    s.cursorEl = cursor;
    s.statusEl = statusText;
    s.metaEl = meta;
    s.stagePillEl = stagePill;
    s.errBoxEl = errBox;

    this.refreshLiveStreamHeader();
    if (openModal && !this.dialog.open) {
      this.dialog.showModal();
      this.actions.onOpenChange?.(true);
    }
    if (s.followTail) pre.scrollTop = pre.scrollHeight;
  }

  private addToolbarBtn(label: string, onClick: () => void, primary = false): HTMLButtonElement {
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = primary ? 'canvas-btn primary' : 'canvas-btn';
    btn.textContent = label;
    btn.onclick = onClick;
    this.toolbarEl.appendChild(btn);
    return btn;
  }

  private renderCode(title: string, initialCode: string, language: string, projectId?: string) {
    const L = this.lang;
    let activeCode = initialCode;
    const saved = ProjectVault.recordVersion({ projectId, title, kind: 'code', language, content: activeCode });
    let project = saved.project;
    this.actions.onProjectsChanged?.();

    const editor = createStudioEditor({
      initialValue: activeCode,
      language,
      ariaLabel: `${language} code editor`,
      onChange: () => updateMeta(),
    });
    this.editors.push(editor);

    const meta = document.createElement('div');
    meta.className = 'canvas-code-meta';
    const updateMeta = () => {
      const value = editor.getValue();
      const dirty = value !== activeCode;
      meta.textContent = `${language.toUpperCase()} · ${value.split('\n').length} ${t(L, 'lines')}${dirty ? ` · ${t(L, 'unsaved')}` : ''}`;
    };

    this.addToolbarBtn(t(L, 'copy'), () => this.actions.onCopy(editor.getValue()), true);
    this.addToolbarBtn(t(L, 'share'), () => this.actions.onShare(editor.getValue()));
    this.addToolbarBtn('Save version', () => {
      activeCode = editor.getValue();
      const next = ProjectVault.recordVersion({
        projectId: project.id, title, kind: 'code', language, content: activeCode, note: 'edited',
      });
      project = next.project;
      this.actions.onProjectsChanged?.();
      updateMeta();
    });

    if (project.versions.length > 1) {
      const verSelect = document.createElement('select');
      verSelect.className = 'canvas-version-select';
      verSelect.setAttribute('aria-label', t(L, 'versions'));
      project.versions.forEach((v, i) => {
        const opt = document.createElement('option');
        opt.value = String(i);
        opt.textContent = v.label;
        verSelect.appendChild(opt);
      });
      verSelect.value = String(saved.versionIndex);
      verSelect.onchange = () => {
        const picked = project.versions[Number(verSelect.value)];
        if (picked) {
          activeCode = picked.content;
          editor.setValue(activeCode);
          updateMeta();
        }
      };
      this.toolbarEl.appendChild(verSelect);
    }

    const wrap = document.createElement('div');
    wrap.className = 'studio-editor-wrap studio-code-only';
    wrap.append(meta, editor.element);
    this.bodyEl.appendChild(wrap);
    updateMeta();
  }


  private renderHtml(title: string, initialHtml: string, initialPreviewUrl?: string, projectId?: string, versionNote?: string) {
    const L = this.lang;
    let mode: 'preview' | 'code' = 'preview';
    let consoleOpen = false;
    let consoleFilter: 'all' | 'log' | 'warn' | 'error' = 'all';
    let activeContent = initialHtml;
    let activePreviewUrl = initialPreviewUrl || '';
    let files: ProjectFile[] | null = parseFiles(initialHtml);
    let activeFileIdx = 0;
    const errors: string[] = [];
    const logs: ConsoleEntry[] = [];
    let lastFps: number | null = null;
    // Self-test-before-delivery for this build (HTML only). begin() keeps
    // the fix-attempt count when this delivery is the retest of a fix for
    // the same project; identical content that already exhausted fixes is
    // tested/reported once but never auto-fixed again (old projects).
    const contentKey = selfTestContentKey(title, initialHtml);
    this.selfTest.begin(title);
    const selfTestFixEnabled = contentKey !== this.selfTestFailedKey;

    const saved = ProjectVault.recordVersion({
      projectId, title, kind: 'html', language: 'html', content: activeContent, note: versionNote,
    });
    let project = saved.project;
    let activeVersionIdx = saved.versionIndex;
    this.actions.onProjectsChanged?.();

    const inlined = () => inlineFiles(activeContent);

    /* ---------- Segmented control: Preview | Code | Console ---------- */
    const segmented = document.createElement('div');
    segmented.className = 'studio-segmented';
    segmented.setAttribute('role', 'tablist');
    const mkSeg = (label: string, onClick: () => void) => {
      const b = document.createElement('button');
      b.type = 'button';
      b.className = 'studio-seg-btn';
      b.textContent = label;
      b.onclick = onClick;
      segmented.appendChild(b);
      return b;
    };
    const previewBtn = mkSeg(t(L, 'preview'), () => setMode('preview'));
    const codeBtn = mkSeg(t(L, 'code'), () => setMode('code'));
    const consoleBtn = mkSeg(`${t(L, 'console')} (0)`, () => toggleConsole());
    this.toolbarEl.appendChild(segmented);

    const verSelect = document.createElement('select');
    verSelect.className = 'canvas-version-select studio-version-select';
    verSelect.setAttribute('aria-label', t(L, 'versions'));
    const syncVersionOptions = () => {
      verSelect.replaceChildren();
      project.versions.forEach((v, idx) => {
        const opt = document.createElement('option');
        opt.value = String(idx);
        opt.textContent = v.label;
        verSelect.appendChild(opt);
      });
      verSelect.value = String(activeVersionIdx);
      verSelect.hidden = project.versions.length <= 1;
    };
    syncVersionOptions();
    verSelect.onchange = () => {
      const idx = Number(verSelect.value);
      const v = project.versions[idx];
      if (!v) return;
      activeVersionIdx = idx;
      loadContent(v.content);
      setMode('preview');
      reloadFrame();
    };
    this.toolbarEl.appendChild(verSelect);

    const overflowBtn = this.addToolbarBtn('•••', () => {
      overflowMenu.hidden = !overflowMenu.hidden;
    });
    overflowBtn.setAttribute('aria-label', 'More actions');
    const overflowMenu = document.createElement('div');
    overflowMenu.className = 'studio-overflow-menu';
    overflowMenu.hidden = true;
    const mkMenu = (label: string, onClick: () => void) => {
      const b = document.createElement('button');
      b.type = 'button';
      b.className = 'studio-menu-item';
      b.textContent = label;
      b.onclick = () => { overflowMenu.hidden = true; onClick(); };
      overflowMenu.appendChild(b);
      return b;
    };
    if (this.actions.onExportHtml) mkMenu('Export .html', () => this.actions.onExportHtml?.(title, inlined()));
    if (this.actions.onExportZip) mkMenu('Export .zip', () => this.actions.onExportZip?.(title, inlined()));
    mkMenu(t(L, 'copy'), () => this.actions.onCopy(inlined()));
    mkMenu(t(L, 'share'), () => this.actions.onShare(inlined()));
    this.toolbarEl.appendChild(overflowMenu);

    /* ---------- Preview stage + verification HUD ---------- */
    const stage = document.createElement('div');
    stage.className = 'studio-stage';

    const frameScaler = document.createElement('div');
    frameScaler.className = 'studio-frame-scaler';
    const frame = document.createElement('iframe');
    frame.className = 'canvas-iframe studio-frame';
    frame.setAttribute('sandbox', 'allow-scripts allow-same-origin allow-popups');
    frame.setAttribute('allow', 'camera; microphone; fullscreen; xr-spatial-tracking; accelerometer; gyroscope');
    frame.setAttribute('title', 'Jarvis Live Studio Preview');
    this.activeIframe = frame;
    frameScaler.appendChild(frame);

    const loadingVeil = document.createElement('div');
    loadingVeil.className = 'studio-loading-veil';
    loadingVeil.innerHTML = '<span class="studio-spinner" aria-hidden="true"></span>';
    const loadingText = document.createElement('span');
    loadingText.textContent = t(L, 'loading');
    loadingVeil.appendChild(loadingText);

    const hud = document.createElement('div');
    hud.className = 'studio-hud';
    const statePill = document.createElement('button');
    statePill.type = 'button';
    statePill.className = 'studio-hud-pill studio-state-pill loading';
    statePill.textContent = `● ${t(L, 'loading')}`;
    statePill.onclick = () => { if (errors.length) toggleConsole(true); };
    const fpsPill = document.createElement('span');
    fpsPill.className = 'studio-hud-pill';
    fpsPill.textContent = '-- FPS';
    const viewportPill = document.createElement('span');
    viewportPill.className = 'studio-hud-pill studio-viewport-pill';
    viewportPill.textContent = '';
    hud.append(statePill, fpsPill, viewportPill);

    const errorCard = document.createElement('div');
    errorCard.className = 'studio-error-card';
    errorCard.hidden = true;
    const errorMsg = document.createElement('div');
    errorMsg.className = 'studio-error-msg';
    const errorActions = document.createElement('div');
    errorActions.className = 'studio-error-actions';
    const fixBtn = document.createElement('button');
    fixBtn.type = 'button';
    fixBtn.className = 'canvas-btn primary';
    fixBtn.textContent = t(L, 'autoFix');
    fixBtn.onclick = () => this.actions.onAutoFix?.(title, inlined(), [...errors]);
    const errorCodeBtn = document.createElement('button');
    errorCodeBtn.type = 'button';
    errorCodeBtn.className = 'canvas-btn';
    errorCodeBtn.textContent = t(L, 'code');
    errorCodeBtn.onclick = () => setMode('code');
    const errorDismiss = document.createElement('button');
    errorDismiss.type = 'button';
    errorDismiss.className = 'canvas-btn';
    errorDismiss.textContent = '✕';
    errorDismiss.setAttribute('aria-label', 'Dismiss error');
    errorDismiss.onclick = () => { errorCard.hidden = true; };
    errorActions.append(fixBtn, errorCodeBtn, errorDismiss);
    errorCard.append(errorMsg, errorActions);

    const immersiveExit = document.createElement('button');
    immersiveExit.type = 'button';
    immersiveExit.className = 'studio-immersive-exit';
    immersiveExit.textContent = '✕';
    immersiveExit.setAttribute('aria-label', t(L, 'exitImmersive'));
    immersiveExit.hidden = true;
    immersiveExit.onclick = () => setImmersive(false);

    stage.append(frameScaler, loadingVeil, hud, errorCard, immersiveExit);

    /* ---------- Preview control bar ---------- */
    const controlBar = document.createElement('div');
    controlBar.className = 'studio-control-bar';

    const deviceSelect = document.createElement('select');
    deviceSelect.className = 'studio-device-select';
    deviceSelect.setAttribute('aria-label', t(L, 'device'));
    for (const preset of DEVICE_PRESETS) {
      const opt = document.createElement('option');
      opt.value = preset.id;
      opt.textContent = preset.label;
      deviceSelect.appendChild(opt);
    }
    const savedPreset = localStorage.getItem(`jarvis.studio.device.${project.id}`) || 'device';
    deviceSelect.value = DEVICE_PRESETS.some(p => p.id === savedPreset) ? savedPreset : 'device';

    let zoom = 1;
    let rotated = false;
    const zoomLabel = document.createElement('span');
    zoomLabel.className = 'studio-zoom-label';
    const mkCtl = (label: string, aria: string, onClick: () => void) => {
      const b = document.createElement('button');
      b.type = 'button';
      b.className = 'studio-ctl-btn';
      b.textContent = label;
      b.setAttribute('aria-label', aria);
      b.title = aria;
      b.onclick = onClick;
      controlBar.appendChild(b);
      return b;
    };
    mkCtl('↻', t(L, 'restart'), () => {
      setMode('preview');
      this.suspendPreview();
      frame.src = 'about:blank';
      window.setTimeout(() => { if (frame.isConnected) reloadFrame(); }, 24);
    });
    controlBar.appendChild(deviceSelect);
    mkCtl('−', t(L, 'zoomOut'), () => { zoom = nextZoom(zoom, -1); applyStageFit(); });
    controlBar.appendChild(zoomLabel);
    mkCtl('+', t(L, 'zoomIn'), () => { zoom = nextZoom(zoom, 1); applyStageFit(); });
    mkCtl('⟳', t(L, 'rotate'), () => { rotated = !rotated; applyStageFit(); });
    mkCtl('⛶', t(L, 'immersive'), () => setImmersive(true));

    const currentPreset = (): DevicePreset =>
      DEVICE_PRESETS.find(p => p.id === deviceSelect.value) || DEVICE_PRESETS[0];

    function applyStageFit() {
      const rect = stage.getBoundingClientRect();
      const fit = fitStage(rect.width, rect.height, currentPreset(), zoom, rotated);
      frame.style.width = `${fit.frameWidth}px`;
      frame.style.height = `${fit.frameHeight}px`;
      frameScaler.style.width = `${fit.visualWidth}px`;
      frameScaler.style.height = `${fit.visualHeight}px`;
      frame.style.transform = `scale(${fit.scale})`;
      zoomLabel.textContent = `${Math.round(fit.scale * 100)}%`;
      viewportPill.textContent = `${fit.frameWidth}×${fit.frameHeight} · ${Math.round(fit.scale * 100)}%`;
    }
    deviceSelect.onchange = () => {
      localStorage.setItem(`jarvis.studio.device.${project.id}`, deviceSelect.value);
      zoom = 1;
      applyStageFit();
    };
    const stageObserver = new ResizeObserver(() => applyStageFit());
    stageObserver.observe(stage);

    const setImmersive = (on: boolean) => {
      stage.classList.toggle('immersive', on);
      this.dialog.classList.toggle('studio-immersive', on);
      immersiveExit.hidden = !on;
      window.setTimeout(applyStageFit, 60);
    };

    /* ---------- Console drawer ---------- */
    const consolePanel = document.createElement('div');
    consolePanel.className = 'canvas-console studio-console';
    consolePanel.hidden = true;
    const consoleHandle = document.createElement('div');
    consoleHandle.className = 'studio-console-handle';
    consoleHandle.setAttribute('aria-hidden', 'true');
    const consoleHead = document.createElement('div');
    consoleHead.className = 'canvas-console-head';
    const consoleTitle = document.createElement('span');
    consoleTitle.textContent = t(L, 'console');
    const filterRow = document.createElement('div');
    filterRow.className = 'studio-console-filters';
    const filterBtns = new Map<string, HTMLButtonElement>();
    for (const f of ['all', 'log', 'warn', 'error'] as const) {
      const b = document.createElement('button');
      b.type = 'button';
      b.className = 'studio-filter-chip';
      b.textContent = f === 'all' ? t(L, 'all') : f.toUpperCase();
      b.onclick = () => { consoleFilter = f; renderConsole(); };
      filterBtns.set(f, b);
      filterRow.appendChild(b);
    }
    const consoleClear = document.createElement('button');
    consoleClear.type = 'button';
    consoleClear.className = 'canvas-mini-btn';
    consoleClear.textContent = t(L, 'clear');
    consoleClear.onclick = () => { logs.length = 0; renderConsole(); };
    consoleHead.append(consoleTitle, filterRow, consoleClear);
    const consoleList = document.createElement('div');
    consoleList.className = 'canvas-console-list';
    consolePanel.append(consoleHandle, consoleHead, consoleList);

    // Drag the handle to resize the drawer (25% / 50% / 85% detents on release).
    let dragStartY = 0;
    let dragStartH = 0;
    consoleHandle.addEventListener('pointerdown', e => {
      dragStartY = e.clientY;
      dragStartH = consolePanel.getBoundingClientRect().height;
      consoleHandle.setPointerCapture(e.pointerId);
    });
    consoleHandle.addEventListener('pointermove', e => {
      if (!dragStartY) return;
      const next = Math.min(window.innerHeight * 0.85, Math.max(120, dragStartH + (dragStartY - e.clientY)));
      consolePanel.style.height = `${next}px`;
    });
    consoleHandle.addEventListener('pointerup', () => { dragStartY = 0; });

    function toggleConsole(force?: boolean) {
      consoleOpen = force !== undefined ? force : !consoleOpen;
      consolePanel.hidden = !consoleOpen;
      consoleBtn.classList.toggle('on', consoleOpen);
      if (consoleOpen) renderConsole();
    }

    const renderConsole = () => {
      consoleBtn.textContent = `${t(L, 'console')} (${logs.length})`;
      consoleBtn.classList.toggle('has-error', errors.length > 0);
      filterBtns.forEach((b, f) => b.classList.toggle('on', consoleFilter === f));
      consoleList.replaceChildren();
      const visible = logs.filter(e => consoleFilter === 'all' || e.level === consoleFilter);
      if (!visible.length) {
        const empty = document.createElement('div');
        empty.className = 'console-empty';
        empty.textContent = t(L, 'noLogs');
        consoleList.appendChild(empty);
        return;
      }
      for (const entry of visible) {
        const row = document.createElement('div');
        row.className = `console-row ${entry.level}`;
        const tag = document.createElement('span');
        tag.className = 'console-tag';
        tag.textContent = entry.level.toUpperCase();
        const msg = document.createElement('span');
        msg.className = 'console-msg';
        msg.textContent = entry.message;
        const tm = document.createElement('span');
        tm.className = 'console-time';
        tm.textContent = entry.time;
        row.append(tag, msg, tm);
        consoleList.appendChild(row);
      }
      consoleList.scrollTop = consoleList.scrollHeight;
    };

    const pushLog = (level: 'log' | 'warn' | 'error', message: string) => {
      const now = new Date();
      const time = `${String(now.getMinutes()).padStart(2, '0')}:${String(now.getSeconds()).padStart(2, '0')}`;
      logs.push({ level, message: message.slice(0, 600), time });
      if (logs.length > 200) logs.shift();
      renderConsole();
    };

    // While the self-test owns the pill (Testing…/Fixing…/Ready/failed),
    // the plain ready/load signals must not overwrite it with "Running".
    let selfTestPillActive = false;
    const setStatePill = (state: 'loading' | 'running' | 'error' | SelfTestState) => {
      if (state === 'testing' || state === 'fixing' || state === 'ready' || state === 'failed') {
        selfTestPillActive = true;
      }
      const cls = state === 'ready' ? 'running'
        : state === 'failed' ? 'error'
          : state === 'testing' || state === 'fixing' ? 'loading'
            : state;
      statePill.className = `studio-hud-pill studio-state-pill ${cls}`;
      statePill.textContent = state === 'running'
        ? `● ${t(L, 'running')}`
        : state === 'error'
          ? `● ${t(L, 'error')} (${errors.length})`
          : state === 'testing'
            ? `● ${t(L, 'selfTesting')}`
            : state === 'fixing'
              ? `● ${t(L, 'selfFixing')}`
              : state === 'ready'
                ? `● ${t(L, 'selfReady')}`
                : state === 'failed'
                  ? `● ${t(L, 'selfTestFailed')}`
                  : `● ${t(L, 'loading')}`;
      loadingVeil.hidden = state !== 'loading';
    };

    this.onRuntimeError = (message, line) => {
      const formatted = line > 0 ? `Line ${line}: ${message}` : message;
      if (!errors.includes(formatted) && errors.length < 5) errors.push(formatted);
      errorMsg.textContent = `${t(L, 'error')}: ${errors[0]}`;
      errorCard.hidden = false;
      setStatePill('error');
      pushLog('error', formatted);
    };
    this.onConsoleMessage = (level, message) => {
      if (level === 'error' && errors.length < 5 && !errors.includes(message)) errors.push(message);
      pushLog(level, message);
    };
    this.onFpsUpdate = fps => {
      lastFps = fps;
      fpsPill.textContent = `${fps} FPS`;
      fpsPill.classList.toggle('fps-low', fps > 0 && fps < 30);
    };
    this.onPreviewReady = () => {
      if (!errors.length && !selfTestPillActive) setStatePill('running');
    };
    frame.addEventListener('load', () => {
      // Ready handshake normally arrives from the shim; load is the fallback
      // for srcdoc previews where the shim may not run.
      window.setTimeout(() => {
        if (!errors.length && !selfTestPillActive) setStatePill('running');
        // srcdoc previews may never send the ready handshake; still self-test.
        if (frame.isConnected && this.activeIframe === frame && this.selfTestCtx?.armed) {
          this.scheduleSelfCheck();
        }
      }, 350);
    });

    // Arm the self-test for this build; scheduleSelfCheck() consumes it on
    // the first ready signal. Errors/FPS/HTML are read live at capture time.
    this.selfTestCtx = {
      title,
      contentKey,
      armed: true,
      fixEnabled: selfTestFixEnabled,
      errors: () => [...errors],
      fps: () => lastFps,
      html: () => inlined(),
      setPill: state => {
        if (state === 'cancelled' || state === 'idle') {
          selfTestPillActive = false;
          setStatePill(errors.length ? 'error' : 'running');
        } else {
          setStatePill(state);
        }
      },
      log: pushLog,
      showFailure: verdict => {
        errorMsg.textContent = `${t(L, 'selfTestFailed')}: ${verdict.reasons.join(' ')}`;
        errorCard.hidden = false;
      },
    };

    const reloadFrame = () => {
      if (!frame.isConnected) return;
      // Silence the outgoing document before replacing it; the fresh
      // document's shim starts un-suspended.
      this.suspendPreview();
      errors.length = 0;
      logs.length = 0;
      lastFps = null;
      renderConsole();
      errorCard.hidden = true;
      fpsPill.textContent = '-- FPS';
      setStatePill('loading');
      const html = inlined();
      if (activePreviewUrl && html === inlineFiles(initialHtml) && activeContent === initialHtml) {
        frame.removeAttribute('srcdoc');
        frame.src = activePreviewUrl;
      } else {
        const staged = this.actions.onStageHtml?.(html) || '';
        if (staged) {
          activePreviewUrl = staged;
          frame.removeAttribute('srcdoc');
          frame.src = staged;
        } else {
          frame.removeAttribute('src');
          // srcdoc fallback has no native shim: inject the audio registry
          // here so suspend/resume works exactly like staged previews.
          frame.srcdoc = injectPreviewAudioShim(html);
        }
      }
      window.setTimeout(applyStageFit, 30);
    };

    /* ---------- Code editor + multi-file tabs ---------- */
    const editorWrap = document.createElement('div');
    editorWrap.className = 'studio-editor-wrap';
    editorWrap.hidden = true;

    const fileTabs = document.createElement('div');
    fileTabs.className = 'studio-file-tabs';

    const editorHead = document.createElement('div');
    editorHead.className = 'canvas-editor-head';
    const meta = document.createElement('span');
    meta.className = 'canvas-code-meta-inline';
    const editorBtns = document.createElement('div');
    editorBtns.className = 'canvas-editor-btns';
    const resetBtn = document.createElement('button');
    resetBtn.type = 'button';
    resetBtn.className = 'canvas-mini-btn';
    resetBtn.textContent = t(L, 'revert');
    const runBtn = document.createElement('button');
    runBtn.type = 'button';
    runBtn.className = 'canvas-mini-btn primary';
    runBtn.textContent = `▶ ${t(L, 'run')}`;
    editorBtns.append(resetBtn, runBtn);
    editorHead.append(meta, editorBtns);

    const editor = createStudioEditor({
      initialValue: files ? files[0].content : activeContent,
      language: files ? fileLanguage(files[0].name) : 'html',
      ariaLabel: 'Live HTML CSS JavaScript source editor',
      onChange: () => updateEditorMeta(),
    });
    this.editors.push(editor);

    const currentEditorContent = (): string => {
      if (!files) return editor.getValue();
      const next = files.map((f, i) => i === activeFileIdx ? { ...f, content: editor.getValue() } : f);
      return serializeFiles(next);
    };

    const updateEditorMeta = () => {
      const value = editor.getValue();
      const dirty = currentEditorContent() !== activeContent;
      const name = files ? files[activeFileIdx].name : 'index.html';
      meta.textContent = `${name} · ${value.split('\n').length} ${t(L, 'lines')}${dirty ? ` · ${t(L, 'unsaved')}` : ''}`;
    };

    const renderFileTabs = () => {
      fileTabs.replaceChildren();
      if (!files) {
        const splitBtn = document.createElement('button');
        splitBtn.type = 'button';
        splitBtn.className = 'studio-file-tab action';
        splitBtn.textContent = `⧉ ${t(L, 'splitFiles')}`;
        splitBtn.onclick = () => {
          files = splitHtml(editor.getValue());
          activeFileIdx = 0;
          editor.setValue(files[0].content);
          editor.setLanguage(fileLanguage(files[0].name));
          renderFileTabs();
          updateEditorMeta();
        };
        fileTabs.appendChild(splitBtn);
        return;
      }
      files.forEach((f, i) => {
        const tab = document.createElement('button');
        tab.type = 'button';
        tab.className = `studio-file-tab${i === activeFileIdx ? ' on' : ''}`;
        tab.textContent = f.name;
        tab.onclick = () => {
          if (i === activeFileIdx) return;
          files![activeFileIdx] = { ...files![activeFileIdx], content: editor.getValue() };
          activeFileIdx = i;
          editor.setValue(files![i].content);
          editor.setLanguage(fileLanguage(files![i].name));
          renderFileTabs();
          updateEditorMeta();
        };
        fileTabs.appendChild(tab);
      });
      const addBtn = document.createElement('button');
      addBtn.type = 'button';
      addBtn.className = 'studio-file-tab action';
      addBtn.textContent = `+ ${t(L, 'addFile')}`;
      addBtn.onclick = () => {
        const name = (window.prompt('File name (e.g. extra.css, app.js)') || '').trim();
        if (!name || !validFileName(name)) return;
        if (files!.some(f => f.name.toLowerCase() === name.toLowerCase())) return;
        files![activeFileIdx] = { ...files![activeFileIdx], content: editor.getValue() };
        files!.push({ name, content: '' });
        activeFileIdx = files!.length - 1;
        editor.setValue('');
        editor.setLanguage(fileLanguage(name));
        renderFileTabs();
        updateEditorMeta();
        editor.focus();
      };
      fileTabs.appendChild(addBtn);
    };
    renderFileTabs();
    updateEditorMeta();

    resetBtn.onclick = () => {
      loadContent(activeContent);
      updateEditorMeta();
    };
    runBtn.onclick = () => {
      activeContent = currentEditorContent();
      files = parseFiles(activeContent);
      const nextSaved = ProjectVault.recordVersion({
        projectId: project.id, title, kind: 'html', language: 'html',
        content: activeContent, note: 'edited',
      });
      project = nextSaved.project;
      activeVersionIdx = nextSaved.versionIndex;
      syncVersionOptions();
      this.actions.onProjectsChanged?.();
      updateEditorMeta();
      setMode('preview');
      this.suspendPreview();
      frame.src = 'about:blank';
      window.setTimeout(() => { if (frame.isConnected) reloadFrame(); }, 24);
    };

    editorWrap.append(fileTabs, editorHead, editor.element);

    function loadContent(content: string) {
      activeContent = content;
      files = parseFiles(content);
      activeFileIdx = 0;
      editor.setValue(files ? files[0].content : content);
      editor.setLanguage(files ? fileLanguage(files[0].name) : 'html');
      renderFileTabs();
      updateEditorMeta();
    }

    /* ---------- Modify with AI ---------- */
    const modifyBar = document.createElement('div');
    modifyBar.className = 'canvas-modify-bar studio-modify-bar';
    if (this.actions.onModifyWithAi) {
      const modInput = document.createElement('input');
      modInput.type = 'text';
      modInput.placeholder = t(L, 'modifyPlaceholder');
      modInput.setAttribute('aria-label', t(L, 'modifyPlaceholder'));
      const modBtn = document.createElement('button');
      modBtn.type = 'button';
      modBtn.className = 'primary';
      modBtn.textContent = t(L, 'apply');
      const triggerModify = () => {
        const instruction = modInput.value.trim();
        if (!instruction) return;
        const latestCode = mode === 'code' ? inlineFiles(currentEditorContent()) : inlined();
        modInput.value = '';
        this.actions.onModifyWithAi?.(title, latestCode, instruction);
      };
      modBtn.onclick = triggerModify;
      modInput.addEventListener('keydown', e => {
        if (e.key === 'Enter') { e.preventDefault(); triggerModify(); }
      });
      modifyBar.append(modInput, modBtn);
    } else {
      modifyBar.hidden = true;
    }

    const setMode = (next: 'preview' | 'code') => {
      mode = next;
      this.previewInCodeMode = mode === 'code';
      stage.hidden = mode !== 'preview';
      controlBar.hidden = mode !== 'preview';
      editorWrap.hidden = mode !== 'code';
      previewBtn.classList.toggle('on', mode === 'preview');
      codeBtn.classList.toggle('on', mode === 'code');
      // Editing code must not leave the game sounding behind the editor;
      // returning to Preview restores exactly what was playing.
      if (mode === 'code') this.suspendPreview();
      else this.resumePreview();
      if (mode === 'preview') window.setTimeout(applyStageFit, 30);
      else editor.focus();
    };

    const studioRoot = document.createElement('div');
    studioRoot.className = 'studio-root';
    studioRoot.append(stage, controlBar, editorWrap, consolePanel, modifyBar);
    this.bodyEl.appendChild(studioRoot);
    setMode('preview');
    reloadFrame();
  }


  private renderGraph(title: string, rawItems: unknown[], content: string, projectId?: string) {
    const expressions: string[] = [];
    for (const item of rawItems) {
      if (typeof item === 'string' && item.trim()) {
        expressions.push(item.trim());
      } else if (item && typeof item === 'object') {
        const o = item as Record<string, unknown>;
        const expr = pickStr(o, ['expr', 'expression', 'equation', 'fn', 'formula', 'y', 'label']);
        if (expr) expressions.push(expr);
      }
    }
    if (!expressions.length && content.trim()) {
      for (const part of content.split(/[\n;,]/)) {
        const cleaned = part.trim();
        if (cleaned) expressions.push(cleaned);
      }
    }
    const initialExprs = expressions.length ? expressions.slice(0, 6) : ['sin(x)', 'x^2 - 4'];
    let currentExprs = [...initialExprs];

    const saved = ProjectVault.recordVersion({
      projectId,
      title,
      kind: 'graph',
      language: 'math',
      content: JSON.stringify(currentExprs),
    });
    const project = saved.project;
    this.actions.onProjectsChanged?.();

    this.addToolbarBtn('Copy Equations', () => this.actions.onCopy(currentExprs.map(e => `y = ${e}`).join('\n')), true);
    this.addToolbarBtn('Share', () => this.actions.onShare(`${title}\n${currentExprs.map(e => `y = ${e}`).join('\n')}`));

    let saveTimer: ReturnType<typeof setTimeout> | undefined;
    mountMathGrapher(this.bodyEl, initialExprs, updated => {
      currentExprs = updated.filter(Boolean);
      clearTimeout(saveTimer);
      saveTimer = setTimeout(() => {
        if (!currentExprs.length) return;
        ProjectVault.recordVersion({
          projectId: project.id,
          title,
          kind: 'graph',
          language: 'math',
          content: JSON.stringify(currentExprs),
          note: 'edited',
        });
        this.actions.onProjectsChanged?.();
      }, 600);
    });
  }

  private renderFlashcards(rawCards: FlashcardItem[]) {
    const cards = rawCards.filter(c => c && (c.front || c.back));
    if (!cards.length) {
      this.renderEmpty('No flashcards provided.');
      return;
    }
    let idx = 0;
    let flipped = false;

    const stage = document.createElement('div');
    stage.className = 'canvas-flash-stage';

    const counter = document.createElement('div');
    counter.className = 'canvas-counter';

    const card = document.createElement('button');
    card.type = 'button';
    card.className = 'canvas-flashcard';
    const sideTag = document.createElement('span');
    sideTag.className = 'canvas-side-tag';
    const cardText = document.createElement('div');
    cardText.className = 'canvas-flash-text';
    const hint = document.createElement('small');
    hint.className = 'muted';
    hint.textContent = 'Tap card to flip';
    card.append(sideTag, cardText, hint);

    const nav = document.createElement('div');
    nav.className = 'button-row';
    const prev = document.createElement('button');
    prev.type = 'button';
    prev.textContent = '← Previous';
    const next = document.createElement('button');
    next.type = 'button';
    next.className = 'primary';
    next.textContent = 'Next →';
    nav.append(prev, next);

    const draw = () => {
      const cur = cards[idx];
      counter.textContent = `Card ${idx + 1} of ${cards.length}`;
      card.classList.toggle('flipped', flipped);
      sideTag.textContent = flipped ? 'ANSWER' : 'QUESTION';
      appendMathAwareText(cardText, flipped ? String(cur.back || '') : String(cur.front || ''));
      prev.disabled = idx === 0;
      next.disabled = idx === cards.length - 1;
    };

    card.onclick = () => { flipped = !flipped; draw(); };
    prev.onclick = () => { if (idx > 0) { idx--; flipped = false; draw(); } };
    next.onclick = () => { if (idx < cards.length - 1) { idx++; flipped = false; draw(); } };

    this.addToolbarBtn('Copy All', () => {
      const txt = cards.map((c, i) => `${i + 1}. Q: ${c.front}\nA: ${c.back}`).join('\n\n');
      this.actions.onCopy(txt);
    });

    stage.append(counter, card, nav);
    this.bodyEl.appendChild(stage);
    draw();
  }

  private renderQuiz(rawItems: QuizItem[]) {
    const items = rawItems.filter(q => q && q.q && Array.isArray(q.options) && q.options.length >= 2);
    if (!items.length) {
      this.renderEmpty('No quiz questions provided.');
      return;
    }
    let idx = 0;
    let score = 0;
    let answered = false;

    const wrap = document.createElement('div');
    wrap.className = 'canvas-quiz';
    const head = document.createElement('div');
    head.className = 'canvas-counter';
    const qEl = document.createElement('h3');
    qEl.className = 'canvas-quiz-q';
    const optsEl = document.createElement('div');
    optsEl.className = 'canvas-quiz-opts';
    const explainEl = document.createElement('p');
    explainEl.className = 'canvas-quiz-explain';
    explainEl.hidden = true;
    const nextBtn = document.createElement('button');
    nextBtn.type = 'button';
    nextBtn.className = 'primary';
    nextBtn.hidden = true;

    const draw = () => {
      answered = false;
      explainEl.hidden = true;
      nextBtn.hidden = true;
      if (idx >= items.length) {
        head.textContent = 'Quiz Complete';
        qEl.textContent = `Score: ${score} / ${items.length} (${Math.round((score * 100) / items.length)}%)`;
        optsEl.replaceChildren();
        nextBtn.textContent = 'Restart Quiz';
        nextBtn.hidden = false;
        nextBtn.onclick = () => { idx = 0; score = 0; draw(); };
        return;
      }
      const cur = items[idx];
      head.textContent = `Question ${idx + 1} / ${items.length} · Score ${score}`;
      appendMathAwareText(qEl, cur.q);
      optsEl.replaceChildren();
      cur.options.forEach((opt, i) => {
        const b = document.createElement('button');
        b.type = 'button';
        b.className = 'canvas-quiz-opt';
        appendMathAwareText(b, `${String.fromCharCode(65 + i)}. ${opt}`);
        b.onclick = () => {
          if (answered) return;
          answered = true;
          const correct = i === Number(cur.answer);
          if (correct) score++;
          b.classList.add(correct ? 'correct' : 'wrong');
          const buttons = optsEl.querySelectorAll('button');
          if (!correct && buttons[Number(cur.answer)]) buttons[Number(cur.answer)].classList.add('correct');
          head.textContent = `Question ${idx + 1} / ${items.length} · Score ${score}`;
          if (cur.explain) {
            appendMathAwareText(explainEl, cur.explain);
            explainEl.hidden = false;
          }
          nextBtn.textContent = idx === items.length - 1 ? 'See Score' : 'Next Question →';
          nextBtn.hidden = false;
          nextBtn.onclick = () => { idx++; draw(); };
        };
        optsEl.appendChild(b);
      });
    };

    wrap.append(head, qEl, optsEl, explainEl, nextBtn);
    this.bodyEl.appendChild(wrap);
    draw();
  }

  private renderChart(rawItems: ChartItem[]) {
    const items = rawItems.filter(d => d && typeof d.value === 'number' && !Number.isNaN(d.value));
    if (!items.length) {
      this.renderEmpty('No chart data provided.');
      return;
    }
    const maxVal = Math.max(1, ...items.map(i => Math.abs(i.value)));
    const total = items.reduce((acc, i) => acc + i.value, 0);

    const wrap = document.createElement('div');
    wrap.className = 'canvas-chart-wrap';
    const canvas = document.createElement('canvas');
    canvas.className = 'canvas-chart';
    const dpr = Math.min(2, window.devicePixelRatio || 1);
    const cssW = 320;
    const cssH = Math.max(190, items.length * 44 + 28);
    canvas.width = cssW * dpr;
    canvas.height = cssH * dpr;
    canvas.style.width = '100%';
    canvas.style.height = `${cssH}px`;

    const ctx = canvas.getContext('2d');
    if (ctx) {
      ctx.scale(dpr, dpr);
      const light = document.documentElement.dataset.theme === 'light';
      const textCol = light ? '#1f1c18' : '#eef5ff';
      const subCol = light ? '#6d6255' : '#9eb3d1';
      const trackCol = light ? 'rgba(112,90,68,0.12)' : 'rgba(180,215,255,0.10)';
      const palette = ['#3b8bff', '#22c55e', '#f59e0b', '#a855f7', '#06b6d4', '#f43f5e'];

      items.forEach((item, i) => {
        const y = 14 + i * 44;
        ctx.font = '600 12px -apple-system, BlinkMacSystemFont, sans-serif';
        ctx.fillStyle = textCol;
        ctx.fillText(String(item.label || `#${i + 1}`).slice(0, 26), 4, y + 11);

        const valStr = Number.isInteger(item.value) ? String(item.value) : item.value.toFixed(1);
        ctx.fillStyle = subCol;
        const valW = ctx.measureText(valStr).width;
        ctx.fillText(valStr, cssW - valW - 4, y + 11);

        const barY = y + 18;
        const barH = 12;
        const barW = cssW - 8;
        ctx.fillStyle = trackCol;
        roundRect(ctx, 4, barY, barW, barH, 6);
        ctx.fill();

        const fillW = Math.max(8, (Math.abs(item.value) / maxVal) * barW);
        ctx.fillStyle = palette[i % palette.length];
        roundRect(ctx, 4, barY, fillW, barH, 6);
        ctx.fill();
      });
    }

    const summary = document.createElement('p');
    summary.className = 'muted';
    summary.textContent = `Items: ${items.length} · Total: ${Number.isInteger(total) ? total : total.toFixed(2)}`;
    wrap.append(canvas, summary);
    this.bodyEl.appendChild(wrap);
  }

  private renderDiagram(title: string, initialCode: string, projectId?: string) {
    let activeCode = initialCode || 'flowchart TD\n  A[Start] --> B[End]';
    let lastSvg = '';
    let editing = false;

    const saved = ProjectVault.recordVersion({ projectId, title, kind: 'diagram', language: 'mermaid', content: activeCode });
    const project = saved.project;
    this.actions.onProjectsChanged?.();

    const previewBtn = this.addToolbarBtn('🗺️ Diagram', () => toggleEdit(false), true);
    const editBtn = this.addToolbarBtn('✎ Edit Mermaid', () => toggleEdit(true));
    this.addToolbarBtn('Copy Code', () => this.actions.onCopy(activeCode));
    this.addToolbarBtn('Copy SVG', () => {
      if (lastSvg) this.actions.onCopy(lastSvg);
    });

    const stage = document.createElement('div');
    stage.className = 'canvas-diagram-stage';

    const errBox = document.createElement('div');
    errBox.className = 'canvas-error-bar';
    errBox.hidden = true;

    const editorWrap = document.createElement('div');
    editorWrap.className = 'canvas-code-wrap';
    editorWrap.hidden = true;
    const editorHead = document.createElement('div');
    editorHead.className = 'canvas-editor-head';
    const meta = document.createElement('span');
    meta.className = 'canvas-code-meta-inline';
    meta.textContent = 'MERMAID DIAGRAM SYNTAX';
    const runBtn = document.createElement('button');
    runBtn.type = 'button';
    runBtn.className = 'canvas-mini-btn primary';
    runBtn.textContent = '▶ Render Diagram';
    runBtn.onclick = () => {
      activeCode = editor.getValue().trim();
      ProjectVault.recordVersion({ projectId: project.id, title, kind: 'diagram', language: 'mermaid', content: activeCode, note: 'edited' });
      this.actions.onProjectsChanged?.();
      toggleEdit(false);
      void drawDiagram();
    };
    editorHead.append(meta, runBtn);
    const editor = createStudioEditor({
      initialValue: activeCode, language: 'text', ariaLabel: 'Mermaid diagram source code',
    });
    this.editors.push(editor);
    editorWrap.append(editorHead, editor.element);

    const toggleEdit = (next: boolean) => {
      editing = next;
      stage.hidden = editing;
      editorWrap.hidden = !editing;
      previewBtn.classList.toggle('primary', !editing);
      editBtn.classList.toggle('primary', editing);
    };

    const drawDiagram = async () => {
      errBox.hidden = true;
      stage.replaceChildren();
      const loading = document.createElement('p');
      loading.className = 'muted';
      loading.textContent = 'Rendering Mermaid diagram…';
      stage.appendChild(loading);
      try {
        const isLight = document.documentElement.dataset.theme === 'light';
        mermaid.initialize({
          startOnLoad: false,
          securityLevel: 'strict',
          theme: isLight ? 'default' : 'dark',
          flowchart: { htmlLabels: false },
        });
        const renderId = `jmermaid-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 6)}`;
        const { svg } = await mermaid.render(renderId, activeCode);
        lastSvg = svg;
        const parsed = new DOMParser().parseFromString(svg, 'image/svg+xml');
        const svgNode = parsed.documentElement;
        if (svgNode && svgNode.nodeName.toLowerCase() === 'svg') {
          stage.replaceChildren(document.importNode(svgNode, true));
        } else {
          throw new Error('Could not parse Mermaid SVG output.');
        }
      } catch (err) {
        stage.replaceChildren();
        errBox.textContent = `Mermaid syntax error: ${err instanceof Error ? err.message : String(err)}`;
        errBox.hidden = false;
      }
    };

    this.bodyEl.append(stage, errBox, editorWrap);
    void drawDiagram();
  }

  private renderMath(title: string, initialTex: string, projectId?: string) {
    let activeTex = initialTex || '$$E = mc^2$$';
    let editing = false;

    const saved = ProjectVault.recordVersion({ projectId, title, kind: 'math', language: 'latex', content: activeTex });
    const project = saved.project;
    this.actions.onProjectsChanged?.();

    const previewBtn = this.addToolbarBtn('∑ Rendered', () => toggleEdit(false), true);
    const editBtn = this.addToolbarBtn('✎ Edit LaTeX', () => toggleEdit(true));
    this.addToolbarBtn('Copy LaTeX', () => this.actions.onCopy(activeTex));

    const stage = document.createElement('div');
    stage.className = 'canvas-math-stage';

    const editorWrap = document.createElement('div');
    editorWrap.className = 'canvas-code-wrap';
    editorWrap.hidden = true;
    const editorHead = document.createElement('div');
    editorHead.className = 'canvas-editor-head';
    const meta = document.createElement('span');
    meta.className = 'canvas-code-meta-inline';
    meta.textContent = 'KATEX LATEX SOURCE ($$...$$ display · $...$ inline)';
    const runBtn = document.createElement('button');
    runBtn.type = 'button';
    runBtn.className = 'canvas-mini-btn primary';
    runBtn.textContent = '▶ Render Math';
    runBtn.onclick = () => {
      activeTex = editor.getValue().trim();
      ProjectVault.recordVersion({ projectId: project.id, title, kind: 'math', language: 'latex', content: activeTex, note: 'edited' });
      this.actions.onProjectsChanged?.();
      toggleEdit(false);
      drawMath();
    };
    editorHead.append(meta, runBtn);
    const editor = createStudioEditor({
      initialValue: activeTex, language: 'text', ariaLabel: 'LaTeX math source editor',
    });
    this.editors.push(editor);
    editorWrap.append(editorHead, editor.element);

    const toggleEdit = (next: boolean) => {
      editing = next;
      stage.hidden = editing;
      editorWrap.hidden = !editing;
      previewBtn.classList.toggle('primary', !editing);
      editBtn.classList.toggle('primary', editing);
    };

    const drawMath = () => {
      stage.replaceChildren();
      const blocks = activeTex.split(/\n{2,}/).filter(b => b.trim());
      if (!blocks.length) {
        const empty = document.createElement('p');
        empty.className = 'muted';
        empty.textContent = 'No LaTeX equations provided.';
        stage.appendChild(empty);
        return;
      }
      for (const block of blocks) {
        const card = document.createElement('div');
        card.className = 'canvas-math-block';
        appendMathAwareText(card, block.trim(), true);
        stage.appendChild(card);
      }
    };

    this.bodyEl.append(stage, editorWrap);
    drawMath();
  }

  private renderPython(title: string, initialCode: string, initialPreviewUrl?: string, projectId?: string) {
    let activeCode = initialCode || 'print("Hello from Pyodide Python 3!")';
    const saved = ProjectVault.recordVersion({ projectId, title, kind: 'python', language: 'python', content: activeCode });
    const project = saved.project;
    this.actions.onProjectsChanged?.();

    const runPython = () => {
      activeCode = editor.getValue();
      ProjectVault.recordVersion({ projectId: project.id, title, kind: 'python', language: 'python', content: activeCode, note: 'run' });
      this.actions.onProjectsChanged?.();
      const url = this.actions.onStagePython?.(activeCode) || '';
      this.suspendPreview();
      if (url) {
        frame.removeAttribute('srcdoc');
        frame.src = 'about:blank';
        window.setTimeout(() => { if (frame.isConnected) frame.src = url; }, 24);
      } else {
        frame.srcdoc = '<!doctype html><body style="background:#080d16;color:#9eb3d1;font-family:monospace;padding:12px">Pyodide Python execution runs inside the Vishal Jarvis Android app.</body>';
      }
    };

    this.addToolbarBtn('▶ Run Python', runPython, true);
    this.addToolbarBtn('Copy Code', () => this.actions.onCopy(editor.getValue()));
    this.addToolbarBtn('Share', () => this.actions.onShare(editor.getValue()));

    const editorWrap = document.createElement('div');
    editorWrap.className = 'canvas-code-wrap';
    const editorHead = document.createElement('div');
    editorHead.className = 'canvas-editor-head';
    const meta = document.createElement('span');
    meta.className = 'canvas-code-meta-inline';
    meta.textContent = 'PYTHON 3 (PYODIDE WEBASSEMBLY)';
    editorHead.appendChild(meta);
    const editor = createStudioEditor({
      initialValue: activeCode, language: 'python', ariaLabel: 'Python 3 live code editor',
    });
    this.editors.push(editor);
    editorWrap.append(editorHead, editor.element);

    const frameWrap = document.createElement('div');
    frameWrap.className = 'canvas-iframe-wrap canvas-python-runner';
    const frame = document.createElement('iframe');
    frame.className = 'canvas-iframe canvas-python-frame';
    frame.setAttribute('sandbox', 'allow-scripts');
    frame.setAttribute('title', 'Pyodide Python 3 Live Console');
    // Register like the HTML preview so suspend/teardown reach this frame too.
    this.activeIframe = frame;
    frameWrap.appendChild(frame);

    this.bodyEl.append(editorWrap, frameWrap);
    if (initialPreviewUrl) {
      frame.src = initialPreviewUrl;
    } else {
      runPython();
    }
  }

  private renderEmpty(msg: string) {
    const p = document.createElement('p');
    p.className = 'muted';
    p.textContent = msg;
    this.bodyEl.appendChild(p);
  }
}

/**
 * Safely renders mixed plain text and LaTeX math ($...$ inline and $$...$$ display)
 * using KaTeX with `trust: false` and pure text nodes for non-math text (zero raw innerHTML XSS).
 */
function appendMathAwareText(target: HTMLElement, raw: string, treatBareLatex = false) {
  target.replaceChildren();
  const text = String(raw || '');
  const hasDelimiters = /\$\$[\s\S]+?\$\$|\$[^$\n]+\$/.test(text);
  if (treatBareLatex && !hasDelimiters && /\\[a-zA-Z]+|[_^]\{/.test(text)) {
    const box = document.createElement('div');
    box.className = 'canvas-math-display';
    katex.render(text, box, { displayMode: true, throwOnError: false, trust: false, strict: false });
    target.appendChild(box);
    return;
  }
  const re = /\$\$([\s\S]+?)\$\$|\$([^$\n]+?)\$/g;
  let last = 0;
  let m: RegExpExecArray | null;
  while ((m = re.exec(text)) !== null) {
    if (m.index > last) {
      const seg = text.slice(last, m.index);
      const span = document.createElement('span');
      span.className = 'canvas-math-text';
      span.textContent = seg;
      target.appendChild(span);
    }
    const isDisplay = m[1] !== undefined;
    const expr = (isDisplay ? m[1] : m[2]).trim();
    const node = document.createElement(isDisplay ? 'div' : 'span');
    node.className = isDisplay ? 'canvas-math-display' : 'canvas-math-inline';
    katex.render(expr, node, { displayMode: isDisplay, throwOnError: false, trust: false, strict: false });
    target.appendChild(node);
    last = m.index + m[0].length;
  }
  if (last < text.length) {
    const tail = document.createElement('span');
    tail.className = 'canvas-math-text';
    tail.textContent = text.slice(last);
    target.appendChild(tail);
  }
}

function roundRect(ctx: CanvasRenderingContext2D, x: number, y: number, w: number, h: number, r: number) {
  ctx.beginPath();
  ctx.moveTo(x + r, y);
  ctx.lineTo(x + w - r, y);
  ctx.quadraticCurveTo(x + w, y, x + w, y + r);
  ctx.lineTo(x + w, y + h - r);
  ctx.quadraticCurveTo(x + w, y + h, x + w - r, y + h);
  ctx.lineTo(x + r, y + h);
  ctx.quadraticCurveTo(x, y + h, x, y + h - r);
  ctx.lineTo(x, y + r);
  ctx.quadraticCurveTo(x, y, x + r, y);
  ctx.closePath();
}

function stripFences(raw: string): string {
  const s = raw.trim();
  if (!s.startsWith('```')) return s;
  const nl = s.indexOf('\n');
  let inner = nl > 0 ? s.slice(nl + 1) : s.slice(3);
  if (inner.endsWith('```')) inner = inner.slice(0, -3);
  return inner.trim();
}

function coerceItems(raw: unknown): unknown[] {
  if (Array.isArray(raw)) return raw;
  if (typeof raw === 'string') {
    const cleaned = stripFences(raw);
    try {
      const parsed = JSON.parse(cleaned);
      if (Array.isArray(parsed)) return parsed;
      if (parsed && typeof parsed === 'object') {
        for (const k of ['items', 'questions', 'quiz', 'cards', 'flashcards', 'data']) {
          const val = (parsed as Record<string, unknown>)[k];
          if (Array.isArray(val)) return val;
        }
      }
    } catch { /* ignore */ }
  }
  if (raw && typeof raw === 'object') {
    for (const k of ['items', 'questions', 'quiz', 'cards', 'flashcards', 'data']) {
      const val = (raw as Record<string, unknown>)[k];
      if (Array.isArray(val)) return val;
    }
  }
  return [];
}

function pickStr(obj: Record<string, unknown>, keys: string[]): string {
  for (const k of keys) {
    const v = obj[k];
    if (typeof v === 'string' && v.trim()) return v.trim();
  }
  return '';
}

function normalizeQuiz(raw: unknown): QuizItem | null {
  if (!raw || typeof raw !== 'object') return null;
  const o = raw as Record<string, unknown>;
  const q = pickStr(o, ['q', 'question', 'prompt', 'text', 'title', 'stem']);
  if (!q) return null;
  const rawOpts = o.options ?? o.choices ?? o.answers ?? o.opts;
  let options: string[] = [];
  if (Array.isArray(rawOpts)) {
    options = rawOpts.map(v => String(v ?? '').trim()).filter(Boolean);
  } else if (rawOpts && typeof rawOpts === 'object') {
    options = Object.keys(rawOpts as Record<string, unknown>).sort()
      .map(k => String((rawOpts as Record<string, unknown>)[k] ?? '').trim()).filter(Boolean);
  }
  if (options.length < 2) return null;

  const ansRaw = o.answer ?? o.correct ?? o.correctIndex ?? o.correct_index ?? o.correctAnswer ?? o.correct_answer ?? o.ans;
  let answer = 0;
  if (typeof ansRaw === 'number' && !Number.isNaN(ansRaw)) {
    answer = ansRaw >= 0 && ansRaw < options.length ? ansRaw : ansRaw === options.length ? options.length - 1 : 0;
  } else if (typeof ansRaw === 'string' && ansRaw.trim()) {
    const s = ansRaw.trim().replace(/[০-৯]/g, d => String('০১২৩৪৫৬৭৮৯'.indexOf(d)));
    const exact = options.findIndex(opt => opt.toLowerCase() === s.toLowerCase()
      || opt.replace(/^(?:[A-Ea-e]|[ক-ঙ]|[1-5])[.)ঃ:]\s*/, '').toLowerCase() === s.toLowerCase());
    if (exact >= 0) answer = exact;
    else {
      const letter = s.replace(/[.)ঃ:].*$/, '').trim();
      const bnIdx = 'কখগঘঙ'.indexOf(letter);
      if (bnIdx >= 0 && bnIdx < options.length) answer = bnIdx;
      else if (letter.length === 1 && /^[A-Ea-e]$/.test(letter)) {
        const idx = letter.toUpperCase().charCodeAt(0) - 65;
        if (idx >= 0 && idx < options.length) answer = idx;
      } else if (/^\d+$/.test(letter)) {
        const idx = Number(letter);
        if (idx >= 0 && idx < options.length) answer = idx;
      }
    }
  }
  const explain = pickStr(o, ['explain', 'explanation', 'reason', 'hint', 'detail']);
  return { q, options, answer, ...(explain ? { explain } : {}) };
}

function normalizeFlashcard(raw: unknown): FlashcardItem | null {
  if (!raw || typeof raw !== 'object') return null;
  const o = raw as Record<string, unknown>;
  const front = pickStr(o, ['front', 'question', 'q', 'term', 'word', 'prompt', 'title']);
  const back = pickStr(o, ['back', 'answer', 'a', 'definition', 'meaning', 'explanation', 'detail']);
  if (!front && !back) return null;
  return { front, back };
}

function normalizeChart(raw: unknown): ChartItem | null {
  if (!raw || typeof raw !== 'object') return null;
  const o = raw as Record<string, unknown>;
  const label = pickStr(o, ['label', 'name', 'category', 'title', 'x', 'key']) || 'Item';
  const v = o.value ?? o.amount ?? o.count ?? o.y ?? o.score ?? o.total;
  const num = typeof v === 'number' ? v
    : Number(String(v ?? '').replace(/[০-৯]/g, d => String('০১২৩৪৫৬৭৮৯'.indexOf(d))).replace(/[^0-9.-]/g, ''));
  if (Number.isNaN(num) || !Number.isFinite(num)) return null;
  return { label, value: num };
}
