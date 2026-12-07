import './mobile.css';
import { MyraaAudioSession, type LiveState } from '../lib/audio';
import { MobileLiveTransport } from './LiveTransport';
import { describeAction, parseMobileAction } from './actions';
import { RobotCharacter } from './RobotCharacter';
import { parseCharacterCommand } from '../../shared/character/commands';
import { ICONS, VoiceWaveform, type StageActivityState } from './visualizer';

interface MemoryFact { id: string; text: string; at: number }
interface PermissionState { microphone: boolean; contacts: boolean; camera: boolean; notifications: boolean; overlay: boolean; phone?: boolean; sms?: boolean; accessibility?: boolean }
interface Turn { role: string; text: string; at?: number }
interface AppState {
  history: Turn[]; model: string; provider?: string; liveModel?: string; quality: string; language: string;
  keyConfigured: boolean; keyVerified?: boolean; spokenReplies?: boolean; floatingControlsAllowed?: boolean;
  ttsAvailable?: boolean; version?: string; memory?: MemoryFact[]; permissions?: PermissionState;
  textScale?: number; pendingTasks?: number; pending?: Array<{id: string; text: string; status: string}>;
  lastFailedTask?: {id: string; text: string; message: string};
}
interface Bridge {
  getState(): string; configure(json: string): void; checkConnection(json: string): void; chat(text: string, id: string): void;
  cancel(): void; startLive(id: string): void; endLive(): void; renewLive?(id: string): void; speak(text: string): void; stopSpeech(): void;
  startNativeCapture?(): string; stopNativeCapture?(): void; audioDiagnostics?(): string;
  clearHistory(): void; clearKey(): void; openSettings(): void; mobileAction(id: string, name: string, args: string): void;
  openFloatingSettings(): void; cancelMobileAction(id: string): void; rememberFact(text: string): string;
  deleteFact(id: string): void; clearMemory(): void; copyText(text: string): void; shareText(text: string): void;
  requestPermission(name: string): void; setTextScale(percent: number): void; exportTranscript(): void; shareTranscript(): void;
  pickImage?(): void; clearImage?(): void; openProSettings?(): void; takeLaunchAction?(): string;
}
declare global {
  interface Window {
    MyraaNative?: Bridge; MyraaEvents?: (event: any) => void; __mobileDiagnostics?: () => unknown;
    __nativeActionResults?: Record<string, unknown>;
    MyraaNativeAudio?: (payload: string, speech: boolean) => void;
  }
}

const bridge = window.MyraaNative;
const fallbackState: AppState = { history: [], model: 'gemini-3.5-flash', provider: 'gemini', quality: 'low', language: 'bn-IN', keyConfigured: false, memory: [], permissions: { microphone: false, contacts: false, camera: false, notifications: false, overlay: false, phone: false, sms: false, accessibility: false } };
let state: AppState = bridge ? JSON.parse(bridge.getState()) : fallbackState;

let system: RobotCharacter | null = null;
let generation = 0;
let busy = false;
let requestId = '';
let lastReply = '';
let pendingText = '';
let foreground = true;
let backgroundLive = false;
let permissionPrompt = false;
let fullBody = true;
let showAllHistory = false;
let searchQuery = '';
let streaming: { element: HTMLElement; body: HTMLElement; text: string } | null = null;
let activityTimer: ReturnType<typeof setTimeout> | undefined;
let liveSession: MyraaAudioSession | null = null;
let nativeLiveActive = false;
let liveCaption: { role: string; body: HTMLElement } | null = null;
let lastAudioDiag: Record<string, unknown> | null = null;

const actionRequests = new Map<string, { resolve: (result: any) => void; timer: ReturnType<typeof setTimeout> }>();

function runMobileAction(name: string, args: unknown): Promise<any> {
  if (!bridge?.mobileAction) return Promise.resolve({ status: 'unavailable', message: 'Device actions need the Android app.' });
  const id = crypto.randomUUID();
  return new Promise(resolve => {
    const timer = setTimeout(() => {
      actionRequests.delete(id); bridge.cancelMobileAction(id);
      resolve({ status: 'timeout', message: 'That action timed out and was cancelled. If a chooser or permission prompt opened, answer it, then ask again.' });
    }, 60000);
    actionRequests.set(id, { resolve, timer });
    bridge.mobileAction(id, name, JSON.stringify(args));
  });
}

function cancelMobileActions() {
  for (const [id, request] of actionRequests) {
    clearTimeout(request.timer); bridge?.cancelMobileAction(id);
    request.resolve({ status: 'cancelled', message: 'Action cancelled.' });
  }
  actionRequests.clear();
}

function stopVoice() {
  backgroundLive = false;
  const wasNative = nativeLiveActive;
  nativeLiveActive = false;
  const session = liveSession; liveSession = null;
  if (session || wasNative) cancelMobileActions();
  session?.disconnect();
  if (wasNative) liveState('disconnected');
  bridge?.endLive();
}

