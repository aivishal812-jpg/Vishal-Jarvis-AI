import fs from 'node:fs/promises';
import path from 'node:path';
import { build } from 'esbuild';
import { MYRAA_PERSONALITY } from '../shared/conversation';

await fs.writeFile('app/src/main/assets/personality.txt', MYRAA_PERSONALITY);

// Bundle Three.js r180 locally as an offline global (window.THREE) for Jarvis Canvas 3D games.
await build({
  stdin: {
    contents: "import * as THREE from 'three'; (globalThis as unknown as { THREE: typeof THREE }).THREE = THREE;",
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

