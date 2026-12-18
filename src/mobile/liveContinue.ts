/**
 * Continuous-delivery rule: when the user asks Jarvis to tell/read/do
 * something long-form (news, a story, an explanation), Jarvis keeps going
 * until the content is finished or the user interrupts — it never stops
 * after a little and asks "shall I continue?".
 *
 * Pure helpers so the decision is unit-testable without audio hardware.
 */

/** Hard cap on automatic continuation chunks for one user request. */
export const MAX_AUTO_CONTINUES = 8;

const LONG_FORM_INTENT =
  /(খবর|সংবাদ|গল্প|কাহিনি|শোনাও|শুনাও|পড়ে\s*শোনা|পড়ো|বিস্তারিত|বলতে\s*থাকো|চালিয়ে\s*যাও|news|headlines|story|read\s+(it|this|aloud)|tell\s+me\s+(about|more)|explain)/i;

const ASKS_TO_CONTINUE =
  /(আরো\s*(বলব|শোনাব|জানতে\s*চাও)|চালিয়ে\s*যাব|বলতে\s*থাকব|shall\s+i\s+continue|want\s+me\s+to\s+continue|should\s+i\s+go\s+on)/i;

const STOP_WORDS = /(থামো|থাম|বন্ধ\s*করো|চুপ\s*করো|stop|enough|হয়েছে\s*থাম)/i;

export function isStopCommand(text: string): boolean {
  return STOP_WORDS.test(text || '');
}

export function isLongFormIntent(userText: string): boolean {
  return LONG_FORM_INTENT.test(userText || '');
}

/**
 * Decide whether a finished model turn should auto-continue.
 * - Only for long-form requests, or when the model itself stopped to ask
 *   permission to continue (the exact bad habit being removed).
 * - Never after a stop command, never past the cap.
 */
export function shouldAutoContinue(args: {
  userText: string;
  modelText: string;
  continuesSoFar: number;
  interrupted: boolean;
}): boolean {
  if (args.interrupted) return false;
  if (args.continuesSoFar >= MAX_AUTO_CONTINUES) return false;
  if (isStopCommand(args.userText)) return false;
  return isLongFormIntent(args.userText) || ASKS_TO_CONTINUE.test(args.modelText || '');
}

export const CONTINUE_PROMPT =
  '(ব্যবহারকারী থামতে বলেননি। অনুমতি না চেয়ে, "আরো বলব?" না জিজ্ঞাসা করে, আগের কথার ঠিক পর থেকে একই বিষয়ে বিশুদ্ধ স্পষ্ট বাংলায় চালিয়ে যাও। বিষয় শেষ হলে স্বাভাবিকভাবে শেষ করো।)';
