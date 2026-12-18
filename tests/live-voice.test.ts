/**
 * Voice Live regression tests: bounded reconnect with backoff, stale-setup
 * relaxation, PCM buffering across reconnects, and static guards for the
 * native recognizer beep loop / renew handling.
 */
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { MobileLiveTransport, liveReconnectDelayMs } from '../src/mobile/LiveTransport';

assert.deepEqual([1, 2, 3, 4, 5].map(n => liveReconnectDelayMs(n, 0)), [1000, 2000, 4000, 8000, 8000]);

// ---- fake timers -----------------------------------------------------------
let now = 0;
let timerSeq = 0;
const timers = new Map<number, { at: number; cb: () => void }>();
(globalThis as any).setTimeout = (cb: () => void, ms = 0) => {
  const id = ++timerSeq;
  timers.set(id, { at: now + ms, cb });
  return id;
};
(globalThis as any).clearTimeout = (id: number) => { timers.delete(id); };
function advance(ms: number) {
  const target = now + ms;
  for (;;) {
    const due = [...timers.entries()].filter(([, t]) => t.at <= target).sort((a, b) => a[1].at - b[1].at)[0];
    if (!due) break;
    timers.delete(due[0]);
    now = due[1].at;
    due[1].cb();
  }
  now = target;
}

// ---- fake window / WebSocket ----------------------------------------------
const handlers = new Map<string, Set<(e: any) => void>>();
(globalThis as any).window = {
  addEventListener: (type: string, fn: (e: any) => void) => {
    if (!handlers.has(type)) handlers.set(type, new Set());
    handlers.get(type)!.add(fn);
  },
  removeEventListener: (type: string, fn: (e: any) => void) => handlers.get(type)?.delete(fn),
};
function dispatch(detail: unknown) {
  for (const fn of handlers.get('myraa:mobile-live') || []) fn({ detail });
}
class FakeSocket {
  static OPEN = 1;
  static instances: FakeSocket[] = [];
  readyState = 0;
  bufferedAmount = 0;
  sent: string[] = [];
  onopen: (() => void) | null = null;
  onmessage: ((e: { data: string }) => void) | null = null;
  onerror: (() => void) | null = null;
  onclose: ((e: { code: number }) => void) | null = null;
  constructor(public url: string) { FakeSocket.instances.push(this); }
  send(data: string) { this.sent.push(data); }
  close() { this.readyState = 3; }
  open() { this.readyState = 1; this.onopen?.(); }
  message(value: unknown) { this.onmessage?.({ data: JSON.stringify(value) }); }
  serverClose(code = 1006) { this.readyState = 3; this.onclose?.({ code }); }
  setup() { return JSON.parse(this.sent[0]).setup; }
}
(globalThis as any).WebSocket = FakeSocket;
const tick = () => new Promise<void>(resolve => setImmediate(resolve));

function rig() {
  FakeSocket.instances = [];
  const calls = { start: [] as string[], renew: [] as string[], end: 0 };
  const transport = new MobileLiveTransport({
    startLive: id => calls.start.push(id),
    renewLive: id => calls.renew.push(id),
    endLive: () => { calls.end += 1; },
  });
  const packets: any[] = [];
  transport.onmessage = (e: any) => packets.push(JSON.parse(e.data));
  const token = (id: string) => dispatch({ type: 'live-token', id, token: 'auth_tokens/test', model: 'gemini-live', language: 'bn-IN' });
  return { transport, calls, packets, token };
}

