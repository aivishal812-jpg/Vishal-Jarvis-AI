import './mobile.css';
import { MyraaAudioSession, type LiveState } from '../lib/audio';
import { MobileLiveTransport } from './LiveTransport';
import { parseMobileAction } from './actions';
import { LiveOrbScreen, CAMERA_LADDER, pickCameraRung, cameraQualityLabel, type LiveOrbState } from './LiveOrb';
import { cameraContextNote, screenReadGuard } from './liveRouting';
import { initMayaHome } from './mayaHome';
import { ICONS, type StageActivityState } from './visualizer';
import { JarvisCanvas, type CanvasPayload } from './JarvisCanvas';
import { classifyGameIntent } from './studio/intent';
import {
  ProjectVault,
  OFFLINE_HTML_STARTER,
  OFFLINE_3D_STARTER,
  OFFLINE_TONE_SYNTH_STARTER,
  OFFLINE_MERMAID_STARTER,
  OFFLINE_KATEX_STARTER,
  OFFLINE_PYTHON_STARTER,
} from './ProjectVault';
import {
  OFFLINE_FIGHTER_JET_3D_STARTER,
  OFFLINE_3D_HERO_ADVENTURE_STARTER,
} from './HighGraphics3DStarters';
import { PRO_3D_INSPECTION_STUDIO_HTML } from './Pro3DInspectionStudio';
import { ARCHITECT_MINDMAP_STUDIO_HTML } from './ArchitectMindMapStudio';
import { OFFLINE_CAR_RACING_3D_STARTER } from './CarRacing3DStarter';
import { buildReal3DStudioHtml } from './Real3DAssetStudio';
import { parseReal3DRequest } from './real3dRouting';
import {
  hasProfileInfo, mountOnboarding, readOnboardingCompleted, resolveOnboardingStep,
  writeOnboardingCompleted, type OnboardingKeyResult, type OnboardingProfile,
} from './onboarding';
import {
  MOLECULE_3D_LAB_HTML,
  FLUID_CIRCUIT_LAB_HTML,
  EARTH_3D_FLIGHT_STUDIO_HTML,
} from './ProInteractiveStudios';

interface MemoryFact { id: string; text: string; at: number }
interface VaultItem {
  id: string; category: string; title: string; detail?: string; person?: string;
  amount?: number; direction?: string; status?: string; tags?: string; at?: number;
}
interface WifiNetworkMeta {
  id: string; ssid: string; security: string; label?: string; hasPassword?: boolean; updatedAt?: number;
}
interface RevealedWifi {
  id: string; ssid: string; password: string; security: string; label?: string; qrString?: string;
}
interface McpServerMeta {
  id: string; name: string; url: string; hasToken?: boolean; updatedAt?: number;
}
interface PermissionState { microphone: boolean; contacts: boolean; camera: boolean; notifications: boolean; overlay: boolean; phone?: boolean; sms?: boolean; accessibility?: boolean }
interface Turn { role: string; text: string; at?: number }
interface ChatSummary { id: string; title: string; updatedAt: number; count: number }
interface ProfileInfo { name?: string; email?: string; dob?: string; phone?: string; address?: string; notes?: string }
interface AppState {
  history: Turn[]; model: string; liveModel?: string; quality: string; language: string; languageSelected?: boolean;
  keyConfigured: boolean; keyVerified?: boolean; onboardingCompleted?: boolean; spokenReplies?: boolean; floatingControlsAllowed?: boolean;
  ttsAvailable?: boolean; version?: string; memory?: MemoryFact[]; vault?: VaultItem[]; wifiVault?: WifiNetworkMeta[]; mcpServers?: McpServerMeta[]; permissions?: PermissionState;
  profile?: ProfileInfo;
  textScale?: number; voiceVolume?: number; safeGraphics?: boolean; pendingTasks?: number; pending?: Array<{id: string; text: string; status: string}>;
  lastFailedTask?: {id: string; text: string; message: string};
  pro?: {
busyMode?: boolean; busyAutoReply?: boolean; proactiveMode?: boolean;
    secureActions?: boolean; notificationAccess?: boolean; calendar?: boolean; homeCity?: string;
    fallbackModel?: string; reminders?: number; notes?: number; vaultCount?: number; imageAttached?: boolean;
    fileAttached?: { name: string; mime: string; sizeBytes?: number; sizeLabel: string; isPdf?: boolean } | null;
    maxRefreshHz?: number;
    mem0ProfileCount?: number; geminiModels?: string[]; activeModelLabel?: string;
  };
}
interface Bridge {
  getState(): string; configure(json: string): void; checkConnection(json: string): void; chat(text: string, id: string): void;
  startCodingJob?(title: string, spec: string, draft: string, mode: string): string; retryCodingJob?(): string; cancelCodingJob?(): void;
  cancel(): void; startLive(id: string): void; startLiveNative?(id: string): void; endLive(): void; renewLive?(id: string): void; speak(text: string): void; stopSpeech(): void;
  startNativeCapture?(): string; stopNativeCapture?(): void; audioDiagnostics?(): string;
  clearHistory(): void; clearKey(): void; openSettings(): void;
  listChats?(): string; newChat?(): string; openChat?(id: string): string; deleteChat?(id: string): string;
  appendLiveTurn?(role: string, text: string): void; saveProfile?(json: string): void; mobileAction(id: string, name: string, args: string): void;
  openFloatingSettings(): void; cancelMobileAction(id: string): void; rememberFact(text: string): string;
  deleteFact(id: string): void; clearMemory(): void; copyText(text: string): void; shareText(text: string): void;
  saveVaultItem?(json: string): string; deleteVaultItem?(id: string): void; toggleVaultStatus?(id: string, status: string): void;
  saveWifiNetwork?(json: string): string; revealWifiPassword?(idOrSsid: string): void;
  connectWifiNetwork?(idOrSsid: string): void; deleteWifiNetwork?(idOrSsid: string): void; openSystemWifiSettings?(): void;
  openMapLibre?(place: string): void;
  stageCanvasPython?(code: string): string;
  saveMcpServer?(json: string): string; deleteMcpServer?(idOrName: string): void;
  discoverMcpTools?(idOrName: string): void; callMcpTool?(json: string): void;
  connectGitHubMcpPreset?(token: string): string;
  querySemanticMemory?(query: string): string; fetchReal3dAsset?(prompt: string, engine: string): void;
  studio3dBridgeCall?(reqId: string, action: string, payloadJson: string): void;
  launchNativeArSceneViewer?(glbUrl: string, title: string): void;
  setProactiveMode?(enabled: boolean): void;
  setLiveMuted?(muted: boolean): void;
  requestPermission(name: string): void; setTextScale(percent: number): void; setVoiceVolume?(percent: number): void; setSystemBarTheme?(light: boolean): void; exportTranscript(): void; exportCanvasHtml?(title: string, html: string): void; exportCanvasZip?(title: string, html: string): void; stageCanvasHtml?(html: string): string; saveCanvasPng?(dataUrl: string, filename: string): void; saveCanvasVideo?(dataUrl: string, filename: string): void; shareTranscript(): void;
  pickImage?(): void; clearImage?(): void; openCamera?(): void; pickFile?(): void; clearFile?(): void;
  selectGeminiModel?(model: string): string; refreshGeminiModels?(): void;
  openExternalUrl?(url: string): void; setOnboardingCompleted?(completed: boolean): void;
  openProSettings?(): void; takeLaunchAction?(): string; setLanguage?(language: string): void;
}
declare global {
  interface Window {
    MyraaNative?: Bridge; MyraaEvents?: (event: any) => void; __mobileDiagnostics?: () => unknown;
    __nativeActionResults?: Record<string, unknown>;
    MyraaNativeAudio?: (payload: string, speech: boolean) => void;
  }
}

const bridge = window.MyraaNative;
const fallbackState: AppState = { history: [], model: 'gemini-2.5-flash', quality: 'low', language: 'en-IN', keyConfigured: false, memory: [], permissions: { microphone: false, contacts: false, camera: false, notifications: false, overlay: false, phone: false, sms: false, accessibility: false } };
let state: AppState = bridge ? JSON.parse(bridge.getState()) : fallbackState;

let liveOrb: LiveOrbScreen | null = null;
let liveMuted = false;
let liveThinkingTimer: ReturnType<typeof setTimeout> | undefined;
let liveTranscriptNeedsClear = false;
let liveNativeDeltaSeen = false;
let liveUserCaption = '';
// Model transcript tokens arrive per-token; appending each one to the DOM
// (word split + karaoke queue) on the main thread starves audio scheduling
// during a reply. Batch them for ~150 ms instead. The timer is armed by
// the first token of a batch and never pushed back, so latency is bounded;
// turn-end / state changes flush immediately. User captions are unchanged.
let liveModelTranscriptBatch = '';
let liveModelTranscriptTimer: ReturnType<typeof setTimeout> | undefined;
function flushModelTranscriptBatch() {
  clearTimeout(liveModelTranscriptTimer);
  liveModelTranscriptTimer = undefined;
  const text = liveModelTranscriptBatch;
  liveModelTranscriptBatch = '';
  if (!text || !liveOrb) return;
  // Session already ended (orb back to idle): drop, never resurrect words.
  if (document.getElementById('live-orb-screen')?.dataset.liveState === 'idle') return;
  if (liveTranscriptNeedsClear) { liveOrb.clearTranscript(); liveTranscriptNeedsClear = false; }
  liveOrb.appendTranscript(text);
}
function queueModelTranscript(text: string) {
  if (!text) return;
  liveModelTranscriptBatch += text;
  if (liveModelTranscriptBatch.length >= 512) { flushModelTranscriptBatch(); return; }
  if (liveModelTranscriptTimer) return;
  liveModelTranscriptTimer = setTimeout(flushModelTranscriptBatch, 150);
}
let liveCameraStream: MediaStream | null = null;
let liveCameraTimer: ReturnType<typeof setInterval> | undefined;
let liveCameraFacing: 'environment' | 'user' = 'environment';
let liveCameraStarting = false;
/** Camera intent: true from the video tap until toggle-off/X, across connect/reconnect. */
let liveCameraIntent = false;
let liveCameraFrameInFlight = false;
let liveCameraLastFrameAt = 0;
let liveCameraRung = 0;
let liveCameraHealthTimer: ReturnType<typeof setInterval> | undefined;
let liveCameraLastDropped = 0;
let liveCameraLastTotal = 0;
function liveCameraOn(): boolean { return liveCameraIntent || liveCameraStarting || !!liveCameraStream; }
let busy = false;
let requestId = '';
let foreground = true;
let backgroundLive = false;
let permissionPrompt = false;
let liveSession: MyraaAudioSession | null = null;
let nativeLiveActive = false;
let liveHadConnected = false;
let triedNativeFallback = false;
let lastAudioDiag: Record<string, unknown> | null = null;
let toastTimer: ReturnType<typeof setTimeout> | undefined;
let proactiveTimer: ReturnType<typeof setTimeout> | undefined;
let activeVaultTab = 'all';
let canvasHud: JarvisCanvas | null = null;
let revealedWifi: RevealedWifi | null = null;
let revealedWifiTimer: ReturnType<typeof setTimeout> | undefined;
let activeLiveCodeJob: { jobId: string; title: string; stage: string; lines: number } | null = null;
let chatOpen = false;
const DEFAULT_GEMINI_MODEL = 'gemini-2.5-flash';
const DEFAULT_GEMINI_MODELS = ['gemini-2.5-flash', 'gemini-2.5-pro', 'gemini-2.5-flash-lite', 'gemini-2.0-flash'];

function isGeminiModel(model?: string): boolean {
  return (model || '').trim().toLowerCase().startsWith('gemini-');
}

/** Migration: a saved non-Gemini model name in UI state resets to the Gemini default. */
function normalizeGeminiModel(model?: string): string {
  const clean = (model || '').trim();
  return isGeminiModel(clean) ? clean : DEFAULT_GEMINI_MODEL;
}

function isGeminiKeyInput(key: string): boolean {
  const k = (key || '').trim();
  return k.startsWith('AIza') || k.startsWith('AQ.');
}

state.model = normalizeGeminiModel(state.model);
let liveModelInfo: { model: string; label: string } = {
  model: state.model,
  label: state.pro?.activeModelLabel || 'Gemini 2.5 Flash',
};
let streamingText = '';
let streamingUserPrompt = '';
let streamingModelLabel = '';
let stagedImageThumb: string | null = null;
let stagedImageFlag = state.pro?.imageAttached === true;
let stagedFile: { name: string; mime: string; sizeBytes?: number; sizeLabel: string; isPdf?: boolean } | null = state.pro?.fileAttached || null;
const turnModelBadges = new Map<number, { label: string }>();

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
  stopLiveCamera(false);
  clearTimeout(liveThinkingTimer);
  document.documentElement.dataset.liveActive = 'false';
  if (liveOrb && document.getElementById('live-orb-screen')?.dataset.liveState !== 'error') liveOrb.hide();
  liveMuted = false;
  liveOrb?.setMuted(false);
  backgroundLive = false;
  const wasNative = nativeLiveActive;
  nativeLiveActive = false;
  liveHadConnected = false;
  triedNativeFallback = false;
  const session = liveSession; liveSession = null;
  if (session || wasNative) cancelMobileActions();
  session?.disconnect();
  if (wasNative) liveState('disconnected');
  bridge?.endLive();
  bridge?.stopSpeech();
}

const MENU_ICON = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><line x1="4" y1="8" x2="20" y2="8"/><line x1="4" y1="16" x2="15" y2="16"/></svg>`;
const MEMORY_RING_ICON = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="10" r="3"/><path d="M6.8 18.4c1.2-2.2 3.1-3.4 5.2-3.4s4 1.2 5.2 3.4"/></svg>`;
const STUDIO_ICON = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><polyline points="8 7 3 12 8 17"/><polyline points="16 7 21 12 16 17"/><line x1="14" y1="5" x2="10" y2="19"/></svg>`;
const WIFI_ICON = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M5 12.55a11 11 0 0 1 14.08 0"/><path d="M8.53 16.11a6 6 0 0 1 6.95 0"/><circle cx="12" cy="20" r="1" fill="currentColor"/></svg>`;
const MCP_ICON = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><circle cx="6" cy="12" r="2.5"/><circle cx="18" cy="6" r="2.5"/><circle cx="18" cy="18" r="2.5"/><line x1="8.3" y1="10.9" x2="15.7" y2="7.1"/><line x1="8.3" y1="13.1" x2="15.7" y2="16.9"/></svg>`;
const CAMERA_ICON = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M23 19a2 2 0 0 1-2 2H3a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h4l2-3h6l2 3h4a2 2 0 0 1 2 2z"/><circle cx="12" cy="13" r="4"/></svg>`;
const ATTACH_ICON = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M21.44 11.05l-9.19 9.19a6 6 0 0 1-8.49-8.49l9.19-9.19a4 4 0 0 1 5.66 5.66l-9.2 9.19a2 2 0 0 1-2.83-2.83l8.49-8.48"/></svg>`;
const SEND_ICON = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><line x1="12" y1="19" x2="12" y2="5"/><polyline points="5 12 12 5 19 12"/></svg>`;
const STOP_ICON = `<svg viewBox="0 0 24 24" fill="currentColor"><rect x="6" y="6" width="12" height="12" rx="2.5"/></svg>`;
const CHAT_ICON = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"/></svg>`;
const CHEVRON_ICON = `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><polyline points="6 9 12 15 18 9"/></svg>`;


const SETTINGS_ROW_ICONS: Record<string, string> = {
  connection: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M10 13a5 5 0 0 0 7.54.54l3-3a5 5 0 0 0-7.07-7.07l-1.72 1.71"/><path d="M14 11a5 5 0 0 0-7.54-.54l-3 3a5 5 0 0 0 7.07 7.07l1.71-1.71"/></svg>',
  voice: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M12 2v20M8 6v12M16 6v12M4 9v6M20 9v6"/></svg>',
  appearance: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="9"/><path d="M12 3a9 9 0 0 1 0 18z" fill="currentColor" stroke="none"/></svg>',
  memory: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M12 3l1.9 4.6L18.5 9.5l-4.6 1.9L12 16l-1.9-4.6L5.5 9.5l4.6-1.9L12 3z"/></svg>',
  permissions: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M12 22s8-3.6 8-10V5l-8-3-8 3v7c0 6.4 8 10 8 10z"/></svg>',
  conversation: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"/></svg>',
  pro: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M13 2L4.5 13.5H11L9.5 22 19 10h-6.5L13 2z"/></svg>',
  advanced: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"><path d="M4 7h10M18 7h2M4 17h4M12 17h8"/><circle cx="16" cy="7" r="2.2"/><circle cx="10" cy="17" r="2.2"/></svg>',
  about: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"><circle cx="12" cy="12" r="9.2"/><path d="M12 11v5"/><circle cx="12" cy="7.8" r="1" fill="currentColor" stroke="none"/></svg>',
};
const settingsRow = (page: string, label: string, hintId = '') => `
  <button type="button" class="settings-row" data-settings-page="${page}">
    <span class="settings-row-icon" aria-hidden="true">${SETTINGS_ROW_ICONS[page]}</span>
    <span class="settings-row-label">${label}</span>
    ${hintId ? `<span class="settings-row-hint" id="${hintId}"></span>` : ''}
    <span class="settings-row-chevron" aria-hidden="true">›</span>
  </button>`;

