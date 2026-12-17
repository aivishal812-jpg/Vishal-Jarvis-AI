import katex from 'katex';
import 'katex/dist/katex.min.css';
import mermaid from 'mermaid';
import { mountMathGrapher } from './MathGrapher';
import { ProjectVault } from './ProjectVault';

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
  onModifyWithAi?: (title: string, html: string, instruction: string) => void;
  onArchitectBuild?: (title: string, prompt: string) => void;
  onCancelCoding?: () => void;
  onRetryCoding?: () => void;
  onTalkWhileCoding?: () => void;
  onProjectsChanged?: () => void;
  onOpenChange?: (open: boolean) => void;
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
  private activeIframe: HTMLIFrameElement | null = null;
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
    window.addEventListener('message', ev => {
      const data = ev.data as { type?: string; message?: string; line?: number; level?: string; fps?: number; dataUrl?: string; filename?: string; title?: string; prompt?: string; text?: string; glbUrl?: string; reqId?: string; action?: string; payload?: Record<string, unknown> } | null;
      if (!data || typeof data !== 'object') return;
      if (data.type === 'jarvis-canvas-error' && this.onRuntimeError) {
        this.onRuntimeError(String(data.message || 'Runtime error'), Number(data.line || 0));
      } else if (data.type === 'jarvis-canvas-console' && this.onConsoleMessage) {
        const lvl = data.level === 'error' ? 'error' : data.level === 'warn' ? 'warn' : 'log';
        this.onConsoleMessage(lvl, String(data.message || ''));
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

  private resetListeners() {
    this.dialog.classList.remove('canvas-fullscreen');
    this.onRuntimeError = null;
    this.onConsoleMessage = null;
    this.onFpsUpdate = null;
    this.activeIframe = null;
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

    this.addToolbarBtn('🎤 Talk to Jarvis', () => {
      this.close();
      this.actions.onTalkWhileCoding?.();
    }, true);

    const stopBtn = this.addToolbarBtn('⏹ Stop Build', () => {
      this.actions.onCancelCoding?.();
    });
    stopBtn.hidden = !s.active;
    s.stopBtn = stopBtn;

    const retryBtn = this.addToolbarBtn('↻ Retry Build', () => {
      this.actions.onRetryCoding?.();
    }, true);
    retryBtn.hidden = s.active || (s.stage !== 'error' && s.stage !== 'stopped');
    s.retryBtn = retryBtn;

    this.addToolbarBtn('Copy Live Code', () => this.actions.onCopy(s.code));

    const followBtn = this.addToolbarBtn('↓ Follow Live', () => {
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
    let activeCode = initialCode;
    const saved = ProjectVault.recordVersion({ projectId, title, kind: 'code', language, content: activeCode });
    let project = saved.project;
    this.actions.onProjectsChanged?.();

    this.addToolbarBtn('Copy Code', () => this.actions.onCopy(activeCode), true);
    this.addToolbarBtn('Share', () => this.actions.onShare(activeCode));

    const wrap = document.createElement('div');
    wrap.className = 'canvas-code-wrap';
    const meta = document.createElement('div');
    meta.className = 'canvas-code-meta';
    const pre = document.createElement('pre');
    pre.className = 'canvas-code';
    const codeEl = document.createElement('code');

    const drawCode = (code: string) => {
      activeCode = code;
      meta.textContent = `${language.toUpperCase()} · ${code.split('\n').length} lines`;
      codeEl.replaceChildren(highlightCodeSafe(code));
    };

    if (project.versions.length > 1) {
      const verSelect = document.createElement('select');
      verSelect.className = 'canvas-version-select';
      verSelect.setAttribute('aria-label', 'Switch saved version');
      project.versions.forEach((v, i) => {
        const opt = document.createElement('option');
        opt.value = String(i);
        opt.textContent = v.label;
        verSelect.appendChild(opt);
      });
      verSelect.value = String(saved.versionIndex);
      verSelect.onchange = () => {
        const picked = project.versions[Number(verSelect.value)];
        if (picked) drawCode(picked.content);
      };
      this.toolbarEl.appendChild(verSelect);
    }

    drawCode(activeCode);
    pre.appendChild(codeEl);
    wrap.append(meta, pre);
    this.bodyEl.appendChild(wrap);
  }

  private renderHtml(title: string, initialHtml: string, initialPreviewUrl?: string, projectId?: string, versionNote?: string) {
    let mode: 'preview' | 'code' = 'preview';
    let fullscreen = false;
    let desktopMode = false;
    let consoleOpen = false;
    let activeHtml = initialHtml;
    let activePreviewUrl = initialPreviewUrl || '';
    const errors: string[] = [];
    const logs: ConsoleEntry[] = [];

    const saved = ProjectVault.recordVersion({
      projectId,
      title,
      kind: 'html',
      language: 'html',
      content: activeHtml,
      note: versionNote,
    });
    let project = saved.project;
    let activeVersionIdx = saved.versionIndex;
    this.actions.onProjectsChanged?.();

    const previewBtn = this.addToolbarBtn('Live Preview', () => setMode('preview'), true);
    const codeBtn = this.addToolbarBtn('✎ Code Editor', () => setMode('code'));

    const verSelect = document.createElement('select');
    verSelect.className = 'canvas-version-select';
    verSelect.setAttribute('aria-label', 'Version history');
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
      activeHtml = v.content;
      editor.value = activeHtml;
      updateEditorMeta();
      activePreviewUrl = this.actions.onStageHtml?.(activeHtml) || '';
      setMode('preview');
      reloadFrame();
    };
    this.toolbarEl.appendChild(verSelect);

    const consoleBtn = this.addToolbarBtn('🖥️ Console (0)', () => {
      consoleOpen = !consoleOpen;
      consolePanel.hidden = !consoleOpen;
      consoleBtn.classList.toggle('primary', consoleOpen);
    });

    const fpsPill = document.createElement('span');
    fpsPill.className = 'canvas-fps-pill';
    fpsPill.textContent = '-- FPS';
    this.toolbarEl.appendChild(fpsPill);

    const fullBtn = this.addToolbarBtn('⛶ Fullscreen', () => {
      fullscreen = !fullscreen;
      this.dialog.classList.toggle('canvas-fullscreen', fullscreen);
      fullBtn.textContent = fullscreen ? '⤡ Exit Full' : '⛶ Fullscreen';
      fullBtn.classList.toggle('primary', fullscreen);
    });
    const vpBtn = this.addToolbarBtn('💻 Desktop', () => {
      desktopMode = !desktopMode;
      frameWrap.classList.toggle('desktop-viewport', desktopMode);
      vpBtn.textContent = desktopMode ? '📱 Mobile' : '💻 Desktop';
    });

    const reloadFrame = () => {
      errors.length = 0;
      logs.length = 0;
      renderConsole();
      errorBar.hidden = true;
      fpsPill.textContent = '-- FPS';
      if (activePreviewUrl) {
        frame.removeAttribute('srcdoc');
        frame.src = activePreviewUrl;
      } else {
        const staged = this.actions.onStageHtml?.(activeHtml) || '';
        if (staged) {
          activePreviewUrl = staged;
          frame.removeAttribute('srcdoc');
          frame.src = staged;
        } else {
          frame.removeAttribute('src');
          frame.srcdoc = activeHtml;
        }
      }
    };

    this.addToolbarBtn('↻ Restart', () => {
      setMode('preview');
      frame.src = 'about:blank';
      window.setTimeout(reloadFrame, 24);
    });
    if (this.actions.onExportHtml) {
      this.addToolbarBtn('💾 .html', () => this.actions.onExportHtml?.(title, activeHtml));
    }
    if (this.actions.onExportZip) {
      this.addToolbarBtn('📦 .zip', () => this.actions.onExportZip?.(title, activeHtml));
    }
    this.addToolbarBtn('Copy', () => this.actions.onCopy(activeHtml));

    const frameWrap = document.createElement('div');
    frameWrap.className = 'canvas-iframe-wrap';

    const frame = document.createElement('iframe');
    frame.className = 'canvas-iframe';
    frame.setAttribute('sandbox', 'allow-scripts allow-same-origin allow-popups');
    frame.setAttribute('allow', 'camera; microphone; fullscreen; xr-spatial-tracking; accelerometer; gyroscope');
    frame.setAttribute('title', 'Jarvis Live Studio Preview');
    this.activeIframe = frame;
    frameWrap.appendChild(frame);

    const errorBar = document.createElement('div');
    errorBar.className = 'canvas-error-bar';
    errorBar.hidden = true;
    const errorMsg = document.createElement('span');
    errorMsg.className = 'canvas-error-msg';
    const fixBtn = document.createElement('button');
    fixBtn.type = 'button';
    fixBtn.className = 'canvas-btn primary canvas-fix-btn';
    fixBtn.textContent = '🔧 Auto-Fix';
    fixBtn.onclick = () => {
      this.actions.onAutoFix?.(title, activeHtml, [...errors]);
    };
    errorBar.append(errorMsg, fixBtn);

    // Collapsible DevTools Console Panel
    const consolePanel = document.createElement('div');
    consolePanel.className = 'canvas-console';
    consolePanel.hidden = true;
    const consoleHead = document.createElement('div');
    consoleHead.className = 'canvas-console-head';
    const consoleTitle = document.createElement('span');
    consoleTitle.textContent = 'DevTools Console';
    const consoleActions = document.createElement('div');
    consoleActions.className = 'canvas-console-actions';
    const consoleClear = document.createElement('button');
    consoleClear.type = 'button';
    consoleClear.className = 'canvas-mini-btn';
    consoleClear.textContent = 'Clear';
    consoleClear.onclick = () => { logs.length = 0; renderConsole(); };
    consoleActions.appendChild(consoleClear);
    consoleHead.append(consoleTitle, consoleActions);
    const consoleList = document.createElement('div');
    consoleList.className = 'canvas-console-list';
    consolePanel.append(consoleHead, consoleList);

    const renderConsole = () => {
      consoleBtn.textContent = `🖥️ Console (${logs.length})`;
      consoleBtn.classList.toggle('has-error', errors.length > 0);
      consoleList.replaceChildren();
      if (!logs.length) {
        const empty = document.createElement('div');
        empty.className = 'console-empty';
        empty.textContent = 'No console logs yet. Use console.log(), console.warn(), or console.error() inside your code.';
        consoleList.appendChild(empty);
        return;
      }
      for (const entry of logs) {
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
      if (logs.length > 80) logs.shift();
      renderConsole();
    };

    this.onRuntimeError = (message, line) => {
      const formatted = line > 0 ? `Line ${line}: ${message}` : message;
      if (!errors.includes(formatted) && errors.length < 5) {
        errors.push(formatted);
      }
      errorMsg.textContent = `Runtime error (${errors.length}): ${errors[0]}`;
      errorBar.hidden = false;
      pushLog('error', formatted);
    };

    this.onConsoleMessage = (level, message) => {
      if (level === 'error' && errors.length < 5 && !errors.includes(message)) {
        errors.push(message);
      }
      pushLog(level, message);
    };

    this.onFpsUpdate = fps => {
      fpsPill.textContent = `${fps} FPS`;
      fpsPill.classList.toggle('fps-low', fps > 0 && fps < 30);
    };

    // Live Editable Source Code Editor
    const editorWrap = document.createElement('div');
    editorWrap.className = 'canvas-code-wrap';
    editorWrap.hidden = true;
    const editorHead = document.createElement('div');
    editorHead.className = 'canvas-editor-head';
    const meta = document.createElement('span');
    meta.className = 'canvas-code-meta-inline';
    const editorBtns = document.createElement('div');
    editorBtns.className = 'canvas-editor-btns';

    const resetBtn = document.createElement('button');
    resetBtn.type = 'button';
    resetBtn.className = 'canvas-mini-btn';
    resetBtn.textContent = 'Revert';
    resetBtn.onclick = () => {
      editor.value = activeHtml;
      updateEditorMeta();
    };

    const runBtn = document.createElement('button');
    runBtn.type = 'button';
    runBtn.className = 'canvas-mini-btn primary';
    runBtn.textContent = '▶ Run Changes';
    runBtn.onclick = () => {
      const edited = editor.value;
      activeHtml = edited;
      const nextSaved = ProjectVault.recordVersion({
        projectId: project.id,
        title,
        kind: 'html',
        language: 'html',
        content: activeHtml,
        note: 'edited',
      });
      project = nextSaved.project;
      activeVersionIdx = nextSaved.versionIndex;
      syncVersionOptions();
      this.actions.onProjectsChanged?.();
      activePreviewUrl = this.actions.onStageHtml?.(activeHtml) || '';
      setMode('preview');
      frame.src = 'about:blank';
      window.setTimeout(reloadFrame, 24);
    };

    editorBtns.append(resetBtn, runBtn);
    editorHead.append(meta, editorBtns);

    const editor = document.createElement('textarea');
    editor.className = 'canvas-editor';
    editor.value = activeHtml;
    editor.setAttribute('spellcheck', 'false');
    editor.setAttribute('autocapitalize', 'off');
    editor.setAttribute('autocomplete', 'off');
    editor.setAttribute('aria-label', 'Live HTML CSS JavaScript source editor');
    const updateEditorMeta = () => {
      const dirty = editor.value !== activeHtml;
      meta.textContent = `HTML5 / CSS3 / JS · ${editor.value.split('\n').length} lines${dirty ? ' · unsaved' : ''}`;
    };
    editor.addEventListener('input', updateEditorMeta);
    updateEditorMeta();

    editorWrap.append(editorHead, editor);

    // Bottom "Modify with AI" bar
    const modifyBar = document.createElement('div');
    modifyBar.className = 'canvas-modify-bar';
    if (this.actions.onModifyWithAi) {
      const modInput = document.createElement('input');
      modInput.type = 'text';
      modInput.placeholder = '✨ Modify with AI (e.g. add sound effects, boss level, neon theme)…';
      modInput.setAttribute('aria-label', 'Ask Jarvis to modify this project');
      const modBtn = document.createElement('button');
      modBtn.type = 'button';
      modBtn.className = 'primary';
      modBtn.textContent = '✨ Apply';
      const triggerModify = () => {
        const instruction = modInput.value.trim();
        if (!instruction) return;
        const latestCode = mode === 'code' ? editor.value : activeHtml;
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
      frameWrap.hidden = mode !== 'preview';
      editorWrap.hidden = mode !== 'code';
      previewBtn.classList.toggle('primary', mode === 'preview');
      codeBtn.classList.toggle('primary', mode === 'code');
    };

    this.bodyEl.append(frameWrap, errorBar, consolePanel, editorWrap, modifyBar);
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
      activeCode = editor.value.trim();
      ProjectVault.recordVersion({ projectId: project.id, title, kind: 'diagram', language: 'mermaid', content: activeCode, note: 'edited' });
      this.actions.onProjectsChanged?.();
      toggleEdit(false);
      void drawDiagram();
    };
    editorHead.append(meta, runBtn);
    const editor = document.createElement('textarea');
    editor.className = 'canvas-editor';
    editor.value = activeCode;
    editor.setAttribute('spellcheck', 'false');
    editor.setAttribute('aria-label', 'Mermaid diagram source code');
    editorWrap.append(editorHead, editor);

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
      activeTex = editor.value.trim();
      ProjectVault.recordVersion({ projectId: project.id, title, kind: 'math', language: 'latex', content: activeTex, note: 'edited' });
      this.actions.onProjectsChanged?.();
      toggleEdit(false);
      drawMath();
    };
    editorHead.append(meta, runBtn);
    const editor = document.createElement('textarea');
    editor.className = 'canvas-editor';
    editor.value = activeTex;
    editor.setAttribute('spellcheck', 'false');
    editor.setAttribute('aria-label', 'LaTeX math source editor');
    editorWrap.append(editorHead, editor);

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
      activeCode = editor.value;
      ProjectVault.recordVersion({ projectId: project.id, title, kind: 'python', language: 'python', content: activeCode, note: 'run' });
      this.actions.onProjectsChanged?.();
      const url = this.actions.onStagePython?.(activeCode) || '';
      if (url) {
        frame.removeAttribute('srcdoc');
        frame.src = 'about:blank';
        window.setTimeout(() => { frame.src = url; }, 24);
      } else {
        frame.srcdoc = '<!doctype html><body style="background:#080d16;color:#9eb3d1;font-family:monospace;padding:12px">Pyodide Python execution runs inside the Vishal Jarvis Android app.</body>';
      }
    };

    this.addToolbarBtn('▶ Run Python', runPython, true);
    this.addToolbarBtn('Copy Code', () => this.actions.onCopy(editor.value));
    this.addToolbarBtn('Share', () => this.actions.onShare(editor.value));

    const editorWrap = document.createElement('div');
    editorWrap.className = 'canvas-code-wrap';
    const editorHead = document.createElement('div');
    editorHead.className = 'canvas-editor-head';
    const meta = document.createElement('span');
    meta.className = 'canvas-code-meta-inline';
    meta.textContent = 'PYTHON 3 (PYODIDE WEBASSEMBLY)';
    editorHead.appendChild(meta);
    const editor = document.createElement('textarea');
    editor.className = 'canvas-editor canvas-python-editor';
    editor.value = activeCode;
    editor.setAttribute('spellcheck', 'false');
    editor.setAttribute('autocapitalize', 'off');
    editor.setAttribute('autocomplete', 'off');
    editor.setAttribute('aria-label', 'Python 3 live code editor');
    editorWrap.append(editorHead, editor);

    const frameWrap = document.createElement('div');
    frameWrap.className = 'canvas-iframe-wrap canvas-python-runner';
    const frame = document.createElement('iframe');
    frame.className = 'canvas-iframe canvas-python-frame';
    frame.setAttribute('sandbox', 'allow-scripts');
    frame.setAttribute('title', 'Pyodide Python 3 Live Console');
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

/** Safe token-based code highlighter using pure text nodes (zero innerHTML / zero XSS risk). */
function highlightCodeSafe(code: string): DocumentFragment {
  const frag = document.createDocumentFragment();
  const tokenRe = /(\/\/[^\n]*|#[^\n]*|"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|\b(?:const|let|var|function|return|if|else|for|while|class|import|from|export|def|async|await|public|private|static|void|int|double|boolean|String|new|try|catch|true|false|null|None)\b|\b\d+(?:\.\d+)?\b)/g;
  let last = 0;
  let m: RegExpExecArray | null;
  while ((m = tokenRe.exec(code)) !== null) {
    if (m.index > last) frag.appendChild(document.createTextNode(code.slice(last, m.index)));
    const tok = m[0];
    const span = document.createElement('span');
    if (tok.startsWith('//') || tok.startsWith('#')) span.className = 'tok-comment';
    else if (tok.startsWith('"') || tok.startsWith('\'')) span.className = 'tok-str';
    else if (/^\d/.test(tok)) span.className = 'tok-num';
    else span.className = 'tok-kw';
    span.textContent = tok;
    frag.appendChild(span);
    last = m.index + tok.length;
  }
  if (last < code.length) frag.appendChild(document.createTextNode(code.slice(last)));
  return frag;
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
