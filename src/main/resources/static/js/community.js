'use strict';
/* Community page: events with RSVP, squads to explore, create and join, and "My squads" with the roster
   (host accepts or declines requests) and the squad chat. Everything comes from the API. */

const TABS = [['events', 'Events'], ['squads', 'Squads'], ['mine', 'My squads']];
const CHAT_POLL_MS = 4000;
const CATEGORIES = ['Concert', 'Comedy', 'Theatre', 'Dance', 'Meetup', 'Workshop', 'Sports', 'Other'];

const state = {
  tab: 'events',
  events: [], squads: [], mine: [], pending: [],
  rsvps: new Set(),
  q: '', filterEvent: '',
  selected: null, detail: null,
  chat: { id: null, seen: new Set(), last: null, timer: null },
};
const panel = document.getElementById('panel');
const tabsBox = document.getElementById('ctabs');

/* ---------- small helpers ---------- */
function cut(s, n) { const t = String(s || '').replace(/\s+/g, ' ').trim(); return t.length > n ? t.slice(0, n - 1).trimEnd() + '…' : t; }
function initials(name) { return String(name || '?').split(/\s+/).filter(Boolean).slice(0, 2).map(w => w[0].toUpperCase()).join('') || '?'; }
function priceText(p) { return Number(p) === 0 ? 'Free' : money(p); }
function myEntry(squadId) { return state.mine.find(m => m.squad.id === squadId) || null; }
function needLogin() { if (Auth.loggedIn) return false; goLogin(); return true; }

/* A small accessible dialog. Returns { close }. */
function dialog(title, content) {
  const root = document.getElementById('modal-root');
  const opener = document.activeElement;
  const close = () => { clear(root); document.removeEventListener('keydown', onKey); if (opener && opener.focus) opener.focus(); };
  const onKey = e => { if (e.key === 'Escape') close(); };
  document.addEventListener('keydown', onKey);
  clear(root);
  root.append(h('div', { class: 'backdrop', onclick: e => { if (e.target.classList.contains('backdrop')) close(); } },
    h('div', { class: 'modal wide', role: 'dialog', 'aria-modal': 'true', 'aria-labelledby': 'dlg-title' },
      h('h2', { id: 'dlg-title' }, title), content)));
  const first = root.querySelector('input,select,textarea,button');
  if (first) first.focus();
  return { close };
}
function field(label, input, hint) {
  const id = input.id;
  return h('div', null, h('label', { for: id }, label), input, hint ? h('div', { class: 'field-hint' }, hint) : null);
}

/* ---------- loading ---------- */
async function loadPublic() {
  const [events, squads] = await Promise.all([api('/public/community/events'), api('/public/community/squads')]);
  state.events = events; state.squads = squads;
}
async function loadMine() {
  if (!Auth.loggedIn) { state.mine = []; state.rsvps = new Set(); state.pending = []; return; }
  const jobs = [api('/community/squads/mine', { auth: true }), api('/community/rsvps/mine', { auth: true })];
  if (Auth.isAdmin) jobs.push(api('/admin/community/events/pending', { auth: true }));
  const [mine, rsvps, pending] = await Promise.all(jobs);
  state.mine = mine; state.rsvps = new Set(rsvps); state.pending = pending || [];
}

/* ---------- tabs ---------- */
function tabFromHash() { const t = location.hash.slice(1); return TABS.some(x => x[0] === t) ? t : 'events'; }
function renderTabs() {
  clear(tabsBox);
  TABS.forEach(([id, label]) => tabsBox.append(h('button', { class: 'btn', type: 'button', role: 'tab', 'aria-selected': String(state.tab === id),
    onclick: () => { if (location.hash.slice(1) === id) route(); else location.hash = id; } }, label)));
}
function route() {
  stopChat();
  state.tab = tabFromHash();
  showAlert('');
  renderTabs();
  if (state.tab === 'events') renderEvents();
  else if (state.tab === 'squads') renderSquads();
  else renderMine();
}

