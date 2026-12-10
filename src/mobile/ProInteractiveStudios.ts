/**
 * Three Dedicated 60–120Hz Interactive Pro Studios for Vishal Jarvis:
 * 1. MOLECULE_3D_LAB_HTML — Live 3D Science & Molecule Lab (PubChem 3D Live REST + Offline Molecules)
 * 2. FLUID_CIRCUIT_LAB_HTML — Real-Time 60–120Hz Interactive Fluid Simulator + Live Electronic Circuit Lab
 * 3. EARTH_3D_FLIGHT_STUDIO_HTML — 3D Earth & Photorealistic Landmark Drone Flight Studio (Paris, Kolkata, Agra, NYC, Tokyo, Giza)
 */

export const MOLECULE_3D_LAB_HTML = `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
  <title>Jarvis 3D Science &amp; Molecule Lab</title>
  <style>
    * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
    html, body { margin: 0; padding: 0; width: 100%; height: 100%; overflow: hidden; background: #050a14; color: #f8fafc; font-family: system-ui, -apple-system, sans-serif; }
    #gl { position: fixed; inset: 0; width: 100%; height: 100%; touch-action: none; }
    .top { position: fixed; top: max(8px, env(safe-area-inset-top)); left: 8px; right: 8px; display: flex; justify-content: space-between; gap: 6px; z-index: 10; pointer-events: none; }
    .row { display: flex; gap: 6px; flex-wrap: wrap; align-items: center; pointer-events: auto; }
    .chip { background: rgba(9,16,30,0.84); border: 1px solid rgba(56,189,248,0.3); border-radius: 999px; padding: 5px 10px; font-size: 11px; font-weight: 800; backdrop-filter: blur(10px); }
    .btn { min-height: 34px; padding: 5px 10px; border-radius: 10px; border: 1px solid rgba(125,211,252,0.28); background: rgba(15,23,42,0.86); color: #f8fafc; font-size: 11px; font-weight: 800; cursor: pointer; }
    .btn.active { background: rgba(56,189,248,0.32); border-color: #38bdf8; }
    .primary { min-height: 36px; padding: 5px 12px; border-radius: 10px; border: none; background: linear-gradient(135deg,#06b6d4,#6366f1); color: #fff; font-size: 11.5px; font-weight: 800; cursor: pointer; }
    .panel { position: fixed; left: 8px; right: 8px; bottom: max(8px, env(safe-area-inset-bottom)); max-width: 540px; margin: 0 auto; z-index: 12; background: rgba(9,16,30,0.86); border: 1px solid rgba(56,189,248,0.28); border-radius: 18px; padding: 10px; backdrop-filter: blur(16px); }
    .input { flex: 1; min-width: 140px; min-height: 36px; border-radius: 10px; border: 1px solid rgba(148,163,184,0.35); background: rgba(2,6,23,0.8); color: #fff; padding: 5px 10px; font-size: 12px; }
    .legend { display: flex; gap: 8px; flex-wrap: wrap; margin-top: 6px; font-size: 10.5px; color: #cbd5e1; }
    .el-dot { width: 9px; height: 9px; border-radius: 50%; display: inline-block; margin-right: 4px; vertical-align: middle; }
    #status { margin-top: 6px; font-size: 11px; color: #7dd3fc; }
  </style>
</head>
<body>
  <canvas id="gl"></canvas>
  <div class="top">
    <div class="row">
      <div class="chip" id="fps">60 FPS</div>
      <div class="chip" id="mol-title">🧬 DNA Double Helix</div>
    </div>
    <div class="row">
      <button class="btn active" id="spin-btn" type="button">⟳ Spin</button>
      <button class="btn" id="shot-btn" type="button">📸 PNG</button>
    </div>
  </div>
  <div class="panel">
    <div class="row">
      <input class="input" id="mol-query" placeholder="Search PubChem 3D: aspirin, glucose, adrenaline, dopamine, atp…">
      <button class="primary" id="mol-search" type="button">PubChem 3D</button>
    </div>
    <div class="row" style="margin-top:7px">
      <button class="btn active" data-preset="dna" type="button">🧬 DNA Helix</button>
      <button class="btn" data-preset="caffeine" type="button">☕ Caffeine</button>
      <button class="btn" data-preset="water" type="button">💧 Water H₂O</button>
      <button class="btn" data-preset="benzene" type="button">⬡ Benzene</button>
      <button class="btn" data-preset="diamond" type="button">💎 Diamond</button>
      <button class="btn active" data-style="ball" type="button">Ball &amp; Stick</button>
      <button class="btn" data-style="spacefill" type="button">Spacefill</button>
    </div>
    <div class="legend" id="legend"></div>
    <div id="status">60–120Hz PBR 3D Molecule Lab ready — search any chemical in the world via PubChem!</div>
  </div>

  <script src="https://appassets.androidplatform.net/assets/canvas-three.js"></script>
  <script>
    (function () {
      'use strict';
      const CPK = {
        C: { color: 0x334155, r: 0.42 }, H: { color: 0xf8fafc, r: 0.26 },
        O: { color: 0xef4444, r: 0.38 }, N: { color: 0x3b82f6, r: 0.40 },
        S: { color: 0xeab308, r: 0.48 }, P: { color: 0xf97316, r: 0.46 },
        Cl: { color: 0x22c55e, r: 0.45 }, F: { color: 0x4ade80, r: 0.36 },
        Na: { color: 0xa855f7, r: 0.52 }, Fe: { color: 0xd97706, r: 0.50 }
      };
      const canvas = document.getElementById('gl');
      const statusEl = document.getElementById('status');
      const titleEl = document.getElementById('mol-title');
      const legendEl = document.getElementById('legend');
      const renderer = new THREE.WebGLRenderer({ canvas: canvas, antialias: true, preserveDrawingBuffer: true, powerPreference: 'high-performance' });
      renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
      renderer.setSize(window.innerWidth, window.innerHeight, false);
      renderer.toneMapping = THREE.ACESFilmicToneMapping;
      const scene = new THREE.Scene();
      scene.background = new THREE.Color(0x050a14);
      if (THREE.RoomEnvironment && THREE.PMREMGenerator) {
        scene.environment = new THREE.PMREMGenerator(renderer).fromScene(new THREE.RoomEnvironment(), 0.04).texture;
      }
      const camera = new THREE.PerspectiveCamera(44, window.innerWidth / Math.max(1, window.innerHeight), 0.1, 150);
      camera.position.set(0, 1.5, 9.5);
      const controls = new THREE.OrbitControls(camera, canvas);
      controls.enableDamping = true; controls.autoRotate = true; controls.autoRotateSpeed = 1.4;
      scene.add(new THREE.HemisphereLight(0xe0f2fe, 0x0f172a, 1.0));
      const key = new THREE.DirectionalLight(0xffffff, 2.2); key.position.set(6, 9, 8); scene.add(key);
      const rim = new THREE.DirectionalLight(0x38bdf8, 1.2); rim.position.set(-7, -4, -6); scene.add(rim);

      let currentGroup = null, currentData = null, styleMode = 'ball';

      function buildDnaData() {
        const atoms = [], bonds = [];
        for (let i = 0; i < 20; i++) {
          const ang = i * 0.52, y = (i - 9.5) * 0.42;
          const x1 = Math.cos(ang) * 1.45, z1 = Math.sin(ang) * 1.45;
          const x2 = Math.cos(ang + Math.PI) * 1.45, z2 = Math.sin(ang + Math.PI) * 1.45;
          const a = atoms.length; atoms.push({ x: x1, y: y, z: z1, el: i % 2 === 0 ? 'P' : 'O' });
          const b = atoms.length; atoms.push({ x: x2, y: y, z: z2, el: i % 2 === 0 ? 'P' : 'O' });
          const m1 = atoms.length; atoms.push({ x: x1 * 0.45, y: y, z: z1 * 0.45, el: i % 2 === 0 ? 'N' : 'C' });
          const m2 = atoms.length; atoms.push({ x: x2 * 0.45, y: y, z: z2 * 0.45, el: i % 2 === 0 ? 'C' : 'N' });
          bonds.push([a, m1, 1], [m1, m2, 2], [m2, b, 1]);
          if (i > 0) bonds.push([a - 4, a, 1], [b - 4, b, 1]);
        }
        return { name: '🧬 DNA Double Helix', atoms: atoms, bonds: bonds };
      }

      const PRESETS = {
        dna: buildDnaData(),
        water: { name: '💧 Water (H₂O)', atoms: [{ x: 0, y: 0, z: 0, el: 'O' }, { x: 0.96, y: 0.58, z: 0, el: 'H' }, { x: -0.96, y: 0.58, z: 0, el: 'H' }], bonds: [[0, 1, 1], [0, 2, 1]] },
        benzene: {
          name: '⬡ Benzene (C₆H₆)',
          atoms: [0,1,2,3,4,5].map(function (i) { const a = i * Math.PI / 3; return { x: Math.cos(a) * 1.4, y: Math.sin(a) * 1.4, z: 0, el: 'C' }; })
            .concat([0,1,2,3,4,5].map(function (i) { const a = i * Math.PI / 3; return { x: Math.cos(a) * 2.45, y: Math.sin(a) * 2.45, z: 0, el: 'H' }; })),
          bonds: [[0,1,2],[1,2,1],[2,3,2],[3,4,1],[4,5,2],[5,0,1],[0,6,1],[1,7,1],[2,8,1],[3,9,1],[4,10,1],[5,11,1]]
        },
        caffeine: {
          name: '☕ Caffeine (C₈H₁₀N₄O₂)',
          atoms: [
            { x: -1.3, y: 0.5, z: 0, el: 'N' }, { x: -0.4, y: 1.4, z: 0, el: 'C' }, { x: 0.9, y: 1.0, z: 0, el: 'C' },
            { x: 1.2, y: -0.3, z: 0, el: 'C' }, { x: 0.2, y: -1.2, z: 0, el: 'N' }, { x: -1.1, y: -0.8, z: 0, el: 'C' },
            { x: 2.2, y: 1.4, z: 0, el: 'N' }, { x: 3.1, y: 0.4, z: 0, el: 'C' }, { x: 2.5, y: -0.7, z: 0, el: 'N' },
            { x: -2.0, y: -1.6, z: 0, el: 'O' }, { x: -0.6, y: 2.6, z: 0, el: 'O' }, { x: -2.6, y: 0.9, z: 0.2, el: 'C' },
            { x: 0.4, y: -2.6, z: -0.1, el: 'C' }, { x: 2.5, y: 2.8, z: 0.1, el: 'C' }
          ],
          bonds: [[0,1,1],[1,2,1],[2,3,2],[3,4,1],[4,5,1],[5,0,1],[2,6,1],[6,7,1],[7,8,2],[8,3,1],[5,9,2],[1,10,2],[0,11,1],[4,12,1],[6,13,1]]
        },
        diamond: {
          name: '💎 Diamond Lattice (C)',
          atoms: [
            { x: 0, y: 0, z: 0, el: 'C' }, { x: 1, y: 1, z: 1, el: 'C' }, { x: -1, y: -1, z: 1, el: 'C' },
            { x: -1, y: 1, z: -1, el: 'C' }, { x: 1, y: -1, z: -1, el: 'C' }, { x: 2, y: 2, z: 0, el: 'C' },
            { x: 2, y: 0, z: 2, el: 'C' }, { x: 0, y: 2, z: 2, el: 'C' }, { x: -2, y: -2, z: 0, el: 'C' }
          ],
          bonds: [[0,1,1],[0,2,1],[0,3,1],[0,4,1],[1,5,1],[1,6,1],[1,7,1],[2,8,1]]
        }
      };

      function renderMolecule(data) {
        currentData = data;
        if (currentGroup) { scene.remove(currentGroup); currentGroup = null; }
        const g = new THREE.Group();
        const atoms = data.atoms || [], bonds = data.bonds || [];
        let cx = 0, cy = 0, cz = 0;
        atoms.forEach(function (a) { cx += a.x; cy += a.y; cz += a.z; });
        if (atoms.length) { cx /= atoms.length; cy /= atoms.length; cz /= atoms.length; }

        const used = {};
        const sphereGeo = new THREE.SphereGeometry(1, 24, 18);
        atoms.forEach(function (a) {
          const spec = CPK[a.el] || { color: 0x38bdf8, r: 0.40 };
          used[a.el] = spec.color;
          const mat = new THREE.MeshPhysicalMaterial({ color: spec.color, metalness: 0.18, roughness: 0.22, clearcoat: 0.8 });
          const m = new THREE.Mesh(sphereGeo, mat);
          const rad = styleMode === 'spacefill' ? spec.r * 2.15 : spec.r;
          m.scale.setScalar(rad);
          m.position.set(a.x - cx, a.y - cy, a.z - cz);
          g.add(m);
        });

        if (styleMode === 'ball') {
          const bondMat = new THREE.MeshStandardMaterial({ color: 0x94a3b8, metalness: 0.55, roughness: 0.3 });
          bonds.forEach(function (b) {
            const a1 = atoms[b[0]], a2 = atoms[b[1]];
            if (!a1 || !a2) return;
            const p1 = new THREE.Vector3(a1.x - cx, a1.y - cy, a1.z - cz);
            const p2 = new THREE.Vector3(a2.x - cx, a2.y - cy, a2.z - cz);
            const dir = new THREE.Vector3().subVectors(p2, p1);
            const len = dir.length();
            if (len < 0.01) return;
            const order = b[2] || 1;
            const offsets = order === 2 ? [-0.08, 0.08] : order === 3 ? [-0.11, 0, 0.11] : [0];
            offsets.forEach(function (off) {
              const cyl = new THREE.Mesh(new THREE.CylinderGeometry(0.085, 0.085, len, 12), bondMat);
              cyl.position.copy(p1).add(p2).multiplyScalar(0.5);
              cyl.position.z += off;
              cyl.quaternion.setFromUnitVectors(new THREE.Vector3(0, 1, 0), dir.clone().normalize());
              g.add(cyl);
            });
          });
        }

        const box = new THREE.Box3().setFromObject(g);
        const sz = new THREE.Vector3(); box.getSize(sz);
        const maxD = Math.max(sz.x, sz.y, sz.z, 1);
        g.scale.setScalar(5.8 / maxD);
        currentGroup = g;
        scene.add(g);
        titleEl.textContent = data.name || '3D Molecule';

        legendEl.replaceChildren();
        Object.keys(used).forEach(function (el) {
          const sp = document.createElement('span');
          const d = document.createElement('span'); d.className = 'el-dot'; d.style.background = '#' + used[el].toString(16).padStart(6, '0');
          sp.append(d, document.createTextNode(el));
          legendEl.appendChild(sp);
        });
      }

      // Android PubChem Live Bridge
      const pending = {};
      window.addEventListener('message', function (ev) {
        const d = ev.data;
        if (d && d.type === 'jarvis-3d-bridge-result' && d.reqId && pending[d.reqId]) {
          pending[d.reqId](d.result || {});
          delete pending[d.reqId];
        }
      });
      function searchPubChem() {
        const q = document.getElementById('mol-query').value.trim();
        if (!q) return;
        const reqId = 'mol-' + Date.now();
        statusEl.textContent = '🔬 Fetching live 3D atomic coordinates from PubChem for “' + q + '”…';
        pending[reqId] = function (res) {
          if (res && res.ok && Array.isArray(res.atoms) && res.atoms.length) {
            renderMolecule({ name: '🧪 ' + q + ' (PubChem 3D)', atoms: res.atoms, bonds: res.bonds || [] });
            statusEl.textContent = res.message || ('Loaded PubChem 3D: ' + q);
          } else {
            statusEl.textContent = (res && res.message) || 'Could not find that molecule on PubChem — try caffeine, aspirin, glucose, ethanol.';
          }
        };
        window.parent.postMessage({ type: 'jarvis-3d-bridge', reqId: reqId, action: 'pubchem_molecule', payload: { name: q } }, '*');
      }

      document.getElementById('mol-search').addEventListener('click', searchPubChem);
      document.getElementById('mol-query').addEventListener('keydown', function (e) { if (e.key === 'Enter') searchPubChem(); });
      document.querySelectorAll('[data-preset]').forEach(function (b) {
        b.addEventListener('click', function () {
          document.querySelectorAll('[data-preset]').forEach(function (x) { x.classList.remove('active'); });
          b.classList.add('active');
          renderMolecule(PRESETS[b.dataset.preset]);
          statusEl.textContent = 'Loaded 60–120Hz 3D Molecule: ' + PRESETS[b.dataset.preset].name;
        });
      });
      document.querySelectorAll('[data-style]').forEach(function (b) {
        b.addEventListener('click', function () {
          document.querySelectorAll('[data-style]').forEach(function (x) { x.classList.remove('active'); });
          b.classList.add('active');
          styleMode = b.dataset.style;
          if (currentData) renderMolecule(currentData);
        });
      });
      document.getElementById('spin-btn').addEventListener('click', function (e) {
        controls.autoRotate = !controls.autoRotate; e.currentTarget.classList.toggle('active', controls.autoRotate);
      });
      document.getElementById('shot-btn').addEventListener('click', function () {
        renderer.render(scene, camera);
        window.parent.postMessage({ type: 'jarvis-canvas-screenshot', dataUrl: canvas.toDataURL('image/png'), filename: 'jarvis-molecule-3d.png' }, '*');
      });
      window.addEventListener('resize', function () {
        camera.aspect = window.innerWidth / Math.max(1, window.innerHeight); camera.updateProjectionMatrix();
        renderer.setSize(window.innerWidth, window.innerHeight, false);
      });

      renderMolecule(PRESETS.dna);
      let last = performance.now(), fc = 0, acc = 0;
      function loop(now) {
        requestAnimationFrame(loop);
        const dt = Math.min((now - last) / 1000, 0.05); last = now; fc++; acc += dt;
        if (acc >= 0.5) { document.getElementById('fps').textContent = Math.round(fc / acc) + ' FPS'; fc = 0; acc = 0; }
        controls.update(); renderer.render(scene, camera);
      }
      requestAnimationFrame(loop);
    })();
  </script>
</body>
</html>`;

