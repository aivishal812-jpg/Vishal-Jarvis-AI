/**
 * Preview background-sound fix tests: shim injection (idempotent, placement),
 * message constants, shim contents, and actual suspend/resume behavior of
 * the shim JS against fake AudioContext/media/Tone/speechSynthesis.
 * Run with `npm test`.
 */
import assert from 'node:assert/strict';
import vm from 'node:vm';
import {
  PREVIEW_AUDIO_SHIM_JS,
  PREVIEW_AUDIO_SHIM_MARKER,
  PREVIEW_AUDIO_SHIM_TAG,
  PREVIEW_RESUME_MESSAGE,
  PREVIEW_SUSPEND_MESSAGE,
  injectPreviewAudioShim,
} from '../src/mobile/studio/previewAudio';

// Message constants (parent <-> preview iframe protocol).
assert.equal(PREVIEW_SUSPEND_MESSAGE, 'jarvis-preview-suspend');
assert.equal(PREVIEW_RESUME_MESSAGE, 'jarvis-preview-resume');
assert.ok(PREVIEW_AUDIO_SHIM_TAG.startsWith(PREVIEW_AUDIO_SHIM_MARKER));
assert.ok(PREVIEW_AUDIO_SHIM_TAG.includes(`<script>${PREVIEW_AUDIO_SHIM_JS}</script>`));

// Shim handles every sound source a made game can use.
for (const needle of [
  PREVIEW_SUSPEND_MESSAGE,
  PREVIEW_RESUME_MESSAGE,
  'AudioContext',
  'webkitAudioContext',
  'HTMLMediaElement',
  'querySelectorAll',
  'getTransport',
  '.Transport',
  'speechSynthesis',
  '.cancel()',
  'pagehide',
  'visibilitychange',
  '.suspend()',
  '.resume()',
  '.pause()',
]) {
  assert.ok(PREVIEW_AUDIO_SHIM_JS.includes(needle), `shim contains ${needle}`);
}
assert.ok(!/<\/script/i.test(PREVIEW_AUDIO_SHIM_JS), 'shim cannot break out of its script tag');

// Injection placement: right after <head...>, before any user script.
{
  const html = '<!doctype html><html><head><title>G</title><script>game()</script></head><body>x</body></html>';
  const out = injectPreviewAudioShim(html);
  assert.ok(out.startsWith('<!doctype html><html><head>' + PREVIEW_AUDIO_SHIM_MARKER));
  assert.ok(out.indexOf(PREVIEW_AUDIO_SHIM_MARKER) < out.indexOf('game()'), 'shim runs before user code');
  assert.ok(out.includes('<title>G</title>') && out.includes('<body>x</body>'), 'original doc preserved');
}
{
  const out = injectPreviewAudioShim('<HTML><HEAD lang="en"><meta charset="UTF-8"></HEAD><BODY>y</BODY></HTML>');
  assert.ok(out.startsWith('<HTML><HEAD lang="en">' + PREVIEW_AUDIO_SHIM_MARKER), 'head attrs + case handled');
}
// No <head>: prepended.
{
  const out = injectPreviewAudioShim('<body><script>game()</script></body>');
  assert.ok(out.startsWith(PREVIEW_AUDIO_SHIM_TAG));
  assert.ok(out.indexOf(PREVIEW_AUDIO_SHIM_MARKER) < out.indexOf('game()'));
  assert.ok(injectPreviewAudioShim('').startsWith(PREVIEW_AUDIO_SHIM_TAG));
}
// Idempotent: injecting twice changes nothing the second time.
{
  const once = injectPreviewAudioShim('<html><head></head><body>z</body></html>');
  const twice = injectPreviewAudioShim(once);
  assert.equal(twice, once);
  assert.equal(twice.split(PREVIEW_AUDIO_SHIM_MARKER).length - 1, 1, 'exactly one shim');
}