const app = document.querySelector('#app')!;
app.innerHTML = `

  <button id="menu-toggle" class="menu-trigger" aria-label="Menu" aria-expanded="false">${MENU_ICON}</button>

  <button id="model-switcher-btn" class="model-switcher-pill" aria-label="Select Gemini model" aria-haspopup="dialog">
    <span id="model-live-dot" class="model-live-dot" aria-hidden="true"></span>
    <span id="model-tag" class="model-slot-tag">GEMINI</span>
    <span id="model-active-name" class="model-active-name">Gemini 2.5 Flash</span>
    <span class="model-chevron" aria-hidden="true">${CHEVRON_ICON}</span>
  </button>

  <div id="drawer-backdrop" class="drawer-backdrop" aria-hidden="true"></div>
  <nav id="nav-drawer" class="nav-drawer" aria-label="Previous chats">
    <div class="drawer-top">
      <span class="drawer-ghost-menu" aria-hidden="true">${MENU_ICON}</span>
      <button id="drawer-close" class="drawer-close" aria-label="Close menu">${ICONS.close}</button>
    </div>
    <button type="button" id="drawer-new-chat" class="drawer-new-chat">
      <span class="drawer-new-chat-plus" aria-hidden="true">+</span><span>New chat</span>
    </button>
    <div class="drawer-chats-label">Previous chats</div>
    <div id="drawer-chat-list" class="drawer-chat-list" role="list"></div>
    <div class="drawer-bottom">
      <button type="button" id="drawer-my-info" class="drawer-my-info" aria-label="My Info">
        <span id="my-info-avatar" class="my-info-avatar" aria-hidden="true">?</span>
        <span class="my-info-text"><strong id="my-info-name">My Info</strong><small id="my-info-sub">Name, Gmail, date of birth…</small></span>
      </button>
      <button type="button" id="settings" class="drawer-settings-btn" aria-label="Settings">
        ${ICONS.settings}<span>Settings</span>
      </button>
    </div>
  </nav>

  <dialog id="profile-dialog" class="profile-dialog" aria-label="My Info">
    <form method="dialog" class="dialog-heading"><h2>My Info</h2><button aria-label="Close My Info" value="close">${ICONS.close}</button></form>
    <p class="muted">Saved only on this phone. Jarvis does not send this anywhere.</p>
    <label>Full name<input id="profile-name" type="text" autocomplete="name" placeholder="Your name"></label>
    <label>Gmail / Email<input id="profile-email" type="email" autocomplete="email" placeholder="you@gmail.com"></label>
    <label>Date of birth<input id="profile-dob" type="date"></label>
    <label>Phone<input id="profile-phone" type="tel" autocomplete="tel" placeholder="+91 …"></label>
    <label>Address<input id="profile-address" type="text" autocomplete="street-address" placeholder="Home address"></label>
    <label>Other info<textarea id="profile-notes" rows="3" placeholder="Anything else you want to keep here"></textarea></label>
    <div class="button-row"><button type="button" id="profile-save" class="primary">Save My Info</button></div>
  </dialog>

  <aside id="live-code-bar" class="live-code-bar" hidden role="status" aria-live="polite">
    <span class="live-pulse-dot active" aria-hidden="true"></span>
    <span id="live-code-bar-text" class="live-code-bar-text">Live Coding…</span>
    <button type="button" id="live-code-bar-open" class="live-code-bar-btn primary">Open Code</button>
    <button type="button" id="live-code-bar-stop" class="live-code-bar-btn danger" aria-label="Stop live coding">Stop</button>
  </aside>

  <!-- One continuous particle-orb stage: home idle -> Live, same screen. -->
  <section id="live-orb-screen" aria-label="Jarvis voice stage"></section>

  <section id="chat-sheet" class="chat-sheet" aria-label="Live AI conversation" aria-hidden="true">
    <header class="chat-sheet-head">
      <div class="chat-sheet-title-wrap">
        <span id="chat-sheet-dot" class="model-live-dot" aria-hidden="true"></span>
        <span id="chat-sheet-model" class="chat-sheet-model">Gemini 2.5 Flash</span>
      </div>
      <div class="chat-sheet-actions">
        <button type="button" id="chat-clear-btn" class="chat-head-btn" aria-label="Clear chat history">Clear</button>
        <button type="button" id="chat-minimize-btn" class="chat-head-btn" aria-label="Minimize chat to voice orb">${CHEVRON_ICON}</button>
      </div>
    </header>
    <div id="chat-messages" class="chat-messages" role="log" aria-live="polite"></div>
  </section>

  <footer id="composer-dock" class="composer-dock" aria-label="Type a message or attach camera and files">
    <div id="composer-attachments" class="composer-attachments" hidden></div>
    <div id="composer-sheet" class="composer-sheet" hidden>
      <button type="button" id="composer-camera" class="composer-sheet-item">${CAMERA_ICON}<span>Camera</span></button>
      <button type="button" id="composer-attach" class="composer-sheet-item">${ATTACH_ICON}<span>Attach file or photo</span></button>
      <button type="button" id="composer-studio" class="composer-sheet-item">${STUDIO_ICON}<span>Coding Studio</span></button>
    </div>
    <div id="composer-bar" class="composer-bar">
      <button type="button" id="composer-plus" class="composer-icon-btn composer-plus-btn" aria-label="More actions" aria-expanded="false"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"><line x1="12" y1="5" x2="12" y2="19"/><line x1="5" y1="12" x2="19" y2="12"/></svg></button>
      <textarea id="chat-input" class="composer-input" rows="1" maxlength="6000" placeholder="Type to Jarvis…" aria-label="Type your message to AI"></textarea>
      <span id="composer-count" class="composer-count" hidden></span>
      <button type="button" id="composer-expand" class="composer-icon-btn composer-expand-btn" aria-label="Expand to write" hidden><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polyline points="15 3 21 3 21 9"/><polyline points="9 21 3 21 3 15"/><line x1="21" y1="3" x2="14" y2="10"/><line x1="3" y1="21" x2="10" y2="14"/></svg></button>
      <button type="button" id="composer-mic" class="composer-icon-btn composer-mic-btn" aria-label="Talk to Jarvis"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M12 1a3 3 0 0 0-3 3v8a3 3 0 0 0 6 0V4a3 3 0 0 0-3-3z"/><path d="M19 10v2a7 7 0 0 1-14 0v-2"/><line x1="12" y1="19" x2="12" y2="23"/><line x1="8" y1="23" x2="16" y2="23"/></svg></button>
      <button type="button" id="composer-send" class="composer-send-btn" aria-label="Send message">${SEND_ICON}</button>
    </div>
  </footer>
  <div id="composer-write-overlay" class="composer-write-overlay" hidden>
    <div class="composer-write-head">
      <strong id="composer-write-title">Write to Jarvis</strong>
      <button type="button" id="composer-write-done" class="primary">Done</button>
    </div>
    <textarea id="composer-write-input" class="composer-write-input" maxlength="6000" aria-label="Write a long message to Jarvis"></textarea>
  </div>

  <div id="notice" class="toast" role="status" aria-live="polite"></div>

  <dialog id="model-picker-dialog" aria-label="Select Gemini model">
    <div class="sheet-handle" aria-hidden="true"></div>
    <form method="dialog" class="dialog-heading">
      <h2>Gemini Model</h2>
      <button aria-label="Close model picker" value="close">${ICONS.close}</button>
    </form>
    <p class="muted">Jarvis runs on your own <strong>Gemini API key</strong>. Choose a Gemini model here.</p>

    <section class="slot-card slot-active" id="gemini-card">
      <div class="slot-card-head">
        <div>
          <div class="slot-card-kicker">GOOGLE GEMINI</div>
          <h3 class="slot-card-title">✦ Google Gemini</h3>
        </div>
        <div class="slot-card-right">
          <span id="gemini-status" class="pill">Key Needed</span>
          <button type="button" id="gemini-refresh" class="slot-sync-btn" aria-label="Sync Gemini models from your API key">↻ Sync</button>
        </div>
      </div>
      <div id="gemini-model-list" class="slot-model-list"></div>
    </section>
  </dialog>

  <aside id="proactive-card" class="proactive-card" role="status" aria-live="polite">
    <div class="proactive-head">
      <span id="proactive-title" class="proactive-title">Proactive Jarvis</span>
    </div>
    <div id="proactive-msg" class="proactive-msg"></div>
    <div class="proactive-actions">
      <button type="button" id="proactive-dismiss">Dismiss</button>
      <button type="button" id="proactive-cta" class="primary">Open</button>
    </div>
  </aside>

  <dialog id="settings-panel" class="settings-page-dialog" aria-label="Settings">
    <header class="settings-header">
      <button type="button" id="settings-back" class="settings-header-btn" aria-label="Back">${MENU_ICON}</button>
      <h2 id="settings-title" class="settings-title">Settings</h2>
      <button type="button" id="settings-info" class="settings-header-btn" aria-label="About Jarvis">${SETTINGS_ROW_ICONS.about}</button>
    </header>

    <div id="settings-list-view" class="settings-scroll">
      <div class="settings-account-card">
        <span class="settings-avatar" aria-hidden="true"></span>
        <span class="settings-account-text">
          <strong>VJ Voice</strong>
          <small id="settings-account-sub">Gemini</small>
        </span>
        <span id="settings-version-pill" class="settings-free-pill">v2.5.0</span>
      </div>
      <div class="settings-pro-card">
        <strong>Want more Jarvis?</strong>
        <p>Autopilot, Proactive Brain, Super-Memory Vault and daily briefing.</p>
        <button type="button" id="settings-pro-open" class="settings-pro-btn">Jarvis Pro</button>
      </div>
      <nav class="settings-group" aria-label="Settings groups">
        ${settingsRow('connection', 'Connection', 'settings-connection-hint')}
        ${settingsRow('voice', 'Voice and sound', 'settings-voice-hint')}
        ${settingsRow('appearance', 'Appearance')}
        ${settingsRow('memory', 'Memory', 'settings-memory-hint')}
      </nav>
      <nav class="settings-group" aria-label="More settings">
        ${settingsRow('permissions', 'Permissions')}
        ${settingsRow('conversation', 'Conversation &amp; device')}
        ${settingsRow('pro', 'Jarvis Pro')}
        ${settingsRow('advanced', 'Advanced')}
        ${settingsRow('about', 'About')}
      </nav>
    </div>

    <section class="settings-subpage settings-scroll" data-settings-subpage="connection" hidden>
      <p class="muted">Jarvis runs only on your own <strong>Gemini API key</strong> (free from Google AI Studio). Your key stays hardware-encrypted on your phone.</p>
      <label>Gemini API Key<input id="key" type="password" autocomplete="off" placeholder="AIza… / AQ.… (leave blank to keep saved)"></label>
      <p id="key-state" class="muted"></p>
      <div class="key-guide-box">
        <div class="key-guide-title">Where do I get a free Gemini API key?</div>
        <p class="muted" style="margin:0">Get a free key from Google AI Studio and paste it above:</p>
        <div class="key-guide-grid">
          <button type="button" class="key-portal-btn" data-portal-url="https://aistudio.google.com/apikey"><strong>✦ Google AI Studio (Gemini)</strong><small>Free Gemini Flash / Pro ও Live Voice Key</small></button>
        </div>
      </div>
      <label>Gemini model (auto-detected)<input id="model" autocomplete="off" placeholder="Leave blank to auto-detect from your Gemini key"></label>
      <label>Live voice model (Gemini Live)<input id="live-model" autocomplete="off" placeholder="gemini-3.1-flash-live-preview"></label>
      <div class="button-row"><button id="save" class="primary">Save settings</button><button id="check-connection">Check key &amp; model</button></div>
      <p id="settings-status" class="muted" role="status" aria-live="polite"></p>
    </section>

    <section class="settings-subpage settings-scroll" data-settings-subpage="voice" hidden>
      <div class="volume-head">
        <span>Speaking volume</span>
        <span><span id="volume-badge" class="pill">165%</span> <span id="volume-status" class="muted">Loud &amp; clear</span></span>
      </div>
      <div class="volume-row">
        <button type="button" id="volume-down" class="volume-step" aria-label="Decrease voice volume">−</button>
        <input id="voice-volume" class="volume-slider" type="range" min="0" max="250" step="5" value="140" aria-label="Voice volume">
        <button type="button" id="volume-up" class="volume-step" aria-label="Increase voice volume">+</button>
      </div>
      <p class="muted">Adjust how loudly Jarvis speaks (up to 250% boost with clean sound limiter).</p>
      <label>Language<select id="language"><option value="en-IN">English (India)</option><option value="en-US">English (US)</option><option value="bn-IN">Bengali · বাংলা</option><option value="hi-IN">Hindi · हिन्दी</option><option value="ta-IN">Tamil · தமிழ்</option><option value="te-IN">Telugu · తెలుగు</option><option value="mr-IN">Marathi · मराठी</option><option value="gu-IN">Gujarati · ગુજરાતી</option><option value="kn-IN">Kannada · ಕನ್ನಡ</option><option value="ml-IN">Malayalam · മലയാളം</option><option value="pa-IN">Punjabi · ਪੰਜਾਬੀ</option><option value="or-IN">Odia · ଓଡ଼ିଆ</option><option value="as-IN">Assamese · অসমীয়া</option><option value="ur-IN">Urdu · اردو</option><option value="es-ES">Spanish · Español</option><option value="fr-FR">French · Français</option><option value="de-DE">German · Deutsch</option><option value="ar-SA">Arabic · العربية</option><option value="pt-BR">Portuguese · Português</option><option value="ru-RU">Russian · Русский</option><option value="ja-JP">Japanese · 日本語</option><option value="ko-KR">Korean · 한국어</option><option value="zh-CN">Chinese · 中文</option><option value="it-IT">Italian · Italiano</option><option value="nl-NL">Dutch · Nederlands</option><option value="tr-TR">Turkish · Türkçe</option><option value="id-ID">Indonesian · Bahasa Indonesia</option><option value="vi-VN">Vietnamese · Tiếng Việt</option><option value="th-TH">Thai · ไทย</option></select></label>
      <label class="check"><input id="spoken" type="checkbox"> Read replies aloud with Android voice</label>
      <div class="button-row"><button id="save-voice" class="primary">Save settings</button></div>
    </section>

    <section class="settings-subpage settings-scroll" data-settings-subpage="appearance" hidden>
      <label>Theme<select id="theme"><option value="dark">Dark (Liquid Glass)</option><option value="light">Warm Leather Glass</option><option value="system">System</option></select></label>
      <label>Text size<select id="text-size"><option value="85">Small</option><option value="100">Default</option><option value="115">Large</option><option value="130">Extra large</option><option value="140">Largest</option></select></label>
      <label>Graphics<select id="quality">
        <option value="low">Smooth · battery saver</option>
        <option value="balanced">Balanced</option>
        <option value="high">Ultra smooth</option>
      </select></label>
      <div class="button-row"><button id="save-appearance" class="primary">Save settings</button></div>
    </section>

    <section class="settings-subpage settings-scroll" data-settings-subpage="memory" hidden>
      <p class="muted">Stored privately on this device. <span id="memory-count" class="pill">0</span></p>
      <div class="memory-add"><input id="memory-input" maxlength="240" placeholder="e.g. I prefer replies in Bengali"><button id="memory-add">Remember</button></div>
      <ul id="memory-list" class="memory-list"></ul>
      <button id="memory-clear" class="danger">Forget everything</button>
    </section>

    <section class="settings-subpage settings-scroll" data-settings-subpage="permissions" hidden>
      <p class="muted">Grant permissions for calling, messaging, Play Store installs, and floating voice controls.</p>
      <ul id="permission-list" class="permission-list"></ul>
    </section>

    <section class="settings-subpage settings-scroll" data-settings-subpage="conversation" hidden>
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
    </section>

    <section class="settings-subpage settings-scroll" data-settings-subpage="pro" hidden>
      <p class="muted">Autopilot, Interactive Canvas, Proactive Brain, Super-Memory Vault, Busy Mode, reminders, notes, weather &amp; daily briefing.</p>
      <label class="check"><input id="proactive-toggle" type="checkbox" checked> Proactive Brain (smart battery, audio &amp; urgent alerts)</label>
      <p class="muted" id="pro-status"></p>
      <div class="button-row"><button id="pro-settings" class="primary">Open Jarvis Pro settings</button></div>
    </section>

    <section class="settings-subpage settings-scroll" data-settings-subpage="advanced" hidden>
      <div class="button-row">
        <button type="button" id="memory-button">Memory &amp; Vault</button>
        <button type="button" id="studio-button">Studio</button>
      </div>
      <div class="button-row">
        <button type="button" id="wifi-button">Wi-Fi Vault</button>
        <button type="button" id="mcp-button">MCP Tools</button>
      </div>
      <label class="check"><input id="reduce-motion" type="checkbox"> Reduce motion and animation</label>
      <p class="muted" id="diagnostics"></p>
    </section>

    <section class="settings-subpage settings-scroll" data-settings-subpage="about" hidden>
      <div class="settings-account-card">
        <span class="settings-avatar" aria-hidden="true"></span>
        <span class="settings-account-text">
          <strong>VJ Voice</strong>
          <small id="about">VJ for Android</small>
        </span>
      </div>
      <p class="muted" id="about-display"></p>
    </section>
  </dialog>

  <dialog id="memory-dialog" aria-label="Memory & Knowledge Vault">
    <div class="sheet-handle" aria-hidden="true"></div>
    <form method="dialog" class="dialog-heading"><h2>Memory &amp; Vault</h2><button aria-label="Close memory" value="close">${ICONS.close}</button></form>
    <div id="vault-tabs" class="vault-tabs" role="tablist" aria-label="Memory categories">
      <button type="button" class="vault-tab active" data-cat="all">All</button>
      <button type="button" class="vault-tab" data-cat="finance">Finance</button>
      <button type="button" class="vault-tab" data-cat="study">Study</button>
      <button type="button" class="vault-tab" data-cat="people">People</button>
      <button type="button" class="vault-tab" data-cat="promises">Promises</button>
      <button type="button" class="vault-tab" data-cat="facts">Quick Facts</button>
    </div>
    <div id="vault-summary" class="vault-summary" hidden></div>
    <div class="memory-add"><input id="semantic-search-input" type="search" maxlength="160" placeholder="🔍 Semantic Vector Search (find memories by meaning…)"><button type="button" id="semantic-search-btn">Search</button></div>
    <ul id="semantic-results" class="memory-list" hidden></ul>
    <div class="memory-add"><input id="memory-input-2" maxlength="240" placeholder="Add a fact, expense, study chapter or promise"><button id="memory-add-2">Save</button></div>
    <ul id="memory-list-2" class="memory-list"></ul>
    <p id="memory-status" class="muted" role="status"></p>
  </dialog>

  <dialog id="studio-dialog" aria-label="Jarvis Coding and Math Studio">
    <div class="sheet-handle" aria-hidden="true"></div>
    <form method="dialog" class="dialog-heading"><h2>Jarvis Pro Studio</h2><button aria-label="Close studio" value="close">${ICONS.close}</button></form>
    <p class="muted">60 FPS High-Graphics 3D Games, Real .GLB PBR Studio, Rapier Physics, Tone.js Music, Pyodide Python, Diagrams, KaTeX &amp; 3D Maps.</p>
    <div class="studio-quick-grid">
      <button type="button" id="studio-open-real3d" class="studio-quick-btn" style="grid-column:span 2"><strong>💎 Ultra 60–120Hz 3D Showroom · AR &amp; Video</strong><small>Urus (4 Doors, Bonnet V8, Backdoor) · Eiffel Tower · Sketchfab · Meshy/Tripo/Rodin · Babylon WebGPU · AR Vision · 60fps Rec</small></button>
      <button type="button" id="studio-open-earth3d" class="studio-quick-btn" style="grid-column:span 2"><strong>🌍 3D Earth &amp; Landmark Drone Flight</strong><small>60–120Hz Flyover · Paris Eiffel, Kolkata Howrah, Taj Mahal, NYC, Giza &amp; Day/Sunset/Night</small></button>
      <button type="button" id="studio-open-molecule" class="studio-quick-btn"><strong>🧬 3D Molecule Lab</strong><small>Live PubChem 3D &amp; DNA</small></button>
      <button type="button" id="studio-open-fluid" class="studio-quick-btn"><strong>🌊 Fluid &amp; Circuit</strong><small>GPU Fluid + Live Ohm Lab</small></button>
      <button type="button" id="studio-open-architect" class="studio-quick-btn" style="grid-column:span 2"><strong>🧠 Principal Architect Studio</strong><small>7-Branch Engineering Mind Map · Blueprint Builder, Live Auditor &amp; 1-Tap AI Build</small></button>
      <button type="button" id="studio-open-inspector3d" class="studio-quick-btn" style="grid-column:span 2"><strong>🏎️ Pro 360° 3D Inspection Studio</strong><small>PBR Hypercar · Exploded View, Slicer, GLB Loader &amp; HD PNG</small></button>
      <button type="button" id="studio-open-car3d" class="studio-quick-btn" style="grid-column:span 2"><strong>🏁 3D Car Racing · Turbo Apex</strong><small>60 FPS · 4-Wheel Highway Racer, Traffic, Coins &amp; Nitro</small></button>
      <button type="button" id="studio-open-jet3d" class="studio-quick-btn"><strong>✈️ 3D Fighter Jet</strong><small>60 FPS · Sky, Ocean &amp; Bloom</small></button>
      <button type="button" id="studio-open-hero3d" class="studio-quick-btn"><strong>🏃 3D Hero World</strong><small>60 FPS · Animated Platformer</small></button>
      <button type="button" id="studio-open-3d" class="studio-quick-btn"><strong>🧊 Rapier 3D Physics</strong><small>Three.js + Orbit + WASM</small></button>
      <button type="button" id="studio-open-tone" class="studio-quick-btn"><strong>🎵 Tone.js Synth</strong><small>Offline beats &amp; piano</small></button>
      <button type="button" id="studio-open-python" class="studio-quick-btn"><strong>🐍 Python Lab</strong><small>Live Pyodide Python 3</small></button>
      <button type="button" id="studio-open-diagram" class="studio-quick-btn"><strong>🗺️ Mermaid Diagrams</strong><small>Flowcharts &amp; mind-maps</small></button>
      <button type="button" id="studio-open-math" class="studio-quick-btn"><strong>∑ KaTeX Math</strong><small>Print-quality LaTeX</small></button>
      <button type="button" id="studio-open-map" class="studio-quick-btn"><strong>🗺️ 3D Vector Map</strong><small>MapLibre Native 3D</small></button>
      <button type="button" id="studio-open-graph" class="studio-quick-btn"><strong>📈 Math Grapher</strong><small>Plot, pan &amp; slope f'(x)</small></button>
      <button type="button" id="studio-open-web" class="studio-quick-btn"><strong>🌐 Web Sandbox</strong><small>Live HTML/CSS/JS editor</small></button>
    </div>
    <div class="studio-section-title">Saved Projects <span id="studio-total-pill" class="pill">0</span></div>
    <ul id="studio-project-list" class="studio-project-list"></ul>
  </dialog>

  <dialog id="mcp-dialog" aria-label="Model Context Protocol Servers">
    <div class="sheet-handle" aria-hidden="true"></div>
    <form method="dialog" class="dialog-heading"><h2>MCP Tool Servers</h2><button aria-label="Close MCP servers" value="close">${ICONS.close}</button></form>
    <p class="muted">Connect public HTTPS Model Context Protocol (MCP) servers. Tokens are hardware-encrypted on this phone and private/local IPs are blocked.</p>
    <div class="button-row" style="margin-bottom:10px">
      <button type="button" id="mcp-preset-github" class="primary">🐙 1-Tap GitHub Official MCP</button>
      <button type="button" id="mcp-preset-blender">🎨 Blender MCP Preset</button>
    </div>
    <div class="wifi-form">
      <label>Server Name<input id="mcp-name" maxlength="60" autocomplete="off" placeholder="e.g. GitHub MCP or Weather MCP"></label>
      <label>HTTPS Endpoint URL<input id="mcp-url" type="url" maxlength="320" autocomplete="off" placeholder="https://example.com/mcp"></label>
      <label>Bearer Token (optional)<input id="mcp-token" type="password" maxlength="512" autocomplete="off" placeholder="Encrypted via Android Keystore"></label>
      <div class="button-row">
        <button type="button" id="mcp-save-btn" class="primary">Save MCP Server</button>
      </div>
    </div>
    <p id="mcp-status" class="muted" role="status" aria-live="polite"></p>
    <div class="studio-section-title">Connected Servers <span id="mcp-total-pill" class="pill">0</span></div>
    <ul id="mcp-list" class="wifi-list"></ul>
    <div id="mcp-tools-panel" class="mcp-tools-panel" hidden>
      <div class="studio-section-title" id="mcp-tools-heading">Discovered Tools</div>
      <div id="mcp-tools-list" class="mcp-tools-list"></div>
    </div>
  </dialog>

  <dialog id="wifi-dialog" aria-label="Encrypted Wi-Fi Vault">
    <div class="sheet-handle" aria-hidden="true"></div>
    <form method="dialog" class="dialog-heading"><h2>Wi-Fi Vault</h2><button aria-label="Close Wi-Fi Vault" value="close">${ICONS.close}</button></form>
    <div class="wifi-help-card">
      <p class="muted"><strong>Forgot your current Wi-Fi password?</strong> Android blocks apps from reading old system passwords directly. If your phone is connected right now, open Wi-Fi Settings → tap your network → tap <strong>Share (QR)</strong> to view it once, then save it here for 1-tap reconnect.</p>
      <button type="button" id="wifi-open-settings" class="wifi-settings-btn">Open Phone Wi-Fi Settings</button>
    </div>
    <div class="wifi-form">
      <label>Wi-Fi Name (SSID)<input id="wifi-ssid" maxlength="32" autocomplete="off" placeholder="e.g. Airtel_Home_5G"></label>
      <label>Wi-Fi Password
        <div class="wifi-pass-row">
          <input id="wifi-pass" type="password" maxlength="63" autocomplete="off" placeholder="8–63 characters (leave blank for Open Wi-Fi)">
          <button type="button" id="wifi-pass-toggle" class="wifi-toggle-btn" aria-label="Show or hide typed password">Show</button>
        </div>
      </label>
      <div class="wifi-meta-row">
        <label>Security<select id="wifi-sec">
          <option value="WPA2">WPA2 / WPA</option>
          <option value="WPA3">WPA3 (SAE)</option>
          <option value="OPEN">Open (No password)</option>
        </select></label>
        <label>Label (optional)<input id="wifi-label" maxlength="40" autocomplete="off" placeholder="Home, Office"></label>
      </div>
      <label>Or paste Android Share QR text<input id="wifi-qr" maxlength="260" autocomplete="off" placeholder="WIFI:T:WPA;S:MyWifi;P:MyPassword;;"></label>
      <div class="button-row">
        <button type="button" id="wifi-save-btn" class="primary">Save to Encrypted Vault</button>
      </div>
    </div>
    <p id="wifi-status" class="muted" role="status" aria-live="polite"></p>
    <div class="studio-section-title">Saved Wi-Fi Networks <span id="wifi-total-pill" class="pill">0</span></div>
    <ul id="wifi-list" class="wifi-list"></ul>
  </dialog>

  <dialog id="canvas-dialog" aria-label="Jarvis Interactive Canvas">
    <div class="sheet-handle" aria-hidden="true"></div>
    <form method="dialog" class="dialog-heading">
      <div class="canvas-head-left">
        <h2 id="canvas-title">Jarvis Canvas</h2>
        <span id="canvas-badge" class="pill">LAB</span>
      </div>
      <button aria-label="Close canvas" value="close">${ICONS.close}</button>
    </form>
    <div id="canvas-toolbar" class="canvas-toolbar"></div>
    <div id="canvas-body" class="canvas-body"></div>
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
  // The particle orb IS the home stage; text-chat activity mirrors on it
  // unless a Live session owns the state machine.
  if (liveSession || nativeLiveActive) {
    if (next === 'thinking') liveOrb?.setState('thinking');
    return;
  }
  if (!liveOrb) return;
  if (document.getElementById('live-orb-screen')?.dataset.liveState === 'error') return;
  liveOrb.setAnalysers(null, null);
  liveOrb.show(next === 'idle' ? 'idle' : next);
}

function setDrawerOpen(open: boolean) {
  if (open) { renderDrawerChats(); renderMyInfo(); }
  el('nav-drawer').classList.toggle('open', open);
  el('drawer-backdrop').classList.toggle('open', open);
  el('menu-toggle').setAttribute('aria-expanded', String(open));
}


// ---- Previous chats (ChatGPT/Gemini-style drawer) + My Info ----
const PROFILE_KEY = 'jarvis-profile-info';
function chatListData(): { activeId: string; chats: ChatSummary[] } {
  try {
    if (bridge?.listChats) return JSON.parse(bridge.listChats());
  } catch { /* fall through to preview */ }
  const firstUser = (state.history || []).find(t => t.role === 'user');
  return {
    activeId: 'preview',
    chats: state.history?.length
      ? [{ id: 'preview', title: (firstUser?.text || 'Chat').slice(0, 48), updatedAt: Date.now(), count: state.history.length }]
      : [],
  };
}
function reloadStateFromBridge() {
  if (bridge) { try { state = JSON.parse(bridge.getState()); } catch { /* keep */ } }
  turnModelBadges.clear();
  renderChatMessages(true);
}
function renderDrawerChats() {
  const list = document.getElementById('drawer-chat-list');
  if (!list) return;
  const { activeId, chats } = chatListData();
  list.replaceChildren();
  if (!chats.length) {
    const empty = document.createElement('div');
    empty.className = 'drawer-chats-empty';
    empty.textContent = 'No previous chats yet. Start talking or typing — it will be saved here.';
    list.appendChild(empty);
    return;
  }
  for (const chat of chats) {
    const row = document.createElement('div');
    row.className = `drawer-chat-row${chat.id === activeId ? ' active' : ''}`;
    row.setAttribute('role', 'listitem');
    const open = document.createElement('button');
    open.type = 'button';
    open.className = 'drawer-chat-open';
    const title = document.createElement('span');
    title.className = 'drawer-chat-title';
    title.textContent = chat.title || 'New chat';
    const date = document.createElement('small');
    date.className = 'drawer-chat-date';
    date.textContent = chat.updatedAt
      ? new Date(chat.updatedAt).toLocaleDateString(undefined, { day: 'numeric', month: 'short' })
      : '';
    open.append(title, date);
    open.onclick = () => {
      vibe(8);
      bridge?.openChat?.(chat.id);
      reloadStateFromBridge();
      setDrawerOpen(false);
      setChatOpen(true);
    };
    const del = document.createElement('button');
    del.type = 'button';
    del.className = 'drawer-chat-delete';
    del.setAttribute('aria-label', `Delete chat: ${chat.title || 'New chat'}`);
    del.textContent = '🗑';
    del.onclick = () => {
      if (!confirm(`Delete this chat?\n“${chat.title || 'New chat'}”`)) return;
      vibe(10);
      bridge?.deleteChat?.(chat.id);
      reloadStateFromBridge();
      renderDrawerChats();
      toast('Chat deleted.', 1600);
    };
    row.append(open, del);
    list.appendChild(row);
  }
}
function profileInfo(): ProfileInfo {
  if (state.profile && Object.keys(state.profile).length) return state.profile;
  try { return JSON.parse(localStorage.getItem(PROFILE_KEY) || '{}'); } catch { return {}; }
}
function renderMyInfo() {
  const info = profileInfo();
  const name = (info.name || '').trim();
  const avatar = document.getElementById('my-info-avatar');
  if (avatar) avatar.textContent = name ? name.charAt(0).toUpperCase() : '?';
  const nameEl = document.getElementById('my-info-name');
  if (nameEl) nameEl.textContent = name || 'My Info';
  const sub = document.getElementById('my-info-sub');
  if (sub) sub.textContent = info.email || 'Name, Gmail, date of birth…';
}
function openProfile() {
  setDrawerOpen(false);
  const info = profileInfo();
  el<HTMLInputElement>('profile-name').value = info.name || '';
  el<HTMLInputElement>('profile-email').value = info.email || '';
  el<HTMLInputElement>('profile-dob').value = info.dob || '';
  el<HTMLInputElement>('profile-phone').value = info.phone || '';
  el<HTMLInputElement>('profile-address').value = info.address || '';
  el<HTMLTextAreaElement>('profile-notes').value = info.notes || '';
  const dlg = el<HTMLDialogElement>('profile-dialog');
  if (!dlg.open) dlg.showModal();
}
function saveProfile() {
  const info: ProfileInfo = {
    name: el<HTMLInputElement>('profile-name').value.trim(),
    email: el<HTMLInputElement>('profile-email').value.trim(),
    dob: el<HTMLInputElement>('profile-dob').value,
    phone: el<HTMLInputElement>('profile-phone').value.trim(),
    address: el<HTMLInputElement>('profile-address').value.trim(),
    notes: el<HTMLTextAreaElement>('profile-notes').value.trim(),
  };
  state.profile = info;
  if (bridge?.saveProfile) bridge.saveProfile(JSON.stringify(info));
  else localStorage.setItem(PROFILE_KEY, JSON.stringify(info));
  renderMyInfo();
  el<HTMLDialogElement>('profile-dialog').close();
  toast('My Info saved on this phone.', 1800);
}
// Voice Live turns land in the active chat session, like typed chats.
let livePendingUser = '';
let livePendingModel = '';
function flushLiveTurn() {
  const user = livePendingUser.trim();
  const model = livePendingModel.trim();
  livePendingUser = '';
  livePendingModel = '';
  if (!bridge?.appendLiveTurn) return;
  if (user) bridge.appendLiveTurn('user', user);
  if (model) bridge.appendLiveTurn('model', model);
  if (user || model) reloadStateFromBridge();
}

function sanitizeKeyInput(raw: string): string {
  let s = (raw || '').replace(/[\u200B-\u200D\uFEFF]/g, '').trim();
  if (!s) return '';
  const eqIdx = s.indexOf('=');
  if (eqIdx > 0) {
    const lhs = s.slice(0, eqIdx).trim();
    if (/^[A-Za-z0-9_.\s-]{2,40}$/.test(lhs) && /(key|token|pat|secret|gemini|api)/i.test(lhs)) {
      s = s.slice(eqIdx + 1).trim();
    }
  }
  if (/^bearer\s+/i.test(s)) {
    s = s.slice(7).trim();
  }
  while (s.length >= 2 && ((s.startsWith('"') && s.endsWith('"')) || (s.startsWith("'") && s.endsWith("'")) || (s.startsWith('`') && s.endsWith('`')))) {
    s = s.slice(1, -1).trim();
  }
  return s.replace(/\s+/g, '');
}

function shortModelLabel(model?: string): string {
  const clean = normalizeGeminiModel(model);
  return clean
    .replace(/^gemini-/i, 'Gemini ')
    .replace(/-preview.*$/i, ' Preview')
    .replace(/-latest$/i, '')
    .replace(/-/g, ' ')
    .replace(/\b([a-z])/g, c => c.toUpperCase());
}

function geminiModelOptions(): string[] {
  const discovered = (state.pro?.geminiModels || []).filter(m => isGeminiModel(m));
  const options = discovered.length > 0 ? [...discovered] : [...DEFAULT_GEMINI_MODELS];
  const current = normalizeGeminiModel(state.model);
  if (!options.includes(current)) options.unshift(current);
  return options;
}

function syncModelFromState() {
  state.model = normalizeGeminiModel(state.model);
  if (!busy) {
    liveModelInfo = {
      model: state.model,
      label: state.pro?.activeModelLabel || shortModelLabel(state.model),
    };
  }
}

function hasGeminiKey(): boolean {
  return state.keyConfigured === true;
}

function selectGeminiModel(model: string) {
  vibe(10);
  const clean = normalizeGeminiModel(model);
  if (!hasGeminiKey() && bridge) {
    el<HTMLDialogElement>('model-picker-dialog').close();
    toast('Add your Gemini API key in Settings.', 3200);
    openSettings();
    return;
  }
  if (bridge?.selectGeminiModel) {
    try {
      const res = JSON.parse(bridge.selectGeminiModel(clean) || '{}');
      state.model = normalizeGeminiModel(String(res.model || clean));
      liveModelInfo = { model: state.model, label: String(res.label || shortModelLabel(state.model)) };
    } catch {
      state.model = clean;
      liveModelInfo = { model: clean, label: shortModelLabel(clean) };
    }
  } else {
    state.model = clean;
    liveModelInfo = { model: clean, label: shortModelLabel(clean) };
  }
  renderModelUI();
  el<HTMLDialogElement>('model-picker-dialog').close();
  toast(`Active model: ${liveModelInfo.label}`, 2200);
}

function renderModelUI() {
  const btn = document.getElementById('model-switcher-btn');
  const dot = document.getElementById('model-live-dot');
  const sheetDot = document.getElementById('chat-sheet-dot');
  const tag = document.getElementById('model-tag');
  const nameEl = document.getElementById('model-active-name');
  const sheetModel = document.getElementById('chat-sheet-model');

  if (btn) btn.dataset.slot = 'gemini';
  if (dot) { dot.dataset.slot = 'gemini'; dot.classList.toggle('pulsing', busy); }
  if (sheetDot) { sheetDot.dataset.slot = 'gemini'; sheetDot.classList.toggle('pulsing', busy); }
  if (tag) tag.textContent = 'GEMINI';
  if (nameEl) nameEl.textContent = liveModelInfo.label;
  if (sheetModel) sheetModel.textContent = `✦ ${liveModelInfo.label}`;

  const status = document.getElementById('gemini-status');
  if (status) status.textContent = hasGeminiKey() ? 'Connected ✓' : 'Add Key';

  const list = document.getElementById('gemini-model-list');
  if (list) {
    list.replaceChildren();
    const current = normalizeGeminiModel(state.model);
    for (const modelId of geminiModelOptions()) {
      const selected = current === modelId;
      const item = document.createElement('button');
      item.type = 'button';
      item.className = `slot-model-btn${selected ? ' active' : ''}`;
      const textWrap = document.createElement('div');
      textWrap.className = 'slot-opt-text';
      const strong = document.createElement('strong');
      strong.textContent = shortModelLabel(modelId);
      const small = document.createElement('small');
      small.textContent = modelId;
      textWrap.append(strong, small);
      const check = document.createElement('span');
      check.className = 'slot-opt-check';
      check.textContent = selected ? '✓' : '';
      item.append(textWrap, check);
      item.onclick = () => selectGeminiModel(modelId);
      list.appendChild(item);
    }
    if (!hasGeminiKey()) {
      const setupBtn = document.createElement('button');
      setupBtn.type = 'button';
      setupBtn.className = 'slot-setup-btn';
      setupBtn.textContent = 'Add your Gemini API key in Settings →';
      setupBtn.onclick = () => { el<HTMLDialogElement>('model-picker-dialog').close(); openSettings(); };
      list.appendChild(setupBtn);
    }
  }
}

function openModelPicker() {
  vibe(8);
  syncModelFromState();
  renderModelUI();
  const dlg = el<HTMLDialogElement>('model-picker-dialog');
  if (!dlg.open) dlg.showModal();
}

function setChatOpen(open: boolean) {
  chatOpen = open;
  const sheet = el('chat-sheet');
  sheet.classList.toggle('open', open);
  sheet.setAttribute('aria-hidden', String(!open));
  liveOrb?.setPaused(open);
  if (open) {
    renderChatMessages(true);
  }
}

function renderAttachments() {
  const tray = document.getElementById('composer-attachments');
  if (!tray) return;
  tray.replaceChildren();
  const hasImg = stagedImageFlag || !!stagedImageThumb;
  const hasFile = !!stagedFile;
  if (!hasImg && !hasFile) {
    tray.hidden = true;
    return;
  }
  tray.hidden = false;
  if (hasImg) {
    const chip = document.createElement('div');
    chip.className = 'attach-chip';
    if (stagedImageThumb) {
      const img = document.createElement('img');
      img.className = 'attach-thumb';
      img.src = stagedImageThumb;
      img.alt = 'Attached photo preview';
      chip.appendChild(img);
    } else {
      const icon = document.createElement('span');
      icon.className = 'attach-file-icon';
      icon.textContent = '📷';
      chip.appendChild(icon);
    }
    const lbl = document.createElement('span');
    lbl.className = 'attach-chip-label';
    lbl.textContent = 'Photo attached';
    const rem = document.createElement('button');
    rem.type = 'button';
    rem.className = 'attach-chip-remove';
    rem.setAttribute('aria-label', 'Remove attached photo');
    rem.textContent = '×';
    rem.onclick = () => {
      stagedImageThumb = null;
      stagedImageFlag = false;
      bridge?.clearImage?.();
      renderAttachments();
    };
    chip.append(lbl, rem);
    tray.appendChild(chip);
  }
  if (stagedFile) {
    const chip = document.createElement('div');
    chip.className = 'attach-chip';
    const icon = document.createElement('span');
    icon.className = 'attach-file-icon';
    icon.textContent = stagedFile.isPdf ? '📕' : '📄';
    const lbl = document.createElement('span');
    lbl.className = 'attach-chip-label';
    lbl.textContent = `${stagedFile.name} · ${stagedFile.sizeLabel}`;
    const rem = document.createElement('button');
    rem.type = 'button';
    rem.className = 'attach-chip-remove';
    rem.setAttribute('aria-label', 'Remove attached file');
    rem.textContent = '×';
    rem.onclick = () => {
      stagedFile = null;
      bridge?.clearFile?.();
      renderAttachments();
    };
    chip.append(icon, lbl, rem);
    tray.appendChild(chip);
  }
}

function renderChatMessages(scrollToBottom = false) {
  const feed = document.getElementById('chat-messages');
  if (!feed) return;
  feed.replaceChildren();
  const history = state.history || [];
  const startIdx = Math.max(0, history.length - 40);

  if (!history.length && !busy) {
    const empty = document.createElement('div');
    empty.className = 'chat-empty';
    empty.innerHTML = '<strong>Type, snap a photo, or attach any file</strong><small>Powered by your Gemini API key — pick a Gemini model from the top bar anytime.</small>';
    feed.appendChild(empty);
    return;
  }

  for (let i = startIdx; i < history.length; i++) {
    const turn = history[i];
    const isUser = turn.role === 'user';
    const bubble = document.createElement('div');
    bubble.className = `chat-bubble ${isUser ? 'user' : 'model'}`;
    if (!isUser) {
      const badgeMeta = turnModelBadges.get(i);
      if (badgeMeta) {
        const badge = document.createElement('div');
        badge.className = 'chat-model-badge slot-gemini';
        badge.textContent = `✦ ${badgeMeta.label}`;
        bubble.appendChild(badge);
      }
    }
    const text = document.createElement('div');
    text.className = 'chat-bubble-text';
    text.textContent = turn.text || '';
    bubble.appendChild(text);

    if (!isUser && turn.text) {
      const actions = document.createElement('div');
      actions.className = 'chat-bubble-actions';
      const copyBtn = document.createElement('button');
      copyBtn.type = 'button';
      copyBtn.className = 'chat-mini-action';
      copyBtn.textContent = 'Copy';
      copyBtn.onclick = () => { bridge?.copyText(turn.text); toast('Reply copied.', 1600); };
      const speakBtn = document.createElement('button');
      speakBtn.type = 'button';
      speakBtn.className = 'chat-mini-action';
      speakBtn.textContent = 'Speak';
      speakBtn.onclick = () => { bridge?.speak(turn.text); };
      actions.append(copyBtn, speakBtn);
      bubble.appendChild(actions);
    }
    feed.appendChild(bubble);
  }

  if (busy) {
    if (streamingUserPrompt) {
      const lastHist = history[history.length - 1];
      if (!lastHist || lastHist.role !== 'user' || lastHist.text !== streamingUserPrompt) {
        const uBubble = document.createElement('div');
        uBubble.className = 'chat-bubble user';
        const uText = document.createElement('div');
        uText.className = 'chat-bubble-text';
        uText.textContent = streamingUserPrompt;
        uBubble.appendChild(uText);
        feed.appendChild(uBubble);
      }
    }
    const mBubble = document.createElement('div');
    mBubble.className = 'chat-bubble model streaming';
    const activeBadge = document.createElement('div');
    const labelNow = streamingModelLabel || liveModelInfo.label;
    activeBadge.className = 'chat-model-badge slot-gemini';
    activeBadge.textContent = `✦ ${labelNow} · live`;
    const mText = document.createElement('div');
    mText.className = 'chat-bubble-text';
    mText.textContent = streamingText || 'Thinking…';
    mBubble.append(activeBadge, mText);
    feed.appendChild(mBubble);
  }

  if (scrollToBottom) {
    feed.scrollTop = feed.scrollHeight;
  }
}

function updateComposerButton() {
  const sendBtn = document.getElementById('composer-send') as HTMLButtonElement | null;
  if (!sendBtn) return;
  sendBtn.innerHTML = busy ? STOP_ICON : SEND_ICON;
  sendBtn.classList.toggle('stopping', busy);
  sendBtn.setAttribute('aria-label', busy ? 'Stop response' : 'Send message');
}

const COMPOSER_DRAFT_KEY = 'jarvis.composer.draft';

function autoResizeComposer() {
  const input = document.getElementById('chat-input') as HTMLTextAreaElement | null;
  if (!input) return;
  const maxH = Math.round(window.innerHeight * 0.4);
  input.style.height = 'auto';
  input.style.height = `${Math.min(maxH, Math.max(44, input.scrollHeight))}px`;
  const len = input.value.length;
  const count = document.getElementById('composer-count');
  if (count) {
    count.hidden = len < 4800;
    count.textContent = `${len}/6000`;
  }
  const expand = document.getElementById('composer-expand');
  if (expand) expand.hidden = len < 160 && input.scrollHeight <= 96;
  const mic = document.getElementById('composer-mic');
  if (mic) mic.hidden = len > 0;
  try {
    if (input.value) localStorage.setItem(COMPOSER_DRAFT_KEY, input.value);
    else localStorage.removeItem(COMPOSER_DRAFT_KEY);
  } catch { /* storage unavailable */ }
}

/** Open the Real 3D studio searching for a real model — never code. */
function openReal3DModel(query: string) {
  const html = buildReal3DStudioHtml(query);
  const url = bridge?.stageCanvasHtml?.(html) || '';
  canvasHud?.open({
    kind: 'html',
    title: query ? `Real 3D · ${query}` : 'Ultra 60–120Hz 3D Showroom · AR & Video',
    content: html,
    previewUrl: url || undefined,
  });
}

function sendTypedMessage() {
  if (busy) {
    busy = false;
    requestId = '';
    streamingText = '';
    streamingUserPrompt = '';
    bridge?.cancel();
    updateComposerButton();
    setStageState('idle');
    renderChatMessages(false);
    return;
  }
  const input = el<HTMLTextAreaElement>('chat-input');
  const text = input.value.trim();
  const hasAttach = stagedImageFlag || !!stagedImageThumb || !!stagedFile;
  if (!text && !hasAttach) return;

  // Realistic-3D requests open the Real 3D studio directly (real model
  // search) — they must never reach chat/code generation.
  const real3dQuery = !hasAttach ? parseReal3DRequest(text) : null;
  if (real3dQuery) {
    vibe(12);
    if (nativeLiveActive || (liveSession && liveSession.getState() !== 'disconnected')) stopVoice();
    state.history = [...(state.history || []),
      { role: 'user', text },
      { role: 'model', text: `Finding a real 3D model: ${real3dQuery} — rotate and zoom to explore.` }];
    input.value = '';
    autoResizeComposer();
    setChatOpen(true);
    renderChatMessages(true);
    openReal3DModel(real3dQuery);
    return;
  }

  if (!bridge) {
    const promptShown = text || (stagedFile ? `[File: ${stagedFile.name}]` : '[Photo attached]');
    state.history = [...(state.history || []), { role: 'user', text: promptShown }, { role: 'model', text: `Preview mode (${liveModelInfo.label}): "${promptShown}" received.` }];
    turnModelBadges.set(state.history.length - 1, { label: liveModelInfo.label });
    input.value = '';
    autoResizeComposer();
    setChatOpen(true);
    renderChatMessages(true);
    return;
  }
  if (!hasGeminiKey()) {
    toast('Add your Gemini API key in Settings first.', 3000);
    openSettings();
    return;
  }

  vibe(12);
  if (nativeLiveActive || (liveSession && liveSession.getState() !== 'disconnected')) {
    stopVoice();
  }
  const displayPrompt = text || (stagedImageFlag && stagedFile
    ? `📷 Photo + 📄 ${stagedFile.name}`
    : stagedFile ? `📄 ${stagedFile.name}` : '📷 Photo');
  const id = crypto.randomUUID();
  requestId = id;
  busy = true;
  streamingText = '';
  streamingUserPrompt = displayPrompt;
  streamingModelLabel = liveModelInfo.label;

  input.value = '';
  autoResizeComposer();
  stagedImageThumb = null;
  stagedImageFlag = false;
  stagedFile = null;
  renderAttachments();
  updateComposerButton();
  setChatOpen(true);
  setStageState('thinking');
  renderModelUI();
  renderChatMessages(true);
  bridge.chat(text, id);
}

function renderMemory() {
  const facts = state.memory || [];
  const vault = state.vault || [];
  const totalCount = facts.length + vault.length;
  el('memory-count').textContent = String(totalCount);
  const inlineCount = document.getElementById('memory-count-inline');
  if (inlineCount) inlineCount.textContent = String(totalCount);
  const badge = document.getElementById('memory-badge');
  if (badge) badge.textContent = String(totalCount);

  // Settings quick facts list
  const settingsList = el('memory-list');
  settingsList.replaceChildren();
  if (!facts.length) {
    const empty = document.createElement('li');
    empty.className = 'muted';
    empty.textContent = 'Nothing remembered yet.';
    settingsList.appendChild(empty);
  } else {
    for (const fact of facts) {
      const item = document.createElement('li');
      const text = document.createElement('span');
      text.textContent = fact.text;
      const remove = document.createElement('button');
      remove.innerHTML = ICONS.close;
      remove.setAttribute('aria-label', `Forget: ${fact.text}`);
      remove.onclick = () => bridge?.deleteFact(fact.id);
      item.append(text, remove);
      settingsList.appendChild(item);
    }
  }

  // Memory & Knowledge Vault dialog list (filtered by activeVaultTab)
  const list2 = el('memory-list-2');
  const summaryEl = el('vault-summary');
  list2.replaceChildren();
  const filteredVault = activeVaultTab === 'facts' ? []
    : activeVaultTab === 'all' ? [...vault].reverse()
    : [...vault].reverse().filter(v => (v.category || 'general') === activeVaultTab);
  const showFacts = activeVaultTab === 'all' || activeVaultTab === 'facts';

  if (activeVaultTab === 'finance') {
    const total = filteredVault.reduce((s, r) => s + (typeof r.amount === 'number' ? r.amount : 0), 0);
    const lent = filteredVault.filter(r => r.direction === 'lent').reduce((s, r) => s + (r.amount || 0), 0);
    const spent = filteredVault.filter(r => r.direction === 'spent').reduce((s, r) => s + (r.amount || 0), 0);
    if (filteredVault.length > 0 && total > 0) {
      summaryEl.hidden = false;
      summaryEl.textContent = `Finance Vault · ${filteredVault.length} records · Total ₹${Math.round(total)}${lent > 0 ? ` · Lent ₹${Math.round(lent)}` : ''}${spent > 0 ? ` · Spent ₹${Math.round(spent)}` : ''}`;
    } else {
      summaryEl.hidden = true;
    }
  } else {
    summaryEl.hidden = true;
  }

  for (const rec of filteredVault) {
    const item = document.createElement('li');
    if (rec.status === 'done' || rec.status === 'settled') item.className = 'vault-item-done';
    const mainCol = document.createElement('div');
    mainCol.className = 'vault-item-main';
    const top = document.createElement('div');
    top.className = 'vault-item-top';
    const cat = document.createElement('span');
    cat.className = 'vault-cat-badge';
    cat.textContent = rec.category || 'general';
    top.appendChild(cat);
    if (typeof rec.amount === 'number') {
      const amt = document.createElement('span');
      amt.className = 'vault-amt-badge';
      amt.textContent = `₹${Math.round(rec.amount)}${rec.direction ? ` · ${rec.direction}` : ''}`;
      top.appendChild(amt);
    }
    const title = document.createElement('div');
    title.className = 'vault-item-title';
    title.textContent = rec.person ? `${rec.person} — ${rec.title}` : rec.title;
    mainCol.append(top, title);
    if (rec.detail && rec.detail !== rec.title) {
      const sub = document.createElement('div');
      sub.className = 'vault-item-sub';
      sub.textContent = rec.detail;
      mainCol.appendChild(sub);
    }
    const actions = document.createElement('div');
    actions.className = 'vault-item-actions';
    const toggle = document.createElement('button');
    toggle.className = 'vault-check-btn';
    toggle.textContent = (rec.status === 'done' || rec.status === 'settled') ? '↺' : '✓';
    toggle.setAttribute('aria-label', 'Toggle status');
    toggle.onclick = () => {
      const nextStatus = (rec.status === 'done' || rec.status === 'settled') ? 'open' : (rec.category === 'finance' ? 'settled' : 'done');
      bridge?.toggleVaultStatus?.(rec.id, nextStatus);
    };
    const del = document.createElement('button');
    del.innerHTML = ICONS.close;
    del.setAttribute('aria-label', `Delete ${rec.title}`);
    del.onclick = () => bridge?.deleteVaultItem?.(rec.id);
    actions.append(toggle, del);
    item.append(mainCol, actions);
    list2.appendChild(item);
  }

  if (showFacts) {
    for (const fact of facts) {
      const item = document.createElement('li');
      const text = document.createElement('span');
      text.textContent = fact.text;
      const remove = document.createElement('button');
      remove.innerHTML = ICONS.close;
      remove.setAttribute('aria-label', `Forget: ${fact.text}`);
      remove.onclick = () => bridge?.deleteFact(fact.id);
      item.append(text, remove);
      list2.appendChild(item);
    }
  }

  if (!list2.childElementCount) {
    const empty = document.createElement('li');
    empty.className = 'muted';
    empty.textContent = activeVaultTab === 'all'
      ? 'Nothing saved yet. Tell Jarvis any fact, expense, study chapter or promise!'
      : `No entries in ${activeVaultTab} yet.`;
    list2.appendChild(empty);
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
  state.model = normalizeGeminiModel(state.model);
  el<HTMLInputElement>('model').value = state.model;
  el<HTMLInputElement>('live-model').value = state.liveModel || 'gemini-3.1-flash-live-preview';
  el<HTMLSelectElement>('quality').value = state.quality;
  el<HTMLSelectElement>('language').value = state.language;
  el<HTMLInputElement>('spoken').checked = state.spokenReplies === true;
  el<HTMLInputElement>('proactive-toggle').checked = state.pro?.proactiveMode !== false;
  el<HTMLSelectElement>('text-size').value = String(state.textScale || 100);
  const hzNote = state.pro?.maxRefreshHz ? `Display ${state.pro.maxRefreshHz}Hz` : '';
  el('settings-connection-hint').textContent = hasGeminiKey() ? 'Connected' : 'Key needed';
  el('settings-account-sub').textContent = normalizeGeminiModel(state.model);
  el('settings-version-pill').textContent = state.version ? `v${state.version}` : '';
  el('about-display').textContent = hzNote;
  el('about').textContent = `VJ for Android ${state.version || ''} · com.myraa.mobile`.trim();
  syncModelFromState();
  stagedImageFlag = state.pro?.imageAttached === true;
  if (!stagedImageFlag) stagedImageThumb = null;
  stagedFile = state.pro?.fileAttached || null;
  renderModelUI();
  renderAttachments();
  renderChatMessages();
  refreshKeyStatus();
  renderMemory();
  renderWifiVault();
  renderMcpServers();
  renderPermissions();
}

function refreshKeyStatus() {
  el('key-state').textContent = hasGeminiKey()
    ? `Saved Gemini key · Model: ${normalizeGeminiModel(state.model)}. ${state.keyVerified ? 'Verified ✓' : 'Tap Check key & model.'}`
    : 'Add your Gemini API key above to start chatting and Live voice.';
}

function settingsProgress(active: boolean, message: string) {
  el('settings-status').textContent = message;
  for (const control of document.querySelectorAll<HTMLInputElement | HTMLSelectElement | HTMLButtonElement>('#settings-panel input:not(#voice-volume),#settings-panel select,#save,#check-connection')) control.disabled = active;
}


const SETTINGS_PAGE_TITLES: Record<string, string> = {
  connection: 'Connection', voice: 'Voice and sound', appearance: 'Appearance',
  memory: 'Memory', permissions: 'Permissions', conversation: 'Conversation & device',
  pro: 'Jarvis Pro', advanced: 'Advanced', about: 'About',
};
let settingsSubpage: string | null = null;
function showSettingsPage(page: string | null) {
  settingsSubpage = page;
  el('settings-list-view').hidden = page !== null;
  for (const section of document.querySelectorAll<HTMLElement>('[data-settings-subpage]')) {
    section.hidden = section.dataset.settingsSubpage !== page;
  }
  el('settings-title').textContent = page ? (SETTINGS_PAGE_TITLES[page] || 'Settings') : 'Settings';
  el('settings-back').innerHTML = page
    ? '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><polyline points="15 5 8 12 15 19"/></svg>'
    : MENU_ICON;
  el('settings-back').setAttribute('aria-label', page ? 'Back to Settings' : 'Close settings');
}

function openSettings() {
  setDrawerOpen(false);
  stopVoice();
  refreshSettings();
  let audioDiag = lastAudioDiag;
  try { if (!audioDiag && bridge?.audioDiagnostics) audioDiag = JSON.parse(bridge.audioDiagnostics() || '{}'); } catch { /* keep last */ }
  el('diagnostics').textContent = JSON.stringify({ audio: audioDiag || {} });
  showSettingsPage(null);
  el<HTMLDialogElement>('settings-panel').showModal();
}

function openMemory() {
  setDrawerOpen(false);
  el<HTMLDialogElement>('settings-panel').close();
  renderMemory();
  el<HTMLDialogElement>('memory-dialog').showModal();
}

function renderStudioVault() {
  const projects = ProjectVault.list();
  const count = String(projects.length);
  const inline = document.getElementById('studio-count-inline');
  if (inline) inline.textContent = count;
  const badge = document.getElementById('studio-badge');
  if (badge) badge.textContent = count;
  const pill = document.getElementById('studio-total-pill');
  if (pill) pill.textContent = count;

  const list = document.getElementById('studio-project-list');
  if (!list) return;
  list.replaceChildren();
  if (!projects.length) {
    const empty = document.createElement('li');
    empty.className = 'muted';
    empty.textContent = 'No saved studio projects yet. Ask Jarvis to build a website, 3D game, or graph—every version is saved here automatically!';
    list.appendChild(empty);
    return;
  }
  for (const proj of projects) {
    const latest = proj.versions[proj.versions.length - 1];
    const li = document.createElement('li');
    li.className = 'studio-project-card';

    const openBtn = document.createElement('button');
    openBtn.type = 'button';
    openBtn.className = 'studio-project-open';
    const top = document.createElement('div');
    top.className = 'studio-project-meta';
    const kindBadge = document.createElement('span');
    kindBadge.className = 'vault-cat-badge';
    const isRapier = proj.kind === 'html' && /\bRAPIER\b/i.test(latest?.content || '');
    const isTone = proj.kind === 'html' && /\bTone\./.test(latest?.content || '');
    const is3d = proj.kind === 'html' && /\bTHREE\b|webgl/i.test(latest?.content || '');
    kindBadge.textContent = isRapier ? 'RAPIER 3D' : isTone ? 'TONE.JS' : is3d ? '3D WEBGL' : proj.kind.toUpperCase();
    const verBadge = document.createElement('span');
    verBadge.className = 'pill';
    verBadge.textContent = `${proj.versions.length}v`;
    top.append(kindBadge, verBadge);
    const name = document.createElement('div');
    name.className = 'vault-item-title';
    name.textContent = proj.title;
    openBtn.append(top, name);
    openBtn.onclick = () => {
      el<HTMLDialogElement>('studio-dialog').close();
      if (proj.kind === 'html') {
        const previewUrl = bridge?.stageCanvasHtml?.(latest.content) || '';
        canvasHud?.open({
          kind: 'html',
          title: proj.title,
          content: latest.content,
          previewUrl: previewUrl || undefined,
          projectId: proj.id,
        });
      } else if (proj.kind === 'python') {
        const previewUrl = bridge?.stageCanvasPython?.(latest.content) || '';
        canvasHud?.open({
          kind: 'python',
          title: proj.title,
          content: latest.content,
          previewUrl: previewUrl || undefined,
          projectId: proj.id,
        });
      } else if (proj.kind === 'diagram') {
        canvasHud?.open({ kind: 'diagram', title: proj.title, content: latest.content, projectId: proj.id });
      } else if (proj.kind === 'math') {
        canvasHud?.open({ kind: 'math', title: proj.title, content: latest.content, projectId: proj.id });
      } else if (proj.kind === 'graph') {
        let eqs: string[] = [];
        try { eqs = JSON.parse(latest.content); } catch { eqs = [latest.content]; }
        canvasHud?.open({ kind: 'graph', title: proj.title, items: eqs, projectId: proj.id });
      } else {
        canvasHud?.open({ kind: 'code', title: proj.title, language: proj.language, content: latest.content, projectId: proj.id });
      }
    };

    const delBtn = document.createElement('button');
    delBtn.type = 'button';
    delBtn.className = 'studio-project-del';
    delBtn.innerHTML = ICONS.close;
    delBtn.setAttribute('aria-label', `Delete project ${proj.title}`);
    delBtn.onclick = () => {
      ProjectVault.remove(proj.id);
      renderStudioVault();
    };

    li.append(openBtn, delBtn);
    list.appendChild(li);
  }
}

function openStudio() {
  setDrawerOpen(false);
  el<HTMLDialogElement>('settings-panel').close();
  renderStudioVault();
  el<HTMLDialogElement>('studio-dialog').showModal();
}

function clearRevealedWifi(rerender = true) {
  clearTimeout(revealedWifiTimer);
  revealedWifiTimer = undefined;
  revealedWifi = null;
  if (rerender) renderWifiVault();
}

function renderWifiVault() {
  const nets = state.wifiVault || [];
  const count = String(nets.length);
  const inline = document.getElementById('wifi-count-inline');
  if (inline) inline.textContent = count;
  const badge = document.getElementById('wifi-badge');
  if (badge) badge.textContent = count;
  const pill = document.getElementById('wifi-total-pill');
  if (pill) pill.textContent = count;

  const list = document.getElementById('wifi-list');
  if (!list) return;
  list.replaceChildren();
  if (!nets.length) {
    const empty = document.createElement('li');
    empty.className = 'muted wifi-empty';
    empty.textContent = 'No Wi-Fi saved yet. Add your Wi-Fi above (hardware-encrypted on this phone) to view it safely and reconnect in 1 tap.';
    list.appendChild(empty);
    return;
  }

  for (const net of nets) {
    const li = document.createElement('li');
    li.className = 'wifi-card';

    const top = document.createElement('div');
    top.className = 'wifi-card-top';
    const info = document.createElement('div');
    info.className = 'wifi-card-info';
    const badges = document.createElement('div');
    badges.className = 'vault-item-top';
    const secBadge = document.createElement('span');
    secBadge.className = 'vault-cat-badge';
    secBadge.textContent = net.security || 'WPA2';
    badges.appendChild(secBadge);
    if (net.label) {
      const lbl = document.createElement('span');
      lbl.className = 'pill';
      lbl.textContent = net.label;
      badges.appendChild(lbl);
    }
    const title = document.createElement('div');
    title.className = 'vault-item-title';
    title.textContent = net.ssid;
    info.append(badges, title);

    const delBtn = document.createElement('button');
    delBtn.type = 'button';
    delBtn.className = 'studio-project-del';
    delBtn.innerHTML = ICONS.close;
    delBtn.setAttribute('aria-label', `Delete Wi-Fi ${net.ssid}`);
    delBtn.onclick = () => {
      if (!bridge?.deleteWifiNetwork) { toast('Wi-Fi Vault runs inside the Android app.'); return; }
      if (confirm(`Remove "${net.ssid}" from Encrypted Wi-Fi Vault?`)) {
        bridge.deleteWifiNetwork(net.id);
      }
    };
    top.append(info, delBtn);

    const isRevealed = !!revealedWifi && (revealedWifi.id === net.id || revealedWifi.ssid.toLowerCase() === net.ssid.toLowerCase());
    const actions = document.createElement('div');
    actions.className = 'wifi-card-actions';

    const revealBtn = document.createElement('button');
    revealBtn.type = 'button';
    revealBtn.className = 'wifi-action-btn';
    revealBtn.textContent = isRevealed ? 'Hide Password' : 'Unlock & Show';
    revealBtn.onclick = () => {
      if (isRevealed) { clearRevealedWifi(); return; }
      if (!bridge?.revealWifiPassword) { toast('Biometric reveal runs inside the Android app.'); return; }
      el('wifi-status').textContent = 'Confirm your fingerprint or screen lock to unlock password…';
      bridge.revealWifiPassword(net.id);
    };

    const connectBtn = document.createElement('button');
    connectBtn.type = 'button';
    connectBtn.className = 'wifi-action-btn primary';
    connectBtn.textContent = 'Reconnect';
    connectBtn.onclick = () => {
      if (!bridge?.connectWifiNetwork) { toast('Wi-Fi reconnect runs inside the Android app.'); return; }
      vibe(12);
      bridge.connectWifiNetwork(net.id);
    };
    actions.append(revealBtn, connectBtn);
    li.append(top, actions);

    if (isRevealed && revealedWifi) {
      const box = document.createElement('div');
      box.className = 'wifi-revealed-box';
      const labelEl = document.createElement('div');
      labelEl.className = 'wifi-revealed-label';
      labelEl.textContent = revealedWifi.password ? 'Unlocked Password (auto-hides in 30s · local only)' : 'Open Wi-Fi (no password required)';
      const passEl = document.createElement('code');
      passEl.className = 'wifi-revealed-pass';
      passEl.textContent = revealedWifi.password || '(Open network)';
      const subActions = document.createElement('div');
      subActions.className = 'wifi-revealed-actions';
      if (revealedWifi.password) {
        const copyBtn = document.createElement('button');
        copyBtn.type = 'button';
        copyBtn.className = 'canvas-mini-btn';
        copyBtn.textContent = 'Copy Password';
        const secret = revealedWifi.password;
        copyBtn.onclick = () => {
          bridge?.copyText(secret);
          toast('Wi-Fi password copied.', 1800);
        };
        subActions.appendChild(copyBtn);
      }
      const hideBtn = document.createElement('button');
      hideBtn.type = 'button';
      hideBtn.className = 'canvas-mini-btn';
      hideBtn.textContent = 'Hide now';
      hideBtn.onclick = () => clearRevealedWifi();
      subActions.appendChild(hideBtn);
      box.append(labelEl, passEl, subActions);
      li.appendChild(box);
    }

    list.appendChild(li);
  }
}

function openWifiVault() {
  setDrawerOpen(false);
  el<HTMLDialogElement>('settings-panel').close();
  renderWifiVault();
  const dlg = el<HTMLDialogElement>('wifi-dialog');
  if (!dlg.open) dlg.showModal();
}

function renderMcpServers() {
  const servers = state.mcpServers || [];
  const count = String(servers.length);
  const inline = document.getElementById('mcp-count-inline');
  if (inline) inline.textContent = count;
  const badge = document.getElementById('mcp-badge');
  if (badge) badge.textContent = count;
  const pill = document.getElementById('mcp-total-pill');
  if (pill) pill.textContent = count;

  const list = document.getElementById('mcp-list');
  if (!list) return;
  list.replaceChildren();
  if (!servers.length) {
    const empty = document.createElement('li');
    empty.className = 'muted wifi-empty';
    empty.textContent = 'No MCP servers configured yet. Add an HTTPS MCP server above to discover and run external tools.';
    list.appendChild(empty);
    return;
  }
  for (const srv of servers) {
    const li = document.createElement('li');
    li.className = 'wifi-card';
    const top = document.createElement('div');
    top.className = 'wifi-card-top';
    const info = document.createElement('div');
    info.className = 'wifi-card-info';
    const badges = document.createElement('div');
    badges.className = 'vault-item-top';
    const protoBadge = document.createElement('span');
    protoBadge.className = 'vault-cat-badge';
    protoBadge.textContent = 'HTTPS MCP';
    badges.appendChild(protoBadge);
    if (srv.hasToken) {
      const tok = document.createElement('span');
      tok.className = 'pill';
      tok.textContent = 'Token Encrypted';
      badges.appendChild(tok);
    }
    const title = document.createElement('div');
    title.className = 'vault-item-title';
    title.textContent = srv.name;
    const sub = document.createElement('div');
    sub.className = 'vault-item-sub';
    sub.textContent = srv.url;
    info.append(badges, title, sub);

    const delBtn = document.createElement('button');
    delBtn.type = 'button';
    delBtn.className = 'studio-project-del';
    delBtn.innerHTML = ICONS.close;
    delBtn.setAttribute('aria-label', `Delete MCP server ${srv.name}`);
    delBtn.onclick = () => {
      if (!bridge?.deleteMcpServer) { toast('MCP servers run inside the Android app.'); return; }
      if (confirm(`Remove MCP server "${srv.name}"?`)) {
        bridge.deleteMcpServer(srv.id);
      }
    };
    top.append(info, delBtn);

    const actions = document.createElement('div');
    actions.className = 'wifi-card-actions';
    const discoverBtn = document.createElement('button');
    discoverBtn.type = 'button';
    discoverBtn.className = 'wifi-action-btn primary';
    discoverBtn.textContent = 'Discover Tools';
    discoverBtn.onclick = () => {
      if (!bridge?.discoverMcpTools) { toast('MCP client runs inside the Android app.'); return; }
      el('mcp-status').textContent = `Connecting to "${srv.name}"…`;
      bridge.discoverMcpTools(srv.id);
    };
    actions.appendChild(discoverBtn);
    li.append(top, actions);
    list.appendChild(li);
  }
}

function openMcpDialog() {
  setDrawerOpen(false);
  el<HTMLDialogElement>('settings-panel').close();
  renderMcpServers();
  const dlg = el<HTMLDialogElement>('mcp-dialog');
  if (!dlg.open) dlg.showModal();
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

function liveState(value: LiveState | 'thinking') {
  if (value === 'listening' || value === 'speaking') liveHadConnected = true;
  else if (value === 'disconnected') liveHadConnected = false;
  const active = value !== 'disconnected';
  document.documentElement.dataset.liveActive = String(active);
  const stage: StageActivityState = value === 'speaking'
    ? 'speaking'
    : value === 'listening'
      ? 'listening'
      : (value === 'connecting' || value === 'reconnecting' || value === 'thinking')
        ? 'thinking'
        : 'idle';
  void stage;
  // Fullscreen particle-orb Live screen mirrors the same state machine.
  if (value === 'disconnected') {
    flushModelTranscriptBatch();
    flushLiveTurn();
    clearTimeout(liveThinkingTimer);
    if (document.getElementById('live-orb-screen')?.dataset.liveState !== 'error') liveOrb?.hide();
    liveMuted = false;
    liveOrb?.setMuted(false);
  } else {
    if (value === 'speaking') {
      clearTimeout(liveThinkingTimer);
      vibe(6); // subtle haptic as the assistant starts speaking
    }
    if (value === 'listening') { flushModelTranscriptBatch(); flushLiveTurn(); liveOrb?.flushTranscript(); liveTranscriptNeedsClear = true; }
    if (value === 'speaking') liveUserCaption = '';
    liveOrb?.setAnalysers(liveSession?.inputAnalyser ?? null, liveSession?.outputAnalyser ?? null);
    liveOrb?.show(value as LiveOrbState);
  }
}

// ---- Live camera (Gemini Live video): preview + ~1fps JPEG frames ----
// Frames ride the existing realtimeInput.video path in LiveTransport
// (image/jpeg), the same format Gemini Live expects for camera input.
function sendLiveCameraFrame(force = false) {
  if (!liveCameraStream || !liveSession || liveCameraFrameInFlight) return;
  const now = performance.now();
  if (!force && now - liveCameraLastFrameAt < 450) return;
  liveCameraLastFrameAt = now;
  liveCameraFrameInFlight = true;
  const session = liveSession;
  // Async JPEG encode (toBlob/OffscreenCanvas) keeps capture off the orb's
  // frame path; sync fallback inside captureJpegBase64Async if needed.
  void (liveOrb?.captureJpegBase64Async(1024, 0.65) ?? Promise.resolve(null))
    .then(frame => { if (frame && liveSession === session) session.sendVideoFrame(frame); })
    .catch(() => { /* one bad frame must never kill the audio session */ })
    .finally(() => { liveCameraFrameInFlight = false; });
}

function updateCameraBadge() {
  const track = liveCameraStream?.getVideoTracks()[0];
  const settings = track?.getSettings?.() ?? {};
  liveOrb?.setCameraQuality(
    cameraQualityLabel(settings.width || 0, settings.height || 0, settings.frameRate),
  );
}

/** If the preview drops many frames (heat/load), step down one rung. */
function startCameraHealthWatch() {
  clearInterval(liveCameraHealthTimer);
  liveCameraLastDropped = 0;
  liveCameraLastTotal = 0;
  liveCameraHealthTimer = setInterval(() => {
    const video = document.querySelector('.live-orb-video') as HTMLVideoElement | null;
    const quality = video?.getVideoPlaybackQuality?.();
    if (!quality || !liveCameraStream) return;
    const dropped = quality.droppedVideoFrames - liveCameraLastDropped;
    const total = quality.totalVideoFrames - liveCameraLastTotal;
    liveCameraLastDropped = quality.droppedVideoFrames;
    liveCameraLastTotal = quality.totalVideoFrames;
    if (total < 120 || dropped / total < 0.35) return;
    if (liveCameraRung >= CAMERA_LADDER.length - 1) return;
    liveCameraRung += 1;
    const rung = CAMERA_LADDER[liveCameraRung];
    const track = liveCameraStream.getVideoTracks()[0];
    void track?.applyConstraints({
      width: { ideal: rung.width }, height: { ideal: rung.height },
      frameRate: { ideal: rung.frameRate },
    }).then(updateCameraBadge).catch(() => { /* session continues */ });
  }, 5000);
}

async function startLiveCamera() {
  liveCameraIntent = true;
  if (liveCameraStream || liveCameraStarting) return;
  if (!navigator.mediaDevices?.getUserMedia) {
    toast('Live camera is unavailable on this device.', 3200);
    return;
  }
  liveCameraStarting = true;
  try {
    // Max capability per phone: ask for the top of the ladder first
    // (4K60), read the track's real capabilities, then pin the highest
    // rung this camera can sustain (4K60 / 1080p60 / ... per device).
    let stream: MediaStream | null = null;
    let lastError: unknown = null;
    for (let attempt = 0; attempt < CAMERA_LADDER.length && !stream; attempt++) {
      const rung = CAMERA_LADDER[attempt];
      try {
        stream = await navigator.mediaDevices.getUserMedia({
          video: {
            facingMode: { ideal: liveCameraFacing },
            width: { ideal: rung.width },
            height: { ideal: rung.height },
            frameRate: { ideal: rung.frameRate },
          },
          audio: false,
        });
        liveCameraRung = attempt;
      } catch (err) { lastError = err; }
    }
    if (!stream) throw lastError ?? new Error('camera unavailable');
    const track = stream.getVideoTracks()[0];
    if (track) {
      try {
        const caps = typeof track.getCapabilities === 'function' ? track.getCapabilities() : null;
        const best = pickCameraRung(caps ? {
          maxWidth: caps.width?.max, maxHeight: caps.height?.max, maxFrameRate: caps.frameRate?.max,
        } : null);
        if (best !== liveCameraRung) {
          const rung = CAMERA_LADDER[best];
          await track.applyConstraints({
            width: { ideal: rung.width }, height: { ideal: rung.height },
            frameRate: { ideal: rung.frameRate },
          });
          liveCameraRung = best;
        }
      } catch { /* keep negotiated stream; badge shows actual settings */ }
    }
    liveCameraStream = stream;
    updateCameraBadge();
    startCameraHealthWatch();
    liveOrb?.setCameraPreview(stream);
    liveOrb?.setCameraActive(true);
    // Tell the model NOW that visual questions are camera questions.
    // If setup is still completing, the transport queues this note and
    // the first frame, then flushes both on setupComplete.
    liveSession?.sendContextNote(cameraContextNote(true));
    clearInterval(liveCameraTimer);
    // Frames immediately + shortly after start so "what do you see?"
    // works at once, then a steady 1fps (more only adds lag/cost).
    setTimeout(() => sendLiveCameraFrame(true), 120);
    setTimeout(() => sendLiveCameraFrame(true), 600);
    liveCameraTimer = setInterval(() => sendLiveCameraFrame(), 1000);
    if (nativeLiveActive && !liveSession) {
      toast('Preview on; Gemini Live is needed for Jarvis to see.', 3400);
    }
  } catch {
    liveCameraStream = null;
    liveCameraIntent = false;
    liveOrb?.setCameraActive(false);
    toast('Allow Camera permission so Jarvis can see. Voice keeps working.', 3800);
  } finally {
    liveCameraStarting = false;
  }
}

function stopLiveCamera(notify = true) {
  const wasOn = liveCameraOn();
  liveCameraIntent = false;
  clearInterval(liveCameraTimer);
  liveCameraTimer = undefined;
  clearInterval(liveCameraHealthTimer);
  liveCameraHealthTimer = undefined;
  if (liveCameraStream) {
    for (const track of liveCameraStream.getTracks()) {
      try { track.stop(); } catch { /* already stopped */ }
    }
    liveCameraStream = null;
  }
  liveOrb?.setCameraPreview(null);
  liveOrb?.setCameraActive(false);
  // Camera off mid-session: screen reading is allowed again from here.
  if (notify && wasOn) liveSession?.sendContextNote(cameraContextNote(false));
}

function toggleLiveCamera() {
  vibe(10);
  if (liveCameraStream || liveCameraStarting) { stopLiveCamera(); return; }
  // From idle home: start the Live session and the camera together, so
  // tapping video is one tap to "Jarvis, look at this".
  const idle = !liveSession && !nativeLiveActive;
  // Intent first: the Live setup built inside toggleVoiceMic must already
  // know the camera is coming, so it omits screen-read tools and carries
  // the camera routing instruction from the very first socket.
  liveCameraIntent = true;
  if (idle) toggleVoiceMic();
  void startLiveCamera();
}

async function flipLiveCamera() {
  if (!liveCameraStream) return;
  vibe(8);
  liveCameraFacing = liveCameraFacing === 'environment' ? 'user' : 'environment';
  const old = liveCameraStream;
  liveCameraStream = null;
  for (const track of old.getTracks()) { try { track.stop(); } catch { /* ignore */ } }
  await startLiveCamera();
  if (liveCameraStream) setTimeout(() => sendLiveCameraFrame(true), 250);
  if (!liveCameraStream) {
    // Flip failed (single-camera device): restore the previous facing.
    liveCameraFacing = liveCameraFacing === 'environment' ? 'user' : 'environment';
    await startLiveCamera();
  }
}

function toggleLiveMute() {
  liveMuted = !liveMuted;
  vibe(8);
  liveSession?.setMuted(liveMuted);
  bridge?.setLiveMuted?.(liveMuted);
  liveOrb?.setMuted(liveMuted);
  if (liveMuted) liveOrb?.setUserCaption('');
}

function initLiveOrb() {
  liveOrb?.dispose();
  liveOrb = new LiveOrbScreen(el('live-orb-screen'), {
    onClose: () => { vibe(10); stopVoice(); setStageState('idle'); },
    onToggleMute: toggleLiveMute,
    onStartLive: () => toggleVoiceMic(),
    onToggleCamera: () => toggleLiveCamera(),
    onFlipCamera: () => { void flipLiveCamera(); },
  });
  liveOrb.show('idle');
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

let onboardingKeyWaiter: ((result: OnboardingKeyResult) => void) | null = null;
window.MyraaEvents = event => {
  if (event.type === 'mobile-action-result') {
    const request = actionRequests.get(event.id);
    if (request) { clearTimeout(request.timer); actionRequests.delete(event.id); request.resolve(event.result); }
    return;
  }
  if (event.type === 'tool-call') {
    setStageState('thinking');
    {
      const actionName = String(event.args?.action || event.name || 'action').replace(/_/g, ' ');
      liveOrb?.showToolPill(`⚙ ${actionName}`);
    }
    vibe(6);
    return;
  }
  if (event.type === 'canvas' && event.payload) {
    vibe([10, 28, 10]);
    if ((event.payload as { kind?: string }).kind === 'real3d') {
      openReal3DModel(String((event.payload as { query?: string }).query || ''));
      return;
    }
    canvasHud?.open(event.payload as Partial<CanvasPayload>);
    return;
  }
  if (event.type === 'proactive-alert') {
    showProactiveAlert(event);
    return;
  }
  if (event.type === 'tool-result') {
    liveOrb?.hideToolPill();
    const result = event.result || {};
    const good = ['opened', 'play_started', 'search_opened', 'settings_opened', 'torch_changed', 'alarm_opened', 'timer_opened', 'event_opened', 'navigated', 'shared', 'copied', 'media_sent', 'volume_changed', 'info', 'apps', 'saved', 'call_started', 'sent', 'sent_unverified', 'sms_queued', 'sms_delivered_to_network', 'reminder_set', 'reminders', 'cancelled', 'notes', 'deleted', 'notifications', 'cleared', 'calendar', 'weather', 'briefing', 'ringing', 'stopped', 'busy_mode_changed', 'locked', 'download_started', 'already_installed', 'inspected', 'tapped', 'typed', 'scrolled', 'done', 'canvas_opened', 'coding_started', 'vault_saved', 'vault_updated', 'proactive_changed', 'voice_muted', 'wifi_connecting', 'wifi_revealed', 'wifi_vault_opened', 'wifi_vault_updated', 'map_opened', 'mcp_opened', 'mcp_updated', 'mcp_tools', 'mcp_result'].includes(result.status);
    if (!good && result.message) toast(result.message, 3400);
    return;
  }
  if (event.type === 'mcp-open') {
    if (event.state) state = event.state;
    openMcpDialog();
    renderMcpServers();
    if (event.message) el('mcp-status').textContent = String(event.message);
    return;
  }
  if (event.type === 'model-active') {
    const model = normalizeGeminiModel(String(event.model || liveModelInfo.model || ''));
    const label = String(event.label || shortModelLabel(model));
    state.model = model;
    liveModelInfo = { model, label };
    if (busy) {
      streamingModelLabel = label;
      renderChatMessages(false);
    }
    renderModelUI();
    return;
  }
  if (event.type === 'gemini-models') {
    if (event.state) state = event.state;
    const syncBtn = document.getElementById('gemini-refresh') as HTMLButtonElement | null;
    if (syncBtn) { syncBtn.disabled = false; syncBtn.textContent = '↻ Sync'; }
    syncModelFromState();
    renderModelUI();
    if (event.message) toast(String(event.message), 2800);
    return;
  }
  if (event.type === 'image-attached') {
    if (event.ok) {
      stagedImageFlag = true;
      if (typeof event.thumb === 'string' && event.thumb) stagedImageThumb = event.thumb;
      renderAttachments();
      el<HTMLTextAreaElement>('chat-input').focus();
    }
    if (event.message) toast(String(event.message), 2600);
    return;
  }
  if (event.type === 'file-attached') {
    if (event.ok && event.file) {
      stagedFile = event.file;
      renderAttachments();
      el<HTMLTextAreaElement>('chat-input').focus();
    }
    if (event.message) toast(String(event.message), 2600);
    return;
  }
  if (event.type === 'capability' && event.message) {
    toast(String(event.message), 2600);
    return;
  }
  if (event.type === 'mcp-servers') {
    if (event.state) state = event.state;
    renderMcpServers();
    if (event.message) {
      el('mcp-status').textContent = String(event.message);
      toast(String(event.message), 2600);
    }
    return;
  }
  if (event.type === 'mcp-tools' && event.result) {
    if (event.state) state = event.state;
    const res = event.result;
    const panel = el('mcp-tools-panel');
    const list = el('mcp-tools-list');
    list.replaceChildren();
    if (!res.ok) {
      el('mcp-status').textContent = String(res.message || 'Could not list MCP tools.');
      panel.hidden = true;
      return;
    }
    const tools = Array.isArray(res.tools) ? res.tools : [];
    el('mcp-status').textContent = `Connected to "${res.server}" · ${tools.length} tool(s) available.`;
    el('mcp-tools-heading').textContent = `Tools on ${res.server} (${tools.length})`;
    if (!tools.length) {
      const empty = document.createElement('p');
      empty.className = 'muted';
      empty.textContent = 'This MCP server did not expose any tools.';
      list.appendChild(empty);
    } else {
      for (const tool of tools) {
        const chip = document.createElement('div');
        chip.className = 'mcp-tool-chip';
        const nm = document.createElement('strong');
        nm.textContent = String(tool.name || 'tool');
        const desc = document.createElement('small');
        desc.textContent = String(tool.description || 'MCP executable tool');
        chip.append(nm, desc);
        list.appendChild(chip);
      }
    }
    panel.hidden = false;
    return;
  }
  if (event.type === 'wifi-revealed' && event.entry) {
    if (event.state) state = event.state;
    clearTimeout(revealedWifiTimer);
    revealedWifi = event.entry as RevealedWifi;
    revealedWifiTimer = setTimeout(() => clearRevealedWifi(), 30000);
    vibe([10, 28, 10]);
    openWifiVault();
    renderWifiVault();
    el('wifi-status').textContent = `Unlocked "${revealedWifi.ssid}". Auto-hides in 30 seconds.`;
    return;
  }
  if (event.type === 'wifi-vault-open') {
    if (event.state) state = event.state;
    openWifiVault();
    renderWifiVault();
    if (event.message) el('wifi-status').textContent = String(event.message);
    return;
  }
  if (event.type === 'wifi-vault') {
    if (event.state) state = event.state;
    if (event.status === 'deleted' || event.status === 'saved') clearRevealedWifi(false);
    renderWifiVault();
    if (event.message) {
      el('wifi-status').textContent = String(event.message);
      toast(String(event.message), 2800);
    }
    return;
  }
  if (event.type === 'studio-3d-response') {
    canvasHud?.deliver3dBridgeResult(String(event.reqId || ''), event.result || {});
    return;
  }
  if (event.type === 'code-stream') {
    const phase = String(event.phase || '');
    const jobId = String(event.jobId || '');
    const title = String(event.title || 'Jarvis Live Studio');
    const mode = String(event.mode || 'build');
    const stage = String(event.stage || 'writing');
    const syncFloatingBar = () => {
      const bar = document.getElementById('live-code-bar');
      const txt = document.getElementById('live-code-bar-text');
      if (!bar || !txt) return;
      if (!activeLiveCodeJob || canvasHud?.isOpen()) {
        bar.hidden = true;
        return;
      }
      txt.textContent = `${activeLiveCodeJob.stage === 'fixing' ? 'Auto-Fixing' : 'Live Coding'}: ${activeLiveCodeJob.title} · ${activeLiveCodeJob.lines} lines`;
      bar.hidden = false;
    };
    if (phase === 'start') {
      activeLiveCodeJob = { jobId, title, stage, lines: 0 };
      canvasHud?.startLiveCodeStream(jobId, title, mode, String(event.message || ''));
      syncFloatingBar();
      return;
    }
    if (phase === 'status') {
      if (activeLiveCodeJob && activeLiveCodeJob.jobId === jobId) activeLiveCodeJob.stage = stage;
      canvasHud?.updateLiveCodeStatus(jobId, stage, String(event.message || ''));
      syncFloatingBar();
      return;
    }
    if (phase === 'chunk') {
      const lines = Number(event.lines || 0);
      const chars = Number(event.chars || 0);
      if (activeLiveCodeJob && activeLiveCodeJob.jobId === jobId) {
        activeLiveCodeJob.lines = lines;
        activeLiveCodeJob.stage = stage;
      }
      canvasHud?.appendLiveCodeChunk(jobId, String(event.delta || ''), lines, chars);
      syncFloatingBar();
      return;
    }
    if (phase === 'done') {
      activeLiveCodeJob = null;
      syncFloatingBar();
      canvasHud?.finishLiveCodeStream(jobId, title, String(event.content || ''), String(event.previewUrl || ''), mode);
      toast(`“${title}” is ready — Live Preview and Code are both open!`, 2600);
      return;
    }
    if (phase === 'error') {
      activeLiveCodeJob = null;
      syncFloatingBar();
      const msg = String(event.message || 'Could not complete coding.');
      canvasHud?.failLiveCodeStream(jobId, msg);
      toast(msg, 3600);
      return;
    }
    if (phase === 'cancelled') {
      activeLiveCodeJob = null;
      syncFloatingBar();
      canvasHud?.cancelLiveCodeStream(jobId, String(event.message || 'Live coding stopped.'));
      toast('Live coding stopped.', 1800);
      return;
    }
    return;
  }
  if (event.type === 'live-native') {
    window.dispatchEvent(new CustomEvent('myraa:native-handoff', { detail: { id: event.id } }));
    if (liveSession) {
      const s = liveSession; liveSession = null;
      try { s.disconnect(); } catch { /* ignore */ }
    }
    if (event.backgroundLive !== undefined) backgroundLive = !!event.backgroundLive;
    if (event.error && event.text) {
      toast(String(event.text), 4000);
    }
    if (event.role === 'user' && event.text) {
      flushModelTranscriptBatch();
      liveUserCaption = String(event.text);
      livePendingUser = liveUserCaption;
      if (!liveMuted) liveOrb?.setUserCaption(liveUserCaption);
      if (!event.partial) { liveTranscriptNeedsClear = true; liveNativeDeltaSeen = false; }
    }
    if (event.role === 'model' && event.text) {
      if (event.delta) livePendingModel += String(event.text);
      else if (event.final && !liveNativeDeltaSeen) livePendingModel = String(event.text);
      if (event.delta) { liveNativeDeltaSeen = true; queueModelTranscript(String(event.text)); }
      else if (event.final) {
        flushModelTranscriptBatch();
        if (!liveNativeDeltaSeen) {
          if (liveTranscriptNeedsClear) { liveOrb?.clearTranscript(); liveTranscriptNeedsClear = false; }
          liveOrb?.appendTranscriptFinal(String(event.text));
        }
      }
    }
    if (event.state) {
      const st = event.state as LiveState | 'thinking';
      nativeLiveActive = st !== 'disconnected';
      liveState(st);
    }
    return;
  }
  if (event.type === 'live-token') backgroundLive = !!event.backgroundLive;
  if (event.type === 'live-token' || event.type === 'live-error') {
    if (event.type === 'live-token' && nativeLiveActive && !liveSession) {
      if (bridge?.startLiveNative) {
        bridge.startLiveNative(String(event.id || crypto.randomUUID()));
      } else {
        nativeLiveActive = false;
        liveState('disconnected');
      }
      return;
    }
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
    const onboardingWaiting = onboardingKeyWaiter !== null;
    if (onboardingWaiting && (event.status === 'saved' || event.status === 'error')) {
      const waiter = onboardingKeyWaiter;
      onboardingKeyWaiter = null;
      waiter?.({
        ok: event.status === 'saved' && event.state?.keyConfigured === true,
        verified: event.state?.keyVerified === true,
        message: event.status === 'error' && event.message ? String(event.message) : undefined,
      });
    }
    settingsProgress(event.status === 'checking', event.message || '');
    if (event.state) {
      state = event.state;
      renderMemory();
      renderPermissions();
      if (event.status === 'saved' || event.status === 'cleared') {
        el<HTMLInputElement>('key').value = '';
        const hfIn = document.getElementById('hf-token-input') as HTMLInputElement | null;
        if (hfIn) hfIn.value = '';
      }
      if (event.status === 'checked') {
        el<HTMLInputElement>('model').value = state.model;
        refreshKeyStatus();
      } else {
        refreshSettings();
      }
      if (event.status === 'saved') {
        el<HTMLDialogElement>('settings-panel').close();
        if (!onboardingWaiting) toast(event.message || 'Settings saved.', 2200);
      } else if (event.status === 'error' && event.message && !onboardingWaiting) {
        toast(String(event.message), 4200);
      }
    } else if (event.status === 'error' && event.message && !onboardingWaiting) {
      toast(String(event.message), 4200);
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
  if (event.type === 'delta' && event.id === requestId) {
    const chunk = String(event.text || '');
    if (chunk) {
      streamingText += chunk;
      renderChatMessages(true);
    }
    return;
  }
  if (event.type === 'queued') {
    if (event.id === requestId) {
      busy = false;
      streamingText = '';
      streamingUserPrompt = '';
      updateComposerButton();
    }
    state = bridge ? JSON.parse(bridge.getState()) : state;
    refreshSettings();
    setStageState('idle');
    return;
  }
  if (event.type === 'reply' && event.id === requestId) {
    const usedLabel = streamingModelLabel || liveModelInfo.label;
    busy = false;
    streamingText = '';
    streamingUserPrompt = '';
    stagedImageThumb = null;
    stagedImageFlag = false;
    stagedFile = null;
    state = bridge ? JSON.parse(bridge.getState()) : state;
    if (state.history?.length) {
      turnModelBadges.set(state.history.length - 1, { label: usedLabel });
    }
    updateComposerButton();
    refreshSettings();
    setStageState('idle');
    return;
  }
  if (event.type === 'error') {
    if (event.service === 'text' || event.service === 'live') stopVoice();
    if (event.message) toast(event.message, 3600);
    if (event.service === 'text' || event.id === requestId) {
      busy = false;
      streamingText = '';
      streamingUserPrompt = '';
      updateComposerButton();
      renderChatMessages(false);
      setStageState('idle');
    }
    return;
  }
  if (event.type === 'speech' && !liveSession) {
    if (nativeLiveActive) {
      liveState(event.active ? 'speaking' : 'listening');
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
    const isNowActive = document.getElementById('live-orb-screen')?.dataset.liveState === 'idle';
    document.documentElement.dataset.liveActive = String(isNowActive);
    liveOrb?.show(isNowActive ? 'listening' : 'idle');
    return;
  }
  if (!hasGeminiKey()) {
    toast('Add your Gemini API key in Settings.', 2800);
    openSettings();
    return;
  }
  bridge.stopSpeech();
  liveUserCaption = '';
  liveTranscriptNeedsClear = true;
  liveHadConnected = false;
  triedNativeFallback = false;
  const session = new MyraaAudioSession({
    connection: {
      createSocket: () => new MobileLiveTransport(bridge, {
        isCameraOn: () => liveCameraOn(),
        onSetupComplete: () => {
          // Every (re)connect with camera on: fresh frame immediately, so
          // re-entering after X never leaves the model frame-blind (which
          // is what made it reach for the screen reader before).
          if (liveCameraStream) sendLiveCameraFrame(true);
        },
      }),
      outputVolume: currentVoiceVolume(),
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
    onStateChange: st => {
      if (liveSession !== session) return;
      liveState(st);
    },
    onTranscription: (role, text) => {
      if (!text) return;
      if (role === 'model') {
        livePendingModel += text;
        clearTimeout(liveThinkingTimer);
        queueModelTranscript(text);
      } else {
        flushModelTranscriptBatch();
        if (liveCameraStream) sendLiveCameraFrame();
        liveUserCaption = (liveUserCaption + text).slice(-240);
        livePendingUser = liveUserCaption;
        if (!liveMuted) liveOrb?.setUserCaption(liveUserCaption);
        // User finished speaking -> thinking ring until audio starts.
        clearTimeout(liveThinkingTimer);
        liveThinkingTimer = setTimeout(() => {
          if (liveSession && liveSession.getState() === 'listening') liveState('thinking');
        }, 850);
      }
    },
    onToolCall: (name, args, callback) => {
      const actionName = String((args as any)?.action || (args as any)?.name || name || 'action').replace(/_/g, ' ');
      liveOrb?.showToolPill(`⚙ ${actionName}`);
      const done = (result: Record<string, unknown>) => { liveOrb?.hideToolPill(); callback(result); };
      if (name === 'remember_fact') {
        let result: Record<string, unknown> = { status: 'rejected', message: 'Memory is unavailable.' };
        try {
          const parsed = JSON.parse(bridge?.rememberFact(String((args as any)?.fact || '')) || '{}');
          if (parsed.status) result = parsed;
        } catch { /* ignore */ }
        done(result);
        return;
      }
      if (name !== 'mobile_action') { done({ status: 'unsupported', message: 'That tool is unavailable on mobile.' }); return; }
      const redirect = screenReadGuard(liveCameraOn(), name, args as Record<string, unknown>);
      if (redirect) {
        // Camera on: never touch accessibility; give the model a fresh
        // frame and send it back to answer from the video.
        sendLiveCameraFrame(true);
        done(redirect);
        return;
      }
      setStageState('thinking');
      void runMobileAction(name, args).then(result => {
        if (result?.action && typeof args === 'object') void runMobileWithFollowUp;
        const shot = result?.data?.screenshotBase64;
        if (typeof shot === 'string' && shot.length > 0) {
          liveSession?.sendVideoFrame(shot);
          try { delete result.data.screenshotBase64; } catch { /* ignore */ }
        }
        done(result);
      });
    },
    onError: message => {
      if (!liveHadConnected && !triedNativeFallback && bridge?.startLiveNative) {
        triedNativeFallback = true;
        window.dispatchEvent(new CustomEvent('myraa:native-handoff'));
        if (liveSession === session) liveSession = null;
        try { session.disconnect(); } catch { /* ignore */ }
        nativeLiveActive = true;
        liveState('connecting');
        bridge.startLiveNative(crypto.randomUUID());
        return;
      }
      if (message) { toast(message, 3400); liveOrb?.showError(message); }
      stopVoice();
    },
  });
  liveSession = session;
  // Karaoke sync: transcript words reveal at their spoken moment.
  liveOrb?.setPlaybackClock(() => session.playbackClock());
  liveState('connecting');
  void session.connect(true);
}

// ---------- Event Wiring ----------
el('menu-toggle').onclick = () => { vibe(8); setDrawerOpen(true); };
el('model-switcher-btn').onclick = openModelPicker;
el('gemini-refresh').onclick = () => {
  if (!bridge?.refreshGeminiModels) { toast('Gemini model sync runs inside the Android app.'); return; }
  const btn = el<HTMLButtonElement>('gemini-refresh');
  btn.disabled = true;
  btn.textContent = 'Syncing…';
  bridge.refreshGeminiModels();
};
for (const portalBtn of document.querySelectorAll<HTMLButtonElement>('[data-portal-url]')) {
  portalBtn.onclick = () => {
    const url = portalBtn.dataset.portalUrl || '';
    if (!url) return;
    if (bridge?.openExternalUrl) {
      bridge.openExternalUrl(url);
    } else {
      toast(`Open in browser: ${url}`, 3200);
    }
  };
}
el('chat-minimize-btn').onclick = () => { vibe(6); setChatOpen(false); };
el('chat-clear-btn').onclick = () => {
  if (confirm('Clear conversation history on this device?')) {
    bridge?.clearHistory();
    turnModelBadges.clear();
    state = bridge ? JSON.parse(bridge.getState()) : { ...state, history: [] };
    renderChatMessages(false);
    renderSearchResults();
    toast('History cleared.', 1800);
  }
};
el('composer-camera').onclick = () => {
  vibe(10);
  if (!bridge?.openCamera) { toast('Camera capture runs inside the Android app.'); return; }
  bridge.openCamera();
};
el('composer-attach').onclick = () => {
  vibe(10);
  if (!bridge?.pickFile) { toast('File & photo attachment runs inside the Android app.'); return; }
  bridge.pickFile();
};
el('composer-send').onclick = sendTypedMessage;
{
  const sheet = el('composer-sheet');
  const plus = el<HTMLButtonElement>('composer-plus');
  const closeSheet = () => {
    sheet.hidden = true;
    plus.setAttribute('aria-expanded', 'false');
    plus.classList.remove('open');
  };
  plus.onclick = () => {
    vibe(8);
    const open = sheet.hidden;
    sheet.hidden = !open;
    plus.setAttribute('aria-expanded', String(open));
    plus.classList.toggle('open', open);
  };
  sheet.addEventListener('click', closeSheet);
  document.addEventListener('pointerdown', e => {
    if (!sheet.hidden && !(e.target as HTMLElement).closest('#composer-dock')) closeSheet();
  });
  el('composer-studio').onclick = () => {
    vibe(10);
    const dlg = el<HTMLDialogElement>('studio-dialog');
    if (!dlg.open) dlg.showModal();
  };
  el('composer-mic').onclick = () => { vibe(10); toggleVoiceMic(); };
  const overlay = el('composer-write-overlay');
  const writeInput = el<HTMLTextAreaElement>('composer-write-input');
  el('composer-expand').onclick = () => {
    writeInput.value = el<HTMLTextAreaElement>('chat-input').value;
    overlay.hidden = false;
    writeInput.focus();
  };
  el('composer-write-done').onclick = () => {
    const input = el<HTMLTextAreaElement>('chat-input');
    input.value = writeInput.value;
    overlay.hidden = true;
    autoResizeComposer();
    input.focus();
  };
  // Restore an unsent draft from the previous session.
  try {
    const draft = localStorage.getItem(COMPOSER_DRAFT_KEY);
    const input = el<HTMLTextAreaElement>('chat-input');
    if (draft && !input.value) {
      input.value = draft;
      autoResizeComposer();
    }
  } catch { /* storage unavailable */ }
  // Composer placeholder follows the selected language.
  const syncComposerLanguage = () => {
    const bn = (state.language || '').toLowerCase().startsWith('bn');
    el<HTMLTextAreaElement>('chat-input').placeholder = bn ? 'Jarvis-কে লেখো…' : 'Type to Jarvis…';
    el('composer-write-title').textContent = bn ? 'Jarvis-কে লেখো' : 'Write to Jarvis';
    el('composer-write-done').textContent = bn ? 'হয়ে গেছে' : 'Done';
  };
  syncComposerLanguage();
  el<HTMLSelectElement>('language').addEventListener('change', () => {
    window.setTimeout(syncComposerLanguage, 0);
  });
}
el<HTMLTextAreaElement>('chat-input').addEventListener('input', autoResizeComposer);
el<HTMLTextAreaElement>('chat-input').addEventListener('keydown', event => {
  const ke = event as KeyboardEvent;
  if (ke.key === 'Enter' && !ke.shiftKey) {
    ke.preventDefault();
    sendTypedMessage();
  }
});
el('drawer-close').onclick = () => setDrawerOpen(false);
el('drawer-backdrop').onclick = () => setDrawerOpen(false);
el('settings').onclick = openSettings;
el('drawer-new-chat').onclick = () => {
  vibe(8);
  flushLiveTurn();
  bridge?.newChat?.();
  reloadStateFromBridge();
  setDrawerOpen(false);
  setChatOpen(false);
  toast('New chat started.', 1400);
};
el('drawer-my-info').onclick = () => { vibe(8); openProfile(); };
el('profile-save').onclick = saveProfile;
for (const row of document.querySelectorAll<HTMLElement>('[data-settings-page]')) {
  row.onclick = () => showSettingsPage(row.dataset.settingsPage || null);
}
el('settings-back').onclick = () => {
  if (settingsSubpage) showSettingsPage(null);
  else el<HTMLDialogElement>('settings-panel').close();
};
el('settings-info').onclick = () => showSettingsPage('about');
el('settings-pro-open').onclick = () => showSettingsPage('pro');
el('memory-button').onclick = openMemory;
el('studio-button').onclick = openStudio;
el('wifi-button').onclick = openWifiVault;
el('mcp-button').onclick = openMcpDialog;
el('mcp-save-btn').onclick = () => {
  if (!bridge?.saveMcpServer) { el('mcp-status').textContent = 'MCP Servers run inside the Android app.'; return; }
  const name = el<HTMLInputElement>('mcp-name').value.trim();
  const url = el<HTMLInputElement>('mcp-url').value.trim();
  const token = el<HTMLInputElement>('mcp-token').value.trim();
  try {
    const res = JSON.parse(bridge.saveMcpServer(JSON.stringify({ name, url, token })) || '{}');
    if (res.message) el('mcp-status').textContent = String(res.message);
    if (res.ok) {
      el<HTMLInputElement>('mcp-name').value = '';
      el<HTMLInputElement>('mcp-url').value = '';
      el<HTMLInputElement>('mcp-token').value = '';
      vibe([10, 28, 10]);
    }
  } catch {
    el('mcp-status').textContent = 'Could not save MCP server.';
  }
};
el('wifi-open-settings').onclick = () => {
  if (!bridge?.openSystemWifiSettings) { toast('Open Phone Wi-Fi Settings inside the Android app.'); return; }
  bridge.openSystemWifiSettings();
};
el('wifi-pass-toggle').onclick = () => {
  const input = el<HTMLInputElement>('wifi-pass');
  const nextType = input.type === 'password' ? 'text' : 'password';
  input.type = nextType;
  el('wifi-pass-toggle').textContent = nextType === 'password' ? 'Show' : 'Hide';
};
el<HTMLSelectElement>('wifi-sec').addEventListener('change', () => {
  const isOpen = el<HTMLSelectElement>('wifi-sec').value === 'OPEN';
  const passInput = el<HTMLInputElement>('wifi-pass');
  passInput.disabled = isOpen;
  if (isOpen) passInput.value = '';
});
el('wifi-save-btn').onclick = () => {
  if (!bridge?.saveWifiNetwork) { el('wifi-status').textContent = 'Wi-Fi Vault runs inside the Android app.'; return; }
  const qrText = el<HTMLInputElement>('wifi-qr').value.trim();
  const ssid = el<HTMLInputElement>('wifi-ssid').value.trim();
  const password = el<HTMLInputElement>('wifi-pass').value;
  const security = el<HTMLSelectElement>('wifi-sec').value;
  const label = el<HTMLInputElement>('wifi-label').value.trim();
  const payload: Record<string, string> = qrText
    ? { qrText, label }
    : { ssid, password, security, label };
  try {
    const res = JSON.parse(bridge.saveWifiNetwork(JSON.stringify(payload)) || '{}');
    if (res.message) el('wifi-status').textContent = String(res.message);
    if (res.status === 'saved') {
      el<HTMLInputElement>('wifi-ssid').value = '';
      el<HTMLInputElement>('wifi-pass').value = '';
      el<HTMLInputElement>('wifi-pass').type = 'password';
      el('wifi-pass-toggle').textContent = 'Show';
      el<HTMLInputElement>('wifi-label').value = '';
      el<HTMLInputElement>('wifi-qr').value = '';
      vibe([10, 30, 10]);
    }
  } catch {
    el('wifi-status').textContent = 'Could not save Wi-Fi details.';
  }
};
el<HTMLDialogElement>('wifi-dialog').addEventListener('close', () => {
  clearRevealedWifi(false);
  el<HTMLInputElement>('wifi-pass').value = '';
  el<HTMLInputElement>('wifi-pass').type = 'password';
  el('wifi-pass-toggle').textContent = 'Show';
  el<HTMLInputElement>('wifi-qr').value = '';
});
el('studio-open-graph').onclick = () => {
  el<HTMLDialogElement>('studio-dialog').close();
  canvasHud?.open({ kind: 'graph', title: 'Math Function Grapher', items: ['sin(x)', 'x^2 - 4'] });
};
el('studio-open-web').onclick = () => {
  el<HTMLDialogElement>('studio-dialog').close();
  const url = bridge?.stageCanvasHtml?.(OFFLINE_HTML_STARTER) || '';
  canvasHud?.open({ kind: 'html', title: 'Jarvis Web Sandbox', content: OFFLINE_HTML_STARTER, previewUrl: url || undefined });
};
el('mcp-preset-github').onclick = () => {
  if (!bridge?.connectGitHubMcpPreset) {
    el<HTMLInputElement>('mcp-name').value = 'GitHub Official MCP';
    el<HTMLInputElement>('mcp-url').value = 'https://api.githubcopilot.com/mcp/';
    el('mcp-status').textContent = 'GitHub Official MCP pre-filled.';
    return;
  }
  const typedToken = el<HTMLInputElement>('mcp-token').value.trim();
  try {
    const res = JSON.parse(bridge.connectGitHubMcpPreset(typedToken) || '{}');
    if (res.message) el('mcp-status').textContent = String(res.message);
    if (res.ok) {
      el<HTMLInputElement>('mcp-token').value = '';
      vibe([10, 28, 10]);
    }
  } catch {
    el('mcp-status').textContent = 'Could not connect GitHub Official MCP.';
  }
};
el('mcp-preset-blender').onclick = () => {
  el<HTMLInputElement>('mcp-name').value = 'Blender MCP Bridge';
  el<HTMLInputElement>('mcp-url').value = 'https://your-blender-mcp-tunnel.example.com/mcp';
  el('mcp-status').textContent = 'Blender MCP preset filled — replace with your HTTPS tunnel URL and tap Save.';
};
function runSemanticSearch() {
  const q = el<HTMLInputElement>('semantic-search-input').value.trim();
  const list = el('semantic-results');
  list.replaceChildren();
  if (!q) { list.hidden = true; return; }
  if (!bridge?.querySemanticMemory) { list.hidden = true; el('memory-status').textContent = 'Semantic Vector Search runs inside the Android app.'; return; }
  try {
    const res = JSON.parse(bridge.querySemanticMemory(q) || '{}');
    const hits = Array.isArray(res.hits) ? res.hits : [];
    list.hidden = false;
    if (!hits.length) {
      const li = document.createElement('li');
      li.className = 'muted';
      li.textContent = 'No semantic memory matches found for that query.';
      list.appendChild(li);
      return;
    }
    for (const h of hits) {
      const li = document.createElement('li');
      const strong = document.createElement('strong');
      strong.textContent = `[${String(h.source || 'Memory')} · ${Math.round(Number(h.score || 0) * 100)}%] `;
      const span = document.createElement('span');
      span.textContent = String(h.text || '');
      li.append(strong, span);
      list.appendChild(li);
    }
  } catch {
    el('memory-status').textContent = 'Semantic search failed.';
  }
}
el('semantic-search-btn').onclick = runSemanticSearch;
el<HTMLInputElement>('semantic-search-input').addEventListener('keydown', event => {
  if ((event as KeyboardEvent).key === 'Enter') { event.preventDefault(); runSemanticSearch(); }
});
el('studio-open-real3d').onclick = () => {
  el<HTMLDialogElement>('studio-dialog').close();
  openReal3DModel('');
};
el('studio-open-earth3d').onclick = () => {
  el<HTMLDialogElement>('studio-dialog').close();
  const url = bridge?.stageCanvasHtml?.(EARTH_3D_FLIGHT_STUDIO_HTML) || '';
  canvasHud?.open({ kind: 'html', title: '3D Earth & Landmark Drone Flight', content: EARTH_3D_FLIGHT_STUDIO_HTML, previewUrl: url || undefined });
};
el('studio-open-molecule').onclick = () => {
  el<HTMLDialogElement>('studio-dialog').close();
  const url = bridge?.stageCanvasHtml?.(MOLECULE_3D_LAB_HTML) || '';
  canvasHud?.open({ kind: 'html', title: 'Live 3D Science & Molecule Lab', content: MOLECULE_3D_LAB_HTML, previewUrl: url || undefined });
};
el('studio-open-fluid').onclick = () => {
  el<HTMLDialogElement>('studio-dialog').close();
  const url = bridge?.stageCanvasHtml?.(FLUID_CIRCUIT_LAB_HTML) || '';
  canvasHud?.open({ kind: 'html', title: 'GPU Fluid & Live Circuit Lab', content: FLUID_CIRCUIT_LAB_HTML, previewUrl: url || undefined });
};
el('studio-open-architect').onclick = () => {
  el<HTMLDialogElement>('studio-dialog').close();
  const url = bridge?.stageCanvasHtml?.(ARCHITECT_MINDMAP_STUDIO_HTML) || '';
  canvasHud?.open({ kind: 'html', title: 'Principal Architect · 7-Branch Studio', content: ARCHITECT_MINDMAP_STUDIO_HTML, previewUrl: url || undefined });
};
el('studio-open-inspector3d').onclick = () => {
  el<HTMLDialogElement>('studio-dialog').close();
  const url = bridge?.stageCanvasHtml?.(PRO_3D_INSPECTION_STUDIO_HTML) || '';
  canvasHud?.open({ kind: 'html', title: 'Pro 360° 3D Inspection Studio', content: PRO_3D_INSPECTION_STUDIO_HTML, previewUrl: url || undefined });
};
el('studio-open-car3d').onclick = () => {
  el<HTMLDialogElement>('studio-dialog').close();
  const url = bridge?.stageCanvasHtml?.(OFFLINE_CAR_RACING_3D_STARTER) || '';
  canvasHud?.open({ kind: 'html', title: 'Turbo Apex 3D · 60 FPS Car Racer', content: OFFLINE_CAR_RACING_3D_STARTER, previewUrl: url || undefined });
};
el('studio-open-jet3d').onclick = () => {
  el<HTMLDialogElement>('studio-dialog').close();
  const url = bridge?.stageCanvasHtml?.(OFFLINE_FIGHTER_JET_3D_STARTER) || '';
  canvasHud?.open({ kind: 'html', title: 'Ace Falcon 3D · 60 FPS Fighter Jet', content: OFFLINE_FIGHTER_JET_3D_STARTER, previewUrl: url || undefined });
};
el('studio-open-hero3d').onclick = () => {
  el<HTMLDialogElement>('studio-dialog').close();
  const url = bridge?.stageCanvasHtml?.(OFFLINE_3D_HERO_ADVENTURE_STARTER) || '';
  canvasHud?.open({ kind: 'html', title: 'Super 3D Hero World · 60 FPS', content: OFFLINE_3D_HERO_ADVENTURE_STARTER, previewUrl: url || undefined });
};
el('studio-open-3d').onclick = () => {
  el<HTMLDialogElement>('studio-dialog').close();
  const url = bridge?.stageCanvasHtml?.(OFFLINE_3D_STARTER) || '';
  canvasHud?.open({ kind: 'html', title: 'Rapier 3D Physics Sandbox', content: OFFLINE_3D_STARTER, previewUrl: url || undefined });
};
el('studio-open-tone').onclick = () => {
  el<HTMLDialogElement>('studio-dialog').close();
  const url = bridge?.stageCanvasHtml?.(OFFLINE_TONE_SYNTH_STARTER) || '';
  canvasHud?.open({ kind: 'html', title: 'Tone.js Beat & Synth Studio', content: OFFLINE_TONE_SYNTH_STARTER, previewUrl: url || undefined });
};
el('studio-open-python').onclick = () => {
  el<HTMLDialogElement>('studio-dialog').close();
  const url = bridge?.stageCanvasPython?.(OFFLINE_PYTHON_STARTER) || '';
  canvasHud?.open({ kind: 'python', title: 'Pyodide Python 3 Lab', content: OFFLINE_PYTHON_STARTER, previewUrl: url || undefined });
};
el('studio-open-diagram').onclick = () => {
  el<HTMLDialogElement>('studio-dialog').close();
  canvasHud?.open({ kind: 'diagram', title: 'Jarvis Architecture Flowchart', content: OFFLINE_MERMAID_STARTER });
};
el('studio-open-math').onclick = () => {
  el<HTMLDialogElement>('studio-dialog').close();
  canvasHud?.open({ kind: 'math', title: 'KaTeX Formula Showcase', content: OFFLINE_KATEX_STARTER });
};
el('studio-open-map').onclick = () => {
  el<HTMLDialogElement>('studio-dialog').close();
  if (!bridge?.openMapLibre) { toast('3D Vector Map runs inside the Android app.'); return; }
  bridge.openMapLibre('');
};
el('pro-settings').onclick = () => {
  if (!bridge?.openProSettings) { toast('Jarvis Pro settings run inside the Android app.'); return; }
  bridge.openProSettings();
};

el<HTMLInputElement>('key').addEventListener('input', () => {
  const typed = sanitizeKeyInput(el<HTMLInputElement>('key').value);
  if (!typed) { refreshKeyStatus(); return; }
  const modelInput = el<HTMLInputElement>('model');
  if (modelInput.value && !isGeminiModel(modelInput.value)) modelInput.value = '';
  el('key-state').textContent = isGeminiKeyInput(typed)
    ? 'Gemini key detected · Best Gemini model will be auto-detected on Save.'
    : 'That does not look like a Gemini API key — add a Gemini key from Google AI Studio.';
});

const saveSettingsFromForm = () => {
  if (!bridge) { toast('Save settings in the installed Android app.'); return; }
  const typedKey = sanitizeKeyInput(el<HTMLInputElement>('key').value);
  let chosenModel = el<HTMLInputElement>('model').value.trim();
  if (chosenModel && !isGeminiModel(chosenModel)) {
    chosenModel = '';
    el<HTMLInputElement>('model').value = '';
  }
  settingsProgress(true, typedKey ? 'Verifying Gemini API key…' : 'Saving settings…');
  bridge.configure(JSON.stringify({
    key: typedKey,
    liveModel: el<HTMLInputElement>('live-model').value.trim(),
    model: chosenModel,
    quality: el<HTMLSelectElement>('quality').value,
    language: el<HTMLSelectElement>('language').value,
    spokenReplies: el<HTMLInputElement>('spoken').checked,
  }));
};
el('save').onclick = saveSettingsFromForm;
el('save-voice').onclick = saveSettingsFromForm;
el('save-appearance').onclick = saveSettingsFromForm;

el('check-connection').onclick = () => {
  if (!bridge) { toast('Check the connection in the installed Android app.'); return; }
  const typedKey = sanitizeKeyInput(el<HTMLInputElement>('key').value);
  let chosenModel = el<HTMLInputElement>('model').value.trim();
  if (chosenModel && !isGeminiModel(chosenModel)) {
    chosenModel = '';
    el<HTMLInputElement>('model').value = '';
  }
  settingsProgress(true, 'Verifying Gemini API key and model…');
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
    turnModelBadges.clear();
    state = bridge ? JSON.parse(bridge.getState()) : { ...state, history: [] };
    renderChatMessages(false);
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
function saveMemoryOrVault(raw: string) {
  const clean = raw.trim();
  if (!clean) return;
  if (activeVaultTab !== 'all' && activeVaultTab !== 'facts' && bridge?.saveVaultItem) {
    const amountMatch = /(?:₹|rs\.?\s*|টাকা\s*)(\d+(?:\.\d+)?)|(\d+(?:\.\d+)?)\s*(?:টাকা|rs|inr)/i.exec(clean);
    const amount = amountMatch ? Number(amountMatch[1] || amountMatch[2]) : undefined;
    const payload: Record<string, unknown> = { category: activeVaultTab, title: clean, detail: clean };
    if (amount !== undefined && !Number.isNaN(amount)) payload.amount = amount;
    bridge.saveVaultItem(JSON.stringify(payload));
    return;
  }
  remember(clean);
}
el('memory-add-2').onclick = () => { saveMemoryOrVault(el<HTMLInputElement>('memory-input-2').value); el<HTMLInputElement>('memory-input-2').value = ''; };
el<HTMLInputElement>('memory-input').addEventListener('keydown', event => {
  if ((event as KeyboardEvent).key === 'Enter') { event.preventDefault(); remember(el<HTMLInputElement>('memory-input').value); el<HTMLInputElement>('memory-input').value = ''; }
});
el<HTMLInputElement>('memory-input-2').addEventListener('keydown', event => {
  if ((event as KeyboardEvent).key === 'Enter') { event.preventDefault(); saveMemoryOrVault(el<HTMLInputElement>('memory-input-2').value); el<HTMLInputElement>('memory-input-2').value = ''; }
});
for (const tab of document.querySelectorAll<HTMLButtonElement>('#vault-tabs .vault-tab')) {
  tab.onclick = () => {
    activeVaultTab = tab.dataset.cat || 'all';
    for (const t of document.querySelectorAll<HTMLButtonElement>('#vault-tabs .vault-tab')) {
      t.classList.toggle('active', t === tab);
    }
    renderMemory();
  };
}
el<HTMLInputElement>('proactive-toggle').addEventListener('change', () => {
  const on = el<HTMLInputElement>('proactive-toggle').checked;
  bridge?.setProactiveMode?.(on);
  toast(on ? 'Proactive Brain enabled.' : 'Proactive Brain paused.', 2000);
});
function showProactiveAlert(ev: { title?: string; message?: string; ctaAction?: string; ctaLabel?: string }) {
  const card = el('proactive-card');
  el('proactive-title').textContent = ev.title || 'Proactive Jarvis';
  el('proactive-msg').textContent = ev.message || '';
  const cta = el('proactive-cta');
  cta.textContent = ev.ctaLabel || 'Open';
  cta.onclick = () => {
    card.classList.remove('show');
    clearTimeout(proactiveTimer);
    if (ev.ctaAction === 'battery') {
      void runMobileAction('mobile_action', { action: 'open_settings_panel', panel: 'battery' });
    } else if (ev.ctaAction === 'read_notifications') {
      void runMobileAction('mobile_action', { action: 'read_notifications', limit: 5 });
    } else if (ev.ctaAction === 'play_music') {
      void runMobileAction('mobile_action', { action: 'open_app', app: 'spotify' });
    }
  };
  el('proactive-dismiss').onclick = () => {
    card.classList.remove('show');
    clearTimeout(proactiveTimer);
  };
  card.classList.add('show');
  vibe([10, 35, 10]);
  clearTimeout(proactiveTimer);
  proactiveTimer = setTimeout(() => card.classList.remove('show'), 10000);
}
el('memory-clear').onclick = () => { if (confirm('Forget every remembered fact?')) bridge?.clearMemory(); };

const THEME_KEY = 'vishal.jarvis.theme';
const MOTION_KEY = 'vishal.jarvis.reduceMotion';
const VOLUME_KEY = 'vishal.jarvis.voiceVolume';

function currentVoiceVolume(): number {
  const fromStorage = Number(localStorage.getItem(VOLUME_KEY));
  if (!Number.isNaN(fromStorage) && localStorage.getItem(VOLUME_KEY) !== null) {
    return Math.max(0, Math.min(250, Math.round(fromStorage)));
  }
  const fromState = typeof state.voiceVolume === 'number' ? state.voiceVolume : 140;
  return Math.max(0, Math.min(250, Math.round(fromState)));
}

function applyVoiceVolume(percent: number, syncDevice = true) {
  const clamped = Math.max(0, Math.min(250, Math.round(percent)));
  el<HTMLInputElement>('voice-volume').value = String(clamped);
  el('volume-badge').textContent = clamped === 0 ? 'Muted' : `${clamped}%`;
  el('volume-status').textContent = clamped === 0 ? 'Muted' : clamped > 135 ? 'Boosted · Loud' : clamped >= 85 ? 'Normal' : 'Quiet';
  localStorage.setItem(VOLUME_KEY, String(clamped));
  state.voiceVolume = clamped;
  liveSession?.setOutputVolume(clamped);
  if (syncDevice) bridge?.setVoiceVolume?.(clamped);
}

el<HTMLInputElement>('voice-volume').addEventListener('input', () => {
  applyVoiceVolume(Number(el<HTMLInputElement>('voice-volume').value), true);
});
el('volume-down').onclick = () => {
  vibe(8);
  applyVoiceVolume(currentVoiceVolume() - 15, true);
};
el('volume-up').onclick = () => {
  vibe(8);
  applyVoiceVolume(currentVoiceVolume() + 15, true);
};

function applyTheme(value: string) {
  const resolved = value === 'system' ? (matchMedia('(prefers-color-scheme: light)').matches ? 'light' : 'dark') : value;
  const isLight = resolved === 'light';
  document.documentElement.dataset.theme = resolved;
  el<HTMLSelectElement>('theme').value = value;
  const meta = document.querySelector<HTMLMetaElement>('meta[name="theme-color"]');
  if (meta) meta.content = '#191919'; // home stage is always charcoal
  bridge?.setSystemBarTheme?.(isLight);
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

for (const id of ['settings-panel', 'memory-dialog', 'studio-dialog', 'wifi-dialog', 'mcp-dialog', 'model-picker-dialog', 'profile-dialog']) {
  const dialog = el<HTMLDialogElement>(id);
  dialog.addEventListener('click', event => { if (event.target === dialog) dialog.close(); });
}


document.addEventListener('visibilitychange', () => {
  if (document.hidden) stopLiveCamera();
  if (document.hidden && !backgroundLive && !permissionPrompt) stopVoice();
});
window.addEventListener('myraa:lifecycle', event => {
  const detail = (event as CustomEvent).detail;
  foreground = !!detail?.active; permissionPrompt = !!detail?.permissionPrompt; backgroundLive = !!detail?.backgroundLive;
  if (!foreground) stopLiveCamera();
  if (!foreground && !backgroundLive && !detail?.permissionPrompt) stopVoice();
  liveOrb?.setPaused(!foreground || chatOpen);
});
window.addEventListener('myraa:stop-live', () => { stopVoice(); setStageState('idle'); });
window.addEventListener('myraa:pause-live', event => {
  const paused = !!(event as CustomEvent)?.detail?.paused;
  liveSession?.setMuted(paused);
  liveMuted = paused;
  liveOrb?.setMuted(paused);
  // Muting the mic keeps the Live screen in its current state; only the
  // home stage (no overlay) falls back to idle.
  if (!liveSession && !nativeLiveActive) setStageState(paused ? 'idle' : 'listening');
});
window.addEventListener('pagehide', () => { stopVoice(); liveOrb?.dispose(); });
window.addEventListener('offline', () => { toast('Offline', 2500); });
window.__mobileDiagnostics = () => ({ audio: lastAudioDiag || {} });
window.MyraaNativeAudio = (payload, speech) => { liveSession?.ingestNativePcm(payload, !!speech); };

applyTheme(localStorage.getItem(THEME_KEY) || 'dark');
renderMyInfo();
applyVoiceVolume(currentVoiceVolume(), false);
const reduceMotion = localStorage.getItem(MOTION_KEY) === 'true';
el<HTMLInputElement>('reduce-motion').checked = reduceMotion;
document.documentElement.dataset.motion = reduceMotion ? 'reduced' : 'full';
canvasHud = new JarvisCanvas(el<HTMLDialogElement>('canvas-dialog'), {
  getLanguage: () => state.language || 'en-IN',
  onCopy: text => { bridge?.copyText(text); toast('Copied to clipboard.', 1800); },
  onShare: text => { bridge?.shareText(text); },
  onExportHtml: (title, html) => {
    if (bridge?.exportCanvasHtml) bridge.exportCanvasHtml(title, html);
    else bridge?.shareText(html);
  },
  onExportZip: (title, html) => {
    if (bridge?.exportCanvasZip) bridge.exportCanvasZip(title, html);
    else toast('ZIP export runs inside the Android app.', 2200);
  },
  onStageHtml: html => bridge?.stageCanvasHtml?.(html) || '',
  onStagePython: code => bridge?.stageCanvasPython?.(code) || '',
  onSavePng: (dataUrl, filename) => {
    if (bridge?.saveCanvasPng) bridge.saveCanvasPng(dataUrl, filename);
    else toast('Screenshot saved.', 1800);
  },
  onSaveVideo: (dataUrl, filename) => {
    if (bridge?.saveCanvasVideo) bridge.saveCanvasVideo(dataUrl, filename);
    else toast('Video saved.', 1800);
  },
  onLaunchAr: (glbUrl, title) => {
    if (bridge?.launchNativeArSceneViewer) bridge.launchNativeArSceneViewer(glbUrl, title);
    else toast('Native AR Scene Viewer runs inside the Android app.', 2200);
  },
  onStudio3dBridge: (reqId, action, payload) => {
    if (bridge?.studio3dBridgeCall) bridge.studio3dBridgeCall(reqId, action, JSON.stringify(payload || {}));
    else canvasHud?.deliver3dBridgeResult(reqId, { ok: false, message: '3D bridge runs inside the Android app.' });
  },
  onProjectsChanged: () => renderStudioVault(),
  onOpenChange: open => {
    const bar = document.getElementById('live-code-bar');
    const txt = document.getElementById('live-code-bar-text');
    if (bar && txt) {
      if (!open && activeLiveCodeJob) {
        txt.textContent = `${activeLiveCodeJob.stage === 'fixing' ? 'Auto-Fixing' : 'Live Coding'}: ${activeLiveCodeJob.title} · ${activeLiveCodeJob.lines} lines`;
        bar.hidden = false;
      } else {
        bar.hidden = true;
      }
    }
    liveOrb?.setPaused(open || chatOpen);
  },
  onCancelCoding: () => {
    bridge?.cancelCodingJob?.();
  },
  onRetryCoding: () => {
    bridge?.retryCodingJob?.();
  },
  onTalkWhileCoding: () => {
    // Keep Live Coding running in parallel while switching right back to Jarvis Voice!
    if (!nativeLiveActive && (!liveSession || liveSession.getState() === 'disconnected') && !busy) {
      toggleVoiceMic();
    }
  },
  onAutoFix: (title, html, errors) => {
    if (!bridge) { toast('Auto-Fix runs inside the Android app.'); return; }
    if (bridge.startCodingJob) {
      // Targeted patch against the full current HTML (spec = the error,
      // draft = the game): fixes only the broken place and preserves the
      // rest, instead of rewriting the whole game. Falls back to a full
      // rewrite in the engine only if the patch cannot apply.
      const spec = `Fix the runtime JavaScript error in "${title}".\nRuntime error(s):\n- ${errors.join('\n- ')}`;
      bridge.startCodingJob(title, spec, html, 'patch');
      return;
    }
    const snippet = html.length > 18000 ? `${html.slice(0, 18000)}\n<!-- truncated -->` : html;
    const prompt = `Fix the runtime JavaScript error in "${title}".\nRuntime error(s):\n- ${errors.join('\n- ')}\n\nCurrent HTML:\n${snippet}`;
    const id = crypto.randomUUID();
    requestId = id;
    busy = true;
    setStageState('thinking');
    bridge.chat(prompt, id);
  },
  onSelfTestFix: (title, html, prompt) => {
    if (!bridge) { toast('Auto-Fix runs inside the Android app.'); return; }
    if (bridge.startCodingJob) {
      // Self-test-before-delivery: the spec is the exact failure report
      // from running the preview, the draft is the full current HTML, and
      // patch mode fixes only the broken place. The redelivered build is
      // retested in Studio (bounded retries, then an honest failure).
      bridge.startCodingJob(title, prompt, html, 'patch');
      return;
    }
    const snippet = html.length > 18000 ? `${html.slice(0, 18000)}\n<!-- truncated -->` : html;
    const chatPrompt = `${prompt}\n\nCurrent HTML:\n${snippet}`;
    const id = crypto.randomUUID();
    requestId = id;
    busy = true;
    setStageState('thinking');
    bridge.chat(chatPrompt, id);
  },
  onModifyWithAi: (title, html, instruction) => {
    if (!bridge) { toast('AI modification runs inside the Android app.'); return; }
    // Intent routing: casual talk must not rebuild (or even touch) the
    // running game; only an explicit change starts a targeted patch.
    const intent = classifyGameIntent(instruction, { gameActive: true });
    if (intent === 'conversation') {
      toast('That sounded like chat, so I left the game unchanged. Ask for a specific change (e.g. "add rain") to edit it.', 3400);
      return;
    }
    if (bridge.startCodingJob) {
      if (intent === 'new-build') {
        bridge.startCodingJob(title, instruction, '', 'build');
      } else {
        // edit/fix: spec = the instruction, draft = the full current
        // HTML, so the engine patches only the right place.
        bridge.startCodingJob(title, instruction, html, 'patch');
      }
      return;
    }
    const snippet = html.length > 20000 ? `${html.slice(0, 20000)}\n<!-- truncated -->` : html;
    const prompt = `Modify my existing Canvas project "${title}" according to this request: "${instruction}". Preserve everything that already works and apply the requested upgrade cleanly with zero TODOs.\n\nCurrent HTML:\n${snippet}`;
    const id = crypto.randomUUID();
    requestId = id;
    busy = true;
    setStageState('thinking');
    bridge.chat(prompt, id);
  },
  onArchitectBuild: (title, prompt) => {
    if (!bridge) { toast('AI Architect Build runs inside the Android app.'); return; }
    if (bridge.startCodingJob) {
      bridge.startCodingJob(title, prompt, '', 'build');
      return;
    }
    const id = crypto.randomUUID();
    requestId = id;
    busy = true;
    setStageState('thinking');
    bridge.chat(prompt, id);
  },
});
document.getElementById('live-code-bar-open')?.addEventListener('click', () => {
  canvasHud?.reopenLiveCodeStream();
});
document.getElementById('live-code-bar-stop')?.addEventListener('click', () => {
  bridge?.cancelCodingJob?.();
});
renderStudioVault();
refreshSettings();
initLiveOrb();
initMayaHome({
  sendPrompt: text => {
    if (!text) return;
    const input = el<HTMLTextAreaElement>('chat-input');
    input.value = text;
    autoResizeComposer();
    sendTypedMessage();
  },
  toggleVoice: () => toggleVoiceMic(),
  openChat: () => setChatOpen(true),
  openDrawer: () => setDrawerOpen(true),
  openSettings: () => openSettings(),
  toast: (m, ms) => toast(m, ms),
  runAction: action => runMobileAction('mobile_action', action),
  getName: () => profileInfo().name || '',
  getLanguage: () => state.language || 'en-IN',
  getMemory: () => state.memory || [],
  getVault: () => state.vault || [],
  getRemindersCount: () => state.pro?.reminders || 0,
  copyText: text => bridge?.copyText(text),
});
{
  const pro = state.pro;
  if (pro) el('pro-status').textContent = `Proactive: ${pro.proactiveMode !== false ? 'on' : 'off'} · Busy Mode: ${pro.busyMode ? (pro.busyAutoReply ? 'on (auto-reply)' : 'on') : 'off'} · Vault: ${pro.vaultCount ?? 0} · Reminders: ${pro.reminders} · Notes: ${pro.notes}`;
}

// First-entry onboarding (profile + Gemini key), after language choice.
// Reuses My Info profile storage and the settings configure() key path
// (GeminiAccess validation + CredentialVault). Existing users with a key
// and profile are marked complete without ever seeing it.
function persistOnboardingCompleted() {
  state.onboardingCompleted = true;
  writeOnboardingCompleted();
  bridge?.setOnboardingCompleted?.(true);
}
function submitOnboardingApiKey(key: string): Promise<OnboardingKeyResult> {
  if (!bridge) return Promise.resolve({ ok: false });
  return new Promise(resolve => {
    const timer = setTimeout(() => {
      if (onboardingKeyWaiter !== settle) return;
      onboardingKeyWaiter = null;
      resolve({ ok: hasGeminiKey(), verified: state.keyVerified === true });
    }, 60000);
    const settle = (result: OnboardingKeyResult) => { clearTimeout(timer); resolve(result); };
    onboardingKeyWaiter = settle;
    // Preserve current settings; blank model lets native auto-detect the best.
    bridge.configure(JSON.stringify({
      key,
      model: '',
      liveModel: state.liveModel || 'gemini-3.1-flash-live-preview',
      quality: state.quality || 'low',
      language: state.language || 'en-IN',
      spokenReplies: state.spokenReplies === true,
    }));
  });
}
function maybeStartOnboarding() {
  const completed = state.onboardingCompleted === true || readOnboardingCompleted();
  const step = resolveOnboardingStep({
    languageSelected: state.languageSelected === true,
    onboardingCompleted: completed,
    hasKey: hasGeminiKey(),
    hasProfile: hasProfileInfo(profileInfo()),
  });
  if (step === 'language') return; // picker runs first, then calls back here
  if (step === 'done') {
    if (!completed) persistOnboardingCompleted(); // existing key + profile
    return;
  }
  mountOnboarding({
    language: state.language || 'en-IN',
    startStep: step,
    hasKey: hasGeminiKey(),
    initialProfile: profileInfo() as OnboardingProfile,
    saveProfile: info => {
      state.profile = info;
      if (bridge?.saveProfile) bridge.saveProfile(JSON.stringify(info));
      else localStorage.setItem(PROFILE_KEY, JSON.stringify(info));
      renderMyInfo();
    },
    openApiKeyPage: url => {
      if (bridge?.openExternalUrl) bridge.openExternalUrl(url);
      else window.open(url, '_blank', 'noopener');
    },
    submitApiKey: submitOnboardingApiKey,
    onComplete: () => persistOnboardingCompleted(),
  });
}

// First-launch language picker (shown once until a language is selected).
const LANGUAGES: Array<[string, string]> = [["en-IN", "English (India)"], ["en-US", "English (US)"], ["bn-IN", "Bengali · বাংলা"], ["hi-IN", "Hindi · हिन्दी"], ["ta-IN", "Tamil · தமிழ்"], ["te-IN", "Telugu · తెలుగు"], ["mr-IN", "Marathi · मराठी"], ["gu-IN", "Gujarati · ગુજરાતી"], ["kn-IN", "Kannada · ಕನ್ನಡ"], ["ml-IN", "Malayalam · മലയാളം"], ["pa-IN", "Punjabi · ਪੰਜਾਬੀ"], ["or-IN", "Odia · ଓଡ଼ିଆ"], ["as-IN", "Assamese · অসমীয়া"], ["ur-IN", "Urdu · اردو"], ["es-ES", "Spanish · Español"], ["fr-FR", "French · Français"], ["de-DE", "German · Deutsch"], ["ar-SA", "Arabic · العربية"], ["pt-BR", "Portuguese · Português"], ["ru-RU", "Russian · Русский"], ["ja-JP", "Japanese · 日本語"], ["ko-KR", "Korean · 한국어"], ["zh-CN", "Chinese · 中文"], ["it-IT", "Italian · Italiano"], ["nl-NL", "Dutch · Nederlands"], ["tr-TR", "Turkish · Türkçe"], ["id-ID", "Indonesian · Bahasa Indonesia"], ["vi-VN", "Vietnamese · Tiếng Việt"], ["th-TH", "Thai · ไทย"]];
if (!state.languageSelected) {
  const overlay = document.createElement('div');
  overlay.id = 'language-picker';
  overlay.setAttribute('role', 'dialog');
  overlay.setAttribute('aria-label', 'Choose your language');
  overlay.style.cssText = 'position:fixed;inset:0;z-index:9999;background:#191919;color:#f5f2ec;display:flex;flex-direction:column;padding:28px 20px;overflow:auto;font-family:system-ui,sans-serif';
  overlay.innerHTML = '<h1 style="font-size:26px;margin:12px 0 4px">Choose your language</h1>'
    + '<p style="color:#b8b0a4;margin:0 0 18px">VJ will speak and reply in this language. You can change it later in Settings.</p>'
    + '<div style="display:grid;grid-template-columns:1fr 1fr;gap:10px">'
    + LANGUAGES.map(([code, name]) => `<button type="button" data-lang="${code}" style="padding:14px 12px;border-radius:14px;border:1px solid rgba(255,140,0,.45);background:rgba(255,140,0,.10);color:#f5f2ec;font-size:15px;text-align:left;cursor:pointer">${name}</button>`).join('')
    + '</div>';
  document.body.appendChild(overlay);
  overlay.querySelectorAll('button[data-lang]').forEach(btn => btn.addEventListener('click', () => {
    const lang = (btn as HTMLElement).dataset.lang || 'en-IN';
    state.language = lang; state.languageSelected = true;
    const sel = document.getElementById('language') as HTMLSelectElement | null;
    if (sel) sel.value = lang;
    bridge?.setLanguage?.(lang);
    overlay.remove();
    maybeStartOnboarding();
  }));
} else {
  maybeStartOnboarding();
}
setTimeout(autoVoice, 900);
