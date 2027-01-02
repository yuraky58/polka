// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
'use strict';
/* Bridge: polkaNative.call(id, method, jsonArgs) -> __polka.res(id, ok, value); native events -> __polka.ev(name, value). */
const pend = new Map(); let seq = 1;
const native = (m, a = {}) => new Promise((ok, no0) => { const no = e => { if (LINKED.has(m) && comes(e)) lost(); no0(e); }; const id = seq++; pend.set(id, [ok, no]); polkaNative.call(id, m, JSON.stringify(a)); });
const J = JSON.stringify;
/* Faults that pass by themselves: no network, a NAS that is starting, the sign-in page of somebody's Wi-Fi in between. A refused password is not one of them. */
const comes = e => /^(host|timeout|refused|net|busy|tls|cert:.*|redirect.*|notdsm|quick:(?!noid).*|auth:(1\d\d|49\d))$/.test(String(e)), denied = e => /^auth:(?!1\d\d|49\d)/.test(String(e)), LINKED = new Set(['api', 'set']);
const syno = (name, version, method, params = {}) => {
  const p = {}; for (const k in params) if (params[k] !== undefined) p[k] = typeof params[k] === 'string' ? params[k] : J(params[k]);
  return native('api', { api: 'SYNO.' + name, version, method, params: p });
};
const FS = (n, v, m, p) => syno('FileStation.' + n, v, m, p);

/* ---- helpers ---- */
const $ = s => document.querySelector(s);
function h(tag, props, ...kids) { // text always goes in as text nodes: file names are untrusted
  const e = document.createElement(tag); if (tag === 'button') e.type = 'button';
  for (const k in props || {}) { const v = props[k]; if (v == null || v === false) continue;
    if (k === 'on') for (const n in v) e.addEventListener(n, v[n]);
    else if (k === 'style') for (const n in v) e.style.setProperty(n, v[n]);
    else if (k in e && k !== 'list') e[k] = v; else e.setAttribute(k, v); }
  for (const c of kids.flat(Infinity)) if (c != null && c !== false) e.append(c);
  return e;
}
const P = { ago:'M12 3.500a8.500 8.500 0 1 1-8.500 8.500M14.600.900 12 3.500l2.600 2.600', soon:'M12 3.500a8.500 8.500 0 1 0 8.500 8.500M9.400.900 12 3.500 9.400 6.100', zin:'M10.500 4a6.500 6.500 0 1 0 0 13 6.500 6.500 0 0 0 0-13M15.200 15.200 20 20M10.500 7.800v5.400M7.800 10.500h5.400', zout:'M10.500 4a6.500 6.500 0 1 0 0 13 6.500 6.500 0 0 0 0-13M15.200 15.200 20 20M7.800 10.500h5.400', qual:'M5 19v-4M10 19v-8M15 19V7M20 19V4', cctv:'M3 5l14 4-2 7-13-4zM17 10l4 1-1 4-4-1M7 14v6H3', volx:'M4 9h4l5-4v14l-5-4H4zM16.500 9.500l5 5M21.500 9.500l-5 5', vol:'M4 9h4l5-4v14l-5-4H4zM16 9.500a3.500 3.500 0 0 1 0 5M18.500 7a7 7 0 0 1 0 10', turn:'M12 3v18M3 12h18M9.500 5.500L12 3l2.500 2.500M9.500 18.500L12 21l2.500-2.500M5.500 9.500L3 12l2.500 2.500M18.500 9.500L21 12l-2.500 2.500', full:'M4 9V4h5M15 4h5v5M20 15v5h-5M9 20H4v-5', eye:'M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12zM12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6', back:'M15 5l-7 7 7 7', search:'M11 4a7 7 0 1 0 0 14 7 7 0 0 0 0-14M16 16l4.5 4.5', list:'M4 6h16M4 12h16M4 18h16', grid:'M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h6v6h-6z',
  text:'M4 7V5h16v2M12 5v14M9 19h6', more:'M12 5v.01M12 12v.01M12 19v.01', plus:'M12 5v14M5 12h14', up:'M12 19V6M6 11l6-6 6 6M5 21h14', rise:'M7 14l5-5 5 5', down:'M12 4v13M6 12l6 6 6-6M5 21h14', check:'M5 12.5l4.5 4.5L19 7', x:'M6 6l12 12M18 6L6 18',
  sort:'M7 5v14M4 16l3 3 3-3M14 7h7M14 12h5M14 17h3', folder:'M3 7a2 2 0 0 1 2-2h4l2 3h8a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z',sun:'M12 3a9 9 0 1 0 0 18zM12 3a9 9 0 0 1 0 18',shf:'M3 7a2 2 0 0 1 2-2h4l2 3h8a2 2 0 0 1 2 2v7a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2zM12 10.6a1.5 1.5 0 1 0 0 3a1.5 1.5 0 1 0 0-3M9.2 16.6c.4-1.3 1.5-1.8 2.8-1.8s2.4.5 2.8 1.8', file:'M6 3h8l4 4v14H6zM14 3v4h4', photo:'M4 5h16v14H4zM4 16l5-5 4 4 2-2 5 4M15 9v.01',
  apps:'M8 3h11v13H8zM5 7v14h11', trash:'M4 7h16M9 7V4h6v3M6 7l1 14h10l1-14', move:'M4 6h6l2 2h8v11H4zM9 13h6M13 11l2 2-2 2', copy:'M9 9h11v11H9zM5 15V4h11', edit:'M4 20l1-4L16 5l3 3L8 19z',
  heart:'M12 20s-7.5-4.6-7.5-10.2A4.3 4.3 0 0 1 12 7a4.3 4.3 0 0 1 7.5 2.8C19.5 15.4 12 20 12 20z', drag:'M5 9h14M5 15h14', link:'M10 14a4 4 0 0 0 6 0l3-3a4 4 0 0 0-6-6l-1 1M14 10a4 4 0 0 0-6 0l-3 3a4 4 0 0 0 6 6l1-1', share:'M12 15V4M8 7l4-4 4 4M6 11H5v10h14V11h-1', open:'M14 4h6v6M20 4l-9 9M18 14v6H4V6h6', gear:'M4 7h9M17 7h3M4 17h3M11 17h9M15 4v6M9 14v6', fan:'M13.600 12a1.600 1.600 0 1 1-3.200 0 1.600 1.600 0 0 1 3.200 0M12.00 10.40C8.20 8.60 8.60 3.40 12.40 3.40C15.80 3.40 15.60 7.80 13.30 11.10M13.39 12.80C16.84 10.41 21.15 13.36 19.25 16.65C17.55 19.59 13.84 17.22 12.13 13.58M10.61 12.80C10.96 16.99 6.25 19.24 4.35 15.95C2.65 13.01 6.56 10.98 10.57 11.32', temp:'M14 13.800V5.500a2 2 0 0 0-4 0v8.300a4 4 0 1 0 4 0zM12 9v8', bolt:'M13 3L5 13.500h6L10.500 21 19 10.500h-6.500z', usb:'M4 7.500a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2zM4 13.500h16M7.500 16h4M16.500 16h.01', mix:'M3 7h3.500c4.500 0 6.500 10 11 10H21M3 17h3.500c1.800 0 3.200-1.600 4.300-3.500M13.300 10.300C14.500 8.400 15.700 7 17.500 7H21M18 4l3 3-3 3M18 14l3 3-3 3', swap:'M8 4v15M4 15l4 4 4-4M16 20V5M12 9l4-4 4 4', redo:'M20 5v5h-5M20 10a8 8 0 1 0 0 5', heart:'M12 20s-7-4.5-7-10a4 4 0 0 1 7-2.5A4 4 0 0 1 19 10c0 5.500-7 10-7 10', nas:'M5 3h14v18H5zM9 7v7M12 7v7M15 7v7M8.500 18h.01', play:'M7 5l12 7-12 7z', minus:'M5 12h14', music:'M9 18V6l10-2v12M9 18a2.800 2.800 0 1 1-5.600 0 2.800 2.800 0 0 1 5.600 0M19 16a2.800 2.800 0 1 1-5.600 0 2.800 2.800 0 0 1 5.600 0M9 9.500l10-2', prev:'M18 5L8 12l10 7zM6 5v14', fwd:'M6 5l10 7-10 7zM18 5v14', pin:'M12 21s7-6.500 7-12a7 7 0 0 0-14 0c0 5.500 7 12 7 12M12 6.500a2.500 2.500 0 1 0 0 5 2.500 2.500 0 0 0 0-5', shield:'M12 3l8 3v6c0 5-3.500 8-8 9-4.500-1-8-4-8-9V6z', album:'M4 8h16v12H4zM6 5h12M8 2.500h8', chev:'M7 10l5 5 5-5', next:'M9 6l6 6-6 6', pen:'M4 20l1-4L16 5l3 3L8 19zM14 7l3 3', home:'M4 11l8-7 8 7v9h-5v-6H9v6H4z', note:'M6 3h9l4 4v14H6zM14 3v5h5M9 12h7M9 16h5', book:'M5 4h12a2 2 0 0 1 2 2v14H7a2 2 0 0 1-2-2zM5 18a2 2 0 0 1 2-2h12M9 8h6', todo:'M4 4h16v16H4zM8 12l3 3 5-6', globe:'M12 3.500a8.500 8.500 0 1 0 0 17a8.500 8.500 0 1 0 0-17M3.500 12h17M12 3.500c-5 5-5 12 0 17M12 3.500c5 5 5 12 0 17', clip:'M19 11l-7.500 7.500a4 4 0 0 1-6-6L13 5a2.800 2.800 0 0 1 4 4l-7.500 7.500a1.300 1.300 0 0 1-2-2L14 8', undo:'M4 9h10a5 5 0 0 1 0 10H9M4 9l4-4M4 9l4 4', broom:'M14 3l-3 8M7 11h9l2 9H4zM8 20v-4M12 20v-4', cast:'M5 19v.01M5 12a7 7 0 0 1 7 7M5 5a14 14 0 0 1 14 14', pause:'M8 5v14M16 5v14', cpu:'M7 7h10v10H7zM10 10h4v4h-4zM9 3v4M15 3v4M9 17v4M15 17v4M3 9h4M3 15h4M17 9h4M17 15h4', cam:'M4 8h4l1.500-3h5L16 8h4v11H4zM12 10a3.500 3.500 0 1 0 0 7 3.500 3.500 0 0 0 0-7', lock:'M6 11h12v10H6zM8.500 11V8a3.500 3.500 0 0 1 7 0v3', phone:'M7 3h10v18H7zM11 18h2', bell:'M6 17V11a6 6 0 0 1 12 0v6l1.500 2h-15zM10 21h4', term:'M4 5h16v14H4zM7.500 9.500l3 2.500-3 2.500M12.500 15H16', power:'M12 3v9M7 6.500a7.500 7.500 0 1 0 10 0', box:'M4 8l8-4 8 4v8l-8 4-8-4zM4 8l8 4 8-4M12 12v8', users:'M9 11a3.500 3.500 0 1 0 0-7 3.500 3.500 0 0 0 0 7M2.500 20c0-4 3-6 6.500-6s6.500 2 6.500 6M16 4.500a3.500 3.500 0 0 1 0 6M18.500 14.500c2 .8 3 2.500 3 5.500', log:'M6 3h12v18H6zM9 8h6M9 12h6M9 16h4', ship:'M3 13h18l-2 6H5zM6 13V9h12v4M10 9V5h4v4', cloud:'M7 19a4.500 4.500 0 0 1-.5-9 6 6 0 0 1 11.500 1.500A3.800 3.800 0 0 1 17.500 19zM12 17v-6M9.500 13l2.500-2.500 2.500 2.500', info:'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18M12 11v5M12 8v.01' };
function ic(n) { const s = document.createElementNS('http://www.w3.org/2000/svg', 'svg'), p = document.createElementNS('http://www.w3.org/2000/svg', 'path');
  s.setAttribute('viewBox', '0 0 24 24'); s.setAttribute('aria-hidden', 'true'); p.setAttribute('d', P[n]); if (n === 'more') s.style.strokeWidth = 3.2; s.append(p); return s; }
const ib = (n, label, fn) => h('button', { className: 'ib', 'aria-label': label, on: { click: fn } }, ic(n));
const mem = { get(k, d) { try { const v = localStorage.getItem(k); return v == null ? d : JSON.parse(v); } catch (e) { return d; } }, /* False when the phone has no room for it. Copies of notes kept for reading give way first. */
  set(k, v) { const s = J(v); try { localStorage.setItem(k, s); return true; } catch (e) {} try { Object.keys(localStorage).filter(x => /^nc:[^:]+:n:/.test(x) && x !== k).forEach(x => localStorage.removeItem(x)); localStorage.setItem(k, s); return true; } catch (e) { return false; } } };
const plural = (n, a, b, c) => _n(n, a + '|' + b + '|' + c);
const files = n => _n(n, '{0} файл|{0} файла|{0} файлов');
const things = n => _n(n, '{0} объект|{0} объекта|{0} объектов');
function bytes(b) { if (b == null || b < 0) return ''; const u = [_t('Б'), _t('КБ'), _t('МБ'), _t('ГБ'), _t('ТБ')]; let i = 0; while (b >= 1024 && i < 4) { b /= 1024; i++; } return dec(i && b < 10 ? b.toFixed(1) : Math.round(b)) + ' ' + u[i]; }
function when(ms) { if (!(ms > 0)) return ''; const d = new Date(ms), n = new Date(), t = String(d.getHours()).padStart(2, '0') + ':' + String(d.getMinutes()).padStart(2, '0');
  if (d.toDateString() === n.toDateString()) return _t`сегодня, ${t}`;
  return d.getFullYear() === n.getFullYear() ? dayMon(d) + ', ' + t : dayMonYear(d); }
