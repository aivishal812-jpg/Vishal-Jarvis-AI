/**
 * Photorealistic Interactive 3D Model & Pro 360° Inspection Studio.
 * Self-contained single-file HTML5 + Three.js r180 AAA engine featuring:
 * - Hyper-detailed procedural Matte-Black Futuristic Sports Car (Extrude/Lathe/Tube assemblies)
 * - Zero-external-image Procedural Canvas PBR TextureFactory (Brushed Metal, 2x2 Carbon, Leather, Knurling, Gauge)
 * - PMREM RoomEnvironment IBL + Rotatable 3-Point Rig + 4 Lighting Presets + ACESFilmic + UnrealBloomPass
 * - Built-in .GLB/.GLTF + Draco Loader with Drag-and-Drop, Auto-Scale/Ground, AnimationMixer & Disposal
 * - 4-Tab Collapsible Glassmorphic HUD: Exploded View, X/Y/Z Cross-Section Slicer, 5 Diagnostic Modes,
 *   7 Color Swatches, 3 Surface Finishes, Raycaster Part Inspector + Focus Zoom, Grid/BBox, Telemetry & HD PNG Export.
 */

export const PRO_3D_INSPECTION_STUDIO_HTML = `<!doctype html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
  <title>Pro 360° Photorealistic 3D Inspection Studio</title>
  <style>
    * { box-sizing: border-box; margin: 0; padding: 0; -webkit-tap-highlight-color: transparent; }
    html, body { width: 100%; height: 100%; overflow: hidden; background: #0b0e14; color: #e6edf7; font-family: system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif; }
    #viewport { position: fixed; inset: 0; width: 100%; height: 100%; touch-action: none; }
    #viewport canvas { display: block; width: 100%; height: 100%; touch-action: none; }

    /* Top Minimal Bar */
    .topbar {
      position: fixed; top: 10px; left: 10px; right: 10px; z-index: 20;
      display: flex; align-items: center; justify-content: space-between; gap: 8px; pointer-events: none;
    }
    .brand-pill, .top-actions {
      pointer-events: auto; display: flex; align-items: center; gap: 7px;
      background: rgba(11, 15, 24, 0.76); border: 1px solid rgba(148, 179, 224, 0.24);
      border-radius: 14px; padding: 6px 11px; backdrop-filter: blur(12px);
      box-shadow: 0 10px 28px rgba(0,0,0,0.42);
    }
    .brand-dot { width: 8px; height: 8px; border-radius: 50%; background: #38bdf8; box-shadow: 0 0 10px #38bdf8; }
    .brand-title { font-size: 12px; font-weight: 800; letter-spacing: 0.04em; color: #f1f5f9; }
    .brand-sub { font-size: 10px; color: #8da2c2; font-weight: 600; }
    .icon-btn {
      border: 1px solid rgba(148, 179, 224, 0.28); background: rgba(255,255,255,0.06); color: #e2e8f0;
      border-radius: 10px; padding: 6px 10px; font: 700 11px system-ui, sans-serif; cursor: pointer;
    }
    .icon-btn.primary { background: #2563eb; border-color: #60a5fa; color: #fff; }
    .icon-btn.active { background: rgba(56, 189, 248, 0.24); border-color: #38bdf8; color: #e0f2fe; }

    /* Collapsible Glassmorphic HUD Panel */
    .hud-panel {
      position: fixed; top: 58px; right: 10px; width: min(312px, calc(100vw - 20px));
      max-height: calc(100vh - 118px); display: flex; flex-direction: column; z-index: 22;
      background: rgba(10, 14, 23, 0.82); border: 1px solid rgba(148, 179, 224, 0.24);
      border-radius: 18px; backdrop-filter: blur(14px); box-shadow: 0 18px 46px rgba(0,0,0,0.55);
      overflow: hidden; transition: transform 0.22s ease, opacity 0.22s ease;
    }
    .hud-panel.collapsed { transform: translateX(112%); opacity: 0; pointer-events: none; }
    .tabs {
      display: grid; grid-template-columns: repeat(4, 1fr); gap: 4px; padding: 7px;
      border-bottom: 1px solid rgba(148, 179, 224, 0.16); background: rgba(255,255,255,0.02);
    }
    .tab-btn {
      border: 0; background: transparent; color: #94a3b8; border-radius: 10px; padding: 7px 4px;
      font: 700 11px system-ui, sans-serif; cursor: pointer;
    }
    .tab-btn.active { background: rgba(56, 189, 248, 0.2); color: #f8fafc; box-shadow: inset 0 0 0 1px rgba(56,189,248,0.45); }
    .tab-body { padding: 11px; overflow-y: auto; display: none; flex-direction: column; gap: 11px; }
    .tab-body.active { display: flex; }

    .sec-lbl {
      display: flex; justify-content: space-between; align-items: center;
      font-size: 10.5px; font-weight: 800; text-transform: uppercase; letter-spacing: 0.06em; color: #94a3b8;
    }
    .sec-lbl b { color: #38bdf8; font-family: ui-monospace, monospace; }
    .group { display: flex; flex-direction: column; gap: 6px; padding-bottom: 9px; border-bottom: 1px solid rgba(148,179,224,0.12); }
    .group:last-child { border-bottom: 0; padding-bottom: 0; }
    input[type="range"] { width: 100%; accent-color: #38bdf8; height: 22px; cursor: pointer; }
    .grid-2 { display: grid; grid-template-columns: 1fr 1fr; gap: 6px; }
    .grid-3 { display: grid; grid-template-columns: repeat(3, 1fr); gap: 5px; }
    .grid-4 { display: grid; grid-template-columns: repeat(4, 1fr); gap: 5px; }
    .pill-btn {
      border: 1px solid rgba(148, 179, 224, 0.22); background: rgba(255,255,255,0.05);
      color: #dbeafe; border-radius: 10px; padding: 7px 6px; font: 700 11px system-ui, sans-serif;
      cursor: pointer; text-align: center;
    }
    .pill-btn.active { background: #0284c7; border-color: #7dd3fc; color: #fff; }
    .pill-btn.warn { background: rgba(244, 63, 94, 0.18); border-color: rgba(251, 113, 133, 0.45); color: #fecdd3; }
    .swatches { display: flex; gap: 7px; flex-wrap: wrap; }
    .swatch {
      width: 28px; height: 28px; border-radius: 50%; border: 2px solid rgba(255,255,255,0.28);
      cursor: pointer; transition: transform 0.14s;
    }
    .swatch.active { transform: scale(1.16); border-color: #38bdf8; box-shadow: 0 0 0 2px rgba(56,189,248,0.45); }

    /* Stats Cards */
    .stat-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 6px; }
    .stat-card {
      background: rgba(255,255,255,0.04); border: 1px solid rgba(148,179,224,0.16);
      border-radius: 10px; padding: 7px 9px;
    }
    .stat-card small { display: block; font-size: 9.5px; color: #94a3b8; font-weight: 700; text-transform: uppercase; }
    .stat-card strong { font-size: 13.5px; color: #38bdf8; font-family: ui-monospace, monospace; }

    /* Raycaster Floating Inspector Card */
    .part-card {
      position: fixed; left: 10px; bottom: 58px; z-index: 21; width: min(275px, calc(100vw - 20px));
      background: rgba(10, 15, 25, 0.86); border: 1px solid rgba(56, 189, 248, 0.48);
      border-radius: 15px; padding: 10px 12px; backdrop-filter: blur(12px);
      box-shadow: 0 14px 34px rgba(0,0,0,0.5); display: none; flex-direction: column; gap: 5px;
    }
    .part-card.show { display: flex; }
    .part-head { display: flex; justify-content: space-between; align-items: center; gap: 8px; }
    .part-title { font-size: 13px; font-weight: 800; color: #f8fafc; }
    .part-meta { font-size: 11px; color: #94a3b8; line-height: 1.4; }
    .part-actions { display: flex; gap: 6px; margin-top: 4px; }

    /* Bottom Quick Camera Strip */
    .cam-strip {
      position: fixed; left: 50%; bottom: 10px; transform: translateX(-50%); z-index: 20;
      display: flex; gap: 5px; padding: 5px 7px; border-radius: 999px; max-width: calc(100vw - 20px); overflow-x: auto;
      background: rgba(11, 15, 24, 0.78); border: 1px solid rgba(148,179,224,0.22); backdrop-filter: blur(12px);
    }
    .cam-btn {
      border: 0; background: transparent; color: #cbd5e1; border-radius: 999px; padding: 6px 10px;
      font: 700 11px system-ui, sans-serif; cursor: pointer; white-space: nowrap;
    }
    .cam-btn.active { background: #0284c7; color: #fff; }

    /* Bounding Box Dimension Badge */
    .bbox-badge {
      position: fixed; left: 10px; top: 58px; z-index: 19; display: none;
      background: rgba(10, 15, 25, 0.8); border: 1px solid rgba(56, 189, 248, 0.36);
      border-radius: 10px; padding: 5px 9px; font: 700 11px ui-monospace, monospace; color: #7dd3fc;
    }
    .bbox-badge.show { display: block; }

    /* Drop Overlay & Diagnostic Error */
    .drop-overlay {
      position: fixed; inset: 0; z-index: 40; display: none; align-items: center; justify-content: center;
      background: rgba(2, 132, 199, 0.25); backdrop-filter: blur(6px); border: 3px dashed #38bdf8;
      font: 800 18px system-ui, sans-serif; color: #fff;
    }
    .drop-overlay.show { display: flex; }
    .toast {
      position: fixed; left: 50%; top: 58px; transform: translateX(-50%); z-index: 35;
      background: rgba(15, 23, 42, 0.92); border: 1px solid #38bdf8; color: #e0f2fe;
      padding: 7px 14px; border-radius: 999px; font: 700 11.5px system-ui, sans-serif;
      opacity: 0; pointer-events: none; transition: opacity 0.22s;
    }
    .toast.show { opacity: 1; }
    .hud-hidden .topbar, .hud-hidden .hud-panel, .hud-hidden .cam-strip, .hud-hidden .part-card, .hud-hidden .bbox-badge {
      opacity: 0; pointer-events: none;
    }
    .restore-hud {
      position: fixed; top: 10px; right: 10px; z-index: 30; display: none;
    }
    .hud-hidden .restore-hud { display: block; }
  </style>
  <script src="https://appassets.androidplatform.net/assets/canvas-three.js"></script>
</head>
<body>
  <div id="viewport"></div>
  <div id="dropOverlay" class="drop-overlay">Drop .GLB or .GLTF 3D Model Here</div>
  <div id="toast" class="toast"></div>
  <div id="bboxBadge" class="bbox-badge"></div>
  <button id="restoreHudBtn" class="icon-btn primary restore-hud">Show HUD (H)</button>

  <div class="topbar">
    <div class="brand-pill">
      <span class="brand-dot"></span>
      <div>
        <div class="brand-title" id="modelTitle">V-APEX HYPERCAR 3D</div>
        <div class="brand-sub" id="fpsMini">60 FPS · PBR Studio</div>
      </div>
    </div>
    <div class="top-actions">
      <button id="shotTopBtn" class="icon-btn" title="Save HD PNG">📸 PNG</button>
      <button id="toggleHudBtn" class="icon-btn primary">Controls ▾</button>
    </div>
  </div>

  <aside id="hudPanel" class="hud-panel">
    <div class="tabs">
      <button class="tab-btn active" data-tab="inspect">Inspect</button>
      <button class="tab-btn" data-tab="style">Style</button>
      <button class="tab-btn" data-tab="lights">Lights</button>
      <button class="tab-btn" data-tab="stats">Stats/IO</button>
    </div>

    <!-- TAB 1: INSPECT -->
    <div class="tab-body active" id="tab-inspect">
      <div class="group">
        <div class="sec-lbl"><span>Exploded View</span><b id="explodeVal">0%</b></div>
        <input id="explodeSlider" type="range" min="0" max="100" value="0">
      </div>

      <div class="group">
        <div class="sec-lbl"><span>Cross-Section Slicer</span><b id="sliceVal">OFF</b></div>
        <div class="grid-4">
          <button class="pill-btn active" data-slice="off">Off</button>
          <button class="pill-btn" data-slice="x">X</button>
          <button class="pill-btn" data-slice="y">Y</button>
          <button class="pill-btn" data-slice="z">Z</button>
        </div>
        <input id="sliceSlider" type="range" min="-100" max="100" value="100" disabled>
      </div>

      <div class="group">
        <div class="sec-lbl"><span>Diagnostic Mode</span></div>
        <div class="grid-2">
          <button class="pill-btn active" data-diag="pbr">PBR Realistic</button>
          <button class="pill-btn" data-diag="wire">Wireframe</button>
          <button class="pill-btn" data-diag="clay">Clay / Matte</button>
          <button class="pill-btn" data-diag="normal">Normals</button>
          <button class="pill-btn" data-diag="xray" style="grid-column:span 2">X-Ray Ghost</button>
        </div>
      </div>

      <div class="group">
        <div class="sec-lbl"><span>Turntable &amp; Helpers</span><b id="spinVal">1.0×</b></div>
        <div class="grid-3">
          <button id="spinBtn" class="pill-btn active">Auto-Spin</button>
          <button id="gridBtn" class="pill-btn active">Scale Grid</button>
          <button id="bboxBtn" class="pill-btn">3D Bounds</button>
        </div>
        <input id="spinSlider" type="range" min="2" max="30" value="10">
      </div>
    </div>

    <!-- TAB 2: STYLE -->
    <div class="tab-body" id="tab-style">
      <div class="group">
        <div class="sec-lbl"><span>Primary Paint Color</span><b id="colorName">Obsidian Black</b></div>
        <div class="swatches" id="swatchRow"></div>
      </div>

      <div class="group">
        <div class="sec-lbl"><span>Surface Finish</span></div>
        <div class="grid-3">
          <button class="pill-btn" data-finish="gloss">Gloss Metal</button>
          <button class="pill-btn active" data-finish="matte">Satin Matte</button>
          <button class="pill-btn" data-finish="chrome">Raw Chrome</button>
        </div>
      </div>

      <div class="group">
        <div class="sec-lbl"><span>Vehicle Lighting</span></div>
        <button id="emissiveBtn" class="pill-btn active">💡 LED Headlights &amp; Cluster: ON</button>
      </div>
    </div>

    <!-- TAB 3: LIGHTS -->
    <div class="tab-body" id="tab-lights">
      <div class="group">
        <div class="sec-lbl"><span>Studio Environment Preset</span></div>
        <div class="grid-2">
          <button class="pill-btn active" data-env="studio">Clean Studio</button>
          <button class="pill-btn" data-env="night">Dramatic Night</button>
          <button class="pill-btn" data-env="sunset">Golden Sunset</button>
          <button class="pill-btn" data-env="blueprint">Tech Blueprint</button>
        </div>
      </div>

      <div class="group">
        <div class="sec-lbl"><span>World-Taste Outdoor Biomes</span><b id="wtBadge">OFF</b></div>
        <div class="grid-2">
          <button class="pill-btn" data-wt="golden-hour-valley">Golden Valley</button>
          <button class="pill-btn" data-wt="alpine-dawn">Alpine Dawn</button>
          <button class="pill-btn" data-wt="mediterranean-noon">Med Noon</button>
          <button class="pill-btn" data-wt="neon-rain-tokyo">Neon Tokyo</button>
          <button class="pill-btn" data-wt="mojave-canyon">Mojave Canyon</button>
          <button class="pill-btn" data-wt="arctic-aurora">Arctic Aurora</button>
        </div>
      </div>

      <div class="group">
        <div class="sec-lbl"><span>Light Rig Rotation</span><b id="lightRotVal">0°</b></div>
        <input id="lightRotSlider" type="range" min="0" max="360" value="0">
      </div>

      <div class="group">
        <div class="sec-lbl"><span>ACES Exposure</span><b id="expVal">1.15</b></div>
        <input id="expSlider" type="range" min="50" max="200" value="115">
      </div>

      <div class="group">
        <div class="sec-lbl"><span>Post-Processing</span></div>
        <button id="bloomBtn" class="pill-btn active">✨ Unreal Bloom: ON</button>
      </div>
    </div>

    <!-- TAB 4: STATS / IO -->
    <div class="tab-body" id="tab-stats">
      <div class="group">
        <div class="sec-lbl"><span>Live WebGL Telemetry</span></div>
        <div class="stat-grid">
          <div class="stat-card"><small>Frame Rate</small><strong id="statFps">60 FPS</strong></div>
          <div class="stat-card"><small>Triangles</small><strong id="statTris">0</strong></div>
          <div class="stat-card"><small>Meshes</small><strong id="statMeshes">0</strong></div>
          <div class="stat-card"><small>Draw Calls</small><strong id="statCalls">0</strong></div>
        </div>
      </div>

      <div class="group">
        <div class="sec-lbl"><span>Blender .GLB / .GLTF Loader</span></div>
        <input id="glbInput" type="file" accept=".glb,.gltf,model/gltf-binary,model/gltf+json,*/*" style="display:none">
        <button id="loadGlbBtn" class="pill-btn active">📦 Load .GLB / .GLTF File</button>
        <div class="grid-2">
          <button id="animBtn" class="pill-btn" style="display:none">⏸ Pause Anim</button>
          <button id="restoreBuiltInBtn" class="pill-btn">↺ Built-In Car</button>
        </div>
      </div>

      <div class="group">
        <div class="sec-lbl"><span>Export &amp; Shortcuts</span></div>
        <button id="shotBtn" class="pill-btn active">📸 Save HD PNG Screenshot</button>
        <div style="font-size:10.5px;color:#94a3b8;line-height:1.45">
          Tap any part to inspect specs · Keys: <b>R</b> Reset, <b>Space</b> Spin, <b>1–6</b> Views, <b>H</b> Hide HUD
        </div>
      </div>
    </div>
  </aside>

  <!-- Raycaster Floating Part Inspector -->
  <div id="partCard" class="part-card">
    <div class="part-head">
      <span class="part-title" id="partTitle">Component</span>
      <button id="closePartBtn" class="icon-btn" style="padding:2px 7px">✕</button>
    </div>
    <div class="part-meta" id="partMeta"></div>
    <div class="part-actions">
      <button id="focusPartBtn" class="pill-btn active" style="flex:1">🔍 Focus Part</button>
      <button id="resetFromPartBtn" class="pill-btn">Reset Cam</button>
    </div>
  </div>

  <!-- Bottom Camera Preset Strip -->
  <div class="cam-strip">
    <button class="cam-btn active" data-cam="hero">3/4 Hero</button>
    <button class="cam-btn" data-cam="front">Front</button>
    <button class="cam-btn" data-cam="rear">Rear</button>
    <button class="cam-btn" data-cam="side">Side</button>
    <button class="cam-btn" data-cam="top">Top</button>
    <button class="cam-btn" data-cam="macro">Macro</button>
    <button class="cam-btn" data-cam="reset">Reset</button>
  </div>

  <script>
    (function () {
      const T = window.THREE;
      const mount = document.getElementById('viewport');
      const toastEl = document.getElementById('toast');
      let toastTimer = null;
      function showToast(msg) {
        toastEl.textContent = msg;
        toastEl.classList.add('show');
        clearTimeout(toastTimer);
        toastTimer = setTimeout(() => toastEl.classList.remove('show'), 2200);
      }

      if (!T) {
        mount.textContent = 'WebGL 3D engine failed to initialize.';
        return;
      }

      let renderer;
      try {
        renderer = new T.WebGLRenderer({
          antialias: true,
          alpha: false,
          powerPreference: 'high-performance',
          preserveDrawingBuffer: true,
        });
      } catch (err) {
        mount.style.padding = '24px';
        mount.textContent = 'WebGL unavailable on this device: ' + (err && err.message ? err.message : err);
        return;
      }

      renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
      renderer.setSize(innerWidth, innerHeight);
      renderer.toneMapping = T.ACESFilmicToneMapping;
      renderer.toneMappingExposure = 1.15;
      renderer.outputColorSpace = T.SRGBColorSpace;
      renderer.shadowMap.enabled = true;
      renderer.shadowMap.type = T.PCFSoftShadowMap;
      renderer.localClippingEnabled = true;
      mount.appendChild(renderer.domElement);

      const scene = new T.Scene();
      scene.background = new T.Color(0x111620);
      scene.fog = new T.FogExp2(0x111620, 0.022);

      const camera = new T.PerspectiveCamera(40, innerWidth / innerHeight, 0.05, 160);
      camera.position.set(4.1, 1.85, 4.4);

      const controls = new T.OrbitControls(camera, renderer.domElement);
      controls.enableDamping = true;
      controls.dampingFactor = 0.05;
      controls.enablePan = true;
      controls.minDistance = 0.85;
      controls.maxDistance = 16;
      controls.maxPolarAngle = Math.PI * 0.492;
      controls.target.set(0, 0.62, 0);
      controls.autoRotate = true;
      controls.autoRotateSpeed = 1.0;

      // Studio 360° IBL via PMREMGenerator + RoomEnvironment (zero external HDRI files)
      const pmrem = new T.PMREMGenerator(renderer);
      const studioEnvTex = pmrem.fromScene(new T.RoomEnvironment(), 0.04).texture;
      scene.environment = studioEnvTex;
      scene.environmentIntensity = 1.05;
      let activeWorldEnv = null;

      // Rotatable 3-Point Studio Lighting Rig
      const lightRig = new T.Group();
      scene.add(lightRig);
      const keyLight = new T.DirectionalLight(0xfff5e8, 2.7);
      keyLight.position.set(5.5, 8.5, 5.2);
      keyLight.castShadow = true;
      keyLight.shadow.mapSize.set(2048, 2048);
      keyLight.shadow.camera.near = 1;
      keyLight.shadow.camera.far = 26;
      keyLight.shadow.camera.left = -5.5;
      keyLight.shadow.camera.right = 5.5;
      keyLight.shadow.camera.top = 5.5;
      keyLight.shadow.camera.bottom = -5.5;
      keyLight.shadow.bias = -0.00035;
      keyLight.shadow.normalBias = 0.018;
      lightRig.add(keyLight);

      const fillLight = new T.DirectionalLight(0xcfe4ff, 1.15);
      fillLight.position.set(-6.5, 4.2, 3.5);
      lightRig.add(fillLight);

      const rimLight = new T.DirectionalLight(0x7dd3fc, 1.75);
      rimLight.position.set(-2.5, 4.8, -7.2);
      lightRig.add(rimLight);

      const hemiLight = new T.HemisphereLight(0xdbeafe, 0x182030, 0.55);
      scene.add(hemiLight);

      // Post-Processing Composer (Subtle UnrealBloomPass + OutputPass)
      const composer = new T.EffectComposer(renderer);
      composer.addPass(new T.RenderPass(scene, camera));
      const bloomPass = new T.UnrealBloomPass(new T.Vector2(innerWidth, innerHeight), 0.26, 0.42, 0.88);
      composer.addPass(bloomPass);
      composer.addPass(new T.OutputPass());
      let bloomEnabled = true;

      // Seamless Studio Floor + Shadow Catcher + Toggleable Scale Grid
      const floorGroup = new T.Group();
      scene.add(floorGroup);
      const shadowPlane = new T.Mesh(
        new T.PlaneGeometry(36, 36),
        new T.ShadowMaterial({ opacity: 0.48 })
      );
      shadowPlane.rotation.x = -Math.PI / 2;
      shadowPlane.receiveShadow = true;
      floorGroup.add(shadowPlane);

      const stageDisc = new T.Mesh(
        new T.CircleGeometry(7.2, 72),
        new T.MeshPhysicalMaterial({ color: 0x151b26, roughness: 0.45, metalness: 0.15, clearcoat: 0.35, clearcoatRoughness: 0.45 })
      );
      stageDisc.rotation.x = -Math.PI / 2;
      stageDisc.position.y = -0.003;
      stageDisc.receiveShadow = true;
      floorGroup.add(stageDisc);

      const gridHelper = new T.PolarGridHelper(6.5, 16, 8, 64, 0x38bdf8, 0x1e293b);
      gridHelper.position.y = 0.002;
      gridHelper.material.transparent = true;
      gridHelper.material.opacity = 0.32;
      floorGroup.add(gridHelper);

      // =========================================================================
      // PROCEDURAL CANVAS PBR TEXTURE FACTORY (ZERO EXTERNAL IMAGES)
      // =========================================================================
      const maxAniso = renderer.capabilities.getMaxAnisotropy();
      function makeTex(canvas, isColor, rx, ry) {
        const tex = new T.CanvasTexture(canvas);
        tex.wrapS = tex.wrapT = T.RepeatWrapping;
        tex.repeat.set(rx || 1, ry || 1);
        tex.anisotropy = maxAniso;
        if (isColor) tex.colorSpace = T.SRGBColorSpace;
        return tex;
      }

      const TextureFactory = {
        brushedMetal() {
          const c = document.createElement('canvas'); c.width = c.height = 256;
          const ctx = c.getContext('2d');
          ctx.fillStyle = '#c8d0da'; ctx.fillRect(0, 0, 256, 256);
          for (let y = 0; y < 256; y++) {
            const v = 178 + Math.floor(Math.random() * 52);
            ctx.fillStyle = 'rgb(' + v + ',' + v + ',' + (v + 6) + ')';
            ctx.fillRect(0, y, 256, 1);
          }
          const map = makeTex(c, true, 3, 3);
          const bump = makeTex(c, false, 3, 3);
          return { map, roughnessMap: bump, bumpMap: bump };
        },
        carbonFiber() {
          const c = document.createElement('canvas'); c.width = c.height = 128;
          const ctx = c.getContext('2d');
          ctx.fillStyle = '#12151c'; ctx.fillRect(0, 0, 128, 128);
          for (let y = 0; y < 128; y += 8) {
            for (let x = 0; x < 128; x += 8) {
              const diag = ((x + y) / 8) % 2 === 0;
              const grad = ctx.createLinearGradient(x, y, x + 8, y + 8);
              grad.addColorStop(0, diag ? '#2d3340' : '#181c24');
              grad.addColorStop(1, diag ? '#161a22' : '#2a303c');
              ctx.fillStyle = grad;
              ctx.fillRect(x + 0.5, y + 0.5, 7, 7);
            }
          }
          const map = makeTex(c, true, 14, 14);
          const bump = makeTex(c, false, 14, 14);
          return { map, roughnessMap: bump, bumpMap: bump };
        },
        leatherGrain() {
          const c = document.createElement('canvas'); c.width = c.height = 256;
          const ctx = c.getContext('2d');
          ctx.fillStyle = '#808080'; ctx.fillRect(0, 0, 256, 256);
          for (let i = 0; i < 6500; i++) {
            const x = Math.random() * 256, y = Math.random() * 256, r = 0.7 + Math.random() * 1.6;
            const g = 92 + Math.floor(Math.random() * 75);
            ctx.fillStyle = 'rgb(' + g + ',' + g + ',' + g + ')';
            ctx.beginPath(); ctx.arc(x, y, r, 0, Math.PI * 2); ctx.fill();
          }
          const bump = makeTex(c, false, 6, 6);
          return { roughnessMap: bump, bumpMap: bump };
        },
        knurling() {
          const c = document.createElement('canvas'); c.width = c.height = 128;
          const ctx = c.getContext('2d');
          ctx.fillStyle = '#303030'; ctx.fillRect(0, 0, 128, 128);
          ctx.strokeStyle = '#d0d0d0'; ctx.lineWidth = 2;
          for (let i = -128; i < 256; i += 10) {
            ctx.beginPath(); ctx.moveTo(i, 0); ctx.lineTo(i + 128, 128); ctx.stroke();
            ctx.beginPath(); ctx.moveTo(i + 128, 0); ctx.lineTo(i, 128); ctx.stroke();
          }
          return makeTex(c, false, 4, 4);
        },
        dashGauge() {
          const c = document.createElement('canvas'); c.width = 512; c.height = 192;
          const ctx = c.getContext('2d');
          ctx.fillStyle = '#050b16'; ctx.fillRect(0, 0, 512, 192);
          ctx.strokeStyle = '#38bdf8'; ctx.lineWidth = 4;
          ctx.beginPath(); ctx.arc(135, 108, 66, Math.PI * 0.8, Math.PI * 2.1); ctx.stroke();
          ctx.strokeStyle = '#f43f5e'; ctx.lineWidth = 5;
          ctx.beginPath(); ctx.arc(135, 108, 66, Math.PI * 1.85, Math.PI * 2.15); ctx.stroke();
          ctx.fillStyle = '#f8fafc'; ctx.font = 'bold 34px monospace'; ctx.textAlign = 'center';
          ctx.fillText('342', 135, 114);
          ctx.fillStyle = '#38bdf8'; ctx.font = 'bold 13px sans-serif'; ctx.fillText('KM/H · TRACK', 135, 138);
          ctx.strokeStyle = '#22d3ee'; ctx.lineWidth = 3;
          ctx.strokeRect(248, 36, 232, 118);
          ctx.fillStyle = '#38bdf8'; ctx.font = 'bold 15px monospace'; ctx.textAlign = 'left';
          ctx.fillText('V-APEX TELEMETRY', 266, 64);
          ctx.fillStyle = '#4ade80'; ctx.fillText('AERO: ACTIVE 18°', 266, 94);
          ctx.fillStyle = '#fbbf24'; ctx.fillText('TEMP: 88°C · 9.2K RPM', 266, 122);
          return makeTex(c, true, 1, 1);
        }
      };

      const brushed = TextureFactory.brushedMetal();
      const carbon = TextureFactory.carbonFiber();
      const leather = TextureFactory.leatherGrain();
      const knurlBump = TextureFactory.knurling();
      const dashTex = TextureFactory.dashGauge();

      // Active Clipping Plane
      const clipPlane = new T.Plane(new T.Vector3(-1, 0, 0), 10);
      let sliceAxis = 'off';

      // Shared Primary & Detail PBR Materials
      const primaryPaintMat = new T.MeshPhysicalMaterial({
        color: 0x161920,
        metalness: 0.45,
        roughness: 0.34,
        clearcoat: 0.38,
        clearcoatRoughness: 0.28,
        roughnessMap: leather.roughnessMap,
        bumpMap: leather.bumpMap,
        bumpScale: 0.0025,
        envMapIntensity: 1.25,
        clippingPlanes: [],
      });

      const carbonMat = new T.MeshPhysicalMaterial({
        color: 0xffffff,
        map: carbon.map,
        roughnessMap: carbon.roughnessMap,
        bumpMap: carbon.bumpMap,
        bumpScale: 0.008,
        metalness: 0.25,
        roughness: 0.32,
        clearcoat: 0.85,
        clearcoatRoughness: 0.14,
        clippingPlanes: [],
      });

      const alloyMat = new T.MeshPhysicalMaterial({
        color: 0xd4dbe6,
        map: brushed.map,
        roughnessMap: brushed.roughnessMap,
        bumpMap: brushed.bumpMap,
        bumpScale: 0.004,
        metalness: 0.92,
        roughness: 0.2,
        clearcoat: 0.3,
        clippingPlanes: [],
      });

      const darkMetalMat = new T.MeshPhysicalMaterial({
        color: 0x262c38,
        bumpMap: knurlBump,
        bumpScale: 0.008,
        metalness: 0.85,
        roughness: 0.38,
        clippingPlanes: [],
      });

      const caliperMat = new T.MeshPhysicalMaterial({
        color: 0xe11d48,
        metalness: 0.42,
        roughness: 0.24,
        clearcoat: 0.8,
        clippingPlanes: [],
      });

      const tireMat = new T.MeshPhysicalMaterial({
        color: 0x15171c,
        roughnessMap: leather.roughnessMap,
        bumpMap: knurlBump,
        bumpScale: 0.014,
        metalness: 0.05,
        roughness: 0.86,
        clippingPlanes: [],
      });

      const leatherMat = new T.MeshPhysicalMaterial({
        color: 0x1b1e26,
        roughnessMap: leather.roughnessMap,
        bumpMap: leather.bumpMap,
        bumpScale: 0.008,
        metalness: 0.06,
        roughness: 0.68,
        sheen: 0.35,
        sheenRoughness: 0.6,
        clippingPlanes: [],
      });

      const glassMat = new T.MeshPhysicalMaterial({
        color: 0x111a26,
        transmission: 0.88,
        ior: 1.54,
        thickness: 0.18,
        roughness: 0.04,
        metalness: 0.05,
        clearcoat: 1.0,
        clearcoatRoughness: 0.03,
        transparent: true,
        opacity: 0.94,
        clippingPlanes: [],
      });

      const headLedMat = new T.MeshStandardMaterial({
        color: 0xe0f7ff,
        emissive: 0x7dd3fc,
        emissiveIntensity: 3.4,
        roughness: 0.1,
        clippingPlanes: [],
      });

      const tailLedMat = new T.MeshStandardMaterial({
        color: 0xffd1dc,
        emissive: 0xf43f5e,
        emissiveIntensity: 3.6,
        roughness: 0.12,
        clippingPlanes: [],
      });

      const dashMat = new T.MeshStandardMaterial({
        map: dashTex,
        emissiveMap: dashTex,
        emissive: 0xffffff,
        emissiveIntensity: 1.85,
        roughness: 0.18,
        clippingPlanes: [],
      });

      // =========================================================================
      // PROCEDURAL HYPER-DETAILED FUTURISTIC SPORTS CAR BUILDER
      // =========================================================================
      function tagPart(obj, partName, materialDesc, explodeDir) {
        obj.userData.partName = partName;
        obj.userData.materialDesc = materialDesc;
        obj.userData.explodeDir = explodeDir.clone();
        obj.userData.originalPos = obj.position.clone();
        obj.traverse(ch => {
          if (ch.isMesh) {
            ch.castShadow = true;
            ch.receiveShadow = true;
            ch.userData.partName = partName;
            ch.userData.materialDesc = materialDesc;
            ch.userData.origMat = ch.material;
          }
        });
        return obj;
      }

      function buildMultiSpokeWheel(isLeft) {
        const wg = new T.Group();
        // Lathe-turned Tire Profile
        const pts = [
          new T.Vector2(0.24, -0.15), new T.Vector2(0.355, -0.145), new T.Vector2(0.372, -0.11),
          new T.Vector2(0.376, 0), new T.Vector2(0.372, 0.11), new T.Vector2(0.355, 0.145), new T.Vector2(0.24, 0.15)
        ];
        const tire = new T.Mesh(new T.LatheGeometry(pts, 40), tireMat);
        tire.rotation.z = Math.PI / 2;
        wg.add(tire);

        // Lathe-turned Deep-Dish Alloy Barrel
        const rimPts = [
          new T.Vector2(0.22, -0.135), new T.Vector2(0.245, -0.135),
          new T.Vector2(0.245, 0.135), new T.Vector2(0.22, 0.135)
        ];
        const barrel = new T.Mesh(new T.LatheGeometry(rimPts, 36), alloyMat);
        barrel.rotation.z = Math.PI / 2;
        wg.add(barrel);

        // 10 Y-Paired Forged Alloy Spokes
        const sideSign = isLeft ? -1 : 1;
        for (let i = 0; i < 5; i++) {
          const baseAng = (i / 5) * Math.PI * 2;
          [-0.14, 0.14].forEach(off => {
            const spoke = new T.Mesh(new T.BoxGeometry(0.022, 0.225, 0.024), alloyMat);
            const a = baseAng + off;
            spoke.position.set(sideSign * 0.085, Math.sin(a) * 0.125, Math.cos(a) * 0.125);
            spoke.rotation.x = -a + Math.PI / 2;
            spoke.rotation.z = sideSign * 0.14;
            wg.add(spoke);
          });
        }

        // Center-Lock Titanium Hub Nut
        const hub = new T.Mesh(new T.CylinderGeometry(0.055, 0.064, 0.06, 6), caliperMat);
        hub.rotation.z = Math.PI / 2;
        hub.position.x = sideSign * 0.095;
        wg.add(hub);

        // Cross-Drilled Vented Brake Rotor + Visible 6-Piston Red Caliper
        const rotor = new T.Mesh(new T.CylinderGeometry(0.185, 0.185, 0.024, 32), alloyMat);
        rotor.rotation.z = Math.PI / 2;
        rotor.position.x = sideSign * 0.015;
        wg.add(rotor);

        const calCurve = new T.CatmullRomCurve3([
          new T.Vector3(sideSign * 0.02, 0.09, -0.155),
          new T.Vector3(sideSign * 0.02, 0.0, -0.18),
          new T.Vector3(sideSign * 0.02, -0.09, -0.155)
        ]);
        const caliper = new T.Mesh(new T.TubeGeometry(calCurve, 12, 0.036, 10, false), caliperMat);
        wg.add(caliper);

        return wg;
      }

      function buildHypercarModel() {
        const root = new T.Group();
        root.name = 'ProceduralHypercar';

        // 1. Main Sculpted Monocoque Body Shell (ExtrudeGeometry with multi-segment bevels)
        const bodyGrp = new T.Group();
        const profile = new T.Shape();
        profile.moveTo(-2.15, 0.22);
        profile.quadraticCurveTo(-2.05, 0.56, -1.25, 0.66);
        profile.lineTo(-0.55, 0.72);
        profile.quadraticCurveTo(0.05, 1.15, 0.85, 1.02);
        profile.quadraticCurveTo(1.55, 0.88, 2.08, 0.76);
        profile.lineTo(2.14, 0.34);
        profile.lineTo(1.62, 0.22);
        profile.lineTo(-1.72, 0.2);
        profile.closePath();

        const coreGeo = new T.ExtrudeGeometry(profile, {
          depth: 1.56,
          bevelEnabled: true,
          bevelThickness: 0.14,
          bevelSize: 0.09,
          bevelSegments: 5,
          curveSegments: 24,
        });
        coreGeo.center();
        coreGeo.rotateY(Math.PI / 2);
        coreGeo.computeVertexNormals();
        const coreBody = new T.Mesh(coreGeo, primaryPaintMat);
        coreBody.position.set(0, 0.62, 0);
        bodyGrp.add(coreBody);

        // Sculpted Side Haunches & Aero Fender Arches
        [-0.86, 0.86].forEach(sx => {
          const fender = new T.Mesh(new T.BoxGeometry(0.28, 0.44, 1.38), primaryPaintMat);
          fender.position.set(sx, 0.55, -1.25);
          bodyGrp.add(fender);

          const haunch = new T.Mesh(new T.BoxGeometry(0.32, 0.52, 1.65), primaryPaintMat);
          haunch.position.set(sx * 1.03, 0.62, 1.18);
          bodyGrp.add(haunch);

          // Recessed Carbon Side Air Intake Scoops
          const scoop = new T.Mesh(new T.BoxGeometry(0.14, 0.32, 0.72), carbonMat);
          scoop.position.set(sx * 1.05, 0.54, 0.48);
          bodyGrp.add(scoop);

          // Aero Wing Mirrors
          const arm = new T.Mesh(new T.BoxGeometry(0.26, 0.035, 0.06), carbonMat);
          arm.position.set(sx * 1.1, 0.86, -0.45);
          bodyGrp.add(arm);
          const mirrorCap = new T.Mesh(new T.SphereGeometry(0.07, 14, 10), primaryPaintMat);
          mirrorCap.scale.set(1.4, 0.75, 1.1);
          mirrorCap.position.set(sx * 1.24, 0.88, -0.45);
          bodyGrp.add(mirrorCap);
        });

        // Hood NACA Dual Vent & Emblem Fasteners
        const hoodVent = new T.Mesh(new T.BoxGeometry(0.68, 0.04, 0.54), darkMetalMat);
        hoodVent.position.set(0, 0.79, -1.22);
        hoodVent.rotation.x = 0.14;
        bodyGrp.add(hoodVent);
        tagPart(bodyGrp, 'Monocoque Aero Body Shell', 'Physical PBR Paint · Micro-Grain Clearcoat', new T.Vector3(0, 0.48, 0));
        root.add(bodyGrp);

        // 2. Optical Glass Canopy & Louvered Engine Bay Deck
        const canopyGrp = new T.Group();
        const glassMesh = new T.Mesh(new T.SphereGeometry(0.76, 32, 20), glassMat);
        glassMesh.scale.set(0.95, 0.56, 1.85);
        glassMesh.position.set(0, 0.96, -0.02);
        canopyGrp.add(glassMesh);

        // Carbon Roof Spine + Rear Louver Slats
        const spine = new T.Mesh(new T.BoxGeometry(0.18, 0.05, 1.2), carbonMat);
        spine.position.set(0, 1.24, 0.45);
        canopyGrp.add(spine);
        for (let i = 0; i < 4; i++) {
          const slat = new T.Mesh(new T.BoxGeometry(0.98 - i * 0.06, 0.024, 0.14), carbonMat);
          slat.position.set(0, 1.07 - i * 0.045, 0.92 + i * 0.24);
          slat.rotation.x = 0.2;
          canopyGrp.add(slat);
        }
        tagPart(canopyGrp, 'Optical Sapphire Glass Canopy', 'MeshPhysicalMaterial · Transmission 0.88 · IOR 1.54', new T.Vector3(0, 1.15, -0.1));
        root.add(canopyGrp);

        // 3. Detailed Cockpit Interior & V12 Engine Bay
        const intGrp = new T.Group();
        // Bucket Seats
        [-0.34, 0.34].forEach(sx => {
          const seatBase = new T.Mesh(new T.BoxGeometry(0.42, 0.12, 0.48), leatherMat);
          seatBase.position.set(sx, 0.44, 0.02);
          intGrp.add(seatBase);
          const seatBack = new T.Mesh(new T.BoxGeometry(0.4, 0.58, 0.12), leatherMat);
          seatBack.position.set(sx, 0.72, 0.24);
          seatBack.rotation.x = -0.22;
          intGrp.add(seatBack);
          const bolster = new T.Mesh(new T.BoxGeometry(0.44, 0.08, 0.08), caliperMat);
          bolster.position.set(sx, 0.96, 0.28);
          intGrp.add(bolster);
        });
        // Center Console + Knurled Drive Mode Dial
        const consoleMesh = new T.Mesh(new T.BoxGeometry(0.22, 0.22, 1.15), carbonMat);
        consoleMesh.position.set(0, 0.48, -0.15);
        intGrp.add(consoleMesh);
        const dial = new T.Mesh(new T.CylinderGeometry(0.038, 0.042, 0.04, 18), darkMetalMat);
        dial.position.set(0, 0.61, -0.22);
        intGrp.add(dial);

        // Steering Wheel (TubeGeometry) + Emissive Digital Instrument Cluster
        const swRing = new T.Mesh(new T.TorusGeometry(0.145, 0.02, 12, 28), leatherMat);
        swRing.position.set(-0.34, 0.76, -0.44);
        swRing.rotation.x = 0.24;
        intGrp.add(swRing);
        const dashScreen = new T.Mesh(new T.PlaneGeometry(0.46, 0.17), dashMat);
        dashScreen.position.set(-0.22, 0.81, -0.62);
        dashScreen.rotation.x = -0.18;
        intGrp.add(dashScreen);

        // Exposed V12 Twin-Turbo Intake Manifold & Strut Brace in Rear Bay
        [-0.24, 0.24].forEach(ex => {
          const bank = new T.Mesh(new T.BoxGeometry(0.24, 0.18, 0.78), alloyMat);
          bank.position.set(ex, 0.74, 1.24);
          bank.rotation.z = ex < 0 ? 0.28 : -0.28;
          intGrp.add(bank);
          for (let c = 0; c < 6; c++) {
            const runner = new T.Mesh(new T.CylinderGeometry(0.025, 0.025, 0.12, 8), caliperMat);
            runner.position.set(ex * 0.85, 0.84, 0.94 + c * 0.12);
            intGrp.add(runner);
          }
        });
        const braceCurve = new T.CatmullRomCurve3([
          new T.Vector3(-0.56, 0.88, 0.96), new T.Vector3(0, 0.92, 1.25), new T.Vector3(0.56, 0.88, 0.96)
        ]);
        intGrp.add(new T.Mesh(new T.TubeGeometry(braceCurve, 16, 0.022, 8, false), alloyMat));
        tagPart(intGrp, 'Cockpit Interior & V12 Powertrain', 'Micro-Grain Leather · Brushed Titanium · Emissive Telemetry', new T.Vector3(0, 0.22, 0));
        root.add(intGrp);

        // 4. Y-Shaped LED Headlights & Full-Width Rear Laser Taillights
        const lightsGrp = new T.Group();
        [-0.64, 0.64].forEach(sx => {
          const s = Math.sign(sx);
          const stem = new T.Mesh(new T.BoxGeometry(0.28, 0.032, 0.04), headLedMat);
          stem.position.set(sx, 0.56, -2.14);
          stem.rotation.y = s * -0.32;
          lightsGrp.add(stem);
          const armTop = new T.Mesh(new T.BoxGeometry(0.22, 0.028, 0.038), headLedMat);
          armTop.position.set(sx + s * 0.14, 0.61, -2.02);
          armTop.rotation.z = s * 0.42; armTop.rotation.y = s * -0.45;
          lightsGrp.add(armTop);
          const armBot = new T.Mesh(new T.BoxGeometry(0.22, 0.028, 0.038), headLedMat);
          armBot.position.set(sx + s * 0.14, 0.51, -2.02);
          armBot.rotation.z = s * -0.42; armBot.rotation.y = s * -0.45;
          lightsGrp.add(armBot);
        });
        // Rear Full-Width Laser LED Tail Bar + Y-Signature Ends
        const tailBar = new T.Mesh(new T.BoxGeometry(1.76, 0.036, 0.04), tailLedMat);
        tailBar.position.set(0, 0.72, 2.15);
        lightsGrp.add(tailBar);
        [-0.84, 0.84].forEach(sx => {
          const end = new T.Mesh(new T.BoxGeometry(0.036, 0.16, 0.05), tailLedMat);
          end.position.set(sx, 0.72, 2.13);
          lightsGrp.add(end);
        });
        tagPart(lightsGrp, 'Y-Shaped Matrix LED & Rear Laser Bar', 'High-Intensity Emissive LED Optics', new T.Vector3(0, 0.25, -0.75));
        root.add(lightsGrp);

        // 5. Carbon-Fiber Aero Kit (Front Splitter, Side Skirts, Rear Diffuser & Active Wing)
        const aeroGrp = new T.Group();
        const splitter = new T.Mesh(new T.BoxGeometry(1.94, 0.045, 0.64), carbonMat);
        splitter.position.set(0, 0.16, -1.96);
        aeroGrp.add(splitter);
        [-0.96, 0.96].forEach(sx => {
          const winglet = new T.Mesh(new T.BoxGeometry(0.032, 0.16, 0.36), carbonMat);
          winglet.position.set(sx, 0.23, -1.92);
          aeroGrp.add(winglet);
          const skirt = new T.Mesh(new T.BoxGeometry(0.12, 0.055, 2.38), carbonMat);
          skirt.position.set(sx * 0.98, 0.16, 0);
          aeroGrp.add(skirt);
        });
        // Sculpted Rear Carbon-Fiber Diffuser + 5 Vertical Aero Strakes + Twin Titanium Exhausts
        const diffBase = new T.Mesh(new T.BoxGeometry(1.78, 0.22, 0.56), carbonMat);
        diffBase.position.set(0, 0.24, 1.98);
        diffBase.rotation.x = -0.18;
        aeroGrp.add(diffBase);
        [-0.64, -0.32, 0, 0.32, 0.64].forEach(fx => {
          const fin = new T.Mesh(new T.BoxGeometry(0.028, 0.24, 0.44), carbonMat);
          fin.position.set(fx, 0.22, 2.06);
          aeroGrp.add(fin);
        });
        [-0.22, 0.22].forEach(tx => {
          const tip = new T.Mesh(new T.CylinderGeometry(0.075, 0.082, 0.22, 20, 1, true), alloyMat);
          tip.rotation.x = Math.PI / 2;
          tip.position.set(tx, 0.46, 2.16);
          aeroGrp.add(tip);
        });
        // Active Swan-Neck Carbon Rear Wing
        const wingBlade = new T.Mesh(new T.BoxGeometry(1.88, 0.045, 0.34), carbonMat);
        wingBlade.position.set(0, 1.08, 2.02);
        wingBlade.rotation.x = 0.11;
        aeroGrp.add(wingBlade);
        [-0.45, 0.45].forEach(px => {
          const pylon = new T.Mesh(new T.BoxGeometry(0.04, 0.34, 0.2), darkMetalMat);
          pylon.position.set(px, 0.91, 1.95);
          pylon.rotation.x = -0.2;
          aeroGrp.add(pylon);
        });
        tagPart(aeroGrp, 'Carbon-Fiber Aero Diffuser & Active Wing', '2×2 Twill Carbon Fiber · Clearcoat · Titanium Exhaust', new T.Vector3(0, -0.25, 0.95));
        root.add(aeroGrp);

        // 6. 4x Forged Multi-Spoke Wheels with Visible Red Brake Calipers
        const wheelCoords = [
          { name: 'Front-Left Forged Wheel & Caliper', x: -0.94, z: -1.32, left: true, dir: new T.Vector3(-0.95, 0.05, -0.35) },
          { name: 'Front-Right Forged Wheel & Caliper', x: 0.94, z: -1.32, left: false, dir: new T.Vector3(0.95, 0.05, -0.35) },
          { name: 'Rear-Left Forged Wheel & Caliper', x: -0.98, z: 1.32, left: true, dir: new T.Vector3(-0.95, 0.05, 0.35) },
          { name: 'Rear-Right Forged Wheel & Caliper', x: 0.98, z: 1.32, left: false, dir: new T.Vector3(0.95, 0.05, 0.35) },
        ];
        wheelCoords.forEach(wc => {
          const w = buildMultiSpokeWheel(wc.left);
          w.position.set(wc.x, 0.376, wc.z);
          tagPart(w, wc.name, 'Brushed Forged Alloy · Carbon-Ceramic Rotor · 6-Piston Caliper', wc.dir);
          root.add(w);
        });

        // Ground flush at y = 0
        const box = new T.Box3().setFromObject(root);
        root.position.y -= box.min.y;
        return root;
      }

      // Active Model Management (Supports Built-In Procedural + External .GLB/.GLTF)
      let activeModel = null;
      let explodableParts = [];
      let bboxHelper = null;
      let mixer = null;
      let animPlaying = true;
      let modelBounds = new T.Box3();
      let modelSize = new T.Vector3(2, 1.3, 4.4);
      let modelCenter = new T.Vector3(0, 0.65, 0);

      function disposeGroup(group) {
        if (!group) return;
        group.traverse(obj => {
          if (obj.isMesh) {
            if (obj.geometry) obj.geometry.dispose();
            const mats = Array.isArray(obj.material) ? obj.material : [obj.material];
            mats.forEach(m => { if (m && m !== primaryPaintMat && m !== carbonMat && m !== alloyMat && m !== darkMetalMat && m !== caliperMat && m !== tireMat && m !== leatherMat && m !== glassMat && m !== headLedMat && m !== tailLedMat && m !== dashMat) m.dispose(); });
          }
        });
      }

      function registerActiveModel(group, title, isExternal) {
        if (activeModel) {
          scene.remove(activeModel);
          if (activeModel.userData.isExternal) disposeGroup(activeModel);
        }
        if (bboxHelper) { scene.remove(bboxHelper); bboxHelper = null; }
        activeModel = group;
        activeModel.userData.isExternal = !!isExternal;
        scene.add(activeModel);
        document.getElementById('modelTitle').textContent = title;

        modelBounds.setFromObject(activeModel);
        modelBounds.getSize(modelSize);
        modelBounds.getCenter(modelCenter);

        explodableParts = [];
        activeModel.children.forEach(ch => {
          if (!ch.userData.originalPos) ch.userData.originalPos = ch.position.clone();
          if (!ch.userData.explodeDir) {
            const c = new T.Box3().setFromObject(ch).getCenter(new T.Vector3());
            const dir = c.sub(modelCenter);
            if (dir.lengthSq() < 0.001) dir.set(0, 1, 0);
            ch.userData.explodeDir = dir.normalize().multiplyScalar(0.85);
          }
          explodableParts.push(ch);
        });

        bboxHelper = new T.Box3Helper(modelBounds, 0x38bdf8);
        bboxHelper.visible = document.getElementById('bboxBtn').classList.contains('active');
        scene.add(bboxHelper);
        document.getElementById('bboxBadge').textContent =
          'W ' + modelSize.x.toFixed(2) + 'm × H ' + modelSize.y.toFixed(2) + 'm × D ' + modelSize.z.toFixed(2) + 'm';
        document.getElementById('bboxBadge').classList.toggle('show', bboxHelper.visible);

        applyDiagnosticMode(currentDiagMode);
        applySlicePlane();
        updateMeshStats();
        animateCameraPreset('hero');
      }

      function updateMeshStats() {
        let tris = 0, meshes = 0;
        if (activeModel) {
          activeModel.traverse(o => {
            if (o.isMesh && o.geometry) {
              meshes++;
              const idx = o.geometry.index;
              const pos = o.geometry.attributes.position;
              tris += idx ? idx.count / 3 : (pos ? pos.count / 3 : 0);
            }
          });
        }
        document.getElementById('statTris').textContent = Math.round(tris).toLocaleString();
        document.getElementById('statMeshes').textContent = String(meshes);
      }

      // =========================================================================
      // DIAGNOSTIC MODES (PBR, WIREFRAME, CLAY, NORMALS, X-RAY GHOST)
      // =========================================================================
      const clayMat = new T.MeshStandardMaterial({ color: 0xb8bec8, roughness: 0.78, metalness: 0.04, clippingPlanes: [] });
      const normalMat = new T.MeshNormalMaterial({ clippingPlanes: [] });
      const xrayMat = new T.MeshPhysicalMaterial({
        color: 0x38bdf8, emissive: 0x0369a1, emissiveIntensity: 0.85,
        transparent: true, opacity: 0.24, depthWrite: false, roughness: 0.2,
        blending: T.AdditiveBlending, side: T.DoubleSide, clippingPlanes: []
      });
      const wireOverlayMat = new T.MeshBasicMaterial({ color: 0x38bdf8, wireframe: true, transparent: true, opacity: 0.28, clippingPlanes: [] });
      let currentDiagMode = 'pbr';

      function applyDiagnosticMode(mode) {
        currentDiagMode = mode;
        if (!activeModel) return;
        activeModel.traverse(o => {
          if (!o.isMesh) return;
          if (!o.userData.origMat) o.userData.origMat = o.material;
          if (o.userData.wireOverlay) { o.remove(o.userData.wireOverlay); o.userData.wireOverlay = null; }
          if (mode === 'pbr') {
            o.material = o.userData.origMat;
          } else if (mode === 'wire') {
            o.material = o.userData.origMat;
            const ov = new T.Mesh(o.geometry, wireOverlayMat);
            ov.scale.setScalar(1.002);
            o.add(ov);
            o.userData.wireOverlay = ov;
          } else if (mode === 'clay') {
            o.material = clayMat;
          } else if (mode === 'normal') {
            o.material = normalMat;
          } else if (mode === 'xray') {
            o.material = xrayMat;
          }
        });
        applySlicePlane();
      }

      // =========================================================================
      // CROSS-SECTION SLICER (X / Y / Z CLIPPING PLANE)
      // =========================================================================
      const sliceSlider = document.getElementById('sliceSlider');
      function applySlicePlane() {
        const active = sliceAxis !== 'off';
        const frac = Number(sliceSlider.value) / 100;
        const half = sliceAxis === 'x' ? modelSize.x * 0.58 : sliceAxis === 'y' ? modelSize.y * 0.58 : modelSize.z * 0.58;
        const centerVal = sliceAxis === 'x' ? modelCenter.x : sliceAxis === 'y' ? modelCenter.y : modelCenter.z;
        const pos = centerVal + frac * half;
        if (sliceAxis === 'x') clipPlane.set(new T.Vector3(-1, 0, 0), pos);
        else if (sliceAxis === 'y') clipPlane.set(new T.Vector3(0, -1, 0), pos);
        else if (sliceAxis === 'z') clipPlane.set(new T.Vector3(0, 0, -1), pos);

        const planes = active ? [clipPlane] : [];
        [clayMat, normalMat, xrayMat, wireOverlayMat].forEach(m => { m.clippingPlanes = planes; });
        if (activeModel) {
          activeModel.traverse(o => {
            if (!o.isMesh) return;
            const mats = Array.isArray(o.material) ? o.material : [o.material];
            mats.forEach(m => { if (m) { m.clippingPlanes = planes; m.needsUpdate = true; } });
          });
        }
        document.getElementById('sliceVal').textContent = active ? (sliceAxis.toUpperCase() + ' · ' + pos.toFixed(2) + 'm') : 'OFF';
      }

      // =========================================================================
      // SMOOTH CAMERA PRESETS & INTERPOLATION
      // =========================================================================
      let camAnim = null;
      function animateTo(pos, target) {
        camAnim = {
          t: 0,
          fromPos: camera.position.clone(),
          toPos: pos.clone(),
          fromTarget: controls.target.clone(),
          toTarget: target.clone(),
        };
      }
      function animateCameraPreset(name) {
        const c = modelCenter.clone();
        const r = Math.max(modelSize.x, modelSize.y, modelSize.z) * 1.18;
        const map = {
          hero: [new T.Vector3(c.x + r * 0.85, c.y + r * 0.36, c.z + r * 0.92), c],
          front: [new T.Vector3(c.x, c.y + r * 0.14, c.z - r * 1.15), c],
          rear: [new T.Vector3(c.x, c.y + r * 0.16, c.z + r * 1.15), c],
          side: [new T.Vector3(c.x + r * 1.18, c.y + r * 0.14, c.z), c],
          top: [new T.Vector3(c.x, c.y + r * 1.38, c.z + 0.01), c],
          macro: [new T.Vector3(c.x + r * 0.36, c.y + r * 0.04, c.z - r * 0.42), new T.Vector3(c.x + 0.72, c.y - 0.12, c.z - 1.15)],
          reset: [new T.Vector3(c.x + r * 0.85, c.y + r * 0.36, c.z + r * 0.92), c],
        };
        const pair = map[name] || map.hero;
        animateTo(pair[0], pair[1]);
        document.querySelectorAll('.cam-btn').forEach(b => b.classList.toggle('active', b.dataset.cam === name));
      }

      // =========================================================================
      // LIGHTING & BACKDROP PRESETS
      // =========================================================================
      function applyEnvPreset(key) {
        if (activeWorldEnv) {
          activeWorldEnv.dispose();
          activeWorldEnv = null;
        }
        lightRig.visible = true;
        hemiLight.visible = true;
        scene.environment = studioEnvTex;
        renderer.toneMappingExposure = 1.15;
        document.querySelectorAll('[data-wt]').forEach(b => b.classList.remove('active'));
        const wtBadge = document.getElementById('wtBadge');
        if (wtBadge) wtBadge.textContent = 'OFF';
        scene.fog = new T.FogExp2(0x111620, 0.022);

        if (key === 'studio') {
          scene.background.setHex(0x131822); scene.fog.color.setHex(0x131822);
          stageDisc.material.color.setHex(0x18202c);
          keyLight.color.setHex(0xfff5e8); keyLight.intensity = 2.7;
          fillLight.color.setHex(0xcfe4ff); fillLight.intensity = 1.15;
          rimLight.color.setHex(0x7dd3fc); rimLight.intensity = 1.75;
          hemiLight.intensity = 0.55; scene.environmentIntensity = 1.05;
        } else if (key === 'night') {
          scene.background.setHex(0x05070d); scene.fog.color.setHex(0x05070d);
          stageDisc.material.color.setHex(0x0a0e18);
          keyLight.color.setHex(0x93c5fd); keyLight.intensity = 1.1;
          fillLight.color.setHex(0x1e3a8a); fillLight.intensity = 0.45;
          rimLight.color.setHex(0x38bdf8); rimLight.intensity = 3.2;
          hemiLight.intensity = 0.18; scene.environmentIntensity = 0.65;
        } else if (key === 'sunset') {
          scene.background.setHex(0x1b1224); scene.fog.color.setHex(0x1b1224);
          stageDisc.material.color.setHex(0x211728);
          keyLight.color.setHex(0xff9e5e); keyLight.intensity = 3.2;
          fillLight.color.setHex(0x4f46e5); fillLight.intensity = 1.1;
          rimLight.color.setHex(0xfbbf24); rimLight.intensity = 2.1;
          hemiLight.intensity = 0.48; scene.environmentIntensity = 0.95;
        } else if (key === 'blueprint') {
          scene.background.setHex(0x091a2e); scene.fog.color.setHex(0x091a2e);
          stageDisc.material.color.setHex(0x0c2440);
          keyLight.color.setHex(0xbae6fd); keyLight.intensity = 2.1;
          fillLight.color.setHex(0x0284c7); fillLight.intensity = 1.4;
          rimLight.color.setHex(0x38bdf8); rimLight.intensity = 2.4;
          hemiLight.intensity = 0.65; scene.environmentIntensity = 0.9;
          gridHelper.visible = true;
          document.getElementById('gridBtn').classList.add('active');
        }
      }

      function applyWorldTastePreset(presetId) {
        if (!T.WorldTaste) return;
        if (activeWorldEnv) {
          activeWorldEnv.dispose();
          activeWorldEnv = null;
        }
        lightRig.visible = false;
        hemiLight.visible = false;
        activeWorldEnv = T.WorldTaste.applyArtDirection(scene, renderer, presetId, {
          realism: 8, density: 6, life: 6, skyRadius: 115, shadowBounds: 12
        });
        stageDisc.material.color.setHex(activeWorldEnv.preset.palette.terrainLow);
        const wtBadge = document.getElementById('wtBadge');
        if (wtBadge) wtBadge.textContent = activeWorldEnv.preset.name.toUpperCase();
        showToast('🌍 World Taste: ' + activeWorldEnv.preset.name);
      }

      // =========================================================================
      // COLOR SWATCHES & SURFACE FINISHES
      // =========================================================================
      const SWATCHES = [
        { name: 'Obsidian Black', hex: '#161920' },
        { name: 'Pearl White', hex: '#e8edf5' },
        { name: 'Racing Red', hex: '#c81e32' },
        { name: 'Titanium Silver', hex: '#94a3b8' },
        { name: 'Electric Blue', hex: '#1d6ce0' },
        { name: 'Emerald Green', hex: '#0d7a5f' },
        { name: 'Sunset Yellow', hex: '#eab308' },
      ];
      const swatchRow = document.getElementById('swatchRow');
      SWATCHES.forEach((sw, idx) => {
        const b = document.createElement('button');
        b.className = 'swatch' + (idx === 0 ? ' active' : '');
        b.style.background = sw.hex;
        b.title = sw.name;
        b.onclick = () => {
          primaryPaintMat.color.set(sw.hex);
          document.getElementById('colorName').textContent = sw.name;
          swatchRow.querySelectorAll('.swatch').forEach(el => el.classList.remove('active'));
          b.classList.add('active');
        };
        swatchRow.appendChild(b);
      });

      document.querySelectorAll('[data-finish]').forEach(btn => {
        btn.onclick = () => {
          const f = btn.dataset.finish;
          document.querySelectorAll('[data-finish]').forEach(b => b.classList.toggle('active', b === btn));
          if (f === 'gloss') {
            primaryPaintMat.metalness = 0.72; primaryPaintMat.roughness = 0.14;
            primaryPaintMat.clearcoat = 1.0; primaryPaintMat.clearcoatRoughness = 0.04;
          } else if (f === 'matte') {
            primaryPaintMat.metalness = 0.45; primaryPaintMat.roughness = 0.34;
            primaryPaintMat.clearcoat = 0.38; primaryPaintMat.clearcoatRoughness = 0.28;
          } else if (f === 'chrome') {
            primaryPaintMat.metalness = 1.0; primaryPaintMat.roughness = 0.05;
            primaryPaintMat.clearcoat = 1.0; primaryPaintMat.clearcoatRoughness = 0.02;
          }
          primaryPaintMat.needsUpdate = true;
        };
      });

      let lightsOn = true;
      document.getElementById('emissiveBtn').onclick = e => {
        lightsOn = !lightsOn;
        headLedMat.emissiveIntensity = lightsOn ? 3.4 : 0.0;
        tailLedMat.emissiveIntensity = lightsOn ? 3.6 : 0.0;
        dashMat.emissiveIntensity = lightsOn ? 1.85 : 0.05;
        e.target.textContent = lightsOn ? '💡 LED Headlights & Cluster: ON' : '💡 LED Headlights & Cluster: OFF';
        e.target.classList.toggle('active', lightsOn);
      };

      // =========================================================================
      // EXTERNAL BLENDER (.GLB / .GLTF) + DRACO LOADER
      // =========================================================================
      const gltfLoader = new T.GLTFLoader();
      if (T.DRACOLoader) {
        const draco = new T.DRACOLoader();
        draco.setDecoderPath('https://www.gstatic.com/draco/versioned/decoders/1.5.7/');
        gltfLoader.setDRACOLoader(draco);
      }

      function loadGlbFile(file) {
        if (!file) return;
        const url = URL.createObjectURL(file);
        showToast('Loading ' + file.name + '…');
        gltfLoader.load(url, gltf => {
          URL.revokeObjectURL(url);
          const root = new T.Group();
          const sceneObj = gltf.scene || gltf.scenes[0];
          const b = new T.Box3().setFromObject(sceneObj);
          const sz = b.getSize(new T.Vector3());
          const maxDim = Math.max(sz.x, sz.y, sz.z) || 1;
          const scale = 4.0 / maxDim;
          sceneObj.scale.setScalar(scale);
          const b2 = new T.Box3().setFromObject(sceneObj);
          const c2 = b2.getCenter(new T.Vector3());
          sceneObj.position.set(-c2.x, -b2.min.y, -c2.z);

          let idx = 0;
          sceneObj.traverse(o => {
            if (o.isMesh) {
              o.castShadow = true; o.receiveShadow = true;
              if (o.material && 'envMapIntensity' in o.material) o.material.envMapIntensity = 1.15;
              o.userData.partName = o.name || ('Mesh Assembly #' + (++idx));
              o.userData.materialDesc = (o.material && o.material.type) ? o.material.type : 'PBR Material';
              o.userData.origMat = o.material;
            }
          });
          root.add(sceneObj);

          if (mixer) { mixer.stopAllAction(); mixer = null; }
          const animBtn = document.getElementById('animBtn');
          if (gltf.animations && gltf.animations.length > 0) {
            mixer = new T.AnimationMixer(sceneObj);
            gltf.animations.forEach(clip => mixer.clipAction(clip).play());
            animPlaying = true;
            animBtn.style.display = 'block';
            animBtn.textContent = '⏸ Pause Anim';
          } else {
            animBtn.style.display = 'none';
          }

          registerActiveModel(root, file.name.replace(/\.(glb|gltf)$/i, '').toUpperCase(), true);
          showToast('Loaded ' + file.name + ' cleanly!');
        }, undefined, err => {
          URL.revokeObjectURL(url);
          showToast('Could not parse .GLB/.GLTF: ' + (err && err.message ? err.message : 'Invalid file'));
        });
      }

      const glbInput = document.getElementById('glbInput');
      document.getElementById('loadGlbBtn').onclick = () => glbInput.click();
      glbInput.onchange = e => { if (e.target.files && e.target.files[0]) loadGlbFile(e.target.files[0]); glbInput.value = ''; };
      document.getElementById('restoreBuiltInBtn').onclick = () => {
        if (mixer) { mixer.stopAllAction(); mixer = null; }
        document.getElementById('animBtn').style.display = 'none';
        registerActiveModel(buildHypercarModel(), 'V-APEX HYPERCAR 3D', false);
        showToast('Restored Built-In Hypercar');
      };
      document.getElementById('animBtn').onclick = e => {
        animPlaying = !animPlaying;
        e.target.textContent = animPlaying ? '⏸ Pause Anim' : '▶ Play Anim';
      };

      // Full-window Drag & Drop
      const dropOverlay = document.getElementById('dropOverlay');
      ['dragenter', 'dragover'].forEach(ev => addEventListener(ev, e => { e.preventDefault(); dropOverlay.classList.add('show'); }));
      ['dragleave', 'drop'].forEach(ev => addEventListener(ev, e => { e.preventDefault(); dropOverlay.classList.remove('show'); }));
      addEventListener('drop', e => {
        const f = e.dataTransfer && e.dataTransfer.files && e.dataTransfer.files[0];
        if (f) loadGlbFile(f);
      });

      // =========================================================================
      // RAYCASTER INTERACTIVE PART INSPECTOR
      // =========================================================================
      const raycaster = new T.Raycaster();
      const pointer = new T.Vector2();
      let selectedMesh = null;
      let downPos = { x: 0, y: 0 };

      renderer.domElement.addEventListener('pointerdown', e => {
        downPos = { x: e.clientX, y: e.clientY };
        controls.autoRotate = false;
        document.getElementById('spinBtn').classList.remove('active');
        camAnim = null;
      });

      renderer.domElement.addEventListener('pointerup', e => {
        if (Math.hypot(e.clientX - downPos.x, e.clientY - downPos.y) > 7) return;
        const rect = renderer.domElement.getBoundingClientRect();
        pointer.x = ((e.clientX - rect.left) / rect.width) * 2 - 1;
        pointer.y = -((e.clientY - rect.top) / rect.height) * 2 + 1;
        raycaster.setFromCamera(pointer, camera);
        if (!activeModel) return;
        const hits = raycaster.intersectObject(activeModel, true).filter(h => h.object.isMesh && h.object.visible);
        if (!hits.length) {
          document.getElementById('partCard').classList.remove('show');
          selectedMesh = null;
          return;
        }
        const m = hits[0].object;
        selectedMesh = m;
        const tris = m.geometry.index ? m.geometry.index.count / 3 : (m.geometry.attributes.position ? m.geometry.attributes.position.count / 3 : 0);
        const mat = m.userData.origMat || m.material;
        const metal = typeof mat.metalness === 'number' ? mat.metalness.toFixed(2) : '—';
        const rough = typeof mat.roughness === 'number' ? mat.roughness.toFixed(2) : '—';
        document.getElementById('partTitle').textContent = m.userData.partName || m.name || '3D Component';
        document.getElementById('partMeta').textContent =
          (m.userData.materialDesc || mat.type || 'PBR Material') +
          ' · Metal: ' + metal + ' · Rough: ' + rough + ' · ' + Math.round(tris).toLocaleString() + ' tris';
        document.getElementById('partCard').classList.add('show');
      });

      document.getElementById('closePartBtn').onclick = () => document.getElementById('partCard').classList.remove('show');
      document.getElementById('resetFromPartBtn').onclick = () => animateCameraPreset('reset');
      document.getElementById('focusPartBtn').onclick = () => {
        if (!selectedMesh) return;
        const b = new T.Box3().setFromObject(selectedMesh);
        const c = b.getCenter(new T.Vector3());
        const sz = b.getSize(new T.Vector3()).length();
        const dir = camera.position.clone().sub(c).normalize();
        animateTo(c.clone().addScaledVector(dir, Math.max(1.2, sz * 1.45)), c);
      };

      // =========================================================================
      // HD PNG SCREENSHOT EXPORT (Works on Desktop & Android Native Bridge)
      // =========================================================================
      function captureScreenshot() {
        if (bloomEnabled) composer.render();
        else renderer.render(scene, camera);
        const dataUrl = renderer.domElement.toDataURL('image/png');
        const fname = 'jarvis-3d-studio-' + Date.now() + '.png';
        try { window.parent && window.parent.postMessage({ type: 'jarvis-canvas-screenshot', dataUrl, filename: fname }, '*'); } catch (_) {}
        try {
          const a = document.createElement('a');
          a.href = dataUrl; a.download = fname; a.click();
        } catch (_) {}
        showToast('📸 Capturing HD PNG Render…');
      }
      document.getElementById('shotBtn').onclick = captureScreenshot;
      document.getElementById('shotTopBtn').onclick = captureScreenshot;

      // =========================================================================
      // WIRE ALL HUD CONTROLS & KEYBOARD SHORTCUTS
      // =========================================================================
      const hudPanel = document.getElementById('hudPanel');
      if (innerWidth < 680) hudPanel.classList.add('collapsed');
      document.getElementById('toggleHudBtn').onclick = () => hudPanel.classList.toggle('collapsed');
      document.getElementById('restoreHudBtn').onclick = () => document.body.classList.remove('hud-hidden');

      document.querySelectorAll('.tab-btn').forEach(btn => {
        btn.onclick = () => {
          document.querySelectorAll('.tab-btn').forEach(b => b.classList.toggle('active', b === btn));
          document.querySelectorAll('.tab-body').forEach(p => p.classList.toggle('active', p.id === 'tab-' + btn.dataset.tab));
        };
      });

      document.getElementById('explodeSlider').oninput = e => {
        const pct = Number(e.target.value);
        document.getElementById('explodeVal').textContent = pct + '%';
        const f = pct / 100;
        explodableParts.forEach(p => {
          if (p.userData.originalPos && p.userData.explodeDir) {
            p.position.copy(p.userData.originalPos).addScaledVector(p.userData.explodeDir, f);
          }
        });
      };

      document.querySelectorAll('[data-slice]').forEach(btn => {
        btn.onclick = () => {
          sliceAxis = btn.dataset.slice;
          document.querySelectorAll('[data-slice]').forEach(b => b.classList.toggle('active', b === btn));
          sliceSlider.disabled = sliceAxis === 'off';
          applySlicePlane();
        };
      });
      sliceSlider.oninput = applySlicePlane;

      document.querySelectorAll('[data-diag]').forEach(btn => {
        btn.onclick = () => {
          document.querySelectorAll('[data-diag]').forEach(b => b.classList.toggle('active', b === btn));
          applyDiagnosticMode(btn.dataset.diag);
        };
      });

      document.getElementById('spinBtn').onclick = e => {
        controls.autoRotate = !controls.autoRotate;
        e.target.classList.toggle('active', controls.autoRotate);
      };
      document.getElementById('spinSlider').oninput = e => {
        const s = Number(e.target.value) / 10;
        controls.autoRotateSpeed = s;
        document.getElementById('spinVal').textContent = s.toFixed(1) + '×';
      };
      document.getElementById('gridBtn').onclick = e => {
        gridHelper.visible = !gridHelper.visible;
        e.target.classList.toggle('active', gridHelper.visible);
      };
      document.getElementById('bboxBtn').onclick = e => {
        const show = !e.target.classList.contains('active');
        e.target.classList.toggle('active', show);
        if (bboxHelper) bboxHelper.visible = show;
        document.getElementById('bboxBadge').classList.toggle('show', show);
      };

      document.querySelectorAll('[data-env]').forEach(btn => {
        btn.onclick = () => {
          document.querySelectorAll('[data-env]').forEach(b => b.classList.toggle('active', b === btn));
          applyEnvPreset(btn.dataset.env);
        };
      });
      document.querySelectorAll('[data-wt]').forEach(btn => {
        btn.onclick = () => {
          document.querySelectorAll('[data-env]').forEach(b => b.classList.remove('active'));
          document.querySelectorAll('[data-wt]').forEach(b => b.classList.toggle('active', b === btn));
          applyWorldTastePreset(btn.dataset.wt);
        };
      });
      document.getElementById('lightRotSlider').oninput = e => {
        const deg = Number(e.target.value);
        lightRig.rotation.y = T.MathUtils.degToRad(deg);
        document.getElementById('lightRotVal').textContent = deg + '°';
      };
      document.getElementById('expSlider').oninput = e => {
        const v = Number(e.target.value) / 100;
        renderer.toneMappingExposure = v;
        document.getElementById('expVal').textContent = v.toFixed(2);
      };
      document.getElementById('bloomBtn').onclick = e => {
        bloomEnabled = !bloomEnabled;
        e.target.textContent = bloomEnabled ? '✨ Unreal Bloom: ON' : '✨ Unreal Bloom: OFF';
        e.target.classList.toggle('active', bloomEnabled);
      };

      document.querySelectorAll('.cam-btn').forEach(btn => {
        btn.onclick = () => animateCameraPreset(btn.dataset.cam);
      });

      addEventListener('keydown', e => {
        if (e.target && (e.target.tagName === 'INPUT' || e.target.tagName === 'TEXTAREA')) return;
        const k = e.key.toLowerCase();
        if (k === 'r') animateCameraPreset('reset');
        else if (e.code === 'Space') { e.preventDefault(); controls.autoRotate = !controls.autoRotate; document.getElementById('spinBtn').classList.toggle('active', controls.autoRotate); }
        else if (k === 'h') document.body.classList.toggle('hud-hidden');
        else if (k === '1') animateCameraPreset('hero');
        else if (k === '2') animateCameraPreset('front');
        else if (k === '3') animateCameraPreset('rear');
        else if (k === '4') animateCameraPreset('side');
        else if (k === '5') animateCameraPreset('top');
        else if (k === '6') animateCameraPreset('macro');
      });

      addEventListener('resize', () => {
        camera.aspect = innerWidth / innerHeight;
        camera.updateProjectionMatrix();
        renderer.setSize(innerWidth, innerHeight);
        composer.setSize(innerWidth, innerHeight);
      });

      // Boot Built-In Procedural Hypercar
      registerActiveModel(buildHypercarModel(), 'V-APEX HYPERCAR 3D', false);

      let last = performance.now(), frames = 0, fpsAcc = 0;
      function animate(now) {
        requestAnimationFrame(animate);
        const dt = Math.min(0.05, (now - last) / 1000);
        last = now;

        if (mixer && animPlaying) mixer.update(dt);
        if (camAnim) {
          camAnim.t = Math.min(1, camAnim.t + dt * 2.2);
          const ease = 1 - Math.pow(1 - camAnim.t, 3);
          camera.position.lerpVectors(camAnim.fromPos, camAnim.toPos, ease);
          controls.target.lerpVectors(camAnim.fromTarget, camAnim.toTarget, ease);
          if (camAnim.t >= 1) camAnim = null;
        }
        controls.update();

        if (bloomEnabled) composer.render();
        else renderer.render(scene, camera);

        frames++; fpsAcc += dt;
        if (fpsAcc >= 0.5) {
          const fps = Math.min(60, Math.round(frames / fpsAcc));
          document.getElementById('fpsMini').textContent = fps + ' FPS · PBR Studio';
          document.getElementById('statFps').textContent = fps + ' FPS';
          document.getElementById('statCalls').textContent = String(renderer.info.render.calls);
          frames = 0; fpsAcc = 0;
        }
      }
      requestAnimationFrame(animate);
      console.log('Pro 360° Photorealistic 3D Inspection Studio ready.');
    })();
  </script>
</body>
</html>`;
