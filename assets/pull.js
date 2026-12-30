// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
'use strict';
/* Pulling a list down from its very top asks the NAS again, as people expect. The same as the button "refresh" of the page, where it has one. */
const PULL = 72;
function pullJob(box) {
  if (S.sel || F.sel || Q.sel || S.up || S.q != null || F.q != null || $('.sh') || document.activeElement && document.activeElement.isContentEditable) return null;
  const pg_ = box.closest('.spage'); if (pg_) { const b = pg_.querySelector(_t('.top [aria-label="Обновить"]')), p = layers.find(l => l.el === pg_); return b && p && !p.el.querySelector('.savebar:not([hidden])') ? async () => { p.pulled = true; b.click(); p.pulled = false; for (let i = 0; p.wait && i < 150; i++) await wait(100); } : null; }
  if (box.id !== 'list' || layers.length && !D.wide) return null;
  return { files: () => reload(), nas: () => { newsNow(); N.hand = true; return nasLoad(); }, photos: F.view === 'map' && !F.open ? null : () => photosReload(), notes: () => notesLoad() }[S.tab] || null;
}
(() => {
  /* The browser may start to scroll by itself before a page hears of the finger, and then nothing is left of the gesture. So at the very top it is only let to scroll the other way: the class is taken off there and put back below. */
  document.addEventListener('scroll', e => { const b = e.target; if (b.classList && b.classList.contains('scroll')) b.classList.toggle('past_top', b.scrollTop > 0); }, { passive: true, capture: true });
  document.addEventListener('visibilitychange', () => { drop(); busy = false; gone(); });
  let box, job, at = null, x = 0, y = 0, d = 0, on = false, busy = false, el = null, far = false, spot = null;
  const place = (v, spin) => { if (!el) { el = h('div', { className: 'pull', 'aria-hidden': 'true' }, ic('redo')); if (spot) { el.style.top = spot.top; el.style.left = spot.left; } document.body.append(el); } document.body.classList.toggle('pulling', !!spin); el.style.transform = 'translate(-50%,' + Math.round(v) + 'px)'; el.style.opacity = String(Math.min(1, v / 40)); el.classList.toggle('go', !!spin); el.classList.toggle('ok', v >= PULL * .75); el.firstChild.style.transform = spin ? '' : 'rotate(' + Math.round(v * 3) + 'deg)'; };
  /* The finger belongs to what it was put on. When the page is drawn anew meanwhile, that thing is off the page and tells the document nothing more, so it is listened to itself. */
  const drop = () => { if (at) { at.removeEventListener('touchmove', move); at.removeEventListener('touchend', done); at.removeEventListener('touchcancel', off); at = null; } box = job = null; on = far = false; d = 0; }, gone = () => { document.body.classList.remove('pulling'); if (el) { el.remove(); el = null; } };
  function move(e) {
    if (e.touches.length !== 1) { drop(); return gone(); } const t = e.touches[0], dx = t.clientX - x, dy = t.clientY - y;
    if (!on && held) return drop(); // a long press has already begun something else
    if (!on) { if (Math.abs(dx) < 8 && Math.abs(dy) < 8) return; if (dy <= Math.abs(dx) * 1.3 || box.scrollTop > 0) return drop(); on = true; at.dispatchEvent(new PointerEvent('pointercancel', { bubbles: true })); /* a long press that was being waited for is off */ place(0); }
    if (e.cancelable) e.preventDefault(); d = Math.max(0, dy - 8); d = d < 120 ? d * .6 : 72 + (d - 120) * .2; place(d);
    const now = d >= PULL * .75; if (now !== far) { far = now; if (now) buzz('tick'); } // felt where letting go starts to count
  }
  document.addEventListener('touchstart', e => { if (busy || e.touches.length !== 1) return drop(); const t = e.target; if (on) { drop(); gone(); } box = t.closest && t.closest('.scroll'); if (!box || box.scrollTop > 0 || t.closest('input,textarea,select,.xterm,canvas')) return drop();
    for (let n = t; n && n !== box; n = n.parentElement) if (n.scrollTop > 0 || n.scrollHeight > n.clientHeight + 4 && /auto|scroll/.test(getComputedStyle(n).overflowY)) return drop();
    job = pullJob(box); if (!job) return drop(); const r = box.getBoundingClientRect(); spot = { top: Math.max(0, r.top - 44) + 'px', left: r.left + r.width / 2 + 'px' }; /* measured now: a page drawn anew under the finger leaves nothing to measure */ x = e.touches[0].clientX; y = e.touches[0].clientY; at = t; at.addEventListener('touchmove', move, { passive: false }); at.addEventListener('touchend', done, { passive: true }); at.addEventListener('touchcancel', off, { passive: true }); }, { passive: true });
  async function done() { if (!on) return drop(); const run = d >= PULL * .75 && job; drop(); if (!run) return gone(); const mine = busy = {}; place(PULL * .75, true); /* The sign belongs to the page it was pulled on: whoever goes on takes only the page along, not the sign. The answer still comes where it was asked for. */ const top = layers[layers.length - 1], tab_ = S.tab, eye = setInterval(() => { if (busy !== mine) return clearInterval(eye); if (layers[layers.length - 1] !== top || S.tab !== tab_) { clearInterval(eye); busy = false; gone(); } }, 60); try { await Promise.all([Promise.race([Promise.resolve(run()), wait(15000)]), wait(450)]); } catch (e) {} clearInterval(eye); if (busy === mine) { busy = false; gone(); } }
  function off() { drop(); if (!busy) gone(); }
})();
