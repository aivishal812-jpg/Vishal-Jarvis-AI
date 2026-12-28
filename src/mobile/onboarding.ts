// First-entry onboarding formalities, shown AFTER the first-launch language
// picker (language choice always stays first).
//
// Flow: language -> profile -> apikey -> done.
// - Profile reuses the existing "My Info" fields/storage (name, email, dob,
//   phone, address, notes) via the caller's saveProfile (bridge.saveProfile
//   -> ChatSessions "profile_info", localStorage fallback in main.ts).
//   Editable later in the drawer "My Info" dialog.
// - API key reuses the existing settings path (bridge.configure ->
//   GeminiAccess.verifyAndDetectModel + CredentialVault Keystore storage)
//   via the caller's submitApiKey. Editable later in Settings -> Connection.
// - Existing users are never forced through: with key + profile already
//   present onboarding resolves straight to done (caller persists completion);
//   with only one present, only the missing step is shown. Every step is
//   skippable, so the user is never trapped.
//
// The state machine, validation and strings below are pure and unit-tested
// (tests/onboarding.test.ts). The API key is never logged anywhere here.

export const AI_STUDIO_API_KEY_URL = 'https://aistudio.google.com/apikey';
export const ONBOARDING_COMPLETED_KEY = 'jarvis-onboarding-completed-v1';

export type OnboardingStep = 'language' | 'profile' | 'apikey' | 'done';

export interface OnboardingProfile {
  name?: string;
  email?: string;
  dob?: string;
  phone?: string;
  address?: string;
  notes?: string;
}

export interface OnboardingContext {
  languageSelected: boolean;
  onboardingCompleted: boolean;
  hasKey: boolean;
  hasProfile: boolean;
}

/** A profile counts as present when any identity field is filled in. */
export function hasProfileInfo(profile: OnboardingProfile | null | undefined): boolean {
  if (!profile) return false;
  return [profile.name, profile.email, profile.phone, profile.address]
    .some(value => (value || '').trim().length > 0);
}

/**
 * Where onboarding should start (or 'done' when nothing must be shown).
 * Language always comes first; a completed onboarding never reappears;
 * existing users with key + profile are done immediately, and users with
 * only one of them see only the missing step.
 */
export function resolveOnboardingStep(ctx: OnboardingContext): OnboardingStep {
  if (!ctx.languageSelected) return 'language';
  if (ctx.onboardingCompleted) return 'done';
  if (ctx.hasKey && ctx.hasProfile) return 'done';
  if (!ctx.hasProfile) return 'profile';
  return 'apikey';
}

/** Steps the user will actually see, for the progress indicator. */
export function plannedOnboardingSteps(start: OnboardingStep, hasKey: boolean): OnboardingStep[] {
  if (start === 'profile') return hasKey ? ['profile', 'done'] : ['profile', 'apikey', 'done'];
  if (start === 'apikey') return ['apikey', 'done'];
  if (start === 'language') return ['language', 'profile', 'apikey', 'done'];
  return ['done'];
}

export interface OnboardingFlow {
  step: OnboardingStep;
  visited: OnboardingStep[];
  profileSaved: boolean;
  profileSkipped: boolean;
  keySaved: boolean;
  keySkipped: boolean;
}

export type OnboardingAction =
  | 'profile-saved'
  | 'profile-skipped'
  | 'apikey-saved'
  | 'apikey-skipped'
  | 'back'
  | 'skip-setup'
  | 'finish';

export function initialOnboardingFlow(start: OnboardingStep): OnboardingFlow {
  return {
    step: start,
    visited: start === 'done' ? [] : [start],
    profileSaved: false,
    profileSkipped: false,
    keySaved: false,
    keySkipped: false,
  };
}

