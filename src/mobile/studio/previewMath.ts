/**
 * Pure preview-stage geometry: device presets + scale-to-fit math.
 * Kept dependency-free so it is unit-testable outside the WebView.
 */

export interface DevicePreset {
  id: string;
  label: string;
  /** CSS-pixel width of the emulated viewport; 0 = use the stage size (device-true). */
  width: number;
  /** CSS-pixel height; 0 = use the stage size. */
  height: number;
}

export const DEVICE_PRESETS: DevicePreset[] = [
  { id: 'device', label: 'This phone', width: 0, height: 0 },
  { id: 'f6', label: 'POCO F6', width: 393, height: 852 },
  { id: 'android', label: 'Android', width: 412, height: 915 },
  { id: 'iphone', label: 'iPhone', width: 390, height: 844 },
  { id: 'tablet', label: 'Tablet', width: 820, height: 1180 },
  { id: 'desktop', label: 'Desktop 1280', width: 1280, height: 800 },
];

export interface StageFit {
  /** iframe CSS width before transform */
  frameWidth: number;
  frameHeight: number;
  /** transform scale applied to the iframe wrapper */
  scale: number;
  /** rendered (visual) size after scaling */
  visualWidth: number;
  visualHeight: number;
}

/**
 * Fit a preset viewport inside the stage.
 * - Device-true preset (0×0): frame = stage, scale = zoom.
 * - Fixed preset: scale down (never up beyond zoom) so the WHOLE page is
 *   visible — desktop is scaled-to-fit, not cropped with horizontal scroll.
 * zoom is a multiplier on top of fit (1 = fit exactly).
 */
export function fitStage(
  stageWidth: number,
  stageHeight: number,
  preset: DevicePreset,
  zoom = 1,
  rotated = false,
): StageFit {
  const sw = Math.max(1, stageWidth);
  const sh = Math.max(1, stageHeight);
  const z = Math.min(3, Math.max(0.25, zoom || 1));
  if (!preset.width || !preset.height) {
    return {
      frameWidth: sw,
      frameHeight: sh,
      scale: z,
      visualWidth: Math.round(sw * z),
      visualHeight: Math.round(sh * z),
    };
  }
  const pw = rotated ? preset.height : preset.width;
  const ph = rotated ? preset.width : preset.height;
  const fit = Math.min(sw / pw, sh / ph, 1);
  const scale = fit * z;
  return {
    frameWidth: pw,
    frameHeight: ph,
    scale,
    visualWidth: Math.round(pw * scale),
    visualHeight: Math.round(ph * scale),
  };
}

export const ZOOM_STEPS = [0.5, 0.75, 1, 1.5, 2] as const;

export function nextZoom(current: number, dir: 1 | -1): number {
  const steps = [...ZOOM_STEPS];
  if (dir > 0) {
    return steps.find(s => s > current + 0.001) ?? steps[steps.length - 1];
  }
  const below = steps.filter(s => s < current - 0.001);
  return below.length ? below[below.length - 1] : steps[0];
}