const app = document.querySelector('#app')!;
app.innerHTML = `
  <header class="topbar">
    <div class="brand">
      <span class="brand-mark" aria-hidden="true">${ICONS.reactor}</span>
      <div class="brand-text">
        <div class="brand-name">VISHAL JARVIS <span class="version">AI OS</span></div>
        <small id="connection">Private on this device</small>
      </div>
    </div>
    <div class="topbar-actions">
      <button id="memory-button" class="icon" aria-label="Memory" title="What Vishal Jarvis remembers">${ICONS.memory}<i id="memory-badge" class="badge" hidden></i></button>
      <button id="theme-button" class="icon" aria-label="Switch theme" title="Switch theme">${ICONS.theme}</button>
      <button id="settings" class="icon" aria-label="Settings" title="Settings">${ICONS.settings}</button>
    </div>
  </header>
  <div id="offline" class="banner" hidden>You are offline. Chat requests can be saved and will resume when connected.</div>
  <main>
    <section class="portrait" id="stage" data-stage-state="idle" aria-label="Vishal Jarvis 3D robot character">
      <div class="halo"></div>
      ${ICONS.hudRings}
      <span class="hud-corner tl" aria-hidden="true"></span>
      <span class="hud-corner tr" aria-hidden="true"></span>
      <div id="avatar"></div>
      <div class="avatar-status" id="avatar-status" role="status">Loading your character…</div>
      <span class="presence"><i></i> <span id="presence">Here with you</span></span>
      <div id="voice-wave" class="voice-wave" aria-hidden="true"><canvas id="voice-wave-canvas"></canvas></div>
    </section>
    <section class="conversation" aria-label="Conversation">
      <div class="section-heading">
        <span>CONVERSATION</span>
        <div class="heading-actions">
          <button id="search-toggle" aria-expanded="false">${ICONS.search}<span>Search</span></button>
          <button id="history-toggle">${ICONS.history}<span>History</span></button>
        </div>
      </div>
      <div id="search-bar" class="search-bar" hidden>
        <input id="search" type="search" placeholder="Search this conversation" aria-label="Search conversation">
        <button id="search-clear">Clear</button>
      </div>
      <div id="messages" role="log" aria-live="polite"></div>
      <div id="activity" class="activity" role="status" aria-live="polite" hidden></div>
      <div id="notice" class="notice" role="status"></div>
    </section>
  </main>
  <footer>
    <div id="attach-preview" class="attach-preview-bar" hidden>
      <img id="attach-thumb" alt="Attached photo">
      <div class="attach-preview-meta">
        <strong>Photo ready</strong>
        <small>Tap Ask Jarvis to analyze</small>
      </div>
      <button id="attach-send" class="primary">Ask Jarvis</button>
      <button id="attach-clear" class="icon-btn" aria-label="Remove photo">${ICONS.trash}</button>
    </div>
    <div class="voice-dock" role="group" aria-label="Voice controls">
      <button id="attach" class="dock-side" aria-label="Show Jarvis a photo" title="Attach a photo">
        ${ICONS.camera}
        <span>Camera</span>
      </button>
      <button id="voice" class="voice-orb" aria-label="Voice conversation" aria-pressed="false" title="Start a live voice call">
        <span class="orb-ring" aria-hidden="true"></span>
        <span class="orb-core">
          ${ICONS.mic}
          <span class="orb-label">Talk</span>
        </span>
      </button>
      <button id="stop" class="dock-side danger-side" aria-label="Stop current action or voice" title="Stop">
        ${ICONS.stop}
        <span>Stop</span>
      </button>
    </div>
    <div class="footer-actions">
      <span id="status-line">Ready</span>
      <button id="speak" aria-label="Read the last reply aloud">${ICONS.speaker}<span>Read aloud</span></button>
    </div>
  </footer>

  <dialog id="settings-panel" aria-label="Settings">
    <div class="sheet-handle" aria-hidden="true"></div>
    <form method="dialog" class="dialog-heading"><h2>Settings</h2><button aria-label="Close settings" value="close">${ICONS.close}</button></form>
    <details open>
      <summary>Connection</summary>
      <p class="muted">Paste a <strong>Google Gemini</strong>, <strong>xAI Grok</strong> or <strong>Groq</strong> API key. Vishal Jarvis automatically detects the provider and selects the best working model for your key.</p>
      <label>AI API key (Gemini, Grok or Groq)<input id="key" type="password" autocomplete="off" placeholder="Paste Gemini (AIza…), Grok (xai-…) or Groq (gsk_…) key"></label>
      <p id="key-state" class="muted"></p>
      <label>Active model (auto-detected)<input id="model" autocomplete="off" placeholder="Leave blank to auto-detect from API key"></label>
      <label>Live voice model (Gemini Live)<input id="live-model" autocomplete="off" placeholder="gemini-3.1-flash-live-preview"></label>
      <label>Language<select id="language">
        <option value="bn-IN">বাংলা (পশ্চিমবঙ্গ) · Default</option>
        <option value="hi-IN">Hindi / Hinglish</option>
        <option value="en-IN">English (India)</option>
        <option value="en-US">English</option>
      </select></label>
      <label>Graphics<select id="quality">
        <option value="low">Low · save battery</option>
        <option value="balanced">Medium · balanced</option>
        <option value="high">High · sharper</option>
      </select></label>
      <label class="check"><input id="spoken" type="checkbox"> Read text replies aloud with Android voice</label>
      <div class="button-row"><button id="save" class="primary">Save settings</button><button id="check-connection">Check key &amp; model</button></div>
      <p id="settings-status" class="muted" role="status" aria-live="polite"></p>
    </details>

    <details>
      <summary>Memory <span id="memory-count" class="pill">0</span></summary>
      <p class="muted">Vishal Jarvis remembers only what you approve here or ask it to remember. Stored on this device, never in the cloud.</p>
      <div class="memory-add"><input id="memory-input" maxlength="240" placeholder="e.g. I prefer replies in Bengali"><button id="memory-add">Remember</button></div>
      <ul id="memory-list" class="memory-list"></ul>
      <button id="memory-clear" class="danger">Forget everything</button>
    </details>

    <details>
      <summary>Permissions</summary>
      <p class="muted">Each permission is requested only when the matching feature runs, and you can grant it here in advance.</p>
      <ul id="permission-list" class="permission-list"></ul>
    </details>

    <details>
      <summary>Conversation &amp; device</summary>
      <div class="button-row"><button id="export-history">Copy transcript</button><button id="share-history">Share transcript</button><button id="save-history-file">Save .txt</button></div>
      <div class="button-row"><button id="clear-history" class="danger">Clear conversation history</button><button id="remove-key" class="danger">Remove API key</button></div>
      <div class="button-row"><button id="android-settings">Android app settings</button><button id="floating-settings">Floating voice controls</button></div>
      <p class="muted">Floating controls let Vishal Jarvis keep a live voice call going while another app is in front. Direct calls use your default SIM unless you specify SIM 1 or SIM 2, and messages send directly when recipient and text are clear.</p>
    </details>

    <details>
      <summary>Jarvis Pro</summary>
      <p class="muted">Wake word "Hey Jarvis", Busy Mode (reads incoming calls &amp; messages aloud and sends instant voice or auto-replies), reminders, notes, notification and calendar reading, weather, daily briefing, find-my-phone, photo questions, fingerprint lock, backup and crash log.</p>
      <p class="muted" id="pro-status"></p>
      <div class="button-row"><button id="pro-settings" class="primary">Open Jarvis Pro settings</button></div>
    </details>

    <details>
      <summary>Advanced</summary>
      <label>Theme<select id="theme"><option value="dark">Dark</option><option value="light">Light</option><option value="system">System</option></select></label>
      <label>Text size<select id="text-size"><option value="85">Small</option><option value="100">Default</option><option value="115">Large</option><option value="130">Extra large</option><option value="140">Largest</option></select></label>
      <label class="check"><input id="reduce-motion" type="checkbox"> Reduce motion and animation</label>
      <p class="muted" id="diagnostics"></p>
      <p class="muted" id="about"></p>
    </details>
  </dialog>

  <dialog id="memory-dialog" aria-label="Memory">
    <div class="sheet-handle" aria-hidden="true"></div>
    <form method="dialog" class="dialog-heading"><h2>What I remember</h2><button aria-label="Close memory" value="close">${ICONS.close}</button></form>
    <p class="muted">Say “remember that …” or add a fact below. Secrets such as passwords or keys are refused.</p>
    <div class="memory-add"><input id="memory-input-2" maxlength="240" placeholder="A fact or preference"><button id="memory-add-2">Remember</button></div>
    <ul id="memory-list-2" class="memory-list"></ul>
    <p id="memory-status" class="muted" role="status"></p>
  </dialog>
`;

