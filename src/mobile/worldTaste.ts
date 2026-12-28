import * as THREE from 'three';

export interface ArtDirectionPalette {
  skyZenith: number;
  skyHorizon: number;
  sun: number;
  ambientSky: number;
  ambientGround: number;
  fog: number;
  terrainLow: number;
  terrainMid: number;
  terrainHigh: number;
  foliage: number;
  foliageAlt: number;
  rock: number;
  waterDeep: number;
  waterShallow: number;
}

export interface ArtDirectionPreset {
  id: string;
  name: string;
  mood: string;
  category: 'natural' | 'dramatic' | 'stylized' | 'sci-fi';
  isNight: boolean;
  sunElevationDeg: number;
  sunAzimuthDeg: number;
  sunIntensity: number;
  hemiIntensity: number;
  rimColor: number;
  rimIntensity: number;
  fogDensity: number;
  exposure: number;
  bloomThreshold: number;
  bloomStrength: number;
  cloudCoverage: number;
  starIntensity: number;
  signatureDetail: string;
  palette: ArtDirectionPalette;
}

export interface WorldTasteDialsInput {
  realism?: number;
  density?: number;
  life?: number;
}

export interface NormalizedWorldDials {
  realism: number;
  density: number;
  life: number;
  terrainSegments: number;
  grassCount: number;
  treeCount: number;
  rockCount: number;
  shadowMapSize: number;
  pixelRatioCap: number;
  windSpeed: number;
  waterSpeed: number;
}

export interface WorldDeclaration {
  preset: ArtDirectionPreset;
  dials: NormalizedWorldDials;
  seed: number;
  worldSize: number;
  waterLevel: number;
  summary: string;
}

export interface ArtDirectionHandle {
  preset: ArtDirectionPreset;
  dials: NormalizedWorldDials;
  sunDirection: THREE.Vector3;
  sunLight: THREE.DirectionalLight;
  hemiLight: THREE.HemisphereLight;
  rimLight: THREE.DirectionalLight;
  skyDome: THREE.Mesh;
  dispose: () => void;
}

export interface TerrainOptions {
  size?: number;
  segments?: number;
  maxHeight?: number;
  seed?: number;
  ridgeWeight?: number;
  flatRadius?: number;
  roadCorridorHalfWidth?: number;
  preset?: ArtDirectionPreset | string;
  receiveShadow?: boolean;
}

export interface TerrainResult {
  mesh: THREE.Mesh<THREE.PlaneGeometry, THREE.MeshStandardMaterial>;
  geometry: THREE.PlaneGeometry;
  size: number;
  maxHeight: number;
  heightAt: (x: number, z: number) => number;
  normalAt: (x: number, z: number, out?: THREE.Vector3) => THREE.Vector3;
  slopeAt: (x: number, z: number) => number;
  dispose: () => void;
}

export interface WaterOptions {
  size?: number;
  level?: number;
  preset?: ArtDirectionPreset | string;
  opacity?: number;
  repeat?: number;
  dials?: WorldTasteDialsInput;
}

export interface WaterResult {
  mesh: THREE.Mesh;
  level: number;
  update: (elapsedSec: number) => void;
  dispose: () => void;
}

export interface FoliageOptions {
  areaSize?: number;
  waterLevel?: number;
  clearRadius?: number;
  roadCorridorHalfWidth?: number;
  maxSlope?: number;
  seed?: number;
  preset?: ArtDirectionPreset | string;
  dials?: WorldTasteDialsInput;
}

export interface FoliageResult {
  group: THREE.Group;
  grassMesh: THREE.InstancedMesh;
  trunkMesh: THREE.InstancedMesh;
  canopyMesh: THREE.InstancedMesh;
  rockMesh: THREE.InstancedMesh;
  counts: { grass: number; trees: number; rocks: number };
  update: (elapsedSec: number) => void;
  dispose: () => void;
}

export interface CameraDirectorOptions {
  heightAt?: (x: number, z: number) => number;
  minClearance?: number;
  damping?: number;
  baseFov?: number;
}

export interface SceneHealthReport {
  ok: boolean;
  score: number;
  issues: string[];
  metrics: {
    lights: number;
    meshes: number;
    instancedMeshes: number;
    visibleObjects: number;
    exposure: number;
    hasFog: boolean;
    hasShadows: boolean;
    drawCalls: number;
    triangles: number;
    floatingObjects: number;
  };
}

export interface RainOptions {
  /** Streak instances; capped at 1400 for POCO F6. Default 700. */
  count?: number;
  /** Half-extent (m) of the rain box that wraps around the camera. Default 26. */
  areaRadius?: number;
  /** Box height (m) above its base. Default 22. */
  height?: number;
  /** Fall speed m/s. Default 13. */
  speed?: number;
  /** Horizontal drift m/s on x/z. */
  windX?: number;
  windZ?: number;
  color?: number;
  opacity?: number;
  /** Streak length in metres. Default 0.55. */
  streakLength?: number;
  seed?: number;
  /** 0..1 fraction of instances drawn. Default 1. */
  intensity?: number;
}

export interface RainResult {
  mesh: THREE.InstancedMesh;
  count: number;
  setIntensity: (intensity: number) => void;
  /** Advance rain; drops wrap inside a box centred on the camera (or origin). */
  update: (dtSec: number, camera?: THREE.Camera | null) => void;
  dispose: () => void;
}

export interface RealismPreset {
  id: 'rainyStreet' | 'goldenHour';
  name: string;
  /** Existing ART_DIRECTIONS id this preset builds on. */
  artDirectionId: string;
  /** Poly Haven HDRI id (CC0) suggested for IBL; see studio/realism.ts manifest. */
  hdriId: string;
  rain: { count: number; intensity: number; opacity: number; speed: number; windX: number; windZ: number };
  wetness: {
    /** 0 dry .. 1 soaked; drive ground roughness down / clearcoat up by this. */
    amount: number;
    groundRoughness: number;
    envMapIntensity: number;
    puddleOpacity: number;
    clearcoat: number;
  };
  bloom: { threshold: number; strength: number };
  contactShadowOpacity: number;
  notes: string;
}