/** Pure transition: returns the next flow, never mutates the input. */
export function transitionOnboarding(
  flow: OnboardingFlow,
  action: OnboardingAction,
  ctx: { hasKey: boolean },
): OnboardingFlow {
  const next: OnboardingFlow = { ...flow, visited: [...flow.visited] };
  const go = (step: OnboardingStep) => {
    next.step = step;
    if (step !== 'done' && next.visited[next.visited.length - 1] !== step) next.visited.push(step);
  };
  switch (action) {
    case 'profile-saved':
    case 'profile-skipped': {
      if (flow.step !== 'profile') return flow;
      next.profileSaved = action === 'profile-saved';
      next.profileSkipped = action === 'profile-skipped';
      go(ctx.hasKey || flow.keySaved ? 'done' : 'apikey');
      return next;
    }
    case 'apikey-saved':
    case 'apikey-skipped': {
      if (flow.step !== 'apikey') return flow;
      next.keySaved = action === 'apikey-saved';
      next.keySkipped = action === 'apikey-skipped';
      go('done');
      return next;
    }
    case 'skip-setup': {
      if (flow.step === 'done') return flow;
      if (flow.step === 'profile') next.profileSkipped = true;
      if (!ctx.hasKey && !flow.keySaved) next.keySkipped = true;
      go('done');
      return next;
    }
    case 'back': {
      // Only steps actually visited this session can be gone back to, so a
      // user who entered directly at the missing step is never sent to a
      // step they already completed in a previous version.
      if (flow.visited.length < 2) return flow;
      next.visited = flow.visited.slice(0, -1);
      next.step = next.visited[next.visited.length - 1];
      return next;
    }
    case 'finish':
      return flow;
  }
}

// ---- Profile validation (all fields optional; only format is checked) ----

export interface ProfileValidation {
  ok: boolean;
  errors: { email?: 'email'; phone?: 'phone' };
}

export function validateOnboardingProfile(profile: OnboardingProfile): ProfileValidation {
  const errors: ProfileValidation['errors'] = {};
  const email = (profile.email || '').trim();
  if (email && !/^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(email)) errors.email = 'email';
  const phone = (profile.phone || '').replace(/[\s()-]/g, '');
  if (phone && !/^\+?\d{7,15}$/.test(phone)) errors.phone = 'phone';
  return { ok: Object.keys(errors).length === 0, errors };
}

/**
 * Merge the onboarding fields over the stored profile. Fields shown in
 * onboarding win (including an intentional clear); fields not shown
 * (notes) are preserved, because the native saveProfile writes every field.
 */
export function mergeOnboardingProfile(
  existing: OnboardingProfile,
  entered: OnboardingProfile,
): OnboardingProfile {
  return {
    name: (entered.name ?? existing.name ?? '').trim(),
    email: (entered.email ?? existing.email ?? '').trim(),
    dob: entered.dob ?? existing.dob ?? '',
    phone: (entered.phone ?? existing.phone ?? '').trim(),
    address: (entered.address ?? existing.address ?? '').trim(),
    notes: existing.notes ?? '',
  };
}

// ---- API key format pre-validation (mirrors GeminiAccess.isGeminiKey) ----

/** Extract a clean key from a paste (env assignment, Bearer, quotes, prose). */
export function sanitizeOnboardingKey(raw: string): string {
  let s = (raw || '').replace(/[\u200B-\u200D\uFEFF]/g, '').trim();
  if (!s) return '';
  const token = /(AIza[A-Za-z0-9._-]{20,200}|AQ\.[A-Za-z0-9._-]{10,300})/.exec(s);
  if (token) return token[1];
  const eq = s.indexOf('=');
  if (eq > 0 && eq < 40 && /^[A-Za-z0-9_.\s-]{2,38}$/.test(s.slice(0, eq).trim())) {
    s = s.slice(eq + 1).trim();
  } else if (/^bearer\s+/i.test(s)) {
    s = s.slice(7).trim();
  }
  while (s.length >= 2
    && ((s.startsWith('"') && s.endsWith('"'))
      || (s.startsWith("'") && s.endsWith("'"))
      || (s.startsWith('`') && s.endsWith('`')))) {
    s = s.slice(1, -1).trim();
  }
  return s.replace(/\s+/g, '');
}

/** Client-side format check before any network validation is attempted. */
export function isPlausibleGeminiKey(raw: string): boolean {
  const key = sanitizeOnboardingKey(raw);
  return /^AIza[A-Za-z0-9._-]{20,200}$/.test(key) || /^AQ\.[A-Za-z0-9._-]{10,300}$/.test(key);
}

// ---- Completion persistence (localStorage mirror; native pref is primary) ----

export interface OnboardingStorage {
  getItem(key: string): string | null;
  setItem(key: string, value: string): void;
}

function defaultStorage(): OnboardingStorage | null {
  try {
    return typeof localStorage !== 'undefined' ? localStorage : null;
  } catch {
    return null;
  }
}