/* ====================================================== EVENTS */
function renderEvents() {
  clear(panel);
  const search = h('input', { type: 'search', id: 'ev-q', placeholder: 'Search events, places, categories', value: state.q, maxlength: 100, 'aria-label': 'Search events' });
  const body = h('div');
  const fill = () => {
    clear(body);
    const q = state.q.trim().toLowerCase();
    const list = state.events.filter(e => !q || [e.title, e.locationName, e.category, e.tags].join(' ').toLowerCase().includes(q));
    if (Auth.isAdmin && state.pending.length) {
      body.append(h('h2', null, 'Waiting for your approval'),
        h('div', { class: 'grid' }, state.pending.map(pendingCard)), h('h2', { style: 'margin-top:2rem' }, 'Upcoming events'));
    }
    if (!list.length) { body.append(h('div', { class: 'empty' }, state.events.length ? 'No events match your search.' : 'No community events yet. Be the first to host one.')); return; }
    body.append(h('div', { class: 'grid' }, list.map(eventCard)));
  };
  search.addEventListener('input', debounce(() => { state.q = search.value; fill(); }, 200));
  panel.append(h('div', { class: 'bar' }, h('div', { class: 'bar-grow' }, search),
    h('button', { class: 'btn btn-primary', type: 'button', onclick: () => { if (!needLogin()) eventDialog(); } }, 'Host an event')), body);
  fill();
}

