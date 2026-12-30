'use strict';
/* The server renders title, description, canonical tag, social tags and structured data (SiteController).
   This script adds the list of shows. */
const eventId = pathId('events', 'id');
(async function () {
  const shows = document.getElementById('shows');
  if (!eventId) { showAlert('No event selected.'); return; }
  setLoading(shows);
  try {
    const [e, list] = await Promise.all([api('/public/events/' + eventId), api('/public/events/' + eventId + '/shows')]);
    const want = eventUrl(e);
    if (location.pathname !== want) history.replaceState(null, '', want + location.search);
    clear(shows);
    const upcoming = list.filter(s => s.status !== 'CANCELLED').sort((a, b) => new Date(a.startTime) - new Date(b.startTime));
    if (!upcoming.length) { shows.append(h('div', { class: 'empty' }, 'No shows scheduled yet.')); return; }
    upcoming.forEach(s => {
      const started = new Date(s.startTime) <= new Date();
      shows.append(h('div', { class: 'show-row' },
        h('div', null, h('strong', null, when(s.startTime), ' ', s.slot ? h('span', { class: 'slot-tag' }, SLOT_LABELS[s.slot] || s.slot) : null), h('div', { class: 'muted' }, s.venueName + ', ' + s.city)),
        started ? h('span', { class: 'badge badge-expired' }, 'Started')
          : h('a', { class: 'btn btn-primary', href: '/book/' + s.id + '?event=' + eventId }, 'Select seats')));
    });
  } catch (err) { clear(shows); showAlert(err.status === 404 ? 'This event does not exist.' : errorText(err)); }
})();
