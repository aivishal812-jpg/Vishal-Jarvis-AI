import './mobile.css';
import { MyraaAudioSession, type LiveState } from '../lib/audio';
import { MobileLiveTransport } from './LiveTransport';
import { parseMobileAction } from './actions';
import { LiveCloudOrb } from './LiveCloudOrb';
import { ICONS, type StageActivityState } from './visualizer';
import { JarvisCanvas, type CanvasPayload } from './JarvisCanvas';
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
import { REAL_3D_PBR_GLB_STUDIO_HTML } from './Real3DAssetStudio';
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
interface AppState {
  history: Turn[]; model: string; provider?: string; liveModel?: string; quality: string; language: string;
  keyConfigured: boolean; keyVerified?: boolean; spokenReplies?: boolean; floatingControlsAllowed?: boolean;
  ttsAvailable?: boolean; version?: string; memory?: MemoryFact[]; vault?: VaultItem[]; wifiVault?: WifiNetworkMeta[]; mcpServers?: McpServerMeta[]; permissions?: PermissionState;
  textScale?: number; voiceVolume?: number; safeGraphics?: boolean; pendingTasks?: number; pending?: Array<{id: string; text: string; status: string}>;
  lastFailedTask?: {id: string; text: string; message: string};
  pro?: {
    wakeWord?: boolean; wakeStatus?: string; busyMode?: boolean; busyAutoReply?: boolean; proactiveMode?: boolean;
    secureActions?: boolean; notificationAccess?: boolean; calendar?: boolean; homeCity?: string;
    fallbackModel?: string; reminders?: number; notes?: number; vaultCount?: number; imageAttached?: boolean;
    fileAttached?: { name: string; mime: string; sizeBytes?: number; sizeLabel: string; isPdf?: boolean } | null;
    hasGithubToken?: boolean; hasGithubPat?: boolean; hasOpenRouterToken?: boolean;
    hasHfToken?: boolean; hasSketchfabToken?: boolean;
    hasMeshyKey?: boolean; hasTripoKey?: boolean; hasRodinKey?: boolean;
    hasStudio3dKey?: boolean; hasCesiumKey?: boolean; maxRefreshHz?: number;
    dualBrainMoa?: boolean; dualBrainFailover?: boolean;
    dualBrainModel?: string; openrouterModel?: string; mem0ProfileCount?: number;
    omniEndpoint?: string; omniCompression?: boolean; omniTokensSaved?: number;
    activeSlot?: string; geminiAutoSwitch?: boolean; githubAutoSwitch?: boolean; openrouterAutoSwitch?: boolean; hasOpenAiToken?: boolean;
    geminiModels?: string[]; githubModels?: string[]; openrouterModels?: string[]; activeModelLabel?: string; effectiveProvider?: string;
  };
}
interface Bridge {
  getState(): string; configure(json: string): void; checkConnection(json: string): void; chat(text: string, id: string): void;
  startCodingJob?(title: string, spec: string, draft: string, mode: string): string; retryCodingJob?(): string; cancelCodingJob?(): void;
  cancel(): void; startLive(id: string): void; startLiveNative?(id: string): void; endLive(): void; renewLive?(id: string): void; speak(text: string): void; stopSpeech(): void;
  startNativeCapture?(): string; stopNativeCapture?(): void; audioDiagnostics?(): string;
  clearHistory(): void; clearKey(): void; openSettings(): void; mobileAction(id: string, name: string, args: string): void;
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
  saveDualBrainSettings?(json: string): string; verifyDualBrain?(): void; clearDualBrainTokens?(): void;
  querySemanticMemory?(query: string): string; fetchReal3dAsset?(prompt: string, engine: string): void;
  studio3dBridgeCall?(reqId: string, action: string, payloadJson: string): void;
  launchNativeArSceneViewer?(glbUrl: string, title: string): void;
  setProactiveMode?(enabled: boolean): void;
  requestPermission(name: string): void; setTextScale(percent: number): void; setVoiceVolume?(percent: number): void; setSystemBarTheme?(light: boolean): void; exportTranscript(): void; exportCanvasHtml?(title: string, html: string): void; exportCanvasZip?(title: string, html: string): void; stageCanvasHtml?(html: string): string; saveCanvasPng?(dataUrl: string, filename: string): void; saveCanvasVideo?(dataUrl: string, filename: string): void; shareTranscript(): void;
  pickImage?(): void; clearImage?(): void; openCamera?(): void; pickFile?(): void; clearFile?(): void;
  selectAiSlot?(slot: string, model: string, autoSwitch: boolean): string; refreshGeminiModels?(): void; syncAllLiveModels?(): void;
  openExternalUrl?(url: string): void;
  openProSettings?(): void; takeLaunchAction?(): string;
}
declare global {
  interface Window {
    MyraaNative?: Bridge; MyraaEvents?: (event: any) => void; __mobileDiagnostics?: () => unknown;
    __nativeActionResults?: Record<string, unknown>;
    MyraaNativeAudio?: (payload: string, speech: boolean) => void;
  }
}

const bridge = window.MyraaNative;
const fallbackState: AppState = { history: [], model: 'gemini-2.5-flash', provider: 'gemini', quality: 'low', language: 'bn-IN', keyConfigured: false, memory: [], permissions: { microphone: false, contacts: false, camera: false, notifications: false, overlay: false, phone: false, sms: false, accessibility: false } };
let state: AppState = bridge ? JSON.parse(bridge.getState()) : fallbackState;

let orb: LiveCloudOrb | null = null;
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
let liveModelInfo: { slot: string; provider: string; model: string; label: string; auto: boolean } = {
  slot: state.pro?.activeSlot || 'gemini',
  provider: state.pro?.activeSlot === 'openrouter' ? 'openrouter' : state.pro?.activeSlot === 'github' ? 'github' : (state.provider || 'gemini'),
  model: state.pro?.activeSlot === 'openrouter'
    ? (state.pro?.openrouterModel || 'openrouter/free')
    : state.pro?.activeSlot === 'github'
      ? (state.pro?.dualBrainModel || 'openai/gpt-4o')
      : (state.model || 'gemini-2.5-flash'),
  label: state.pro?.activeModelLabel || 'Gemini 2.5 Flash',
  auto: state.pro?.activeSlot === 'auto'
    ? true
    : state.pro?.activeSlot === 'openrouter'
      ? (state.pro?.openrouterAutoSwitch !== false)
      : state.pro?.activeSlot === 'github'
        ? (state.pro?.githubAutoSwitch !== false)
        : (state.pro?.geminiAutoSwitch !== false),
};
let streamingText = '';
let streamingUserPrompt = '';
let streamingModelLabel = '';
let streamingSlot = liveModelInfo.slot;
let stagedImageThumb: string | null = null;
let stagedImageFlag = state.pro?.imageAttached === true;
let stagedFile: { name: string; mime: string; sizeBytes?: number; sizeLabel: string; isPdf?: boolean } | null = state.pro?.fileAttached || null;
const turnModelBadges = new Map<number, { label: string; slot: string }>();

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

const GLASS_WAVE_SVG = `
  <div class="glass-wave-bg" aria-hidden="true">
    <svg class="glass-wave-svg" viewBox="0 0 420 900" preserveAspectRatio="xMidYMid slice">
      <defs>
        <linearGradient id="gw-d1" x1="0%" y1="0%" x2="100%" y2="100%">
          <stop offset="0%" stop-color="#7eb3ff" stop-opacity="0.16"/>
          <stop offset="50%" stop-color="#1b263d" stop-opacity="0.24"/>
          <stop offset="100%" stop-color="#ffffff" stop-opacity="0.06"/>
        </linearGradient>
        <linearGradient id="gw-d2" x1="100%" y1="0%" x2="0%" y2="100%">
          <stop offset="0%" stop-color="#ffffff" stop-opacity="0.11"/>
          <stop offset="48%" stop-color="#283854" stop-opacity="0.22"/>
          <stop offset="100%" stop-color="#05070c" stop-opacity="0.04"/>
        </linearGradient>
        <linearGradient id="gw-l1" x1="0%" y1="0%" x2="100%" y2="100%">
          <stop offset="0%" stop-color="#fffbf6" stop-opacity="0.86"/>
          <stop offset="52%" stop-color="#d4c0ac" stop-opacity="0.52"/>
          <stop offset="100%" stop-color="#b99e85" stop-opacity="0.34"/>
        </linearGradient>
        <linearGradient id="gw-l2" x1="100%" y1="10%" x2="0%" y2="95%">
          <stop offset="0%" stop-color="#a88c72" stop-opacity="0.34"/>
          <stop offset="48%" stop-color="#f7efe6" stop-opacity="0.72"/>
          <stop offset="100%" stop-color="#cbb49d" stop-opacity="0.46"/>
        </linearGradient>
      </defs>
      <g class="gw-dark">
        <path d="M-70,120 C85,30 230,220 490,95 L490,340 C260,445 100,255 -70,350 Z" fill="url(#gw-d1)"/>
        <path d="M-60,435 C120,315 265,555 480,415 L480,680 C280,795 115,575 -60,670 Z" fill="url(#gw-d2)"/>
        <ellipse cx="325" cy="185" rx="190" ry="118" transform="rotate(-24 325 185)" fill="url(#gw-d2)"/>
        <ellipse cx="95" cy="740" rx="220" ry="135" transform="rotate(18 95 740)" fill="url(#gw-d1)"/>
      </g>
      <g class="gw-light">
        <path d="M-70,110 C90,18 240,215 490,92 L490,350 C255,465 95,260 -70,360 Z" fill="url(#gw-l1)"/>
        <path d="M-60,445 C125,315 265,555 480,410 L480,685 C280,805 110,575 -60,675 Z" fill="url(#gw-l2)"/>
        <ellipse cx="310" cy="178" rx="185" ry="112" transform="rotate(-26 310 178)" fill="url(#gw-l2)"/>
        <ellipse cx="100" cy="735" rx="225" ry="132" transform="rotate(19 100 735)" fill="url(#gw-l1)"/>
      </g>
    </svg>
    <svg class="glass-wave-svg crisp-sheen" viewBox="0 0 420 900" preserveAspectRatio="xMidYMid slice">
      <g class="gw-dark" fill="none" stroke-linecap="round">
        <path d="M-40,175 C95,90 245,265 460,150" stroke="rgba(255,255,255,0.13)" stroke-width="2.2"/>
        <path d="M-40,510 C130,395 270,615 460,490" stroke="rgba(130,184,255,0.14)" stroke-width="2.5"/>
        <path d="M120,-20 C35,235 375,355 280,920" stroke="rgba(255,255,255,0.08)" stroke-width="1.8"/>
      </g>
      <g class="gw-light" fill="none" stroke-linecap="round">
        <path d="M-40,175 C95,90 245,265 460,150" stroke="rgba(255,252,248,0.78)" stroke-width="3"/>
        <path d="M-40,510 C130,395 270,615 460,490" stroke="rgba(255,251,246,0.72)" stroke-width="3.2"/>
        <path d="M120,-20 C35,235 375,355 280,920" stroke="rgba(166,138,110,0.28)" stroke-width="2.2"/>
      </g>
    </svg>
  </div>
`;

