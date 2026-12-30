'use strict';
if (Auth.loggedIn) location.replace(safeNext());  // already signed in
const tabs = { login: document.getElementById('tab-login'), register: document.getElementById('tab-register') };
const forms = { login: document.getElementById('login-form'), register: document.getElementById('register-form') };
function show(which) {
  Object.keys(tabs).forEach(k => { tabs[k].setAttribute('aria-selected', String(k === which)); forms[k].hidden = k !== which; });
  showAlert('');
}
tabs.login.onclick = () => show('login');
tabs.register.onclick = () => show('register');
if (location.hash === '#register') show('register');

/* New accounts, and accounts whose profile is still incomplete, fill in the profile page first. */
function profileUrl() { return '/profile?welcome=1&next=' + encodeURIComponent(safeNext()); }

async function submit(form, path, body, isNew) {
  const btn = form.querySelector('button[type=submit]');
  btn.disabled = true;
  try {
    Auth.save(await api(path, { method: 'POST', body }));
    if (isNew) { location.href = profileUrl(); return; }
    let complete = true;
    try { complete = (await api('/profile')).profileComplete; } catch (e) { /* if this fails, just carry on */ }
    location.href = complete ? safeNext() : profileUrl();
  } catch (e) { showAlert(e.status === 401 ? 'Wrong email or password.' : errorText(e)); btn.disabled = false; }
}
forms.login.addEventListener('submit', e => { e.preventDefault();
  submit(forms.login, '/auth/login', { email: val('login-email').trim(), password: val('login-password') }); });
forms.register.addEventListener('submit', e => { e.preventDefault();
  submit(forms.register, '/auth/register', { name: val('reg-name').trim(), email: val('reg-email').trim(), password: val('reg-password') }, true); });
function val(id) { return document.getElementById(id).value; }
