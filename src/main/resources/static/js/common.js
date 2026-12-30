'use strict';
/* Shared helpers: API wrapper, auth state, DOM builder, formatting, nav guard. */

const API_BASE = '/api/v1';
const HOLD_MINUTES = 10;
const MAX_SEATS = 6;

const Auth = {
  save(d) {
    localStorage.setItem('token', d.token);
    localStorage.setItem('email', d.email);
    localStorage.setItem('role', String(d.role || 'USER').replace(/^ROLE_/, ''));
  },
  clear() { ['token', 'email', 'role'].forEach(k => localStorage.removeItem(k)); },
  get token() { return localStorage.getItem('token'); },
  get email() { return localStorage.getItem('email'); },
  get role() { return localStorage.getItem('role'); },
  get isAdmin() { return this.role === 'ADMIN'; },
  /* Logged in only if a token exists and its exp claim (if any) is still in the future. */
  get loggedIn() {
    const t = this.token;
    if (!t) return false;
    try {
      const exp = JSON.parse(atob(t.split('.')[1].replace(/-/g, '+').replace(/_/g, '/'))).exp;
      if (exp && exp * 1000 < Date.now()) { this.clear(); return false; }
    } catch (e) { /* opaque token: let the server decide */ }
    return true;
  },
};

class ApiError extends Error {
  constructor(status, message, fieldErrors) { super(message); this.status = status; this.fieldErrors = fieldErrors || null; }
}

/* Central fetch wrapper. Adds the Bearer token, parses the server's error JSON, handles 401. */
async function apiFetch(path, { method = 'GET', body = null, auth = false } = {}) {
  const headers = { Accept: 'application/json' };
  if (body !== null) headers['Content-Type'] = 'application/json';
  if (Auth.token) headers.Authorization = 'Bearer ' + Auth.token;
  let res;
  try {
    res = await fetch(API_BASE + path, { method, headers, body: body !== null ? JSON.stringify(body) : undefined });
  } catch (e) { throw new ApiError(0, 'Cannot reach the server. Check that the backend is running.'); }
  const text = await res.text();
  let data = null;
  if (text) { try { data = JSON.parse(text); } catch (e) { data = null; } }
  if (!res.ok) {
    if ((res.status === 401 || res.status === 403 && !data) && auth) { Auth.clear(); goLogin(); }
    throw new ApiError(res.status, (data && data.message) || res.statusText || 'Request failed', data && data.fieldErrors);
  }
  return data;
}
const api = apiFetch;

function errorText(err) {
  if (err && err.fieldErrors && err.fieldErrors.length) return err.fieldErrors.map(f => f.field + ': ' + f.message).join('; ');
  return (err && err.message) || 'Something went wrong';
}

/* ---------- navigation ---------- */
/* Only same-site paths are accepted as a post-login destination (no open redirect). */
function safeNext() {
  const n = new URLSearchParams(location.search).get('next') || '';
  return /^\/(?!\/)[A-Za-z0-9\/_-]*(\?[A-Za-z0-9=&._%-]*)?$/.test(n) ? n : '/';
}
function goLogin() {
  location.href = '/login?next=' + encodeURIComponent(location.pathname + location.search);
}
/* Page guards: call at top of protected pages. */
function requireLogin() { if (!Auth.loggedIn) { goLogin(); return false; } return true; }
function requireAdmin() {
  if (!requireLogin()) return false;
  if (!Auth.isAdmin) { location.href = '/'; return false; }
  return true;
}

/* ---------- DOM ---------- */
/* h('div', {class:'x', onclick:fn}, 'text', node). Strings become text nodes, so API data can't inject HTML. */
function h(tag, attrs, ...children) {
  const n = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs || {})) {
    if (v === false || v === null || v === undefined) continue;
    if (k === 'class') n.className = v;
    else if (k.startsWith('on') && typeof v === 'function') n.addEventListener(k.slice(2), v);
    else n.setAttribute(k, v === true ? '' : String(v));
  }
  for (const c of children.flat()) { if (c === null || c === undefined || c === false) continue; n.append(c); }
  return n;
}
function clear(n) { while (n.firstChild) n.removeChild(n.firstChild); }
function showAlert(msg, kind = 'error', id = 'alert') {
  const box = document.getElementById(id);
  if (!box) return;
  clear(box);
  if (!msg) return;
  box.append(h('div', { class: 'alert alert-' + kind, role: kind === 'error' ? 'alert' : 'status' }, msg));
  if (kind !== 'error') box.scrollIntoView({ block: 'nearest' });
}
function spinner() { return h('div', { class: 'spinner', role: 'status', 'aria-label': 'Loading' }); }
function setLoading(node) { clear(node); node.append(spinner()); }
function debounce(fn, ms = 300) { let t; return (...a) => { clearTimeout(t); t = setTimeout(() => fn(...a), ms); }; }

