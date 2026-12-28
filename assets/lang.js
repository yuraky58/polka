// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
'use strict';
/* Two languages, one source. Every text for people is written here in Russian and goes through one of these; the dictionary (assets/lang/*.json) has it in the other language. What is missing there is shown in Russian. How to write texts: docs/LANGUAGES.md. */
const _key = s => typeof s === 'string' ? s : s.reduce((a, x, i) => a + '{' + (i - 1) + '}' + x), _get = k => DICT && DICT[k] || k;
const _fill = (t, v) => v.length ? t.replace(/\{(\d+)\}/g, (m, i) => i < v.length ? String(v[i] == null ? '' : v[i]) : m) : t;
/* _t('Камеры'), _t`Осталось ${n} из ${m}`, _t('Осталось {0} из {1}', n, m) */
const _t = (s, ...v) => _fill(_get(_key(s)), v);
/* The same word in another sense: _c('глагол', 'Снимок') */
const _c = (sense, s, ...v) => { const k = s + '@@' + sense, r = _get(k); return _fill(r === k ? s : r, v); };
/* Which of the forms goes with a number; Say.java has the same rules and a test compares the two. */
const _form = (n, l) => { n = Math.abs(n); const a = n % 10, b = n % 100, few = a >= 2 && a <= 4 && (b < 12 || b > 14); return /^(ru|uk|be|sr)$/.test(l) ? a === 1 && b !== 11 ? 0 : few ? 1 : 2 : l === 'pl' ? n === 1 ? 0 : few ? 1 : 2 : /^(cs|sk)$/.test(l) ? n === 1 ? 0 : n >= 2 && n <= 4 ? 1 : 2 : /^(zh|ja|ko|vi|id|th)$/.test(l) ? 0 : /^(fr|pt)$/.test(l) ? n < 2 ? 0 : 1 : n === 1 ? 0 : 1; };
/* The word that goes with a number: _n(5, 'файл|файла|файлов'); with {0} in it the number is put there. */
const _n = (n, s, ...v) => { const t = _get(s), f = t.split('|'), own = t === s; return _fill(f[Math.min(_form(n, own ? 'ru' : LANG), f.length - 1)], [n, ...v]); };
/* With elements among the values: a list for h(). */
const _h = (s, ...v) => _get(_key(s)).split(/(\{\d+\})/).filter(Boolean).map(x => /^\{\d+\}$/.test(x) ? v[+x.slice(1, -1)] : x);
/* Numbers and dates as this language writes them. */
const dec = s => LANG === 'ru' ? String(s).replace('.', ',') : String(s);
const MON = ['января','февраля','марта','апреля','мая','июня','июля','августа','сентября','октября','ноября','декабря'], MONT = ['Январь','Февраль','Март','Апрель','Май','Июнь','Июль','Август','Сентябрь','Октябрь','Ноябрь','Декабрь'];
const _d = (d, o) => new Intl.DateTimeFormat(LANG, o).format(d);
const dayMon = d => LANG === 'ru' ? d.getDate() + ' ' + MON[d.getMonth()] : _d(d, { day: 'numeric', month: 'long' }), dayMonYear = d => LANG === 'ru' ? dayMon(d) + ' ' + d.getFullYear() : _d(d, { day: 'numeric', month: 'long', year: 'numeric' }), dayMon3 = d => LANG === 'ru' ? d.getDate() + ' ' + MON[d.getMonth()].slice(0, 3) : _d(d, { day: 'numeric', month: 'short' });
const month = d => LANG === 'ru' ? MONT[d.getMonth()] : _d(d, { month: 'long' }), monthYear = d => month(d) + ' ' + d.getFullYear();
/* Whole days since then: 0 today, 1 yesterday. */
const daysAgo = ms => { const n = new Date(), d = new Date(ms); return Math.round((new Date(n.getFullYear(), n.getMonth(), n.getDate()) - new Date(d.getFullYear(), d.getMonth(), d.getDate())) / 864e5); };
document.documentElement.lang = LANG;
