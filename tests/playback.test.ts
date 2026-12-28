/**
 * Regression tests for the P0 premature voice cut-off.
 * A fake Web Audio graph drives the real GaplessPcmPlayer: no arbitrary
 * delays, no device, deterministic chunk/chunk-end/turnComplete ordering.
 */
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { GaplessPcmPlayer } from '../src/lib/audio';

class FakeBuffer { constructor(public duration: number, private data: Float32Array) {} getChannelData() { return this.data; } }
class FakeSource {
  buffer: FakeBuffer | null = null; onended: (() => void) | null = null; startedAt = -1; stopped = false;
  connect() {}
  start(when: number) { this.startedAt = when; }
  stop() { this.stopped = true; }
  finish() { this.onended?.(); }
}
class FakeContext {
  currentTime = 0; state = 'running'; sources: FakeSource[] = []; resumeCalls = 0;
  createBuffer(_c: number, length: number, rate: number) { return new FakeBuffer(length / rate, new Float32Array(length)); }
  createBufferSource() { const s = new FakeSource(); this.sources.push(s); return s; }
  async resume() { this.resumeCalls += 1; this.state = 'running'; }
}
const chunk = (seconds: number) => new Float32Array(Math.round(seconds * 24000)).fill(0.25);
function rig() {
  const ctx = new FakeContext(); const events: string[] = [];
  const player = new GaplessPcmPlayer(ctx as never, {}, {
    onTurnStarted: () => events.push('started'),
    onTurnFinished: () => events.push('finished'),
  });
  return { ctx, events, player };
}

