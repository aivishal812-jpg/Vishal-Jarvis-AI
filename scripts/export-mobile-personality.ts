import fs from 'node:fs/promises';
import path from 'node:path';
import { build } from 'esbuild';
import { MYRAA_PERSONALITY } from '../shared/conversation';

await fs.writeFile('app/src/main/assets/personality.txt', MYRAA_PERSONALITY);

// Bundle Three.js r180 + OrbitControls locally as an offline global (window.THREE) for Jarvis Canvas 3D games.
await build({
  stdin: {
    contents: [
      "import * as THREE from 'three';",
      "import { OrbitControls } from 'three/examples/jsm/controls/OrbitControls.js';",
      "const ThreeWithAddons = Object.assign({}, THREE, { OrbitControls });",
      "(globalThis as unknown as { THREE: typeof ThreeWithAddons; OrbitControls: typeof OrbitControls }).THREE = ThreeWithAddons;",
      "(globalThis as unknown as { OrbitControls: typeof OrbitControls }).OrbitControls = OrbitControls;",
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


