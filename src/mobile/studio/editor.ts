/**
 * CodeMirror 6 editor for Jarvis Studio (MIT-licensed, free).
 * Line numbers, syntax highlighting, bracket matching, fold, search,
 * undo/redo, wrap + font-size control, and a phone symbol accessory row.
 * CodeMirror is lazy-loaded on first Studio open so app startup stays fast
 * on the POCO F6; a plain textarea shows instantly and is upgraded in place.
 * If the lazy load fails, the textarea remains as the editor.
 */
import type { EditorView as EditorViewType } from '@codemirror/view';
import type { Compartment as CompartmentType, Extension } from '@codemirror/state';

export interface StudioEditor {
  readonly element: HTMLElement;
  getValue(): string;
  setValue(value: string): void;
  setLanguage(language: string): void;
  focus(): void;
  destroy(): void;
}

const SYMBOLS = ['{', '}', '(', ')', '[', ']', ';', ':', '=', '<', '>', '/', '"', "'", '`', '$', '#', '.', ',', '=>', '&&', '||'];

interface CmModules {
  state: typeof import('@codemirror/state');
  view: typeof import('@codemirror/view');
  commands: typeof import('@codemirror/commands');
  language: typeof import('@codemirror/language');
  search: typeof import('@codemirror/search');
  html: typeof import('@codemirror/lang-html');
  css: typeof import('@codemirror/lang-css');
  javascript: typeof import('@codemirror/lang-javascript');
  python: typeof import('@codemirror/lang-python');
  oneDark: typeof import('@codemirror/theme-one-dark');
}

let cmPromise: Promise<CmModules> | null = null;
function loadCodeMirror(): Promise<CmModules> {
  if (!cmPromise) {
    cmPromise = Promise.all([
      import('@codemirror/state'),
      import('@codemirror/view'),
      import('@codemirror/commands'),
      import('@codemirror/language'),
      import('@codemirror/search'),
      import('@codemirror/lang-html'),
      import('@codemirror/lang-css'),
      import('@codemirror/lang-javascript'),
      import('@codemirror/lang-python'),
      import('@codemirror/theme-one-dark'),
    ]).then(([state, view, commands, language, search, html, css, javascript, python, oneDark]) => ({
      state, view, commands, language, search, html, css, javascript, python, oneDark,
    }));
  }
  return cmPromise;
}

