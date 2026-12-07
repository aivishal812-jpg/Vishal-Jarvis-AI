import './mobile.css';
import { MyraaAudioSession, type LiveState } from '../lib/audio';
import { MobileLiveTransport } from './LiveTransport';
import { parseMobileAction } from './actions';
import { LiveCloudOrb } from './LiveCloudOrb';
import { ICONS, type StageActivityState } from './visualizer';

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

let orb: LiveCloudOrb | null = null;
let busy = false;
let requestId = '';
let foreground = true;
let backgroundLive = false;
let permissionPrompt = false;
let liveSession: MyraaAudioSession | null = null;
let nativeLiveActive = false;
let lastAudioDiag: Record<string, unknown> | null = null;
let toastTimer: ReturnType<typeof setTimeout> | undefined;

const actionRequests = new Map<string, { resolve: (result: any) => void; timer: ReturnType<typeof setTimeout> }>();

function runMobileAction(name: string, args: unknown): Promise<any> {
  if (!bridge?.mobileAction) return Promise.resolve({ status: 'unavailable', message: 'Device actions need the Android app.' });
  const id = crypto.randomUUID();
  return new Promise(resolve => {
    const timer = setTimeout(() => {
      actionRequests.delete(id); bridge.cancelMobileAction(id);
      resolve({ status: 'timeout', message: 'Action timed out.' });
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
  bridge?.stopSpeech();
}

const MENU_ICON = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><line x1="4" y1="8" x2="20" y2="8"/><line x1="4" y1="16" x2="15" y2="16"/></svg>`;

const app = document.querySelector('#app')!;
app.innerHTML = `
  <button id="menu-toggle" class="menu-trigger" aria-label="Menu" aria-expanded="false">${MENU_ICON}</button>

  <div id="drawer-backdrop" class="drawer-backdrop" aria-hidden="true"></div>
  <nav id="nav-drawer" class="nav-drawer" aria-label="Controls">
    <div class="drawer-top">
      <button id="drawer-close" class="drawer-close" aria-label="Close menu">${ICONS.close}</button>
    </div>
    <div class="drawer-list">
      <button id="theme-button" class="drawer-item" aria-label="Brightness">
        ${ICONS.theme}
        <span class="drawer-item-label">Brightness</span>
        <span id="theme-pill" class="drawer-pill">Dark</span>
      </button>
      <button id="memory-button" class="drawer-item" aria-label="Memory">
        ${ICONS.memory}
        <span class="drawer-item-label">Memory</span>
        <i id="memory-badge" class="drawer-badge" hidden></i>
      </button>
      <button id="settings" class="drawer-item" aria-label="Settings">
        ${ICONS.settings}
        <span class="drawer-item-label">Settings</span>
      </button>
    </div>
  </nav>

  <main class="orb-stage" id="stage" data-stage-state="idle">
    <button id="voice" class="orb-button" aria-label="Tap to turn microphone on or off" aria-pressed="false">
      <span class="orb-ripple" aria-hidden="true"></span>
      <div id="avatar"></div>
    </button>
  </main>

  <div id="notice" class="toast" role="status" aria-live="polite"></div>

  <dialog id="settings-panel" aria-label="Settings">
    <div class="sheet-handle" aria-hidden="true"></div>
    <form method="dialog" class="dialog-heading"><h2>Settings</h2><button aria-label="Close settings" value="close">${ICONS.close}</button></form>
    <details open>
      <summary>Connection</summary>
      <p class="muted">Paste a <strong>Google Gemini</strong>, <strong>xAI Grok</strong> or <strong>Groq</strong> API key. Provider and model are auto-detected.</p>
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
        <option value="low">Smooth · battery saver</option>
        <option value="balanced">Balanced</option>
        <option value="high">Ultra smooth</option>
      </select></label>
      <label class="check"><input id="spoken" type="checkbox"> Read replies aloud with Android voice</label>
      <div class="button-row"><button id="save" class="primary">Save settings</button><button id="check-connection">Check key &amp; model</button></div>
      <p id="settings-status" class="muted" role="status" aria-live="polite"></p>
    </details>

    <details>
      <summary>Memory <span id="memory-count" class="pill">0</span></summary>
      <p class="muted">Stored privately on this device.</p>
      <div class="memory-add"><input id="memory-input" maxlength="240" placeholder="e.g. I prefer replies in Bengali"><button id="memory-add">Remember</button></div>
      <ul id="memory-list" class="memory-list"></ul>
      <button id="memory-clear" class="danger">Forget everything</button>
    </details>

    <details>
      <summary>Permissions</summary>
      <p class="muted">Grant permissions for calling, messaging, Play Store installs, and floating voice controls.</p>
      <ul id="permission-list" class="permission-list"></ul>
    </details>

    <details>
      <summary>Conversation &amp; device</summary>
      <div class="button-row">
        <button id="search-toggle" aria-expanded="false">Search history</button>
        <button id="export-history">Copy</button>
        <button id="share-history">Share</button>
        <button id="save-history-file">Save .txt</button>
      </div>
      <div id="search-bar" class="search-bar" hidden>
        <input id="search" type="search" placeholder="Search saved conversation" aria-label="Search conversation">
        <button id="search-clear">Clear</button>
      </div>
      <div id="search-results" class="search-results" hidden></div>
      <div class="button-row"><button id="clear-history" class="danger">Clear history</button><button id="remove-key" class="danger">Remove API key</button></div>
      <div class="button-row"><button id="android-settings">Android app settings</button><button id="floating-settings">Floating voice controls</button></div>
    </details>

    <details>
      <summary>Jarvis Pro</summary>
      <p class="muted">Wake word "Hey Jarvis", Busy Mode, reminders, notes, notification reading, weather, daily briefing and fingerprint lock.</p>
      <p class="muted" id="pro-status"></p>
      <div class="button-row"><button id="pro-settings" class="primary">Open Jarvis Pro settings</button></div>
    </details>

    <details>
      <summary>Advanced</summary>
      <label>Theme<select id="theme"><option value="dark">Dark (Pitch Black)</option><option value="light">Bright (Light)</option><option value="system">System</option></select></label>
      <label>Text size<select id="text-size"><option value="85">Small</option><option value="100">Default</option><option value="115">Large</option><option value="130">Extra large</option><option value="140">Largest</option></select></label>
      <label class="check"><input id="reduce-motion" type="checkbox"> Reduce motion and animation</label>
      <p class="muted" id="diagnostics"></p>
      <p class="muted" id="about"></p>
    </details>
  </dialog>

  <dialog id="memory-dialog" aria-label="Memory">
    <div class="sheet-handle" aria-hidden="true"></div>
    <form method="dialog" class="dialog-heading"><h2>Memory</h2><button aria-label="Close memory" value="close">${ICONS.close}</button></form>
    <p class="muted">Things Jarvis remembers about you. Stored privately on this device.</p>
    <div class="memory-add"><input id="memory-input-2" maxlength="240" placeholder="Add a fact or preference"><button id="memory-add-2">Remember</button></div>
    <ul id="memory-list-2" class="memory-list"></ul>
    <p id="memory-status" class="muted" role="status"></p>
  </dialog>
`;

const el = <T extends HTMLElement = HTMLElement>(id: string) => document.getElementById(id) as T;
const vibe = (pattern: number | number[] = 10) => { try { navigator.vibrate?.(pattern); } catch { /* unsupported */ } };

function toast(message: string, duration = 2600) {
  const node = el('notice');
  clearTimeout(toastTimer);
  if (!message) {
    node.classList.remove('show');
    node.textContent = '';
    return;
  }
  node.textContent = message;
  node.classList.add('show');
  toastTimer = setTimeout(() => {
    node.classList.remove('show');
  }, duration);
}

function setStageState(next: StageActivityState) {
  el('stage').dataset.stageState = next;
  orb?.setState(next, liveSession?.inputAnalyser ?? null, liveSession?.outputAnalyser ?? null);
}

function setDrawerOpen(open: boolean) {
  el('nav-drawer').classList.toggle('open', open);
  el('drawer-backdrop').classList.toggle('open', open);
  el('menu-toggle').setAttribute('aria-expanded', String(open));
}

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

function renderMemory() {
  const facts = state.memory || [];
  el('memory-count').textContent = String(facts.length);
  const badge = el('memory-badge');
  badge.hidden = facts.length === 0;
  badge.textContent = String(facts.length);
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
  { key: 'accessibility', label: 'Automation & Screen Reader', why: 'Direct messaging, Play Store installs, lock screen & screen reading' },
  { key: 'camera', label: 'Camera', why: 'Flashlight control' },
  { key: 'notifications', label: 'Notifications', why: 'Live voice and finished background tasks' },
  { key: 'overlay', label: 'Floating controls', why: 'Keep live voice running over other apps' },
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
  el('about').textContent = `Vishal Jarvis for Android ${state.version || ''} · com.myraa.mobile`.trim();
  refreshKeyStatus();
  renderMemory();
  renderPermissions();
}

function refreshKeyStatus() {
  const label = providerName(state.provider, state.model);
  el('key-state').textContent = state.keyConfigured
    ? `Saved ${label} API key · Active model: ${state.model}. ${state.keyVerified ? 'Verified.' : 'Tap Check key & model.'}`
    : 'No API key configured yet. Paste a Gemini (AIza…), Grok (xai-…) or Groq (gsk_…) key.';
}

function settingsProgress(active: boolean, message: string) {
  el('settings-status').textContent = message;
  for (const control of document.querySelectorAll<HTMLInputElement | HTMLSelectElement | HTMLButtonElement>('#settings-panel input,#settings-panel select,#save,#check-connection')) control.disabled = active;
}

function openSettings() {
  setDrawerOpen(false);
  stopVoice();
  refreshSettings();
  let audioDiag = lastAudioDiag;
  try { if (!audioDiag && bridge?.audioDiagnostics) audioDiag = JSON.parse(bridge.audioDiagnostics() || '{}'); } catch { /* keep last */ }
  el('diagnostics').textContent = JSON.stringify({ ...(orb?.diagnostics || {}), audio: audioDiag || {} });
  el<HTMLDialogElement>('settings-panel').showModal();
}

function openMemory() {
  setDrawerOpen(false);
  renderMemory();
  el<HTMLDialogElement>('memory-dialog').showModal();
}

function remember(text: string) {
  const value = text.trim();
  if (value.length < 3) { el('memory-status').textContent = 'Write a little more so the fact is useful.'; return; }
  if (!bridge) { el('memory-status').textContent = 'Memory needs the Android app.'; return; }
  try {
    const result = JSON.parse(bridge.rememberFact(value) || '{}');
    if (result.message) el('memory-status').textContent = result.message;
  } catch { el('memory-status').textContent = 'That fact could not be saved.'; }
}

function initOrb() {
  orb?.dispose();
  const host = el('avatar');
  host.replaceChildren();
  const canvas = document.createElement('canvas');
  host.appendChild(canvas);
  orb = new LiveCloudOrb(canvas);
  const box = host.getBoundingClientRect();
  orb.resize(box.width || 280, box.height || 280);
  if (foreground && !document.hidden) orb.start();
}

function liveState(value: LiveState) {
  const active = value !== 'disconnected';
  el('voice').setAttribute('aria-pressed', String(active));
  setStageState(value === 'speaking' ? 'speaking' : value === 'listening' ? 'listening' : value === 'connecting' ? 'thinking' : 'idle');
  orb?.setFrameInput({
    activity: value === 'speaking' ? 'talking' : value === 'listening' ? 'listening' : value === 'connecting' ? 'thinking' : 'idle',
    outputAnalyser: liveSession?.outputAnalyser ?? null,
    inputAnalyser: liveSession?.inputAnalyser ?? null,
  });
}

function renderSearchResults() {
  const q = el<HTMLInputElement>('search').value.trim().toLowerCase();
  const box = el('search-results');
  box.replaceChildren();
  if (!q) { box.hidden = true; return; }
  const hits = (state.history || []).filter(t => (t.text || '').toLowerCase().includes(q)).slice(-30);
  box.hidden = false;
  if (!hits.length) {
    const none = document.createElement('div');
    none.className = 'muted';
    none.textContent = 'No matching messages.';
    box.appendChild(none);
    return;
  }
  for (const hit of hits) {
    const row = document.createElement('div');
    row.className = 'search-hit';
    const who = document.createElement('strong');
    who.textContent = hit.role === 'user' ? 'YOU' : 'JARVIS';
    const body = document.createElement('div');
    body.textContent = hit.text;
    row.append(who, body);
    box.appendChild(row);
  }
}

/** "open YouTube and play lofi" runs the open first, then the second half. */
async function runMobileWithFollowUp(action: Record<string, unknown>, originalText: string) {
  const result = await runMobileAction('mobile_action', action);
  vibe(result?.status === 'opened' || result?.status === 'play_started' ? [12, 40, 12] : 20);
  const followUp = /^(?:please\s+)?(?:open|launch|start|খোলো)\s+.+?\s+(?:and|then|আর|এবং|তারপর)\s+(.+)$/iu.exec(originalText);
  const failed = ['not_installed', 'invalid', 'unavailable', 'failed', 'permission_required'].includes(String(result?.status));
  if (followUp && !failed) {
    const next = parseMobileAction(followUp[1]);
    if (next) await runMobileAction('mobile_action', next);
  }
}

window.MyraaEvents = event => {
  if (event.type === 'mobile-action-result') {
    const request = actionRequests.get(event.id);
    if (request) { clearTimeout(request.timer); actionRequests.delete(event.id); request.resolve(event.result); }
    return;
  }
  if (event.type === 'tool-call') {
    setStageState('thinking');
    vibe(6);
    return;
  }
  if (event.type === 'tool-result') {
    const result = event.result || {};
    const good = ['opened', 'play_started', 'search_opened', 'settings_opened', 'torch_changed', 'alarm_opened', 'timer_opened', 'event_opened', 'navigated', 'shared', 'copied', 'media_sent', 'volume_changed', 'info', 'apps', 'saved', 'call_started', 'sent', 'sent_unverified', 'sms_queued', 'sms_delivered_to_network', 'reminder_set', 'reminders', 'cancelled', 'notes', 'deleted', 'notifications', 'cleared', 'calendar', 'weather', 'briefing', 'ringing', 'stopped', 'busy_mode_changed', 'locked', 'download_started', 'already_installed'].includes(result.status);
    if (!good && result.message) toast(result.message, 3400);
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
    return;
  }
  if (event.type === 'live-token') backgroundLive = !!event.backgroundLive;
  if (event.type === 'live-token' || event.type === 'live-error') {
    if (event.type === 'live-error' && nativeLiveActive) {
      nativeLiveActive = false;
      liveState('disconnected');
      if (event.message) toast(event.message, 3400);
      return;
    }
    window.dispatchEvent(new CustomEvent('myraa:mobile-live', { detail: event }));
    return;
  }
  if (event.type === 'settings') {
    settingsProgress(event.status === 'checking', event.message || '');
    if (event.state) {
      state = event.state;
      renderMemory();
      renderPermissions();
      if (event.status === 'saved' || event.status === 'cleared') el<HTMLInputElement>('key').value = '';
      if (event.status === 'checked') {
        el<HTMLInputElement>('model').value = state.model;
        refreshKeyStatus();
      } else {
        refreshSettings();
      }
      if (event.status === 'saved') {
        el<HTMLDialogElement>('settings-panel').close();
        toast(event.message || 'Settings saved.', 2200);
      }
    }
    return;
  }
  if (event.type === 'memory' || event.type === 'permissions') {
    if (event.state) { state = event.state; renderMemory(); renderPermissions(); }
    if (event.message) el('memory-status').textContent = event.message;
    return;
  }
  if (event.type === 'auto-voice') { autoVoice(); return; }
  if (event.type === 'clipboard') { if (event.message) toast(event.message, 1800); return; }
  if (event.type === 'state') { state = event.state; refreshSettings(); return; }
  if (event.type === 'queued') {
    if (event.id === requestId) busy = false;
    state = bridge ? JSON.parse(bridge.getState()) : state;
    setStageState('idle');
    return;
  }
  if (event.type === 'reply' && event.id === requestId) {
    busy = false;
    state = bridge ? JSON.parse(bridge.getState()) : state;
    refreshSettings();
    setStageState('idle');
    return;
  }
  if (event.type === 'error') {
    if (event.service === 'text' || event.service === 'live') stopVoice();
    if (event.message) toast(event.message, 3600);
    if (event.service === 'text' || event.id === requestId) {
      busy = false;
      setStageState('idle');
    }
    return;
  }
  if (event.type === 'speech' && !liveSession) {
    if (nativeLiveActive) {
      setStageState(event.active ? 'speaking' : 'listening');
    } else {
      setStageState(event.active ? 'speaking' : 'idle');
    }
  }
};

function autoVoice() {
  const take = bridge?.takeLaunchAction?.();
  if (take !== 'voice') return;
  if (nativeLiveActive || (liveSession && liveSession.getState() !== 'disconnected')) return;
  if (busy) return;
  toggleVoiceMic();
}

function toggleVoiceMic() {
  orb?.triggerTap();
  vibe(14);
  if (nativeLiveActive || (liveSession && liveSession.getState() !== 'disconnected') || busy) {
    busy = false;
    requestId = '';
    bridge?.cancel();
    stopVoice();
    setStageState('idle');
    return;
  }
  if (!bridge) {
    // Smooth demo toggle in browser preview
    const isNowActive = el('stage').dataset.stageState === 'idle';
    el('voice').setAttribute('aria-pressed', String(isNowActive));
    setStageState(isNowActive ? 'listening' : 'idle');
    return;
  }
  if (!state.keyConfigured) {
    toast('Add your Gemini, Grok or Groq API key in Settings.', 2800);
    openSettings();
    return;
  }
  bridge.stopSpeech();
  const activeProv = (state.provider || '').toLowerCase();
  const isNonGemini = activeProv === 'grok' || activeProv === 'groq'
    || (state.model && !state.model.toLowerCase().startsWith('gemini'));
  if (isNonGemini) {
    nativeLiveActive = true;
    liveState('connecting');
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
    onStateChange: liveState,
    onTranscription: () => { /* Voice-only pure orb screen: keep zero text clutter */ },
    onToolCall: (name, args, callback) => {
      if (name === 'remember_fact') {
        let result: Record<string, unknown> = { status: 'rejected', message: 'Memory is unavailable.' };
        try {
          const parsed = JSON.parse(bridge?.rememberFact(String((args as any)?.fact || '')) || '{}');
          if (parsed.status) result = parsed;
        } catch { /* ignore */ }
        callback(result);
        return;
      }
      if (name !== 'mobile_action') { callback({ status: 'unsupported', message: 'That tool is unavailable on mobile.' }); return; }
      setStageState('thinking');
      void runMobileAction(name, args).then(result => {
        if (result?.action && typeof args === 'object') void runMobileWithFollowUp;
        callback(result);
      });
    },
    onError: message => { if (message) toast(message, 3400); stopVoice(); },
  });
  liveState('connecting');
  void liveSession.connect(true);
}

// ---------- Event Wiring ----------
el('voice').onclick = toggleVoiceMic;
el('menu-toggle').onclick = () => { vibe(8); setDrawerOpen(true); };
el('drawer-close').onclick = () => setDrawerOpen(false);
el('drawer-backdrop').onclick = () => setDrawerOpen(false);
el('settings').onclick = openSettings;
el('memory-button').onclick = openMemory;
el('theme-button').onclick = () => {
  vibe(8);
  const next = document.documentElement.dataset.theme === 'light' ? 'dark' : 'light';
  applyTheme(next);
  setDrawerOpen(false);
};
el('pro-settings').onclick = () => {
  if (!bridge?.openProSettings) { toast('Jarvis Pro settings run inside the Android app.'); return; }
  bridge.openProSettings();
};

el<HTMLInputElement>('key').addEventListener('input', () => {
  const typed = el<HTMLInputElement>('key').value.trim();
  if (!typed) { refreshKeyStatus(); return; }
  const detected = detectKeyProvider(typed);
  const modelInput = el<HTMLInputElement>('model');
  if (detected) {
    const label = providerName(detected);
    if (modelInput.value && !isModelForProvider(detected, modelInput.value)) modelInput.value = '';
    el('key-state').textContent = `Detected ${label} API key · Best ${label} model will be auto-detected on Save.`;
  } else {
    el('key-state').textContent = 'API key entered · Provider and model will be auto-detected on Save.';
  }
});

el('save').onclick = () => {
  if (!bridge) { toast('Save settings in the installed Android app.'); return; }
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
  if (!bridge) { toast('Check the connection in the installed Android app.'); return; }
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

el('search-toggle').onclick = () => {
  const bar = el('search-bar');
  bar.hidden = !bar.hidden;
  el('search-toggle').setAttribute('aria-expanded', String(!bar.hidden));
  if (!bar.hidden) el<HTMLInputElement>('search').focus();
  else el('search-results').hidden = true;
};
el('search').addEventListener('input', renderSearchResults);
el('search-clear').onclick = () => { el<HTMLInputElement>('search').value = ''; renderSearchResults(); };

el('clear-history').onclick = () => {
  if (confirm('Clear conversation history on this device?')) {
    bridge?.clearHistory();
    state = bridge ? JSON.parse(bridge.getState()) : state;
    renderSearchResults();
    toast('History cleared.');
  }
};
el('remove-key').onclick = () => {
  if (confirm('Remove your saved API key?')) {
    bridge?.clearKey();
    state = bridge ? JSON.parse(bridge.getState()) : state;
    refreshSettings();
    toast('Saved key removed.');
  }
};
const transcript = () => state.history.map(turn => `${turn.role === 'user' ? 'You' : 'Vishal Jarvis'}: ${turn.text}`).join('\n\n');
el('export-history').onclick = () => { const text = transcript(); if (!text) { toast('No history yet.'); return; } bridge?.copyText(text); toast('Transcript copied.'); };
el('share-history').onclick = () => { if (!transcript()) { toast('No history yet.'); return; } bridge?.shareTranscript(); };
el('save-history-file').onclick = () => { if (!transcript()) { toast('No history yet.'); return; } bridge?.exportTranscript(); };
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
  el('theme-pill').textContent = resolved === 'light' ? 'Light' : 'Dark';
  orb?.setBrightness(resolved === 'light' ? 1.04 : 1.0);
  const meta = document.querySelector<HTMLMetaElement>('meta[name="theme-color"]');
  if (meta) meta.content = resolved === 'light' ? '#f4f7fb' : '#000000';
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
});

for (const id of ['settings-panel', 'memory-dialog']) {
  const dialog = el<HTMLDialogElement>(id);
  dialog.addEventListener('click', event => { if (event.target === dialog) dialog.close(); });
}

const resize = new ResizeObserver(() => {
  const box = el('avatar').getBoundingClientRect();
  if (box.width > 0 && box.height > 0) orb?.resize(box.width, box.height);
});
resize.observe(el('avatar'));

document.addEventListener('visibilitychange', () => {
  if (document.hidden) { if (!backgroundLive && !permissionPrompt) stopVoice(); orb?.stop(); }
  else { orb?.start(); }
});
window.addEventListener('myraa:lifecycle', event => {
  const detail = (event as CustomEvent).detail;
  foreground = !!detail?.active; permissionPrompt = !!detail?.permissionPrompt; backgroundLive = !!detail?.backgroundLive;
  if (!foreground && !backgroundLive && !detail?.permissionPrompt) stopVoice();
  if (foreground) orb?.start();
  else orb?.stop();
});
window.addEventListener('myraa:stop-live', () => { stopVoice(); setStageState('idle'); });
window.addEventListener('myraa:pause-live', event => {
  const paused = !!(event as CustomEvent)?.detail?.paused;
  setStageState(paused ? 'idle' : 'listening');
});
window.addEventListener('pagehide', () => { stopVoice(); orb?.dispose(); });
window.addEventListener('offline', () => { toast('Offline', 2500); });
window.__mobileDiagnostics = () => ({ ...(orb?.diagnostics || {}), audio: lastAudioDiag || {} });
window.MyraaNativeAudio = (payload, speech) => { liveSession?.ingestNativePcm(payload, !!speech); };

applyTheme(localStorage.getItem(THEME_KEY) || 'dark');
const reduceMotion = localStorage.getItem(MOTION_KEY) === 'true';
el<HTMLInputElement>('reduce-motion').checked = reduceMotion;
document.documentElement.dataset.motion = reduceMotion ? 'reduced' : 'full';
refreshSettings();
initOrb();
{
  const pro = (state as any).pro;
  if (pro) el('pro-status').textContent = `Wake word: ${pro.wakeWord ? 'on' : 'off'} · Busy Mode: ${pro.busyMode ? (pro.busyAutoReply ? 'on (auto-reply)' : 'on') : 'off'} · Notifications: ${pro.notificationAccess ? 'on' : 'off'} · Reminders: ${pro.reminders} · Notes: ${pro.notes}`;
}
setTimeout(autoVoice, 900);
