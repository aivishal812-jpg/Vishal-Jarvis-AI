/**
 * Multi-file project model for Jarvis Studio.
 *
 * A project is stored (ProjectVault) as ONE content string for backward
 * compatibility. Multi-file projects embed their files in that string as a
 * JSON envelope; single-file HTML stays a plain HTML string, so every
 * existing saved project, export, and native staging path keeps working.
 * Preview/export always inline CSS/JS back into one self-contained HTML doc.
 */

export interface ProjectFile {
  name: string;
  content: string;
}

const ENVELOPE_KEY = '__jarvisFilesV1';

export function isMultiFile(content: string): boolean {
  return parseFiles(content) !== null;
}

export function parseFiles(content: string): ProjectFile[] | null {
  const trimmed = (content || '').trim();
  if (!trimmed.startsWith('{')) return null;
  try {
    const parsed = JSON.parse(trimmed) as Record<string, unknown>;
    const files = parsed[ENVELOPE_KEY];
    if (!Array.isArray(files) || !files.length) return null;
    const out: ProjectFile[] = [];
    for (const f of files) {
      if (!f || typeof f !== 'object') return null;
      const rec = f as Record<string, unknown>;
      if (typeof rec.name !== 'string' || typeof rec.content !== 'string') return null;
      out.push({ name: rec.name, content: rec.content });
    }
    return out;
  } catch {
    return null;
  }
}

export function serializeFiles(files: ProjectFile[]): string {
  return JSON.stringify({ [ENVELOPE_KEY]: files });
}

/** Split a single-file HTML doc into index.html + style.css + script.js. */
export function splitHtml(html: string): ProjectFile[] {
  const styles: string[] = [];
  const scripts: string[] = [];
  let doc = html || '';
  doc = doc.replace(/<style\b[^>]*>([\s\S]*?)<\/style>/gi, (_m, css: string) => {
    if (css.trim()) styles.push(css.trim());
    return '<link rel="stylesheet" href="style.css">';
  });
  doc = doc.replace(/<script\b(?![^>]*\bsrc\s*=)[^>]*>([\s\S]*?)<\/script>/gi, (_m, js: string) => {
    if (js.trim()) scripts.push(js.trim());
    return '<script src="script.js"></script>';
  });
  // Collapse duplicate link/script placeholders created by multiple blocks.
  doc = dedupeTag(doc, /<link rel="stylesheet" href="style\.css">/g);
  doc = dedupeTag(doc, /<script src="script\.js"><\/script>/g);
  const files: ProjectFile[] = [{ name: 'index.html', content: doc.trim() }];
  if (styles.length) files.push({ name: 'style.css', content: styles.join('\n\n') });
  if (scripts.length) files.push({ name: 'script.js', content: scripts.join('\n\n') });
  return files;
}

function dedupeTag(doc: string, re: RegExp): string {
  let seen = false;
  return doc.replace(re, m => {
    if (seen) return '';
    seen = true;
    return m;
  });
}

/**
 * Inline a multi-file project into one self-contained HTML document for
 * preview staging and .html export. Plain HTML passes through unchanged.
 */
export function inlineFiles(content: string): string {
  const files = parseFiles(content);
  if (!files) return content;
  const byName = new Map(files.map(f => [f.name.toLowerCase(), f.content]));
  let doc = byName.get('index.html') ?? files[0]?.content ?? '';
  doc = doc.replace(/<link\b[^>]*href\s*=\s*["']([^"']+\.css)["'][^>]*>/gi, (m, href: string) => {
    const css = byName.get(baseName(href));
    return css !== undefined ? `<style>\n${css}\n</style>` : m;
  });
  doc = doc.replace(/<script\b[^>]*src\s*=\s*["']([^"']+\.js)["'][^>]*>\s*<\/script>/gi, (m, src: string) => {
    const js = byName.get(baseName(src));
    return js !== undefined ? `<script>\n${js}\n</script>` : m;
  });
  // Files not referenced from index.html are still included so nothing is lost.
  const referenced = new Set<string>(['index.html']);
  for (const f of files) {
    if (doc.includes(f.name)) referenced.add(f.name.toLowerCase());
  }
  for (const f of files) {
    const key = f.name.toLowerCase();
    if (referenced.has(key)) continue;
    if (key.endsWith('.css')) doc = injectBefore(doc, '</head>', `<style>\n${f.content}\n</style>`);
    else if (key.endsWith('.js')) doc = injectBefore(doc, '</body>', `<script>\n${f.content}\n</script>`);
  }
  return doc;
}

function baseName(path: string): string {
  return path.split('/').pop()!.toLowerCase();
}

function injectBefore(doc: string, marker: string, snippet: string): string {
  const idx = doc.toLowerCase().lastIndexOf(marker);
  if (idx < 0) return `${doc}\n${snippet}`;
  return doc.slice(0, idx) + snippet + '\n' + doc.slice(idx);
}

export function fileLanguage(name: string): string {
  const ext = name.split('.').pop()?.toLowerCase() || '';
  if (ext === 'html' || ext === 'htm') return 'html';
  if (ext === 'css') return 'css';
  if (ext === 'js' || ext === 'mjs') return 'javascript';
  if (ext === 'ts') return 'typescript';
  if (ext === 'py') return 'python';
  if (ext === 'json') return 'json';
  if (ext === 'md') return 'markdown';
  return ext || 'text';
}

export function validFileName(name: string): boolean {
  return /^[A-Za-z0-9][A-Za-z0-9._-]{0,60}$/.test(name.trim());
}
