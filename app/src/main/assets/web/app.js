'use strict';
/* Saayu's Collection, laptop view. Plain JS, no build step. Pages register themselves with page(). */

const ICONS = {
  home: '<path d="M4 11l8-7 8 7v9H4z"/>',
  sarees: '<rect x="4" y="4" width="7" height="7" rx="1"/><rect x="13" y="4" width="7" height="7" rx="1"/><rect x="4" y="13" width="7" height="7" rx="1"/><rect x="13" y="13" width="7" height="7" rx="1"/>',
  orders: '<path d="M4 8l8-4 8 4v9l-8 4-8-4zM4 8l8 4 8-4M12 12v9"/>',
  customers: '<circle cx="9" cy="8" r="3.5"/><path d="M2.5 20a6.5 6.5 0 0 1 13 0M16 4.5a3.5 3.5 0 0 1 0 7M18 14a6.5 6.5 0 0 1 3.5 6"/>',
  wholesalers: '<path d="M4 9l1.5-5h13L20 9M4 9v11h16V9M10 20v-6h4v6"/>',
  settings: '<circle cx="12" cy="12" r="3"/><path d="M12 2v3M12 19v3M2 12h3M19 12h3M5 5l2 2M17 17l2 2M5 19l2-2M17 7l2-2"/>',
};
const icon = (name, size = 20) => `<svg width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${ICONS[name]}</svg>`;
const NAV = [['home', 'Home'], ['sarees', 'Sarees'], ['orders', 'Orders'], ['customers', 'Customers'], ['wholesalers', 'Wholesalers'], ['settings', 'Settings']];

/** Escapes text for use inside HTML. Every value from the phone goes through this. */
const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const rupees = n => '\u20B9' + Number(n).toLocaleString('en-IN');

/** Talks to the phone. Changes carry our own header, which other websites cannot add. */
async function api(path, opts = {}) {
  const init = { method: opts.method || 'GET', headers: {} };
  if (init.method !== 'GET') init.headers['X-Saayu-Web'] = '1';
  if (opts.json !== undefined) { init.headers['Content-Type'] = 'application/json'; init.body = JSON.stringify(opts.json); }
  if (opts.body !== undefined) init.body = opts.body;
  const res = await fetch(path, init);
  const text = await res.text();
  let data = null;
  try { data = text ? JSON.parse(text) : null; } catch (e) { data = null; }
  if (!res.ok) { const err = new Error((data && data.error) || text || ('Error ' + res.status)); err.status = res.status; throw err; }
  return data;
}

let toastTimer = 0;
function toast(message, isError = false) {
  const t = document.getElementById('toast');
  t.textContent = message; t.className = 'show' + (isError ? ' err' : '');
  clearTimeout(toastTimer); toastTimer = setTimeout(() => { t.className = ''; }, 3500);
}

const pages = {};
let current = null;
/** A page is { title, crumb, actions(), render(el), refresh() }. refresh runs when the phone's data changed. */
function page(name, def) { pages[name] = def; }

function drawNav(active) {
  document.getElementById('nav').innerHTML = NAV.map(([k, label]) =>
    `<a class="si${k === active ? ' on' : ''}" href="#/${k}">${icon(k)}${label}</a>`).join('');
}

async function route() {
  const name = (location.hash.replace(/^#\//, '').split('/')[0]) || 'home';
  const def = pages[name] || pages.home;
  const key = pages[name] ? name : 'home';
  drawNav(key);
  current = def;
  const top = document.getElementById('top');
  const content = document.getElementById('content');
  top.innerHTML = `<div class="titles"><div class="crumb">${esc(def.crumb || '')}</div><h1>${esc(def.title)}</h1></div>${def.actions ? def.actions() : ''}`;
  content.scrollTop = 0;
  await def.render(content);
}

/** Checks the phone every 2 seconds: shows if it is reachable, and tells the open page when data changed. */
let lastRev = null, failures = 0;
async function watch() {
  const conn = document.getElementById('conn'), text = document.getElementById('connText');
  try {
    const v = await api('/api/version');
    failures = 0;
    conn.className = 'conn ok';
    text.innerHTML = 'Phone connected<br><span class="sub">Changes appear on the phone right away.</span>';
    if (lastRev !== null && v.rev !== lastRev && current && current.refresh) { try { await current.refresh(); } catch (e) { /* the next check retries */ } }
    lastRev = v.rev;
  } catch (e) {
    failures++;
    if (failures >= 2) {
      conn.className = 'conn bad';
      text.innerHTML = 'Phone not reachable<br><span class="sub">Check the phone is on this Wi-Fi and Laptop view is on. Trying again.</span>';
    }
  }
  setTimeout(watch, 2000);
}

/* Pages. Home is a placeholder until its slice is built; the others say what comes next. */
page('home', {
  title: 'Home', crumb: '',
  async render(el) {
    el.innerHTML = '<div class="card"><h2 class="h3">Connected</h2><p class="mut" style="margin:0;line-height:1.6">The laptop view is working. The pages for sarees, orders, customers and wholesalers are built one by one and appear here as they are finished.</p></div>';
  },
});
for (const [k, label] of NAV.slice(1)) {
  page(k, {
    title: label, crumb: '',
    async render(el) { el.innerHTML = `<div class="card"><h2 class="h3">${esc(label)}</h2><p class="mut" style="margin:0">Coming in a later step.</p></div>`; },
  });
}

window.addEventListener('hashchange', route);
route();
watch();
