// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
'use strict';
/* The way in: first which NAS, then who. The picture of the NAS is ours, its lamps tell whether the address answers. */
const NASPIC = n => '<svg viewBox="0 0 230 176" aria-hidden="true"><rect class="nb" x="8" y="12" width="214" height="150" rx="' + (n > 2 ? 20 : 26) + '"/>' + Array.from({ length: n }, (_, i) => { const w = n > 2 ? 38 : 76, x = 26 + i * (w + (n > 2 ? 8 : 22)); return '<rect class="nd" x="' + x + '" y="34" width="' + w + '" height="96" rx="' + (n > 2 ? 7 : 12) + '"/><circle class="nl" cx="' + (x + w / 2) + '" cy="' + (n > 2 ? 47 : 54) + '" r="' + (n > 2 ? 3 : 8) + '"/>' + (n > 2 ? '<rect class="ng" x="' + (x + w / 2 - 9) + '" y="110" width="18" height="4" rx="2"/>' : ''); }).join('') + '<rect class="nl" x="26" y="142" width="' + (n > 2 ? 178 : 174) + '" height="' + (n > 2 ? 5 : 9) + '" rx="3"/></svg>';
const langBtn = () => { const b = ib('globe', langLabel, langSheet); b.classList.add('lng'); return b; };
const nasPic = (n, st) => { const e = h('span', { className: 'npic' + (n > 2 ? ' big' : ''), 'data-st': st || '' }); e.innerHTML = NASPIC(n); return e; };
const bareUrl = u => String(u || '').replace(/^https?:\/\//, ''), hostOf = u => bareUrl(u).replace(/:\d+$/, '').toLowerCase();
/* A name like xn--80ak6aa92e.xn--p1ai as people write it (RFC 3492). Only for showing: the browser turns it back by itself. */
const human = t => String(t || '').replace(/xn--([a-z0-9-]+)/gi, (all, s) => { try { const o = [], cut = s.lastIndexOf('-'); for (let j = 0; j < Math.max(0, cut); j++) o.push(s.charCodeAt(j)); let n = 128, i = 0, bias = 72;
  for (let at = cut > 0 ? cut + 1 : 0; at < s.length;) { const was = i; for (let w = 1, k = 36; ; k += 36) { const c = s.charCodeAt(at++), d = c >= 48 && c <= 57 ? c - 22 : (c | 32) >= 97 && (c | 32) <= 122 ? (c | 32) - 97 : NaN; if (isNaN(d)) return all; i += d * w; const t = k <= bias ? 1 : k >= bias + 26 ? 26 : k - bias; if (d < t) break; w *= 36 - t; }
    const len = o.length + 1; let d = was ? (i - was) >> 1 : Math.floor((i - was) / 700), k = 0; d += Math.floor(d / len); for (; d > 455; k += 36) d = Math.floor(d / 35); bias = k + Math.floor(36 * d / (d + 38)); n += Math.floor(i / len); i %= len; o.splice(i++, 0, n); } return String.fromCodePoint(...o); } catch (e) { return all; } });
/* An address as people type it becomes { u, o, qc, bare }, or null. */
function readUrl(t) {
  let u = String(t || '').trim().replace(/\/+$/, ''); const qc = quickId(u); if (!u || /\s/.test(u)) return null; if (qc) u = 'https://' + qc + '.quickconnect.' + (/\.cn/i.test(u) ? 'cn' : 'to');
  if (!/^https?:\/\//i.test(u)) u = (/:5000$/.test(u) ? 'http://' : 'https://') + u; let o; try { o = new URL(u); } catch (e) { return null; }
  const bare = !o.port && !/:\d+$/.test(u) && o.protocol === 'https:' && /[a-z]/i.test(o.hostname);
  if (qc) u = o.protocol + '//' + o.hostname; else if (!o.port && !/:\d+$/.test(u)) u = o.protocol + '//' + o.hostname + (o.protocol === 'https:' ? ':5001' : ':5000'); else u = o.protocol + '//' + o.hostname + ':' + (o.port || (o.protocol === 'https:' ? 443 : 80));
  return { u, o, qc, bare: bare && !qc };
}
/* true, false, or null when there is nothing to ask: QuickConnect finds the NAS itself */
async function alive(url) { if (srcOf(url).alive) return srcOf(url).alive(url); /* ANY */ const r = readUrl(url); if (!r || r.qc) return null; const t = u => native('alive', { url: u }).catch(() => false); return await t(r.u) || (r.bare ? t('https://' + r.o.hostname + ':443') : false); }
/* Where exactly DSM answers: { url, st } or { seen: { port: why not } } */
async function dsmAt(r) { if (r.bare) return native('where', { host: r.o.hostname }); const st = await native('look', { url: r.u }); return /^(ok|self)$/.test(st) ? { url: r.u, st } : { seen: { [r.o.port || r.u.match(/:(\d+)$/)[1]]: st } }; }
const noDsm = s => s === 'busy' ? _t('прокси не достучался до NAS') : s === 'tls' ? _t('не https') : /^redirect/.test(s) ? _t`перенаправляет на ${s.slice(9)}` : /^notdsm/.test(s) ? _t`отвечает не DSM${s.length > 7 ? _t`, код ${s.slice(7)}` : ''}` : _t('не отвечает');
function sayNo(w, r) { const l = Object.entries(w.seen); if (l.every(x => x[1] === 'host')) return err('host'); return _t`DSM здесь не нашлась. ${l.map(([p, s]) => _t`Порт ${p}: ${noDsm(s)}.`).join(' ')}${r.bare ? _t` Если порт другой, допишите его: ${r.o.hostname}:8443.` : ''}`; }
const LG = { found: null, busy: false, seq: 0 };
const upNote = () => S.up && h('div', { className: 'warn' }, _t`Войдите, и мы продолжим загрузку: ${files(S.up.items.length)}.`);

function drawPick(add) {
  S.signed = false; miniDraw(); shown = ''; const p0 = S.list.find(p => p.id === S.cur), inside = add && p0 && p0.signed, mine = add ? [] : S.list, host = h('div'), my = ++LG.seq, pic = !(add ? [] : S.list).length && nasPic(4, ''), here = () => my === LG.seq && host.isConnected;
  loginBack = inside ? () => { LG.seq++; setState(); draw(); } : null;
  const form = st => drawLogin('', { user: '', pass: '', otp: null, keep: true, add, ...st });
  const row = (name, sub, pic, fn) => h('button', { type: 'button', className: 'lrow', on: { click: fn } }, pic, h('span', { className: 'txt' }, h('span', { className: 'nm' }, name), h('span', { className: 'mt' }, sub)), ic('next'));
  const own = mine.map(p => { const pic = nasPic(2, 'wait'); alive(p.url).then(async v => v === false && p.home ? alive(p.home) : v).then(v => { pic.dataset.st = v == null ? '' : v ? 'ok' : 'off'; });
    return row(p.name || p.model || hostOf(p.url), (p.user ? p.user + ', ' : '') + human(/* ANY */ srcOf(p.url).host ? srcOf(p.url).host(p.url) : bareUrl(p.url)), pic, async () => { if (p.signed) { setState(await native('switch', { id: p.id })); return enter(); } if (p.id !== S.cur) setState(await native('switch', { id: p.id })); form({ url: p.url, user: p.user, name: p.name || p.model, add: false }); }); });
  const known = new Set(S.list.flatMap(p => [hostOf(p.url), p.home && hostOf(p.home)]).filter(Boolean));
  const show = () => { const l = (LG.found || []).filter(u => !known.has(hostOf(u))); if (pic) pic.dataset.st = LG.busy ? 'wait' : l.length ? 'ok' : '';
    host.replaceChildren(...[own.length && h('div', { className: 'lcard' }, own), l.length && [own.length ? h('h2', null, _t('Ещё в этой сети')) : null, h('div', { className: 'lcard' }, l.map(u => row(hostOf(u), u.startsWith('https') ? _t('Соединение зашифровано') : _t('Без шифрования'), nasPic(2, 'ok'), () => form({ url: u }))))],
      LG.busy ? h('p', { className: 'lsay', role: 'status' }, h('i', { className: 'spin' }), _t('Ищем NAS в этой сети')) : LG.found && !l.length && h('p', { className: 'lsay' }, own.length || add ? _t('Других NAS в этой сети не видно.') : _t('В этой сети NAS не нашёлся. Проверьте Wi-Fi или впишите адрес.')),
      !LG.busy && h('button', { type: 'button', className: 'btn lfind', on: { click: look } }, LG.found ? _t('Искать ещё раз') : _t('Найти NAS в этой сети'))].flat().filter(Boolean)); };
  const look = async () => { if (LG.busy) return; LG.busy = true; if (here()) show(); let l = []; try { l = await native('scan'); } catch (e) {} LG.busy = false; LG.found = l; if (LG.show) LG.show(); };
  LG.show = () => { if (here()) show(); };
  $('#app').replaceChildren(h('div', { className: 'login pick' }, h('div', { className: 'lhead' }, inside && ib('back', _t('Назад'), loginBack), langBtn(), pic, h('h1', null, add ? _t('Добавить NAS') : own.length ? _t('Выберите NAS') : 'Polka'), !own.length && h('p', null, add ? _t('Выберите найденный в этой сети или впишите адрес') : _t('Файлы, фото и сам NAS в одном приложении'))),
    h('div', { className: 'lbody' }, upNote(), host), h('div', { className: 'lfoot' }, h('button', { type: 'button', className: 'btn wide', on: { click: () => form({ url: '' }) } }, _t('Ввести адрес или QuickConnect')), /* ANY */ anyBtn(add))));
  show(); if (!own.length) look();
}

function drawLogin(msg, st) {
  const sf = srcOf(st ? st.url : S.url).form; if (sf && (st || msg || S.list.length < 2)) return sf(msg, st); /* ANY */
  if (!st && !msg && (!S.url || S.list.length > 1)) return drawPick(); LG.seq++; S.signed = false; miniDraw(); const p = !st && S.list.find(x => x.id === S.cur) || {}; st = st || { url: S.url, user: S.user, pass: '', otp: null, keep: true, name: p.name || p.model };
  const f = (k, label, a, more) => { const i = h('input', { value: st[k] || '', autocapitalize: 'off', autocomplete: 'off', spellcheck: false, ...a, on: { input: e => { st[k] = e.target.value; }, change: () => { if (k === 'url') probe(); } } }); return h('div', { className: 'lf' }, h('label', null, h('small', null, label), i), more && more(i)); };
  const btn = h('button', { type: 'submit', className: 'btn gold wide' }, _t('Войти')), out = h('div', { className: 'warn bad', role: 'alert', hidden: !msg }, msg || ''), pic = nasPic(4, ''), cap = h('p', { role: 'status' }), title = h('h1', null, st.name || _t('Вход в NAS')), at0 = st.url;
  const say = t => { out.textContent = t; out.hidden = false; out.scrollIntoView({ block: 'nearest' }); };
  let pn = 0; const probe = async () => { const my = ++pn, u = st.url, r = readUrl(u), set = (a, t) => { pic.dataset.st = a; cap.textContent = t; }; if (st.name) title.textContent = u === at0 ? st.name : _t('Вход в NAS'); if (!r) return set('', u.trim() ? _t('Адрес записан с ошибкой') : _t('Впишите адрес NAS')); if (r.qc) return set('ok', _t('Связь через QuickConnect')); set('wait', _t('Проверяем адрес')); const w = await dsmAt(r).catch(() => ({ seen: {} })); if (my !== pn || !pic.isConnected) return; if (w.url) return set('ok', _t`NAS отвечает${r.u.startsWith('http:') ? _t(', без шифрования') : r.bare && /:443$/.test(w.url) ? _t(' на порту 443') : ''}`); set('off', Object.values(w.seen).every(s => /^(host|timeout|refused|net)$/.test(s)) ? _t('По этому адресу никто не отвечает') : _t('По этому адресу отвечает не DSM')); };
  const run = async pin => { if (!st.url.trim() || !st.user || !st.pass) return say(_t('Заполните адрес, логин и пароль.')); const r0 = readUrl(st.url); if (!r0) return say(_t('Адрес записан с ошибкой. Пример: https://192.168.1.10:5001')); let u = r0.u; const { o, qc, bare } = r0;
    if (/^http:/i.test(u) && st.plain !== u && !await ask(_t('Войти без шифрования?'), _t('По http пароль и файлы идут открытым текстом. Годится только для домашней сети или VPN.'), _t('Войти'), 'del')) return; if (/^http:/i.test(u)) st.plain = u;
    btn.disabled = true; btn.textContent = qc ? _t('Ищем NAS через QuickConnect') : _t('Подключаемся'); out.hidden = true;
    const enterAt = x => native('login', { url: x, user: st.user, pass: st.pass, otp: (st.otp || '').replace(/\s/g, ''), remember: st.keep, pin: pin || null });
    try { if (bare) { const w = await dsmAt(r0); if (!w.url) throw { no: sayNo(w, r0) }; u = w.url; } // a name without a port: DSM may be on 5001 or behind a proxy on 443
      setState(await enterAt(u));
      await enter(); if (S.up && !S.up.dest && !S.up.space) setDest(); greet(); return; }
    catch (e) { btn.disabled = false; btn.textContent = _t('Войти'); if (e && e.no) return say(e.no); const s = String(e);
      if (s === 'notdsm') { const w = await dsmAt(r0).catch(() => null); if (w && w.seen) return say(sayNo(w, r0)); }
      if (s.startsWith('cert:')) return sheet(x => x.set(h('h2', null, _t('Это точно ваш NAS?')), h('p', null, _t('Android не знает этот сертификат. Для домашнего NAS это обычно, но сверьте отпечаток SHA-256 с сертификатом в DSM: «Безопасность», «Сертификат». Если адрес чужой или сеть общественная, не продолжайте.')), h('div', { className: 'fp' }, s.slice(5)), h('div', { className: 'btns' }, h('button', { className: 'btn', on: { click: () => x.close() } }, _t('Отмена')), h('button', { className: 'btn go', on: { click: () => { x.close(); run(s.slice(5)); } } }, _t('Доверять')))));
      if (s === 'auth:403' && st.otp == null) { st.otp = ''; st.pin = pin; drawLogin('', st); const i = $('.otp input'); if (i) i.focus(); return; }
      say(err(e)); if (['timeout', 'refused', 'net'].includes(s)) { pic.dataset.st = 'off'; cap.textContent = _t('NAS не отвечает'); } } };
  loginBack = () => drawPick(st.add); shown = '';
  const see = i => h('button', { type: 'button', className: 'ib', 'aria-label': _t('Показать введённое'), 'aria-pressed': 'false', on: { click: e => { const on = i.type === 'password'; i.type = on ? 'text' : 'password'; e.currentTarget.setAttribute('aria-pressed', String(on)); } } }, ic('eye'));
  $('#app').replaceChildren(h('div', { className: 'login' }, h('div', { className: 'lhead' }, ib('back', _t('Назад'), () => loginBack()), langBtn(), pic, cap),
    h('form', { className: 'form', on: { submit: e => { e.preventDefault(); run(st.pin); } } }, title, upNote(), f('url', _t('Адрес NAS или QuickConnect ID'), { placeholder: '192.168.1.10:5001', inputMode: 'url' }), f('user', _t('Логин DSM')), f('pass', _t('Пароль'), { type: 'password' }, see),
      st.otp != null && (() => { const l = f('otp', _t('Код двухфакторной проверки'), { inputMode: 'numeric', maxLength: 8 }); l.classList.add('otp'); return l; })(),
      h('label', { className: 'sw' }, h('span', null, _t('Запомнить на этом телефоне')), h('input', { type: 'checkbox', className: 'tg', role: 'switch', checked: st.keep, on: { change: e => st.keep = e.target.checked } })), out, btn)));
  probe();
}