export const ART_DIRECTIONS: readonly ArtDirectionPreset[] = [
  {
    id: 'golden-hour-valley',
    name: 'Golden Hour Valley',
    mood: 'Warm amber low sun, cool valley teal fill, serene atmospheric depth',
    category: 'natural',
    isNight: false,
    sunElevationDeg: 14,
    sunAzimuthDeg: 142,
    sunIntensity: 2.7,
    hemiIntensity: 0.95,
    rimColor: 0xffb36b,
    rimIntensity: 0.7,
    fogDensity: 0.0042,
    exposure: 1.05,
    bloomThreshold: 0.86,
    bloomStrength: 0.34,
    cloudCoverage: 0.42,
    starIntensity: 0,
    signatureDetail: 'Low golden raking shadows across layered foothills',
    palette: {
      skyZenith: 0x2f5f94,
      skyHorizon: 0xf4b678,
      sun: 0xffd28e,
      ambientSky: 0xbad6f5,
      ambientGround: 0x3b3d2b,
      fog: 0xdfb98e,
      terrainLow: 0x8f7a53,
      terrainMid: 0x4f6d3d,
      terrainHigh: 0x6f685f,
      foliage: 0x3f612d,
      foliageAlt: 0x6d7933,
      rock: 0x6c655e,
      waterDeep: 0x16425b,
      waterShallow: 0x2f7f8a,
    },
  },
  {
    id: 'alpine-dawn',
    name: 'Alpine Dawn',
    mood: 'Crisp alpenglow rose horizon, snow peaks, cool indigo shadows',
    category: 'natural',
    isNight: false,
    sunElevationDeg: 9,
    sunAzimuthDeg: 112,
    sunIntensity: 2.4,
    hemiIntensity: 1.0,
    rimColor: 0xff9ebd,
    rimIntensity: 0.65,
    fogDensity: 0.0048,
    exposure: 1.02,
    bloomThreshold: 0.85,
    bloomStrength: 0.28,
    cloudCoverage: 0.3,
    starIntensity: 0.1,
    signatureDetail: 'Snowline granite ridges catching first rose daylight',
    palette: {
      skyZenith: 0x1f3668,
      skyHorizon: 0xf0a6b3,
      sun: 0xffcbd0,
      ambientSky: 0xaac4f2,
      ambientGround: 0x30394f,
      fog: 0xcab0c9,
      terrainLow: 0x485e4b,
      terrainMid: 0x5c6670,
      terrainHigh: 0xe6eef5,
      foliage: 0x264433,
      foliageAlt: 0x355c47,
      rock: 0x59626e,
      waterDeep: 0x14324c,
      waterShallow: 0x3d7392,
    },
  },
  {
    id: 'mediterranean-noon',
    name: 'Mediterranean Noon',
    mood: 'Crisp azure zenith, warm limestone terraces, vibrant turquoise water',
    category: 'natural',
    isNight: false,
    sunElevationDeg: 58,
    sunAzimuthDeg: 165,
    sunIntensity: 3.1,
    hemiIntensity: 1.15,
    rimColor: 0x99e2ff,
    rimIntensity: 0.55,
    fogDensity: 0.0022,
    exposure: 1.0,
    bloomThreshold: 0.9,
    bloomStrength: 0.22,
    cloudCoverage: 0.25,
    starIntensity: 0,
    signatureDetail: 'Sunlit limestone cliffs and shallow turquoise cove water',
    palette: {
      skyZenith: 0x1964b0,
      skyHorizon: 0x9ad8f5,
      sun: 0xfff5dc,
      ambientSky: 0xcfeaff,
      ambientGround: 0x6f6246,
      fog: 0xaeddf2,
      terrainLow: 0xd9c79e,
      terrainMid: 0x627c44,
      terrainHigh: 0xc6baa3,
      foliage: 0x4a6b32,
      foliageAlt: 0x6b8444,
      rock: 0xb7ac96,
      waterDeep: 0x0b527a,
      waterShallow: 0x26b2be,
    },
  },
  {
    id: 'pacific-mist',
    name: 'Pacific Misty Coast',
    mood: 'Soft coastal silver fog, evergreen headlands, calm slate ocean',
    category: 'natural',
    isNight: false,
    sunElevationDeg: 24,
    sunAzimuthDeg: 205,
    sunIntensity: 1.75,
    hemiIntensity: 1.25,
    rimColor: 0xc9dce4,
    rimIntensity: 0.45,
    fogDensity: 0.0082,
    exposure: 0.98,
    bloomThreshold: 0.88,
    bloomStrength: 0.2,
    cloudCoverage: 0.75,
    starIntensity: 0,
    signatureDetail: 'Dense low sea mist weaving through coastal evergreens',
    palette: {
      skyZenith: 0x5d7484,
      skyHorizon: 0xc3d2d8,
      sun: 0xeaf1f4,
      ambientSky: 0xc8d9e0,
      ambientGround: 0x2d3a32,
      fog: 0xbacbd2,
      terrainLow: 0x646861,
      terrainMid: 0x354d38,
      terrainHigh: 0x545d59,
      foliage: 0x203a2a,
      foliageAlt: 0x2e4f39,
      rock: 0x515858,
      waterDeep: 0x182f3a,
      waterShallow: 0x3d626e,
    },
  },
  {
    id: 'kyoto-moss-rain',
    name: 'Kyoto Moss Rain',
    mood: 'Diffused overcast rain canopy, saturated moss emerald, wet specular sheen',
    category: 'natural',
    isNight: false,
    sunElevationDeg: 32,
    sunAzimuthDeg: 135,
    sunIntensity: 1.5,
    hemiIntensity: 1.3,
    rimColor: 0xa6d8c4,
    rimIntensity: 0.5,
    fogDensity: 0.0074,
    exposure: 0.96,
    bloomThreshold: 0.86,
    bloomStrength: 0.24,
    cloudCoverage: 0.82,
    starIntensity: 0,
    signatureDetail: 'Velvety rain-drenched moss floor with misty cedar depth',
    palette: {
      skyZenith: 0x4d6360,
      skyHorizon: 0xa8bcb5,
      sun: 0xdcf0e8,
      ambientSky: 0xbcd4ca,
      ambientGround: 0x213624,
      fog: 0x9fb5ad,
      terrainLow: 0x334730,
      terrainMid: 0x2d5e34,
      terrainHigh: 0x4c5a51,
      foliage: 0x25592b,
      foliageAlt: 0x43763b,
      rock: 0x4c5750,
      waterDeep: 0x172b28,
      waterShallow: 0x2e524a,
    },
  },
  {
    id: 'nordic-fjord',
    name: 'Nordic Fjord Overcast',
    mood: 'Dramatic basalt cliffs, glacial mirror water, cold silver sky break',
    category: 'dramatic',
    isNight: false,
    sunElevationDeg: 19,
    sunAzimuthDeg: 185,
    sunIntensity: 2.0,
    hemiIntensity: 1.1,
    rimColor: 0x9cc7eb,
    rimIntensity: 0.65,
    fogDensity: 0.0056,
    exposure: 0.98,
    bloomThreshold: 0.88,
    bloomStrength: 0.22,
    cloudCoverage: 0.68,
    starIntensity: 0,
    signatureDetail: 'Steep dark fjord walls descending cleanly into steel-blue water',
    palette: {
      skyZenith: 0x374c63,
      skyHorizon: 0x9fb5c9,
      sun: 0xe3eef8,
      ambientSky: 0xb2c9df,
      ambientGround: 0x242e35,
      fog: 0x93a9bd,
      terrainLow: 0x464d52,
      terrainMid: 0x3d4d42,
      terrainHigh: 0xcad6e0,
      foliage: 0x233b2f,
      foliageAlt: 0x354f40,
      rock: 0x444c54,
      waterDeep: 0x102436,
      waterShallow: 0x28516d,
    },
  },
  {
    id: 'mojave-canyon',
    name: 'Mojave Red Canyon',
    mood: 'High-contrast desert sandstone, terracotta mesas, cobalt afternoon sky',
    category: 'natural',
    isNight: false,
    sunElevationDeg: 28,
    sunAzimuthDeg: 230,
    sunIntensity: 3.15,
    hemiIntensity: 0.95,
    rimColor: 0xffa75e,
    rimIntensity: 0.6,
    fogDensity: 0.0032,
    exposure: 1.04,
    bloomThreshold: 0.9,
    bloomStrength: 0.24,
    cloudCoverage: 0.14,
    starIntensity: 0,
    signatureDetail: 'Carved red-ochre sandstone strata under crisp desert sun',
    palette: {
      skyZenith: 0x205493,
      skyHorizon: 0xebd1a7,
      sun: 0xffe5b8,
      ambientSky: 0xd6e6f5,
      ambientGround: 0x7a4228,
      fog: 0xdcc09a,
      terrainLow: 0xc28f5c,
      terrainMid: 0xa65432,
      terrainHigh: 0x7d3622,
      foliage: 0x6b6f38,
      foliageAlt: 0x877b42,
      rock: 0x8c442a,
      waterDeep: 0x214a56,
      waterShallow: 0x467f82,
    },
  },
  {
    id: 'sahara-dusk',
    name: 'Sahara Dusk',
    mood: 'Low saffron horizon, violet upper twilight, wind-rippled golden dunes',
    category: 'dramatic',
    isNight: false,
    sunElevationDeg: 7,
    sunAzimuthDeg: 255,
    sunIntensity: 2.55,
    hemiIntensity: 0.8,
    rimColor: 0xff7b39,
    rimIntensity: 0.85,
    fogDensity: 0.0052,
    exposure: 1.06,
    bloomThreshold: 0.82,
    bloomStrength: 0.38,
    cloudCoverage: 0.18,
    starIntensity: 0.25,
    signatureDetail: 'Knife-edge dune crests backlit by saffron desert twilight',
    palette: {
      skyZenith: 0x271e4f,
      skyHorizon: 0xf28749,
      sun: 0xffae66,
      ambientSky: 0x9973b8,
      ambientGround: 0x5c361d,
      fog: 0xd1794e,
      terrainLow: 0xb8763e,
      terrainMid: 0xd69652,
      terrainHigh: 0xe3b16d,
      foliage: 0x5c5b32,
      foliageAlt: 0x756a3c,
      rock: 0x6e432b,
      waterDeep: 0x1e2640,
      waterShallow: 0x4b5772,
    },
  },
  {
    id: 'monsoon-twilight',
    name: 'Monsoon Twilight',
    mood: 'Storm-laden indigo sky, warm distant horizon band, reflective wet slate',
    category: 'dramatic',
    isNight: false,
    sunElevationDeg: 11,
    sunAzimuthDeg: 190,
    sunIntensity: 1.9,
    hemiIntensity: 0.9,
    rimColor: 0x67d8ef,
    rimIntensity: 0.78,
    fogDensity: 0.0065,
    exposure: 1.0,
    bloomThreshold: 0.8,
    bloomStrength: 0.35,
    cloudCoverage: 0.86,
    starIntensity: 0.08,
    signatureDetail: 'Storm-blue rain air punctuated by warm dusk rim bounce',
    palette: {
      skyZenith: 0x162238,
      skyHorizon: 0x5c7c94,
      sun: 0xffca8b,
      ambientSky: 0x7398b8,
      ambientGround: 0x1f2b29,
      fog: 0x4c687e,
      terrainLow: 0x33403c,
      terrainMid: 0x2f533f,
      terrainHigh: 0x4b5661,
      foliage: 0x214732,
      foliageAlt: 0x305e41,
      rock: 0x3b444d,
      waterDeep: 0x0d1d2b,
      waterShallow: 0x24495c,
    },
  },
  {
    id: 'neon-rain-tokyo',
    name: 'Neon Rain Tokyo',
    mood: 'Midnight cyber-rain haze, electric cyan sky sheen, magenta rim accents',
    category: 'stylized',
    isNight: true,
    sunElevationDeg: 18,
    sunAzimuthDeg: 215,
    sunIntensity: 1.35,
    hemiIntensity: 0.72,
    rimColor: 0xff3ea5,
    rimIntensity: 1.35,
    fogDensity: 0.0072,
    exposure: 1.12,
    bloomThreshold: 0.68,
    bloomStrength: 0.62,
    cloudCoverage: 0.55,
    starIntensity: 0.35,
    signatureDetail: 'Dual cyan + neon-magenta rim lighting over wet obsidian streets',
    palette: {
      skyZenith: 0x070b1a,
      skyHorizon: 0x1b2448,
      sun: 0x5eead4,
      ambientSky: 0x38bdf8,
      ambientGround: 0x321238,
      fog: 0x131936,
      terrainLow: 0x151b2b,
      terrainMid: 0x1d2538,
      terrainHigh: 0x2b344d,
      foliage: 0x10474a,
      foliageAlt: 0x5a1c5e,
      rock: 0x232a3b,
      waterDeep: 0x070d1f,
      waterShallow: 0x16426e,
    },
  },
  {
    id: 'noir-rain-alley',
    name: 'Noir Rain Street',
    mood: 'Moody midnight slate fog, crisp tungsten key, wet specular highlights',
    category: 'dramatic',
    isNight: true,
    sunElevationDeg: 22,
    sunAzimuthDeg: 160,
    sunIntensity: 1.55,
    hemiIntensity: 0.58,
    rimColor: 0x93c5fd,
    rimIntensity: 1.05,
    fogDensity: 0.008,
    exposure: 1.08,
    bloomThreshold: 0.74,
    bloomStrength: 0.45,
    cloudCoverage: 0.7,
    starIntensity: 0.25,
    signatureDetail: 'Cool moonlight key balanced against warm street-lamp tungsten',
    palette: {
      skyZenith: 0x06090f,
      skyHorizon: 0x1c2533,
      sun: 0xffd29d,
      ambientSky: 0x647a96,
      ambientGround: 0x14171f,
      fog: 0x161d29,
      terrainLow: 0x181d24,
      terrainMid: 0x222933,
      terrainHigh: 0x363e4a,
      foliage: 0x1e2c2b,
      foliageAlt: 0x2b3b38,
      rock: 0x2c323b,
      waterDeep: 0x080c12,
      waterShallow: 0x1d2d3d,
    },
  },
  {
    id: 'arctic-aurora',
    name: 'Arctic Aurora',
    mood: 'Starlit polar night infused with emerald-cyan aurora sky shimmer',
    category: 'sci-fi',
    isNight: true,
    sunElevationDeg: 15,
    sunAzimuthDeg: 120,
    sunIntensity: 1.3,
    hemiIntensity: 0.82,
    rimColor: 0x34d399,
    rimIntensity: 1.15,
    fogDensity: 0.0046,
    exposure: 1.08,
    bloomThreshold: 0.72,
    bloomStrength: 0.52,
    cloudCoverage: 0.22,
    starIntensity: 0.9,
    signatureDetail: 'Emerald aurora curtains bouncing across glacial snowfields',
    palette: {
      skyZenith: 0x041226,
      skyHorizon: 0x175c62,
      sun: 0xa7f3d0,
      ambientSky: 0x4ade80,
      ambientGround: 0x182b47,
      fog: 0x103347,
      terrainLow: 0x3e546b,
      terrainMid: 0x8bb0c9,
      terrainHigh: 0xdbeafe,
      foliage: 0x163d3a,
      foliageAlt: 0x21524a,
      rock: 0x354759,
      waterDeep: 0x051829,
      waterShallow: 0x124e66,
    },
  },
  {
    id: 'emerald-jungle',
    name: 'Emerald Jungle Canopy',
    mood: 'Humid golden sunbeams piercing layered jade tropical foliage',
    category: 'natural',
    isNight: false,
    sunElevationDeg: 44,
    sunAzimuthDeg: 128,
    sunIntensity: 2.65,
    hemiIntensity: 1.18,
    rimColor: 0x86efac,
    rimIntensity: 0.6,
    fogDensity: 0.0058,
    exposure: 1.0,
    bloomThreshold: 0.84,
    bloomStrength: 0.3,
    cloudCoverage: 0.45,
    starIntensity: 0,
    signatureDetail: 'Warm tropical sun shafts and rich jade foliage density',
    palette: {
      skyZenith: 0x22696c,
      skyHorizon: 0xb7dfbe,
      sun: 0xfff0be,
      ambientSky: 0xa7e3bf,
      ambientGround: 0x23381b,
      fog: 0x89ba99,
      terrainLow: 0x4a4228,
      terrainMid: 0x2d612d,
      terrainHigh: 0x4e6645,
      foliage: 0x1b5e28,
      foliageAlt: 0x3c8a36,
      rock: 0x4b5446,
      waterDeep: 0x0f3b32,
      waterShallow: 0x2b7d63,
    },
  },
  {
    id: 'highland-heather',
    name: 'Highland Heather Mist',
    mood: 'Purple-russet moorland hills, peat lochs, soft silver-blue break',
    category: 'natural',
    isNight: false,
    sunElevationDeg: 20,
    sunAzimuthDeg: 148,
    sunIntensity: 2.05,
    hemiIntensity: 1.12,
    rimColor: 0xd8b4fe,
    rimIntensity: 0.55,
    fogDensity: 0.006,
    exposure: 1.0,
    bloomThreshold: 0.87,
    bloomStrength: 0.25,
    cloudCoverage: 0.64,
    starIntensity: 0,
    signatureDetail: 'Rolling heather-tinted ridges sloping down to dark peat lochs',
    palette: {
      skyZenith: 0x445773,
      skyHorizon: 0xc7c6d4,
      sun: 0xf7e7d4,
      ambientSky: 0xc2c8dc,
      ambientGround: 0x3a2d36,
      fog: 0xb4b5c4,
      terrainLow: 0x4c4239,
      terrainMid: 0x5c4759,
      terrainHigh: 0x676d62,
      foliage: 0x4b4a32,
      foliageAlt: 0x6f4b68,
      rock: 0x57575e,
      waterDeep: 0x1c222e,
      waterShallow: 0x3b4859,
    },
  },
  {
    id: 'venetian-canal',
    name: 'Venetian Afternoon',
    mood: 'Warm terracotta glow, Adriatic sky blue, jade canal reflections',
    category: 'stylized',
    isNight: false,
    sunElevationDeg: 25,
    sunAzimuthDeg: 215,
    sunIntensity: 2.75,
    hemiIntensity: 1.05,
    rimColor: 0xfdca8a,
    rimIntensity: 0.65,
    fogDensity: 0.0034,
    exposure: 1.03,
    bloomThreshold: 0.86,
    bloomStrength: 0.28,
    cloudCoverage: 0.3,
    starIntensity: 0,
    signatureDetail: 'Sun-warmed ochre stonework reflected in emerald-jade water',
    palette: {
      skyZenith: 0x265f9e,
      skyHorizon: 0xf0c999,
      sun: 0xffdfab,
      ambientSky: 0xd8e8fa,
      ambientGround: 0x6e4f3a,
      fog: 0xd9c2a3,
      terrainLow: 0xb8966e,
      terrainMid: 0xc2774f,
      terrainHigh: 0xd9b38c,
      foliage: 0x3e6637,
      foliageAlt: 0x5c7a3e,
      rock: 0xb08f73,
      waterDeep: 0x134242,
      waterShallow: 0x2d7d73,
    },
  },
  {
    id: 'santorini-cliff',
    name: 'Santorini Cliff Noon',
    mood: 'Bright whitewashed contrast, deep Aegean cobalt sea, crisp rim light',
    category: 'natural',
    isNight: false,
    sunElevationDeg: 62,
    sunAzimuthDeg: 175,
    sunIntensity: 3.2,
    hemiIntensity: 1.2,
    rimColor: 0xffffff,
    rimIntensity: 0.5,
    fogDensity: 0.002,
    exposure: 0.96,
    bloomThreshold: 0.91,
    bloomStrength: 0.2,
    cloudCoverage: 0.12,
    starIntensity: 0,
    signatureDetail: 'High-albedo chalk cliff faces against deep sapphire sea',
    palette: {
      skyZenith: 0x104a9c,
      skyHorizon: 0x8fd0f8,
      sun: 0xfffaf0,
      ambientSky: 0xd9efff,
      ambientGround: 0x8f8880,
      fog: 0xa4d7f5,
      terrainLow: 0xd8d3cc,
      terrainMid: 0xeeeae3,
      terrainHigh: 0x9a8f85,
      foliage: 0x456b38,
      foliageAlt: 0x628046,
      rock: 0x857b72,
      waterDeep: 0x09316e,
      waterShallow: 0x1b79b8,
    },
  },
  {
    id: 'volcanic-obsidian',
    name: 'Volcanic Obsidian Dusk',
    mood: 'Charcoal basalt terrain, glowing amber-magma horizon, smoky ash haze',
    category: 'dramatic',
    isNight: true,
    sunElevationDeg: 6,
    sunAzimuthDeg: 240,
    sunIntensity: 2.1,
    hemiIntensity: 0.62,
    rimColor: 0xff5a1f,
    rimIntensity: 1.25,
    fogDensity: 0.0068,
    exposure: 1.08,
    bloomThreshold: 0.72,
    bloomStrength: 0.55,
    cloudCoverage: 0.5,
    starIntensity: 0.35,
    signatureDetail: 'Dark obsidian ridges lit from below by ember rim glow',
    palette: {
      skyZenith: 0x120d16,
      skyHorizon: 0x6e281b,
      sun: 0xff7b36,
      ambientSky: 0x6e474b,
      ambientGround: 0x3b1208,
      fog: 0x3b1d19,
      terrainLow: 0x4a1d11,
      terrainMid: 0x201d21,
      terrainHigh: 0x322e36,
      foliage: 0x2f2522,
      foliageAlt: 0x47261c,
      rock: 0x242026,
      waterDeep: 0x140908,
      waterShallow: 0x7a2510,
    },
  },
  {
    id: 'autumn-birch',
    name: 'Autumn Birch Grove',
    mood: 'Crisp late-afternoon gold, russet & amber foliage, cool slate stream',
    category: 'natural',
    isNight: false,
    sunElevationDeg: 18,
    sunAzimuthDeg: 155,
    sunIntensity: 2.6,
    hemiIntensity: 1.0,
    rimColor: 0xfcd34d,
    rimIntensity: 0.65,
    fogDensity: 0.0044,
    exposure: 1.02,
    bloomThreshold: 0.85,
    bloomStrength: 0.3,
    cloudCoverage: 0.35,
    starIntensity: 0,
    signatureDetail: 'Warm ochre leaf canopy with contrasting cool river blue',
    palette: {
      skyZenith: 0x2d5885,
      skyHorizon: 0xeed4a6,
      sun: 0xffe09c,
      ambientSky: 0xc5dcf2,
      ambientGround: 0x5c3c22,
      fog: 0xdcc39e,
      terrainLow: 0x6b5637,
      terrainMid: 0x7c602e,
      terrainHigh: 0x6e6862,
      foliage: 0xc77722,
      foliageAlt: 0xdfb135,
      rock: 0x6b6661,
      waterDeep: 0x1c3d4f,
      waterShallow: 0x40748a,
    },
  },
  {
    id: 'lunar-crater',
    name: 'Lunar Crater Rim',
    mood: 'Stark cosmic void, crisp razor-edge shadows, cool silver regolith dust',
    category: 'sci-fi',
    isNight: true,
    sunElevationDeg: 12,
    sunAzimuthDeg: 95,
    sunIntensity: 3.3,
    hemiIntensity: 0.24,
    rimColor: 0xdbeafe,
    rimIntensity: 0.4,
    fogDensity: 0.0008,
    exposure: 1.04,
    bloomThreshold: 0.86,
    bloomStrength: 0.28,
    cloudCoverage: 0,
    starIntensity: 1.0,
    signatureDetail: 'High-contrast low solar key with zero haze and sharp crater rims',
    palette: {
      skyZenith: 0x020308,
      skyHorizon: 0x090d1a,
      sun: 0xf8fafc,
      ambientSky: 0x475569,
      ambientGround: 0x111827,
      fog: 0x05070f,
      terrainLow: 0x525866,
      terrainMid: 0x78808f,
      terrainHigh: 0xa6aebc,
      foliage: 0x475569,
      foliageAlt: 0x64748b,
      rock: 0x6b7280,
      waterDeep: 0x0b101d,
      waterShallow: 0x1e293b,
    },
  },
  {
    id: 'bioluminescent-cove',
    name: 'Bioluminescent Cove',
    mood: 'Deep cobalt starlit cove, glowing cyan-teal shoreline bloom',
    category: 'sci-fi',
    isNight: true,
    sunElevationDeg: 16,
    sunAzimuthDeg: 200,
    sunIntensity: 1.4,
    hemiIntensity: 0.78,
    rimColor: 0x22d3ee,
    rimIntensity: 1.25,
    fogDensity: 0.005,
    exposure: 1.1,
    bloomThreshold: 0.66,
    bloomStrength: 0.58,
    cloudCoverage: 0.25,
    starIntensity: 0.85,
    signatureDetail: 'Luminous cyan shoreline shimmer beneath deep indigo twilight',
    palette: {
      skyZenith: 0x050b1f,
      skyHorizon: 0x113654,
      sun: 0xa5f3fc,
      ambientSky: 0x38bdf8,
      ambientGround: 0x0c2433,
      fog: 0x0d2840,
      terrainLow: 0x134e5e,
      terrainMid: 0x1c3144,
      terrainHigh: 0x30455c,
      foliage: 0x0d5c63,
      foliageAlt: 0x14b8a6,
      rock: 0x243347,
      waterDeep: 0x041629,
      waterShallow: 0x06b6d4,
    },
  },
];

