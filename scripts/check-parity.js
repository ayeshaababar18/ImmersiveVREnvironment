#!/usr/bin/env node
'use strict';
/**
 * Parity check for the vr-class-fixes spec (Requirements 8.1 to 8.4 and 9.17).
 * Node only, no dependencies. Run from anywhere:  node scripts/check-parity.js [--strict]
 *
 *   Check 1  Every `// <vr-class-fixes:NAME>` block has byte-identical text in each listed
 *            file. A block is required in all of its listed files as soon as any of them
 *            carries it. A block that no copy carries yet is reported as pending.
 *   Check 2  Every `id="..."` and every `onclick="..."` handler name in the git HEAD
 *            version of a modified HTML file is still present.
 *   Check 3  The three database path templates of Requirement 8.3 still appear in each
 *            file that contained them at HEAD.
 *   Check 4  Each JSON test vector in Teacher-Web-Dashboard/tests/vectors/ is
 *            byte-identical to its copy under app/src/test/resources/vectors/. A vector
 *            that exists in only one place fails; one that exists in neither is pending.
 *
 * `--strict` turns every pending item into a failure (use it once all tasks are done).
 * Exit code: 0 when no check failed, 1 otherwise.
 */

const fs = require('node:fs');
const path = require('node:path');
const { execFileSync } = require('node:child_process');

const ROOT = path.resolve(__dirname, '..');
const { hasBlock, extractBlock } = require(path.join(
  ROOT, 'Teacher-Web-Dashboard', 'tests', 'helpers', 'blocks.js'
));

const WEB = 'Teacher-Web-Dashboard';
const ANDROID = 'Teacher-Student-Android-App/app/src/main';
const ASSETS = `${ANDROID}/assets`;
const JS_VECTORS = `${WEB}/tests/vectors`;
const JAVA_VECTORS = 'Teacher-Student-Android-App/app/src/test/resources/vectors';

const F = {
  dashboard: `${WEB}/dashboard.html`,
  index: `${WEB}/index.html`,
  classroom: `${WEB}/classroom.html`,
  student: `${WEB}/student.html`,
  teacherAssets: `${ASSETS}/teacher_dashboard.html`,
  vrAssets: `${ASSETS}/vr_classroom.html`,
};

/** Block name -> files that must carry identical copies of it. */
const BLOCK_FILES = {
  enrollment: [F.dashboard, F.index, F.teacherAssets],
  'mute-writes': [F.classroom, F.teacherAssets, F.dashboard, F.index],
  roster: [F.classroom, F.teacherAssets, F.dashboard, F.index],
  controller: [F.vrAssets, F.student],
  'mic-lock': [F.vrAssets, F.student],
  'hand-state': [F.vrAssets, F.student],
  'vr-presence': [F.vrAssets, F.student],
  'join-data': [F.vrAssets, F.student],
  'join-code': [F.vrAssets, F.student],
  'teacher-flow': [F.teacherAssets, F.classroom],
};

const VECTOR_FILES = ['enrollment.json', 'mute-writes.json', 'roster.json', 'join-data.json', 'join-code.json'];

/** Requirement 8.3. Variable parts are written as `{}`; see normalizePaths(). */
const PATH_TEMPLATES = [
  'classes/{}/enrolledStudents/{}',
  'enrollments/{}/{}',
  'sessions/{}/participants/{}',
];

const STRICT = process.argv.includes('--strict');

// ---------------------------------------------------------------- helpers

const abs = (rel) => path.join(ROOT, rel);

function git(args) {
  return execFileSync('git', ['-C', ROOT, ...args], {
    encoding: 'utf8',
    maxBuffer: 256 * 1024 * 1024,
    stdio: ['ignore', 'pipe', 'pipe'],
  });
}

/** Text of `rel` at git HEAD, or null when the file did not exist there. */
function headText(rel) {
  try {
    return git(['show', `HEAD:${rel}`]);
  } catch (e) {
    return null;
  }
}

function readWorking(rel) {
  return fs.existsSync(abs(rel)) ? fs.readFileSync(abs(rel), 'utf8') : null;
}

/** Files changed against HEAD (tracked), with a given extension. */
function modifiedFiles(ext) {
  const out = git(['diff', '--name-only', '--no-renames', 'HEAD']);
  return out.split('\n').map((s) => s.trim()).filter((s) => s.endsWith(ext));
}