export function readOnboardingCompleted(storage: OnboardingStorage | null = defaultStorage()): boolean {
  try {
    return storage?.getItem(ONBOARDING_COMPLETED_KEY) === '1';
  } catch {
    return false;
  }
}

export function writeOnboardingCompleted(storage: OnboardingStorage | null = defaultStorage()): void {
  try {
    storage?.setItem(ONBOARDING_COMPLETED_KEY, '1');
  } catch {
    // Native pref (bridge.setOnboardingCompleted) still records completion.
  }
}

// ---- Strings (selected language; en + bn, English fallback) ----

export interface OnboardingStrings {
  profileTitle: string;
  profileSubtitle: string;
  name: string;
  namePlaceholder: string;
  email: string;
  emailPlaceholder: string;
  phone: string;
  phonePlaceholder: string;
  dob: string;
  address: string;
  addressPlaceholder: string;
  profilePrivacy: string;
  emailError: string;
  phoneError: string;
  apikeyTitle: string;
  apikeySubtitle: string;
  apikeyStep1: string;
  apikeyStep2: string;
  apikeyStep3: string;
  openAiStudio: string;
  apikeyLabel: string;
  apikeyPlaceholder: string;
  apikeyPrivacy: string;
  apikeyFormatError: string;
  apikeyChecking: string;
  apikeyVerified: string;
  apikeySavedUnverified: string;
  apikeyFailed: string;
  apikeySkipNote: string;
  showKey: string;
  hideKey: string;
  continue: string;
  verifyAndSave: string;
  skip: string;
  skipSetup: string;
  back: string;
  doneTitle: string;
  doneSubtitle: string;
  doneProfileSaved: string;
  doneProfileSkipped: string;
  doneKeySaved: string;
  doneKeySkipped: string;
  start: string;
  stepOf: (current: number, total: number) => string;
}

const EN: OnboardingStrings = {
  profileTitle: 'A little about you',
  profileSubtitle: 'Jarvis can greet you by name and keep your details handy. Everything is optional.',
  name: 'Full name',
  namePlaceholder: 'Your name',
  email: 'Gmail / Email',
  emailPlaceholder: 'you@gmail.com',
  phone: 'Phone',
  phonePlaceholder: '+91 …',
  dob: 'Date of birth (optional)',
  address: 'Address (optional)',
  addressPlaceholder: 'Home address',
  profilePrivacy: 'Saved only on this phone, in My Info. You can edit or clear it anytime from the menu.',
  emailError: 'That email does not look complete — check it, or leave it blank.',
  phoneError: 'That phone number does not look right — check it, or leave it blank.',
  apikeyTitle: 'Connect your Gemini key',
  apikeySubtitle: 'Jarvis runs on your own free Gemini API key from Google AI Studio.',
  apikeyStep1: 'Tap the button below — Google AI Studio opens at the API key page.',
  apikeyStep2: 'Sign in with Google and tap “Create API key”.',
  apikeyStep3: 'Copy the key, come back here, and paste it below.',
  openAiStudio: '✦ Get my free key from Google AI Studio',
  apikeyLabel: 'Gemini API key',
  apikeyPlaceholder: 'Paste your key here (AIza…)',
  apikeyPrivacy: 'Your key is verified with Google, then stored hardware-encrypted on this phone only.',
  apikeyFormatError: 'That does not look like a Gemini API key (it starts with AIza… or AQ.…). Copy the full key from Google AI Studio.',
  apikeyChecking: 'Verifying your key with Google…',
  apikeyVerified: 'Key verified ✓',
  apikeySavedUnverified: 'Key saved on this phone. It could not be verified just now (network) — Jarvis will check it when you chat.',
  apikeyFailed: 'That key could not be verified. Check it and try again, or skip for now.',
  apikeySkipNote: 'You can skip, but Jarvis cannot chat or use Live voice without a key. Add one anytime in Settings → Connection.',
  showKey: 'Show',
  hideKey: 'Hide',
  continue: 'Continue',
  verifyAndSave: 'Verify & save key',
  skip: 'Skip',
  skipSetup: 'Skip setup',
  back: 'Back',
  doneTitle: 'You are all set',
  doneSubtitle: 'Welcome to Vishal Jarvis.',
  doneProfileSaved: 'Your details are saved in My Info.',
  doneProfileSkipped: 'You can add your details anytime in My Info (menu).',
  doneKeySaved: 'Your Gemini key is connected.',
  doneKeySkipped: 'No key yet — add one in Settings → Connection to start chatting.',
  start: 'Start using Jarvis',
  stepOf: (current, total) => `Step ${current} of ${total}`,
};