/* ---------- formatting ---------- */
const _money = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 0 });
function money(v) { return _money.format(Number(v)); }
function when(iso) {
  const d = new Date(iso);
  return isNaN(d) ? String(iso) : d.toLocaleString([], { dateStyle: 'medium', timeStyle: 'short' });
}
function param(name) { return new URLSearchParams(location.search).get(name); }
/* Numeric id from a clean URL such as /events/3/rock-night or /book/12, else from ?name= (old links). */
function pathId(prefix, name) {
  const m = location.pathname.match(new RegExp('^/' + prefix + '/(\\d+)'));
  const v = m ? m[1] : param(name);
  const n = Number(v);
  return Number.isInteger(n) && n > 0 ? n : null;
}
/* Must match SiteText.slug() on the server. */
function slugify(t) {
  const s = String(t || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-+|-+$/g, '').slice(0, 60).replace(/-+$/, '');
  return s || 'event';
}
function eventUrl(e) { return '/events/' + e.id + '/' + slugify(e.title); }
/* Used by pages whose URL carries an id, so the canonical tag is set after the id is known. */
function setCanonical(path) {
  let l = document.querySelector('link[rel=canonical]');
  if (!l) { l = document.createElement('link'); l.rel = 'canonical'; document.head.append(l); }
  l.href = location.origin + path;
}
function setCrumbs(items) {
  const ol = document.getElementById('crumbs');
  if (!ol) return;
  clear(ol);
  items.forEach(([name, href], i) => ol.append(h('li', { 'aria-current': i === items.length - 1 ? 'page' : false }, i === items.length - 1 || !href ? name : h('a', { href }, name))));
}
function hoursUntil(iso) { return (new Date(iso).getTime() - Date.now()) / 36e5; }
/* The refund rule of the backend (>=24h: 100%, >=2h: 50%, else not allowed). Display only; the server decides. */
function refundInfo(startIso) {
  const hrs = hoursUntil(startIso);
  if (hrs >= 24) return { pct: 100, text: 'Full refund (show is more than 24 hours away)' };
  if (hrs >= 2) return { pct: 50, text: '50% refund (show is less than 24 hours away)' };
  return { pct: 0, text: 'Cancellation closed (show starts in under 2 hours)' };
}


/* ---------- themes: "light", "dark", "coffee". No saved choice means light or dark from the system setting. ---------- */
const THEMES = [
  { id: 'light', label: 'Light', bar: '#f3ece0', swatch: 'linear-gradient(135deg,#f3ece0 50%,#f26a1b 50%)' },
  { id: 'dark', label: 'Dark', bar: '#2b2d31', swatch: 'linear-gradient(135deg,#2b2d31 50%,#ffc93c 50%)' },
  { id: 'coffee', label: 'Coffee', bar: '#2a1d17', swatch: 'linear-gradient(135deg,#2a1d17 50%,#ff9248 50%)' },
];
const Theme = {
  get current() {
    const t = document.documentElement.getAttribute('data-theme');
    if (THEMES.some(x => x.id === t)) return t;
    return window.matchMedia && matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
  },
  apply(id) {
    if (['forest', 'neutral', 'lilac', 'ocean', 'matcha', 'berry'].includes(id)) id = 'coffee'; // old saved choices
    const t = THEMES.find(x => x.id === id) || THEMES[0];
    document.documentElement.setAttribute('data-theme', t.id);
    const m = document.querySelector('meta[name=theme-color]');
    if (m) m.setAttribute('content', t.bar);
  },
  set(id) {
    this.apply(id);
    try { localStorage.setItem('theme', id); } catch (e) { /* private mode: the choice just won't persist */ }
  },
};
function themeSwitcher() {
  const box = h('div', { class: 'theme-switch', role: 'group', 'aria-label': 'Theme' });
  const buttons = THEMES.map(t => {
    const b = h('button', { type: 'button', 'aria-label': t.label + ' theme', title: t.label + ' theme',
      onclick: () => { Theme.set(t.id); paint(); } },
      h('span', { class: 'swatch', style: 'background:' + t.swatch, 'aria-hidden': 'true' }), h('span', { class: 'label' }, t.label));
    b.dataset.theme = t.id;
    return b;
  });
  function paint() { buttons.forEach(b => b.setAttribute('aria-pressed', String(b.dataset.theme === Theme.current))); }
  box.append(...buttons);
  paint();
  return box;
}

