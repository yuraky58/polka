// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
'use strict';
/* What takes the space: a ring and a list under it that say the same. The inner ring is this folder, the outer one is the folder that is open in the list. The colours and the shape of the ring belong to the theme (skins.css, --s1 and further). */
const SZ = { for: '', m: new Map(), l: new Map() };
const SLIM = 7, LEAST = .02; /* that many parts at most; what is smaller than two hundredths goes together */
const szShare = (v, of) => { const p = of > 0 ? v / of * 100 : 0; return p <= 0 ? '0 %' : p < 1 ? '< 1 %' : Math.round(p) + ' %'; };
/* The parts of a ring: { v, f }, the largest first, the small ones as one without f. A lone small one keeps its name. */
function szParts(l, size) { const k = l.filter(f => size(f) > 0).sort((a, b) => size(b) - size(a)), sum = k.reduce((a, f) => a + size(f), 0); let n = k.findIndex((f, i) => i >= SLIM - 1 || size(f) < sum * LEAST); if (n < 0 || k.length - n < 2) n = k.length; const out = k.slice(0, n).map(f => ({ v: size(f), f })); if (n < k.length) out.push({ v: k.slice(n).reduce((a, f) => a + size(f), 0), f: null }); return { k, sum, out }; }
/* Turns of the circle for the parts. None is thinner than a finger can tell apart; the large ones pay for it. */
function szTurns(out, from, to, least) { const all = to - from, sum = out.reduce((a, q) => a + q.v, 0), min = Math.min(least, all / out.length / 1.5), low = out.map(q => q.v / sum * all < min), rest = out.reduce((a, q, i) => a + (low[i] ? 0 : q.v), 0), room = all - min * low.filter(Boolean).length; let at = from; return out.map((q, i) => { const w = low[i] ? min : q.v / rest * room; at += w; return [at - w, at]; }); }
const szArc = (r, a, b) => { const p = t => (100 + r * Math.sin(t * 2 * Math.PI)).toFixed(2) + ' ' + (100 - r * Math.cos(t * 2 * Math.PI)).toFixed(2); if (b - a > .9999) return 'M' + p(a) + 'A' + r + ' ' + r + ' 0 1 1 ' + p(a + .5) + 'A' + r + ' ' + r + ' 0 1 1 ' + p(a); return 'M' + p(a) + 'A' + r + ' ' + r + ' 0 ' + (b - a > .5 ? 1 : 0) + ' 1 ' + p(b); };
const szCol = (q, i) => q && q.f ? 'var(--s' + (i % 6 + 1) + ')' : 'var(--s0)', szFade = i => Math.max(.34, 1 - i * .17);

