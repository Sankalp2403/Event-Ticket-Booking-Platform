'use strict';
/* Seat map + selection tray + hold countdown + checkout. */
const showId = pathId('book', 'show');
const eventId = Number(param('event')) || null;
if (!showId) showAlert('No show selected.');
const HOLD_KEY = 'hold:' + showId;

let seats = [];
const selected = new Set();
let holding = null;     // { bookingId, deadline, total, count }
let done = null;        // { bookingId, total }
let busy = false, timer = null;

// Zoom State
let currentScale = 1;

async function init() {
  if (!showId) return;
  setCanonical('/book/' + showId);
  if (eventId) loadHeader();
  restoreHold();
  try { await loadSeats(); } catch (e) { showAlert(errorText(e)); }
  initSquadBox();
  setInterval(() => { if (!holding && !busy && !document.hidden) loadSeats().catch(() => {}); }, 10000);
}

/* "Sit together": asks the server for seats for a whole squad (side by side when a row has room) and selects them. */
async function initSquadBox() {
  if (!Auth.loggedIn) return;
  let mine;
  try { mine = (await api('/community/squads/mine', { auth: false })).filter(m => m.myRole === 'HOST' || m.myRole === 'ACCEPTED'); } catch (e) { return; }
  if (!mine.length) return;
  const sel = h('select', { id: 'squad-pick', 'aria-label': 'Squad' }, mine.map(m => h('option', { value: m.squad.id }, m.squad.name + ' (' + m.squad.memberCount + ' going)')));
  const note = h('span', { class: 'muted small', id: 'squad-note', role: 'status' });
  const go = h('button', { class: 'btn btn-small', type: 'button' }, 'Sit together');
  go.addEventListener('click', async () => {
    if (holding || done) { note.textContent = 'Finish or release your current hold first.'; return; }
    go.disabled = true; note.textContent = '';
    try {
      const r = await api('/squads/' + sel.value + '/seat-suggestion?showId=' + showId, { auth: true });
      if (!r.seats.length) { note.textContent = r.message; }
      else {
        selected.clear(); r.seats.slice(0, MAX_SEATS).forEach(s => selected.add(s.showSeatId));
        renderMap(); renderTray();
        note.textContent = r.message + ' Hold them to reserve.';
      }
    } catch (e) { note.textContent = errorText(e); }
    go.disabled = false;
  });
  const box = document.getElementById('squad-box');
  box.append(h('strong', null, 'Going with a squad?'), sel, go, note);
  box.hidden = false;
}

async function loadHeader() {
  try {
    const [ev, shows] = await Promise.all([api('/public/events/' + eventId), api('/public/events/' + eventId + '/shows')]);
    const s = shows.find(x => x.id === showId);
    document.getElementById('title').textContent = ev.title;
    document.title = 'Seats for ' + ev.title + ' | Ticketing';
    setCrumbs([['Home', '/'], ['Events', '/events'], [ev.title, eventUrl(ev)], ['Choose seats', '']]);
    if (s) document.getElementById('subtitle').textContent = when(s.startTime) + ' at ' + s.venueName + ', ' + s.city;
  } catch (e) { /* header is optional */ }
}

async function loadSeats() {
  seats = await api('/public/shows/' + showId + '/seats');
  const free = new Set(seats.filter(s => s.status === 'AVAILABLE').map(s => s.showSeatId));
  let lost = 0;
  [...selected].forEach(id => { if (!free.has(id)) { selected.delete(id); lost++; } });
  if (lost) showAlert(lost + (lost === 1 ? ' seat was' : ' seats were') + ' taken by someone else and removed from your selection.', 'warn');
  renderMap(); renderTray();
}

