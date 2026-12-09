/**
 * Principal Full-Stack Software Architect — 7-Branch Engineering Mind Map & Live Code Auditor Studio.
 * Self-contained single-file HTML5 + CSS3 + ES6 web app built strictly following Branches 1–7:
 *  - Branch 1: Single-source STATE machine + CONFIG + 5-layer separation (A–E)
 *  - Branch 2: Self-documenting, zero placeholders, 100% wired controls
 *  - Branch 3: Input validation, Normal/Empty/Loading/Error states, safe localStorage auto-recovery
 *  - Branch 4: :root CSS Design Tokens, WCAG AA+, 44px+ touch targets, keyboard shortcuts, toast + safe inline confirm
 *  - Branch 5: Event delegation, debounced search, GPU transforms, cleanup on unload
 *  - Branch 6: Strict XSS prevention (createElement + textContent only), zero hardcoded secrets
 *  - Branch 7: Built-in live 7-Branch Pre-Output Self-Auditor + 1-Click Build with Jarvis AI
 */
export const ARCHITECT_MINDMAP_STUDIO_HTML = `<!doctype html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,viewport-fit=cover">
  <title>Principal Architect · 7-Branch Engineering Studio</title>
  <style>
    :root {
      --bg-base: #070b14;
      --bg-radial: radial-gradient(circle at 18% 0%, #162544 0%, #091020 48%, #05080f 100%);
      --surface: rgba(15, 23, 42, 0.86);
      --surface-elevated: rgba(24, 36, 62, 0.92);
      --surface-subtle: rgba(148, 163, 184, 0.08);
      --border: rgba(148, 163, 184, 0.22);
      --border-strong: rgba(96, 165, 250, 0.45);
      --accent: #38bdf8;
      --accent-strong: #2563eb;
      --accent-soft: rgba(56, 189, 248, 0.16);
      --success: #34d399;
      --success-soft: rgba(52, 211, 153, 0.16);
      --warn: #fbbf24;
      --warn-soft: rgba(251, 191, 36, 0.16);
      --danger: #fb7185;
      --danger-soft: rgba(251, 113, 133, 0.16);
      --text-primary: #f1f5f9;
      --text-muted: #94a3b8;
      --radius-sm: 10px;
      --radius-md: 16px;
      --radius-lg: 22px;
      --radius-pill: 999px;
      --shadow-card: 0 14px 36px rgba(2, 6, 23, 0.48);
      --ease: 200ms cubic-bezier(0.22, 1, 0.36, 1);
      --space-1: 6px;
      --space-2: 10px;
      --space-3: 14px;
      --space-4: 18px;
      --font-sans: system-ui, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
      --font-mono: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
    }

    *, *::before, *::after { box-sizing: border-box; margin: 0; padding: 0; }
    html, body {
      min-height: 100dvh;
      background: var(--bg-base);
      background-image: var(--bg-radial);
      color: var(--text-primary);
      font-family: var(--font-sans);
      font-size: 14px;
      line-height: 1.5;
      -webkit-font-smoothing: antialiased;
      touch-action: manipulation;
    }

    .app-shell {
      width: min(100%, 980px);
      min-height: 100dvh;
      margin: 0 auto;
      padding: var(--space-3) var(--space-3) 86px;
      display: flex;
      flex-direction: column;
      gap: var(--space-3);
    }

    .topbar {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: var(--space-2);
      padding: var(--space-3) var(--space-4);
      border-radius: var(--radius-lg);
      background: var(--surface);
      border: 1px solid var(--border);
      box-shadow: var(--shadow-card);
      backdrop-filter: blur(14px);
    }
    .brand { display: flex; flex-direction: column; gap: 2px; }
    .brand-title { font-size: 17px; font-weight: 800; letter-spacing: -0.02em; display: flex; align-items: center; gap: 8px; }
    .brand-sub { font-size: 12px; color: var(--text-muted); }
    .phase-pill {
      display: inline-flex;
      align-items: center;
      gap: 6px;
      padding: 6px 12px;
      border-radius: var(--radius-pill);
      font-size: 11.5px;
      font-weight: 700;
      letter-spacing: 0.03em;
      background: var(--success-soft);
      color: var(--success);
      border: 1px solid rgba(52, 211, 153, 0.35);
    }
    .phase-pill[data-phase="LOADING"] { background: var(--accent-soft); color: var(--accent); border-color: var(--border-strong); }
    .phase-pill[data-phase="ERROR"] { background: var(--danger-soft); color: var(--danger); border-color: rgba(251, 113, 133, 0.4); }

    .tabs {
      display: grid;
      grid-template-columns: repeat(3, 1fr);
      gap: 8px;
      padding: 6px;
      border-radius: var(--radius-md);
      background: var(--surface);
      border: 1px solid var(--border);
    }
    .tab-btn {
      min-height: 44px;
      padding: 8px 10px;
      border-radius: var(--radius-sm);
      border: 1px solid transparent;
      background: transparent;
      color: var(--text-muted);
      font-weight: 700;
      font-size: 13px;
      cursor: pointer;
      transition: background var(--ease), color var(--ease), border-color var(--ease), transform var(--ease);
    }
    .tab-btn:hover { color: var(--text-primary); background: var(--surface-subtle); }
    .tab-btn.active {
      background: linear-gradient(135deg, rgba(56, 189, 248, 0.22), rgba(37, 99, 235, 0.28));
      color: #ffffff;
      border-color: var(--border-strong);
    }
    .tab-btn:active { transform: scale(0.98); }

    .card {
      padding: var(--space-4);
      border-radius: var(--radius-lg);
      background: var(--surface);
      border: 1px solid var(--border);
      box-shadow: var(--shadow-card);
      display: flex;
      flex-direction: column;
      gap: var(--space-3);
    }
    .card-head {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: var(--space-2);
    }
    .card-title { font-size: 15px; font-weight: 750; }
    .muted { color: var(--text-muted); font-size: 12.5px; }

    .preset-row { display: flex; flex-wrap: wrap; gap: 8px; }
    .chip-btn {
      min-height: 44px;
      padding: 8px 14px;
      border-radius: var(--radius-pill);
      border: 1px solid var(--border);
      background: var(--surface-elevated);
      color: var(--text-primary);
      font-size: 12.5px;
      font-weight: 650;
      cursor: pointer;
      transition: border-color var(--ease), background var(--ease), transform var(--ease);
    }
    .chip-btn:hover { border-color: var(--accent); background: var(--accent-soft); }
    .chip-btn:active { transform: scale(0.97); }
    .chip-btn.selected { border-color: var(--accent); background: var(--accent-soft); color: #e0f2fe; }

    .field-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: var(--space-3); }
    .field { display: flex; flex-direction: column; gap: 6px; }
    .field label { font-size: 12px; font-weight: 700; color: #cbd5e1; letter-spacing: 0.02em; }

    input[type="text"], input[type="search"], select, textarea {
      width: 100%;
      min-height: 44px;
      padding: 10px 12px;
      border-radius: var(--radius-sm);
      border: 1px solid var(--border);
      background: rgba(6, 11, 24, 0.85);
      color: var(--text-primary);
      font-family: var(--font-sans);
      font-size: 13.5px;
      outline: none;
      transition: border-color var(--ease), box-shadow var(--ease);
    }
    textarea { min-height: 112px; resize: vertical; font-family: var(--font-mono); font-size: 12.5px; line-height: 1.45; }
    input:focus, select:focus, textarea:focus, button:focus-visible {
      border-color: var(--accent);
      box-shadow: 0 0 0 3px rgba(56, 189, 248, 0.25);
    }

    .row { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; }
    .row-grow { flex: 1 1 200px; }

    .btn {
      min-height: 44px;
      padding: 10px 16px;
      border-radius: var(--radius-sm);
      border: 1px solid var(--border);
      background: var(--surface-elevated);
      color: var(--text-primary);
      font-weight: 700;
      font-size: 13px;
      cursor: pointer;
      display: inline-flex;
      align-items: center;
      justify-content: center;
      gap: 6px;
      transition: background var(--ease), border-color var(--ease), transform var(--ease), opacity var(--ease);
    }
    .btn:hover:not(:disabled) { border-color: var(--border-strong); background: rgba(37, 99, 235, 0.24); }
    .btn:active:not(:disabled) { transform: scale(0.98); }
    .btn:disabled { opacity: 0.55; cursor: not-allowed; }
    .btn.primary {
      background: linear-gradient(135deg, #0284c7, #2563eb);
      border-color: rgba(125, 211, 252, 0.55);
      color: #ffffff;
    }
    .btn.primary:hover:not(:disabled) { background: linear-gradient(135deg, #0ea5e9, #3b82f6); }
    .btn.danger { background: var(--danger-soft); border-color: rgba(251, 113, 133, 0.45); color: #fecdd3; }
    .btn.ghost { background: transparent; }

    .feature-list { list-style: none; display: flex; flex-direction: column; gap: 8px; }
    .feature-item {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 10px;
      padding: 10px 12px;
      border-radius: var(--radius-sm);
      background: var(--surface-subtle);
      border: 1px solid var(--border);
    }
    .feature-text { font-size: 13px; word-break: break-word; }
    .icon-btn {
      min-width: 44px;
      min-height: 44px;
      border-radius: var(--radius-sm);
      border: 1px solid var(--border);
      background: rgba(15, 23, 42, 0.7);
      color: var(--text-muted);
      font-weight: 800;
      cursor: pointer;
      flex-shrink: 0;
      transition: color var(--ease), border-color var(--ease), background var(--ease);
    }
    .icon-btn:hover { color: var(--danger); border-color: rgba(251, 113, 133, 0.5); background: var(--danger-soft); }

    .progress-wrap { display: flex; flex-direction: column; gap: 6px; }
    .progress-track {
      height: 10px;
      border-radius: var(--radius-pill);
      background: rgba(148, 163, 184, 0.16);
      overflow: hidden;
    }
    .progress-fill {
      height: 100%;
      width: 100%;
      border-radius: var(--radius-pill);
      background: linear-gradient(90deg, #38bdf8, #34d399);
      transform-origin: left center;
      transition: transform var(--ease);
    }

    .branch-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(280px, 1fr)); gap: var(--space-3); }
    .branch-card {
      padding: var(--space-3);
      border-radius: var(--radius-md);
      background: var(--surface-elevated);
      border: 1px solid var(--border);
      display: flex;
      flex-direction: column;
      gap: 10px;
    }
    .branch-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
    .branch-tag {
      padding: 3px 9px;
      border-radius: var(--radius-pill);
      font-size: 11px;
      font-weight: 800;
      background: var(--accent-soft);
      color: var(--accent);
    }
    .branch-name { font-size: 13.5px; font-weight: 750; flex: 1; }
    .node-list { list-style: none; display: flex; flex-direction: column; gap: 6px; }
    .node-btn {
      width: 100%;
      min-height: 44px;
      padding: 8px 10px;
      border-radius: var(--radius-sm);
      border: 1px solid var(--border);
      background: rgba(7, 11, 20, 0.55);
      color: var(--text-primary);
      text-align: left;
      cursor: pointer;
      display: flex;
      align-items: flex-start;
      gap: 10px;
      transition: border-color var(--ease), background var(--ease);
    }
    .node-btn.checked { border-color: rgba(52, 211, 153, 0.48); background: rgba(16, 185, 129, 0.1); }
    .node-check {
      width: 20px;
      height: 20px;
      border-radius: 6px;
      border: 1.5px solid var(--border-strong);
      display: inline-flex;
      align-items: center;
      justify-content: center;
      font-size: 12px;
      font-weight: 900;
      flex-shrink: 0;
      margin-top: 2px;
      color: #052e16;
      background: transparent;
    }
    .node-btn.checked .node-check { background: var(--success); border-color: var(--success); }
    .node-title { font-size: 12.5px; font-weight: 700; display: block; }
    .node-desc { font-size: 11.5px; color: var(--text-muted); display: block; margin-top: 2px; }

    .score-banner {
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: var(--space-3);
      padding: var(--space-3);
      border-radius: var(--radius-md);
      background: rgba(6, 11, 24, 0.78);
      border: 1px solid var(--border);
    }
    .score-num { font-size: 32px; font-weight: 900; letter-spacing: -0.03em; color: var(--success); }
    .score-num.warn { color: var(--warn); }
    .score-num.bad { color: var(--danger); }

    .audit-list { list-style: none; display: flex; flex-direction: column; gap: 8px; }
    .audit-item {
      padding: 10px 12px;
      border-radius: var(--radius-sm);
      border: 1px solid var(--border);
      background: var(--surface-subtle);
      display: flex;
      align-items: flex-start;
      gap: 10px;
    }
    .audit-badge {
      padding: 3px 8px;
      border-radius: var(--radius-pill);
      font-size: 11px;
      font-weight: 800;
      flex-shrink: 0;
    }
    .audit-badge.pass { background: var(--success-soft); color: var(--success); }
    .audit-badge.warn { background: var(--warn-soft); color: var(--warn); }
    .audit-badge.fail { background: var(--danger-soft); color: var(--danger); }

    .inline-banner {
      padding: 12px 14px;
      border-radius: var(--radius-md);
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: 10px;
      border: 1px solid rgba(251, 113, 133, 0.45);
      background: var(--danger-soft);
      color: #ffe4e6;
    }
    .empty-state {
      padding: 24px 16px;
      border-radius: var(--radius-md);
      border: 1px dashed var(--border);
      text-align: center;
      color: var(--text-muted);
      font-size: 13px;
    }
    .prompt-preview {
      max-height: 220px;
      overflow: auto;
      padding: 12px;
      border-radius: var(--radius-sm);
      background: rgba(3, 7, 18, 0.9);
      border: 1px solid var(--border);
      font-family: var(--font-mono);
      font-size: 11.5px;
      white-space: pre-wrap;
      color: #cbd5e1;
    }
    .toast {
      position: fixed;
      left: 50%;
      bottom: 18px;
      transform: translateX(-50%) translateY(20px);
      opacity: 0;
      pointer-events: none;
      padding: 11px 18px;
      border-radius: var(--radius-pill);
      background: rgba(15, 23, 42, 0.96);
      border: 1px solid var(--border-strong);
      color: #f8fafc;
      font-size: 13px;
      font-weight: 650;
      box-shadow: 0 12px 32px rgba(0, 0, 0, 0.55);
      transition: transform var(--ease), opacity var(--ease);
      z-index: 50;
      max-width: calc(100vw - 24px);
      text-align: center;
    }
    .toast.show { opacity: 1; transform: translateX(-50%) translateY(0); }

    [hidden] { display: none !important; }
    @media (max-width: 560px) {
      .app-shell { padding: 10px 10px 84px; }
      .card { padding: 14px; }
      .topbar { padding: 12px 14px; }
    }
  </style>
</head>
<body>
  <div class="app-shell">
    <header class="topbar">
      <div class="brand">
        <div class="brand-title"><span>🧠</span><span>Principal Architect Studio</span></div>
        <div class="brand-sub">7-Branch Engineering Mind Map · Blueprint Builder &amp; Live Self-Auditor</div>
      </div>
      <span id="phase-pill" class="phase-pill" data-phase="READY">READY · 24/24 NODES</span>
    </header>

    <div id="error-banner" class="inline-banner" role="alert" hidden>
      <span id="error-text">Something went wrong.</span>
      <button type="button" id="retry-btn" class="btn">Retry</button>
    </div>

    <div id="confirm-banner" class="inline-banner" role="region" aria-label="Confirm destructive action" hidden>
      <span id="confirm-text">Confirm this action?</span>
      <div class="row">
        <button type="button" id="confirm-cancel" class="btn ghost">Cancel</button>
        <button type="button" id="confirm-yes" class="btn danger">Confirm</button>
      </div>
    </div>

    <nav class="tabs" role="tablist" aria-label="Architect Studio Views">
      <button type="button" class="tab-btn active" data-tab="spec" role="tab" aria-selected="true">1. Blueprint Spec</button>
      <button type="button" class="tab-btn" data-tab="mindmap" role="tab" aria-selected="false">2. 7-Branch Map</button>
      <button type="button" class="tab-btn" data-tab="audit" role="tab" aria-selected="false">3. Live Auditor</button>
    </nav>

    <section id="panel-spec" class="card" aria-label="Project Specification">
      <div class="card-head">
        <div>
          <h2 class="card-title">Central Node · Project Specification</h2>
          <p class="muted">Define your app once, then build directly with Jarvis AI enforcing all 7 engineering branches.</p>
        </div>
        <button type="button" id="reset-spec-btn" class="btn danger" aria-label="Reset current specification">Reset</button>
      </div>

      <div>
        <div class="muted" style="margin-bottom:6px">Quick Starter Presets:</div>
        <div id="preset-row" class="preset-row"></div>
      </div>

      <div class="field-grid">
        <div class="field">
          <label for="project-name">Project Name</label>
          <input id="project-name" type="text" maxlength="80" placeholder="e.g., FocusFlow AI Study Dashboard">
        </div>
        <div class="field">
          <label for="tech-stack">Target Tech Stack</label>
          <select id="tech-stack">
            <option value="Single-file HTML5 + CSS3 + Modern ES6 JavaScript">Single-file HTML5 + CSS3 + ES6 JS</option>
            <option value="Three.js r180 WebGL + Rapier3D Physics + HTML5">Three.js 3D + Rapier3D Physics</option>
            <option value="HTML5 + Tone.js Web Audio Synthesizer">HTML5 + Tone.js Music Studio</option>
            <option value="Python 3 (Pyodide WebAssembly)">Python 3 (Pyodide WASM)</option>
            <option value="React + TypeScript + Tailwind CSS">React + TypeScript + Tailwind</option>
            <option value="Android Kotlin + Jetpack Compose (Material 3)">Android Kotlin + Jetpack Compose</option>
          </select>
        </div>
      </div>

      <div class="field">
        <label for="project-goal">Project Goal</label>
        <input id="project-goal" type="text" maxlength="220" placeholder="What exact problem does this app solve?">
      </div>

      <div class="field">
        <label>Target Devices</label>
        <div id="device-row" class="preset-row"></div>
      </div>

      <div class="field">
        <label for="feature-input">Core Features Needed (3–6 Must-Have Features)</label>
        <div class="row">
          <input id="feature-input" class="row-grow" type="text" maxlength="120" placeholder="Add a must-have feature and press Enter…">
          <button type="button" id="add-feature-btn" class="btn">+ Add</button>
        </div>
        <ul id="feature-list" class="feature-list"></ul>
      </div>

      <div class="row">
        <button type="button" id="build-jarvis-btn" class="btn primary">⚡ Build with Jarvis AI</button>
        <button type="button" id="copy-blueprint-btn" class="btn">📋 Copy Architect Prompt</button>
        <button type="button" id="save-blueprint-btn" class="btn">💾 Save Blueprint</button>
      </div>

      <div class="field">
        <label>Compiled 7-Branch Blueprint Preview</label>
        <pre id="prompt-preview" class="prompt-preview"></pre>
      </div>

      <div class="field">
        <label>Saved Blueprints (<span id="saved-count">0</span>)</label>
        <ul id="saved-list" class="feature-list"></ul>
      </div>
    </section>

    <section id="panel-mindmap" class="card" aria-label="7-Branch Engineering Mind Map" hidden>
      <div class="card-head">
        <div>
          <h2 class="card-title">Engineering Mind Map · Branches 1–7</h2>
          <p class="muted">Tap any sub-node to toggle enforcement. Press Ctrl/Cmd+K to search nodes.</p>
        </div>
        <div class="row">
          <button type="button" id="select-all-nodes" class="btn">Enable All</button>
        </div>
      </div>

      <div class="progress-wrap">
        <div class="row" style="justify-content:space-between">
          <span id="mindmap-progress-label" class="muted">24 of 24 engineering safeguards active (100%)</span>
        </div>
        <div class="progress-track"><div id="mindmap-progress-fill" class="progress-fill"></div></div>
      </div>

      <div class="row">
        <input id="node-search" class="row-grow" type="search" placeholder="Filter branches or rules (e.g., XSS, 60fps, localStorage, State Machine)…" aria-label="Filter mind map nodes">
        <button type="button" id="clear-search-btn" class="btn ghost">Clear</button>
      </div>

      <div id="branch-grid" class="branch-grid"></div>
    </section>

    <section id="panel-audit" class="card" aria-label="Live 7-Branch Code Auditor" hidden>
      <div class="card-head">
        <div>
          <h2 class="card-title">Branch 7 · Live Pre-Output Self-Auditor</h2>
          <p class="muted">Paste any HTML5/JS document to audit architecture, zero-TODOs, defensive coding, XSS, secrets, and HTML ID wiring.</p>
        </div>
        <button type="button" id="load-sample-audit" class="btn">Load Reference Sample</button>
      </div>

      <div class="field">
        <label for="audit-source">HTML / CSS / JS Source to Audit</label>
        <textarea id="audit-source" placeholder="Paste single-file HTML5 + CSS3 + JS code here…"></textarea>
      </div>

      <div class="row">
        <button type="button" id="run-audit-btn" class="btn primary">🔍 Run 7-Branch Audit</button>
        <button type="button" id="clear-audit-btn" class="btn ghost">Clear</button>
      </div>

      <div id="audit-score-banner" class="score-banner" hidden>
        <div>
          <div class="muted">Engineering Compliance Score</div>
          <div id="audit-score-num" class="score-num">0/100</div>
        </div>
        <div id="audit-summary" class="muted" style="max-width:440px"></div>
      </div>

      <ul id="audit-results" class="audit-list"></ul>
    </section>
  </div>

  <div id="toast" class="toast" role="status" aria-live="polite"></div>

  <script>
    (function() {
      'use strict';

      /* ================================================================
         LAYER A: CONSTANTS & PARAMETRIC CONFIG
      ================================================================ */
      const CONFIG = Object.freeze({
        STORAGE_KEY: 'jarvis.architect.mindmap.v1',
        MAX_FEATURES: 8,
        MAX_SAVED_BLUEPRINTS: 12,
        DEBOUNCE_MS: 160,
        TOAST_MS: 2400,
        DEVICES: ['Mobile (Touch)', 'Tablet / iPad (Touch + Keyboard)', 'Desktop (Mouse + Shortcuts)'],
        PRESETS: [
          {
            id: 'study',
            label: '📚 AI Study Dashboard',
            name: 'PulseStudy Command Dashboard',
            goal: 'Plan subjects, run Pomodoro focus sessions, track quiz accuracy, and review spaced flashcards offline.',
            stack: 'Single-file HTML5 + CSS3 + Modern ES6 JavaScript',
            features: [
              'Pomodoro focus timer with 60fps progress ring and Web Audio chime',
              'Subject syllabus tracker with status filters and completion metrics',
              'Interactive spaced-repetition flashcard drill with keyboard shortcuts',
              'Safe localStorage persistence with JSON export and corrupted-data recovery'
            ]
          },
          {
            id: 'racer',
            label: '🏎️ 3D Physics Racer',
            name: 'Apex Drift 3D Physics Racer',
            goal: 'Deliver a silky 60fps Three.js + Rapier3D arcade racing experience with touch steering and live lap telemetry.',
            stack: 'Three.js r180 WebGL + Rapier3D Physics + HTML5',
            features: [
              'Procedural sculpted sports car with ACES Filmic PBR lighting and RoomEnvironment IBL',
              'Rapier3D vehicle suspension, drift traction physics, and obstacle collisions',
              'Dual touch joystick/pedals plus desktop keyboard controls and lap leaderboard',
              'Live FPS telemetry, dynamic camera modes, and Tone.js engine SFX'
            ]
          },
          {
            id: 'finance',
            label: '💳 Budget & Habit OS',
            name: 'Clarity Ledger & Habit OS',
            goal: 'Track daily expenses, category budgets, and recurring habits with instant offline analytics.',
            stack: 'Single-file HTML5 + CSS3 + Modern ES6 JavaScript',
            features: [
              'Expense and income logger with strict amount validation and category tags',
              'Real-time SVG spending breakdown chart and monthly budget warning meter',
              'Daily habit streak grid with undoable toast feedback and safe inline delete',
              'Instant search, category filters, and offline localStorage backup'
            ]
          }
        ],
        BRANCHES: [
          {
            id: 'B1',
            title: 'Branch 1: Architecture & Blueprint',
            nodes: [
              { id: '1.1', title: '1.1 Single Source of Truth (State Model)', desc: 'Centralized STATE store + explicit phases (IDLE, LOADING, READY, ERROR).' },
              { id: '1.2', title: '1.2 Parametric Config & Constants', desc: 'Group limits, theme defaults, physics constants, and endpoints in CONFIG.' },
              { id: '1.3', title: '1.3 Strict 5-Layer Separation (A–E)', desc: 'Config, Pure Logic, State/Storage, UI Render, Event Controllers & init().' },
              { id: '1.4', title: '1.4 Scope Discipline (80/20 Value Rule)', desc: 'Focus code depth on core value & polish rather than half-baked filler.' }
            ]
          },
          {
            id: 'B2',
            title: 'Branch 2: Clean Code & Craftsmanship',
            nodes: [
              { id: '2.1', title: '2.1 Self-Documenting Structure', desc: 'Intent-revealing names, focused single-responsibility async/await functions.' },
              { id: '2.2', title: '2.2 Zero-Placeholder Rule (CRITICAL)', desc: 'Zero // TODO, zero stub comments, every visible button 100% wired.' },
              { id: '2.3', title: '2.3 Reliable Dependencies', desc: 'Native APIs first; verified offline bundles or pinned CDN versions only.' }
            ]
          },
          {
            id: 'B3',
            title: 'Branch 3: Defensive Coding & Edge Shield',
            nodes: [
              { id: '3.1', title: '3.1 Input & Data Validation', desc: 'Sanitize empty strings, extreme numbers, missing fields, malformed JSON.' },
              { id: '3.2', title: '3.2 Complete UI State Coverage', desc: 'Normal, Helpful Empty State, Loading feedback, and Graceful Error + Retry.' },
              { id: '3.3', title: '3.3 Async & Concurrency Safety', desc: 'try/catch/finally, double-click submit guard, AbortController, safe fallbacks.' },
              { id: '3.4', title: '3.4 Data Persistence Integrity', desc: 'Safe localStorage + JSON.parse wrapper that auto-recovers from corruption.' }
            ]
          },
          {
            id: 'B4',
            title: 'Branch 4: Premium UI/UX & Design System',
            nodes: [
              { id: '4.1', title: '4.1 Design Tokens First (:root CSS)', desc: 'Cohesive surface, card, accent, danger/success, spacing, radii & shadows.' },
              { id: '4.2', title: '4.2 Visual Hierarchy & Contrast', desc: 'Clean alignment, breathing room, WCAG AA+ contrast, clear focus.' },
              { id: '4.3', title: '4.3 Micro-Interactions & Safe Confirm', desc: '150–250ms ease transitions, toasts, inline destructive confirmation (no alert()).' },
              { id: '4.4', title: '4.4 Cross-Device Ergonomics & A11y', desc: 'Responsive dvh layout, 44x44px touch targets, keyboard shortcuts, aria-label.' }
            ]
          },
          {
            id: 'B5',
            title: 'Branch 5: Performance & Optimization',
            nodes: [
              { id: '5.1', title: '5.1 Silky 60fps Execution', desc: 'requestAnimationFrame with clamped dt; GPU-composited transform/opacity.' },
              { id: '5.2', title: '5.2 Smart Event & Render Efficiency', desc: 'Event delegation on dynamic lists, debounced search/resize, throttled input.' },
              { id: '5.3', title: '5.3 Memory Leak Prevention', desc: 'Clean up timers, intervals, object URLs, listeners, and GPU buffers.' }
            ]
          },
          {
            id: 'B6',
            title: 'Branch 6: Security & Privacy Hygiene',
            nodes: [
              { id: '6.1', title: '6.1 Strict XSS Prevention', desc: 'Never inject untrusted strings into innerHTML; use createElement/textContent.' },
              { id: '6.2', title: '6.2 Safe Secret Handling', desc: 'Never hardcode real private API keys; use masked local-only input fields.' }
            ]
          },
          {
            id: 'B7',
            title: 'Branch 7: Pre-Output Self-Audit',
            nodes: [
              { id: '7.1', title: '7.1 Mental Dry-Run Journey', desc: 'Trace load -> primary action -> edge cases -> reload persistence.' },
              { id: '7.2', title: '7.2 HTML ID & Selector Wiring Audit', desc: 'Verify every HTML id/selector matches JS references and fires real logic.' },
              { id: '7.3', title: '7.3 Syntax, Import & Resize Audit', desc: 'Zero typos, balanced tags/brackets, clean resize handling.' },
              { id: '7.4', title: '7.4 Ready-to-Run Delivery', desc: 'Complete copy-paste-runnable output plus concise usage instructions.' }
            ]
          }
        ],
        SAMPLE_AUDIT_HTML: '<!doctype html>\\n<html lang="en">\\n<head>\\n  <meta charset="UTF-8">\\n  <style>\\n    :root { --bg: #0b1220; --fg: #f8fafc; --accent: #38bdf8; }\\n    body { min-height: 100dvh; background: var(--bg); color: var(--fg); }\\n    @media (max-width: 600px) { body { padding: 12px; } }\\n  </style>\\n</head>\\n<body>\\n  <button id="inc-btn" aria-label="Increment counter">Count: <span id="out">0</span></button>\\n  <script>\\n    const CONFIG = { KEY: "demo.count.v1" };\\n    const STATE = { phase: "READY", count: 0 };\\n    function save() { try { localStorage.setItem(CONFIG.KEY, JSON.stringify(STATE.count)); } catch (_) {} }\\n    function render() { document.getElementById("out").textContent = String(STATE.count); }\\n    document.getElementById("inc-btn").addEventListener("click", () => { STATE.count++; save(); render(); });\\n    addEventListener("resize", render);\\n    render();\\n  <\\/script>\\n</body>\\n</html>'
      });

      const ALL_NODE_IDS = CONFIG.BRANCHES.flatMap(b => b.nodes.map(n => n.id));

      /* ================================================================
         LAYER B: PURE BUSINESS LOGIC & AUDIT ENGINE (ZERO DOM COUPLING)
      ================================================================ */
      function sanitizeText(raw, maxLen) {
        return String(raw == null ? '' : raw).replace(/[\\u0000-\\u001F\\u007F]/g, ' ').replace(/\\s+/g, ' ').trim().slice(0, maxLen);
      }

      function validateSpec(spec) {
        const name = sanitizeText(spec.name, 80);
        const goal = sanitizeText(spec.goal, 220);
        if (!name) return { ok: false, error: 'Enter a Project Name first.' };
        if (!goal) return { ok: false, error: 'Describe the Project Goal briefly.' };
        if (!Array.isArray(spec.features) || spec.features.length === 0) {
          return { ok: false, error: 'Add at least 1 Core Feature before building.' };
        }
        return { ok: true, error: '' };
      }

      function generateArchitectPrompt(spec, checkedSet) {
        const name = sanitizeText(spec.name, 80) || 'Untitled Production App';
        const goal = sanitizeText(spec.goal, 220) || 'Build a responsive, production-grade interactive application.';
        const features = (spec.features || []).length
          ? spec.features.map((f, i) => '  ' + (i + 1) + '. ' + f).join('\\n')
          : '  1. Core interactive workflow with offline persistence';
        const devices = (spec.devices || []).length ? spec.devices.join(', ') : 'Mobile, Tablet, Desktop';

        const activeBranchLines = CONFIG.BRANCHES.map(branch => {
          const active = branch.nodes.filter(n => checkedSet.has(n.id));
          if (!active.length) return '';
          return branch.title + '\\n' + active.map(n => '  - ' + n.title + ': ' + n.desc).join('\\n');
        }).filter(Boolean).join('\\n\\n');

        return [
          'Act as a Principal Full-Stack Software Architect, Systems Engineer, and UI/UX Craftsperson.',
          'Build the project below and launch it immediately in Jarvis Canvas (open_canvas) strictly following every selected Engineering Mind Map branch:',
          '',
          '[CENTRAL NODE] PROJECT SPECIFICATION',
          '- Project Name: ' + name,
          '- Goal: ' + goal,
          '- Core Features:\\n' + features,
          '- Target Tech Stack: ' + (spec.stack || CONFIG.PRESETS[0].stack),
          '- Target Devices: ' + devices,
          '',
          '[ACTIVE ENGINEERING MIND MAP SAFEGUARDS (' + checkedSet.size + '/' + ALL_NODE_IDS.length + ')]',
          activeBranchLines || '(All 7 branches active)',
          '',
          'Output complete, zero-placeholder, self-audited code ready to run on Frame 1.'
        ].join('\\n');
      }

      function auditHtmlCode(source) {
        const code = String(source || '').trim();
        if (!code) return null;
        const findings = [];
        let score = 0;

        // Branch 1: Architecture & State Machine
        const hasConfig = /\\b(?:CONFIG|CONSTANTS)\\b/.test(code);
        const hasState = /\\b(?:STATE|state|store)\\b/.test(code);
        if (hasConfig && hasState) {
          score += 15;
          findings.push({ branch: 'B1 Architecture', status: 'pass', detail: 'Found centralized CONFIG and STATE structure.' });
        } else {
          score += hasConfig || hasState ? 8 : 0;
          findings.push({ branch: 'B1 Architecture', status: 'warn', detail: 'Add explicit top-level CONFIG and centralized STATE machine phases (IDLE/LOADING/READY/ERROR).' });
        }

        // Branch 2: Zero-Placeholder Rule
        const stubRe = /\\/\\/\\s*(?:TODO|FIXME|add\\s+logic\\s+here|rest\\s+of\\s+code|placeholder\\b)|<!--\\s*TODO/i;
        if (!stubRe.test(code)) {
          score += 15;
          findings.push({ branch: 'B2 Zero Placeholders', status: 'pass', detail: 'Zero TODO, FIXME, or placeholder stub comments detected.' });
        } else {
          findings.push({ branch: 'B2 Zero Placeholders', status: 'fail', detail: 'Detected unfinished TODO/placeholder stub comment. Implement all logic completely.' });
        }

        // Branch 3: Defensive Coding
        const hasTryCatch = /\\btry\\s*\\{[\\s\\S]*?\\}\\s*catch\\b/.test(code);
        if (hasTryCatch) {
          score += 15;
          findings.push({ branch: 'B3 Defensive Shield', status: 'pass', detail: 'Defensive try/catch error handling present.' });
        } else {
          findings.push({ branch: 'B3 Defensive Shield', status: 'warn', detail: 'No try/catch found. Wrap storage, JSON.parse, and async calls safely.' });
        }

        // Branch 4: Design Tokens & A11y
        const hasTokens = /:root\\s*\\{[\\s\\S]*?--[a-z0-9-]+/i.test(code);
        const hasA11y = /aria-label|role=/.test(code);
        if (hasTokens && hasA11y) {
          score += 15;
          findings.push({ branch: 'B4 UI/UX & A11y', status: 'pass', detail: 'CSS :root design tokens and ARIA accessibility attributes detected.' });
        } else {
          score += (hasTokens ? 8 : 0) + (hasA11y ? 5 : 0);
          findings.push({ branch: 'B4 UI/UX & A11y', status: 'warn', detail: 'Ensure :root CSS design tokens and aria-label attributes on icon controls.' });
        }

        // Branch 5: Performance & Responsiveness
        const hasPerf = /requestAnimationFrame|addEventListener\\s*\\(\\s*['"]resize['"]|@media|100dvh/.test(code);
        if (hasPerf) {
          score += 12;
          findings.push({ branch: 'B5 Performance', status: 'pass', detail: 'Responsive layout, resize handling, or 60fps animation loop detected.' });
        } else {
          findings.push({ branch: 'B5 Performance', status: 'warn', detail: 'Add responsive @media / 100dvh rules and clean resize/animation handling.' });
        }

        // Branch 6: Security (XSS & Secrets)
        const secretRe = /\\b(AIza[0-9A-Za-z_-]{35}|gsk_[0-9A-Za-z]{20,}|xai-[0-9A-Za-z_-]{20,}|sk-[A-Za-z0-9_-]{24,}|ghp_[A-Za-z0-9]{30,})\\b/;
        const hasSecret = secretRe.test(code);
        const hasInnerHtml = /\\.innerHTML\\s*[+]?=/.test(code);
        const hasDocWrite = /\\bdocument\\.write\\s*\\(/.test(code);
        if (!hasSecret && !hasInnerHtml && !hasDocWrite) {
          score += 14;
          findings.push({ branch: 'B6 Security & XSS', status: 'pass', detail: 'Zero hardcoded API keys, zero document.write, and safe DOM updates.' });
        } else if (hasSecret || hasDocWrite) {
          findings.push({ branch: 'B6 Security & XSS', status: 'fail', detail: hasSecret ? 'Hardcoded private API key literal detected! Remove immediately.' : 'Avoid document.write(); build DOM safely.' });
        } else {
          score += 8;
          findings.push({ branch: 'B6 Security & XSS', status: 'warn', detail: 'Detected .innerHTML assignment — verify no untrusted user strings enter innerHTML.' });
        }

        // Branch 7: Tag Balance & HTML ID Wiring
        const scriptOpens = (code.match(/<script(?:\\s|>)/gi) || []).length;
        const scriptCloses = (code.match(/<\\/script>/gi) || []).length;
        const missingIds = [];
        const idCallRe = /document\\.getElementById\\s*\\(\\s*['"]([A-Za-z][A-Za-z0-9_:-]{0,64})['"]\\s*\\)/g;
        let match;
        while ((match = idCallRe.exec(code)) !== null) {
          const id = match[1];
          const declared = code.includes('id="' + id + '"') || code.includes("id='" + id + "'") || code.includes(".id = '" + id + "'") || code.includes('.id = "' + id + '"');
          if (!declared && !missingIds.includes(id)) missingIds.push(id);
        }
        if (scriptOpens === scriptCloses && missingIds.length === 0) {
          score += 14;
          findings.push({ branch: 'B7 Wiring & Tags', status: 'pass', detail: 'Script tags balanced and all static document.getElementById() references match HTML IDs.' });
        } else {
          const issues = [];
          if (scriptOpens !== scriptCloses) issues.push('Unclosed <script> tag (' + scriptOpens + ' open vs ' + scriptCloses + ' close)');
          if (missingIds.length) issues.push('Missing HTML id(s): ' + missingIds.join(', '));
          findings.push({ branch: 'B7 Wiring & Tags', status: 'fail', detail: issues.join(' · ') });
        }

        return { score: Math.min(100, score), findings };
      }

      /* ================================================================
         LAYER C: STATE MACHINE & SAFE PERSISTENCE
      ================================================================ */
      const STATE = {
        phase: 'LOADING',
        activeTab: 'spec',
        spec: {
          name: CONFIG.PRESETS[0].name,
          goal: CONFIG.PRESETS[0].goal,
          stack: CONFIG.PRESETS[0].stack,
          devices: [...CONFIG.DEVICES],
          features: [...CONFIG.PRESETS[0].features]
        },
        checkedNodes: new Set(ALL_NODE_IDS),
        searchQuery: '',
        savedBlueprints: [],
        pendingConfirm: null,
        auditResult: null,
        submitting: false
      };

      const Storage = {
        load() {
          try {
            const raw = localStorage.getItem(CONFIG.STORAGE_KEY);
            if (!raw) return null;
            const parsed = JSON.parse(raw);
            if (!parsed || typeof parsed !== 'object') return null;
            return parsed;
          } catch (_) {
            try { localStorage.removeItem(CONFIG.STORAGE_KEY); } catch (_2) {}
            return null;
          }
        },
        save() {
          try {
            const payload = {
              spec: STATE.spec,
              checkedNodes: Array.from(STATE.checkedNodes),
              savedBlueprints: STATE.savedBlueprints.slice(0, CONFIG.MAX_SAVED_BLUEPRINTS)
            };
            localStorage.setItem(CONFIG.STORAGE_KEY, JSON.stringify(payload));
          } catch (_) {
            /* Graceful fallback when sandboxed storage is unavailable */
          }
        }
      };

      /* ================================================================
         LAYER D: XSS-SAFE UI RENDERING
      ================================================================ */
      const timers = { toast: null, search: null };
      const byId = id => document.getElementById(id);

      function showToast(message) {
        const toastEl = byId('toast');
        clearTimeout(timers.toast);
        toastEl.textContent = message;
        toastEl.classList.add('show');
        timers.toast = setTimeout(() => toastEl.classList.remove('show'), CONFIG.TOAST_MS);
      }

      function setPhase(phase, errorMsg) {
        STATE.phase = phase;
        const pill = byId('phase-pill');
        pill.dataset.phase = phase;
        pill.textContent = phase + ' · ' + STATE.checkedNodes.size + '/' + ALL_NODE_IDS.length + ' NODES';
        const errBanner = byId('error-banner');
        if (phase === 'ERROR' && errorMsg) {
          byId('error-text').textContent = errorMsg;
          errBanner.hidden = false;
        } else {
          errBanner.hidden = true;
        }
      }

      function requestConfirm(message, onConfirm) {
        STATE.pendingConfirm = onConfirm;
        byId('confirm-text').textContent = message;
        byId('confirm-banner').hidden = false;
      }

      function clearConfirm() {
        STATE.pendingConfirm = null;
        byId('confirm-banner').hidden = true;
      }

      function renderTabs() {
        const tabs = document.querySelectorAll('.tab-btn');
        tabs.forEach(btn => {
          const active = btn.dataset.tab === STATE.activeTab;
          btn.classList.toggle('active', active);
          btn.setAttribute('aria-selected', String(active));
        });
        byId('panel-spec').hidden = STATE.activeTab !== 'spec';
        byId('panel-mindmap').hidden = STATE.activeTab !== 'mindmap';
        byId('panel-audit').hidden = STATE.activeTab !== 'audit';
      }

      function renderSpec() {
        const presetRow = byId('preset-row');
        presetRow.replaceChildren();
        CONFIG.PRESETS.forEach(p => {
          const btn = document.createElement('button');
          btn.type = 'button';
          btn.className = 'chip-btn' + (STATE.spec.name === p.name ? ' selected' : '');
          btn.dataset.presetId = p.id;
          btn.textContent = p.label;
          presetRow.appendChild(btn);
        });

        byId('project-name').value = STATE.spec.name;
        byId('project-goal').value = STATE.spec.goal;
        byId('tech-stack').value = STATE.spec.stack;

        const deviceRow = byId('device-row');
        deviceRow.replaceChildren();
        CONFIG.DEVICES.forEach(dev => {
          const btn = document.createElement('button');
          btn.type = 'button';
          const active = STATE.spec.devices.includes(dev);
          btn.className = 'chip-btn' + (active ? ' selected' : '');
          btn.dataset.device = dev;
          btn.setAttribute('aria-pressed', String(active));
          btn.textContent = (active ? '✓ ' : '+ ') + dev;
          deviceRow.appendChild(btn);
        });

        const featList = byId('feature-list');
        featList.replaceChildren();
        if (!STATE.spec.features.length) {
          const empty = document.createElement('li');
          empty.className = 'empty-state';
          empty.textContent = 'No features added yet. Add 3–6 must-have features above to lock in your blueprint.';
          featList.appendChild(empty);
        } else {
          STATE.spec.features.forEach((feat, idx) => {
            const li = document.createElement('li');
            li.className = 'feature-item';
            const span = document.createElement('span');
            span.className = 'feature-text';
            span.textContent = (idx + 1) + '. ' + feat;
            const rm = document.createElement('button');
            rm.type = 'button';
            rm.className = 'icon-btn';
            rm.dataset.removeFeature = String(idx);
            rm.setAttribute('aria-label', 'Remove feature ' + feat);
            rm.textContent = '×';
            li.append(span, rm);
            featList.appendChild(li);
          });
        }

        byId('prompt-preview').textContent = generateArchitectPrompt(STATE.spec, STATE.checkedNodes);
        renderSavedBlueprints();
      }

      function renderSavedBlueprints() {
        const list = byId('saved-list');
        byId('saved-count').textContent = String(STATE.savedBlueprints.length);
        list.replaceChildren();
        if (!STATE.savedBlueprints.length) {
          const empty = document.createElement('li');
          empty.className = 'empty-state';
          empty.textContent = 'No saved blueprints yet. Tap "Save Blueprint" to store reusable specs offline.';
          list.appendChild(empty);
          return;
        }
        STATE.savedBlueprints.forEach(bp => {
          const li = document.createElement('li');
          li.className = 'feature-item';
          const info = document.createElement('div');
          const title = document.createElement('strong');
          title.textContent = bp.name;
          const sub = document.createElement('div');
          sub.className = 'muted';
          sub.textContent = bp.stack + ' · ' + bp.features.length + ' features';
          info.append(title, sub);

          const actions = document.createElement('div');
          actions.className = 'row';
          const loadBtn = document.createElement('button');
          loadBtn.type = 'button';
          loadBtn.className = 'btn';
          loadBtn.dataset.loadBp = bp.id;
          loadBtn.textContent = 'Load';
          const delBtn = document.createElement('button');
          delBtn.type = 'button';
          delBtn.className = 'icon-btn';
          delBtn.dataset.delBp = bp.id;
          delBtn.setAttribute('aria-label', 'Delete blueprint ' + bp.name);
          delBtn.textContent = '×';
          actions.append(loadBtn, delBtn);

          li.append(info, actions);
          list.appendChild(li);
        });
      }

      function renderMindMap() {
        const count = STATE.checkedNodes.size;
        const total = ALL_NODE_IDS.length;
        const pct = Math.round((count / total) * 100);
        byId('mindmap-progress-label').textContent = count + ' of ' + total + ' engineering safeguards active (' + pct + '%)';
        byId('mindmap-progress-fill').style.transform = 'scaleX(' + (count / total).toFixed(3) + ')';
        setPhase(STATE.phase === 'ERROR' ? 'ERROR' : 'READY');

        const query = STATE.searchQuery.toLowerCase();
        const grid = byId('branch-grid');
        grid.replaceChildren();
        let shownNodes = 0;

        CONFIG.BRANCHES.forEach(branch => {
          const matching = branch.nodes.filter(n =>
            !query || branch.title.toLowerCase().includes(query) || n.title.toLowerCase().includes(query) || n.desc.toLowerCase().includes(query)
          );
          if (!matching.length) return;
          shownNodes += matching.length;

          const card = document.createElement('article');
          card.className = 'branch-card';
          const head = document.createElement('div');
          head.className = 'branch-head';
          const tag = document.createElement('span');
          tag.className = 'branch-tag';
          tag.textContent = branch.id;
          const name = document.createElement('h3');
          name.className = 'branch-name';
          name.textContent = branch.title.replace(/^Branch \\d+:\\s*/, '');
          head.append(tag, name);

          const ul = document.createElement('ul');
          ul.className = 'node-list';
          matching.forEach(node => {
            const li = document.createElement('li');
            const btn = document.createElement('button');
            btn.type = 'button';
            const checked = STATE.checkedNodes.has(node.id);
            btn.className = 'node-btn' + (checked ? ' checked' : '');
            btn.dataset.nodeId = node.id;
            btn.setAttribute('aria-pressed', String(checked));

            const box = document.createElement('span');
            box.className = 'node-check';
            box.setAttribute('aria-hidden', 'true');
            box.textContent = checked ? '✓' : '';

            const textWrap = document.createElement('span');
            const t = document.createElement('span');
            t.className = 'node-title';
            t.textContent = node.title;
            const d = document.createElement('span');
            d.className = 'node-desc';
            d.textContent = node.desc;
            textWrap.append(t, d);

            btn.append(box, textWrap);
            li.appendChild(btn);
            ul.appendChild(li);
          });

          card.append(head, ul);
          grid.appendChild(card);
        });

        if (shownNodes === 0) {
          const empty = document.createElement('div');
          empty.className = 'empty-state';
          empty.style.gridColumn = '1 / -1';
          empty.textContent = 'No Mind Map rules match "' + STATE.searchQuery + '". Try clearing your search filter.';
          grid.appendChild(empty);
        }
      }

      function renderAudit() {
        const banner = byId('audit-score-banner');
        const list = byId('audit-results');
        list.replaceChildren();
        if (!STATE.auditResult) {
          banner.hidden = true;
          const empty = document.createElement('li');
          empty.className = 'empty-state';
          empty.textContent = 'Paste HTML/JS code above or tap "Load Reference Sample", then run the 7-Branch Audit.';
          list.appendChild(empty);
          return;
        }
        const { score, findings } = STATE.auditResult;
        banner.hidden = false;
        const scoreEl = byId('audit-score-num');
        scoreEl.textContent = score + '/100';
        scoreEl.className = 'score-num' + (score >= 85 ? '' : score >= 60 ? ' warn' : ' bad');
        const fails = findings.filter(f => f.status === 'fail').length;
        const warns = findings.filter(f => f.status === 'warn').length;
        byId('audit-summary').textContent = fails === 0 && warns === 0
          ? 'Production-grade! All 7 Engineering Mind Map branches passed cleanly.'
          : fails + ' critical fail(s) · ' + warns + ' improvement warning(s) detected.';

        findings.forEach(item => {
          const li = document.createElement('li');
          li.className = 'audit-item';
          const badge = document.createElement('span');
          badge.className = 'audit-badge ' + item.status;
          badge.textContent = item.status.toUpperCase();
          const body = document.createElement('div');
          const bTitle = document.createElement('strong');
          bTitle.textContent = item.branch + ' — ';
          const bDesc = document.createElement('span');
          bDesc.className = 'muted';
          bDesc.textContent = item.detail;
          body.append(bTitle, bDesc);
          li.append(badge, body);
          list.appendChild(li);
        });
      }

      function renderAll() {
        renderTabs();
        renderSpec();
        renderMindMap();
        renderAudit();
      }

      /* ================================================================
         LAYER E: EVENT CONTROLLERS, KEYBOARD SHORTCUTS & INIT()
      ================================================================ */
      async function copyTextSafely(text) {
        try {
          if (navigator.clipboard && navigator.clipboard.writeText) {
            await navigator.clipboard.writeText(text);
            showToast('Blueprint prompt copied to clipboard.');
            return;
          }
        } catch (_) { /* fallback below */ }
        try {
          window.parent.postMessage({ type: 'jarvis-canvas-copy', text }, '*');
          showToast('Blueprint sent to Jarvis clipboard.');
        } catch (_) {
          showToast('Select and copy the blueprint preview manually.');
        }
      }

      function addFeatureFromInput() {
        const input = byId('feature-input');
        const clean = sanitizeText(input.value, 120);
        if (!clean) { showToast('Enter a feature description first.'); return; }
        if (STATE.spec.features.length >= CONFIG.MAX_FEATURES) {
          showToast('Maximum ' + CONFIG.MAX_FEATURES + ' core features reached (80/20 scope rule).');
          return;
        }
        STATE.spec.features.push(clean);
        input.value = '';
        Storage.save();
        renderSpec();
        showToast('Feature added.');
      }

      function bindEvents() {
        document.querySelector('.tabs').addEventListener('click', ev => {
          const btn = ev.target.closest('.tab-btn');
          if (!btn || !btn.dataset.tab) return;
          STATE.activeTab = btn.dataset.tab;
          renderTabs();
        });

        byId('preset-row').addEventListener('click', ev => {
          const btn = ev.target.closest('[data-preset-id]');
          if (!btn) return;
          const preset = CONFIG.PRESETS.find(p => p.id === btn.dataset.presetId);
          if (!preset) return;
          STATE.spec = {
            name: preset.name,
            goal: preset.goal,
            stack: preset.stack,
            devices: [...CONFIG.DEVICES],
            features: [...preset.features]
          };
          Storage.save();
          renderSpec();
          showToast('Loaded preset: ' + preset.name);
        });

        byId('device-row').addEventListener('click', ev => {
          const btn = ev.target.closest('[data-device]');
          if (!btn) return;
          const dev = btn.dataset.device;
          const idx = STATE.spec.devices.indexOf(dev);
          if (idx >= 0) {
            if (STATE.spec.devices.length === 1) { showToast('Keep at least one target device selected.'); return; }
            STATE.spec.devices.splice(idx, 1);
          } else {
            STATE.spec.devices.push(dev);
          }
          Storage.save();
          renderSpec();
        });

        byId('project-name').addEventListener('input', ev => {
          STATE.spec.name = ev.target.value;
          Storage.save();
          byId('prompt-preview').textContent = generateArchitectPrompt(STATE.spec, STATE.checkedNodes);
        });
        byId('project-goal').addEventListener('input', ev => {
          STATE.spec.goal = ev.target.value;
          Storage.save();
          byId('prompt-preview').textContent = generateArchitectPrompt(STATE.spec, STATE.checkedNodes);
        });
        byId('tech-stack').addEventListener('change', ev => {
          STATE.spec.stack = ev.target.value;
          Storage.save();
          byId('prompt-preview').textContent = generateArchitectPrompt(STATE.spec, STATE.checkedNodes);
        });

        byId('add-feature-btn').addEventListener('click', addFeatureFromInput);
        byId('feature-input').addEventListener('keydown', ev => {
          if (ev.key === 'Enter') { ev.preventDefault(); addFeatureFromInput(); }
        });

        byId('feature-list').addEventListener('click', ev => {
          const rm = ev.target.closest('[data-remove-feature]');
          if (!rm) return;
          const idx = Number(rm.dataset.removeFeature);
          if (Number.isInteger(idx) && idx >= 0 && idx < STATE.spec.features.length) {
            STATE.spec.features.splice(idx, 1);
            Storage.save();
            renderSpec();
          }
        });

        byId('build-jarvis-btn').addEventListener('click', () => {
          if (STATE.submitting) return;
          const check = validateSpec(STATE.spec);
          if (!check.ok) {
            setPhase('ERROR', check.error);
            showToast(check.error);
            return;
          }
          STATE.submitting = true;
          const btn = byId('build-jarvis-btn');
          btn.disabled = true;
          setPhase('LOADING');
          try {
            const prompt = generateArchitectPrompt(STATE.spec, STATE.checkedNodes);
            window.parent.postMessage({
              type: 'jarvis-architect-build',
              title: sanitizeText(STATE.spec.name, 80),
              prompt
            }, '*');
            showToast('Sent 7-Branch Blueprint to Jarvis AI!');
          } catch (_) {
            setPhase('ERROR', 'Could not reach Jarvis bridge. Copy the blueprint prompt instead.');
          } finally {
            setTimeout(() => {
              STATE.submitting = false;
              btn.disabled = false;
              if (STATE.phase === 'LOADING') setPhase('READY');
            }, 900);
          }
        });

        byId('copy-blueprint-btn').addEventListener('click', () => {
          const prompt = generateArchitectPrompt(STATE.spec, STATE.checkedNodes);
          void copyTextSafely(prompt);
        });

        byId('save-blueprint-btn').addEventListener('click', () => {
          const check = validateSpec(STATE.spec);
          if (!check.ok) { showToast(check.error); return; }
          const entry = {
            id: 'bp-' + Date.now().toString(36),
            name: sanitizeText(STATE.spec.name, 80),
            goal: sanitizeText(STATE.spec.goal, 220),
            stack: STATE.spec.stack,
            devices: [...STATE.spec.devices],
            features: [...STATE.spec.features]
          };
          STATE.savedBlueprints = [entry, ...STATE.savedBlueprints.filter(b => b.name !== entry.name)].slice(0, CONFIG.MAX_SAVED_BLUEPRINTS);
          Storage.save();
          renderSavedBlueprints();
          showToast('Saved blueprint "' + entry.name + '".');
        });

        byId('saved-list').addEventListener('click', ev => {
          const loadBtn = ev.target.closest('[data-load-bp]');
          if (loadBtn) {
            const found = STATE.savedBlueprints.find(b => b.id === loadBtn.dataset.loadBp);
            if (found) {
              STATE.spec = { name: found.name, goal: found.goal, stack: found.stack, devices: [...found.devices], features: [...found.features] };
              Storage.save();
              renderSpec();
              showToast('Loaded "' + found.name + '".');
            }
            return;
          }
          const delBtn = ev.target.closest('[data-del-bp]');
          if (delBtn) {
            const id = delBtn.dataset.delBp;
            const found = STATE.savedBlueprints.find(b => b.id === id);
            if (!found) return;
            requestConfirm('Delete saved blueprint "' + found.name + '"?', () => {
              STATE.savedBlueprints = STATE.savedBlueprints.filter(b => b.id !== id);
              Storage.save();
              renderSavedBlueprints();
              showToast('Blueprint deleted.');
            });
          }
        });

        byId('reset-spec-btn').addEventListener('click', () => {
          requestConfirm('Reset project name, goal, and features to blank?', () => {
            STATE.spec = { name: '', goal: '', stack: CONFIG.PRESETS[0].stack, devices: [...CONFIG.DEVICES], features: [] };
            Storage.save();
            renderSpec();
            showToast('Specification cleared.');
          });
        });

        byId('confirm-cancel').addEventListener('click', clearConfirm);
        byId('confirm-yes').addEventListener('click', () => {
          const fn = STATE.pendingConfirm;
          clearConfirm();
          if (typeof fn === 'function') fn();
        });
        byId('retry-btn').addEventListener('click', () => setPhase('READY'));

        byId('branch-grid').addEventListener('click', ev => {
          const btn = ev.target.closest('[data-node-id]');
          if (!btn) return;
          const id = btn.dataset.nodeId;
          if (STATE.checkedNodes.has(id)) STATE.checkedNodes.delete(id);
          else STATE.checkedNodes.add(id);
          Storage.save();
          renderMindMap();
          byId('prompt-preview').textContent = generateArchitectPrompt(STATE.spec, STATE.checkedNodes);
        });

        byId('select-all-nodes').addEventListener('click', () => {
          STATE.checkedNodes = new Set(ALL_NODE_IDS);
          Storage.save();
          renderMindMap();
          byId('prompt-preview').textContent = generateArchitectPrompt(STATE.spec, STATE.checkedNodes);
          showToast('All ' + ALL_NODE_IDS.length + ' Engineering Mind Map safeguards enabled.');
        });

        byId('node-search').addEventListener('input', ev => {
          clearTimeout(timers.search);
          const val = ev.target.value;
          timers.search = setTimeout(() => {
            STATE.searchQuery = sanitizeText(val, 60);
            renderMindMap();
          }, CONFIG.DEBOUNCE_MS);
        });
        byId('clear-search-btn').addEventListener('click', () => {
          byId('node-search').value = '';
          STATE.searchQuery = '';
          renderMindMap();
        });

        byId('load-sample-audit').addEventListener('click', () => {
          byId('audit-source').value = CONFIG.SAMPLE_AUDIT_HTML;
          STATE.auditResult = auditHtmlCode(CONFIG.SAMPLE_AUDIT_HTML);
          renderAudit();
          showToast('Reference sample audited.');
        });
        byId('run-audit-btn').addEventListener('click', () => {
          const src = byId('audit-source').value;
          if (!src.trim()) { showToast('Paste HTML/JS code to audit first.'); return; }
          STATE.auditResult = auditHtmlCode(src);
          renderAudit();
          showToast('7-Branch Audit complete: ' + STATE.auditResult.score + '/100');
        });
        byId('clear-audit-btn').addEventListener('click', () => {
          byId('audit-source').value = '';
          STATE.auditResult = null;
          renderAudit();
        });

        const onKeyDown = ev => {
          if ((ev.ctrlKey || ev.metaKey) && ev.key.toLowerCase() === 'k') {
            ev.preventDefault();
            STATE.activeTab = 'mindmap';
            renderTabs();
            byId('node-search').focus();
          } else if (ev.key === 'Escape') {
            if (!byId('confirm-banner').hidden) clearConfirm();
            else if (STATE.searchQuery) {
              byId('node-search').value = '';
              STATE.searchQuery = '';
              renderMindMap();
            }
          }
        };
        window.addEventListener('keydown', onKeyDown);
        window.addEventListener('beforeunload', () => {
          clearTimeout(timers.toast);
          clearTimeout(timers.search);
          window.removeEventListener('keydown', onKeyDown);
        });
      }

      function init() {
        try {
          const saved = Storage.load();
          if (saved && saved.spec && typeof saved.spec === 'object') {
            STATE.spec = {
              name: sanitizeText(saved.spec.name, 80),
              goal: sanitizeText(saved.spec.goal, 220),
              stack: typeof saved.spec.stack === 'string' ? saved.spec.stack : CONFIG.PRESETS[0].stack,
              devices: Array.isArray(saved.spec.devices) && saved.spec.devices.length ? saved.spec.devices : [...CONFIG.DEVICES],
              features: Array.isArray(saved.spec.features) ? saved.spec.features.slice(0, CONFIG.MAX_FEATURES).map(f => sanitizeText(f, 120)).filter(Boolean) : []
            };
          }
          if (saved && Array.isArray(saved.checkedNodes)) {
            const valid = saved.checkedNodes.filter(id => ALL_NODE_IDS.includes(id));
            if (valid.length) STATE.checkedNodes = new Set(valid);
          }
          if (saved && Array.isArray(saved.savedBlueprints)) {
            STATE.savedBlueprints = saved.savedBlueprints.slice(0, CONFIG.MAX_SAVED_BLUEPRINTS);
          }
          bindEvents();
          setPhase('READY');
          renderAll();
          console.log('Principal Architect 7-Branch Studio initialized cleanly.');
        } catch (err) {
          setPhase('ERROR', 'Failed to initialize studio state: ' + String(err && err.message || err));
        }
      }

      init();
    })();
  </script>
</body>
</html>`;
