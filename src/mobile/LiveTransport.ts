import type { AudioSocket } from '../lib/audio';
import { LIVE_TOOLS } from './actions';
import { cameraContextNote, liveToolsForCamera, screenReadGuard, visualRoutingInstruction } from './liveRouting';

export interface MobileLiveTransportOptions {
  /** Live camera intent/stream state, read fresh at every (re)connect setup. */
  isCameraOn?: () => boolean;
  /** Fired on every setupComplete (incl. reconnects) so camera frame+note can be (re)sent. */
  onSetupComplete?: () => void;
}

export interface MobileLiveBridge { startLive(id: string): void; endLive(): void; renewLive?(id: string): void; }

/** Consecutive failed reconnects allowed before the call is ended honestly. */
export const LIVE_MAX_RECOVERIES = 4;
/** Absolute reconnect ceiling for one call, however many turns complete meanwhile. */
export const LIVE_MAX_TOTAL_RECOVERIES = 20;
/** A socket must survive this long (or finish a turn) before the failure streak resets. */
export const LIVE_HEALTHY_SURVIVAL_MS = 45000;
/** ~2 s of 16 kHz PCM16 as base64 (~42.7k chars/s), buffered across a reconnect. */
export const LIVE_AUDIO_BUFFER_MAX_CHARS = 90000;

/** Backoff before reconnect attempt `attempt` (1-based): 1/2/4/8 s plus jitter. */
export function liveReconnectDelayMs(attempt: number, jitterMs = Math.random() * 250): number {
  const base = [1000, 2000, 4000, 8000][Math.min(Math.max(attempt, 1), 4) - 1];
  return base + Math.max(0, jitterMs);
}

/** Appended to every Live system instruction: casual talk during a game
 * must never trigger a rebuild; explicit changes are targeted edits. */
export const GAME_INTENT_ROUTING_INSTRUCTION =
  ' Game intent routing: while a game/app is building or on screen, casual talk, questions, opinions, or chat about anything else = normal conversation — the game keeps running untouched, so NEVER call open_canvas and never rebuild, restart, or replace the game for casual talk. ' +
  'Only an EXPLICIT request for a new/another game or app starts a new build. ' +
  'An explicit change to the EXISTING game (add/remove/change/recolour/speed up, রং বদলাও, বৃষ্টি যোগ করো, speed বাড়াও) is a targeted incremental edit of just that part, preserving everything else — never a whole-game rewrite; if you cannot patch the existing game from here, acknowledge the exact change, reassure the user the game is unchanged, and ask them to use Modify/Auto-Fix inside the Canvas game.';

