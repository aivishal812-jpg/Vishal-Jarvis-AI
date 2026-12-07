export interface FlashcardItem { front: string; back: string }
export interface QuizItem { q: string; options: string[]; answer: number; explain?: string }
export interface ChartItem { label: string; value: number }

export interface CanvasPayload {
  kind: 'code' | 'html' | 'flashcards' | 'quiz' | 'chart';
  title: string;
  language?: string;
  content?: string;
  previewUrl?: string;
  items?: unknown[];
}

export interface CanvasActions {
  onCopy: (text: string) => void;
  onShare: (text: string) => void;
}

/**
 * Live Interactive HUD & Code / Visual Lab ("Jarvis Canvas").
 * Renders syntax-highlighted code, sandboxed runnable HTML/CSS/JS previews,
 * interactive flip flashcards, MCQ quizzes, and visual data charts inside a
 * liquid-glass dialog matching Vishal Jarvis's dark and warm-light themes.
 */
export class JarvisCanvas {
  private readonly dialog: HTMLDialogElement;
  private readonly titleEl: HTMLElement;
  private readonly badgeEl: HTMLElement;
  private readonly bodyEl: HTMLElement;
  private readonly toolbarEl: HTMLElement;
  private readonly actions: CanvasActions;

  constructor(dialog: HTMLDialogElement, actions: CanvasActions) {
    this.dialog = dialog;
    this.titleEl = dialog.querySelector('#canvas-title') as HTMLElement;
    this.badgeEl = dialog.querySelector('#canvas-badge') as HTMLElement;
    this.bodyEl = dialog.querySelector('#canvas-body') as HTMLElement;
    this.toolbarEl = dialog.querySelector('#canvas-toolbar') as HTMLElement;
    this.actions = actions;
    this.dialog.addEventListener('click', ev => {
      if (ev.target === this.dialog) this.close();
    });
  }

  open(raw: Partial<CanvasPayload>) {
    const kind = (['code', 'html', 'flashcards', 'quiz', 'chart'].includes(String(raw.kind || ''))
      ? raw.kind
      : 'code') as CanvasPayload['kind'];
    const title = String(raw.title || 'Jarvis Canvas').trim();
    const language = String(raw.language || (kind === 'html' ? 'html' : 'code')).trim();
    const content = stripFences(String(raw.content || ''));
    const items = coerceItems(raw.items);

    this.titleEl.textContent = title;
    this.badgeEl.textContent = kind === 'code' ? language.toUpperCase()
      : kind === 'html' ? 'LIVE WEB LAB'
      : kind === 'flashcards' ? 'FLASHCARDS'
      : kind === 'quiz' ? 'QUIZ DRILL'
      : 'VISUAL CHART';

    this.toolbarEl.replaceChildren();
    this.bodyEl.replaceChildren();

    if (kind === 'code') this.renderCode(content, language);
    else if (kind === 'html') this.renderHtml(content, typeof raw.previewUrl === 'string' ? raw.previewUrl : undefined);
    else if (kind === 'flashcards') this.renderFlashcards(items.map(normalizeFlashcard).filter((x): x is FlashcardItem => !!x));
    else if (kind === 'quiz') this.renderQuiz(items.map(normalizeQuiz).filter((x): x is QuizItem => !!x));
    else if (kind === 'chart') this.renderChart(items.map(normalizeChart).filter((x): x is ChartItem => !!x));

    if (!this.dialog.open) this.dialog.showModal();
  }

  close() {
    if (this.dialog.open) this.dialog.close();
  }

  private addToolbarBtn(label: string, onClick: () => void, primary = false): HTMLButtonElement {
    const btn = document.createElement('button');
    btn.type = 'button';
    btn.className = primary ? 'canvas-btn primary' : 'canvas-btn';
    btn.textContent = label;
    btn.onclick = onClick;
    this.toolbarEl.appendChild(btn);
    return btn;
  }

  private renderCode(code: string, language: string) {
    this.addToolbarBtn('Copy Code', () => this.actions.onCopy(code), true);
    this.addToolbarBtn('Share', () => this.actions.onShare(code));

    const wrap = document.createElement('div');
    wrap.className = 'canvas-code-wrap';
    const meta = document.createElement('div');
    meta.className = 'canvas-code-meta';
    const lines = code.split('\n');
    meta.textContent = `${language.toUpperCase()} · ${lines.length} lines`;
    const pre = document.createElement('pre');
    pre.className = 'canvas-code';
    const codeEl = document.createElement('code');
    codeEl.appendChild(highlightCodeSafe(code));
    pre.appendChild(codeEl);
    wrap.append(meta, pre);
    this.bodyEl.appendChild(wrap);
  }

