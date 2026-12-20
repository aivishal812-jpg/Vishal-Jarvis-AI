import assert from 'node:assert/strict';
import { parseReal3DRequest, extractReal3DQuery } from '../src/mobile/real3dRouting';

// Bengali / English / Hindi realistic-3D requests must route to the studio.
assert.equal(parseReal3DRequest('Lamborghini Urus-এর 3D model দেখাও'), 'Lamborghini Urus');
assert.equal(parseReal3DRequest('তাজমহল 3D-তে দেখাও'), 'তাজমহল');
assert.equal(parseReal3DRequest('show me a realistic 3D model of iPhone 17 Pro Max'), 'iPhone 17 Pro Max');
assert.equal(parseReal3DRequest('realistic 3D Taj Mahal'), 'Taj Mahal');
assert.equal(parseReal3DRequest('Lamborghini Urus ka 3D model dikhao'), 'Lamborghini Urus');
assert.equal(parseReal3DRequest('एक लाल sports bike का realistic 3D model दिखाओ'), 'एक लाल sports bike');
assert.equal(parseReal3DRequest('আসল 3D model দেখাও Eiffel Tower'), 'Eiffel Tower');
assert.ok(parseReal3DRequest('3D model দেখাও'));

// Coding work must NOT be hijacked.
assert.equal(parseReal3DRequest('একটা 3D game বানাও'), null);
assert.equal(parseReal3DRequest('build a 3D racing game in three.js'), null);
assert.equal(parseReal3DRequest('আমার জন্য একটা website বানাও'), null);
assert.equal(parseReal3DRequest('3D printing কীভাবে কাজ করে?'), null);
assert.equal(parseReal3DRequest('আজকের খবর বলো'), null);
assert.equal(parseReal3DRequest(''), null);

assert.equal(extractReal3DQuery('show me Lamborghini Urus in 3D'), 'Lamborghini Urus');

console.log('real3d-routing tests passed');
