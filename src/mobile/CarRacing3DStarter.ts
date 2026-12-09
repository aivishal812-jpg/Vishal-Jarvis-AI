/**
 * Flagship offline 60 FPS 3D Highway Car Racing game for Jarvis Pro Studio.
 * Uses only the local bundled canvas-three.js runtime and Web Audio API (zero external URLs).
 */
export const OFFLINE_CAR_RACING_3D_STARTER = `<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
  <title>Turbo Apex 3D Racer</title>
  <style>
    :root {
      --bg: #081022;
      --panel: rgba(9, 17, 36, 0.78);
      --border: rgba(125, 211, 252, 0.28);
      --accent: #38bdf8;
      --gold: #fbbf24;
      --nitro: #f97316;
      --danger: #fb7185;
      --text: #f8fafc;
    }
    * { box-sizing: border-box; user-select: none; -webkit-user-select: none; -webkit-touch-callout: none; }
    html, body {
      margin: 0; padding: 0; width: 100%; height: 100%; overflow: hidden;
      background: var(--bg); color: var(--text);
      font-family: system-ui, -apple-system, 'Segoe UI', Roboto, sans-serif;
      touch-action: none;
    }
    #stage { position: fixed; inset: 0; width: 100%; height: 100%; display: block; }
    .hud {
      position: fixed; top: max(12px, env(safe-area-inset-top)); left: 12px; right: 12px;
      display: flex; justify-content: space-between; align-items: flex-start; gap: 8px;
      pointer-events: none; z-index: 10;
    }
    .hud-group { display: flex; gap: 8px; flex-wrap: wrap; align-items: center; }
    .pill {
      background: var(--panel); border: 1px solid var(--border); backdrop-filter: blur(10px);
      border-radius: 14px; padding: 7px 12px; min-width: 78px;
      box-shadow: 0 8px 24px rgba(0, 0, 0, 0.35);
    }
    .pill-label { font-size: 10px; letter-spacing: 0.12em; text-transform: uppercase; color: #94a3b8; font-weight: 700; }
    .pill-val { font-size: 18px; font-weight: 800; font-variant-numeric: tabular-nums; line-height: 1.15; }
    #score-val { color: #f8fafc; }
    #speed-val { color: var(--accent); }
    #best-val { color: var(--gold); }
    .nitro-wrap {
      width: 112px; height: 8px; background: rgba(255,255,255,0.14);
      border-radius: 999px; overflow: hidden; margin-top: 4px;
    }
    #nitro-bar {
      width: 100%; height: 100%; border-radius: 999px;
      background: linear-gradient(90deg, #38bdf8, #f97316, #fbbf24);
      transition: width 0.08s linear;
    }
    .icon-btn {
      pointer-events: auto; width: 44px; height: 44px; border-radius: 12px;
      border: 1px solid var(--border); background: var(--panel); color: var(--text);
      font-size: 18px; display: grid; place-items: center; cursor: pointer;
    }
    .icon-btn:active { transform: scale(0.94); }
    #toast {
      position: fixed; top: 86px; left: 50%; transform: translateX(-50%) scale(0.9);
      padding: 6px 14px; border-radius: 999px; font-weight: 800; font-size: 14px;
      letter-spacing: 0.05em; background: rgba(251, 191, 36, 0.22);
      border: 1px solid rgba(251, 191, 36, 0.7); color: #fef08a;
      opacity: 0; pointer-events: none; transition: opacity 0.18s ease, transform 0.18s ease;
      z-index: 12; white-space: nowrap;
    }
    #toast.show { opacity: 1; transform: translateX(-50%) scale(1); }
    .controls {
      position: fixed; left: 14px; right: 14px; bottom: max(18px, env(safe-area-inset-bottom));
      display: flex; justify-content: space-between; align-items: center; gap: 10px;
      z-index: 15; pointer-events: none;
    }
    .ctrl-btn {
      pointer-events: auto; min-height: 62px; flex: 1; max-width: 148px;
      border-radius: 18px; border: 1px solid rgba(148, 163, 184, 0.36);
      background: rgba(15, 23, 42, 0.76); backdrop-filter: blur(10px);
      color: #f8fafc; font-weight: 800; font-size: 15px; letter-spacing: 0.04em;
      display: flex; align-items: center; justify-content: center; gap: 6px;
      box-shadow: 0 10px 26px rgba(0, 0, 0, 0.42); cursor: pointer;
      touch-action: none;
    }
    .ctrl-btn.active, .ctrl-btn:active {
      background: rgba(56, 189, 248, 0.32); border-color: var(--accent); transform: scale(0.96);
    }
    .ctrl-btn.nitro {
      max-width: 132px; background: linear-gradient(135deg, rgba(249, 115, 22, 0.45), rgba(234, 88, 12, 0.65));
      border-color: rgba(251, 146, 60, 0.75);
    }
    .ctrl-btn.nitro.active {
      background: linear-gradient(135deg, #f97316, #fbbf24); color: #0f172a;
      box-shadow: 0 0 24px rgba(249, 115, 22, 0.75);
    }
    .overlay {
      position: fixed; inset: 0; z-index: 25; display: flex; align-items: center; justify-content: center;
      padding: 20px; background: radial-gradient(circle at center, rgba(15, 23, 42, 0.56), rgba(4, 9, 20, 0.86));
      backdrop-filter: blur(8px);
    }
    .overlay.hidden { display: none; }
    .card {
      width: min(390px, 94vw); background: rgba(10, 18, 36, 0.92);
      border: 1px solid rgba(56, 189, 248, 0.42); border-radius: 24px;
      padding: 24px 22px; text-align: center;
      box-shadow: 0 24px 64px rgba(0, 0, 0, 0.6);
    }
    .badge {
      display: inline-block; padding: 4px 12px; border-radius: 999px;
      background: rgba(56, 189, 248, 0.16); border: 1px solid rgba(56, 189, 248, 0.45);
      color: #7dd3fc; font-size: 11px; font-weight: 800; letter-spacing: 0.12em; text-transform: uppercase;
    }
    h1 { margin: 12px 0 6px; font-size: 28px; font-weight: 900; letter-spacing: -0.02em; }
    .sub { margin: 0 0 18px; color: #cbd5e1; font-size: 14px; line-height: 1.45; }
    .stats-grid {
      display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; margin: 14px 0 20px;
    }
    .stat-box {
      background: rgba(30, 41, 59, 0.68); border: 1px solid rgba(148, 163, 184, 0.22);
      border-radius: 14px; padding: 10px 6px;
    }
    .stat-box strong { display: block; font-size: 19px; color: #f8fafc; font-variant-numeric: tabular-nums; }
    .stat-box span { font-size: 11px; color: #94a3b8; text-transform: uppercase; letter-spacing: 0.08em; }
    .primary-btn {
      width: 100%; min-height: 54px; border: none; border-radius: 16px;
      background: linear-gradient(135deg, #38bdf8, #2563eb); color: #ffffff;
      font-size: 17px; font-weight: 900; letter-spacing: 0.05em; cursor: pointer;
      box-shadow: 0 12px 28px rgba(37, 99, 235, 0.45);
    }
    .primary-btn:active { transform: scale(0.97); }
    .hint { margin-top: 12px; font-size: 12px; color: #94a3b8; }
  </style>
</head>
<body>
  <canvas id="stage"></canvas>

  <div class="hud">
    <div class="hud-group">
      <div class="pill">
        <div class="pill-label">Score</div>
        <div class="pill-val" id="score-val">0</div>
      </div>
      <div class="pill">
        <div class="pill-label">Speed</div>
        <div class="pill-val" id="speed-val">0 <span style="font-size:11px;color:#94a3b8">KM/H</span></div>
      </div>
      <div class="pill">
        <div class="pill-label">Nitro</div>
        <div class="nitro-wrap"><div id="nitro-bar"></div></div>
      </div>
    </div>
    <div class="hud-group">
      <div class="pill">
        <div class="pill-label">Best</div>
        <div class="pill-val" id="best-val">0</div>
      </div>
      <button class="icon-btn" id="mute-btn" type="button" aria-label="Toggle Audio">🔊</button>
    </div>
  </div>

  <div id="toast">+50 NEAR MISS!</div>

  <div class="controls">
    <button class="ctrl-btn" id="btn-left" type="button">◀ LEFT</button>
    <button class="ctrl-btn nitro" id="btn-nitro" type="button">⚡ NITRO</button>
    <button class="ctrl-btn" id="btn-right" type="button">RIGHT ▶</button>
  </div>

  <div class="overlay" id="start-overlay">
    <div class="card">
      <div class="badge">60 FPS 3D Highway Racer</div>
      <h1>TURBO APEX 3D</h1>
      <p class="sub">Dodge 4-wheeled highway traffic, chain near-misses, collect gold coins, and fire Nitro boost down the coastal expressway.</p>
      <button class="primary-btn" id="btn-start" type="button">▶ START RACE</button>
      <div class="hint">Touch buttons below or A/D / Arrow Keys + Space for Nitro</div>
    </div>
  </div>

  <div class="overlay hidden" id="gameover-overlay">
    <div class="card">
      <div class="badge" style="color:#fda4af;border-color:rgba(251,113,133,0.5);background:rgba(251,113,133,0.16)">Crash Detected</div>
      <h1 style="color:#fecdd3">RACE OVER</h1>
      <div class="stats-grid">
        <div class="stat-box"><strong id="final-score">0</strong><span>Score</span></div>
        <div class="stat-box"><strong id="final-coins">0</strong><span>Coins</span></div>
        <div class="stat-box"><strong id="final-best">0</strong><span>Best</span></div>
      </div>
      <button class="primary-btn" id="btn-restart" type="button">↻ PLAY AGAIN</button>
    </div>
  </div>

  <script src="https://appassets.androidplatform.net/assets/canvas-three.js"></script>
  <script>
    (function () {
      'use strict';

      const CONFIG = {
        lanes: [-3.1, 0, 3.1],
        roadWidth: 10.6,
        roadLength: 240,
        baseSpeed: 29,
        maxSpeed: 64,
        nitroBonusSpeed: 22,
        steerSpeed: 10.5,
        maxX: 3.65,
        trafficPoolSize: 7,
        coinPoolSize: 10,
        propPairs: 16,
        storageKey: 'turbo_apex_3d_best_v1'
      };

      const state = {
        phase: 'START',
        score: 0,
        coins: 0,
        best: 0,
        speed: CONFIG.baseSpeed,
        nitro: 100,
        nitroActive: false,
        playerX: 0,
        playerVx: 0,
        elapsed: 0,
        shake: 0,
        muted: false,
        input: { left: false, right: false, nitro: false }
      };

      try {
        const saved = Number(localStorage.getItem(CONFIG.storageKey) || '0');
        if (Number.isFinite(saved) && saved > 0) state.best = saved;
      } catch (_) {}

      const canvas = document.getElementById('stage');
      const scoreEl = document.getElementById('score-val');
      const speedEl = document.getElementById('speed-val');
      const bestEl = document.getElementById('best-val');
      const nitroBarEl = document.getElementById('nitro-bar');
      const toastEl = document.getElementById('toast');
      const muteBtn = document.getElementById('mute-btn');
      const startOverlay = document.getElementById('start-overlay');
      const gameoverOverlay = document.getElementById('gameover-overlay');
      const finalScoreEl = document.getElementById('final-score');
      const finalCoinsEl = document.getElementById('final-coins');
      const finalBestEl = document.getElementById('final-best');
      const btnStart = document.getElementById('btn-start');
      const btnRestart = document.getElementById('btn-restart');
      const btnLeft = document.getElementById('btn-left');
      const btnRight = document.getElementById('btn-right');
      const btnNitro = document.getElementById('btn-nitro');

      bestEl.textContent = String(state.best);

      // Web Audio Synthesizer (zero external audio files)
      const audio = { ctx: null, engineOsc: null, engineGain: null };
      function ensureAudio() {
        if (state.muted) return;
        const AC = window.AudioContext || window.webkitAudioContext;
        if (!AC) return;
        if (!audio.ctx) {
          audio.ctx = new AC();
          const osc = audio.ctx.createOscillator();
          const gain = audio.ctx.createGain();
          osc.type = 'sawtooth';
          osc.frequency.value = 65;
          gain.gain.value = 0.0001;
          const filter = audio.ctx.createBiquadFilter();
          filter.type = 'lowpass';
          filter.frequency.value = 260;
          osc.connect(filter);
          filter.connect(gain);
          gain.connect(audio.ctx.destination);
          osc.start();
          audio.engineOsc = osc;
          audio.engineGain = gain;
        }
        if (audio.ctx.state === 'suspended') {
          audio.ctx.resume().catch(function () {});
        }
      }

      function playTone(freqStart, freqEnd, duration, type, volume) {
        if (state.muted || !audio.ctx) return;
        try {
          const now = audio.ctx.currentTime;
          const osc = audio.ctx.createOscillator();
          const gain = audio.ctx.createGain();
          osc.type = type || 'triangle';
          osc.frequency.setValueAtTime(freqStart, now);
          osc.frequency.exponentialRampToValueAtTime(Math.max(25, freqEnd), now + duration);
          gain.gain.setValueAtTime(volume || 0.12, now);
          gain.gain.exponentialRampToValueAtTime(0.0001, now + duration);
          osc.connect(gain);
          gain.connect(audio.ctx.destination);
          osc.start(now);
          osc.stop(now + duration + 0.02);
        } catch (_) {}
      }

      let toastTimer = 0;
      function showToast(msg) {
        toastEl.textContent = msg;
        toastEl.classList.add('show');
        clearTimeout(toastTimer);
        toastTimer = setTimeout(function () {
          toastEl.classList.remove('show');
        }, 720);
      }

      // Three.js Scene Setup
      const renderer = new THREE.WebGLRenderer({ canvas: canvas, antialias: true, powerPreference: 'high-performance' });
      renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
      renderer.setSize(window.innerWidth, window.innerHeight, false);
      renderer.shadowMap.enabled = true;
      renderer.shadowMap.type = THREE.PCFSoftShadowMap;
      renderer.toneMapping = THREE.ACESFilmicToneMapping;
      renderer.toneMappingExposure = 1.12;

      const scene = new THREE.Scene();
      scene.background = new THREE.Color(0x0c1b3a);
      scene.fog = new THREE.Fog(0x0c1b3a, 42, 165);

      const camera = new THREE.PerspectiveCamera(62, window.innerWidth / Math.max(1, window.innerHeight), 0.1, 220);
      camera.position.set(0, 4.1, 8.2);
      camera.lookAt(0, 1.0, -14);

      const hemiLight = new THREE.HemisphereLight(0x93c5fd, 0x1e293b, 0.95);
      scene.add(hemiLight);

      const sunLight = new THREE.DirectionalLight(0xffedd5, 1.35);
      sunLight.position.set(16, 28, 12);
      sunLight.castShadow = true;
      sunLight.shadow.mapSize.set(1024, 1024);
      sunLight.shadow.camera.near = 2;
      sunLight.shadow.camera.far = 90;
      sunLight.shadow.camera.left = -22;
      sunLight.shadow.camera.right = 22;
      sunLight.shadow.camera.top = 28;
      sunLight.shadow.camera.bottom = -28;
      scene.add(sunLight);

      // Sunset horizon disc
      const sunDisc = new THREE.Mesh(
        new THREE.CircleGeometry(18, 32),
        new THREE.MeshBasicMaterial({ color: 0xfb923c, fog: false })
      );
      sunDisc.position.set(0, 16, -155);
      scene.add(sunDisc);

      // Procedural Asphalt Road Texture
      function createRoadTexture() {
        const c = document.createElement('canvas');
        c.width = 512;
        c.height = 512;
        const g = c.getContext('2d');
        g.fillStyle = '#1e2430';
        g.fillRect(0, 0, 512, 512);
        for (let i = 0; i < 1600; i++) {
          const x = Math.random() * 512;
          const y = Math.random() * 512;
          const shade = 26 + Math.floor(Math.random() * 18);
          g.fillStyle = 'rgb(' + shade + ',' + (shade + 4) + ',' + (shade + 12) + ')';
          g.fillRect(x, y, 2, 3);
        }
        // Shoulder lines
        g.fillStyle = '#facc15';
        g.fillRect(22, 0, 10, 512);
        g.fillRect(480, 0, 10, 512);
        // Dashed lane dividers for 3 lanes
        g.fillStyle = '#e2e8f0';
        const laneX1 = Math.floor(512 * 0.35);
        const laneX2 = Math.floor(512 * 0.65);
        for (let y = 18; y < 512; y += 92) {
          g.fillRect(laneX1 - 5, y, 10, 48);
          g.fillRect(laneX2 - 5, y, 10, 48);
        }
        const tex = new THREE.CanvasTexture(c);
        tex.wrapS = THREE.RepeatWrapping;
        tex.wrapT = THREE.RepeatWrapping;
        tex.repeat.set(1, 20);
        return tex;
      }

      const roadTex = createRoadTexture();
      const roadMesh = new THREE.Mesh(
        new THREE.PlaneGeometry(CONFIG.roadWidth, CONFIG.roadLength),
        new THREE.MeshStandardMaterial({ map: roadTex, roughness: 0.86, metalness: 0.08 })
      );
      roadMesh.rotation.x = -Math.PI / 2;
      roadMesh.position.set(0, 0, -90);
      roadMesh.receiveShadow = true;
      scene.add(roadMesh);

      // Terrain grass/coastal ground
      const groundMesh = new THREE.Mesh(
        new THREE.PlaneGeometry(240, 260),
        new THREE.MeshStandardMaterial({ color: 0x0f2438, roughness: 0.96, metalness: 0.02 })
      );
      groundMesh.rotation.x = -Math.PI / 2;
      groundMesh.position.set(0, -0.04, -90);
      scene.add(groundMesh);

      // Red-white racing curbs along both road edges
      function createCurbTexture() {
        const c = document.createElement('canvas');
        c.width = 64; c.height = 128;
        const g = c.getContext('2d');
        g.fillStyle = '#ef4444'; g.fillRect(0, 0, 64, 64);
        g.fillStyle = '#f8fafc'; g.fillRect(0, 64, 64, 64);
        const t = new THREE.CanvasTexture(c);
        t.wrapS = THREE.RepeatWrapping; t.wrapT = THREE.RepeatWrapping;
        t.repeat.set(1, 60);
        return t;
      }
      const curbTex = createCurbTexture();
      const curbMat = new THREE.MeshStandardMaterial({ map: curbTex, roughness: 0.7 });
      const curbGeo = new THREE.BoxGeometry(0.55, 0.22, CONFIG.roadLength);
      [-1, 1].forEach(function (side) {
        const curb = new THREE.Mesh(curbGeo, curbMat);
        curb.position.set(side * (CONFIG.roadWidth / 2 + 0.28), 0.11, -90);
        scene.add(curb);
      });

      // Shared geometries & materials for crisp 4-wheeled multi-part 3D cars
      const wheelTireGeo = new THREE.CylinderGeometry(0.36, 0.36, 0.3, 20);
      wheelTireGeo.rotateZ(Math.PI / 2);
      const wheelRimGeo = new THREE.CylinderGeometry(0.22, 0.22, 0.32, 12);
      wheelRimGeo.rotateZ(Math.PI / 2);
      const wheelHubGeo = new THREE.CylinderGeometry(0.08, 0.08, 0.34, 8);
      wheelHubGeo.rotateZ(Math.PI / 2);

      const tireMat = new THREE.MeshStandardMaterial({ color: 0x111827, roughness: 0.85, metalness: 0.1 });
      const rimMat = new THREE.MeshStandardMaterial({ color: 0xdbeafe, roughness: 0.24, metalness: 0.88 });
      const darkTrimMat = new THREE.MeshStandardMaterial({ color: 0x1e293b, roughness: 0.55, metalness: 0.4 });
      const glassMat = new THREE.MeshStandardMaterial({ color: 0x0f172a, roughness: 0.12, metalness: 0.9 });
      const headlightMat = new THREE.MeshBasicMaterial({ color: 0xfef9c3 });
      const taillightMat = new THREE.MeshBasicMaterial({ color: 0xf43f5e });

      function createCar(colorHex, isPlayer) {
        const root = new THREE.Group();
        const bodyGroup = new THREE.Group();
        root.add(bodyGroup);

        const paintMat = new THREE.MeshStandardMaterial({
          color: colorHex,
          roughness: 0.22,
          metalness: 0.65
        });

        // Lower chassis
        const lowerChassis = new THREE.Mesh(new THREE.BoxGeometry(1.88, 0.44, 4.15), paintMat);
        lowerChassis.position.set(0, 0.56, 0);
        lowerChassis.castShadow = true;
        bodyGroup.add(lowerChassis);

        // Sculpted sloped nose / hood
        const hood = new THREE.Mesh(new THREE.BoxGeometry(1.72, 0.24, 1.38), paintMat);
        hood.position.set(0, 0.78, -1.16);
        hood.rotation.x = 0.11;
        bodyGroup.add(hood);

        // Front bumper & diffuser
        const frontSplitter = new THREE.Mesh(new THREE.BoxGeometry(1.94, 0.14, 0.38), darkTrimMat);
        frontSplitter.position.set(0, 0.34, -2.02);
        bodyGroup.add(frontSplitter);

        // Cabin + tinted windshield
        const cabin = new THREE.Mesh(new THREE.BoxGeometry(1.52, 0.48, 1.85), glassMat);
        cabin.position.set(0, 1.0, 0.16);
        cabin.castShadow = true;
        bodyGroup.add(cabin);

        const roofPanel = new THREE.Mesh(new THREE.BoxGeometry(1.42, 0.08, 1.18), paintMat);
        roofPanel.position.set(0, 1.25, 0.22);
        bodyGroup.add(roofPanel);

        // Headlights (front -Z)
        [-0.64, 0.64].forEach(function (x) {
          const hl = new THREE.Mesh(new THREE.BoxGeometry(0.38, 0.14, 0.1), headlightMat);
          hl.position.set(x, 0.62, -2.08);
          bodyGroup.add(hl);
          const tl = new THREE.Mesh(new THREE.BoxGeometry(0.42, 0.14, 0.1), taillightMat);
          tl.position.set(x, 0.65, 2.08);
          bodyGroup.add(tl);
        });

        // Rear GT Spoiler + Nitro Exhaust Flames for Player
        let flames = null;
        if (isPlayer) {
          const wingBlade = new THREE.Mesh(new THREE.BoxGeometry(1.9, 0.08, 0.34), darkTrimMat);
          wingBlade.position.set(0, 1.12, 1.84);
          bodyGroup.add(wingBlade);
          [-0.62, 0.62].forEach(function (x) {
            const strut = new THREE.Mesh(new THREE.BoxGeometry(0.08, 0.34, 0.2), darkTrimMat);
            strut.position.set(x, 0.94, 1.82);
            bodyGroup.add(strut);
          });

          flames = new THREE.Group();
          const flameGeo = new THREE.ConeGeometry(0.14, 0.95, 10);
          flameGeo.rotateX(Math.PI / 2);
          const flameMat = new THREE.MeshBasicMaterial({ color: 0xf97316, transparent: true, opacity: 0.92 });
          [-0.36, 0.36].forEach(function (x) {
            const f = new THREE.Mesh(flameGeo, flameMat);
            f.position.set(x, 0.44, 2.55);
            flames.add(f);
          });
          flames.visible = false;
          bodyGroup.add(flames);
        }

        // 4 Visible Spinning & Front-Steering Alloy Wheels
        const wheels = [];
        const frontPivots = [];
        const wheelPositions = [
          { x: -0.96, y: 0.36, z: -1.26, front: true },
          { x:  0.96, y: 0.36, z: -1.26, front: true },
          { x: -0.96, y: 0.36, z:  1.28, front: false },
          { x:  0.96, y: 0.36, z:  1.28, front: false }
        ];
        wheelPositions.forEach(function (wp) {
          const pivot = new THREE.Group();
          pivot.position.set(wp.x, wp.y, wp.z);
          const spinGroup = new THREE.Group();
          spinGroup.add(new THREE.Mesh(wheelTireGeo, tireMat));
          spinGroup.add(new THREE.Mesh(wheelRimGeo, rimMat));
          spinGroup.add(new THREE.Mesh(wheelHubGeo, darkTrimMat));
          pivot.add(spinGroup);
          root.add(pivot);
          wheels.push(spinGroup);
          if (wp.front) frontPivots.push(pivot);
        });

        return { root: root, body: bodyGroup, wheels: wheels, frontPivots: frontPivots, flames: flames };
      }

      const playerCar = createCar(0x0ea5e9, true);
      playerCar.root.position.set(0, 0, 0);
      scene.add(playerCar.root);

      // Roadside Lamps, Trees & City Skyline Props
      const props = [];
      const poleMat = new THREE.MeshStandardMaterial({ color: 0x475569, metalness: 0.7, roughness: 0.4 });
      const bulbMat = new THREE.MeshBasicMaterial({ color: 0xfef08a });
      const trunkMat = new THREE.MeshStandardMaterial({ color: 0x451a03, roughness: 0.9 });
      const leafMat = new THREE.MeshStandardMaterial({ color: 0x15803d, roughness: 0.8 });
      const bldgMat = new THREE.MeshStandardMaterial({ color: 0x162447, roughness: 0.7, metalness: 0.25 });

      for (let i = 0; i < CONFIG.propPairs; i++) {
        const zPos = 15 - i * 11.5;
        [-1, 1].forEach(function (side) {
          const group = new THREE.Group();
          group.position.set(side * (CONFIG.roadWidth / 2 + 1.5), 0, zPos);

          const pole = new THREE.Mesh(new THREE.CylinderGeometry(0.08, 0.11, 5.2, 8), poleMat);
          pole.position.y = 2.6;
          group.add(pole);

          const arm = new THREE.Mesh(new THREE.BoxGeometry(1.5, 0.1, 0.1), poleMat);
          arm.position.set(-side * 0.7, 5.15, 0);
          group.add(arm);

          const bulb = new THREE.Mesh(new THREE.BoxGeometry(0.45, 0.12, 0.24), bulbMat);
          bulb.position.set(-side * 1.25, 5.05, 0);
          group.add(bulb);

          // Tree further out
          const trunk = new THREE.Mesh(new THREE.CylinderGeometry(0.16, 0.24, 2.2, 7), trunkMat);
          trunk.position.set(side * 2.8, 1.1, -2.5);
          group.add(trunk);
          const crown = new THREE.Mesh(new THREE.ConeGeometry(1.35, 3.8, 7), leafMat);
          crown.position.set(side * 2.8, 3.5, -2.5);
          group.add(crown);

          // Distant skyline tower every other pair
          if (i % 2 === 0) {
            const h = 8 + ((i * 7 + (side > 0 ? 5 : 2)) % 14);
            const tower = new THREE.Mesh(new THREE.BoxGeometry(4.8, h, 4.8), bldgMat);
            tower.position.set(side * 9.5, h / 2, 0);
            group.add(tower);
          }

          scene.add(group);
          props.push(group);
        });
      }

      // Traffic Car Pool (all 4-wheeled!)
      const trafficColors = [0xef4444, 0xf59e0b, 0x22c55e, 0xa855f7, 0xf43f5e, 0xe2e8f0, 0x14b8a6];
      const trafficPool = [];
      for (let i = 0; i < CONFIG.trafficPoolSize; i++) {
        const car = createCar(trafficColors[i % trafficColors.length], false);
        car.root.position.set(CONFIG.lanes[i % 3], 0, -45 - i * 24);
        scene.add(car.root);
        trafficPool.push({
          car: car,
          laneIndex: i % 3,
          speedOffset: 11 + (i % 4) * 3.5,
          nearMissed: false
        });
      }

      // Golden Coin Pool
      const coinGeo = new THREE.CylinderGeometry(0.48, 0.48, 0.14, 16);
      coinGeo.rotateX(Math.PI / 2);
      const coinMat = new THREE.MeshStandardMaterial({
        color: 0xfbbf24, emissive: 0x92400e, emissiveIntensity: 0.4, metalness: 0.85, roughness: 0.18
      });
      const coinPool = [];
      for (let i = 0; i < CONFIG.coinPoolSize; i++) {
        const mesh = new THREE.Mesh(coinGeo, coinMat);
        mesh.position.set(CONFIG.lanes[(i + 1) % 3], 0.85, -30 - i * 16);
        scene.add(mesh);
        coinPool.push({ mesh: mesh, active: true });
      }

      // Crash Spark Particles
      const sparkPool = [];
      const sparkGeo = new THREE.BoxGeometry(0.24, 0.24, 0.24);
      const sparkMat = new THREE.MeshBasicMaterial({ color: 0xfb923c });
      for (let i = 0; i < 24; i++) {
        const p = new THREE.Mesh(sparkGeo, sparkMat);
        p.visible = false;
        scene.add(p);
        sparkPool.push({ mesh: p, vx: 0, vy: 0, vz: 0, life: 0 });
      }

      function spawnCrashSparks(x, z) {
        sparkPool.forEach(function (s) {
          s.mesh.visible = true;
          s.mesh.position.set(x, 0.9, z);
          s.vx = (Math.random() - 0.5) * 14;
          s.vy = 3 + Math.random() * 8;
          s.vz = (Math.random() - 0.5) * 14;
          s.life = 0.8 + Math.random() * 0.4;
        });
      }

      // Ensure fair traffic placement (never block all 3 lanes in the same Z window)
      function respawnTraffic(item, minZ) {
        const zBase = Math.min(minZ, -110) - (16 + Math.random() * 20);
        const blocked = new Set();
        trafficPool.forEach(function (other) {
          if (other !== item && Math.abs(other.car.root.position.z - zBase) < 16) {
            blocked.add(other.laneIndex);
          }
        });
        const choices = [0, 1, 2].filter(function (idx) { return !blocked.has(idx); });
        const laneIdx = choices.length > 0
          ? choices[Math.floor(Math.random() * choices.length)]
          : Math.floor(Math.random() * 3);
        item.laneIndex = laneIdx;
        item.nearMissed = false;
        item.speedOffset = 10 + Math.random() * 11;
        item.car.root.position.set(CONFIG.lanes[laneIdx], 0, zBase);
      }

      function resetRace() {
        state.phase = 'PLAYING';
        state.score = 0;
        state.coins = 0;
        state.speed = CONFIG.baseSpeed;
        state.nitro = 100;
        state.nitroActive = false;
        state.playerX = 0;
        state.playerVx = 0;
        state.elapsed = 0;
        state.shake = 0;
        playerCar.root.position.set(0, 0, 0);
        playerCar.body.rotation.set(0, 0, 0);

        trafficPool.forEach(function (t, i) {
          t.laneIndex = (i * 2) % 3;
          t.nearMissed = false;
          t.speedOffset = 11 + (i % 4) * 3;
          t.car.root.position.set(CONFIG.lanes[t.laneIndex], 0, -48 - i * 25);
        });
        coinPool.forEach(function (c, i) {
          c.active = true;
          c.mesh.visible = true;
          c.mesh.position.set(CONFIG.lanes[(i + 1) % 3], 0.85, -28 - i * 17);
        });
        sparkPool.forEach(function (s) { s.life = 0; s.mesh.visible = false; });

        startOverlay.classList.add('hidden');
        gameoverOverlay.classList.add('hidden');
        ensureAudio();
        playTone(260, 520, 0.2, 'triangle', 0.14);
      }

      function triggerGameOver() {
        state.phase = 'GAMEOVER';
        state.shake = 0.65;
        state.input.left = false;
        state.input.right = false;
        state.input.nitro = false;
        const finalScore = Math.floor(state.score);
        if (finalScore > state.best) {
          state.best = finalScore;
          bestEl.textContent = String(state.best);
          try { localStorage.setItem(CONFIG.storageKey, String(state.best)); } catch (_) {}
        }
        finalScoreEl.textContent = String(finalScore);
        finalCoinsEl.textContent = String(state.coins);
        finalBestEl.textContent = String(state.best);
        spawnCrashSparks(state.playerX, -0.8);
        playTone(150, 38, 0.36, 'sawtooth', 0.2);
        if (audio.engineGain && audio.ctx) {
          audio.engineGain.gain.setTargetAtTime(0.0001, audio.ctx.currentTime, 0.08);
        }
        setTimeout(function () {
          if (state.phase === 'GAMEOVER') gameoverOverlay.classList.remove('hidden');
        }, 420);
      }

      // Input Binding (Touch + Pointer + Keyboard)
      function bindHoldButton(el, keyName) {
        const down = function (e) {
          e.preventDefault();
          ensureAudio();
          state.input[keyName] = true;
          el.classList.add('active');
        };
        const up = function (e) {
          if (e) e.preventDefault();
          state.input[keyName] = false;
          el.classList.remove('active');
        };
        el.addEventListener('pointerdown', down, { passive: false });
        el.addEventListener('pointerup', up, { passive: false });
        el.addEventListener('pointercancel', up, { passive: false });
        el.addEventListener('pointerleave', up, { passive: false });
        el.addEventListener('touchstart', down, { passive: false });
        el.addEventListener('touchend', up, { passive: false });
      }
      bindHoldButton(btnLeft, 'left');
      bindHoldButton(btnRight, 'right');
      bindHoldButton(btnNitro, 'nitro');

      window.addEventListener('keydown', function (e) {
        if (e.code === 'ArrowLeft' || e.code === 'KeyA') state.input.left = true;
        if (e.code === 'ArrowRight' || e.code === 'KeyD') state.input.right = true;
        if (e.code === 'Space' || e.code === 'ShiftLeft' || e.code === 'ArrowUp' || e.code === 'KeyW') {
          state.input.nitro = true;
        }
        if ((e.code === 'Enter' || e.code === 'Space') && state.phase !== 'PLAYING') {
          resetRace();
        }
      });
      window.addEventListener('keyup', function (e) {
        if (e.code === 'ArrowLeft' || e.code === 'KeyA') state.input.left = false;
        if (e.code === 'ArrowRight' || e.code === 'KeyD') state.input.right = false;
        if (e.code === 'Space' || e.code === 'ShiftLeft' || e.code === 'ArrowUp' || e.code === 'KeyW') {
          state.input.nitro = false;
        }
      });

      btnStart.addEventListener('click', resetRace);
      btnRestart.addEventListener('click', resetRace);
      muteBtn.addEventListener('click', function () {
        state.muted = !state.muted;
        muteBtn.textContent = state.muted ? '🔇' : '🔊';
        if (audio.engineGain && audio.ctx) {
          audio.engineGain.gain.setTargetAtTime(state.muted ? 0.0001 : 0.03, audio.ctx.currentTime, 0.05);
        }
      });

      function onResize() {
        const w = window.innerWidth;
        const h = Math.max(1, window.innerHeight);
        camera.aspect = w / h;
        camera.updateProjectionMatrix();
        renderer.setSize(w, h, false);
      }
      window.addEventListener('resize', onResize);

      // Fixed-clamped 60 FPS Animation Loop
      let lastTime = performance.now();
      function animate(now) {
        requestAnimationFrame(animate);
        const dt = Math.min((now - lastTime) / 1000, 0.05);
        lastTime = now;

        if (state.phase === 'PLAYING') {
          state.elapsed += dt;
          const targetCruise = Math.min(CONFIG.maxSpeed, CONFIG.baseSpeed + state.elapsed * 0.55);
          state.nitroActive = state.input.nitro && state.nitro > 4;
          if (state.nitroActive) {
            state.nitro = Math.max(0, state.nitro - 36 * dt);
          } else {
            state.nitro = Math.min(100, state.nitro + 11 * dt);
          }
          const targetSpeed = targetCruise + (state.nitroActive ? CONFIG.nitroBonusSpeed : 0);
          state.speed += (targetSpeed - state.speed) * Math.min(1, dt * 6);

          // Steering & Physics
          const steerDir = (state.input.right ? 1 : 0) - (state.input.left ? 1 : 0);
          const targetVx = steerDir * CONFIG.steerSpeed;
          state.playerVx += (targetVx - state.playerVx) * Math.min(1, dt * 12);
          state.playerX = Math.max(-CONFIG.maxX, Math.min(CONFIG.maxX, state.playerX + state.playerVx * dt));

          playerCar.root.position.x = state.playerX;
          playerCar.body.rotation.z = -state.playerVx * 0.018;
          playerCar.body.rotation.y = -state.playerVx * 0.022;
          playerCar.frontPivots.forEach(function (p) { p.rotation.y = -steerDir * 0.34; });
          const wheelSpin = state.speed * dt * 1.45;
          playerCar.wheels.forEach(function (w) { w.rotation.x -= wheelSpin; });

          if (playerCar.flames) {
            playerCar.flames.visible = state.nitroActive;
            if (state.nitroActive) {
              playerCar.flames.scale.set(1, 1, 0.85 + Math.random() * 0.55);
            }
          }

          // Scroll road, curbs & props
          roadTex.offset.y += state.speed * dt * 0.083;
          curbTex.offset.y += state.speed * dt * 0.25;
          props.forEach(function (p) {
            p.position.z += state.speed * dt;
            if (p.position.z > 18) p.position.z -= CONFIG.propPairs * 11.5;
          });

          // Traffic update, collision & near-miss scoring
          let farthestZ = -90;
          trafficPool.forEach(function (t) {
            if (t.car.root.position.z < farthestZ) farthestZ = t.car.root.position.z;
          });

          for (let i = 0; i < trafficPool.length; i++) {
            const t = trafficPool[i];
            const relSpeed = Math.max(8, state.speed - t.speedOffset);
            t.car.root.position.z += relSpeed * dt;
            t.car.wheels.forEach(function (w) { w.rotation.x -= (t.speedOffset + 10) * dt * 1.1; });

            const dz = Math.abs(t.car.root.position.z - playerCar.root.position.z);
            const dx = Math.abs(t.car.root.position.x - state.playerX);

            if (dz < 3.55 && dx < 1.56) {
              triggerGameOver();
              break;
            }
            if (!t.nearMissed && t.car.root.position.z > 2.2 && dz < 5.0 && dx < 2.85) {
              t.nearMissed = true;
              state.score += 50;
              state.nitro = Math.min(100, state.nitro + 12);
              showToast('+50 NEAR MISS!');
              playTone(540, 880, 0.12, 'sine', 0.1);
            }
            if (t.car.root.position.z > 16) {
              respawnTraffic(t, farthestZ);
              farthestZ = Math.min(farthestZ, t.car.root.position.z);
            }
          }

          // Coins update
          coinPool.forEach(function (c) {
            c.mesh.position.z += state.speed * dt;
            c.mesh.rotation.y += 3.8 * dt;
            if (c.active) {
              const dz = Math.abs(c.mesh.position.z - playerCar.root.position.z);
              const dx = Math.abs(c.mesh.position.x - state.playerX);
              if (dz < 2.3 && dx < 1.45) {
                c.active = false;
                c.mesh.visible = false;
                state.coins += 1;
                state.score += 25;
                state.nitro = Math.min(100, state.nitro + 9);
                showToast('+25 COIN!');
                playTone(760, 1280, 0.14, 'triangle', 0.11);
              }
            }
            if (c.mesh.position.z > 14) {
              c.active = true;
              c.mesh.visible = true;
              c.mesh.position.set(CONFIG.lanes[Math.floor(Math.random() * 3)], 0.85, -125 - Math.random() * 45);
            }
          });

          // Score & Engine Audio
          state.score += dt * state.speed * (state.nitroActive ? 0.65 : 0.35);
          if (audio.engineOsc && audio.engineGain && audio.ctx && !state.muted) {
            const pitch = 58 + state.speed * 1.9 + (state.nitroActive ? 35 : 0);
            audio.engineOsc.frequency.setTargetAtTime(pitch, audio.ctx.currentTime, 0.06);
            audio.engineGain.gain.setTargetAtTime(0.032, audio.ctx.currentTime, 0.06);
          }

          // Dynamic Chase Camera
          const targetFov = state.nitroActive ? 75 : 62 + (state.speed - CONFIG.baseSpeed) * 0.18;
          camera.fov += (targetFov - camera.fov) * Math.min(1, dt * 6);
          camera.updateProjectionMatrix();
          camera.position.x += (state.playerX * 0.62 - camera.position.x) * Math.min(1, dt * 7);
          camera.position.y = 4.05 + (state.nitroActive ? 0.14 : 0);
          camera.position.z = 8.15 + (state.nitroActive ? 0.45 : 0);
          camera.lookAt(state.playerX * 0.35, 1.05, -16);
        } else {
          // Idle showcase camera before Start or during GameOver
          roadTex.offset.y += 10 * dt * 0.083;
          playerCar.wheels.forEach(function (w) { w.rotation.x -= 12 * dt; });
          if (state.phase === 'START') {
            const angle = now * 0.0005;
            camera.position.set(Math.sin(angle) * 5.2, 3.2, 6.8 + Math.cos(angle) * 1.4);
            camera.lookAt(0, 0.85, -1);
          }
        }

        // Crash sparks & shake
        if (state.shake > 0) {
          state.shake = Math.max(0, state.shake - dt * 1.6);
          camera.position.x += (Math.random() - 0.5) * state.shake * 0.8;
          camera.position.y += (Math.random() - 0.5) * state.shake * 0.5;
        }
        sparkPool.forEach(function (s) {
          if (s.life > 0) {
            s.life -= dt;
            s.vy -= 18 * dt;
            s.mesh.position.x += s.vx * dt;
            s.mesh.position.y = Math.max(0.1, s.mesh.position.y + s.vy * dt);
            s.mesh.position.z += s.vz * dt;
            s.mesh.rotation.x += 8 * dt;
            s.mesh.rotation.y += 6 * dt;
            if (s.life <= 0) s.mesh.visible = false;
          }
        });

        // HUD updates
        scoreEl.textContent = String(Math.floor(state.score));
        speedEl.innerHTML = String(Math.round(state.phase === 'PLAYING' ? state.speed * 4.2 : 0)) + ' <span style="font-size:11px;color:#94a3b8">KM/H</span>';
        nitroBarEl.style.width = Math.round(state.nitro) + '%';

        renderer.render(scene, camera);
      }
      requestAnimationFrame(animate);
    })();
  </script>
</body>
</html>`;
