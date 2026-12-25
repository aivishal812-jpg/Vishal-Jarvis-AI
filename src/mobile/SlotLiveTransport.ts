import type { AudioSocket } from '../lib/audio';

export type VoiceSlotTarget = 'openrouter' | 'github';

export interface SlotLiveBridge {
  startSlotLive?(id: string, slot: string): void;
  endSlotLive?(id?: string): void;
  renewSlotLive?(id: string, slot: string): void;
  sendSlotAudioTurn?(id: string, slot: string, pcmBase64: string): void;
  sendSlotTextTurn?(id: string, slot: string, text: string): void;
  interruptSlotLive?(id: string): void;
  endLive(): void;
}

const PCM16_SAMPLE_RATE = 16000;
const PCM16_BYTES_PER_SECOND = PCM16_SAMPLE_RATE * 2;
const MIN_TURN_PCM_BYTES = 7000; // ~220 ms of 16 kHz mono PCM16
const MAX_TURN_PCM_BYTES = PCM16_BYTES_PER_SECOND * 16; // 16 s safety cap per turn
const PRE_ROLL_MAX_FRAMES = 8; // ~160 ms ring buffer before VAD latch
const TURN_COMMIT_SILENCE_MS = 580; // + 260 ms client VAD tail = ~840 ms (matches Gemini 850 ms)

function decodeBase64Bytes(b64: string): Uint8Array {
  const binary = atob(b64);
  const out = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    out[i] = binary.charCodeAt(i);
  }
  return out;
}

export function encodeBytesToBase64(bytes: Uint8Array): string {
  const CHUNK = 0x2000;
  let binary = '';
  for (let i = 0; i < bytes.length; i += CHUNK) {
    const slice = bytes.subarray(i, Math.min(i + CHUNK, bytes.length));
    binary += String.fromCharCode(...slice);
  }
  return btoa(binary);
}

/**
 * Shared client-side AudioSocket adapter for non-Gemini Live Voice slots (OpenRouter & GitHub Models).
 * Attaches directly into MyraaAudioSession so OpenRouter and GitHub share the exact same
 * AudioCaptureEngine hardware AEC/NS/AGC, MyraaNativeAudio PCM pipeline, client VAD,
 * GaplessPcmPlayer 24 kHz playback, orb input/output analysers, and LiveVoiceService lifecycle
 * as Gemini Live, without modifying a single byte of Gemini's pipeline.
 */
export class SlotLiveTransport implements AudioSocket {
  readyState = 0;
  binaryType = 'blob';
  onopen: AudioSocket['onopen'] = null;
  onmessage: AudioSocket['onmessage'] = null;
  onerror: AudioSocket['onerror'] = null;
  onclose: AudioSocket['onclose'] = null;

  private ready = false;
  private closed = false;
  private recovering = false;
  private recoveries = 0;
  private id = crypto.randomUUID();
  private timeout: ReturnType<typeof setTimeout>;
  private receiveChain = Promise.resolve();

  private inSpeech = false;
  private preSpeechRoll: Uint8Array[] = [];
  private turnChunks: Uint8Array[] = [];
  private turnBytes = 0;
  private silenceCommitTimer: ReturnType<typeof setTimeout> | null = null;

  constructor(
    private bridge: SlotLiveBridge,
    public readonly slot: VoiceSlotTarget,
  ) {
    window.addEventListener('myraa:slot-live', this.slotEvent);
    const label = slot === 'github' ? 'GitHub Models' : 'OpenRouter';
    this.timeout = setTimeout(
      () => this.fail(`${label} live voice timed out while connecting. Check your connection and API key.`),
      35000,
    );
    if (bridge.startSlotLive) {
      bridge.startSlotLive(this.id, this.slot);
    } else {
      this.fail(`${label} live voice bridge is unavailable on this build.`);
    }
  }

  recover() {
    if (this.closed) return;
    const label = this.slot === 'github' ? 'GitHub Models' : 'OpenRouter';
    if (this.recovering) return;
    if (this.recoveries >= 3) {
      this.fail(`${label} live audio stalled after several reconnects. Tap Talk to start a fresh call.`);
      return;
    }
    this.recoveries += 1;
    this.recovering = true;
    this.ready = false;
    this.clearTurnBuffers();
    this.id = crypto.randomUUID();
    clearTimeout(this.timeout);
    this.timeout = setTimeout(
      () => this.fail(`${label} live voice timed out while reconnecting. Check your connection and API key.`),
      35000,
    );
    if (this.bridge.renewSlotLive) {
      this.bridge.renewSlotLive(this.id, this.slot);
    } else if (this.bridge.startSlotLive) {
      this.bridge.startSlotLive(this.id, this.slot);
    } else {
      this.fail(`${label} live audio recovery is unavailable on this build.`);
    }
  }

  private packet(value: unknown) {
    if (this.readyState !== 3) {
      this.onmessage?.({ data: JSON.stringify(value) });
    }
  }

  private fail(message: string) {
    this.packet({ type: 'error', error: message });
    this.close();
  }

  private clearCommitTimer() {
    if (this.silenceCommitTimer !== null) {
      clearTimeout(this.silenceCommitTimer);
      this.silenceCommitTimer = null;
    }
  }

  private clearTurnBuffers() {
    this.clearCommitTimer();
    this.inSpeech = false;
    this.preSpeechRoll = [];
    this.turnChunks = [];
    this.turnBytes = 0;
  }