function clampInt(val: unknown, fallback: number, min = 1, max = 10): number {
  const n = Number(val);
  if (!Number.isFinite(n)) return fallback;
  return Math.max(min, Math.min(max, Math.round(n)));
}

export function normalizeDials(input?: WorldTasteDialsInput): NormalizedWorldDials {
  const realism = clampInt(input?.realism, 7);
  const density = clampInt(input?.density, 6);
  const life = clampInt(input?.life, 6);
  return {
    realism,
    density,
    life,
    terrainSegments: Math.round(48 + realism * 8), // 56..128 (mobile safe)
    grassCount: Math.round(160 + density * 170), // 330..1860 instances
    treeCount: Math.round(14 + density * 14), // 28..154 trees
    rockCount: Math.round(12 + density * 8), // 20..92 rocks
    shadowMapSize: realism >= 7 ? 2048 : 1024,
    pixelRatioCap: realism >= 7 ? 1.85 : 1.35,
    windSpeed: 0.4 + life * 0.22,
    waterSpeed: 0.04 + life * 0.015,
  };
}

export function resolveArtDirection(presetOrId?: ArtDirectionPreset | string | null): ArtDirectionPreset {
  if (presetOrId && typeof presetOrId === 'object' && 'palette' in presetOrId) {
    return presetOrId;
  }
  const needle = String(presetOrId || '').trim().toLowerCase();
  if (!needle) return ART_DIRECTIONS[0];
  const exact = ART_DIRECTIONS.find((p) => p.id === needle || p.name.toLowerCase() === needle);
  if (exact) return exact;
  const fuzzy = ART_DIRECTIONS.find(
    (p) => p.id.includes(needle) || p.name.toLowerCase().includes(needle) || p.mood.toLowerCase().includes(needle)
  );
  return fuzzy || ART_DIRECTIONS[0];
}

