// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
'use strict';
/* ---- where the buttons live ----
   Every button has one place: on the bar, on the NAS tab, or put away. So nothing is shown twice, and what leaves one place turns up in another.
   bar: chosen for the bar, grid: the order on the NAS tab, gone: put away. Until something is moved they are not written, and all is as before. */
const GRIDWAS = ['term', 'conts', 'procs', 'pkgs', 'guard', 'loads', 'media', 'music', 'tasks', 'conn', 'log', 'space', 'past', 'said']; // shared folders are in Files, the system and the power in the settings; any of them can be put back here
const listOf = k => { const l = mem.get(k, null); return Array.isArray(l) ? [...new Set(l)].filter(x => SLOT[x]) : null; };
/* Once: three buttons have moved elsewhere, and an order made by hand before that held them only because they were there. Whoever puts one back keeps it. */
const gridMoved = () => { const was = mem.get('gridv', 1); if (was < 3 && S.cur) { mem.set('gridv', 3); if ((listOf('gone') || []).includes('arc')) mem.set('arcoff:' + S.cur, true); } // the loader went to the services: whoever had put it away does not get it back
  if (was >= 2) return; if (!S.cur) mem.set('gridv', 2); const l = listOf('grid'), away = ['shares', 'info', 'power']; if (!l) return; mem.set('grid', l.filter(k => !away.includes(k))); mem.set('gone', [...new Set([...(listOf('gone') || []), ...away.filter(k => !barKeys().includes(k))])]); };
const gridKeys = () => { gridMoved();
  const saved = listOf('grid'), off = listOf('gone') || [], on = barNow(), l = saved || GRIDWAS.filter(k => !(skin().skip || []).includes(k));
  const lost = [...Object.keys(TABS).filter(k => k !== 'nas'), ...barKeys()].filter(k => !l.includes(k)); // tabs and what waits for a wide screen
  return [...new Set([...lost, ...l, ...(saved ? GRIDWAS : [])])].filter(k => !on.includes(k) && !off.includes(k) && /* ANY */ fits(k) && k !== 'arc' && (k !== 'media' || !svcs().length)); };
const slotName = k => k === 'arc' ? KNAME[arcKind()] || 'ARC' : SLOT[k][1], slotGo = k => TABS[k] ? () => tab(k) : SLOT[k][3];
/* The colour goes with the button, not with the place. */
const hueOf = k => { const n = Object.keys(SLOT).indexOf(k); return n % 5 ? 'c' + n % 5 : 'c0'; };
const gridBtn = k => { const t = slotName(k); return h('button', { className: hueOf(k), [TABS[k] ? 'data-off' : 'data-g']: k, on: { click: slotGo(k) } }, ic(SLOT[k][0]), t.length > 9 ? h('span', { className: 'long8' }, t) : t, k === 'guard' && guardNum()); };
const guardNum = () => { const n = (mem.get('guard:' + S.cur, null) || {}).bad; return n > 0 && h('em', { className: 'gbad', 'aria-label': gsay() }, String(n)); };
/* The page below stays as it was drawn, so its mark is changed at once when a check ends or a remark is put away. */
const guardMark = () => document.querySelectorAll('button[data-g="guard"]').forEach(b => { const o = b.querySelector('.gbad'), n = guardNum(); if (o) o.remove(); if (n) b.append(n); });
const gridCard = () => { const l = gridKeys(); return l.length > 0 && h('div', { className: 'card2 acts8 util' }, l.map(gridBtn)); };
/* What is connected stands on the main page by itself, one tap away. Its button in the tools is there only while there is nothing to show. */
const svcs = () => !S.signed || !fits('media') ? [] : [...arrsOf().map(s => ({ k: 'arr:' + s.id, ic: AK[s.kind].ic, n: s.name, go: () => arrOpen(s), look: () => arrGlance(s).then(g => ({ bad: g.bad, n: num(g.hot) })) })),
  imOf() && { k: 'im', ic: 'photo', n: 'Immich', go: imGo }, qbOf() && { k: 'qb', ic: 'down', n: 'qBittorrent', go: () => { mem.set('loads:' + S.cur, 'qb'); loadsPage(); } }, arcOn() && !barNow().includes('arc') && { k: 'arc', ic: 'redo', n: slotName('arc'), go: () => arcPage() }].filter(Boolean);
