'use strict';
/* Explore: the server filters by q, which matches the event title or the venue name / city. Category, language,
   time slot, sort and paging run in the browser because /public/events only accepts q, page and size. */
const PAGE = 9;
let all = [];          // events matching q
let page = 0;
const startCategory = new URLSearchParams(location.search).get('category') || '';

const els = { q: document.getElementById('q'), cat: document.getElementById('cat'), lang: document.getElementById('lang'),
  slot: document.getElementById('slot'), sort: document.getElementById('sort'),
  list: document.getElementById('list'), pager: document.getElementById('pager'), count: document.getElementById('count') };

async function fetchEvents() {
  setLoading(els.list);
  showAlert('');
  try {
    const qs = new URLSearchParams({ page: '0', size: '100' });
    if (els.q.value.trim()) qs.set('q', els.q.value.trim());
    all = (await api('/public/events?' + qs)).items;
    buildFilters();
    page = 0;
    render();
  } catch (e) { clear(els.list); showAlert(errorText(e)); }
}

/* Refill a dropdown from the values in the results, keeping the current choice when it is still available. */
function fillSelect(sel, values, firstLabel, wanted) {
  const cur = wanted !== undefined ? wanted : sel.value;
  clear(sel);
  sel.append(h('option', { value: '' }, firstLabel));
  values.forEach(v => sel.append(h('option', { value: v, selected: v === cur }, v)));
  if (!values.includes(cur)) sel.value = '';
}

let firstLoad = true;
function buildFilters() {
  const cats = [...new Set(all.map(e => e.category).filter(Boolean))].sort();
  const langs = [...new Set(all.map(e => e.language).filter(Boolean))].sort();
  fillSelect(els.cat, cats, 'All', firstLoad ? startCategory : undefined);
  fillSelect(els.lang, langs, 'Any');
  firstLoad = false;
}

function filtered() {
  const cat = els.cat.value, lang = els.lang.value, slot = els.slot.value;
  let r = all.filter(e => (!cat || e.category === cat) && (!lang || e.language === lang)
    && (!slot || (e.slots || []).includes(slot)));
  const s = els.sort.value;
  const when = e => e.nextShow ? new Date(e.nextShow).getTime() : 8.64e15;
  r = r.slice().sort((a, b) => s === 'short' ? (a.durationMin || 1e9) - (b.durationMin || 1e9)
    : s === 'long' ? (b.durationMin || 0) - (a.durationMin || 0)
    : s === 'soon' ? when(a) - when(b)
    : a.title.localeCompare(b.title));
  return r;
}

function render() {
  const r = filtered();
  const pages = Math.max(1, Math.ceil(r.length / PAGE));
  page = Math.min(page, pages - 1);
  els.count.textContent = r.length + (r.length === 1 ? ' event' : ' events');
  clear(els.list);
  if (!r.length) els.list.append(h('div', { class: 'empty' }, 'No events match. Try a shorter search or clear the filters.'));
  r.slice(page * PAGE, page * PAGE + PAGE).forEach(e => els.list.append(eventCard(e)));
  clear(els.pager);
  if (pages > 1) {
    els.pager.append(h('button', { class: 'btn btn-small', disabled: page === 0, type: 'button', onclick: () => go(page - 1) }, 'Previous'));
    for (let i = 0; i < pages; i++) els.pager.append(h('button', { class: 'btn btn-small', type: 'button', 'aria-current': i === page ? 'page' : false, onclick: () => go(i) }, String(i + 1)));
    els.pager.append(h('button', { class: 'btn btn-small', disabled: page === pages - 1, type: 'button', onclick: () => go(page + 1) }, 'Next'));
  }
}
function go(p) { page = p; render(); window.scrollTo({ top: 0, behavior: 'smooth' }); }

els.q.value = new URLSearchParams(location.search).get('q') || '';
els.q.addEventListener('input', debounce(fetchEvents, 350));
[els.cat, els.lang, els.slot].forEach(el => el.addEventListener('change', () => { page = 0; render(); }));
els.sort.addEventListener('change', render);
document.getElementById('filters').addEventListener('submit', e => { e.preventDefault(); fetchEvents(); });
document.getElementById('filters').addEventListener('reset', () => { setTimeout(() => { firstLoad = false; fetchEvents(); }, 0); });
fetchEvents();
loadRecommendations(document.getElementById('recs'));
