/**
 * Intent routing + SEARCH/REPLACE patch tests.
 * Regression target: casual talk while a game runs must classify as
 * 'conversation' (no rebuild); explicit changes classify as 'edit'
 * and apply as targeted, all-or-nothing patches.
 */
import assert from 'node:assert/strict';
import { classifyGameIntent } from '../src/mobile/studio/intent';
import { parsePatches, applyPatches } from '../src/mobile/studio/patch';

const active = { gameActive: true };
const idle = { gameActive: false };

// --- Casual talk during a game: conversation, game untouched. ---
for (const t of [
  'wow, this game is awesome!',
  'I finally won!',
  'what is the score?',
  'how do I add friends in this game?',
  'why is the car so fast?',
  'আজকের আবহাওয়া কেমন?',
  'গেমটা দারুণ হয়েছে!',
  'আমি জিতেছি!',
  'কীভাবে speed বাড়াবো?',
  'game ta onek moja!',
  'ami jitechi!',
  "don't change anything, it's perfect",
  'বদলিও না, এমনই ভালো',
  'change koro na please',
  'tell me a joke',
  'আজকে ক্রিকেটের স্কোর কত?',
]) {
  assert.equal(classifyGameIntent(t, active), 'conversation', `casual: ${t}`);
}

// --- Explicit changes to the existing game: edit. ---
for (const t of [
  'add rain to the game',
  'can you add rain?',
  'make it faster',
  'make the car red',
  'turn the car blue',
  'remove the traffic',
  'more coins please',
  'increase the speed',
  'make it rain',
  'গাড়ির রং লাল করো',
  'রং বদলাও',
  'বৃষ্টি যোগ করো',
  'speed বাড়াও',
  'আরও কয়েন যোগ করো',
  'ট্রাফিক সরাও',
  'brishti jog koro',
  'speed barao',
  'rong lal koro',
  'Modify my existing Canvas project "Racer" according to this request: "add rain"',
]) {
  assert.equal(classifyGameIntent(t, active), 'edit', `edit: ${t}`);
}

// --- Explicit new/another game: new-build (even while one is active). ---
for (const t of [
  'build a snake game',
  'make another game',
  'create a new racing game with rain',
  'একটা 3D কার রেসিং গেম বানিয়ে দাও',
  'নতুন একটা গেম বানাও',
  'আরেকটা গেম বানাও',
  'ekta snake game banao',
  'notun game banao',
]) {
  assert.equal(classifyGameIntent(t, active), 'new-build', `new-build active: ${t}`);
  assert.equal(classifyGameIntent(t, idle), 'new-build', `new-build idle: ${t}`);
}

// --- Broken game: fix. ---
for (const t of [
  'the game is broken, fix it',
  'it shows a blank screen',
  'there is an error, please fix the game',
  'গেমটা কাজ করছে না, ঠিক করো',
  'এরর দেখাচ্ছে',
  'game ta kaj korche na, thik koro',
  'Fix the runtime JavaScript error in "Racer". Runtime error(s): x is not defined',
]) {
  assert.equal(classifyGameIntent(t, active), 'fix', `fix: ${t}`);
}

// --- Without an active game: only build requests leave conversation. ---
assert.equal(classifyGameIntent('hello Jarvis', idle), 'conversation');
assert.equal(classifyGameIntent('আজকের আবহাওয়া কেমন?', idle), 'conversation');
assert.equal(classifyGameIntent('add rain', idle), 'conversation');
assert.equal(classifyGameIntent('', active), 'conversation');
assert.equal(classifyGameIntent('   ', idle), 'conversation');

// --- Patch parsing. ---
const html = [
  '<!doctype html>',
  '<html><body>',
  '<script>',
  'const CONFIG = { speed: 5, color: "red" };',
  'function draw() {',
  '  ctx.fillStyle = CONFIG.color;',
  '}',
  '</script>',
  '</body></html>',
].join('\n');