// TEST 2/5: long multi-chunk, multi-sentence response is never cut at chunk 1.
{
  const { ctx, events, player } = rig();
  for (let i = 0; i < 10; i++) player.enqueue(chunk(0.5));
  assert.equal(ctx.sources.length, 10, 'every chunk must be scheduled');
  for (let i = 1; i < 10; i++) assert.ok(Math.abs(ctx.sources[i].startedAt - (0.35 + i * 0.5)) < 1e-6, 'gapless in-order schedule');
  ctx.sources.forEach(s => s.finish());
  assert.deepEqual(events, ['started'], 'chunk endings alone must not finish the turn');
  player.markTurnComplete();
  assert.deepEqual(events, ['started', 'finished'], 'turn finishes only after turnComplete AND drain');
}
// TEST: turnComplete arriving while audio still scheduled does not cut it.
{
  const { ctx, events, player } = rig();
  player.enqueue(chunk(1)); player.enqueue(chunk(1)); player.markTurnComplete();
  ctx.sources[0].finish();
  assert.deepEqual(events, ['started'], 'remaining scheduled audio must keep playing');
  ctx.sources[1].finish();
  assert.deepEqual(events, ['started', 'finished']);
}
// TEST 4/11: consecutive turns do not interrupt each other; turn 2 starts clean.
{
  const { ctx, events, player } = rig();
  player.enqueue(chunk(0.2)); player.markTurnComplete(); ctx.sources[0].finish();
  player.enqueue(chunk(0.2)); player.markTurnComplete(); ctx.sources[1].finish();
  assert.deepEqual(events, ['started', 'finished', 'started', 'finished']);
}
// Interruption: only explicit interrupt stops playback; stale ends are ignored.
{
  const { ctx, events, player } = rig();
  player.enqueue(chunk(1)); player.enqueue(chunk(1));
  player.interrupt();
  assert.ok(ctx.sources.every(s => s.stopped), 'interrupt stops scheduled sources');
  ctx.sources.forEach(s => s.finish()); // stale onended from the dead turn
  player.enqueue(chunk(0.2)); player.markTurnComplete(); ctx.sources[2].finish();
  assert.deepEqual(events, ['started', 'started', 'finished'], 'stale sources must not finish the new turn');
}
// Suspended context (background / focus loss): resume is requested, audio is kept.
{
  const { ctx, player } = rig();
  ctx.state = 'suspended';
  player.enqueue(chunk(0.5));
  assert.ok(ctx.resumeCalls >= 1, 'suspended context must be resumed');
  assert.equal(ctx.sources.length, 1, 'chunk must not be discarded while suspended');
  player.markTurnComplete(); ctx.sources[0].finish();
  assert.equal(player.hasPendingAudio, false);
}
// Source-level guards wired into the session / transport / native paths.
const audio = readFileSync('src/lib/audio.ts', 'utf8');
const transport = readFileSync('src/mobile/LiveTransport.ts', 'utf8');
const ui = readFileSync('src/mobile/main.ts', 'utf8');
const activity = readFileSync('app/src/main/java/com/myraa/mobile/MainActivity.java', 'utf8');
assert.match(audio, /const shouldForward = this\.updateVoiceActivity\(floats\);[\s\S]*?if \(shouldForward/, 'native frames must respect VAD (speaker echo caused server interruption)');
assert.doesNotMatch(audio, /activeSources/, 'legacy per-chunk source list must stay removed');
assert.match(audio, /onstatechange/, 'output context suspension must self-recover');
assert.match(audio, /deferredDisconnect/, 'session close must drain queued speech first');
assert.match(audio, /preContextChunks/, 'chunks arriving before the graph exists must be preserved');
assert.match(audio, /bargeInSustainMs = 160/, 'barge-in must react within ~200ms, sustained just enough to reject echo bursts');
assert.match(audio, /nativeSpeechHint && rms < threshold \* 1\.6/, 'quiet echo must not interrupt, but a loud user voice overrides the enhancer verdict');
assert.match(audio, /duckPlayback/, 'playback must duck instantly when a barge-in candidate starts');
assert.match(audio, /FIRST_CHUNK_LEAD_S = 0\.35/, 'first chunk must pre-buffer against network jitter');
assert.match(audio, /REBUFFER_LEAD_S = 0\.25/, 'mid-turn underrun must re-buffer instead of cutting word by word');
assert.match(audio, /maybeAutoContinue/, 'long-form delivery must auto-continue without asking');
assert.match(transport, /receiveChain/, 'Live messages must stay in arrival order');
assert.doesNotMatch(ui, /document\.hidden\) \{[^}]*stopSpeech/, 'minimising must not stop TTS');
assert.doesNotMatch(activity, /if\(pendingLiveId==null&&!keep\)cancelLive\(\);if\(tts!=null\)tts\.stop\(\);/, 'onPause must not stop TTS');
const capture = readFileSync('app/src/main/java/com/myraa/mobile/AudioCaptureEngine.java', 'utf8');
assert.match(capture, /MODE_IN_COMMUNICATION/, 'hardware echo cancellation requires communication mode during Live capture');
assert.match(capture, /setMode\(previousMode\)/, 'previous audio mode must be restored after capture');
console.log('Playback regression tests passed: no premature termination, ordered gapless chunks, turn-aware completion.');

// Playback clock for karaoke sync: position tracks scheduled audio.
{
  const { ctx, player } = rig();
  player.enqueue(chunk(1));
  player.enqueue(chunk(1));
  let clock = player.playbackClock();
  assert.equal(clock.duration, 2, 'duration = scheduled audio');
  assert.equal(clock.position, 0, 'position 0 during pre-buffer lead');
  ctx.currentTime = 0.35 + 1; // 1s into speech
  clock = player.playbackClock();
  assert.ok(Math.abs(clock.position - 1) < 1e-6, 'position follows audio timeline');
  player.markTurnComplete();
  assert.equal(player.playbackClock().complete, true);
  player.interrupt();
  assert.equal(player.playbackClock().duration, 0, 'clock resets on interrupt');
  console.log('Playback clock tests passed.');
}

// ---- Adaptive jitter buffer (anti-stutter) -------------------------------
// Fake timers: the hold-flush callback is captured and fired manually, so
// these tests are deterministic and never wait on a real clock.
function rigWithFakeTimers() {
  const ctx = new FakeContext(); const events: string[] = [];
  let pending: { cb: () => void; ms: number } | null = null;
  let armCount = 0;
  const player = new GaplessPcmPlayer(ctx as never, {}, {
    onTurnStarted: () => events.push('started'),
    onTurnFinished: () => events.push('finished'),
  }, {
    setTimeoutFn: (cb, ms) => { armCount += 1; pending = { cb, ms }; return pending; },
    clearTimeoutFn: (handle) => { if (pending === handle) pending = null; },
  });
  return {
    ctx, events, player,
    get pendingTimer() { return pending; },
    get armCount() { return armCount; },
    fireTimer() { const t = pending; pending = null; t?.cb(); },
  };
}
const approx = (a: number, b: number) => Math.abs(a - b) < 1e-6;