const app = document.querySelector('#app')!;
app.innerHTML = `
  ${GLASS_WAVE_SVG}

  <button id="menu-toggle" class="menu-trigger" aria-label="Menu" aria-expanded="false">${MENU_ICON}</button>

  <button id="model-switcher-btn" class="model-switcher-pill" aria-label="Switch active AI model" aria-haspopup="dialog">
    <span id="model-live-dot" class="model-live-dot" aria-hidden="true"></span>
    <span id="model-slot-tag" class="model-slot-tag">GEMINI</span>
    <span id="model-active-name" class="model-active-name">Gemini 2.5 Flash</span>
    <span class="model-chevron" aria-hidden="true">${CHEVRON_ICON}</span>
  </button>

  <button id="chat-toggle-btn" class="chat-toggle-trigger" aria-label="Toggle text chat panel" aria-pressed="false">${CHAT_ICON}</button>

  <div id="drawer-backdrop" class="drawer-backdrop" aria-hidden="true"></div>
  <nav id="nav-drawer" class="nav-drawer" aria-label="Controls">
    <div class="drawer-top">
      <span class="drawer-ghost-menu" aria-hidden="true">${MENU_ICON}</span>
      <button id="drawer-close" class="drawer-close" aria-label="Close menu">${ICONS.close}</button>
    </div>
    <div class="drawer-glass-card">
      <div class="drawer-group">
        <div class="drawer-row-head">
          ${ICONS.theme}
          <span>Brightness</span>
        </div>
        <button id="theme-button" class="brightness-switch" role="switch" aria-checked="false" aria-label="Toggle Dark and Warm Glass Light mode">
          <span class="switch-label">Dark</span>
          <span class="switch-pill-track">
            <span class="switch-knob" aria-hidden="true"></span>
            <span id="theme-pill" class="switch-pill-text">Dark</span>
          </span>
        </button>
      </div>

      <div class="drawer-group">
        <div class="drawer-row-head">
          ${ICONS.memory}
          <span>Memory</span>
        </div>
        <button id="memory-button" class="drawer-memory-btn" aria-label="Open Memory">
          <span class="memory-orb-left">
            <span class="memory-orb-ring" aria-hidden="true">${MEMORY_RING_ICON}</span>
            <span id="memory-count-inline" class="memory-inline-count">0</span>
          </span>
          <i id="memory-badge" class="drawer-badge">0</i>
        </button>
      </div>

      <div class="drawer-group">
        <div class="drawer-row-head">
          ${STUDIO_ICON}
          <span>Studio</span>
        </div>
        <button id="studio-button" class="drawer-memory-btn" aria-label="Open Coding and Math Studio">
          <span class="memory-orb-left">
            <span class="memory-orb-ring" aria-hidden="true">${STUDIO_ICON}</span>
            <span id="studio-count-inline" class="memory-inline-count">0</span>
          </span>
          <i id="studio-badge" class="drawer-badge">0</i>
        </button>
      </div>

      <div class="drawer-group">
        <div class="drawer-row-head">
          ${WIFI_ICON}
          <span>Wi-Fi Vault</span>
        </div>
        <button id="wifi-button" class="drawer-memory-btn" aria-label="Open Encrypted Wi-Fi Vault">
          <span class="memory-orb-left">
            <span class="memory-orb-ring" aria-hidden="true">${WIFI_ICON}</span>
            <span id="wifi-count-inline" class="memory-inline-count">0</span>
          </span>
          <i id="wifi-badge" class="drawer-badge">0</i>
        </button>
      </div>

      <div class="drawer-group">
        <div class="drawer-row-head">
          ${MCP_ICON}
          <span>MCP Tools</span>
        </div>
        <button id="mcp-button" class="drawer-memory-btn" aria-label="Open MCP Tool Servers">
          <span class="memory-orb-left">
            <span class="memory-orb-ring" aria-hidden="true">${MCP_ICON}</span>
            <span id="mcp-count-inline" class="memory-inline-count">0</span>
          </span>
          <i id="mcp-badge" class="drawer-badge">0</i>
        </button>
      </div>

      <button id="settings" class="drawer-settings-btn" aria-label="Settings">
        ${ICONS.settings}
        <span>Settings</span>
      </button>
    </div>
  </nav>

  <aside id="live-code-bar" class="live-code-bar" hidden role="status" aria-live="polite">
    <span class="live-pulse-dot active" aria-hidden="true"></span>
    <span id="live-code-bar-text" class="live-code-bar-text">Live Coding…</span>
    <button type="button" id="live-code-bar-open" class="live-code-bar-btn primary">Open Code</button>
    <button type="button" id="live-code-bar-stop" class="live-code-bar-btn danger" aria-label="Stop live coding">Stop</button>
  </aside>

  <main class="orb-stage" id="stage" data-stage-state="idle">
    <button id="voice" class="orb-button" aria-label="Tap to turn microphone on or off" aria-pressed="false">
      <span class="orb-ripple" aria-hidden="true"></span>
      <div id="avatar"></div>
    </button>
  </main>

  <section id="chat-sheet" class="chat-sheet" aria-label="Live AI conversation" aria-hidden="true">
    <header class="chat-sheet-head">
      <div class="chat-sheet-title-wrap">
        <span id="chat-sheet-slot-dot" class="model-live-dot" aria-hidden="true"></span>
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
    <div id="composer-bar" class="composer-bar">
      <button type="button" id="composer-camera" class="composer-icon-btn" aria-label="Take a photo with camera">${CAMERA_ICON}</button>
      <button type="button" id="composer-attach" class="composer-icon-btn" aria-label="Attach a file or image">${ATTACH_ICON}</button>
      <textarea id="chat-input" class="composer-input" rows="1" maxlength="6000" placeholder="Type to Jarvis…" aria-label="Type your message to AI"></textarea>
      <button type="button" id="composer-send" class="composer-send-btn" aria-label="Send message">${SEND_ICON}</button>
    </div>
  </footer>

  <div id="notice" class="toast" role="status" aria-live="polite"></div>

  <dialog id="model-picker-dialog" aria-label="Select AI Model and Slot">
    <div class="sheet-handle" aria-hidden="true"></div>
    <form method="dialog" class="dialog-heading">
      <h2>AI Model Switcher</h2>
      <button aria-label="Close model picker" value="close">${ICONS.close}</button>
    </form>
    <p class="muted">Select any live model directly or enable <strong>Auto · Live Server Best</strong> so Jarvis automatically switches to whichever server is running fast &amp; healthy.</p>

    <section class="slot-card slot-auto-card" id="slot-card-auto" data-slot="auto">
      <div class="slot-card-head">
        <div>
          <div class="slot-card-kicker">LIVE AUTO-FAILOVER ROUTER</div>
          <h3 class="slot-card-title">🌐 Auto · Live Server Best</h3>
        </div>
        <div class="slot-card-right">
          <span id="slot-auto-status" class="pill">Ready</span>
          <button type="button" id="slot-live-sync" class="slot-sync-btn" aria-label="Check live server models across all keys">↻ Check Live</button>
        </div>
      </div>
      <div id="slot-auto-list" class="slot-model-list">
        <button type="button" id="slot-auto-btn" class="slot-model-btn auto-opt">
          <div class="slot-opt-text">
            <strong>🌐 Auto-Select Live Running Server Model</strong>
            <small>Automatically routes &amp; switches across whichever live server (Gemini, OpenRouter Free/Claude/Grok, DeepSeek, GitHub) is running best</small>
          </div>
          <span id="slot-auto-check" class="slot-opt-check">Auto</span>
        </button>
      </div>
    </section>

    <section class="slot-card" id="slot-card-gemini" data-slot="gemini">
      <div class="slot-card-head">
        <div>
          <div class="slot-card-kicker">SLOT 1 · PRIMARY GATEWAY</div>
          <h3 class="slot-card-title">✦ Google Gemini</h3>
        </div>
        <div class="slot-card-right">
          <span id="slot-gemini-status" class="pill">Key Needed</span>
          <button type="button" id="slot-gemini-refresh" class="slot-sync-btn" aria-label="Sync models from primary API key">↻ Sync</button>
        </div>
      </div>
      <div id="slot-gemini-list" class="slot-model-list"></div>
    </section>

    <section class="slot-card" id="slot-card-openrouter" data-slot="openrouter">
      <div class="slot-card-head">
        <div>
          <div class="slot-card-kicker">SLOT 2 · 1-KEY ALL-MODELS HUB (CLAUDE, SONNET, GROK, DEEPSEEK)</div>
          <h3 class="slot-card-title">🧭 OpenRouter · All Models</h3>
        </div>
        <div class="slot-card-right">
          <span id="slot-openrouter-status" class="pill">Add Key</span>
        </div>
      </div>
      <div id="slot-openrouter-list" class="slot-model-list"></div>
    </section>

    <section class="slot-card" id="slot-card-github" data-slot="github">
      <div class="slot-card-head">
        <div>
          <div class="slot-card-kicker">SLOT 3 · 1 FREE GITHUB TOKEN → GPT-4.1, GROK 3 &amp; DEEPSEEK</div>
          <h3 class="slot-card-title">⚡ GitHub Models · Free Multi-Model</h3>
        </div>
        <div class="slot-card-right">
          <span id="slot-github-status" class="pill">PAT Needed</span>
        </div>
      </div>
      <div id="slot-github-list" class="slot-model-list"></div>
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

  <dialog id="settings-panel" aria-label="Settings">
    <div class="sheet-handle" aria-hidden="true"></div>
    <form method="dialog" class="dialog-heading"><h2>Settings</h2><button aria-label="Close settings" value="close">${ICONS.close}</button></form>
    <details open>
      <summary>Voice &amp; Sound <span id="volume-badge" class="pill">165%</span></summary>
      <div class="volume-head">
        <span>Speaking volume</span>
        <span id="volume-status" class="muted">Loud &amp; clear</span>
      </div>
      <div class="volume-row">
        <button type="button" id="volume-down" class="volume-step" aria-label="Decrease voice volume">−</button>
        <input id="voice-volume" class="volume-slider" type="range" min="0" max="250" step="5" value="140" aria-label="Voice volume">
        <button type="button" id="volume-up" class="volume-step" aria-label="Increase voice volume">+</button>
      </div>
      <p class="muted">Adjust how loudly Jarvis speaks (up to 250% boost with clean sound limiter).</p>
    </details>
    <details open>
      <summary>Connection &amp; 1-Key All-Models Setup</summary>
      <p class="muted"><strong>আলাদা আলাদা ৫টা API Key লাগবে না!</strong> মাত্র <strong>১টি Free Key</strong> (OpenRouter <code>sk-or-…</code> বা GitHub Token <code>ghp_…</code>) দিলেই Claude Sonnet 4, Grok 3, DeepSeek R1/V3 ও GPT-4.1 সরাসরি সুইচ করে চালাতে পারবেন।</p>
      <label>Primary AI Key (Gemini AIza… / Groq gsk_… / Grok xai-… / OpenAI / DeepSeek)<input id="key" type="password" autocomplete="off" placeholder="AIza…, gsk_…, xai-…, sk-… (leave blank to keep saved)"></label>
      <label>OpenRouter All-Models Key (optional 1-Key Hub · Claude, Grok, DeepSeek, Free Auto)<input id="openrouter-key" type="password" autocomplete="off" placeholder="sk-or-v1-… (1 key unlocks Claude Sonnet, Grok 3, DeepSeek &amp; Free Auto)"></label>
      <p id="key-state" class="muted"></p>
      <div class="key-guide-box">
        <div class="key-guide-title">কোথা থেকে ফ্রি API Key নেবেন? (1-Tap Official Links)</div>
        <p class="muted" style="margin:0">যে কোনো ১টি ফ্রি অ্যাকাউন্ট থেকে Key নিয়ে উপরে বসান—সব কী আপনার ফোনেই হার্ডওয়্যার-এনক্রিপ্টেড থাকবে:</p>
        <div class="key-guide-grid">
          <button type="button" class="key-portal-btn" data-portal-url="https://openrouter.ai/keys"><strong>🧭 OpenRouter (1-Key Hub)</strong><small>১টি ফ্রি Key-তেই Claude Sonnet, Grok 3, DeepSeek ও Free Auto</small></button>
          <button type="button" class="key-portal-btn" data-portal-url="https://github.com/settings/tokens"><strong>⚡ GitHub Models Token</strong><small>ফ্রি GitHub PAT-এ GPT-4o, GPT-4.1, Grok 3 ও DeepSeek</small></button>
          <button type="button" class="key-portal-btn" data-portal-url="https://aistudio.google.com/apikey"><strong>✦ Google AI Studio (Gemini)</strong><small>ফ্রি Gemini 2.5 Flash / Pro ও Live Voice Key</small></button>
          <button type="button" class="key-portal-btn" data-portal-url="https://console.groq.com/keys"><strong>🚀 Groq Cloud (Fast Free)</strong><small>আল্ট্রা-ফাস্ট Llama 4, Llama 3.3 ও Qwen ফ্রি Key</small></button>
        </div>
      </div>
      <label>Custom OmniRoute / OpenAI-Compatible HTTPS URL (optional)<input id="omni-endpoint" type="url" maxlength="320" autocomplete="off" placeholder="https://your-omniroute-gateway.com/v1 (leave blank for direct API)"></label>
      <label class="check"><input id="omni-compression" type="checkbox" checked> Smart Token Compression (RTK · cuts bloat &amp; saves quota)</label>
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
      <summary>Dual-Brain MoA &amp; GitHub Models <span id="dual-brain-pill" class="pill">Off</span></summary>
      <p class="muted">Connect a free GitHub Personal Access Token (PAT) as Brain #2 (GPT-4o / GPT-4.1 / Grok 3 / DeepSeek-R1). Both brains collaborate via Mixture-of-Agents (MoA) &amp; automatic failover, with offline local fallback. Tokens stay hardware-encrypted on-device.</p>
      <label>GitHub Models PAT (Brain #2)<input id="gh-token-input" type="password" autocomplete="off" placeholder="ghp_… or github_pat_… (leave blank to keep saved)"></label>
      <p class="muted">Fine-grained PAT হলে: GitHub → Settings → Developer settings → Fine-grained tokens → Account permissions → <strong>Models: Read-only</strong> অবশ্যই চালু করো, নাহলে GitHub Models 403 দেবে। Classic PAT (ghp_…) হলে আলাদা Models permission লাগে না।</p>
      <label>Brain #2 Model (GitHub Models Catalog)<select id="dual-brain-model">
        <option value="openai/gpt-4o">ChatGPT · OpenAI GPT-4o</option>
        <option value="openai/gpt-4.1">ChatGPT · OpenAI GPT-4.1</option>
        <option value="xai/grok-3">xAI · Grok 3</option>
        <option value="xai/grok-3-mini">xAI · Grok 3 Mini</option>
        <option value="deepseek/DeepSeek-V3-0324">DeepSeek · DeepSeek-V3</option>
        <option value="deepseek/DeepSeek-R1">DeepSeek · DeepSeek-R1 (Reasoning)</option>
        <option value="openai/gpt-4o-mini">ChatGPT · OpenAI GPT-4o Mini (Fast)</option>
      </select></label>
      <label>Hugging Face Token (optional · TRELLIS / Hunyuan3D-2)<input id="hf-token-input" type="password" autocomplete="off" placeholder="hf_… (optional for cloud AI-to-3D)"></label>
      <label>Sketchfab API Token (optional · direct .GLB download; Search is Free)<input id="sketchfab-token-input" type="password" autocomplete="off" placeholder="Sketchfab token (optional)"></label>
      <label>Meshy AI Key (optional · 4K PBR Text-to-3D)<input id="meshy-key-input" type="password" autocomplete="off" placeholder="msy_… (optional)"></label>
      <label>Tripo3D Key (optional · Fast Mobile .GLB)<input id="tripo-key-input" type="password" autocomplete="off" placeholder="tsk_… (optional)"></label>
      <label>Rodin / Hyper3D Key (optional)<input id="rodin-key-input" type="password" autocomplete="off" placeholder="Hyper3D Rodin key (optional)"></label>
      <label>3D AI Studio Key (optional · Hunyuan / Trellis Hub)<input id="studio3d-key-input" type="password" autocomplete="off" placeholder="3D AI Studio key (optional)"></label>
      <label>Cesium / Google 3D Tiles Key (optional)<input id="cesium-key-input" type="password" autocomplete="off" placeholder="Optional for Photorealistic 3D Earth Tiles"></label>
      <label class="check"><input id="dual-brain-moa" type="checkbox" checked> Dual-Brain MoA (Brain #2 reviews &amp; upgrades games/code/reasoning)</label>
      <label class="check"><input id="dual-brain-failover" type="checkbox" checked> Smart RouteLLM Failover (auto-switch to GitHub Models on quota/error)</label>
      <div class="button-row">
        <button type="button" id="dual-brain-save" class="primary">Save Pipeline &amp; 3D Keys</button>
        <button type="button" id="dual-brain-verify">Verify GitHub Brain</button>
        <button type="button" id="dual-brain-clear" class="danger">Clear</button>
      </div>
      <p id="dual-brain-status" class="muted" role="status" aria-live="polite"></p>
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
      <p class="muted">Autopilot, Interactive Canvas, Proactive Brain, Super-Memory Vault, Busy Mode, reminders, notes, weather &amp; daily briefing.</p>
      <label class="check"><input id="proactive-toggle" type="checkbox" checked> Proactive Brain (smart battery, audio &amp; urgent alerts)</label>
      <p class="muted" id="pro-status"></p>
      <div class="button-row"><button id="pro-settings" class="primary">Open Jarvis Pro settings</button></div>
    </details>

    <details>
      <summary>Advanced</summary>
      <label>Theme<select id="theme"><option value="dark">Dark (Liquid Glass)</option><option value="light">Warm Leather Glass</option><option value="system">System</option></select></label>
      <label>Text size<select id="text-size"><option value="85">Small</option><option value="100">Default</option><option value="115">Large</option><option value="130">Extra large</option><option value="140">Largest</option></select></label>
      <label class="check"><input id="reduce-motion" type="checkbox"> Reduce motion and animation</label>
      <p class="muted" id="diagnostics"></p>
      <p class="muted" id="about"></p>
    </details>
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
  if (p === 'openrouter') return 'OpenRouter';
  if (p === 'openai') return 'OpenAI';
  if (p === 'deepseek') return 'DeepSeek';
  if (p === 'mistral') return 'Mistral AI';
  if (p === 'custom') return 'OmniRoute Gateway';
  if (p === 'grok') return 'xAI Grok';
  if (p === 'groq') return 'Groq';
  if (p === 'github') return 'GitHub Models';
  if (p === 'gemini') return 'Google Gemini';
  const m = (model || '').toLowerCase();
  if (m.startsWith('anthropic/') || m.startsWith('google/') || m.startsWith('mistralai/') || m.startsWith('claude-')) return 'OpenRouter';
  if (m.startsWith('grok')) return 'xAI Grok';
  if (m === 'deepseek-chat' || m === 'deepseek-reasoner') return 'DeepSeek';
  if (m.startsWith('mistral') || m.startsWith('codestral')) return 'Mistral AI';
  if (m.startsWith('gpt-4') || m.startsWith('o1') || m.startsWith('o3') || m.startsWith('o4')) return 'OpenAI';
  if (m.startsWith('openai/') || m.startsWith('deepseek/') || m.startsWith('microsoft/')) return 'GitHub Models';
  if (m.startsWith('llama') || m.startsWith('meta-llama/') || m.startsWith('qwen') || m.startsWith('deepseek') || m.startsWith('mixtral') || m.startsWith('moonshotai/') || m.startsWith('gemma')) return 'Groq';
  return 'Google Gemini';
}

function sanitizeKeyInput(raw: string): string {
  let s = (raw || '').replace(/[\u200B-\u200D\uFEFF]/g, '').trim();
  if (!s) return '';
  const eqIdx = s.indexOf('=');
  if (eqIdx > 0) {
    const lhs = s.slice(0, eqIdx).trim();
    if (/^[A-Za-z0-9_.\s-]{2,40}$/.test(lhs) && /(key|token|pat|secret|groq|gemini|github|grok|xai|openrouter|openai|deepseek|mistral|api)/i.test(lhs)) {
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

type DetectedProvider = 'grok' | 'groq' | 'github' | 'gemini' | 'openrouter' | 'openai' | 'deepseek' | 'mistral' | 'custom';

function detectKeyProvider(key: string, customEndpoint = ''): DetectedProvider | null {
  const k = sanitizeKeyInput(key);
  if (!k) return null;
  if (k.startsWith('xai-')) return 'grok';
  if (k.startsWith('gsk_')) return 'groq';
  if (k.startsWith('ghp_') || k.startsWith('github_pat_') || k.startsWith('gho_')) return 'github';
  if (k.startsWith('AIza') || k.startsWith('AQ.')) return 'gemini';
  if (k.startsWith('sk-or-')) return 'openrouter';
  // A known vendor prefix wins over a saved Custom OmniRoute URL, otherwise
  // a stale custom endpoint hijacks every OpenAI key.
  if (k.startsWith('sk-proj-') || k.startsWith('sk-')) return 'openai';
  if (customEndpoint.trim()) return 'custom';
  return null;
}

function isModelForProvider(provider: DetectedProvider, model: string): boolean {
  const m = model.trim().toLowerCase();
  if (!m) return false;
  if (provider === 'gemini') return m.startsWith('gemini');
  if (provider === 'grok') return m.startsWith('grok');
  if (provider === 'openai') return !m.includes('/') && (m.startsWith('gpt-') || m.startsWith('o1') || m.startsWith('o3') || m.startsWith('o4'));
  if (provider === 'deepseek') return m.startsWith('deepseek-') && !m.includes('/');
  if (provider === 'mistral') return (m.startsWith('mistral') || m.startsWith('codestral') || m.startsWith('pixtral')) && !m.includes('/');
  if (provider === 'openrouter' || provider === 'custom') return true;
  if (provider === 'github') return m.includes('/');
  return !m.startsWith('gemini') && !m.startsWith('grok');
}

const GITHUB_SELECTIVE_META: Array<{ id: string; title: string; subtitle: string; badge: string }> = [
  { id: 'openai/gpt-4o', title: 'ChatGPT · GPT-4o', subtitle: 'Best all-round, vision & creative', badge: 'ChatGPT' },
  { id: 'openai/gpt-4.1', title: 'ChatGPT · GPT-4.1', subtitle: 'Flagship coding & structured logic', badge: 'GPT-4.1' },
  { id: 'xai/grok-3', title: 'xAI · Grok 3', subtitle: 'Sharp reasoning & bold analysis', badge: 'Grok 3' },
  { id: 'xai/grok-3-mini', title: 'xAI · Grok 3 Mini', subtitle: 'Fast analytical Grok replies', badge: 'Grok Mini' },
  { id: 'deepseek/DeepSeek-V3-0324', title: 'DeepSeek V3', subtitle: 'Fast coding, apps & Bengali/English', badge: 'DeepSeek' },
  { id: 'deepseek/DeepSeek-R1', title: 'DeepSeek R1', subtitle: 'Step-by-step math & deep reasoning', badge: 'Reasoning' },
  { id: 'openai/gpt-4o-mini', title: 'ChatGPT · GPT-4o Mini', subtitle: 'Ultra-fast everyday replies', badge: 'Fast' },
];

const OPENROUTER_HUB_META: Array<{ id: string; title: string; subtitle: string; badge: string }> = [
  { id: 'openrouter/free', title: '🌐 OpenRouter Free Auto', subtitle: 'Zero-cost live router across active free models', badge: 'FREE $0' },
  { id: 'anthropic/claude-sonnet-4', title: 'Claude Sonnet 4', subtitle: 'Latest Anthropic Sonnet for coding & writing', badge: 'Sonnet 4' },
  { id: 'anthropic/claude-3.7-sonnet', title: 'Claude 3.7 Sonnet', subtitle: 'Hybrid deep thinking & architecture', badge: 'Sonnet 3.7' },
  { id: 'anthropic/claude-3.5-haiku', title: 'Claude 3.5 Haiku', subtitle: 'Ultra-fast Anthropic Claude replies', badge: 'Haiku' },
  { id: 'x-ai/grok-3', title: 'xAI · Grok 3', subtitle: 'Flagship xAI Grok via 1 OpenRouter key', badge: 'Grok 3' },
  { id: 'x-ai/grok-3-mini', title: 'xAI · Grok 3 Mini', subtitle: 'Fast Grok reasoning', badge: 'Grok Mini' },
  { id: 'deepseek/deepseek-chat-v3-0324:free', title: 'DeepSeek V3 Free', subtitle: 'Strong coding & Bengali at $0', badge: 'FREE' },
  { id: 'deepseek/deepseek-r1:free', title: 'DeepSeek R1 Free', subtitle: 'Deep chain-of-thought reasoning at $0', badge: 'FREE' },
  { id: 'openai/gpt-4.1', title: 'OpenAI · GPT-4.1', subtitle: 'Precision instructions & engineering', badge: 'GPT-4.1' },
  { id: 'google/gemini-2.5-flash', title: 'Google · Gemini 2.5 Flash', subtitle: 'Fast multimodal generalist', badge: 'Gemini' },
  { id: 'mistralai/mistral-large-2411', title: 'Mistral Large', subtitle: 'Strong multilingual & tool use', badge: 'Mistral' },
];

function shortModelLabel(slot?: string, model?: string): string {
  const m = (model || '').trim();
  const low = m.toLowerCase();
  if (!m) {
    if (slot === 'github') return 'GPT-4o';
    if (slot === 'openrouter' || slot === 'custom') return 'OpenRouter Free';
    if (slot === 'openai') return 'GPT-4.1';
    if (slot === 'deepseek') return 'DeepSeek Chat';
    if (slot === 'mistral') return 'Mistral Large';
    if (slot === 'groq') return 'Llama 3.3 70B';
    if (slot === 'grok') return 'Grok 3 Mini';
    return 'Gemini 2.5 Flash';
  }
  if (low === 'openrouter/free') return 'OpenRouter Free';
  if (low.includes('claude-sonnet-4') || low.includes('claude-4-sonnet')) return 'Claude Sonnet 4';
  if (low.includes('claude-opus-4')) return 'Claude Opus 4';
  if (low.includes('claude-3.7-sonnet') || low.includes('claude-3-7-sonnet')) return 'Claude 3.7 Sonnet';
  if (low.includes('claude-3.5-sonnet') || low.includes('claude-3-5-sonnet')) return 'Claude 3.5 Sonnet';
  if (low.includes('claude-3.5-haiku') || low.includes('claude-3-5-haiku') || low.includes('claude-haiku')) return 'Claude Haiku';
  if (low === 'xai/grok-3' || low === 'x-ai/grok-3' || low === 'grok-3') return 'Grok 3';
  if (low === 'xai/grok-3-mini' || low === 'x-ai/grok-3-mini' || low === 'grok-3-mini') return 'Grok 3 Mini';
  if (low.includes('grok-2')) return 'Grok 2';
  if (low === 'gpt-4.1' || low === 'openai/gpt-4.1') return 'GPT-4.1';
  if (low === 'gpt-4.1-mini' || low === 'openai/gpt-4.1-mini') return 'GPT-4.1 Mini';
  if (low === 'gpt-4o' || low === 'openai/gpt-4o') return 'GPT-4o';
  if (low === 'gpt-4o-mini' || low === 'openai/gpt-4o-mini') return 'GPT-4o Mini';
  if (low === 'o4-mini' || low === 'openai/o4-mini') return 'o4-mini';
  if (low === 'o3-mini' || low === 'openai/o3-mini') return 'o3-mini';
  if (low === 'deepseek-chat') return 'DeepSeek Chat';
  if (low === 'deepseek-reasoner') return 'DeepSeek R1';
  if (low.includes('deepseek-r1')) return low.endsWith(':free') ? 'DeepSeek R1 Free' : 'DeepSeek R1';
  if (low.includes('deepseek-v3') || low.includes('deepseek-chat-v3')) return low.endsWith(':free') ? 'DeepSeek V3 Free' : 'DeepSeek V3';
  if (low.includes('mistral-large')) return 'Mistral Large';
  if (low.includes('codestral')) return 'Codestral';
  if (low.includes('mistral-small')) return 'Mistral Small';
  if (low.includes('llama-3.3-70b')) return 'Llama 3.3 70B';
  if (low.includes('llama-4-scout')) return 'Llama 4 Scout';
  if (low.includes('llama-4-maverick')) return 'Llama 4 Maverick';
  if (low.includes('qwen3-32b') || low.includes('qwen-3-32b')) return 'Qwen 3 32B';
  if (low.includes('gpt-oss-120b')) return 'GPT-OSS 120B';
  if (low.includes('llama-3.1-8b')) return 'Llama 3.1 8B';
  if (low.includes('/')) {
    const tail = m.split('/').pop() || m;
    return tail.endsWith(':free') ? `${tail.slice(0, -5)} Free` : tail;
  }
  if (low.startsWith('gemini-')) {
    return m
      .replace(/^gemini-/, 'Gemini ')
      .replace(/-preview.*$/, ' Preview')
      .replace(/-latest$/, '')
      .replace(/-/g, ' ')
      .replace(/\b([a-z])/g, c => c.toUpperCase());
  }
  return m;
}

function defaultSlot1ModelsFor(prov: string): string[] {
  switch (prov) {
    case 'openrouter':
      return ['openrouter/free', 'anthropic/claude-sonnet-4', 'anthropic/claude-3.7-sonnet', 'x-ai/grok-3', 'deepseek/deepseek-chat-v3-0324:free', 'deepseek/deepseek-r1:free', 'openai/gpt-4.1'];
    case 'custom':
      return ['anthropic/claude-sonnet-4', 'gpt-4.1', 'deepseek-chat', 'gemini-2.5-flash', 'mistral-large-latest'];
    case 'openai':
      return ['gpt-4.1', 'gpt-4o', 'o4-mini', 'gpt-4.1-mini', 'gpt-4o-mini', 'o3-mini'];
    case 'deepseek':
      return ['deepseek-chat', 'deepseek-reasoner'];
    case 'mistral':
      return ['mistral-large-latest', 'codestral-latest', 'mistral-small-latest'];
    case 'groq':
      return ['llama-3.3-70b-versatile', 'meta-llama/llama-4-scout-17b-16e-instruct', 'meta-llama/llama-4-maverick-17b-128e-instruct', 'qwen/qwen3-32b', 'llama-3.1-8b-instant'];
    case 'grok':
      return ['grok-3-mini', 'grok-3', 'grok-2-latest'];
    default:
      return ['gemini-2.5-flash', 'gemini-2.5-pro', 'gemini-2.5-flash-lite', 'gemini-2.0-flash'];
  }
}

function slotShortTag(prov: string): string {
  switch (prov) {
    case 'auto': return 'LIVE AUTO';
    case 'openrouter': return 'HUB';
    case 'openai': return 'OPENAI';
    case 'deepseek': return 'DEEPSEEK';
    case 'mistral': return 'MISTRAL';
    case 'custom': return 'OMNI';
    case 'groq': return 'GROQ';
    case 'grok': return 'GROK';
    case 'github': return 'GITHUB';
    default: return 'GEMINI';
  }
}

type AiSlot = 'auto' | 'openrouter' | 'github' | 'openai' | 'gemini';

function normalizeSlotName(raw?: string): AiSlot {
  const s = (raw || 'gemini').toLowerCase();
  if (s === 'auto') return 'auto';
  if (s === 'openrouter') return 'openrouter';
  if (s === 'github') return 'github';
  if (s === 'openai') return 'openai';
  return 'gemini';
}

function syncModelFromState() {
  const slot = normalizeSlotName(state.pro?.activeSlot);
  const slot1Prov = (state.provider || 'gemini').toLowerCase();
  const effectiveProv = slot === 'openrouter'
    ? 'openrouter'
    : slot === 'github'
      ? 'github'
      : slot === 'openai'
        ? 'openai'
        : slot === 'auto'
          ? (state.pro?.effectiveProvider || slot1Prov).toLowerCase()
          : slot1Prov;
  const model = slot === 'openrouter'
    ? (state.pro?.openrouterModel || 'openrouter/free')
    : slot === 'github'
      ? (state.pro?.dualBrainModel || 'openai/gpt-4o')
      : (state.model || defaultSlot1ModelsFor(slot1Prov)[0]);
  const auto = slot === 'auto'
    ? true
    : slot === 'openrouter'
      ? state.pro?.openrouterAutoSwitch !== false
      : slot === 'github'
        ? state.pro?.githubAutoSwitch !== false
        : state.pro?.geminiAutoSwitch !== false;
  if (!busy) {
    liveModelInfo = {
      slot,
      provider: effectiveProv,
      model,
      label: state.pro?.activeModelLabel || shortModelLabel(effectiveProv, model),
      auto,
    };
  }
}

function hasAnyAiKey(): boolean {
  return !!(state.keyConfigured || state.pro?.hasGithubToken || state.pro?.hasOpenRouterToken);
}

function selectSlot(slot: AiSlot, model: string, autoSwitch: boolean) {
  vibe(10);
  if (slot === 'auto' && !hasAnyAiKey() && bridge) {
    el<HTMLDialogElement>('model-picker-dialog').close();
    toast('প্রথমে Settings-এ যেকোনো ১টি Free Key (OpenRouter / GitHub / Gemini / Groq) যোগ করো।', 3200);
    openSettings();
    return;
  }
  if (slot === 'openrouter' && !state.pro?.hasOpenRouterToken && bridge) {
    el<HTMLDialogElement>('model-picker-dialog').close();
    toast('Settings → Connection-এ ১টি OpenRouter Key (sk-or-…) যোগ করলেই Claude, Grok ও DeepSeek চলবে।', 3200);
    openSettings();
    return;
  }
  if (slot === 'github' && !state.pro?.hasGithubToken && bridge) {
    el<HTMLDialogElement>('model-picker-dialog').close();
    toast('Add your GitHub PAT in Settings → Dual-Brain to activate GitHub Models.', 3000);
    openSettings();
    return;
  }
  if ((slot === 'gemini' || slot === 'openai') && !state.keyConfigured && !state.pro?.hasGithubToken && bridge) {
    el<HTMLDialogElement>('model-picker-dialog').close();
    toast('Add your Primary AI API key in Settings → Connection to activate Slot 1.', 3000);
    openSettings();
    return;
  }
  const slot1Prov = (state.provider || 'gemini').toLowerCase();
  if (bridge?.selectAiSlot) {
    try {
      const res = JSON.parse(bridge.selectAiSlot(slot, model, autoSwitch) || '{}');
      liveModelInfo = {
        slot,
        provider: String(res.provider || (slot === 'openrouter' ? 'openrouter' : slot === 'github' ? 'github' : slot === 'openai' ? 'openai' : slot1Prov)),
        model: String(res.model || model || liveModelInfo.model),
        label: String(res.label || shortModelLabel(slot === 'openrouter' ? 'openrouter' : slot === 'github' ? 'github' : slot === 'openai' ? 'openai' : slot1Prov, model)),
        auto: autoSwitch || slot === 'auto',
      };
    } catch { /* fallback below */ }
  } else {
    state.pro = {
      ...(state.pro || {}),
      activeSlot: slot,
      geminiAutoSwitch: (slot === 'gemini' || slot === 'openai') ? autoSwitch : state.pro?.geminiAutoSwitch,
      openrouterAutoSwitch: slot === 'openrouter' ? autoSwitch : state.pro?.openrouterAutoSwitch,
      githubAutoSwitch: slot === 'github' ? autoSwitch : state.pro?.githubAutoSwitch,
      openrouterModel: slot === 'openrouter' && model ? model : state.pro?.openrouterModel,
      dualBrainModel: slot === 'github' && model ? model : state.pro?.dualBrainModel,
    };
    if ((slot === 'gemini' || slot === 'openai') && model) state.model = model;
    liveModelInfo = {
      slot,
      provider: slot === 'openrouter' ? 'openrouter' : slot === 'github' ? 'github' : slot === 'openai' ? 'openai' : slot1Prov,
      model: model || liveModelInfo.model,
      label: shortModelLabel(slot === 'openrouter' ? 'openrouter' : slot === 'github' ? 'github' : slot === 'openai' ? 'openai' : slot1Prov, model),
      auto: autoSwitch || slot === 'auto',
    };
  }
  renderModelUI();
  el<HTMLDialogElement>('model-picker-dialog').close();
  const slotTitle = slot === 'auto'
    ? 'Live Server Auto'
    : slot === 'openrouter'
      ? 'OpenRouter Hub'
      : slot === 'github'
        ? 'GitHub Models'
        : slot === 'openai'
          ? 'OpenAI'
          : providerName(slot1Prov);
  toast(
    (autoSwitch || slot === 'auto')
      ? `${slotTitle} Auto-Switch ON · ${liveModelInfo.label}`
      : `Active model: ${liveModelInfo.label}`,
    2200
  );
}

function renderModelUI() {
  const slot = normalizeSlotName(liveModelInfo.slot);
  const slot1Prov = (state.provider || 'gemini').toLowerCase();
  const btn = document.getElementById('model-switcher-btn');
  const dot = document.getElementById('model-live-dot');
  const sheetDot = document.getElementById('chat-sheet-slot-dot');
  const slotTag = document.getElementById('model-slot-tag');
  const nameEl = document.getElementById('model-active-name');
  const sheetModel = document.getElementById('chat-sheet-model');

  const displayName = (liveModelInfo.auto || slot === 'auto') ? `Auto · ${liveModelInfo.label}` : liveModelInfo.label;
  if (btn) btn.dataset.slot = slot;
  if (dot) { dot.dataset.slot = slot; dot.classList.toggle('pulsing', busy); }
  if (sheetDot) { sheetDot.dataset.slot = slot; sheetDot.classList.toggle('pulsing', busy); }
  if (slotTag) {
    slotTag.textContent = slot === 'auto'
      ? 'LIVE AUTO'
      : slot === 'openrouter'
        ? 'HUB'
        : slot === 'github'
          ? 'GITHUB'
          : slot === 'openai'
            ? 'OPENAI'
            : slotShortTag(slot1Prov);
  }
  if (nameEl) nameEl.textContent = displayName;
  const slotGlyph = slot === 'auto' ? '🌐' : slot === 'openrouter' ? '🧭' : slot === 'github' ? '⚡' : '✦';
  if (sheetModel) sheetModel.textContent = `${slotGlyph} ${displayName}`;

  const autoCard = document.getElementById('slot-card-auto');
  const autoStatus = document.getElementById('slot-auto-status');
  const autoHeroBtn = document.getElementById('slot-auto-btn');
  const autoHeroCheck = document.getElementById('slot-auto-check');
  const gemCard = document.getElementById('slot-card-gemini');
  const orCard = document.getElementById('slot-card-openrouter');
  const ghCard = document.getElementById('slot-card-github');
  const gemStatus = document.getElementById('slot-gemini-status');
  const orStatus = document.getElementById('slot-openrouter-status');
  const ghStatus = document.getElementById('slot-github-status');
  const activeSavedSlot = normalizeSlotName(state.pro?.activeSlot || slot);
  const slot1Name = providerName(slot1Prov);

  if (autoCard) autoCard.classList.toggle('slot-active', activeSavedSlot === 'auto');
  if (autoHeroBtn) autoHeroBtn.classList.toggle('active', activeSavedSlot === 'auto');
  if (autoHeroCheck) autoHeroCheck.textContent = activeSavedSlot === 'auto' ? '✓ Live' : 'Auto';
  if (autoStatus) {
    autoStatus.textContent = activeSavedSlot === 'auto' ? 'Live Active ✓' : (hasAnyAiKey() ? 'Ready' : 'Add 1 Key');
  }
  if (gemCard) {
    gemCard.classList.toggle('slot-active', activeSavedSlot === 'gemini' || activeSavedSlot === 'openai');
    const titleStrong = gemCard.querySelector('.slot-card-title') || gemCard.querySelector('.slot-head div strong');
    const titleKicker = gemCard.querySelector('.slot-card-kicker');
    if (titleStrong) {
      titleStrong.textContent = `✦ ${slot1Name}`;
    }
    if (titleKicker) {
      titleKicker.textContent = `SLOT 1 · ${slotShortTag(slot1Prov)} GATEWAY`;
    }
  }
  if (orCard) orCard.classList.toggle('slot-active', activeSavedSlot === 'openrouter');
  if (ghCard) ghCard.classList.toggle('slot-active', activeSavedSlot === 'github');
  if (gemStatus) gemStatus.textContent = state.keyConfigured ? 'Connected ✓' : 'Add Key';
  if (orStatus) orStatus.textContent = state.pro?.hasOpenRouterToken ? 'Connected ✓' : '1 Key Hub';
  if (ghStatus) ghStatus.textContent = state.pro?.hasGithubToken ? 'Connected ✓' : 'Add PAT';

  // Slot 1: Primary API Key dynamic models (Gemini, OpenRouter, OpenAI, DeepSeek, Mistral, Groq, Grok, Custom OmniRoute)
  const gemList = document.getElementById('slot-gemini-list');
  if (gemList) {
    gemList.replaceChildren();
    const gemAuto = state.pro?.geminiAutoSwitch !== false;
    const isGemSlot = activeSavedSlot === 'gemini' || activeSavedSlot === 'openai';
    const slot1Slot: AiSlot = slot1Prov === 'openai' ? 'openai' : 'gemini';
    const autoBtn = document.createElement('button');
    autoBtn.type = 'button';
    autoBtn.className = `slot-model-btn auto-opt${isGemSlot && gemAuto ? ' active' : ''}`;
    const autoWrap = document.createElement('div');
    autoWrap.className = 'slot-opt-text';
    const autoStrong = document.createElement('strong');
    autoStrong.textContent = `✦ Auto-Switch (${slot1Name} Models)`;
    const autoSmall = document.createElement('small');
    autoSmall.textContent = `Automatically routes across your ${slot1Name} models with cooldown recovery`;
    autoWrap.append(autoStrong, autoSmall);
    const autoCheck = document.createElement('span');
    autoCheck.className = 'slot-opt-check';
    autoCheck.textContent = isGemSlot && gemAuto ? '✓' : 'Auto';
    autoBtn.append(autoWrap, autoCheck);
    autoBtn.onclick = () => selectSlot(slot1Slot, '', true);
    gemList.appendChild(autoBtn);

    const defaultSlot1Models = defaultSlot1ModelsFor(slot1Prov);
    const discovered = (state.pro?.geminiModels && state.pro.geminiModels.length > 0)
      ? state.pro.geminiModels
      : defaultSlot1Models;
    const currentGemModel = (state.model || defaultSlot1Models[0]).trim();
    for (const modelId of discovered) {
      const selected = isGemSlot && !gemAuto && currentGemModel === modelId;
      const item = document.createElement('button');
      item.type = 'button';
      item.className = `slot-model-btn${selected ? ' active' : ''}`;
      const textWrap = document.createElement('div');
      textWrap.className = 'slot-opt-text';
      const strong = document.createElement('strong');
      strong.textContent = shortModelLabel(slot1Prov, modelId);
      const small = document.createElement('small');
      small.textContent = modelId;
      textWrap.append(strong, small);
      const check = document.createElement('span');
      check.className = 'slot-opt-check';
      check.textContent = selected ? '✓' : '';
      item.append(textWrap, check);
      item.onclick = () => selectSlot(slot1Slot, modelId, false);
      gemList.appendChild(item);
    }
    if (!state.keyConfigured) {
      const setupBtn = document.createElement('button');
      setupBtn.type = 'button';
      setupBtn.className = 'slot-setup-btn';
      setupBtn.textContent = 'Add Primary Key (Gemini / Groq / Grok / OpenRouter) in Settings →';
      setupBtn.onclick = () => { el<HTMLDialogElement>('model-picker-dialog').close(); openSettings(); };
      gemList.appendChild(setupBtn);
    }
  }

  // Slot 2: 1-Key OpenRouter All-Models Hub (Free Auto, Claude Sonnet 4/3.7/Haiku, Grok 3, DeepSeek, GPT-4.1)
  const orList = document.getElementById('slot-openrouter-list');
  if (orList) {
    orList.replaceChildren();
    const orAuto = state.pro?.openrouterAutoSwitch !== false;
    const isOrSlot = activeSavedSlot === 'openrouter';
    const orAutoBtn = document.createElement('button');
    orAutoBtn.type = 'button';
    orAutoBtn.className = `slot-model-btn auto-opt${isOrSlot && orAuto ? ' active' : ''}`;
    const orAutoWrap = document.createElement('div');
    orAutoWrap.className = 'slot-opt-text';
    const orAutoStrong = document.createElement('strong');
    orAutoStrong.textContent = '🧭 Auto-Switch (All OpenRouter Models)';
    const orAutoSmall = document.createElement('small');
    orAutoSmall.textContent = '1 key auto-switches between OpenRouter Free, Claude Sonnet, Grok 3 & DeepSeek';
    orAutoWrap.append(orAutoStrong, orAutoSmall);
    const orAutoCheck = document.createElement('span');
    orAutoCheck.className = 'slot-opt-check';
    orAutoCheck.textContent = isOrSlot && orAuto ? '✓' : 'Auto';
    orAutoBtn.append(orAutoWrap, orAutoCheck);
    orAutoBtn.onclick = () => selectSlot('openrouter', '', true);
    orList.appendChild(orAutoBtn);

    const currentOrModel = (state.pro?.openrouterModel || 'openrouter/free').trim();
    const seenOr = new Set<string>();
    for (const meta of OPENROUTER_HUB_META) {
      seenOr.add(meta.id);
      const selected = isOrSlot && !orAuto && currentOrModel === meta.id;
      const item = document.createElement('button');
      item.type = 'button';
      item.className = `slot-model-btn${selected ? ' active' : ''}`;
      const textWrap = document.createElement('div');
      textWrap.className = 'slot-opt-text';
      const strong = document.createElement('strong');
      strong.textContent = meta.title;
      const small = document.createElement('small');
      small.textContent = meta.subtitle;
      textWrap.append(strong, small);
      const check = document.createElement('span');
      check.className = 'slot-opt-check';
      check.textContent = selected ? '✓' : meta.badge;
      item.append(textWrap, check);
      item.onclick = () => selectSlot('openrouter', meta.id, false);
      orList.appendChild(item);
    }
    for (const extraId of (state.pro?.openrouterModels || [])) {
      if (!extraId || seenOr.has(extraId)) continue;
      seenOr.add(extraId);
      const selected = isOrSlot && !orAuto && currentOrModel === extraId;
      const item = document.createElement('button');
      item.type = 'button';
      item.className = `slot-model-btn${selected ? ' active' : ''}`;
      const textWrap = document.createElement('div');
      textWrap.className = 'slot-opt-text';
      const strong = document.createElement('strong');
      strong.textContent = shortModelLabel('openrouter', extraId);
      const small = document.createElement('small');
      small.textContent = extraId;
      textWrap.append(strong, small);
      const check = document.createElement('span');
      check.className = 'slot-opt-check';
      check.textContent = selected ? '✓' : '';
      item.append(textWrap, check);
      item.onclick = () => selectSlot('openrouter', extraId, false);
      orList.appendChild(item);
    }
    if (!state.pro?.hasOpenRouterToken) {
      const setupBtn = document.createElement('button');
      setupBtn.type = 'button';
      setupBtn.className = 'slot-setup-btn';
      setupBtn.textContent = '1টি OpenRouter Key (sk-or-…) যোগ করুন → Claude, Grok, DeepSeek সব চলবে';
      setupBtn.onclick = () => { el<HTMLDialogElement>('model-picker-dialog').close(); openSettings(); };
      orList.appendChild(setupBtn);
    }
  }

  // Slot 3: GitHub Models (GPT-4o, GPT-4.1, Grok 3, DeepSeek V3 & R1)
  const ghList = document.getElementById('slot-github-list');
  if (ghList) {
    ghList.replaceChildren();
    const ghAuto = state.pro?.githubAutoSwitch !== false;
    const isGhSlot = activeSavedSlot === 'github';
    const autoBtn = document.createElement('button');
    autoBtn.type = 'button';
    autoBtn.className = `slot-model-btn auto-opt${isGhSlot && ghAuto ? ' active' : ''}`;
    const ghAutoWrap = document.createElement('div');
    ghAutoWrap.className = 'slot-opt-text';
    const ghAutoStrong = document.createElement('strong');
    ghAutoStrong.textContent = '⚡ Auto-Switch (GPT-4.1, Grok 3 & DeepSeek)';
    const ghAutoSmall = document.createElement('small');
    ghAutoSmall.textContent = '1 free GitHub token auto-switches GPT-4o, GPT-4.1, Grok 3 & DeepSeek R1';
    ghAutoWrap.append(ghAutoStrong, ghAutoSmall);
    const ghAutoCheck = document.createElement('span');
    ghAutoCheck.className = 'slot-opt-check';
    ghAutoCheck.textContent = isGhSlot && ghAuto ? '✓' : 'Auto';
    autoBtn.append(ghAutoWrap, ghAutoCheck);
    autoBtn.onclick = () => selectSlot('github', '', true);
    ghList.appendChild(autoBtn);

    const currentGhModel = (state.pro?.dualBrainModel || 'openai/gpt-4o').trim();
    const seenGh = new Set<string>();
    for (const meta of GITHUB_SELECTIVE_META) {
      seenGh.add(meta.id);
      const selected = isGhSlot && !ghAuto && currentGhModel === meta.id;
      const item = document.createElement('button');
      item.type = 'button';
      item.className = `slot-model-btn${selected ? ' active' : ''}`;
      const textWrap = document.createElement('div');
      textWrap.className = 'slot-opt-text';
      const strong = document.createElement('strong');
      strong.textContent = meta.title;
      const small = document.createElement('small');
      small.textContent = meta.subtitle;
      textWrap.append(strong, small);
      const check = document.createElement('span');
      check.className = 'slot-opt-check';
      check.textContent = selected ? '✓' : meta.badge;
      item.append(textWrap, check);
      item.onclick = () => selectSlot('github', meta.id, false);
      ghList.appendChild(item);
    }
    for (const extraGh of (state.pro?.githubModels || [])) {
      if (!extraGh || seenGh.has(extraGh)) continue;
      seenGh.add(extraGh);
      const selected = isGhSlot && !ghAuto && currentGhModel === extraGh;
      const item = document.createElement('button');
      item.type = 'button';
      item.className = `slot-model-btn${selected ? ' active' : ''}`;
      const textWrap = document.createElement('div');
      textWrap.className = 'slot-opt-text';
      const strong = document.createElement('strong');
      strong.textContent = shortModelLabel('github', extraGh);
      const small = document.createElement('small');
      small.textContent = extraGh;
      textWrap.append(strong, small);
      const check = document.createElement('span');
      check.className = 'slot-opt-check';
      check.textContent = selected ? '✓' : '';
      item.append(textWrap, check);
      item.onclick = () => selectSlot('github', extraGh, false);
      ghList.appendChild(item);
    }
    if (!state.pro?.hasGithubToken) {
      const setupBtn = document.createElement('button');
      setupBtn.type = 'button';
      setupBtn.className = 'slot-setup-btn';
      setupBtn.textContent = '1টি ফ্রি GitHub PAT যোগ করুন → GPT-4.1, Grok 3 ও DeepSeek';
      setupBtn.onclick = () => { el<HTMLDialogElement>('model-picker-dialog').close(); openSettings(); };
      ghList.appendChild(setupBtn);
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
  const toggleBtn = document.getElementById('chat-toggle-btn');
  if (toggleBtn) {
    toggleBtn.classList.toggle('active', open);
    toggleBtn.setAttribute('aria-pressed', String(open));
  }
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
    empty.innerHTML = '<strong>Type, snap a photo, or attach any file</strong><small>Switch between Google Gemini (Slot 1) and GitHub ChatGPT/DeepSeek (Slot 2) from the top bar anytime.</small>';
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
        badge.className = `chat-model-badge slot-${badgeMeta.slot}`;
        const badgeGlyph = badgeMeta.slot === 'auto' ? '🌐' : badgeMeta.slot === 'openrouter' ? '🧭' : badgeMeta.slot === 'github' ? '⚡' : '✦';
        badge.textContent = `${badgeGlyph} ${badgeMeta.label}`;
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
    const slotNow = streamingSlot || liveModelInfo.slot;
    const labelNow = streamingModelLabel || liveModelInfo.label;
    activeBadge.className = `chat-model-badge slot-${slotNow}`;
    const streamGlyph = slotNow === 'auto' ? '🌐' : slotNow === 'openrouter' ? '🧭' : slotNow === 'github' ? '⚡' : '✦';
    activeBadge.textContent = `${streamGlyph} ${labelNow} · live`;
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

function autoResizeComposer() {
  const input = document.getElementById('chat-input') as HTMLTextAreaElement | null;
  if (!input) return;
  input.style.height = 'auto';
  input.style.height = `${Math.min(112, Math.max(40, input.scrollHeight))}px`;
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

  if (!bridge) {
    const promptShown = text || (stagedFile ? `[File: ${stagedFile.name}]` : '[Photo attached]');
    state.history = [...(state.history || []), { role: 'user', text: promptShown }, { role: 'model', text: `Preview mode (${liveModelInfo.label}): "${promptShown}" received.` }];
    turnModelBadges.set(state.history.length - 1, { label: liveModelInfo.label, slot: liveModelInfo.slot });
    input.value = '';
    autoResizeComposer();
    setChatOpen(true);
    renderChatMessages(true);
    return;
  }
  if (!hasAnyAiKey()) {
    toast('Add at least 1 Free Key (OpenRouter / GitHub PAT / Gemini / Groq) in Settings first.', 3000);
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
  streamingSlot = liveModelInfo.slot;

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
  const badge = el('memory-badge');
  badge.textContent = String(totalCount);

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
  el<HTMLInputElement>('model').value = state.model;
  el<HTMLInputElement>('omni-endpoint').value = state.pro?.omniEndpoint || '';
  el<HTMLInputElement>('omni-compression').checked = state.pro?.omniCompression !== false;
  el<HTMLInputElement>('live-model').value = state.liveModel || 'gemini-3.1-flash-live-preview';
  el<HTMLSelectElement>('quality').value = state.quality;
  el<HTMLSelectElement>('language').value = state.language;
  el<HTMLInputElement>('spoken').checked = state.spokenReplies === true;
  el<HTMLInputElement>('proactive-toggle').checked = state.pro?.proactiveMode !== false;
  el<HTMLSelectElement>('text-size').value = String(state.textScale || 100);
  const ghReady = state.pro?.hasGithubToken === true;
  el('dual-brain-pill').textContent = ghReady ? (state.pro?.dualBrainMoa !== false ? 'MoA On' : 'Backup') : 'Off';
  el<HTMLSelectElement>('dual-brain-model').value = state.pro?.dualBrainModel || 'openai/gpt-4o';
  el<HTMLInputElement>('dual-brain-moa').checked = state.pro?.dualBrainMoa !== false;
  el<HTMLInputElement>('dual-brain-failover').checked = state.pro?.dualBrainFailover !== false;
  const cloud3dReady = [
    state.pro?.hasHfToken ? 'HF 3D ✓' : '',
    state.pro?.hasSketchfabToken ? 'Sketchfab ✓' : '',
    state.pro?.hasMeshyKey ? 'Meshy ✓' : '',
    state.pro?.hasTripoKey ? 'Tripo3D ✓' : '',
    state.pro?.hasRodinKey ? 'Rodin ✓' : '',
    state.pro?.hasStudio3dKey ? '3D AI Studio ✓' : '',
    state.pro?.hasCesiumKey ? 'Cesium 3D ✓' : ''
  ].filter(Boolean).join(' · ');
  const hzNote = state.pro?.maxRefreshHz ? ` · Display ${state.pro.maxRefreshHz}Hz` : '';
  el('dual-brain-status').textContent = ghReady
    ? `GitHub Models Brain #2 ✓ (${state.pro?.dualBrainModel || 'openai/gpt-4o'})${cloud3dReady ? ' · ' + cloud3dReady : ''}${hzNote}`
    : (cloud3dReady ? `3D Cloud Keys active: ${cloud3dReady}${hzNote}` : `Paste optional GitHub PAT or 3D Studio API keys (Sketchfab Search, PubChem 3D & Showrooms work free without keys!)${hzNote}`);
  el('about').textContent = `Vishal Jarvis for Android ${state.version || ''} · com.myraa.mobile`.trim();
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
  const label = providerName(state.provider, state.model);
  const savedTok = state.pro?.omniTokensSaved ? ` · ~${state.pro.omniTokensSaved.toLocaleString()} tokens saved` : '';
  const extras: string[] = [];
  if (state.pro?.hasOpenRouterToken) extras.push('OpenRouter Hub ✓');
  if (state.pro?.hasGithubToken) extras.push('GitHub Models ✓');
  const extraTxt = extras.length ? ` · ${extras.join(' · ')}` : '';
  el('key-state').textContent = state.keyConfigured
    ? `Saved ${label} key · Model: ${state.model}. ${state.keyVerified ? 'Verified ✓' : 'Tap Check key & model.'}${extraTxt}${savedTok}`
    : (extras.length
      ? `Active Gateways: ${extras.join(' · ')}${savedTok}`
      : 'উপরে মাত্র ১টি Free Key (OpenRouter sk-or-… বা GitHub ghp_… বা Gemini/Groq) দিন—সব মডেল সুইচ করে চালাতে পারবেন।');
}