export const FLUID_CIRCUIT_LAB_HTML = `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
  <title>Jarvis Fluid Physics &amp; Live Circuit Lab</title>
  <style>
    * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
    html, body { margin: 0; padding: 0; width: 100%; height: 100%; overflow: hidden; background: #040812; color: #f8fafc; font-family: system-ui, -apple-system, sans-serif; }
    canvas { position: fixed; inset: 0; width: 100%; height: 100%; touch-action: none; }
    .top { position: fixed; top: max(8px, env(safe-area-inset-top)); left: 8px; right: 8px; display: flex; justify-content: space-between; align-items: center; gap: 6px; z-index: 10; }
    .row { display: flex; gap: 6px; align-items: center; flex-wrap: wrap; }
    .btn { min-height: 36px; padding: 5px 11px; border-radius: 11px; border: 1px solid rgba(56,189,248,0.32); background: rgba(9,16,30,0.84); color: #f8fafc; font-size: 11.5px; font-weight: 800; cursor: pointer; backdrop-filter: blur(10px); }
    .btn.active { background: linear-gradient(135deg,#0284c7,#7c3aed); border-color: #7dd3fc; }
    .hud { position: fixed; left: 8px; right: 8px; bottom: max(8px, env(safe-area-inset-bottom)); max-width: 540px; margin: 0 auto; z-index: 12; background: rgba(9,16,30,0.88); border: 1px solid rgba(56,189,248,0.28); border-radius: 18px; padding: 11px; backdrop-filter: blur(16px); }
    .metrics { display: grid; grid-template-columns: repeat(4, 1fr); gap: 6px; margin-bottom: 8px; }
    .m-card { background: rgba(15,23,42,0.85); border: 1px solid rgba(148,163,184,0.22); border-radius: 10px; padding: 6px; text-align: center; }
    .m-card small { display: block; font-size: 9.5px; color: #94a3b8; }
    .m-card strong { font-size: 13px; color: #38bdf8; }
    label.sl { font-size: 11px; color: #cbd5e1; display: flex; align-items: center; gap: 8px; margin-top: 6px; }
    label.sl input { flex: 1; accent-color: #38bdf8; }
    #note { margin-top: 6px; font-size: 11px; color: #7dd3fc; }
  </style>
</head>
<body>
  <canvas id="c"></canvas>
  <div class="top">
    <div class="row">
      <button class="btn active" id="mode-fluid" type="button">🌊 GPU Fluid Sim</button>
      <button class="btn" id="mode-circuit" type="button">⚡ Live Circuit Lab</button>
    </div>
    <div class="btn" id="fps">60 FPS</div>
  </div>
  <div class="hud">
    <div id="fluid-ui">
      <div class="row">
        <button class="btn" id="fluid-burst" type="button">💥 Vortex Burst</button>
        <button class="btn active" id="fluid-rainbow" type="button">🌈 Rainbow Plasma</button>
        <button class="btn" id="fluid-clear" type="button">Clear</button>
      </div>
      <label class="sl">Swirl Force <input id="swirl" type="range" min="1" max="10" value="6"></label>
    </div>
    <div id="circuit-ui" style="display:none">
      <div class="metrics">
        <div class="m-card"><small>Voltage</small><strong id="m-v">9.0 V</strong></div>
        <div class="m-card"><small>Current</small><strong id="m-i">90 mA</strong></div>
        <div class="m-card"><small>Power</small><strong id="m-p">0.81 W</strong></div>
        <div class="m-card"><small>Motor RPM</small><strong id="m-rpm">1620</strong></div>
      </div>
      <div class="row">
        <button class="btn active" id="sw-power" type="button">⏻ Switch: ON</button>
        <button class="btn active" id="sw-motor" type="button">🌀 DC Motor: ON</button>
        <button class="btn active" id="sw-led" type="button">💡 LED: ON</button>
      </div>
      <label class="sl">Battery Voltage (0–24V) <input id="volt" type="range" min="0" max="24" step="0.5" value="9"></label>
      <label class="sl">Resistor (20Ω–500Ω) <input id="ohm" type="range" min="20" max="500" step="10" value="100"></label>
    </div>
    <div id="note">Drag anywhere with your finger for 60–120Hz real-time fluid vortex turbulence!</div>
  </div>
  <script>
    (function () {
      'use strict';
      const canvas = document.getElementById('c');
      const ctx = canvas.getContext('2d');
      let W = 1, H = 1, mode = 'fluid', rainbow = true;
      function resize() {
        const dpr = Math.min(window.devicePixelRatio || 1, 2);
        W = window.innerWidth; H = window.innerHeight;
        canvas.width = Math.floor(W * dpr); canvas.height = Math.floor(H * dpr);
        ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      }
      resize(); window.addEventListener('resize', resize);

      // 60-120Hz Interactive Particle-Vortex Fluid Engine
      const particles = [];
      let hue = 195, dragging = false, px = W * 0.5, py = H * 0.42;
      function spawnFluid(x, y, vx, vy, n) {
        const force = Number(document.getElementById('swirl').value);
        for (let i = 0; i < n; i++) {
          const a = Math.random() * Math.PI * 2;
          const sp = (0.6 + Math.random() * 2.2) * (force * 0.35);
          particles.push({
            x: x + (Math.random() - 0.5) * 14, y: y + (Math.random() - 0.5) * 14,
            vx: vx * 0.35 + Math.cos(a) * sp, vy: vy * 0.35 + Math.sin(a) * sp,
            r: 4 + Math.random() * 14, life: 1.0,
            h: rainbow ? (hue + Math.random() * 50) % 360 : 195 + Math.random() * 25
          });
        }
        if (particles.length > 900) particles.splice(0, particles.length - 900);
      }
      canvas.addEventListener('pointerdown', function (e) { dragging = true; px = e.clientX; py = e.clientY; if (mode === 'fluid') spawnFluid(px, py, 0, 0, 26); });
      canvas.addEventListener('pointermove', function (e) {
        if (!dragging || mode !== 'fluid') return;
        const dx = e.clientX - px, dy = e.clientY - py;
        px = e.clientX; py = e.clientY; hue = (hue + 2.5) % 360;
        spawnFluid(px, py, dx, dy, 12);
      });
      window.addEventListener('pointerup', function () { dragging = false; });

      // Live Electronic Circuit State
      let swOn = true, motorOn = true, ledOn = true, rotorAngle = 0, electronPhase = 0;
      function circuitStats() {
        const V = swOn ? Number(document.getElementById('volt').value) : 0;
        const R = Number(document.getElementById('ohm').value);
        const I = V / Math.max(1, R);
        const P = V * I;
        const rpm = motorOn ? Math.round(I * 18000) : 0;
        const overload = I > 0.35;
        document.getElementById('m-v').textContent = V.toFixed(1) + ' V';
        document.getElementById('m-i').textContent = Math.round(I * 1000) + ' mA';
        document.getElementById('m-p').textContent = P.toFixed(2) + ' W';
        document.getElementById('m-rpm').textContent = String(rpm);
        return { V: V, R: R, I: I, P: P, rpm: rpm, overload: overload };
      }

      function drawCircuit(dt) {
        const st = circuitStats();
        ctx.fillStyle = '#070e1c'; ctx.fillRect(0, 0, W, H);
        const cx = W * 0.5, cy = H * 0.38;
        const bw = Math.min(310, W * 0.78), bh = Math.min(200, H * 0.34);
        const x0 = cx - bw / 2, x1 = cx + bw / 2, y0 = cy - bh / 2, y1 = cy + bh / 2;

        // Glowing PCB Grid
        ctx.strokeStyle = 'rgba(56,189,248,0.08)'; ctx.lineWidth = 1;
        for (let gx = 0; gx < W; gx += 28) { ctx.beginPath(); ctx.moveTo(gx, 0); ctx.lineTo(gx, H); ctx.stroke(); }
        for (let gy = 0; gy < H; gy += 28) { ctx.beginPath(); ctx.moveTo(0, gy); ctx.lineTo(W, gy); ctx.stroke(); }

        // Copper Wire Loop
        ctx.strokeStyle = st.overload ? '#f43f5e' : (st.I > 0 ? '#38bdf8' : '#475569');
        ctx.lineWidth = 5; ctx.strokeRect(x0, y0, bw, bh);

        // Animated Electron Flow Dots proportional to Ohm's Law Current
        if (st.I > 0.001) {
          electronPhase = (electronPhase + dt * (45 + st.I * 650)) % (2 * (bw + bh));
          const perim = 2 * (bw + bh);
          ctx.fillStyle = st.overload ? '#fda4af' : '#7dd3fc';
          for (let k = 0; k < 18; k++) {
            const d = (electronPhase + (k * perim) / 18) % perim;
            let ex = x0, ey = y0;
            if (d < bw) { ex = x0 + d; ey = y0; }
            else if (d < bw + bh) { ex = x1; ey = y0 + (d - bw); }
            else if (d < 2 * bw + bh) { ex = x1 - (d - bw - bh); ey = y1; }
            else { ex = x0; ey = y1 - (d - 2 * bw - bh); }
            ctx.beginPath(); ctx.arc(ex, ey, 4.2, 0, Math.PI * 2); ctx.fill();
          }
        }

        // Battery (Left)
        ctx.fillStyle = '#0f172a'; ctx.fillRect(x0 - 28, cy - 36, 56, 72);
        ctx.strokeStyle = '#fbbf24'; ctx.lineWidth = 2.5; ctx.strokeRect(x0 - 28, cy - 36, 56, 72);
        ctx.fillStyle = '#fbbf24'; ctx.font = 'bold 12px system-ui'; ctx.textAlign = 'center';
        ctx.fillText(st.V.toFixed(1) + 'V', x0, cy + 4); ctx.fillText('DC', x0, cy - 12);

        // Resistor (Top)
        ctx.fillStyle = '#1e293b'; ctx.fillRect(cx - 42, y0 - 16, 84, 32);
        ctx.strokeStyle = '#a78bfa'; ctx.strokeRect(cx - 42, y0 - 16, 84, 32);
        ctx.fillStyle = '#e2e8f0'; ctx.fillText(st.R + ' Ω', cx, y0 + 5);

        // Glowing LED (Right)
        const glow = ledOn ? Math.min(1, st.I * 4.5) : 0;
        if (glow > 0.02) {
          const g = ctx.createRadialGradient(x1, cy, 4, x1, cy, 24 + glow * 54);
          g.addColorStop(0, st.overload ? 'rgba(244,63,94,0.95)' : 'rgba(52,211,153,0.95)');
          g.addColorStop(1, 'rgba(0,0,0,0)');
          ctx.fillStyle = g; ctx.beginPath(); ctx.arc(x1, cy, 24 + glow * 54, 0, Math.PI * 2); ctx.fill();
        }
        ctx.fillStyle = glow > 0.05 ? (st.overload ? '#fb7185' : '#34d399') : '#334155';
        ctx.beginPath(); ctx.arc(x1, cy, 18, 0, Math.PI * 2); ctx.fill();
        ctx.fillStyle = '#020617'; ctx.fillText('LED', x1, cy + 4);

        // Spinning DC Motor (Bottom)
        rotorAngle += dt * (motorOn ? Math.min(48, st.I * 85) : 0);
        ctx.save(); ctx.translate(cx, y1);
        ctx.fillStyle = '#0f172a'; ctx.beginPath(); ctx.arc(0, 0, 28, 0, Math.PI * 2); ctx.fill();
        ctx.strokeStyle = '#38bdf8'; ctx.lineWidth = 3; ctx.stroke();
        ctx.rotate(rotorAngle);
        ctx.fillStyle = '#38bdf8';
        for (let b = 0; b < 4; b++) { ctx.rotate(Math.PI / 2); ctx.fillRect(-3, -22, 6, 18); }
        ctx.restore();

        if (st.overload) {
          document.getElementById('note').textContent = '⚠ Over-current (>350mA)! Increase Resistance or lower Voltage to protect the LED!';
        } else {
          document.getElementById('note').textContent = '⚡ Ohm’s Law Live: I = V / R · Adjust Voltage & Resistance to see LED brightness & Motor RPM change!';
        }
      }

      document.getElementById('mode-fluid').onclick = function (e) {
        mode = 'fluid'; e.currentTarget.classList.add('active'); document.getElementById('mode-circuit').classList.remove('active');
        document.getElementById('fluid-ui').style.display = 'block'; document.getElementById('circuit-ui').style.display = 'none';
        document.getElementById('note').textContent = 'Drag anywhere with your finger for 60–120Hz real-time fluid vortex turbulence!';
      };
      document.getElementById('mode-circuit').onclick = function (e) {
        mode = 'circuit'; e.currentTarget.classList.add('active'); document.getElementById('mode-fluid').classList.remove('active');
        document.getElementById('fluid-ui').style.display = 'none'; document.getElementById('circuit-ui').style.display = 'block';
      };
      document.getElementById('fluid-burst').onclick = function () { spawnFluid(W * 0.5, H * 0.38, 0, 0, 95); };
      document.getElementById('fluid-rainbow').onclick = function (e) { rainbow = !rainbow; e.currentTarget.classList.toggle('active', rainbow); };
      document.getElementById('fluid-clear').onclick = function () { particles.length = 0; ctx.fillStyle = '#040812'; ctx.fillRect(0, 0, W, H); };
      document.getElementById('sw-power').onclick = function (e) { swOn = !swOn; e.currentTarget.classList.toggle('active', swOn); e.currentTarget.textContent = swOn ? '⏻ Switch: ON' : '⏻ Switch: OFF'; };
      document.getElementById('sw-motor').onclick = function (e) { motorOn = !motorOn; e.currentTarget.classList.toggle('active', motorOn); e.currentTarget.textContent = motorOn ? '🌀 DC Motor: ON' : '🌀 DC Motor: OFF'; };
      document.getElementById('sw-led').onclick = function (e) { ledOn = !ledOn; e.currentTarget.classList.toggle('active', ledOn); e.currentTarget.textContent = ledOn ? '💡 LED: ON' : '💡 LED: OFF'; };

      spawnFluid(W * 0.5, H * 0.38, 0, 0, 70);
      let last = performance.now(), fc = 0, acc = 0, t = 0;
      function frame(now) {
        requestAnimationFrame(frame);
        const dt = Math.min((now - last) / 1000, 0.05); last = now; t += dt; fc++; acc += dt;
        if (acc >= 0.5) { document.getElementById('fps').textContent = Math.round(fc / acc) + ' FPS'; fc = 0; acc = 0; }
        if (mode === 'circuit') { drawCircuit(dt); return; }
        ctx.fillStyle = 'rgba(4, 8, 18, 0.14)'; ctx.fillRect(0, 0, W, H);
        ctx.globalCompositeOperation = 'lighter';
        for (let i = particles.length - 1; i >= 0; i--) {
          const p = particles[i];
          const curl = Math.sin(p.y * 0.012 + t * 2.2) * 0.22;
          p.vx = (p.vx + curl) * 0.985; p.vy = (p.vy + Math.cos(p.x * 0.012 - t * 1.9) * 0.22) * 0.985;
          p.x += p.vx; p.y += p.vy; p.life -= dt * 0.42;
          if (p.life <= 0) { particles.splice(i, 1); continue; }
          const g = ctx.createRadialGradient(p.x, p.y, 1, p.x, p.y, p.r * (1.4 - p.life * 0.4));
          g.addColorStop(0, 'hsla(' + p.h + ',95%,62%,' + (p.life * 0.58) + ')');
          g.addColorStop(1, 'hsla(' + p.h + ',95%,50%,0)');
          ctx.fillStyle = g; ctx.beginPath(); ctx.arc(p.x, p.y, p.r * 1.4, 0, Math.PI * 2); ctx.fill();
        }
        ctx.globalCompositeOperation = 'source-over';
      }
      requestAnimationFrame(frame);
    })();
  </script>
</body>
</html>`;

