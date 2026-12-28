/**
 * Studio/composer UI strings following the user's selected language.
 * English is the default; Bengali is fully provided for the new surfaces.
 * Other selected languages fall back to English UI labels (the assistant
 * itself still replies in the selected language via the system prompt).
 */

export type UiLang = 'en' | 'bn';

export function uiLang(selected: string | undefined | null): UiLang {
  return (selected || '').toLowerCase().startsWith('bn') ? 'bn' : 'en';
}

const STRINGS = {
  preview: { en: 'Preview', bn: 'প্রিভিউ' },
  code: { en: 'Code', bn: 'কোড' },
  console: { en: 'Console', bn: 'কনসোল' },
  run: { en: 'Run', bn: 'চালাও' },
  revert: { en: 'Revert', bn: 'ফেরত নাও' },
  restart: { en: 'Restart', bn: 'আবার শুরু' },
  running: { en: 'Running', bn: 'চলছে' },
  loading: { en: 'Loading…', bn: 'লোড হচ্ছে…' },
  error: { en: 'Error', bn: 'ত্রুটি' },
  autoFix: { en: 'Auto-Fix', bn: 'অটো-ফিক্স' },
  selfTesting: { en: 'Testing…', bn: 'পরীক্ষা চলছে…' },
  selfFixing: { en: 'Fixing…', bn: 'ঠিক করা হচ্ছে…' },
  selfReady: { en: 'Ready', bn: 'প্রস্তুত' },
  selfTestFailed: { en: 'Self-test failed', bn: 'সেলফ-টেস্ট ব্যর্থ' },
  modifyPlaceholder: {
    en: 'Modify with AI — e.g. add sound, boss level, neon theme…',
    bn: 'AI দিয়ে বদলাও — যেমন সাউন্ড, বস লেভেল, নিয়ন থিম যোগ করো…',
  },
  apply: { en: 'Apply', bn: 'প্রয়োগ করো' },
  copy: { en: 'Copy', bn: 'কপি' },
  share: { en: 'Share', bn: 'শেয়ার' },
  versions: { en: 'Version history', bn: 'ভার্সন ইতিহাস' },
  immersive: { en: 'Immersive', bn: 'ফুলস্ক্রিন' },
  exitImmersive: { en: 'Exit immersive', bn: 'ফুলস্ক্রিন বন্ধ' },
  rotate: { en: 'Rotate', bn: 'ঘোরাও' },
  zoomIn: { en: 'Zoom in', bn: 'বড় করো' },
  zoomOut: { en: 'Zoom out', bn: 'ছোট করো' },
  device: { en: 'Device size', bn: 'ডিভাইসের মাপ' },
  addFile: { en: 'Add file', bn: 'ফাইল যোগ করো' },
  splitFiles: { en: 'Split into files', bn: 'ফাইলে ভাগ করো' },
  unsaved: { en: 'unsaved', bn: 'সেভ হয়নি' },
  lines: { en: 'lines', bn: 'লাইন' },
  clear: { en: 'Clear', bn: 'মুছো' },
  all: { en: 'All', bn: 'সব' },
  noLogs: {
    en: 'No console logs yet. Use console.log() inside your code.',
    bn: 'এখনো কোনো কনসোল লগ নেই। কোডে console.log() ব্যবহার করো।',
  },
  composerPlaceholder: { en: 'Type to Jarvis…', bn: 'Jarvis-কে লেখো…' },
  expandWrite: { en: 'Expand to write', bn: 'বড় করে লেখো' },
  done: { en: 'Done', bn: 'হয়ে গেছে' },
  talk: { en: 'Talk to Jarvis', bn: 'Jarvis-এর সঙ্গে কথা বলো' },
  stopBuild: { en: 'Stop build', bn: 'বিল্ড থামাও' },
  retryBuild: { en: 'Retry build', bn: 'আবার চেষ্টা করো' },
  followLive: { en: 'Follow live', bn: 'লাইভ অনুসরণ' },
} as const;

export type StringKey = keyof typeof STRINGS;

export function t(lang: UiLang, key: StringKey): string {
  return STRINGS[key][lang];
}
