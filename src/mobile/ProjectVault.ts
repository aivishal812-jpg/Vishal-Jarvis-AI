/**
 * On-device Saved Studio Projects Vault with automatic version history (v1, v2, v3...).
 * Stores generated websites, 2D/3D games, code snippets, and math graphs in localStorage
 * so users can re-open, compare/revert versions, edit manually, or iterate with AI offline.
 */

export interface ProjectVersion {
  id: string;
  label: string;
  content: string;
  at: number;
}

export interface StudioProject {
  id: string;
  title: string;
  kind: 'html' | 'code' | 'graph' | 'diagram' | 'math' | 'python';
  language: string;
  updatedAt: number;
  versions: ProjectVersion[];
}

const STORAGE_KEY = 'vishal.jarvis.studio.projects.v1';
// Raised for bigger projects; IndexedDB mirror (below) removes the
// localStorage quota ceiling as the long-term store.
const MAX_PROJECTS = 60;
const MAX_VERSIONS_PER_PROJECT = 20;

/**
 * IndexedDB write-through mirror + migration.
 * localStorage stays the synchronous source of truth for the existing API;
 * every save is mirrored to IndexedDB, and on startup any projects found
 * only in IndexedDB (e.g. after localStorage quota eviction) are restored.
 * Existing projects are never lost by the migration.
 */
const IDB_NAME = 'vishal-jarvis-studio';
const IDB_STORE = 'projects';

function idbOpen(): Promise<IDBDatabase | null> {
  return new Promise(resolve => {
    try {
      if (typeof indexedDB === 'undefined') return resolve(null);
      const req = indexedDB.open(IDB_NAME, 1);
      req.onupgradeneeded = () => {
        if (!req.result.objectStoreNames.contains(IDB_STORE)) {
          req.result.createObjectStore(IDB_STORE, { keyPath: 'id' });
        }
      };
      req.onsuccess = () => resolve(req.result);
      req.onerror = () => resolve(null);
    } catch {
      resolve(null);
    }
  });
}

function idbMirror(list: StudioProject[]) {
  void idbOpen().then(db => {
    if (!db) return;
    try {
      const tx = db.transaction(IDB_STORE, 'readwrite');
      const store = tx.objectStore(IDB_STORE);
      store.clear();
      for (const p of list) store.put(p);
      tx.oncomplete = () => db.close();
      tx.onerror = () => db.close();
    } catch {
      db.close();
    }
  });
}

let idbRestoreStarted = false;
function idbRestoreOnce() {
  if (idbRestoreStarted) return;
  idbRestoreStarted = true;
  void idbOpen().then(db => {
    if (!db) return;
    try {
      const tx = db.transaction(IDB_STORE, 'readonly');
      const req = tx.objectStore(IDB_STORE).getAll();
      req.onsuccess = () => {
        db.close();
        const fromIdb = (req.result as StudioProject[]).filter(
          p => !!p && typeof p.id === 'string' && Array.isArray(p.versions) && p.versions.length > 0,
        );
        if (!fromIdb.length) return;
        const current = loadRaw();
        const known = new Set(current.map(p => p.id));
        const missing = fromIdb.filter(p => !known.has(p.id));
        if (missing.length) {
          const merged = [...current, ...missing].sort((a, b) => b.updatedAt - a.updatedAt);
          try { localStorage.setItem(STORAGE_KEY, JSON.stringify(merged.slice(0, MAX_PROJECTS))); } catch { /* quota: IDB still holds them */ }
        }
      };
      req.onerror = () => db.close();
    } catch {
      db.close();
    }
  });
}

function loadRaw(): StudioProject[] {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    if (!Array.isArray(parsed)) return [];
    return parsed.filter(
      (p): p is StudioProject =>
        !!p && typeof p.id === 'string' && typeof p.title === 'string' && Array.isArray(p.versions) && p.versions.length > 0
    );
  } catch {
    return [];
  }
}

function saveRaw(list: StudioProject[]) {
  const trimmed = list.slice(0, MAX_PROJECTS);
  idbMirror(trimmed);
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(trimmed));
  } catch {
    const smaller = trimmed.slice(0, Math.max(4, Math.floor(trimmed.length / 2)));
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(smaller));
    } catch { /* IndexedDB mirror still holds the full list */ }
  }
}

idbRestoreOnce();

function normTitleKey(title: string, kind: string): string {
  return `${kind}::${title.trim().toLowerCase().replace(/\s+/g, ' ')}`;
}

