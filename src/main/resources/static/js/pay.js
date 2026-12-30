'use strict';
/* Mock checkout modal shared by the seating page and My bookings.
   openPayment({ bookingId, amount, onPaid, onExpired }) */
function openPayment({ bookingId, amount, onPaid, onExpired }) {
  const root = document.getElementById('modal-root');
  const opener = document.activeElement;
  let busy = false;
  const close = () => { clear(root); document.removeEventListener('keydown', onKey); if (opener && opener.focus) opener.focus(); };
  const onKey = e => { if (e.key === 'Escape' && !busy) close(); };
  document.addEventListener('keydown', onKey);

  const err = h('div', { id: 'pay-alert' });
  const methods = [['UPI', 'UPI'], ['CREDIT_CARD', 'Credit or debit card'], ['NET_BANKING', 'Net banking']];
  const payBtn = h('button', { class: 'btn btn-stub btn-block', type: 'submit' }, 'Pay ' + money(amount));
  const form = h('form', null,
    h('h2', { id: 'pay-title' }, 'Checkout'),
    h('p', { class: 'muted' }, 'Booking #' + bookingId + '. This is a demo payment. No money moves.'),
    h('div', { class: 'pay-opts', role: 'radiogroup', 'aria-label': 'Payment method' },
      methods.map(([v, l], i) => h('label', null, h('input', { type: 'radio', name: 'pm', value: v, checked: i === 0 }), l))),
    err, payBtn,
    h('button', { class: 'btn btn-ghost btn-block', type: 'button', style: 'margin-top:.5rem', onclick: () => { if (!busy) close(); } }, 'Back to seats'));

  form.addEventListener('submit', async ev => {
    ev.preventDefault();
    if (busy) return;
    busy = true; payBtn.disabled = true; payBtn.textContent = 'Processing…';
    clear(err);
    try {
      const res = await api('/bookings/' + encodeURIComponent(bookingId) + '/confirm', {
        method: 'POST', auth: true,
        body: { amount: Number(amount), paymentMethod: form.pm.value, transactionId: 'MOCK-' + Date.now() },
      });
      close();
      onPaid && onPaid(res);
    } catch (e) {
      busy = false; payBtn.disabled = false; payBtn.textContent = 'Pay ' + money(amount);
      if (e.status === 410 || e.status === 409) { close(); onExpired && onExpired(e); }
      else err.append(h('div', { class: 'alert alert-error', role: 'alert' }, errorText(e)));
    }
  });

  clear(root);
  root.append(h('div', { class: 'backdrop', onclick: ev => { if (ev.target.classList.contains('backdrop') && !busy) close(); } },
    h('div', { class: 'modal', role: 'dialog', 'aria-modal': 'true', 'aria-labelledby': 'pay-title' }, form)));
  const first = form.querySelector('input'); if (first) first.focus();
}