const BN: OnboardingStrings = {
  profileTitle: 'আপনার সম্পর্কে একটু',
  profileSubtitle: 'Jarvis আপনার নাম ধরে ডাকতে পারবে, আর তথ্যগুলো হাতের কাছে থাকবে। সবই ঐচ্ছিক।',
  name: 'পুরো নাম',
  namePlaceholder: 'আপনার নাম',
  email: 'Gmail / ইমেল',
  emailPlaceholder: 'you@gmail.com',
  phone: 'ফোন',
  phonePlaceholder: '+91 …',
  dob: 'জন্মতারিখ (ঐচ্ছিক)',
  address: 'ঠিকানা (ঐচ্ছিক)',
  addressPlaceholder: 'বাড়ির ঠিকানা',
  profilePrivacy: 'শুধু এই ফোনেই My Info-তে সেভ থাকে। মেনু থেকে যেকোনো সময় বদলাতে বা মুছতে পারবেন।',
  emailError: 'ইমেলটা ঠিক মনে হচ্ছে না — দেখে নিন, অথবা খালি রাখুন।',
  phoneError: 'ফোন নম্বরটা ঠিক মনে হচ্ছে না — দেখে নিন, অথবা খালি রাখুন।',
  apikeyTitle: 'আপনার Gemini key যোগ করুন',
  apikeySubtitle: 'Jarvis চলে Google AI Studio থেকে নেওয়া আপনার নিজের ফ্রি Gemini API key দিয়ে।',
  apikeyStep1: 'নিচের বোতামে চাপ দিন — Google AI Studio-র API key পেজ খুলবে।',
  apikeyStep2: 'Google দিয়ে সাইন ইন করে “Create API key”-তে চাপ দিন।',
  apikeyStep3: 'key-টা কপি করে এখানে ফিরে এসে নিচে পেস্ট করুন।',
  openAiStudio: '✦ Google AI Studio থেকে ফ্রি key নিন',
  apikeyLabel: 'Gemini API key',
  apikeyPlaceholder: 'এখানে key পেস্ট করুন (AIza…)',
  apikeyPrivacy: 'আপনার key Google দিয়ে যাচাই করে শুধু এই ফোনেই হার্ডওয়্যার-এনক্রিপ্ট করে রাখা হয়।',
  apikeyFormatError: 'এটা Gemini API key মনে হচ্ছে না (AIza… বা AQ.… দিয়ে শুরু হয়)। Google AI Studio থেকে পুরো key-টা কপি করুন।',
  apikeyChecking: 'Google দিয়ে আপনার key যাচাই হচ্ছে…',
  apikeyVerified: 'key যাচাই হয়ে গেছে ✓',
  apikeySavedUnverified: 'key এই ফোনে সেভ হয়েছে। এখন যাচাই করা যায়নি (নেটওয়ার্ক) — চ্যাট করার সময় Jarvis দেখে নেবে।',
  apikeyFailed: 'এই key যাচাই করা যায়নি। দেখে আবার চেষ্টা করুন, অথবা এখন বাদ দিন।',
  apikeySkipNote: 'বাদ দিতে পারেন, তবে key ছাড়া Jarvis চ্যাট বা Live voice ব্যবহার করতে পারবে না। যেকোনো সময় Settings → Connection থেকে যোগ করুন।',
  showKey: 'দেখান',
  hideKey: 'লুকান',
  continue: 'এগিয়ে যান',
  verifyAndSave: 'যাচাই করে সেভ করুন',
  skip: 'বাদ দিন',
  skipSetup: 'সেটআপ বাদ দিন',
  back: 'পিছনে',
  doneTitle: 'সব তৈরি',
  doneSubtitle: 'Vishal Jarvis-এ স্বাগতম।',
  doneProfileSaved: 'আপনার তথ্য My Info-তে সেভ হয়েছে।',
  doneProfileSkipped: 'যেকোনো সময় My Info (মেনু) থেকে তথ্য যোগ করতে পারবেন।',
  doneKeySaved: 'আপনার Gemini key যোগ হয়ে গেছে।',
  doneKeySkipped: 'এখনও key নেই — চ্যাট শুরু করতে Settings → Connection থেকে যোগ করুন।',
  start: 'Jarvis ব্যবহার শুরু করুন',
  stepOf: (current, total) => `ধাপ ${current} / ${total}`,
};

