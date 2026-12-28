// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
'use strict';
/* ---- folders kept on the phone ---- */
const offOf = p => (S.offline.list || []).find(o => o.nas === S.cur && o.path === p);
const offIn = p => (S.offline.list || []).some(o => o.nas === S.cur && (p === o.path || p.startsWith(o.path + '/')));
async function offToggle(f) {
  try { if (offOf(f.path)) { if (!await ask(_t`Убрать «${f.name}» с телефона?`, _t('Копия на телефоне удалится, на NAS всё останется.'), _t('Убрать'), 'del')) return; S.offline = await native('offRemove', { path: f.path }); toast(_t('Копия удалена с телефона')); }
    else { if (!await ask(_t`Хранить «${f.name}» на телефоне?`, _t('Папка скачается вместе с вложенными, дальше обновляется сама по Wi-Fi примерно раз в 6 часов. Сейчас загрузка начнётся сразу, в том числе через мобильную сеть. Копия только для чтения: правки на телефоне на NAS не вернутся.'), _t('Скачать'))) return; S.offline = await native('offAdd', { path: f.path }); toast(_t('Скачиваем папку на телефон')); } }
  catch (e) { toast(err(e)); } draw();
}
function offlineSheet() {
  const sh = sheet(s => { const show = () => { const o = S.offline, l = (o.list || []).filter(x => x.nas === S.cur);
    s.set(h('h2', null, _t('Доступно без сети')), h('p', null, _t('Открываются без связи. Новые добавляйте через меню папки: «Хранить на телефоне».')),
      l.map(x => { const r = opt('folder', base(x.path), x.error ? _t`Не обновилась: ${err(x.error)}` : x.last ? _t`${files(x.files)}, ${bytes(x.bytes)}, обновлено ${when(x.last)}${x.failed ? _t`, не скачалось: ${x.failed}` : ''}` : _t('Ещё не скачана'), () => { s.close(); S.tab = 'files'; go(x.path); }); return r; }),
      !l.length && h('div', { className: 'warn' }, _t('Пока ни одной папки.')), o.running && h('div', { className: 'warn', role: 'status' }, _t`Скачиваем${o.name ? ': ' + o.name : ''}${o.got ? ' (' + files(o.got) + ')' : ''}`),
      l.length > 0 && h('div', { className: 'btns' }, o.running ? h('button', { className: 'btn', on: { click: () => native('offStop') } }, _t('Остановить')) : h('button', { className: 'btn go', on: { click: async () => { S.offline = await native('offSync'); toast(_t('Обновляем')); } } }, _t('Обновить сейчас')))); }; show(); s.live = show; });
  return sh;
}
async function offBrowse(p) { const r = await native('offList', { path: p }).catch(() => null); return r && r.files.length ? r.files.map(f => ({ ...row(f), off: true })) : null; }
const offOpen = (f, how) => native('offOpen', { path: f.path, how: how || 'open' }).catch(e => toast(err(e)));