/* ---------- Behavioral: run the shim against fakes ---------- */
{
  type Listener = (ev: unknown) => void;
  const winListeners = new Map<string, Listener[]>();
  const docListeners = new Map<string, Listener[]>();
  const on = (map: Map<string, Listener[]>) => (type: string, fn: Listener) => {
    map.set(type, [...(map.get(type) || []), fn]);
  };
  const fire = (map: Map<string, Listener[]>, type: string, ev: unknown = {}) => {
    for (const fn of map.get(type) || []) fn(ev);
  };

  class FakeAudioContext {
    state = 'running';
    suspend() { this.state = 'suspended'; return Promise.resolve(); }
    resume() { this.state = 'running'; return Promise.resolve(); }
  }
  class FakeWebkitAudioContext extends FakeAudioContext {}
  class FakeMediaElement {
    paused = true;
    ended = false;
    play() { this.paused = false; return Promise.resolve(); }
    pause() { this.paused = true; }
  }
  const transport = {
    state: 'started',
    pause() { this.state = 'paused'; },
    start() { this.state = 'started'; },
  };
  const speech = { cancelled: 0, cancel() { this.cancelled++; } };
  const domMedia: FakeMediaElement[] = [];

  const sandbox: Record<string, unknown> = {
    console,
    Promise,
    Reflect,
    AudioContext: FakeAudioContext,
    webkitAudioContext: FakeWebkitAudioContext,
    HTMLMediaElement: FakeMediaElement,
    Tone: { getTransport: () => transport, Transport: transport },
    speechSynthesis: speech,
    addEventListener: on(winListeners),
    document: {
      hidden: false,
      visibilityState: 'visible',
      addEventListener: on(docListeners),
      querySelectorAll: () => domMedia,
    },
  };
  sandbox.window = sandbox;
  vm.createContext(sandbox);
  vm.runInContext(PREVIEW_AUDIO_SHIM_JS, sandbox);

  const Ctx = sandbox.AudioContext as typeof FakeAudioContext;
  const ctx = new Ctx();
  assert.ok(ctx instanceof FakeAudioContext, 'wrapped constructor still constructs the real class');
  assert.equal(ctx.state, 'running');
  const webkitCtx = new (sandbox.webkitAudioContext as typeof FakeAudioContext)();

  const viaPlay = new FakeMediaElement();
  domMedia.push(viaPlay);
  void viaPlay.play();
  const autoplayed = new FakeMediaElement(); // playing without play(): found via DOM query
  autoplayed.paused = false;
  domMedia.push(autoplayed);
  const idle = new FakeMediaElement(); // never played: must stay paused across resume
  domMedia.push(idle);

  const send = (type: string) => fire(winListeners, 'message', { data: { type } });

  // Suspend: contexts, media, Tone transport, and speech all stop.
  send(PREVIEW_SUSPEND_MESSAGE);
  assert.equal(ctx.state, 'suspended');
  assert.equal(webkitCtx.state, 'suspended');
  assert.equal(viaPlay.paused, true);
  assert.equal(autoplayed.paused, true);
  assert.equal(transport.state, 'paused');
  assert.equal(speech.cancelled, 1);

  // Sound started while suspended is held, not heard.
  void idle.play();
  assert.equal(idle.paused, true, 'play() while suspended does not sound');
  const lateCtx = new Ctx();
  assert.equal(lateCtx.state, 'suspended', 'AudioContext created while suspended starts suspended');

  // Resume: exactly what was playing (plus held play()) comes back.
  send(PREVIEW_RESUME_MESSAGE);
  assert.equal(ctx.state, 'running');
  assert.equal(lateCtx.state, 'running');
  assert.equal(viaPlay.paused, false);
  assert.equal(autoplayed.paused, false);
  assert.equal(idle.paused, false, 'held play() resumes');
  assert.equal(transport.state, 'started');

  // Media the user paused themselves is not resurrected by suspend/resume.
  viaPlay.pause();
  send(PREVIEW_SUSPEND_MESSAGE);
  send(PREVIEW_RESUME_MESSAGE);
  assert.equal(viaPlay.paused, true, 'user-paused media stays paused');
  assert.equal(autoplayed.paused, false);

  // Backstops inside the iframe: visibility hidden and pagehide suspend.
  (sandbox.document as { hidden: boolean }).hidden = true;
  fire(docListeners, 'visibilitychange');
  assert.equal(ctx.state, 'suspended', 'visibilitychange hidden suspends');
  send(PREVIEW_RESUME_MESSAGE);
  assert.equal(ctx.state, 'running');
  fire(winListeners, 'pagehide');
  assert.equal(ctx.state, 'suspended', 'pagehide suspends');
  assert.equal(autoplayed.paused, true);
}

console.log('preview-audio.test.ts: all assertions passed');