const el = <T extends HTMLElement = HTMLElement>(id: string) => document.getElementById(id) as T;
const waveform = new VoiceWaveform(el<HTMLCanvasElement>('voice-wave-canvas'), el('voice-wave'));
function setStageState(next: StageActivityState) {
  el('stage').dataset.stageState = next;
  waveform.update(next, liveSession?.inputAnalyser ?? null, liveSession?.outputAnalyser ?? null);
}
const notice = (message: string) => { el('notice').textContent = message; };
const vibe = (pattern: number | number[] = 8) => { try { navigator.vibrate?.(pattern); } catch { /* unsupported */ } };
const escapeHtml = (value: string) => value.replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]!));

function providerName(provider?: string, model?: string): string {
  const p = (provider || '').toLowerCase();
  if (p === 'grok') return 'xAI Grok';
  if (p === 'groq') return 'Groq';
  if (p === 'gemini') return 'Google Gemini';
  const m = (model || '').toLowerCase();
  if (m.startsWith('grok')) return 'xAI Grok';
  if (m.startsWith('llama') || m.startsWith('meta-llama/') || m.startsWith('qwen') || m.startsWith('deepseek') || m.startsWith('mixtral')) return 'Groq';
  return 'Google Gemini';
}

function detectKeyProvider(key: string): 'grok' | 'groq' | 'gemini' | null {
  const k = key.trim();
  if (!k) return null;
  if (k.startsWith('xai-')) return 'grok';
  if (k.startsWith('gsk_')) return 'groq';
  if (k.startsWith('AIza') || k.startsWith('AQ.')) return 'gemini';
  return null;
}

function isModelForProvider(provider: 'grok' | 'groq' | 'gemini', model: string): boolean {
  const m = model.trim().toLowerCase();
  if (!m) return false;
  if (provider === 'gemini') return m.startsWith('gemini');
  if (provider === 'grok') return m.startsWith('grok');
  return !m.startsWith('gemini') && !m.startsWith('grok');
}

function timeLabel(at?: number) {
  const date = at ? new Date(at) : new Date();
  return date.toLocaleTimeString(undefined, { hour: '2-digit', minute: '2-digit' });
}

function append(role: string, text: string, at?: number) {
  const item = document.createElement('article');
  item.className = `message ${role}`;
  const label = document.createElement('small');
  label.textContent = role === 'user' ? 'YOU' : role === 'tool' ? 'ON YOUR PHONE' : 'VISHAL JARVIS';
  const when = document.createElement('time');
  when.textContent = timeLabel(at);
  label.append(' · ', when);
  const body = document.createElement('p');
  body.textContent = text;
  item.append(label, body);
  el('messages').appendChild(item);
  scrollToEnd();
  return item;
}

function scrollToEnd(force = true) {
  const list = el('messages');
  const near = list.scrollHeight - list.scrollTop - list.clientHeight < 160;
  if (force || near) list.scrollTop = list.scrollHeight;
}

function addActions(item: HTMLElement, text: string, withRetry: boolean) {
  if (!text.trim()) return;
  const row = document.createElement('div');
  row.className = 'message-actions';
  const copy = document.createElement('button');
  copy.innerHTML = `${ICONS.copy}<span>Copy</span>`;
  copy.onclick = () => { bridge?.copyText(text) ?? navigator.clipboard?.writeText(text).catch(() => undefined); notice('Copied to the clipboard.'); };
  const speak = document.createElement('button');
  speak.innerHTML = `${ICONS.speaker}<span>Read</span>`;
  speak.onclick = () => { stopVoice(); if (bridge) bridge.speak(text); else notice('Reading aloud needs the Android app.'); };
  row.append(copy, speak);
  if (withRetry) {
    const retry = document.createElement('button');
    retry.innerHTML = `${ICONS.retry}<span>Retry</span>`;
    retry.onclick = () => retryLast();
    row.append(retry);
  }
  item.appendChild(row);
}

function emptyState() {
  const card = document.createElement('div');
  card.className = 'empty';
  if (!state.keyConfigured) {
    card.innerHTML = `<h3>Let's get set up</h3>
      <p>Paste your own <strong>Gemini</strong>, <strong>Grok</strong> or <strong>Groq</strong> API key. Jarvis automatically detects which provider and model belong to your key and stores it securely in Android Keystore.</p>
      <button class="primary" id="empty-settings">Add API key</button>`;
    card.querySelector('#empty-settings')!.addEventListener('click', () => openSettings());
  } else {
    card.innerHTML = `<h3>Ready to talk</h3>
      <p>Tap the glowing <strong>Talk</strong> orb below or say <strong>“Hey Jarvis”</strong> anytime — even outdoors.</p>
      <div class="suggestions">
        <button data-say="খবর কী? সংক্ষেপে বলো">সংক্ষেপে খবর</button>
        <button data-say="আমার ফোনের ব্যাটারি কত?">Battery status</button>
        <button data-say="good morning">Daily briefing</button>
      </div>`;
    card.querySelectorAll<HTMLButtonElement>('[data-say]').forEach(button => button.addEventListener('click', () => {
      sendQuery(button.dataset.say!);
    }));
  }
  el('messages').appendChild(card);
}

let recentToolLines: string[] = [];

function renderHistory() {
  el('messages').replaceChildren();
  streaming = null;
  const query = searchQuery.trim().toLowerCase();
  let turns = query ? state.history.filter(turn => (turn.text || '').toLowerCase().includes(query)) : showAllHistory ? state.history : state.history.slice(-6);
  turns = turns.slice(-120);
  const pending = (state.pending || []).filter(task => !query || task.text.toLowerCase().includes(query));
  if (!turns.length && !pending.length) {
    if (query) {
      const none = document.createElement('div');
      none.className = 'empty';
      none.innerHTML = `<h3>No matches</h3><p>Nothing in this conversation matches “${escapeHtml(searchQuery.trim())}”.</p>`;
      el('messages').appendChild(none);
      return;
    }
    emptyState();
    for (const line of recentToolLines.slice(-6)) append('tool', line);
    return;
  }
  let lastModel = -1;
  turns.forEach((turn, index) => { if (turn.role === 'model') lastModel = index; });
  turns.forEach((turn, index) => {
    const item = append(turn.role, turn.text, turn.at);
    if (turn.role === 'model') addActions(item, turn.text, index === lastModel && !busy);
  });
  pending.forEach(task => {
    const item = append('user', task.text);
    const status = document.createElement('small');
    status.textContent = task.status === 'running' ? 'PROCESSING' : 'SAVED · WAITING TO RESUME';
    item.appendChild(status);
  });
  if (!query && recentToolLines.length) {
    for (const line of recentToolLines.slice(-6)) append('tool', line);
  }
  if (query) {
    const label = document.createElement('div');
    label.className = 'muted search-note';
    label.textContent = `${turns.length + pending.length} match${turns.length + pending.length === 1 ? '' : 'es'} for “${searchQuery.trim()}”`;
    el('messages').prepend(label);
  }
}