export const ProjectVault = {
  list(): StudioProject[] {
    return loadRaw().sort((a, b) => b.updatedAt - a.updatedAt);
  },

  count(): number {
    return loadRaw().length;
  },

  get(id: string): StudioProject | null {
    return loadRaw().find(p => p.id === id) ?? null;
  },

  recordVersion(params: {
    projectId?: string;
    title: string;
    kind: StudioProject['kind'];
    language?: string;
    content: string;
    note?: string;
  }): { project: StudioProject; versionIndex: number } {
    const title = (params.title || 'Untitled Project').trim();
    const content = params.content;
    const now = Date.now();
    const list = loadRaw();

    let project = params.projectId
      ? list.find(p => p.id === params.projectId)
      : list.find(p => normTitleKey(p.title, p.kind) === normTitleKey(title, params.kind));

    if (!project) {
      project = {
        id: `proj-${now.toString(36)}-${Math.random().toString(36).slice(2, 6)}`,
        title,
        kind: params.kind,
        language: params.language || (params.kind === 'html' ? 'html' : params.kind),
        updatedAt: now,
        versions: [
          {
            id: `v1-${now.toString(36)}`,
            label: params.note ? `v1 · ${params.note}` : 'v1',
            content,
            at: now,
          },
        ],
      };
      list.unshift(project);
      saveRaw(list);
      return { project, versionIndex: 0 };
    }

    project.title = title;
    project.updatedAt = now;
    const lastIdx = project.versions.length - 1;
    if (lastIdx >= 0 && project.versions[lastIdx].content === content) {
      const reordered = [project, ...list.filter(p => p.id !== project!.id)];
      saveRaw(reordered);
      return { project, versionIndex: lastIdx };
    }

    const nextNum = project.versions.length + 1;
    project.versions.push({
      id: `v${nextNum}-${now.toString(36)}`,
      label: params.note ? `v${nextNum} · ${params.note}` : `v${nextNum}`,
      content,
      at: now,
    });
    if (project.versions.length > MAX_VERSIONS_PER_PROJECT) {
      project.versions = project.versions.slice(-MAX_VERSIONS_PER_PROJECT);
    }
    const reordered = [project, ...list.filter(p => p.id !== project!.id)];
    saveRaw(reordered);
    return { project, versionIndex: project.versions.length - 1 };
  },

  remove(id: string) {
    const list = loadRaw().filter(p => p.id !== id);
    saveRaw(list);
  },

  clear() {
    try { localStorage.removeItem(STORAGE_KEY); } catch { /* ignore */ }
  },
};

export const OFFLINE_HTML_STARTER = `<!doctype html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <title>Jarvis Web Sandbox</title>
  <style>
    * { box-sizing: border-box; margin: 0; padding: 0; }
    body {
      min-height: 100vh; display: grid; place-items: center; padding: 24px;
      background: radial-gradient(circle at top, #152544, #070b14 70%);
      color: #f0f6ff; font-family: system-ui, -apple-system, sans-serif;
    }
    .card {
      width: min(100%, 380px); padding: 24px; border-radius: 22px;
      background: rgba(255,255,255,0.06); border: 1px solid rgba(147,197,253,0.28);
      box-shadow: 0 20px 50px rgba(0,0,0,0.45); text-align: center;
    }
    h1 { font-size: 22px; margin-bottom: 8px; }
    p { font-size: 13.5px; color: #9eb4d6; margin-bottom: 18px; line-height: 1.5; }
    .count { font-size: 46px; font-weight: 800; color: #60a5fa; margin: 10px 0 18px; }
    .row { display: flex; gap: 10px; justify-content: center; }
    button {
      padding: 11px 20px; border-radius: 999px; border: 0; font-weight: 650; font-size: 14px;
      background: #3b8bff; color: #fff; cursor: pointer;
    }
    button.ghost { background: rgba(255,255,255,0.1); color: #e2ecff; }
  </style>
</head>
<body>
  <div class="card">
    <h1>Jarvis Code Sandbox</h1>
    <p>Switch to <strong>Code Editor</strong> to edit HTML, CSS, or JavaScript live and tap <strong>Run</strong>.</p>
    <div id="num" class="count">0</div>
    <div class="row">
      <button class="ghost" onclick="step(-1)">− 1</button>
      <button onclick="step(1)">+ 1</button>
    </div>
  </div>
  <script>
    let n = 0;
    function step(d) {
      n += d;
      document.getElementById('num').textContent = n;
      console.log('Counter updated:', n);
    }
  </script>
</body>
</html>`;