export function sunDirectionFromAngles(elevationDeg: number, azimuthDeg: number, out = new THREE.Vector3()): THREE.Vector3 {
  const clampedElev = Math.max(4, Math.min(88, elevationDeg));
  const phi = THREE.MathUtils.degToRad(90 - clampedElev);
  const theta = THREE.MathUtils.degToRad(azimuthDeg);
  return out.setFromSphericalCoords(1, phi, theta).normalize();
}

export function declareWorld(options?: {
  preset?: ArtDirectionPreset | string;
  realism?: number;
  density?: number;
  life?: number;
  seed?: number;
  worldSize?: number;
  waterLevel?: number;
}): WorldDeclaration {
  const preset = resolveArtDirection(options?.preset);
  const dials = normalizeDials(options);
  const seed = Number.isFinite(options?.seed) ? Math.floor(Number(options?.seed)) : 1337;
  const worldSize = Math.max(40, Math.min(2000, Number(options?.worldSize) || 260));
  const waterLevel = Number.isFinite(options?.waterLevel) ? Number(options?.waterLevel) : -1.2;
  return {
    preset,
    dials,
    seed,
    worldSize,
    waterLevel,
    summary: `Art Direction: ${preset.name} (${preset.id}) | REALISM=${dials.realism}, DENSITY=${dials.density}, LIFE=${dials.life} | ${preset.signatureDetail}`,
  };
}

