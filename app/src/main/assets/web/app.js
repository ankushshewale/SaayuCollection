'use strict';
/* Saayu's Collection, laptop view. Plain JS, no build step. Pages register themselves with page(). */

const ICONS = {
  home: '<path d="M4 11l8-7 8 7v9H4z"/>',
  sarees: '<rect x="4" y="4" width="7" height="7" rx="1"/><rect x="13" y="4" width="7" height="7" rx="1"/><rect x="4" y="13" width="7" height="7" rx="1"/><rect x="13" y="13" width="7" height="7" rx="1"/>',
  inbox: '<path d="M4 13l3-8h10l3 8v6H4zM4 13h5l1.5 2.5h3L15 13h5"/>',
  orders: '<path d="M4 8l8-4 8 4v9l-8 4-8-4zM4 8l8 4 8-4M12 12v9"/>',
  cart: '<path d="M3 4h2.5l2 11h10l2-8H6.5"/><circle cx="9" cy="19.5" r="1.3"/><circle cx="17" cy="19.5" r="1.3"/>',
  customers: '<circle cx="9" cy="8" r="3.5"/><path d="M2.5 20a6.5 6.5 0 0 1 13 0M16 4.5a3.5 3.5 0 0 1 0 7M18 14a6.5 6.5 0 0 1 3.5 6"/>',
  wholesalers: '<path d="M4 9l1.5-5h13L20 9M4 9v11h16V9M10 20v-6h4v6"/>',
  settings: '<circle cx="12" cy="12" r="3"/><path d="M12 2v3M12 19v3M2 12h3M19 12h3M5 5l2 2M17 17l2 2M5 19l2-2M17 7l2-2"/>',
};
const icon = (name, size = 20) => `<svg width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${ICONS[name]}</svg>`;
const NAV = [['home', 'Home'], ['sarees', 'Catalogue'], ['inbox', 'Saree Inbox'], ['orders', 'Orders'], ['cart', 'Cart'], ['customers', 'Customers'], ['wholesalers', 'Wholesalers'], ['settings', 'Settings']];

/** Escapes text for use inside HTML. Every value from the phone goes through this. */
const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const rupees = n => '\u20B9' + Number(n).toLocaleString('en-IN');