/* ---------- nav bar ---------- */
function renderNav() {
  const nav = document.getElementById('nav');
  if (!nav) return;
  clear(nav);
  const here = location.pathname.replace(/\/+$/, '') || '/';
  const current = href => href === '/' ? here === '/' : here === href || here.startsWith(href + '/');
  const link = (href, label) => h('a', { href, 'aria-current': current(href) ? 'page' : false }, label);
  const links = h('nav', { class: 'nav-links', 'aria-label': 'Main' }, link('/', 'Home'), link('/events', 'Explore'), link('/map', 'Map'), link('/community', 'Community'));
  if (Auth.loggedIn) links.append(link('/bookings', 'My bookings'));
  if (Auth.loggedIn && Auth.isAdmin) links.append(link('/admin', 'Admin'));
  const user = h('div', { class: 'nav-user' }, themeSwitcher());
  if (Auth.loggedIn) {
    user.append(notificationBell(), h('a', { class: 'nav-email', href: '/profile', title: 'Your profile', 'aria-current': current('/profile') ? 'page' : false }, Auth.email || ''), ...(Auth.isAdmin ? [h('span', { class: 'pill' }, 'ADMIN')] : []),
      h('button', { class: 'btn btn-small', type: 'button', onclick: () => { Auth.clear(); location.href = '/'; } }, 'Log out'));
  } else {
    user.append(h('a', { class: 'btn btn-small btn-primary', href: '/login' }, 'Log in'));
  }
  nav.append(h('a', { class: 'brand', href: '/' }, h('i', { 'aria-hidden': 'true' }), 'Ticketing'), links, user);
}

/* ---------- notification bell ---------- */
function bellIcon() {
  const ns = 'http://www.w3.org/2000/svg';
  const svg = document.createElementNS(ns, 'svg');
  svg.setAttribute('viewBox', '0 0 24 24'); svg.setAttribute('width', '18'); svg.setAttribute('height', '18'); svg.setAttribute('aria-hidden', 'true');
  const p = document.createElementNS(ns, 'path');
  p.setAttribute('d', 'M12 22a2 2 0 0 0 2-2h-4a2 2 0 0 0 2 2zm6-6v-5a6 6 0 1 0-12 0v5l-2 2v1h16v-1l-2-2z');
  p.setAttribute('fill', 'currentColor');
  svg.append(p);
  return svg;
}

function notificationBell() {
  const badge = h('span', { class: 'bell-badge', hidden: true });
  const list = h('div', { class: 'bell-list' });
  const panel = h('div', { class: 'bell-panel', hidden: true, role: 'dialog', 'aria-label': 'Notifications' });
  const btn = h('button', { class: 'btn btn-small bell', type: 'button', 'aria-label': 'Notifications', 'aria-expanded': 'false', 'aria-haspopup': 'dialog' }, bellIcon(), badge);
  const wrap = h('div', { class: 'bell-wrap' }, btn, panel);

  function setBadge(n) { badge.textContent = n > 99 ? '99+' : String(n); badge.hidden = !n; btn.setAttribute('aria-label', n ? 'Notifications, ' + n + ' unread' : 'Notifications'); }
  async function refresh(draw) {
    try {
      const d = await api('/notifications');
      setBadge(d.unread);
      if (draw) {
        clear(list);
        if (!d.items.length) list.append(h('p', { class: 'muted small', style: 'padding:.6rem' }, 'Nothing yet. Booking confirmations, squad requests and event decisions show up here.'));
        d.items.forEach(n => list.append(h('button', { type: 'button', class: 'bell-item' + (n.isRead ? '' : ' unread'), onclick: async () => {
          if (!n.isRead) { try { await api('/notifications/' + n.id + '/read', { method: 'POST' }); } catch (e) { /* ignore */ } }
          if (n.link) location.href = n.link; else refresh(true);
        } }, h('span', null, n.message), h('span', { class: 'muted small' }, when(n.createdAt)))));
      }
    } catch (e) { /* the bell stays quiet if the server cannot be reached */ }
  }
  function close() { panel.hidden = true; btn.setAttribute('aria-expanded', 'false'); }
  btn.addEventListener('click', () => {
    if (!panel.hidden) { close(); return; }
    panel.hidden = false; btn.setAttribute('aria-expanded', 'true'); refresh(true);
  });
  panel.append(h('div', { class: 'row-between bell-head' }, h('strong', null, 'Notifications'),
    h('button', { class: 'btn btn-small btn-ghost', type: 'button', onclick: async () => { try { await api('/notifications/read-all', { method: 'POST' }); } catch (e) { /* ignore */ } refresh(true); } }, 'Mark all read')), list);
  document.addEventListener('click', e => { if (!wrap.contains(e.target)) close(); });
  document.addEventListener('keydown', e => { if (e.key === 'Escape') close(); });
  refresh(false);
  setInterval(() => { if (!document.hidden) refresh(!panel.hidden); }, 60000);
  return wrap;
}

