// Copyright (C) 2026 yuraky58. SPDX-License-Identifier: GPL-3.0-only
'use strict';
/* Where from and what: a source is a system that Polka talks to, a task is what a person came for. The screens ask here whether this source has the task and who does it, so a new system adds data to the screens that are there and no buttons of its own.
   own: it has one page and asks for its figures itself, so neither the bar of sections nor the questions about load are for it.
   can: the sections, buttons and folds it has, find: what the search over functions offers (none of these means all), page: the page of a source or of a task when it is not that of DSM. */
const SRCS = {
  dsm: { is: () => true, page: {} },
  any: { is: anyUrl, can: ANYCAN, find: ANYFIND, host: u => anyAt(u).host, port: u => anyAt(u).port, alive: u => anyAlive(u), form: (m, st) => anyForm(m, st), page: { load: () => anyLoad(), draw: () => drawAny(), disks: () => anyDisksPage(), conts: () => anyDocks() } },
  pve: { own: true, is: pveUrl, can: PVECAN, find: PVEFIND, host: u => pveAt(u).host, port: () => 22, alive: u => pveAlive(u), form: (m, st) => pveForm(m, st), page: { load: () => pveLoad(), draw: () => drawPve(), disks: () => pveDisksPage(S.cur), conts: () => pveGuests(S.cur) } },
};
const srcOf = u => Object.values(SRCS).reverse().find(x => x.is(u)), src = () => srcOf(S.url), isDsm = () => src() === SRCS.dsm, page_ = k => src().page[k];
const fits = k => !src().can || src().can.has(k);
/* On coming to a source: a section that is not there gives way, and SSH has a port of its own. */
const srcPlace = () => { if (!fits(S.tab)) S.tab = 'nas'; T.port = isDsm() ? mem.get('sshport', 22) : src().port(S.url); };
const cmdsNow = () => src().find ? CMDS.filter(c => src().find.has(c[1])) : CMDS;