  private renderHtml(html: string, previewUrl?: string) {
    let mode: 'preview' | 'code' = 'preview';
    const previewBtn = this.addToolbarBtn('Live Preview', () => setMode('preview'), true);
    const codeBtn = this.addToolbarBtn('Source Code', () => setMode('code'));
    const loadPreview = () => {
      if (previewUrl) {
        frame.removeAttribute('srcdoc');
        frame.src = previewUrl;
      } else {
        frame.removeAttribute('src');
        frame.srcdoc = html;
      }
    };
    this.addToolbarBtn('Restart', () => {
      setMode('preview');
      frame.src = 'about:blank';
      window.setTimeout(loadPreview, 24);
    });
    this.addToolbarBtn('Copy', () => this.actions.onCopy(html));

    const frame = document.createElement('iframe');
    frame.className = 'canvas-iframe';
    frame.setAttribute('sandbox', 'allow-scripts');
    frame.setAttribute('title', 'Jarvis Live HTML Preview');
    loadPreview();

    const pre = document.createElement('pre');
    pre.className = 'canvas-code';
    pre.hidden = true;
    const codeEl = document.createElement('code');
    codeEl.appendChild(highlightCodeSafe(html));
    pre.appendChild(codeEl);

    const setMode = (next: 'preview' | 'code') => {
      mode = next;
      frame.hidden = mode !== 'preview';
      pre.hidden = mode !== 'code';
      previewBtn.classList.toggle('primary', mode === 'preview');
      codeBtn.classList.toggle('primary', mode === 'code');
    };

    this.bodyEl.append(frame, pre);
  }

  private renderFlashcards(rawCards: FlashcardItem[]) {
    const cards = rawCards.filter(c => c && (c.front || c.back));
    if (!cards.length) {
      this.renderEmpty('No flashcards provided.');
      return;
    }
    let idx = 0;
    let flipped = false;

    const stage = document.createElement('div');
    stage.className = 'canvas-flash-stage';

    const counter = document.createElement('div');
    counter.className = 'canvas-counter';

    const card = document.createElement('button');
    card.type = 'button';
    card.className = 'canvas-flashcard';
    const sideTag = document.createElement('span');
    sideTag.className = 'canvas-side-tag';
    const cardText = document.createElement('div');
    cardText.className = 'canvas-flash-text';
    const hint = document.createElement('small');
    hint.className = 'muted';
    hint.textContent = 'Tap card to flip';
    card.append(sideTag, cardText, hint);

    const nav = document.createElement('div');
    nav.className = 'button-row';
    const prev = document.createElement('button');
    prev.type = 'button';
    prev.textContent = '← Previous';
    const next = document.createElement('button');
    next.type = 'button';
    next.className = 'primary';
    next.textContent = 'Next →';
    nav.append(prev, next);

    const draw = () => {
      const cur = cards[idx];
      counter.textContent = `Card ${idx + 1} of ${cards.length}`;
      card.classList.toggle('flipped', flipped);
      sideTag.textContent = flipped ? 'ANSWER' : 'QUESTION';
      cardText.textContent = flipped ? String(cur.back || '') : String(cur.front || '');
      prev.disabled = idx === 0;
      next.disabled = idx === cards.length - 1;
    };

    card.onclick = () => { flipped = !flipped; draw(); };
    prev.onclick = () => { if (idx > 0) { idx--; flipped = false; draw(); } };
    next.onclick = () => { if (idx < cards.length - 1) { idx++; flipped = false; draw(); } };

    this.addToolbarBtn('Copy All', () => {
      const txt = cards.map((c, i) => `${i + 1}. Q: ${c.front}\nA: ${c.back}`).join('\n\n');
      this.actions.onCopy(txt);
    });

    stage.append(counter, card, nav);
    this.bodyEl.appendChild(stage);
    draw();
  }

