/**
 * Interactive 2D Math Graphing Calculator & Function Visualizer for Jarvis Canvas.
 * Uses a safe CSP-compliant recursive-descent expression parser (ZERO eval / new Function).
 * Supports multiple curves, drag-to-pan, zoom in/out, tap/drag crosshair trace with live
 * numerical derivative f'(x), and automatic root (x-intercept) + y-intercept detection.
 */

export interface GraphCurve {
  expr: string;
  color: string;
  visible: boolean;
}

const PALETTE = ['#3b8bff', '#22c55e', '#f59e0b', '#ec4899', '#06b6d4', '#a855f7'];

/** Normalize user math expression (Unicode/Bengali digits, y= prefix, implicit multiplication). */
export function normalizeMathExpr(raw: string): string {
  let s = String(raw || '').trim();
  s = s.replace(/[০-৯]/g, d => String('০১২৩৪৫৬৭৮৯'.indexOf(d)));
  s = s.replace(/^(?:y|f\s*\(\s*x\s*\)|g\s*\(\s*x\s*\)|h\s*\(\s*x\s*\))\s*=\s*/i, '');
  s = s
    .replace(/×/g, '*')
    .replace(/÷/g, '/')
    .replace(/[−–—]/g, '-')
    .replace(/²/g, '^2')
    .replace(/³/g, '^3')
    .replace(/π/g, 'pi')
    .replace(/√\s*\(/g, 'sqrt(')
    .replace(/√\s*([a-z0-9.]+)/gi, 'sqrt($1)');
  return s.replace(/\s+/g, '');
}

/** Safe recursive-descent evaluator for f(x) without eval(). */
export function evalMathExpr(rawExpr: string, xVal: number): number {
  const s = normalizeMathExpr(rawExpr).toLowerCase();
  if (!s) return NaN;
  let pos = 0;

  const peek = () => (pos < s.length ? s[pos] : '');

  function parseAddSub(): number {
    let v = parseMulDiv();
    while (pos < s.length) {
      const c = s[pos];
      if (c === '+') { pos++; v += parseMulDiv(); }
      else if (c === '-') { pos++; v -= parseMulDiv(); }
      else break;
    }
    return v;
  }

  function parseMulDiv(): number {
    let v = parsePower();
    while (pos < s.length) {
      const c = s[pos];
      if (c === '*') { pos++; v *= parsePower(); }
      else if (c === '/') { pos++; v /= parsePower(); }
      else if (c === '%') { pos++; v %= parsePower(); }
      else if (c === '(' || (c >= 'a' && c <= 'z')) {
        // Implicit multiplication: 2x, 3sin(x), (x+1)(x-1)
        v *= parsePower();
      } else break;
    }
    return v;
  }

  function parsePower(): number {
    const base = parseUnary();
    if (pos < s.length && s[pos] === '^') {
      pos++;
      const exp = parsePower();
      return Math.pow(base, exp);
    }
    return base;
  }

  function parseUnary(): number {
    if (pos < s.length && s[pos] === '+') { pos++; return parseUnary(); }
    if (pos < s.length && s[pos] === '-') { pos++; return -parseUnary(); }
    return parsePrimary();
  }

  function parsePrimary(): number {
    if (pos >= s.length) return NaN;
    const c = s[pos];
    if (c === '(') {
      pos++;
      const v = parseAddSub();
      if (peek() === ')') pos++;
      return v;
    }
    if (c === '|') {
      pos++;
      const v = parseAddSub();
      if (peek() === '|') pos++;
      return Math.abs(v);
    }
    if ((c >= '0' && c <= '9') || c === '.') {
      const start = pos;
      while (pos < s.length && ((s[pos] >= '0' && s[pos] <= '9') || s[pos] === '.')) pos++;
      return Number(s.slice(start, pos));
    }
    if (c >= 'a' && c <= 'z') {
      const start = pos;
      while (pos < s.length && ((s[pos] >= 'a' && s[pos] <= 'z') || (s[pos] >= '0' && s[pos] <= '9'))) pos++;
      const name = s.slice(start, pos);
      if (name === 'x') return xVal;
      if (name === 'pi') return Math.PI;
      if (name === 'e') return Math.E;
      if (peek() === '(') {
        pos++;
        const arg = parseAddSub();
        if (peek() === ')') pos++;
        return applyFn(name, arg);
      }
      // Handle compact form like sinx or cosx
      if (name.endsWith('x') && name.length > 1) {
        const fn = name.slice(0, -1);
        const res = applyFn(fn, xVal);
        if (!Number.isNaN(res)) return res;
      }
      return NaN;
    }
    return NaN;
  }

  function applyFn(fn: string, a: number): number {
    switch (fn) {
      case 'sin': return Math.sin(a);
      case 'cos': return Math.cos(a);
      case 'tan': return Math.tan(a);
      case 'asin': return Math.asin(a);
      case 'acos': return Math.acos(a);
      case 'atan': return Math.atan(a);
      case 'sinh': return Math.sinh(a);
      case 'cosh': return Math.cosh(a);
      case 'tanh': return Math.tanh(a);
      case 'sqrt': return Math.sqrt(a);
      case 'cbrt': return Math.cbrt(a);
      case 'abs': return Math.abs(a);
      case 'ln': return Math.log(a);
      case 'log':
      case 'log10': return Math.log10(a);
      case 'log2': return Math.log2(a);
      case 'exp': return Math.exp(a);
      case 'floor': return Math.floor(a);
      case 'ceil': return Math.ceil(a);
      case 'round': return Math.round(a);
      case 'sign': return Math.sign(a);
      default: return NaN;
    }
  }

  try {
    const out = parseAddSub();
    if (pos !== s.length) return NaN;
    return Number.isFinite(out) ? out : NaN;
  } catch {
    return NaN;
  }
}

export function numericalDerivative(expr: string, x: number): number {
  const h = 1e-5;
  const y1 = evalMathExpr(expr, x + h);
  const y0 = evalMathExpr(expr, x - h);
  if (!Number.isFinite(y1) || !Number.isFinite(y0)) return NaN;
  return (y1 - y0) / (2 * h);
}

export function findVisibleRoots(expr: string, xMin: number, xMax: number): number[] {
  const samples = 240;
  const dx = (xMax - xMin) / samples;
  const roots: number[] = [];
  let prevX = xMin;
  let prevY = evalMathExpr(expr, prevX);
  for (let i = 1; i <= samples; i++) {
    const curX = xMin + i * dx;
    const curY = evalMathExpr(expr, curX);
    if (Number.isFinite(prevY) && Number.isFinite(curY)) {
      if (Math.abs(curY) < 1e-6) {
        addUniqueRoot(roots, curX);
      } else if ((prevY < 0 && curY > 0) || (prevY > 0 && curY < 0)) {
        // Ignore vertical asymptotes like tan(x)
        if (Math.abs(curY - prevY) < (xMax - xMin) * 8) {
          let lo = prevX;
          let hi = curX;
          let yLo = prevY;
          for (let it = 0; it < 18; it++) {
            const mid = (lo + hi) * 0.5;
            const yMid = evalMathExpr(expr, mid);
            if (!Number.isFinite(yMid)) break;
            if ((yLo < 0 && yMid <= 0) || (yLo > 0 && yMid >= 0)) {
              lo = mid;
              yLo = yMid;
            } else {
              hi = mid;
            }
          }
          addUniqueRoot(roots, (lo + hi) * 0.5);
        }
      }
    }
    prevX = curX;
    prevY = curY;
    if (roots.length >= 12) break;
  }
  return roots;
}

function addUniqueRoot(list: number[], r: number) {
  const clean = Math.abs(r) < 1e-4 ? 0 : r;
  if (!list.some(v => Math.abs(v - clean) < 0.04)) list.push(clean);
}

function fmtNum(n: number): string {
  if (!Number.isFinite(n)) return 'undef';
  if (Math.abs(n) < 1e-6) return '0';
  return Math.abs(n - Math.round(n)) < 1e-4 ? String(Math.round(n)) : n.toFixed(3).replace(/0+$/, '').replace(/\.$/, '');
}

/** Mounts an interactive pan/zoom/trace Math Grapher inside `container`. */
export function mountMathGrapher(
  container: HTMLElement,
  initialExpressions: string[],
  onChange?: (expressions: string[]) => void
) {
  const curves: GraphCurve[] = (initialExpressions.length ? initialExpressions : ['sin(x)', 'x^2 - 4'])
    .slice(0, 6)
    .map((expr, i) => ({ expr: expr.trim(), color: PALETTE[i % PALETTE.length], visible: true }));

  let centerX = 0;
  let centerY = 0;
  let scale = 42; // pixels per unit
  let traceX: number | null = null;

  const wrap = document.createElement('div');
  wrap.className = 'math-graph-wrap';

  const controls = document.createElement('div');
  controls.className = 'math-graph-controls';

  const addBtn = (label: string, onClick: () => void) => {
    const b = document.createElement('button');
    b.type = 'button';
    b.className = 'canvas-btn';
    b.textContent = label;
    b.onclick = onClick;
    controls.appendChild(b);
    return b;
  };
  addBtn('＋ Zoom', () => { scale = Math.min(260, scale * 1.3); draw(); });
  addBtn('－ Zoom', () => { scale = Math.max(8, scale / 1.3); draw(); });
  addBtn('⌖ Reset', () => { centerX = 0; centerY = 0; scale = 42; traceX = null; draw(); });

  const traceBadge = document.createElement('div');
  traceBadge.className = 'math-trace-bar';
  traceBadge.textContent = 'Drag to pan · Tap graph to inspect (x, y) & slope f\'(x)';

  const canvasBox = document.createElement('div');
  canvasBox.className = 'math-canvas-box';
  const canvas = document.createElement('canvas');
  canvas.className = 'math-canvas';
  canvasBox.appendChild(canvas);

  const eqList = document.createElement('div');
  eqList.className = 'math-eq-list';

  const addRow = document.createElement('div');
  addRow.className = 'math-eq-add';
  const eqInput = document.createElement('input');
  eqInput.type = 'text';
  eqInput.placeholder = 'Add equation, e.g. x^3 - 3x, cos(2x), sqrt(x)';
  const eqAddBtn = document.createElement('button');
  eqAddBtn.type = 'button';
  eqAddBtn.className = 'canvas-btn primary';
  eqAddBtn.textContent = '+ Plot';
  const addCurve = () => {
    const val = eqInput.value.trim();
    if (!val || curves.length >= 6) return;
    curves.push({ expr: val, color: PALETTE[curves.length % PALETTE.length], visible: true });
    eqInput.value = '';
    renderEqList();
    draw();
    onChange?.(curves.map(c => c.expr));
  };
  eqAddBtn.onclick = addCurve;
  eqInput.addEventListener('keydown', e => {
    if (e.key === 'Enter') { e.preventDefault(); addCurve(); }
  });
  addRow.append(eqInput, eqAddBtn);

  const rootsInfo = document.createElement('div');
  rootsInfo.className = 'math-roots-info muted';

  wrap.append(controls, traceBadge, canvasBox, rootsInfo, eqList, addRow);
  container.appendChild(wrap);

  function renderEqList() {
    eqList.replaceChildren();
    curves.forEach((curve, idx) => {
      const row = document.createElement('div');
      row.className = 'math-eq-chip';

      const swatch = document.createElement('button');
      swatch.type = 'button';
      swatch.className = 'math-eq-dot';
      swatch.style.background = curve.visible ? curve.color : 'transparent';
      swatch.style.borderColor = curve.color;
      swatch.setAttribute('aria-label', 'Toggle curve');
      swatch.onclick = () => { curve.visible = !curve.visible; renderEqList(); draw(); };

      const prefix = document.createElement('span');
      prefix.className = 'math-eq-prefix';
      prefix.textContent = 'y =';

      const inp = document.createElement('input');
      inp.type = 'text';
      inp.value = curve.expr;
      inp.addEventListener('input', () => {
        curve.expr = inp.value;
        draw();
        onChange?.(curves.map(c => c.expr));
      });

      const del = document.createElement('button');
      del.type = 'button';
      del.className = 'math-eq-del';
      del.textContent = '✕';
      del.setAttribute('aria-label', 'Remove equation');
      del.onclick = () => {
        curves.splice(idx, 1);
        renderEqList();
        draw();
        onChange?.(curves.map(c => c.expr));
      };

      row.append(swatch, prefix, inp, del);
      eqList.appendChild(row);
    });
  }

  let dragging = false;
  let moved = false;
  let lastPx = 0;
  let lastPy = 0;

  const toWorldX = (px: number, w: number) => centerX + (px - w / 2) / scale;
  const toScreenX = (wx: number, w: number) => w / 2 + (wx - centerX) * scale;
  const toScreenY = (wy: number, h: number) => h / 2 - (wy - centerY) * scale;

  canvas.addEventListener('pointerdown', ev => {
    dragging = true;
    moved = false;
    lastPx = ev.clientX;
    lastPy = ev.clientY;
    canvas.setPointerCapture(ev.pointerId);
  });
  canvas.addEventListener('pointermove', ev => {
    if (!dragging) return;
    const dx = ev.clientX - lastPx;
    const dy = ev.clientY - lastPy;
    if (Math.hypot(dx, dy) > 3) moved = true;
    centerX -= dx / scale;
    centerY += dy / scale;
    lastPx = ev.clientX;
    lastPy = ev.clientY;
    draw();
  });
  canvas.addEventListener('pointerup', ev => {
    if (!moved) {
      const rect = canvas.getBoundingClientRect();
      traceX = toWorldX(ev.clientX - rect.left, rect.width || 320);
      draw();
    }
    dragging = false;
  });
  canvas.addEventListener('wheel', ev => {
    ev.preventDefault();
    const factor = ev.deltaY < 0 ? 1.15 : 1 / 1.15;
    scale = Math.max(8, Math.min(260, scale * factor));
    draw();
  }, { passive: false });

  function draw() {
    const rect = canvasBox.getBoundingClientRect();
    const cssW = Math.max(260, Math.round(rect.width || 320));
    const cssH = 310;
    const dpr = Math.min(2, window.devicePixelRatio || 1);
    canvas.width = cssW * dpr;
    canvas.height = cssH * dpr;
    canvas.style.width = '100%';
    canvas.style.height = `${cssH}px`;

    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    ctx.scale(dpr, dpr);

    const isLight = document.documentElement.dataset.theme === 'light';
    ctx.fillStyle = isLight ? '#fbf8f3' : '#0a101d';
    ctx.fillRect(0, 0, cssW, cssH);

    const xMin = toWorldX(0, cssW);
    const xMax = toWorldX(cssW, cssW);
    const yMin = centerY - cssH / (2 * scale);
    const yMax = centerY + cssH / (2 * scale);

    // Choose clean grid step
    const rawStep = 65 / scale;
    const pow10 = Math.pow(10, Math.floor(Math.log10(rawStep)));
    const mult = rawStep / pow10;
    const step = (mult <= 1.5 ? 1 : mult <= 3.5 ? 2 : mult <= 7.5 ? 5 : 10) * pow10;

    // Grid lines
    ctx.lineWidth = 1;
    ctx.strokeStyle = isLight ? 'rgba(92,74,56,0.12)' : 'rgba(148,163,184,0.14)';
    ctx.beginPath();
    for (let gx = Math.floor(xMin / step) * step; gx <= xMax; gx += step) {
      const sx = toScreenX(gx, cssW);
      ctx.moveTo(sx, 0); ctx.lineTo(sx, cssH);
    }
    for (let gy = Math.floor(yMin / step) * step; gy <= yMax; gy += step) {
      const sy = toScreenY(gy, cssH);
      ctx.moveTo(0, sy); ctx.lineTo(cssW, sy);
    }
    ctx.stroke();

    // Axes
    const ox = toScreenX(0, cssW);
    const oy = toScreenY(0, cssH);
    ctx.strokeStyle = isLight ? 'rgba(40,32,24,0.55)' : 'rgba(226,232,240,0.48)';
    ctx.lineWidth = 1.5;
    ctx.beginPath();
    if (ox >= 0 && ox <= cssW) { ctx.moveTo(ox, 0); ctx.lineTo(ox, cssH); }
    if (oy >= 0 && oy <= cssH) { ctx.moveTo(0, oy); ctx.lineTo(cssW, oy); }
    ctx.stroke();

    // Axis tick labels
    ctx.fillStyle = isLight ? '#6b5c4d' : '#94a3b8';
    ctx.font = '500 10px ui-monospace, Menlo, monospace';
    for (let gx = Math.floor(xMin / step) * step; gx <= xMax; gx += step) {
      if (Math.abs(gx) < step * 0.01) continue;
      const sx = toScreenX(gx, cssW);
      const ly = Math.max(12, Math.min(cssH - 6, oy + 13));
      ctx.fillText(fmtNum(gx), sx + 2, ly);
    }
    for (let gy = Math.floor(yMin / step) * step; gy <= yMax; gy += step) {
      if (Math.abs(gy) < step * 0.01) continue;
      const sy = toScreenY(gy, cssH);
      const lx = Math.max(4, Math.min(cssW - 32, ox + 5));
      ctx.fillText(fmtNum(gy), lx, sy - 3);
    }

    // Plot curves & detect roots for first active curve
    const rootSummaries: string[] = [];
    curves.forEach((curve, idx) => {
      if (!curve.visible || !curve.expr.trim()) return;
      ctx.strokeStyle = curve.color;
      ctx.lineWidth = 2.4;
      ctx.beginPath();
      let penDown = false;
      let prevSy = 0;
      const samples = cssW * 2;
      for (let i = 0; i <= samples; i++) {
        const sx = (i / samples) * cssW;
        const wx = toWorldX(sx, cssW);
        const wy = evalMathExpr(curve.expr, wx);
        if (!Number.isFinite(wy)) { penDown = false; continue; }
        const sy = toScreenY(wy, cssH);
        if (sy < -cssH * 2 || sy > cssH * 3) { penDown = false; continue; }
        if (penDown && Math.abs(sy - prevSy) > cssH * 1.1) penDown = false;
        if (!penDown) { ctx.moveTo(sx, sy); penDown = true; }
        else ctx.lineTo(sx, sy);
        prevSy = sy;
      }
      ctx.stroke();

      // Highlight roots & y-intercept on primary curve(s)
      const roots = findVisibleRoots(curve.expr, xMin, xMax);
      ctx.fillStyle = curve.color;
      for (const r of roots) {
        const rx = toScreenX(r, cssW);
        const ry = toScreenY(0, cssH);
        if (ry >= -6 && ry <= cssH + 6) {
          ctx.beginPath();
          ctx.arc(rx, ry, 4.2, 0, Math.PI * 2);
          ctx.fill();
        }
      }
      if (idx === 0) {
        const y0 = evalMathExpr(curve.expr, 0);
        const parts: string[] = [];
        if (roots.length) parts.push(`Roots: x ≈ ${roots.slice(0, 5).map(fmtNum).join(', ')}`);
        if (Number.isFinite(y0)) parts.push(`Y-intercept: (0, ${fmtNum(y0)})`);
        if (parts.length) rootSummaries.push(parts.join(' · '));
      }
    });

    rootsInfo.textContent = rootSummaries.join(' | ') || 'Tip: Try sin(x), x^2 - 4x + 3, cos(2x), ln(x), abs(x)';

    // Crosshair trace readout
    if (traceX !== null) {
      const sx = toScreenX(traceX, cssW);
      ctx.strokeStyle = isLight ? 'rgba(43,120,255,0.45)' : 'rgba(96,165,250,0.5)';
      ctx.setLineDash([4, 4]);
      ctx.lineWidth = 1.2;
      ctx.beginPath();
      ctx.moveTo(sx, 0); ctx.lineTo(sx, cssH);
      ctx.stroke();
      ctx.setLineDash([]);

      const primary = curves.find(c => c.visible && c.expr.trim());
      if (primary) {
        const yv = evalMathExpr(primary.expr, traceX);
        const dv = numericalDerivative(primary.expr, traceX);
        if (Number.isFinite(yv)) {
          const sy = toScreenY(yv, cssH);
          ctx.fillStyle = '#ffffff';
          ctx.strokeStyle = primary.color;
          ctx.lineWidth = 2.5;
          ctx.beginPath();
          ctx.arc(sx, sy, 5.5, 0, Math.PI * 2);
          ctx.fill();
          ctx.stroke();
          traceBadge.textContent = `x = ${fmtNum(traceX)}   |   y = ${fmtNum(yv)}   |   slope f'(x) ≈ ${fmtNum(dv)}`;
        } else {
          traceBadge.textContent = `x = ${fmtNum(traceX)}   |   y = undefined`;
        }
      }
    }
  }

  renderEqList();
  requestAnimationFrame(draw);
}