/* In a narrow row beside a name the day alone: in January a full date with the year took the room of the names. The year comes back when the month alone would mislead. */
const whenDay = ms => { if (!(ms > 0)) return ''; const d = new Date(ms), o = Date.now() - ms; return d.getFullYear() === new Date().getFullYear() || o > 0 && o < 300 * 864e5 ? dayMon(d) === dayMon(new Date()) && o < 864e5 ? _t('сегодня') : dayMon(d) : [d.getDate(), d.getMonth() + 1].map(x => String(x).padStart(2, '0')).join('.') + '.' + d.getFullYear(); };
/* With the year and the time, whatever the age: `when` leaves the time out of what is older than this year. */
const whenFull = ms => { if (!(ms > 0)) return ''; const d = new Date(ms); return dayMonYear(d) + ', ' + String(d.getHours()).padStart(2, '0') + ':' + String(d.getMinutes()).padStart(2, '0'); };
const base = p => p.slice(p.lastIndexOf('/') + 1), dirOf = p => p.slice(0, p.lastIndexOf('/'));
const ext = n => { const i = n.lastIndexOf('.'); return i > 0 ? n.slice(i + 1).toLowerCase() : ''; };
const KINDS = { img: [_t('Фото'), 'jpg jpeg png gif webp heic heif bmp tif tiff svg dng raw cr2 nef arw avif'], vid: [_t('Видео'), 'mp4 mkv avi mov m4v webm ts m2ts wmv flv 3gp mpg mpeg'],
  doc: [_t('Документы'), 'doc docx odt rtf txt md pages epub fb2 djvu ppt pptx odp log'], sheetc: [_t('Таблицы'), 'xls xlsx ods csv tsv numbers'], pdf: ['PDF', 'pdf'], aud: [_t('Музыка'), 'mp3 flac wav ogg m4a aac opus wma ape'], zip: [_t('Архивы'), 'zip rar 7z tar gz bz2 xz zst iso'] };
const kmap = {}; for (const k in KINDS) KINDS[k][1].split(' ').forEach(e => kmap[e] = k);
const kind = f => f.dir ? 'dir' : kmap[ext(f.name)] || ((f.mime || '').startsWith('image/') ? 'img' : (f.mime || '').startsWith('video/') ? 'vid' : 'other');
const kindName = k => k === 'dir' ? _t('Папки') : KINDS[k] ? KINDS[k][0] : _t('Прочее');

const E_AUTH = { 400: _t('Неверный логин или пароль.'), 401: _t('Учётная запись отключена.'), 402: _t('Этой учётной записи закрыт доступ к File Station.'), 403: _t('Нужен код двухфакторной проверки.'), 404: _t('Код не подошёл. Введите новый.'), 406: _t('Администратор требует включить двухфакторную проверку. Сделайте это в DSM.'), 407: _t('NAS заблокировал этот IP-адрес после неудачных попыток входа. Снимите блокировку в DSM: «Безопасность», «Защита».'), 408: _t('Срок действия пароля истёк. Смените его в DSM.'), 409: _t('Срок действия пароля истёк. Смените его в DSM.'), 410: _t('Нужно сменить пароль в DSM.'), 411: _t('Учётная запись временно заблокирована после неудачных попыток входа.') };
const E_FS = { 150: _t('NAS видит, что запросы приходят с разных адресов, и не пускает. Обычно помогает войти заново. Если повторяется (VPN, два подключения сразу), включите в DSM: «Безопасность», «Повысить совместимость с браузерами, пропуская проверку IP».'), 106: _t('Сеанс истёк. Войдите заново.'), 107: _t('Сеанс прерван другим входом. Войдите заново.'), 119: _t('Сеанс истёк. Войдите заново.'), 102: _t('На этом NAS нет нужного пакета или службы.'), 105: _t('Недостаточно прав для этого действия.'), 400: _t('NAS не принял параметры запроса.'), 402: _t('NAS занят. Повторите чуть позже.'), 407: _t('Действие запрещено правами доступа.'), 408: _t('Файл или папка не найдены. Возможно, их переместили.'), 411: _t('Том доступен только для чтения.'), 412: _t('Слишком длинное имя файла.'), 413: _t('Слишком длинное имя для зашифрованной папки.'), 414: _t('Такое имя уже занято.'), 415: _t('Превышена квота диска.'), 416: _t('На NAS закончилось место.'), 418: _t('Недопустимое имя или путь.'), 419: _t('Недопустимое имя файла.'), 421: _t('Файл занят другой программой.'), 1003: _t('В папке назначения уже есть файл с таким именем.'), 1100: _t('Папку создать не удалось. Проверьте права и имя.'), 1200: _t('Переименовать не удалось. Проверьте права и имя.'), 1805: _t('Файл с таким именем уже есть.'), 2001: _t('Создано слишком много ссылок. Удалите старые в File Station.') };
function err(e) { const s = String(e && e.message || e), i = s.indexOf(':'), c = i < 0 ? s : s.slice(0, i), v = i < 0 ? '' : s.slice(i + 1); if (c === 'im') return imErr(v);
  return ({ cam: E_CAM[v] || E_CAM.blind, auth: E_AUTH[v] || (/^49\d$/.test(v) ? _t('DSM ещё запускается и пока никого не впускает. Подождите минуту.') : 0) || _t`Войти не удалось, код DSM ${v}.`, dsm: E_FS[v] || _t`NAS вернул ошибку ${v}.`, othercert: _t`Сервер по адресу ${v.split(' ')[0]} показал сертификат, которому нельзя доверять. Он выдан для: ${v.split(' ')[2] || '?'}. Причина: ${v.split(' ')[1] === 'name' ? _t('имя не совпадает') : _t('цепочка не проверена')}.`, cert: _t('Сертификат NAS изменился. Выйдите и войдите снова, чтобы его проверить.'), host: _t('Адрес не найден. Проверьте имя и сеть.'), timeout: _t('NAS не отвечает. Проверьте сеть или VPN.'),
    maindup: _t('NAS с таким адресом и логином уже есть в списке.'), mainother: _t('По этому адресу отвечает другой NAS. Добавьте его отдельно: «Ваши NAS», «Добавить NAS».'), mainblind: _t('Не удалось сравнить этот NAS с прежним.'), refused: _t('NAS не принимает подключение. Проверьте адрес и порт.'), gone: _t('Файл на телефоне больше недоступен. Выберите его заново.'), tls: _t('Не удалось установить защищённое соединение. Возможно, это порт для http.'), redirect: _t`NAS перенаправляет на другой адрес: ${v}. Укажите его.`, busy: _t('NAS сейчас занят или перезагружается. Подождите минуту.'), quick: { noid: _t('QuickConnect не знает такого ID. Проверьте его в DSM: «Внешний доступ», «QuickConnect».'), none: _t('NAS через QuickConnect не нашёлся. Проверьте, что QuickConnect включён в DSM.'), ssh: _t('Через ретранслятор QuickConnect терминал не работает. Нужна домашняя сеть, прямой адрес или VPN.') }[v] || _t('QuickConnect ответил непонятно. Попробуйте позже.'), notdsm: _t('По этому адресу отвечает не DSM. Проверьте порт.'), storage: _t('На телефоне не хватает места.'), paused: _t('Ждём Wi-Fi или зарядку, как вы выбрали.'), plain: _t('Пароли и ключи отправляем только по https. Подключите NAS по адресу https.'), bigkey: _t('Файл слишком большой для ключа или сертификата.'), lock: _t('Проверка не пройдена.'), nolock: _t('Сначала включите на телефоне отпечаток или PIN-код.'), lan: _t('Подключите телефон к домашней сети Wi-Fi.'), github: _t('GitHub временно ограничил запросы. Повторите через час.'), nolist: _t('на GitHub списка пока нет. Действует встроенный.'), badlist: _t('Список на GitHub в незнакомой форме. Обновите Polka.'), noarc: _t('ARC Control не отвечает.'), arcfile: _t('Ответ пришёл в незнакомой форме. Обновите Polka.'), qb: { auth: _t('qBittorrent не принял логин или пароль. Это его собственная учётная запись, не DSM.'), ban: _t('qBittorrent временно заблокировал вход после неудачных попыток. Подождите или перезапустите его.'), deny: _t('qBittorrent отклонил запрос. Если он за прокси, проверьте в его настройках веб-интерфейса защиту от CSRF и проверку заголовка Host.'), none: _t('По этому адресу отвечает не qBittorrent. Проверьте порт.'), have: _t('qBittorrent не принял загрузку: возможно, она уже есть в списке.'), bad: _t('Это не торрент-файл.'), unset: _t('qBittorrent не подключён.'), nohome: NOHOME(), away: _t('qBittorrent подключён без шифрования, а Polka сейчас не видит по этому адресу ваш NAS. Пароль не отправлен. Подключитесь к домашней сети или через VPN.') }[v] || _t`qBittorrent вернул ошибку ${v}.`, tv: _t`Телевизор отказался показывать, код ${v}. Возможно, он не знает этот формат.`, notv: _t('Видео с телефона на телевизор пока не идёт. Сначала загрузите его на NAS.'), tvaway: _t('Телевизор ответил, но не забрал файл с телефона. Если на телефоне включён VPN, выключите его или разрешите ему доступ к домашней сети. Проверьте и то, что телефон не в гостевой сети Wi-Fi.'), cast: _t('Телевизор не запустил показ. Включите его экран и попробуйте ещё раз.'), castfile: _t('Телевизор не смог открыть этот файл: такой формат он не показывает.'), big: _t('Файл слишком большой для этого действия.'), notimage: _t('Телефон не смог прочитать эту картинку.'), permission: _t('Нет доступа к фото телефона. Разрешите его в настройках приложения.'), paired: _t('Эта папка уже связана.'), folder: _t('Папка на телефоне недоступна.'), many: _t('Слишком много удалений сразу.'), net: _t('Соединение прервалось. Повторите попытку.') })[c] || _t`Что-то пошло не так (${s}).`; }

let tt; function toast(m) { $('#toast').replaceChildren(h('div', null, m)); clearTimeout(tt); tt = setTimeout(() => $('#toast').replaceChildren(), 3800); }

/* ---- state ---- */
const S = { signed: false, list: [], pves: [], cur: '', url: '', user: '', name: '', backup: {}, tab: 'nas', path: '', items: [], load: null, fail: '', filter: '', q: null, found: null, sel: null, tr: [], act: 0, up: null, dark: false, scroll: {} };
const DEF = { by: 'name', dir: 1 };
const sortFor = p => mem.get('sort:' + p, null) || mem.get('sort', DEF);

/* ---- sorting and grouping: the grouping always follows the sort ---- */
/* A name in the quotation marks of this language. */
const quo = s => _t`«${s}»`;
const coll = new Intl.Collator(LANG, { numeric: true, sensitivity: 'base' });
const SORT = { name: [_t('Имя'), _t('от А до Я'), _t('от Я до А')], date: [_t('Дата'), _t('сначала старые'), _t('сначала новые')], size: [_t('Размер'), _t('сначала маленькие'), _t('сначала большие')], kind: [_t('Тип'), _t('от А до Я'), _t('от Я до А')] };
const sortLabel = s => SORT[s.by][0] + ': ' + SORT[s.by][s.dir > 0 ? 1 : 2];
function sorted(list, s) {
  const key = { name: () => 0, date: (a, b) => a.mtime - b.mtime, size: (a, b) => a.size - b.size, kind: (a, b) => coll.compare(kindName(kind(a)), kindName(kind(b))) || coll.compare(ext(a.name), ext(b.name)) }[s.by];
  return list.slice().sort((a, b) => (b.dir ? 1 : 0) - (a.dir ? 1 : 0) || (a.dir && s.by === 'size' ? 0 : s.dir * key(a, b)) || (s.by === 'name' ? s.dir : 1) * coll.compare(a.name, b.name));
}
function groupOf(f, s) {
  if (s.by === 'name') return ''; if (f.dir) return _t('Папки');
  if (s.by === 'kind') return kindName(kind(f));
  if (s.by === 'size') return f.size < 0 ? _t('Размер неизвестен') : f.size >= 2 ** 30 ? _t('Больше 1 ГБ') : f.size >= 1e8 ? _t('От 100 МБ до 1 ГБ') : f.size >= 1e7 ? _t('От 10 до 100 МБ') : f.size >= 2 ** 20 ? _t('От 1 до 10 МБ') : _t('Меньше 1 МБ');
  if (!(f.mtime > 0)) return _t('Дата неизвестна');
  const d = new Date(f.mtime), n = new Date(), day = daysAgo(f.mtime);
  return day <= 0 ? _t('Сегодня') : day === 1 ? _t('Вчера') : day < 7 ? _t('На этой неделе') : d.getFullYear() === n.getFullYear() ? month(d) : monthYear(d);
}