export function onboardingStrings(language: string | null | undefined): OnboardingStrings {
  return (language || '').toLowerCase().startsWith('bn') ? BN : EN;
}

// ---- Overlay UI (dark glass, consistent with the language picker) ----

export interface OnboardingKeyResult {
  ok: boolean;
  verified?: boolean;
  message?: string;
}

export interface OnboardingDeps {
  language: string;
  startStep: OnboardingStep;
  hasKey: boolean;
  initialProfile: OnboardingProfile;
  /** Persist the merged profile through the existing My Info storage. */
  saveProfile(profile: OnboardingProfile): void;
  /** Open the AI Studio API-key page (bridge.openExternalUrl in the app). */
  openApiKeyPage(url: string): void;
  /** Validate + store through the existing settings/Keystore path. */
  submitApiKey(key: string): Promise<OnboardingKeyResult>;
  /** Called once when the done step is reached: persist completion. */
  onComplete(flow: OnboardingFlow): void;
  onClose?(): void;
}

function el<K extends keyof HTMLElementTagNameMap>(
  tag: K,
  className?: string,
  text?: string,
): HTMLElementTagNameMap[K] {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text !== undefined) node.textContent = text;
  return node;
}

/**
 * Mount the onboarding overlay. Returns false (mounting nothing) when the
 * start step is 'language' or 'done' — the language picker owns the former
 * and there is nothing to show for the latter.
 */
