/**
 * Ultimate 60–120Hz Photorealistic 3D, Articulated Car Showroom, Multi-Provider AI Text-to-3D,
 * Sketchfab Live Search, Poly Haven HDRI Scenery, Babylon.js WebGPU/WebGL2, Google <model-viewer> +
 * Real-World Camera AR Vision, Gaussian Splatting, Exploded X-Ray, and 60 FPS 360° Video Studio.
 */
export const REAL_3D_PBR_GLB_STUDIO_HTML = `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
  <title>Jarvis Ultra 60-120Hz 3D &amp; AR Studio</title>
  <style>
    :root {
      --bg: #070c18;
      --panel: rgba(9, 16, 30, 0.84);
      --border: rgba(125, 211, 252, 0.28);
      --accent: #38bdf8;
      --accent2: #f97316;
      --ok: #34d399;
      --danger: #f43f5e;
      --text: #f8fafc;
      --muted: #94a3b8;
    }
    * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
    html, body {
      margin: 0; padding: 0; width: 100%; height: 100%; overflow: hidden;
      background: var(--bg); color: var(--text);
      font-family: system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif;
    }
    #ar-video {
      position: fixed; inset: 0; width: 100%; height: 100%; object-fit: cover;
      display: none; z-index: 0; background: #000;
    }
    #gl { position: fixed; inset: 0; width: 100%; height: 100%; display: block; touch-action: none; z-index: 1; }
    #alt-engine-layer {
      position: fixed; inset: 0; width: 100%; height: 100%; z-index: 2; display: none; background: #070c18;
    }
    #alt-engine-layer iframe, #alt-engine-layer canvas, #alt-engine-layer model-viewer {
      width: 100%; height: 100%; border: 0; display: block;
    }
    .ar-reticle {
      position: fixed; left: 50%; top: 56%; width: 110px; height: 48px; margin: -24px 0 0 -55px;
      border: 2px dashed rgba(56,189,248,0.85); border-radius: 50%; pointer-events: none;
      z-index: 3; display: none; box-shadow: 0 0 24px rgba(56,189,248,0.45);
    }
    .topbar {
      position: fixed; top: max(8px, env(safe-area-inset-top)); left: 8px; right: 8px;
      display: flex; justify-content: space-between; align-items: flex-start; gap: 6px;
      pointer-events: none; z-index: 20;
    }
    .badge-row { display: flex; gap: 5px; align-items: center; flex-wrap: wrap; pointer-events: auto; }
    .chip {
      background: var(--panel); border: 1px solid var(--border); backdrop-filter: blur(12px);
      border-radius: 999px; padding: 5px 10px; font-size: 11px; font-weight: 800;
      color: var(--text); display: inline-flex; align-items: center; gap: 5px;
    }
    .dot { width: 7px; height: 7px; border-radius: 50%; background: var(--ok); box-shadow: 0 0 8px var(--ok); }
    .dot.rec { background: var(--danger); box-shadow: 0 0 10px var(--danger); animation: blink 0.9s infinite; }
    @keyframes blink { 0%,100% { opacity: 1; } 50% { opacity: 0.25; } }
    .btn-mini {
      pointer-events: auto; min-height: 34px; padding: 5px 10px; border-radius: 11px;
      border: 1px solid var(--border); background: var(--panel); color: var(--text);
      font-size: 11px; font-weight: 800; cursor: pointer; backdrop-filter: blur(12px);
    }
    .btn-mini.active { background: rgba(56, 189, 248, 0.30); border-color: var(--accent); color: #e0f2fe; }
    .btn-mini.rec-active { background: rgba(244, 63, 94, 0.35); border-color: var(--danger); color: #ffe4e6; }
    .btn-mini.ar-active { background: rgba(52, 211, 153, 0.30); border-color: var(--ok); color: #ecfdf5; }
    .drawer {
      position: fixed; left: 8px; right: 8px; bottom: max(8px, env(safe-area-inset-bottom));
      max-width: 580px; margin: 0 auto; z-index: 25;
      background: var(--panel); border: 1px solid var(--border); backdrop-filter: blur(16px);
      border-radius: 18px; padding: 10px 11px; box-shadow: 0 18px 48px rgba(0,0,0,0.58);
    }
    .drawer.collapsed .drawer-body { display: none; }
    .drawer-head { display: flex; justify-content: space-between; align-items: center; gap: 6px; margin-bottom: 6px; }
    .drawer-title { font-size: 12px; font-weight: 800; letter-spacing: 0.02em; }
    .tabs { display: flex; gap: 5px; margin-bottom: 8px; overflow-x: auto; padding-bottom: 2px; }
    .tab {
      flex: 0 0 auto; min-height: 34px; border-radius: 10px; border: 1px solid rgba(148,163,184,0.24);
      background: rgba(15, 23, 42, 0.72); color: var(--muted); font-size: 11px; font-weight: 800;
      cursor: pointer; white-space: nowrap; padding: 5px 10px;
    }
    .tab.active { background: linear-gradient(135deg, rgba(56,189,248,0.34), rgba(249,115,22,0.32)); color: #fff; border-color: var(--accent); }
    .gallery { display: grid; grid-template-columns: repeat(2, 1fr); gap: 6px; max-height: 126px; overflow-y: auto; }
    .asset-btn {
      text-align: left; padding: 7px 9px; border-radius: 11px;
      border: 1px solid rgba(148,163,184,0.22); background: rgba(15, 23, 42, 0.80);
      color: var(--text); cursor: pointer; min-height: 44px;
    }
    .asset-btn.active { border-color: var(--accent2); background: rgba(249, 115, 22, 0.18); }
    .asset-btn strong { display: block; font-size: 11.5px; }
    .asset-btn small { display: block; font-size: 9.8px; color: var(--muted); margin-top: 2px; }
    .row { display: flex; gap: 5px; flex-wrap: wrap; align-items: center; margin-top: 7px; }
    .swatch {
      width: 24px; height: 24px; border-radius: 50%; border: 2px solid rgba(255,255,255,0.45);
      cursor: pointer; padding: 0;
    }
    .swatch.active { border-color: #fff; transform: scale(1.15); box-shadow: 0 0 10px rgba(255,255,255,0.65); }
    .input, select.input {
      flex: 1; min-width: 130px; min-height: 36px; border-radius: 10px;
      border: 1px solid rgba(148,163,184,0.32); background: rgba(2, 6, 23, 0.78);
      color: var(--text); padding: 5px 9px; font-size: 11.5px;
    }
    .primary {
      min-height: 36px; padding: 5px 12px; border-radius: 10px; border: none;
      background: linear-gradient(135deg, #38bdf8, #6366f1); color: #fff;
      font-size: 11.5px; font-weight: 800; cursor: pointer;
    }
    .primary.warm { background: linear-gradient(135deg, #f97316, #ef4444); }
    .car-bar {
      margin-top: 7px; padding: 7px; border-radius: 12px;
      background: rgba(2, 6, 23, 0.56); border: 1px solid rgba(249,115,22,0.32);
    }
    .sf-grid { display: grid; grid-template-columns: repeat(2, 1fr); gap: 6px; max-height: 132px; overflow-y: auto; margin-top: 7px; }
    .sf-card {
      border-radius: 11px; border: 1px solid rgba(148,163,184,0.24); background: rgba(15,23,42,0.85);
      padding: 6px; display: flex; flex-direction: column; gap: 4px;
    }
    .sf-card img { width: 100%; height: 54px; object-fit: cover; border-radius: 7px; background: #0f172a; }
    .sf-card strong { font-size: 10.5px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
    .sf-card small { font-size: 9.5px; color: var(--muted); }
    .slider-label { font-size: 11px; color: #cbd5e1; display: inline-flex; align-items: center; gap: 6px; flex: 1; }
    .slider-label input { flex: 1; accent-color: var(--accent); }
    #status { margin-top: 6px; font-size: 11px; color: #bae6fd; min-height: 15px; line-height: 1.35; }
    .pane { display: none; }
    .pane.active { display: block; }
  </style>
</head>
<body>
  <video id="ar-video" playsinline muted autoplay></video>
  <canvas id="gl"></canvas>
  <div id="alt-engine-layer"></div>
  <div class="ar-reticle" id="ar-reticle"></div>

  <div class="topbar">
    <div class="badge-row">
      <div class="chip"><span class="dot" id="status-dot"></span><span id="fps-val">60 FPS</span></div>
      <div class="chip" id="engine-chip">Three PBR</div>
      <div class="chip" id="tri-val">Showroom</div>
    </div>
    <div class="badge-row">
      <button class="btn-mini active" id="btn-spin" type="button">⟳ 360°</button>
      <button class="btn-mini" id="btn-rec" type="button">🎬 Rec</button>
      <button class="btn-mini" id="btn-ar" type="button">📱 AR</button>
      <button class="btn-mini" id="btn-shot" type="button">📸 PNG</button>
      <button class="btn-mini" id="btn-toggle" type="button">Hide</button>
    </div>
  </div>

  <div class="drawer" id="drawer">
    <div class="drawer-head">
      <div class="drawer-title">💎 Ultra 60–120Hz 3D Showroom · AI 3D · AR · Video</div>
      <span id="mode-pill" style="font-size:10px;color:#fdba74;font-weight:800">Urus Articulated PBR</span>
    </div>
    <div class="drawer-body">
      <div class="tabs">
        <button class="tab active" data-pane="pane-showroom" type="button">🏎️ Showroom &amp; .GLB</button>
        <button class="tab" data-pane="pane-ai3d" type="button">✨ AI 3D &amp; Sketchfab</button>
        <button class="tab" data-pane="pane-scenery" type="button">🌍 HDRI · X-Ray · Engine</button>
        <button class="tab" data-pane="pane-splat" type="button">☁️ Gaussian Splat</button>
        <button class="tab" data-pane="pane-io" type="button">📂 File / URL</button>
      </div>

      <div class="pane active" id="pane-showroom">
        <div class="gallery" id="glb-gallery"></div>
        <div class="car-bar" id="car-controls">
          <div class="row" style="margin-top:0">
            <button class="btn-mini" id="car-all-doors" type="button">🚪 Open All Doors</button>
            <button class="btn-mini" id="car-fl" type="button">FL</button>
            <button class="btn-mini" id="car-fr" type="button">FR</button>
            <button class="btn-mini" id="car-rl" type="button">RL</button>
            <button class="btn-mini" id="car-rr" type="button">RR</button>
            <button class="btn-mini" id="car-hood" type="button">🔧 Bonnet</button>
            <button class="btn-mini" id="car-trunk" type="button">📦 Backdoor</button>
            <button class="btn-mini active" id="car-lights" type="button">💡 LEDs</button>
          </div>
          <div class="row">
            <button class="swatch active" data-paint="#f97316" style="background:#f97316" title="Arancio Borealis"></button>
            <button class="swatch" data-paint="#84cc16" style="background:#84cc16" title="Verde Mantis"></button>
            <button class="swatch" data-paint="#f1f5f9" style="background:#f1f5f9" title="Bianco Pearl"></button>
            <button class="swatch" data-paint="#18181b" style="background:#18181b" title="Nero Matte"></button>
            <button class="swatch" data-paint="#2563eb" style="background:#2563eb" title="Blu Corsa"></button>
            <button class="swatch" data-paint="#dc2626" style="background:#dc2626" title="Rosso Mars"></button>
            <button class="btn-mini" data-cam="ext" type="button">360° Ext</button>
            <button class="btn-mini" data-cam="int" type="button">Interior</button>
            <button class="btn-mini" data-cam="engine" type="button">V8 Bay</button>
          </div>
        </div>
      </div>

      <div class="pane" id="pane-ai3d">
        <div class="row" style="margin-top:0">
          <input class="input" id="ai3d-prompt" type="text" placeholder="e.g. Lamborghini Urus, Eiffel Tower, Iron Man, Fighter Jet…">
          <button class="primary warm" id="ai3d-go" type="button">Generate / Search</button>
        </div>
        <div class="row">
          <select class="input" id="ai3d-engine" aria-label="3D Engine Provider">
            <option value="sketchfab">Sketchfab Live Search (100% Free)</option>
          </select>
          <button class="btn-mini" id="ai3d-native-ar" type="button">🥽 Native ARCore</button>
        </div>
        <div class="sf-grid" id="sf-results"></div>
      </div>

      <div class="pane" id="pane-scenery">
        <div class="row" style="margin-top:0">
          <button class="btn-mini active" data-hdri="plaza" type="button">🏙️ City Plaza</button>
          <button class="btn-mini" data-hdri="paris" type="button">🌅 Paris Sunset</button>
          <button class="btn-mini" data-hdri="studio" type="button">🏛️ Showroom</button>
          <button class="btn-mini" data-hdri="cyber" type="button">🌃 Cyber Neon</button>
          <button class="btn-mini" data-hdri="day" type="button">🏔️ Daylight</button>
        </div>
        <div class="row">
          <label class="slider-label">💥 Explode X-Ray <input id="explode-slider" type="range" min="0" max="100" value="0"></label>
          <button class="btn-mini" id="btn-xray" type="button">🩻 X-Ray</button>
          <button class="btn-mini" id="btn-wire" type="button">Wire</button>
        </div>
        <div class="row">
          <button class="btn-mini active" data-render="three" type="button">⚡ Three PBR</button>
          <button class="btn-mini" data-render="babylon" type="button">🔥 Babylon WebGPU</button>
          <button class="btn-mini" data-render="modelviewer" type="button">🏛️ Google &lt;model-viewer&gt;</button>
          <button class="btn-mini" id="btn-reset" type="button">Reset Cam</button>
        </div>
      </div>

      <div class="pane" id="pane-splat">
        <div class="row" style="margin-top:0">
          <button class="primary" id="splat-car" type="button">✨ Urus Splat</button>
          <button class="primary" id="splat-eiffel" type="button">🗼 Eiffel Splat</button>
          <button class="btn-mini" id="splat-jet" type="button">✈️ Jet Splat</button>
          <button class="btn-mini" id="splat-galaxy" type="button">🌌 Nebula</button>
        </div>
        <div class="row">
          <label class="slider-label">Point Size <input id="splat-size" type="range" min="1" max="12" value="4"></label>
          <button class="btn-mini" id="pick-ply-btn" type="button">📂 Load .PLY</button>
        </div>
      </div>

      <div class="pane" id="pane-io">
        <div class="row" style="margin-top:0">
          <input class="input" id="custom-url" type="url" placeholder="Paste HTTPS .glb / .gltf URL">
          <button class="primary" id="load-url-btn" type="button">Load</button>
        </div>
        <div class="row">
          <button class="btn-mini" id="pick-glb-btn" type="button">📂 Pick .GLB / .GLTF / .PLY</button>
          <button class="btn-mini" id="btn-grid" type="button">Grid</button>
          <input id="file-input" type="file" accept=".glb,.gltf,.ply" hidden>
        </div>
      </div>

      <div id="status">60–120Hz Hardware PBR Showroom ready — tap doors, bonnet, backdoor, AR Vision or Rec 360°!</div>
    </div>
  </div>

  <script src="https://appassets.androidplatform.net/assets/canvas-three.js"></script>
  <script>
    (function () {
      'use strict';

      const KHRONOS = 'https://raw.githubusercontent.com/KhronosGroup/glTF-Sample-Assets/main/Models/';
      const GALLERY = [
        { id: 'urus', type: 'showcase', name: '🟠 Lamborghini Urus SUV', sub: 'All 4 Doors · Bonnet V8 · Backdoor · AR' },
        { id: 'eiffel', type: 'showcase', name: '🗼 Eiffel Tower · Paris', sub: 'Sunset Plaza · Lattice · Reflecting Pool' },
        { id: 'taj', type: 'showcase', name: '🏛️ Taj Mahal · Agra', sub: 'Marble Domes · Minarets · Mirror Pool' },
        { id: 'v8', type: 'showcase', name: '⚙️ Twin-Turbo V8 Engine', sub: 'Live Moving Pistons · X-Ray Cutaway' },
        { id: 'toycar', type: 'glb', name: '🏎️ Khronos PBR Car', sub: 'Official Clearcoat .GLB', url: KHRONOS + 'ToyCar/glTF-Binary/ToyCar.glb' },
        { id: 'flight', type: 'glb', name: '✈️ Fighter Pilot Helmet', sub: 'Leather & Glass PBR .GLB', url: KHRONOS + 'FlightHelmet/glTF-Binary/FlightHelmet.glb' },
        { id: 'damaged', type: 'glb', name: '🤖 Sci-Fi Battle Helmet', sub: 'Metallic Emissive .GLB', url: KHRONOS + 'DamagedHelmet/glTF-Binary/DamagedHelmet.glb' },
        { id: 'hero', type: 'glb', name: '🏃 Animated 3D Hero', sub: 'Skeletal Walk Cycle .GLB', url: KHRONOS + 'CesiumMan/glTF-Binary/CesiumMan.glb' }
      ];

      const canvas = document.getElementById('gl');
      const arVideo = document.getElementById('ar-video');
      const arReticle = document.getElementById('ar-reticle');
      const altLayer = document.getElementById('alt-engine-layer');
      const statusEl = document.getElementById('status');
      const fpsEl = document.getElementById('fps-val');
      const triEl = document.getElementById('tri-val');
      const engineChip = document.getElementById('engine-chip');
      const modePill = document.getElementById('mode-pill');
      const statusDot = document.getElementById('status-dot');
      const galleryEl = document.getElementById('glb-gallery');
      const drawerEl = document.getElementById('drawer');
      const carBar = document.getElementById('car-controls');
      const fileInput = document.getElementById('file-input');
      const sfResultsEl = document.getElementById('sf-results');

      // High-performance 60-120Hz WebGL2 renderer (alpha:true supports Live Camera AR!)
      const renderer = new THREE.WebGLRenderer({
        canvas: canvas,
        antialias: true,
        alpha: true,
        preserveDrawingBuffer: true,
        powerPreference: 'high-performance'
      });
      renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
      renderer.setSize(window.innerWidth, window.innerHeight, false);
      renderer.shadowMap.enabled = true;
      renderer.shadowMap.type = THREE.PCFSoftShadowMap;
      renderer.toneMapping = THREE.ACESFilmicToneMapping;
      renderer.toneMappingExposure = 1.15;
      const maxAniso = renderer.capabilities.getMaxAnisotropy ? renderer.capabilities.getMaxAnisotropy() : 8;
      window.__vjMaxAnisotropy = maxAniso;
      if (THREE.SRGBColorSpace) renderer.outputColorSpace = THREE.SRGBColorSpace;

      const hasWebGpu = typeof navigator !== 'undefined' && !!navigator.gpu;
      engineChip.textContent = hasWebGpu ? 'WebGPU Ready · PBR' : 'WebGL2 · PBR';

      const scene = new THREE.Scene();
      const camera = new THREE.PerspectiveCamera(40, window.innerWidth / Math.max(1, window.innerHeight), 0.05, 220);
      camera.position.set(4.4, 2.0, 4.9);

      const controls = new THREE.OrbitControls(camera, canvas);
      controls.enableDamping = true;
      controls.dampingFactor = 0.055;
      controls.maxPolarAngle = Math.PI * 0.495;
      controls.minDistance = 0.6;
      controls.maxDistance = 32;
      controls.target.set(0, 0.85, 0);
      controls.autoRotate = true;
      controls.autoRotateSpeed = 0.9;

      const hemi = new THREE.HemisphereLight(0xf0f9ff, 0x334155, 1.0);
      scene.add(hemi);
      const sunLight = new THREE.DirectionalLight(0xfff7ed, 2.5);
      sunLight.position.set(7.5, 11.5, 6.5);
      sunLight.castShadow = true;
      sunLight.shadow.mapSize.set(2048, 2048);
      sunLight.shadow.camera.near = 1;
      sunLight.shadow.camera.far = 35;
      sunLight.shadow.camera.left = -8; sunLight.shadow.camera.right = 8;
      sunLight.shadow.camera.top = 8; sunLight.shadow.camera.bottom = -8;
      sunLight.shadow.bias = -0.0005;
      scene.add(sunLight);

      const rimLight = new THREE.DirectionalLight(0x38bdf8, 1.15);
      rimLight.position.set(-7, 4.5, -6);
      scene.add(rimLight);

      // Procedural 360° Photorealistic HDRI Environment + Plaza Skybox (works 100% offline & 60-120Hz!)
      const pmrem = THREE.PMREMGenerator ? new THREE.PMREMGenerator(renderer) : null;
      let envTexture = null;
      let skyBackdrop = null;
      let plazaFloor = null;
      let shadowCatcher = null;

      function createPlazaTileTexture(baseHex, lineHex) {
        const c = document.createElement('canvas');
        c.width = 512; c.height = 512;
        const ctx = c.getContext('2d');
        ctx.fillStyle = baseHex;
        ctx.fillRect(0, 0, 512, 512);
        // Subtle architectural stone slabs like CarDekho plaza
        for (let y = 0; y < 512; y += 64) {
          for (let x = 0; x < 512; x += 64) {
            const shade = ((x / 64 + y / 64) % 2 === 0) ? 6 : -6;
            ctx.fillStyle = shade > 0 ? 'rgba(255,255,255,0.035)' : 'rgba(0,0,0,0.04)';
            ctx.fillRect(x + 2, y + 2, 60, 60);
          }
        }
        ctx.strokeStyle = lineHex;
        ctx.lineWidth = 2;
        for (let i = 0; i <= 512; i += 64) {
          ctx.beginPath(); ctx.moveTo(i, 0); ctx.lineTo(i, 512); ctx.stroke();
          ctx.beginPath(); ctx.moveTo(0, i); ctx.lineTo(512, i); ctx.stroke();
        }
        const tex = new THREE.CanvasTexture(c);
        tex.wrapS = tex.wrapT = THREE.RepeatWrapping;
        tex.repeat.set(16, 16);
        if (THREE.SRGBColorSpace) tex.colorSpace = THREE.SRGBColorSpace;
        return tex;
      }

      function createSkyPanoramaTexture(preset) {
        const c = document.createElement('canvas');
        c.width = 1024; c.height = 512;
        const ctx = c.getContext('2d');
        const g = ctx.createLinearGradient(0, 0, 0, 512);
        if (preset === 'plaza') {
          g.addColorStop(0.0, '#6c8eb2'); g.addColorStop(0.36, '#b8cde0');
          g.addColorStop(0.50, '#f3d9bc'); g.addColorStop(0.54, '#7d8896'); g.addColorStop(1.0, '#3a424d');
        } else if (preset === 'paris') {
          g.addColorStop(0.0, '#1e1b4b'); g.addColorStop(0.32, '#9d4edd');
          g.addColorStop(0.49, '#fb923c'); g.addColorStop(0.55, '#3b2434'); g.addColorStop(1.0, '#14111d');
        } else if (preset === 'cyber') {
          g.addColorStop(0.0, '#020617'); g.addColorStop(0.42, '#0f172a');
          g.addColorStop(0.52, '#0284c7'); g.addColorStop(0.60, '#090d1c'); g.addColorStop(1.0, '#030712');
        } else if (preset === 'day') {
          g.addColorStop(0.0, '#2563eb'); g.addColorStop(0.45, '#bae6fd');
          g.addColorStop(0.52, '#f8fafc'); g.addColorStop(1.0, '#64748b');
        } else {
          g.addColorStop(0.0, '#0b1222'); g.addColorStop(0.48, '#1e293b');
          g.addColorStop(0.54, '#0f172a'); g.addColorStop(1.0, '#020617');
        }
        ctx.fillStyle = g;
        ctx.fillRect(0, 0, 1024, 512);

        // Glowing sun disc for realistic specular car reflections
        const sunX = preset === 'paris' ? 680 : 760, sunY = preset === 'paris' ? 228 : 190;
        const sg = ctx.createRadialGradient(sunX, sunY, 8, sunX, sunY, 150);
        sg.addColorStop(0, 'rgba(255,250,235,0.98)');
        sg.addColorStop(0.28, preset === 'cyber' ? 'rgba(56,189,248,0.65)' : 'rgba(253,186,116,0.55)');
        sg.addColorStop(1, 'rgba(255,255,255,0)');
        ctx.fillStyle = sg;
        ctx.fillRect(sunX - 160, sunY - 160, 320, 320);

        // Architectural skyline silhouettes on horizon (gives authentic Urus showroom reflections!)
        if (preset === 'plaza' || preset === 'paris' || preset === 'cyber') {
          ctx.fillStyle = preset === 'plaza' ? 'rgba(71, 85, 105, 0.55)' : preset === 'paris' ? 'rgba(30, 20, 42, 0.72)' : 'rgba(15, 23, 42, 0.85)';
          for (let x = 0; x < 1024; x += 26) {
            const bh = 28 + Math.abs(Math.sin(x * 0.045) * 68) + (x % 3 === 0 ? 22 : 0);
            ctx.fillRect(x, 260 - bh, 22, bh + 18);
            if (preset === 'cyber' || preset === 'paris') {
              ctx.fillStyle = preset === 'cyber' ? 'rgba(56,189,248,0.45)' : 'rgba(251,191,36,0.35)';
              for (let wy = 264 - bh; wy < 252; wy += 10) {
                if ((x + wy) % 3 !== 0) ctx.fillRect(x + 4, wy, 14, 3);
              }
              ctx.fillStyle = preset === 'paris' ? 'rgba(30, 20, 42, 0.72)' : 'rgba(15, 23, 42, 0.85)';
            }
          }
        }
        // Studio softbox reflection strips for glossy clearcoat highlights
        if (preset === 'studio') {
          ctx.fillStyle = 'rgba(240,249,255,0.92)';
          ctx.fillRect(140, 72, 260, 28);
          ctx.fillRect(580, 96, 300, 24);
        }

        const tex = new THREE.CanvasTexture(c);
        tex.mapping = THREE.EquirectangularReflectionMapping;
        if (THREE.SRGBColorSpace) tex.colorSpace = THREE.SRGBColorSpace;
        return tex;
      }

      // Ground plaza + AR contact shadow catcher
      const plazaMat = new THREE.MeshStandardMaterial({
        map: createPlazaTileTexture('#8b939e', 'rgba(30,41,59,0.28)'),
        roughness: 0.55,
        metalness: 0.14
      });
      plazaFloor = new THREE.Mesh(new THREE.CircleGeometry(28, 64), plazaMat);
      plazaFloor.rotation.x = -Math.PI / 2;
      plazaFloor.receiveShadow = true;
      scene.add(plazaFloor);

      shadowCatcher = new THREE.Mesh(
        new THREE.PlaneGeometry(36, 36),
        new THREE.ShadowMaterial({ opacity: 0.48 })
      );
      shadowCatcher.rotation.x = -Math.PI / 2;
      shadowCatcher.position.y = 0.002;
      shadowCatcher.receiveShadow = true;
      shadowCatcher.visible = false;
      scene.add(shadowCatcher);

      const grid = new THREE.GridHelper(18, 36, 0x38bdf8, 0x1e293b);
      grid.position.y = 0.004;
      grid.visible = false;
      scene.add(grid);

      let activeHdri = 'plaza';
      let arActive = false;

      function applyHdriScenery(preset) {
        activeHdri = preset;
        const pano = createSkyPanoramaTexture(preset);
        if (envTexture && envTexture.dispose) envTexture.dispose();
        envTexture = pmrem ? pmrem.fromEquirectangular(pano).texture : pano;
        scene.environment = envTexture;
        if (!arActive) {
          scene.background = pano;
          plazaFloor.visible = true;
          shadowCatcher.visible = false;
        }
        if (preset === 'plaza') {
          plazaMat.map = createPlazaTileTexture('#969fa9', 'rgba(30,41,59,0.25)');
          sunLight.color.setHex(0xfff5e4); sunLight.intensity = 2.6;
          rimLight.color.setHex(0x93c5fd); rimLight.intensity = 1.0;
          hemi.color.setHex(0xe2e8f0); hemi.groundColor.setHex(0x475569);
        } else if (preset === 'paris') {
          plazaMat.map = createPlazaTileTexture('#5c5460', 'rgba(15,10,20,0.35)');
          sunLight.color.setHex(0xfdba74); sunLight.intensity = 2.8;
          rimLight.color.setHex(0xf43f5e); rimLight.intensity = 1.2;
          hemi.color.setHex(0xfde68a); hemi.groundColor.setHex(0x2e1f33);
        } else if (preset === 'cyber') {
          plazaMat.map = createPlazaTileTexture('#111827', 'rgba(56,189,248,0.25)');
          sunLight.color.setHex(0x7dd3fc); sunLight.intensity = 2.1;
          rimLight.color.setHex(0xc084fc); rimLight.intensity = 1.6;
          hemi.color.setHex(0x38bdf8); hemi.groundColor.setHex(0x090d1a);
        } else if (preset === 'day') {
          plazaMat.map = createPlazaTileTexture('#cbd5e1', 'rgba(100,116,139,0.25)');
          sunLight.color.setHex(0xffffff); sunLight.intensity = 2.5;
          rimLight.color.setHex(0x60a5fa); rimLight.intensity = 0.9;
          hemi.color.setHex(0xf0f9ff); hemi.groundColor.setHex(0x64748b);
        } else {
          plazaMat.map = createPlazaTileTexture('#1e293b', 'rgba(148,163,184,0.18)');
          sunLight.color.setHex(0xffffff); sunLight.intensity = 2.3;
          rimLight.color.setHex(0x38bdf8); rimLight.intensity = 1.1;
          hemi.color.setHex(0xe0f2fe); hemi.groundColor.setHex(0x0f172a);
        }
        plazaMat.needsUpdate = true;
      }
      applyHdriScenery('plaza');

      let currentRoot = null;
      let currentGlbUrl = KHRONOS + 'ToyCar/glTF-Binary/ToyCar.glb';
      let currentTitle = 'Lamborghini Urus SUV';
      let mixer = null;
      let wireframeOn = false;
      let xrayOn = false;
      let explodeAmount = 0;
      let splatPointsMat = null;
      let activeShowcase = 'urus';
      let carRig = null;
      let v8Rig = null;
      let explodeEntries = [];

      function setStatus(msg) { statusEl.textContent = msg; }

      function clearCurrent() {
        if (mixer) { mixer.stopAllAction(); mixer = null; }
        splatPointsMat = null;
        carRig = null;
        v8Rig = null;
        explodeEntries = [];
        document.getElementById('explode-slider').value = '0';
        explodeAmount = 0;
        if (currentRoot) {
          scene.remove(currentRoot);
          currentRoot.traverse(function (o) {
            if (o.geometry) o.geometry.dispose();
            if (o.material) {
              const mats = Array.isArray(o.material) ? o.material : [o.material];
              mats.forEach(function (m) { if (m && m.dispose) m.dispose(); });
            }
          });
          currentRoot = null;
        }
      }

      function registerExplodableParts(root) {
        explodeEntries = [];
        const box = new THREE.Box3().setFromObject(root);
        const center = new THREE.Vector3();
        box.getCenter(center);
        root.children.forEach(function (child) {
          const cb = new THREE.Box3().setFromObject(child);
          const cc = new THREE.Vector3();
          cb.getCenter(cc);
          const dir = cc.sub(center);
          if (dir.lengthSq() < 0.01) dir.set(0, 1, 0);
          dir.normalize();
          explodeEntries.push({ obj: child, base: child.position.clone(), dir: dir });
        });
      }

      function applyExplode(pct) {
        explodeAmount = pct;
        const dist = (pct / 100) * 1.45;
        for (let i = 0; i < explodeEntries.length; i++) {
          const e = explodeEntries[i];
          e.obj.position.set(
            e.base.x + e.dir.x * dist,
            Math.max(e.base.y, e.base.y + e.dir.y * dist + dist * 0.25),
            e.base.z + e.dir.z * dist
          );
        }
      }

      function applyXray(on) {
        xrayOn = on;
        if (!currentRoot) return;
        currentRoot.traverse(function (o) {
          if (o.isMesh && o.material) {
            const mats = Array.isArray(o.material) ? o.material : [o.material];
            mats.forEach(function (m) {
              if (m._origOpacity === undefined) {
                m._origOpacity = m.opacity;
                m._origTransparent = m.transparent;
              }
              m.transparent = on ? true : m._origTransparent;
              m.opacity = on ? Math.min(0.32, m._origOpacity || 1) : m._origOpacity;
              m.needsUpdate = true;
            });
          }
        });
      }

      function normalizeAndMount(root, label, targetSize) {
        clearCurrent();
        const box = new THREE.Box3().setFromObject(root);
        const size = new THREE.Vector3();
        const center = new THREE.Vector3();
        box.getSize(size);
        box.getCenter(center);
        const maxDim = Math.max(size.x, size.y, size.z, 0.001);
        const scale = (targetSize || 3.4) / maxDim;
        root.scale.setScalar(scale);
        root.position.set(-center.x * scale, -box.min.y * scale, -center.z * scale);

        let tris = 0;
        root.traverse(function (obj) {
          if (obj.isMesh) {
            obj.castShadow = true;
            obj.receiveShadow = true;
            if (obj.material) {
              obj.material.wireframe = wireframeOn;
              // Photoreal textures: max anisotropy + sRGB on colour maps.
              const mats = Array.isArray(obj.material) ? obj.material : [obj.material];
              mats.forEach(function (m) {
                ['map','normalMap','roughnessMap','metalnessMap','emissiveMap'].forEach(function (k) {
                  if (m[k]) { m[k].anisotropy = window.__vjMaxAnisotropy || 8; m[k].needsUpdate = true; }
                });
                if (m.map && THREE.SRGBColorSpace) m.map.colorSpace = THREE.SRGBColorSpace;
              });
            }
            const g = obj.geometry;
            if (g) tris += g.index ? g.index.count / 3 : (g.attributes.position ? g.attributes.position.count / 3 : 0);
          }
        });
        currentRoot = root;
        scene.add(root);
        registerExplodableParts(root);
        triEl.textContent = tris > 0 ? Math.round(tris).toLocaleString() + ' tris' : label;
        controls.target.set(0, Math.max(0.55, (size.y * scale) * 0.44), 0);
        camera.position.set(4.1, 1.85, 4.6);
      }

      // =========================================================================
      // 1. ARTICULATED LAMBORGHINI URUS-STYLE HYPER SUV (All 4 Doors + Bonnet + Backdoor!)
      // =========================================================================
      function buildArticulatedUrus() {
        const root = new THREE.Group();
        root.name = 'LamborghiniUrus';

        const paintMat = new THREE.MeshPhysicalMaterial({
          color: 0xf97316, metalness: 0.72, roughness: 0.16,
          clearcoat: 1.0, clearcoatRoughness: 0.06, envMapIntensity: 1.45
        });
        const glossBlack = new THREE.MeshPhysicalMaterial({
          color: 0x0b0f17, metalness: 0.55, roughness: 0.22, clearcoat: 0.8
        });
        const carbonMat = new THREE.MeshStandardMaterial({ color: 0x171c26, metalness: 0.4, roughness: 0.42 });
        const glassMat = new THREE.MeshPhysicalMaterial({
          color: 0x0f172a, metalness: 0.15, roughness: 0.05, transparent: true, opacity: 0.72, clearcoat: 1.0
        });
        const leatherMat = new THREE.MeshStandardMaterial({ color: 0x1c1917, roughness: 0.65, metalness: 0.08 });
        const trimOrange = new THREE.MeshStandardMaterial({ color: 0xf97316, roughness: 0.4, metalness: 0.3 });
        const alloyMat = new THREE.MeshStandardMaterial({ color: 0x18181b, metalness: 0.9, roughness: 0.22 });
        const rotorMat = new THREE.MeshStandardMaterial({ color: 0xcbd5e1, metalness: 0.92, roughness: 0.28 });
        const caliperMat = new THREE.MeshStandardMaterial({ color: 0xf97316, metalness: 0.5, roughness: 0.25 });
        const drlMat = new THREE.MeshStandardMaterial({ color: 0xffffff, emissive: 0xe0f2fe, emissiveIntensity: 3.2 });
        const tailMat = new THREE.MeshStandardMaterial({ color: 0xef4444, emissive: 0xdc2626, emissiveIntensity: 3.0 });

        // Floor pan + lower sills + side skirts + rear diffuser
        const chassis = new THREE.Group();
        const floorPan = new THREE.Mesh(new THREE.BoxGeometry(1.96, 0.18, 4.72), carbonMat);
        floorPan.position.set(0, 0.34, 0);
        chassis.add(floorPan);

        // Front bumper & hexagonal Lamborghini air intakes
        const frontBumper = new THREE.Mesh(new THREE.BoxGeometry(2.02, 0.44, 0.85), paintMat);
        frontBumper.position.set(0, 0.56, -2.02);
        chassis.add(frontBumper);
        const frontGrille = new THREE.Mesh(new THREE.BoxGeometry(1.74, 0.28, 0.14), glossBlack);
        frontGrille.position.set(0, 0.48, -2.41);
        chassis.add(frontGrille);
        const splitter = new THREE.Mesh(new THREE.BoxGeometry(2.04, 0.06, 0.42), carbonMat);
        splitter.position.set(0, 0.31, -2.28);
        chassis.add(splitter);

        // Front & Rear wheel arch fenders
        [[-0.98, 0.68, -1.52], [0.98, 0.68, -1.52], [-0.98, 0.72, 1.54], [0.98, 0.72, 1.54]].forEach(function (p) {
          const fender = new THREE.Mesh(new THREE.BoxGeometry(0.18, 0.56, 1.15), paintMat);
          fender.position.set(p[0], p[1], p[2]);
          chassis.add(fender);
          const arch = new THREE.Mesh(new THREE.BoxGeometry(0.21, 0.12, 0.96), glossBlack);
          arch.position.set(p[0], p[1] + 0.26, p[2]);
          chassis.add(arch);
        });

        // Rear bumper + diffuser + quad exhaust tips
        const rearBumper = new THREE.Mesh(new THREE.BoxGeometry(2.04, 0.52, 0.78), paintMat);
        rearBumper.position.set(0, 0.62, 2.04);
        chassis.add(rearBumper);
        const diffuser = new THREE.Mesh(new THREE.BoxGeometry(1.86, 0.24, 0.28), carbonMat);
        diffuser.position.set(0, 0.38, 2.36);
        chassis.add(diffuser);
        [-0.64, -0.46, 0.46, 0.64].forEach(function (ex) {
          const pipe = new THREE.Mesh(new THREE.CylinderGeometry(0.055, 0.055, 0.22, 16), rotorMat);
          pipe.rotation.x = Math.PI / 2;
          pipe.position.set(ex, 0.36, 2.45);
          chassis.add(pipe);
        });

        // Y-Shaped LED Headlights & Taillights
        [-0.72, 0.72].forEach(function (lx) {
          const hl = new THREE.Mesh(new THREE.BoxGeometry(0.42, 0.08, 0.22), drlMat);
          hl.position.set(lx, 0.82, -2.32);
          hl.rotation.y = lx < 0 ? 0.24 : -0.24;
          chassis.add(hl);
          const tl = new THREE.Mesh(new THREE.BoxGeometry(0.56, 0.09, 0.12), tailMat);
          tl.position.set(lx * 0.92, 0.96, 2.41);
          chassis.add(tl);
        });
        const rearBar = new THREE.Mesh(new THREE.BoxGeometry(1.72, 0.05, 0.08), tailMat);
        rearBar.position.set(0, 0.96, 2.41);
        chassis.add(rearBar);

        // Coupe-SUV Roof + A/B/C Pillars + Windshield
        const roof = new THREE.Mesh(new THREE.BoxGeometry(1.62, 0.10, 1.98), glossBlack);
        roof.position.set(0, 1.56, 0.22);
        chassis.add(roof);
        const roofTrim = new THREE.Mesh(new THREE.BoxGeometry(1.66, 0.05, 2.02), paintMat);
        roofTrim.position.set(0, 1.52, 0.22);
        chassis.add(roofTrim);
        const windshield = new THREE.Mesh(new THREE.BoxGeometry(1.58, 0.68, 0.06), glassMat);
        windshield.position.set(0, 1.24, -0.98);
        windshield.rotation.x = -0.82;
        chassis.add(windshield);
        [[-0.81, 1.26, -0.94, 0.82], [0.81, 1.26, -0.94, 0.82]].forEach(function (ap) {
          const pillar = new THREE.Mesh(new THREE.BoxGeometry(0.08, 0.74, 0.08), glossBlack);
          pillar.position.set(ap[0], ap[1], ap[2]);
          pillar.rotation.x = -ap[3];
          chassis.add(pillar);
        });
        [-0.86, 0.86].forEach(function (bx) {
          const bPillar = new THREE.Mesh(new THREE.BoxGeometry(0.08, 0.68, 0.14), glossBlack);
          bPillar.position.set(bx, 1.20, 0.05);
          chassis.add(bPillar);
        });
        root.add(chassis);

        // Detailed Luxury Interior (4 Sport Seats, Dashboard, Steering Wheel, Center Console)
        const interior = new THREE.Group();
        const dash = new THREE.Mesh(new THREE.BoxGeometry(1.64, 0.34, 0.56), leatherMat);
        dash.position.set(0, 0.88, -0.95);
        interior.add(dash);
        const screen = new THREE.Mesh(new THREE.BoxGeometry(0.36, 0.22, 0.04), new THREE.MeshStandardMaterial({ color: 0x38bdf8, emissive: 0x0284c7, emissiveIntensity: 1.4 }));
        screen.position.set(0, 0.86, -0.66);
        interior.add(screen);
        const consoleBox = new THREE.Mesh(new THREE.BoxGeometry(0.32, 0.32, 2.25), leatherMat);
        consoleBox.position.set(0, 0.58, 0.12);
        interior.add(consoleBox);
        const wheelRim = new THREE.Mesh(new THREE.TorusGeometry(0.17, 0.025, 10, 24), leatherMat);
        wheelRim.position.set(-0.44, 0.96, -0.62);
        wheelRim.rotation.x = -0.35;
        interior.add(wheelRim);
        [[-0.46, -0.25], [0.46, -0.25], [-0.46, 0.72], [0.46, 0.72]].forEach(function (sp) {
          const seat = new THREE.Group();
          const cushion = new THREE.Mesh(new THREE.BoxGeometry(0.52, 0.14, 0.52), leatherMat);
          cushion.position.set(sp[0], 0.52, sp[1]);
          const back = new THREE.Mesh(new THREE.BoxGeometry(0.50, 0.62, 0.14), leatherMat);
          back.position.set(sp[0], 0.84, sp[1] + 0.22);
          back.rotation.x = -0.16;
          const stripe = new THREE.Mesh(new THREE.BoxGeometry(0.10, 0.50, 0.15), trimOrange);
          stripe.position.set(sp[0], 0.84, sp[1] + 0.22);
          stripe.rotation.x = -0.16;
          seat.add(cushion, back, stripe);
          interior.add(seat);
        });
        root.add(interior);

        // Twin-Turbo V8 Engine Bay under Front Bonnet!
        const engineBay = new THREE.Group();
        const block = new THREE.Mesh(new THREE.BoxGeometry(0.88, 0.36, 0.92), carbonMat);
        block.position.set(0, 0.66, -1.55);
        engineBay.add(block);
        const cover = new THREE.Mesh(new THREE.BoxGeometry(0.76, 0.10, 0.78), new THREE.MeshStandardMaterial({ color: 0xdc2626, metalness: 0.65, roughness: 0.28 }));
        cover.position.set(0, 0.88, -1.55);
        engineBay.add(cover);
        [-0.26, 0.26].forEach(function (ix) {
          const intake = new THREE.Mesh(new THREE.CylinderGeometry(0.08, 0.08, 0.74, 14), rotorMat);
          intake.rotation.x = Math.PI / 2;
          intake.position.set(ix, 0.92, -1.55);
          engineBay.add(intake);
        });
        root.add(engineBay);

        // HINGED FRONT BONNET (HOOD) — pivots at rear edge near windshield!
        const hoodPivot = new THREE.Group();
        hoodPivot.position.set(0, 0.98, -1.10);
        const hoodMesh = new THREE.Mesh(new THREE.BoxGeometry(1.74, 0.09, 1.24), paintMat);
        hoodMesh.position.set(0, 0.0, -0.60);
        hoodMesh.rotation.x = 0.07;
        hoodPivot.add(hoodMesh);
        const hoodVent = new THREE.Mesh(new THREE.BoxGeometry(0.95, 0.04, 0.26), glossBlack);
        hoodVent.position.set(0, 0.05, -0.52);
        hoodPivot.add(hoodVent);
        root.add(hoodPivot);

        // HINGED REAR BACKDOOR / TRUNK HATCH — pivots at top rear roof edge!
        const trunkPivot = new THREE.Group();
        trunkPivot.position.set(0, 1.52, 1.22);
        const rearGlass = new THREE.Mesh(new THREE.BoxGeometry(1.52, 0.06, 0.98), glassMat);
        rearGlass.position.set(0, -0.18, 0.45);
        rearGlass.rotation.x = -0.44;
        trunkPivot.add(rearGlass);
        const trunkLower = new THREE.Mesh(new THREE.BoxGeometry(1.64, 0.44, 0.12), paintMat);
        trunkLower.position.set(0, -0.54, 1.02);
        trunkPivot.add(trunkLower);
        const spoiler = new THREE.Mesh(new THREE.BoxGeometry(1.62, 0.05, 0.22), glossBlack);
        spoiler.position.set(0, 0.02, 0.12);
        trunkPivot.add(spoiler);
        root.add(trunkPivot);

        // 4 HINGED DOORS (FL, FR, RL, RR) with windows & wing mirrors
        function makeDoor(side, isFront) {
          const pivot = new THREE.Group();
          const hingeX = side * 0.97;
          const hingeZ = isFront ? -0.96 : 0.08;
          pivot.position.set(hingeX, 0.72, hingeZ);
          const len = isFront ? 1.02 : 0.96;
          const panel = new THREE.Mesh(new THREE.BoxGeometry(0.11, 0.56, len), paintMat);
          panel.position.set(0, 0, len * 0.5);
          const win = new THREE.Mesh(new THREE.BoxGeometry(0.05, 0.44, len * 0.88), glassMat);
          win.position.set(-side * 0.06, 0.46, len * 0.5);
          win.rotation.z = side * 0.22;
          const handle = new THREE.Mesh(new THREE.BoxGeometry(0.04, 0.05, 0.16), glossBlack);
          handle.position.set(side * 0.06, 0.14, len * 0.78);
          pivot.add(panel, win, handle);
          if (isFront) {
            const mirror = new THREE.Mesh(new THREE.BoxGeometry(0.22, 0.10, 0.12), glossBlack);
            mirror.position.set(side * 0.14, 0.34, 0.22);
            pivot.add(mirror);
          }
          root.add(pivot);
          return pivot;
        }
        const doorFL = makeDoor(-1, true);
        const doorFR = makeDoor(1, true);
        const doorRL = makeDoor(-1, false);
        const doorRR = makeDoor(1, false);

        // 4 Sculpted 22-inch Multi-Spoke Forged Alloy Wheels + Brake Rotors & Orange Calipers
        const tireGeo = new THREE.CylinderGeometry(0.41, 0.41, 0.30, 32); tireGeo.rotateZ(Math.PI / 2);
        const rimGeo = new THREE.CylinderGeometry(0.29, 0.29, 0.31, 24); rimGeo.rotateZ(Math.PI / 2);
        const rotorGeo = new THREE.CylinderGeometry(0.21, 0.21, 0.06, 20); rotorGeo.rotateZ(Math.PI / 2);
        const spokeGeo = new THREE.BoxGeometry(0.32, 0.54, 0.036);
        const wheels = [];
        [[-0.99, 0.41, -1.50], [0.99, 0.41, -1.50], [-0.99, 0.41, 1.52], [0.99, 0.41, 1.52]].forEach(function (wp) {
          const w = new THREE.Group();
          w.position.set(wp[0], wp[1], wp[2]);
          w.add(new THREE.Mesh(tireGeo, carbonMat));
          w.add(new THREE.Mesh(rimGeo, alloyMat));
          w.add(new THREE.Mesh(rotorGeo, rotorMat));
          for (let s = 0; s < 5; s++) {
            const sp = new THREE.Mesh(spokeGeo, alloyMat);
            sp.rotation.x = (s * Math.PI) / 5;
            w.add(sp);
          }
          const cal = new THREE.Mesh(new THREE.BoxGeometry(0.11, 0.20, 0.14), caliperMat);
          cal.position.set(wp[0] < 0 ? 0.06 : -0.06, 0.06, 0.14);
          w.add(cal);
          root.add(w);
          wheels.push(w);
        });

        carRig = {
          paintMat: paintMat,
          caliperMat: caliperMat,
          drlMat: drlMat,
          tailMat: tailMat,
          lightsOn: true,
          doors: { fl: false, fr: false, rl: false, rr: false, hood: false, trunk: false },
          pivots: { fl: doorFL, fr: doorFR, rl: doorRL, rr: doorRR, hood: hoodPivot, trunk: trunkPivot },
          wheels: wheels
        };
        return root;
      }

      // =========================================================================
      // 2. PHOTOREALISTIC EIFFEL TOWER + PARIS SUNSET PLAZA SCENERY
      // =========================================================================
      function buildEiffelParisScenery() {
        const root = new THREE.Group();
        const ironMat = new THREE.MeshStandardMaterial({ color: 0x5c4738, metalness: 0.72, roughness: 0.36 });
        const goldLight = new THREE.MeshStandardMaterial({ color: 0xfef3c7, emissive: 0xf59e0b, emissiveIntensity: 2.6 });
        const stoneMat = new THREE.MeshStandardMaterial({ color: 0xd6cfc2, roughness: 0.78 });
        const waterMat = new THREE.MeshPhysicalMaterial({ color: 0x0ea5e9, metalness: 0.25, roughness: 0.05, clearcoat: 1.0, transparent: true, opacity: 0.88 });
        const lawnMat = new THREE.MeshStandardMaterial({ color: 0x166534, roughness: 0.9 });
        const treeMat = new THREE.MeshStandardMaterial({ color: 0x15803d, roughness: 0.8 });

        // Base Champ de Mars stone terrace + reflecting pool
        const terrace = new THREE.Mesh(new THREE.BoxGeometry(5.6, 0.16, 6.8), stoneMat);
        terrace.position.set(0, 0.08, 0.4);
        root.add(terrace);
        const pool = new THREE.Mesh(new THREE.BoxGeometry(1.8, 0.05, 2.2), waterMat);
        pool.position.set(0, 0.17, 2.55);
        root.add(pool);
        [-2.05, 2.05].forEach(function (lx) {
          const lawn = new THREE.Mesh(new THREE.BoxGeometry(1.3, 0.08, 3.2), lawnMat);
          lawn.position.set(lx, 0.16, 2.1);
          root.add(lawn);
          for (let tz = 1.0; tz <= 3.2; tz += 1.05) {
            const trunk = new THREE.Mesh(new THREE.CylinderGeometry(0.05, 0.07, 0.34, 8), ironMat);
            trunk.position.set(lx, 0.35, tz);
            const crown = new THREE.Mesh(new THREE.ConeGeometry(0.28, 0.65, 10), treeMat);
            crown.position.set(lx, 0.72, tz);
            root.add(trunk, crown);
          }
        });

        // 4 Swept Curved Eiffel Lattice Piers
        const pierCorners = [[-1, -1], [1, -1], [-1, 1], [1, 1]];
        const towerGroup = new THREE.Group();
        pierCorners.forEach(function (c) {
          // Lower leg
          const leg1 = new THREE.Mesh(new THREE.BoxGeometry(0.36, 1.65, 0.36), ironMat);
          leg1.position.set(c[0] * 0.92, 0.92, c[1] * 0.92);
          leg1.rotation.z = c[0] * 0.28;
          leg1.rotation.x = -c[1] * 0.28;
          towerGroup.add(leg1);
          // Mid leg
          const leg2 = new THREE.Mesh(new THREE.BoxGeometry(0.24, 1.55, 0.24), ironMat);
          leg2.position.set(c[0] * 0.46, 2.38, c[1] * 0.46);
          leg2.rotation.z = c[0] * 0.16;
          leg2.rotation.x = -c[1] * 0.16;
          towerGroup.add(leg2);
          // Upper spire column
          const leg3 = new THREE.Mesh(new THREE.BoxGeometry(0.12, 2.4, 0.12), ironMat);
          leg3.position.set(c[0] * 0.15, 4.25, c[1] * 0.15);
          leg3.rotation.z = c[0] * 0.05;
          leg3.rotation.x = -c[1] * 0.05;
          towerGroup.add(leg3);
        });

        // 4 Iconic Semicircular Arches at base
        [0, Math.PI / 2, Math.PI, Math.PI * 1.5].forEach(function (ang) {
          const arch = new THREE.Mesh(new THREE.TorusGeometry(0.68, 0.055, 8, 22, Math.PI), ironMat);
          arch.position.set(Math.sin(ang) * 0.95, 0.85, Math.cos(ang) * 0.95);
          arch.rotation.y = ang;
          towerGroup.add(arch);
        });

        // 1st, 2nd & Top Observation Decks + Golden Paris Uplight Bands
        const decks = [
          { y: 1.65, w: 1.62, h: 0.22 },
          { y: 3.12, w: 0.96, h: 0.18 },
          { y: 5.38, w: 0.42, h: 0.20 }
        ];
        decks.forEach(function (d) {
          const deck = new THREE.Mesh(new THREE.BoxGeometry(d.w, d.h, d.w), ironMat);
          deck.position.set(0, d.y, 0);
          const glow = new THREE.Mesh(new THREE.BoxGeometry(d.w * 0.92, 0.05, d.w * 0.92), goldLight);
          glow.position.set(0, d.y + d.h * 0.52, 0);
          towerGroup.add(deck, glow);
        });

        // Summit Antenna Spire & Golden Beacon
        const spire = new THREE.Mesh(new THREE.CylinderGeometry(0.02, 0.08, 1.05, 12), ironMat);
        spire.position.set(0, 5.95, 0);
        const beacon = new THREE.Mesh(new THREE.SphereGeometry(0.08, 16, 16), goldLight);
        beacon.position.set(0, 6.50, 0);
        towerGroup.add(spire, beacon);
        root.add(towerGroup);

        // Warm Paris Streetlamps along the Plaza
        [[-1.15, 1.55], [1.15, 1.55], [-1.15, 3.25], [1.15, 3.25]].forEach(function (lp) {
          const pole = new THREE.Mesh(new THREE.CylinderGeometry(0.025, 0.035, 0.65, 8), ironMat);
          pole.position.set(lp[0], 0.48, lp[1]);
          const bulb = new THREE.Mesh(new THREE.SphereGeometry(0.06, 10, 10), goldLight);
          bulb.position.set(lp[0], 0.84, lp[1]);
          root.add(pole, bulb);
        });
        return root;
      }

      // =========================================================================
      // 3. TAJ MAHAL + MARBLE REFLECTION POOL SCENERY
      // =========================================================================
      function buildTajMahalScenery() {
        const root = new THREE.Group();
        const marble = new THREE.MeshPhysicalMaterial({ color: 0xf8fafc, roughness: 0.24, metalness: 0.06, clearcoat: 0.45 });
        const archDark = new THREE.MeshStandardMaterial({ color: 0x334155, roughness: 0.8 });
        const gold = new THREE.MeshStandardMaterial({ color: 0xfbbf24, metalness: 0.92, roughness: 0.2 });
        const water = new THREE.MeshPhysicalMaterial({ color: 0x38bdf8, roughness: 0.04, metalness: 0.2, clearcoat: 1.0, transparent: true, opacity: 0.86 });

        const plinth = new THREE.Mesh(new THREE.BoxGeometry(4.4, 0.32, 4.4), marble);
        plinth.position.set(0, 0.16, 0);
        root.add(plinth);
        const mainBody = new THREE.Mesh(new THREE.BoxGeometry(2.1, 1.45, 2.1), marble);
        mainBody.position.set(0, 1.04, 0);
        root.add(mainBody);
        [0, Math.PI / 2, Math.PI, Math.PI * 1.5].forEach(function (ang) {
          const iwan = new THREE.Mesh(new THREE.BoxGeometry(0.76, 1.05, 0.12), archDark);
          iwan.position.set(Math.sin(ang) * 1.02, 0.92, Math.cos(ang) * 1.02);
          iwan.rotation.y = ang;
          root.add(iwan);
        });
        const drum = new THREE.Mesh(new THREE.CylinderGeometry(0.56, 0.58, 0.42, 28), marble);
        drum.position.set(0, 1.98, 0);
        const dome = new THREE.Mesh(new THREE.SphereGeometry(0.68, 28, 22), marble);
        dome.scale.set(1, 1.15, 1);
        dome.position.set(0, 2.52, 0);
        const finial = new THREE.Mesh(new THREE.CylinderGeometry(0.02, 0.05, 0.45, 12), gold);
        finial.position.set(0, 3.38, 0);
        root.add(drum, dome, finial);

        // 4 Corner Minarets
        [[-1.85, -1.85], [1.85, -1.85], [-1.85, 1.85], [1.85, 1.85]].forEach(function (mp) {
          const min = new THREE.Mesh(new THREE.CylinderGeometry(0.11, 0.17, 2.15, 18), marble);
          min.position.set(mp[0], 1.38, mp[1]);
          const cap = new THREE.Mesh(new THREE.SphereGeometry(0.14, 14, 12), marble);
          cap.position.set(mp[0], 2.52, mp[1]);
          root.add(min, cap);
        });
        const pool = new THREE.Mesh(new THREE.BoxGeometry(1.15, 0.05, 2.6), water);
        pool.position.set(0, 0.04, 3.4);
        root.add(pool);
        return root;
      }

      // =========================================================================
      // 4. TWIN-TURBO V8 ENGINE CUTAWAY (Animated Pistons + Spinning Crankshaft)
      // =========================================================================
      function buildV8EngineShowcase() {
        const root = new THREE.Group();
        const blockMat = new THREE.MeshPhysicalMaterial({ color: 0x334155, metalness: 0.82, roughness: 0.28, transparent: true, opacity: 0.42 });
        const steelMat = new THREE.MeshStandardMaterial({ color: 0xe2e8f0, metalness: 0.94, roughness: 0.18 });
        const redValve = new THREE.MeshPhysicalMaterial({ color: 0xdc2626, metalness: 0.6, roughness: 0.25, clearcoat: 0.9 });
        const exhaustMat = new THREE.MeshStandardMaterial({ color: 0xf97316, emissive: 0x9a3412, emissiveIntensity: 0.7, metalness: 0.8, roughness: 0.35 });

        const block = new THREE.Mesh(new THREE.BoxGeometry(1.5, 1.0, 2.2), blockMat);
        block.position.set(0, 0.95, 0);
        root.add(block);

        const crank = new THREE.Group();
        crank.position.set(0, 0.56, 0);
        const shaft = new THREE.Mesh(new THREE.CylinderGeometry(0.12, 0.12, 2.35, 18), steelMat);
        shaft.rotation.x = Math.PI / 2;
        crank.add(shaft);
        const flywheel = new THREE.Mesh(new THREE.CylinderGeometry(0.46, 0.46, 0.10, 28), steelMat);
        flywheel.rotation.x = Math.PI / 2;
        flywheel.position.set(0, 0, 1.18);
        crank.add(flywheel);
        root.add(crank);

        const pistons = [];
        for (let i = 0; i < 4; i++) {
          const z = -0.78 + i * 0.52;
          [-1, 1].forEach(function (side, sIdx) {
            const pGroup = new THREE.Group();
            pGroup.position.set(0, 0.65, z);
            pGroup.rotation.z = side * 0.58;
            const head = new THREE.Mesh(new THREE.CylinderGeometry(0.16, 0.16, 0.22, 18), steelMat);
            const rod = new THREE.Mesh(new THREE.BoxGeometry(0.06, 0.55, 0.06), steelMat);
            rod.position.set(0, -0.32, 0);
            pGroup.add(head, rod);
            root.add(pGroup);
            pistons.push({ group: pGroup, head: head, phase: i * 1.57 + sIdx * 0.8 });
          });
        }
        [-0.65, 0.65].forEach(function (sx) {
          const vc = new THREE.Mesh(new THREE.BoxGeometry(0.42, 0.18, 2.05), redValve);
          vc.position.set(sx, 1.62, 0);
          vc.rotation.z = sx < 0 ? 0.58 : -0.58;
          root.add(vc);
          const turbo = new THREE.Mesh(new THREE.TorusGeometry(0.20, 0.08, 12, 22), exhaustMat);
          turbo.position.set(sx * 1.45, 1.25, -0.6);
          turbo.rotation.y = Math.PI / 2;
          root.add(turbo);
        });
        v8Rig = { crank: crank, pistons: pistons };
        return root;
      }

      // GLTF / GLB Loader (with Draco support)
      const gltfLoader = new THREE.GLTFLoader();
      if (THREE.DRACOLoader) {
        const draco = new THREE.DRACOLoader();
        draco.setDecoderPath('https://www.gstatic.com/draco/versioned/decoders/1.5.7/');
        gltfLoader.setDRACOLoader(draco);
      }

      function exitAltEngine() {
        altLayer.style.display = 'none';
        altLayer.replaceChildren();
        document.querySelectorAll('[data-render]').forEach(function (b) {
          b.classList.toggle('active', b.dataset.render === 'three');
        });
        engineChip.textContent = hasWebGpu ? 'Three PBR · WebGPU' : 'Three PBR · 60-120Hz';
      }

      function loadShowcase(id) {
        exitAltEngine();
        activeShowcase = id;
        carBar.style.display = id === 'urus' ? 'block' : 'none';
        if (id === 'urus') {
          currentTitle = 'Lamborghini Urus SUV';
          modePill.textContent = 'Urus Articulated PBR';
          normalizeAndMount(buildArticulatedUrus(), 'Articulated SUV', 3.6);
          applyHdriScenery('plaza');
          setStatus('🟠 Urus 60–120Hz Showroom ready — tap FL/FR/RL/RR Doors, Bonnet, Backdoor, AR Vision or Rec 360°!');
        } else if (id === 'eiffel') {
          currentTitle = 'Eiffel Tower Paris';
          modePill.textContent = 'Paris Sunset Scenery';
          normalizeAndMount(buildEiffelParisScenery(), 'Eiffel Scenery', 4.1);
          applyHdriScenery('paris');
          setStatus('🗼 Photorealistic Eiffel Tower + Paris Sunset Plaza loaded at 60–120Hz!');
        } else if (id === 'taj') {
          currentTitle = 'Taj Mahal Agra';
          modePill.textContent = 'Taj Reflection Pool';
          normalizeAndMount(buildTajMahalScenery(), 'Taj Scenery', 4.0);
          applyHdriScenery('paris');
          setStatus('🏛️ Taj Mahal Marble Dome & Mirror Pool loaded at 60–120Hz!');
        } else if (id === 'v8') {
          currentTitle = 'Twin-Turbo V8 Engine';
          modePill.textContent = 'Live V8 Cutaway';
          normalizeAndMount(buildV8EngineShowcase(), 'Live V8', 3.2);
          applyHdriScenery('studio');
          setStatus('⚙️ Twin-Turbo V8 Engine running live — drag Explode X-Ray slider to inspect internals!');
        }
      }

      function loadGlbUrl(url, title) {
        exitAltEngine();
        activeShowcase = 'glb';
        carBar.style.display = 'none';
        currentGlbUrl = url;
        currentTitle = title || '3D Model';
        modePill.textContent = 'Real PBR .GLB';
        setStatus('Loading real PBR .GLB: ' + currentTitle + '…');
        gltfLoader.load(
          url,
          function (gltf) {
            normalizeAndMount(gltf.scene, 'PBR · GLB', 2.8);
            if (gltf.animations && gltf.animations.length > 0) {
              mixer = new THREE.AnimationMixer(gltf.scene);
              mixer.clipAction(gltf.animations[0]).play();
            }
            setStatus('✓ Loaded real PBR .GLB: ' + currentTitle + ' (60–120Hz · AR Ready)');
          },
          undefined,
          function () {
            loadShowcase('urus');
            setStatus('Offline fallback: showing built-in Articulated Urus SUV (connect internet for cloud .GLB downloads).');
          }
        );
      }

      // =========================================================================
      // ALTERNATE RENDER ENGINES: Babylon.js (WebGPU/WebGL2) & Google <model-viewer>
      // =========================================================================
      function switchRenderEngine(kind) {
        document.querySelectorAll('[data-render]').forEach(function (b) {
          b.classList.toggle('active', b.dataset.render === kind);
        });
        if (kind === 'three') {
          exitAltEngine();
          setStatus('⚡ Switched to Three.js ACES PBR Engine (60–120Hz).');
          return;
        }
        altLayer.replaceChildren();
        altLayer.style.display = 'block';
        if (kind === 'modelviewer') {
          engineChip.textContent = 'Google <model-viewer> AR';
          setStatus('🏛️ Loading Google <model-viewer> PBR & Scene Viewer AR…');
          const s = document.createElement('script');
          s.type = 'module';
          s.src = 'https://ajax.googleapis.com/ajax/libs/model-viewer/3.5.0/model-viewer.min.js';
          const mv = document.createElement('model-viewer');
          mv.setAttribute('src', currentGlbUrl);
          mv.setAttribute('alt', currentTitle);
          mv.setAttribute('ar', '');
          mv.setAttribute('ar-modes', 'scene-viewer webxr quick-look');
          mv.setAttribute('camera-controls', '');
          mv.setAttribute('auto-rotate', '');
          mv.setAttribute('shadow-intensity', '1.2');
          mv.setAttribute('exposure', '1.15');
          mv.style.background = '#0b1222';
          altLayer.appendChild(mv);
          document.head.appendChild(s);
          return;
        }
        if (kind === 'babylon') {
          engineChip.textContent = hasWebGpu ? 'Babylon WebGPU' : 'Babylon WebGL2';
          setStatus('🔥 Launching Babylon.js Hardware PBR Engine…');
          const bCanvas = document.createElement('canvas');
          bCanvas.style.touchAction = 'none';
          altLayer.appendChild(bCanvas);
          function bootBabylon() {
            try {
              const B = window.BABYLON;
              const engine = new B.Engine(bCanvas, true, { preserveDrawingBuffer: true, stencil: true });
              const bScene = new B.Scene(engine);
              bScene.clearColor = new B.Color4(0.04, 0.07, 0.14, 1);
              const cam = new B.ArcRotateCamera('c', -Math.PI / 2, Math.PI / 2.4, 4.2, B.Vector3.Zero(), bScene);
              cam.attachControl(bCanvas, true);
              cam.useAutoRotationBehavior = true;
              bScene.createDefaultEnvironment({ createSkybox: true, skyboxSize: 30, enableGroundShadow: true });
              const light = new B.HemisphericLight('l', new B.Vector3(0.4, 1, 0.3), bScene);
              light.intensity = 1.1;
              if (B.SceneLoader) {
                B.SceneLoader.ImportMesh('', '', currentGlbUrl, bScene, function () {
                  setStatus('🔥 Babylon.js PBR running live with .GLB!');
                }, null, function () {
                  const sph = B.MeshBuilder.CreateTorusKnot('k', { radius: 1, tube: 0.32, radialSegments: 128 }, bScene);
                  const mat = new B.PBRMaterial('p', bScene);
                  mat.albedoColor = new B.Color3(0.98, 0.45, 0.09); mat.metallic = 0.85; mat.roughness = 0.18;
                  sph.material = mat;
                  setStatus('🔥 Babylon.js PBR running live!');
                });
              }
              engine.runRenderLoop(function () { if (altLayer.style.display !== 'none') bScene.render(); });
            } catch (err) {
              exitAltEngine();
              setStatus('Babylon.js requires internet for first load — switched back to offline Three.js PBR.');
            }
          }
          if (window.BABYLON) { bootBabylon(); }
          else {
            const sc1 = document.createElement('script');
            sc1.src = 'https://cdn.babylonjs.com/babylon.js';
            sc1.onload = function () {
              const sc2 = document.createElement('script');
              sc2.src = 'https://cdn.babylonjs.com/loaders/babylonjs.loaders.min.js';
              sc2.onload = bootBabylon;
              sc2.onerror = bootBabylon;
              document.head.appendChild(sc2);
            };
            sc1.onerror = function () {
              exitAltEngine();
              setStatus('Babylon.js CDN unreachable offline — running Three.js 60–120Hz PBR.');
            };
            document.head.appendChild(sc1);
          }
        }
      }

      // =========================================================================
      // 1-TAP ULTRA-REALISTIC CAMERA AR VISION (Transparent Ground Shadow + Real Room)
      // =========================================================================
      let arStream = null;
      async function toggleArVision() {
        const btn = document.getElementById('btn-ar');
        if (arActive) {
          arActive = false;
          btn.classList.remove('ar-active');
          if (arStream) {
            arStream.getTracks().forEach(function (t) { t.stop(); });
            arStream = null;
          }
          arVideo.srcObject = null;
          arVideo.style.display = 'none';
          arReticle.style.display = 'none';
          applyHdriScenery(activeHdri);
          setStatus('Exited AR Vision — back in 360° Studio.');
          return;
        }
        exitAltEngine();
        if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
          window.parent.postMessage({ type: 'jarvis-launch-ar', glbUrl: currentGlbUrl, title: currentTitle }, '*');
          setStatus('Opening Native Google ARCore Scene Viewer…');
          return;
        }
        try {
          setStatus('📱 Starting Real-World AR Camera Vision…');
          arStream = await navigator.mediaDevices.getUserMedia({
            video: { facingMode: { ideal: 'environment' }, width: { ideal: 1280 }, height: { ideal: 720 } },
            audio: false
          });
          arVideo.srcObject = arStream;
          arVideo.style.display = 'block';
          arReticle.style.display = 'block';
          setTimeout(function () { arReticle.style.display = 'none'; }, 2800);
          arActive = true;
          btn.classList.add('ar-active');
          scene.background = null;
          plazaFloor.visible = false;
          shadowCatcher.visible = true;
          renderer.setClearColor(0x000000, 0);
          controls.autoRotate = false;
          document.getElementById('btn-spin').classList.remove('active');
          setStatus('📱 REAL-WORLD AR ACTIVE! Pinch to scale, drag to rotate & open doors/bonnet right in your room!');
        } catch (err) {
          setStatus('Camera permission needed for Live AR Vision — allow Camera and tap 📱 AR again (or tap 🥽 Native ARCore).');
        }
      }

      // =========================================================================
      // 🎬 1-TAP 60 FPS 360° TURNTABLE VIDEO RECORDER (Canvas MediaRecorder)
      // =========================================================================
      let recorder = null;
      let recChunks = [];
      let recTimer = null;
      let recSec = 0;

      function toggleRecord360() {
        const btn = document.getElementById('btn-rec');
        if (recorder && recorder.state === 'recording') {
          recorder.stop();
          return;
        }
        if (typeof canvas.captureStream !== 'function' || typeof MediaRecorder === 'undefined') {
          setStatus('Video recording not supported on this WebView — use 📸 PNG capture.');
          return;
        }
        exitAltEngine();
        try {
          const stream = canvas.captureStream(60);
          const mime = MediaRecorder.isTypeSupported('video/webm;codecs=vp9') ? 'video/webm;codecs=vp9'
            : MediaRecorder.isTypeSupported('video/webm') ? 'video/webm' : '';
          recChunks = [];
          recorder = mime ? new MediaRecorder(stream, { mimeType: mime, videoBitsPerSecond: 6000000 }) : new MediaRecorder(stream);
          recorder.ondataavailable = function (e) { if (e.data && e.data.size > 0) recChunks.push(e.data); };
          recorder.onstop = function () {
            clearInterval(recTimer);
            btn.classList.remove('rec-active');
            btn.textContent = '🎬 Rec';
            statusDot.classList.remove('rec');
            const blob = new Blob(recChunks, { type: mime || 'video/webm' });
            const reader = new FileReader();
            reader.onloadend = function () {
              window.parent.postMessage({
                type: 'jarvis-canvas-video',
                dataUrl: String(reader.result || ''),
                filename: currentTitle.toLowerCase().replace(/[^a-z0-9]+/g, '-') + '-360.webm'
              }, '*');
            };
            reader.readAsDataURL(blob);
            setStatus('🎬 60 FPS 360° Video recorded! Choose where to save on your phone.');
          };
          controls.autoRotate = true;
          controls.autoRotateSpeed = 2.6;
          document.getElementById('btn-spin').classList.add('active');
          recSec = 0;
          recorder.start(250);
          btn.classList.add('rec-active');
          statusDot.classList.add('rec');
          btn.textContent = '⏹ 0s';
          setStatus('🎬 Recording smooth 60 FPS 360° showcase (auto-stops at 8s or tap ⏹)…');
          recTimer = setInterval(function () {
            recSec++;
            btn.textContent = '⏹ ' + recSec + 's';
            if (carRig && recSec === 2) { carRig.doors.fl = true; carRig.doors.fr = true; carRig.doors.hood = true; }
            if (carRig && recSec === 5) { carRig.doors.trunk = true; }
            if (recSec >= 8 && recorder && recorder.state === 'recording') recorder.stop();
          }, 1000);
        } catch (err) {
          setStatus('Could not start 60 FPS video capture.');
        }
      }

      // =========================================================================
      // BRIDGE CALLS TO ANDROID (Sketchfab Live Search + Meshy/Tripo/Rodin/3D AI Studio)
      // =========================================================================
      const pendingBridge = {};
      function callAndroid3d(action, payload) {
        return new Promise(function (resolve) {
          const reqId = 'r3d-' + Date.now() + '-' + Math.random().toString(36).slice(2, 7);
          pendingBridge[reqId] = resolve;
          window.parent.postMessage({ type: 'jarvis-3d-bridge', reqId: reqId, action: action, payload: payload || {} }, '*');
          setTimeout(function () {
            if (pendingBridge[reqId]) {
              delete pendingBridge[reqId];
              resolve({ ok: false, message: 'Timed out waiting for 3D provider.' });
            }
          }, 75000);
        });
      }
      window.addEventListener('message', function (ev) {
        const d = ev.data;
        if (d && d.type === 'jarvis-3d-bridge-result' && d.reqId && pendingBridge[d.reqId]) {
          const fn = pendingBridge[d.reqId];
          delete pendingBridge[d.reqId];
          fn(d.result || {});
        }
      });

      function renderSketchfabCards(items) {
        sfResultsEl.replaceChildren();
        if (!Array.isArray(items) || !items.length) return;
        items.forEach(function (item) {
          const card = document.createElement('div');
          card.className = 'sf-card';
          if (item.thumb) {
            const img = document.createElement('img');
            img.src = item.thumb;
            img.alt = item.name || '3D Model';
            card.appendChild(img);
          }
          const st = document.createElement('strong'); st.textContent = item.name || 'Sketchfab Model';
          const sm = document.createElement('small'); sm.textContent = 'by ' + (item.author || 'Creator');
          const row = document.createElement('div'); row.className = 'row'; row.style.marginTop = '3px';
          const vBtn = document.createElement('button');
          vBtn.type = 'button'; vBtn.className = 'btn-mini'; vBtn.textContent = '360° View';
          vBtn.onclick = function () {
            if (!item.viewerUrl) return;
            altLayer.replaceChildren();
            altLayer.style.display = 'block';
            const ifr = document.createElement('iframe');
            ifr.src = item.viewerUrl;
            ifr.allow = 'autoplay; fullscreen; xr-spatial-tracking';
            altLayer.appendChild(ifr);
            engineChip.textContent = 'Sketchfab 360°';
            modePill.textContent = item.name || 'Sketchfab';
            setStatus('Loaded Sketchfab Interactive 360°: ' + (item.name || 'Model'));
          };
          const gBtn = document.createElement('button');
          gBtn.type = 'button'; gBtn.className = 'primary'; gBtn.textContent = '.GLB';
          gBtn.onclick = async function () {
            setStatus('Fetching direct .GLB from Sketchfab…');
            const res = await callAndroid3d('sketchfab_glb', { uid: item.uid });
            if (res && res.ok && res.glbUrl) {
              loadGlbUrl(res.glbUrl, item.name || 'Sketchfab Model');
            } else if (res && res.viewerUrl) {
              vBtn.click();
              setStatus(res.message || 'Opened Sketchfab 360° Viewer.');
            } else {
              setStatus((res && res.message) || 'Could not fetch Sketchfab .GLB.');
            }
          };
          row.append(vBtn, gBtn);
          card.append(st, sm, row);
          sfResultsEl.appendChild(card);
        });
      }

      document.getElementById('ai3d-go').addEventListener('click', async function () {
        const prompt = document.getElementById('ai3d-prompt').value.trim();
        const engine = document.getElementById('ai3d-engine').value;
        if (!prompt) { setStatus('Type what 3D object or landmark you want (e.g. Eiffel Tower, Lamborghini Urus).'); return; }
        // Instant built-in articulated showcase check
        const low = prompt.toLowerCase();
        if (low.indexOf('eiffel') >= 0 || low.indexOf('আইফেল') >= 0) loadShowcase('eiffel');
        else if (low.indexOf('taj') >= 0 || low.indexOf('তাজমহল') >= 0) loadShowcase('taj');
        else if (low.indexOf('v8') >= 0 || low.indexOf('engine') >= 0) loadShowcase('v8');
        else if (low.indexOf('urus') >= 0 || low.indexOf('lamborghini') >= 0) loadShowcase('urus');

        setStatus('⏳ Querying ' + engine.toUpperCase() + ' for “' + prompt + '”…');
        const res = await callAndroid3d(engine === 'sketchfab' ? 'sketchfab_search' : 'generate_3d', { query: prompt, prompt: prompt, engine: engine });
        if (res && Array.isArray(res.items) && res.items.length) {
          renderSketchfabCards(res.items);
          // Same-to-same real look: immediately open the best-ranked real
          // model in the photoreal 360 viewer (orbit/zoom), cards switch.
          const best = res.items[0];
          if (best && best.viewerUrl && !/eiffel|taj|urus|lamborghini|v8/i.test(prompt)) {
            altLayer.replaceChildren();
            altLayer.style.display = 'block';
            const ifr = document.createElement('iframe');
            ifr.src = best.viewerUrl;
            ifr.allow = 'autoplay; fullscreen; xr-spatial-tracking';
            altLayer.appendChild(ifr);
            engineChip.textContent = 'Real 3D · Photoreal';
            modePill.textContent = best.name || prompt;
            setStatus('আসল 3D model লোড হয়েছে: ' + (best.name || prompt) + ' — ঘুরিয়ে/zoom করে দেখো। অন্য model নিচের card থেকে বাছো।');
          }
        }
        if (res && res.glbUrl && (res.mode === 'khronos_catalog' || res.mode === 'articulated_showcase')) {
          loadGlbUrl(res.glbUrl, prompt);
        }
        if (res && res.message) setStatus(res.message);
        else if (!res || (!res.items || !res.items.length) && !res.glbUrl) {
          setStatus('“' + prompt + '”-এর আসল 3D model খুঁজে পেলাম না। অন্য নামে আবার চেষ্টা করো।');
        }
      });

      document.getElementById('ai3d-native-ar').addEventListener('click', function () {
        window.parent.postMessage({ type: 'jarvis-launch-ar', glbUrl: currentGlbUrl, title: currentTitle }, '*');
        setStatus('🥽 Launching Native Google ARCore Scene Viewer…');
      });

      // Gaussian Splat Cloud Builder + ASCII .PLY Parser
      function createSplatSprite() {
        const c = document.createElement('canvas'); c.width = 64; c.height = 64;
        const ctx = c.getContext('2d');
        const grad = ctx.createRadialGradient(32, 32, 2, 32, 32, 30);
        grad.addColorStop(0, 'rgba(255,255,255,1)');
        grad.addColorStop(0.45, 'rgba(255,255,255,0.65)');
        grad.addColorStop(1, 'rgba(255,255,255,0)');
        ctx.fillStyle = grad; ctx.fillRect(0, 0, 64, 64);
        return new THREE.CanvasTexture(c);
      }
      const splatTex = createSplatSprite();

      function mountPointCloud(positions, colors, label) {
        exitAltEngine();
        carBar.style.display = 'none';
        clearCurrent();
        const geo = new THREE.BufferGeometry();
        geo.setAttribute('position', new THREE.Float32BufferAttribute(positions, 3));
        geo.setAttribute('color', new THREE.Float32BufferAttribute(colors, 3));
        splatPointsMat = new THREE.PointsMaterial({
          size: Number(document.getElementById('splat-size').value) * 0.018,
          map: splatTex, vertexColors: true, transparent: true, alphaTest: 0.04, depthWrite: false
        });
        const g = new THREE.Group();
        g.add(new THREE.Points(geo, splatPointsMat));
        normalizeAndMount(g, (positions.length / 3).toLocaleString() + ' splats', 3.4);
        modePill.textContent = '3D Gaussian Splat';
        setStatus('☁️ Gaussian Splat Cloud Active: ' + label);
      }

      function buildProceduralSplat(kind) {
        const pos = [], col = [], count = 20000;
        for (let i = 0; i < count; i++) {
          let x = 0, y = 0, z = 0, r = 0.98, g = 0.45, b = 0.09;
          if (kind === 'eiffel') {
            const h = Math.random() * 5.8;
            const spread = Math.max(0.08, 1.35 * Math.pow(1 - h / 6.0, 1.55));
            const corner = i % 4;
            const sx = corner % 2 === 0 ? -1 : 1, sz = corner < 2 ? -1 : 1;
            x = sx * spread + (Math.random() - 0.5) * 0.25;
            z = sz * spread + (Math.random() - 0.5) * 0.25;
            y = h;
            r = 0.98; g = 0.72 - h * 0.05; b = 0.28;
          } else if (kind === 'car') {
            const p = Math.random();
            if (p < 0.5) { x = (Math.random() - 0.5) * 2.0; z = (Math.random() - 0.5) * 4.5; y = 0.42 + Math.random() * 0.55; }
            else if (p < 0.74) { x = (Math.random() - 0.5) * 1.55; z = (Math.random() - 0.4) * 2.0; y = 0.95 + Math.random() * 0.55; r = 0.78; g = 0.88; b = 0.98; }
            else {
              const wi = i % 4;
              const wx = wi % 2 === 0 ? -0.98 : 0.98, wz = wi < 2 ? -1.48 : 1.48;
              const a = Math.random() * Math.PI * 2, rad = 0.22 + Math.random() * 0.18;
              x = wx + (Math.random() - 0.5) * 0.28; y = 0.41 + Math.sin(a) * rad; z = wz + Math.cos(a) * rad;
              r = 0.2; g = 0.22; b = 0.28;
            }
          } else if (kind === 'jet') {
            if (Math.random() < 0.5) {
              z = (Math.random() - 0.5) * 5.2; const rad = Math.max(0.08, 0.42 * (1 - Math.abs(z) / 2.9));
              const a = Math.random() * Math.PI * 2; x = Math.cos(a) * rad; y = 1.0 + Math.sin(a) * rad * 0.8;
              r = 0.7; g = 0.8; b = 0.92;
            } else {
              x = (Math.random() - 0.5) * 4.2; z = 0.4 + Math.abs(x) * 0.55 + (Math.random() - 0.5) * 0.6; y = 0.95;
              r = 0.35; g = 0.68; b = 0.98;
            }
          } else {
            const t = Math.random() * Math.PI * 8, rad = 0.2 + (t / (Math.PI * 8)) * 2.3;
            x = Math.cos(t) * rad + (Math.random() - 0.5) * 0.35; z = Math.sin(t) * rad + (Math.random() - 0.5) * 0.35;
            y = 1.0 + (Math.random() - 0.5) * 0.55;
            r = 0.45 + 0.5 * Math.sin(t * 0.5); g = 0.55 + 0.4 * Math.cos(t * 0.4); b = 0.98;
          }
          pos.push(x, y, z); col.push(r, g, b);
        }
        mountPointCloud(pos, col, kind.toUpperCase() + ' (20K Splats)');
      }

      function parseAsciiPly(text, filename) {
        const lines = text.split(/\\r?\\n/);
        let inHeader = true; const pos = [], col = [];
        for (let i = 0; i < lines.length; i++) {
          const line = lines[i].trim();
          if (inHeader) { if (line === 'end_header') inHeader = false; continue; }
          if (!line) continue;
          const parts = line.split(/\\s+/);
          if (parts.length < 3) continue;
          const x = parseFloat(parts[0]), y = parseFloat(parts[1]), z = parseFloat(parts[2]);
          if (!Number.isFinite(x) || !Number.isFinite(y) || !Number.isFinite(z)) continue;
          pos.push(x, y, z);
          if (parts.length >= 6) {
            let r = parseFloat(parts[3]), g = parseFloat(parts[4]), b = parseFloat(parts[5]);
            if (r > 1 || g > 1 || b > 1) { r /= 255; g /= 255; b /= 255; }
            col.push(r, g, b);
          } else col.push(0.45, 0.82, 1.0);
          if (pos.length >= 180000) break;
        }
        if (!pos.length) { setStatus('Could not parse ASCII .PLY vertices.'); return; }
        mountPointCloud(pos, col, filename);
      }

      // Build Showroom & .GLB Gallery Buttons
      GALLERY.forEach(function (a, idx) {
        const btn = document.createElement('button');
        btn.type = 'button';
        btn.className = 'asset-btn' + (idx === 0 ? ' active' : '');
        const st = document.createElement('strong'); st.textContent = a.name;
        const sm = document.createElement('small'); sm.textContent = a.sub;
        btn.append(st, sm);
        btn.addEventListener('click', function () {
          Array.from(galleryEl.children).forEach(function (c) { c.classList.remove('active'); });
          btn.classList.add('active');
          if (a.type === 'showcase') loadShowcase(a.id);
          else loadGlbUrl(a.url, a.name);
        });
        galleryEl.appendChild(btn);
      });

      // Car Articulation Controls (4 Doors + Bonnet + Backdoor + LEDs + Paint + Cameras)
      function syncDoorButtons() {
        if (!carRig) return;
        document.getElementById('car-fl').classList.toggle('active', carRig.doors.fl);
        document.getElementById('car-fr').classList.toggle('active', carRig.doors.fr);
        document.getElementById('car-rl').classList.toggle('active', carRig.doors.rl);
        document.getElementById('car-rr').classList.toggle('active', carRig.doors.rr);
        document.getElementById('car-hood').classList.toggle('active', carRig.doors.hood);
        document.getElementById('car-trunk').classList.toggle('active', carRig.doors.trunk);
        const allOpen = carRig.doors.fl && carRig.doors.fr && carRig.doors.rl && carRig.doors.rr;
        const allBtn = document.getElementById('car-all-doors');
        allBtn.classList.toggle('active', allOpen);
        allBtn.textContent = allOpen ? '🚪 Close All Doors' : '🚪 Open All Doors';
      }
      ['fl', 'fr', 'rl', 'rr', 'hood', 'trunk'].forEach(function (k) {
        document.getElementById('car-' + k).addEventListener('click', function () {
          if (!carRig) return;
          carRig.doors[k] = !carRig.doors[k];
          syncDoorButtons();
        });
      });
      document.getElementById('car-all-doors').addEventListener('click', function () {
        if (!carRig) return;
        const open = !(carRig.doors.fl && carRig.doors.fr && carRig.doors.rl && carRig.doors.rr);
        carRig.doors.fl = carRig.doors.fr = carRig.doors.rl = carRig.doors.rr = open;
        syncDoorButtons();
      });
      document.getElementById('car-lights').addEventListener('click', function (e) {
        if (!carRig) return;
        carRig.lightsOn = !carRig.lightsOn;
        carRig.drlMat.emissiveIntensity = carRig.lightsOn ? 3.2 : 0.0;
        carRig.tailMat.emissiveIntensity = carRig.lightsOn ? 3.0 : 0.0;
        e.currentTarget.classList.toggle('active', carRig.lightsOn);
      });
      document.querySelectorAll('.swatch').forEach(function (sw) {
        sw.addEventListener('click', function () {
          if (!carRig) return;
          document.querySelectorAll('.swatch').forEach(function (s) { s.classList.remove('active'); });
          sw.classList.add('active');
          carRig.paintMat.color.set(sw.dataset.paint);
          carRig.caliperMat.color.set(sw.dataset.paint);
        });
      });
      document.querySelectorAll('[data-cam]').forEach(function (cb) {
        cb.addEventListener('click', function () {
          controls.autoRotate = false;
          document.getElementById('btn-spin').classList.remove('active');
          const c = cb.dataset.cam;
          if (c === 'ext') { camera.position.set(4.1, 1.85, 4.6); controls.target.set(0, 0.72, 0); }
          if (c === 'int') { camera.position.set(0.0, 1.02, 0.35); controls.target.set(0, 0.85, -0.95); }
          if (c === 'engine') {
            if (carRig) { carRig.doors.hood = true; syncDoorButtons(); }
            camera.position.set(0.0, 2.05, -3.2); controls.target.set(0, 0.72, -1.2);
          }
        });
      });

      // Tabs, HDRI, Explode, Engine Switcher, Topbar Buttons
      document.querySelectorAll('.tab').forEach(function (tab) {
        tab.addEventListener('click', function () {
          document.querySelectorAll('.tab').forEach(function (t) { t.classList.remove('active'); });
          document.querySelectorAll('.pane').forEach(function (p) { p.classList.remove('active'); });
          tab.classList.add('active');
          const pane = document.getElementById(tab.dataset.pane);
          if (pane) pane.classList.add('active');
        });
      });
      document.querySelectorAll('[data-hdri]').forEach(function (btn) {
        btn.addEventListener('click', function () {
          document.querySelectorAll('[data-hdri]').forEach(function (b) { b.classList.remove('active'); });
          btn.classList.add('active');
          applyHdriScenery(btn.dataset.hdri);
          setStatus('🌍 360° HDRI Scenery updated: ' + btn.textContent);
        });
      });
      document.querySelectorAll('[data-render]').forEach(function (btn) {
        btn.addEventListener('click', function () { switchRenderEngine(btn.dataset.render); });
      });
      document.getElementById('explode-slider').addEventListener('input', function (e) {
        applyExplode(Number(e.target.value));
      });
      document.getElementById('btn-xray').addEventListener('click', function (e) {
        applyXray(!xrayOn);
        e.currentTarget.classList.toggle('active', xrayOn);
      });
      document.getElementById('splat-car').addEventListener('click', function () { buildProceduralSplat('car'); });
      document.getElementById('splat-eiffel').addEventListener('click', function () { buildProceduralSplat('eiffel'); });
      document.getElementById('splat-jet').addEventListener('click', function () { buildProceduralSplat('jet'); });
      document.getElementById('splat-galaxy').addEventListener('click', function () { buildProceduralSplat('nebula'); });
      document.getElementById('splat-size').addEventListener('input', function (e) {
        if (splatPointsMat) splatPointsMat.size = Number(e.target.value) * 0.018;
      });
      document.getElementById('btn-spin').addEventListener('click', function (e) {
        controls.autoRotate = !controls.autoRotate;
        e.currentTarget.classList.toggle('active', controls.autoRotate);
      });
      document.getElementById('btn-rec').addEventListener('click', toggleRecord360);
      document.getElementById('btn-ar').addEventListener('click', toggleArVision);
      document.getElementById('btn-wire').addEventListener('click', function (e) {
        wireframeOn = !wireframeOn;
        e.currentTarget.classList.toggle('active', wireframeOn);
        if (currentRoot) currentRoot.traverse(function (o) { if (o.isMesh && o.material) o.material.wireframe = wireframeOn; });
      });
      document.getElementById('btn-grid').addEventListener('click', function () { grid.visible = !grid.visible; });
      document.getElementById('btn-reset').addEventListener('click', function () { camera.position.set(4.1, 1.85, 4.6); controls.target.set(0, 0.72, 0); });
      document.getElementById('btn-toggle').addEventListener('click', function (e) {
        drawerEl.classList.toggle('collapsed');
        e.currentTarget.textContent = drawerEl.classList.contains('collapsed') ? 'Show' : 'Hide';
      });
      document.getElementById('btn-shot').addEventListener('click', function () {
        renderer.render(scene, camera);
        window.parent.postMessage({ type: 'jarvis-canvas-screenshot', dataUrl: canvas.toDataURL('image/png'), filename: 'jarvis-3d-studio.png' }, '*');
        setStatus('📸 HD PNG sent to device!');
      });
      document.getElementById('load-url-btn').addEventListener('click', function () {
        const u = document.getElementById('custom-url').value.trim();
        if (!/^https:\\/\\//i.test(u)) { setStatus('Enter a valid https:// .glb or .gltf URL.'); return; }
        loadGlbUrl(u, 'Custom URL');
      });
      document.getElementById('pick-glb-btn').addEventListener('click', function () { fileInput.click(); });
      document.getElementById('pick-ply-btn').addEventListener('click', function () { fileInput.click(); });
      fileInput.addEventListener('change', function (e) {
        const file = e.target.files && e.target.files[0];
        if (!file) return;
        if (/\\.ply$/i.test(file.name)) file.text().then(function (txt) { parseAsciiPly(txt, file.name); });
        else loadGlbUrl(URL.createObjectURL(file), file.name);
      });

      window.addEventListener('resize', function () {
        const w = window.innerWidth, h = Math.max(1, window.innerHeight);
        camera.aspect = w / h; camera.updateProjectionMatrix();
        renderer.setSize(w, h, false);
      });

      // Boot straight into the 60-120Hz Articulated Lamborghini Urus Plaza Showroom!
      loadShowcase('urus');

      let last = performance.now(), frames = 0, fpsAcc = 0, simT = 0;
      function animate(now) {
        requestAnimationFrame(animate);
        const dt = Math.min((now - last) / 1000, 0.05);
        last = now; simT += dt;
        frames++; fpsAcc += dt;
        if (fpsAcc >= 0.5) {
          fpsEl.textContent = Math.round(frames / fpsAcc) + ' FPS';
          frames = 0; fpsAcc = 0;
        }
        // Smooth 60-120Hz door, bonnet & backdoor hinge easing
        if (carRig) {
          const ease = Math.min(1, dt * 7.5);
          const p = carRig.pivots, d = carRig.doors;
          p.fl.rotation.y += ((d.fl ? -1.12 : 0) - p.fl.rotation.y) * ease;
          p.fr.rotation.y += ((d.fr ? 1.12 : 0) - p.fr.rotation.y) * ease;
          p.rl.rotation.y += ((d.rl ? -1.02 : 0) - p.rl.rotation.y) * ease;
          p.rr.rotation.y += ((d.rr ? 1.02 : 0) - p.rr.rotation.y) * ease;
          p.hood.rotation.x += ((d.hood ? 0.72 : 0) - p.hood.rotation.x) * ease;
          p.trunk.rotation.x += ((d.trunk ? -1.15 : 0) - p.trunk.rotation.x) * ease;
        }
        // Live V8 Engine Piston & Crankshaft Motion
        if (v8Rig) {
          v8Rig.crank.rotation.z = simT * 6.5;
          for (let i = 0; i < v8Rig.pistons.length; i++) {
            const pt = v8Rig.pistons[i];
            pt.head.position.y = 0.42 + Math.sin(simT * 6.5 + pt.phase) * 0.22;
          }
        }
        if (mixer) mixer.update(dt);
        controls.update();
        if (altLayer.style.display === 'none') renderer.render(scene, camera);
      }
      requestAnimationFrame(animate);
    })();
  </script>
</body>
</html>`;

/**
 * Studio HTML that immediately searches for a real model of `query` and
 * auto-opens the best result — used when the user asks in chat/Live for a
 * realistic 3D model, so no code is ever written for such requests.
 */
export function buildReal3DStudioHtml(query: string): string {
  const q = (query || '').trim();
  if (!q) return REAL_3D_PBR_GLB_STUDIO_HTML;
  const bootstrap = `<script>(function(){var q=${JSON.stringify(q)};function go(){var tab=document.querySelector('[data-pane="pane-ai3d"]');if(tab)tab.click();var input=document.getElementById('ai3d-prompt');var btn=document.getElementById('ai3d-go');if(input&&btn){input.value=q;btn.click();}else{setTimeout(go,400);}}if(document.readyState==='loading'){document.addEventListener('DOMContentLoaded',function(){setTimeout(go,500);});}else{setTimeout(go,500);}})();</script>`;
  return REAL_3D_PBR_GLB_STUDIO_HTML.replace('</body>', bootstrap + '</body>');
}