/* path: the folder of the ring, open: the one in it that is open from the start. */
function spacePage(path, open) {
  path = path || ''; if (SZ.for !== S.cur) { SZ.for = S.cur; SZ.m.clear(); SZ.l.clear(); }
  let sel = open || null, runs = 0, turn = 0; const todo = []; let busy_ = 0, stop_ = false;
  const size = f => f.dir ? SZ.m.get(f.path) : f.size, read = async p => { if (!SZ.l.has(p)) SZ.l.set(p, (await listDir(p)).filter(f => f.name !== '#snapshot')); return SZ.l.get(p); };
  return pageOver(path ? base(path) : _t('Куда делось место'), async () => { if (runs++) { const in_ = k => !path || k.startsWith(path + '/'); for (const k of [...SZ.m.keys()]) if (in_(k)) SZ.m.delete(k); for (const k of [...SZ.l.keys()]) if (k === path || in_(k)) SZ.l.delete(k); } return read(path); }, (l, p) => {
    const my = ++turn, live_ = () => layers.includes(p) && my === turn, lead = h('p', { className: 'lead', role: 'status' }), pie = h('div', { className: 'spie' }), host = h('div', { className: 'slist' }), bad = new Map(); todo.length = 0; stop_ = false; let shown = '';
    const kids = () => sel && SZ.l.get(sel), left = () => todo.length + busy_;
    const count = async () => { while (todo.length && !stop_ && live_()) { const f = todo.shift(); if (SZ.m.has(f.path)) continue; busy_++; try { const v = await dirSize(f.path, live_); SZ.m.set(f.path, v); } catch (e) { if (e && NETERR.includes(e)) { if (!stop_ && live_()) toast(err(e)); stop_ = true; } else if (e) SZ.m.set(f.path, 0); } busy_--; if (live_()) show(); } };
    /* What has just been opened comes first. */
    const want = l => { const n = l.filter(f => f.dir && !SZ.m.has(f.path) && !todo.some(x => x.path === f.path)); todo.unshift(...n); if (stop_) return; for (let i = Math.min(3 - busy_, n.length); i > 0; i--) void count(); };
    const pick = async (f, near) => { if (!f) return; if (!f.dir) return file(f); sel = sel === f.path ? null : f.path; show(); if (near && sel) { const r = [...host.children].find(e => e.key === sel); if (r) r.scrollIntoView({ block: 'nearest', behavior: 'smooth' }); } if (!sel || kids()) { if (sel) want(kids()); return show(); } try { const n = await read(sel = f.path); if (live_()) want(n); } catch (e) { bad.set(f.path, err(e)); } if (live_()) show(); };
    const file = f => acts(f.name, bytes(f.size) + ', ' + when(f.mtime), [['folder', _t('Показать в папке'), '', () => at(dirOf(f.path))], ['open', _t('Открыть'), '', () => openAny(f, [f])], ['trash', _t('Удалить'), '', async () => { await doDelete([f]); SZ.m.clear(); SZ.l.clear(); p.reload(true); }, 'bad']]), at = d => { if (closeAll()) { S.tab = 'files'; go(d); } };
    function ring_(a, b) {
      const t = szTurns(a.out, 0, 1, .022), on = a.out.findIndex(q => q.f && q.f.path === sel), one = a.out.length === 1, seg = [], hit = [], cut = (x, y, k) => k ? [x + .003, y - .003] : [x, y]; const arc = (cls, r, x, y, style) => sv('path', { class: cls, d: szArc(r, x, y), style }), tap = (r, w, x, y, fn) => { const e = arc('hit', r, x, y, 'stroke-width:' + w); e.addEventListener('click', fn); hit.push(e); };
      a.out.forEach((q, i) => { seg.push(arc('seg' + (on >= 0 && i !== on ? ' dim' : ''), 64, ...cut(t[i][0], t[i][1], !one), '--c:' + szCol(q, i))); tap(66, 34, t[i][0], t[i][1], () => q.f ? pick(q.f, true) : rest_()); });
      if (b && on >= 0 && b.out.length) { const [x, y] = t[on], w = Math.max(y - x, Math.min(.1, 1)), m = (x + y) / 2, u = szTurns(b.out, m - w / 2, m + w / 2, .02); b.out.forEach((q, i) => { seg.push(arc('sub', 88, ...cut(u[i][0], u[i][1], b.out.length > 1), '--c:' + szCol(a.out[on], on) + ';stroke-opacity:' + (q.f ? szFade(i) : .28))); tap(90, 18, u[i][0], u[i][1], () => q.f && (q.f.dir ? spacePage(sel, q.f.path) : file(q.f))); }); }
      return sv('svg', { viewBox: '0 0 200 200', 'aria-hidden': 'true' }, sv('circle', { class: 'trk', cx: 100, cy: 100, r: 64 }), ...seg, ...hit);
    }
    const rest_ = () => { const r = [...host.children].find(e => e.small); if (r) r.scrollIntoView({ block: 'start', behavior: 'smooth' }); };
    const bar_ = (v, of, c, o) => h('span', { className: 'bar' }, h('i', { style: { width: Math.max(1, v / of * 100) + '%', background: c, opacity: String(o) } }));
    function show() {
      const a = szParts(l, size), c = kids(), b = c ? szParts(c, size) : null, f = sel && l.find(x => x.path === sel), n = left(), v = f ? size(f) : a.sum;
      lead.hidden = !n || stop_; lead.textContent = _t`Считаем папки, осталось ${n}`; pie.hidden = !a.sum;
      const key = J([a.out.map(q => [q.v, q.f && q.f.path]), b && b.out.map(q => [q.v, q.f && q.f.path]), sel, !n]); if (a.sum && key !== shown) { shown = key; const [x, u] = bytes(v || 0).split(' '); pie.replaceChildren(ring_(a, b), h('button', { className: 'smid', disabled: !f, 'aria-label': f ? _t`Закрыть ${f.name}` : null, on: { click: () => f && pick(f) } }, h('b', null, v == null ? '…' : x, v != null && h('small', null, u)), h('span', null, f ? f.name.replace(/([a-zа-яё])(?=[A-ZА-ЯЁ])/g, '$1\u200b') : n ? _t('уже посчитано') : _t('занято')), f && v != null && h('em', null, szShare(v, a.sum)))); }
      const m = a.k.length ? size(a.k[0]) : 1, colour = x => { const i = a.out.findIndex(q => q.f === x); return i < 0 ? 'var(--s0)' : szCol(a.out[i], i); }, waits = l.filter(x => size(x) == null || !size(x)), out = [];
      const row_ = (x, of, big, c, o, sub, small) => { const s = size(x), on = !sub && x.path === sel, e = h('button', { className: 'row srow' + (sub ? ' sub' : '') + (on ? ' on' : ''), 'aria-expanded': !sub && x.dir ? String(on) : null, on: { click: () => sub ? x.dir ? spacePage(sel, x.path) : file(x) : pick(x) } }, h('i', { className: 'sdot', style: { background: c, opacity: String(o) } }), h('span', { className: 'txt' }, h('span', { className: 'nm' }, x.name), bar_(s || 0, big, c, o)), h('span', { className: 'tag' }, s == null ? '…' : bytes(s), s != null && h('small', null, szShare(s, of))), h('span', { className: 'schev' }, x.dir && ic('next'))); e.key = x.path; e.small = small; return e; };
      [...a.k.slice(0, 80), ...waits.slice(0, 40)].forEach(x => { const c = colour(x); out.push(row_(x, a.sum, m, c, 1, false, c === 'var(--s0)' && size(x) > 0 && !out.some(e => e.small)));
        if (x.path !== sel) return; if (!kids()) { out.push(h('div', { className: 'swait' }, bad.get(x.path) || h('div', { className: 'spin' }))); return; }
        const w = kids().filter(q => q.dir && size(q) == null), top = b.k.slice(0, 10), i0 = b.out.filter(q => q.f).length; top.forEach((q, i) => out.push(row_(q, b.sum, size(b.k[0]), c, i < i0 ? szFade(i) : .28, true))); w.slice(0, 3).forEach(q => out.push(row_(q, b.sum, 1, c, .28, true)));
        out.push(h('div', { className: 'smore' }, !b.k.length && !w.length && h('p', null, _t('В папке пусто')), b.k.length > top.length && h('button', { className: 'chip', on: { click: () => spacePage(x.path) } }, _t`Ещё ${b.k.length - top.length}`), h('button', { className: 'chip', on: { click: () => at(x.path) } }, ic('folder'), _t('Показать в «Файлах»')))); });
      if (!out.length) out.push(none(_t('Здесь пусто'), '')); const had = document.activeElement && host.contains(document.activeElement) && document.activeElement.key; host.replaceChildren(...out); if (had) { const e = out.find(x => x.key === had); if (e) e.focus({ preventScroll: true }); }
    }
    queueMicrotask(async () => { show(); want(l); if (sel) { if (!l.some(x => x.path === sel)) sel = null; else if (!kids()) try { const n = await read(sel); if (live_()) want(n); } catch (e) { bad.set(sel, err(e)); } else want(kids()); if (live_()) show(); } });
    return [lead, h('div', { className: 'space' }, h('div', null, pie, host))];
  });
}