function setStatus(text: string, offline = false) {
  el('status-line').textContent = text;
  el('offline').hidden = !offline;
}

function activity(text: string, tone: 'work' | 'done' | 'warn' = 'work', sticky = false) {
  const strip = el('activity');
  strip.hidden = false;
  strip.className = `activity ${tone}`;
  strip.innerHTML = `<i class="spinner" aria-hidden="true"></i><span>${escapeHtml(text)}</span>`;
  clearTimeout(activityTimer);
  if (!sticky) activityTimer = setTimeout(() => { strip.hidden = true; }, tone === 'done' ? 3200 : 9000);
}

function renderMemory() {
  const facts = state.memory || [];
  el('memory-count').textContent = String(facts.length);
  el('memory-badge').hidden = facts.length === 0;
  for (const id of ['memory-list', 'memory-list-2']) {
    const list = el(id);
    list.replaceChildren();
    if (!facts.length) {
      const empty = document.createElement('li');
      empty.className = 'muted';
      empty.textContent = 'Nothing remembered yet.';
      list.appendChild(empty);
      continue;
    }
    for (const fact of facts) {
      const item = document.createElement('li');
      const text = document.createElement('span');
      text.textContent = fact.text;
      const remove = document.createElement('button');
      remove.innerHTML = ICONS.trash;
      remove.setAttribute('aria-label', `Forget: ${fact.text}`);
      remove.onclick = () => bridge?.deleteFact(fact.id);
      item.append(text, remove);
      list.appendChild(item);
    }
  }
}

const PERMISSIONS: Array<{ key: keyof PermissionState; label: string; why: string }> = [
  { key: 'microphone', label: 'Microphone', why: 'Live voice calls' },
  { key: 'contacts', label: 'Contacts', why: 'Message and call people by name' },
  { key: 'phone', label: 'Phone', why: 'Place calls directly and pick the SIM' },
  { key: 'sms', label: 'SMS', why: 'Send text messages directly' },
  { key: 'accessibility', label: 'Direct sending in chat apps', why: 'Presses Send in WhatsApp, Telegram, Instagram and Messenger' },
  { key: 'camera', label: 'Camera', why: 'Flashlight control' },
  { key: 'notifications', label: 'Notifications', why: 'Live voice and finished background tasks' },
  { key: 'overlay', label: 'Floating controls', why: 'Switch apps during a call' },
];

function renderPermissions() {
  const list = el('permission-list');
  list.replaceChildren();
  const permissions = state.permissions;
  for (const entry of PERMISSIONS) {
    const granted = permissions?.[entry.key] === true;
    const item = document.createElement('li');
    item.className = granted ? 'granted' : '';
    const text = document.createElement('div');
    text.innerHTML = `<strong>${entry.label}</strong><small>${entry.why}</small>`;
    const button = document.createElement('button');
    button.textContent = granted ? 'Allowed' : entry.key === 'accessibility' ? 'Enable' : 'Allow';
    button.disabled = granted;
    button.onclick = () => bridge?.requestPermission(entry.key);
    item.append(text, button);
    list.appendChild(item);
  }
}

function refreshSettings() {
  el<HTMLInputElement>('model').value = state.model;
  el<HTMLInputElement>('live-model').value = state.liveModel || 'gemini-3.1-flash-live-preview';
  el<HTMLSelectElement>('quality').value = state.quality;
  el<HTMLSelectElement>('language').value = state.language;
  el<HTMLInputElement>('spoken').checked = state.spokenReplies === true;
  el<HTMLSelectElement>('text-size').value = String(state.textScale || 100);
  el('about').textContent = `Vishal Jarvis for Android ${state.version || ''} · created by Vishal · package com.myraa.mobile`.trim();
  const label = providerName(state.provider, state.model);
  el('connection').textContent = state.keyConfigured ? `${label} · ${state.model}` : 'Private on this device';
  refreshKeyStatus();
  renderMemory();
  renderPermissions();
}

function refreshKeyStatus() {
  const label = providerName(state.provider, state.model);
  el('key-state').textContent = state.keyConfigured
    ? `Saved ${label} API key in Android Keystore · Active model: ${state.model}. ${state.keyVerified ? 'Verified and ready.' : 'Tap Check key & model to verify.'}`
    : 'No API key configured yet. Paste a Gemini (AIza…), Grok (xai-…) or Groq (gsk_…) key.';
}

function settingsProgress(active: boolean, message: string) {
  el('settings-status').textContent = message;
  for (const control of document.querySelectorAll<HTMLInputElement | HTMLSelectElement | HTMLButtonElement>('#settings-panel input,#settings-panel select,#save,#check-connection')) control.disabled = active;
}

function openSettings() {
  stopVoice(); refreshSettings();
  let audioDiag = lastAudioDiag;
  try { if (!audioDiag && bridge?.audioDiagnostics) audioDiag = JSON.parse(bridge.audioDiagnostics() || '{}'); } catch { /* keep last */ }
  el('diagnostics').textContent = JSON.stringify({ ...(system?.diagnostics || {}), audio: audioDiag || {} });
  el<HTMLDialogElement>('settings-panel').showModal();
}

function openMemory() {
  renderMemory(); el<HTMLDialogElement>('memory-dialog').showModal();
}

function remember(text: string) {
  const value = text.trim();
  if (value.length < 3) { notice('Write a little more so the fact is useful.'); return; }
  if (!bridge) { notice('Memory needs the Android app.'); return; }
  try {
    const result = JSON.parse(bridge.rememberFact(value) || '{}');
    if (result.message) notice(result.message);
  } catch { notice('That fact could not be saved.'); }
}

async function loadAvatar() {
  const mine = ++generation; system?.dispose(); system = null;
  el('avatar').replaceChildren();
  const canvas = document.createElement('canvas'); el('avatar').appendChild(canvas);
  el('avatar-status').textContent = 'Starting Vishal Jarvis…';
  try {
    const instance = new RobotCharacter(canvas, (state.quality || 'low') as 'low' | 'balanced' | 'high');
    system = instance;
    const box = el('avatar').getBoundingClientRect();
    instance.resize(box.width, box.height);
    await instance.load(); if (mine !== generation) return;
    if (fullBody) instance.frameFullBody();
    instance.setEyeTracking(true); if (foreground && !document.hidden) instance.start();
    el('avatar-status').textContent = '';
  } catch (error) { if (mine === generation) el('avatar-status').textContent = `Character could not load. ${String(error)}`; }
}

