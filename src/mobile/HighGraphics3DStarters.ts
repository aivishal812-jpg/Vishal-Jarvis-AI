/**
 * High-graphics 60 FPS 3D showcase starters for Jarvis Studio.
 * Uses pre-bundled offline Three.js r180 AAA addons (Sky, Water, RoomEnvironment IBL,
 * ACESFilmicToneMapping, EffectComposer + UnrealBloomPass) and Tone.js procedural SFX.
 */

export const OFFLINE_FIGHTER_JET_3D_STARTER = `<!doctype html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
  <title>Ace Falcon 3D — Realistic 60 FPS Fighter Jet</title>
  <style>
    * { box-sizing: border-box; margin: 0; padding: 0; user-select: none; -webkit-user-select: none; }
    html, body { width: 100%; height: 100%; overflow: hidden; background: #050a14; font-family: system-ui, -apple-system, sans-serif; color: #e2f1ff; }
    canvas { display: block; width: 100%; height: 100%; touch-action: none; }
    .hud-top {
      position: fixed; top: 10px; left: 10px; right: 10px; display: flex; justify-content: space-between;
      align-items: flex-start; gap: 8px; pointer-events: none; z-index: 12;
    }
    .glass {
      pointer-events: auto; background: rgba(7, 15, 28, 0.72); border: 1px solid rgba(56, 189, 248, 0.35);
      border-radius: 14px; padding: 7px 11px; backdrop-filter: blur(8px);
      box-shadow: 0 8px 24px rgba(0,0,0,0.38);
    }
    .telemetry { display: flex; gap: 12px; font-size: 11.5px; font-weight: 700; letter-spacing: 0.04em; }
    .telemetry span b { color: #38bdf8; font-size: 13px; }
    .telemetry .fps b { color: #4ade80; }
    .controls-top { display: flex; gap: 6px; flex-wrap: wrap; justify-content: flex-end; }
    .chip {
      pointer-events: auto; border: 1px solid rgba(148, 197, 255, 0.38); background: rgba(15, 23, 42, 0.8);
      color: #e0f2fe; border-radius: 999px; padding: 6px 11px; font: 700 11px system-ui, sans-serif; cursor: pointer;
    }
    .chip.active { background: #0284c7; border-color: #7dd3fc; color: #fff; }
    .crosshair {
      position: fixed; left: 50%; top: 48%; transform: translate(-50%, -50%);
      width: 58px; height: 58px; pointer-events: none; z-index: 10;
    }
    .crosshair::before, .crosshair::after {
      content: ''; position: absolute; inset: 0; border-radius: 50%;
      border: 1.5px solid rgba(56, 189, 248, 0.55);
    }
    .crosshair::after { inset: 16px; border-color: rgba(74, 222, 128, 0.85); }
    .crosshair.locked::before { border-color: #f43f5e; box-shadow: 0 0 18px rgba(244, 63, 94, 0.75); }
    .radar-wrap {
      position: fixed; top: 62px; right: 12px; width: 88px; height: 88px; border-radius: 50%;
      background: rgba(5, 16, 28, 0.76); border: 1.5px solid rgba(56, 189, 248, 0.45); z-index: 11; overflow: hidden;
    }
    #radar { width: 88px; height: 88px; display: block; }
    .shield-bar {
      position: fixed; top: 62px; left: 12px; width: 148px; z-index: 11; pointer-events: none;
    }
    .bar-track { height: 7px; border-radius: 999px; background: rgba(255,255,255,0.14); overflow: hidden; margin-top: 4px; }
    .bar-fill { height: 100%; width: 100%; background: linear-gradient(90deg, #22c55e, #38bdf8); transition: width 0.15s; }
    .touch-ui {
      position: fixed; left: 14px; right: 14px; bottom: 16px; display: flex;
      justify-content: space-between; align-items: flex-end; pointer-events: none; z-index: 14;
    }
    .stick-base {
      pointer-events: auto; width: 124px; height: 124px; border-radius: 50%; position: relative;
      background: radial-gradient(circle, rgba(56,189,248,0.16), rgba(15,23,42,0.58));
      border: 1.5px solid rgba(125,211,252,0.42); touch-action: none;
    }
    .stick-knob {
      position: absolute; left: 50%; top: 50%; width: 48px; height: 48px; margin: -24px 0 0 -24px;
      border-radius: 50%; background: radial-gradient(circle at 35% 35%, #7dd3fc, #0284c7);
      box-shadow: 0 0 18px rgba(56,189,248,0.65); border: 1.5px solid #e0f2fe;
    }
    .action-pad { pointer-events: auto; display: grid; grid-template-columns: 1fr 1fr; gap: 9px; }
    .act-btn {
      width: 68px; height: 68px; border-radius: 50%; border: 1.5px solid rgba(255,255,255,0.35);
      background: rgba(15, 23, 42, 0.78); color: #fff; font: 800 11px system-ui, sans-serif;
      display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 2px;
      box-shadow: 0 8px 20px rgba(0,0,0,0.42); touch-action: none;
    }
    .act-btn.fire { background: radial-gradient(circle at 35% 30%, #fb7185, #be123c); border-color: #fda4af; }
    .act-btn.missile { background: radial-gradient(circle at 35% 30%, #fbbf24, #d97706); border-color: #fde68a; }
    .act-btn.boost { grid-column: span 2; width: 145px; height: 42px; border-radius: 999px; background: linear-gradient(90deg, #0284c7, #2563eb); border-color: #7dd3fc; }
    .act-btn:active { transform: scale(0.94); }
    .toast {
      position: fixed; left: 50%; top: 108px; transform: translateX(-50%); padding: 6px 14px; border-radius: 999px;
      background: rgba(14, 165, 233, 0.88); color: #fff; font: 800 12px system-ui, sans-serif;
      letter-spacing: 0.06em; opacity: 0; transition: opacity 0.22s; pointer-events: none; z-index: 16;
    }
    .toast.show { opacity: 1; }
  </style>
  <script src="https://appassets.androidplatform.net/assets/canvas-three.js"></script>
  <script src="https://appassets.androidplatform.net/assets/canvas-tone.js"></script>
</head>
<body>
  <div class="hud-top">
    <div class="glass telemetry">
      <span class="fps">FPS <b id="fpsVal">60</b></span>
      <span>MACH <b id="spdVal">1.2</b></span>
      <span>ALT <b id="altVal">4200</b></span>
      <span>KILLS <b id="scoreVal">0</b></span>
    </div>
    <div class="controls-top">
      <button id="camBtn" class="chip active">CAM: CHASE</button>
      <button id="gfxBtn" class="chip active">GFX: ULTRA</button>
      <button id="sfxBtn" class="chip">SFX: ON</button>
    </div>
  </div>

  <div class="shield-bar glass">
    <div style="display:flex;justify-content:space-between;font-size:10.5px;font-weight:800;color:#bae6fd">
      <span>HULL SHIELD</span><span id="hpTxt">100%</span>
    </div>
    <div class="bar-track"><div id="hpFill" class="bar-fill"></div></div>
  </div>

  <div class="radar-wrap"><canvas id="radar" width="88" height="88"></canvas></div>
  <div id="crosshair" class="crosshair"></div>
  <div id="toast" class="toast">TARGET DESTROYED +100</div>

  <div class="touch-ui">
    <div id="stickBase" class="stick-base"><div id="stickKnob" class="stick-knob"></div></div>
    <div class="action-pad">
      <button id="fireBtn" class="act-btn fire">GUN<small style="opacity:.8">VULCAN</small></button>
      <button id="missileBtn" class="act-btn missile">LOCK<small style="opacity:.8">MISSILE</small></button>
      <button id="boostBtn" class="act-btn boost">⚡ AFTERBURNER BOOST</button>
    </div>
  </div>

  <script>
    (function () {
      const T = window.THREE;
      // Renderer configured for realistic PBR lighting + locked 60 FPS mobile efficiency
      const renderer = new T.WebGLRenderer({ antialias: true, powerPreference: 'high-performance' });
      renderer.setPixelRatio(Math.min(1.6, window.devicePixelRatio || 1));
      renderer.setSize(innerWidth, innerHeight);
      renderer.toneMapping = T.ACESFilmicToneMapping;
      renderer.toneMappingExposure = 0.92;
      renderer.outputColorSpace = T.SRGBColorSpace;
      document.body.appendChild(renderer.domElement);

      const scene = new T.Scene();
      scene.fog = new T.FogExp2(0xc8dcf0, 0.00072);

      const camera = new T.PerspectiveCamera(62, innerWidth / innerHeight, 0.25, 3200);

      // Instant PBR studio/sky reflections using RoomEnvironment (zero external download)
      const pmrem = new T.PMREMGenerator(renderer);
      scene.environment = pmrem.fromScene(new T.RoomEnvironment(), 0.04).texture;
      scene.environmentIntensity = 0.85;

      // Physically-based Rayleigh/Mie atmospheric Sky
      const sky = new T.Sky();
      sky.scale.setScalar(4500);
      scene.add(sky);
      const sunVec = new T.Vector3();
      const skyU = sky.material.uniforms;
      skyU['turbidity'].value = 4.2;
      skyU['rayleigh'].value = 1.9;
      skyU['mieCoefficient'].value = 0.006;
      skyU['mieDirectionalG'].value = 0.84;
      const phi = T.MathUtils.degToRad(90 - 14);
      const theta = T.MathUtils.degToRad(152);
      sunVec.setFromSphericalCoords(1, phi, theta);
      skyU['sunPosition'].value.copy(sunVec);

      const hemi = new T.HemisphereLight(0xdbeafe, 0x1e3a5f, 1.1);
      scene.add(hemi);
      const sunLight = new T.DirectionalLight(0xfff1d6, 2.8);
      sunLight.position.copy(sunVec).multiplyScalar(300);
      scene.add(sunLight);

      // Procedural high-detail ocean normal map (100% offline CanvasTexture)
      function createOceanNormals() {
        const c = document.createElement('canvas');
        c.width = c.height = 256;
        const ctx = c.getContext('2d');
        const img = ctx.createImageData(256, 256);
        for (let y = 0; y < 256; y++) {
          for (let x = 0; x < 256; x++) {
            const u = (x / 256) * Math.PI * 2;
            const v = (y / 256) * Math.PI * 2;
            const dx = Math.cos(u * 4 + v * 2) * 0.45 + Math.cos(u * 9 - v * 5) * 0.28 + Math.sin(u * 15 + v * 11) * 0.14;
            const dy = Math.sin(u * 3 - v * 5) * 0.45 + Math.sin(u * 7 + v * 8) * 0.28 + Math.cos(u * 13 - v * 9) * 0.14;
            const i = (y * 256 + x) * 4;
            img.data[i] = Math.floor((dx * 0.5 + 0.5) * 255);
            img.data[i + 1] = Math.floor((dy * 0.5 + 0.5) * 255);
            img.data[i + 2] = 242;
            img.data[i + 3] = 255;
          }
        }
        ctx.putImageData(img, 0, 0);
        const tex = new T.CanvasTexture(c);
        tex.wrapS = tex.wrapT = T.RepeatWrapping;
        return tex;
      }

      const waterGeo = new T.PlaneGeometry(4200, 4200);
      const water = new T.Water(waterGeo, {
        textureWidth: 256,
        textureHeight: 256,
        waterNormals: createOceanNormals(),
        sunDirection: sunVec.clone().normalize(),
        sunColor: 0xffd59a,
        waterColor: 0x072c4a,
        distortionScale: 2.6,
        fog: true,
      });
      water.rotation.x = -Math.PI / 2;
      water.position.y = 0;
      scene.add(water);

      // Post-Processing Composer with UnrealBloomPass (Glowing afterburners & explosions)
      const composer = new T.EffectComposer(renderer);
      composer.addPass(new T.RenderPass(scene, camera));
      const bloomPass = new T.UnrealBloomPass(new T.Vector2(innerWidth, innerHeight), 0.55, 0.45, 0.82);
      composer.addPass(bloomPass);
      composer.addPass(new T.OutputPass());
      let ultraBloom = true;

      // Instanced Volcanic Island Peaks (single draw call -> 60 FPS)
      const islandCount = 28;
      const islandGeo = new T.ConeGeometry(1, 1, 7);
      const islandMat = new T.MeshStandardMaterial({ color: 0x334155, roughness: 0.9, metalness: 0.08, flatShading: true });
      const islands = new T.InstancedMesh(islandGeo, islandMat, islandCount);
      const dummy = new T.Object3D();
      for (let i = 0; i < islandCount; i++) {
        const ang = (i / islandCount) * Math.PI * 2 + Math.random() * 0.4;
        const dist = 320 + Math.random() * 1150;
        const rad = 55 + Math.random() * 110;
        const h = 45 + Math.random() * 145;
        dummy.position.set(Math.cos(ang) * dist, h * 0.42, Math.sin(ang) * dist);
        dummy.scale.set(rad, h, rad * (0.75 + Math.random() * 0.5));
        dummy.rotation.set(0, Math.random() * Math.PI, 0);
        dummy.updateMatrix();
        islands.setMatrixAt(i, dummy.matrix);
      }
      scene.add(islands);

      // Instanced Volumetric-style Sunlit Clouds (single draw call -> 60 FPS)
      const cloudCount = 110;
      const cloudGeo = new T.DodecahedronGeometry(1, 1);
      const cloudMat = new T.MeshStandardMaterial({ color: 0xf8fafc, roughness: 0.96, metalness: 0.0, transparent: true, opacity: 0.86 });
      const clouds = new T.InstancedMesh(cloudGeo, cloudMat, cloudCount);
      const cloudData = [];
      for (let i = 0; i < cloudCount; i++) {
        const cx = (Math.random() - 0.5) * 2400;
        const cy = 120 + Math.random() * 210;
        const cz = (Math.random() - 0.5) * 2400;
        const sx = 24 + Math.random() * 52;
        const sy = 9 + Math.random() * 16;
        const sz = 20 + Math.random() * 44;
        cloudData.push({ cx, cy, cz, sx, sy, sz });
        dummy.position.set(cx, cy, cz);
        dummy.scale.set(sx, sy, sz);
        dummy.rotation.set(0, Math.random() * 3, 0);
        dummy.updateMatrix();
        clouds.setMatrixAt(i, dummy.matrix);
      }
      scene.add(clouds);

      // High-Detail Stealth Fighter Jet Builder (F-22 / Su-57 geometry + PBR stealth paint)
      function buildFighterJet(isEnemy) {
        const g = new T.Group();
        const bodyMat = new T.MeshStandardMaterial({
          color: isEnemy ? 0x3b1f2b : 0x5c6b7c,
          metalness: 0.72,
          roughness: 0.26,
        });
        const darkMat = new T.MeshStandardMaterial({ color: 0x1e293b, metalness: 0.82, roughness: 0.34 });
        const accentMat = new T.MeshStandardMaterial({
          color: isEnemy ? 0xf43f5e : 0x38bdf8,
          emissive: isEnemy ? 0x9f1239 : 0x0369a1,
          emissiveIntensity: 1.4,
          roughness: 0.3,
        });
        const canopyMat = new T.MeshPhysicalMaterial({
          color: isEnemy ? 0x3f0d12 : 0x1b3b5c,
          metalness: 0.15,
          roughness: 0.06,
          clearcoat: 1.0,
          clearcoatRoughness: 0.05,
          transparent: true,
          opacity: 0.82,
        });

        // Main Fuselage & Nose Cone
        const fuse = new T.Mesh(new T.CylinderGeometry(0.42, 0.72, 6.2, 10), bodyMat);
        fuse.rotation.x = Math.PI / 2;
        fuse.scale.set(1.35, 1, 0.62);
        g.add(fuse);

        const nose = new T.Mesh(new T.ConeGeometry(0.56, 2.9, 10), darkMat);
        nose.rotation.x = -Math.PI / 2;
        nose.position.set(0, -0.02, -4.52);
        nose.scale.set(1.0, 1.0, 0.65);
        g.add(nose);

        // Glossy Cockpit Canopy + Pilot Helmet
        const canopy = new T.Mesh(new T.SphereGeometry(0.56, 16, 12), canopyMat);
        canopy.scale.set(0.88, 0.72, 2.35);
        canopy.position.set(0, 0.36, -1.55);
        g.add(canopy);
        const pilot = new T.Mesh(new T.SphereGeometry(0.22, 10, 10), new T.MeshStandardMaterial({ color: 0xf8fafc, roughness: 0.25 }));
        pilot.position.set(0, 0.34, -1.45);
        g.add(pilot);

        // Swept Stealth Delta Wings (ExtrudeGeometry)
        const wingShape = new T.Shape();
        wingShape.moveTo(0, -1.6);
        wingShape.lineTo(4.6, 1.4);
        wingShape.lineTo(4.4, 2.1);
        wingShape.lineTo(0.8, 1.9);
        wingShape.lineTo(0, 2.3);
        wingShape.lineTo(-0.8, 1.9);
        wingShape.lineTo(-4.4, 2.1);
        wingShape.lineTo(-4.6, 1.4);
        wingShape.closePath();
        const wingGeo = new T.ExtrudeGeometry(wingShape, { depth: 0.14, bevelEnabled: true, bevelThickness: 0.04, bevelSize: 0.04, bevelSegments: 2 });
        const wings = new T.Mesh(wingGeo, bodyMat);
        wings.rotation.x = Math.PI / 2;
        wings.position.set(0, 0.04, 0.45);
        g.add(wings);

        // Rear Elevators
        const tailWing = new T.Mesh(new T.BoxGeometry(4.1, 0.09, 1.05), bodyMat);
        tailWing.position.set(0, 0.02, 2.9);
        g.add(tailWing);

        // Twin Angled Vertical Stealth Tail Stabilizers
        [-0.78, 0.78].forEach((sx, idx) => {
          const fin = new T.Mesh(new T.BoxGeometry(0.11, 1.55, 1.55), bodyMat);
          fin.position.set(sx, 0.78, 2.42);
          fin.rotation.z = idx === 0 ? 0.34 : -0.34;
          g.add(fin);

          const stripe = new T.Mesh(new T.BoxGeometry(0.13, 0.16, 1.2), accentMat);
          stripe.position.set(sx * 1.12, 1.2, 2.45);
          stripe.rotation.z = idx === 0 ? 0.34 : -0.34;
          g.add(stripe);

          // Twin Titanium Thruster Nozzles + Glowing Afterburner Cones
          const noz = new T.Mesh(new T.CylinderGeometry(0.32, 0.27, 0.85, 12), darkMat);
          noz.rotation.x = Math.PI / 2;
          noz.position.set(sx * 0.56, -0.02, 3.35);
          g.add(noz);

          const flame = new T.Mesh(
            new T.ConeGeometry(0.26, 2.6, 12),
            new T.MeshBasicMaterial({ color: isEnemy ? 0xff4d6d : 0x38bdf8, transparent: true, opacity: 0.92 })
          );
          flame.rotation.x = Math.PI / 2;
          flame.position.set(sx * 0.56, -0.02, 4.95);
          flame.name = 'flame';
          g.add(flame);

          // Under-wing Air-to-Air Missiles
          const mis = new T.Mesh(new T.CylinderGeometry(0.08, 0.08, 1.85, 8), new T.MeshStandardMaterial({ color: 0xe2e8f0, metalness: 0.5, roughness: 0.3 }));
          mis.rotation.x = Math.PI / 2;
          mis.position.set(sx * 3.1, -0.22, 0.8);
          g.add(mis);
        });

        // Wingtip Strobes (Red Port / Green Starboard)
        const portLight = new T.Mesh(new T.SphereGeometry(0.11, 8, 8), new T.MeshBasicMaterial({ color: 0xff2e55 }));
        portLight.position.set(-4.5, 0.02, 1.85);
        g.add(portLight);
        const stbdLight = new T.Mesh(new T.SphereGeometry(0.11, 8, 8), new T.MeshBasicMaterial({ color: 0x22ff88 }));
        stbdLight.position.set(4.5, 0.02, 1.85);
        g.add(stbdLight);

        return g;
      }

      const player = buildFighterJet(false);
      player.position.set(0, 78, 0);
      scene.add(player);

      const jetLight = new T.PointLight(0x38bdf8, 4, 24);
      jetLight.position.set(0, 0, 5.2);
      player.add(jetLight);

      // Procedural Audio via Tone.js (zero external mp3 files)
      let sfxEnabled = true;
      let audioReady = false;
      let gunSynth = null, boomSynth = null, lockSynth = null;
      function initAudio() {
        if (audioReady || !window.Tone) return;
        audioReady = true;
        try {
          Tone.start();
          gunSynth = new Tone.NoiseSynth({ noise: { type: 'white' }, envelope: { attack: 0.002, decay: 0.055, sustain: 0 } }).toDestination();
          gunSynth.volume.value = -15;
          boomSynth = new Tone.MembraneSynth({ pitchDecay: 0.14, octaves: 5 }).toDestination();
          boomSynth.volume.value = -4;
          lockSynth = new Tone.Synth({ oscillator: { type: 'triangle' }, envelope: { attack: 0.005, decay: 0.1, sustain: 0 } }).toDestination();
          lockSynth.volume.value = -12;
        } catch (_) {}
      }

      // Enemies, Projectiles, Explosions (pooled / lightweight for locked 60 FPS)
      const enemies = [];
      function spawnEnemy(index) {
        const mesh = buildFighterJet(true);
        const ang = (index / 5) * Math.PI * 2 + Math.random() * 0.6;
        const dist = 210 + Math.random() * 190;
        mesh.position.set(player.position.x + Math.cos(ang) * dist, 70 + Math.random() * 75, player.position.z + Math.sin(ang) * dist);
        scene.add(mesh);
        enemies.push({ mesh, hp: 3, phase: Math.random() * 6.28, speed: 58 + Math.random() * 18, fireCd: 1.5 + Math.random() * 2 });
      }
      for (let i = 0; i < 6; i++) spawnEnemy(i);

      const shots = [];
      const shotGeo = new T.BoxGeometry(0.18, 0.18, 4.2);
      const playerShotMat = new T.MeshBasicMaterial({ color: 0x38bdf8 });
      const missileMat = new T.MeshBasicMaterial({ color: 0xfbbf24 });
      const enemyShotMat = new T.MeshBasicMaterial({ color: 0xff3b5c });

      const sparks = [];
      const sparkGeo = new T.IcosahedronGeometry(0.9, 0);

      function spawnExplosion(pos) {
        if (sfxEnabled && boomSynth) try { boomSynth.triggerAttackRelease('C1', '4n'); } catch (_) {}
        for (let i = 0; i < 16; i++) {
          const mat = new T.MeshBasicMaterial({ color: i % 2 === 0 ? 0xff7b00 : 0xffe066, transparent: true, opacity: 1 });
          const m = new T.Mesh(sparkGeo, mat);
          m.position.copy(pos);
          const v = new T.Vector3((Math.random() - 0.5) * 48, (Math.random() - 0.5) * 48, (Math.random() - 0.5) * 48);
          scene.add(m);
          sparks.push({ m, v, life: 0.85 });
        }
      }

      let toastTimer = 0;
      const toastEl = document.getElementById('toast');
      function showToast(txt) {
        toastEl.textContent = txt;
        toastEl.classList.add('show');
        toastTimer = 1.6;
      }

      // Flight State & Inputs
      let yaw = 0, pitch = 0, roll = 0;
      let speed = 78;
      let kills = 0, hp = 100;
      let camMode = 0; // 0: Chase, 1: Cockpit, 2: Cinematic
      let boosting = false, firing = false;
      let gunCd = 0, missileCd = 0;
      let stickX = 0, stickY = 0;
      const keys = {};

      addEventListener('keydown', e => { keys[e.code] = true; initAudio(); });
      addEventListener('keyup', e => { keys[e.code] = false; });

      // Smooth Virtual Flight Stick
      const stickBase = document.getElementById('stickBase');
      const stickKnob = document.getElementById('stickKnob');
      let stickId = null;
      function updateStick(clientX, clientY) {
        const r = stickBase.getBoundingClientRect();
        const dx = clientX - (r.left + r.width / 2);
        const dy = clientY - (r.top + r.height / 2);
        const maxR = r.width * 0.38;
        const len = Math.hypot(dx, dy);
        const cl = Math.min(len, maxR);
        const nx = len > 0.001 ? (dx / len) * cl : 0;
        const ny = len > 0.001 ? (dy / len) * cl : 0;
        stickKnob.style.transform = 'translate(' + nx + 'px,' + ny + 'px)';
        stickX = nx / maxR;
        stickY = ny / maxR;
      }
      stickBase.addEventListener('pointerdown', e => { initAudio(); stickId = e.pointerId; stickBase.setPointerCapture(e.pointerId); updateStick(e.clientX, e.clientY); });
      stickBase.addEventListener('pointermove', e => { if (e.pointerId === stickId) updateStick(e.clientX, e.clientY); });
      function resetStick() { stickId = null; stickX = 0; stickY = 0; stickKnob.style.transform = 'translate(0,0)'; }
      stickBase.addEventListener('pointerup', resetStick);
      stickBase.addEventListener('pointercancel', resetStick);

      const fireBtn = document.getElementById('fireBtn');
      fireBtn.addEventListener('pointerdown', () => { initAudio(); firing = true; });
      fireBtn.addEventListener('pointerup', () => { firing = false; });
      fireBtn.addEventListener('pointerleave', () => { firing = false; });

      const boostBtn = document.getElementById('boostBtn');
      boostBtn.addEventListener('pointerdown', () => { initAudio(); boosting = true; });
      boostBtn.addEventListener('pointerup', () => { boosting = false; });
      boostBtn.addEventListener('pointerleave', () => { boosting = false; });

      function fireWeapon(isMissile) {
        initAudio();
        const fwd = new T.Vector3(0, 0, -1).applyQuaternion(player.quaternion).normalize();
        const offsets = isMissile ? [0] : [-1.2, 1.2];
        let locked = null;
        if (isMissile) {
          let bestDot = 0.82;
          for (const e of enemies) {
            const dir = e.mesh.position.clone().sub(player.position).normalize();
            const d = fwd.dot(dir);
            if (d > bestDot) { bestDot = d; locked = e; }
          }
          if (sfxEnabled && lockSynth) try { lockSynth.triggerAttackRelease(locked ? 'A5' : 'E4', '16n'); } catch (_) {}
          showToast(locked ? '🔥 HOMING MISSILE LOCKED' : '🚀 MISSILE LAUNCHED');
        } else if (sfxEnabled && gunSynth) {
          try { gunSynth.triggerAttackRelease('32n'); } catch (_) {}
        }
        offsets.forEach(ox => {
          const m = new T.Mesh(shotGeo, isMissile ? missileMat : playerShotMat);
          m.scale.set(isMissile ? 2.1 : 1, isMissile ? 2.1 : 1, isMissile ? 1.8 : 1);
          const side = new T.Vector3(ox, -0.25, -2.5).applyQuaternion(player.quaternion);
          m.position.copy(player.position).add(side);
          m.quaternion.copy(player.quaternion);
          scene.add(m);
          shots.push({
            m,
            v: fwd.clone().multiplyScalar(isMissile ? 210 : 275),
            life: isMissile ? 3.8 : 1.8,
            fromPlayer: true,
            target: locked,
            dmg: isMissile ? 3 : 1,
          });
        });
      }

      document.getElementById('missileBtn').onclick = () => {
        if (missileCd <= 0) { fireWeapon(true); missileCd = 1.1; }
      };
      const camLabels = ['CAM: CHASE', 'CAM: COCKPIT', 'CAM: CINEMA'];
      document.getElementById('camBtn').onclick = e => {
        camMode = (camMode + 1) % 3;
        e.target.textContent = camLabels[camMode];
      };
      document.getElementById('gfxBtn').onclick = e => {
        ultraBloom = !ultraBloom;
        e.target.textContent = ultraBloom ? 'GFX: ULTRA' : 'GFX: 60FPS';
        e.target.classList.toggle('active', ultraBloom);
      };
      document.getElementById('sfxBtn').onclick = e => {
        sfxEnabled = !sfxEnabled;
        e.target.textContent = sfxEnabled ? 'SFX: ON' : 'SFX: OFF';
      };

      const radarCtx = document.getElementById('radar').getContext('2d');
      const crossEl = document.getElementById('crosshair');
      const fpsEl = document.getElementById('fpsVal');
      const spdEl = document.getElementById('spdVal');
      const altEl = document.getElementById('altVal');
      const scoreEl = document.getElementById('scoreVal');
      const hpFill = document.getElementById('hpFill');
      const hpTxt = document.getElementById('hpTxt');

      addEventListener('resize', () => {
        camera.aspect = innerWidth / innerHeight;
        camera.updateProjectionMatrix();
        renderer.setSize(innerWidth, innerHeight);
        composer.setSize(innerWidth, innerHeight);
      });

      const tmpFwd = new T.Vector3();
      const camGoal = new T.Vector3();
      const lookGoal = new T.Vector3();
      let last = performance.now(), frames = 0, fpsAcc = 0;

      function animate(now) {
        requestAnimationFrame(animate);
        const dt = Math.min(0.05, (now - last) / 1000);
        last = now;

        // Live FPS measurement
        frames++; fpsAcc += dt;
        if (fpsAcc >= 0.45) {
          fpsEl.textContent = String(Math.min(60, Math.round(frames / fpsAcc)));
          frames = 0; fpsAcc = 0;
        }
        if (toastTimer > 0) {
          toastTimer -= dt;
          if (toastTimer <= 0) toastEl.classList.remove('show');
        }

        // Input blending (touch stick + keyboard)
        const ix = stickX + (keys['KeyD'] || keys['ArrowRight'] ? 1 : 0) - (keys['KeyA'] || keys['ArrowLeft'] ? 1 : 0);
        const iy = stickY + (keys['KeyS'] || keys['ArrowDown'] ? 1 : 0) - (keys['KeyW'] || keys['ArrowUp'] ? 1 : 0);
        const isBoost = boosting || keys['ShiftLeft'] || keys['ShiftRight'];
        const isFire = firing || keys['Space'];
        if (keys['KeyM'] && missileCd <= 0) { fireWeapon(true); missileCd = 1.1; }

        const targetSpeed = isBoost ? 148 : 82;
        speed += (targetSpeed - speed) * Math.min(1, dt * 4);
        yaw -= ix * dt * 1.55;
        pitch = T.MathUtils.clamp(pitch - iy * dt * 1.25, -0.78, 0.78);
        const targetRoll = T.MathUtils.clamp(-ix * 0.92, -1.05, 1.05);
        roll += (targetRoll - roll) * Math.min(1, dt * 6);
        if (Math.abs(iy) < 0.08) pitch *= (1 - dt * 0.9);

        player.rotation.order = 'YXZ';
        player.rotation.set(pitch, yaw, roll);
        tmpFwd.set(0, 0, -1).applyQuaternion(player.quaternion);
        player.position.addScaledVector(tmpFwd, speed * dt);
        player.position.y = T.MathUtils.clamp(player.position.y, 12, 340);

        // Animate twin afterburner plasma cones
        const pulse = (isBoost ? 1.85 : 0.95) + Math.sin(now * 0.04) * 0.18;
        player.children.forEach(c => {
          if (c.name === 'flame') c.scale.set(isBoost ? 1.35 : 0.95, pulse, isBoost ? 1.35 : 0.95);
        });
        jetLight.intensity = isBoost ? 9 : 3.5;

        // Keep ocean centered beneath jet for endless flight
        water.position.x = player.position.x;
        water.position.z = player.position.z;
        water.material.uniforms['time'].value += dt * 0.95;

        // Fire weapons
        gunCd -= dt; missileCd -= dt;
        if (isFire && gunCd <= 0) { fireWeapon(false); gunCd = 0.11; }

        // Enemy AI Fighters
        let hasLock = false;
        for (let i = enemies.length - 1; i >= 0; i--) {
          const e = enemies[i];
          e.phase += dt * 0.65;
          const desired = new T.Vector3(
            player.position.x + Math.cos(e.phase) * 165,
            68 + Math.sin(e.phase * 1.3) * 38,
            player.position.z + Math.sin(e.phase) * 165
          );
          const toGoal = desired.sub(e.mesh.position).normalize();
          e.mesh.position.addScaledVector(toGoal, e.speed * dt);
          e.mesh.lookAt(e.mesh.position.clone().add(toGoal));
          e.mesh.rotateY(Math.PI);

          const toEnemy = e.mesh.position.clone().sub(player.position);
          const dist = toEnemy.length();
          if (dist < 420 && tmpFwd.dot(toEnemy.normalize()) > 0.9) hasLock = true;
          if (dist > 850) {
            e.mesh.position.copy(player.position).add(new T.Vector3((Math.random() - 0.5) * 400, 30, -280));
          }

          e.fireCd -= dt;
          if (e.fireCd <= 0 && dist < 240) {
            e.fireCd = 2.6 + Math.random() * 1.5;
            const aim = player.position.clone().sub(e.mesh.position).normalize();
            const sm = new T.Mesh(shotGeo, enemyShotMat);
            sm.position.copy(e.mesh.position);
            sm.lookAt(player.position);
            scene.add(sm);
            shots.push({ m: sm, v: aim.multiplyScalar(155), life: 2.2, fromPlayer: false, target: null, dmg: 8 });
          }
        }
        crossEl.classList.toggle('locked', hasLock);

        // Update projectiles & collisions
        for (let i = shots.length - 1; i >= 0; i--) {
          const s = shots[i];
          s.life -= dt;
          if (s.target && enemies.includes(s.target)) {
            const steer = s.target.mesh.position.clone().sub(s.m.position).normalize().multiplyScalar(225);
            s.v.lerp(steer, Math.min(1, dt * 6.5));
            s.m.lookAt(s.m.position.clone().add(s.v));
          }
          s.m.position.addScaledVector(s.v, dt);

          let hit = false;
          if (s.fromPlayer) {
            for (let j = enemies.length - 1; j >= 0; j--) {
              const e = enemies[j];
              if (s.m.position.distanceTo(e.mesh.position) < 9.5) {
                e.hp -= s.dmg;
                hit = true;
                if (e.hp <= 0) {
                  spawnExplosion(e.mesh.position);
                  scene.remove(e.mesh);
                  enemies.splice(j, 1);
                  kills++;
                  scoreEl.textContent = String(kills);
                  showToast('💥 BOGEY DOWN · KILLS ' + kills);
                  spawnEnemy(kills);
                }
                break;
              }
            }
          } else if (s.m.position.distanceTo(player.position) < 5.5) {
            hit = true;
            hp = Math.max(0, hp - s.dmg);
            if (hp <= 0) { hp = 100; showToast('🛡️ SHIELD RECHARGED'); }
            hpFill.style.width = hp + '%';
            hpTxt.textContent = hp + '%';
          }
          if (hit || s.life <= 0) {
            scene.remove(s.m);
            shots.splice(i, 1);
          }
        }

        // Update explosion sparks
        for (let i = sparks.length - 1; i >= 0; i--) {
          const sp = sparks[i];
          sp.life -= dt;
          sp.m.position.addScaledVector(sp.v, dt);
          sp.m.scale.setScalar(Math.max(0.01, sp.life * 2.4));
          sp.m.material.opacity = Math.max(0, sp.life);
          if (sp.life <= 0) { scene.remove(sp.m); sp.m.material.dispose(); sparks.splice(i, 1); }
        }

        // Camera Modes (Chase / Cockpit / Cinema)
        if (camMode === 1) {
          player.visible = false;
          camGoal.set(0, 0.52, -1.65).applyQuaternion(player.quaternion).add(player.position);
          camera.position.copy(camGoal);
          camera.quaternion.copy(player.quaternion);
        } else {
          player.visible = true;
          const off = camMode === 0 ? new T.Vector3(0, 3.6, isBoost ? 14.5 : 12.2) : new T.Vector3(6.8, 2.8, 13.5);
          camGoal.copy(off).applyQuaternion(player.quaternion).add(player.position);
          camera.position.lerp(camGoal, Math.min(1, dt * 8.5));
          lookGoal.copy(player.position).addScaledVector(tmpFwd, 26);
          camera.lookAt(lookGoal);
        }

        // Telemetry & Live Radar
        spdEl.textContent = (speed / 65).toFixed(2);
        altEl.textContent = String(Math.round(player.position.y * 52));
        radarCtx.clearRect(0, 0, 88, 88);
        radarCtx.strokeStyle = 'rgba(56,189,248,0.28)';
        radarCtx.beginPath(); radarCtx.arc(44, 44, 22, 0, 6.28); radarCtx.moveTo(44, 0); radarCtx.lineTo(44, 88); radarCtx.moveTo(0, 44); radarCtx.lineTo(88, 44); radarCtx.stroke();
        radarCtx.fillStyle = '#38bdf8';
        radarCtx.fillRect(42, 42, 4, 4);
        radarCtx.fillStyle = '#fb7185';
        const cosY = Math.cos(-yaw), sinY = Math.sin(-yaw);
        enemies.forEach(e => {
          const rx = (e.mesh.position.x - player.position.x) * 0.085;
          const rz = (e.mesh.position.z - player.position.z) * 0.085;
          const px = 44 + (rx * cosY - rz * sinY);
          const py = 44 + (rx * sinY + rz * cosY);
          if (Math.hypot(px - 44, py - 44) < 40) {
            radarCtx.beginPath(); radarCtx.arc(px, py, 2.8, 0, 6.28); radarCtx.fill();
          }
        });

        if (ultraBloom) composer.render();
        else renderer.render(scene, camera);
      }
      requestAnimationFrame(animate);
      console.log('Ace Falcon 3D High-Graphics 60 FPS Engine initialized.');
    })();
  </script>
</body>
</html>`;