  private appendTurnBytes(chunk: Uint8Array) {
    if (!chunk.length) return;
    this.turnChunks.push(chunk);
    this.turnBytes += chunk.length;
  }

  private flushAudioTurn() {
    this.clearCommitTimer();
    if (this.closed || !this.ready || this.readyState !== 1) {
      this.turnChunks = [];
      this.turnBytes = 0;
      return;
    }
    const byteCount = this.turnBytes;
    const chunks = this.turnChunks;
    this.turnChunks = [];
    this.turnBytes = 0;
    this.inSpeech = false;
    if (byteCount < MIN_TURN_PCM_BYTES || !chunks.length) {
      return;
    }
    const merged = new Uint8Array(byteCount);
    let offset = 0;
    for (const c of chunks) {
      merged.set(c, offset);
      offset += c.length;
    }
    const pcmBase64 = encodeBytesToBase64(merged);
    this.bridge.sendSlotAudioTurn?.(this.id, this.slot, pcmBase64);
  }

  private slotEvent = (event: Event) => {
    const value = (event as CustomEvent).detail;
    if (!value || value.id !== this.id || this.readyState === 3) return;
    if (value.type === 'slot-live-error') {
      if (this.closed) return;
      this.recovering = false;
      const fallbackMsg = this.slot === 'github'
        ? 'GitHub Models live voice could not start.'
        : 'OpenRouter live voice could not start.';
      this.fail(value.message || fallbackMsg);
      return;
    }
    if (value.type === 'slot-live-ready') {
      if (this.closed) return;
      this.ready = true;
      this.recovering = false;
      this.recoveries = 0;
      clearTimeout(this.timeout);
      this.readyState = 1;
      this.onopen?.({});
      this.packet({ type: 'status', status: 'connected' });
      return;
    }
    if (value.type === 'slot-live-stage') {
      window.dispatchEvent(new CustomEvent('myraa:slot-stage', { detail: { id: this.id, slot: this.slot, stage: value.stage } }));
      return;
    }
    if (value.type === 'slot-live-packet' && value.packet) {
      // Preserve arrival order just like Gemini's receiveChain
      this.receiveChain = this.receiveChain.then(() => {
        if (this.readyState === 3) return;
        this.packet(value.packet);
      }).catch(() => {
        this.fail('The Live audio pipeline returned an unreadable packet. Tap Talk to reconnect.');
      });
    }
  };

  send(raw: string) {
    if (!this.ready || this.readyState !== 1) return;
    let data: any;
    try {
      data = JSON.parse(raw);
    } catch {
      return;
    }
    if (!data || typeof data !== 'object') return;

    if (data.type === 'conversationEvent') {
      const ev = String(data.event || '');
      if (ev === 'user_interrupted_myraa') {
        this.clearTurnBuffers();
        this.bridge.interruptSlotLive?.(this.id);
        return;
      }
      if (ev === 'user_started_speaking') {
        this.clearCommitTimer();
        if (!this.inSpeech) {
          this.inSpeech = true;
          if (this.turnBytes === 0 && this.preSpeechRoll.length > 0) {
            for (const pre of this.preSpeechRoll.splice(0)) {
              this.appendTurnBytes(pre);
            }
          }
        }
        return;
      }
      if (ev === 'user_stopped_speaking') {
        this.inSpeech = false;
        this.clearCommitTimer();
        if (this.turnBytes > 0) {
          this.silenceCommitTimer = setTimeout(() => this.flushAudioTurn(), TURN_COMMIT_SILENCE_MS);
        }
        return;
      }
      return;
    }

    if (typeof data.audio === 'string' && data.audio.length > 0) {
      let bytes: Uint8Array;
      try {
        bytes = decodeBase64Bytes(data.audio);
      } catch {
        return;
      }
      if (!bytes.length) return;
      if (this.silenceCommitTimer !== null) {
        this.clearCommitTimer();
        this.inSpeech = true;
      }
      if (this.inSpeech || this.turnBytes > 0) {
        this.appendTurnBytes(bytes);
        if (this.turnBytes >= MAX_TURN_PCM_BYTES) {
          this.flushAudioTurn();
        }
      } else {
        this.preSpeechRoll.push(bytes);
        if (this.preSpeechRoll.length > PRE_ROLL_MAX_FRAMES) {
          this.preSpeechRoll.shift();
        }
      }
      return;
    }

    if (data.type === 'text' && data.text) {
      this.clearTurnBuffers();
      this.bridge.sendSlotTextTurn?.(this.id, this.slot, String(data.text));
    }
  }

  close() {
    if (this.readyState === 3) return;
    this.closed = true;
    this.readyState = 3;
    this.ready = false;
    this.recovering = false;
    clearTimeout(this.timeout);
    this.clearTurnBuffers();
    window.removeEventListener('myraa:slot-live', this.slotEvent);
    if (this.bridge.endSlotLive) {
      this.bridge.endSlotLive(this.id);
    } else {
      this.bridge.endLive();
    }
  }
}

/** Dedicated OpenRouter mirror of MobileLiveTransport (Gemini pipeline stays untouched). */
export class OpenRouterLiveTransport extends SlotLiveTransport {
  constructor(bridge: SlotLiveBridge) {
    super(bridge, 'openrouter');
  }
}

/** Dedicated GitHub Models mirror of MobileLiveTransport (Gemini pipeline stays untouched). */
export class GithubLiveTransport extends SlotLiveTransport {
  constructor(bridge: SlotLiveBridge) {
    super(bridge, 'github');
  }
}