const raw = [
  'Here is the patch:',
  '<<<<<<< SEARCH',
  'const CONFIG = { speed: 5, color: "red" };',
  '=======',
  'const CONFIG = { speed: 9, color: "blue" };',
  '>>>>>>> REPLACE',
].join('\n');
const blocks = parsePatches(raw);
assert.equal(blocks.length, 1);
assert.equal(blocks[0].search, 'const CONFIG = { speed: 5, color: "red" };');
assert.equal(blocks[0].replace, 'const CONFIG = { speed: 9, color: "blue" };');
assert.deepEqual(parsePatches('no blocks here'), []);
assert.deepEqual(parsePatches(''), []);

// --- Exact unique match applies, rest preserved byte-for-byte. ---
{
  const r = applyPatches(html, blocks);
  assert.equal(r.ok, true);
  assert.equal(r.applied, 1);
  assert.deepEqual(r.failed, []);
  assert.ok(r.html.includes('speed: 9, color: "blue"'));
  assert.ok(r.html.includes('function draw()'));
  assert.equal(r.html.replace('speed: 9, color: "blue"', 'speed: 5, color: "red"'), html);
}

// --- Multiple blocks apply sequentially. ---
{
  const r = applyPatches(html, parsePatches([
    '<<<<<<< SEARCH',
    'speed: 5',
    '=======',
    'speed: 9',
    '>>>>>>> REPLACE',
    '<<<<<<< SEARCH',
    'ctx.fillStyle = CONFIG.color;',
    '=======',
    'ctx.fillStyle = CONFIG.color; drawRain();',
    '>>>>>>> REPLACE',
  ].join('\n')));
  assert.equal(r.ok, true);
  assert.equal(r.applied, 2);
  assert.ok(r.html.includes('drawRain()'));
}

// --- Whitespace-tolerant fallback (indentation/spacing differ). ---
{
  const r = applyPatches(html, [{
    search: 'function draw() {\nctx.fillStyle=CONFIG.color;\n}',
    replace: 'function draw() {\n  ctx.fillStyle = CONFIG.color;\n  drawRain();\n}',
  }]);
  assert.equal(r.ok, true, JSON.stringify(r.failed));
  assert.ok(r.html.includes('drawRain()'));
}

// --- Not found: all-or-nothing, original returned untouched. ---
{
  const r = applyPatches(html, [
    { search: 'speed: 5', replace: 'speed: 9' },
    { search: 'const MISSING = true;', replace: 'const MISSING = false;' },
  ]);
  assert.equal(r.ok, false);
  assert.equal(r.applied, 0);
  assert.equal(r.html, html, 'failed patch must not partially corrupt');
  assert.deepEqual(r.failed, [{ index: 1, reason: 'not-found' }]);
}

// --- Ambiguous (matches twice): refused, original untouched. ---
{
  const dup = '<p>score</p>\n<p>score</p>';
  const r = applyPatches(dup, [{ search: '<p>score</p>', replace: '<p>points</p>' }]);
  assert.equal(r.ok, false);
  assert.equal(r.html, dup);
  assert.deepEqual(r.failed, [{ index: 0, reason: 'ambiguous' }]);
}

// --- Empty search / no blocks: refused. ---
{
  const r = applyPatches(html, [{ search: '  ', replace: 'x' }]);
  assert.equal(r.ok, false);
  assert.deepEqual(r.failed, [{ index: 0, reason: 'empty-search' }]);
  assert.equal(applyPatches(html, []).ok, false);
  assert.equal(applyPatches(html, []).html, html);
}

// --- Addition via anchor line, and removal via empty replace. ---
{
  const r = applyPatches(html, [{
    search: 'function draw() {',
    replace: 'function drawRain() {}\nfunction draw() {',
  }]);
  assert.equal(r.ok, true);
  assert.ok(r.html.includes('function drawRain() {}'));
  const removed = applyPatches(html, [{ search: 'const CONFIG = { speed: 5, color: "red" };\n', replace: '' }]);
  assert.equal(removed.ok, true);
  assert.ok(!removed.html.includes('CONFIG ='));
}

console.log('intent-patch tests passed');
