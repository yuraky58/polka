// 200 000 random edits of the hidden field: the line of a shell that gets only moves, deletions and letters has to end the same.
const fs = require('fs'), f = new Function(fs.readFileSync('assets/keys.js', 'utf8').replace("'use strict';", '') + ';return { keyDiff, klen }')();
let bad = 0; const R = n => Math.floor(Math.random() * n), al = ['a', 'b', ' ', ' ', 'я', '😀', '-'], s = x => x.join('');
for (let t = 0; t < 200000; t++) {
  const v = [...Array(R(8))].map(() => al[R(7)]), c = R(v.length + 1), a = R(v.length + 1), b = a + R(v.length - a + 1), ins = [...Array(R(4))].map(() => al[R(7)]), n = [...v.slice(0, a), ...ins, ...v.slice(b)], m = R(3) ? a + ins.length : R(n.length + 1);
  const d = f.keyDiff(s(v), s(v.slice(0, c)).length, s(n), s(n.slice(0, m)).length), line = v.slice(); let k = c + d.go, ok = k >= 0 && k <= line.length; if (ok) { line.splice(k - d.del, d.del); k -= d.del; ok = k >= 0; } if (ok) { const ad = [...d.add]; line.splice(k, 0, ...ad); k += ad.length + d.back; ok = s(line) === s(n) && k === m; }
  if (!ok && bad++ < 5) console.log('BAD', JSON.stringify([s(v), c, s(n), m, d]));
}
console.log((bad ? 'FAIL' : 'PASS') + ' edits of the field told right, wrong: ' + bad); process.exit(bad ? 1 : 0);
