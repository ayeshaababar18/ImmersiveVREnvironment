'use strict';
/**
 * Test helpers that run the JavaScript shipped inside the HTML pages, with no
 * refactor into modules.
 *
 *  - extractBlock(file, name)      text between `// <vr-class-fixes:NAME>` and
 *                                  `// </vr-class-fixes:NAME>` (marker lines excluded)
 *  - loadBlocks(files, names)      evaluate those blocks in a node:vm context
 *  - extractFunction(file, name)   brace-matched text of a named page function that
 *                                  lives outside a marker block
 *
 * `file` may be absolute or relative to the repository root, so the paths used in
 * the spec (for example `Teacher-Web-Dashboard/student.html`) work as written.
 */

const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

// tests/helpers -> tests -> Teacher-Web-Dashboard -> repository root
const REPO_ROOT = path.resolve(__dirname, '..', '..', '..');

function resolveFile(file) {
  return path.isAbsolute(file) ? file : path.resolve(REPO_ROOT, file);
}

function readSource(file) {
  return fs.readFileSync(resolveFile(file), 'utf8');
}

function escapeRegExp(s) {
  return s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

/** Locate the marker lines of block `name` in `src`. Returns null when absent. */
function locateBlock(src, name, label) {
  const n = escapeRegExp(name);
  const startRe = new RegExp('^[ \\t]*// <vr-class-fixes:' + n + '>[ \\t]*\\r?$', 'gm');
  const endRe = new RegExp('^[ \\t]*// </vr-class-fixes:' + n + '>[ \\t]*\\r?$', 'gm');
  const starts = [...src.matchAll(startRe)];
  const ends = [...src.matchAll(endRe)];
  if (starts.length === 0 && ends.length === 0) return null;
  if (starts.length !== 1 || ends.length !== 1) {
    throw new Error(
      `${label}: block "${name}" must have exactly one start and one end marker ` +
        `(found ${starts.length} start, ${ends.length} end)`
    );
  }
  const start = starts[0];
  const end = ends[0];
  const bodyStart = start.index + start[0].length + 1; // skip the newline after the marker line
  if (end.index < bodyStart - 1) {
    throw new Error(`${label}: end marker of block "${name}" comes before its start marker`);
  }
  return { bodyStart, bodyEnd: end.index };
}

/** True when `file` carries both markers of block `name`. */
function hasBlock(file, name) {
  return locateBlock(readSource(file), name, file) !== null;
}

/**
 * Text between the markers of block `name`, exactly as in the file (indentation and
 * line endings kept, marker lines excluded). Throws when the block is absent.
 */
function extractBlock(file, name) {
  const src = readSource(file);
  const loc = locateBlock(src, name, file);
  if (!loc) throw new Error(`${file}: block "${name}" not found`);
  return src.slice(loc.bodyStart, Math.max(loc.bodyStart, loc.bodyEnd));
}

/**
 * Evaluate blocks in one fresh node:vm context and return it.
 *
 * @param {string|string[]} files  one HTML file or several; every block in `names` is
 *                                 taken from every file, in order (later copies
 *                                 overwrite earlier ones). Load one file per call to
 *                                 test a single copy.
 * @param {string|string[]} names  block names
 * @param {object} [globals]       extra globals for the context (stubs, fixed clocks)
 * @returns {object} the context. `var` and `function` declarations of the blocks are
 *          properties of it. `ctx.$eval(code)` runs more code inside the context,
 *          which also reaches top-level `let` / `const` / `class` declarations.
 */
function loadBlocks(files, names, globals) {
  const fileList = [].concat(files);
  const nameList = [].concat(names);
  const sandbox = Object.assign({ console }, globals || {});
  const context = vm.createContext(sandbox);
  for (const file of fileList) {
    for (const name of nameList) {
      const code = extractBlock(file, name);
      vm.runInContext(code, context, { filename: `${file}#${name}` });
    }
  }
  Object.defineProperty(sandbox, '$eval', {
    value: (code) => vm.runInContext(String(code), context),
    enumerable: false,
  });
  return sandbox;
}

/**
 * Index just past the `}` that closes the `{` at `openIdx`, skipping strings, template
 * literals, comments and regular-expression literals.
 */
function matchBrace(src, openIdx) {
  let depth = 0;
  let prevSig = '{'; // last significant (non-space, non-comment) character
  let prevWord = '';
  const regexAfterWord = new Set([
    'return', 'typeof', 'case', 'in', 'of', 'delete', 'void', 'throw', 'new', 'else', 'do', 'instanceof',
  ]);
  const templateStack = []; // brace depth at which each `${` was opened

  const readTemplate = (i) => {
    // `i` is just past the opening backtick or a closing `}` of `${...}`.
    for (; i < src.length; i++) {
      const c = src[i];
      if (c === '\\') { i++; continue; }
      if (c === '`') return i + 1;
      if (c === '$' && src[i + 1] === '{') {
        templateStack.push(depth);
        depth++;
        return -(i + 2); // negative: back in code mode inside `${`
      }
    }
    return src.length;
  };

  let i = openIdx;
  while (i < src.length) {
    const c = src[i];
    const next = src[i + 1];

    if (c === '/' && next === '/') {
      const nl = src.indexOf('\n', i);
      i = nl === -1 ? src.length : nl + 1;
      continue;
    }
    if (c === '/' && next === '*') {
      const close = src.indexOf('*/', i + 2);
      i = close === -1 ? src.length : close + 2;
      continue;
    }
    if (c === '"' || c === "'") {
      let j = i + 1;
      while (j < src.length && src[j] !== c) {
        if (src[j] === '\\') j++;
        j++;
      }
      i = j + 1;
      prevSig = c;
      prevWord = '';
      continue;
    }
    if (c === '`') {
      const r = readTemplate(i + 1);
      if (r < 0) { i = -r; prevSig = '{'; prevWord = ''; } else { i = r; prevSig = '`'; prevWord = ''; }
      continue;
    }
    if (c === '/') {
      const regexAllowed = prevSig === '' || '(,=:[!&|?{};+-*%<>~^'.includes(prevSig) || regexAfterWord.has(prevWord);
      if (regexAllowed) {
        let j = i + 1;
        let inClass = false;
        while (j < src.length) {
          const d = src[j];
          if (d === '\\') { j += 2; continue; }
          if (d === '\n') break;
          if (d === '[') inClass = true;
          else if (d === ']') inClass = false;
          else if (d === '/' && !inClass) break;
          j++;
        }
        i = j + 1;
        while (/[a-z]/i.test(src[i] || '')) i++; // flags
        prevSig = '/';
        prevWord = '';
        continue;
      }
    }
    if (c === '{') {
      depth++;
    } else if (c === '}') {
      depth--;
      if (templateStack.length && templateStack[templateStack.length - 1] === depth) {
        templateStack.pop();
        const r = readTemplate(i + 1);
        if (r < 0) { i = -r; prevSig = '{'; } else { i = r; prevSig = '`'; }
        prevWord = '';
        continue;
      }
      if (depth === 0) return i + 1;
    }

    if (/[A-Za-z0-9_$]/.test(c)) {
      let j = i;
      while (j < src.length && /[A-Za-z0-9_$]/.test(src[j])) j++;
      prevWord = src.slice(i, j);
      prevSig = src[j - 1];
      i = j;
      continue;
    }
    if (!/\s/.test(c)) {
      prevSig = c;
      prevWord = '';
    }
    i++;
  }
  throw new Error('unbalanced braces');
}

/**
 * Brace-matched source text of the function declaration `name`, from the `function`
 * keyword (or `async`) through its closing brace. Also finds
 * `name = function (...) {...}` and `name = (...) => {...}` forms. Throws when the
 * function is absent or declared more than once.
 */
function extractFunction(file, name) {
  const src = readSource(file);
  const n = escapeRegExp(name);
  const declRe = new RegExp('(?<![\\w$.])(?:async\\s+)?function\\s*\\*?\\s*' + n + '\\s*\\(', 'g');
  const exprRe = new RegExp(
    '(?<![\\w$.])(?:(?:const|let|var)\\s+)?' + n + '\\s*=\\s*(?:async\\s+)?(?:function\\s*\\*?\\s*[\\w$]*\\s*\\(|\\([^)]*\\)\\s*=>|[\\w$]+\\s*=>)',
    'g'
  );
  const hits = [...src.matchAll(declRe), ...src.matchAll(exprRe)];
  if (hits.length === 0) throw new Error(`${file}: function "${name}" not found`);
  if (hits.length > 1) throw new Error(`${file}: function "${name}" is declared ${hits.length} times`);

  const hit = hits[0];
  const startIdx = hit.index;
  // Skip the parameter list (default values may hold braces), then find the body brace.
  let i = src.indexOf('(', startIdx);
  if (/=>$/.test(hit[0])) i = startIdx + hit[0].length; // arrow: body starts after `=>`
  else {
    let depth = 0;
    for (; i < src.length; i++) {
      if (src[i] === '(') depth++;
      else if (src[i] === ')' && --depth === 0) { i++; break; }
    }
  }
  while (i < src.length && /\s/.test(src[i])) i++;
  if (src[i] !== '{') {
    // Expression-bodied arrow function: take up to the end of the statement.
    const semi = src.indexOf(';', i);
    const nl = src.indexOf('\n', i);
    const stop = semi !== -1 && (nl === -1 || semi < nl) ? semi + 1 : nl === -1 ? src.length : nl;
    return src.slice(startIdx, stop).trimEnd();
  }
  return src.slice(startIdx, matchBrace(src, i));
}

module.exports = { REPO_ROOT, resolveFile, hasBlock, extractBlock, loadBlocks, extractFunction };