export const OFFLINE_3D_STARTER = `<!doctype html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <title>Rapier 3D Physics Sandbox</title>
  <style>
    html, body { margin: 0; height: 100%; overflow: hidden; background: #050814; font-family: system-ui, sans-serif; }
    #hud {
      position: fixed; top: 10px; left: 10px; right: 10px; display: flex; gap: 8px; flex-wrap: wrap;
      align-items: center; justify-content: space-between; pointer-events: none; z-index: 10;
    }
    .pill {
      pointer-events: auto; padding: 7px 12px; border-radius: 999px;
      background: rgba(8,14,28,0.8); border: 1px solid rgba(96,165,250,0.42);
      color: #dbeafe; font: 600 12px system-ui, sans-serif;
    }
    button.pill { background: #2563eb; border-color: #60a5fa; color: #fff; cursor: pointer; }
  </style>
  <script src="https://appassets.androidplatform.net/assets/canvas-three.js"></script>
  <script src="https://appassets.androidplatform.net/assets/canvas-rapier.js"></script>
</head>
<body>
  <div id="hud">
    <span class="pill" id="stat">Rapier 3D WASM · Loading…</span>
    <div style="display:flex;gap:6px">
      <button class="pill" id="dropBtn">+ Drop Shape</button>
      <button class="pill" id="resetBtn">Reset</button>
    </div>
  </div>
  <script>
    (async function() {
      await window.RAPIER.init();
      const RAPIER = window.RAPIER;
      const world = new RAPIER.World({ x: 0, y: -9.81, z: 0 });

      const scene = new THREE.Scene();
      scene.fog = new THREE.FogExp2(0x050814, 0.045);
      const camera = new THREE.PerspectiveCamera(58, innerWidth / innerHeight, 0.1, 120);
      camera.position.set(6, 5.5, 9);
      const renderer = new THREE.WebGLRenderer({ antialias: true });
      renderer.setSize(innerWidth, innerHeight);
      renderer.setPixelRatio(Math.min(2, devicePixelRatio || 1));
      document.body.appendChild(renderer.domElement);

      const controls = new THREE.OrbitControls(camera, renderer.domElement);
      controls.enableDamping = true;
      controls.target.set(0, 1.2, 0);

      scene.add(new THREE.HemisphereLight(0x93c5fd, 0x0f172a, 1.2));
      const dir = new THREE.DirectionalLight(0xffffff, 1.5);
      dir.position.set(6, 12, 8);
      scene.add(dir);

      const floorMesh = new THREE.Mesh(
        new THREE.BoxGeometry(14, 0.4, 14),
        new THREE.MeshStandardMaterial({ color: 0x111a2e, roughness: 0.7, metalness: 0.2 })
      );
      floorMesh.position.y = -0.2;
      scene.add(floorMesh);
      scene.add(new THREE.GridHelper(14, 14, 0x3b8bff, 0x1e293b));
      world.createCollider(RAPIER.ColliderDesc.cuboid(7, 0.2, 7).setTranslation(0, -0.2, 0));

      const palette = [0x38bdf8, 0x818cf8, 0xf472b6, 0x34d399, 0xfbbf24, 0xfb7185];
      const bodies = [];

      function spawnShape(x, y, z, isSphere) {
        const color = palette[bodies.length % palette.length];
        const mat = new THREE.MeshStandardMaterial({ color, metalness: 0.35, roughness: 0.28 });
        let mesh, colliderDesc;
        if (isSphere) {
          mesh = new THREE.Mesh(new THREE.SphereGeometry(0.5, 24, 24), mat);
          colliderDesc = RAPIER.ColliderDesc.ball(0.5).setRestitution(0.68).setFriction(0.35);
        } else {
          mesh = new THREE.Mesh(new THREE.BoxGeometry(0.95, 0.95, 0.95), mat);
          colliderDesc = RAPIER.ColliderDesc.cuboid(0.475, 0.475, 0.475).setRestitution(0.42).setFriction(0.5);
        }
        scene.add(mesh);
        const body = world.createRigidBody(RAPIER.RigidBodyDesc.dynamic().setTranslation(x, y, z));
        world.createCollider(colliderDesc, body);
        bodies.push({ mesh, body });
        document.getElementById('stat').textContent = 'Rapier 3D · ' + bodies.length + ' bodies · Drag to orbit';
      }

      function seedTower() {
        for (let i = 0; i < 6; i++) {
          spawnShape((Math.random() - 0.5) * 1.4, 1.5 + i * 1.2, (Math.random() - 0.5) * 1.4, i % 2 === 1);
        }
      }
      seedTower();

      document.getElementById('dropBtn').onclick = () => {
        spawnShape((Math.random() - 0.5) * 3, 6.5, (Math.random() - 0.5) * 3, Math.random() > 0.5);
      };
      document.getElementById('resetBtn').onclick = () => {
        while (bodies.length) {
          const item = bodies.pop();
          scene.remove(item.mesh);
          world.removeRigidBody(item.body);
        }
        seedTower();
      };
      addEventListener('resize', () => {
        camera.aspect = innerWidth / innerHeight;
        camera.updateProjectionMatrix();
        renderer.setSize(innerWidth, innerHeight);
      });

      function loop() {
        world.step();
        for (const item of bodies) {
          const t = item.body.translation();
          const r = item.body.rotation();
          item.mesh.position.set(t.x, t.y, t.z);
          item.mesh.quaternion.set(r.x, r.y, r.z, r.w);
        }
        controls.update();
        renderer.render(scene, camera);
        requestAnimationFrame(loop);
      }
      requestAnimationFrame(loop);
      console.log('Rapier3D WASM + Three.js OrbitControls ready.');
    })();
  </script>
</body>
</html>`;