/* ---- shared list ---- */
const pdfPic = (f, big) => '/pdf?s=' + (big ? 'large' : 'small') + '&t=' + f.mtime + '&n=' + f.size + '&p=' + encodeURIComponent(f.path);
const pdfQ = []; let pdfBusy = false;
const pdfNext = () => { if (pdfBusy) return; let i; while ((i = pdfQ.shift()) && !i.isConnected); if (!i) return; pdfBusy = true; const end = () => { pdfBusy = false; pdfNext(); }; i.addEventListener('load', end, { once: true }); i.addEventListener('error', end, { once: true }); i.src = i._src; };
const pdfIo = new IntersectionObserver(es => { es.forEach(e => { const i = e.target, k = pdfQ.indexOf(i); if (e.isIntersecting) { if (!i.src && k < 0) pdfQ.push(i); } else if (k >= 0) pdfQ.splice(k, 1); }); pdfNext(); });
function glyph(f, mid) {
  const g = h('span', { className: 'gl' }), k = kind(f);
  if (f.dir) g.append(h('span', { className: 'dir' }));
  else { g.append(h('span', { className: 'leaf', style: { '--c': 'var(--' + k + ')' } }, ext(f.name).slice(0, 4)));
    if ((k === 'img' || k === 'vid' || k === 'pdf' && f.path && f.size > 0 && !f.off) && (f.id || f.path)) { const i = h('img', { alt: '', loading: 'lazy', on: { error: () => i.remove() } });
      if (k === 'pdf') { i.removeAttribute('loading'); i.style.opacity = 0; i._src = pdfPic(f); i.addEventListener('load', () => { i.style.opacity = 1; }); pdfIo.observe(i); } else i.src = f.id ? '/local?id=' + f.id : '/thumb?s=' + (mid ? 'medium' : 'small') + '&t=' + f.mtime + '&p=' + encodeURIComponent(f.path) + (k === 'vid' ? '&v=1' : ''); g.append(i); if (k === 'vid') g.append(h('span', { className: 'pl' }, ic('play'))); } }
  return g;
}
const tick = on => h('span', { className: 'tick' + (on ? ' on' : '') }, ic('check'));
let held = false; // a long press redraws the list under the finger, so the click that follows must be ignored wherever it lands
document.addEventListener('pointerdown', () => { held = false; }, true);
/* o: sort, grid (tiles), cards (folders as cards; files too, with a big picture, where most of them are photos and films, otherwise as rows), neither: narrow rows, key(f), sel (Set or null), tap(f), hold(f), more(f), sub(f) */
function drawList(list, o) {
  const box = h('div'); let at = 0, last = null, wrap = box; const max = list.reduce((m, f) => f.dir ? m : Math.max(m, f.size), 1), count = {}; let boxed = false; const files_ = list.filter(f => !f.dir), album = o.cards && !o.sub && files_.length > 0 && files_.filter(f => /^(img|vid)$/.test(kind(f))).length * 2 > files_.length;
  list.forEach(f => { const g = groupOf(f, o.sort); count[g] = (count[g] || 0) + 1; });
  const end = h('div', { className: 'pad' });
  const one = f => {
    const on = o.sel && o.sel.has(o.key(f)); let timer, x, y;
    const press = { pointerdown(e) { if (!o.hold) return; x = e.clientX; y = e.clientY; timer = setTimeout(() => { held = true; o.hold(f); }, 450); },
      pointermove(e) { if (Math.abs(e.clientX - x) + Math.abs(e.clientY - y) > 10) clearTimeout(timer); }, pointerup() { clearTimeout(timer); }, pointercancel() { clearTimeout(timer); }, contextmenu(e) { e.preventDefault(); if (e.pointerType === 'mouse' && o.more && !o.sel) { clearTimeout(timer); o.more(f); } }, dblclick() { if (o.open) o.open(f); },
      click() { if (held) { held = false; return; } o.tap(f); }, keydown(e) { if (e.target === e.currentTarget && (e.key === 'Enter' || e.key === ' ')) { e.preventDefault(); o.tap(f); } } };
    const meta = o.sub ? o.sub(f) : [f.dir ? '' : h('b', null, bytes(f.size)), when(f.mtime)];
    const p = { role: o.sel ? 'checkbox' : 'button', tabIndex: 0, 'aria-label': f.name + (f.dir ? _t(', папка') : ', ' + bytes(f.size)), 'aria-checked': o.sel ? String(!!on) : null, on: press, 'data-k': o.key(f) };
    if (o.grid) return h('div', { ...p, className: 'cell' + (on ? ' sel' : '') }, glyph(f, true), h('span', { className: 'nm' }, f.name), h('span', { className: 'mt' }, f.dir ? '' : bytes(f.size)), o.sel && tick(on));
    if (o.cards && f.dir && !o.sub) return h('div', { ...p, className: 'box' + (on ? ' sel' : '') }, h('span', { className: 'txt' }, h('span', { className: 'nm' }, f.name), h('span', { className: 'mt' }, !f.off && offOf(f.path) ? _t('На телефоне') : when(f.mtime).split(',')[0])), o.sel ? tick(on) : o.more && h('button', { className: 'ib', 'aria-label': _t`Действия: ${f.name}`, on: { click: e => { e.stopPropagation(); o.more(f); }, pointerdown: e => e.stopPropagation() } }, ic('more')));
    if (album && !f.dir) return h('div', { ...p, className: 'box med' + (on ? ' sel' : '') }, glyph(f, true), h('span', { className: 'txt' }, h('span', { className: 'nm' }, f.name), h('span', { className: 'mt' }, meta)), o.sel ? tick(on) : o.more && h('button', { className: 'ib', 'aria-label': _t`Действия: ${f.name}`, on: { click: e => { e.stopPropagation(); o.more(f); }, pointerdown: e => e.stopPropagation() } }, ic('more')));
    const lean = f.dir && !o.sub; // a folder needs one line, so that many of them fit on the screen
    return h('div', { ...p, className: 'row' + (o.sub || o.cards ? '' : lean ? ' dirr' : ' filer') + (on ? ' sel' : '') }, glyph(f), h('span', { className: 'txt' }, h('span', { className: 'nm' }, f.name), h('span', { className: 'mt' }, lean ? !f.off && offOf(f.path) ? _t('На телефоне') : whenDay(f.mtime) : meta),
      o.sort.by === 'size' && !f.dir && f.size / max >= 0.01 && h('span', { className: 'weigh', style: { width: Math.max(1, f.size / max * 100) + '%' } })),
      o.sel ? tick(on) : o.more && h('button', { className: 'ib', 'aria-label': _t`Действия: ${f.name}`, on: { click: e => { e.stopPropagation(); o.more(f); }, pointerdown: e => e.stopPropagation() } }, ic('more')));
  };
  const more = n => { const stop = Math.min(list.length, at + n);
    for (; at < stop; at++) { const f = list[at], g = groupOf(f, o.sort);
      const b = o.cards && !o.sub && (f.dir ? 1 : album ? 2 : 0) || 0; if (g !== last || !at || b !== boxed) { const same = g === last && at; boxed = b; last = g; if (g && !same) box.append(h('div', { className: 'group' }, g, h('span', null, count[g]))); wrap = box; if (b) box.append(wrap = h('div', { className: 'boxes' + (b === 2 ? ' meds' : '') })); if (o.grid) box.append(wrap = h('div', { className: 'grid' })); }
      wrap.append(one(f)); } };
  more(120);
  const root = h('div', null, box, end);
  if (at < list.length) { const io = new IntersectionObserver(es => { if (es[0].isIntersecting) { more(200); if (at >= list.length) io.disconnect(); } }, { rootMargin: '1500px' }); io.observe(end); }
  root.fill = n => more(Math.max(0, n - at)); return root;
}

/* ---- sheets (a stack, so the Back button closes the top one) ---- */
const layers = [];
/* A mark set in a text outlives the page it was on: Android goes on showing its bar with "Copy" over everything. So it is taken off whenever a page opens, closes or changes. */
function unmark() { const s = getSelection(); if (!S.marked && (!s || s.isCollapsed)) return; if (s) s.removeAllRanges(); const a = document.activeElement; if (S.marked && a && a !== document.body) a.blur(); if (S.marked) { S.marked = false; native('unmark').catch(() => {}); } }
['push', 'splice'].forEach(n => { layers[n] = function (...a) { unmark(); queueMicrotask(cover); queueMicrotask(subBack); return Array.prototype[n].apply(this, a); }; });
/* What lies under a page is hidden for good, not only covered: while a page comes in or the keyboard changes the height, the phone shows for a moment whatever is there. Hidden this way it keeps its place in the list. */
function cover() { const p = layers.map(l => l.el).filter(e => e && e.classList && e.classList.contains('spage') && !(D.wide && (e.classList.contains('master') || e.classList.contains('finder')))), top = p[p.length - 1], at = top ? layers.findIndex(l => l.el === top) : -1; $('#app').classList.toggle('under', !!top && !D.wide); layers.forEach((l, i) => { if (l.el && l.el.classList) l.el.classList.toggle('under', i < at && (!D.wide || p.includes(l.el))); }); pageBar(); }
/* ---- room on the screen: a rail and two panes when there is width for them ---- */
const D = { wide: false, low: false, fold: false, desk: false, rail: 0, split: 0, tall: {} };
const wide = () => D.wide, SIDES = ['files', 'notes', 'transfers'];
function measure() { const W = innerWidth, r = document.documentElement; D.tall[W] = Math.max(D.tall[W] || 0, innerHeight); const H = D.tall[W]; // the keyboard takes height away, which must not change the layout
  const was = D.key; D.wide = W >= 600; D.low = D.wide && H < 480; D.fold = D.wide && !D.low && W < 1100 && W / H > .78 && W / H < 1.3; D.desk = W >= 1000 && !D.low && !D.fold; D.rail = D.low ? 68 : 88;
  D.split = Math.round(D.fold ? W / 2 : D.low ? D.rail + (W - D.rail) * .46 : D.desk && S.tab === 'files' && !S.up && W2.on ? D.rail + (W - D.rail) / 2 : D.desk && S.tab === 'files' && !S.up ? W - 400 : D.rail + Math.min((W - D.rail) * .5, Math.max(340, (W - D.rail) * .42))); // on a foldable the panes meet exactly at the hinge
  for (const k of ['wide', 'low', 'fold', 'desk']) r.classList.toggle(k, D[k]); r.style.setProperty('--rail', D.wide ? D.rail + 'px' : '0px'); r.style.setProperty('--split', D.wide ? D.split + 'px' : '0px'); D.key = [D.wide, D.low, D.fold, D.desk].join(); if (was !== D.key) cover(); return was !== D.key; }
