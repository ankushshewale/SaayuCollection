'use strict';
/* Saayu's Collection, laptop view. Plain JS, no build step. Pages register themselves with page(). */

const ICONS = {
  home: '<path d="M4 11l8-7 8 7v9H4z"/>',
  sarees: '<rect x="4" y="4" width="7" height="7" rx="1"/><rect x="13" y="4" width="7" height="7" rx="1"/><rect x="4" y="13" width="7" height="7" rx="1"/><rect x="13" y="13" width="7" height="7" rx="1"/>',
  inbox: '<path d="M4 13l3-8h10l3 8v6H4zM4 13h5l1.5 2.5h3L15 13h5"/>',
  parcels: '<path d="M2 7h11v9H2zM13 10h4l3 3v3h-7M6.5 16.5a1.8 1.8 0 1 0 .1 0M16.5 16.5a1.8 1.8 0 1 0 .1 0"/>',
  orders: '<path d="M4 8l8-4 8 4v9l-8 4-8-4zM4 8l8 4 8-4M12 12v9"/>',
  cart: '<path d="M3 4h2.5l2 11h10l2-8H6.5"/><circle cx="9" cy="19.5" r="1.3"/><circle cx="17" cy="19.5" r="1.3"/>',
  customers: '<circle cx="9" cy="8" r="3.5"/><path d="M2.5 20a6.5 6.5 0 0 1 13 0M16 4.5a3.5 3.5 0 0 1 0 7M18 14a6.5 6.5 0 0 1 3.5 6"/>',
  wholesalers: '<path d="M4 9l1.5-5h13L20 9M4 9v11h16V9M10 20v-6h4v6"/>',
  settings: '<circle cx="12" cy="12" r="3"/><path d="M12 2v3M12 19v3M2 12h3M19 12h3M5 5l2 2M17 17l2 2M5 19l2-2M17 7l2-2"/>',
};
const icon = (name, size = 20) => `<svg width="${size}" height="${size}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${ICONS[name]}</svg>`;
const NAV = [['home', 'Home'], ['sarees', 'Catalogue'], ['inbox', 'Saree Inbox'], ['parcels', 'Shipping Inbox'], ['orders', 'Orders'], ['cart', 'Cart'], ['customers', 'Customers'], ['wholesalers', 'Suppliers'], ['settings', 'Settings']];

/** Escapes text for use inside HTML. Every value from the phone goes through this. */
const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const rupees = n => (Number(n) < 0 ? '\u2212' : '') + '\u20B9' + Math.abs(Number(n)).toLocaleString('en-IN');

/** Talks to the phone. Changes carry our own header, which other websites cannot add. */
async function api(path, opts = {}) {
  const init = { method: opts.method || 'GET', headers: {} };
  if (init.method !== 'GET') init.headers['X-Saayu-Web'] = '1';
  if (opts.json !== undefined) { init.headers['Content-Type'] = 'application/json'; init.body = JSON.stringify(opts.json); }
  if (opts.body !== undefined) init.body = opts.body;
  let res;
  if (reloading) init.headers = { ...init.headers, 'X-Saayu-Idle': '1' };
  try { res = await fetch(path, init); }
  catch (e) { const err = new Error('Cannot reach the phone. Check it is on the same Wi-Fi and Laptop view is on, then try again.'); err.status = 0; throw err; }
  if (res.status === 401) showLogin();
  const text = await res.text();
  let data = null;
  try { data = text ? JSON.parse(text) : null; } catch (e) { data = null; }
  if (!res.ok) { const err = new Error((data && data.error) || text || ('Error ' + res.status)); err.status = res.status; err.data = data; throw err; }
  return data;
}

/** The session ended or never began: take everything off the screen and ask for the code. */
let signedOut = false;
let reloading = false, lastPresent = 0;
/** Typing or clicking counts as use, at most once a minute, so a long form is not signed out while it is being filled. */
function present() {
  if (signedOut || Date.now() - lastPresent < 60000) return;
  lastPresent = Date.now();
  api('/api/ping').catch(() => {});
}
['pointerdown', 'keydown', 'input'].forEach(t => window.addEventListener(t, present, true));
function showLogin() {
  if (signedOut) return;
  signedOut = true;
  document.querySelectorAll('.back, .zoomov, .cview').forEach(e => e.remove());
  if (typeof composer !== 'undefined') composer = null;
  ['top', 'content', 'nav'].forEach(id => { document.getElementById(id).innerHTML = ''; });
  leaveGuard = null; window.onbeforeunload = null;
  document.getElementById('signout').hidden = true;
  document.getElementById('login').hidden = false;
  startPairing();
}