// ---- setup payload, buffering, relax sequence, backoff, healthy reset -----
{
  const { transport, calls, packets, token } = rig();
  token(calls.start[0]);
  const s1 = FakeSocket.instances[0];
  s1.open();
  const setup = s1.setup();
  assert.equal(setup.generationConfig.speechConfig.languageCode, 'bn-IN');
  const vad = setup.realtimeInputConfig.automaticActivityDetection;
  assert.deepEqual(
    [vad.startOfSpeechSensitivity, vad.endOfSpeechSensitivity, vad.prefixPaddingMs, vad.silenceDurationMs],
    ['START_SENSITIVITY_HIGH', 'END_SENSITIVITY_LOW', 300, 900]);
  // Speech before setupComplete is buffered, not dropped or sent early.
  transport.send(JSON.stringify({ audio: 'AAA' }));
  assert.equal(s1.sent.length, 1, 'only setup sent before setupComplete');
  s1.message({ setupComplete: {} });
  await tick();
  assert.ok(packets.some(p => p.type === 'status' && p.status === 'connected'));
  assert.ok(s1.sent.some(m => m.includes('"AAA"')), 'buffered PCM flushes on setupComplete');
  s1.message({ sessionResumptionUpdate: { resumable: true, newHandle: 'handle-1' } });
  await tick();

  // Drop seconds after setupComplete: streak must NOT have reset, reconnect
  // is surfaced and delayed ~1 s instead of firing immediately.
  s1.serverClose();
  assert.ok(packets.some(p => p.type === 'status' && p.status === 'reconnecting'));
  transport.send(JSON.stringify({ audio: 'BBB' }));
  advance(999);
  assert.equal(calls.renew.length, 0, 'no zero-delay reconnect');
  advance(400);
  assert.equal(calls.renew.length, 1);
  token(calls.renew[0]);
  const s2 = FakeSocket.instances[1];
  s2.open();
  assert.equal(s2.setup().sessionResumption.handle, 'handle-1', 'handle kept after a healthy socket drops');
  assert.ok(!s2.sent.some(m => m.includes('"BBB"')), 'buffer waits for setupComplete');

  // Pre-setup rejection #1: stale handle is cleared, extras stay.
  s2.serverClose();
  advance(2400); // attempt 2 backoff 2 s + jitter
  assert.equal(calls.renew.length, 2);
  token(calls.renew[1]);
  const s3 = FakeSocket.instances[2];
  s3.open();
  assert.equal(s3.setup().sessionResumption.handle, undefined);
  assert.equal(s3.setup().generationConfig.speechConfig.languageCode, 'bn-IN');

  // Pre-setup rejection #2 (server error): extras incl. languageCode drop.
  s3.message({ error: { message: 'bad setup' } });
  await tick();
  advance(4400); // attempt 3 backoff 4 s + jitter
  assert.equal(calls.renew.length, 3);
  token(calls.renew[2]);
  const s4 = FakeSocket.instances[3];
  s4.open();
  assert.equal(s4.setup().generationConfig.speechConfig.languageCode, undefined);
  assert.equal(s4.setup().contextWindowCompression, undefined);
  assert.equal(s4.setup().sessionResumption, undefined);
  s4.message({ setupComplete: {} });
  await tick();
  assert.ok(s4.sent.some(m => m.includes('"BBB"')), 'speech during reconnect is delivered');

  // A completed turn proves health: next drop backs off from 1 s again.
  s4.message({ serverContent: { turnComplete: true } });
  await tick();
  s4.serverClose();
  advance(1400);
  assert.equal(calls.renew.length, 4, 'streak reset after completed turn');
  transport.close();
  assert.equal(calls.end, 1);
}

// ---- reconnect cap: setupComplete-then-drop cannot loop forever -----------
{
  const { transport, calls, packets, token } = rig();
  token(calls.start[0]);
  for (let attempt = 0; attempt < 5; attempt++) {
    const socket = FakeSocket.instances[attempt];
    socket.open();
    socket.message({ setupComplete: {} });
    await tick();
    socket.serverClose();
    advance(9000);
    if (calls.renew[attempt]) token(calls.renew[attempt]);
  }
  assert.equal(calls.renew.length, 4, 'bounded reconnect attempts per failure streak');
  assert.ok(packets.some(p => p.type === 'error'), 'call ends honestly after the cap');
  transport.close();
}

// ---- static guards: native beep loop, renew path, watchdog, gain ----------
const activity = readFileSync('app/src/main/java/com/myraa/mobile/MainActivity.java', 'utf8');
const audio = readFileSync('src/lib/audio.ts', 'utf8');
const listen = activity.slice(activity.indexOf('private void listenNativeVoice(String id, int mine, boolean silentRetry)'));
assert.ok(listen.indexOf('BeepMuter.mute(this)') < listen.indexOf('liveRecognizer.startListening(intent)'),
  'recognizer start ding is muted');
assert.match(listen, /onEndOfSpeech\(\) \{ BeepMuter\.mute/);
assert.doesNotMatch(listen, /onReadyForSpeech[\s\S]{0,200}nativeRapidEmptyErrors = 0/,
  'empty streak must not reset on ready');
assert.doesNotMatch(activity, /scheduleNativeListen\([^)]*,\s*(260|320)L\)/, 'no sub-second recognizer restart');
assert.match(activity, /nativeRestartDelayMs/);
const renew = activity.slice(activity.indexOf('public void renewLive'), activity.indexOf('public String startNativeCapture'));
assert.match(renew, /claimSession\(\)/);
assert.match(renew, /pauseForLive\(\)/);
const provision = activity.slice(activity.indexOf('private void provisionLive(String id, boolean renew, boolean forceNative)'));
const catchRegion = provision.slice(provision.indexOf('} catch (Exception error) {'));
assert.ok(catchRegion.indexOf('if (renew)') !== -1
  && catchRegion.indexOf('if (renew)') < catchRegion.indexOf('startNativeVoiceSession'),
  'renew failure reports live-error instead of native fallback');
assert.match(activity, /CONTINUOUS DELIVERY — NEVER STOP AND ASK/);
assert.doesNotMatch(activity, /10–15 words/);
assert.match(audio, /document\.hidden/);
assert.match(audio, /visibleSince < 5000|Date\.now\(\) - this\.visibleSince < 5000/);
assert.doesNotMatch(audio, /\* 1\.15/, 'no extra output gain multiplier');
assert.match(audio, /status === "reconnecting"/);

console.log('Voice Live reconnect/backoff/buffer/beep guards passed.');
