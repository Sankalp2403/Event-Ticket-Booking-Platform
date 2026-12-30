'use strict';
/* Home: static seat illustration, category links and the first events. */
(function demo() {
  const root = document.getElementById('demo');
  const taken = new Set(['A3', 'A4', 'B6', 'C2', 'C7']);
  const chosen = new Set(['B3', 'B4']);
  ['A', 'B', 'C', 'D'].forEach(r => {
    const row = h('div', { class: 'mini-row' });
    for (let i = 1; i <= 8; i++) {
      const id = r + i;
      row.append(h('span', { class: 'seat ' + (taken.has(id) ? 'seat-booked' : chosen.has(id) ? 'seat-selected' : '') }, chosen.has(id) ? id : ''));
    }
    root.append(row);
  });
})();

(async function load() {
  const list = document.getElementById('list');
  const cats = document.getElementById('cats');
  setLoading(list);
  try {
    const page = await api('/public/events?page=0&size=100');
    clear(list);
    if (!page.items.length) { list.append(h('div', { class: 'empty' }, 'No events yet. Check back soon.')); cats.hidden = true; return; }
    page.items.slice(0, 6).forEach(e => list.append(eventCard(e)));
    [...new Set(page.items.map(e => e.category).filter(Boolean))].sort().forEach(c =>
      cats.append(h('a', { class: 'chip', href: '/events?category=' + encodeURIComponent(c) }, c)));
  } catch (e) { clear(list); showAlert(errorText(e)); }
})();