function eventCard(e) {
  const going = state.rsvps.has(e.id);
  const full = e.maxCapacity != null && e.rsvpCount >= e.maxCapacity;
  const tags = String(e.tags || '').split(',').map(s => s.trim().replace(/^#/, '')).filter(Boolean).slice(0, 3);
  const btn = h('button', { class: 'btn btn-small ' + (going ? '' : 'btn-primary'), type: 'button', disabled: !going && full, onclick: () => toggleRsvp(e, btn) },
    going ? 'Cancel RSVP' : full ? 'Full' : 'RSVP');
  return h('article', { class: 'ticket' },
    h('div', { class: 'ticket-top' },
      h('span', { class: 'ticket-cat' }, e.category || 'Event'),
      h('h3', null, e.title),
      h('p', { class: 'muted' }, cut(e.description, 110)),
      h('p', { class: 'muted small' }, (e.locationName ? e.locationName + ' · ' : '') + when(e.startTime)),
      tags.length ? h('div', { class: 'tags' }, tags.map(t => h('span', { class: 'tag-chip' }, '#' + t))) : null,
      h('div', { class: 'card-actions' }, btn, eventExtras(e, going), going ? h('span', { class: 'badge badge-confirmed' }, 'You’re going') : null)),
    h('div', { class: 'ticket-bottom' },
      h('span', null, e.rsvpCount + (e.maxCapacity != null ? ' of ' + e.maxCapacity : '') + ' going'), h('span', null, priceText(e.price))));
}

function pendingCard(e) {
  const btn = h('button', { class: 'btn btn-primary btn-small', type: 'button', onclick: async () => {
    btn.disabled = true;
    try {
      await api('/admin/community/events/' + e.id + '/approve', { method: 'POST', auth: true });
      showAlert('“' + e.title + '” is now published.', 'success');
      await loadPublic(); await loadMine(); renderEvents();
    } catch (err) { btn.disabled = false; showAlert(errorText(err)); }
  } }, 'Approve');
  return h('article', { class: 'ticket' },
    h('div', { class: 'ticket-top' }, h('span', { class: 'ticket-cat' }, e.category || 'Event'), h('h3', null, e.title),
      h('p', { class: 'muted' }, cut(e.description, 110)),
      h('p', { class: 'muted small' }, 'By ' + e.organizer + ' · ' + (e.locationName ? e.locationName + ' · ' : '') + when(e.startTime)),
      h('div', { class: 'card-actions' }, btn, rejectBtn(e))),
    h('div', { class: 'ticket-bottom' }, h('span', null, 'Pending approval'), h('span', null, priceText(e.price))));
}

async function toggleRsvp(e, btn) {
  if (needLogin()) return;
  btn.disabled = true; showAlert('');
  try {
    const going = state.rsvps.has(e.id);
    const res = await api('/community/events/' + e.id + '/rsvp', { method: going ? 'DELETE' : 'POST', auth: true });
    e.rsvpCount = res.rsvpCount;
    if (res.status === 'GOING') state.rsvps.add(e.id); else state.rsvps.delete(e.id);
    renderEvents();
  } catch (err) { btn.disabled = false; showAlert(errorText(err)); }
}

/* ---------- exact location (privacy rule), reports, blocking, leaving a squad, rejecting an event ---------- */
function eventExtras(e, going) {
  return [
    going ? h('button', { class: 'btn btn-small', type: 'button', onclick: () => showExactLocation(e) }, 'Exact location') : null,
    Auth.loggedIn ? h('button', { class: 'btn btn-small btn-ghost', type: 'button', onclick: () => reportDialog('EVENT', e.id, e.title) }, 'Report') : null,
  ];
}

async function showExactLocation(e) {
  showAlert('');
  try {
    const l = await api('/community/events/' + e.id + '/location', { auth: true });
    const osm = 'https://www.openstreetmap.org/?mlat=' + l.latitude + '&mlon=' + l.longitude + '#map=17/' + l.latitude + '/' + l.longitude;
    const dlg = dialog('Exact location', h('div', null,
      h('p', null, h('strong', null, l.locationName || e.title)),
      h('p', { class: 'muted' }, l.latitude + ', ' + l.longitude),
      h('p', null, h('a', { href: osm, target: '_blank', rel: 'noopener' }, 'Open in OpenStreetMap')),
      h('button', { class: 'btn', type: 'button', onclick: () => dlg.close() }, 'Close')));
  } catch (err) { showAlert(errorText(err)); }
}

function reportDialog(type, id, label) {
  if (needLogin()) return;
  const reason = h('select', { id: 'rp-reason' }, [['SPAM', 'Spam or advertising'], ['HARASSMENT', 'Harassment or abuse'], ['UNSAFE', 'Unsafe or dangerous'],
    ['FAKE', 'Fake or misleading'], ['OTHER', 'Something else']].map(([v, l]) => h('option', { value: v }, l)));
  const details = h('textarea', { id: 'rp-details', rows: 3, maxlength: 500, placeholder: 'Tell us what happened (optional)' });
  const err = h('div', { class: 'field-hint', role: 'alert' });
  const submit = h('button', { class: 'btn btn-primary', type: 'submit' }, 'Send report');
  const form = h('form', null, field('Reason', reason), field('Details', details), err,
    h('div', { class: 'row-between', style: 'margin-top:1rem' }, h('button', { class: 'btn', type: 'button', onclick: () => dlg.close() }, 'Cancel'), submit));
  const dlg = dialog('Report “' + cut(label, 40) + '”', form);
  form.addEventListener('submit', async ev => {
    ev.preventDefault(); submit.disabled = true;
    try {
      await api('/reports', { method: 'POST', auth: true, body: { targetType: type, targetId: id, reason: reason.value, details: details.value.trim() || null } });
      dlg.close(); showAlert('Thanks. Our team will take a look.', 'success');
    } catch (e) { err.textContent = errorText(e); submit.disabled = false; }
  });
}

function rejectBtn(e) {
  return h('button', { class: 'btn btn-small', type: 'button', onclick: () => {
    const why = h('textarea', { id: 'rj-why', rows: 3, maxlength: 200, placeholder: 'Reason (shown to the organizer, optional)' });
    const err = h('div', { class: 'field-hint', role: 'alert' });
    const ok = h('button', { class: 'btn btn-primary', type: 'submit' }, 'Reject event');
    const form = h('form', null, field('Reason', why), err,
      h('div', { class: 'row-between', style: 'margin-top:1rem' }, h('button', { class: 'btn', type: 'button', onclick: () => dlg.close() }, 'Cancel'), ok));
    const dlg = dialog('Reject “' + cut(e.title, 40) + '”?', form);
    form.addEventListener('submit', async ev => {
      ev.preventDefault(); ok.disabled = true;
      try {
        await api('/admin/community/events/' + e.id + '/reject', { method: 'POST', auth: true, body: { reason: why.value.trim() } });
        dlg.close(); showAlert('“' + e.title + '” was rejected.', 'success');
        await loadPublic(); await loadMine(); renderEvents();
      } catch (x) { err.textContent = errorText(x); ok.disabled = false; }
    });
  } }, 'Reject');
}

async function blockUser(r) {
  if (!confirm('Block ' + r.name + '? They cannot join your squads and their chat messages are hidden from you.')) return;
  showAlert('');
  try {
    await api('/blocks/' + r.userId, { method: 'POST', auth: true });
    showAlert(r.name + ' is blocked.', 'success');
    await loadMine(); stopChat(); renderMine();
  } catch (err) { showAlert(errorText(err)); }
}

async function leaveCurrentSquad(s) {
  if (!confirm('Leave “' + s.name + '”?')) return;
  showAlert('');
  try {
    await api('/squads/' + s.id + '/leave', { method: 'POST', auth: true });
    showAlert('You left the squad.', 'success');
    stopChat(); state.selected = null;
    await loadPublic(); await loadMine(); renderMine();
  } catch (err) { showAlert(errorText(err)); }
}

function eventDialog() {
  const title = h('input', { id: 'f-title', required: true, maxlength: 200 });
  const desc = h('textarea', { id: 'f-desc', rows: 3, maxlength: 2000 });
  const cat = h('input', { id: 'f-cat', maxlength: 50, list: 'cat-list', placeholder: 'Concert' });
  const tags = h('input', { id: 'f-tags', maxlength: 255, placeholder: 'live, outdoor, friends' });
  const place = h('input', { id: 'f-place', maxlength: 200, placeholder: 'Venue or area, city' });
  const start = h('input', { id: 'f-start', type: 'datetime-local', required: true });
  const cap = h('input', { id: 'f-cap', type: 'number', min: 1, placeholder: 'No limit' });
  const price = h('input', { id: 'f-price', type: 'number', min: 0, step: '0.01', value: '0', required: true });
  const lat = h('input', { id: 'f-lat', type: 'number', step: 'any', min: -90, max: 90, required: true });
  const lng = h('input', { id: 'f-lng', type: 'number', step: 'any', min: -180, max: 180, required: true });
  const msg = h('div', { id: 'dlg-alert' });
  const locate = h('button', { class: 'btn btn-small', type: 'button', onclick: () => {
    if (!navigator.geolocation) { showAlert('Your browser cannot share a location. Type the coordinates instead.', 'warn', 'dlg-alert'); return; }
    navigator.geolocation.getCurrentPosition(
      p => { lat.value = p.coords.latitude.toFixed(6); lng.value = p.coords.longitude.toFixed(6); showAlert('', 'success', 'dlg-alert'); },
      () => showAlert('Could not read your location. Type the coordinates instead.', 'warn', 'dlg-alert'));
  } }, 'Use my location');
  const submit = h('button', { class: 'btn btn-primary', type: 'submit' }, 'Submit event');
  const form = h('form', null,
    h('datalist', { id: 'cat-list' }, CATEGORIES.map(c => h('option', { value: c }))),
    field('Title', title), field('Description', desc),
    h('div', { class: 'row' }, field('Category', cat), field('Tags', tags, 'Comma separated')),
    field('Place name', place), field('Starts', start),
    h('div', { class: 'row' }, field('Capacity', cap, 'Leave empty for no limit'), field('Price (INR)', price)),
    h('div', { class: 'row' }, field('Latitude', lat), field('Longitude', lng)),
    h('div', { style: 'margin:.5rem 0' }, locate, h('span', { class: 'field-hint', style: 'margin-left:.5rem' }, 'Used to place the event. Other people only see the place name.')),
    msg,
    h('p', { class: 'field-hint' }, Auth.isAdmin ? 'As an admin, your event is published straight away.' : 'An admin reviews new events before they appear.'),
    h('div', { class: 'row', style: 'margin-top:1rem' }, submit, h('button', { class: 'btn', type: 'button', onclick: () => dlg.close() }, 'Cancel')));
  const dlg = dialog('Host an event', form);
  form.addEventListener('submit', async ev => {
    ev.preventDefault();
    submit.disabled = true; showAlert('', 'error', 'dlg-alert');
    try {
      const created = await api('/community/events', { method: 'POST', auth: true, body: {
        title: title.value.trim(), description: desc.value.trim() || null, category: cat.value.trim() || null, tags: tags.value.trim() || null,
        latitude: Number(lat.value), longitude: Number(lng.value), locationName: place.value.trim() || null,
        startTime: start.value.length === 16 ? start.value + ':00' : start.value,
        maxCapacity: cap.value ? Number(cap.value) : null, price: Number(price.value || 0) } });
      dlg.close();
      showAlert(created.status === 'APPROVED' ? 'Your event is published.' : 'Thanks. Your event is waiting for an admin to approve it.', 'success');
      await loadPublic(); await loadMine(); renderEvents();
    } catch (err) { submit.disabled = false; showAlert(errorText(err), 'error', 'dlg-alert'); }
  });
}

/* ====================================================== SQUADS */
function renderSquads() {
  clear(panel);
  const eventsWithSquads = [...new Map(state.squads.map(s => [s.eventId, s.eventTitle])).entries()];
  const select = h('select', { id: 'sq-event', 'aria-label': 'Filter by event' }, h('option', { value: '' }, 'All events'),
    eventsWithSquads.map(([id, t]) => h('option', { value: String(id), selected: String(id) === state.filterEvent }, t)));
  const search = h('input', { type: 'search', placeholder: 'Search squad or host', value: state.q, maxlength: 100, 'aria-label': 'Search squads' });
  const body = h('div');
  const fill = () => {
    clear(body);
    const q = state.q.trim().toLowerCase();
    const list = state.squads.filter(s => (!state.filterEvent || String(s.eventId) === state.filterEvent) &&
      (!q || [s.name, s.host, s.eventTitle].join(' ').toLowerCase().includes(q)));
    if (!list.length) { body.append(h('div', { class: 'empty' }, state.squads.length ? 'No squads match.' : 'No squads yet. Start one for an upcoming event.')); return; }
    body.append(h('div', { class: 'grid' }, list.map(squadCard)));
  };
  select.addEventListener('change', () => { state.filterEvent = select.value; fill(); });
  search.addEventListener('input', debounce(() => { state.q = search.value; fill(); }, 200));
  panel.append(h('div', { class: 'bar' }, h('div', null, select), h('div', { class: 'bar-grow' }, search),
    h('button', { class: 'btn btn-primary', type: 'button', onclick: () => { if (!needLogin()) squadDialog(); } }, 'Create a squad')), body);
  fill();
}

function squadCard(s) {
  const me = myEntry(s.id);
  const left = s.maxMembers - s.memberCount;
  let action;
  if (me && (me.myRole === 'HOST' || me.myRole === 'ACCEPTED')) action = h('button', { class: 'btn btn-small', type: 'button', onclick: () => openSquad(s.id) }, 'Open squad');
  else if (me && me.myRole === 'PENDING') action = h('button', { class: 'btn btn-small', type: 'button', disabled: true }, 'Request sent');
  else if (me && me.myRole === 'REJECTED') action = h('button', { class: 'btn btn-small', type: 'button', disabled: true }, 'Not accepted');
  else action = h('button', { class: 'btn btn-small btn-primary', type: 'button', disabled: left <= 0, onclick: () => requestJoin(s, action) }, left <= 0 ? 'Full' : 'Ask to join');
  return h('article', { class: 'ticket' },
    h('div', { class: 'ticket-top' },
      h('div', { class: 'row-between' }, h('span', { class: 'ticket-cat' }, cut(s.eventTitle, 28)),
        h('span', { class: 'spots' + (left <= 1 ? ' spots-low' : '') }, left <= 0 ? 'Full' : left + (left === 1 ? ' spot left' : ' spots left'))),
      h('h3', null, s.name),
      h('p', { class: 'muted small' }, (s.locationName ? s.locationName + ' · ' : '') + when(s.eventStart))),
    h('div', { class: 'ticket-bottom' },
      h('span', { class: 'who' }, h('span', { class: 'avatar', 'aria-hidden': 'true' }, initials(s.host)), s.host), action));
}

async function requestJoin(s, btn) {
  if (needLogin()) return;
  btn.disabled = true; showAlert('');
  try {
    await api('/squads/' + s.id + '/join', { method: 'POST', auth: true });
    showAlert('Request sent to ' + s.host + '. You’ll see it under My squads once they answer.', 'success');
    await loadMine(); renderSquads();
  } catch (err) { btn.disabled = false; showAlert(errorText(err)); }
}

function squadDialog() {
  if (!state.events.length) { showAlert('Squads belong to events, and there are no upcoming events yet.', 'warn'); return; }
  const ev = h('select', { id: 's-event', required: true }, state.events.map(e => h('option', { value: String(e.id) }, e.title + ' (' + when(e.startTime) + ')')));
  const name = h('input', { id: 's-name', required: true, maxlength: 100, placeholder: 'Front Row Crew' });
  const max = h('input', { id: 's-max', type: 'number', min: 2, max: 20, value: '5', required: true });
  const submit = h('button', { class: 'btn btn-primary', type: 'submit' }, 'Create squad');
  const form = h('form', null, field('Event', ev), field('Squad name', name), field('Maximum members, including you', max, '2 to 20'), h('div', { id: 'dlg-alert' }),
    h('div', { class: 'row', style: 'margin-top:1rem' }, submit, h('button', { class: 'btn', type: 'button', onclick: () => dlg.close() }, 'Cancel')));
  const dlg = dialog('Create a squad', form);
  form.addEventListener('submit', async e => {
    e.preventDefault(); submit.disabled = true;
    try {
      const sq = await api('/community/squads', { method: 'POST', auth: true, body: { eventId: Number(ev.value), name: name.value.trim(), maxMembers: Number(max.value) } });
      dlg.close();
      await loadPublic(); await loadMine();
      state.selected = sq.id; location.hash = 'mine'; if (tabFromHash() === 'mine' && state.tab === 'mine') route();
    } catch (err) { submit.disabled = false; showAlert(errorText(err), 'error', 'dlg-alert'); }
  });
}

/* ====================================================== MY SQUADS */
function renderMine() {
  clear(panel);
  if (!Auth.loggedIn) { panel.append(h('div', { class: 'empty' }, h('a', { href: '/login?next=' + encodeURIComponent('/community#mine') }, 'Log in'), ' to see your squads.')); return; }
  if (!state.mine.length) { panel.append(h('div', { class: 'empty' }, 'You are not in a squad yet. ', h('a', { href: '#squads' }, 'Find or start one'), '.')); return; }
  if (!state.selected || !myEntry(state.selected)) state.selected = state.mine[0].squad.id;
  const list = h('nav', { class: 'squad-list', 'aria-label': 'My squads' }, state.mine.map(m => h('button', {
    type: 'button', class: 'squad-item', 'aria-current': m.squad.id === state.selected ? 'true' : false, onclick: () => openSquad(m.squad.id) },
    h('strong', null, m.squad.name), h('span', { class: 'muted small' }, cut(m.squad.eventTitle, 30)), h('span', { class: 'badge badge-' + roleClass(m.myRole) }, roleText(m.myRole)))));
  const detail = h('div', { class: 'squad-detail', id: 'squad-detail' });
  panel.append(h('div', { class: 'squad-layout' }, list, detail));
  loadDetail();
}
function roleText(r) { return r === 'HOST' ? 'Host' : r === 'ACCEPTED' ? 'Member' : r === 'PENDING' ? 'Request sent' : 'Not accepted'; }
function roleClass(r) { return r === 'PENDING' ? 'pending' : r === 'REJECTED' ? 'cancelled' : 'confirmed'; }

function openSquad(id) { state.selected = id; if (state.tab !== 'mine') location.hash = 'mine'; else { stopChat(); renderMine(); } }

async function loadDetail() {
  const box = document.getElementById('squad-detail');
  const entry = myEntry(state.selected);
  if (!box || !entry) return;
  if (entry.myRole === 'PENDING') { box.append(h('div', { class: 'empty' }, 'Waiting for ' + entry.squad.host + ' to answer your request. ',
    h('button', { class: 'btn btn-small', type: 'button', onclick: () => leaveCurrentSquad(entry.squad) }, 'Withdraw request'))); return; }
  if (entry.myRole === 'REJECTED') { box.append(h('div', { class: 'empty' }, entry.squad.host + ' did not accept this request. You can look for another squad.')); return; }
  setLoading(box);
  try {
    state.detail = await api('/community/squads/' + state.selected, { auth: true });
    if (!document.getElementById('squad-detail')) return;
    drawDetail(box);
  } catch (err) { clear(box); showAlert(errorText(err)); }
}

function drawDetail(box) {
  const d = state.detail, s = d.squad, host = d.myRole === 'HOST';
  clear(box);
  const roster = h('ul', { class: 'roster' }, d.roster.map(r => h('li', null,
    h('span', { class: 'avatar', 'aria-hidden': 'true' }, initials(r.name)),
    h('span', { class: 'grow' }, h('strong', null, r.name), h('span', { class: 'muted small' }, r.role === 'HOST' ? 'Host' : 'Member'),
      r.bio ? h('span', { class: 'muted small roster-bio' }, r.bio) : null,
      r.interests && r.interests.length ? h('span', { class: 'tags' }, r.interests.slice(0, 5).map(i => h('span', { class: 'slot-tag' }, i))) : null),
    r.status === 'PENDING' && host ? h('span', { class: 'row-btns' },
      h('button', { class: 'btn btn-primary btn-small', type: 'button', onclick: () => decide(r, 'accept') }, 'Accept'),
      h('button', { class: 'btn btn-small', type: 'button', onclick: () => decide(r, 'decline') }, 'Decline'))
      : h('span', { class: 'badge badge-confirmed' }, r.status === 'PENDING' ? 'Pending' : 'In'),
    r.userId !== d.meId ? h('span', { class: 'row-btns' },
      h('button', { class: 'btn btn-small btn-ghost', type: 'button', onclick: () => blockUser(r) }, 'Block'),
      h('button', { class: 'btn btn-small btn-ghost', type: 'button', onclick: () => reportDialog('USER', r.userId, r.name) }, 'Report')) : null)));
  const log = h('div', { class: 'chat-log', id: 'chat-log', role: 'log', 'aria-live': 'polite', 'aria-label': 'Squad chat' });
  const status = h('div', { class: 'field-hint', id: 'chat-status' });
  const input = h('input', { id: 'chat-input', maxlength: 500, autocomplete: 'off', placeholder: 'Message your squad', 'aria-label': 'Message' });
  const send = h('button', { class: 'btn btn-primary', type: 'submit' }, 'Send');
  const form = h('form', { class: 'chat-form' }, input, send);
  form.addEventListener('submit', async e => {
    e.preventDefault();
    const text = input.value.trim();
    if (!text) return;
    send.disabled = true;
    try {
      const m = await api('/squads/' + s.id + '/messages', { method: 'POST', auth: true, body: { message: text } });
      input.value = ''; addMessages([m]);
    } catch (err) { status.textContent = errorText(err); }
    send.disabled = false; input.focus();
  });
  box.append(
    h('div', { class: 'panel' }, h('span', { class: 'ticket-cat' }, cut(s.eventTitle, 40)), h('h2', null, s.name),
      h('p', { class: 'muted' }, (s.locationName ? s.locationName + ' · ' : '') + when(s.eventStart) + ' · ' + s.memberCount + ' of ' + s.maxMembers + ' members'),
      h('div', { class: 'card-actions' },
        host ? null : h('button', { class: 'btn btn-small', type: 'button', onclick: () => leaveCurrentSquad(s) }, 'Leave squad'),
        h('button', { class: 'btn btn-small btn-ghost', type: 'button', onclick: () => reportDialog('SQUAD', s.id, s.name) }, 'Report squad'))),
    h('div', { class: 'cols-2' },
      h('div', { class: 'panel' }, h('h3', null, 'Squad roster'), roster),
      h('div', { class: 'panel' }, h('h3', null, 'Squad chat'), log, status, form)));
  startChat(s.id);
}

async function decide(r, action) {
  showAlert('');
  try {
    await api('/squads/' + state.selected + '/members/' + r.userId + '/' + action, { method: 'POST', auth: true });
    await loadPublic(); await loadMine();
    stopChat(); renderMine();
  } catch (err) { showAlert(errorText(err)); }
}

/* ---------- chat: ask for messages newer than the last one every few seconds ---------- */
function startChat(id) {
  stopChat();
  state.chat = { id, seen: new Set(), last: null, timer: null };
  pollChat();
  state.chat.timer = setInterval(() => { if (!document.hidden) pollChat(); }, CHAT_POLL_MS);
}
function stopChat() { if (state.chat.timer) clearInterval(state.chat.timer); state.chat = { id: null, seen: new Set(), last: null, timer: null }; }
async function pollChat() {
  const c = state.chat;
  if (!c.id) return;
  const status = document.getElementById('chat-status');
  try {
    const msgs = await api('/squads/' + c.id + '/messages' + (c.last ? '?after=' + encodeURIComponent(c.last) : ''), { auth: true });
    if (c.id !== state.chat.id) return;          // the user switched squads while this was loading
    addMessages(msgs);
    if (status) status.textContent = '';
  } catch (err) { if (status && c.id === state.chat.id) status.textContent = 'Trying to reconnect…'; }
}
function addMessages(msgs) {
  const log = document.getElementById('chat-log');
  const c = state.chat;
  if (!log) return;
  const nearBottom = log.scrollHeight - log.scrollTop - log.clientHeight < 60;
  msgs.forEach(m => {
    if (c.seen.has(m.id)) return;
    c.seen.add(m.id);
    if (!c.last || m.sentAt > c.last) c.last = m.sentAt;
    const mine = state.detail && m.sender === state.detail.me;
    log.append(h('div', { class: 'msg' + (mine ? ' msg-mine' : '') },
      h('div', { class: 'msg-meta' }, (mine ? 'You' : m.sender) + ' · ' + new Date(m.sentAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })),
      h('div', { class: 'msg-text' }, m.message)));
  });
  if (!log.childElementCount) return;
  if (nearBottom || msgs.length === 1) log.scrollTop = log.scrollHeight;
}

/* ---------- start ---------- */
async function init() {
  setLoading(panel);
  try { await loadPublic(); await loadMine(); } catch (err) { clear(panel); showAlert(errorText(err)); return; }
  window.addEventListener('hashchange', route);
  window.addEventListener('pagehide', stopChat);
  route();
}
init();