function renderFooter() {
  const f = document.getElementById('footer');
  if (!f) return;
  clear(f);
  const nav = h('nav', { 'aria-label': 'Footer' }, h('a', { href: '/' }, 'Home'), h('a', { href: '/events' }, 'All events'),
    h('a', { href: '/community' }, 'Community'),
    h('a', { href: '/bookings' }, 'My bookings'), Auth.loggedIn ? null : h('a', { href: '/login' }, 'Log in'));
  f.append(h('span', null, '© ' + new Date().getFullYear() + ' Ticketing'), nav);
}

/* ---------- recommendations (Explore + Map) ---------- */
/* Fills `box` with "Recommended for you". Hidden for guests and when there is nothing to show.
   Pass {lat, lng} to add "x km away"; falls back to the centre saved by the Map page. */
async function loadRecommendations(box, loc) {
  if (!box) return;
  if (!Auth.loggedIn) {
    if (box.dataset.guest === 'show') { clear(box); box.hidden = false; box.append(h('h2', null, 'Recommended for you'), h('p', { class: 'muted' }, h('a', { href: '/login?next=' + encodeURIComponent(location.pathname) }, 'Log in'), ' to get suggestions based on the events you have been to.')); }
    return;
  }
  let center = loc;
  if (!center) { try { center = JSON.parse(localStorage.getItem('mapCenter')); } catch (e) { center = null; } }
  const qs = center && isFinite(center.lat) && isFinite(center.lng) ? '?lat=' + center.lat + '&lng=' + center.lng : '';
  try {
    const recs = await api('/recommendations' + qs);
    clear(box);
    if (!recs.length) { box.hidden = true; return; }
    box.hidden = false;
    box.append(h('h2', null, 'Recommended for you'), h('div', { class: 'rec-grid' }, recs.map(recCard)));
  } catch (e) { box.hidden = true; }
}
function recCard(r) {
  const href = r.kind === 'COMMUNITY' ? '/community' : eventUrl({ id: r.id, title: r.title });
  return h('a', { class: 'rec-card', href },
    h('span', { class: 'ticket-cat' }, r.category || (r.kind === 'COMMUNITY' ? 'Community' : 'Event')),
    h('strong', null, r.title),
    h('span', { class: 'muted small' }, when(r.startTime) + (r.venueName ? ' · ' + r.venueName : '') + (r.distanceKm != null ? ' · ' + r.distanceKm + ' km' : '')),
    h('span', { class: 'rec-why' }, r.reason),
    r.kind === 'COMMUNITY' ? h('span', { class: 'slot-tag' }, 'Community') : null);
}

/* ---------- ticket card used by home + explore ---------- */
const SLOT_LABELS = { MORNING: 'Morning', AFTERNOON: 'Afternoon', EVENING: 'Evening', NIGHT: 'Night' };
function eventCard(e) {
  return h('a', { class: 'ticket', href: eventUrl(e) },
    h('div', { class: 'ticket-top' },
      h('span', { class: 'ticket-cat' }, e.category || 'Event'),
      h('h3', null, e.title),
      h('p', { class: 'muted' }, (e.description || '').slice(0, 110) + ((e.description || '').length > 110 ? '…' : '')),
      e.nextShow ? h('p', { class: 'next-show' }, 'Next: ' + when(e.nextShow) + (e.venues && e.venues.length ? ' · ' + e.venues[0] + (e.venues.length > 1 ? ' +' + (e.venues.length - 1) : '') : '')) : null,
      e.slots && e.slots.length ? h('div', { class: 'tags' }, e.slots.map(s => h('span', { class: 'slot-tag' }, SLOT_LABELS[s] || s))) : null),
    h('div', { class: 'ticket-bottom' }, h('span', null, e.language || ''), h('span', null, e.durationMin ? e.durationMin + ' min' : '')));
}

document.addEventListener('DOMContentLoaded', () => { Theme.apply(Theme.current); renderNav(); renderFooter(); });