let from = null; // the page the last touch was on: it decides whether a new page opens over it or takes the right pane
const pageOf = e => { const s = e && e.closest && e.closest('.shade'); if (s) return s._from; const p = e && e.closest && e.closest('.spage,.tpage'); return p ? layers.find(l => l.el === p || l.page === p) || null : null; };
['pointerdown', 'keydown'].forEach(n => document.addEventListener(n, e => { from = pageOf(e.target); }, true));
/* Closes everything above the given depth. False when a page wants to ask first (unsaved scans): its question is then on the screen. */
function shut(k) { while (layers.length > k) { const l = layers[layers.length - 1]; l.close(); if (layers.includes(l)) return false; } return true; }
/* A page with unsaved work is left under the new one. */
function dock(api) { if (D.wide) { const k = (from ? layers.indexOf(from) : -1) + 1; let l; while (layers.length > k && !((l = layers[layers.length - 1]).dirty && l.dirty()) && shut(layers.length - 1)); } layers.push(api); }
const closeAll = () => { subFrom = null; return shut(0); };
/* Rows of a sheet to be dragged by the handles; the arrow keys do the same. face(x): what a row holds, keep(l): the new order. */
function dragList(s, face, name, keep) {
  const box = h('div', { className: 'cord' }), of = new Map(), rows = () => [...box.children];
  const names = () => rows().forEach((r, i, l) => r.lastChild.setAttribute('aria-label', _t`Переместить: ${name(of.get(r))}, место ${i + 1} из ${l.length}`)), done = () => keep(rows().map(r => of.get(r)));
  const line = c => { const grab = h('button', { className: 'grab' }, ic('drag')), r = h('div', { className: 'cor' }, face(c), grab); of.set(r, c); let y = null, was = null;
    const slide = to => { let d = to - y, n; while ((n = r.nextElementSibling) && d > n.offsetHeight / 2) { r.before(n); y += n.offsetHeight; d = to - y; } while ((n = r.previousElementSibling) && d < -n.offsetHeight / 2) { r.after(n); y -= n.offsetHeight; d = to - y; } r.style.transform = 'translateY(' + d + 'px)'; };
    const drop = e => { if (y == null) return; y = null; r.classList.remove('held'); r.style.transform = ''; if (e.type === 'pointercancel') { box.replaceChildren(...was); return names(); } if (rows().some((x, i) => x !== was[i])) done(); };
    grab.addEventListener('pointerdown', e => { if (y != null || e.button) return; e.preventDefault(); y = e.clientY; was = rows(); grab.setPointerCapture(e.pointerId); r.classList.add('held'); });
    grab.addEventListener('pointermove', e => { if (y == null) return; const b = s.box.getBoundingClientRect(), t = s.box.scrollTop; s.box.scrollTop += e.clientY > b.bottom - 50 ? 12 : e.clientY < b.top + 50 ? -12 : 0; y -= s.box.scrollTop - t; slide(e.clientY); });
    grab.addEventListener('pointerup', drop); grab.addEventListener('pointercancel', drop);
    grab.addEventListener('keydown', e => { const n = e.key === 'ArrowUp' ? r.previousElementSibling : e.key === 'ArrowDown' ? r.nextElementSibling : null; if (!n) return; e.preventDefault(); if (e.key === 'ArrowUp') r.after(n); else r.before(n); done(); const g = rows().find(x => of.get(x) === c); if (g) g.lastChild.focus(); });
    return r; };
  return { box, set(l) { of.clear(); box.replaceChildren(...l.map(line)); names(); } };
}
function sheet(build, onclose) {
  const box = h('div', { className: 'sh', role: 'dialog', 'aria-modal': 'true' }), body = h('div', { className: 'shb' }), grip = h('div', { className: 'grip', 'aria-hidden': 'true' }); box.append(grip, body);
  const shade = h('div', { _from: null, className: 'shade', on: { click: e => { if (e.target === shade) api.close(); } } }, box);
  const api = { box: body, el: shade, close(v) { const i = layers.indexOf(api); if (i < 0) return; layers.splice(i, 1); shade.classList.add('bye'); setTimeout(() => shade.remove(), 170); if (onclose) onclose(v); }, set(...k) { body.replaceChildren(...k.flat(Infinity).filter(Boolean)); } };
  let y0 = null, dy = 0; // drag the grip down to dismiss
  grip.addEventListener('pointerdown', e => { y0 = e.clientY; dy = 0; grip.setPointerCapture(e.pointerId); });
  grip.addEventListener('pointermove', e => { if (y0 != null) { dy = Math.max(0, e.clientY - y0); box.style.transform = 'translateY(' + dy + 'px)'; } });
  const up = () => { if (y0 == null) return; y0 = null; if (dy > 90) api.close(); else box.style.transform = ''; }; grip.addEventListener('pointerup', up); grip.addEventListener('pointercancel', up);
  $('#toast').replaceChildren(); shade._from = from; layers.push(api); $('#layer').append(shade); build(api); return api;
}
/* Refreshing is a pull of the page. The button stays for a mouse and for those who listen to the screen: they have nothing to pull with. */
const again = fn => { const b = ib('redo', _t('Обновить'), fn); b.classList.add('again'); return b; };
for (const n of ['pointermove', 'pointerdown']) document.addEventListener(n, e => { const m = e.pointerType === 'mouse', c = document.documentElement.classList; if (c.contains('mouse') !== m) c.toggle('mouse', m); }, { passive: true, capture: true });
const opt = (icon, name, sub, fn, cls = '') => h('button', { className: 'opt ' + cls, on: { click: fn } }, icon && ic(icon), h('span', null, name, sub && h('small', null, sub)));
const ask = (title, text, go, cls = 'go') => new Promise(r => sheet(s => s.set(h('h2', null, title), text && h('p', null, text), h('div', { className: 'btns' }, h('button', { className: 'btn', on: { click: () => s.close(false) } }, _t('Отмена')), h('button', { className: 'btn ' + cls, on: { click: () => s.close(true) } }, go))), v => r(!!v)));
const askName = (title, value, go, label = _t('Имя')) => new Promise(r => sheet(s => {
  const i = h('input', { value, autocapitalize: 'off', 'aria-label': label }), bad = h('div', { className: 'warn bad', hidden: true });
  const ok = () => { const v = i.value.trim(); if (!v || /[\\/:*?"<>|]/.test(v)) { bad.textContent = v ? _t('Уберите из имени символы \\ / : * ? " < > |') : _t('Введите имя.'); bad.hidden = false; return; } s.close(v); };
  s.set(h('h2', null, title), h('form', { on: { submit: e => { e.preventDefault(); ok(); } } }, h('label', { className: 'f' }, label, i), bad, h('div', { className: 'btns' }, h('button', { type: 'button', className: 'btn', on: { click: () => s.close() } }, _t('Отмена')), h('button', { type: 'submit', className: 'btn go' }, go))));
  i.focus(); const d = value.lastIndexOf('.'); i.setSelectionRange(0, d > 0 ? d : value.length);
}, v => r(v || null)));
function sortSheet(cur, apply, perFolder) {
  sheet(s => { const draw = () => s.set(h('h2', null, _t('Сортировка')),
    Object.keys(SORT).map(k => h('button', { className: 'opt' + (cur.by === k ? ' on' : ''), 'aria-pressed': String(cur.by === k), on: { click: () => { cur = { by: k, dir: k === 'date' || k === 'size' ? -1 : 1 }; apply(cur); draw(); } } }, h('span', null, SORT[k][0]), cur.by === k && ic('check'))),
    h('div', { className: 'seg' }, [1, -1].map(d => h('button', { className: cur.dir === d ? 'on' : '', 'aria-pressed': String(cur.dir === d), on: { click: () => { cur = { ...cur, dir: d }; apply(cur); draw(); } } }, SORT[cur.by][d > 0 ? 1 : 2]))),
    perFolder && h('button', { className: 'opt', on: { click: () => { perFolder(cur); s.close(); toast(_t('Теперь так сортируются все папки')); } } }, h('span', null, _t('Применить ко всем папкам'), h('small', null, _t('Иначе порядок запомнится только для этой')))),
    h('button', { className: 'btn go wide', on: { click: () => s.close() } }, _t('Готово'))); draw(); });
}

/* ---- DSM operations ---- */
const row = f => ({ path: f.path, name: f.name, dir: !!f.isdir, size: f.additional && f.additional.size || 0, mtime: (f.additional && f.additional.time && f.additional.time.mtime || 0) * 1000, vol: f.additional && f.additional.volume_status });
async function listDir(p) {
  if (!p) return (await FS('List', 2, 'list_share', { additional: ['time', 'volume_status'] })).shares.map(row);
  return (await FS('List', 2, 'list', { folder_path: J(p), limit: 0, additional: ['size', 'time'] })).files.map(row);
}
/* The beat comes from Android while a long work goes on: out of sight the page's own clock may tick once a minute. */
const WAITS = new Set(), wait = ms => new Promise(r => { const w = { at: Date.now() + ms, go() { clearTimeout(t); WAITS.delete(w); r(); } }, t = setTimeout(() => w.go(), ms); WAITS.add(w); });
const waitsDue = () => [...WAITS].forEach(w => { if (Date.now() >= w.at) w.go(); });
/* Long server-side jobs: copy, move, delete. The window may be put away, then the strip above the bar shows how far it is. */
const TASKS = []; TASKS.late = 2000; /* what is over sooner does not blink outside the app */
/* What to say beside the bar: DSM counts bytes for copying and moving, for other jobs it tells only the share. */
function taskSay(t, brief) { const l = []; if (brief && t.speed > 0) { /* the ring beside it has the share */ } else if (t.all > 0) l.push(_t`${bytes(Math.min(t.done, t.all))} из ${bytes(t.all)}`); else if (t.pc > 0) l.push(Math.floor(t.pc) + ' %'); if (t.speed > 0) { l.push(_t`${bytes(t.speed)}/с`); const s = (t.all - t.done) / t.speed; if (t.all > t.done && s < 864e3) l.push(_t`осталось ${s < 60 ? _t`${Math.max(5, Math.ceil(s / 5) * 5)} с` : s < 3600 ? _t`${Math.round(s / 60)} мин` : _t`${Math.floor(s / 3600)} ч ${Math.round(s % 3600 / 60)} мин`}`); } return l.join(', '); }
/* The speed of the last ten seconds, so that it does not jump at every answer. */
function taskPace(t, d, now) { t.pc = Math.max(0, Math.min(100, num(d.progress) * 100)); const n = num(d.processed_size), a = num(d.total); if (d.processed_size == null || !(a > 0)) return; t.done = n; t.all = a; const p = t.pts; if (p.length && n < p[p.length - 1][1]) p.length = 0; p.push([now, n]); while (p.length > 2 && now - p[1][0] > 1e4) p.shift(); const dt = now - p[0][0]; t.speed = dt >= 1500 ? (n - p[0][1]) / dt * 1000 : 0; }
const TASKEND = { [_t('Копируем')]: _t('Скопировано'), [_t('Перемещаем')]: _t('Перемещено'), [_t('Удаляем')]: _t('Удалено'), [_t('Распаковываем')]: _t('Распаковано'), [_t('Очищаем')]: _t('Корзина пуста') };
async function task(name, ver, params, title, secret) {
  const j = await (secret ? fsSafe : FS)(name, ver, 'start', params), id = J(j.taskid), t = { title, nas: S.cur, t0: Date.now(), pc: 0, done: 0, all: 0, speed: 0, pts: [], view: null, stop: false }; let d = {}, miss = 0, end = null;
  const show = () => { if (t.bar) { t.bar.style.width = t.pc + '%'; t.say.textContent = taskSay(t); } };
  t.open = () => { if (t.view && layers.includes(t.view)) return; t.view = sheet(x => { x.set(h('h2', null, title), h('div', { className: 'bar' }, t.bar = h('i', { style: { width: '0%' } })), t.say = h('p', { className: 'tsay', role: 'status' }), h('div', { className: 'btns' }, h('button', { className: 'btn', on: { click: () => { t.stop = true; } } }, _t('Остановить')), h('button', { className: 'btn', on: { click: () => x.close() } }, _t('Свернуть')))); show(); }, () => jobDraw()); jobDraw(); };
  const timer = setTimeout(t.open, 700); TASKS.push(t);
  try { for (;;) { if (S.cur !== t.nas) { end = [true, title, _t('NAS продолжает сам')]; return false; } // what is asked now goes to another NAS
    if (t.stop) { await FS(name, ver, 'stop', { taskid: id }); toast(_t('Остановлено')); end = [false, title, _t('Остановлено')]; return false; }
    try { d = await FS(name, ver, 'status', { taskid: id }); miss = 0; } catch (e) { if (!NETERR.includes(e) || ++miss > 20) throw e; await wait(2000); continue; } // the NAS goes on working while the phone changes networks
    if (d.error) throw 'dsm:' + (d.error.code || d.error); if (d.finished) { end = [true, TASKEND[title] || _t('Готово'), t.all > 0 ? bytes(t.all) : '']; return true; }
    taskPace(t, d, Date.now()); show(); jobDraw(); if (Date.now() - t.t0 > TASKS.late) doingTell(); await wait(t.pts.length > 20 ? 1000 : 400); } }
  catch (e) { end = [false, title, err(e)]; throw e; }
  finally { clearTimeout(timer); TASKS.splice(TASKS.indexOf(t), 1); if (t.view && layers.includes(t.view)) t.view.close(); jobDraw(); doingEnd(...end, 'file'); }
}
let loadId = 0, slide = '';
/* The place in a folder. While it is still being read there is nothing to scroll, and that must not pass for its top. */
const placeKeep = () => { const l = $('#list'); if (l && !S.load && !S.skel) S.scroll[S.path] = l.scrollTop; };
async function go(p, keep) {
  if (!keep && p !== S.path) slide = p.startsWith(S.path) ? 'fwd' : 'rew';
  if (!keep) { placeKeep(); if (slide === 'fwd') delete S.scroll[p]; /* a folder one goes into opens at its top, one goes back to where one was */ S.filter = ''; S.items = []; }
  S.look = null; S.off = false; S.fnet = false; S.path = p; S.sel = null; S.q = null; S.found = null; S.fail = ''; S.load = !keep; const my = ++loadId; draw();
  try { const l = await listDir(p); if (my !== loadId) return; S.items = l; } catch (e) { if (my !== loadId) return; if (denied(e)) return drawLogin(err(e));
    const o = comes(e) ? await offBrowse(p) : null; if (my !== loadId) return; S.fnet = comes(e); if (o) { S.items = o; S.off = true; S.load = false; return draw(); }
    if (keep) toast(err(e)); else S.fail = err(e); }
  S.load = false; draw();
}
const reload = () => go(S.path, true);
const writable = () => !!S.path && !S.off;

async function doDelete(l) {
  const n = l.length === 1 ? quo(l[0].name) : things(l.length);
  if (isDsm() && !await ask(_t`Удалить ${n}?`, _t('Если для общей папки включена корзина DSM, файлы попадут туда. Если нет, восстановить их не получится.'), _t('Удалить'), 'del')) return;
  try { if (await (isAny() ? anyDelete(l, n) : /* ANY */ task('Delete', 2, { path: l.map(f => f.path), recursive: true, accurate_progress: true }, _t('Удаляем')))) { toast(_t('Удалено')); const o = favs(), n = o.filter(x => !(x.k === 'dir' || x.k === 'file') || !l.some(f => x.p === f.path || x.p.startsWith(f.path + '/'))); if (n.length < o.length) favSave(n); } } catch (e) { toast(err(e)); } reload();
}
async function doMove(l, move) {
  const to = await chooseDir(move ? _t('Куда переместить') : _t('Куда скопировать'), move ? _t('Переместить сюда') : _t('Скопировать сюда'), S.path); if (to == null) return;
  if (l.some(f => f.dir && (to + '/').startsWith(f.path + '/'))) return toast(_t('Папку нельзя поместить в неё саму'));
  if (l.some(f => dirOf(f.path) === to)) return toast(_t('Файлы уже лежат в этой папке'));
  try { const have = new Set((await listDir(to)).map(f => f.name.toLowerCase())), hit = l.filter(f => have.has(f.name.toLowerCase())); let over = false;
    if (hit.length) { over = await ask(_t('Такие имена уже есть'), _t`В папке назначения уже есть: ${hit.slice(0, 3).map(f => f.name).join(', ')}${hit.length > 3 ? _t` и ещё ${hit.length - 3}` : ''}.`, _t('Заменить'), 'del'); if (!over) return; }
    if (await task('CopyMove', 3, { path: l.map(f => f.path), dest_folder_path: J(to), overwrite: over, remove_src: move }, move ? _t('Перемещаем') : _t('Копируем'))) toast(move ? _t`Перемещено в «${base(to)}»` : _t`Скопировано в «${base(to)}»`), move && l.forEach(f => favMoved(f.path, to + '/' + f.name)); } catch (e) { toast(err(e)); }
  reload();
}
async function doRename(f) { const n = await askName(_t('Переименовать'), f.name, _t('Переименовать')); if (!n || n === f.name) return; try { await FS('Rename', 2, 'rename', { path: [f.path], name: [n] }); toast(_t('Переименовано')); favMoved(f.path, dirOf(f.path) + '/' + n); } catch (e) { toast(err(e)); } reload(); }
async function doMkdir(p) { const n = await askName(_t('Новая папка'), '', _t('Создать')); if (!n) return null; try { await FS('CreateFolder', 2, 'create', { folder_path: [p], name: [n] }); toast(_t('Папка создана')); return p + '/' + n; } catch (e) { toast(err(e)); return null; } }
/* At home DSM may build the link from the home address, which is useless to anyone outside. */
function outside(u) { try { const a = new URL(u), p = S.list.find(x => x.id === S.cur) || {}; if (p.home && a.hostname === new URL(p.home).hostname || /\.quickconnect\.(to|cn)$/i.test(a.hostname)) return new URL(p.url).origin + a.pathname + a.search; } catch (e) {} return u; }
function doLink(f) {
  let days = 7, pw = '';
  sheet(s => { const btn = h('button', { className: 'btn go' }, _t('Создать ссылку')), bad = h('div', { className: 'warn bad', role: 'alert', hidden: true }), draw = () => s.set(h('h2', null, _t`Ссылка на «${f.name}»`), h('p', null, _t('Откроется у любого, у кого есть ссылка и доступ к адресу NAS.')),
    h('div', { className: 'seg' }, [[1, _t('На день')], [7, _t('На неделю')], [30, _t('На месяц')], [0, _t('Без срока')]].map(([d, t]) => h('button', { className: d === days ? 'on' : '', on: { click: () => { days = d; draw(); } } }, t))),
    h('label', { className: 'f' }, _t('Пароль'), h('input', { value: pw, maxLength: 16, autocapitalize: 'off', autocomplete: 'off', spellcheck: false, placeholder: _t('Можно оставить пустым'), on: { input: e => pw = e.target.value.trim() } })), bad, h('div', { className: 'btns' }, h('button', { className: 'btn', on: { click: () => { s.close(); linksPage(); } } }, _t('Все ссылки')), btn));
    btn.onclick = async () => { btn.disabled = true; bad.hidden = true; const p = { path: J(f.path) }; if (days) { const d = new Date(Date.now() + days * 864e5); p.date_expired = J(d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0')); } if (pw) p.password = J(pw);
      try { const l = (await (pw ? fsSafe : FS)('Sharing', 3, 'create', p)).links[0]; if (l.error) throw 'dsm:' + l.error; s.close(); linkReady(outside(l.url), pw); } catch (e) { btn.disabled = false; bad.textContent = err(e); bad.hidden = false; } }; draw(); });
}
const spec = f => f.rec ? { name: f.name, rec: f.rec } : f.space ? { space: f.space, unit: f.unit, key: f.key, name: f.name, size: f.size } : { path: f.path, name: f.name, dir: f.dir, size: f.size };
const give = async (m, l) => { if (l.some(f => f.thin)) await named(l); return native(m, { items: l.map(spec) }); };
/* What opens a film: '' the player of Polka, a package, or '?' to be asked each time. Before 8.37 there was only a switch for VLC. */
const PVLC = 'org.videolan.vlc', players = () => S.players || [], hasPlayer = p => players().some(x => x.p === p), playerSet = () => { const v = mem.get('player', null); return v !== null ? v : hasPlayer(PVLC) && mem.get('vlc', true) ? PVLC : ''; };
const playerName = v => v === '' ? _t('Плеер Polka') : v === '?' ? _t('Спрашивать каждый раз') : (players().find(x => x.p === v) || {}).n || _t('Не найден на телефоне');
const playerPick = (title, note, v, ask_) => new Promise(done => sheet(s => { const row = (k, n, d) => h('button', { className: 'opt', 'aria-pressed': v == null ? null : String(k === v), on: { click: () => s.close(k) } }, ic(k === v ? 'check' : k === '?' ? 'info' : 'play'), h('span', null, n, d && h('small', null, d))); s.set(h('h2', null, title), note && h('p', null, note), h('div', { className: 'opts' }, row('', _t('Плеер Polka'), _t('Открывается сразу, но знает не все форматы')), players().map(x => row(x.p, x.n, '')), ask_ && players().length > 0 && row('?', _t('Спрашивать каждый раз'), '')), !players().length && h('p', null, _t('Других плееров на телефоне не нашлось. Подойдут VLC, mpv, MX Player, Just Player, Next Player.'))); }, k => done(typeof k === 'string' ? k : null)));
async function playerSheet() { S.players = await native('players').catch(() => players()); const k = await playerPick(_t('Чем открывать видео'), _t('Сторонний плеер получает временную ссылку на одно это видео. Другим приложениям она не передаётся.'), playerSet(), true); if (k !== null) { mem.set('player', k); toast(playerName(k)); } }
/* The player for this film; null: the person has changed their mind. One that is gone from the phone gives way to ours. */
async function playerFor() { const v = playerSet(); if (v !== '?') return v; return players().length ? playerPick(_t('Чем открыть?'), '', null, false) : ''; }
const noPlayer = p => { S.players = players().filter(x => x.p !== p); if (mem.get('player', null) === p) mem.set('player', ''); toast(_t('Выбранного плеера на телефоне нет. Открываем в плеере Polka.')); };
const play = (f, at) => { if (PK.el) PK.el.pause(); const from = at || pkAt(f); return f.phone ? phoneDo(f, 'open') : (f.thin ? named([f]) : Promise.resolve()).then(playerFor).then(player => player === null ? null : native('play', { item: spec(f), player, at: from })).catch(e => toast(err(e))); };
async function doDownload(l) { await give('download', l); S.sel = null; toast(l.length === 1 ? _t`Скачиваем «${l[0].name}»` : _t`Скачиваем: ${things(l.length)}`); draw(); }
async function doOpen(f) { if (f.size > 2e8 && !await ask(_t`Открыть «${f.name}»?`, _t`Сначала файл целиком скачается на телефон: ${bytes(f.size)}.`, _t('Скачать и открыть'))) return; give('open', [f]); toast(_t`Скачиваем «${f.name}», затем откроем`); }
/* The right pane of the Files tab: the chosen file, or what the folder consists of. */
function openIt(f) { const k = kind(f), l = sorted((S.found || S.items).filter(x => !S.filter || kind(x) === S.filter), sortFor(S.path)).filter(x => ['img', 'vid'].includes(kind(x))); if (k === 'img') return viewer(l.findIndex(x => x.path === f.path), { count: () => l.length, at: n => l[n], need() {} }); if (k === 'vid') return play(f); if (isAudio(f)) return playList(sorted(S.found || S.items, sortFor(S.path)), f); if (isText(f)) return editText(f); doOpen(f); }
function lookAt(f) { S.look = f.path; document.querySelectorAll('#list [data-k]').forEach(e => e.classList.toggle('cur', e.dataset.k === f.path)); const s = $('.side'); if (s) s.replaceWith(fileSide()); }
function fileSide() {
  const src = S.found || S.items, f = S.look && src.find(x => x.path === S.look), run = fn => fn;
  if (!f || !isPlay(f)) pkStop();
  if (f) { const media = ['img', 'vid', 'pdf'].includes(kind(f)), im = media && h('img', { alt: '', src: kind(f) === 'pdf' ? pdfPic(f, true) : pic(f, true), on: { error: () => im.parentNode && im.parentNode.replaceChildren(glyph({ ...f, path: '' })), load: () => im.classList.add('ok') } });
    return h('div', { className: 'side' }, h('div', { className: 'scroll' }, isPlay(f) ? pkPane(f) : h('button', { className: 'prev', 'aria-label': _t`Открыть ${f.name}`, on: { click: () => openIt(f) } }, im || glyph(f)), h('h2', null, f.name), h('p', null, [bytes(f.size), when(f.mtime)].join(', ')), h('div', { className: 'btns' }, h('button', { className: 'btn', on: { click: () => doDownload([f]) } }, ic('down'), _t('Скачать')), h('button', { className: 'btn go', on: { click: () => openIt(f) } }, kind(f) === 'vid' ? _t('Смотреть') : isAudio(f) ? _t('Слушать') : _t('Открыть'))), fileOpts(f, run), h('div', { className: 'pad' }))); }
  const l = src.filter(x => !x.dir), n = {}; let all = 0; l.forEach(x => { const k = kind(x); n[k] = (n[k] || 0) + x.size; all += x.size; }); const ks = Object.keys(n).sort((a, b) => n[b] - n[a]), col = k => 'var(--' + (KINDS[k] ? k : 'other') + ')', top = l.slice().sort((a, b) => b.size - a.size).slice(0, 5);
  return h('div', { className: 'side' }, h('div', { className: 'scroll' }, h('h2', null, S.found ? _t('Найдено') : S.path ? base(S.path) : _t('Общие папки')), h('p', null, l.length ? files(l.length) + ', ' + bytes(all) : S.path || S.found ? _t('Файлов здесь нет') : _t('Выберите папку слева')), all > 0 && [h('div', { className: 'mix', 'aria-hidden': 'true' }, ks.map(k => h('i', { style: { flex: Math.max(.02, n[k] / all), background: col(k) } }))), ks.map(k => h('div', { className: 'mixr' }, h('i', { style: { background: col(k) } }), kindName(k), h('span', null, bytes(n[k])))), h('h3', { className: 'sect' }, _t('Самые большие')), top.map(x => h('button', { className: 'row', on: { click: () => lookAt(x) } }, glyph(x), h('span', { className: 'txt' }, h('span', { className: 'nm' }, x.name), h('span', { className: 'mt' }, bytes(x.size)))))], h('div', { className: 'pad' })));
}
/* Tiles have no room for a button with three dots: there a long press opens the actions, elsewhere it starts choosing. */
const inGrid = () => mem.get('fview', mem.get('grid', false) ? 'grid' : 'cards') === 'grid';
/* A title that is a little too long gets smaller letters; one that is much too long keeps its size and ends with dots. */
function fitTitle(root) { const t = root && root.querySelector('.top h1'); if (!t || t.scrollWidth <= t.clientWidth) return; const was = parseFloat(getComputedStyle(t).fontSize); for (let n = was - 1; n >= 17; n--) { t.style.fontSize = n + 'px'; if (t.scrollWidth <= t.clientWidth) return; } t.style.fontSize = Math.min(was, 19) + 'px'; }
function menu(f) {
  const top = !S.path && !S.found, run = fn => () => { s.close(); fn(); };
  if (f.off) { const s = sheet(s => s.set(h('h2', null, f.name), h('p', null, _t('Копия на телефоне')), f.dir ? opt('folder', _t('Открыть'), '', run(() => go(f.path))) : [opt('open', _t('Открыть'), '', run(() => offOpen(f))), opt('share', _t('Отправить'), '', run(() => offOpen(f, 'share')))])); return; }
  const s = sheet(s => s.set(h('h2', null, f.name), h('p', null, [f.dir ? _t('Папка') : bytes(f.size), when(f.mtime)].filter(Boolean).join(', ')), !top && inGrid() && opt('check', _t('Выбрать'), _t('Потом можно отметить и другие'), run(() => { S.sel = new Set([f.path]); draw(); })), fileOpts(f, run)));
}
function fileOpts(f, run) { const top = !S.path && !S.found;
  return [isPlay(f) && !$('.side:not(.two)') && opt('eye', _t('Предпросмотр'), _t('Прямо здесь, без другого приложения'), run(() => pkSheet(f))), isAudio(f) && opt('play', _t('Слушать'), _t('Играет и в фоне'), run(() => playList(sorted(S.found || S.items, sortFor(S.path)), f))), f.dir && opt('play', _t('Слушать папку'), '', run(() => playDir(f))), kind(f) === 'vid' && opt('play', _t('Смотреть'), _t('Без скачивания'), run(() => play(f))), !f.dir && opt('open', _t('Открыть в другом приложении'), '', run(() => doOpen(f))), isText(f) && opt('pen', _t('Изменить'), '', run(() => editText(f))), !f.dir && !['vid', 'aud', 'zip'].includes(kind(f)) && opt('edit', _t('Изменить в другом приложении'), _t('После сохранения файл сам вернётся на NAS'), run(() => editOut(f))), !f.dir && opt('share', _t('Отправить файл'), '', run(() => { give('share', [f]); toast(_t('Готовим файл к отправке')); })),
    opt('down', f.dir ? _t('Скачать архивом') : _t('Скачать на телефон'), _t('В «Загрузки», папка Polka'), run(() => doDownload([f]))), f.dir && opt('phone', offOf(f.path) ? _t('Убрать с телефона') : _t('Хранить на телефоне'), offOf(f.path) ? _t('Папка доступна без связи') : _t('Доступ без связи, обновляется сама'), run(() => offToggle(f))), favOpts(favOf(f), run), isDsm() && opt('link', _t('Создать ссылку'), '', run(() => doLink(f))), isZip(f) && opt('box', _t('Открыть архив'), _t('Посмотреть и распаковать на NAS'), run(() => unpackSheet(f))), !top && !isZip(f) && opt('box', _t('Упаковать в архив'), _t('Прямо на NAS'), run(() => packSheet([f]))), isDsm() && !top && opt('undo', _t('Прошлые версии'), _t('Из снимков папки'), run(() => versionsPage(f))), kind(f) === 'img' && opt('edit', _t('Обрезать или повернуть'), _t('Оригинал останется'), run(() => cropPage(f))), ['img', 'vid'].includes(kind(f)) && opt('cast', _t('Показать на телевизоре'), '', run(() => castTo(f))),
    !f.off && (top && isDsm() ? opt('info', _t('Свойства и управление'), _t('Права, корзина, квота, размер'), run(() => sharePage(f.name, () => { if (!S.path) reload(); }))) : opt('info', _t('Свойства'), _t('Размер, владелец, путь'), run(() => propsSheet(f)))),
    !top && [opt('edit', _t('Переименовать'), '', run(() => doRename(f))), opt('move', _t('Переместить'), '', run(() => doMove([f], true))), opt('copy', _t('Скопировать'), '', run(() => doMove([f], false))),
      S.found && opt('folder', _t('Показать в папке'), '', run(() => go(dirOf(f.path)))), opt('trash', _t('Удалить'), '', run(() => doDelete([f])), 'bad')]];
}
/* root: the choice stays inside this folder. */
function chooseDir(title, action, start, last, root) {
  return new Promise(r => sheet(s => { let my = 0;
    const show = async p => { const me = ++my;
      const head = [h('h2', null, title), h('p', null, root ? p.slice(root.length) || '/' : p || _t('Общие папки'))], up = p && p !== root && opt('back', _t('Назад'), '', () => show(dirOf(p)));
      s.set(head, up, h('div', { className: 'spin' })); let l; try { l = await listDir(p); } catch (e) { l = []; toast(err(e)); } if (me !== my) return;
      s.set(head, up, !p && last && opt('redo', base(last), _t`Как в прошлый раз: ${last}`, () => show(last)), sorted(l.filter(f => f.dir), DEF).map(f => opt('folder', f.name, '', () => show(f.path))), p && opt('plus', _t('Новая папка'), '', async () => { const n = await doMkdir(p); if (n) show(n); }),
        h('div', { className: 'btns' }, h('button', { className: 'btn', on: { click: () => s.close() } }, _t('Отмена')), h('button', { className: 'btn go', disabled: !p, on: { click: () => s.close(p) } }, action))); };
    show(start || root || ''); }, v => r(v == null ? null : v)));
}

/* What the hand feels comes from the phone, as with its own gestures, and follows its settings. A plain vibration is coarser. */
const buzz = k => { native('buzz', { k: k || '' }).catch(() => {}); };
/* One light tick for every file that was taken or let go. A whole row at once ticks one after another; more than a dozen would only lag behind the finger. */
let ticks = 0, ticker = null; const tickOff = n => { ticks = Math.min(12, ticks + n); if (!ticks || ticker) return; const one = () => { ticks--; buzz('step'); if (ticks <= 0) { clearInterval(ticker); ticker = null; ticks = 0; } }; ticker = setInterval(one, 30); one(); };

/* ---- viewer: src = { count, at(i) -> item or null, need(i) } ---- */
const pic = (f, big, mid) => ((f.name || f.video) && kind(f) === 'vid' ? pic0(f, big, mid) + '&v=1' : pic0(f, big, mid)); // v: a video, its original must not be fetched for a picture
const pic0 = (f, big, mid) => f.phone ? '/phone?id=' + f.phone + '&v=' + (f.video ? 1 : 0) + '&s=' + (big ? 'xl' : 'sm') : f.space ? '/photo?x=' + (f.space === IM ? 'im' : f.space === 'SYNO.FotoTeam' ? 'team' : 'my') + '&s=' + (big ? 'xl' : mid ? 'm' : 'sm') + '&t=' + encodeURIComponent(f.key) + '&p=' + f.unit : '/thumb?s=' + (big ? 'large' : 'small') + '&t=' + f.mtime + '&p=' + encodeURIComponent(f.path);
/* When the viewer takes the original instead of the preview of the NAS: with the first zoom, at once, or never. */
const FULLS = [['all', _t('Оригинал')], ['now', _t('Оригинал по Wi‑Fi')], ['zoom', _t('Оригинал при увеличении')], ['no', _t('Уменьшенная копия')]], fullOn = () => mem.get('full', 'zoom');
const fullSheet = then => sheet(s => { const show = () => s.set(h('h2', null, _t('Качество фото')), h('p', null, _t('NAS хранит уменьшенные копии снимков, они открываются быстро, но при увеличении мыльные. Оригинал чёткий, но весит несколько мегабайт.')), h('div', { role: 'radiogroup', 'aria-label': _t('Качество фото') }, FULLS.map(([k, t]) => { const on = fullOn() === k; return h('button', { className: 'opt pick1', role: 'radio', 'aria-checked': String(on), on: { click: () => { mem.set('full', k); show(); if (then) then(); } } }, h('span', null, t, k === 'now' ? h('small', null, _t('Через мобильную сеть: при увеличении')) : h('small', null, k === 'all' ? _t('Всегда, в том числе через мобильную сеть') : k === 'zoom' ? _t('Пока не увеличили, показана копия') : _t('Меньше всего трафика'))), on && ic('check')); })), h('label', { className: 'sw' }, h('span', null, _t('Кадры видео через мобильную сеть'), h('small', null, _t('Если NAS не сделал их сам, около 1 МБ на видео'))), h('input', { type: 'checkbox', className: 'tg', role: 'switch', checked: mem.get('vidcell', true), on: { change: e => mem.set('vidcell', e.target.checked) } }))); show(); });
function viewer(i, src) {
  const track = h('div', { className: 'track' }), name = h('h1'), side = h('span', { className: 'vside' }), sub = h('span', { className: 'mt' }), acts = h('div', { className: 'acts' });
  const el = h('div', { className: 'view', role: 'dialog', 'aria-label': _t('Просмотр') }, h('div', { className: 'pic' }, track), h('div', { className: 'top in' }, ib('back', _t('Закрыть'), () => me.close()), h('div', { className: 'ttl' }, name, sub), side), acts);
  let z = 1, x = 0, y = 0, img; const apply = () => { if (img) img.style.transform = z > 1 ? 'translate(' + x + 'px,' + y + 'px) scale(' + z + ')' : ''; };
  /* The picture inside the box: its natural size, its place and the furthest one may go. full: the original, once it is here. */
  let full = null, flying = null, got = false, failed = 0, part = null, partT = 0, no = 0; const dpr = () => window.devicePixelRatio || 1;
  const fit = () => { const W = box.clientWidth, H = box.clientHeight, m = img && img.querySelector('img:not(.part)'), w = full ? full.w : m && m.naturalWidth || W, k = full ? full.h : m && m.naturalHeight || H, s = Math.min(W / w, H / k); return { W, H, w: w * s, h: k * s, s }; };
  const most = () => { const f = fit(); return full ? Math.max(6, full.w * 1.5 / (f.w * dpr())) : 6; };
  const hold = () => { const f = fit(), a = Math.max(0, (f.w * z - f.W) / 2), b = Math.max(0, (f.h * z - f.H) / 2); x = Math.max(-a, Math.min(a, x)); y = Math.max(-b, Math.min(b, y)); };
  /* Zooms so that what is under the fingers stays there. px, py: from the middle of the box; qx, qy: where that point is to go. */
  const zoomAt = (to, px, py, qx = px, qy = py) => { const n = Math.min(most(), Math.max(1, to)), k = n / z; x = qx - (px - x) * k; y = qy - (py - y) * k; z = n; if (z === 1) x = y = 0; else hold(); apply(); };
  const info = t => { const f = src.at(i); sub.textContent = f ? [whenFull(f.mtime), f.size > 0 && bytes(f.size), t].filter(Boolean).join(', ') : ''; };
  const isPic = f => f && kind(f) === 'img' && !f.off && !/\.svg$/i.test(f.name);
  async function sharp(auto) { const f = src.at(i), me_ = no; if (!isPic(f) || fullOn() === 'no') return; if (!auto && z < 1.15 && !full) return;
    if (full) return cut(); if (got || Date.now() < failed) return; if (!auto) info(_t('загружаем оригинал')); if (flying) { await flying; if (me_ !== no || full || got) return; }
    let end, r; flying = new Promise(q => { end = q; }); try { r = await native('full', { space: f.space || null, id: f.space ? String(f.unit) : f.path || '', key: f.space ? f.key : String(f.mtime), phone: f.phone || 0, auto: !!auto && fullOn() !== 'all' }); if (me_ === no) got = true; } catch (e) { if (me_ === no && !auto) { info(_t('оригинал не загрузился')); failed = Date.now() + 3000; } } if (me_ === no) flying = null; end(); if (!r) return;
    if (me_ !== no || !img) return; const im = h('img', { alt: '', className: 'full', on: { load: () => ready(im, () => { if (me_ !== no || !img) return; im.classList.add('on'); full = r; img.querySelectorAll('img:not(.full):not(.part)').forEach(e => { e.hidden = true; }); info(r.w + '×' + r.h); hold(); apply(); cut(); }), error: () => { im.remove(); if (me_ === no) info(''); } } }); im.src = '/full?n=' + r.n; img.append(im); }
  /* A very large original does not fit into the page whole: what is looked at comes apart from the rest, point for point. */
  function cut() { clearTimeout(partT); if (!full || !full.parts || !img) return; const f = fit(); if (f.w * z * dpr() <= full.bw * 1.1) { if (part) { part.remove(); part = null; } return; }
    partT = setTimeout(() => { if (!full || !img) return; const f = fit(), me_ = no, L = (f.W - f.w) / 2, T = (f.H - f.h) / 2, X = q => (f.W / 2 + (q - f.W / 2 - x) / z - L) / f.s, Y = q => (f.H / 2 + (q - f.H / 2 - y) / z - T) / f.s, mw = f.W / z / f.s * .2, mh = f.H / z / f.s * .2;
      const a = Math.max(0, Math.floor(X(0) - mw)), b = Math.max(0, Math.floor(Y(0) - mh)), w = Math.min(full.w, Math.ceil(X(f.W) + mw)) - a, k = Math.min(full.h, Math.ceil(Y(f.H) + mh)) - b; if (w < 2 || k < 2) return; const im = h('img', { alt: '', className: 'part', style: { left: L + a * f.s + 'px', top: T + b * f.s + 'px', width: w * f.s + 'px', height: k * f.s + 'px' }, on: { load: () => { if (me_ !== no || !img || !full) return im.remove(); if (part && part !== im) part.remove(); part = im; im.classList.add('ok', 'on'); }, error: () => im.remove() } });
      img.querySelectorAll('.part:not(.ok)').forEach(e => e.remove()); im.src = '/part?n=' + full.n + '&x=' + a + '&y=' + b + '&w=' + w + '&h=' + k + '&o=' + Math.min(w, Math.ceil(w * f.s * z * dpr())); img.append(im); }, 120); }
  /* A picture that is here already is moved to its new place and not made anew: a new one stays black until it is decoded, and every turn of the page would blink. */
  const ready = (im, fn) => { (im.decode ? im.decode() : Promise.resolve()).then(fn, fn); }; // loaded is not yet decoded
  const slots = new Map(), markOf = f => f ? [f.phone || '', f.space || '', f.unit || f.path || '', f.key || '', ...(f.space === IM ? [] : [f.mtime, f.size])].join() : '';
  const slot = n => { const f = src.at(n), s = h('div', { className: 'slot' }); s._k = markOf(f); if (!f) { src.need(n); s.append(h('div', { className: 'spin' })); return s; }
    const lo = h('img', { alt: '', className: 'lo', src: pic(f), on: { load: () => lo.classList.add('on') } }), hi = h('img', { alt: f.name, on: { load: () => ready(hi, () => { hi.classList.add('on'); requestAnimationFrame(() => requestAnimationFrame(() => lo.remove())); }), error: () => { hi.remove(); s._k = ''; if (!lo.naturalWidth && n === i && kind(f) !== 'vid') s.append(h('div', { className: 'empty' }, _t('NAS не сделал предпросмотр. Нажмите «Открыть».'))); } } }); lo._size = hi._size = f.size; hi.src = pic(f, true); const zm = h('div', { className: 'zm' }, lo, hi); s.append(zm); s._zm = zm;
    if (kind(f) === 'vid') s.append(h('button', { className: 'big', 'aria-label': _t('Смотреть видео'), on: { click: e => { e.stopPropagation(); play(f); } } }, ic('play'))); return s; };
  const lay = () => { for (const [n, s] of [...slots]) if (Math.abs(n - i) > 1 || !s._k || s._k !== markOf(src.at(n)) || n >= src.count()) { slots.delete(n); s.remove(); }
    for (const d of [0, -1, 1]) { const n = i + d; if (n < 0 || n >= src.count()) continue; let s = slots.get(n); if (!s) { slots.set(n, s = slot(n)); track.append(s); } else if (s._zm) { s._zm.style.transform = ''; s._zm.querySelectorAll('.full,.part').forEach(e => e.remove()); s._zm.querySelectorAll('img').forEach(e => { e.hidden = false; }); } s.style.left = d * 100 + '%'; if (!d) img = s._zm || null; } };
  const show = () => { z = 1; x = y = 0; img = null; no++; side.replaceChildren(...[src.top && src.at(i) && src.top(src.at(i))].filter(Boolean)); full = part = flying = null; got = false; failed = 0; clearTimeout(partT); native('fullStop').catch(() => {}); const f = src.at(i); name.textContent = f ? f.name : ''; info(''); if (f && f.thin) imFill(f).then(() => { if (src.at(i) !== f || !layers.includes(me)) return; name.textContent = f.name; info(full ? full.w + '×' + full.h : ''); }).catch(() => {});
    track.style.transition = 'none'; track.style.transform = ''; lay();
    acts.replaceChildren(...(f && f.phone ? phoneActs(f, me) : f ? [['share', _t('Отправить'), () => { give('share', [f]); toast(_t('Готовим файл к отправке')); }], ['down', _t('Скачать'), () => doDownload([f])], ['open', _t('Открыть'), () => doOpen(f)], ...(src.acts ? src.acts(f, me) : f.path && !f.off ? [['info', _t('Сведения'), () => fileInfo(f)]] : []), ['more', _t('Ещё'), () => globalThis.viewMore(f, i, src, me)]] : []).map(([a, t, fn]) => h('button', { on: { click: fn } }, ic(a), t))); if (['now', 'all'].includes(fullOn())) { const me_ = no; setTimeout(() => { if (me_ === no) sharp(true); }, 350); } };
  const box = el.firstChild, pts = new Map(); let turn = 0, x0, y0, dx = 0, d0, z0, mx, my, ox, oy, moved, tapT = 0; const mid = () => { const [a, b] = [...pts.values()], r = box.getBoundingClientRect(); return [(a.x + b.x) / 2 - r.left - r.width / 2, (a.y + b.y) / 2 - r.top - r.height / 2]; }; const dist = () => { const [a, b] = [...pts.values()]; return Math.hypot(a.x - b.x, a.y - b.y); };
  box.addEventListener('pointerdown', e => { if (e.target.closest('.big')) return; if (turn) { clearTimeout(turn); turn = 0; show(); } /* the next swipe came before the last one had settled */ box.setPointerCapture(e.pointerId); pts.set(e.pointerId, { x: e.clientX, y: e.clientY }); moved = pts.size > 1; if (pts.size === 1) { x0 = e.clientX; y0 = e.clientY; ox = x; oy = y; dx = 0; track.style.transition = 'none'; } else { d0 = dist() || 1; z0 = z; [mx, my] = mid(); } });
  box.addEventListener('pointermove', e => { if (!pts.has(e.pointerId)) return; pts.set(e.pointerId, { x: e.clientX, y: e.clientY });
    if (pts.size > 1) { const [a, b] = mid(); zoomAt(z0 * dist() / d0, mx, my, a, b); mx = a; my = b; if (z > 1.15 && !full && !flying && !got) sharp(); return; }
    if (Math.abs(e.clientX - x0) + Math.abs(e.clientY - y0) > 8) moved = true;
    if (z > 1) { x = ox + e.clientX - x0; y = oy + e.clientY - y0; hold(); apply(); }
    else { dx = e.clientX - x0; track.style.transform = 'translateX(' + dx + 'px)'; } });
  const end = e => { if (!pts.delete(e.pointerId)) return; if (pts.size) { const p = [...pts.values()][0]; x0 = p.x; y0 = p.y; ox = x; oy = y; dx = 0; sharp(); return; }
    if (!moved && e.type === 'pointerup') { const n = Date.now(); if (n - tapT < 280) { tapT = 0; el.classList.remove('bare'); const r = box.getBoundingClientRect(); zoomAt(z > 1 ? 1 : 2.5, e.clientX - r.left - r.width / 2, e.clientY - r.top - r.height / 2); sharp(); } else { tapT = n; setTimeout(() => { if (tapT === n) el.classList.toggle('bare'); }, 290); } return; }
    if (z > 1) { sharp(); return; } if (full) cut(); const st = Math.abs(dx) > 60 ? (dx < 0 ? 1 : -1) : 0, ok = st && i + st >= 0 && i + st < src.count(); track.style.transition = 'transform .2s ease-out'; track.style.transform = 'translateX(' + (ok ? -st * 100 : 0) + '%)'; if (ok) { i += st; turn = setTimeout(() => { turn = 0; show(); }, 200); } };
  box.addEventListener('pointerup', end); box.addEventListener('pointercancel', end);
  const me = { el, refresh: show, sharp, step(d) { const n = src.count(); if (n < 2) return; i = (i + d + n) % n; show(); }, close() { clearInterval(me.run); const k = layers.indexOf(me); if (k < 0) return; layers.splice(k, 1); no++; clearTimeout(turn); clearTimeout(partT); native('fullStop').catch(() => {}); el.remove(); bars(); if (src.closed) src.closed(i); } }; layers.push(me); $('#layer').append(el); native('bars', { color: '#000000', light: false }); show(); return me;
}

/* ---- upload ---- */
function uploadSheet() { if (S.off) return toast(_t('Нет связи с NAS'));
  sheet(s => { const go = k => () => { s.close(); target = undefined; S.pickTo = null; native('pick', { kind: k }); };
    s.set(h('h2', null, _t('Что загрузить')), h('p', null, S.path ? _t`В папку «${base(S.path)}»` : _t('Папку выберете на следующем шаге')),
      opt('file', _t('Документы и любые файлы'), _t('Системный выбор файлов Android: поиск, сортировка, облака'), go('files')), opt('photo', _t('Фото и видео'), _t('Галерея телефона'), go('photos')), opt('cam', _t('Скан документа'), _t('Снять бумаги камерой и собрать в PDF'), () => { s.close(); openScan(); }),
      opt('folder', _t('Папка целиком'), _t('Вместе с вложенными папками'), go('folder')), opt('apps', _t('Через другой файловый менеджер'), _t('Выбор среди установленных на телефоне'), go('other'))); });
}
let target; // set when the files were picked on the Photos tab
function incoming(items, shared) { // the review screen: everything chosen can be sorted, filtered and unchecked before sending
  if (!items.length) return toast(_t('Среди выбранного нет файлов')); if (S.signed && !fits('files')) return shareTo(items, shared); /* ANY */
  const old = S.up && S.up.items || []; const up = S.up = { items: old.concat(items), dest: S.up ? S.up.dest : target === undefined && !shared ? S.path : '', space: S.up ? S.up.space : target || '', sort: mem.get('upsort', { by: 'date', dir: -1 }), filter: '', off: S.up ? S.up.off : new Set(), policy: S.up ? S.up.policy : 'both', have: null, shared: S.up ? S.up.shared : !!shared };
  const free = closeAll() !== false; if (up.space) mediaOnly(up); draw(); if (up.dest) conflicts(); else if (S.signed && !up.space && free) setDest(); /* while another question is open the folder is chosen with the button below */ target = undefined;
}
const isMedia = f => ['img', 'vid'].includes(kind(f));
function mediaOnly(up) { const n = up.items.length; up.items = up.items.filter(isMedia); up.have = null; up.dest = ''; if (n > up.items.length) toast(_t`Документы убраны: в ${up.space === IM ? 'Immich' : 'Photos'} можно загрузить только фото и видео`); }
function setDest() {
  if (!S.up.items.some(isMedia)) return pickDest();
  sheet(s => s.set(h('h2', null, _t('Куда загрузить')), opt('folder', _t('В папку на NAS'), _t('В Synology Photos видны только /home/Photos и /photo'), () => { s.close(); pickDest(); }), ...[dsPhotos() && ['SYNO.Foto', _t('В мои фото')], dsPhotos() && ['SYNO.FotoTeam', _t('В общие фото')], imOn() && [IM, _t('В Immich')]].filter(Boolean).map(([k, t]) => opt('photo', t, k === IM ? _t('Одинаковые снимки второй раз не загрузятся') : _t('Synology Photos, папка PhotoLibrary'), () => { s.close(); S.up.space = k; mediaOnly(S.up); draw(); }))));
}
/* What came from another app has nothing to do with the folder that happens to be open here: the choice starts from the shared folders, the last one chosen that way is a tap away. */
async function pickDest() { const k = 'shareto' + S.cur, sh = S.up.shared, d = await chooseDir(_t('Куда загрузить'), _t('Загружать сюда'), S.up.dest || (sh ? '' : S.path), sh && !S.up.dest ? mem.get(k, '') : ''); if (d && S.up) { if (sh) mem.set(k, d); S.up.dest = d; S.up.space = ''; draw(); conflicts(); } }
async function conflicts() {
  const up = S.up, dest = up.dest; up.have = null; draw(); const m = new Map();
  try { for (const rel of new Set(up.items.map(f => f.rel))) { let l = []; try { l = await listDir(dest + (rel ? '/' + rel : '')); } catch (e) { if (e !== 'dsm:408') throw e; } m.set(rel, new Set(l.map(f => f.name.toLowerCase()))); } }
  catch (e) { if (S.up === up && up.dest === dest) { toast(err(e)); up.dest = ''; draw(); } return; }
  if (S.up === up && up.dest === dest) { up.have = m; draw(); }
}
const clash = (up, f) => !!up.have && up.have.has(f.rel) && up.have.get(f.rel).has(f.name.toLowerCase());
function plan(up) { // decides names here, so that "keep both" also covers duplicates inside the selection itself
  if (up.space) return up.items.filter(f => !up.off.has(f.id)).map(f => ({ id: f.id, name: f.name, space: up.space, dup: { both: 'rename', over: 'overwrite', skip: 'ignore' }[up.policy] }));
  const used = new Map(); return up.items.filter(f => !up.off.has(f.id)).map(f => { let u = used.get(f.rel); if (!u) used.set(f.rel, u = new Set()); let name = f.name; const e = ext(name), stem = e ? name.slice(0, -e.length - 1) : name;
    const taken = n => u.has(n.toLowerCase()) || ((up.policy === 'both' || n !== f.name) && up.have.get(f.rel).has(n.toLowerCase())); // a new name must not hit somebody else's file
    for (let i = 1; taken(name); i++) name = stem + ' (' + i + ')' + (e ? '.' + e : ''); u.add(name.toLowerCase());
    return { id: f.id, name, dest: up.dest + (f.rel ? '/' + f.rel : ''), overwrite: up.policy === 'over' }; });
}
async function startUpload() { const up = S.up, l = plan(up); S.up = null; S.tab = 'transfers'; await native('upload', { items: l }); toast(_t`Загружаем: ${files(l.length)}`); draw(); }
function drawUpload() {
  const up = S.up, shown = sorted(up.items.filter(f => !up.filter || kind(f) === up.filter), up.sort), on = up.items.filter(f => !up.off.has(f.id)), size = on.reduce((a, f) => a + Math.max(0, f.size), 0), hits = on.filter(f => clash(up, f)).length, all = shown.every(f => !up.off.has(f.id));
  const flip = f => { up.off.has(f.id) ? up.off.delete(f.id) : up.off.add(f.id); draw(); };
  return h('div', { className: 'page up' }, h('div', { className: 'top in' }, ib('x', _t('Отменить загрузку'), () => { S.up = null; draw(); }), h('h1', null, _t('К загрузке'))),
    h('div', { className: 'chips' }, h('button', { className: 'chip', on: { click: () => sortSheet(up.sort, s => { up.sort = s; mem.set('upsort', s); draw(); }) } }, ic('sort'), sortLabel(up.sort)), h('button', { className: 'chip', on: { click: () => { shown.forEach(f => all ? up.off.add(f.id) : up.off.delete(f.id)); draw(); } } }, all ? _t('Снять все') : _t('Выбрать все')), kindChips(up.items, up.filter, k => { up.filter = k; draw(); })),
    (hits > 0 || up.space && up.space !== IM) && h('div', { className: 'note' }, up.space ? _t('Если такое имя уже есть в Photos:') : _t`Уже есть на NAS: ${files(hits)}. Что с ними сделать?`, h('div', { className: 'seg' }, [['both', _t('Оставить оба')], ['over', _t('Заменить')], ['skip', _t('Пропустить')]].map(([k, t]) => h('button', { className: up.policy === k ? 'on' : '', 'aria-pressed': String(up.policy === k), on: { click: () => { up.policy = k; draw(); } } }, t)))),
    h('div', { className: 'scroll', id: 'list' }, drawList(shown, { sort: up.sort, key: f => f.id, sel: { has: id => !up.off.has(id) }, tap: flip, sub: f => [h('b', null, bytes(f.size)), clash(up, f) ? _t('уже есть на NAS') : f.rel || when(f.mtime)] })),
    h('div', { className: 'foot' }, h('button', { className: 'to', on: { click: setDest } }, ic('folder'), h('span', null, h('span', { className: 'nm' }, up.space ? up.space === IM ? 'Immich' : 'Synology Photos' : up.dest ? base(up.dest) : _t('Выберите папку на NAS')), h('span', { className: 'mt' }, up.space ? up.space === IM ? (imOf() || {}).user || '' : spaceName(up.space) : up.dest || _t('Куда загружать'))), _t('Изменить')),
      h('button', { className: 'btn gold wide', disabled: !on.length || !(up.space || up.dest && up.have), on: { click: startUpload } }, ic('up'), on.length ? up.dest && !up.have ? _t('Проверяем папку') : _t`Загрузить ${files(on.length)}${size ? ' (' + bytes(size) + ')' : ''}` : _t('Ничего не выбрано'))));
}
function kindChips(list, cur, set) { const n = {}; list.forEach(f => { if (!f.dir) { const k = kind(f); n[k] = (n[k] || 0) + 1; } }); const ks = Object.keys(n); if (ks.length < 2 && !cur) return []; return ks.sort((a, b) => n[b] - n[a]).map(k => h('button', { className: 'chip' + (cur === k ? ' on' : ''), 'aria-pressed': String(cur === k), on: { click: () => set(cur === k ? '' : k) } }, kindName(k) + ' ' + n[k])); }

/* ---- files ---- */
let searchId = 0;
async function search(q) { // recursive search on the NAS side, results appear as they are found
  const my = ++searchId; q = q.trim(); S.found = []; S.load = true; draw(); const live = () => my === searchId && S.found;
  try { const roots = S.path ? [S.path] : (S.items = await listDir('')).map(f => f.path); if (!live()) return; const t = J((await FS('Search', 2, 'start', { folder_path: roots, recursive: true, pattern: J(q) })).taskid);
    for (let i = 0; live(); i++) { const d = await FS('Search', 2, 'list', { taskid: t, limit: 1000, additional: ['size', 'time'] }); if (!live()) break; if (d.files.length !== S.found.length || d.finished) { S.found = d.files.map(row); S.load = !d.finished; draw(); } if (d.finished || i > 300) break; await wait(500); }
    FS('Search', 2, 'stop', { taskid: t }).then(() => FS('Search', 2, 'clean', { taskid: t })).catch(() => {});
  } catch (e) { if (live()) toast(err(e)); } if (live()) { S.load = false; draw(); }
}
function drawFiles() {
  const s = sortFor(S.path), src = S.found || S.items, view = mem.get('fview', mem.get('grid', false) ? 'grid' : 'cards'), grid = view === 'grid', list = sorted(src.filter(f => !S.filter || kind(f) === S.filter), s);
  const flip = f => { S.sel.has(f.path) ? S.sel.delete(f.path) : S.sel.add(f.path); if (!S.sel.size) S.sel = null; draw(); };
  const chosen = S.sel ? src.filter(f => S.sel.has(f.path)) : [], canPick = S.path || S.found; let top;
  if (S.sel) top = h('div', { className: 'top in' }, ib('x', _t('Снять выделение'), () => { S.sel = null; draw(); }), h('h1', null, _t`Выбрано: ${chosen.length}`), ib('check', _t('Выбрать все'), () => { S.sel = new Set(list.map(f => f.path)); draw(); }));
  else if (S.q != null) { const i = h('input', { className: 'find', type: 'search', enterKeyHint: 'search', value: S.q, placeholder: S.path ? _t`Искать в «${base(S.path)}»` : _t('Искать на всём NAS'), 'aria-label': _t('Поиск'), on: { input: () => S.q = i.value } }); top = h('form', { className: 'top in', on: { submit: e => { e.preventDefault(); i.blur(); if (S.q.trim()) search(S.q); } } }, ib('back', _t('Закрыть поиск'), closeSearch), i, h('button', { type: 'submit', className: 'ib', 'aria-label': _t('Найти') }, ic('search'))); }
  else top = h('div', { className: 'top' + (S.path ? ' in' : '') }, S.path && ib('back', _t('Назад'), () => go(dirOf(S.path))), h('h1', null, S.path ? base(S.path) : _t('Общие папки')), ib('search', _t('Поиск'), finder), D.wide && again(reload), !S.off && ib('up', _t('Загрузить'), uploadSheet), ib('more', _t('Ещё'), () => { const x = sheet(x => x.set(h('h2', null, S.path ? base(S.path) : _t('Общие папки')), h('div', { className: 'seg', role: 'group', 'aria-label': _t('Вид') }, [['cards', _t('Карточки')], ['grid', _t('Плитка')], ['list', _t('Список')]].map(([k, t]) => h('button', { className: view === k ? 'on' : '', 'aria-pressed': String(view === k), on: { click: () => { x.close(); mem.set('fview', k); draw(); } } }, t))), S.path && !S.off && opt('plus', _t('Новая папка'), '', () => { x.close(); doMkdir(S.path).then(p => p && reload()); }), S.path && !S.off && opt('file', _t('Новый текстовый файл'), '', () => { x.close(); newText(); }), S.path && !S.off && S.items.some(isAudio) && opt('play', _t('Слушать всё здесь'), '', () => { x.close(); playList(list); }), S.path && S.items.length > 0 && opt('check', _t('Выбрать все'), '', () => { x.close(); S.sel = new Set(list.map(f => f.path)); draw(); }), D.wide && !D.low && !S.off && opt('swap', W2.on ? _t('Закрыть вторую папку') : _t('Две папки рядом'), _t('Файлы перетаскиваются между ними'), () => { x.close(); twoToggle(); }), opt('undo', _t('Корзина'), _t('Удалённые файлы'), () => { x.close(); trashPage(); }), isDsm() && /* ANY */ opt('link', _t('Мои ссылки'), '', () => { x.close(); linksPage(); }), opt('phone', _t('Синхронизация папок'), _t('Отправлять или держать одинаковыми'), () => { x.close(); pairsPage(); }), !S.path && shareMay() && [opt('plus', _t('Новая общая папка'), '', () => { x.close(); shareNew(() => reload()); }), opt('shf', _t('Управление папками'), _t('Права, корзина, квота, скрытые папки'), () => { x.close(); shares(); })], opt('redo', _t('Обновить'), '', () => { x.close(); reload(); }))); }));
  const parts = S.path.split('/').slice(1); let body;
  const tap = f => { if (S.sel) return flip(f); if (f.dir) return go(f.path); if (wide() && !twoOn() && !f.off && S.look !== f.path) return lookAt(f); if (f.off) return offOpen(f); const k = kind(f); if (k === 'img') { const l = list.filter(x => ['img', 'vid'].includes(kind(x))); return viewer(l.indexOf(f), { count: () => l.length, at: n => l[n], need() {} }); } if (k === 'vid') return play(f); if (isAudio(f)) return playList(list, f); if (isText(f)) return editText(f); doOpen(f); };
  if (S.fail) body = h('div', { className: 'empty' }, h('b', null, _t('Папка не открылась')), S.fail, h('div', { className: 'btns' }, h('button', { className: 'btn go', on: { click: () => go(S.path) } }, _t('Повторить'))));
  else if (!list.length && S.load) body = skeleton();
  else if (!list.length) body = h('div', { className: 'empty' }, h('b', null, S.found ? _t('Ничего не нашлось') : S.path ? _t('Здесь пока пусто') : _t('Нет доступных папок')), S.found ? _t('Попробуйте часть имени или поиск на уровень выше.') : S.path ? _t('Чтобы добавить файлы, нажмите стрелку вверху.') : _t('Попросите администратора NAS выдать права на общие папки.'));
  else body = drawList(list, { sort: s, grid, cards: view === 'cards', key: f => f.path, sel: S.sel, tap, hold: (canPick && !S.off || grid) && (f => { if (grid && !S.sel && !(twoOn() && S.path && !S.found)) { buzz(); return menu(f); } if (twoOn() && S.path && !S.found) return dragStart(S.sel && S.sel.has(f.path) ? chosen : [f], 'a'); if (!S.sel) S.sel = new Set(); buzz(); flip(f); }), more: menu, open: f => { if (wide() && !f.dir && !f.off) openIt(f); }, sub: S.found && (f => [f.dir ? '' : h('b', null, bytes(f.size)), dirOf(f.path)]) });
  return h('div', { className: 'page', 'data-drop': twoOn() ? 'a' : null }, top, S.path && S.q == null && !S.sel && parts.length > 1 && h('div', { className: 'crumbs' }, h('button', { on: { click: () => go('') } }, _t('Общие папки')), parts.map((n, i) => h('button', { on: { click: () => go('/' + parts.slice(0, i + 1).join('/')) } }, n))),
    src.length > 0 && !S.sel && h('div', { className: 'chips' }, h('button', { className: 'chip', on: { click: () => sortSheet(s, x => { mem.set('sort:' + S.path, x); draw(); }, x => { try { Object.keys(localStorage).filter(k => k.startsWith('sort:')).forEach(k => localStorage.removeItem(k)); } catch (e) {} mem.set('sort', x); draw(); }) } }, ic('sort'), sortLabel(s)), kindChips(src, S.filter, k => { S.filter = k; draw(); })),
    S.off && h('div', { className: 'note' }, _t('Нет связи с NAS. Показана копия с телефона.')), !S.path && !S.off && !S.found && !S.sel && (S.offline.list || []).some(o => o.nas === S.cur) && h('button', { className: 'note bk', on: { click: offlineSheet } }, S.offline.running ? _t('Обновляем папки на телефоне') : _t`Папки на телефоне: ${S.offline.list.filter(o => o.nas === S.cur).length}`), D.desk && !grid && list.length > 0 && h('div', { className: 'cols' }, [['name', _t('Имя')], ['size', _t('Размер')], ['date', _t('Изменён')]].map(([k, t]) => h('button', { className: s.by === k ? 'on' : '', 'aria-label': _t`Сортировать: ${t}`, on: { click: () => { mem.set('sort:' + S.path, { by: k, dir: s.by === k ? -s.dir : k === 'name' ? 1 : -1 }); draw(); } } }, t, s.by === k && h('i', null, s.dir > 0 ? '↑' : '↓')))), h('div', { className: 'scroll files ' + slide, id: 'list' }, !S.path && !S.off && !S.found && !S.sel && favRow(['dir', 'file']), body, !S.path && !S.found && !S.sel && !S.fail && list.length > 0 && shareMay() && [h('div', { className: 'fgroup shm' }, opt('plus', _t('Новая общая папка'), '', () => shareNew(() => reload())), opt('shf', _t('Управление папками'), _t('Права, корзина, квота, скрытые папки'), shares)), h('div', { className: 'pad end' })]),
    S.sel && selActs([['down', _t('Скачать'), () => doDownload(chosen)], !S.found && ['box', _t('В архив'), () => packSheet(chosen)], ['move', _t('Переместить'), () => doMove(chosen, true)], ['copy', _t('Скопировать'), () => doMove(chosen, false)], ['trash', _t('Удалить'), () => doDelete(chosen)]]));
}
const selActs = l => h('div', { className: 'dock' }, h('div', { className: 'caps acts' }, l.filter(Boolean).map(([a, t, fn]) => h('button', { on: { click: fn } }, ic(a), t))));
const skeleton = () => h('div', { className: 'sk', role: 'progressbar', 'aria-label': _t('Загрузка') }, Array.from({ length: 9 }, () => h('i')));
function closeSearch() { S.q = null; S.found = null; S.filter = ''; S.sel = null; S.load = false; searchId++; draw(); }

/* ---- transfers and settings ---- */
const SPEEDS = [[0, _t('Без ограничения')], [512, _t('0,5 МБ/с')], [1024, _t('1 МБ/с')], [2048, _t('2 МБ/с')], [5120, _t('5 МБ/с')], [10240, _t('10 МБ/с')], [25600, _t('25 МБ/с')]];
const speedNow = () => (SPEEDS.find(x => x[0] === S.limit.kb) || [0, _t`${bytes(S.limit.kb * 1024)}/с`])[1], speedSay = () => !S.limit.kb ? _t('Скорость без ограничения') : S.limit.away ? _t`Не быстрее ${speedNow()} вне дома` : _t`Не быстрее ${speedNow()}`;
function speedSheet() { const set = async v => { S.limit = await native('limit', { ...S.limit, ...v }); if (S.tab === 'transfers') draw(); }; sheet(s => { const show = () => s.set(h('h2', null, _t('Скорость передач')), h('p', null, _t('Общий предел для загрузок, скачиваний и автозагрузки фото.')), SPEEDS.map(([k, t]) => h('button', { className: 'opt pick', role: 'radio', 'aria-checked': String(k === S.limit.kb), on: { click: async () => { await set({ kb: k }); show(); } } }, h('span', null, t), k === S.limit.kb && ic('check'))),
  h('label', { className: 'sw' }, ic('home'), h('span', null, _t('Дома не ограничивать')), h('input', { type: 'checkbox', className: 'tg', role: 'switch', checked: S.limit.away, on: { change: e => set({ away: e.target.checked }) } }))); show(); }); }
const busy = t => t.state === 'wait' || t.state === 'run', adrift = t => t.state === 'err' && t.error === 'gone' && t.kind === 'up' && !t.edit;
function drawTransfers() {
  const l = S.tr.slice().reverse().sort((a, b) => (b.state === 'run') - (a.state === 'run') || busy(b) - busy(a) || (b.state === 'hold') - (a.state === 'hold')), n = S.act, held = S.held || 0, left = n + held;
  const what = t => t.state === 'hold' ? t.done > 0 && t.size > 0 ? _t`Пауза, ${bytes(t.done)} из ${bytes(t.size)}` : _t('На паузе') : t.state === 'run' ? t.error === 'again' ? _t('Связь прервалась, пробуем ещё раз') : (t.size > 0 ? _t`${bytes(t.done)} из ${bytes(t.size)}` : bytes(t.done)) : t.state === 'wait' ? _t('В очереди') : t.state === 'ok' ? (t.edit && t.kind === 'up' ? t.clash ? _t('На NAS другая версия, ваша рядом') : _t('Изменения сохранены на NAS') : t.kind === 'up' ? _t`Загружен в ${t.space ? t.space === IM ? 'Immich' : 'Synology Photos' : t.path}` : t.kind === 'down' ? _t('Скачан в «Загрузки», папка Polka') : _t`Готово. Нажмите, чтобы ${t.kind === 'open' ? _t('открыть') : t.kind === 'edit' ? _t('изменить') : _t('отправить')}`) : t.state === 'skip' ? _t('Пропущен: такой файл уже есть') : t.state === 'cancel' ? _t('Отменён') : adrift(t) ? _t('Нет доступа к файлу на телефоне') : err(t.error);
  const gone = l.filter(t => adrift(t)).length, again = () => native('pick', { kind: 'again' });
  return h('div', { className: 'page tr' }, h('div', { className: 'top' }, h('h1', null, _t('Передачи')), ib('search', _t('Поиск'), finder), n > 0 ? ib('pause', _t('Приостановить все'), () => native('pause', { id: -1 })) : held > 0 && ib('play', _t('Продолжить все'), () => native('resume', { id: -1 })), left > 0 && ib('x', _t('Отменить все'), async () => { if (await ask(_t('Отменить все передачи?'), _t`Осталось: ${files(left)}.`, _t('Отменить все'), 'del')) native('cancel', { id: -1 }); }), !left && l.length > 0 && ib('trash', _t('Убрать завершённые'), () => native('clear'))),
    h('div', { className: 'scroll', id: 'list' }, (l.length > 0 || S.limit.kb > 0) && h('div', { className: 'chips' }, h('button', { className: 'chip', on: { click: speedSheet } }, ic('swap'), speedSay())), gone > 0 && h('div', { className: 'warn pads' }, h('b', null, _n(gone, '{0} файл ждёт вас|{0} файла ждут вас|{0} файлов ждут вас')), h('p', null, _t('Android закрыл доступ к выбранным файлам. Укажите их ещё раз, и загрузка продолжится.')), h('div', { className: 'btns' }, h('button', { className: 'btn go', on: { click: again } }, _t('Выбрать файлы')))), !wide() && !l.length && phoneCards(), l.length ? l.map(t => h('div', { className: 'row', on: { click: () => { if (t.state === 'ok' && ['open', 'share', 'edit'].includes(t.kind)) native('reopen', { id: t.id }).catch(e => toast(err(e))); } } }, glyph({ name: t.name, dir: false, mtime: 0 }), h('span', { className: 'txt' }, h('span', { className: 'nm' }, t.name), h('span', { className: 'mt', style: t.state === 'err' ? { color: 'var(--bad)', 'white-space': 'normal' } : {} }, what(t)), (t.state === 'run' || t.state === 'hold' && t.done > 0) && h('div', { className: 'bar' }, h('i', { style: { width: (t.size > 0 ? t.done / t.size * 100 : 0) + '%' } }))),
      t.state === 'hold' ? ib('play', _t`Продолжить: ${t.name}`, () => native('resume', { id: t.id })) : t.state === 'run' && !t.edit && ib('pause', _t`Приостановить: ${t.name}`, () => native('pause', { id: t.id })), busy(t) || t.state === 'hold' ? ib('x', _t`Отменить: ${t.name}`, () => native('cancel', { id: t.id })) : t.state === 'err' || t.state === 'cancel' ? ib('redo', _t`Повторить: ${t.name}`, () => adrift(t) ? again() : native('retry', { id: t.id })) : h('span', { className: 'ib' }, t.state === 'ok' && ic('check')))) : h('div', { className: 'empty' }, h('b', null, _t('Передач пока нет')), _t('Здесь появятся загрузки на NAS и скачивания на телефон.')), !wide() && l.length > 0 && [h('h3', { className: 'sect' }, _t('Телефон и NAS')), phoneCards()], h('div', { className: 'pad' })));
}
