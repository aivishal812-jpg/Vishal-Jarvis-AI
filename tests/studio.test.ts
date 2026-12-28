/**
 * Studio rebuild tests: preview fit math, multi-file envelope round-trip,
 * and UI string language selection. Run with `npm test`.
 */
import assert from 'node:assert/strict';
import { DEVICE_PRESETS, fitStage, nextZoom } from '../src/mobile/studio/previewMath';
import {
  parseFiles, serializeFiles, splitHtml, inlineFiles, isMultiFile, validFileName,
} from '../src/mobile/studio/projectFiles';
import { t, uiLang } from '../src/mobile/studio/strings';

const preset = (id: string) => DEVICE_PRESETS.find(p => p.id === id)!;

// Device-true: frame fills the stage at 100%.
{
  const fit = fitStage(393, 700, preset('device'));
  assert.equal(fit.frameWidth, 393);
  assert.equal(fit.frameHeight, 700);
  assert.equal(fit.scale, 1);
}
// Desktop 1280 scaled-to-fit whole page on a phone stage (not cropped).
{
  const fit = fitStage(373, 640, preset('desktop'));
  assert.equal(fit.frameWidth, 1280);
  assert.ok(fit.visualWidth <= 373, `visual width ${fit.visualWidth} fits stage`);
  assert.ok(fit.scale < 0.3);
}
// Zoom multiplies fit; rotate swaps preset axes.
{
  const base = fitStage(373, 640, preset('f6'));
  const zoomed = fitStage(373, 640, preset('f6'), 1.5);
  assert.ok(Math.abs(zoomed.scale - base.scale * 1.5) < 1e-9);
  const rotated = fitStage(800, 373, preset('f6'), 1, true);
  assert.equal(rotated.frameWidth, 852);
  assert.equal(rotated.frameHeight, 393);
}
assert.equal(nextZoom(1, 1), 1.5);
assert.equal(nextZoom(1, -1), 0.75);
assert.equal(nextZoom(2, 1), 2);
assert.equal(nextZoom(0.5, -1), 0.5);

// Multi-file envelope round-trip; plain HTML is not multi-file.
{
  const files = [
    { name: 'index.html', content: '<html><head><link rel="stylesheet" href="style.css"></head><body><script src="script.js"></script></body></html>' },
    { name: 'style.css', content: 'body{color:red}' },
    { name: 'script.js', content: 'console.log(1)' },
  ];
  const stored = serializeFiles(files);
  assert.ok(isMultiFile(stored));
  assert.deepEqual(parseFiles(stored), files);
  const inlined = inlineFiles(stored);
  assert.ok(inlined.includes('body{color:red}'));
  assert.ok(inlined.includes('console.log(1)'));
  assert.ok(!inlined.includes('href="style.css"'));
  assert.equal(inlineFiles('<html>plain</html>'), '<html>plain</html>');
  assert.equal(parseFiles('<html>plain</html>'), null);
}

// Split single-file HTML into files, then inline back without losing code.
{
  const html = '<!doctype html><html><head><style>h1{color:blue}</style></head>'
    + '<body><h1>Hi</h1><script>const x=1;</script>'
    + '<script src="https://cdn.example/three.js"></script></body></html>';
  const files = splitHtml(html);
  assert.deepEqual(files.map(f => f.name), ['index.html', 'style.css', 'script.js']);
  assert.ok(files[0].content.includes('href="style.css"'));
  assert.ok(files[0].content.includes('src="script.js"'));
  assert.ok(files[0].content.includes('cdn.example'), 'external scripts preserved');
  const back = inlineFiles(serializeFiles(files));
  assert.ok(back.includes('h1{color:blue}'));
  assert.ok(back.includes('const x=1;'));
}

// Unreferenced extra files are still inlined (nothing lost).
{
  const stored = serializeFiles([
    { name: 'index.html', content: '<html><head></head><body>hi</body></html>' },
    { name: 'extra.css', content: '.x{color:green}' },
    { name: 'extra.js', content: 'window.extra=1;' },
  ]);
  const inlined = inlineFiles(stored);
  assert.ok(inlined.includes('.x{color:green}'));
  assert.ok(inlined.includes('window.extra=1;'));
}

assert.ok(validFileName('style.css'));
assert.ok(!validFileName('../evil.js'));
assert.ok(!validFileName('a b.js'));

// UI strings follow selected language; Bengali retained, English default.
assert.equal(uiLang('bn-IN'), 'bn');
assert.equal(uiLang('en-IN'), 'en');
assert.equal(uiLang(undefined), 'en');
assert.equal(t('bn', 'preview'), 'প্রিভিউ');
assert.equal(t('en', 'preview'), 'Preview');

console.log('studio.test.ts: all assertions passed');