// Jitter hold: scheduling waits until ~0.30 s is buffered, then starts once.
{
  const rigged = rigWithFakeTimers();
  const { ctx, player } = rigged;
  assert.ok(approx(player.jitterHoldSeconds, 0.30), 'initial jitter hold ~0.30s');
  player.enqueue(chunk(0.1));
  player.enqueue(chunk(0.1));
  assert.equal(ctx.sources.length, 0, 'held below jitter target: nothing scheduled yet');
  assert.ok(approx(player.bufferedSeconds, 0.2));
  assert.equal(rigged.pendingTimer?.ms, 250, 'hold-flush timer armed at ~250ms');
  assert.equal(rigged.armCount, 1, 'trickling chunks must not re-arm/push back the flush timer');
  player.enqueue(chunk(0.1)); // 0.30 s buffered: target reached
  assert.equal(ctx.sources.length, 2, 'scheduling starts once hold target is buffered');
  assert.ok(approx(ctx.sources[0].startedAt, 0.35), 'first-chunk lead preserved');
  assert.ok(approx(ctx.sources[0].buffer!.duration, 0.2), 'held chunks coalesced to >=120ms buffers');
  assert.ok(approx(ctx.sources[1].startedAt, 0.55), 'held buffers scheduled gaplessly');
  assert.equal(rigged.pendingTimer, null, 'flush timer cleared once scheduling starts');
  player.markTurnComplete(); ctx.sources.forEach(src => src.finish());
  assert.deepEqual(rigged.events, ['started', 'finished']);
}
// Hold-flush timer: a short utterance never stalls waiting for the target.
{
  const rigged = rigWithFakeTimers();
  const { ctx, player } = rigged;
  player.enqueue(chunk(0.1));
  assert.equal(ctx.sources.length, 0);
  rigged.fireTimer();
  assert.equal(ctx.sources.length, 1, 'timer force-pumps held audio');
  assert.ok(approx(ctx.sources[0].startedAt, 0.35));
  player.markTurnComplete(); ctx.sources[0].finish();
  assert.deepEqual(rigged.events, ['started', 'finished']);
}
// turnComplete flushes a short held utterance immediately.
{
  const { ctx, player } = rigWithFakeTimers();
  player.enqueue(chunk(0.2));
  assert.equal(ctx.sources.length, 0, 'short chunk held');
  player.markTurnComplete();
  assert.equal(ctx.sources.length, 1, 'turnComplete must flush held audio');
  ctx.sources[0].finish();
  assert.equal(player.hasPendingAudio, false);
}
// Interrupt cancels the hold: stale timer fire schedules nothing.
{
  const rigged = rigWithFakeTimers();
  const { ctx, player } = rigged;
  player.enqueue(chunk(0.1));
  const stale = rigged.pendingTimer?.cb;
  player.interrupt();
  assert.equal(rigged.pendingTimer, null, 'interrupt clears hold timer');
  stale?.();
  assert.equal(ctx.sources.length, 0, 'stale hold timer must not schedule after interrupt');
  assert.equal(player.hasPendingAudio, false);
}
// Underrun adaptation: gap mid-turn grows hold + lead (once per episode),
// restart waits for the bigger cushion; a later clean turn decays it.
{
  const { ctx, events, player } = rigWithFakeTimers();
  player.enqueue(chunk(0.5)); // starts 0.35, ends 0.85
  assert.equal(ctx.sources.length, 1);
  ctx.currentTime = 2; // network/main-thread hiccup: timeline ran dry
  player.enqueue(chunk(0.1));
  assert.equal(player.underrunCount, 1, 'mid-turn gap counted as underrun');
  assert.ok(approx(player.jitterHoldSeconds, 0.45), 'hold grows on underrun');
  assert.ok(approx(player.adaptiveLeadSeconds, 0.40), 'lead grows on underrun');
  assert.equal(ctx.sources.length, 1, 'restart held for the bigger cushion');
  player.enqueue(chunk(0.1));
  player.enqueue(chunk(0.1)); // 0.30 s held, still below 0.45 s target
  assert.equal(player.underrunCount, 1, 'one underrun per restart episode, not per chunk');
  assert.equal(ctx.sources.length, 1);
  player.enqueue(chunk(0.2)); // 0.50 s held: target reached
  assert.equal(ctx.sources.length, 3, 'held audio scheduled (coalesced) once cushion buffered');
  assert.ok(approx(ctx.sources[1].startedAt, 2.40), 'restart uses grown adaptive lead');
  player.markTurnComplete();
  ctx.sources.forEach(s => s.finish());
  assert.deepEqual(events, ['started', 'finished']);
  assert.ok(approx(player.jitterHoldSeconds, 0.45), 'no decay after a turn with an underrun');
  // Next turn is clean: cushion decays halfway back toward baseline.
  player.enqueue(chunk(0.5));
  const cleanSource = ctx.sources[ctx.sources.length - 1];
  assert.ok(approx(cleanSource.startedAt, 2.40), 'adapted lead still applies to next turn start');
  player.markTurnComplete(); cleanSource.finish();
  assert.ok(approx(player.jitterHoldSeconds, 0.375), 'hold decays after clean turn');
  assert.ok(approx(player.adaptiveLeadSeconds, 0.325), 'lead decays after clean turn');
}
// Scheduled-ahead cap: excess stays queued, pumped gaplessly on source end.
{
  const { ctx, events, player } = rigWithFakeTimers();
  for (let i = 0; i < 10; i++) player.enqueue(chunk(1));
  assert.equal(ctx.sources.length, 6, 'scheduled-ahead capped at ~6s');
  assert.equal(player.queuedCount, 4, 'rest held in queue, not scheduled minutes ahead');
  assert.ok(approx(player.playbackClock().duration, 10), 'clock duration includes queued audio');
  ctx.currentTime = 1.35; // first source ends
  ctx.sources[0].finish();
  assert.equal(ctx.sources.length, 7, 'source end pumps one more buffer');
  assert.ok(approx(ctx.sources[6].startedAt, 6.35), 'pumped buffer stays gapless');
  player.markTurnComplete();
  let idx = 1;
  while (!events.includes('finished') && idx < ctx.sources.length) {
    ctx.currentTime += 1;
    ctx.sources[idx].finish();
    idx += 1;
  }
  assert.equal(ctx.sources.length, 10, 'every queued chunk eventually scheduled');
  assert.deepEqual(events, ['started', 'finished'], 'cap-held turn still finishes cleanly');
}
// Coalescing: tiny chunks merge into >=120 ms buffers.
{
  const { ctx, player } = rigWithFakeTimers();
  for (let i = 0; i < 15; i++) player.enqueue(chunk(0.02)); // 0.30 s total
  assert.equal(ctx.sources.length, 3, 'micro-chunks coalesced, not one source each');
  assert.ok(approx(ctx.sources[0].buffer!.duration, 0.12));
  assert.ok(approx(ctx.sources[1].buffer!.duration, 0.12));
  assert.ok(approx(ctx.sources[2].buffer!.duration, 0.06));
  assert.ok(approx(ctx.sources[1].startedAt, 0.47));
  player.interrupt();
}
// Anti-stutter wiring guards: transcript batching + orb frame cap.
assert.match(ui, /queueModelTranscript\(text\)/, 'model transcript must be batched, not appended per token');
assert.match(ui, /setTimeout\(flushModelTranscriptBatch, 150\)/, 'transcript batch window ~150ms');
assert.match(ui, /flushModelTranscriptBatch\(\); flushLiveTurn\(\); liveOrb\?\.flushTranscript\(\)/, 'batch flushes on turn end');
const orb = readFileSync('src/mobile/LiveOrb.ts', 'utf8');
assert.match(orb, /ts - this\.lastRenderTs < 15/, 'LiveOrb rendering capped at ~60fps');
console.log('Adaptive jitter buffer tests passed: hold, flush timer, underrun growth/decay, scheduled-ahead cap, coalescing.');