/* A service that cannot be reached is no trouble of its own: away from home that is so with all of them. One that refuses, or an error that it names, is.
   How each of them is doing: asked at most every five minutes and only while the page is looked at. A mark means trouble, a number means that something waits. */
const SVM = {}, svcMark = b => { const m = SVM[S.cur + b.dataset.s] || {}, o = b.querySelector('em'); if (o) o.remove(); if (m.bad || m.n) b.append(h('em', { className: m.bad ? 'gbad dot' : 'gbad', 'aria-label': m.bad ? _t('требует внимания') : '' }, m.bad ? '' : String(m.n))); };
function svcCard() { const l = svcs(); if (!l.length) return null; const nas = S.cur; return h('div', { className: 'card2 svcx' }, h('h3', null, h('button', { className: 'svch', on: { click: () => mediaPage() } }, _t('Сервисы'), ic('next')), ib('plus', _t('Подключить сервис'), () => arrNew(() => draw()))), h('div', { className: 'acts8 util' }, l.map((s, i) => { const key = nas + s.k, b = h('button', { className: 'c' + (i % 4 + 1), 'data-s': s.k, on: { click: s.go } }, ic(s.ic), h('span', null, s.n)); svcMark(b); const m = SVM[key];
    if (s.look && !document.hidden && (!m || Date.now() - m.at > 300000)) { SVM[key] = { ...m, at: Date.now() }; s.look().catch(e => ({ bad: !/^(host|timeout|net|near|arr:near)$/.test(String(e && e.code || e)) })).then(r => { SVM[key] = { at: Date.now(), ...r }; if (S.cur === nas) document.querySelectorAll('.svcx [data-s="' + CSS.escape(s.k) + '"]').forEach(svcMark); }); } return b; }))); }
