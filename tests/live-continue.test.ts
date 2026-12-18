import assert from 'node:assert/strict';
import { MAX_AUTO_CONTINUES, isStopCommand, shouldAutoContinue } from '../src/mobile/liveContinue';

// News request: keep going until done/interrupted, never ask permission.
assert.equal(shouldAutoContinue({ userText: 'আজকে কি কি খবর শোনাও', modelText: 'প্রথম খবর…', continuesSoFar: 0, interrupted: false }), true);
// Model stopped to ask "shall I continue" -> auto-continue anyway.
assert.equal(shouldAutoContinue({ userText: 'একটা গল্প বলো', modelText: '…আরো বলব?', continuesSoFar: 2, interrupted: false }), true);
// Short question, complete answer: no continuation.
assert.equal(shouldAutoContinue({ userText: 'এখন কটা বাজে?', modelText: 'এখন দুপুর দুটো।', continuesSoFar: 0, interrupted: false }), false);
// Stop word / barge-in / cap all halt it.
assert.equal(isStopCommand('থামো'), true);
assert.equal(shouldAutoContinue({ userText: 'খবর শোনাও থামো', modelText: '', continuesSoFar: 0, interrupted: false }), false);
assert.equal(shouldAutoContinue({ userText: 'খবর শোনাও', modelText: '', continuesSoFar: 0, interrupted: true }), false);
assert.equal(shouldAutoContinue({ userText: 'খবর শোনাও', modelText: '', continuesSoFar: MAX_AUTO_CONTINUES, interrupted: false }), false);
console.log('Live continue tests passed: continuous delivery, stop/barge-in respected.');
