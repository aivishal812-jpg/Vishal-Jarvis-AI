// Maya-inspired home additions (v2.9.0), recoloured to VJ's orange/amber-black
// premium palette. Purely additive: the orb, its colours and every existing
// surface stay exactly as they were. This layer floats above the orb stage
// and hides itself while Live owns the screen.
export interface MayaHomeDeps {
  sendPrompt(text: string): void;
  toggleVoice(): void;
  openChat(): void;
  openDrawer(): void;
  openSettings(): void;
  toast(message: string, ms?: number): void;
  runAction(action: Record<string, unknown>): Promise<any>;
  getName(): string;
  getMemory(): Array<{ text: string }>;
  getVault(): Array<{ title: string; detail?: string; category?: string }>;
  getRemindersCount(): number;
  copyText(text: string): void;
}

const ICON = {
  bell: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M18 8a6 6 0 0 0-12 0c0 7-3 9-3 9h18s-3-2-3-9"/><path d="M13.7 21a2 2 0 0 1-3.4 0"/></svg>',
  home: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M3 10.5 12 3l9 7.5"/><path d="M5 9.5V21h14V9.5"/></svg>',
  scan: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round"><path d="M3 7V5a2 2 0 0 1 2-2h2M17 3h2a2 2 0 0 1 2 2v2M21 17v2a2 2 0 0 1-2 2h-2M7 21H5a2 2 0 0 1-2-2v-2M3 12h18"/></svg>',
  mic: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect x="9" y="2" width="6" height="12" rx="3"/><path d="M5 10a7 7 0 0 0 14 0M12 19v3"/></svg>',
  memory: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M12 3l1.9 4.6L18.5 9.5l-4.6 1.9L12 16l-1.9-4.6L5.5 9.5l4.6-1.9L12 3z"/></svg>',
  chat: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"/></svg>',
  close: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round"><line x1="6" y1="6" x2="18" y2="18"/><line x1="18" y1="6" x2="6" y2="18"/></svg>',
};

function greeting(): string {
  const h = new Date().getHours();
  if (h < 5) return 'শুভ রাত্রি';
  if (h < 12) return 'সুপ্রভাত';
  if (h < 17) return 'শুভ দুপুর';
  if (h < 20) return 'শুভ সন্ধ্যা';
  return 'শুভ রাত্রি';
}

function esc(s: string): string {
  return s.replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c] as string));
}

/** Subtle static starfield painted once (no rAF) behind the orb particles. */
function paintStarfield(orbScreen: HTMLElement) {
  if (orbScreen.querySelector('.vj-starfield')) return;
  const canvas = document.createElement('canvas');
  canvas.className = 'vj-starfield';
  canvas.setAttribute('aria-hidden', 'true');
  orbScreen.prepend(canvas);
  const draw = () => {
    const dpr = Math.min(2, window.devicePixelRatio || 1);
    const w = orbScreen.clientWidth || window.innerWidth;
    const h = orbScreen.clientHeight || window.innerHeight;
    canvas.width = Math.round(w * dpr);
    canvas.height = Math.round(h * dpr);
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    ctx.scale(dpr, dpr);
    // Deterministic pseudo-random so stars don't reshuffle on resize.
    let seed = 1234567;
    const rnd = () => { seed = (seed * 1103515245 + 12345) % 2147483648; return seed / 2147483648; };
    const count = Math.round((w * h) / 9000);
    for (let i = 0; i < count; i++) {
      const x = rnd() * w, y = rnd() * h, r = rnd() * 1.3 + 0.3, a = 0.12 + rnd() * 0.5;
      ctx.beginPath();
      ctx.arc(x, y, r, 0, Math.PI * 2);
      ctx.fillStyle = rnd() > 0.82 ? `rgba(240,178,102,${a})` : `rgba(245,242,236,${a})`;
      ctx.fill();
    }
  };
  draw();
  let t: ReturnType<typeof setTimeout> | undefined;
  window.addEventListener('resize', () => { clearTimeout(t); t = setTimeout(draw, 250); });
}

