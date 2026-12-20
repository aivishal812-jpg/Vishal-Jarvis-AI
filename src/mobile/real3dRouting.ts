/**
 * Realistic-3D intent routing.
 *
 * A request to SEE a real object in 3D ("Lamborghini Urus-এর 3D model দেখাও",
 * "realistic 3D Taj Mahal", "iPhone ka 3D model dikhao") must open the Real 3D
 * studio and search for a real model — it must NEVER fall through to chat /
 * open_canvas, where the model writes a pile of Three.js code instead.
 * Explicit code/game/website requests still go to the coding path.
 */

const THREE_D = /(?:\b3\s?d\b|three[-\s]?d|থ্রিডি|থ্রি\s?ডি|3डी|थ्रीडी)/iu;
const MODEL_WORD = /(?:\bmodel\b|মডেল|मॉडल|modelling|modeling)/iu;
const REAL_WORD = /(?:realistic|photoreal(?:istic)?|real[-\s]?life|আসল|রিয়ালিস্টিক|রিয়াল|वास्तविक|असली|real\b)/iu;
const SHOW_WORD = /(?:দেখাও|দেখতে\s*চাই|দেখা|খোলো|খুলে\s*দাও|show|open|display|view|dikhao|dikha|दिखाओ|दिखा|बनाओ|বানাও|বানিয়ে\s*দাও|banao|make|create|generate|render)/iu;
/** Things that are genuinely coding work, not a real-model lookup. */
const CODE_WORK = /(?:\bgame\b|গেম|website|ওয়েবসাইট|web\s?app|dashboard|\bcode\b|কোড|html|javascript|python|three\.?js|program|অ্যাপ\s*বানাও|app\s*(?:banao|build|make))/iu;

const STRIP_PATTERNS: RegExp[] = [
  /^(?:please\s+)?(?:show\s+me|show|open|display|view|render|generate|create|make|দেখাও|খোলো|বানাও|dikhao|दिखाओ|बनाओ)\s+/iu,
  /^(?:আমাকে|আমায়|একটা|একটি|the|a|an)\s+/iu,
  /\s*(?:এর|র|টা|টি)?\s*(?:realistic|photorealistic|photoreal|real[-\s]?life|আসল|রিয়ালিস্টিক|রিয়াল|real)?\s*(?:3\s?d|three[-\s]?d|থ্রিডি|থ্রি\s?ডি|3डी|थ्रीडी)\s*(?:model|মডেল|मॉडल)?\s*(?:টা|টি)?\s*(?:দেখাও|দেখতে\s*চাই|দেখা|খোলো|খুলে\s*দাও|বানাও|বানিয়ে\s*দাও|dikhao|dikha|दिखाओ|दिखा|बनाओ|banao|show|open|please)?\s*$/iu,
  /\s*(?:in|তে|এ)?\s*-?\s*(?:realistic\s+)?(?:3\s?d|থ্রিডি|3डी)(?:\s*-?\s*(?:তে|এ|in))?\s*(?:model|মডেল|मॉडल)?\s*(?:দেখাও|show|dikhao|दिखाओ)?\s*$/iu,
  /\s*(?:realistic|photorealistic|আসল|রিয়ালিস্টিক)\s*(?:model|মডেল|मॉडल)\s*(?:দেখাও|show|dikhao|दिखाओ)?\s*$/iu,
  /\s*(?:ka|ki|ke|का|की|के)\s*(?:realistic\s+)?(?:3\s?d|3डी)\s*(?:model|मॉडल)?\s*(?:dikhao|dikha|दिखाओ|दिखा|banao|बनाओ)?\s*$/iu,
  /^(?:realistic|photorealistic|photoreal|real[-\s]?life|আসল|রিয়ালিস্টিক|রিয়াল)\s+(?:3\s?d\s+)?(?:model\s+(?:of\s+)?|মডেল\s*)?/iu,
  /^(?:3\s?d|three[-\s]?d|থ্রিডি|3डी)\s+(?:model\s+(?:of\s+)?|মডেল\s*|मॉडल\s*)?/iu,
  /\s+(?:দেখাও|দেখতে\s*চাই|খোলো|বানাও|বানিয়ে\s*দাও|dikhao|दिखाओ|बनाओ|banao|please)\s*$/iu,
];

/** Extract the object to search for, e.g. "Lamborghini Urus". */
export function extractReal3DQuery(input: string): string {
  let q = input.trim().replace(/[.!?।]+$/u, '').trim();
  q = q.replace(/^(?:hey\s+)?(?:jarvis|vj|জার্ভিস)[,\s:]+/iu, '');
  for (let pass = 0; pass < 3; pass++) {
    const before = q;
    for (const pattern of STRIP_PATTERNS) q = q.replace(pattern, ' ').trim();
    q = q.replace(/\s{2,}/g, ' ').replace(/^(?:এর|র|টা|টি|ka|ki|ke|का|की|के|of|the|a|an|একটা|একটি)\s+/iu, '').trim();
    if (q === before) break;
  }
  q = q.replace(/\s+(?:ka|ki|ke|का|की|के|এর|র|in|তে|এ)$/iu, '');
  return q.replace(/[\s\-–—]+$/u, '').slice(0, 80).trim();
}

/**
 * Returns the search query when the message asks to see a real 3D model,
 * otherwise null (normal chat / coding routing continues).
 */
export function parseReal3DRequest(input: string): string | null {
  const text = input.trim();
  if (!text || text.length > 220) return null;
  const has3d = THREE_D.test(text);
  const hasModel = MODEL_WORD.test(text);
  const hasReal = REAL_WORD.test(text);
  const hasShow = SHOW_WORD.test(text);
  // "3D game/website/code বানাও" is coding work — unless it also asks for a
  // real model of a thing ("realistic 3D model of a car game character" is
  // still a model lookup when 'model' + real/show are present).
  if (CODE_WORK.test(text) && !(hasModel && (hasReal || hasShow))) return null;
  const isModelRequest =
    (has3d && (hasModel || hasReal || hasShow)) ||
    (hasModel && hasReal) ||
    (hasReal && hasShow && /(?:3d|model|মডেল|मॉडल)/iu.test(text));
  if (!isModelRequest) return null;
  const query = extractReal3DQuery(text);
  // A bare "3D model দেখাও" with no object still opens the studio search.
  return query || 'Lamborghini Urus';
}
