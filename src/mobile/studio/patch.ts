/**
 * SEARCH/REPLACE patch blocks for targeted, incremental edits to an
 * existing single-file HTML game/app — the alternative to rebuilding the
 * whole document for every small change.
 *
 * Block format (one or more blocks, prose outside blocks is ignored):
 *
 *   <<<<<<< SEARCH
 *   exact existing lines, copied verbatim
 *   =======
 *   replacement lines
 *   >>>>>>> REPLACE
 *
 * Application rules (mirrored in CodePatch.java — keep in sync):
 *  - A block applies only when its SEARCH text matches EXACTLY ONCE:
 *    first as an exact substring, otherwise via a whitespace-tolerant
 *    match (indentation / spacing may differ, tokens may not).
 *  - Zero matches or multiple matches fail that block: guessing which
 *    occurrence the model meant is how games get corrupted.
 *  - ALL-OR-NOTHING: blocks are applied sequentially to a copy; if any
 *    block fails, the ORIGINAL html is returned unchanged with
 *    ok=false and applied=0, so a half-patched game can never ship.
 *    The caller may then fall back to a full rewrite.
 */

export interface PatchBlock {
  search: string;
  replace: string;
}

export interface PatchFailure {
  /** Index of the failing block in the patches array. */
  index: number;
  reason: 'empty-search' | 'not-found' | 'ambiguous';
}

export interface PatchResult {
  ok: boolean;
  /** Patched html when ok; the untouched original when not. */
  html: string;
  /** Blocks applied in the returned html (0 when not ok). */
  applied: number;
  failed: PatchFailure[];
}

const BLOCK_RE =
  /^<{7}[ \t]*SEARCH[ \t]*\r?\n([\s\S]*?)^={7}[ \t]*\r?\n([\s\S]*?)^>{7}[ \t]*REPLACE[ \t]*$/gm;

/** Parse every SEARCH/REPLACE block out of raw model output. */
export function parsePatches(raw: string): PatchBlock[] {
  if (!raw) return [];
  const blocks: PatchBlock[] = [];
  BLOCK_RE.lastIndex = 0;
  let m: RegExpExecArray | null;
  while ((m = BLOCK_RE.exec(raw)) !== null) {
    blocks.push({ search: stripOneNewline(m[1]), replace: stripOneNewline(m[2]) });
  }
  return blocks;
}

function stripOneNewline(s: string): string {
  return s.replace(/\r\n/g, '\n').replace(/\n$/, '');
}

function countOccurrences(haystack: string, needle: string): number {
  let count = 0;
  let from = 0;
  for (;;) {
    const i = haystack.indexOf(needle, from);
    if (i < 0) return count;
    count++;
    from = i + Math.max(1, needle.length);
  }
}

function escapeRegExp(s: string): string {
  return s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

/**
 * Whitespace-tolerant matcher for a SEARCH block: the same tokens in the
 * same order, with any whitespace (or none, where punctuation makes the
 * boundary unambiguous) between them. Word tokens keep a boundary guard
 * so `speed` never matches inside `speedometer`.
 */
function whitespaceTolerantRe(search: string): RegExp | null {
  // Word tokens plus single punctuation tokens, so spacing around
  // operators (`a=b` vs `a = b`) is tolerated too.
  const tokens = search.match(/[\p{L}\p{N}_$]+|[^\s]/gu) ?? [];
  if (tokens.length === 0) return null;
  let pattern = '';
  for (let i = 0; i < tokens.length; i++) {
    if (i > 0) {
      const prevEndsWord = /[\p{L}\p{N}_$]$/u.test(tokens[i - 1]);
      const nextStartsWord = /^[\p{L}\p{N}_$]/u.test(tokens[i]);
      pattern += prevEndsWord && nextStartsWord ? '\\s+' : '\\s*';
    }
    pattern += escapeRegExp(tokens[i]);
  }
  if (/^[\p{L}\p{N}_$]/u.test(tokens[0]!)) pattern = '(?<![\\w$])' + pattern;
  if (/[\p{L}\p{N}_$]$/u.test(tokens[tokens.length - 1]!)) pattern += '(?![\\w$])';
  return new RegExp(pattern, 'g');
}

/**
 * Apply patch blocks to `html`. All-or-nothing: see the file header.
 * Later blocks see the result of earlier blocks.
 */
export function applyPatches(html: string, patches: PatchBlock[]): PatchResult {
  const original = html ?? '';
  if (!patches || patches.length === 0) {
    return { ok: false, html: original, applied: 0, failed: [] };
  }
  let work = original;
  const failed: PatchFailure[] = [];
  for (let i = 0; i < patches.length; i++) {
    const { search, replace } = patches[i];
    if (!search || !search.trim()) {
      failed.push({ index: i, reason: 'empty-search' });
      continue;
    }
    const exact = countOccurrences(work, search);
    if (exact === 1) {
      const at = work.indexOf(search);
      work = work.slice(0, at) + replace + work.slice(at + search.length);
      continue;
    }
    if (exact > 1) {
      failed.push({ index: i, reason: 'ambiguous' });
      continue;
    }
    const re = whitespaceTolerantRe(search);
    const matches = re ? [...work.matchAll(re)] : [];
    if (matches.length === 1) {
      const m = matches[0];
      const at = m.index ?? 0;
      work = work.slice(0, at) + replace + work.slice(at + m[0].length);
    } else {
      failed.push({ index: i, reason: matches.length === 0 ? 'not-found' : 'ambiguous' });
    }
  }
  if (failed.length > 0) {
    return { ok: false, html: original, applied: 0, failed };
  }
  return { ok: true, html: work, applied: patches.length, failed: [] };
}