export function initMayaHome(deps: MayaHomeDeps) {
  const orbScreen = document.getElementById('live-orb-screen');
  if (orbScreen) paintStarfield(orbScreen);
  if (document.getElementById('maya-home')) return;

  const name = (deps.getName() || '').trim().split(/\s+/)[0] || 'Vishal';
  const today = new Date().toLocaleDateString('bn-IN', { weekday: 'short', day: 'numeric', month: 'short' });
  const moodKey = `vj-mood-${new Date().toISOString().slice(0, 10)}`;
  const savedMood = (() => { try { return localStorage.getItem(moodKey) || ''; } catch { return ''; } })();

  const root = document.createElement('div');
  root.id = 'maya-home';
  root.className = 'maya-home';
  root.innerHTML = `
    <div class="maya-greet">
      <div class="maya-greet-text">
        <strong>${greeting()}, ${esc(name)}</strong>
        <small>${esc(today)} · VJ তোমার সঙ্গে আছে</small>
      </div>
      <button type="button" id="maya-bell" class="maya-bell" aria-label="Notifications">${ICON.bell}</button>
    </div>
    <div class="maya-bottom">
      <div class="maya-chips" role="group" aria-label="Quick actions">
        <button type="button" class="maya-chip" data-chip="study">📖 পড়া</button>
        <button type="button" class="maya-chip" data-chip="music">♪ গান</button>
        <button type="button" class="maya-chip" data-chip="news">📰 খবর</button>
        <button type="button" class="maya-chip" data-chip="journal">✎ Journal</button>
      </div>
      <div class="maya-cards">
        <button type="button" class="maya-card" id="maya-weather">
          <span class="maya-card-label">আবহাওয়া</span>
          <span class="maya-card-value" id="maya-weather-value">দেখতে tap করো</span>
        </button>
        <button type="button" class="maya-card" id="maya-tasks">
          <span class="maya-card-label">আজ</span>
          <span class="maya-card-value" id="maya-tasks-value">${esc(today)}</span>
        </button>
        <button type="button" class="maya-card" id="maya-mood">
          <span class="maya-card-label">Mood</span>
          <span class="maya-card-value" id="maya-mood-value">${savedMood ? esc(savedMood) : 'কেমন আছো?'}</span>
        </button>
      </div>
      <nav class="maya-nav" aria-label="VJ navigation">
        <button type="button" class="maya-nav-btn is-active" id="maya-nav-home" aria-label="Home">${ICON.home}<span>Home</span></button>
        <button type="button" class="maya-nav-btn" id="maya-nav-scan" aria-label="Scanner">${ICON.scan}<span>Scan</span></button>
        <button type="button" class="maya-nav-mic" id="maya-nav-mic" aria-label="Start voice Live">${ICON.mic}</button>
        <button type="button" class="maya-nav-btn" id="maya-nav-memory" aria-label="Yaadein memory">${ICON.memory}<span>স্মৃতি</span></button>
        <button type="button" class="maya-nav-btn" id="maya-nav-chat" aria-label="Chat">${ICON.chat}<span>Chat</span></button>
      </nav>
    </div>

    <dialog id="maya-scanner" class="maya-dialog maya-scanner" aria-label="Scanner">
      <div class="maya-scanner-head">
        <div><strong>VJ VISION</strong><small>QR / barcode / লেখা scan করো</small></div>
        <button type="button" class="maya-dialog-close" data-close="maya-scanner" aria-label="Close scanner">${ICON.close}</button>
      </div>
      <div class="maya-scanner-stage">
        <video id="maya-scan-video" playsinline muted></video>
        <div class="maya-scan-reticle" aria-hidden="true"></div>
        <p id="maya-scan-status" class="maya-scan-status">Camera চালু হচ্ছে…</p>
      </div>
      <div id="maya-scan-result" class="maya-scan-result" hidden>
        <p id="maya-scan-text"></p>
        <div class="maya-scan-actions">
          <button type="button" id="maya-scan-copy">Copy</button>
          <button type="button" id="maya-scan-ask" class="is-primary">VJ-কে জিজ্ঞেস করো</button>
        </div>
      </div>
    </dialog>

    <dialog id="maya-yaadein" class="maya-dialog" aria-label="Yaadein memory">
      <div class="maya-dialog-head">
        <div><strong>স্মৃতি · Yaadein</strong><small>VJ যা মনে রেখেছে আর শিখেছে</small></div>
        <button type="button" class="maya-dialog-close" data-close="maya-yaadein" aria-label="Close memory">${ICON.close}</button>
      </div>
      <div id="maya-yaadein-list" class="maya-yaadein-list"></div>
    </dialog>

    <dialog id="maya-notifications" class="maya-dialog" aria-label="Notifications">
      <div class="maya-dialog-head">
        <div><strong>Notifications</strong><small>সাম্প্রতিক notification</small></div>
        <button type="button" class="maya-dialog-close" data-close="maya-notifications" aria-label="Close notifications">${ICON.close}</button>
      </div>
      <div id="maya-notifications-list" class="maya-yaadein-list"></div>
    </dialog>`;
  document.getElementById('app')?.appendChild(root);

  const $ = <T extends HTMLElement = HTMLElement>(id: string) => document.getElementById(id) as T;
  const vibe = () => { try { navigator.vibrate?.(10); } catch { /* unsupported */ } };

  // ---- Greeting bell: real notifications via existing action ----
  $('maya-bell').addEventListener('click', async () => {
    vibe();
    const list = $('maya-notifications-list');
    list.innerHTML = '<p class="maya-empty">পড়ছি…</p>';
    const dlg = $<HTMLDialogElement>('maya-notifications');
    if (!dlg.open) dlg.showModal();
    const res = await deps.runAction({ action: 'read_notifications', limit: 8 });
    const text = String(res?.message || res?.text || '').trim();
    list.innerHTML = text
      ? `<div class="maya-memory-item"><span>${esc(text)}</span></div>`
      : '<p class="maya-empty">কোনো notification পাওয়া যায়নি। Notification access চালু আছে কিনা Settings-এ দেখো।</p>';
  });

  // ---- Quick chips ----
  const chipPrompts: Record<string, string> = {
    study: 'আমার পড়ায় সাহায্য করো — আজ কী পড়ব, ছোট্ট করে plan দাও।',
    music: 'একটা ভালো গান চালাও।',
    news: 'আজকের প্রধান খবরগুলো ছোট্ট করে বলো।',
    journal: 'আজকের দিনটা journal-এ লিখে রাখতে সাহায্য করো — আমাকে জিজ্ঞেস করো আজ কী হলো।',
  };
  root.querySelectorAll<HTMLButtonElement>('.maya-chip').forEach(btn => {
    btn.addEventListener('click', () => { vibe(); deps.sendPrompt(chipPrompts[btn.dataset.chip || ''] || ''); });
  });

  // ---- Info cards ----
  const weatherValue = $('maya-weather-value');
  let weatherLoaded = false;
  const loadWeather = async () => {
    weatherValue.textContent = 'দেখছি…';
    const res = await deps.runAction({ action: 'get_weather' });
    const text = String(res?.message || res?.text || '').trim();
    weatherValue.textContent = text ? text.slice(0, 90) : 'Data নেই — tap করে আবার দেখো';
    weatherLoaded = !!text;
  };
  $('maya-weather').addEventListener('click', () => { vibe(); void loadWeather(); });
  // One quiet fetch after home settles; failure just leaves the tap hint.
  setTimeout(() => { if (!weatherLoaded) void loadWeather(); }, 2500);

  const tasksValue = $('maya-tasks-value');
  const rc = deps.getRemindersCount();
  if (rc > 0) tasksValue.textContent = `${today} · ${rc} reminder`;
  $('maya-tasks').addEventListener('click', async () => {
    vibe();
    tasksValue.textContent = 'দেখছি…';
    const res = await deps.runAction({ action: 'list_reminders' });
    const text = String(res?.message || res?.text || '').trim();
    tasksValue.textContent = text ? text.slice(0, 90) : `${today} · কোনো reminder নেই`;
  });

  const moods = ['ভালো আছি 😊', 'ঠিকঠাক 🙂', 'ক্লান্ত 😴', 'মন খারাপ 😔', 'খুব ভালো 🤩'];
  $('maya-mood').addEventListener('click', () => {
    vibe();
    const cur = $('maya-mood-value').textContent || '';
    const next = moods[(moods.indexOf(cur) + 1) % moods.length];
    $('maya-mood-value').textContent = next;
    try { localStorage.setItem(moodKey, next); } catch { /* ignore */ }
    deps.toast(`Mood রাখলাম: ${next}`, 1600);
  });

  // ---- Bottom navigation ----
  $('maya-nav-home').addEventListener('click', () => { vibe(); window.scrollTo(0, 0); });
  $('maya-nav-mic').addEventListener('click', () => { vibe(); deps.toggleVoice(); });
  $('maya-nav-chat').addEventListener('click', () => { vibe(); deps.openChat(); });
  $('maya-nav-scan').addEventListener('click', () => { vibe(); void openScanner(); });
  $('maya-nav-memory').addEventListener('click', () => { vibe(); openYaadein(); });

  root.querySelectorAll<HTMLButtonElement>('[data-close]').forEach(btn => {
    btn.addEventListener('click', () => {
      const dlg = $<HTMLDialogElement>(btn.dataset.close || '');
      if (dlg?.open) dlg.close();
      if (btn.dataset.close === 'maya-scanner') stopScanner();
    });
  });

  // ---- Yaadein: memory + vault, run = ask VJ to do it ----
  function openYaadein() {
    const list = $('maya-yaadein-list');
    const facts = deps.getMemory();
    const vault = deps.getVault();
    list.replaceChildren();
    if (!facts.length && !vault.length) {
      list.innerHTML = '<p class="maya-empty">এখনো কিছু মনে রাখা হয়নি। VJ-কে বলো “মনে রাখো…” — এখানে জমবে, আর ▶ চাপলেই সেই কাজটা করে দেবে।</p>';
    }
    const addItem = (title: string, sub: string) => {
      const row = document.createElement('div');
      row.className = 'maya-memory-item';
      const text = document.createElement('span');
      text.innerHTML = `<strong>${esc(title)}</strong>${sub ? `<small>${esc(sub)}</small>` : ''}`;
      const run = document.createElement('button');
      run.type = 'button';
      run.className = 'maya-run-btn';
      run.textContent = '▶ চালাও';
      run.addEventListener('click', () => {
        $<HTMLDialogElement>('maya-yaadein').close();
        deps.sendPrompt(`এইটা করো: ${title}${sub ? ` (${sub})` : ''}`);
      });
      row.append(text, run);
      list.appendChild(row);
    };
    // Learned macros (Jarvis Pro) replay directly from Yaadein.
    try {
      const bridge = (window as any).MyraaNative;
      const macros = bridge?.listMacros ? JSON.parse(bridge.listMacros()) : [];
      macros.forEach((m: any, index: number) => {
        const row = document.createElement('div');
        row.className = 'maya-memory-item';
        const text = document.createElement('span');
        text.innerHTML = `<strong>🎬 ${esc(m.name || 'Macro')}</strong><small>শেখা macro · ${(m.steps || []).length} steps</small>`;
        const run = document.createElement('button');
        run.type = 'button'; run.className = 'maya-run-btn'; run.textContent = '▶ চালাও';
        run.addEventListener('click', () => {
          $<HTMLDialogElement>('maya-yaadein').close();
          bridge.replayMacro(index);
          deps.toast('Macro চলছে — Jarvis Pro-র Mission Control-এ দেখো।');
        });
        row.append(text, run);
        list.appendChild(row);
      });
      if (macros.length) list.querySelector('.maya-empty')?.remove();
    } catch { /* macros unavailable outside the app */ }
    for (const v of [...vault].reverse()) addItem(v.title, v.detail || v.category || '');
    for (const f of [...facts].reverse()) addItem(f.text, 'মনে রাখা তথ্য');
    const dlg = $<HTMLDialogElement>('maya-yaadein');
    if (!dlg.open) dlg.showModal();
  }

  // ---- Scanner: BarcodeDetector/TextDetector when available ----
  let scanStream: MediaStream | null = null;
  let scanTimer: ReturnType<typeof setInterval> | undefined;
  let scanResult = '';
  function stopScanner() {
    clearInterval(scanTimer);
    scanTimer = undefined;
    scanStream?.getTracks().forEach(t => { try { t.stop(); } catch { /* ignore */ } });
    scanStream = null;
    const video = document.getElementById('maya-scan-video') as HTMLVideoElement | null;
    if (video) video.srcObject = null;
  }
  async function openScanner() {
    const dlg = $<HTMLDialogElement>('maya-scanner');
    if (!dlg.open) dlg.showModal();
    const status = $('maya-scan-status');
    const resultBox = $('maya-scan-result');
    resultBox.hidden = true;
    scanResult = '';
    status.textContent = 'Camera চালু হচ্ছে…';
    try {
      scanStream = await navigator.mediaDevices.getUserMedia({
        video: { facingMode: 'environment', width: { ideal: 1920 }, height: { ideal: 1080 } },
        audio: false,
      });
    } catch {
      status.textContent = 'Camera permission লাগবে — Settings থেকে camera allow করো।';
      return;
    }
    const video = $<HTMLVideoElement>('maya-scan-video');
    video.srcObject = scanStream;
    await video.play().catch(() => undefined);
    const BD = (window as any).BarcodeDetector;
    const TD = (window as any).TextDetector;
    if (!BD && !TD) {
      status.textContent = 'এই ফোনে সরাসরি scan নেই — ছবি তুলে VJ-কে পাঠাতে composer-এর camera ব্যবহার করো।';
      return;
    }
    status.textContent = 'QR / barcode / লেখার দিকে camera ধরো…';
    const barcode = BD ? new BD() : null;
    const textDet = TD ? new TD() : null;
    scanTimer = setInterval(async () => {
      if (video.readyState < 2 || scanResult) return;
      try {
        let found = '';
        if (barcode) {
          const codes = await barcode.detect(video);
          if (codes?.length) found = String(codes[0].rawValue || '');
        }
        if (!found && textDet) {
          const texts = await textDet.detect(video);
          if (texts?.length) found = texts.map((t: any) => t.rawValue).filter(Boolean).join('\n');
        }
        if (found.trim()) {
          scanResult = found.trim();
          $('maya-scan-text').textContent = scanResult;
          resultBox.hidden = false;
          status.textContent = 'পেয়ে গেছি ✓';
          try { navigator.vibrate?.([12, 40, 12]); } catch { /* ignore */ }
        }
      } catch { /* frame not ready; keep scanning */ }
    }, 350);
  }
  $('maya-scan-copy').addEventListener('click', () => {
    if (!scanResult) return;
    deps.copyText(scanResult);
    deps.toast('Copy হয়ে গেছে।', 1600);
  });
  $('maya-scan-ask').addEventListener('click', () => {
    if (!scanResult) return;
    stopScanner();
    $<HTMLDialogElement>('maya-scanner').close();
    deps.sendPrompt(`Scan করে এটা পেলাম, বুঝিয়ে বলো / দরকার হলে কাজটা করো:\n${scanResult}`);
  });
  $<HTMLDialogElement>('maya-scanner').addEventListener('close', stopScanner);
}
