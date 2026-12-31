// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
'use strict';
/* Any other NAS: TrueNAS, Unraid, TerraMaster, OpenMediaVault or a plain Linux with SSH. Any.java answers for its files as DSM would, here are the way in and its page.
   To take it all out: this file, Any.java, their tests and the places marked ANY. */
const anyUrl = u => /^sftp:/.test(u || ''), isAny = () => anyUrl(S.url);
/* sftp://host:port in parts; an address of numbers and colons stands in brackets. */
const anyAt = u => { const m = /^sftp:\/\/(.+):(\d+)$/.exec(u || ''); return m ? { host: m[1].replace(/^\[|\]$/g, ''), port: num(m[2]) } : { host: '', port: 0 }; };
/* What there is without DSM: buttons by their keys, and what the search over everything finds. */
const ANYCAN = new Set(['nas', 'files', 'photos', 'transfers', 'loads', 'media', 'music', 'term', 'said', 'find']), fits = k => !isAny() || ANYCAN.has(k);
const ANYFIND = new Set([_t('Терминал'), _t('Медиасервисы'), 'Immich', _t('Скорость передач'), _t('Загрузки на NAS'), _t('Музыка'), _t('Синхронизация папок'), _t('Мои команды'), _t('Уведомления'), _t('Полученные уведомления'), _t('Автозагрузка фото'), _t('Файлы'), _t('Передачи'), _t('Загрузить файлы'), _t('Скан документа'), _t('Доступно без сети'), _t('Избранное'), _t('Копия настроек Polka'), _t('Настройки Polka')]);
/* On coming to a NAS: a section that is not there gives way, and SSH has a port of its own. */
const anyPlace = () => { if (!fits(S.tab)) S.tab = 'nas'; T.port = isAny() ? anyAt(S.url).port : mem.get('sshport', 22); };
const cmdsNow = () => isAny() ? CMDS.filter(c => ANYFIND.has(c[1])) : CMDS;
const anyAlive = async u => { const a = anyAt(u); return !!await native('anyPort', { host: a.host, ports: [a.port] }).catch(() => 0); };