// Seeded deterministic PRNG (Mulberry32) + 2D smooth value FBM noise
function mulberry32(seed: number): () => number {
  let a = seed | 0;
  return () => {
    a = (a + 0x6d2b79f5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

function hash2D(ix: number, iz: number, seed: number): number {
  let h = Math.imul(ix, 374761393) + Math.imul(iz, 668265263) + Math.imul(seed, 1442695041);
  h = (h ^ (h >>> 13)) | 0;
  h = Math.imul(h, 1274126177);
  return ((h ^ (h >>> 16)) >>> 0) / 4294967295;
}

function smoothstep01(t: number): number {
  return t * t * (3 - 2 * t);
}

function valueNoise2D(x: number, z: number, seed: number): number {
  const ix = Math.floor(x);
  const iz = Math.floor(z);
  const fx = smoothstep01(x - ix);
  const fz = smoothstep01(z - iz);
  const a = hash2D(ix, iz, seed);
  const b = hash2D(ix + 1, iz, seed);
  const c = hash2D(ix, iz + 1, seed);
  const d = hash2D(ix + 1, iz + 1, seed);
  return a + (b - a) * fx + (c - a) * fz + (a - b - c + d) * fx * fz;
}

function fbm2D(x: number, z: number, seed: number, octaves = 4): number {
  let sum = 0;
  let amp = 0.5;
  let freq = 1;
  let norm = 0;
  for (let i = 0; i < octaves; i++) {
    sum += (valueNoise2D(x * freq, z * freq, seed + i * 101) * 2 - 1) * amp;
    norm += amp;
    amp *= 0.5;
    freq *= 2.03;
  }
  return norm > 0 ? sum / norm : 0;
}

function createSkyTexture(preset: ArtDirectionPreset): THREE.Texture | null {
  if (typeof document === 'undefined') return null;
  const w = 512;
  const h = 256;
  const canvas = document.createElement('canvas');
  canvas.width = w;
  canvas.height = h;
  const ctx = canvas.getContext('2d');
  if (!ctx) return null;

  const zenith = new THREE.Color(preset.palette.skyZenith);
  const horizon = new THREE.Color(preset.palette.skyHorizon);
  const ground = new THREE.Color(preset.palette.ambientGround).lerp(horizon, 0.35);

  const grad = ctx.createLinearGradient(0, 0, 0, h);
  grad.addColorStop(0.0, `#${zenith.getHexString()}`);
  grad.addColorStop(0.46, `#${horizon.getHexString()}`);
  grad.addColorStop(0.54, `#${horizon.getHexString()}`);
  grad.addColorStop(1.0, `#${ground.getHexString()}`);
  ctx.fillStyle = grad;
  ctx.fillRect(0, 0, w, h);

  // Stars for night / lunar / aurora presets
  if (preset.starIntensity > 0.05) {
    const rng = mulberry32(Math.round(preset.starIntensity * 10000) + preset.sunAzimuthDeg);
    const starCount = Math.round(240 * preset.starIntensity);
    for (let i = 0; i < starCount; i++) {
      const sx = rng() * w;
      const sy = rng() * (h * 0.45);
      const r = 0.5 + rng() * 1.1;
      ctx.fillStyle = `rgba(255,255,255,${(0.35 + rng() * 0.65).toFixed(2)})`;
      ctx.beginPath();
      ctx.arc(sx, sy, r, 0, Math.PI * 2);
      ctx.fill();
    }
  }

  // Stylized soft atmospheric cloud bands
  if (preset.cloudCoverage > 0.05) {
    const rng = mulberry32(preset.sunAzimuthDeg * 17 + 91);
    const bands = Math.round(18 * preset.cloudCoverage);
    for (let i = 0; i < bands; i++) {
      const cx = rng() * w;
      const cy = h * (0.14 + rng() * 0.28);
      const rx = 28 + rng() * 68;
      const ry = 6 + rng() * 14;
      const c = horizon.clone().lerp(new THREE.Color(preset.palette.sun), 0.32);
      const alpha = (0.06 + preset.cloudCoverage * 0.14).toFixed(3);
      const g2 = ctx.createRadialGradient(cx, cy, 1, cx, cy, rx);
      g2.addColorStop(0, `rgba(${Math.round(c.r * 255)},${Math.round(c.g * 255)},${Math.round(c.b * 255)},${alpha})`);
      g2.addColorStop(1, 'rgba(255,255,255,0)');
      ctx.save();
      ctx.translate(cx, cy);
      ctx.scale(1, ry / rx);
      ctx.fillStyle = g2;
      ctx.beginPath();
      ctx.arc(0, 0, rx, 0, Math.PI * 2);
      ctx.fill();
      ctx.restore();
    }
  }

  // Sun disc + corona glow mapped at sun elevation & azimuth
  const u = (((preset.sunAzimuthDeg % 360) + 360) % 360) / 360;
  const v = Math.max(0.06, Math.min(0.49, 0.5 - (preset.sunElevationDeg / 90) * 0.48));
  const sx = u * w;
  const sy = v * h;
  const sunCol = new THREE.Color(preset.palette.sun);
  const glowR = preset.isNight ? 36 : 74;
  const sunGlow = ctx.createRadialGradient(sx, sy, 2, sx, sy, glowR);
  sunGlow.addColorStop(0, `rgba(255,255,255,${preset.isNight ? '0.85' : '0.98'})`);
  sunGlow.addColorStop(0.22, `rgba(${Math.round(sunCol.r * 255)},${Math.round(sunCol.g * 255)},${Math.round(sunCol.b * 255)},0.55)`);
  sunGlow.addColorStop(1, 'rgba(255,255,255,0)');
  ctx.fillStyle = sunGlow;
  ctx.beginPath();
  ctx.arc(sx, sy, glowR, 0, Math.PI * 2);
  ctx.fill();

  const tex = new THREE.CanvasTexture(canvas);
  tex.mapping = THREE.EquirectangularReflectionMapping;
  tex.colorSpace = THREE.SRGBColorSpace;
  tex.needsUpdate = true;
  return tex;
}

export function createSkyDome(
  presetOrId?: ArtDirectionPreset | string,
  options?: { radius?: number }
): { mesh: THREE.Mesh; texture: THREE.Texture | null; dispose: () => void } {
  const preset = resolveArtDirection(presetOrId);
  const radius = Math.max(80, Number(options?.radius) || 900);
  const geo = new THREE.SphereGeometry(radius, 32, 20);
  const texture = createSkyTexture(preset);
  const mat = new THREE.MeshBasicMaterial({
    color: texture ? 0xffffff : preset.palette.skyHorizon,
    map: texture || null,
    side: THREE.BackSide,
    depthWrite: false,
    fog: false,
  });
  const mesh = new THREE.Mesh(geo, mat);
  mesh.name = `WorldTasteSkyDome:${preset.id}`;
  return {
    mesh,
    texture,
    dispose: () => {
      geo.dispose();
      mat.dispose();
      texture?.dispose();
    },
  };
}

export function applyArtDirection(
  scene: THREE.Scene,
  renderer: THREE.WebGLRenderer | null | undefined,
  presetOrId?: ArtDirectionPreset | string,
  dialsInput?: WorldTasteDialsInput & { skyRadius?: number; shadowBounds?: number }
): ArtDirectionHandle {
  const preset = resolveArtDirection(presetOrId);
  const dials = normalizeDials(dialsInput);
  const skyRadius = Math.max(100, Number(dialsInput?.skyRadius) || 900);
  const shadowBounds = Math.max(20, Number(dialsInput?.shadowBounds) || 65);

  if (renderer) {
    renderer.toneMapping = THREE.ACESFilmicToneMapping;
    renderer.toneMappingExposure = preset.exposure;
    renderer.outputColorSpace = THREE.SRGBColorSpace;
    if (typeof window !== 'undefined') {
      renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, dials.pixelRatioCap));
    }
    if (renderer.shadowMap) {
      renderer.shadowMap.enabled = true;
      renderer.shadowMap.type = THREE.PCFSoftShadowMap;
    }
  }

  scene.background = new THREE.Color(preset.palette.skyHorizon);
  scene.fog = new THREE.FogExp2(preset.palette.fog, preset.fogDensity);

  const sky = createSkyDome(preset, { radius: skyRadius });
  scene.add(sky.mesh);

  let pmremTarget: THREE.WebGLRenderTarget | null = null;
  if (renderer && sky.texture && typeof THREE.PMREMGenerator === 'function') {
    try {
      const pmrem = new THREE.PMREMGenerator(renderer);
      pmremTarget = pmrem.fromEquirectangular(sky.texture);
      scene.environment = pmremTarget.texture;
      if ('environmentIntensity' in scene) {
        (scene as THREE.Scene & { environmentIntensity: number }).environmentIntensity = preset.isNight ? 0.65 : 0.9;
      }
      pmrem.dispose();
    } catch {
      // Headless / WebGL fallback: keep direct Hemisphere + Directional lighting
    }
  }

  const sunDirection = sunDirectionFromAngles(preset.sunElevationDeg, preset.sunAzimuthDeg);

  const hemiLight = new THREE.HemisphereLight(
    preset.palette.ambientSky,
    preset.palette.ambientGround,
    preset.hemiIntensity
  );
  hemiLight.name = 'WorldTasteHemiLight';
  scene.add(hemiLight);

  const sunLight = new THREE.DirectionalLight(preset.palette.sun, preset.sunIntensity);
  sunLight.name = 'WorldTasteSunLight';
  sunLight.position.copy(sunDirection).multiplyScalar(120);
  sunLight.castShadow = true;
  sunLight.shadow.mapSize.set(dials.shadowMapSize, dials.shadowMapSize);
  sunLight.shadow.camera.near = 2;
  sunLight.shadow.camera.far = 360;
  sunLight.shadow.camera.left = -shadowBounds;
  sunLight.shadow.camera.right = shadowBounds;
  sunLight.shadow.camera.top = shadowBounds;
  sunLight.shadow.camera.bottom = -shadowBounds;
  sunLight.shadow.bias = -0.0004;
  sunLight.shadow.normalBias = 0.02;
  scene.add(sunLight);

  const rimLight = new THREE.DirectionalLight(preset.rimColor, preset.rimIntensity);
  rimLight.name = 'WorldTasteRimLight';
  rimLight.position.set(-sunDirection.x * 80, Math.max(18, sunDirection.y * 50), -sunDirection.z * 80);
  scene.add(rimLight);

  return {
    preset,
    dials,
    sunDirection,
    sunLight,
    hemiLight,
    rimLight,
    skyDome: sky.mesh,
    dispose: () => {
      scene.remove(sky.mesh, hemiLight, sunLight, rimLight);
      sky.dispose();
      pmremTarget?.dispose();
    },
  };
}

export function createTerrain(options?: TerrainOptions): TerrainResult {
  const preset = resolveArtDirection(options?.preset);
  const size = Math.max(20, Number(options?.size) || 240);
  const segments = Math.max(16, Math.min(180, Math.floor(Number(options?.segments) || 88)));
  const maxHeight = Math.max(1, Number(options?.maxHeight) || 18);
  const seed = Number.isFinite(options?.seed) ? Math.floor(Number(options?.seed)) : 1337;
  const ridgeWeight = Math.max(0, Math.min(1, options?.ridgeWeight ?? 0.35));
  const flatRadius = Math.max(0, Number(options?.flatRadius) || 0);
  const roadHalf = Math.max(0, Number(options?.roadCorridorHalfWidth) || 0);

  const heightAt = (x: number, z: number): number => {
    const scale = 1 / (size * 0.28);
    const nx = x * scale;
    const nz = z * scale;
    const base = fbm2D(nx, nz, seed, 4);
    const detail = fbm2D(nx * 2.8 + 11.4, nz * 2.8 - 7.1, seed + 59, 3) * 0.32;
    const ridge = (1 - Math.abs(fbm2D(nx * 1.4 - 4.2, nz * 1.4 + 9.6, seed + 211, 3))) * 1.25 - 0.5;
    let h = (base * (1 - ridgeWeight) + ridge * ridgeWeight + detail) * maxHeight;

    // Gentle valley bowl + elevated perimeter framing
    const radial = Math.hypot(x, z) / (size * 0.5);
    h += Math.pow(Math.min(1.2, radial), 1.8) * maxHeight * 0.28;

    // Smooth central flat hub for spawn/vehicles/buildings
    if (flatRadius > 0) {
      const dist = Math.hypot(x, z);
      const t = smoothstep01(Math.max(0, Math.min(1, (dist - flatRadius * 0.65) / Math.max(1, flatRadius * 0.85))));
      h *= t;
    }

    // Smooth corridor along Z axis for highway / tracks
    if (roadHalf > 0) {
      const absX = Math.abs(x);
      const t = smoothstep01(Math.max(0, Math.min(1, (absX - roadHalf) / Math.max(2, roadHalf * 0.9))));
      h *= t;
    }
    return h;
  };

  const normalAt = (x: number, z: number, out = new THREE.Vector3()): THREE.Vector3 => {
    const eps = 0.35;
    const hL = heightAt(x - eps, z);
    const hR = heightAt(x + eps, z);
    const hD = heightAt(x, z - eps);
    const hU = heightAt(x, z + eps);
    return out.set(hL - hR, 2 * eps, hD - hU).normalize();
  };

  const slopeAt = (x: number, z: number): number => {
    const n = normalAt(x, z);
    return Math.max(0, Math.min(1, 1 - n.y));
  };

  const geometry = new THREE.PlaneGeometry(size, size, segments, segments);
  geometry.rotateX(-Math.PI / 2);

  const pos = geometry.attributes.position as THREE.BufferAttribute;
  const colors = new Float32Array(pos.count * 3);
  const lowCol = new THREE.Color(preset.palette.terrainLow);
  const midCol = new THREE.Color(preset.palette.terrainMid);
  const highCol = new THREE.Color(preset.palette.terrainHigh);
  const rockCol = new THREE.Color(preset.palette.rock);
  const tmpCol = new THREE.Color();
  const tmpNorm = new THREE.Vector3();

  for (let i = 0; i < pos.count; i++) {
    const x = pos.getX(i);
    const z = pos.getZ(i);
    const y = heightAt(x, z);
    pos.setY(i, y);

    const elevT = Math.max(0, Math.min(1, (y + maxHeight * 0.25) / (maxHeight * 1.15)));
    if (elevT < 0.45) {
      tmpCol.copy(lowCol).lerp(midCol, elevT / 0.45);
    } else {
      tmpCol.copy(midCol).lerp(highCol, (elevT - 0.45) / 0.55);
    }

    const slope = 1 - normalAt(x, z, tmpNorm).y;
    const slopeBlend = Math.max(0, Math.min(0.85, (slope - 0.08) * 3.2));
    if (slopeBlend > 0) tmpCol.lerp(rockCol, slopeBlend);

    colors[i * 3] = tmpCol.r;
    colors[i * 3 + 1] = tmpCol.g;
    colors[i * 3 + 2] = tmpCol.b;
  }

  geometry.setAttribute('color', new THREE.BufferAttribute(colors, 3));
  geometry.computeVertexNormals();

  const material = new THREE.MeshStandardMaterial({
    vertexColors: true,
    roughness: 0.88,
    metalness: 0.04,
  });

  const mesh = new THREE.Mesh(geometry, material);
  mesh.name = 'WorldTasteTerrain';
  mesh.receiveShadow = options?.receiveShadow !== false;
  mesh.castShadow = false;

  return {
    mesh,
    geometry,
    size,
    maxHeight,
    heightAt,
    normalAt,
    slopeAt,
    dispose: () => {
      geometry.dispose();
      material.dispose();
    },
  };
}

function createProceduralWaterNormalMap(): THREE.CanvasTexture | null {
  if (typeof document === 'undefined') return null;
  const size = 256;
  const canvas = document.createElement('canvas');
  canvas.width = size;
  canvas.height = size;
  const ctx = canvas.getContext('2d');
  if (!ctx) return null;

  const img = ctx.createImageData(size, size);
  for (let y = 0; y < size; y++) {
    for (let x = 0; x < size; x++) {
      const u = (x / size) * Math.PI * 2;
      const v = (y / size) * Math.PI * 2;
      const dx = Math.cos(u * 4 + v * 2) * 0.42 + Math.cos(u * 9 - v * 5) * 0.25 + Math.sin(u * 15 + v * 11) * 0.12;
      const dy = Math.sin(u * 3 - v * 5) * 0.42 + Math.sin(u * 7 + v * 8) * 0.25 + Math.cos(u * 13 - v * 9) * 0.12;
      const idx = (y * size + x) * 4;
      img.data[idx] = Math.round((dx * 0.5 + 0.5) * 255);
      img.data[idx + 1] = Math.round((dy * 0.5 + 0.5) * 255);
      img.data[idx + 2] = 235;
      img.data[idx + 3] = 255;
    }
  }
  ctx.putImageData(img, 0, 0);

  const tex = new THREE.CanvasTexture(canvas);
  tex.wrapS = THREE.RepeatWrapping;
  tex.wrapT = THREE.RepeatWrapping;
  tex.needsUpdate = true;
  return tex;
}

export function createWater(options?: WaterOptions): WaterResult {
  const preset = resolveArtDirection(options?.preset);
  const dials = normalizeDials(options?.dials);
  const size = Math.max(20, Number(options?.size) || 240);
  const level = Number.isFinite(options?.level) ? Number(options?.level) : -1.2;
  const repeat = Math.max(1, Number(options?.repeat) || Math.round(size / 22));
  const opacity = Math.max(0.45, Math.min(0.98, Number(options?.opacity) || 0.88));

  const normalMap = createProceduralWaterNormalMap();
  if (normalMap) {
    normalMap.repeat.set(repeat, repeat);
  }

  const deep = new THREE.Color(preset.palette.waterDeep);
  const shallow = new THREE.Color(preset.palette.waterShallow);
  const blend = deep.clone().lerp(shallow, 0.38);

  const geo = new THREE.PlaneGeometry(size, size, 24, 24);
  geo.rotateX(-Math.PI / 2);

  const mat = new THREE.MeshPhysicalMaterial({
    color: blend,
    roughness: 0.11,
    metalness: 0.16,
    clearcoat: 0.92,
    clearcoatRoughness: 0.08,
    normalMap: normalMap || null,
    normalScale: new THREE.Vector2(0.42, 0.42),
    transparent: true,
    opacity,
    envMapIntensity: 1.25,
  });

  const mesh = new THREE.Mesh(geo, mat);
  mesh.name = 'WorldTasteWater';
  mesh.position.y = level;
  mesh.receiveShadow = true;

  return {
    mesh,
    level,
    update: (elapsedSec: number) => {
      if (normalMap) {
        normalMap.offset.x = (elapsedSec * dials.waterSpeed * 0.65) % 1;
        normalMap.offset.y = (elapsedSec * dials.waterSpeed * 0.42) % 1;
      }
      mesh.position.y = level + Math.sin(elapsedSec * 1.1) * 0.035;
    },
    dispose: () => {
      geo.dispose();
      mat.dispose();
      normalMap?.dispose();
    },
  };
}

function createCrossedGrassGeometry(): THREE.BufferGeometry {
  // 2 crossed tapered grass blades merged into one BufferGeometry resting cleanly at y = 0
  const hw = 0.065;
  const h = 0.55;
  const positions = new Float32Array([
    // Blade 1 (XY plane)
    -hw, 0, 0,  hw, 0, 0,  0.01, h, 0.02,
    // Blade 2 (rotated ~70 deg around Y)
    -hw * 0.35, 0, -hw * 0.9,  hw * 0.35, 0, hw * 0.9,  -0.01, h * 0.9, 0.015,
  ]);
  const normals = new Float32Array([
    0, 0.35, 0.94,  0, 0.35, 0.94,  0, 0.5, 0.86,
    0.92, 0.35, -0.15,  0.92, 0.35, -0.15,  0.86, 0.5, -0.15,
  ]);
  const geo = new THREE.BufferGeometry();
  geo.setAttribute('position', new THREE.BufferAttribute(positions, 3));
  geo.setAttribute('normal', new THREE.BufferAttribute(normals, 3));
  return geo;
}

export function createFoliage(
  heightAt: (x: number, z: number) => number,
  options?: FoliageOptions
): FoliageResult {
  const preset = resolveArtDirection(options?.preset);
  const dials = normalizeDials(options?.dials);
  const areaSize = Math.max(30, Number(options?.areaSize) || 200);
  const waterLevel = Number.isFinite(options?.waterLevel) ? Number(options?.waterLevel) : -1.2;
  const clearRadius = Math.max(0, Number(options?.clearRadius) || 0);
  const roadHalf = Math.max(0, Number(options?.roadCorridorHalfWidth) || 0);
  const maxSlope = Math.max(0.08, Math.min(0.8, Number(options?.maxSlope) || 0.36));
  const seed = Number.isFinite(options?.seed) ? Math.floor(Number(options?.seed)) : 4242;

  const rng = mulberry32(seed);
  const group = new THREE.Group();
  group.name = 'WorldTasteFoliage';

  const isExcluded = (x: number, z: number, y: number): boolean => {
    if (y <= waterLevel + 0.35) return true;
    if (clearRadius > 0 && Math.hypot(x, z) < clearRadius) return true;
    if (roadHalf > 0 && Math.abs(x) < roadHalf + 1.2) return true;
    const eps = 0.45;
    const slopeApprox =
      Math.max(
        Math.abs(heightAt(x + eps, z) - heightAt(x - eps, z)),
        Math.abs(heightAt(x, z + eps) - heightAt(x, z - eps))
      ) /
      (2 * eps);
    return slopeApprox > maxSlope;
  };

  // Preallocated scratch objects for zero-GC placement & wind animation
  const dummy = new THREE.Object3D();
  const c1 = new THREE.Color(preset.palette.foliage);
  const c2 = new THREE.Color(preset.palette.foliageAlt);
  const tmpColor = new THREE.Color();

  // 1. Grass InstancedMesh
  const grassGeo = createCrossedGrassGeometry();
  const grassMat = new THREE.MeshStandardMaterial({
    color: 0xffffff,
    roughness: 0.78,
    metalness: 0.02,
    side: THREE.DoubleSide,
  });
  const grassMesh = new THREE.InstancedMesh(grassGeo, grassMat, dials.grassCount);
  grassMesh.name = 'WorldTasteGrassInstances';
  grassMesh.receiveShadow = true;

  const grassBaseTransforms: Array<{ x: number; y: number; z: number; rotY: number; sx: number; sy: number; phase: number }> = [];
  let grassPlaced = 0;
  let attempts = 0;
  while (grassPlaced < dials.grassCount && attempts < dials.grassCount * 5) {
    attempts++;
    const x = (rng() - 0.5) * areaSize * 0.88;
    const z = (rng() - 0.5) * areaSize * 0.88;
    const y = heightAt(x, z);
    if (isExcluded(x, z, y)) continue;
    const rotY = rng() * Math.PI * 2;
    const sx = 0.75 + rng() * 0.75;
    const sy = 0.7 + rng() * 0.95;
    dummy.position.set(x, y - 0.03, z);
    dummy.rotation.set(0, rotY, 0);
    dummy.scale.set(sx, sy, sx);
    dummy.updateMatrix();
    grassMesh.setMatrixAt(grassPlaced, dummy.matrix);
    tmpColor.copy(c1).lerp(c2, rng());
    grassMesh.setColorAt(grassPlaced, tmpColor);
    grassBaseTransforms.push({ x, y: y - 0.03, z, rotY, sx, sy, phase: rng() * Math.PI * 2 });
    grassPlaced++;
  }
  grassMesh.count = grassPlaced;
  grassMesh.instanceMatrix.needsUpdate = true;
  if (grassMesh.instanceColor) grassMesh.instanceColor.needsUpdate = true;
  group.add(grassMesh);

  // 2. Stylized Trees (Trunks + Conical/Rounded Canopy InstancedMeshes)
  const trunkGeo = new THREE.CylinderGeometry(0.14, 0.24, 2.2, 7);
  trunkGeo.translate(0, 1.1, 0);
  const trunkMat = new THREE.MeshStandardMaterial({ color: 0x4b3626, roughness: 0.92, metalness: 0.02 });
  const trunkMesh = new THREE.InstancedMesh(trunkGeo, trunkMat, dials.treeCount);
  trunkMesh.name = 'WorldTasteTreeTrunks';
  trunkMesh.castShadow = true;
  trunkMesh.receiveShadow = true;

  const canopyGeo = new THREE.ConeGeometry(1.35, 3.3, 8);
  canopyGeo.translate(0, 3.1, 0);
  const canopyMat = new THREE.MeshStandardMaterial({ color: 0xffffff, roughness: 0.78, metalness: 0.02 });
  const canopyMesh = new THREE.InstancedMesh(canopyGeo, canopyMat, dials.treeCount);
  canopyMesh.name = 'WorldTasteTreeCanopies';
  canopyMesh.castShadow = true;
  canopyMesh.receiveShadow = true;

  let treePlaced = 0;
  attempts = 0;
  while (treePlaced < dials.treeCount && attempts < dials.treeCount * 6) {
    attempts++;
    const x = (rng() - 0.5) * areaSize * 0.9;
    const z = (rng() - 0.5) * areaSize * 0.9;
    const y = heightAt(x, z);
    if (isExcluded(x, z, y)) continue;
    const s = 0.72 + rng() * 0.85;
    const rotY = rng() * Math.PI * 2;
    dummy.position.set(x, y - 0.08, z);
    dummy.rotation.set(0, rotY, 0);
    dummy.scale.set(s, s * (0.88 + rng() * 0.28), s);
    dummy.updateMatrix();
    trunkMesh.setMatrixAt(treePlaced, dummy.matrix);
    canopyMesh.setMatrixAt(treePlaced, dummy.matrix);
    tmpColor.copy(c1).lerp(c2, 0.15 + rng() * 0.7);
    canopyMesh.setColorAt(treePlaced, tmpColor);
    treePlaced++;
  }
  trunkMesh.count = treePlaced;
  canopyMesh.count = treePlaced;
  trunkMesh.instanceMatrix.needsUpdate = true;
  canopyMesh.instanceMatrix.needsUpdate = true;
  if (canopyMesh.instanceColor) canopyMesh.instanceColor.needsUpdate = true;
  group.add(trunkMesh, canopyMesh);

  // 3. Faceted Rocks InstancedMesh
  const rockGeo = new THREE.DodecahedronGeometry(0.85, 0);
  const rockMat = new THREE.MeshStandardMaterial({
    color: preset.palette.rock,
    roughness: 0.9,
    metalness: 0.06,
  });
  const rockMesh = new THREE.InstancedMesh(rockGeo, rockMat, dials.rockCount);
  rockMesh.name = 'WorldTasteRocks';
  rockMesh.castShadow = true;
  rockMesh.receiveShadow = true;

  let rockPlaced = 0;
  attempts = 0;
  while (rockPlaced < dials.rockCount && attempts < dials.rockCount * 6) {
    attempts++;
    const x = (rng() - 0.5) * areaSize * 0.92;
    const z = (rng() - 0.5) * areaSize * 0.92;
    const y = heightAt(x, z);
    if (clearRadius > 0 && Math.hypot(x, z) < clearRadius) continue;
    if (roadHalf > 0 && Math.abs(x) < roadHalf + 1.4) continue;
    if (y < waterLevel - 0.35) continue;
    const sx = 0.6 + rng() * 1.3;
    const sy = 0.45 + rng() * 0.85;
    const sz = 0.6 + rng() * 1.2;
    dummy.position.set(x, y + sy * 0.22, z);
    dummy.rotation.set(rng() * Math.PI, rng() * Math.PI, rng() * Math.PI);
    dummy.scale.set(sx, sy, sz);
    dummy.updateMatrix();
    rockMesh.setMatrixAt(rockPlaced, dummy.matrix);
    rockPlaced++;
  }
  rockMesh.count = rockPlaced;
  rockMesh.instanceMatrix.needsUpdate = true;
  group.add(rockMesh);

  // Pre-cap animated grass subset for silky 60 FPS mobile sway
  const animatedGrassCap = Math.min(grassPlaced, 450);

  return {
    group,
    grassMesh,
    trunkMesh,
    canopyMesh,
    rockMesh,
    counts: { grass: grassPlaced, trees: treePlaced, rocks: rockPlaced },
    update: (elapsedSec: number) => {
      if (animatedGrassCap <= 0 || dials.windSpeed <= 0) return;
      const spd = dials.windSpeed;
      for (let i = 0; i < animatedGrassCap; i++) {
        const g = grassBaseTransforms[i];
        const sway = Math.sin(elapsedSec * spd + g.phase + g.x * 0.18) * 0.16;
        dummy.position.set(g.x, g.y, g.z);
        dummy.rotation.set(sway, g.rotY, sway * 0.6);
        dummy.scale.set(g.sx, g.sy, g.sx);
        dummy.updateMatrix();
        grassMesh.setMatrixAt(i, dummy.matrix);
      }
      grassMesh.instanceMatrix.needsUpdate = true;
    },
    dispose: () => {
      grassGeo.dispose();
      grassMat.dispose();
      trunkGeo.dispose();
      trunkMat.dispose();
      canopyGeo.dispose();
      canopyMat.dispose();
      rockGeo.dispose();
      rockMat.dispose();
    },
  };
}

export function createCameraDirector(camera: THREE.PerspectiveCamera, options?: CameraDirectorOptions) {
  const heightAt = options?.heightAt;
  const minClearance = Math.max(0.3, Number(options?.minClearance) || 1.2);
  const damping = Math.max(1, Math.min(20, Number(options?.damping) || 6.5));
  const baseFov = Math.max(30, Math.min(95, Number(options?.baseFov) || camera.fov || 58));

  const desiredPos = camera.position.clone();
  const desiredLook = new THREE.Vector3(0, 1, 0);
  const currentLook = new THREE.Vector3(0, 1, 0);

  const applyClearance = (pos: THREE.Vector3) => {
    if (heightAt) {
      const groundY = heightAt(pos.x, pos.z);
      if (Number.isFinite(groundY) && pos.y < groundY + minClearance) {
        pos.y = groundY + minClearance;
      }
    }
  };

  return {
    orbit: (timeSec: number, radius = 24, height = 9, target = new THREE.Vector3(0, 1.5, 0), speed = 0.22) => {
      desiredPos.set(
        target.x + Math.cos(timeSec * speed) * radius,
        target.y + height + Math.sin(timeSec * speed * 0.7) * 1.2,
        target.z + Math.sin(timeSec * speed) * radius
      );
      desiredLook.copy(target);
      applyClearance(desiredPos);
    },
    chase: (targetPos: THREE.Vector3, headingRad = 0, distance = 8.5, height = 3.4, speedRatio = 0) => {
      const sinH = Math.sin(headingRad);
      const cosH = Math.cos(headingRad);
      desiredPos.set(targetPos.x + sinH * distance, targetPos.y + height, targetPos.z + cosH * distance);
      desiredLook.set(targetPos.x - sinH * 10, targetPos.y + 1.1, targetPos.z - cosH * 10);
      applyClearance(desiredPos);
      const targetFov = baseFov + Math.max(0, Math.min(18, speedRatio * 14));
      if (Math.abs(camera.fov - targetFov) > 0.05) {
        camera.fov = THREE.MathUtils.lerp(camera.fov, targetFov, 0.12);
        camera.updateProjectionMatrix();
      }
    },
    setTarget: (pos: THREE.Vector3, lookAt: THREE.Vector3) => {
      desiredPos.copy(pos);
      desiredLook.copy(lookAt);
      applyClearance(desiredPos);
    },
    step: (dt: number) => {
      const safeDt = Math.max(0.001, Math.min(0.05, dt));
      const alpha = 1 - Math.exp(-damping * safeDt);
      camera.position.lerp(desiredPos, alpha);
      applyClearance(camera.position);
      currentLook.lerp(desiredLook, alpha);
      camera.lookAt(currentLook);
    },
  };
}

export function validateSceneHealth(
  scene: THREE.Scene,
  renderer?: THREE.WebGLRenderer | null,
  _camera?: THREE.Camera | null,
  expectedGroundY = 0
): SceneHealthReport {
  const issues: string[] = [];
  let lights = 0;
  let meshes = 0;
  let instancedMeshes = 0;
  let visibleObjects = 0;
  let floatingObjects = 0;

  scene.traverse((obj) => {
    if (obj.visible) visibleObjects++;
    if ((obj as THREE.Light).isLight) lights++;
    if ((obj as THREE.InstancedMesh).isInstancedMesh) {
      instancedMeshes++;
      meshes++;
    } else if ((obj as THREE.Mesh).isMesh) {
      meshes++;
    }
  });

  // Grounding Box3 sanity check on top-level non-environment children (props, vehicles, buildings)
  const box = new THREE.Box3();
  for (const child of scene.children) {
    if (!child.visible) continue;
    if ((child as THREE.Light).isLight || (child as THREE.Camera).isCamera) continue;
    if (
      child.name.startsWith('WorldTasteSkyDome') ||
      child.name === 'WorldTasteTerrain' ||
      child.name === 'WorldTasteWater' ||
      child.name === 'WorldTasteFoliage' ||
      child.name.startsWith('WorldTasteRain') ||
      child.name.startsWith('WorldTasteContactShadow')
    ) {
      continue;
    }
    box.setFromObject(child);
    if (!box.isEmpty()) {
      const minY = box.min.y;
      if (minY > expectedGroundY + 25 || minY < expectedGroundY - 25) {
        floatingObjects++;
      }
    }
  }

  if (lights === 0) issues.push('Scene has 0 lights; PBR meshes will render completely black.');
  if (meshes === 0) issues.push('Scene has 0 meshes to render.');
  if (floatingObjects > 0) issues.push(`${floatingObjects} top-level object(s) deviate strongly from expected ground plane.`);

  const exposure = renderer ? renderer.toneMappingExposure : 1.0;
  if (renderer) {
    if (exposure < 0.15) issues.push(`Exposure (${exposure.toFixed(2)}) is near zero (too dark).`);
    if (exposure > 3.5) issues.push(`Exposure (${exposure.toFixed(2)}) is overblown (> 3.5).`);
  }

  const drawCalls = renderer?.info?.render?.calls ?? 0;
  const triangles = renderer?.info?.render?.triangles ?? 0;
  if (drawCalls > 450) {
    issues.push(`High draw call count (${drawCalls}); batch geometry or use InstancedMesh for 60 FPS.`);
  }

  let score = 100;
  if (lights === 0) score -= 45;
  if (meshes === 0) score -= 45;
  if (!scene.fog) score -= 5;
  if (floatingObjects > 0) score -= Math.min(20, floatingObjects * 8);
  if (drawCalls > 450) score -= 15;
  if (exposure < 0.15 || exposure > 3.5) score -= 20;
  score = Math.max(0, score);

  return {
    ok: issues.length === 0,
    score,
    issues,
    metrics: {
      lights,
      meshes,
      instancedMeshes,
      visibleObjects,
      exposure,
      hasFog: Boolean(scene.fog),
      hasShadows: Boolean(renderer?.shadowMap?.enabled),
      drawCalls,
      triangles,
      floatingObjects,
    },
  };
}


/**
 * Realism presets: thin layer over existing art directions adding rain,
 * wet-surface and contact-grounding parameters. Apply with applyArtDirection
 * for lighting, createRain for streaks, and studio/realism.ts for the HDRI.
 */
export const REALISM_PRESETS: Record<RealismPreset['id'], RealismPreset> = {
  rainyStreet: {
    id: 'rainyStreet',
    name: 'Rainy Street (wet neon)',
    artDirectionId: 'neon-rain-tokyo',
    hdriId: 'shanghai_bund',
    rain: { count: 900, intensity: 0.85, opacity: 0.42, speed: 14, windX: 1.6, windZ: 0.4 },
    wetness: { amount: 0.9, groundRoughness: 0.18, envMapIntensity: 1.35, puddleOpacity: 0.55, clearcoat: 0.85 },
    bloom: { threshold: 0.68, strength: 0.55 },
    contactShadowOpacity: 0.42,
    notes: 'Wet asphalt: low ground roughness + clearcoat so neon/HDRI reflects; blob contact shadows under props/vehicles; rain wraps camera.',
  },
  goldenHour: {
    id: 'goldenHour',
    name: 'Golden Hour (warm IBL)',
    artDirectionId: 'golden-hour-valley',
    hdriId: 'venice_sunset',
    rain: { count: 0, intensity: 0, opacity: 0, speed: 0, windX: 0, windZ: 0 },
    wetness: { amount: 0.08, groundRoughness: 0.82, envMapIntensity: 0.95, puddleOpacity: 0, clearcoat: 0.08 },
    bloom: { threshold: 0.86, strength: 0.32 },
    contactShadowOpacity: 0.34,
    notes: 'Dry warm scene: HDRI IBL + ACES, long raking sun shadows, soft blob contact shadows to ground props.',
  },
};

export function resolveRealismPreset(id?: string | null): RealismPreset {
  const key = String(id || '').trim();
  if (key === 'rainyStreet' || key === 'rainy-street' || key === 'rain') return REALISM_PRESETS.rainyStreet;
  return REALISM_PRESETS.goldenHour;
}

/**
 * Instanced rain streaks wrapping a box around the camera, so a small capped
 * instance count (<=1400, one draw call) reads as endless rain on POCO F6.
 * Add `mesh` to the scene; call update(dt, camera) each frame.
 */
export function createRain(options?: RainOptions): RainResult {
  const count = Math.max(0, Math.min(1400, Math.floor(Number(options?.count) || 700)));
  const areaRadius = Math.max(6, Math.min(60, Number(options?.areaRadius) || 26));
  const height = Math.max(6, Math.min(60, Number(options?.height) || 22));
  const speed = Math.max(2, Math.min(30, Number(options?.speed) || 13));
  const windX = Math.max(-8, Math.min(8, Number(options?.windX) || 0));
  const windZ = Math.max(-8, Math.min(8, Number(options?.windZ) || 0));
  const streakLength = Math.max(0.15, Math.min(1.6, Number(options?.streakLength) || 0.55));
  const rng = mulberry32(Number.isFinite(options?.seed) ? Math.floor(Number(options?.seed)) : 7919);

  // Thin vertical quad; per-instance Y scale varies streak length. Half-res
  // friendly: MeshBasicMaterial, no lighting, no depth write, one draw call.
  const geo = new THREE.PlaneGeometry(0.035, 1);
  const mat = new THREE.MeshBasicMaterial({
    color: options?.color ?? 0xbdd7ee,
    transparent: true,
    opacity: Math.max(0.05, Math.min(0.9, Number(options?.opacity) || 0.38)),
    depthWrite: false,
    side: THREE.DoubleSide,
    fog: true,
  });
  const mesh = new THREE.InstancedMesh(geo, mat, Math.max(1, count));
  mesh.name = 'WorldTasteRain';
  mesh.frustumCulled = false;
  mesh.renderOrder = 5;

  const pos = new Float32Array(count * 3);
  const scaleY = new Float32Array(count);
  const span = areaRadius * 2;
  for (let i = 0; i < count; i++) {
    pos[i * 3] = (rng() - 0.5) * span;
    pos[i * 3 + 1] = rng() * height;
    pos[i * 3 + 2] = (rng() - 0.5) * span;
    scaleY[i] = streakLength * (0.7 + rng() * 0.7);
  }

  const dummy = new THREE.Object3D();
  const tiltZ = Math.atan2(windX, speed) * 0.8;
  let intensity = Math.max(0, Math.min(1, options?.intensity ?? 1));

  const writeMatrices = (cx: number, cy: number, cz: number) => {
    const visible = Math.floor(count * intensity);
    mesh.count = visible;
    for (let i = 0; i < visible; i++) {
      const x = pos[i * 3];
      const z = pos[i * 3 + 2];
      dummy.position.set(cx + x, cy + pos[i * 3 + 1], cz + z);
      // Face the camera around Y so the flat streak never disappears edge-on.
      dummy.rotation.set(0, Math.atan2(cx - (cx + x), cz - (cz + z)), tiltZ);
      dummy.scale.set(1, scaleY[i], 1);
      dummy.updateMatrix();
      mesh.setMatrixAt(i, dummy.matrix);
    }
    mesh.instanceMatrix.needsUpdate = true;
  };
  writeMatrices(0, 0, 0);

  return {
    mesh,
    count,
    setIntensity: (next: number) => {
      intensity = Math.max(0, Math.min(1, Number(next) || 0));
    },
    update: (dtSec: number, camera?: THREE.Camera | null) => {
      if (count === 0 || intensity <= 0) {
        mesh.count = 0;
        return;
      }
      const dt = Math.max(0, Math.min(0.05, Number(dtSec) || 0));
      const cx = camera ? camera.position.x : 0;
      const cz = camera ? camera.position.z : 0;
      const baseY = camera ? Math.max(0, camera.position.y - height * 0.35) : 0;
      for (let i = 0; i < count; i++) {
        let x = pos[i * 3] + windX * dt;
        let y = pos[i * 3 + 1] - speed * dt;
        let z = pos[i * 3 + 2] + windZ * dt;
        if (y < 0) y += height;
        // Wrap horizontally inside the camera-centred box.
        x = ((x + areaRadius) % span + span) % span - areaRadius;
        z = ((z + areaRadius) % span + span) % span - areaRadius;
        pos[i * 3] = x;
        pos[i * 3 + 1] = y;
        pos[i * 3 + 2] = z;
      }
      writeMatrices(cx, baseY, cz);
    },
    dispose: () => {
      geo.dispose();
      mat.dispose();
    },
  };
}

/**
 * Soft blob contact shadow: radial-falloff shader disc that grounds props,
 * characters and vehicles even where shadow maps are coarse/absent.
 * Position it at ground height + ~0.02 under the object; scale x/z for
 * elliptical footprints. Headless-safe (no canvas texture needed).
 */
export function createContactShadow(radius = 1, opacity = 0.35): THREE.Mesh {
  const r = Math.max(0.05, Math.min(50, Number(radius) || 1));
  const geo = new THREE.CircleGeometry(r, 28);
  const mat = new THREE.ShaderMaterial({
    transparent: true,
    depthWrite: false,
    uniforms: { uOpacity: { value: Math.max(0, Math.min(0.95, Number(opacity) || 0.35)) } },
    vertexShader: 'varying vec2 vUv; void main(){ vUv = uv; gl_Position = projectionMatrix * modelViewMatrix * vec4(position, 1.0); }',
    fragmentShader:
      'varying vec2 vUv; uniform float uOpacity; void main(){ float d = length(vUv - 0.5) * 2.0; float a = smoothstep(1.0, 0.15, d); gl_FragColor = vec4(0.0, 0.0, 0.0, a * a * uOpacity); }',
  });
  const mesh = new THREE.Mesh(geo, mat);
  mesh.name = 'WorldTasteContactShadow';
  mesh.rotation.x = -Math.PI / 2;
  mesh.renderOrder = 1;
  mesh.userData.dispose = () => {
    geo.dispose();
    mat.dispose();
  };
  return mesh;
}

export const WorldTaste = {
  ART_DIRECTIONS,
  normalizeDials,
  resolveArtDirection,
  sunDirectionFromAngles,
  declareWorld,
  applyArtDirection,
  createSkyDome,
  createTerrain,
  createWater,
  createFoliage,
  createCameraDirector,
  validateSceneHealth,
  REALISM_PRESETS,
  resolveRealismPreset,
  createRain,
  createContactShadow,
};

export default WorldTaste;