/* Why a NAS keeps silent, as far as the phone itself can tell. v: 'cell' mobile data only, 'none' no network at all, '' anything else. */
const NETW = { v: '', at: 0 }, homeOnly = u => { try { const n = new URL(String(u).replace(/^[a-z]+:\/\//i, 'http://')).hostname.replace(/^\[|\]$/g, ''); return ip4(n) != null || n.includes(':') ? !gpub(n) : !n.includes('.') || /\.(local|lan|home|internal|home\.arpa)$/i.test(n); } catch (e) { return false; } };
function offSay(p) { if (Date.now() - NETW.at > 4000) { NETW.at = Date.now(); native('link').then(v => { v = v === 'cell' || v === 'none' ? v : ''; if (v !== NETW.v) { NETW.v = v; if (!layers.length) draw(); } }, () => {}); }
  return NETW.v === 'none' ? [_t('Телефон не в сети'), _t('Включите Wi-Fi или мобильные данные. Polka подключится сама.')] : NETW.v === 'cell' && homeOnly(p.url) ? [_t('NAS в домашней сети'), _t('Телефон сейчас в мобильной сети, а домашний адрес из неё не открывается. Включите Wi-Fi дома или VPN. Polka подключится сама.')] : [_t('NAS не отвечает'), _t('Он выключен, спит или вы не в той сети. Polka подключится сама, как только он ответит.')]; }
const offCard = () => { const l = gridKeys().filter(k => TABS[k]); return l.length > 0 && h('div', { className: 'dash' }, h('div', { className: 'card2 acts8 util' }, l.map(gridBtn))); };

function arrangeSheet() {
  const max = D.wide ? BARMAX : BARPHONE, ZN = { bar: barTitle(), grid: _t('На вкладке NAS'), gone: _t('Спрятаны') }; let now, pick = '', drag = null;
  const read = () => { const bar = [...barNow()], grid = gridKeys(); now = { bar, grid, gone: Object.keys(SLOT).filter(k => !bar.includes(k) && !grid.includes(k) && (k !== 'arc' || arcOn())) }; };
  const save = () => { const rest = now.bar.length < BARPHONE || D.wide ? [] : barKeys().slice(BARPHONE).filter(k => !now.bar.includes(k) && !now.gone.includes(k)); // a phone does not touch what was chosen for a wide screen
    mem.set('bar', [...now.bar, ...rest]); mem.set('grid', [...now.grid, ...now.bar.filter(k => !TABS[k])]); mem.set('gone', now.gone); draw(); };
  /* The state with k moved: a full bar gives the one it has there in exchange. */
  const moved = (st, k, zone, i) => { const n = { bar: [...st.bar], grid: [...st.grid], gone: [...st.gone] }, from = Object.keys(n).find(z => n[z].includes(k)), at = n[from].indexOf(k); n[from].splice(at, 1); const t = n[zone];
    if (zone === 'bar' && t.length >= max) { i = Math.min(i, max - 1); const out = t[i]; t[i] = k; n[from].splice(at, 0, out); } else t.splice(Math.max(0, Math.min(i, t.length)), 0, k); return n; };
  sheet(s => {
    const tiles = new Map(), box = {}, back = h('button', { className: 'btn', on: { click: () => { for (const k of ['bar', 'grid', 'gone']) mem.set(k, null); read(); pick = ''; show(); draw(); } } }, _t('Как было'));
    for (const z in ZN) box[z] = h('div', { className: 'arz arz-' + z, 'data-z': z, role: 'group', 'aria-label': ZN[z], on: { click: e => { if (pick && !e.target.closest('.art[data-a]')) put(z, now[z].length); } } });
    const put = (z, i) => { now = moved(now, pick, z, i); pick = ''; save(); show(); };
    const tile = k => { let t = tiles.get(k); if (!t) { t = h('button', { className: 'art', 'data-a': k, on: { click: () => tap(k) } }, ic(SLOT[k][0]), h('span')); tiles.set(k, t); } return t; };
    const tap = k => { if (drag) return; if (!pick) pick = k; else if (pick === k) pick = ''; else { const z = Object.keys(now).find(z => now[z].includes(k)); return put(z, now[z].indexOf(k)); } show(); };
    function show() {
      const was = new Map([...tiles].filter(([, t]) => t.isConnected).map(([k, t]) => [k, t.getBoundingClientRect()]));
      for (const z in ZN) box[z].replaceChildren(...(z === 'bar' ? [h('div', { className: 'art nas0', 'aria-hidden': 'true' }, ic('nas'), h('span', null, 'NAS'))] : []), ...now[z].map((k, i) => { const t = tile(k), n = slotName(k); t.lastChild.textContent = n; t.lastChild.className = n.length > 9 ? 'long8' : ''; t.classList.toggle('on', pick === k); t.classList.toggle('lift', !!drag && drag.k === k); t.setAttribute('aria-pressed', String(pick === k)); t.setAttribute('aria-label', _t`${SLOT[k][2]}, ${ZN[z]}, место ${i + 1}`); return t; }),
        ...(z === 'bar' ? Array.from({ length: Math.max(0, D.wide ? Math.min(1, max - now.bar.length) : max - now.bar.length) }, () => h('div', { className: 'art hole', 'aria-hidden': 'true' }, h('i'), h('span', null, '\u00a0'))) : now[z].length ? [] : [h('p', null, _t('Перетащите сюда'))]));
      back.style.display = mem.get('bar', null) || mem.get('grid', null) ? '' : 'none';
      if (!matchMedia('(prefers-reduced-motion:reduce)').matches) for (const [k, r] of was) { const t = tiles.get(k), n = t.getBoundingClientRect(), dx = r.left - n.left, dy = r.top - n.top; if ((dx || dy) && t.isConnected && !(drag && drag.k === k)) t.animate([{ transform: `translate(${dx}px,${dy}px)` }, { transform: 'none' }], { duration: 180, easing: 'cubic-bezier(.2,.8,.2,1)' }); }
    }
    /* Which place is under the finger: by the grid of the zone, not by the tiles, which are on the move themselves. */
    const spot = (x, y) => { let z = '', best = 1e9; for (const k in ZN) { const r = box[k].getBoundingClientRect(), d = y < r.top ? r.top - y : y > r.bottom ? y - r.bottom : 0; if (d < best) { best = d; z = k; } }
      const r = box[z].getBoundingClientRect(), cols = getComputedStyle(box[z]).gridTemplateColumns.split(' ').length, t = box[z].querySelector('.art'), rh = t ? t.offsetHeight + 10 : 84, col = Math.max(0, Math.min(cols - 1, Math.floor((x - r.left) / (r.width / cols)))), row = Math.max(0, Math.floor((y - r.top) / rh));
      return [z, Math.max(0, row * cols + col - (z === 'bar' ? 1 : 0))]; };
    const area = h('div', { className: 'arr' }, h('h3', null, ZN.bar), box.bar, h('h3', null, ZN.grid), box.grid, h('h3', null, ZN.gone, h('small', null, _t('Открываются через поиск'))), box.gone);
    let timer = 0, down = null, roll = 0, ate = false; const scroller = () => [s.box, ...s.box.querySelectorAll('.shb')].find(e => e.scrollHeight > e.clientHeight + 1);
    const lift = () => { clearTimeout(timer); if (!down) return; const t = down.t, r = t.getBoundingClientRect(); pick = ''; drag = { k: t.dataset.a, start: now, key: '', gx: down.x - r.left, gy: down.y - r.top, x: down.x, y: down.y, el: t.cloneNode(true) }; drag.el.className = 'art afly'; drag.el.style.width = r.width + 'px'; s.el.append(drag.el); buzz('tick'); try { area.setPointerCapture(down.id); } catch (e) {} show(); follow();
      roll = setInterval(() => { const b = scroller(); if (!b || !drag) return; const q = b.getBoundingClientRect(), v = drag.y > q.bottom - 60 ? 9 : drag.y < q.top + 60 ? -9 : 0; if (v) { b.scrollTop += v; follow(); } }, 16); };
    const follow = () => { drag.el.style.transform = `translate(${drag.x - drag.gx}px,${drag.y - drag.gy}px) scale(1.08)`; const [z, i] = spot(drag.x, drag.y), key = z + i; if (key === drag.key) return; drag.key = key; now = moved(drag.start, drag.k, z, i); show(); };
    const end = ok => { clearTimeout(timer); clearInterval(roll); down = null; if (!drag) return; const d = drag; drag = null; d.el.remove(); ate = true; setTimeout(() => { ate = false; }, 60); if (!ok) now = d.start; else if (J(now) !== J(d.start)) save(); show(); };
    area.addEventListener('pointerdown', e => { const t = e.target.closest('.art[data-a]'); if (!t || e.button || down || drag) return; down = { t, x: e.clientX, y: e.clientY, id: e.pointerId, mouse: e.pointerType === 'mouse' }; timer = setTimeout(lift, 180); });
    /* The tiles never let the browser scroll by itself: it would take the finger away in the middle of a drag. A quick swipe over them moves the sheet by hand. */
    let swipe = null; const glide = v => { const b = scroller(); if (!b || Math.abs(v) < .5 || swipe) return; b.scrollTop += v; requestAnimationFrame(() => glide(v * .95)); };
    area.addEventListener('pointermove', e => { if (swipe && !drag) { const b = scroller(), dy = swipe.y - e.clientY; if (b) b.scrollTop += dy; swipe.v = dy; swipe.y = e.clientY; return; } if (drag) { drag.x = e.clientX; drag.y = e.clientY; return follow(); } if (down && Math.hypot(e.clientX - down.x, e.clientY - down.y) > 8) { if (down.mouse) lift(); else { clearTimeout(timer); down = null; swipe = { y: e.clientY, v: 0 }; } } });
    area.addEventListener('pointerup', () => { if (swipe) { const v = swipe.v; swipe = null; ate = true; setTimeout(() => { ate = false; }, 60); glide(v); } end(true); }); area.addEventListener('pointercancel', () => { swipe = null; end(false); });
    area.addEventListener('touchmove', e => { if (drag && e.cancelable) e.preventDefault(); }, { passive: false }); area.addEventListener('contextmenu', e => e.preventDefault());
    area.addEventListener('click', e => { if (ate) { ate = false; e.stopPropagation(); e.preventDefault(); } }, true);
    read(); show(); s.set(h('h2', null, _t('Расстановка')), h('p', null, _t('Удержите значок и перетащите. Или нажмите на него, а потом на новое место.')), area, h('div', { className: 'btns' }, back, h('button', { className: 'btn go', on: { click: () => s.close() } }, _t('Готово'))));
  });
}
/* ---- the bar stays when a page lies over a tab ----
   Not where the whole screen is wanted: the terminal, reading and writing, pictures, the television. Nor while the keyboard is up. */
let slotSoon = null; const slotOpen = k => { slotSoon = { k, at: Date.now() }; SLOT[k][3](); }; // some pages come only after the NAS has answered
const typing = () => { const a = document.activeElement; return !!a && a.matches('input:not([type=checkbox]):not([type=range]),textarea,[contenteditable=true]') && innerHeight < (D.tall[innerWidth] || 0) - 120; };
function pageBar() {
  if (slotSoon && layers[0]) { if (Date.now() - slotSoon.at < 2500 && !layers[0].slot) layers[0].slot = slotSoon.k; slotSoon = null; }
  if (src().own) { const e = $('#pbar'); if (e) e.remove(); document.documentElement.classList.remove('dk'); return; } /* ANY */
  const l = layers.map(x => x.el || x.page).filter(e => e && e.matches && e.matches('.spage,.tpage')), t = l[l.length - 1], on = !!t && !D.wide && S.signed && t.matches('.spage:not(.reader):not(.npage):not(.top_):not(.finder)') && !typing(); let e = $('#pbar'); document.documentElement.classList.toggle('dk', on); { const m = layers.find(x => (x.el || x.page) === t); document.documentElement.classList.toggle('mover', on && !(m && m.mus)); } // what plays stands above the page as well, but not above its own
  if (!on) { if (e) e.remove(); return; } const cur = (layers[0] || {}).slot || '', now = barNow().includes(cur) ? cur : S.tab, key = J([barNow(), now, S.act, arcKind()]); if (e && e.key === key) return;
  const go = k => { if (k === now) { if (k === cur) { if (layers.length > 1) shut(1); else { const x = layers[0].el.querySelector('.scroll'); if (x) x.scrollTo({ top: 0, behavior: 'smooth' }); } } else closeAll(); } else if (TABS[k]) tab(k); else if (closeAll()) slotOpen(k); };
  const n = mainDock(); n.id = 'pbar'; n.key = key; n.querySelectorAll('[data-t]').forEach(b => { const k = b.dataset.t, x = b.cloneNode(true); x.classList.toggle('on', k === now); if (k === now) x.setAttribute('aria-current', 'page'); else x.removeAttribute('aria-current'); x.addEventListener('click', () => goOn(() => go(k))); b.replaceWith(x); });
  if (e) e.replaceWith(n); else $('#layer').after(n); }
['focusin', 'focusout'].forEach(n => document.addEventListener(n, () => setTimeout(pageBar, 60))); addEventListener('resize', () => pageBar());
/* A long press on the bar or on the buttons opens this; the tap that ends it does nothing. */
{ let timer = 0, held = false, x = 0, y = 0; const mine = e => e.target.closest && e.target.closest('.tabs,.util'), stop = () => clearTimeout(timer), open = () => { held = true; stop(); buzz('tick'); arrangeSheet(); };
  document.addEventListener('pointerdown', e => { stop(); held = false; if (!mine(e) || e.button) return; x = e.clientX; y = e.clientY; timer = setTimeout(open, 500); }, true);
  document.addEventListener('pointermove', e => { if (Math.abs(e.clientX - x) + Math.abs(e.clientY - y) > 12) stop(); }, true);
  for (const n of ['pointerup', 'pointercancel', 'scroll']) document.addEventListener(n, stop, true);
  document.addEventListener('contextmenu', e => { if (!mine(e)) return; e.preventDefault(); if (e.pointerType === 'mouse') open(); }, true);
  document.addEventListener('click', e => { if (held && e.detail) { held = false; e.stopPropagation(); e.preventDefault(); } }, true); }