function settingsProgress(active: boolean, message: string) {
  el('settings-status').textContent = message;
  for (const control of document.querySelectorAll<HTMLInputElement | HTMLSelectElement | HTMLButtonElement>('#settings-panel input:not(#voice-volume),#settings-panel select,#save,#check-connection')) control.disabled = active;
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

function initOrb() {
  orb?.dispose();
  const host = el('avatar');
  orb = new LiveCloudOrb(host, {
    safeMode: !!state.safeGraphics,
    quality: state.quality || 'low',
  });
  const box = host.getBoundingClientRect();
  orb.resize(box.width || 280, box.height || 280);
  if (foreground && !document.hidden) orb.start();
}

function liveState(value: LiveState | 'thinking') {
  if (value === 'listening' || value === 'speaking') liveHadConnected = true;
  else if (value === 'disconnected') liveHadConnected = false;
  const active = value !== 'disconnected';
  el('voice').setAttribute('aria-pressed', String(active));
  const stage: StageActivityState = value === 'speaking'
    ? 'speaking'
    : value === 'listening'
      ? 'listening'
      : (value === 'connecting' || value === 'thinking')
        ? 'thinking'
        : 'idle';
  setStageState(stage);
  orb?.setFrameInput({
    activity: stage === 'speaking' ? 'talking' : stage,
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
  if (event.type === 'canvas' && event.payload) {
    vibe([10, 28, 10]);
    canvasHud?.open(event.payload as Partial<CanvasPayload>);
    return;
  }
  if (event.type === 'proactive-alert') {
    showProactiveAlert(event);
    return;
  }
  if (event.type === 'tool-result') {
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
  if (event.type === 'dual-brain') {
    if (event.state) state = event.state;
    refreshSettings();
    if (event.message) {
      el('dual-brain-status').textContent = String(event.message);
      toast(String(event.message), 2800);
    }
    return;
  }
  if (event.type === 'model-active') {
    const slot = normalizeSlotName(String(event.slot || event.provider || liveModelInfo.slot || 'gemini'));
    const model = String(event.model || liveModelInfo.model || '');
    const label = String(event.label || shortModelLabel(String(event.provider || slot), model));
    const auto = event.auto !== undefined ? !!event.auto : (slot === 'auto' || liveModelInfo.auto);
    liveModelInfo = { slot, provider: String(event.provider || slot), model, label, auto };
    if (busy) {
      streamingModelLabel = label;
      streamingSlot = slot;
      renderChatMessages(false);
    }
    renderModelUI();
    return;
  }
  if (event.type === 'gemini-models') {
    if (event.state) state = event.state;
    const syncBtn = document.getElementById('slot-gemini-refresh') as HTMLButtonElement | null;
    if (syncBtn) { syncBtn.disabled = false; syncBtn.textContent = '↻ Sync'; }
    const liveSyncBtn = document.getElementById('slot-live-sync') as HTMLButtonElement | null;
    if (liveSyncBtn) { liveSyncBtn.disabled = false; liveSyncBtn.textContent = '↻ Check Live'; }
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
      toast(`“${title}” রেডি — Live Preview ও Code দুটোই খোলা!`, 2600);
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
    settingsProgress(event.status === 'checking', event.message || '');
    if (event.state) {
      state = event.state;
      renderMemory();
      renderPermissions();
      if (event.status === 'saved' || event.status === 'cleared') {
        el<HTMLInputElement>('key').value = '';
        const orIn = document.getElementById('openrouter-key') as HTMLInputElement | null;
        if (orIn) orIn.value = '';
        const ghIn = document.getElementById('gh-token-input') as HTMLInputElement | null;
        if (ghIn) ghIn.value = '';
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
        orb?.setQuality(state.quality || 'low', !!state.safeGraphics);
        el<HTMLDialogElement>('settings-panel').close();
        toast(event.message || 'Settings saved.', 2200);
      } else if (event.status === 'error' && event.message) {
        toast(String(event.message), 4200);
      }
    } else if (event.status === 'error' && event.message) {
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
    const usedSlot = streamingSlot || liveModelInfo.slot;
    busy = false;
    streamingText = '';
    streamingUserPrompt = '';
    stagedImageThumb = null;
    stagedImageFlag = false;
    stagedFile = null;
    state = bridge ? JSON.parse(bridge.getState()) : state;
    if (state.history?.length) {
      turnModelBadges.set(state.history.length - 1, { label: usedLabel, slot: usedSlot });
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
  if (!hasAnyAiKey()) {
    toast('Settings থেকে যেকোনো ১টি Free Key (OpenRouter / GitHub / Gemini / Groq) যোগ করো।', 2800);
    openSettings();
    return;
  }
  bridge.stopSpeech();
  liveHadConnected = false;
  triedNativeFallback = false;
  const activeSlot = normalizeSlotName(state.pro?.activeSlot || liveModelInfo.slot);
  const effectiveProv = (state.pro?.effectiveProvider || liveModelInfo.provider || state.provider || '').toLowerCase();
  const slot1Prov = (state.provider || 'gemini').toLowerCase();
  const isNonGemini = activeSlot === 'github'
    || activeSlot === 'openrouter'
    || activeSlot === 'openai'
    || (activeSlot === 'auto' ? effectiveProv !== 'gemini' : slot1Prov !== 'gemini')
    || (!state.keyConfigured && (!!state.pro?.hasGithubToken || !!state.pro?.hasOpenRouterToken));
  if (isNonGemini) {
    // OpenRouter/GitHub/other chat providers do not expose Gemini's native
    // bidirectional Live protocol. Force Android STT -> selected chat model -> TTS
    // instead of letting provider detection accidentally request a Gemini Live token.
    nativeLiveActive = true;
    liveState('connecting');
    const liveId = crypto.randomUUID();
    if (bridge.startLiveNative) bridge.startLiveNative(liveId);
    else bridge.startLive(liveId);
    return;
  }
  const session = new MyraaAudioSession({
    connection: {
      createSocket: () => new MobileLiveTransport(bridge),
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
        const shot = result?.data?.screenshotBase64;
        if (typeof shot === 'string' && shot.length > 0) {
          liveSession?.sendVideoFrame(shot);
          try { delete result.data.screenshotBase64; } catch { /* ignore */ }
        }
        callback(result);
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
      if (message) toast(message, 3400);
      stopVoice();
    },
  });
  liveSession = session;
  liveState('connecting');
  void session.connect(true);
}

// ---------- Event Wiring ----------
el('voice').onclick = toggleVoiceMic;
el('menu-toggle').onclick = () => { vibe(8); setDrawerOpen(true); };
el('model-switcher-btn').onclick = openModelPicker;
el('slot-auto-btn').onclick = () => selectSlot('auto', '', true);
el('slot-live-sync').onclick = () => {
  const fn = bridge?.syncAllLiveModels || bridge?.refreshGeminiModels;
  if (!fn) { toast('Live server sync runs inside the Android app.'); return; }
  const btn = el<HTMLButtonElement>('slot-live-sync');
  btn.disabled = true;
  btn.textContent = 'Checking…';
  fn.call(bridge);
};
el('slot-gemini-refresh').onclick = () => {
  const fn = bridge?.syncAllLiveModels || bridge?.refreshGeminiModels;
  if (!fn) { toast('Model sync runs inside the Android app.'); return; }
  const btn = el<HTMLButtonElement>('slot-gemini-refresh');
  btn.disabled = true;
  btn.textContent = 'Syncing…';
  fn.call(bridge);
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
el('chat-toggle-btn').onclick = () => { vibe(8); setChatOpen(!chatOpen); };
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
el('dual-brain-save').onclick = () => {
  if (!bridge?.saveDualBrainSettings) { el('dual-brain-status').textContent = 'Dual-Brain & 3D Pipeline runs inside the Android app.'; return; }
  const payload = {
    githubToken: sanitizeKeyInput(el<HTMLInputElement>('gh-token-input').value),
    hfToken: sanitizeKeyInput(el<HTMLInputElement>('hf-token-input').value),
    sketchfabToken: el<HTMLInputElement>('sketchfab-token-input').value.trim(),
    meshyKey: el<HTMLInputElement>('meshy-key-input').value.trim(),
    tripoKey: el<HTMLInputElement>('tripo-key-input').value.trim(),
    rodinKey: el<HTMLInputElement>('rodin-key-input').value.trim(),
    studio3dKey: el<HTMLInputElement>('studio3d-key-input').value.trim(),
    cesiumKey: el<HTMLInputElement>('cesium-key-input').value.trim(),
    dualBrainModel: el<HTMLSelectElement>('dual-brain-model').value,
    dualBrainMoa: el<HTMLInputElement>('dual-brain-moa').checked,
    dualBrainFailover: el<HTMLInputElement>('dual-brain-failover').checked,
  };
  try {
    const res = JSON.parse(bridge.saveDualBrainSettings(JSON.stringify(payload)) || '{}');
    if (res.message) el('dual-brain-status').textContent = String(res.message);
    if (res.ok) {
      ['gh-token-input', 'hf-token-input', 'sketchfab-token-input', 'meshy-key-input', 'tripo-key-input', 'rodin-key-input', 'studio3d-key-input', 'cesium-key-input']
        .forEach(id => { el<HTMLInputElement>(id).value = ''; });
      vibe([10, 28, 10]);
    }
  } catch {
    el('dual-brain-status').textContent = 'Could not save Dual-Brain & 3D keys.';
  }
};
el('dual-brain-verify').onclick = () => {
  if (!bridge?.verifyDualBrain) { el('dual-brain-status').textContent = 'Verification runs inside the Android app.'; return; }
  el('dual-brain-status').textContent = 'Verifying GitHub Models Brain #2…';
  bridge.verifyDualBrain();
};
el('dual-brain-clear').onclick = () => {
  bridge?.clearDualBrainTokens?.();
  ['gh-token-input', 'hf-token-input', 'sketchfab-token-input', 'meshy-key-input', 'tripo-key-input', 'rodin-key-input', 'studio3d-key-input', 'cesium-key-input']
    .forEach(id => { el<HTMLInputElement>(id).value = ''; });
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
  const url = bridge?.stageCanvasHtml?.(REAL_3D_PBR_GLB_STUDIO_HTML) || '';
  canvasHud?.open({ kind: 'html', title: 'Ultra 60–120Hz 3D Showroom · AR & Video', content: REAL_3D_PBR_GLB_STUDIO_HTML, previewUrl: url || undefined });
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
el('theme-button').onclick = () => {
  vibe(8);
  const next = document.documentElement.dataset.theme === 'light' ? 'dark' : 'light';
  applyTheme(next);
};
el('pro-settings').onclick = () => {
  if (!bridge?.openProSettings) { toast('Jarvis Pro settings run inside the Android app.'); return; }
  bridge.openProSettings();
};

el<HTMLInputElement>('key').addEventListener('input', () => {
  const typed = sanitizeKeyInput(el<HTMLInputElement>('key').value);
  if (!typed) { refreshKeyStatus(); return; }
  const customUrl = el<HTMLInputElement>('omni-endpoint').value.trim();
  const detected = detectKeyProvider(typed, customUrl);
  const modelInput = el<HTMLInputElement>('model');
  if (detected) {
    const label = providerName(detected);
    if (modelInput.value && !isModelForProvider(detected, modelInput.value)) modelInput.value = '';
    el('key-state').textContent = `Detected ${label} key · Best ${label} model will be auto-detected on Save.`;
  } else {
    el('key-state').textContent = 'API key entered · Provider and model will be auto-detected on Save.';
  }
});
document.getElementById('openrouter-key')?.addEventListener('input', () => {
  const typed = sanitizeKeyInput((document.getElementById('openrouter-key') as HTMLInputElement).value);
  if (!typed) { refreshKeyStatus(); return; }
  el('key-state').textContent = 'Detected OpenRouter 1-Key Hub · Unlocks Claude Sonnet, Grok 3, DeepSeek, GPT-4.1 & Free Auto on Save.';
});

el('save').onclick = () => {
  if (!bridge) { toast('Save settings in the installed Android app.'); return; }
  const typedKey = sanitizeKeyInput(el<HTMLInputElement>('key').value);
  const typedOrKey = sanitizeKeyInput((document.getElementById('openrouter-key') as HTMLInputElement | null)?.value || '');
  const typedGhKey = sanitizeKeyInput((document.getElementById('gh-token-input') as HTMLInputElement | null)?.value || '');
  const typedHfKey = sanitizeKeyInput((document.getElementById('hf-token-input') as HTMLInputElement | null)?.value || '');
  const customUrl = el<HTMLInputElement>('omni-endpoint').value.trim();
  const detected = detectKeyProvider(typedKey, customUrl);
  let chosenModel = el<HTMLInputElement>('model').value.trim();
  if (detected && chosenModel && !isModelForProvider(detected, chosenModel)) {
    chosenModel = '';
    el<HTMLInputElement>('model').value = '';
  }
  const hasAnyNewKey = !!(typedKey || typedOrKey || typedGhKey || typedHfKey);
  settingsProgress(true, hasAnyNewKey ? 'Verifying gateway key & syncing live models…' : 'Checking and saving settings…');
  bridge.configure(JSON.stringify({
    key: typedKey,
    openrouterToken: typedOrKey,
    githubToken: typedGhKey,
    hfToken: typedHfKey,
    omniEndpoint: customUrl,
    omniCompression: el<HTMLInputElement>('omni-compression').checked,
    dualBrainModel: (document.getElementById('dual-brain-model') as HTMLSelectElement | null)?.value || 'openai/gpt-4o',
    dualBrainMoa: (document.getElementById('dual-brain-moa') as HTMLInputElement | null)?.checked ?? true,
    dualBrainFailover: (document.getElementById('dual-brain-failover') as HTMLInputElement | null)?.checked ?? true,
    liveModel: el<HTMLInputElement>('live-model').value.trim(),
    model: chosenModel,
    quality: el<HTMLSelectElement>('quality').value,
    language: el<HTMLSelectElement>('language').value,
    spokenReplies: el<HTMLInputElement>('spoken').checked,
  }));
};

el('check-connection').onclick = () => {
  if (!bridge) { toast('Check the connection in the installed Android app.'); return; }
  const typedKey = sanitizeKeyInput(el<HTMLInputElement>('key').value);
  const typedOrKey = sanitizeKeyInput((document.getElementById('openrouter-key') as HTMLInputElement | null)?.value || '');
  const typedGhKey = sanitizeKeyInput((document.getElementById('gh-token-input') as HTMLInputElement | null)?.value || '');
  const typedHfKey = sanitizeKeyInput((document.getElementById('hf-token-input') as HTMLInputElement | null)?.value || '');
  const customUrl = el<HTMLInputElement>('omni-endpoint').value.trim();
  const detected = detectKeyProvider(typedKey, customUrl);
  let chosenModel = el<HTMLInputElement>('model').value.trim();
  if (detected && chosenModel && !isModelForProvider(detected, chosenModel)) {
    chosenModel = '';
    el<HTMLInputElement>('model').value = '';
  }
  settingsProgress(true, 'Verifying API key and auto-detecting model…');
  bridge.checkConnection(JSON.stringify({
    key: typedKey,
    openrouterToken: typedOrKey,
    githubToken: typedGhKey,
    hfToken: typedHfKey,
    omniEndpoint: customUrl,
    omniCompression: el<HTMLInputElement>('omni-compression').checked,
    dualBrainModel: (document.getElementById('dual-brain-model') as HTMLSelectElement | null)?.value || 'openai/gpt-4o',
    dualBrainMoa: (document.getElementById('dual-brain-moa') as HTMLInputElement | null)?.checked ?? true,
    dualBrainFailover: (document.getElementById('dual-brain-failover') as HTMLInputElement | null)?.checked ?? true,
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
  el('theme-pill').textContent = isLight ? 'Light' : 'Dark';
  el('theme-button').setAttribute('aria-checked', String(isLight));
  orb?.setBrightness(isLight ? 1.03 : 1.0);
  const meta = document.querySelector<HTMLMetaElement>('meta[name="theme-color"]');
  if (meta) meta.content = isLight ? '#e4d8ca' : '#06080d';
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

for (const id of ['settings-panel', 'memory-dialog', 'studio-dialog', 'wifi-dialog', 'mcp-dialog', 'model-picker-dialog']) {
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
  liveSession?.setMuted(paused);
  setStageState(paused ? 'idle' : 'listening');
});
window.addEventListener('pagehide', () => { stopVoice(); orb?.dispose(); });
window.addEventListener('offline', () => { toast('Offline', 2500); });
window.__mobileDiagnostics = () => ({ ...(orb?.diagnostics || {}), audio: lastAudioDiag || {} });
window.MyraaNativeAudio = (payload, speech) => { liveSession?.ingestNativePcm(payload, !!speech); };

applyTheme(localStorage.getItem(THEME_KEY) || 'dark');
applyVoiceVolume(currentVoiceVolume(), false);
const reduceMotion = localStorage.getItem(MOTION_KEY) === 'true';
el<HTMLInputElement>('reduce-motion').checked = reduceMotion;
document.documentElement.dataset.motion = reduceMotion ? 'reduced' : 'full';
canvasHud = new JarvisCanvas(el<HTMLDialogElement>('canvas-dialog'), {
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
    else canvasHud?.deliver3dBridgeResult(reqId, { ok: false, message: '3D Cloud Bridge runs inside the Android app.' });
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
    if (open) orb?.stop();
    else if (foreground && !document.hidden) orb?.start();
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
    const snippet = html.length > 18000 ? `${html.slice(0, 18000)}\n<!-- truncated -->` : html;
    const prompt = `Fix the runtime JavaScript error in "${title}".\nRuntime error(s):\n- ${errors.join('\n- ')}\n\nCurrent HTML:\n${snippet}`;
    if (bridge.startCodingJob) {
      // Runs on independent background coding lane: keeps Live Code ALWAYS visible & voice 100% free!
      bridge.startCodingJob(title, prompt, snippet, 'fix');
      return;
    }
    const id = crypto.randomUUID();
    requestId = id;
    busy = true;
    setStageState('thinking');
    bridge.chat(prompt, id);
  },
  onModifyWithAi: (title, html, instruction) => {
    if (!bridge) { toast('AI modification runs inside the Android app.'); return; }
    const snippet = html.length > 20000 ? `${html.slice(0, 20000)}\n<!-- truncated -->` : html;
    const prompt = `Modify my existing Canvas project "${title}" according to this request: "${instruction}". Preserve everything that already works and apply the requested upgrade cleanly with zero TODOs.\n\nCurrent HTML:\n${snippet}`;
    if (bridge.startCodingJob) {
      bridge.startCodingJob(title, prompt, snippet, 'modify');
      return;
    }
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
initOrb();
{
  const pro = state.pro;
  if (pro) el('pro-status').textContent = `Wake word: ${pro.wakeWord ? 'on' : 'off'} · Proactive: ${pro.proactiveMode !== false ? 'on' : 'off'} · Busy Mode: ${pro.busyMode ? (pro.busyAutoReply ? 'on (auto-reply)' : 'on') : 'off'} · Vault: ${pro.vaultCount ?? 0} · Reminders: ${pro.reminders} · Notes: ${pro.notes}`;
}
setTimeout(autoVoice, 900);