/** Draws [text] as a QR code: black on white always, so a phone can read it. */
function drawQr(box, text) {
  const qr = qrcode(0, 'M'); qr.addData(text); qr.make();
  const n = qr.getModuleCount(), ns = 'http://www.w3.org/2000/svg';
  const svg = document.createElementNS(ns, 'svg');
  svg.setAttribute('viewBox', `0 0 ${n} ${n}`); svg.setAttribute('shape-rendering', 'crispEdges');
  const path = document.createElementNS(ns, 'path');
  let d = '';
  for (let r = 0; r < n; r++) for (let c = 0; c < n; c++) if (qr.isDark(r, c)) d += `M${c} ${r}h1v1h-1z`;
  path.setAttribute('d', d); path.setAttribute('fill', '#000');
  svg.appendChild(path); box.replaceChildren(svg);
}

let pairTimer = 0, pairClock = 0, pairRun = 0, renewed = 0;
const AUTO_RENEWALS = 5; // a tab left open renews its code by itself for about ten minutes, then waits for a click
const pairPost = (step, body) => fetch('/api/pair/' + step, { method: 'POST', headers: { 'X-Saayu-Web': '1', 'Content-Type': 'application/json' }, body: JSON.stringify(body || {}) });

function stopPairing() { pairRun++; clearTimeout(pairTimer); clearInterval(pairClock); }

function showPairTime(left) {
  const s = Math.max(0, Math.ceil(left / 1000));
  document.getElementById('pairTime').textContent = Math.floor(s / 60) + ':' + String(s % 60).padStart(2, '0');
  document.getElementById('pairTimer').classList.toggle('low', s <= 30);
}

/** The code ran out or was refused: get a new one by itself a few times, then wait for a click. */
function pairEnded(note, retry = true) {
  stopPairing();
  if (retry && renewed < AUTO_RENEWALS) { renewed++; startPairing(true); return; }
  document.getElementById('pairQr').classList.add('old');
  document.getElementById('pairNew').hidden = false;
  showPairTime(0);
  document.getElementById('pairNote').textContent = note || 'This code has expired.';
}

/** Shows a QR for the phone to scan, then asks every second or so whether the phone approved it. */
async function startPairing(auto) {
  stopPairing();
  if (auto !== true) renewed = 0;
  const run = pairRun;
  const box = document.getElementById('pairQr'), note = document.getElementById('pairNote');
  box.classList.add('old');
  document.getElementById('pairNew').hidden = true;
  note.textContent = 'Getting a new code…';
  try {
    const started = await pairPost('start');
    if (run !== pairRun) return;
    if (!started.ok) { pairEnded(started.status === 429 ? 'Too many codes asked for. Wait a minute.' : '', false); return; }
    const p = await started.json();
    drawQr(box, p.code);
    box.classList.remove('old');
    note.textContent = 'Scan this code with your phone: Home, gear, Scan to sign in.';
    const until = Date.now() + p.seconds * 1000;
    showPairTime(p.seconds * 1000);
    pairClock = setInterval(() => showPairTime(until - Date.now()), 1000);
    const tick = async () => {
      if (run !== pairRun) return;
      if (Date.now() >= until) { pairEnded(); return; }
      let data;
      try { data = await (await pairPost('check', { id: p.id })).json(); } catch (e) { pairTimer = setTimeout(tick, 2000); return; }
      if (run !== pairRun) return;
      if (data.state === 'approved') { stopPairing(); location.reload(); return; }
      if (data.state === 'gone') { pairEnded(); return; }
      pairTimer = setTimeout(tick, 1500);
    };
    pairTimer = setTimeout(tick, 1500);
  } catch (e) { if (run === pairRun) pairEnded('The phone could not be reached. Is Use on a laptop still on?', false); }
}