/* ---------- seat map: grouped by category, then row ---------- */
function renderMap() {
  const map = document.getElementById('seat-map');
  clear(map);
  if (!seats.length) { map.append(h('p', { class: 'muted' }, 'This show has no seats.')); return; }
  const cats = new Map();
  seats.forEach(s => {
    const c = s.category || 'Seats';
    if (!cats.has(c)) cats.set(c, new Map());
    const rows = cats.get(c);
    if (!rows.has(s.row)) rows.set(s.row, []);
    rows.get(s.row).push(s);
  });
  cats.forEach((rows, cat) => {
    const prices = [...rows.values()].flat().map(s => Number(s.price));
    const lo = Math.min(...prices), hi = Math.max(...prices);
    map.append(h('div', { class: 'cat-break' }, cat + ' · ' + (lo === hi ? money(lo) : money(lo) + ' to ' + money(hi))));
    rows.forEach((list, label) => {
      list.sort((a, b) => a.seatNo - b.seatNo);
      const line = h('div', { class: 'seat-row', role: 'group', 'aria-label': 'Row ' + label }, h('span', { class: 'row-label' }, label));
      list.forEach(s => line.append(seatBtn(s)));
      map.append(line);
    });
  });
}

function seatBtn(s) {
  const isSel = selected.has(s.showSeatId);
  const kind = isSel ? 'selected' : s.status.toLowerCase();
  const can = s.status === 'AVAILABLE' && !holding && !done;
  const label = 'Row ' + s.row + ' seat ' + s.seatNo + ', ' + money(s.price) + ', ' + (isSel ? 'selected' : s.status.toLowerCase());
  return h('button', { type: 'button', class: 'seat seat-' + kind, disabled: !can && !isSel || (isSel && !!holding), 'aria-pressed': String(isSel),
    'aria-label': label, title: label, onclick: () => toggle(s.showSeatId) }, String(s.seatNo));
}

function toggle(id) {
  if (holding) return;
  if (done) done = null;
  showAlert('');
  if (selected.has(id)) selected.delete(id);
  else if (selected.size >= MAX_SEATS) { showAlert('You can select at most ' + MAX_SEATS + ' seats.', 'warn'); return; }
  else selected.add(id);
  renderMap(); renderTray();
}

/* ---------- zoom controls ---------- */
function zoomIn() {
  if (currentScale < 1.8) {
    currentScale += 0.15;
    applyZoom();
  }
}

function zoomOut() {
  if (currentScale > 0.6) {
    currentScale -= 0.15;
    applyZoom();
  }
}

function resetZoom() {
  currentScale = 1;
  applyZoom();
}

function applyZoom() {
  const container = document.getElementById('seat-map-container');
  if (container) {
    container.style.transform = `scale(${currentScale})`;
  }
}

/* ---------- tray ---------- */
function seatLabel(id) { const s = seats.find(x => x.showSeatId === id); return s ? s.row + s.seatNo : '#' + id; }
function selectedTotal() { return [...selected].reduce((t, id) => t + Number((seats.find(s => s.showSeatId === id) || {}).price || 0), 0); }

function renderTray() {
  const box = document.getElementById('tray');
  clear(box);
  if (done) {
    box.append(h('div', { class: 'success-ticket' }, h('div', { class: 'big' }, '🎫'), h('h2', null, 'You’re booked'),
      h('p', { class: 'muted' }, 'Booking #' + done.bookingId + ' · ' + money(done.total)),
      h('a', { class: 'btn btn-primary btn-block', href: '/bookings' }, 'View my bookings'),
      h('button', { class: 'btn btn-block', style: 'margin-top:.5rem', type: 'button', onclick: () => { done = null; renderMap(); renderTray(); } }, 'Book more seats')));
    return;
  }
  if (holding) {
    box.append(h('h2', null, 'Seats held for you'),
      h('p', { class: 'muted', style: 'margin:0' }, 'Pay within'),
      h('div', { class: 'countdown', id: 'countdown', role: 'timer' }, remaining()),
      h('div', { class: 'total' }, money(holding.total)),
      h('button', { class: 'btn btn-stub btn-block', type: 'button', disabled: busy, onclick: checkout }, 'Pay now'),
      h('p', { class: 'field-hint' }, 'Not paying? Do nothing. Unpaid seats go back on sale when the timer ends.'));
    return;
  }
  box.append(h('h2', null, 'Your seats'));
  if (!selected.size) { box.append(h('p', { class: 'muted' }, 'Pick up to ' + MAX_SEATS + ' seats on the map.')); return; }
  box.append(h('div', { class: 'tray-list' }, [...selected].map(id => h('span', { class: 'tag' }, seatLabel(id)))),
    h('div', { class: 'total' }, money(selectedTotal())),
    h('p', { class: 'field-hint' }, selected.size + ' of ' + MAX_SEATS + ' seats. Holding keeps them for ' + HOLD_MINUTES + ' minutes.'),
    h('button', { class: 'btn btn-primary btn-block', type: 'button', disabled: busy, onclick: hold }, busy ? 'Holding…' : 'Hold seats'),
    h('button', { class: 'btn btn-ghost btn-block', type: 'button', style: 'margin-top:.4rem', onclick: () => { selected.clear(); renderMap(); renderTray(); } }, 'Clear'));
}