function firstDifference(a, b) {
  const al = a.split('\n');
  const bl = b.split('\n');
  const n = Math.max(al.length, bl.length);
  for (let i = 0; i < n; i++) {
    if (al[i] !== bl[i]) {
      return { line: i + 1, a: al[i], b: bl[i] };
    }
  }
  return null;
}

const clip = (s) => {
  if (s === undefined) return '(no line)';
  const t = JSON.stringify(s);
  return t.length > 100 ? t.slice(0, 97) + '..."' : t;
};

// ---------------------------------------------------------------- report

const results = []; // { check, status: 'pass'|'fail'|'pending', title, details[] }
function record(check, status, title, details) {
  results.push({ check, status, title, details: details || [] });
}

// ---------------------------------------------------------------- check 1

function check1() {
  for (const [name, files] of Object.entries(BLOCK_FILES)) {
    const title = `block "${name}" identical in ${files.length} files`;
    const problems = [];
    const present = []; // { file, text }
    const absent = [];

    for (const file of files) {
      if (!fs.existsSync(abs(file))) {
        problems.push(`${file}: file does not exist`);
        continue;
      }
      try {
        if (hasBlock(abs(file), name)) present.push({ file, text: extractBlock(abs(file), name) });
        else absent.push(file);
      } catch (e) {
        problems.push(e.message.replace(ROOT + path.sep, ''));
      }
    }

    if (present.length === 0 && problems.length === 0) {
      record(1, STRICT ? 'fail' : 'pending', title, [
        `no copy carries block "${name}" yet`,
        ...(STRICT ? ['--strict: every block must exist'] : []),
      ]);
      continue;
    }

    for (const file of absent) {
      problems.push(`${file}: missing block "${name}" (other copies carry it)`);
    }
    if (present.length > 1) {
      const ref = present[0];
      for (const other of present.slice(1)) {
        if (other.text !== ref.text) {
          const d = firstDifference(ref.text, other.text);
          problems.push(
            `${other.file} differs from ${ref.file} at block line ${d.line}:` +
              `\n        ${ref.file}: ${clip(d.a)}\n        ${other.file}: ${clip(d.b)}`
          );
        }
      }
    }
    record(1, problems.length ? 'fail' : 'pass', title, problems);
  }
}

// ---------------------------------------------------------------- check 2

const NOT_HANDLER_NAMES = new Set(['if', 'for', 'while', 'switch', 'function', 'return', 'catch', 'typeof']);

function collectIds(text) {
  const ids = new Set();
  const re = /(?<![\w-])id\s*=\s*\\?(["'])([^"'\\]+?)\\?\1/g;
  for (const m of text.matchAll(re)) ids.add(m[2]);
  return ids;
}

function collectOnclickNames(text) {
  const names = new Set();
  const re = /(?<![\w-])onclick\s*=\s*\\?(?:"([^"\\]*)"|'([^'\\]*)')/gi;
  for (const m of text.matchAll(re)) {
    const body = m[1] !== undefined ? m[1] : m[2];
    for (const call of body.matchAll(/(?<![\w$.])([A-Za-z_$][\w$]*(?:\.[A-Za-z_$][\w$]*)*)\s*\(/g)) {
      if (!NOT_HANDLER_NAMES.has(call[1])) names.add(call[1]);
    }
  }
  return names;
}

function check2() {
  const files = [...new Set([...Object.values(F), ...modifiedFiles('.html')])].sort();
  for (const rel of files) {
    const title = `ids and onclick names preserved in ${rel}`;
    const base = headText(rel);
    if (base === null) {
      record(2, 'pass', title, ['(new file, nothing to compare)']);
      continue;
    }
    const now = readWorking(rel);
    if (now === null) {
      record(2, 'fail', title, ['file no longer exists']);
      continue;
    }
    const problems = [];
    const nowIds = collectIds(now);
    for (const id of collectIds(base)) {
      if (!nowIds.has(id)) problems.push(`id="${id}" is gone`);
    }
    const nowNames = collectOnclickNames(now);
    for (const n of collectOnclickNames(base)) {
      if (!nowNames.has(n)) problems.push(`onclick handler "${n}" is gone`);
    }
    record(2, problems.length ? 'fail' : 'pass', title, problems);
  }
}

// ---------------------------------------------------------------- check 3

/**
 * Reduce the ways a path is built in source (`${x}` templates and `'a/' + x + '/b'`
 * concatenation, single, double or backtick quotes) to one form with `{}` for each
 * variable part, so the templates in PATH_TEMPLATES can be searched as plain text.
 */
function normalizePaths(text) {
  return text
    .replace(/\$\{[^}]*\}/g, '{}')
    .replace(/["'`]\s*\+\s*[^"'`+]+?\s*\+\s*["'`]/g, '{}') // 'a/' + x + '/b'
    .replace(/["'`]\s*\+\s*[\w$.]+(?:\([^)]*\))?/g, '{}'); // 'a/' + x   (variable ends the string)
}