async function signOut() {
  if (leaveGuard && !leaveGuard()) return;
  try { await api('/api/logout', { method: 'POST' }); } catch (e) { toast(e.message, true); return; }
  showLogin();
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
    `<a class="si${k === active ? ' on' : ''}" href="#/${k}">${icon(k)}${label}${k === 'cart' && cartCount ? `<span class="badge">${cartCount}</span>` : ''}${k === 'parcels' && parcelCount ? `<span class="badge">${parcelCount}</span>` : ''}</a>`).join('');
}
/** The little number beside Cart: how many sarees are waiting. The cart is shared with the phone. */
async function refreshCartBadge() {
  try { const c = await api('/api/cart'); if (c.count !== cartCount) { cartCount = c.count; drawNav(activeNav); } } catch (e) { /* the connection note shows the problem */ }
  try { const s = await api('/api/shipping/count'); if (s.count !== parcelCount) { parcelCount = s.count; drawNav(activeNav); } } catch (e) { /* the same */ }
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
  if (typeof composer !== 'undefined' && composer) {
    if (composer.unsent()) {
      const to = location.hash, open = composer;
      history.replaceState(null, '', lastHash);
      open.ask(() => { open.close(); location.hash = to; });
      return;
    }
    composer.close();
  }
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

/** A dialog. Returns { el, close, tryClose }. Esc and a click outside close it, unless [canClose] says to ask first. */
function modal(html, { width = 460, onClose, canClose } = {}) {
  const back = document.createElement('div');
  back.className = 'back';
  back.innerHTML = `<div class="dlg" role="dialog" aria-modal="true" style="width:${width}px">${html}</div>`;
  const close = () => { back.remove(); document.removeEventListener('keydown', key); if (onClose) onClose(); };
  const tryClose = () => { if (!canClose || canClose()) close(); };
  /* Escape closes only the dialog on top, so a confirmation over a form leaves the form. */
  const key = e => { if (e.key === 'Escape' && [...document.querySelectorAll('.back')].pop() === back) { e.stopImmediatePropagation(); tryClose(); } };
  back.addEventListener('mousedown', e => { if (e.target === back) tryClose(); });
  document.addEventListener('keydown', key);
  document.body.appendChild(back);
  return { el: back.firstElementChild, close, tryClose };
}

/** Asks a yes/no question. Resolves true on the confirm button. */
/** [extra] is markup already escaped, shown under the message. */
/* Dates as a person reads them: "22 Dec 2026". A fixed month list, because en-IN and en-GB write "Sept".
   The phone does the same in DisplayDate. */
const MONTHS = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
const dateText = ms => { if (!ms) return '-'; const d = new Date(ms); return `${d.getDate()} ${MONTHS[d.getMonth()]} ${d.getFullYear()}`; };
const dateTimeText = ms => `${dateText(ms)}, ${new Date(ms).toLocaleTimeString('en-IN', { hour: 'numeric', minute: '2-digit' })}`;
const weekdayText = ms => new Date(ms).toLocaleDateString('en-IN', { weekday: 'short' });

/** [items] under one heading per day, newest first; `at` gives a time or nothing. The phone's DateGroups does the same. */
function byDay(items, at) {
  const days = new Map(), undated = [];
  items.filter(x => at(x) > 0).sort((a, b) => at(b) - at(a)).forEach(x => {
    const label = dateText(at(x));
    if (!days.has(label)) days.set(label, []);
    days.get(label).push(x);
  });
  items.filter(x => !(at(x) > 0)).forEach(x => undated.push(x));
  return [...days, ...(undated.length ? [['Date not available', undated]] : [])];
}

function confirmBox(title, message, okLabel = 'OK', danger = false, extra = '') {
  return new Promise(resolve => {
    let done = false;
    const m = modal(`<h2 class="h3" style="margin-bottom:8px">${esc(title)}</h2><p class="mut" style="margin:0 0 20px;line-height:1.5">${esc(message)}</p>${extra ? `<div class="stack" style="gap:8px;margin:-8px 0 16px">${extra}</div>` : ''}
      <div class="row-end"><button class="btnq" data-no>Cancel</button><button class="btn" data-yes style="${danger ? 'background:#B3261E' : ''}">${esc(okLabel)}</button></div>`, { onClose: () => { if (!done) resolve(false); } });
    m.el.querySelector('[data-no]').onclick = () => m.close();
    m.el.querySelector('[data-yes]').onclick = () => { done = true; m.close(); resolve(true); };
    m.el.querySelector('[data-yes]').focus();
  });
}

const STATUS = { AVAILABLE: ['Available', 'var(--ok-soft)', 'var(--ok-ink)'], SOLD_OUT: ['Sold out', 'var(--grey-soft)', 'var(--mut)'], NOT_POSTED: ['Not posted yet', 'var(--warn-soft)', 'var(--warn-ink)'] };
const statusPill = s => { const [l, bg, fg] = STATUS[s] || STATUS.NOT_POSTED; return `<span class="pill-s" style="background:${bg};color:${fg}">${l}</span>`; };
const photoUrl = (p, w) => `/photo?p=${encodeURIComponent(p)}${w ? '&w=' + w : ''}`;
/** Placeholder block for a saree without a photo. */
const noPhoto = (cls = '') => `<div class="nophoto ${cls}">No photo</div>`;


/** Checks the phone every 2 seconds: shows if it is reachable, and tells the open page when data changed. */
let lastBoot = null;
let lastRev = null, failures = 0;
async function watch() {
  if (signedOut) return; // signing in reloads the page
  const conn = document.getElementById('conn'), text = document.getElementById('connText');
  try {
    const v = await api('/api/version');
    failures = 0;
    document.getElementById('signout').hidden = false;
    conn.className = 'conn ok';
    text.innerHTML = 'Phone connected<br><span class="sub">Changes appear on the phone right away.</span>';
    const changed = lastRev !== null && (v.rev !== lastRev || v.boot !== lastBoot);
    if (changed) refreshCartBadge();
    if (changed && current && current.refresh) {
      reloading = true; // the phone changed, not the person: this must not put off the idle sign-out
      try { await current.refresh(); } catch (e) { /* the next check retries */ } finally { reloading = false; }
    }
    lastRev = v.rev; lastBoot = v.boot;
  } catch (e) {
    if (e.status === 401) return;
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
    el.innerHTML = '<div class="card"><h2 class="h3">Connected</h2><p class="mut" style="margin:0;line-height:1.6">The laptop view is working. The pages for sarees, orders, customers and suppliers are built one by one and appear here as they are finished.</p></div>';
  },
});
for (const [k, label] of NAV.slice(1)) {
  page(k, {
    title: label, crumb: '',
    async render(el) { el.innerHTML = `<div class="card"><h2 class="h3">${esc(label)}</h2><p class="mut" style="margin:0">Coming in a later step.</p></div>`; },
  });
}