/* ---------- hold ---------- */
async function hold() {
  if (!Auth.loggedIn) { goLogin(); return; }
  if (!selected.size || busy) return;
  busy = true; showAlert(''); renderTray();
  try {
    const r = await api('/bookings/hold', { method: 'POST', auth: true, body: { showId, seatIds: [...selected] } });
    holding = { bookingId: r.bookingId, deadline: deadlineFrom(r.expiresAt), total: r.totalAmount };
    saveHold();
    selected.clear();
    startTimer();
    showAlert('Seats held. Pay within ' + HOLD_MINUTES + ' minutes or they go back on sale.', 'success');
  } catch (e) {
    showAlert(e.status === 409 ? 'Someone just took one of those seats. Pick again.' : errorText(e), e.status === 409 ? 'warn' : 'error');
    selected.clear();
  } finally { busy = false; renderMap(); renderTray(); loadSeats().catch(() => {}); }
}

/* expiresAt arrives without a timezone. Try it as UTC, then as local time; use whichever lands
    within the hold window. Otherwise count 10 minutes from now. */
function deadlineFrom(iso) {
  const now = Date.now(), max = (HOLD_MINUTES + 1) * 60000;
  for (const s of [iso + 'Z', iso]) {
    const t = new Date(s).getTime();
    if (!isNaN(t) && t - now > 0 && t - now <= max) return t;
  }
  return now + HOLD_MINUTES * 60000;
}
function remaining() {
  const ms = Math.max(0, holding.deadline - Date.now());
  return String(Math.floor(ms / 60000)).padStart(2, '0') + ':' + String(Math.floor(ms % 60000 / 1000)).padStart(2, '0');
}
function startTimer() {
  stopTimer();
  timer = setInterval(() => {
    if (!holding) return stopTimer();
    if (holding.deadline <= Date.now()) return expired();
    const el = document.getElementById('countdown');
    if (el) { el.textContent = remaining(); el.classList.toggle('low', holding.deadline - Date.now() < 60000); }
  }, 1000);
}
function stopTimer() { if (timer) { clearInterval(timer); timer = null; } }
function expired(msg) {
  stopTimer(); holding = null; sessionStorage.removeItem(HOLD_KEY);
  showAlert(msg || 'Your hold expired and the seats were released. Pick again.', 'warn');
  renderMap(); renderTray(); loadSeats().catch(() => {});
}
function saveHold() { sessionStorage.setItem(HOLD_KEY, JSON.stringify(holding)); }
function restoreHold() {
  try {
    const h0 = JSON.parse(sessionStorage.getItem(HOLD_KEY) || 'null');
    if (h0 && h0.deadline > Date.now() && Auth.loggedIn) { holding = h0; startTimer(); } else sessionStorage.removeItem(HOLD_KEY);
  } catch (e) { sessionStorage.removeItem(HOLD_KEY); }
}
/* ---------- checkout ---------- */
function checkout() {
  if (!holding) return;
  openPayment({
    bookingId: holding.bookingId, amount: holding.total,
    onPaid: () => { stopTimer(); done = { bookingId: holding.bookingId, total: holding.total }; holding = null; sessionStorage.removeItem(HOLD_KEY);
      showAlert(''); renderMap(); renderTray(); loadSeats().catch(() => {}); },
    onExpired: e => expired(e.status === 410 ? 'Your hold expired before payment. Pick your seats again.' : errorText(e)),
  });
}
init();