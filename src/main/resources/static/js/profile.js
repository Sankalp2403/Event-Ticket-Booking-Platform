'use strict';
/* Profile page: personal details used for squads and recommendations. ?welcome=1 is the first-time flow
   after sign-up / login (shows a "Skip for now" link and continues to ?next= after saving). */
const welcome = new URLSearchParams(location.search).get('welcome') === '1';
const FALLBACK_INTERESTS = ['CONCERT', 'COMEDY', 'THEATRE', 'SPORTS', 'DANCE', 'FESTIVAL', 'WORKSHOP', 'CONFERENCE', 'FILM', 'EXPO', 'CULTURAL', 'GALA'];
const f = {
  name: document.getElementById('p-name'), age: document.getElementById('p-age'), phone: document.getElementById('p-phone'),
  city: document.getElementById('p-city'), bio: document.getElementById('p-bio'),
  ecName: document.getElementById('p-ec-name'), ecPhone: document.getElementById('p-ec-phone'),
};
const chipBox = document.getElementById('interests');
const selected = new Set();

function drawChips(options) {
  clear(chipBox);
  options.forEach(c => chipBox.append(h('button', {
    type: 'button', class: 'chip', 'aria-pressed': String(selected.has(c)),
    onclick: e => { selected.has(c) ? selected.delete(c) : selected.add(c); e.currentTarget.setAttribute('aria-pressed', String(selected.has(c))); },
  }, c)));
}

async function init() {
  if (!requireLogin()) return;
  document.getElementById('skip').hidden = !welcome;
  document.getElementById('skip').href = safeNext();
  if (welcome) document.getElementById('intro').textContent = 'One last step: tell us a bit about yourself so squads and events can match you. Your phone number, age and emergency contact stay private.';
  let options = FALLBACK_INTERESTS;
  try {
    const cats = [...new Set((await api('/public/events?page=0&size=100', { auth: false })).items.map(e => e.category).filter(Boolean))];
    options = [...new Set([...cats, ...FALLBACK_INTERESTS])].sort();
  } catch (e) { /* keep the fallback list */ }
  try {
    const p = await api('/profile', { auth: true });
    f.name.value = p.name || ''; f.age.value = p.age || ''; f.phone.value = p.phone || ''; f.city.value = p.city || '';
    f.bio.value = p.bio || ''; f.ecName.value = p.emergencyContactName || ''; f.ecPhone.value = p.emergencyContactPhone || '';
    (p.interests || []).forEach(i => { selected.add(i); if (!options.includes(i)) options.push(i); });
  } catch (e) { showAlert(errorText(e)); }
  drawChips(options);
  countBio();
}

function countBio() { document.getElementById('bio-count').textContent = f.bio.value.length; }
f.bio.addEventListener('input', countBio);

document.getElementById('profile-form').addEventListener('submit', async ev => {
  ev.preventDefault();
  showAlert('');
  const btn = document.getElementById('save');
  if (!selected.size) { showAlert('Pick at least one interest so we can recommend events.'); return; }
  btn.disabled = true;
  try {
    await api('/profile', { method: 'PUT', auth: true, body: {
      name: f.name.value.trim(), phone: f.phone.value.trim(), age: f.age.value ? Number(f.age.value) : null,
      city: f.city.value.trim(), bio: f.bio.value.trim(), interests: [...selected],
      emergencyContactName: f.ecName.value.trim() || null, emergencyContactPhone: f.ecPhone.value.trim() || null,
    } });
    if (welcome) { location.href = safeNext(); return; }
    showAlert('Profile saved.', 'success');
  } catch (e) { showAlert(errorText(e)); }
  btn.disabled = false;
});
init();