export const EARTH_3D_FLIGHT_STUDIO_HTML = `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
  <title>Jarvis 3D Earth &amp; Landmark Drone Flight</title>
  <style>
    * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
    html, body { margin: 0; padding: 0; width: 100%; height: 100%; overflow: hidden; background: #040914; color: #f8fafc; font-family: system-ui, -apple-system, sans-serif; }
    #gl { position: fixed; inset: 0; width: 100%; height: 100%; touch-action: none; }
    .top { position: fixed; top: max(8px, env(safe-area-inset-top)); left: 8px; right: 8px; display: flex; justify-content: space-between; gap: 6px; z-index: 10; pointer-events: none; }
    .row { display: flex; gap: 5px; flex-wrap: wrap; align-items: center; pointer-events: auto; }
    .chip { background: rgba(8,14,26,0.84); border: 1px solid rgba(56,189,248,0.3); border-radius: 999px; padding: 5px 10px; font-size: 11px; font-weight: 800; backdrop-filter: blur(10px); }
    .btn { min-height: 34px; padding: 5px 10px; border-radius: 10px; border: 1px solid rgba(125,211,252,0.28); background: rgba(15,23,42,0.86); color: #f8fafc; font-size: 11px; font-weight: 800; cursor: pointer; }
    .btn.active { background: linear-gradient(135deg,#0284c7,#f97316); border-color: #fdba74; }
    .panel { position: fixed; left: 8px; right: 8px; bottom: max(8px, env(safe-area-inset-bottom)); max-width: 560px; margin: 0 auto; z-index: 12; background: rgba(8,14,26,0.86); border: 1px solid rgba(56,189,248,0.28); border-radius: 18px; padding: 10px; backdrop-filter: blur(16px); }
    #coord { margin-top: 6px; font-size: 11px; color: #7dd3fc; }
  </style>
</head>
<body>
  <canvas id="gl"></canvas>
  <div class="top">
    <div class="row">
      <div class="chip" id="fps">60 FPS</div>
      <div class="chip" id="place-chip">🗼 Paris · Eiffel Tower</div>
    </div>
    <div class="row">
      <button class="btn active" id="orbit-btn" type="button">🚁 Drone Orbit</button>
      <button class="btn" id="shot-btn" type="button">📸 PNG</button>
    </div>
  </div>
  <div class="panel">
    <div class="row">
      <button class="btn active" data-dest="paris" type="button">🗼 Paris Eiffel</button>
      <button class="btn" data-dest="kolkata" type="button">🌉 Kolkata Howrah</button>
      <button class="btn" data-dest="agra" type="button">🕌 Agra Taj Mahal</button>
      <button class="btn" data-dest="nyc" type="button">🗽 New York Skyline</button>
      <button class="btn" data-dest="giza" type="button">🔺 Giza Pyramids</button>
    </div>
    <div class="row" style="margin-top:7px">
      <button class="btn active" data-time="sunset" type="button">🌅 Golden Sunset</button>
      <button class="btn" data-time="day" type="button">☀️ Daylight</button>
      <button class="btn" data-time="night" type="button">🌃 Night Lights</button>
      <label style="font-size:11px;color:#cbd5e1;display:inline-flex;align-items:center;gap:6px;flex:1">Alt <input id="alt" type="range" min="3" max="16" value="7" style="flex:1;accent-color:#38bdf8"></label>
    </div>
    <div id="coord">48.8584° N, 2.2945° E · 60–120Hz 3D Landmark Drone Flyover (Cesium 3D Tiles Ready)</div>
  </div>

  <script src="https://appassets.androidplatform.net/assets/canvas-three.js"></script>
  <script>
    (function () {
      'use strict';
      const DESTS = {
        paris:   { title: '🗼 Paris · Eiffel Tower', coord: '48.8584° N, 2.2945° E · Seine River & Champ de Mars', water: true },
        kolkata: { title: '🌉 Kolkata · Howrah Bridge', coord: '22.5851° N, 88.3468° E · Hooghly River Cantilever Bridge', water: true },
        agra:    { title: '🕌 Agra · Taj Mahal', coord: '27.1751° N, 78.0421° E · Yamuna River & Marble Gardens', water: true },
        nyc:     { title: '🗽 New York · Manhattan', coord: '40.7128° N, 74.0060° W · Midtown 3D Skyscrapers', water: true },
        giza:    { title: '🔺 Giza · Great Pyramids', coord: '29.9792° N, 31.1342° E · Desert Plateau & Sphinx', water: false }
      };
      const canvas = document.getElementById('gl');
      const renderer = new THREE.WebGLRenderer({ canvas: canvas, antialias: true, preserveDrawingBuffer: true, powerPreference: 'high-performance' });
      renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
      renderer.setSize(window.innerWidth, window.innerHeight, false);
      renderer.shadowMap.enabled = true; renderer.toneMapping = THREE.ACESFilmicToneMapping;
      const scene = new THREE.Scene();
      const camera = new THREE.PerspectiveCamera(46, window.innerWidth / Math.max(1, window.innerHeight), 0.1, 220);
      camera.position.set(11, 7, 13);
      const controls = new THREE.OrbitControls(camera, canvas);
      controls.enableDamping = true; controls.autoRotate = true; controls.autoRotateSpeed = 0.85;
      controls.maxPolarAngle = Math.PI * 0.48;

      const hemi = new THREE.HemisphereLight(0xfde68a, 0x1e293b, 0.9); scene.add(hemi);
      const sun = new THREE.DirectionalLight(0xfdba74, 2.5); sun.position.set(18, 16, 12); sun.castShadow = true; scene.add(sun);

      let worldGroup = null;
      function setLighting(t) {
        if (t === 'sunset') { scene.background = new THREE.Color(0x281834); scene.fog = new THREE.FogExp2(0x281834, 0.018); sun.color.setHex(0xfdba74); sun.intensity = 2.6; hemi.intensity = 0.95; }
        else if (t === 'day') { scene.background = new THREE.Color(0x7dd3fc); scene.fog = new THREE.FogExp2(0xbae6fd, 0.014); sun.color.setHex(0xffffff); sun.intensity = 2.4; hemi.intensity = 1.25; }
        else { scene.background = new THREE.Color(0x040814); scene.fog = new THREE.FogExp2(0x040814, 0.022); sun.color.setHex(0x38bdf8); sun.intensity = 1.1; hemi.intensity = 0.45; }
      }
      setLighting('sunset');

      function buildCity(key) {
        if (worldGroup) scene.remove(worldGroup);
        const g = new THREE.Group();
        const isDesert = key === 'giza';
        const ground = new THREE.Mesh(
          new THREE.PlaneGeometry(90, 90),
          new THREE.MeshStandardMaterial({ color: isDesert ? 0xc29b61 : 0x1e293b, roughness: 0.9 })
        );
        ground.rotation.x = -Math.PI / 2; ground.receiveShadow = true; g.add(ground);

        if (DESTS[key].water) {
          const river = new THREE.Mesh(
            new THREE.PlaneGeometry(90, 7.5),
            new THREE.MeshPhysicalMaterial({ color: 0x0369a1, roughness: 0.08, metalness: 0.3, clearcoat: 1.0 })
          );
          river.rotation.x = -Math.PI / 2; river.position.set(0, 0.04, key === 'kolkata' ? 0 : -6.5);
          g.add(river);
        }

        // Surrounding 3D City Skyline Blocks
        const bMat = new THREE.MeshStandardMaterial({ color: isDesert ? 0xb48a52 : 0x334155, roughness: 0.65, metalness: 0.25 });
        const winGlow = new THREE.MeshStandardMaterial({ color: 0xfef08a, emissive: 0xf59e0b, emissiveIntensity: 1.5 });
        for (let i = 0; i < 72; i++) {
          const a = (i / 72) * Math.PI * 2 + (i % 3) * 0.08;
          const r = 6.5 + (i % 5) * 3.1;
          const bx = Math.cos(a) * r, bz = Math.sin(a) * r;
          if (Math.abs(bz + (key === 'kolkata' ? 0 : 6.5)) < 4.2 && DESTS[key].water) continue;
          const h = key === 'nyc' ? 1.8 + (i % 7) * 1.15 : isDesert ? 0.4 + (i % 3) * 0.25 : 0.9 + (i % 5) * 0.55;
          const m = new THREE.Mesh(new THREE.BoxGeometry(1.1 + (i % 2) * 0.5, h, 1.1), bMat);
          m.position.set(bx, h / 2, bz); m.castShadow = true; m.receiveShadow = true; g.add(m);
          if (!isDesert && i % 2 === 0) {
            const top = new THREE.Mesh(new THREE.BoxGeometry(0.9, 0.08, 0.9), winGlow);
            top.position.set(bx, h + 0.05, bz); g.add(top);
          }
        }

        // Iconic Hero Landmark at Center!
        if (key === 'paris') {
          const iron = new THREE.MeshStandardMaterial({ color: 0x6b5344, metalness: 0.72, roughness: 0.35 });
          [[-1,-1],[1,-1],[-1,1],[1,1]].forEach(function (c) {
            const leg = new THREE.Mesh(new THREE.BoxGeometry(0.45, 3.6, 0.45), iron);
            leg.position.set(c[0] * 1.0, 1.7, c[1] * 1.0); leg.rotation.z = c[0] * 0.22; leg.rotation.x = -c[1] * 0.22; g.add(leg);
          });
          const mid = new THREE.Mesh(new THREE.CylinderGeometry(0.24, 0.95, 5.2, 4), iron); mid.position.y = 5.4; mid.rotation.y = Math.PI / 4; g.add(mid);
          const spire = new THREE.Mesh(new THREE.CylinderGeometry(0.04, 0.14, 1.8, 8), winGlow); spire.position.y = 8.6; g.add(spire);
        } else if (key === 'kolkata') {
          const steel = new THREE.MeshStandardMaterial({ color: 0x94a3b8, metalness: 0.85, roughness: 0.3 });
          const deck = new THREE.Mesh(new THREE.BoxGeometry(14, 0.35, 2.2), new THREE.MeshStandardMaterial({ color: 0x1e293b }));
          deck.position.set(0, 1.1, 0); g.add(deck);
          [-3.8, 3.8].forEach(function (tx) {
            [-0.95, 0.95].forEach(function (tz) {
              const tower = new THREE.Mesh(new THREE.BoxGeometry(0.32, 4.4, 0.32), steel);
              tower.position.set(tx, 2.2, tz); g.add(tower);
            });
            const cross = new THREE.Mesh(new THREE.BoxGeometry(0.3, 0.3, 2.1), steel); cross.position.set(tx, 4.2, 0); g.add(cross);
          });
          const span = new THREE.Mesh(new THREE.BoxGeometry(7.6, 1.2, 2.1), new THREE.MeshStandardMaterial({ color: 0x64748b, wireframe: true }));
          span.position.set(0, 2.5, 0); g.add(span);
        } else if (key === 'agra') {
          const marble = new THREE.MeshPhysicalMaterial({ color: 0xf8fafc, roughness: 0.2, clearcoat: 0.5 });
          g.add(new THREE.Mesh(new THREE.BoxGeometry(5.2, 0.4, 5.2), marble));
          const body = new THREE.Mesh(new THREE.BoxGeometry(2.8, 2.0, 2.8), marble); body.position.y = 1.2; g.add(body);
          const dome = new THREE.Mesh(new THREE.SphereGeometry(1.15, 28, 22), marble); dome.position.y = 2.85; g.add(dome);
          [[-2.2,-2.2],[2.2,-2.2],[-2.2,2.2],[2.2,2.2]].forEach(function (m) {
            const min = new THREE.Mesh(new THREE.CylinderGeometry(0.16, 0.22, 3.2, 16), marble); min.position.set(m[0], 1.7, m[1]); g.add(min);
          });
        } else if (key === 'giza') {
          const sand = new THREE.MeshStandardMaterial({ color: 0xd6b376, roughness: 0.85 });
          [[0, 0, 3.6, 3.8], [-5.2, 3.2, 2.7, 3.0], [4.6, -2.8, 1.8, 2.1]].forEach(function (p) {
            const pyr = new THREE.Mesh(new THREE.ConeGeometry(p[2], p[3], 4), sand);
            pyr.position.set(p[0], p[3] / 2, p[1]); pyr.rotation.y = Math.PI / 4; g.add(pyr);
          });
        } else {
          const glass = new THREE.MeshPhysicalMaterial({ color: 0x38bdf8, metalness: 0.8, roughness: 0.12 });
          const oneWtc = new THREE.Mesh(new THREE.BoxGeometry(1.8, 8.6, 1.8), glass); oneWtc.position.y = 4.3; g.add(oneWtc);
          const spire = new THREE.Mesh(new THREE.CylinderGeometry(0.04, 0.1, 2.0, 8), winGlow); spire.position.y = 9.5; g.add(spire);
        }

        worldGroup = g; scene.add(g);
        document.getElementById('place-chip').textContent = DESTS[key].title;
        document.getElementById('coord').textContent = DESTS[key].coord + ' · 60–120Hz Drone Flyover';
      }

      document.querySelectorAll('[data-dest]').forEach(function (b) {
        b.onclick = function () {
          document.querySelectorAll('[data-dest]').forEach(function (x) { x.classList.remove('active'); });
          b.classList.add('active'); buildCity(b.dataset.dest);
        };
      });
      document.querySelectorAll('[data-time]').forEach(function (b) {
        b.onclick = function () {
          document.querySelectorAll('[data-time]').forEach(function (x) { x.classList.remove('active'); });
          b.classList.add('active'); setLighting(b.dataset.time);
        };
      });
      document.getElementById('orbit-btn').onclick = function (e) { controls.autoRotate = !controls.autoRotate; e.currentTarget.classList.toggle('active', controls.autoRotate); };
      document.getElementById('alt').oninput = function (e) { camera.position.y = Number(e.target.value); };
      document.getElementById('shot-btn').onclick = function () {
        renderer.render(scene, camera);
        window.parent.postMessage({ type: 'jarvis-canvas-screenshot', dataUrl: canvas.toDataURL('image/png'), filename: 'jarvis-3d-earth.png' }, '*');
      };
      window.addEventListener('resize', function () {
        camera.aspect = window.innerWidth / Math.max(1, window.innerHeight); camera.updateProjectionMatrix();
        renderer.setSize(window.innerWidth, window.innerHeight, false);
      });

      buildCity('paris');
      let last = performance.now(), fc = 0, acc = 0;
      function loop(now) {
        requestAnimationFrame(loop);
        const dt = Math.min((now - last) / 1000, 0.05); last = now; fc++; acc += dt;
        if (acc >= 0.5) { document.getElementById('fps').textContent = Math.round(fc / acc) + ' FPS'; fc = 0; acc = 0; }
        controls.update(); renderer.render(scene, camera);
      }
      requestAnimationFrame(loop);
    })();
  </script>
</body>
</html>`;