  private renderQuiz(rawItems: QuizItem[]) {
    const items = rawItems.filter(q => q && q.q && Array.isArray(q.options) && q.options.length >= 2);
    if (!items.length) {
      this.renderEmpty('No quiz questions provided.');
      return;
    }
    let idx = 0;
    let score = 0;
    let answered = false;

    const wrap = document.createElement('div');
    wrap.className = 'canvas-quiz';
    const head = document.createElement('div');
    head.className = 'canvas-counter';
    const qEl = document.createElement('h3');
    qEl.className = 'canvas-quiz-q';
    const optsEl = document.createElement('div');
    optsEl.className = 'canvas-quiz-opts';
    const explainEl = document.createElement('p');
    explainEl.className = 'canvas-quiz-explain';
    explainEl.hidden = true;
    const nextBtn = document.createElement('button');
    nextBtn.type = 'button';
    nextBtn.className = 'primary';
    nextBtn.hidden = true;

    const draw = () => {
      answered = false;
      explainEl.hidden = true;
      nextBtn.hidden = true;
      if (idx >= items.length) {
        head.textContent = 'Quiz Complete';
        qEl.textContent = `Score: ${score} / ${items.length} (${Math.round((score * 100) / items.length)}%)`;
        optsEl.replaceChildren();
        nextBtn.textContent = 'Restart Quiz';
        nextBtn.hidden = false;
        nextBtn.onclick = () => { idx = 0; score = 0; draw(); };
        return;
      }
      const cur = items[idx];
      head.textContent = `Question ${idx + 1} / ${items.length} · Score ${score}`;
      qEl.textContent = cur.q;
      optsEl.replaceChildren();
      cur.options.forEach((opt, i) => {
        const b = document.createElement('button');
        b.type = 'button';
        b.className = 'canvas-quiz-opt';
        b.textContent = `${String.fromCharCode(65 + i)}. ${opt}`;
        b.onclick = () => {
          if (answered) return;
          answered = true;
          const correct = i === Number(cur.answer);
          if (correct) score++;
          b.classList.add(correct ? 'correct' : 'wrong');
          const buttons = optsEl.querySelectorAll('button');
          if (!correct && buttons[Number(cur.answer)]) buttons[Number(cur.answer)].classList.add('correct');
          head.textContent = `Question ${idx + 1} / ${items.length} · Score ${score}`;
          if (cur.explain) {
            explainEl.textContent = cur.explain;
            explainEl.hidden = false;
          }
          nextBtn.textContent = idx === items.length - 1 ? 'See Score' : 'Next Question →';
          nextBtn.hidden = false;
          nextBtn.onclick = () => { idx++; draw(); };
        };
        optsEl.appendChild(b);
      });
    };

    wrap.append(head, qEl, optsEl, explainEl, nextBtn);
    this.bodyEl.appendChild(wrap);
    draw();
  }

  private renderChart(rawItems: ChartItem[]) {
    const items = rawItems.filter(d => d && typeof d.value === 'number' && !Number.isNaN(d.value));
    if (!items.length) {
      this.renderEmpty('No chart data provided.');
      return;
    }
    const maxVal = Math.max(1, ...items.map(i => Math.abs(i.value)));
    const total = items.reduce((acc, i) => acc + i.value, 0);

    const wrap = document.createElement('div');
    wrap.className = 'canvas-chart-wrap';
    const canvas = document.createElement('canvas');
    canvas.className = 'canvas-chart';
    const dpr = Math.min(2, window.devicePixelRatio || 1);
    const cssW = 320;
    const cssH = Math.max(190, items.length * 44 + 28);
    canvas.width = cssW * dpr;
    canvas.height = cssH * dpr;
    canvas.style.width = '100%';
    canvas.style.height = `${cssH}px`;

    const ctx = canvas.getContext('2d');
    if (ctx) {
      ctx.scale(dpr, dpr);
      const light = document.documentElement.dataset.theme === 'light';
      const textCol = light ? '#1f1c18' : '#eef5ff';
      const subCol = light ? '#6d6255' : '#9eb3d1';
      const trackCol = light ? 'rgba(112,90,68,0.12)' : 'rgba(180,215,255,0.10)';
      const palette = ['#3b8bff', '#22c55e', '#f59e0b', '#a855f7', '#06b6d4', '#f43f5e'];

      items.forEach((item, i) => {
        const y = 14 + i * 44;
        ctx.font = '600 12px -apple-system, BlinkMacSystemFont, sans-serif';
        ctx.fillStyle = textCol;
        ctx.fillText(String(item.label || `#${i + 1}`).slice(0, 26), 4, y + 11);

        const valStr = Number.isInteger(item.value) ? String(item.value) : item.value.toFixed(1);
        ctx.fillStyle = subCol;
        const valW = ctx.measureText(valStr).width;
        ctx.fillText(valStr, cssW - valW - 4, y + 11);

        const barY = y + 18;
        const barH = 12;
        const barW = cssW - 8;
        ctx.fillStyle = trackCol;
        roundRect(ctx, 4, barY, barW, barH, 6);
        ctx.fill();

        const fillW = Math.max(8, (Math.abs(item.value) / maxVal) * barW);
        ctx.fillStyle = palette[i % palette.length];
        roundRect(ctx, 4, barY, fillW, barH, 6);
        ctx.fill();
      });
    }

    const summary = document.createElement('p');
    summary.className = 'muted';
    summary.textContent = `Items: ${items.length} · Total: ${Number.isInteger(total) ? total : total.toFixed(2)}`;
    wrap.append(canvas, summary);
    this.bodyEl.appendChild(wrap);
  }