export function mountOnboarding(deps: OnboardingDeps): boolean {
  if (deps.startStep === 'language' || deps.startStep === 'done') return false;
  if (document.getElementById('onboarding-overlay')) return true;

  const t = onboardingStrings(deps.language);
  const planned = plannedOnboardingSteps(deps.startStep, deps.hasKey);
  let flow = initialOnboardingFlow(deps.startStep);
  let completed = false;
  let busy = false;
  let currentProfile: OnboardingProfile = { ...(deps.initialProfile || {}) };
  let keyDraft = '';
  let keyOutcome: 'verified' | 'unverified' | null = null;

  const overlay = el('div', 'onboarding-overlay');
  overlay.id = 'onboarding-overlay';
  overlay.setAttribute('role', 'dialog');
  overlay.setAttribute('aria-modal', 'true');
  const card = el('div', 'onboarding-card');
  overlay.appendChild(card);
  document.body.appendChild(overlay);

  const close = () => {
    overlay.remove();
    deps.onClose?.();
  };

  const advance = (action: OnboardingAction) => {
    flow = transitionOnboarding(flow, action, { hasKey: deps.hasKey });
    if (flow.step === 'done' && !completed) {
      completed = true;
      deps.onComplete(flow);
    }
    render();
  };

  function header(title: string, subtitle: string): HTMLElement {
    const head = el('div', 'onboarding-head');
    const brand = el('div', 'onboarding-brand', 'VISHAL JARVIS');
    const index = Math.max(0, planned.indexOf(flow.step));
    const progress = el('div', 'onboarding-progress');
    progress.setAttribute('aria-label', t.stepOf(index + 1, planned.length));
    planned.forEach((step, i) => {
      const dot = el('span', `onboarding-dot${i <= index ? ' on' : ''}`);
      dot.dataset.step = step;
      progress.appendChild(dot);
    });
    const h = el('h1', 'onboarding-title', title);
    const sub = el('p', 'onboarding-subtitle', subtitle);
    head.append(brand, progress, h, sub);
    overlay.setAttribute('aria-label', title);
    return head;
  }

  function footer(options: {
    primaryLabel: string;
    onPrimary: () => void;
    primaryDisabled?: boolean;
    showSkip?: boolean;
    onSkip?: () => void;
  }): HTMLElement {
    const foot = el('div', 'onboarding-footer');
    const row = el('div', 'onboarding-actions');
    if (flow.visited.length > 1) {
      const back = el('button', 'onboarding-btn ghost', t.back);
      back.type = 'button';
      back.disabled = busy;
      back.onclick = () => advance('back');
      row.appendChild(back);
    }
    if (options.showSkip) {
      const skip = el('button', 'onboarding-btn ghost', t.skip);
      skip.type = 'button';
      skip.disabled = busy;
      skip.onclick = () => options.onSkip?.();
      row.appendChild(skip);
    }
    const primary = el('button', 'onboarding-btn primary', options.primaryLabel);
    primary.type = 'button';
    primary.disabled = busy || options.primaryDisabled === true;
    primary.onclick = () => options.onPrimary();
    row.appendChild(primary);
    foot.appendChild(row);
    if (flow.step !== 'done') {
      const skipSetup = el('button', 'onboarding-skip-setup', t.skipSetup);
      skipSetup.type = 'button';
      skipSetup.disabled = busy;
      skipSetup.onclick = () => advance('skip-setup');
      foot.appendChild(skipSetup);
    }
    return foot;
  }

  function field(
    labelText: string,
    input: HTMLInputElement,
  ): HTMLLabelElement {
    const label = el('label', 'onboarding-field');
    label.append(el('span', 'onboarding-field-label', labelText), input);
    return label;
  }

  function textInput(value: string, placeholder: string, attrs: Record<string, string>): HTMLInputElement {
    const input = el('input', 'onboarding-input');
    input.value = value;
    input.placeholder = placeholder;
    for (const [name, val] of Object.entries(attrs)) input.setAttribute(name, val);
    return input;
  }

  function renderProfile() {
    const initial = currentProfile;
    const name = textInput(initial.name || '', t.namePlaceholder, { type: 'text', autocomplete: 'name' });
    const email = textInput(initial.email || '', t.emailPlaceholder, { type: 'email', autocomplete: 'email', inputmode: 'email' });
    const phone = textInput(initial.phone || '', t.phonePlaceholder, { type: 'tel', autocomplete: 'tel', inputmode: 'tel' });
    const dob = textInput(initial.dob || '', '', { type: 'date', autocomplete: 'bday' });
    const address = textInput(initial.address || '', t.addressPlaceholder, { type: 'text', autocomplete: 'street-address' });
    const status = el('p', 'onboarding-status error');
    status.setAttribute('role', 'alert');

    const submit = () => {
      const entered: OnboardingProfile = {
        name: name.value, email: email.value, phone: phone.value,
        dob: dob.value, address: address.value,
      };
      const validation = validateOnboardingProfile(entered);
      if (!validation.ok) {
        status.textContent = validation.errors.email ? t.emailError : t.phoneError;
        (validation.errors.email ? email : phone).focus();
        return;
      }
      const merged = mergeOnboardingProfile(currentProfile, entered);
      // Continuing with every field blank is a skip, not a saved profile.
      if (!hasProfileInfo(merged) && !merged.dob) {
        advance('profile-skipped');
        return;
      }
      deps.saveProfile(merged);
      currentProfile = merged;
      advance('profile-saved');
    };
    for (const input of [name, email, phone, address]) {
      input.addEventListener('keydown', event => {
        if (event.key === 'Enter') { event.preventDefault(); submit(); }
      });
    }

    const body = el('div', 'onboarding-body');
    body.append(
      field(t.name, name),
      field(t.email, email),
      field(t.phone, phone),
      field(t.dob, dob),
      field(t.address, address),
      el('p', 'onboarding-note', t.profilePrivacy),
      status,
    );
    card.replaceChildren(
      header(t.profileTitle, t.profileSubtitle),
      body,
      footer({
        primaryLabel: t.continue,
        onPrimary: submit,
        showSkip: true,
        onSkip: () => advance('profile-skipped'),
      }),
    );
    name.focus();
  }

  function renderApiKey() {
    const steps = el('ol', 'onboarding-steps');
    for (const line of [t.apikeyStep1, t.apikeyStep2, t.apikeyStep3]) {
      steps.appendChild(el('li', '', line));
    }
    const openBtn = el('button', 'onboarding-portal', t.openAiStudio);
    openBtn.type = 'button';
    openBtn.onclick = () => deps.openApiKeyPage(AI_STUDIO_API_KEY_URL);

    const keyInput = textInput(keyDraft, t.apikeyPlaceholder, {
      type: 'password', autocomplete: 'off', autocapitalize: 'off', spellcheck: 'false',
    });
    const toggle = el('button', 'onboarding-key-toggle', t.showKey);
    toggle.type = 'button';
    toggle.onclick = () => {
      const showing = keyInput.type === 'text';
      keyInput.type = showing ? 'password' : 'text';
      toggle.textContent = showing ? t.showKey : t.hideKey;
      keyInput.focus();
    };
    const keyWrap = el('div', 'onboarding-key-wrap');
    keyWrap.append(keyInput, toggle);

    const status = el('p', 'onboarding-status');
    status.setAttribute('role', 'status');
    status.setAttribute('aria-live', 'polite');

    const submit = async () => {
      if (busy) return;
      const key = sanitizeOnboardingKey(keyInput.value);
      if (!isPlausibleGeminiKey(key)) {
        status.className = 'onboarding-status error';
        status.textContent = t.apikeyFormatError;
        keyInput.focus();
        return;
      }
      busy = true;
      status.className = 'onboarding-status';
      status.textContent = t.apikeyChecking;
      render();
      // Re-rendering replaced the DOM; restore the checking status + value.
      const liveStatus = card.querySelector<HTMLElement>('.onboarding-status');
      const liveInput = card.querySelector<HTMLInputElement>('.onboarding-key-wrap input');
      if (liveStatus) liveStatus.textContent = t.apikeyChecking;
      if (liveInput) liveInput.value = keyInput.value;
      let result: OnboardingKeyResult;
      try {
        result = await deps.submitApiKey(key);
      } catch {
        result = { ok: false };
      }
      busy = false;
      if (result.ok) {
        keyOutcome = result.verified ? 'verified' : 'unverified';
        keyDraft = '';
        flow = { ...flow, keySaved: true };
        advance('apikey-saved');
        return;
      }
      render();
      const afterStatus = card.querySelector<HTMLElement>('.onboarding-status');
      const afterInput = card.querySelector<HTMLInputElement>('.onboarding-key-wrap input');
      if (afterInput) afterInput.value = keyInput.value;
      if (afterStatus) {
        afterStatus.className = 'onboarding-status error';
        afterStatus.textContent = result.message || t.apikeyFailed;
      }
    };
    keyInput.disabled = busy;
    openBtn.disabled = busy;
    toggle.disabled = busy;
    keyInput.addEventListener('input', () => { keyDraft = keyInput.value; });
    keyInput.addEventListener('keydown', event => {
      if (event.key === 'Enter') { event.preventDefault(); void submit(); }
    });

    const body = el('div', 'onboarding-body');
    body.append(
      steps,
      openBtn,
      field(t.apikeyLabel, keyInput),
      el('p', 'onboarding-note', t.apikeyPrivacy),
      status,
      el('p', 'onboarding-note warn', t.apikeySkipNote),
    );
    // field() wrapped the bare input; swap in the wrap with the show toggle.
    const label = body.querySelector('.onboarding-field');
    label?.querySelector('input')?.replaceWith(keyWrap);

    card.replaceChildren(
      header(t.apikeyTitle, t.apikeySubtitle),
      body,
      footer({
        primaryLabel: t.verifyAndSave,
        onPrimary: () => void submit(),
        showSkip: true,
        onSkip: () => advance('apikey-skipped'),
      }),
    );
  }

  function renderDone() {
    const body = el('div', 'onboarding-body onboarding-done');
    body.appendChild(el('div', 'onboarding-check', '✓'));
    const profileLine = flow.profileSaved
      ? t.doneProfileSaved
      : deps.hasKey && !flow.profileSkipped && hasProfileInfo(deps.initialProfile)
        ? t.doneProfileSaved
        : t.doneProfileSkipped;
    body.appendChild(el('p', 'onboarding-done-line', profileLine));
    body.appendChild(el('p', 'onboarding-done-line',
      flow.keySaved || deps.hasKey ? t.doneKeySaved : t.doneKeySkipped));
    if (keyOutcome === 'verified') body.appendChild(el('p', 'onboarding-note', t.apikeyVerified));
    if (keyOutcome === 'unverified') body.appendChild(el('p', 'onboarding-note warn', t.apikeySavedUnverified));
    card.replaceChildren(
      header(t.doneTitle, t.doneSubtitle),
      body,
      footer({ primaryLabel: t.start, onPrimary: close }),
    );
    card.querySelector<HTMLButtonElement>('.onboarding-btn.primary')?.focus();
  }

  function render() {
    if (flow.step === 'profile') renderProfile();
    else if (flow.step === 'apikey') renderApiKey();
    else if (flow.step === 'done') renderDone();
  }

  render();
  return true;
}
