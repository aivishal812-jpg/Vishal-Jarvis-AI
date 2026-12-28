import assert from 'node:assert/strict';
import {
  AI_STUDIO_API_KEY_URL,
  ONBOARDING_COMPLETED_KEY,
  hasProfileInfo,
  initialOnboardingFlow,
  isPlausibleGeminiKey,
  mergeOnboardingProfile,
  onboardingStrings,
  plannedOnboardingSteps,
  readOnboardingCompleted,
  resolveOnboardingStep,
  sanitizeOnboardingKey,
  transitionOnboarding,
  validateOnboardingProfile,
  writeOnboardingCompleted,
} from '../src/mobile/onboarding';

// --- entry resolution: language first, existing users never forced ---
const base = { languageSelected: true, onboardingCompleted: false, hasKey: false, hasProfile: false };
assert.equal(resolveOnboardingStep({ ...base, languageSelected: false }), 'language',
  'language choice stays first even with nothing else set up');
assert.equal(resolveOnboardingStep({ ...base, languageSelected: false, hasKey: true, hasProfile: true }), 'language');
assert.equal(resolveOnboardingStep(base), 'profile', 'fresh user: profile then key');
assert.equal(resolveOnboardingStep({ ...base, hasProfile: true }), 'apikey', 'only the missing step (key)');
assert.equal(resolveOnboardingStep({ ...base, hasKey: true }), 'profile', 'only the missing step (profile)');
assert.equal(resolveOnboardingStep({ ...base, hasKey: true, hasProfile: true }), 'done',
  'existing user with key + profile is never forced through');
assert.equal(resolveOnboardingStep({ ...base, onboardingCompleted: true }), 'done',
  'completed/skipped onboarding never reappears, even without key or profile');
assert.equal(resolveOnboardingStep({ ...base, onboardingCompleted: true, hasKey: true }), 'done');

assert.deepEqual(plannedOnboardingSteps('profile', false), ['profile', 'apikey', 'done']);
assert.deepEqual(plannedOnboardingSteps('profile', true), ['profile', 'done']);
assert.deepEqual(plannedOnboardingSteps('apikey', false), ['apikey', 'done']);
assert.deepEqual(plannedOnboardingSteps('done', false), ['done']);

// --- state machine transitions ---
let flow = initialOnboardingFlow('profile');
flow = transitionOnboarding(flow, 'profile-saved', { hasKey: false });
assert.equal(flow.step, 'apikey');
assert.equal(flow.profileSaved, true);
flow = transitionOnboarding(flow, 'back', { hasKey: false });
assert.equal(flow.step, 'profile', 'back returns to the visited profile step');
flow = transitionOnboarding(flow, 'profile-skipped', { hasKey: false });
assert.equal(flow.step, 'apikey');
assert.equal(flow.profileSkipped, true);
flow = transitionOnboarding(flow, 'apikey-skipped', { hasKey: false });
assert.equal(flow.step, 'done');
assert.equal(flow.keySkipped, true, 'API key step is skippable');

flow = initialOnboardingFlow('profile');
flow = transitionOnboarding(flow, 'profile-saved', { hasKey: true });
assert.equal(flow.step, 'done', 'existing key: profile is the only step');

// Entered directly at the missing key step: back must not resurrect profile.
flow = initialOnboardingFlow('apikey');
assert.equal(transitionOnboarding(flow, 'back', { hasKey: false }).step, 'apikey');
flow = transitionOnboarding(flow, 'apikey-saved', { hasKey: false });
assert.equal(flow.step, 'done');
assert.equal(flow.keySaved, true);

// Skip setup from either step lands on done, never trapped.
assert.equal(transitionOnboarding(initialOnboardingFlow('profile'), 'skip-setup', { hasKey: false }).step, 'done');
const skipped = transitionOnboarding(initialOnboardingFlow('apikey'), 'skip-setup', { hasKey: false });
assert.equal(skipped.step, 'done');
assert.equal(skipped.keySkipped, true);

// Out-of-step actions are no-ops; transitions never mutate the input.
const frozen = initialOnboardingFlow('profile');
assert.equal(transitionOnboarding(frozen, 'apikey-saved', { hasKey: false }), frozen);
transitionOnboarding(frozen, 'profile-saved', { hasKey: false });
assert.equal(frozen.step, 'profile', 'input flow is not mutated');