/* ---- document scanner ---- */
const Z = { pages: [], i: 0, result: false, busy: false };
const MODES = [['bw', _t('Ч/б')], ['color', _t('Цвет')], ['photo', _t('Как есть')]];
function openScan() { if (!layers.includes(Z)) { Z.pages = []; Z.i = 0; Z.result = false; Z.el = h('div', { className: 'tpage scan', role: 'dialog', 'aria-label': _t('Скан документа') }); layers.push(Z); $('#layer').append(Z.el); drawScan(); } }
Z.close = async sure => { if (!sure && Z.pages.length && !await ask(_t('Закрыть без сохранения?'), _t('Снятые страницы пропадут.'), _t('Закрыть'), 'del')) return; const i = layers.indexOf(Z); if (i < 0) return; layers.splice(i, 1); Z.el.remove(); if (!sure || sure === 'drop') Z.pages.forEach(p => native('scanDrop', { id: p.id })); bars(); };
function drawScan() {
  const p = Z.pages[Z.i], stage = h('div', { className: 'stage' }), add = (i, t, m) => h('button', { className: 'padd', on: { click: () => native(m) } }, ic(i), t);
  if (p) { const box = h('div', { className: 'sheet' }), c = p.corners;
    if (Z.result) box.append(h('img', { alt: _t`Страница ${Z.i + 1}`, src: '/flat?id=' + p.id + '&m=' + p.mode + '&c=' + encodeURIComponent(J(c)), on: { load: e => { box.style.aspectRatio = e.target.naturalWidth + '/' + e.target.naturalHeight; fit(e.target.naturalWidth / e.target.naturalHeight); } } }));
    else { const poly = sv('polygon', { style: 'fill:#7C5CF533;stroke:#A98BFF;stroke-width:2.5;vector-effect:non-scaling-stroke' }), put = () => { poly.setAttribute('points', [0, 1, 2, 3].map(k => c[k * 2] * 100 + ',' + c[k * 2 + 1] * 100).join(' ')); dots.forEach((d, k) => { d.style.left = c[k * 2] * 100 + '%'; d.style.top = c[k * 2 + 1] * 100 + '%'; }); };
      const dots = [_t('левый верхний'), _t('правый верхний'), _t('правый нижний'), _t('левый нижний')].map((n, k) => { let on = false; const d = h('button', { className: 'corner', 'aria-label': _t`Угол, ${n}`, on: { pointerdown(e) { on = true; d.setPointerCapture(e.pointerId); }, pointermove(e) { if (!on) return; const r = box.getBoundingClientRect(); c[k * 2] = Math.max(0, Math.min(1, (e.clientX - r.left) / r.width)); c[k * 2 + 1] = Math.max(0, Math.min(1, (e.clientY - r.top) / r.height)); put(); }, pointerup() { on = false; }, pointercancel() { on = false; },
        keydown(e) { const m = { ArrowLeft: [0, -1], ArrowRight: [0, 1], ArrowUp: [1, -1], ArrowDown: [1, 1] }[e.key]; if (m) { e.preventDefault(); const q = k * 2 + m[0]; c[q] = Math.max(0, Math.min(1, c[q] + m[1] * .01)); put(); } } } }); return d; });
      box.append(h('img', { alt: _t`Снимок ${Z.i + 1}`, src: '/scan?id=' + p.id }), sv('svg', { viewBox: '0 0 100 100', preserveAspectRatio: 'none', 'aria-hidden': 'true' }, poly), ...dots); put(); }
    const fit = a => { const W = stage.clientWidth - 40, H = stage.clientHeight - 40; box.style.width = Math.min(W, H * a) + 'px'; box.style.height = Math.min(H, W / a) + 'px'; }; stage.append(box); queueMicrotask(() => fit(p.w / p.h)); }
  else stage.append(h('div', { className: 'empty' }, h('b', null, _t('Снимите страницу')), _t('Положите лист на тёмный стол, края найдём сами. Их можно поправить.'), h('div', { className: 'btns' }, h('button', { className: 'btn', on: { click: () => native('scanPick') } }, ic('photo'), _t('Из галереи')), h('button', { className: 'btn go', on: { click: () => native('scanShoot') } }, ic('cam'), _c('камера', 'Снять')))));
  Z.el.replaceChildren(h('div', { className: 'top in' }, ib('back', _t('Закрыть'), () => Z.close()), h('h1', null, _t`Скан${Z.pages.length ? ': ' + _n(Z.pages.length, '{0} страница|{0} страницы|{0} страниц') : ''}`), p && ib('trash', _t('Удалить страницу'), () => { native('scanDrop', { id: p.id }); Z.pages.splice(Z.i, 1); Z.i = Math.max(0, Z.i - 1); drawScan(); })), stage,
    ...(p ? [h('div', { className: 'scanbar' }, h('div', { className: 'seg' }, MODES.map(([k, t]) => h('button', { className: p.mode === k ? 'on' : '', 'aria-pressed': String(p.mode === k), on: { click: () => { p.mode = k; Z.result = true; drawScan(); } } }, t))), h('button', { className: 'chip', on: { click: () => { Z.result = !Z.result; drawScan(); } } }, Z.result ? _t('Углы') : _t('Результат'))),
      h('div', { className: 'strip' }, Z.pages.map((q, i) => h('button', { className: 'pth' + (i === Z.i ? ' on' : ''), 'aria-label': _t`Страница ${i + 1}`, on: { click: () => { Z.i = i; drawScan(); } } }, h('img', { alt: '', src: '/scan?id=' + q.id }), h('span', null, i + 1))), add('cam', _c('камера', 'Снять'), 'scanShoot'), add('photo', _t('Галерея'), 'scanPick')),
      h('div', { className: 'tin' }, h('button', { className: 'btn go wide', disabled: Z.busy, on: { click: saveScan } }, Z.busy ? _t('Собираем PDF') : _t('Сохранить PDF на NAS')))] : []));
}
async function saveScan() {
  const d = new Date(), z = n => String(n).padStart(2, '0'), n = await askName(_t('Имя файла'), _t`Скан ${d.getFullYear()}-${z(d.getMonth() + 1)}-${z(d.getDate())} ${z(d.getHours())}-${z(d.getMinutes())}`, _t('Далее')); if (!n) return;
  Z.busy = true; drawScan(); try { const items = await native('scanSave', { name: /\.pdf$/i.test(n) ? n : n + '.pdf', pages: Z.pages.map(p => ({ id: p.id, corners: p.corners, mode: p.mode })) }); Z.busy = false; Z.close(true); target = undefined; incoming(items); } catch (e) { Z.busy = false; drawScan(); toast(err(e)); }
}
function scanPage(v) { openScan(); if (typeof v === 'string') v = JSON.parse(v); Z.pages.push({ ...v, mode: 'bw' }); Z.i = Z.pages.length - 1; Z.result = false; drawScan(); }