/* ---- the way in ---- */
/* An address as people type it: 192.168.1.20, nas.local:9222, [fe80::1]:22 */
function anyRead(t) { t = String(t || '').trim().replace(/^[a-z]+:\/\//i, '').replace(/\/.*$/, ''); const m = /^(?:\[([0-9a-f:.]+)\]|([^\s:@\[\]]+))(?::(\d{1,5}))?$/i.exec(t); if (!m || m[3] && !(num(m[3]) > 0 && num(m[3]) < 65536)) return /^[0-9a-f:.]*:[0-9a-f:.]*:[0-9a-f:.]*$/i.test(t) ? { host: t, port: 0 } : null; return { host: m[1] || m[2], port: num(m[3]) }; }
const ANYERR = e => { const s = String(e); return s === 'auth:400' ? _t('Неверный логин или пароль. На некоторых NAS вход по SSH разрешён только отдельным пользователям, это включается в его настройках.') : s === 'anysftp' ? _t('SSH отвечает, но файлы не отдаёт. Включите на NAS службу SFTP.') : s === 'dsm:408' ? _t('Такой папки на NAS нет. Проверьте путь или оставьте поле пустым.') : s === 'refused' || s === 'timeout' ? _t('SSH не отвечает. Включите его в настройках NAS и проверьте порт.') : err(e); };
function anyForm(msg, st) {
  LG.seq++; S.signed = false; miniDraw(); shown = ''; const p = !st && S.list.find(x => x.id === S.cur) || {}, a0 = anyAt((st || p).url);
  st = { user: p.user || '', pass: '', at: p.at || '', keep: true, name: p.name || p.model, ...st }; if (st.host == null) st.host = a0.host ? (a0.host.includes(':') ? '[' + a0.host + ']' : a0.host) + (a0.port === 22 ? '' : ':' + a0.port) : '';
  const pic = nasPic(4, ''), cap = h('p', { role: 'status' }), out = h('div', { className: 'warn bad', role: 'alert', hidden: !msg }, msg || ''), btn = h('button', { type: 'submit', className: 'btn gold wide' }, _t('Войти')), say = t => { out.textContent = t; out.hidden = false; out.scrollIntoView({ block: 'nearest' }); };
  const f = (k, label, a, more) => { const i = h('input', { value: st[k] || '', autocapitalize: 'off', autocomplete: 'off', spellcheck: false, ...a, on: { input: e => { st[k] = e.target.value; }, change: () => { if (k === 'host') probe(); } } }); return h('div', { className: 'lf' }, h('label', null, h('small', null, label), i), more && more(i)); };
  let pn = 0; const port = async r => r.port ? await native('anyPort', { host: r.host, ports: [r.port] }).catch(() => 0) : await native('anyPort', { host: r.host, ports: [22, 9222] }).catch(() => 0);
  const probe = async () => { const my = ++pn, r = anyRead(st.host), set = (a, t) => { pic.dataset.st = a; cap.textContent = t; }; if (!r) return set('', st.host.trim() ? _t('Адрес записан с ошибкой') : _t('Файлы пойдут по SSH, он должен быть включён на NAS')); set('wait', _t('Проверяем адрес')); const n = await port(r); if (my !== pn || !pic.isConnected) return; set(n ? 'ok' : 'off', n ? _t`SSH отвечает на порту ${n}` : _t('SSH по этому адресу не отвечает')); };
  const run = async trust => { const r = anyRead(st.host); if (!r || !st.user.trim() || !st.pass) return say(!r && st.host.trim() ? _t('Адрес записан с ошибкой') : _t('Заполните адрес, логин и пароль.')); btn.disabled = true; btn.textContent = _t('Подключаемся'); out.hidden = true;
    try { const n = r.port || await port(r); if (!n) throw 'refused'; const v = await native('anyLogin', { host: r.host, port: n, user: st.user.trim(), pass: st.pass, at: st.at.trim(), remember: st.keep, trust: trust || null });
      if (v.need) { btn.disabled = false; btn.textContent = _t('Войти'); return anyKey(v, () => run(v.fp)); }
      setState(v); mem.set('tab', 'nas'); S.tab = 'nas'; await enter(); if (S.up && !S.up.dest && !S.up.space) setDest(); }
    catch (e) { btn.disabled = false; btn.textContent = _t('Войти'); say(ANYERR(e)); if (['refused', 'timeout', 'host', 'net'].includes(String(e))) { pic.dataset.st = 'off'; cap.textContent = _t('NAS не отвечает'); } } };
  const see = i => h('button', { type: 'button', className: 'ib', 'aria-label': _t('Показать введённое'), 'aria-pressed': 'false', on: { click: e => { const on = i.type === 'password'; i.type = on ? 'text' : 'password'; e.currentTarget.setAttribute('aria-pressed', String(on)); } } }, ic('eye'));
  loginBack = () => drawPick(st.add);
  $('#app').replaceChildren(h('div', { className: 'login' }, h('div', { className: 'lhead' }, ib('back', _t('Назад'), () => loginBack()), langBtn(), pic, cap),
    h('form', { className: 'form', on: { submit: e => { e.preventDefault(); run(); } } }, h('h1', null, st.name || _t('Другой NAS')), upNote(), f('host', _t('Адрес NAS'), { placeholder: '192.168.1.20', inputMode: 'url' }), f('user', _t('Логин')), f('pass', _t('Пароль'), { type: 'password' }, see), f('at', _t('Папка на NAS, если Polka не найдёт сама'), { placeholder: _t('Можно оставить пустым') }),
      h('label', { className: 'sw' }, h('span', null, _t('Запомнить на этом телефоне')), h('input', { type: 'checkbox', className: 'tg', role: 'switch', checked: st.keep, on: { change: e => st.keep = e.target.checked } })), out, btn)));
  probe();
}
/* The key of the server: asked before the password goes. After an update some systems make their keys anew. */
function anyKey(v, yes) { const was = v.need === 'changed'; sheet(x => x.set(h('h2', null, was ? _t('У NAS другой ключ') : _t('Это точно ваш NAS?')), h('p', null, was ? _t('Так бывает после обновления или переустановки системы: некоторые NAS создают ключи SSH заново. Если вы ничего не обновляли или сеть чужая, не продолжайте. Пароль ещё не отправлен.') : _t('Polka видит этот сервер впервые. В домашней сети это обычно, но если сеть чужая, сверьте отпечаток ключа с NAS. Пароль ещё не отправлен.')), h('div', { className: 'fp' }, v.fp), h('div', { className: 'btns' }, h('button', { className: 'btn', on: { click: () => x.close() } }, _t('Отмена')), h('button', { className: 'btn ' + (was ? 'del' : 'go'), on: { click: () => { x.close(); yes(); } } }, _t('Доверять'))))); }
/* In the list of ways in: what is not Synology. */
const anyBtn = add => h('button', { type: 'button', className: 'btn anyb', on: { click: () => anyForm('', { url: '', add }) } }, _t('TrueNAS, Unraid или другой NAS'));

/* ---- its page ---- */
async function anyLoad() {
  const me = S.cur; if (N.for !== me) Object.assign(N, { sys: null, util: null, hist: [], st: null, vols: null, err: '', user: false, for: me, copies: undefined, conts: null, fans: null, ups: null }); N.at = Date.now(); N.busy = true; const my = N.seq = (N.seq || 0) + 1, gone = () => S.cur !== me || my !== N.seq;
  try { const y = await syno('Core.System', 3, 'info'); if (gone()) return; N.sys = y; N.err = ''; draw(); const p = S.list.find(x => x.id === me) || {}; if (y.model && y.model !== p.model) native('name', { id: me, model: y.model }).then(setState).catch(() => {});
    const l = (await listDir('')).filter(f => f.vol && f.vol.totalspace); if (gone()) return; const m = new Map(); l.forEach(f => { const k = f.vol.totalspace + ':' + Math.round(f.vol.freespace / 2 ** 26), v = m.get(k); if (v) v.names.push(f.name); else m.set(k, { names: [f.name], t: num(f.vol.totalspace), u: num(f.vol.totalspace) - num(f.vol.freespace) }); }); N.vols = [...m.values()]; draw(); // folders on one pool say the same, so they are told once
  } catch (e) { if (gone()) return; if (denied(e) || /^any(key|changed):/.test(e)) return anyAgain(e); N.err = String(e); draw(); } finally { if (my === N.seq) N.busy = false; }
}
/* The password or the key of the server is no longer the one we know. */
function anyAgain(e) { const s = String(e), k = /^any(key|changed):(.+)$/.exec(s); anyForm(k ? '' : ANYERR(e)); if (k) anyKey({ need: 'changed', fp: k[2] }, () => {}); }
function anySpace(vs) { if (!vs.length) return null; const pc = v => v.t ? v.u / v.t * 100 : 0, a = vs[0], hot = v => pc(v) > 90, nm = v => vs.length === 1 && v.names.length > 1 ? _t('Хранилище') : v.names.slice(0, 2).join(', ') + (v.names.length > 2 ? ' +' + (v.names.length - 2) : '');
  return h('button', { className: 'card2 store', 'aria-label': _t`Файлы, свободно ${bytes(a.t - a.u)}`, on: { click: () => tab('files') } }, ring(118, pc(a), hot(a) ? ['#D9480F', '#E0457F'] : ['var(--g1)', 'var(--g2)'], bytes(a.t - a.u), h('small', null, _t('свободно'))), h('div', { className: 'vols' }, vs.slice(0, 5).map((v, i) => h('div', null, h('p', null, h('b', null, nm(v)), h('span', { className: hot(v) ? 'alarm' : '' }, _t`${bytes(v.t - v.u)} из ${bytes(v.t)}`)), h('div', { className: 'bar' }, h('i', { style: { width: pc(v) + '%', background: hot(v) ? 'var(--hot)' : POOLS[i % POOLS.length] } })))))); }
/* What can be connected, while it is not: otherwise nobody would know that it is there. */
function anyMore() { const p = S.list.find(x => x.id === S.cur) || {}, l = [!imOf() && ['photo', 'Immich', _t('Фото с телефона и на телефоне'), imGo], !arrsOf().length && ['film', 'Sonarr, Radarr', _t('А также Lidarr, Seerr и TorrServer'), () => mediaPage()], !p.qb && ['down', 'qBittorrent', _t('Загрузки на NAS'), () => loadsPage()]].filter(Boolean); return l.length ? h('div', { className: 'card2 anym' }, h('h3', null, _t('Можно подключить')), l.map(([i, t, d, fn]) => opt(i, t, d, fn))) : null; }
function drawAny() {
  if (N.for !== S.cur || Date.now() - N.at > 60000) queueMicrotask(anyLoad);
  const p = S.list.find(x => x.id === S.cur) || {}, y = N.sys || {}, off = comes(N.err), body = [];
  const top = h('div', { className: 'top' }, h('h1', null, h('button', { className: 'pickh', on: { click: nasSheet } }, p.name || p.model || anyAt(p.url).host || 'NAS', ic('chev'))), ib('search', _t('Поиск'), finder), again(() => { newsNow(); return anyLoad(); }), ib('gear', _t('Настройки'), settings));
  if (N.err) body.push(h('div', { className: 'off' }, h('b', null, off ? _t('NAS не отвечает') : _t('Не удалось получить данные')), h('p', null, off ? _t('Он выключен, спит или вы не в той сети. Polka подключится сама, как только он ответит.') : ANYERR(N.err)), h('div', { className: 'btns' }, h('button', { className: 'btn', on: { click: () => { N.err = ''; draw(); anyLoad(); } } }, _t('Повторить')), off && p.macs && p.macs.length > 0 && h('button', { className: 'btn gold', on: { click: () => wolWake(p.id) } }, ic('power'), _t('Разбудить')))), offCard());
  else { const say_ = h('div', { className: 'say' }, h('span', null, [y.model && y.model !== p.name && p.name ? y.model : '', uptime(y.up_time) && _t`Работает ${uptime(y.up_time)}`].filter(Boolean).join(', ')), newsLine()), fr = favRow(['cmd', 'dir', 'file'], true), sc = N.vols && anySpace(N.vols), a = [sc, live(), gridCard()], b = [anyMore()];
    body.push(say_, fr, wide() ? h('div', { className: 'dash2' }, h('div', { className: 'dash' }, a[0], a[2], b), h('div', { className: 'dash' }, a[1])) : h('div', { className: 'dash' }, a, b)); }
  return h('div', { className: 'page' }, top, h('div', { className: 'scroll nas anyp', id: 'list' }, body, h('div', { className: 'pad' })));
}
/* Photos without Immich: there is no other place for them here. */
const drawAnyPhotos = () => h('div', { className: 'page ph' }, h('div', { className: 'top' }, h('h1', null, _t('Фото'))), h('div', { className: 'empty' }, h('b', null, _t('Подключите Immich')), _t('На этом NAS нет Synology Photos, но лента, альбомы, карта и автозагрузка работают с вашим сервером Immich. Фото в обычных папках открываются в разделе «Файлы».'), h('div', { className: 'btns' }, h('button', { className: 'btn', on: { click: backupSheet } }, _t('Автозагрузка в папку')), h('button', { className: 'btn go', on: { click: imGo } }, _t('Подключить')))));