window.addEventListener('hashchange', route);
document.addEventListener('DOMContentLoaded', async () => {
  document.getElementById('pairNew').addEventListener('click', () => startPairing());
  document.getElementById('signout').addEventListener('click', signOut);
  try { await api('/api/version'); } catch (e) { if (e.status === 401) return; }
  route(); watch(); refreshCartBadge();
});

/* Whatever is being typed in stays visible: scrolled into view when it gets the cursor, and again when an
   on-screen keyboard or a smaller window takes some of the page away. */
function keepTypingVisible(el = document.activeElement) {
  if (el && el.matches && el.matches('input:not([type=checkbox]):not([type=radio]):not([type=file]),textarea,select,[contenteditable]')) el.scrollIntoView({ block: 'nearest', inline: 'nearest' });
}
document.addEventListener('focusin', e => keepTypingVisible(e.target));
(window.visualViewport || window).addEventListener('resize', () => keepTypingVisible());

/* A discount on a whole order, typed in rupees or percent. The phone checks it again when saving. */
const discountRupees = (v, original) => (v.percent ? Math.floor((original * v.value + 50) / 100) : v.value);
/** What to send to the phone, or null when nothing is typed. */
const discountSend = v => (v.value > 0 ? { amount: v.percent ? 0 : v.value, percent: v.percent ? v.value : 0, belowCostOk: v.belowOk } : null);
function discountBlock(host, v, original, cost, onChange) {
  host.innerHTML = `<div class="stack" style="gap:8px"><div style="display:flex;gap:8px;flex-wrap:wrap;align-items:center"><span style="font-weight:600;flex:1">Discount</span><button type="button" class="chip${v.percent ? ' off' : ''}" data-mode="">\u20b9 amount</button><button type="button" class="chip${v.percent ? '' : ' off'}" data-mode="1">Percent %</button></div>
    <input class="inp" data-off inputmode="numeric" aria-label="Discount" placeholder="${v.percent ? 'Percent' : 'Rupees'}" value="${v.value || ''}"><div data-sum style="font-size:13px;line-height:1.7"></div>
    <label class="check" data-below style="display:none;cursor:pointer;color:var(--bad)"><input type="checkbox" style="accent-color:var(--plum)"${v.belowOk ? ' checked' : ''}> <span></span></label></div>`;
  const input = host.querySelector('[data-off]'), below = host.querySelector('[data-below]');
  const sum = () => {
    const off = discountRupees(v, original), box = host.querySelector('[data-sum]');
    const tooMuch = off > 0 && off >= original;
    box.innerHTML = tooMuch ? `<span style="color:var(--bad)">Enter less than the order total of ${rupees(original)}</span>` : !off ? ''
      : `<div class="kv"><span>Original price</span><span>${rupees(original)}</span></div><div class="kv"><span>Discount</span><span>&minus;${rupees(off)}</span></div><div class="kv"><span><b>Customer pays</b></span><span><b>${rupees(original - off)}</b></span></div>`
        + (original - off < cost ? `<span style="color:var(--bad)">Loss ${rupees(cost - original + off)}</span>` : `<span style="color:var(--ok)">Your profit ${rupees(original - off - cost)}</span>`);
    below.style.display = !tooMuch && off && original - off < cost ? 'flex' : 'none';
    below.querySelector('span').textContent = `Sell below my cost of ${rupees(cost)}`;
  };
  input.oninput = () => { input.value = input.value.replace(/\D/g, '').slice(0, v.percent ? 2 : 7); v.value = Number(input.value || 0); v.belowOk = false; below.querySelector('input').checked = false; sum(); onChange(); };
  below.querySelector('input').onchange = e => { v.belowOk = e.target.checked; onChange(); };
  host.querySelectorAll('[data-mode]').forEach(b => b.onclick = () => { const p = !!b.dataset.mode; if (p === v.percent) return; v.percent = p; v.value = 0; v.belowOk = false; discountBlock(host, v, original, cost, onChange); onChange(); });
  sum();
}