function check3() {
  const candidates = [
    ...new Set([...Object.values(F), ...modifiedFiles('.html'), ...modifiedFiles('.java')]),
  ].sort();
  for (const tpl of PATH_TEMPLATES) {
    const had = [];
    const problems = [];
    for (const rel of candidates) {
      const base = headText(rel);
      if (base === null || !normalizePaths(base).includes(tpl)) continue;
      had.push(rel);
      const now = readWorking(rel);
      if (now === null) problems.push(`${rel}: file no longer exists`);
      else if (!normalizePaths(now).includes(tpl)) problems.push(`${rel}: no longer contains ${tpl}`);
    }
    if (had.length === 0) problems.push(`no checked file contained ${tpl} at HEAD (checker cannot see it)`);
    record(3, problems.length ? 'fail' : 'pass', `path ${tpl} kept in ${had.length} file(s)`, problems);
  }
}

// ---------------------------------------------------------------- check 4

function check4() {
  for (const name of VECTOR_FILES) {
    const a = `${JS_VECTORS}/${name}`;
    const b = `${JAVA_VECTORS}/${name}`;
    const title = `vector ${name} identical in both places`;
    const hasA = fs.existsSync(abs(a));
    const hasB = fs.existsSync(abs(b));
    if (!hasA && !hasB) {
      record(4, STRICT ? 'fail' : 'pending', title, [
        'neither copy exists yet',
        ...(STRICT ? ['--strict: every vector file must exist'] : []),
      ]);
    } else if (hasA !== hasB) {
      record(4, 'fail', title, [`exists only in ${hasA ? a : b}; missing from ${hasA ? b : a}`]);
    } else if (!fs.readFileSync(abs(a)).equals(fs.readFileSync(abs(b)))) {
      record(4, 'fail', title, [`${a} and ${b} differ`]);
    } else {
      record(4, 'pass', title);
    }
  }
}

// ---------------------------------------------------------------- main

const CHECK_TITLES = {
  1: 'Check 1: block text is identical across copies (8.1, 8.4, 9.17)',
  2: 'Check 2: element ids and onclick names preserved (8.2)',
  3: 'Check 3: database path templates preserved (8.3)',
  4: 'Check 4: test vector copies are identical (8.4)',
};

function main() {
  for (const [n, fn] of [[1, check1], [2, check2], [3, check3], [4, check4]]) {
    try {
      fn();
    } catch (e) {
      record(n, 'fail', `check ${n} could not run`, [e.message]);
    }
  }

  const mark = { pass: 'PASS   ', fail: 'FAIL   ', pending: 'PENDING' };
  for (const n of [1, 2, 3, 4]) {
    console.log(`\n${CHECK_TITLES[n]}`);
    for (const r of results.filter((x) => x.check === n)) {
      console.log(`  ${mark[r.status]} ${r.title}`);
      if (r.status !== 'pass') for (const d of r.details) console.log(`      - ${d}`);
    }
  }

  const count = (s) => results.filter((r) => r.status === s).length;
  const failed = count('fail');
  console.log(
    `\n${count('pass')} passed, ${failed} failed, ${count('pending')} pending` +
      (STRICT ? ' (strict)' : '') + '.'
  );
  if (failed) console.log('Parity check FAILED.');
  else console.log('Parity check OK' + (count('pending') ? ' (pending items are not yet created).' : '.'));
  process.exitCode = failed ? 1 : 0;
}

main();