export const OFFLINE_3D_HERO_ADVENTURE_STARTER = `<!doctype html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no">
  <title>Super 3D Hero World — 60 FPS Animated Platformer</title>
  <style>
    * { box-sizing: border-box; margin: 0; padding: 0; user-select: none; -webkit-user-select: none; }
    html, body { width: 100%; height: 100%; overflow: hidden; background: #1e3a8a; font-family: system-ui, -apple-system, sans-serif; color: #fff; }
    canvas { display: block; width: 100%; height: 100%; touch-action: none; }
    .hud {
      position: fixed; top: 10px; left: 10px; right: 10px; display: flex; justify-content: space-between;
      align-items: center; gap: 8px; pointer-events: none; z-index: 12;
    }
    .pill {
      pointer-events: auto; background: rgba(15, 23, 42, 0.72); border: 1.5px solid rgba(255,255,255,0.28);
      border-radius: 999px; padding: 6px 13px; font: 800 12.5px system-ui, sans-serif;
      display: flex; gap: 12px; align-items: center; backdrop-filter: blur(8px);
    }
    .pill b { color: #fde047; }
    .pill .fps b { color: #4ade80; }
    .btn-sm {
      pointer-events: auto; background: rgba(15, 23, 42, 0.76); border: 1.5px solid rgba(255,255,255,0.3);
      color: #fff; border-radius: 999px; padding: 6px 12px; font: 700 11.5px system-ui, sans-serif; cursor: pointer;
    }
    .btn-sm.on { background: #2563eb; border-color: #93c5fd; }
    .controls {
      position: fixed; left: 16px; right: 16px; bottom: 18px; display: flex;
      justify-content: space-between; align-items: flex-end; pointer-events: none; z-index: 14;
    }
    .stick {
      pointer-events: auto; width: 120px; height: 120px; border-radius: 50%; position: relative;
      background: rgba(15, 23, 42, 0.45); border: 2px solid rgba(255,255,255,0.38); touch-action: none;
    }
    .knob {
      position: absolute; left: 50%; top: 50%; width: 46px; height: 46px; margin: -23px 0 0 -23px;
      border-radius: 50%; background: radial-gradient(circle at 35% 30%, #fff, #93c5fd);
      box-shadow: 0 6px 16px rgba(0,0,0,0.4);
    }
    .jump-pad { pointer-events: auto; display: flex; gap: 10px; align-items: center; }
    .jbtn {
      width: 76px; height: 76px; border-radius: 50%; border: 2px solid #fef08a;
      background: radial-gradient(circle at 35% 30%, #ef4444, #b91c1c); color: #fff;
      font: 900 13px system-ui, sans-serif; box-shadow: 0 10px 24px rgba(0,0,0,0.42); touch-action: none;
    }
    .jbtn.dash { width: 58px; height: 58px; background: radial-gradient(circle at 35% 30%, #38bdf8, #0284c7); border-color: #bae6fd; font-size: 11px; }
    .jbtn:active { transform: scale(0.93); }
    .banner {
      position: fixed; left: 50%; top: 64px; transform: translateX(-50%); padding: 7px 16px; border-radius: 999px;
      background: linear-gradient(90deg, #f59e0b, #ef4444); color: #fff; font: 800 13px system-ui, sans-serif;
      opacity: 0; transition: opacity 0.25s; pointer-events: none; z-index: 15;
    }
    .banner.show { opacity: 1; }
  </style>
  <script src="https://appassets.androidplatform.net/assets/canvas-three.js"></script>
  <script src="https://appassets.androidplatform.net/assets/canvas-tone.js"></script>
</head>
<body>
  <div class="hud">
    <div class="pill">
      <span class="fps">FPS <b id="fps">60</b></span>
      <span>🪙 <b id="coins">0</b></span>
      <span>⭐ <b id="stars">0</b>/3</span>
    </div>
    <button id="bloomBtn" class="btn-sm on">GFX: ULTRA</button>
  </div>
  <div id="banner" class="banner">⭐ GOLDEN STAR COLLECTED!</div>
  <div class="controls">
    <div id="stick" class="stick"><div id="knob" class="knob"></div></div>
    <div class="jump-pad">
      <button id="dashBtn" class="jbtn dash">DASH</button>
      <button id="jumpBtn" class="jbtn">JUMP</button>
    </div>
  </div>
  <script>
    (function () {
      const T = window.THREE;
      const renderer = new T.WebGLRenderer({ antialias: true, powerPreference: 'high-performance' });
      renderer.setPixelRatio(Math.min(1.6, window.devicePixelRatio || 1));
      renderer.setSize(innerWidth, innerHeight);
      renderer.shadowMap.enabled = true;
      renderer.shadowMap.type = T.PCFSoftShadowMap;
      renderer.toneMapping = T.ACESFilmicToneMapping;
      renderer.toneMappingExposure = 1.04;
      document.body.appendChild(renderer.domElement);

      const scene = new T.Scene();
      scene.fog = new T.FogExp2(0x93c5fd, 0.0085);
      const camera = new T.PerspectiveCamera(58, innerWidth / innerHeight, 0.2, 420);

      const pmrem = new T.PMREMGenerator(renderer);
      scene.environment = pmrem.fromScene(new T.RoomEnvironment(), 0.04).texture;

      const sky = new T.Sky();
      sky.scale.setScalar(500);
      scene.add(sky);
      const sunPos = new T.Vector3();
      sunPos.setFromSphericalCoords(1, T.MathUtils.degToRad(58), T.MathUtils.degToRad(140));
      sky.material.uniforms['sunPosition'].value.copy(sunPos);
      sky.material.uniforms['turbidity'].value = 2.6;
      sky.material.uniforms['rayleigh'].value = 1.4;

      scene.add(new T.HemisphereLight(0xe0f2fe, 0x166534, 1.05));
      const sun = new T.DirectionalLight(0xfffbeb, 2.3);
      sun.position.set(22, 36, 18);
      sun.castShadow = true;
      sun.shadow.mapSize.set(1024, 1024);
      sun.shadow.camera.left = -35; sun.shadow.camera.right = 35;
      sun.shadow.camera.top = 35; sun.shadow.camera.bottom = -35;
      scene.add(sun);

      const composer = new T.EffectComposer(renderer);
      composer.addPass(new T.RenderPass(scene, camera));
      const bloom = new T.UnrealBloomPass(new T.Vector2(innerWidth, innerHeight), 0.38, 0.4, 0.86);
      composer.addPass(bloom);
      composer.addPass(new T.OutputPass());
      let useBloom = true;
      document.getElementById('bloomBtn').onclick = e => {
        useBloom = !useBloom;
        e.target.textContent = useBloom ? 'GFX: ULTRA' : 'GFX: 60FPS';
        e.target.classList.toggle('on', useBloom);
      };

      // Procedural Audio Chimes via Tone.js
      let sfx = null;
      function playTone(note, dur) {
        if (!window.Tone) return;
        try {
          if (!sfx) { Tone.start(); sfx = new Tone.Synth({ oscillator: { type: 'triangle' } }).toDestination(); sfx.volume.value = -9; }
          sfx.triggerAttackRelease(note, dur || '16n');
        } catch (_) {}
      }

      // Build Articulated Animated 3D Platformer Hero
      const hero = new T.Group();
      const redMat = new T.MeshStandardMaterial({ color: 0xe11d48, roughness: 0.35, metalness: 0.12 });
      const blueMat = new T.MeshStandardMaterial({ color: 0x2563eb, roughness: 0.4, metalness: 0.1 });
      const skinMat = new T.MeshStandardMaterial({ color: 0xfdba74, roughness: 0.55 });
      const whiteMat = new T.MeshStandardMaterial({ color: 0xf8fafc, roughness: 0.3 });
      const bootMat = new T.MeshStandardMaterial({ color: 0x78350f, roughness: 0.45 });
      const goldMat = new T.MeshStandardMaterial({ color: 0xfacc15, metalness: 0.78, roughness: 0.18, emissive: 0x854d0e, emissiveIntensity: 0.35 });

      const body = new T.Group();
      hero.add(body);
      const torso = new T.Mesh(new T.CapsuleGeometry(0.42, 0.55, 8, 14), blueMat);
      torso.position.y = 1.05; torso.castShadow = true; body.add(torso);
      const shirt = new T.Mesh(new T.SphereGeometry(0.41, 14, 12), redMat);
      shirt.position.y = 1.25; shirt.scale.set(1.03, 0.65, 1.03); body.add(shirt);
      [-0.16, 0.16].forEach(bx => {
        const btn = new T.Mesh(new T.SphereGeometry(0.07, 8, 8), goldMat);
        btn.position.set(bx, 1.08, 0.38); body.add(btn);
      });

      const head = new T.Group(); head.position.y = 1.78; body.add(head);
      const face = new T.Mesh(new T.SphereGeometry(0.4, 16, 16), skinMat);
      face.castShadow = true; head.add(face);
      [-0.14, 0.14].forEach(ex => {
        const eye = new T.Mesh(new T.SphereGeometry(0.065, 8, 8), new T.MeshBasicMaterial({ color: 0x0f172a }));
        eye.position.set(ex, 0.05, 0.35); head.add(eye);
      });
      const cap = new T.Mesh(new T.SphereGeometry(0.43, 16, 12, 0, Math.PI * 2, 0, Math.PI * 0.56), redMat);
      cap.position.y = 0.06; head.add(cap);
      const brim = new T.Mesh(new T.CylinderGeometry(0.38, 0.42, 0.08, 16), redMat);
      brim.position.set(0, 0.12, 0.22); brim.scale.set(1, 1, 1.15); head.add(brim);
      const emblem = new T.Mesh(new T.CircleGeometry(0.11, 12), whiteMat);
      emblem.position.set(0, 0.28, 0.4); head.add(emblem);

      function makeLimb(mat, boot) {
        const p = new T.Group();
        const seg = new T.Mesh(new T.CapsuleGeometry(0.14, 0.35, 6, 10), mat);
        seg.position.y = -0.24; seg.castShadow = true; p.add(seg);
        const tip = new T.Mesh(new T.SphereGeometry(0.17, 10, 10), boot);
        tip.position.set(0, -0.5, boot === bootMat ? 0.08 : 0); tip.scale.set(1, 0.85, 1.25); p.add(tip);
        return p;
      }
      const armL = makeLimb(redMat, whiteMat); armL.position.set(-0.52, 1.32, 0); body.add(armL);
      const armR = makeLimb(redMat, whiteMat); armR.position.set(0.52, 1.32, 0); body.add(armR);
      const legL = makeLimb(blueMat, bootMat); legL.position.set(-0.22, 0.68, 0); body.add(legL);
      const legR = makeLimb(blueMat, bootMat); legR.position.set(0.22, 0.68, 0); body.add(legR);

      hero.position.set(0, 2, 0);
      scene.add(hero);

      // Build Lush 3D Floating Islands & Platforms
      const platforms = [];
      const grassMat = new T.MeshStandardMaterial({ color: 0x22c55e, roughness: 0.72 });
      const rockMat = new T.MeshStandardMaterial({ color: 0x92400e, roughness: 0.88 });
      const moveMat = new T.MeshStandardMaterial({ color: 0x38bdf8, roughness: 0.28, metalness: 0.45 });
      const qMat = new T.MeshStandardMaterial({ color: 0xf59e0b, roughness: 0.32, metalness: 0.35, emissive: 0x78350f, emissiveIntensity: 0.45 });

      function addIsland(x, y, z, w, h, d, moving) {
        const grp = new T.Group();
        const top = new T.Mesh(new T.BoxGeometry(w, 0.48, d), moving ? moveMat : grassMat);
        top.position.y = h / 2 - 0.24; top.receiveShadow = true; grp.add(top);
        const base = new T.Mesh(new T.BoxGeometry(w * 0.94, h - 0.4, d * 0.94), rockMat);
        base.position.y = -0.2; base.receiveShadow = true; grp.add(base);
        grp.position.set(x, y, z);
        scene.add(grp);
        platforms.push({ grp, w, h, d, baseX: x, baseY: y, baseZ: z, moving: !!moving, phase: Math.random() * 6 });
      }

      addIsland(0, 0, 0, 12, 2.2, 12, false);
      addIsland(0, 1.2, -13, 7, 1.8, 7, false);
      addIsland(10, 2.6, -21, 5.5, 1.4, 5.5, true);
      addIsland(0, 4.2, -31, 10, 2.2, 10, false);
      addIsland(-12, 5.8, -40, 5.5, 1.4, 5.5, true);
      addIsland(0, 7.6, -52, 11, 2.4, 11, false);
      addIsland(0, 10.0, -68, 9, 2.2, 9, false);

      // Decorative Trees & Mystery Blocks
      const trunkMat = new T.MeshStandardMaterial({ color: 0x713f12, roughness: 0.9 });
      const leafMat = new T.MeshStandardMaterial({ color: 0x15803d, roughness: 0.75 });
      [[-4, 1.1, -3], [4.2, 1.1, 3.2], [-3.5, 5.3, -33], [3.8, 8.8, -50]].forEach(([tx, ty, tz]) => {
        const tr = new T.Mesh(new T.CylinderGeometry(0.24, 0.34, 2.2, 8), trunkMat);
        tr.position.set(tx, ty + 1.1, tz); tr.castShadow = true; scene.add(tr);
        const lf = new T.Mesh(new T.DodecahedronGeometry(1.4, 1), leafMat);
        lf.position.set(tx, ty + 2.8, tz); lf.castShadow = true; scene.add(lf);
      });

      // Glowing Coins & Golden Stars
      const coins = [];
      const coinGeo = new T.CylinderGeometry(0.45, 0.45, 0.14, 14);
      const coinSpots = [
        [0, 2.2, -4], [0, 2.2, -6], [0, 3.3, -13], [10, 4.6, -21],
        [-2, 6.4, -31], [0, 6.4, -31], [2, 6.4, -31],
        [-12, 7.8, -40], [-2, 9.8, -52], [2, 9.8, -52], [0, 12.2, -66]
      ];
      coinSpots.forEach(([x, y, z]) => {
        const c = new T.Mesh(coinGeo, goldMat);
        c.rotation.z = Math.PI / 2; c.position.set(x, y, z);
        scene.add(c); coins.push({ m: c, taken: false });
      });

      const stars = [];
      const starGeo = new T.OctahedronGeometry(0.82, 0);
      const starMat = new T.MeshStandardMaterial({ color: 0xfef08a, emissive: 0xf59e0b, emissiveIntensity: 1.5, metalness: 0.6, roughness: 0.15 });
      [[0, 6.8, -31], [0, 10.4, -52], [0, 13.0, -68]].forEach(([x, y, z]) => {
        const s = new T.Mesh(starGeo, starMat);
        s.position.set(x, y, z); scene.add(s);
        stars.push({ m: s, taken: false });
      });

      // Patrol Slime Bots (stomp from above!)
      const foes = [];
      const foeMat = new T.MeshStandardMaterial({ color: 0xa855f7, roughness: 0.3, metalness: 0.2 });
      [[0, 5.7, -31, 3.2], [0, 9.2, -52, 3.6]].forEach(([x, y, z, span]) => {
        const fm = new T.Mesh(new T.SphereGeometry(0.65, 14, 12), foeMat);
        fm.scale.set(1.1, 0.85, 1.1); fm.position.set(x, y, z); fm.castShadow = true;
        scene.add(fm); foes.push({ m: fm, baseX: x, span, dir: 1, alive: true });
      });

      // Lower shimmering sea
      const sea = new T.Mesh(new T.PlaneGeometry(450, 450), new T.MeshStandardMaterial({ color: 0x0284c7, roughness: 0.18, metalness: 0.55 }));
      sea.rotation.x = -Math.PI / 2; sea.position.y = -8; scene.add(sea);

      // Controls (Touch + Keyboard)
      let sx = 0, sy = 0, sid = null;
      const stick = document.getElementById('stick'), knob = document.getElementById('knob');
      function setStick(cx, cy) {
        const r = stick.getBoundingClientRect();
        const dx = cx - (r.left + r.width / 2), dy = cy - (r.top + r.height / 2);
        const max = r.width * 0.38, len = Math.hypot(dx, dy), cl = Math.min(len, max);
        const nx = len > 0.001 ? (dx / len) * cl : 0, ny = len > 0.001 ? (dy / len) * cl : 0;
        knob.style.transform = 'translate(' + nx + 'px,' + ny + 'px)';
        sx = nx / max; sy = ny / max;
      }
      stick.addEventListener('pointerdown', e => { sid = e.pointerId; stick.setPointerCapture(e.pointerId); setStick(e.clientX, e.clientY); });
      stick.addEventListener('pointermove', e => { if (e.pointerId === sid) setStick(e.clientX, e.clientY); });
      const clearStick = () => { sid = null; sx = 0; sy = 0; knob.style.transform = 'translate(0,0)'; };
      stick.addEventListener('pointerup', clearStick); stick.addEventListener('pointercancel', clearStick);

      const keys = {};
      addEventListener('keydown', e => { keys[e.code] = true; if (e.code === 'Space') doJump(); if (e.code === 'ShiftLeft') doDash(); });
      addEventListener('keyup', e => { keys[e.code] = false; });

      let vx = 0, vy = 0, vz = 0, grounded = false, jumpsLeft = 2, dashTimer = 0, flipAngle = 0;
      let coinCount = 0, starCount = 0, bannerT = 0;
      const bannerEl = document.getElementById('banner');
      function notify(msg) { bannerEl.textContent = msg; bannerEl.classList.add('show'); bannerT = 1.8; }

      function doJump() {
        if (jumpsLeft > 0) {
          vy = jumpsLeft === 2 ? 12.2 : 11.2;
          if (jumpsLeft === 1) flipAngle = Math.PI * 2;
          jumpsLeft--;
          grounded = false;
          body.scale.set(0.84, 1.24, 0.84);
          playTone(jumpsLeft === 1 ? 'C5' : 'G5', '16n');
        }
      }
      function doDash() {
        if (dashTimer <= 0) { dashTimer = 0.22; playTone('E5', '32n'); }
      }
      document.getElementById('jumpBtn').addEventListener('pointerdown', doJump);
      document.getElementById('dashBtn').addEventListener('pointerdown', doDash);

      addEventListener('resize', () => {
        camera.aspect = innerWidth / innerHeight; camera.updateProjectionMatrix();
        renderer.setSize(innerWidth, innerHeight); composer.setSize(innerWidth, innerHeight);
      });

      const fpsEl = document.getElementById('fps'), coinsEl = document.getElementById('coins'), starsEl = document.getElementById('stars');
      let last = performance.now(), frames = 0, fpsAcc = 0, stride = 0;

      function loop(now) {
        requestAnimationFrame(loop);
        const dt = Math.min(0.045, (now - last) / 1000);
        last = now;

        frames++; fpsAcc += dt;
        if (fpsAcc >= 0.45) { fpsEl.textContent = String(Math.min(60, Math.round(frames / fpsAcc))); frames = 0; fpsAcc = 0; }
        if (bannerT > 0) { bannerT -= dt; if (bannerT <= 0) bannerEl.classList.remove('show'); }

        // Move floating platforms
        platforms.forEach(p => {
          if (p.moving) {
            p.phase += dt * 1.3;
            p.grp.position.x = p.baseX + Math.sin(p.phase) * 4.5;
          }
        });

        // Hero movement
        const ix = sx + (keys['KeyD'] || keys['ArrowRight'] ? 1 : 0) - (keys['KeyA'] || keys['ArrowLeft'] ? 1 : 0);
        const iz = sy + (keys['KeyS'] || keys['ArrowDown'] ? 1 : 0) - (keys['KeyW'] || keys['ArrowUp'] ? 1 : 0);
        const mag = Math.min(1, Math.hypot(ix, iz));
        const spd = dashTimer > 0 ? 18.5 : 9.6;
        if (dashTimer > 0) dashTimer -= dt;
        if (mag > 0.06) {
          vx = (ix / Math.max(mag, 0.01)) * mag * spd;
          vz = (iz / Math.max(mag, 0.01)) * mag * spd;
          const targetYaw = Math.atan2(vx, vz);
          let diff = targetYaw - hero.rotation.y;
          while (diff > Math.PI) diff -= Math.PI * 2;
          while (diff < -Math.PI) diff += Math.PI * 2;
          hero.rotation.y += diff * Math.min(1, dt * 12);
        } else {
          vx *= Math.max(0, 1 - dt * 10);
          vz *= Math.max(0, 1 - dt * 10);
        }

        vy -= 28 * dt;
        hero.position.x += vx * dt;
        hero.position.z += vz * dt;
        hero.position.y += vy * dt;

        // Platform landing collisions
        grounded = false;
        for (const p of platforms) {
          const topY = p.grp.position.y + p.h / 2;
          if (Math.abs(hero.position.x - p.grp.position.x) <= p.w / 2 + 0.35 &&
              Math.abs(hero.position.z - p.grp.position.z) <= p.d / 2 + 0.35 &&
              vy <= 0 && hero.position.y >= topY - 0.9 && hero.position.y <= topY + 0.25) {
            hero.position.y = topY;
            if (vy < -5) body.scale.set(1.22, 0.78, 1.22);
            vy = 0; grounded = true; jumpsLeft = 2;
            break;
          }
        }
        if (hero.position.y < -9) {
          hero.position.set(0, 3, 0); vx = vy = vz = 0;
          notify('RESPAWNED AT START');
        }

        // Squash & stretch recovery + Articulated Running / Jumping Animation
        body.scale.lerp(new T.Vector3(1, 1, 1), Math.min(1, dt * 11));
        if (flipAngle > 0) {
          const step = Math.min(flipAngle, dt * 15);
          flipAngle -= step;
          body.rotation.x = flipAngle;
        } else {
          body.rotation.x = 0;
        }
        const horizSpeed = Math.hypot(vx, vz);
        if (grounded && horizSpeed > 0.6) {
          stride += dt * horizSpeed * 1.75;
          const sw = Math.sin(stride) * 0.85;
          legL.rotation.x = sw; legR.rotation.x = -sw;
          armL.rotation.x = -sw * 0.9; armR.rotation.x = sw * 0.9;
          body.position.y = Math.abs(Math.sin(stride)) * 0.12;
        } else if (!grounded) {
          legL.rotation.x = -0.55; legR.rotation.x = 0.45;
          armL.rotation.x = -2.4; armR.rotation.x = -2.4;
          body.position.y = 0;
        } else {
          legL.rotation.x *= 0.8; legR.rotation.x *= 0.8;
          armL.rotation.x *= 0.8; armR.rotation.x *= 0.8;
          body.position.y = Math.sin(now * 0.004) * 0.04;
        }

        // Coins, Stars & Stompable Foes
        coins.forEach(c => {
          if (c.taken) return;
          c.m.rotation.y += dt * 3.2;
          if (hero.position.distanceTo(c.m.position) < 1.35) {
            c.taken = true; c.m.visible = false; coinCount++; coinsEl.textContent = String(coinCount);
            playTone('A5', '32n');
          }
        });
        stars.forEach(s => {
          if (s.taken) return;
          s.m.rotation.y += dt * 2.2; s.m.rotation.x += dt * 1.1;
          if (hero.position.distanceTo(s.m.position) < 1.65) {
            s.taken = true; s.m.visible = false; starCount++; starsEl.textContent = String(starCount);
            playTone('C6', '8n');
            notify(starCount === 3 ? '🏆 ALL 3 GOLDEN STARS COLLECTED!' : '⭐ GOLDEN STAR ' + starCount + '/3!');
          }
        });
        foes.forEach(f => {
          if (!f.alive) return;
          f.m.position.x += f.dir * dt * 2.4;
          if (Math.abs(f.m.position.x - f.baseX) > f.span) f.dir *= -1;
          const d = hero.position.distanceTo(f.m.position);
          if (d < 1.35) {
            if (vy < -0.5 && hero.position.y > f.m.position.y + 0.25) {
              f.alive = false; f.m.visible = false; vy = 11.5; jumpsLeft = 1;
              coinCount += 5; coinsEl.textContent = String(coinCount);
              playTone('E6', '16n'); notify('💥 STOMP BONUS +5 COINS!');
            } else {
              vy = 8; vx = -vx * 1.2; playTone('C3', '16n');
            }
          }
        });

        // Smooth 3rd-person Platformer Camera
        const targetCam = new T.Vector3(hero.position.x * 0.72, hero.position.y + 6.4, hero.position.z + 12.2);
        camera.position.lerp(targetCam, Math.min(1, dt * 6.5));
        camera.lookAt(hero.position.x, hero.position.y + 1.4, hero.position.z - 2.5);

        if (useBloom) composer.render();
        else renderer.render(scene, camera);
      }
      requestAnimationFrame(loop);
      console.log('Super 3D Hero World 60 FPS initialized.');
    })();
  </script>
</body>
</html>`;
