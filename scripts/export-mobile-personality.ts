import fs from 'node:fs/promises';
import path from 'node:path';
import { build } from 'esbuild';
import { MYRAA_PERSONALITY } from '../shared/conversation';

await fs.writeFile('app/src/main/assets/personality.txt', MYRAA_PERSONALITY);

// Bundle Three.js r180 + High-Graphics AAA Addons (OrbitControls, GLTFLoader, RGBELoader,
// RoomEnvironment, Sky, Water, EffectComposer, RenderPass, UnrealBloomPass, OutputPass) offline.
await build({
  stdin: {
    contents: [
      "import * as THREE from 'three';",
      "import { OrbitControls } from 'three/examples/jsm/controls/OrbitControls.js';",
      "import { GLTFLoader } from 'three/examples/jsm/loaders/GLTFLoader.js';",
      "import { DRACOLoader } from 'three/examples/jsm/loaders/DRACOLoader.js';",
      "import { RGBELoader } from 'three/examples/jsm/loaders/RGBELoader.js';",
      "import { RoomEnvironment } from 'three/examples/jsm/environments/RoomEnvironment.js';",
      "import { Sky } from 'three/examples/jsm/objects/Sky.js';",
      "import { Water } from 'three/examples/jsm/objects/Water.js';",
      "import { EffectComposer } from 'three/examples/jsm/postprocessing/EffectComposer.js';",
      "import { RenderPass } from 'three/examples/jsm/postprocessing/RenderPass.js';",
      "import { UnrealBloomPass } from 'three/examples/jsm/postprocessing/UnrealBloomPass.js';",
      "import { OutputPass } from 'three/examples/jsm/postprocessing/OutputPass.js';",
      "import { WorldTaste } from './src/mobile/worldTaste';",
      "const addons = { OrbitControls, GLTFLoader, DRACOLoader, RGBELoader, RoomEnvironment, Sky, Water, EffectComposer, RenderPass, UnrealBloomPass, OutputPass, WorldTaste };",
      "const ThreeWithAddons = Object.assign({}, THREE, addons);",
      "const g = globalThis as unknown as Record<string, unknown>;",
      "g.THREE = ThreeWithAddons;",
      "g.WorldTaste = WorldTaste;",
      "Object.assign(g, addons);",
    ].join('\n'),
    resolveDir: path.resolve(process.cwd()),
    loader: 'ts',
  },
  bundle: true,
  minify: true,
  format: 'iife',
  target: 'es2020',
  outfile: 'app/src/main/assets/canvas-three.js',
});

// Bundle offline 2D Rigid-Body Physics Engine (window.JarvisPhysics) for Jarvis Canvas 2D games.
await build({
  stdin: {
    contents: "import { JarvisPhysics } from './src/mobile/physics2d'; (globalThis as unknown as { JarvisPhysics: typeof JarvisPhysics }).JarvisPhysics = JarvisPhysics;",
    resolveDir: path.resolve(process.cwd()),
    loader: 'ts',
  },
  bundle: true,
  minify: true,
  format: 'iife',
  target: 'es2020',
  outfile: 'app/src/main/assets/canvas-physics.js',
});

// Bundle offline Rapier 3D WebAssembly Physics Engine (window.RAPIER) for realistic 3D games.
await build({
  stdin: {
    contents: "import RAPIER from '@dimforge/rapier3d-compat'; (globalThis as unknown as { RAPIER: typeof RAPIER }).RAPIER = RAPIER;",
    resolveDir: path.resolve(process.cwd()),
    loader: 'ts',
  },
  bundle: true,
  minify: true,
  format: 'iife',
  target: 'es2020',
  outfile: 'app/src/main/assets/canvas-rapier.js',
});

// Bundle offline Tone.js Web Audio Synthesizer Engine (window.Tone) for interactive music & SFX.
await build({
  stdin: {
    contents: "import * as Tone from 'tone'; (globalThis as unknown as { Tone: typeof Tone }).Tone = Tone;",
    resolveDir: path.resolve(process.cwd()),
    loader: 'ts',
  },
  bundle: true,
  minify: true,
  format: 'iife',
  target: 'es2020',
  outfile: 'app/src/main/assets/canvas-tone.js',
});