export const OFFLINE_TONE_SYNTH_STARTER = `<!doctype html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <title>Tone.js Beat & Synth Studio</title>
  <style>
    * { box-sizing: border-box; margin: 0; padding: 0; }
    body {
      min-height: 100vh; padding: 14px; background: radial-gradient(circle at top, #172544, #070b14 75%);
      color: #eef5ff; font-family: system-ui, -apple-system, sans-serif; display: flex; flex-direction: column; gap: 12px;
    }
    .bar { display: flex; align-items: center; justify-content: space-between; gap: 8px; flex-wrap: wrap; }
    h1 { font-size: 17px; }
    .btn {
      padding: 9px 15px; border-radius: 999px; border: 1px solid rgba(147,197,253,0.35);
      background: rgba(255,255,255,0.08); color: #fff; font-weight: 700; font-size: 13px; cursor: pointer;
    }
    .btn.primary { background: #3b8bff; border-color: #60a5fa; }
    .grid { display: grid; grid-template-columns: 52px repeat(8, 1fr); gap: 6px; align-items: center; }
    .row-lbl { font-size: 11px; font-weight: 700; color: #93c5fd; }
    .step {
      height: 36px; border-radius: 10px; border: 1px solid rgba(255,255,255,0.14);
      background: rgba(255,255,255,0.06); cursor: pointer;
    }
    .step.on { background: #3b8bff; border-color: #93c5fd; box-shadow: 0 0 12px rgba(59,139,255,0.5); }
    .step.now { outline: 2px solid #34d399; }
    .keys { display: grid; grid-template-columns: repeat(8, 1fr); gap: 6px; margin-top: 6px; }
    .key {
      height: 76px; border-radius: 12px; border: 1px solid rgba(147,197,253,0.32);
      background: linear-gradient(180deg, rgba(255,255,255,0.14), rgba(59,139,255,0.12));
      color: #fff; font-weight: 700; font-size: 12px; display: flex; align-items: flex-end; justify-content: center; padding-bottom: 8px;
    }
    .key:active { background: #3b8bff; transform: translateY(2px); }
    .sub { font-size: 12px; color: #94a3b8; }
  </style>
  <script src="https://appassets.androidplatform.net/assets/canvas-tone.js"></script>
</head>
<body>
  <div class="bar">
    <h1>🎵 Tone.js Synth & Beat Studio</h1>
    <div style="display:flex;gap:8px;align-items:center">
      <span class="sub" id="bpmLbl">108 BPM</span>
      <input id="bpm" type="range" min="70" max="150" value="108" style="width:90px">
      <button id="playBtn" class="btn primary">▶ Play Beat</button>
    </div>
  </div>
  <div id="seq" class="grid"></div>
  <div class="sub">PolySynth Keyboard (tap notes to play live):</div>
  <div id="keys" class="keys"></div>
  <script>
    const kick = new Tone.MembraneSynth().toDestination();
    const hat = new Tone.MetalSynth({ envelope: { decay: 0.08, release: 0.02 } }).toDestination();
    hat.volume.value = -14;
    const bass = new Tone.MonoSynth({ oscillator: { type: 'triangle' } }).toDestination();
    bass.volume.value = -6;
    const poly = new Tone.PolySynth(Tone.Synth).toDestination();
    poly.volume.value = -6;

    const pattern = [
      [1,0,0,0,1,0,0,0],
      [0,0,1,0,0,0,1,1],
      [1,0,0,1,0,0,1,0]
    ];
    const names = ['Kick', 'Hat', 'Bass'];
    const bassNotes = ['C2','C2','G1','A1','F1','F1','G1','C2'];
    const seqEl = document.getElementById('seq');
    const cells = [];

    names.forEach((nm, r) => {
      const lbl = document.createElement('div');
      lbl.className = 'row-lbl';
      lbl.textContent = nm;
      seqEl.appendChild(lbl);
      cells[r] = [];
      for (let c = 0; c < 8; c++) {
        const b = document.createElement('button');
        b.className = 'step' + (pattern[r][c] ? ' on' : '');
        b.onclick = () => {
          pattern[r][c] = pattern[r][c] ? 0 : 1;
          b.classList.toggle('on', !!pattern[r][c]);
        };
        seqEl.appendChild(b);
        cells[r][c] = b;
      }
    });

    const notes = ['C4','D4','E4','F4','G4','A4','B4','C5'];
    const keysEl = document.getElementById('keys');
    notes.forEach(note => {
      const k = document.createElement('button');
      k.className = 'key';
      k.textContent = note;
      k.onpointerdown = async () => {
        await Tone.start();
        poly.triggerAttackRelease(note, '8n');
      };
      keysEl.appendChild(k);
    });

    let step = 0, playing = false;
    Tone.Transport.bpm.value = 108;
    const loop = new Tone.Loop(time => {
      const s = step % 8;
      if (pattern[0][s]) kick.triggerAttackRelease('C1', '8n', time);
      if (pattern[1][s]) hat.triggerAttackRelease('C6', '32n', time);
      if (pattern[2][s]) bass.triggerAttackRelease(bassNotes[s], '8n', time);
      Tone.Draw.schedule(() => {
        cells.forEach(row => row.forEach((btn, idx) => btn.classList.toggle('now', idx === s)));
      }, time);
      step++;
    }, '8n').start(0);

    document.getElementById('bpm').oninput = e => {
      const v = Number(e.target.value);
      Tone.Transport.bpm.value = v;
      document.getElementById('bpmLbl').textContent = v + ' BPM';
    };
    document.getElementById('playBtn').onclick = async () => {
      await Tone.start();
      playing = !playing;
      if (playing) {
        step = 0;
        Tone.Transport.start();
        document.getElementById('playBtn').textContent = '⏹ Stop Beat';
      } else {
        Tone.Transport.stop();
        cells.forEach(row => row.forEach(btn => btn.classList.remove('now')));
        document.getElementById('playBtn').textContent = '▶ Play Beat';
      }
    };
    console.log('Tone.js offline synthesizer ready.');
  </script>
</body>
</html>`;