function liveState(value: LiveState) {
  const active = value !== 'disconnected';
  if (value === 'listening') notice('Live voice connected. Speak naturally.');
  el('voice').setAttribute('aria-pressed', String(active));
  el('voice').querySelector('.orb-label')!.textContent = active ? 'End' : 'Talk';
  el('presence').textContent = value === 'connecting' ? 'Connecting live…' : value === 'speaking' ? 'Speaking with you' : value === 'listening' ? 'Live · listening to you' : 'Here with you';
  setStatus(value === 'disconnected' ? 'Ready' : value === 'connecting' ? 'Connecting…' : 'Live call in progress', !navigator.onLine);
  setStageState(value === 'speaking' ? 'speaking' : value === 'listening' ? 'listening' : value === 'connecting' ? 'thinking' : 'idle');
  system?.setFrameInput({ activity: value === 'speaking' ? 'talking' : value === 'listening' ? 'listening' : 'idle',
    outputAnalyser: liveSession?.outputAnalyser ?? null, inputAnalyser: liveSession?.inputAnalyser ?? null });
}

function liveTranscription(role: 'user' | 'model', text: string, replace = false) {
  if (!liveCaption || liveCaption.role !== role) {
    append(role, ''); liveCaption = { role, body: el('messages').lastElementChild!.querySelector('p')! };
  }
  if (replace) {
    liveCaption.body.textContent = text.slice(-8000);
  } else {
    liveCaption.body.textContent = ((liveCaption.body.textContent || '') + text).slice(-8000);
  }
  scrollToEnd();
  if (role === 'model') lastReply = liveCaption.body.textContent;
}

function rememberToolLine(line: string) {
  recentToolLines = [...recentToolLines, line].slice(-6);
}

function finishStream() {
  if (!streaming) return;
  const item = streaming.element;
  const text = streaming.text.trim();
  streaming = null;
  item.classList.remove('streaming');
  if (text) addActions(item, text, false);
}

function retryLast() {
  const lastUser = [...state.history].reverse().find(turn => turn.role === 'user');
  if (!lastUser) { notice('There is nothing to retry yet.'); return; }
  sendQuery(lastUser.text);
}

window.MyraaEvents = event => {
  if (event.type === 'mobile-action-result') {
    const request = actionRequests.get(event.id);
    if (request) { clearTimeout(request.timer); actionRequests.delete(event.id); request.resolve(event.result); }
    if (event.result?.message) notice(event.result.message);
    return;
  }
  if (event.type === 'tool-call') {
    activity(describeAction(String(event.args?.action || event.name || ''), (event.args || {}) as Record<string, unknown>), 'work', true);
    if (event.name === 'remember_fact') activity('Saving that to memory', 'work', true);
    vibe(6);
    return;
  }
  if (event.type === 'tool-result') {
    const result = event.result || {};
    const good = ['opened', 'play_started', 'search_opened', 'settings_opened', 'torch_changed', 'alarm_opened', 'timer_opened', 'event_opened', 'navigated', 'shared', 'copied', 'media_sent', 'volume_changed', 'info', 'apps', 'saved', 'call_started', 'sent', 'sent_unverified', 'sms_queued', 'sms_delivered_to_network', 'reminder_set', 'reminders', 'cancelled', 'notes', 'deleted', 'notifications', 'cleared', 'calendar', 'weather', 'briefing', 'ringing', 'stopped', 'busy_mode_changed', 'locked'].includes(result.status);
    if (result.data?.suggestions) activity(`${result.message} ${result.data.suggestions}`, 'warn', false);
    activity(result.message || (good ? 'Done.' : 'Not completed.'), good ? 'done' : 'warn', false);
    return;
  }
  if (event.type === 'delta' && event.id === requestId) {
    if (!streaming) {
      const item = append('model', ''); item.classList.add('streaming');
      streaming = { element: item, body: item.querySelector('p')!, text: '' };
    }
    streaming.text += String(event.text || '');
    streaming.body.textContent = streaming.text;
    scrollToEnd(false);
    return;
  }
  if (event.type === 'live-native') {
    if (liveSession) {
      const s = liveSession; liveSession = null;
      try { s.disconnect(); } catch { /* ignore */ }
    }
    if (event.backgroundLive !== undefined) backgroundLive = !!event.backgroundLive;
    if (event.state) {
      const st = event.state as LiveState;
      nativeLiveActive = st !== 'disconnected';
      liveState(st);
    }
    if (event.role && event.text) {
      const role = event.role === 'user' ? 'user' : 'model';
      const replace = event.partial === true || event.partial === false || event.final === true;
      liveTranscription(role, String(event.text), replace);
      if (event.partial === false && role === 'user') {
        // Seal user caption so next turn or model reply creates its own bubble
      }
      if (event.final === true && role === 'model') {
        liveCaption = null;
      }
    }
    return;
  }
  if (event.type === 'live-token') backgroundLive = !!event.backgroundLive;
  if (event.type === 'live-token' || event.type === 'live-error') {
    if (event.type === 'live-error' && nativeLiveActive) {
      nativeLiveActive = false;
      liveState('disconnected');
      notice(event.message || 'Live voice stopped.');
      return;
    }
    window.dispatchEvent(new CustomEvent('myraa:mobile-live', { detail: event }));
    return;
  }
  if (event.type === 'settings') {
    settingsProgress(event.status === 'checking', event.message || '');
    if (event.state) {
      const changedQuality = event.state.quality !== state.quality;
      state = event.state; renderMemory(); renderPermissions();
      if (event.status === 'saved' || event.status === 'cleared') el<HTMLInputElement>('key').value = '';
      if (event.status === 'checked') {
        el<HTMLInputElement>('model').value = state.model;
        refreshKeyStatus();
      } else {
        refreshSettings();
      }
      if (event.status === 'saved') {
        el<HTMLDialogElement>('settings-panel').close();
        notice(event.message || 'Settings saved.');
        renderHistory();
        if (changedQuality) void loadAvatar();
      }
    }
    return;
  }
  if (event.type === 'memory' || event.type === 'permissions') {
    if (event.state) { state = event.state; renderMemory(); renderPermissions(); renderHistory(); }
    if (event.message) { notice(event.message); el('memory-status').textContent = event.message; }
    return;
  }
  if (event.type === 'image-attached') {
    if (event.ok && event.thumb) { attachedImage = true; el<HTMLImageElement>('attach-thumb').src = event.thumb; el('attach-preview').hidden = false; }
    notice(event.message || '');
    return;
  }
  if (event.type === 'auto-voice') { autoVoice(); return; }
  if (event.type === 'clipboard') { notice(event.message || 'Copied.'); return; }
  if (event.type === 'capability') { notice(event.message || ''); return; }
  if (event.type === 'state') { state = event.state; refreshSettings(); renderHistory(); return; }
  if (event.type === 'queued') {
    if (event.id === requestId) { busy = false; pendingText = ''; finishStream(); }
    state = bridge ? JSON.parse(bridge.getState()) : state;
    renderHistory(); notice(event.message || 'Saved for background processing.');
    el('presence').textContent = 'Here with you'; setStatus('Saved · waiting to resume', !navigator.onLine);
    setStageState('idle');
    system?.setFrameInput({ activity: 'idle', emotion: 'idle' });
    return;
  }
  if (event.type === 'reply' && event.id === requestId) {
    busy = false; finishStream();
    lastReply = event.text; notice(''); pendingText = '';
    state = bridge ? JSON.parse(bridge.getState()) : state;
    renderHistory(); refreshSettings();
    el('presence').textContent = 'Here with you'; setStatus('Ready', !navigator.onLine);
    setStageState('idle');
    system?.setFrameInput({ activity: 'idle', emotion: 'happy' });
    return;
  }
  if (event.type === 'error') {
    if (event.id && event.id !== requestId) {
      notice(`Background task: ${event.message || 'could not finish.'}`);
      if (bridge) { state = JSON.parse(bridge.getState()); renderHistory(); }
      return;
    }
    if (event.service === 'text' || event.service === 'live') stopVoice();
    notice(event.message);
    if (event.service === 'text' || event.id === requestId) {
      busy = false; finishStream();
      pendingText = '';
      el('presence').textContent = 'Here with you'; setStatus('Ready', !navigator.onLine);
      setStageState('idle');
      system?.setFrameInput({ activity: 'idle', emotion: 'confused' });
    }
    return;
  }
  if (event.type === 'speech' && !liveSession) {
    if (nativeLiveActive) {
      setStageState(event.active ? 'speaking' : 'listening');
      system?.setFrameInput({ activity: event.active ? 'talking' : 'listening' });
    } else {
      setStageState(event.active ? 'speaking' : 'idle');
      system?.setFrameInput({ activity: event.active ? 'talking' : 'idle' });
    }
  }
};


