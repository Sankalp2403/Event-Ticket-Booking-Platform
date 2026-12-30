'use strict';
let items = [], tab = 'upcoming';

async function init() {
  const tabs = document.getElementById('tabs');
  [['upcoming', 'Active'], ['past', 'Past and cancelled']].forEach(([k, l]) =>
    tabs.append(h('button', { class: 'btn', type: 'button', role: 'tab', id: 'tab-' + k, 'aria-selected': String(k === tab), onclick: () => { tab = k; syncTabs(); render(); } }, l)));
  await load();
}
function syncTabs() { ['upcoming', 'past'].forEach(k => document.getElementById('tab-' + k).setAttribute('aria-selected', String(k === tab))); }

async function load() {
  const list = document.getElementById('list');
  setLoading(list);
  try {
    items = (await api('/bookings/me', { auth: true })).sort((a, b) => b.bookingId - a.bookingId);
    render();
  } catch (e) { clear(list); showAlert(errorText(e)); }
}

function isActive(b) { return (b.status === 'CONFIRMED' || b.status === 'PENDING') && new Date(b.showStartTime) > new Date(); }

function render() {
  const list = document.getElementById('list');
  clear(list);
  const rows = items.filter(b => tab === 'upcoming' ? isActive(b) : !isActive(b));
  if (!rows.length) {
    list.append(h('div', { class: 'empty' }, tab === 'upcoming' ? 'No active bookings. ' : 'Nothing here yet. ',
      h('a', { href: '/events' }, 'Find an event')));
    return;
  }
  rows.forEach(b => list.append(card(b)));
}

function card(b) {
  const actions = h('div', { class: 'actions' });
  if (b.status === 'PENDING') actions.append(h('button', { class: 'btn btn-stub', type: 'button', onclick: () => pay(b) }, 'Pay ' + money(b.totalAmount)));
  if (b.status === 'CONFIRMED' && new Date(b.showStartTime) > new Date())
    actions.append(h('button', { class: 'btn btn-danger btn-small', type: 'button', onclick: () => askCancel(b) }, 'Cancel booking'));
  return h('article', { class: 'b-card' },
    h('div', null, h('h3', null, b.eventTitle), h('div', { class: 'muted' }, when(b.showStartTime)),
      h('div', { style: 'margin-top:.4rem' }, h('span', { class: 'badge badge-' + b.status.toLowerCase() }, b.status),
        ' ', h('span', { class: 'muted' }, 'Booking #' + b.bookingId + ' · ' + money(b.totalAmount)))),
    actions);
}

function pay(b) {
  showAlert('');
  openPayment({ bookingId: b.bookingId, amount: b.totalAmount,
    onPaid: () => { showAlert('Booking #' + b.bookingId + ' confirmed.', 'success'); load(); },
    onExpired: e => { showAlert(e.status === 410 ? 'That hold expired and the seats were released.' : errorText(e), 'warn'); load(); } });
}

/* Cancel dialog shows the refund rule before the user commits. The server decides the real amount. */
function askCancel(b) {
  const root = document.getElementById('modal-root');
  const info = refundInfo(b.showStartTime);
  const close = () => clear(root);
  const go = h('button', { class: 'btn btn-danger btn-block', type: 'button', disabled: info.pct === 0, onclick: async () => {
    go.disabled = true; go.textContent = 'Cancelling…';
    try {
      const r = await api('/bookings/' + encodeURIComponent(b.bookingId) + '/cancel', { method: 'POST', auth: true });
      close();
      showAlert('Booking #' + r.bookingId + ' cancelled. Refund: ' + money(r.refundAmount) + ' (' + r.refundPercent + '%).', 'success');
    } catch (e) { close(); showAlert(errorText(e)); }
    load();
  } }, 'Cancel booking');
  root.append(h('div', { class: 'backdrop', onclick: ev => { if (ev.target.classList.contains('backdrop')) close(); } },
    h('div', { class: 'modal', role: 'dialog', 'aria-modal': 'true', 'aria-labelledby': 'c-title' },
      h('h2', { id: 'c-title' }, 'Cancel booking #' + b.bookingId + '?'),
      h('p', null, info.text + '.'),
      h('p', { class: 'muted' }, 'Policy: 24 hours or more before the show, full refund. 2 to 24 hours, half. Under 2 hours, no cancellation.'),
      go, h('button', { class: 'btn btn-ghost btn-block', type: 'button', style: 'margin-top:.5rem', onclick: close }, 'Keep booking'))));
  go.focus && !go.disabled && go.focus();
}

if (requireLogin()) init();