// --- profile detection / validation / merge (existing My Info fields) ---
assert.equal(hasProfileInfo(null), false);
assert.equal(hasProfileInfo({}), false);
assert.equal(hasProfileInfo({ name: '  ' }), false);
assert.equal(hasProfileInfo({ name: 'Vishal' }), true);
assert.equal(hasProfileInfo({ email: 'a@b.com' }), true);
assert.equal(hasProfileInfo({ phone: '+91 90000 00000' }), true);
assert.equal(hasProfileInfo({ dob: '2000-01-01' }), false, 'dob alone is not an identity profile');

assert.equal(validateOnboardingProfile({}).ok, true, 'all fields optional');
assert.equal(validateOnboardingProfile({ name: 'V', email: 'v@gmail.com', phone: '+91 98765-43210' }).ok, true);
assert.equal(validateOnboardingProfile({ email: 'not-an-email' }).errors.email, 'email');
assert.equal(validateOnboardingProfile({ phone: '123' }).errors.phone, 'phone');
assert.equal(validateOnboardingProfile({ phone: '+91 (98765) 43210' }).ok, true);

const merged = mergeOnboardingProfile(
  { name: 'Old', email: 'old@gmail.com', notes: 'keep me', address: 'Old address' },
  { name: ' New ', email: '', phone: ' +91 90000 ', dob: '2001-02-03', address: 'New address' },
);
assert.equal(merged.name, 'New');
assert.equal(merged.email, '', 'an intentional clear wins for shown fields');
assert.equal(merged.notes, 'keep me', 'unshown fields (notes) are preserved for native saveProfile');
assert.equal(merged.dob, '2001-02-03');

// --- key format pre-validation (mirrors GeminiAccess.isGeminiKey) ---
const classic = `AIza${'A'.repeat(35)}`;
const newer = `AQ.${'b'.repeat(30)}`;
assert.equal(isPlausibleGeminiKey(classic), true);
assert.equal(isPlausibleGeminiKey(newer), true);
assert.equal(isPlausibleGeminiKey('AIzaShort'), false, 'too short is rejected before network');
assert.equal(isPlausibleGeminiKey('sk-proj-1234567890abcdefghij'), false, 'non-Gemini keys rejected');
assert.equal(isPlausibleGeminiKey(''), false);
assert.equal(isPlausibleGeminiKey('hello world'), false);
assert.equal(sanitizeOnboardingKey(`GEMINI_API_KEY=${classic}`), classic, 'env paste extracted');
assert.equal(sanitizeOnboardingKey(`  "${classic}"  `), classic, 'quoted paste cleaned');
assert.equal(sanitizeOnboardingKey(`my key is ${classic} thanks`), classic, 'token in prose extracted');
assert.equal(isPlausibleGeminiKey(`Bearer ${newer}`), true);
assert.equal(AI_STUDIO_API_KEY_URL, 'https://aistudio.google.com/apikey');

// --- completion persistence ---
const store = new Map<string, string>();
const storage = {
  getItem: (key: string) => store.get(key) ?? null,
  setItem: (key: string, value: string) => { store.set(key, value); },
};
assert.equal(readOnboardingCompleted(storage), false);
writeOnboardingCompleted(storage);
assert.equal(store.get(ONBOARDING_COMPLETED_KEY), '1');
assert.equal(readOnboardingCompleted(storage), true);
assert.equal(readOnboardingCompleted(null), false, 'missing storage is safe');
writeOnboardingCompleted(null); // must not throw

// --- strings: bn in Bengali, everything else falls back to English ---
assert.match(onboardingStrings('bn-IN').apikeyTitle, /Gemini/);
assert.notEqual(onboardingStrings('bn-IN').profileTitle, onboardingStrings('en-IN').profileTitle);
assert.equal(onboardingStrings('hi-IN').profileTitle, onboardingStrings('en-IN').profileTitle,
  'unsupported language falls back to English');
assert.equal(onboardingStrings(undefined).start, onboardingStrings('en-US').start);
assert.equal(onboardingStrings('en-IN').stepOf(2, 3), 'Step 2 of 3');

console.log('onboarding.test.ts: all assertions passed');
