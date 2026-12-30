'use strict';
/* Event map: Leaflet + OpenStreetMap tiles. The server returns the events inside the radius (/public/map/events);
   community events come back with a blurred position, so their pins mark an area, not an exact spot. */
const DEFAULT_CENTER = { lat: 18.5204, lng: 73.8567 };   // Pune, used until the visitor shares a location or taps the map
const els = { radius: document.getElementById('radius'), out: document.getElementById('radius-out'), cat: document.getElementById('m-cat'),
  community: document.getElementById('m-community'), locate: document.getElementById('locate'), list: document.getElementById('map-list'),
  count: document.getElementById('map-count'), note: document.getElementById('center-note') };

function saved(key) { try { return JSON.parse(localStorage.getItem(key)); } catch (e) { return null; } }
let center = (() => { const c = saved('mapCenter'); return c && isFinite(c.lat) && isFinite(c.lng) ? c : DEFAULT_CENTER; })();
let radius = Number(localStorage.getItem('mapRadius')) || 10;
els.radius.value = String(radius);
let pins = [], markers = new Map();

const map = L.map('map').setView([center.lat, center.lng], 12);
L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', { maxZoom: 19, attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors' }).addTo(map);
const layer = L.layerGroup().addTo(map);
const css = name => getComputedStyle(document.documentElement).getPropertyValue(name).trim() || '#888';
const circle = L.circle([center.lat, center.lng], { radius: radius * 1000, weight: 2, fillOpacity: 0.08 }).addTo(map);
const here = L.circleMarker([center.lat, center.lng], { radius: 7, weight: 3, fillOpacity: 1 }).addTo(map).bindTooltip('Search centre');

function paintStatic() {
  circle.setStyle({ color: css('--accent-ink'), fillColor: css('--accent') });
  here.setStyle({ color: css('--ink'), fillColor: css('--accent2') });
}

function setCenter(lat, lng, fit) {
  center = { lat, lng };
  localStorage.setItem('mapCenter', JSON.stringify(center));
  circle.setLatLng([lat, lng]); here.setLatLng([lat, lng]);
  if (fit) map.fitBounds(circle.getBounds(), { padding: [20, 20] });
  load();
}

async function load() {
  const qs = new URLSearchParams({ lat: center.lat, lng: center.lng, radiusKm: radius });
  if (els.cat.value) qs.set('category', els.cat.value);
  if (!els.community.checked) qs.set('community', 'false');
  try {
    showAlert('');
    pins = await api('/public/map/events?' + qs, { auth: false });
    fillCategories();
    draw();
    loadRecommendations(document.getElementById('recs'), center);
  } catch (e) { showAlert(errorText(e)); }
}

function fillCategories() {
  const known = new Set([...els.cat.options].map(o => o.value));
  pins.map(p => p.category).filter(Boolean).forEach(c => { if (!known.has(c)) { els.cat.append(h('option', { value: c }, c)); known.add(c); } });
}

function popup(p) {
  return h('div', { class: 'map-pop' },
    h('span', { class: 'ticket-cat' }, p.category || (p.kind === 'COMMUNITY' ? 'Community' : 'Event')),
    h('strong', null, p.title),
    h('div', { class: 'muted small' }, when(p.startTime)),
    h('div', { class: 'muted small' }, [p.venueName, p.city].filter(Boolean).join(', ') + ' · ' + p.distanceKm + ' km'),
    p.approximate ? h('div', { class: 'muted small' }, 'Approximate area. The exact spot is shared after you RSVP.') : null,
    h('a', { href: p.kind === 'COMMUNITY' ? '/community' : eventUrl({ id: p.id, title: p.title }) }, p.kind === 'COMMUNITY' ? 'Open in Community' : 'View event'));
}

function draw() {
  layer.clearLayers(); markers = new Map(); clear(els.list);
  const ticketed = css('--accent'), community = css('--accent2'), edge = css('--ink');
  pins.forEach((p, i) => {
    const m = L.circleMarker([p.lat, p.lng], { radius: p.approximate ? 12 : 9, weight: 2, color: edge, dashArray: p.approximate ? '3 3' : null,
      fillColor: p.kind === 'COMMUNITY' ? community : ticketed, fillOpacity: p.approximate ? 0.6 : 0.95 }).addTo(layer);
    m.bindPopup(popup(p));
    markers.set(i, m);
    els.list.append(h('li', null, h('button', { type: 'button', class: 'map-item', onclick: () => { map.flyTo([p.lat, p.lng], Math.max(map.getZoom(), 14)); m.openPopup(); } },
      h('span', { class: 'dot ' + (p.kind === 'COMMUNITY' ? 'dot-community' : 'dot-ticketed') }),
      h('span', { class: 'grow' }, h('strong', null, p.title), h('span', { class: 'muted small' }, when(p.startTime) + (p.venueName ? ' · ' + p.venueName : ''))),
      h('span', { class: 'muted small' }, p.distanceKm + ' km'))));
  });
  els.count.textContent = pins.length ? pins.length + (pins.length === 1 ? ' event' : ' events') + ' within ' + radius + ' km' : 'No events within ' + radius + ' km';
  if (!pins.length) els.list.append(h('li', { class: 'empty' }, 'Nothing here yet. Try a bigger radius or move the centre.'));
}

els.radius.addEventListener('input', () => { radius = Number(els.radius.value); els.out.textContent = radius + ' km'; circle.setRadius(radius * 1000); });
els.radius.addEventListener('change', () => { localStorage.setItem('mapRadius', String(radius)); map.fitBounds(circle.getBounds(), { padding: [20, 20] }); load(); });
els.cat.addEventListener('change', load);
els.community.addEventListener('change', load);
map.on('click', e => { els.note.textContent = 'Centre moved. Drag the slider to change the radius.'; setCenter(e.latlng.lat, e.latlng.lng, false); });
els.locate.addEventListener('click', () => {
  if (!navigator.geolocation) { showAlert('Your browser cannot share a location. Tap the map to set a centre instead.'); return; }
  els.locate.disabled = true;
  navigator.geolocation.getCurrentPosition(pos => { els.locate.disabled = false; els.note.textContent = 'Using your current location.'; setCenter(pos.coords.latitude, pos.coords.longitude, true); },
    () => { els.locate.disabled = false; showAlert('Could not get your location. Allow location access, or tap the map to set a centre.'); },
    { enableHighAccuracy: false, timeout: 10000, maximumAge: 300000 });
});
new MutationObserver(() => { paintStatic(); draw(); }).observe(document.documentElement, { attributes: true, attributeFilter: ['data-theme'] });

els.out.textContent = radius + ' km';
document.getElementById('recs').dataset.guest = 'show';
paintStatic();
map.fitBounds(circle.getBounds(), { padding: [20, 20] });
load();
