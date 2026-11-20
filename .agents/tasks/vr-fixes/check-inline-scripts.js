// Syntax-checks every inline <script> (no src attribute) of the given HTML files.
// Usage: node check-inline-scripts.js file.html [more.html ...]
const fs = require('fs');
const vm = require('vm');

let failed = 0;
for (const file of process.argv.slice(2)) {
  const html = fs.readFileSync(file, 'utf8');
  const re = /<script\b([^>]*)>([\s\S]*?)<\/script>/gi;
  let m, n = 0, bad = 0;
  while ((m = re.exec(html))) {
    if (/\bsrc\s*=/.test(m[1])) continue;
    if (/type\s*=\s*["'](?!text\/javascript|module)/i.test(m[1])) continue; // e.g. JSON / templates
    n++;
    const line = html.slice(0, m.index).split('\n').length;
    try {
      new vm.Script(m[2], { filename: file + ':script@' + line });
    } catch (e) {
      bad++;
      console.error('FAIL ' + file + ' (script starting at line ' + line + '): ' + e.message);
    }
  }
  console.log((bad ? 'FAIL ' : 'OK   ') + file + ' (' + n + ' inline scripts)');
  failed += bad;
}
process.exit(failed ? 1 : 0);