export const OFFLINE_MERMAID_STARTER = `flowchart TD
  U[Voice / Text Command] --> J{Vishal Jarvis Brain}
  J -->|3D Physics| R[Three.js + Rapier3D WASM]
  J -->|Music| T[Tone.js Synthesizer]
  J -->|Code & Data| P[Pyodide Python 3]
  J -->|Visuals| M[Mermaid.js + KaTeX Math]
  J -->|Navigation| G[MapLibre Native 3D Map]
  J -->|External Tools| X[MCP Kotlin SDK Client]`;

export const OFFLINE_KATEX_STARTER = `Quadratic Formula:
$$x = \\frac{-b \\pm \\sqrt{b^2 - 4ac}}{2a}$$

Euler's Identity:
$$e^{i\\pi} + 1 = 0$$

Gaussian Integral:
$$\\int_{-\\infty}^{\\infty} e^{-x^2}\\,dx = \\sqrt{\\pi}$$

Matrix Determinant (for $A = \\begin{pmatrix} a & b \\\\ c & d \\end{pmatrix}$):
$$\\det(A) = ad - bc$$`;

export const OFFLINE_PYTHON_STARTER = `import math, statistics

def primes_up_to(n):
    sieve = [True] * (n + 1)
    for p in range(2, int(math.isqrt(n)) + 1):
        if sieve[p]:
            for m in range(p * p, n + 1, p):
                sieve[m] = False
    return [i for i in range(2, n + 1) if sieve[i]]

primes = primes_up_to(100)
print(f"Primes <= 100 ({len(primes)} total):")
print(primes)
print(f"Mean: {statistics.mean(primes):.2f}, Median: {statistics.median(primes)}")

fib = [0, 1]
for _ in range(10):
    fib.append(fib[-1] + fib[-2])
print("Fibonacci:", fib)
`;
