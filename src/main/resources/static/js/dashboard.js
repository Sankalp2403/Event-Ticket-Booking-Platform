'use strict';
/* Admin console. The API has create endpoints only (POST venues, events, shows),
   so venues created here are remembered in this browser to fill the show form. */
const VKEY = 'admin:venues';
const $ = id => document.getElementById(id);
const logBox = $('log');
let logged = 0;

function venues() { try { return JSON.parse(localStorage.getItem(VKEY) || '[]'); } catch (e) { return []; } }
function remember(v) { const l = venues().filter(x => x.id !== v.id); l.push({ id: v.id, name: v.name, city: v.city }); localStorage.setItem(VKEY, JSON.stringify(l)); fillVenues(); }
function log(text) { if (!logged++) clear(logBox); logBox.prepend(h('div', null, text)); }

function fillVenues() {
  const sel = $('s-venue'); clear(sel);
  const l = venues();
  if (!l.length) sel.append(h('option', { value: '' }, 'No venues remembered'));
  l.forEach(v => sel.append(h('option', { value: v.id }, v.name + ', ' + v.city + ' (ID ' + v.id + ')')));
}
async function fillEvents() {
  const sel = $('s-event'); clear(sel);
  try {
    const p = await api('/public/events?page=0&size=100');
    if (!p.items.length) sel.append(h('option', { value: '' }, 'No events yet'));
    p.items.forEach(e => sel.append(h('option', { value: e.id }, e.title + ' (ID ' + e.id + ')')));
  } catch (e) { showAlert(errorText(e)); }
}

async function submit(form, fn) {
  const btn = form.querySelector('button[type=submit]');
  btn.disabled = true; showAlert('');
  try { await fn(); } catch (e) { showAlert(errorText(e)); }
  btn.disabled = false;
}

async function loadOccupancy() {
  const body = $('occ-table').querySelector('tbody'), sum = $('occ-summary');
  try {
    const r = await api('/admin/occupancy', { auth: true });
    const t = r.totals;
    sum.textContent = t.shows + ' shows · ' + t.booked + ' of ' + t.totalSeats + ' seats booked (' + t.occupancyPercent + '%) · revenue ' + money(t.revenue);
    clear(body);
    if (!r.shows.length) body.append(h('tr', null, h('td', { colspan: 8, class: 'muted' }, 'No shows yet.')));
    r.shows.forEach(s => body.append(h('tr', null,
      h('td', null, s.eventTitle), h('td', null, s.venueName + ', ' + s.city), h('td', null, when(s.startTime)),
      h('td', null, String(s.booked)), h('td', null, String(s.held)), h('td', null, String(s.available)),
      h('td', null, h('span', { class: 'meter', 'aria-hidden': 'true' }, h('i', { style: 'width:' + Math.min(100, s.occupancyPercent) + '%' })), ' ' + s.occupancyPercent + '%'),
      h('td', null, money(s.revenue)))));
  } catch (e) { sum.textContent = errorText(e); }
}

async function loadReports() {
  const box = $('rep-list');
  try {
    const list = await api('/admin/reports?status=OPEN', { auth: true });
    clear(box);
    if (!list.length) { box.textContent = 'No open reports.'; return; }
    list.forEach(r => {
      const btn = h('button', { class: 'btn btn-small btn-primary', type: 'button', onclick: async () => {
        btn.disabled = true;
        try { await api('/admin/reports/' + r.id + '/resolve', { method: 'POST', auth: true, body: {} }); loadReports(); }
        catch (e) { btn.disabled = false; showAlert(errorText(e)); }
      } }, 'Resolve');
      box.append(h('div', { class: 'report-row' },
        h('div', { class: 'grow' }, h('strong', null, r.targetType + ': ' + r.targetLabel), h('span', { class: 'slot-tag' }, r.reason),
          h('div', { class: 'muted small' }, 'By ' + r.reporter + ' · ' + when(r.createdAt) + (r.details ? ' · ' + r.details : ''))), btn));
    });
  } catch (e) { box.textContent = errorText(e); }
}

function init() {
  fillVenues(); fillEvents(); loadOccupancy(); loadReports();
  $('occ-refresh').addEventListener('click', loadOccupancy);
  $('rep-refresh').addEventListener('click', loadReports);
  $('venue-form').addEventListener('submit', e => { e.preventDefault(); submit(e.target, async () => {
    const v = await api('/admin/venues', { method: 'POST', auth: true, body: {
      name: $('v-name').value.trim(), city: $('v-city').value.trim(), address: $('v-address').value.trim(),
      latitude: $('v-lat').value ? Number($('v-lat').value) : null, longitude: $('v-lng').value ? Number($('v-lng').value) : null, rows: Number($('v-rows').value), seatsPerRow: Number($('v-per').value) } });
    remember(v); log('Venue #' + v.id + ': ' + v.name + ', ' + v.city + ' (' + v.seatCount + ' seats)');
    showAlert('Venue created.', 'success'); e.target.reset();
  }); });
  $('event-form').addEventListener('submit', e => { e.preventDefault(); submit(e.target, async () => {
    const dur = $('e-dur').value;
    const ev = await api('/admin/events', { method: 'POST', auth: true, body: {
      title: $('e-title').value.trim(), category: $('e-cat').value.trim(), language: $('e-lang').value.trim() || null,
      description: $('e-desc').value.trim() || null, durationMin: dur ? Number(dur) : null } });
    log('Event #' + ev.id + ': ' + ev.title); showAlert('Event created.', 'success'); e.target.reset(); fillEvents();
  }); });
  $('show-form').addEventListener('submit', e => { e.preventDefault(); submit(e.target, async () => {
    const venueId = Number($('s-venue-id').value || $('s-venue').value);
    if (!venueId) throw new Error('Choose a venue or type a venue ID.');
    const s = await api('/admin/shows', { method: 'POST', auth: true, body: {
      eventId: Number($('s-event').value), venueId, startTime: $('s-start').value + ':00', price: Number($('s-price').value) } });
    log('Show #' + s.id + ': ' + when(s.startTime) + ' at ' + s.venueName); showAlert('Show created. Seats were generated.', 'success');
  }); });
}

if (requireAdmin()) init();