/** Adapt the native short-lived token and Gemini Live protocol to the PC audio engine. */
export class MobileLiveTransport implements AudioSocket {
  readyState = 0;
  binaryType = 'blob';
  onopen: AudioSocket['onopen'] = null;
  onmessage: AudioSocket['onmessage'] = null;
  onerror: AudioSocket['onerror'] = null;
  onclose: AudioSocket['onclose'] = null;
  private socket: WebSocket | null = null;
  private ready = false;
  private closed = false;
  private recovering = false;
  private recoveries = 0;
  private totalRecoveries = 0;
  private recoverTimer: ReturnType<typeof setTimeout> | null = null;
  private survivalTimer: ReturnType<typeof setTimeout> | null = null;
  /** True only once THIS socket got setupComplete; a stale `ready` must not mask a rejected setup. */
  private setupCompleteForThisSocket = false;
  private hadSetupComplete = false;
  private pendingAudio: string[] = [];
  /** Latest camera frame captured before setupComplete; flushed on ready. */
  private pendingVideoFrame = '';
  /** Camera on/off context notes queued before setupComplete. */
  private pendingContextNotes: string[] = [];
  private pendingAudioChars = 0;
  private toolCalls = new Map<string, { id?: string; name: string }>();
  private id = crypto.randomUUID();
  private timeout: ReturnType<typeof setTimeout>;
  private receiveChain = Promise.resolve();
  private handedOffToNative = false;
  /** Session-resumption handle from Gemini, so a reconnect continues the same conversation. */
  private resumeHandle = '';
  /** Optional setup fields (compression/resumption); dropped automatically if the server rejects them. */
  private extras = true;
  private goAwayPending = false;
  private goAwayTimer: ReturnType<typeof setTimeout> | null = null;
  constructor(private bridge: MobileLiveBridge, private options: MobileLiveTransportOptions = {}) {
    window.addEventListener('myraa:mobile-live', this.nativeEvent);
    window.addEventListener('myraa:native-handoff', this.onNativeHandoff);
    this.timeout = setTimeout(() => this.fail('Live voice timed out while connecting. Check your connection and Live model access.'), 35000);
    bridge.startLive(this.id);
  }
  recover() {
    if (this.closed || this.readyState === 3) return;
    if (this.recovering && !this.socket) return; // a reconnect is already scheduled/in flight
    if (this.recoveries >= LIVE_MAX_RECOVERIES || this.totalRecoveries >= LIVE_MAX_TOTAL_RECOVERIES) {
      this.fail('Live audio stalled after several reconnects. Tap Talk to start a fresh call.');
      return;
    }
    if (!this.bridge.renewLive) { this.fail('Live audio recovery is unavailable on this build.'); return; }
    this.recoveries += 1;
    this.totalRecoveries += 1;
    this.clearGoAway();
    this.clearSurvivalTimer();
    this.recovering = true;
    this.ready = false;
    this.setupCompleteForThisSocket = false;
    this.dropSocket();
    this.id = crypto.randomUUID();
    clearTimeout(this.timeout);
    // Surface the gap honestly instead of pretending we are still listening,
    // and back off (1/2/4/8 s + jitter) instead of hammering a failing link
    // in a zero-delay connect/disconnect loop.
    this.packet({ type: 'status', status: 'reconnecting' });
    const delay = liveReconnectDelayMs(this.recoveries);
    this.recoverTimer = setTimeout(() => {
      this.recoverTimer = null;
      if (this.closed || this.readyState === 3) return;
      this.timeout = setTimeout(() => this.fail('Live voice timed out while reconnecting. Check your connection and Live model access.'), 35000);
      this.bridge.renewLive?.(this.id);
    }, delay);
  }
  private clearSurvivalTimer() {
    if (this.survivalTimer) { clearTimeout(this.survivalTimer); this.survivalTimer = null; }
  }
  /** The link proved healthy: only now may the failure streak reset. */
  private markHealthy() {
    this.recoveries = 0;
    this.clearSurvivalTimer();
  }
  private clearGoAway() {
    this.goAwayPending = false;
    if (this.goAwayTimer) { clearTimeout(this.goAwayTimer); this.goAwayTimer = null; }
  }
  /** Server will close soon: reconnect after the current spoken turn, never mid-sentence. */
  private scheduleGoAway(timeLeft: unknown) {
    if (this.goAwayPending) return;
    const seconds = parseFloat(String(timeLeft || '')) || 30;
    this.goAwayPending = true;
    this.goAwayTimer = setTimeout(() => { this.goAwayTimer = null; this.goAwayPending = false; this.recover(); },
      Math.max(1000, Math.min(45000, (seconds - 5) * 1000)));
  }
  /** A failure before setupComplete: forget a stale resume handle first, then drop the optional fields. */
  private relaxSetup() {
    // Keyed to this socket, not the sticky `ready` flag: a reconnect whose
    // setup is rejected (stale resume handle, unsupported languageCode or
    // compression extras) must shed those fields even though an earlier
    // socket in this call connected fine.
    if (this.setupCompleteForThisSocket) return;
    if (this.resumeHandle) this.resumeHandle = '';
    else this.extras = false;
  }
  private dropSocket() {
    this.setupCompleteForThisSocket = false;
    if (!this.socket) return;
    this.socket.onopen = null; this.socket.onmessage = null; this.socket.onclose = null; this.socket.onerror = null;
    try { this.socket.close(); } catch { /* already closed */ }
    this.socket = null;
  }
  private packet(value: unknown) { if (this.readyState !== 3) this.onmessage?.({ data: JSON.stringify(value) }); }
  private fail(message: string) { this.packet({ type: 'error', error: message }); this.close(); }
  private onNativeHandoff = (event: Event) => {
    const detail = (event as CustomEvent)?.detail;
    if (!detail?.id || detail.id === this.id) {
      this.handedOffToNative = true;
    }
  };
  private nativeEvent = (event: Event) => {
    const value = (event as CustomEvent).detail;
    if (!value || value.id !== this.id || this.readyState === 3) return;
    if (value.type === 'live-native') {
      // Native Android STT/TTS has taken ownership. Close this unused Gemini
      // transport now so its 35s connect timeout cannot fire and trigger a
      // false reconnect after a successful native handoff.
      this.handedOffToNative = true;
      this.close();
      return;
    }
    if (value.type === 'live-error') {
      if (this.closed) return;
      this.recovering = false;
      if (this.recoveries > 0 || this.hadSetupComplete) { this.recover(); return; }
      this.fail(value.message || 'Gemini Live could not start.'); return;
    }
    if (value.type !== 'live-token' || this.socket) return;
    if (typeof value.token !== 'string' || !value.token.startsWith('auth_tokens/') || !/^[A-Za-z0-9._-]{1,100}$/.test(value.model)) {
      this.fail('The Live session credential was invalid. Try connecting again.'); return;
    }
    const socket = new WebSocket('wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContentConstrained?access_token=' + encodeURIComponent(value.token));
    this.socket = socket;
    socket.onopen = () => {
      if (this.readyState === 3) { socket.close(); return; }
      this.readyState = 1;
      socket.send(JSON.stringify({ setup: {
        model: 'models/' + value.model,
        generationConfig: { responseModalities: ['AUDIO'], speechConfig: { voiceConfig: { prebuiltVoiceConfig: { voiceName: value.voice || 'Aoede' } },
          // Guarded by `extras`: if the server rejects languageCode, relaxSetup
          // drops it (with the other optional fields) and the retry connects plain.
          ...(this.extras ? { languageCode: /^[a-z]{2,3}-[A-Z]{2}$/.test(value.language || '') ? value.language : 'en-IN' } : {}) } },
        systemInstruction: { parts: [{ text: (value.instruction || 'You are Vishal Jarvis, created by Vishal. Reply in the selected language consistently; switch only if the user explicitly asks for another language. Use mobile_action for calls to saved contacts by name, flashlight on/off, and Wi-Fi settings. For saved-contact calls, pass the spoken contact name as recipient; do not ask for a number unless no contact is found. For Wi-Fi, explain that Android opens the Internet panel and the user must switch Wi-Fi on there.') + GAME_INTENT_ROUTING_INSTRUCTION + visualRoutingInstruction(this.cameraOn()) }] },
        inputAudioTranscription: {}, outputAudioTranscription: {}, tools: [{ functionDeclarations: liveToolsForCamera(this.cameraOn(), LIVE_TOOLS) }],
        realtimeInputConfig: {
          automaticActivityDetection: {
            disabled: false,
            startOfSpeechSensitivity: 'START_SENSITIVITY_HIGH',
            endOfSpeechSensitivity: 'END_SENSITIVITY_LOW',
            prefixPaddingMs: 300,
            silenceDurationMs: 900,
          },
          activityHandling: 'START_OF_ACTIVITY_INTERRUPTS',
          turnCoverage: 'TURN_INCLUDES_ONLY_ACTIVITY',
        },
        ...(this.extras ? {
          contextWindowCompression: { slidingWindow: {} },
          sessionResumption: this.resumeHandle ? { handle: this.resumeHandle } : {},
        } : {}),
      } }));
      this.onopen?.({});
    };
    socket.onmessage = event => {
      // Blob decoding must preserve arrival order, especially interruption vs audio.
      this.receiveChain = this.receiveChain.then(async () => {
        if (this.readyState === 3) return;
        const raw = typeof event.data === 'string' ? event.data : await (event.data as Blob).text();
        const data = JSON.parse(raw);
        if (data.error) {
          if (!this.setupCompleteForThisSocket) {
            // Setup was rejected: shed the resume handle, then the optional
            // extras (incl. languageCode), and retry with backoff instead of
            // dying -- or looping -- on the same rejected setup.
            this.relaxSetup(); this.recover(); return;
          }
          this.fail('Gemini Live rejected the session. Check the key, quota and Live model access in Settings.'); return;
        }
        if (data.setupComplete) {
          this.ready = true; this.recovering = false;
          this.setupCompleteForThisSocket = true; this.hadSetupComplete = true;
          clearTimeout(this.timeout);
          // Do NOT reset the failure streak here: a socket that completes
          // setup then drops seconds later would otherwise reconnect forever.
          // Reset only after ~45 s of survival (below) or a completed turn.
          this.clearSurvivalTimer();
          const established = socket;
          this.survivalTimer = setTimeout(() => {
            this.survivalTimer = null;
            if (this.socket === established && this.setupCompleteForThisSocket) this.markHealthy();
          }, LIVE_HEALTHY_SURVIVAL_MS);
          this.packet({ type: 'status', status: 'connected' });
          this.flushPendingAudio();
          this.flushPendingVideoAndNotes();
          try { this.options.onSetupComplete?.(); } catch { /* camera resend must not kill the session */ }
        }
        for (const call of data.toolCall?.functionCalls || []) {
          const callId = call.id || crypto.randomUUID();
          if (this.toolCalls.has(callId)) continue;
          if (this.toolCalls.size >= 128) { this.fail('Too many actions in this call. Reconnect to continue.'); return; }
          // Hard routing guard: camera on -> a screen-read call is never
          // executed; the model is redirected to the video frames instead.
          const redirect = screenReadGuard(this.cameraOn(), call.name, call.args || {});
          if (redirect) {
            socket.send(JSON.stringify({ toolResponse: { functionResponses: [{ ...(call.id ? { id: call.id } : {}), name: call.name, response: redirect }] } }));
            continue;
          }
          this.toolCalls.set(callId, { id: call.id, name: call.name });
          try {
            this.packet({ type: 'toolCall', callId, name: call.name, args: call.args || {} });
          } catch {
            // A broken handler must not cut the live call; answer the model honestly instead.
            this.send(JSON.stringify({ type: 'toolResponse', id: callId, name: call.name,
              output: { status: 'failed', message: 'That action could not run. Nothing was changed.' } }));
          }
        }
        const content = data.serverContent;
        if (content?.interrupted) this.packet({ type: 'interrupted' });
        if (content?.inputTranscription?.text) this.packet({ type: 'transcription', role: 'user', text: content.inputTranscription.text });
        if (content?.outputTranscription?.text) this.packet({ type: 'transcription', role: 'model', text: content.outputTranscription.text });
        for (const part of content?.modelTurn?.parts || []) {
          if (part.inlineData?.mimeType?.startsWith('audio/pcm') && part.inlineData.data) this.packet({ type: 'audio', audio: part.inlineData.data });
        }
        if (content?.turnComplete) {
          if (this.setupCompleteForThisSocket) this.markHealthy();
          this.packet({ type: 'turnComplete' });
          if (this.goAwayPending) { this.clearGoAway(); this.recover(); return; }
        }
        const resumption = data.sessionResumptionUpdate;
        if (resumption?.resumable && typeof resumption.newHandle === 'string' && resumption.newHandle) this.resumeHandle = resumption.newHandle;
        if (data.goAway) this.scheduleGoAway(data.goAway.timeLeft);
      }).catch(() => this.fail('The Live audio connection returned an unreadable message. Reconnect to continue.'));
    };
    socket.onerror = () => {
      if (this.closed || this.socket !== socket) return;
      this.relaxSetup();
      this.recover();
    };
    socket.onclose = event => {
      if (this.closed || this.readyState === 3 || this.socket !== socket) return;
      if (event.code === 1000 && !this.recovering && this.setupCompleteForThisSocket) { this.packet({ type: 'status', status: 'session_closed' }); this.close(); return; }
      this.relaxSetup();
      this.recover();
    };
  };
  private sendAudioChunk(audio: string) {
    if (!this.socket || this.socket.readyState !== WebSocket.OPEN) return;
    this.socket.send(JSON.stringify({ realtimeInput: { audio: { data: audio, mimeType: 'audio/pcm;rate=16000' } } }));
  }
  private cameraOn(): boolean {
    try { return !!this.options.isCameraOn?.(); } catch { return false; }
  }
  private sendVideoFrameNow(frame: string) {
    if (!this.socket || this.socket.readyState !== WebSocket.OPEN || !frame) return;
    this.socket.send(JSON.stringify({ realtimeInput: { video: { data: frame, mimeType: 'image/jpeg' } } }));
  }
  private sendContextNoteNow(text: string) {
    if (!this.socket || this.socket.readyState !== WebSocket.OPEN || !text) return;
    this.socket.send(JSON.stringify({
      clientContent: { turns: [{ role: 'user', parts: [{ text }] }], turnComplete: false },
    }));
  }
  private flushPendingVideoAndNotes() {
    const notes = this.pendingContextNotes.splice(0);
    for (const note of notes) this.sendContextNoteNow(note);
    if (this.cameraOn()) {
      // Re-assert routing on every (re)connect: a resumed session may have
      // lost the camera context even though the preview never stopped.
      this.sendContextNoteNow(cameraContextNote(true));
    }
    if (this.pendingVideoFrame) {
      const frame = this.pendingVideoFrame;
      this.pendingVideoFrame = '';
      this.sendVideoFrameNow(frame);
    }
  }
  private flushPendingAudio() {
    const queued = this.pendingAudio.splice(0);
    this.pendingAudioChars = 0;
    for (const audio of queued) this.sendAudioChunk(audio);
  }
  send(raw: string) {
    if (!this.ready || this.readyState !== 1 || this.socket?.readyState !== WebSocket.OPEN) {
      // Speech during a reconnect (or while setup is still completing) used
      // to be silently dropped, so the first words after every blip vanished.
      // Keep a bounded ~2 s of PCM and flush it on setupComplete.
      if (!this.closed && this.readyState !== 3) {
        try {
          const data = JSON.parse(raw);
          if (data?.type === 'video' && typeof data.video === 'string' && data.video) {
            this.pendingVideoFrame = data.video; // latest only
          } else if (data?.type === 'contextNote' && typeof data.text === 'string' && data.text) {
            this.pendingContextNotes.push(data.text);
            if (this.pendingContextNotes.length > 4) this.pendingContextNotes.shift();
          } else if (typeof data?.audio === 'string' && data.audio) {
            this.pendingAudio.push(data.audio);
            this.pendingAudioChars += data.audio.length;
            while (this.pendingAudioChars > LIVE_AUDIO_BUFFER_MAX_CHARS && this.pendingAudio.length > 1) {
              this.pendingAudioChars -= this.pendingAudio.shift()!.length;
            }
          }
        } catch { /* not JSON: nothing worth buffering */ }
      }
      return;
    }
    const data = JSON.parse(raw);
    if (data.audio) {
      // Real-time audio: if the network is behind, drop instead of building up seconds of lag.
      if (this.socket.bufferedAmount > 48000) return;
      this.sendAudioChunk(data.audio);
    } else if (data.type === 'video' && data.video) this.sendVideoFrameNow(String(data.video));
    else if (data.type === 'contextNote' && data.text) this.sendContextNoteNow(String(data.text));
    // Live expects typed user turns as clientContent, not as realtimeInput.text.
    else if (data.type === 'text' && data.text) this.socket.send(JSON.stringify({
      clientContent: { turns: [{ role: 'user', parts: [{ text: String(data.text) }] }], turnComplete: true },
    }));
    else if (data.type === 'toolResponse') {
      const call = this.toolCalls.get(data.id);
      if (call && call.name === data.name) {
        this.socket.send(JSON.stringify({ toolResponse: { functionResponses: [{ ...(call.id ? { id: call.id } : {}), name: call.name, response: data.output }] } }));
        // Answered calls must not count toward the 128 cap, or a long call dies after enough actions.
        this.toolCalls.delete(data.id);
      }
    }
    // No desktop tools or unrestricted phone UI authority.
  }
  close() {
    if (this.readyState === 3) return;
    this.closed = true; this.readyState = 3; this.ready = false; this.recovering = false; clearTimeout(this.timeout);
    if (this.recoverTimer) { clearTimeout(this.recoverTimer); this.recoverTimer = null; }
    this.clearSurvivalTimer();
    this.pendingAudio = []; this.pendingAudioChars = 0;
    this.pendingVideoFrame = ''; this.pendingContextNotes = [];
    this.clearGoAway();
    window.removeEventListener('myraa:mobile-live', this.nativeEvent);
    window.removeEventListener('myraa:native-handoff', this.onNativeHandoff);
    this.dropSocket();
    if (!this.handedOffToNative) this.bridge.endLive();
  }
}