export function createStudioEditor(opts: {
  initialValue: string;
  language: string;
  ariaLabel: string;
  onChange?: (value: string) => void;
}): StudioEditor {
  const wrap = document.createElement('div');
  wrap.className = 'studio-editor';

  let currentFont = Number(localStorage.getItem('jarvis.studio.fontSize') || 13.5) || 13.5;
  let wrapping = localStorage.getItem('jarvis.studio.wrap') === '1';
  let currentLanguage = opts.language;
  let destroyed = false;

  let view: EditorViewType | null = null;
  let cm: CmModules | null = null;
  let fontSize: CompartmentType | null = null;
  let langComp: CompartmentType | null = null;
  let wrapComp: CompartmentType | null = null;

  const mount = document.createElement('div');
  mount.className = 'studio-editor-mount';

  const fallback = document.createElement('textarea');
  fallback.className = 'canvas-editor studio-editor-fallback';
  fallback.value = opts.initialValue;
  fallback.setAttribute('spellcheck', 'false');
  fallback.setAttribute('autocapitalize', 'off');
  fallback.setAttribute('autocomplete', 'off');
  fallback.setAttribute('aria-label', opts.ariaLabel);
  fallback.addEventListener('input', () => opts.onChange?.(fallback.value));
  mount.appendChild(fallback);

  const symbolRow = document.createElement('div');
  symbolRow.className = 'studio-symbol-row';
  symbolRow.setAttribute('aria-label', 'Code symbols');
  wrap.append(mount, symbolRow);

  const languageExtension = (language: string): Extension => {
    if (!cm) return [];
    switch ((language || '').toLowerCase()) {
      case 'html': return cm.html.html();
      case 'css': return cm.css.css();
      case 'javascript': case 'js': case 'typescript': case 'ts':
        return cm.javascript.javascript({ typescript: language.toLowerCase().startsWith('t') });
      case 'python': case 'py': return cm.python.python();
      default: return [];
    }
  };

  const insertText = (text: string) => {
    if (view) {
      const sel = view.state.selection.main;
      view.dispatch({
        changes: { from: sel.from, to: sel.to, insert: text },
        selection: { anchor: sel.from + text.length },
        scrollIntoView: true,
      });
      view.focus();
    } else {
      const start = fallback.selectionStart ?? fallback.value.length;
      fallback.setRangeText(text, start, fallback.selectionEnd ?? start, 'end');
      fallback.dispatchEvent(new Event('input', { bubbles: true }));
      fallback.focus();
    }
  };

  const mkBtn = (label: string, title: string, onClick: () => void, cls = '') => {
    const b = document.createElement('button');
    b.type = 'button';
    b.className = `studio-symbol-btn ${cls}`.trim();
    b.textContent = label;
    b.title = title;
    b.setAttribute('aria-label', title);
    b.addEventListener('pointerdown', e => e.preventDefault());
    b.onclick = onClick;
    symbolRow.appendChild(b);
    return b;
  };

  const setFont = (next: number) => {
    currentFont = Math.min(20, Math.max(11, next));
    localStorage.setItem('jarvis.studio.fontSize', String(currentFont));
    if (view && cm && fontSize) {
      view.dispatch({
        effects: fontSize.reconfigure(cm.view.EditorView.theme({ '&': { fontSize: `${currentFont}px` } })),
      });
    }
  };

  mkBtn('⇥', 'Tab', () => insertText('  '), 'wide');
  for (const sym of SYMBOLS) mkBtn(sym, `Insert ${sym}`, () => insertText(sym));
  mkBtn('↩', 'Undo', () => { if (view && cm) cm.commands.undo(view); }, 'wide');
  mkBtn('↪', 'Redo', () => { if (view && cm) cm.commands.redo(view); }, 'wide');
  mkBtn('A−', 'Smaller code font', () => setFont(currentFont - 1), 'wide');
  mkBtn('A+', 'Bigger code font', () => setFont(currentFont + 1), 'wide');
  const wrapBtn = mkBtn('Wrap', 'Toggle line wrap', () => {
    wrapping = !wrapping;
    localStorage.setItem('jarvis.studio.wrap', wrapping ? '1' : '0');
    wrapBtn.classList.toggle('on', wrapping);
    if (view && cm && wrapComp) {
      view.dispatch({ effects: wrapComp.reconfigure(wrapping ? cm.view.EditorView.lineWrapping : []) });
    }
  }, 'wide');
  wrapBtn.classList.toggle('on', wrapping);

  void loadCodeMirror().then(modules => {
    if (destroyed) return;
    cm = modules;
    const { EditorState, Compartment } = cm.state;
    const {
      EditorView, keymap, lineNumbers, highlightActiveLine, highlightActiveLineGutter,
      drawSelection, rectangularSelection,
    } = cm.view;
    fontSize = new Compartment();
    langComp = new Compartment();
    wrapComp = new Compartment();
    const theme = EditorView.theme({
      '&': { height: '100%', fontSize: `${currentFont}px`, backgroundColor: 'transparent' },
      '.cm-scroller': {
        fontFamily: 'ui-monospace,"Roboto Mono",Menlo,Consolas,monospace',
        lineHeight: '1.6', overflow: 'auto', WebkitOverflowScrolling: 'touch',
      },
      '.cm-content': { padding: '12px 0 40vh', caretColor: '#6cb8ff' },
      '.cm-gutters': {
        backgroundColor: 'rgba(255,255,255,.03)', color: '#5b6b82',
        borderRight: '1px solid rgba(255,255,255,.07)', minWidth: '40px',
      },
      '.cm-activeLine': { backgroundColor: 'rgba(108,184,255,.07)' },
      '.cm-activeLineGutter': { backgroundColor: 'rgba(108,184,255,.12)', color: '#a9c8ee' },
      '.cm-selectionBackground, &.cm-focused .cm-selectionBackground': {
        backgroundColor: 'rgba(59,139,255,.34) !important',
      },
      '&.cm-focused': { outline: 'none' },
      '.cm-search': { fontSize: '13px' },
    }, { dark: true });
    const hadFocus = document.activeElement === fallback;
    view = new EditorView({
      parent: mount,
      state: EditorState.create({
        doc: fallback.value,
        extensions: [
          lineNumbers(),
          highlightActiveLineGutter(),
          cm.language.foldGutter(),
          drawSelection(),
          rectangularSelection(),
          cm.commands.history(),
          cm.language.indentOnInput(),
          cm.language.bracketMatching(),
          highlightActiveLine(),
          cm.search.highlightSelectionMatches(),
          cm.language.syntaxHighlighting(cm.language.defaultHighlightStyle, { fallback: true }),
          cm.oneDark.oneDark,
          theme,
          fontSize.of([]),
          langComp.of(languageExtension(currentLanguage)),
          wrapComp.of(wrapping ? EditorView.lineWrapping : []),
          keymap.of([
            ...cm.commands.defaultKeymap,
            ...cm.commands.historyKeymap,
            ...cm.language.foldKeymap,
            ...cm.search.searchKeymap,
            cm.commands.indentWithTab,
          ]),
          EditorView.contentAttributes.of({
            'aria-label': opts.ariaLabel,
            autocapitalize: 'off', autocomplete: 'off', autocorrect: 'off', spellcheck: 'false',
          }),
          EditorView.updateListener.of(update => {
            if (update.docChanged) opts.onChange?.(update.state.doc.toString());
          }),
        ],
      }),
    });
    fallback.remove();
    if (hadFocus) view.focus();
  }).catch(() => {
    /* textarea fallback stays as the editor */
  });

  return {
    element: wrap,
    getValue: () => view ? view.state.doc.toString() : fallback.value,
    setValue: (value: string) => {
      if (view) {
        view.dispatch({ changes: { from: 0, to: view.state.doc.length, insert: value } });
      } else {
        fallback.value = value;
      }
    },
    setLanguage: (language: string) => {
      currentLanguage = language;
      if (view && langComp) {
        view.dispatch({ effects: langComp.reconfigure(languageExtension(language)) });
      }
    },
    focus: () => { if (view) view.focus(); else fallback.focus(); },
    destroy: () => { destroyed = true; view?.destroy(); view = null; },
  };
}