  private renderEmpty(msg: string) {
    const p = document.createElement('p');
    p.className = 'muted';
    p.textContent = msg;
    this.bodyEl.appendChild(p);
  }
}

function roundRect(ctx: CanvasRenderingContext2D, x: number, y: number, w: number, h: number, r: number) {
  ctx.beginPath();
  ctx.moveTo(x + r, y);
  ctx.lineTo(x + w - r, y);
  ctx.quadraticCurveTo(x + w, y, x + w, y + r);
  ctx.lineTo(x + w, y + h - r);
  ctx.quadraticCurveTo(x + w, y + h, x + w - r, y + h);
  ctx.lineTo(x + r, y + h);
  ctx.quadraticCurveTo(x, y + h, x, y + h - r);
  ctx.lineTo(x, y + r);
  ctx.quadraticCurveTo(x, y, x + r, y);
  ctx.closePath();
}

/** Safe token-based code highlighter using pure text nodes (zero innerHTML / zero XSS risk). */
function highlightCodeSafe(code: string): DocumentFragment {
  const frag = document.createDocumentFragment();
  const tokenRe = /(\/\/[^\n]*|#[^\n]*|"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|\b(?:const|let|var|function|return|if|else|for|while|class|import|from|export|def|async|await|public|private|static|void|int|double|boolean|String|new|try|catch|true|false|null|None)\b|\b\d+(?:\.\d+)?\b)/g;
  let last = 0;
  let m: RegExpExecArray | null;
  while ((m = tokenRe.exec(code)) !== null) {
    if (m.index > last) frag.appendChild(document.createTextNode(code.slice(last, m.index)));
    const tok = m[0];
    const span = document.createElement('span');
    if (tok.startsWith('//') || tok.startsWith('#')) span.className = 'tok-comment';
    else if (tok.startsWith('"') || tok.startsWith('\'')) span.className = 'tok-str';
    else if (/^\d/.test(tok)) span.className = 'tok-num';
    else span.className = 'tok-kw';
    span.textContent = tok;
    frag.appendChild(span);
    last = m.index + tok.length;
  }
  if (last < code.length) frag.appendChild(document.createTextNode(code.slice(last)));
  return frag;
}

function stripFences(raw: string): string {
  const s = raw.trim();
  if (!s.startsWith('```')) return s;
  const nl = s.indexOf('\n');
  let inner = nl > 0 ? s.slice(nl + 1) : s.slice(3);
  if (inner.endsWith('```')) inner = inner.slice(0, -3);
  return inner.trim();
}

function coerceItems(raw: unknown): unknown[] {
  if (Array.isArray(raw)) return raw;
  if (typeof raw === 'string') {
    const cleaned = stripFences(raw);
    try {
      const parsed = JSON.parse(cleaned);
      if (Array.isArray(parsed)) return parsed;
      if (parsed && typeof parsed === 'object') {
        for (const k of ['items', 'questions', 'quiz', 'cards', 'flashcards', 'data']) {
          const val = (parsed as Record<string, unknown>)[k];
          if (Array.isArray(val)) return val;
        }
      }
    } catch { /* ignore */ }
  }
  if (raw && typeof raw === 'object') {
    for (const k of ['items', 'questions', 'quiz', 'cards', 'flashcards', 'data']) {
      const val = (raw as Record<string, unknown>)[k];
      if (Array.isArray(val)) return val;
    }
  }
  return [];
}

function pickStr(obj: Record<string, unknown>, keys: string[]): string {
  for (const k of keys) {
    const v = obj[k];
    if (typeof v === 'string' && v.trim()) return v.trim();
  }
  return '';
}

function normalizeQuiz(raw: unknown): QuizItem | null {
  if (!raw || typeof raw !== 'object') return null;
  const o = raw as Record<string, unknown>;
  const q = pickStr(o, ['q', 'question', 'prompt', 'text', 'title', 'stem']);
  if (!q) return null;
  const rawOpts = o.options ?? o.choices ?? o.answers ?? o.opts;
  let options: string[] = [];
  if (Array.isArray(rawOpts)) {
    options = rawOpts.map(v => String(v ?? '').trim()).filter(Boolean);
  } else if (rawOpts && typeof rawOpts === 'object') {
    options = Object.keys(rawOpts as Record<string, unknown>).sort()
      .map(k => String((rawOpts as Record<string, unknown>)[k] ?? '').trim()).filter(Boolean);
  }
  if (options.length < 2) return null;

  const ansRaw = o.answer ?? o.correct ?? o.correctIndex ?? o.correct_index ?? o.correctAnswer ?? o.correct_answer ?? o.ans;
  let answer = 0;
  if (typeof ansRaw === 'number' && !Number.isNaN(ansRaw)) {
    answer = ansRaw >= 0 && ansRaw < options.length ? ansRaw : ansRaw === options.length ? options.length - 1 : 0;
  } else if (typeof ansRaw === 'string' && ansRaw.trim()) {
    const s = ansRaw.trim().replace(/[০-৯]/g, d => String('০১২৩৪৫৬৭৮৯'.indexOf(d)));
    const exact = options.findIndex(opt => opt.toLowerCase() === s.toLowerCase()
      || opt.replace(/^(?:[A-Ea-e]|[ক-ঙ]|[1-5])[.)ঃ:]\s*/, '').toLowerCase() === s.toLowerCase());
    if (exact >= 0) answer = exact;
    else {
      const letter = s.replace(/[.)ঃ:].*$/, '').trim();
      const bnIdx = 'কখগঘঙ'.indexOf(letter);
      if (bnIdx >= 0 && bnIdx < options.length) answer = bnIdx;
      else if (letter.length === 1 && /^[A-Ea-e]$/.test(letter)) {
        const idx = letter.toUpperCase().charCodeAt(0) - 65;
        if (idx >= 0 && idx < options.length) answer = idx;
      } else if (/^\d+$/.test(letter)) {
        const idx = Number(letter);
        if (idx >= 0 && idx < options.length) answer = idx;
      }
    }
  }
  const explain = pickStr(o, ['explain', 'explanation', 'reason', 'hint', 'detail']);
  return { q, options, answer, ...(explain ? { explain } : {}) };
}

function normalizeFlashcard(raw: unknown): FlashcardItem | null {
  if (!raw || typeof raw !== 'object') return null;
  const o = raw as Record<string, unknown>;
  const front = pickStr(o, ['front', 'question', 'q', 'term', 'word', 'prompt', 'title']);
  const back = pickStr(o, ['back', 'answer', 'a', 'definition', 'meaning', 'explanation', 'detail']);
  if (!front && !back) return null;
  return { front, back };
}

function normalizeChart(raw: unknown): ChartItem | null {
  if (!raw || typeof raw !== 'object') return null;
  const o = raw as Record<string, unknown>;
  const label = pickStr(o, ['label', 'name', 'category', 'title', 'x', 'key']) || 'Item';
  const v = o.value ?? o.amount ?? o.count ?? o.y ?? o.score ?? o.total;
  const num = typeof v === 'number' ? v
    : Number(String(v ?? '').replace(/[০-৯]/g, d => String('০১২৩৪৫৬৭৮৯'.indexOf(d))).replace(/[^0-9.-]/g, ''));
  if (Number.isNaN(num) || !Number.isFinite(num)) return null;
  return { label, value: num };
}
