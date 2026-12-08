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
  kind: 'html' | 'code' | 'graph';
  language: string;
  updatedAt: number;
  versions: ProjectVersion[];
}

const STORAGE_KEY = 'vishal.jarvis.studio.projects.v1';
const MAX_PROJECTS = 24;
const MAX_VERSIONS_PER_PROJECT = 8;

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
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(trimmed));
  } catch {
    // Evict oldest projects if localStorage quota is tight
    const smaller = trimmed.slice(0, Math.max(4, Math.floor(trimmed.length / 2)));
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(smaller));
    } catch { /* ignore */ }
  }
}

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

  /**
   * Saves a new version under a matching project (by projectId or normalized title+kind),
   * deduplicating identical consecutive content. Returns the saved project and active version index.
   */
  recordVersion(params: {
    projectId?: string;
    title: string;
    kind: 'html' | 'code' | 'graph';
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
      // Identical to latest version — keep existing version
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
    <p>Switch to <strong>Source Code</strong> to edit HTML, CSS, or JavaScript live and tap <strong>Run</strong>.</p>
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
  <title>3D WebGL Starter</title>
  <style>
    html, body { margin: 0; height: 100%; overflow: hidden; background: #050814; }
    #hud {
      position: fixed; top: 12px; left: 12px; padding: 8px 14px; border-radius: 999px;
      background: rgba(8,14,28,0.72); border: 1px solid rgba(96,165,250,0.4);
      color: #dbeafe; font: 600 12px system-ui, sans-serif;
    }
  </style>
  <script src="https://appassets.androidplatform.net/assets/canvas-three.js"></script>
</head>
<body>
  <div id="hud">3D Three.js Sandbox · Drag to Spin</div>
  <script>
    const scene = new THREE.Scene();
    scene.fog = new THREE.FogExp2(0x050814, 0.08);
    const camera = new THREE.PerspectiveCamera(60, innerWidth / innerHeight, 0.1, 100);
    camera.position.set(0, 1.8, 5);
    const renderer = new THREE.WebGLRenderer({ antialias: true });
    renderer.setSize(innerWidth, innerHeight);
    renderer.setPixelRatio(Math.min(2, devicePixelRatio || 1));
    document.body.appendChild(renderer.domElement);

    scene.add(new THREE.HemisphereLight(0x88ccff, 0x101828, 1.1));
    const dir = new THREE.DirectionalLight(0xffffff, 1.4);
    dir.position.set(4, 6, 4);
    scene.add(dir);

    const knot = new THREE.Mesh(
      new THREE.TorusKnotGeometry(1.1, 0.34, 140, 24),
      new THREE.MeshStandardMaterial({ color: 0x3b8bff, metalness: 0.55, roughness: 0.22 })
    );
    scene.add(knot);
    scene.add(new THREE.GridHelper(18, 18, 0x3b8bff, 0x1e293b));

    let dragging = false, lx = 0, ly = 0, vx = 0.6, vy = 0.9;
    addEventListener('pointerdown', e => { dragging = true; lx = e.clientX; ly = e.clientY; });
    addEventListener('pointerup', () => { dragging = false; });
    addEventListener('pointermove', e => {
      if (!dragging) return;
      knot.rotation.y += (e.clientX - lx) * 0.01;
      knot.rotation.x += (e.clientY - ly) * 0.01;
      lx = e.clientX; ly = e.clientY;
    });
    addEventListener('resize', () => {
      camera.aspect = innerWidth / innerHeight;
      camera.updateProjectionMatrix();
      renderer.setSize(innerWidth, innerHeight);
    });
    let prev = performance.now();
    function loop(now) {
      const dt = Math.min(0.05, (now - prev) / 1000);
      prev = now;
      if (!dragging) { knot.rotation.x += vx * dt; knot.rotation.y += vy * dt; }
      renderer.render(scene, camera);
      requestAnimationFrame(loop);
    }
    requestAnimationFrame(loop);
    console.log('3D WebGL scene initialized.');
  </script>
</body>
</html>`;