/** "open YouTube and play lofi" runs the open first, then the second half. */
async function runMobileWithFollowUp(action: Record<string, unknown>, originalText: string) {
  setStatus('Working on your phone…');
  const result = await runMobileAction('mobile_action', action);
  const firstMessage = result?.message || 'Action finished.';
  append('tool', firstMessage); rememberToolLine(firstMessage);
  notice(firstMessage);
  vibe(result?.status === 'opened' || result?.status === 'play_started' ? [12, 40, 12] : 20);
  const followUp = /^(?:please\s+)?(?:open|launch|start|খোলো)\s+.+?\s+(?:and|then|আর|এবং|তারপর)\s+(.+)$/iu.exec(originalText);
  const failed = ['not_installed', 'invalid', 'unavailable', 'failed', 'permission_required'].includes(String(result?.status));
  if (followUp && !failed) {
    const next = parseMobileAction(followUp[1]);
    if (next) {
      const second = await runMobileAction('mobile_action', next);
      const secondMessage = second?.message || 'Action finished.';
      append('tool', secondMessage); rememberToolLine(secondMessage);
      notice(secondMessage);
    }
  }
  setStatus('Ready', !navigator.onLine);
  system?.setFrameInput({ activity: 'idle', emotion: result?.status === 'opened' || result?.status === 'play_started' ? 'happy' : 'idle' });
}

let attachedImage = false;
function clearAttachment() {
  attachedImage = false; el('attach-preview').hidden = true; el<HTMLImageElement>('attach-thumb').removeAttribute('src');
}
function autoVoice() {
  const take = bridge?.takeLaunchAction?.();
  if (take !== 'voice') return;
  if (nativeLiveActive || (liveSession && liveSession.getState() !== 'disconnected')) return;
  if (busy) return;
  el('voice').click();
}
function sendQuery(rawText: string) {
  let text = rawText.trim();
  if (!text && attachedImage) text = state.language?.startsWith('bn') ? 'এই ছবিতে কী আছে? সংক্ষেপে বলো।' : 'What is in this photo? Explain it briefly.';
  if (!text) return;
  if (attachedImage) {
    if (busy) { notice('A reply is still running. Tap Stop first, or wait for it.'); return; }
    if (!bridge) return;
    if (!state.keyConfigured) { notice('Add your Gemini, Grok or Groq API key in Settings before sending.'); openSettings(); return; }
    vibe();
    requestId = crypto.randomUUID(); busy = true; pendingText = text;
    append('user', `[Photo] ${text}`); clearAttachment();
    notice(''); setStatus('Looking at the photo…');
    el('presence').textContent = 'Looking closely';
    setStageState('thinking');
    system?.setFrameInput({ activity: 'thinking', emotion: 'thinking' });
    bridge.chat(text, requestId);
    return;
  }
  vibe();
  const mobile = parseMobileAction(text);
  if (mobile) {
    append('user', text);
    void runMobileWithFollowUp(mobile, text);
    return;
  }
  if (liveSession && liveSession.getState() !== 'disconnected') {
    liveSession.sendText(text); append('user', text); return;
  }
  const command = parseCharacterCommand(text);
  if (command) {
    append('user', text);
    if (command.side) { notice('Desktop-side placement is available on Windows.'); return; }
    if (command.action === 'next_character') { notice('Vishal Jarvis includes its built-in robotic companion character.'); return; }
    if (command.action === 'wave' || command.action === 'dance') system?.playBehaviour(command.action);
    else if (command.action === 'sit') system?.sit({ seat: 'chair', style: 'upright' });
    else if (command.action === 'follow_cursor') system?.setEyeTracking(true);
    else system?.stand();
    notice(`Requested: ${command.action.replace('_', ' ')}.`);
    return;
  }
  // Only an AI text reply needs the busy lock; phone actions always run immediately.
  if (busy) { notice('A reply is still running. Tap Stop first, or wait for it.'); return; }
  if (!bridge) { notice('Native chat runs inside the Android app. This is a browser preview.'); return; }
  if (!state.keyConfigured) { notice('Add your Gemini, Grok or Groq API key in Settings before sending.'); openSettings(); return; }
  requestId = crypto.randomUUID(); busy = true; pendingText = text;
  append('user', text);
  notice(''); setStatus('Thinking…');
  el('presence').textContent = 'Thinking with you';
  setStageState('thinking');
  system?.setFrameInput({ activity: 'thinking', emotion: 'thinking' });
  bridge.chat(text, requestId);
}