/** Talks to the phone. Changes carry our own header, which other websites cannot add. */
async function api(path, opts = {}) {
  const init = { method: opts.method || 'GET', headers: {} };
  if (init.method !== 'GET') init.headers['X-Saayu-Web'] = '1';
  if (opts.json !== undefined) { init.headers['Content-Type'] = 'application/json'; init.body = JSON.stringify(opts.json); }
  if (opts.body !== undefined) init.body = opts.body;
  let res;
  try { res = await fetch(path, init); }
  catch (e) { const err = new Error('Cannot reach the phone. Check it is on the same Wi-Fi and Laptop view is on, then try again.'); err.status = 0; throw err; }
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

let cartCount = 0, activeNav = 'home';
function drawNav(active) {
  activeNav = active;
  document.getElementById('nav').innerHTML = NAV.map(([k, label]) =>
    `<a class="si${k === active ? ' on' : ''}" href="#/${k}">${icon(k)}${label}${k === 'cart' && cartCount ? `<span class="badge">${cartCount}</span>` : ''}</a>`).join('');
}
/** The little number beside Cart: how many sarees are waiting. The cart is shared with the phone. */
async function refreshCartBadge() {
  try { const c = await api('/api/cart'); if (c.count !== cartCount) { cartCount = c.count; drawNav(activeNav); } } catch (e) { /* the connection note shows the problem */ }
}

/** Sets the sticky top bar: a small breadcrumb, the title and any buttons (html). */
function setTop({ crumb = '', title = '', actions = '' }) {
  document.getElementById('top').innerHTML = `<div class="titles"><div class="crumb">${crumb}</div><h1>${esc(title)}</h1></div>${actions}`;
}

let lastHash = location.hash;
let leaveGuard = null; // a page sets this to a function that returns true when it is fine to leave
async function route() {
  const parts = location.hash.replace(/^#\//, '').split('/').filter(Boolean);
  const name = parts[0] || 'home';
  const def = pages[name] || pages.home;
  const key = pages[name] ? name : 'home';
  if (leaveGuard && !leaveGuard()) { history.replaceState(null, '', lastHash); return; }
  lastHash = location.hash;
  leaveGuard = null; window.onbeforeunload = null;
  drawNav(key);
  current = def;
  const content = document.getElementById('content');
  setTop({ crumb: esc(def.crumb || ''), title: def.title });
  content.scrollTop = 0;
  content.innerHTML = '';
  try { await def.render(content, parts.slice(1)); }
  catch (e) { content.innerHTML = `<div class="card"><h2 class="h3">Something went wrong</h2><p class="mut" style="margin:0">${esc(e.message)}</p></div>`; }
}

/* ---- small helpers the pages share ---- */
const store = {
  get wholesaler() { return Number(localStorage.getItem('saayu.wholesaler') || 0); },
  set wholesaler(v) { localStorage.setItem('saayu.wholesaler', String(v)); },
};
let wholesalerCache = null;
async function wholesalers(force = false) {
  if (!wholesalerCache || force) wholesalerCache = (await api('/api/wholesalers')).wholesalers;
  return wholesalerCache;
}

/** Copies text. Browsers only allow the modern way on https or localhost, so fall back to the old way on the home network. */
async function copyText(text) {
  try {
    if (navigator.clipboard && window.isSecureContext) { await navigator.clipboard.writeText(text); return true; }
  } catch (e) { /* use the fallback */ }
  const t = document.createElement('textarea');
  t.value = text; t.style.position = 'fixed'; t.style.opacity = '0';
  document.body.appendChild(t); t.select();
  let ok = false;
  try { ok = document.execCommand('copy'); } catch (e) { ok = false; }
  t.remove();
  return ok;
}

/** A dialog. Returns { el, close }. Esc and a click outside close it. */
function modal(html, { width = 460, onClose } = {}) {
  const back = document.createElement('div');
  back.className = 'back';
  back.innerHTML = `<div class="dlg" role="dialog" aria-modal="true" style="width:${width}px">${html}</div>`;
  const close = () => { back.remove(); document.removeEventListener('keydown', key); if (onClose) onClose(); };
  const key = e => { if (e.key === 'Escape') close(); };
  back.addEventListener('mousedown', e => { if (e.target === back) close(); });
  document.addEventListener('keydown', key);
  document.body.appendChild(back);
  return { el: back.firstElementChild, close };
}

/** Asks a yes/no question. Resolves true on the confirm button. */
function confirmBox(title, message, okLabel = 'OK', danger = false) {
  return new Promise(resolve => {
    let done = false;
    const m = modal(`<h2 class="h3" style="margin-bottom:8px">${esc(title)}</h2><p class="mut" style="margin:0 0 20px;line-height:1.5">${esc(message)}</p>
      <div class="row-end"><button class="btnq" data-no>Cancel</button><button class="btn" data-yes style="${danger ? 'background:#B3261E' : ''}">${esc(okLabel)}</button></div>`, { onClose: () => { if (!done) resolve(false); } });
    m.el.querySelector('[data-no]').onclick = () => m.close();
    m.el.querySelector('[data-yes]').onclick = () => { done = true; m.close(); resolve(true); };
    m.el.querySelector('[data-yes]').focus();
  });
}

const STATUS = { AVAILABLE: ['Available', '#E4F2EA', '#1E6B45'], SOLD_OUT: ['Sold out', '#EFE9EC', '#6F5F67'], NOT_POSTED: ['Not posted yet', '#FDF0D2', '#6B4A00'] };
const statusPill = s => { const [l, bg, fg] = STATUS[s] || STATUS.NOT_POSTED; return `<span class="pill-s" style="background:${bg};color:${fg}">${l}</span>`; };
const photoUrl = (p, w) => `/photo?p=${encodeURIComponent(p)}${w ? '&w=' + w : ''}`;
/** Placeholder block for a saree without a photo. */
const noPhoto = (cls = '') => `<div class="nophoto ${cls}">No photo</div>`;


/** Checks the phone every 2 seconds: shows if it is reachable, and tells the open page when data changed. */
let lastBoot = null;
let lastRev = null, failures = 0;
async function watch() {
  const conn = document.getElementById('conn'), text = document.getElementById('connText');
  try {
    const v = await api('/api/version');
    failures = 0;
    conn.className = 'conn ok';
    text.innerHTML = 'Phone connected<br><span class="sub">Changes appear on the phone right away.</span>';
    const changed = lastRev !== null && (v.rev !== lastRev || v.boot !== lastBoot);
    if (changed) refreshCartBadge();
    if (changed && current && current.refresh) { try { await current.refresh(); } catch (e) { /* the next check retries */ } }
    lastRev = v.rev; lastBoot = v.boot;
  } catch (e) {
    failures++;
    if (failures >= 2) {
      conn.className = 'conn bad';
      text.innerHTML = 'Phone not reachable<br><span class="sub">Check the phone is on this Wi-Fi and Laptop view is on (it switches itself off after 4 hours unused). If the phone\'s address changed, open the new one from the app. Trying again.</span>';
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
document.addEventListener('DOMContentLoaded', () => { route(); watch(); refreshCartBadge(); });
