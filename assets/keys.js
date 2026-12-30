// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
'use strict';
/* ---- typing straight into the terminal ----
   Keyboards of phones do not send keys: they put words into a field and mend them afterwards. So there is a field that nobody sees, and what has changed in it is told to the terminal as moves, deletions and letters.
   Spaces on both sides of the caret let the keyboard delete and move beyond what was typed here. */
const KPAD = ' '.repeat(60), klen = s => [...s].length;
/* From one state of the field to the next: how far to move (right is more than 0), how many to delete before the caret, what to type, how far to move at the end. */
function keyDiff(v, c, n, m) {
  let end = v.length - (n.length - m), to = m; // the text after the caret is as it was: typed or deleted right here
  if (end < 0 || !v.endsWith(n.slice(m))) { let k = 0; while (k < v.length && k < n.length && v[v.length - 1 - k] === n[n.length - 1 - k]) k++; end = v.length - k; to = n.length - k; }
  let p = 0; while (p < end && p < to && v[p] === n[p]) p++; if (p < end && p < to && /[\udc00-\udfff]/.test(v[p]) && p) p--;
  const way = (a, b) => b >= a ? klen(v.slice(a, b)) : -klen(v.slice(b, a));
  return { go: way(c, end), del: klen(v.slice(p, end)), add: n.slice(p, to), back: m === to ? 0 : m < to ? -klen(n.slice(m, to)) : klen(n.slice(to, m)) };
}
const KCODE = { Enter: '\r', Tab: '\t', Escape: '\x1b', ArrowUp: '^A', ArrowDown: '^B', ArrowRight: '^C', ArrowLeft: '^D', Home: '^H', End: '^F', Insert: '\x1b[2~', Delete: '\x1b[3~', PageUp: '\x1b[5~', PageDown: '\x1b[6~', F1: '\x1bOP', F2: '\x1bOQ', F3: '\x1bOR', F4: '\x1bOS', F5: '\x1b[15~', F6: '\x1b[17~', F7: '\x1b[18~', F8: '\x1b[19~', F9: '\x1b[20~', F10: '\x1b[21~', F11: '\x1b[23~', F12: '\x1b[24~' };
/* Ctrl and a letter as terminals have always had it. */
const kCtrl = ch => { const k = ch.toUpperCase().charCodeAt(0); return ch === ' ' ? '\0' : ch === '?' ? '\x7f' : k >= 64 && k < 96 ? String.fromCharCode(k - 64) : ''; };
/* out(text): what goes to the terminal. app(): whether the program there wants the other kind of arrows. */
function keyField(o) {
  const el = h('textarea', { className: 'tfield', wrap: 'off', autocapitalize: 'none', autocomplete: 'off', autocorrect: 'off', spellcheck: false, enterKeyHint: 'enter', 'aria-label': _t('Ввод в терминал') }); let v = '', c = 0, comp = false;
  const code = k => { const s = KCODE[k]; return s[0] === '^' ? (o.app() ? '\x1bO' : '\x1b[') + s[1] : s; }, go = n => code(n < 0 ? 'ArrowLeft' : 'ArrowRight').repeat(Math.min(400, Math.abs(n)));
  const clear = () => { v = KPAD + KPAD; c = KPAD.length; el.value = v; el.setSelectionRange(c, c); };
  const read = () => { const n = el.value, m = el.selectionStart; if (n === v) return; const d = keyDiff(v, c, n, m);
    if (K.ctrl && !d.del && klen(d.add) === 1) { const x = kCtrl(d.add); K.hold(false); clear(); if (x) o.out(x); return; }
    v = n; c = m; o.out(go(d.go) + '\x7f'.repeat(d.del) + d.add.replace(/\r?\n/g, '\r') + go(d.back)); if (d.add.includes('\n') || !comp && (c < 20 || v.length - c < 20 || v.length > 4000)) clear(); };
  el.addEventListener('compositionstart', () => { comp = true; }); el.addEventListener('compositionend', () => { comp = false; read(); if (c < 20 || v.length - c < 20) clear(); }); el.addEventListener('input', read);
  /* A finger along the space bar moves the caret of the field, and so the cursor of the terminal. */
  document.addEventListener('selectionchange', () => { if (document.activeElement !== el || el.value !== v || el.selectionStart !== el.selectionEnd || el.selectionStart === c) return; const m = el.selectionStart, n = m > c ? klen(v.slice(c, m)) : -klen(v.slice(m, c)); c = m; o.out(go(n)); if (!comp && (c < 20 || v.length - c < 20)) clear(); });
  el.addEventListener('keydown', e => { e.stopPropagation(); if (e.isComposing || e.keyCode === 229) return; const alt = e.altKey && !e.getModifierState('AltGraph');
    if (e.ctrlKey && e.shiftKey && e.code === 'KeyC') { e.preventDefault(); return o.copy(); } if (e.metaKey || e.ctrlKey && e.code === 'KeyV' || e.shiftKey && e.key === 'Insert') return; // pasting comes as an event of its own
    let s = ''; if (e.ctrlKey && /^Key[A-Z]$/.test(e.code)) s = kCtrl(e.code[3]); else if (e.ctrlKey && !alt && e.key.length === 1) s = kCtrl(e.key); else if (alt && e.key.length === 1) s = '\x1b' + e.key; else if (e.key === 'Tab' && e.shiftKey) s = '\x1b[Z'; else if (e.ctrlKey && /^Arrow(Left|Right)$/.test(e.key)) s = '\x1b[1;5' + (e.key === 'ArrowLeft' ? 'D' : 'C'); else if (KCODE[e.key]) s = code(e.key);
    if (!s) return; e.preventDefault(); K.key(s); });
  el.addEventListener('paste', e => { e.preventDefault(); e.stopPropagation(); o.paste(e.clipboardData.getData('text/plain')); });
  const K = { el, ctrl: false, clear, code, text: () => v.trim(), hold: on => { K.ctrl = on; o.held(on); },
    /* a key that is not a letter: what was typed before it may no longer be what stands before the cursor */
    key: s => { clear(); if (K.ctrl) K.hold(false); o.out(s); } }; clear(); return K;
}
/* Calls to Android run side by side, letters must not. While one portion is on its way, the next is gathered. */
function keyQueue(send) { let wait = '', busy = false; return async s => { wait += s; if (busy) return; busy = true; try { while (wait) { const x = wait; wait = ''; await send(x); } } catch (e) { wait = ''; } finally { busy = false; } }; }