el('attach').onclick = () => { if (!bridge?.pickImage) { notice('Photo questions run inside the Android app.'); return; } bridge.pickImage(); };
el('attach-send').onclick = () => { sendQuery(''); };
el('attach-clear').onclick = () => { bridge?.clearImage?.(); clearAttachment(); notice('Photo removed.'); };
el('pro-settings').onclick = () => { if (!bridge?.openProSettings) { notice('Jarvis Pro settings are in the Android app.'); return; } bridge.openProSettings(); };
el('stop').onclick = () => {
  cancelMobileActions(); stopVoice(); bridge?.cancel(); bridge?.stopSpeech();
  busy = false; requestId = ''; finishStream();
  notice('Stopped.'); setStatus('Ready');
  system?.stopBehaviour(); system?.setFrameInput({ activity: 'idle', emotion: 'idle' });
  setStageState('idle');
  el('presence').textContent = 'Here with you';
};
el('voice').onclick = () => {
  if (nativeLiveActive || (liveSession && liveSession.getState() !== 'disconnected')) {
    stopVoice();
    notice('Live voice ended.');
    return;
  }
  if (!bridge) { notice('Live voice runs inside the Android app.'); return; }
  if (!state.keyConfigured) { notice('Add your Gemini, Grok or Groq API key in Settings to start Live voice.'); openSettings(); return; }
  if (busy) { notice('Stop the current reply before starting Live voice.'); return; }
  if (liveSession && liveSession.getState() === 'connecting') { notice('Still connecting to Live voice…'); return; }
  bridge.stopSpeech(); liveCaption = null;
  const activeProv = (state.provider || '').toLowerCase();
  const isNonGemini = activeProv === 'grok' || activeProv === 'groq'
    || (state.model && !state.model.toLowerCase().startsWith('gemini'));
  if (isNonGemini) {
    nativeLiveActive = true;
    liveState('connecting');
    notice(`Connecting to Vishal Jarvis Live (${providerName(state.provider, state.model)})…`);
    bridge.startLive(crypto.randomUUID());
    return;
  }
  liveSession = new MyraaAudioSession({
    connection: {
      createSocket: () => new MobileLiveTransport(bridge),
      startNativeCapture: async () => {
        if (!bridge.startNativeCapture) return null;
        try {
          const diagnostics = JSON.parse(bridge.startNativeCapture() || '{}') as Record<string, unknown>;
          lastAudioDiag = diagnostics;
          return diagnostics;
        } catch {
          return { ok: false };
        }
      },
      stopNativeCapture: () => { try { bridge.stopNativeCapture?.(); } catch { /* already stopped */ } },
    },
    onStateChange: liveState, onTranscription: (r, t) => liveTranscription(r, t, false),
    onToolCall: (name, args, callback) => {
      if (name === 'remember_fact') {
        let result: Record<string, unknown> = { status: 'rejected', message: 'Memory is unavailable.' };
        try {
          const parsed = JSON.parse(bridge?.rememberFact(String((args as any)?.fact || '')) || '{}');
          if (parsed.status) result = parsed;
        } catch { /* keep the honest failure */ }
        callback(result);
        return;
      }
      if (name !== 'mobile_action') { callback({ status: 'unsupported', message: 'That tool is unavailable on mobile.' }); return; }
      activity(describeAction(String((args as any)?.action || ''), (args || {}) as Record<string, unknown>), 'work', true);
      void runMobileAction(name, args).then(result => { notice(result.message); callback(result); });
    },
    onError: message => { notice(message); stopVoice(); },
  });
  notice('Connecting to Vishal Jarvis Live…'); void liveSession.connect(true);
};
el('speak').onclick = () => {
  const text = lastReply || state.history.filter(turn => turn.role === 'model').at(-1)?.text;
  if (text) { stopVoice(); bridge?.speak(text); } else notice('There is no reply to read yet.');
};
el('settings').onclick = openSettings;
el('memory-button').onclick = openMemory;
el('theme-button').onclick = () => {
  const next = document.documentElement.dataset.theme === 'light' ? 'dark' : 'light';
  applyTheme(next);
};
el<HTMLInputElement>('key').addEventListener('input', () => {
  const typed = el<HTMLInputElement>('key').value.trim();
  if (!typed) { refreshKeyStatus(); return; }
  const detected = detectKeyProvider(typed);
  const modelInput = el<HTMLInputElement>('model');
  if (detected) {
    const label = providerName(detected);
    if (modelInput.value && !isModelForProvider(detected, modelInput.value)) {
      modelInput.value = '';
    }
    el('key-state').textContent = `Detected ${label} API key · Best ${label} model will be auto-detected on Save.`;
  } else {
    el('key-state').textContent = 'API key entered · Provider and model will be auto-detected on Save.';
  }
});
el('save').onclick = () => {
  if (!bridge) { notice('Save settings in the installed Android app.'); return; }
  const typedKey = el<HTMLInputElement>('key').value.trim();
  const detected = detectKeyProvider(typedKey);
  let chosenModel = el<HTMLInputElement>('model').value.trim();
  if (detected && chosenModel && !isModelForProvider(detected, chosenModel)) {
    chosenModel = '';
    el<HTMLInputElement>('model').value = '';
  }
  settingsProgress(true, typedKey ? 'Verifying API key and auto-detecting model…' : 'Checking and saving settings…');
  bridge.configure(JSON.stringify({
    key: typedKey,
    liveModel: el<HTMLInputElement>('live-model').value.trim(),
    model: chosenModel,
    quality: el<HTMLSelectElement>('quality').value,
    language: el<HTMLSelectElement>('language').value,
    spokenReplies: el<HTMLInputElement>('spoken').checked,
  }));
};
el('check-connection').onclick = () => {
  if (!bridge) { notice('Check the connection in the installed Android app.'); return; }
  const typedKey = el<HTMLInputElement>('key').value.trim();
  const detected = detectKeyProvider(typedKey);
  let chosenModel = el<HTMLInputElement>('model').value.trim();
  if (detected && chosenModel && !isModelForProvider(detected, chosenModel)) {
    chosenModel = '';
    el<HTMLInputElement>('model').value = '';
  }
  settingsProgress(true, 'Verifying API key and auto-detecting model…');
  bridge.checkConnection(JSON.stringify({
    key: typedKey,
    liveModel: el<HTMLInputElement>('live-model').value.trim(),
    model: chosenModel,
  }));
};
el('history-toggle').onclick = () => {
  showAllHistory = !showAllHistory;
  renderHistory();
  el('history-toggle').querySelector('span')!.textContent = showAllHistory ? 'Recent' : 'History';
  document.querySelector('.conversation')!.classList.toggle('expanded', showAllHistory);
};
el('search-toggle').onclick = () => {
  const bar = el('search-bar');
  bar.hidden = !bar.hidden;
  el('search-toggle').setAttribute('aria-expanded', String(!bar.hidden));
  if (!bar.hidden) el<HTMLInputElement>('search').focus();
};
el('search').addEventListener('input', () => { searchQuery = el<HTMLInputElement>('search').value; renderHistory(); });
el('search-clear').onclick = () => { el<HTMLInputElement>('search').value = ''; searchQuery = ''; renderHistory(); };
el('clear-history').onclick = () => {
  if (confirm('Clear conversation history on this device?')) {
    bridge?.clearHistory(); state = bridge ? JSON.parse(bridge.getState()) : state;
    lastReply = ''; renderHistory(); notice('Conversation cleared.');
  }
};
el('remove-key').onclick = () => {
  if (confirm('Remove your saved API key?')) {
    bridge?.clearKey(); state = bridge ? JSON.parse(bridge.getState()) : state;
    refreshSettings(); renderHistory(); notice('Saved key removed.');
  }
};
const transcript = () => state.history.map(turn => `${turn.role === 'user' ? 'You' : 'Vishal Jarvis'}: ${turn.text}`).join('\n\n');
el('export-history').onclick = () => { const text = transcript(); if (!text) { notice('There is nothing to copy yet.'); return; } bridge?.copyText(text); notice('Transcript copied to the clipboard.'); };
el('share-history').onclick = () => { if (!transcript()) { notice('There is nothing to share yet.'); return; } bridge?.shareTranscript(); };
el('save-history-file').onclick = () => { if (!transcript()) { notice('There is nothing to save yet.'); return; } bridge?.exportTranscript(); };
el('android-settings').onclick = () => bridge?.openSettings();
el('floating-settings').onclick = () => bridge?.openFloatingSettings();
el('memory-add').onclick = () => { remember(el<HTMLInputElement>('memory-input').value); el<HTMLInputElement>('memory-input').value = ''; };
el('memory-add-2').onclick = () => { remember(el<HTMLInputElement>('memory-input-2').value); el<HTMLInputElement>('memory-input-2').value = ''; };
for (const id of ['memory-input', 'memory-input-2']) {
  el<HTMLInputElement>(id).addEventListener('keydown', event => {
    if ((event as KeyboardEvent).key === 'Enter') { event.preventDefault(); remember(el<HTMLInputElement>(id).value); el<HTMLInputElement>(id).value = ''; }
  });
}
el('memory-clear').onclick = () => { if (confirm('Forget every remembered fact?')) bridge?.clearMemory(); };

