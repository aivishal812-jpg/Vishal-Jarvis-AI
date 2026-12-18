/** v2.5.0: drawer = previous chats; no duplicate home buttons; My Info local. */
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
const read = (path: string) => readFileSync(path, 'utf8');
const ui = read('src/mobile/main.ts');
const orb = read('src/mobile/LiveOrb.ts');
const sessions = read('app/src/main/java/com/myraa/mobile/ChatSessions.java');
const activity = read('app/src/main/java/com/myraa/mobile/MainActivity.java');

// Drawer junk gone from the drawer; features reachable from Settings > Advanced.
const drawer = ui.slice(ui.indexOf('id="nav-drawer"'), ui.indexOf('</nav>'));
for (const junk of ['Brightness', 'Wi-Fi Vault', 'MCP Tools', 'drawer-model-btn', 'theme-button'])
  assert.ok(!drawer.includes(junk), `drawer must not contain ${junk}`);
for (const id of ['memory-button', 'studio-button', 'wifi-button', 'mcp-button'])
  assert.ok(ui.includes(`id="${id}"`), `${id} stays reachable (Settings > Advanced)`);
assert.ok(drawer.includes('drawer-new-chat') && drawer.includes('Previous chats'));
assert.ok(drawer.includes('drawer-my-info') && drawer.includes('id="settings"'),
  'drawer bottom: My Info left, Settings right');

// Duplicate top-right home buttons removed; Live has no gear.
assert.ok(!ui.includes('chat-toggle-btn'), 'home chat toggle removed');
assert.ok(!orb.includes('live-orb-gear') && !orb.includes('onSettings'), 'Live gear removed');
assert.ok(ui.includes('id="menu-toggle"'), 'drawer trigger stays top-left');

// Chat sessions: migration, mirror, delete, live turns, local-only profile.
assert.match(sessions, /chat_sessions/);
assert.match(sessions, /legacy/, 'existing history migrates into a session');
assert.match(sessions, /deleteChat/);
assert.match(sessions, /appendTurn/);
assert.match(sessions, /profile_info/);
assert.match(activity, /listChats\(\)/);
assert.match(activity, /appendLiveTurn/);
assert.ok(ui.includes('flushLiveTurn'), 'voice turns save into the active chat');
assert.ok(ui.includes('profile-dob') && ui.includes('profile-email'), 'My Info fields present');
console.log('Drawer previous-chats, My Info and duplicate-button removal contracts passed.');