const THEME_KEY = 'vishal.jarvis.theme';
const MOTION_KEY = 'vishal.jarvis.reduceMotion';
function applyTheme(value: string) {
  const resolved = value === 'system' ? (matchMedia('(prefers-color-scheme: light)').matches ? 'light' : 'dark') : value;
  document.documentElement.dataset.theme = resolved;
  el<HTMLSelectElement>('theme').value = value;
  localStorage.setItem(THEME_KEY, value);
}
el<HTMLSelectElement>('theme').addEventListener('change', () => applyTheme(el<HTMLSelectElement>('theme').value));
matchMedia('(prefers-color-scheme: light)').addEventListener('change', () => { if (localStorage.getItem(THEME_KEY) === 'system') applyTheme('system'); });
el<HTMLSelectElement>('text-size').addEventListener('change', () => {
  const size = Number(el<HTMLSelectElement>('text-size').value);
  state.textScale = size;
  if (bridge) bridge.setTextScale(size);
  else document.documentElement.style.fontSize = `${size}%`;
});
el<HTMLInputElement>('reduce-motion').addEventListener('change', () => {
  const reduce = el<HTMLInputElement>('reduce-motion').checked;
  document.documentElement.dataset.motion = reduce ? 'reduced' : 'full';
  localStorage.setItem(MOTION_KEY, String(reduce));
  setStageState((el('stage').dataset.stageState as StageActivityState) || 'idle');
});

for (const id of ['settings-panel', 'memory-dialog']) {
  const dialog = el<HTMLDialogElement>(id);
  dialog.addEventListener('click', event => { if (event.target === dialog) dialog.close(); });
}

const resize = new ResizeObserver(() => {
  const box = el('avatar').getBoundingClientRect();
  system?.resize(box.width, box.height);
  if (fullBody) system?.frameFullBody();
});
resize.observe(el('avatar'));
el('avatar').onpointermove = event => {
  const box = el('avatar').getBoundingClientRect();
  system?.setPointer((event.clientX - box.left) / box.width * 2 - 1, 1 - (event.clientY - box.top) / box.height * 2);
};
document.addEventListener('visibilitychange', () => {
  if (document.hidden) { if (!backgroundLive && !permissionPrompt) stopVoice(); system?.stop(); waveform.stop(); /* TTS is not stopped: Android speech continues in the background. */ }
  else { system?.start(); setStageState((el('stage').dataset.stageState as StageActivityState) || 'idle'); }
});
window.addEventListener('myraa:lifecycle', event => {
  const detail = (event as CustomEvent).detail;
  foreground = !!detail?.active; permissionPrompt = !!detail?.permissionPrompt; backgroundLive = !!detail?.backgroundLive;
  if (!foreground && !backgroundLive && !detail?.permissionPrompt) stopVoice();
  if (foreground) { system?.start(); setStageState((el('stage').dataset.stageState as StageActivityState) || 'idle'); }
  else { system?.stop(); waveform.stop(); } /* do not stop TTS/Live audio merely for backgrounding */
});
window.addEventListener('myraa:stop-live', () => { stopVoice(); notice('Live call stopped.'); });
window.addEventListener('myraa:pause-live', event => {
  const paused = !!(event as CustomEvent)?.detail?.paused;
  if (paused) {
    el('presence').textContent = 'Live · paused';
    setStatus('Live call paused');
    setStageState('idle');
    system?.setFrameInput({ activity: 'idle', emotion: 'idle' });
    notice('Live voice paused. Tap Resume on the floating pill to continue.');
  } else {
    el('presence').textContent = 'Live · listening to you';
    setStatus('Live call in progress');
    setStageState('listening');
    system?.setFrameInput({ activity: 'listening' });
    notice('Live voice resumed.');
  }
});
window.addEventListener('pagehide', () => { stopVoice(); waveform.stop(); generation++; system?.dispose(); });
window.addEventListener('online', () => { setStatus('Ready'); notice('Back online.'); });
window.addEventListener('offline', () => { setStatus('Offline', true); notice('You are offline. Chat requests will be saved and retried when connected.'); });
window.__mobileDiagnostics = () => ({ ...(system?.diagnostics || {}), audio: lastAudioDiag || {} });
window.MyraaNativeAudio = (payload, speech) => { liveSession?.ingestNativePcm(payload, !!speech); };

applyTheme(localStorage.getItem(THEME_KEY) || 'dark');
const reduceMotion = localStorage.getItem(MOTION_KEY) === 'true';
el<HTMLInputElement>('reduce-motion').checked = reduceMotion;
document.documentElement.dataset.motion = reduceMotion ? 'reduced' : 'full';
setStatus(navigator.onLine ? 'Ready' : 'Offline', !navigator.onLine);
refreshSettings(); renderHistory();
if (state.lastFailedTask && !state.pendingTasks) {
  notice(state.lastFailedTask.message || 'A previous background task could not finish.');
} else if (state.pendingTasks) setStatus(`${state.pendingTasks} saved task${state.pendingTasks === 1 ? '' : 's'} pending`);
void loadAvatar();
{
  const pro = (state as any).pro;
  if (pro) el('pro-status').textContent = `Wake word: ${pro.wakeWord ? 'on' : 'off'} · Busy Mode: ${pro.busyMode ? (pro.busyAutoReply ? 'on (auto-reply)' : 'on') : 'off'} · Notifications: ${pro.notificationAccess ? 'on' : 'off'} · Reminders: ${pro.reminders} · Notes: ${pro.notes}`;
}
setTimeout(autoVoice, 1200);
if (!bridge) notice('Browser preview — native chat, voice and device actions run inside the Android app.');
