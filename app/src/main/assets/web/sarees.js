'use strict';
/* Catalogue: the filtered list, and saree detail, add and edit. */

const TICK = '<svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"><path d="M5 12l5 5 9-10"/></svg>';
const PLUS = '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M12 5v14M5 12h14"/></svg>';
const SEARCH = '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"><circle cx="11" cy="11" r="6"/><path d="M20 20l-4-4"/></svg>';

const COPY = '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linejoin="round" aria-hidden="true"><rect x="8" y="8" width="12" height="13" rx="1.5"/><path d="M16 8V4.5A1.5 1.5 0 0 0 14.5 3h-9A1.5 1.5 0 0 0 4 4.5V16h4"/></svg>';
/** "0:23", the same as on the phone. */
const fmtDur = ms => { const t = Math.max(0, Math.floor(ms / 1000)), h = Math.floor(t / 3600), m = Math.floor(t % 3600 / 60), s = String(t % 60).padStart(2, '0'); return h ? `${h}:${String(m).padStart(2, '0')}:${s}` : `${m}:${s}`; };
/** "Video", or "Video 1", "Video 2" when a saree has several. */
const videoName = (i, count) => count === 1 ? 'Video' : `Video ${i + 1}`;
const videoThumb = v => v.thumbPath ? `<img src="/video-thumb?p=${encodeURIComponent(v.thumbPath)}" alt="">` : '';

/** Gets a whole video from the phone in parts (it answers with 4 MB at a time) and saves it as a file. */
async function downloadVideo(v, name, onPart) {
  const parts = [];
  let at = 0, total = v.sizeBytes || 1, type = 'video/mp4';
  while (at < total) {
    let res;
    try { res = await fetch('/video?p=' + encodeURIComponent(v.path), { headers: { Range: `bytes=${at}-` }, cache: 'no-store' }); }
    catch (e) { throw new Error('Cannot reach the phone. Check it is on the same Wi-Fi and Laptop view is on, then try again.'); }
    if (res.status === 401) showLogin();
    if (res.status !== 206) throw new Error(res.status === 404 ? 'This video is not on the phone' : 'The video could not be downloaded');
    total = Number(res.headers.get('Content-Range').split('/')[1]); type = res.headers.get('Content-Type') || type;
    const b = await res.blob();
    if (!b.size) throw new Error('The video did not arrive completely. Try again.');
    parts.push(b); at += b.size; onPart(Math.min(100, Math.round(at * 100 / total)));
  }
  const url = URL.createObjectURL(new Blob(parts, { type }));
  const a = document.createElement('a'); a.href = url; a.download = name; document.body.appendChild(a); a.click(); a.remove();
  setTimeout(() => URL.revokeObjectURL(url), 60000);
}

function swatch(hex) { return hex ? `<span class="sw" style="background:${esc(hex)}"></span>` : ''; }

/* =========================== LIST =========================== */
// The day the saree was first added, in the laptop's time zone. Editing never changes it.
function addedOn(ms) {
  return ms > 0 ? dateText(ms) : 'Not available';
}

/* The Catalogue keeps its own filters while the page is open in the browser; a reload starts fresh. */
const noFilters = () => ({ q: '', wh: 0, status: '', types: [], colors: [], min: '', max: '', added: 'ANY', from: '', to: '' });
const list = {
  all: [], wh: [], basic: [], types: [], f: noFilters(), sort: 'new', view: localStorage.getItem('saayu.view') || 'grid',
  sel: new Set(), open: null, at: 0, moreColors: false, addWh: 0,
};

/** The wholesaler's name, only while the list mixes several; empty otherwise. */
const listWholesaler = s => list.f.wh === 0 && list.wh.length >= 2 ? ((list.wh.find(w => w.id === s.wholesalerId) || {}).name || '') : '';
/** A card's code line, with the wholesaler after it; the name is what gets cut. */
function codeLine(s, more) {
  const code = (s.code ? 'Code ' + esc(s.code) : 'No code') + more, name = listWholesaler(s);
  if (!name) return `<div class="mut" style="font-size:13px">${code}</div>`;
  return `<div class="mut wline"><span>${s.code || more ? code + ' &middot; ' : ''}</span><span title="${esc(name)}">${esc(name)}</span></div>`;
}

function listCard(s) {
  const on = list.sel.has(s.id);
  return `<div class="scard${on ? ' sel' : ''}" data-id="${s.id}">
    <div class="ph">${s.cover ? `<img loading="lazy" src="${photoUrl(s.cover, 420)}" alt="">` : noPhoto('')}
      <span class="tick" data-tick="${s.id}" title="Select">${on ? TICK : ''}</span>
      ${s.photoCount ? `<span class="cnt">${s.photoCount} photo${s.photoCount > 1 ? 's' : ''}</span>` : ''}</div>
    <div class="b"><div class="nm" title="${esc(s.name)}">${esc(s.name)}</div>
      ${codeLine(s, '')}
      <div class="mut" style="font-size:12px">Added on ${addedOn(s.createdAt)}</div>
      <div style="margin:8px 0 10px"><b style="color:var(--plum);font-size:19px">${rupees(s.price)}</b> <span class="mut" style="font-size:13px">cost ${rupees(s.wholesalePrice)}</span></div>
      ${statusPill(s.status)}</div></div>`;
}

function listRow(s) {
  const on = list.sel.has(s.id);
  return `<div class="srow" data-id="${s.id}"><div style="position:relative;width:56px;height:70px;border-radius:8px;overflow:hidden;background:var(--line2)">${s.cover ? `<img loading="lazy" src="${photoUrl(s.cover, 160)}" style="width:100%;height:100%;object-fit:cover" alt="">` : ''}</div>
    <div><div style="font-weight:700">${esc(s.name)}</div>${codeLine(s, ` &middot; ${s.photoCount} photo${s.photoCount === 1 ? '' : 's'}`)}<div class="mut" style="font-size:12px">Added on ${addedOn(s.createdAt)}</div></div>
    <div><b style="color:var(--plum)">${rupees(s.price)}</b><div class="mut" style="font-size:12px">cost ${rupees(s.wholesalePrice)}</div></div>
    <div>${statusPill(s.status)}</div>
    <div style="text-align:right"><span class="tick" data-tick="${s.id}" style="display:inline-flex;width:24px;height:24px;border-radius:7px;border:2px solid ${on ? 'var(--plum)' : 'var(--field2)'};background:${on ? 'var(--plum)' : '#fff'};color:#fff;align-items:center;justify-content:center">${on ? TICK : ''}</span></div></div>`;
}

const STATUS_FILTERS = [['', 'All'], ['AVAILABLE', 'Available'], ['SOLD_OUT', 'Sold out'], ['NOT_POSTED', 'Not posted']];
const ADDED = { ANY: 'Any time', TODAY: 'Today', WEEK: 'Last 7 days', MONTH: 'Last 30 days', CUSTOM: 'Custom' };
const DROPS = [['wh', 'Supplier'], ['types', 'Type'], ['colors', 'Color'], ['price', 'Price'], ['added', 'Added']];
const SORTS = { new: 'Newest first', low: 'Price: low to high', high: 'Price: high to low', name: 'Name A to Z' };

/** The day in the laptop's time zone as 2026-12-23, so days compare as text. */
const dayKey = d => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
const priceWrong = f => f.min !== '' && f.max !== '' && Number(f.min) > Number(f.max);
const datesWrong = f => f.added === 'CUSTOM' && f.from !== '' && f.to !== '' && f.from > f.to;
/** True when this filter is narrowing the list. The rules are the phone's (CatalogueFilter.kt). */
function filterOn(f, part) {
  if (part === 'q') return f.q.trim() !== '';
  if (part === 'wh') return f.wh !== 0;
  if (part === 'status') return f.status !== '';
  if (part === 'types' || part === 'colors') return f[part].length > 0;
  if (part === 'price') return !priceWrong(f) && (f.min !== '' || f.max !== '');
  return f.added !== 'ANY' && !datesWrong(f) && (f.added !== 'CUSTOM' || f.from !== '' || f.to !== '');
}
/** All filters must pass; within types or colors any one is enough. skip leaves one out, for its own counts. */
function matches(s, f, skip) {
  const q = f.q.trim().toLowerCase();
  if (q && ![s.name, s.code, ...s.colors].some(t => t.toLowerCase().includes(q))) return false;
  const on = part => part !== skip && filterOn(f, part);
  if (on('wh') && s.wholesalerId !== f.wh) return false;
  if (on('status') && s.status !== f.status) return false;
  if (on('types') && !s.types.some(t => f.types.includes(t))) return false;
  if (on('colors') && !s.colorKeys.some(c => f.colors.includes(c))) return false;
  if (on('price') && ((f.min !== '' && s.price < Number(f.min)) || (f.max !== '' && s.price > Number(f.max)))) return false;
  if (on('added')) {
    if (!(s.createdAt > 0)) return false;
    const day = dayKey(new Date(s.createdAt)), now = new Date();
    const back = n => dayKey(new Date(now.getFullYear(), now.getMonth(), now.getDate() - n));
    const first = f.added === 'TODAY' ? back(0) : f.added === 'WEEK' ? back(6) : f.added === 'MONTH' ? back(29) : f.from;
    const last = f.added === 'CUSTOM' ? f.to : back(0);
    if ((first && day < first) || (last && day > last)) return false;
  }
  return true;
}
function listShown() {
  const by = { low: (a, b) => a.price - b.price, high: (a, b) => b.price - a.price, name: (a, b) => a.name.toLowerCase().localeCompare(b.name.toLowerCase()) };
  const out = list.all.filter(s => matches(s, list.f));
  return by[list.sort] ? out.sort(by[list.sort]) : out;
}
const countFor = (part, test) => list.all.filter(s => matches(s, list.f, part) && test(s)).length;

/** A removable note for each filter that is on. */
function filterTags() {
  const f = list.f, shortDay = d => d ? dateText(new Date(d + 'T00:00').getTime()) : '\u2026';
  const text = {
    q: () => `\u201C${f.q.trim()}\u201D`,
    wh: () => (list.wh.find(w => w.id === f.wh) || {}).name || 'Supplier',
    status: () => STATUS_FILTERS.find(x => x[0] === f.status)[1],
    types: () => f.types.join(' or '),
    colors: () => f.colors.join(' or '),
    price: () => f.min !== '' && f.max !== '' ? `${rupees(f.min)} to ${rupees(f.max)}` : f.min !== '' ? 'From ' + rupees(f.min) : 'Up to ' + rupees(f.max),
    added: () => f.added === 'CUSTOM' ? `${shortDay(f.from)} to ${shortDay(f.to)}` : ADDED[f.added],
  };
  const on = Object.keys(text).filter(k => filterOn(f, k));
  return on.map(k => { const t = esc(text[k]()); return `<button class="tag" data-drop="${k}" aria-label="Remove ${t}">${t} &times;</button>`; }).join('') +
    (on.length ? '<button class="linkbtn" data-clear>Clear all</button>' : '');
}
function dropFilter(part) {
  const fresh = noFilters();
  if (part === 'price') { list.f.min = ''; list.f.max = ''; }
  else if (part === 'added') { list.f.added = 'ANY'; list.f.from = ''; list.f.to = ''; }
  else list.f[part] = fresh[part];
  if (part === 'q') { const q = document.getElementById('q'); if (q) q.value = ''; }
}
function clearFilters() {
  list.f = noFilters();
  const q = document.getElementById('q'); if (q) q.value = '';
}

/** What is inside the open dropdown. */
function popHtml(part) {
  const f = list.f;
  const chip = (on, value, html) => `<button class="chip${on ? ' picked' : ' off'}" data-pick="${esc(value)}" aria-pressed="${on}">${html}</button>`;
  const row = html => `<div class="wraprow">${html}</div>`;
  if (part === 'wh') return row(chip(!f.wh, 0, 'All suppliers') + list.wh.map(w => chip(f.wh === w.id, w.id, `${esc(w.name)} ${countFor('wh', s => s.wholesalerId === w.id)}`)).join(''));
  if (part === 'types') return row(list.types.filter(t => f.types.includes(t) || list.all.some(s => s.types.includes(t)))
    .map(t => chip(f.types.includes(t), t, `${esc(t)} ${countFor('types', s => s.types.includes(t))}`)).join(''));
  if (part === 'colors') {
    const present = new Set([...list.all.flatMap(s => s.colorKeys), ...f.colors]);
    const main = [...list.basic, 'No color saved'].filter(c => present.has(c));
    const more = [...present].filter(c => !main.includes(c)).sort();
    const open = list.moreColors || f.colors.some(c => more.includes(c));
    const colors = keys => row(keys.map(c => chip(f.colors.includes(c), c, `${esc(c)} ${countFor('colors', s => s.colorKeys.includes(c))}`)).join(''));
    return colors(main) + (more.length ? `<button class="linkbtn" data-more>${open ? 'Fewer colors' : 'More colors'}</button>${open ? colors(more) : ''}` : '');
  }
  if (part === 'price') return `<div class="mut" style="font-size:13px;margin-bottom:8px">Selling price in rupees. Leave a box empty for no limit.</div>
    <div class="pair"><input class="inp" id="fmin" inputmode="numeric" placeholder="Min" aria-label="Minimum price" value="${esc(f.min)}"><span>to</span><input class="inp" id="fmax" inputmode="numeric" placeholder="Max" aria-label="Maximum price" value="${esc(f.max)}"></div>
    <div class="err" id="ferr">${priceWrong(f) ? 'Minimum is above maximum, so price is not applied.' : ''}</div>`;
  return row(Object.entries(ADDED).map(([k, label]) => chip(f.added === k, k, label)).join('')) + (f.added === 'CUSTOM' ? `<div class="pair" style="margin-top:10px"><input class="inp" type="date" id="ffrom" aria-label="From date" value="${esc(f.from)}"><span>to</span><input class="inp" type="date" id="fto" aria-label="To date" value="${esc(f.to)}"></div>
    <div class="err" id="ferr">${datesWrong(f) ? 'The From date is after the To date, so dates are not applied.' : ''}</div>` : '');
}

/** Everything but the open dropdown, so typing in it is never interrupted. */
function listDraw(el) {
  if (!el.querySelector('.cat')) {
    el.innerHTML = `<div class="cat"><div class="filters"><div id="fStatus"></div><div id="fDrops">${DROPS.map(([k, label]) =>
      `<div class="dd"><button class="ddb" data-dd="${k}" aria-haspopup="true" aria-expanded="false">${label} &#9662;</button></div>`).join('')}</div></div>
      <div class="strip" id="fStrip"></div><div id="fBar"></div><div id="fBody"></div></div>`;
    el.querySelectorAll('[data-dd]').forEach(b => b.onclick = () => (list.open === b.dataset.dd ? closePop(true) : openPop(el, b.dataset.dd)));
  }
  const $ = q => el.querySelector(q);
  const focused = document.activeElement?.closest?.('#fStatus [data-status-f]')?.dataset.statusF;
  const shown = listShown();
  $('#fStatus').innerHTML = STATUS_FILTERS.map(([k, label]) =>
    `<button class="chip${list.f.status === k ? ' picked' : ' off'}" data-status-f="${k}" aria-pressed="${list.f.status === k}">${label} ${countFor('status', s => !k || s.status === k)}</button>`).join('');
  if (focused !== undefined) $(`[data-status-f="${focused}"]`).focus({ preventScroll: true });
  el.querySelectorAll('[data-dd]').forEach(b => b.classList.toggle('on', filterOn(list.f, b.dataset.dd)));
  $('#fStrip').innerHTML = `<span class="count">Showing ${shown.length} of ${list.all.length} saree${list.all.length === 1 ? '' : 's'}</span>${filterTags()}<span class="grow"></span>
    <select class="sortsel" aria-label="Sort">${Object.entries(SORTS).map(([k, v]) => `<option value="${k}"${list.sort === k ? ' selected' : ''}>${v}</option>`).join('')}</select>
    <div class="views">${['grid', 'list'].map(v => `<button data-v="${v}" class="${list.view === v ? 'on' : ''}" aria-pressed="${list.view === v}">${v === 'grid' ? 'Grid' : 'List'}</button>`).join('')}</div>`;

  // Only sarees that are listed are ever downloaded or marked sold.
  for (const id of list.sel) if (!list.all.some(s => s.id === id)) list.sel.delete(id);
  const chosen = shown.filter(s => list.sel.has(s.id)).map(s => s.id);
  const hidden = list.sel.size - chosen.length;
  $('#fBar').innerHTML = list.sel.size ? `<div class="bar"><b>${chosen.length} selected</b>${hidden ? `<span class="mut" style="font-size:13px">${hidden} hidden by filters, not included</span>` : ''}<a href="#" data-all style="font-size:14px;font-weight:600">Select all ${shown.length}</a><a href="#" data-none style="font-size:14px;font-weight:600">Clear</a><div class="grow"></div>
      ${chosen.length ? `<button class="btn2" data-zip>Share ${chosen.length} to Status</button><button class="btn2" data-sold>Mark sold</button>` : ''}</div>` : '';
  $('#fBody').innerHTML = !list.all.length
    ? `<div class="card" style="text-align:center;padding:48px"><h2 class="h3">No sarees yet</h2><p class="mut" style="margin:0 0 16px">Click Add saree to add your first one.</p><a class="btn" href="#/sarees/new">${PLUS}Add saree</a></div>`
    : !shown.length ? `<div class="card mut" style="text-align:center;padding:32px">No sarees match these filters.<br><button class="linkbtn" data-clear>Clear all</button></div>`
    : list.view === 'grid' ? `<div class="grid">${shown.map(listCard).join('')}</div>` : `<div class="slist">${shown.map(listRow).join('')}</div>`;

  const redraw = () => { listDraw(el); if (list.open) drawPop(el); };
  el.querySelectorAll('[data-status-f]').forEach(b => b.onclick = () => { closePop(); list.f.status = b.dataset.statusF; redraw(); });
  el.querySelectorAll('[data-drop]').forEach(b => b.onclick = () => { closePop(); dropFilter(b.dataset.drop); redraw(); });
  el.querySelectorAll('[data-clear]').forEach(b => b.onclick = () => { closePop(); clearFilters(); redraw(); });
  $('.sortsel').onchange = e => { list.sort = e.target.value; redraw(); $('.sortsel').focus(); };
  el.querySelectorAll('[data-v]').forEach(b => b.onclick = () => { list.view = b.dataset.v; localStorage.setItem('saayu.view', list.view); redraw(); });
  el.querySelectorAll('[data-tick]').forEach(t => t.onclick = e => { e.stopPropagation(); const id = Number(t.dataset.tick); list.sel.has(id) ? list.sel.delete(id) : list.sel.add(id); listDraw(el); });
  el.querySelectorAll('[data-id]').forEach(c => c.onclick = () => { location.hash = '#/sarees/' + c.dataset.id; });
  const all = $('[data-all]'); if (all) all.onclick = e => { e.preventDefault(); shown.forEach(s => list.sel.add(s.id)); listDraw(el); };
  const none = $('[data-none]'); if (none) none.onclick = e => { e.preventDefault(); list.sel.clear(); listDraw(el); };
  const zip = $('[data-zip]'); if (zip) zip.onclick = () => statusShare(chosen, () => { list.sel.clear(); listDraw(el); });
  const sold = $('[data-sold]');
  if (sold) sold.onclick = async () => {
    if (!await confirmBox('Mark as sold out?', `${chosen.length} saree${chosen.length > 1 ? 's' : ''} will be marked sold out.`, 'Mark sold')) return;
    try { const r = await api('/api/sarees/mark-sold', { method: 'POST', json: { ids: chosen } }); toast(`${r.changed} marked sold out`); list.sel.clear(); await listLoad(el); }
    catch (e) { toast(e.message, true); }
  };
  // Where the list sits now; an open dropdown closes as soon as it moves from here.
  list.at = el.scrollTop;
}

/* ---- the dropdowns ---- */
function openPop(el, part) {
  closePop();
  list.open = part;
  const btn = el.querySelector(`[data-dd="${part}"]`);
  btn.setAttribute('aria-expanded', 'true');
  btn.insertAdjacentHTML('afterend', `<div class="pop scroll" role="group" aria-label="${btn.textContent.replace('\u25BE', '').trim()}"></div>`);
  drawPop(el);
}
function drawPop(el) {
  const pop = el.querySelector('.pop');
  if (!pop) return;
  const part = list.open, top = pop.scrollTop;
  const had = pop.contains(document.activeElement) ? document.activeElement.dataset.pick : undefined;
  const hadMore = pop.contains(document.activeElement) && document.activeElement.hasAttribute('data-more');
  pop.innerHTML = popHtml(part);
  // Kept inside the list area, and never taller than the room below its button.
  pop.style.right = '0px';
  const box = el.getBoundingClientRect(), r = pop.getBoundingClientRect();
  if (r.left < box.left + 8) pop.style.right = -(box.left + 8 - r.left) + 'px';
  pop.style.maxHeight = Math.max(120, Math.min(360, box.bottom - r.top - 10)) + 'px';
  pop.scrollTop = top;
  if (had !== undefined) [...pop.querySelectorAll('[data-pick]')].find(b => b.dataset.pick === had)?.focus({ preventScroll: true });
  if (hadMore) pop.querySelector('[data-more]')?.focus({ preventScroll: true });
  const redraw = () => { listDraw(el); drawPop(el); };
  pop.querySelectorAll('[data-pick]').forEach(b => b.onclick = () => {
    const v = b.dataset.pick;
    if (part === 'wh') list.f.wh = Number(v);
    else if (part === 'added') { list.f.added = v; if (v !== 'CUSTOM') { list.f.from = ''; list.f.to = ''; } }
    else list.f[part] = list.f[part].includes(v) ? list.f[part].filter(x => x !== v) : [...list.f[part], v];
    redraw();
  });
  const more = pop.querySelector('[data-more]');
  if (more) more.onclick = () => { list.moreColors = !list.moreColors; drawPop(el); };
  const bind = (id, event, key, clean, error) => {
    const input = pop.querySelector(id);
    if (input) input.addEventListener(event, () => {
      list.f[key] = clean(input.value);
      if (input.value !== list.f[key]) input.value = list.f[key];
      listDraw(el);
      pop.querySelector('#ferr').textContent = error();
    });
  };
  const digits = v => v.replace(/\D/g, '').slice(0, 7);
  const priceError = () => priceWrong(list.f) ? 'Minimum is above maximum, so price is not applied.' : '';
  const dateError = () => datesWrong(list.f) ? 'The From date is after the To date, so dates are not applied.' : '';
  bind('#fmin', 'input', 'min', digits, priceError);
  bind('#fmax', 'input', 'max', digits, priceError);
  bind('#ffrom', 'input', 'from', v => v, dateError);
  bind('#fto', 'input', 'to', v => v, dateError);
}
/** Removes only the dropdown, so a scroll in progress is not interrupted. */
function closePop(refocus) {
  const part = list.open;
  if (!part) return;
  list.open = null;
  const btn = document.querySelector(`[data-dd="${part}"]`), pop = document.querySelector('.cat .pop');
  const inside = pop && pop.contains(document.activeElement);
  if (pop) pop.remove();
  if (btn) { btn.setAttribute('aria-expanded', 'false'); if (refocus || inside) btn.focus({ preventScroll: true }); }
}
/** A scroll inside the dropdown stays inside it; a scroll anywhere else closes it. So do Escape and a click outside. */
(function watchDropdowns() {
  let y = 0;
  function moved(e, step) {
    if (!list.open) return;
    const pop = e.target.closest && e.target.closest('.cat .pop');
    if (!pop) return closePop();
    const max = pop.scrollHeight - pop.clientHeight;
    if (e.cancelable && ((step < 0 && pop.scrollTop <= 0) || (step > 0 && pop.scrollTop >= max - 1))) e.preventDefault();
  }
  window.addEventListener('wheel', e => { if (!e.ctrlKey) moved(e, e.deltaY || e.deltaX); }, { passive: false, capture: true });
  window.addEventListener('touchstart', e => { y = e.touches[0].clientY; }, { passive: true, capture: true });
  window.addEventListener('touchmove', e => { const now = e.touches[0].clientY; moved(e, y - now); y = now; }, { passive: false, capture: true });
  // A dragged scrollbar or the keyboard moving the list.
  document.getElementById('content').addEventListener('scroll', e => { if (Math.abs(e.target.scrollTop - list.at) > 1) closePop(); });
  window.addEventListener('resize', () => closePop());
  window.addEventListener('hashchange', () => closePop());
  document.addEventListener('pointerdown', e => { if (!e.target.closest('.cat .dd')) closePop(); }, true);
  document.addEventListener('keydown', e => {
    if (!list.open) return;
    if (e.key === 'Escape') { e.preventDefault(); return closePop(true); }
    const pop = e.target.closest('.cat .pop');
    if (!pop || e.target.matches('input')) return;
    const by = { ArrowDown: 40, ArrowUp: -40, PageDown: 200, PageUp: -200, Home: -1e5, End: 1e5 }[e.key];
    if (by) { e.preventDefault(); pop.scrollTop += by; }
  });
  document.addEventListener('focusout', e => {
    const dd = e.target.closest && e.target.closest('.cat .dd');
    if (dd && e.relatedTarget && !dd.contains(e.relatedTarget)) closePop();
  });
})();

async function listLoad(el) {
  const r = await api('/api/sarees?w=0');
  list.all = r.sarees; list.basic = r.basicColors; list.types = r.allTypes;
  listDraw(el);
  if (list.open && !el.querySelector('.pop input:focus')) drawPop(el);
}

page('sarees', {
  title: 'Catalogue', crumb: '',
  async render(el, args) {
    list.open = null;
    if (args[0] === 'new') return formPage(el, 0);
    if (args[0]) return args[1] === 'edit' ? formPage(el, Number(args[0])) : detailPage(el, Number(args[0]));
    list.wh = await wholesalers(true);
    if (list.f.wh && !list.wh.some(w => w.id === list.f.wh)) list.f.wh = 0;
    setTop({ title: 'Catalogue', actions: `<div class="srch">${SEARCH}<input id="q" placeholder="Search name, code or color" value="${esc(list.f.q)}"></div><a class="btn" id="add" href="#/sarees/new">${PLUS}Add saree</a>` });
    document.getElementById('q').oninput = e => { list.f.q = e.target.value; listDraw(el); };
    // A saree added from here starts with the wholesaler being looked at, if one is chosen.
    document.getElementById('add').onclick = () => { list.addWh = list.f.wh; };
    pages.sarees.refresh = () => listLoad(el);
    await listLoad(el);
  },
  async refresh() {},
});

/* =========================== DETAIL =========================== */
const fmtAt = ms => dateTimeText(ms);
/** Several sarees for Status: pick which, then the photos (with captions.txt) to download and the caption to copy. */
function statusShare(ids, downloaded) {
  const ask = { kind: 'statusMany', ids }, ticked = new Set(ids);
  // The photos in the download, for the logo: the phone takes the first 60.
  const paths = {};
  const shots = () => [...new Set(ask.ids.flatMap(id => paths[id] || []))].slice(0, 60);
  let box0 = null;
  const logo = logoControl({ items: () => shots().map(p => ({ key: p, src: photoUrl(p), thumb: photoUrl(p, 200) })),
    changed: () => { const a = box0?.querySelector('[data-dl]'); if (a) a.href = href(savedTicks('statusMany', 'status')); } });
  const href = t => `/api/status-zip?ids=${ask.ids.join(',')}&ticks=${encodeURIComponent(tickQuery(t))}${logo.query()}`;
  Promise.all(ids.map(id => api('/api/sarees/' + id).then(d => { paths[id] = d.photos; }))).then(logo.draw).catch(e => toast(e.message, true));
  const heading = n => `Share ${n} saree${n > 1 ? 's' : ''} to Status`;
  const rows = ids.map(id => list.all.find(s => s.id === id));
  openComposer({
    ask, title: heading(ids.length), primary: 'copy',
    extra: `<p class="mut" style="margin:0 0 10px;font-size:13px;line-height:1.5">Original photos, without labels. The download also holds captions.txt as built from your ticks, not your typing.</p><div class="lghost"></div><a class="btn2" data-dl download>Download ${ids.length} for Status</a>`,
    onTicks: (t, box) => { box0 = box; box.querySelector('[data-dl]').href = href(t); },
    wire: m => { logo.mount(m.el.querySelector('.lghost')); m.el.querySelector('[data-dl]').addEventListener('click', () => setTimeout(downloaded, 0)); },
    pick: ids.length < 2 ? null : {
      panel: `<h2 class="h3" style="margin-bottom:4px">Choose sarees</h2><div class="cg-bar"><span class="cg-now"></span><button type="button" class="linkbtn" data-all>All</button><button type="button" class="linkbtn" data-none>None</button></div>
        <div class="cpick-list">${rows.map(s => `<label class="cpick-row"><input type="checkbox" data-id="${s.id}" checked><span class="cpick-pic">${s.cover ? `<img loading="lazy" src="${photoUrl(s.cover, 160)}" alt="">` : noPhoto('')}</span><span><b>${esc(s.name)}</b><span class="mut">${s.code ? 'Code ' + esc(s.code) : 'No code'}</span></span></label>`).join('')}</div>`,
      wire(panel, changed) {
        const boxes = [...panel.querySelectorAll('[data-id]')];
        const draw = () => {
          boxes.forEach(b => { b.checked = ticked.has(Number(b.dataset.id)); });
          panel.querySelector('.cg-now').textContent = `${ticked.size} of ${ids.length} sarees`;
          changed();
        };
        boxes.forEach(b => b.onchange = () => { const id = Number(b.dataset.id); if (b.checked) ticked.add(id); else ticked.delete(id); draw(); });
        panel.querySelector('[data-all]').onclick = () => { ids.forEach(id => ticked.add(id)); draw(); };
        panel.querySelector('[data-none]').onclick = () => { ticked.clear(); draw(); };
        draw();
      },
      blocker: () => ticked.size ? '' : 'Pick at least one saree',
      nextLabel: () => `Next \u00B7 ${ticked.size} saree${ticked.size === 1 ? '' : 's'}`,
      apply(box) {
        ask.ids = ids.filter(id => ticked.has(id));
        box.querySelector('.cstep2 h2').textContent = heading(ask.ids.length);
        const dl = box.querySelector('[data-dl]');
        dl.textContent = `Download ${ask.ids.length} for Status`; dl.href = href(savedTicks('statusMany', 'status'));
        logo.draw();
      },
    },
  });
}

/**
 * The photos that go out for the ticked color names. The same rule as the phone's SharePhotos.kt, which the
 * download itself follows: here it only picks the pictures shown.
 */
function sharePhotos(photos, colors, picked) {
  const count = new Set(colors.map(c => c.name)).size;
  const typedPicked = colors.some(c => !(c.photoPath || '').trim() && picked.has(c.name));
  return photos.filter(path => {
    const own = colors.filter(c => (c.photoPath || '').trim() && c.photoPath === path);
    if (own.some(c => picked.has(c.name))) return true;
    return typedPicked || (!own.length && (picked.size === count || !count));
  });
}

/* One video download at a time. It goes on if the dialog is closed, and any open dialog shows how far it is. */
const videoJob = { busy: false, text: '' };
function paintVideoButton() {
  const b = document.querySelector('[data-dlv]');
  if (!b) return;
  b.textContent = videoJob.busy ? videoJob.text : b.dataset.label;
  b.disabled = videoJob.busy;
}
async function downloadVideos(s, chosen, done) {
  if (videoJob.busy) return;
  const vids = s.videos, base = (s.code || s.name).replace(/[^A-Za-z0-9_-]/g, '_');
  videoJob.busy = true; videoJob.text = 'Downloading\u2026'; paintVideoButton();
  try {
    for (const v of chosen) {
      const i = vids.indexOf(v);
      await downloadVideo(v, `${base}-video${vids.length > 1 ? '-' + (i + 1) : ''}.${v.path.split('.').pop()}`,
        pct => { videoJob.text = `Downloading ${vids.length > 1 ? videoName(i, vids.length) + ' ' : ''}${pct}%`; paintVideoButton(); });
    }
    done();
  } catch (e) { toast(e.message, true); }
  videoJob.busy = false; paintVideoButton();
}

/**
 * "Share to Status" on the saree page, in two steps: pick colors or videos (never both together), then
 * download them beside the caption. [used] is told when something was downloaded or copied.
 */
function sareeStatusShare(s, used) {
  const vids = s.videos || [], here = vids.filter(v => v.onPhone);
  if (!s.photos.length && !vids.length) { toast('Add photos to this saree first', true); return; }
  const tiles = colorTiles(s), names = tiles.map(t => t.name), unpicked = new Set(), noVideo = new Set();
  const both = !!s.photos.length && !!vids.length;
  let video = !s.photos.length;
  let columns = localStorage.getItem('saayu.colorColumns') === '4' ? 4 : 6;
  const picked = () => new Set(names.filter(n => !unpicked.has(n)));
  const pickedVideos = () => here.filter(v => !noVideo.has(v.path));
  const photos = () => sharePhotos(s.photos, s.colors, picked());
  const count = (n, word) => `${n} ${word}${n === 1 ? '' : 's'}`;
  const sayVideo = v => videoName(vids.indexOf(v), vids.length);
  const ask = { kind: 'product', ids: [s.id] };
  const zip = t => `/api/status-zip?ids=${s.id}&ticks=${encodeURIComponent(tickQuery(t))}` +
    (ask.colors ? '&colors=' + encodeURIComponent(JSON.stringify(ask.colors)) : '') + logo.query();
  let box0 = null;
  const logo = logoControl({ items: () => [...new Set(photos())].slice(0, 60).map(p => ({ key: p, src: photoUrl(p), thumb: photoUrl(p, 200) })),
    changed: () => { const a = box0?.querySelector('[data-dl]'); if (a) a.href = zip(savedTicks('product', 'status')); } });
  // Nothing to choose: one photo of at most one color (or no colors at all), or one video and no photos.
  const skip = vids.length ? !s.photos.length && vids.length === 1 && here.length === 1
    : !tiles.length || (tiles.length === 1 && s.photos.length === 1);

  function wire(panel, changed) {
    const q = x => panel.querySelector(x), grid = q('.cgrid');
    const isOn = i => video ? !noVideo.has(here[i].path) : !unpicked.has(names[i]);
    // Marks and numbers are changed in place, so the grid keeps its scroll position.
    const mark = () => {
      grid.querySelectorAll('.cg-tile').forEach(b => { const on = isOn(Number(b.dataset.i)); b.classList.toggle('on', on); b.setAttribute('aria-pressed', String(on)); b.querySelector('b').textContent = on ? '\u2713' : ''; });
      const n = video ? pickedVideos().length : picked().size, of = video ? here.length : names.length;
      q('.cg-now').textContent = video ? (of ? `${n} of ${count(of, 'video')}` : '') : of ? `${n} of ${count(of, 'color')}` : '';
      changed();
    };
    const flip = i => { const set = video ? noVideo : unpicked, key = video ? here[i].path : names[i]; if (!set.delete(key)) set.add(key); mark(); };
    const draw = () => {
      q('h2').textContent = video ? 'Choose videos' : 'Choose photos';
      panel.querySelectorAll('[data-side]').forEach(b => b.setAttribute('aria-pressed', String((b.dataset.side === 'video') === video)));
      const items = video ? here : tiles;
      q('.cg-tools').hidden = !items.length;
      grid.style.gridTemplateColumns = `repeat(${items.length ? columns : 1},minmax(0,1fr))`;
      grid.innerHTML = video
        ? here.map((v, i) => `<div class="cg-cell"><button type="button" class="cg-tile" data-i="${i}"><span class="cg-pic">${videoThumb(v)}<span class="vdur">${fmtDur(v.durationMs)}</span><b></b></span><span class="cg-name">${esc(sayVideo(v))}</span></button></div>`).join('')
          || '<div class="mut" style="font-size:13px">The video is not on the phone. It was left out of the backup.</div>'
        : tiles.map((t, i) => `<div class="cg-cell"><button type="button" class="cg-tile" data-i="${i}"><span class="cg-pic">${t.photo ? `<img alt="" loading="lazy" src="${photoUrl(t.photo, 400)}">` : `<i class="cg-sw" style="background:${esc(t.hex || '#ddd')}"></i>`}<b></b></span><span class="cg-name">${esc(t.name)}</span></button>${t.photo ? `<button type="button" class="cg-exp" data-x-i="${i}" aria-label="See full photo of ${esc(t.name)}">${EXPAND_ICON}</button>` : ''}</div>`).join('')
          || `<div class="mut" style="font-size:13px">No colors saved. All ${count(s.photos.length, 'photo')} will be downloaded.</div>`;
      grid.querySelectorAll('.cg-tile').forEach(b => b.onclick = () => flip(Number(b.dataset.i)));
      grid.querySelectorAll('.cg-exp').forEach(b => b.onclick = () => colorViewer(tiles, tiles[b.dataset.xI], t => !unpicked.has(t.name), t => flip(tiles.indexOf(t))));
      panel.querySelectorAll('[data-cols]').forEach(b => b.setAttribute('aria-pressed', String(Number(b.dataset.cols) === columns)));
      mark();
    };
    panel.querySelectorAll('[data-side]').forEach(b => b.onclick = () => { video = b.dataset.side === 'video'; draw(); });
    panel.querySelectorAll('[data-cols]').forEach(b => b.onclick = () => { columns = Number(b.dataset.cols); localStorage.setItem('saayu.colorColumns', String(columns)); draw(); });
    q('[data-all]').onclick = () => { (video ? noVideo : unpicked).clear(); mark(); };
    q('[data-none]').onclick = () => { if (video) here.forEach(v => noVideo.add(v.path)); else names.forEach(n => unpicked.add(n)); mark(); };
    draw();
  }

  function blocker() {
    if (video) return !here.length ? 'The video is not on the phone' : pickedVideos().length ? '' : 'Pick at least one video';
    return names.length && !picked().size ? 'Pick at least one color' : '';
  }

  /** Step 2's pictures and download button, for what is ticked now. */
  function apply(box) {
    const chosen = picked(), out = box.querySelector('.cdl');
    // Videos are not tied to colors, so their caption names them all.
    if (!video && chosen.size < names.length) ask.colors = [...chosen]; else delete ask.colors;
    if (video) {
      const list = pickedVideos(), label = list.length === 1 ? 'Download video' : `Download ${list.length} videos`;
      out.innerHTML = `<div class="mut cdlnote">Videos are posted on their own, not with the photos. Download ${list.length === 1 ? 'the video' : 'the videos'} and copy the caption, then post in WhatsApp.</div>
        <div class="gal-thumbs cshots">${list.map(v => `<span class="thumb still">${videoThumb(v)}<span class="vdur">${vids.length > 1 ? sayVideo(v) : fmtDur(v.durationMs)}</span></span>`).join('')}</div>
        <button type="button" class="btn" data-dlv data-label="${label}">${label}</button>`;
      out.querySelector('[data-dlv]').onclick = () => downloadVideos(s, list, used);
      paintVideoButton();
    } else {
      const list = photos(), label = `Download ${count(list.length, 'photo')}`;
      out.innerHTML = `<div class="mut cdlnote">Original photos, without labels. The download also holds captions.txt as built from your ticks, not your typing. Download the photos and copy the caption, then post them in WhatsApp.</div>
        <div class="gal-thumbs cshots">${list.map(p => `<span class="thumb still"><img loading="lazy" src="${photoUrl(p, 200)}" alt=""></span>`).join('')}</div>
        ${list.length ? `<div class="lghost"></div><a class="btn" data-dl download href="${esc(zip(savedTicks('product', 'status')))}">${label}</a>` : '<div class="smsg warn">No photo goes with the ticked colors.</div>'}`;
      box0 = box;
      if (list.length) logo.mount(out.querySelector('.lghost'));
      out.querySelector('[data-dl]')?.addEventListener('click', () => setTimeout(used, 600));
    }
  }

  openComposer({
    ask, title: 'Share to Status', primary: 'copy', extra: '<div class="cdl"></div>', onUsed: used,
    onTicks: (t, box) => { const a = box.querySelector('[data-dl]'); if (a) a.href = zip(t); },
    pick: {
      panel: `<h2 class="h3" style="margin-bottom:2px"></h2><div class="mut" style="font-size:13px;margin-bottom:10px">${esc([s.name, s.code].filter(Boolean).join(' \u00B7 '))}</div>
        ${both ? '<div class="seg" role="group" aria-label="What to share"><button type="button" data-side="photos">Photos</button><button type="button" data-side="video">Video</button></div>' : ''}
        <div class="cg-bar"><span class="cg-now"></span><span class="cg-tools"><span class="seg">${[4, 6].map(n => `<button type="button" data-cols="${n}" aria-label="${n} columns">${gridIcon(n)}</button>`).join('')}</span><button type="button" class="linkbtn" data-all>All</button><button type="button" class="linkbtn" data-none>None</button></span></div>
        <div class="cgrid"></div>`,
      skip, wire, blocker, apply,
      nextLabel: () => `Next \u00B7 ${video ? count(pickedVideos().length, 'video') : count(photos().length, 'photo')}`,
    },
  });
}

/** The copy icon on Details: one tap, after the phone has checked the words are fit for a customer. */
function detailsCopy(button, id, text) {
  let found = null;
  const check = () => api('/api/compose/check', { method: 'POST', json: { kind: 'product', audience: 'customer', ids: [id], text: text || '' } }).then(r => { found = r.findings; button.disabled = false; });
  // The check is made beforehand, because a browser only lets the click itself copy.
  button.disabled = true;
  check().catch(e => { toast(e.message, true); });
  button.onclick = async () => {
    if (!text) { toast('No details to copy'); return; }
    const stop = found.find(f => f.block), warn = found[0];
    if (stop) { toast(`Not copied. ${stop.why} \u201C${stop.line}\u201D`, true); return; }
    if (!await copyText(text)) toast('Could not copy. Select the text and copy it by hand.', true);
    else toast(warn ? `Details copied. Check: ${warn.why}` : 'Details copied');
  };
}

/** The posted log under Share to Status: when it was posted, the "did you post it?" question, and the history. */
function postBoxHtml(posts, ask, hist, archived) {
  posts = posts || [];
  const head = `<div style="display:flex;align-items:center;gap:10px"><div style="flex:1"><div style="font-weight:700;font-size:14px">Posted to Status</div><div class="mut" style="font-size:13px">${posts.length ? `${posts.length} time${posts.length > 1 ? 's' : ''} &middot; last ${esc(fmtAt(posts[0].at))}` : 'Not posted yet'}</div></div>
    ${archived ? '' : '<button class="btn2" data-pyes style="height:34px;font-size:13px;padding:0 14px">Mark as posted now</button>'}</div>`;
  const q = ask && !archived ? `<div style="margin-top:12px;background:var(--blush);border-radius:12px;padding:12px 14px;display:flex;align-items:center;gap:10px;flex-wrap:wrap"><b style="flex:1;color:var(--plumd);font-size:14px">Did you post it to Status?</b><button class="btn" data-pyes style="height:34px;font-size:13px;padding:0 16px">Yes, posted</button><button class="btn2" data-pno style="height:34px;font-size:13px;padding:0 16px">Not yet</button></div>` : '';
  const hs = posts.length ? `<button data-phist style="background:none;border:0;color:var(--plum);font-weight:600;font-size:13px;cursor:pointer;padding:8px 0 0;font-family:inherit">${hist ? 'Hide history' : 'Show history'}</button>` : '';
  const list = hist ? `<div style="margin-top:6px">${posts.map(p => `<div style="display:flex;align-items:center;font-size:13px;padding:4px 0"><span style="flex:1">${esc(fmtAt(p.at))}</span><button data-prm="${p.id}" style="background:none;border:0;color:var(--bad);cursor:pointer;font-size:12px;font-family:inherit">Remove</button></div>`).join('')}</div>` : '';
  return head + q + hs + list;
}

/**
 * The color chips of a saree: one per exact color name, in the order of the photos, each with its photos.
 * Photos without a color name share one chip, so every photo stays reachable. Colors without a photo are
 * returned apart.
 */
function colorGroups(photos, colors) {
  const groups = [];
  photos.forEach((path, i) => {
    const mine = colors.filter(c => c.photoPath === path);
    (mine.length ? mine : [{ name: '', hex: '' }]).forEach(c => {
      let g = groups.find(x => x.name === c.name);
      if (!g) { g = { name: c.name, hex: c.hex, shots: [] }; groups.push(g); }
      if (!g.shots.includes(i)) g.shots.push(i);
    });
  });
  const shown = new Set(groups.map(g => g.name));
  return { groups, loose: [...new Set(colors.filter(c => !shown.has(c.name)).map(c => c.name))] };
}

async function detailPage(el, id) {
  let s, shot = 0, vid = null, askPosted = false, showHist = false, pick = null, rowAt = 0;
  const load = async () => { s = await api('/api/sarees/' + id); };
  try { await load(); } catch (e) { el.innerHTML = `<div class="card"><h2 class="h3">Saree not found</h2><p class="mut" style="margin:0 0 14px">It may have been deleted on the phone.</p><a class="btn2" href="#/sarees">Back to Catalogue</a></div>`; setTop({ crumb: '<a href="#/sarees" style="text-decoration:none">Catalogue</a>', title: 'Saree' }); return; }

  const draw = async () => {
    setTop({
      crumb: `<a href="#/sarees" style="text-decoration:none">Catalogue</a> / ${esc(s.code || s.name)}`, title: s.name,
      actions: `${s.archived ? '' : '<button class="btn" id="addCart">Add to cart</button>'}<a class="btn2" href="#/sarees/${id}/edit">Edit saree</a><button class="btn2" id="copyTo">Copy to another supplier</button><button class="btnq" id="del" style="color:var(--bad)">Delete</button>`,
    });
    const photoOf = c => s.photos.indexOf(c.photoPath);
    const names = i => [...new Set(s.colors.filter(c => c.photoPath === s.photos[i]).map(c => c.name))].join(', ');
    const uniqueColors = []; s.colors.forEach(c => { if (!uniqueColors.some(u => u.name === c.name && u.photoPath === c.photoPath)) uniqueColors.push(c); });
    const notesHtml = await markupHtml(s.notes);
    const msgHtml = await markupHtml(s.message);
    const { groups, loose } = colorGroups(s.photos, s.colors);
    // The chosen chip follows the shown photo (after zoom, or after a change on the phone).
    const chosen = () => groups.find(g => g.name === pick && g.shots.includes(shot)) || groups.find(g => g.shots.includes(shot));
    pick = chosen()?.name ?? null;
    const label = g => g.name || 'No color name';
    const vids = s.videos || [], here = vids.filter(v => v.onPhone);
    if (vid !== null && vid >= vids.length) vid = null;
    if (!s.photos.length && vids.length && vid === null) vid = 0;
    const sayVideo = v => videoName(vids.indexOf(v), vids.length);
    // A typed color with no color value shows its photo instead of nothing.
    const dot = g => g.hex ? swatch(g.hex) : g.name ? `<span class="sw"><img src="${photoUrl(s.photos[g.shots[0]], 200)}" alt=""></span>` : '';
    // What is being redrawn over: keep the row where it was, and the keyboard where it was.
    const oldRow = el.querySelector('.crow'); if (oldRow) rowAt = oldRow.scrollLeft;
    const hadFocus = !!document.activeElement?.closest?.('.crow');
    // Colors in one row above the photo, information on the right: the number of colors cannot move it.
    el.innerHTML = `<div class="sdetail"><div class="stack">
      ${s.archived ? `<div class="banner">${esc(s.wholesalerName)} is archived, so this saree cannot be shared or sold. <a href="#/wholesalers/${s.wholesalerId}"><b>Open the supplier &rsaquo;</b></a></div>` : ''}
      <section class="card">
        <div class="crowhead"><h2 class="h3" style="flex:1;margin:0">Colors${groups.length ? ` (${groups.length})` : ''}</h2>
          <button class="carrow" data-go="-1" aria-label="Scroll colors left" hidden>&#8249;</button><button class="carrow" data-go="1" aria-label="Scroll colors right" hidden>&#8250;</button></div>
        ${groups.length || vids.length ? `<div class="crow" role="group" aria-label="Colors and videos">${groups.map((g, i) => `<button class="cchip" data-chip="${i}" aria-pressed="${g.name === pick}">${dot(g)}<span>${esc(label(g))}</span></button>`).join('')}${vids.map((v, i) => `<button class="cchip" data-chip="${groups.length + i}" aria-pressed="false"><span class="sw vsw">${videoThumb(v)}</span><span>${videoName(i, vids.length)}</span></button>`).join('')}</div>` : '<div class="mut" style="font-size:13px">No photos yet.</div>'}
        <div class="gal-big">${s.photos.length || vids.length ? '' : noPhoto('')}</div>
        <div class="csel" aria-live="polite"></div>
        <div class="gal-thumbs"></div>
        ${loose.length ? `<div class="mut" style="font-size:13px;margin-top:12px">Also listed, with no photo of its own: ${loose.map(esc).join(', ')}</div>` : ''}</section></div>
      <div class="stack">
      <section class="card"><div style="display:flex;align-items:center;margin-bottom:6px"><span style="font-size:34px;font-weight:700;color:var(--plum);flex:1">${rupees(s.price)}</span>${statusPill(s.status)}</div>
        <div style="border-top:1px solid var(--line2);margin-top:8px;padding-top:6px"><div class="kv"><span>Supplier cost</span><span>${rupees(s.wholesalePrice)}</span></div><div class="kv"><span>Your margin</span><span>${rupees(s.margin)}</span></div><div class="kv"><span>Product code</span><span>${esc(s.code || '-')}</span></div><div class="kv"><span>Supplier</span><span>${esc(s.wholesalerName)}</span></div><div class="kv"><span>Added on</span><span>${addedOn(s.createdAt)}</span></div></div>
        <div style="display:flex;gap:8px;margin-top:10px;flex-wrap:wrap">${['AVAILABLE', 'SOLD_OUT', 'NOT_POSTED'].map(k => `<button class="chip${s.status === k ? '' : ' off'}" data-status="${k}" style="height:34px;font-size:13px">${STATUS[k][0]}</button>`).join('')}</div></section>
      <section class="card"><div style="display:flex;align-items:center;margin-bottom:8px"><h2 class="h3" style="margin:0;flex:1">Details</h2>${s.notes && !s.archived ? `<button class="icopy" id="cDet" title="Copy details" aria-label="Copy details">${COPY}</button>` : ''}</div><div class="mk" style="font-size:14px;line-height:1.6;overflow-wrap:anywhere">${notesHtml || '<span class="mut">No details.</span>'}</div></section>
      <section class="card"><h2 class="h3">${s.archived ? 'Posted to Status' : 'Share to Status'}</h2>
        ${s.archived ? '' : `<div class="mut" style="font-size:13px;line-height:1.5;margin-bottom:12px">Photos or a video with a caption of the name, code and details. Never the price. Download them and copy the caption, then post in WhatsApp.</div>
        <button class="btn" id="shareStatus" style="width:100%;justify-content:center">Share to Status</button>
        <button class="btn2" id="capCopy" style="width:100%;justify-content:center;margin-top:10px">Caption and copy</button>`}
        <div id="postBox" data-saree="${id}" style="margin-top:14px;border-top:1px solid var(--line2);padding-top:12px">${postBoxHtml(s.posts, askPosted, showHist, s.archived)}</div></section>
      ${s.archived ? '' : `<section class="card"><h2 class="h3">Message for customer</h2><div class="mk" style="background:var(--cream);border:1px solid var(--line);border-radius:12px;padding:14px;font-size:14px;line-height:1.55">${msgHtml}</div>
        <div style="display:flex;gap:10px;margin-top:12px;flex-wrap:wrap"><button class="btn2" id="cMsg">Copy message</button><button class="btn2" id="cTerms"${s.terms ? '' : ' disabled'}>Copy terms</button><button class="btn" id="cBoth">Copy message + terms</button></div>
        ${s.terms ? '' : '<div class="mut" style="font-size:12px;margin-top:8px">No terms saved yet. Add them in Message Templates.</div>'}</section>`}</div></div>`;
    const openZoom = () => {
      if (!s.photos.length) return;
      let i = shot, scale = 1, tx = 0, ty = 0, drag = null;
      const ov = document.createElement('div'); ov.className = 'zoomov';
      ov.innerHTML = `<div class="zoomtop"><span id="zName"></span><span style="flex:1"></span><button class="zbtn" id="zOut" title="Zoom out">&minus;</button><span id="zPct" style="min-width:48px;text-align:center"></span><button class="zbtn" id="zIn" title="Zoom in">+</button><button class="zbtn" id="zFit" style="width:auto;padding:0 12px">Fit</button><button class="zbtn" id="zX" title="Close (Esc)">&times;</button></div>
        <div class="zoomstage" id="zStage"><img id="zImg" alt="" draggable="false"></div>
        <button class="znav" id="zPrev" style="left:18px" title="Previous photo">&#8249;</button><button class="znav" id="zNext" style="right:18px" title="Next photo">&#8250;</button>
        <div class="zoombar" id="zBar"></div>`;
      document.body.appendChild(ov);
      const img = ov.querySelector('#zImg'), stage = ov.querySelector('#zStage');
      const apply = () => { img.style.transform = `translate(${tx}px,${ty}px) scale(${scale})`; ov.querySelector('#zPct').textContent = Math.round(scale * 100) + '%'; stage.style.cursor = scale > 1 ? 'grab' : 'zoom-in'; };
      const setScale = (v, cx, cy) => { v = Math.min(6, Math.max(1, v)); const r = stage.getBoundingClientRect(); const px = (cx ?? r.left + r.width / 2) - r.left - r.width / 2, py = (cy ?? r.top + r.height / 2) - r.top - r.height / 2; tx = px - (px - tx) * v / scale; ty = py - (py - ty) * v / scale; scale = v; if (scale === 1) { tx = 0; ty = 0; } apply(); };
      const show = n => {
        i = (n + s.photos.length) % s.photos.length; scale = 1; tx = 0; ty = 0; img.src = photoUrl(s.photos[i]); apply();
        ov.querySelector('#zName').textContent = `Photo ${i + 1} of ${s.photos.length}` + (names(i) ? ' \u00B7 ' + names(i) : '');
        ov.querySelector('#zBar').innerHTML = uniqueColors.map(c => `<button class="chip${c.photoPath === s.photos[i] ? '' : ' off'}" data-zc="${esc(c.photoPath)}">${swatch(c.hex)}${esc(c.name)}</button>`).join('') || '<span style="color:#cbb">No colors yet</span>';
        ov.querySelectorAll('[data-zc]').forEach(b => b.onclick = () => { const k = s.photos.indexOf(b.dataset.zc); if (k >= 0) show(k); });
      };
      const close = () => { document.removeEventListener('keydown', key); ov.remove(); shot = i; draw(); };
      const key = e => { if (e.key === 'Escape') close(); else if (e.key === 'ArrowLeft') show(i - 1); else if (e.key === 'ArrowRight') show(i + 1); else if (e.key === '+' || e.key === '=') setScale(scale * 1.4); else if (e.key === '-') setScale(scale / 1.4); };
      document.addEventListener('keydown', key);
      ov.querySelector('#zX').onclick = close; ov.querySelector('#zPrev').onclick = () => show(i - 1); ov.querySelector('#zNext').onclick = () => show(i + 1);
      ov.querySelector('#zIn').onclick = () => setScale(scale * 1.4); ov.querySelector('#zOut').onclick = () => setScale(scale / 1.4); ov.querySelector('#zFit').onclick = () => setScale(1);
      stage.addEventListener('wheel', e => { e.preventDefault(); setScale(scale * (e.deltaY < 0 ? 1.15 : 1 / 1.15), e.clientX, e.clientY); }, { passive: false });
      stage.ondblclick = e => setScale(scale > 1 ? 1 : 2.5, e.clientX, e.clientY);
      stage.onmousedown = e => { if (scale > 1) { drag = { x: e.clientX - tx, y: e.clientY - ty }; stage.style.cursor = 'grabbing'; e.preventDefault(); } };
      window.addEventListener('mousemove', e => { if (drag) { tx = e.clientX - drag.x; ty = e.clientY - drag.y; apply(); } });
      window.addEventListener('mouseup', () => { drag = null; if (ov.isConnected) apply(); });
      show(i);
    };
    const row = el.querySelector('.crow'), chips = [...el.querySelectorAll('[data-chip]')], arrows = [...el.querySelectorAll('[data-go]')];
    // Changing the color or photo updates in place, so the row does not jump and focus is not lost.
    const paint = () => {
      const g = chosen();
      chips.forEach((b, i) => b.setAttribute('aria-pressed', String(vid === null ? groups[i] === g : i === groups.length + vid)));
      const big = el.querySelector('.gal-big');
      if (vid !== null) {
        const v = vids[vid];
        big.innerHTML = v.onPhone ? `<video controls preload="metadata"${v.thumbPath ? ` poster="/video-thumb?p=${encodeURIComponent(v.thumbPath)}"` : ''} src="/video?p=${encodeURIComponent(v.path)}"></video>` : '<div class="gone">This video is not on the phone.<br>It was left out of the backup.</div>';
        big.style.cursor = ''; big.title = '';
        el.querySelector('.csel').innerHTML = `<b>${sayVideo(v)}</b> <span class="mut">${fmtDur(v.durationMs)}</span>`;
        el.querySelector('.gal-thumbs').innerHTML = '';
        return;
      }
      if (!g) return;
      if (!big.querySelector('img')) big.innerHTML = '<img alt="">';
      big.style.cursor = 'zoom-in'; big.title = 'Click to open full screen';
      const img = big.querySelector('img');
      img.src = photoUrl(s.photos[shot], 900); img.alt = label(g);
      el.querySelector('.csel').innerHTML = `<b>${esc(label(g))}</b> <span class="mut">${groups.indexOf(g) + 1} of ${groups.length}</span>`;
      const box = el.querySelector('.gal-thumbs');
      box.innerHTML = g.shots.length > 1 ? g.shots.map((i, n) => `<button class="thumb${i === shot ? ' on' : ''}" data-shot="${i}" aria-pressed="${i === shot}" aria-label="${esc(label(g))}, photo ${n + 1} of ${g.shots.length}"><img src="${photoUrl(s.photos[i], 200)}" alt=""></button>`).join('') : '';
      box.querySelectorAll('[data-shot]').forEach(t => t.onclick = () => { shot = Number(t.dataset.shot); paint(); box.querySelector(`[data-shot="${shot}"]`).focus(); });
    };
    const reveal = b => {
      const c = b.getBoundingClientRect(), r = row.getBoundingClientRect();
      if (c.left < r.left || c.right > r.right) row.scrollLeft += c.left - r.left - (r.width - c.width) / 2;
    };
    const choose = i => { if (i >= groups.length) { if (vid === i - groups.length) return; vid = i - groups.length; paint(); reveal(chips[i]); return; } vid = null; const g = groups[i]; pick = g.name; shot = g.shots[0]; paint(); reveal(chips[i]); };
    chips.forEach((b, i) => {
      b.onclick = () => choose(i);
      b.onkeydown = e => {
        const to = { ArrowLeft: i - 1, ArrowRight: i + 1, Home: 0, End: chips.length - 1 }[e.key];
        if (to === undefined) return;
        e.preventDefault();
        const n = Math.max(0, Math.min(chips.length - 1, to));
        chips[n].focus({ preventScroll: true }); choose(n);
      };
    });
    if (row) {
      // The arrow buttons appear only when the row does not fit.
      const fit = () => arrows.forEach(a => { a.hidden = row.scrollWidth <= row.clientWidth + 1; });
      arrows.forEach(a => a.onclick = () => row.scrollBy({ left: Number(a.dataset.go) * row.clientWidth * 0.8, behavior: 'smooth' }));
      new ResizeObserver(fit).observe(row);
      fit();
      row.scrollLeft = rowAt;
      const on = chips.find(b => b.getAttribute('aria-pressed') === 'true');
      if (on) { reveal(on); if (hadFocus) on.focus({ preventScroll: true }); }
      paint();
    }
    el.querySelector('.gal-big').onclick = () => { if (vid === null) openZoom(); };
    const redrawPost = () => { el.querySelector('#postBox').innerHTML = postBoxHtml(s.posts, askPosted, showHist, s.archived); bindPost(); };
    const bindPost = () => {
      const pb = el.querySelector('#postBox');
      const logIt = async () => { try { const r = await api(`/api/sarees/${id}/posted`, { method: 'POST' }); askPosted = false; await load(); toast('Saved in the posted log'); await draw(); } catch (e) { toast(e.message, true); } };
      pb.querySelectorAll('[data-pyes]').forEach(b => b.onclick = logIt);
      pb.querySelectorAll('[data-pno]').forEach(b => b.onclick = () => { askPosted = false; redrawPost(); });
      pb.querySelectorAll('[data-phist]').forEach(b => b.onclick = () => { showHist = !showHist; redrawPost(); });
      pb.querySelectorAll('[data-prm]').forEach(b => b.onclick = async () => { try { await api(`/api/sarees/${id}/posts/${b.dataset.prm}`, { method: 'DELETE' }); await load(); await draw(); } catch (e) { toast(e.message, true); } });
    };
    bindPost();
    // WhatsApp cannot tell us whether it was posted, so ask after the photos or caption were taken.
    // The download may finish after the page was left.
    const askNow = () => { if (!askPosted && el.querySelector(`#postBox[data-saree="${id}"]`)) { askPosted = true; redrawPost(); } };
    const on = (sel, fn) => { const b = el.querySelector(sel); if (b) b.onclick = fn; };
    on('#shareStatus', () => sareeStatusShare(s, askNow));
    el.querySelectorAll('[data-status]').forEach(b => b.onclick = async () => { try { await api(`/api/sarees/${id}/status`, { method: 'POST', json: { status: b.dataset.status } }); await load(); await draw(); } catch (e) { toast(e.message, true); } });
    on('#capCopy', () => openComposer({ ask: { kind: 'product', ids: [id] }, title: 'Caption for Status', intro: 'Post the downloaded photos or video with this caption.', primary: 'copy', onUsed: askNow }));
    const cDet = el.querySelector('#cDet'); if (cDet) detailsCopy(cDet, id, s.details);
    const reply = variant => openComposer({ ask: { kind: 'priceReply', ids: [id] }, title: 'Message for customer', primary: 'copy', variant });
    on('#cMsg', () => reply('msg'));
    on('#cTerms', () => reply('terms'));
    on('#cBoth', () => reply('both'));
    document.getElementById('del').onclick = async () => {
      if (!await confirmBox('Delete this saree?', `${s.name} and its photos will be removed from the phone. This cannot be undone.`, 'Delete', true)) return;
      try { await api('/api/sarees/' + id, { method: 'DELETE' }); toast('Saree deleted'); location.hash = '#/sarees'; } catch (e) { toast(e.message, true); }
    };
    document.getElementById('copyTo').onclick = () => copyDialog(s);
    const add = document.getElementById('addCart'); if (add) add.onclick = () => addToCartDialog(s);
  };
  await draw();
  pages.sarees.refresh = async () => {
    try { await load(); if (shot >= s.photos.length) shot = 0; await draw(); }
    catch (e) { if (e.status === 404) { toast('This saree was deleted', true); location.hash = '#/sarees'; } }
  };
}

async function copyDialog(s) {
  const others = (await wholesalers(true)).filter(w => w.id !== s.wholesalerId);
  if (!others.length) { toast('Add another supplier first (Suppliers page).', true); return; }
  const m = modal(`<h2 class="h3" style="margin-bottom:4px">Copy to another supplier</h2><div class="mut" style="font-size:13px;margin-bottom:14px">The photos are copied, so each saree keeps its own. Prices start fresh for the new supplier.</div>
    <label class="lbl">Supplier</label><select class="inp" id="cw">${others.map(w => `<option value="${w.id}" data-m="${w.defaultMargin}">${esc(w.name)}</option>`).join('')}</select>
    <label class="lbl" style="margin-top:12px">Saree name</label><input class="inp" id="cn" value="${esc(s.name)}">
    <div style="display:grid;grid-template-columns:1fr 1fr 1fr;gap:12px;margin-top:12px"><div><label class="lbl">Code</label><input class="inp" id="cc" value="${esc(s.code)}"></div><div><label class="lbl">Supplier cost &#8377;</label><input class="inp" id="cp" inputmode="numeric"></div><div><label class="lbl">Your margin &#8377;</label><input class="inp" id="cm" inputmode="numeric" value="${others[0].defaultMargin}"></div></div>
    <div class="err" id="ce"></div><div class="row-end" style="margin-top:18px"><button class="btnq" id="cx">Cancel</button><button class="btn" id="cs">Copy saree</button></div>`, { width: 520 });
  const q = i => m.el.querySelector(i);
  q('#cw').onchange = e => { q('#cm').value = e.target.selectedOptions[0].dataset.m; };
  q('#cx').onclick = m.close;
  q('#cs').onclick = async () => {
    try {
      const r = await api(`/api/sarees/${s.id}/copy`, { method: 'POST', json: { wholesalerId: Number(q('#cw').value), name: q('#cn').value, code: q('#cc').value, price: Number(q('#cp').value) || 0, margin: Number(q('#cm').value) || 0 } });
      m.close(); toast('Copied'); location.hash = '#/sarees/' + r.id;
    } catch (e) { q('#ce').textContent = e.message; }
  };
  q('#cp').focus();
}

/* =========================== ADD / EDIT =========================== */
async function formPage(el, id) {
  const whs = [...await wholesalers(true)];
  if (!whs.length && !id) { el.innerHTML = '<div class="card"><h2 class="h3">Add a supplier first</h2><p class="mut" style="margin:0">Add one on the phone (or the Suppliers page), then come back.</p></div>'; setTop({ title: 'New saree' }); return; }
  const colorList = (await api('/api/colors')).colors;
  const f = { id, rev: '', wholesalerId: 0, name: '', code: '', price: '', margin: '', status: 'NOT_POSTED', notes: '', photos: [], videos: [], colors: [], sugg: {}, replaced: {}, news: new Set(), newVideos: new Set() };
  let supplierLocked = false;
  let inOrders = false, marginTouched = false, dirty = false, shot = 0, busy = 0, vidBusy = 0, uploading = [], saving = false, saveError = '', fromMessage = false;
  if (id) {
    let d;
    try { d = await api('/api/sarees/' + id); } catch (e) { el.innerHTML = '<div class="card"><h2 class="h3">Saree not found</h2><a class="btn2" href="#/sarees">Back to Catalogue</a></div>'; setTop({ title: 'Edit saree' }); return; }
    inOrders = !!d.inOrders;
    supplierLocked = inOrders;
    Object.assign(f, { rev: d.rev, wholesalerId: d.wholesalerId, name: d.name, code: d.code, price: String(d.wholesalePrice), margin: String(d.margin), status: d.status, notes: d.notes, photos: d.photos, videos: d.videos || [], colors: d.colors.map(c => ({ name: c.name, hex: c.hex, source: c.source, photoPath: c.photoPath })) });
    marginTouched = true;
    // Its wholesaler may be archived: still name it rather than showing another.
    if (!whs.some(w => w.id === d.wholesalerId)) whs.unshift({ id: d.wholesalerId, name: `${d.wholesalerName} (archived)`, defaultMargin: d.margin });
  } else {
    const wh = whs.find(w => w.id === list.addWh) || whs.find(w => w.id === store.wholesaler) || whs[0];
    list.addWh = 0;
    f.wholesalerId = wh.id; f.margin = String(wh.defaultMargin);
  }
  const wname = () => (whs.find(w => w.id === f.wholesalerId) || {}).name || '';
  const chosenFor = p => f.colors.filter(c => c.photoPath === p);
  const markDirty = () => { dirty = true; };

  const drawTop = () => setTop({
    crumb: `<a href="#/sarees" style="text-decoration:none">Catalogue</a> / ${id ? 'Edit saree' : 'New saree'}`, title: id ? 'Edit saree' : 'New saree',
    actions: `${supplierLocked ? `<span class="pill" title="This saree has orders, so its supplier cannot be changed. Use Copy to another supplier.">${esc(wname())} &middot; Locked</span>` : whs.length > 1 ? `<select class="pill" id="fw" aria-label="Supplier">${whs.map(w => `<option value="${w.id}"${w.id === f.wholesalerId ? ' selected' : ''}>${esc(w.name)}</option>`).join('')}</select>` : `<span class="pill">${esc(wname())}</span>`}
      <a class="btnq" href="#/sarees${id ? '/' + id : ''}" id="cancel">Cancel</a>${id ? '' : '<button class="btn2" id="saveNext">Save and add next</button>'}<button class="btn" id="save">${id ? 'Save changes' : 'Save saree'}</button>`,
  });

  el.innerHTML = `<div id="banner"></div><div class="two"><div class="stack">
    <section class="card" id="cPhotos"></section><section class="card" id="cVideos"></section><section class="card" id="cColors"></section>
    <section class="card"><h2 class="h3">Details for customers</h2>
      <textarea class="inp" id="notes" aria-label="Details for customers" placeholder="Fabric, work, blouse... Shown to customers. Lines with a price are left out of the Status caption."></textarea></section></div>
    <div class="stack">
    <section class="card"><h2 class="h3">Details</h2><div style="display:grid;grid-template-columns:minmax(0,1fr) 120px;gap:14px"><div><label class="lbl">Saree name</label><input class="inp" id="name"></div><div><label class="lbl">Code</label><input class="inp" id="code"></div></div>
      <label class="lbl" style="margin-top:14px">Status</label><div style="display:flex;gap:8px" id="status"></div></section>
    <section class="card"><h2 class="h3">Price</h2><div style="display:grid;grid-template-columns:1fr 1fr;gap:14px"><div><label class="lbl">Supplier cost &#8377;</label><input class="inp" id="price" inputmode="numeric"></div><div><label class="lbl">Your margin &#8377;</label><input class="inp" id="margin" inputmode="numeric"></div></div>
      <div style="margin-top:14px;background:var(--blush);border-radius:12px;padding:14px 18px;display:flex;align-items:center"><span style="font-weight:600;color:var(--plumd);flex:1">Selling price</span><span id="sell" style="font-size:28px;font-weight:700;color:var(--plumd)"></span></div></section>
    <section class="card" id="cReady" style="position:sticky;top:0"></section></div></div>`;
  const $ = s => el.querySelector(s);
  $('#name').value = f.name; $('#code').value = f.code; $('#price').value = f.price; $('#margin').value = f.margin; $('#notes').value = f.notes;
  richEditor($('#notes'));

  const sellPrice = () => { const p = parseInt(f.price, 10); return isNaN(p) ? null : p + (parseInt(f.margin, 10) || 0); };
  const drawSell = () => { const v = sellPrice(); $('#sell').textContent = v === null ? '-' : rupees(v); };
  const drawStatus = () => { $('#status').innerHTML = ['AVAILABLE', 'SOLD_OUT', 'NOT_POSTED'].map(k => `<button class="chip${f.status === k ? '' : ' off'}" data-s="${k}">${STATUS[k][0]}</button>`).join(''); $('#status').querySelectorAll('[data-s]').forEach(b => b.onclick = () => { f.status = b.dataset.s; markDirty(); drawStatus(); }); };

  const drawReady = () => {
    const missing = f.photos.filter(p => !chosenFor(p).length).length;
    const items = [
      [f.photos.length > 0, f.photos.length ? `${f.photos.length} photo${f.photos.length > 1 ? 's' : ''}, cover chosen` : 'No photos yet'],
      [!missing && f.photos.length > 0, missing ? `${missing} photo${missing > 1 ? 's have' : ' has'} no color yet` : 'Colors set for every photo'],
      [f.name.trim() !== '', f.name.trim() ? 'Name entered' : 'Enter the saree name'],
      [sellPrice() !== null, sellPrice() !== null ? 'Price and margin filled' : 'Enter the supplier cost'],
    ];
    $('#cReady').innerHTML = `<h2 class="h3">Ready to save</h2><div style="display:flex;flex-direction:column;gap:10px">${items.map(([ok, t]) => `<div class="check${ok ? '' : ' todo'}"><span class="o">${ok ? TICK : ''}</span>${esc(t)}</div>`).join('')}</div>
      <div class="mut" style="font-size:12px;margin-top:10px">Saved to the phone when you click Save.</div>${saveError ? `<div class="err" style="font-size:14px;margin-top:10px">${esc(saveError)}</div>` : ''}`;
  };

  const drawPhotos = () => {
    const big = f.photos[shot];
    $('#cPhotos').innerHTML = `<div style="display:flex;align-items:baseline;gap:12px;margin-bottom:14px"><h2 class="h3" style="margin:0">Photos (${f.photos.length})</h2><span class="mut" style="font-size:13px;flex:1">The first photo is the cover shown on the list.</span></div>
      <div style="display:flex;gap:20px"><div><div class="cover">${big ? `<img src="${photoUrl(big, 700)}" alt="">` : noPhoto('')}${shot === 0 && big ? '<span style="position:absolute;left:14px;top:14px;background:var(--fill);color:#fff;font-size:12px;font-weight:700;border-radius:12px;padding:3px 10px">Cover</span>' : ''}${big ? '<button class="xbtn" data-rm title="Remove photo">&times;</button>' : ''}</div>
        ${big ? `<div style="display:flex;gap:8px;margin-top:10px;justify-content:center"><button class="btn2" data-mv="-1" style="height:34px;padding:0 14px"${shot === 0 ? ' disabled' : ''}>&lsaquo; Earlier</button><button class="btn2" data-cover style="height:34px;padding:0 14px"${shot === 0 ? ' disabled' : ''}>Make cover</button><button class="btn2" data-mv="1" style="height:34px;padding:0 14px"${shot === f.photos.length - 1 ? ' disabled' : ''}>Later &rsaquo;</button></div><div style="text-align:center;margin-top:8px"><button class="btn2" data-rp style="height:34px;padding:0 14px">Replace photo</button><input type="file" id="rfile" accept="image/*" hidden></div>` : ''}</div>
        <div style="flex:1;min-width:0;display:flex;flex-direction:column;gap:12px"><div style="display:flex;gap:10px;flex-wrap:wrap">${f.photos.map((p, i) => `<div class="thumb${i === shot ? ' on' : ''}" data-i="${i}"><img src="${photoUrl(p, 200)}" alt=""></div>`).join('')}</div>
          <div class="drop" id="drop"><b style="color:var(--plumd);font-size:14px">${busy ? 'Uploading ' + busy + ' photo' + (busy > 1 ? 's' : '') + '...' : 'Drop photos here'}</b><br>${busy ? 'Please wait' : 'or click to browse'}</div><input type="file" id="file" accept="image/*" multiple hidden>
          <div class="mut" style="font-size:13px;line-height:1.5">Each photo keeps its own colors, so a customer asking for Teal sees the Teal photo.</div></div></div>`;
    const drop = $('#drop'), file = $('#file');
    drop.onclick = () => file.click();
    file.onchange = () => { addFiles([...file.files]); file.value = ''; };
    drop.ondragover = e => { e.preventDefault(); drop.classList.add('over'); };
    drop.ondragleave = () => drop.classList.remove('over');
    drop.ondrop = e => { e.preventDefault(); drop.classList.remove('over'); addFiles([...e.dataTransfer.files]); };
    $('#cPhotos').querySelectorAll('[data-i]').forEach(t => t.onclick = () => { shot = Number(t.dataset.i); drawPhotos(); });
    const rp = $('#cPhotos [data-rp]'), rfile = $('#rfile');
    if (rp) {
      rp.onclick = () => rfile.click();
      rfile.onchange = () => { const file = rfile.files[0]; rfile.value = ''; if (file) replacePhoto(f.photos[shot], file); };
    }
    const rm = $('#cPhotos [data-rm]'); if (rm) rm.onclick = () => removePhoto(shot);
    const cv = $('#cPhotos [data-cover]'); if (cv) cv.onclick = () => movePhoto(shot, 0);
    $('#cPhotos').querySelectorAll('[data-mv]').forEach(b => b.onclick = () => movePhoto(shot, shot + Number(b.dataset.mv)));
  };

  const movePhoto = (from, to) => { const [p] = f.photos.splice(from, 1); f.photos.splice(to, 0, p); shot = to; markDirty(); drawPhotos(); drawReady(); };
  const removePhoto = p => {
    const path = f.photos[p];
    f.photos.splice(p, 1); f.colors = f.colors.filter(c => c.photoPath !== path); delete f.sugg[path];
    if (f.news.has(path)) { f.news.delete(path); api('/api/upload/discard', { method: 'POST', json: { path } }).catch(() => {}); }
    shot = Math.max(0, Math.min(shot, f.photos.length - 1));
    markDirty(); drawPhotos(); drawColors(); drawReady();
  };
  const addColor = c => { if (!f.colors.some(x => x.name.toLowerCase() === c.name.toLowerCase() && x.photoPath === c.photoPath)) f.colors.push(c); };
  const setSugg = (path, list) => { f.sugg[path] = list; list.forEach(s => { if (s.chosen) addColor({ name: s.name, hex: s.hex, source: 'SUGGESTED', photoPath: path }); }); };

  async function addFiles(files) {
    const imgs = files.filter(x => x.type.startsWith('image/') || /\.(jpe?g|png|webp|heic|heif)$/i.test(x.name));
    if (files.length - imgs.length) toast(`${files.length - imgs.length} file(s) skipped: not photos`, true);
    busy += imgs.length; drawPhotos();
    for (const file of imgs) {
      try {
        if (file.size > 19 * 1024 * 1024) throw new Error(`${file.name} is too big (over 19 MB)`);
        const r = await api('/api/upload/photo', { method: 'POST', body: file });
        f.photos.push(r.path); f.news.add(r.path); setSugg(r.path, r.colors); markDirty(); shot = f.photos.length - 1;
      } catch (e) { toast(e.message, true); }
      busy--; drawPhotos(); drawColors(); drawReady();
    }
  }

  // ----- replace: the new picture takes the old one's place and colors; the phone deletes the old file on save -----
  const discard = path => api('/api/upload/discard', { method: 'POST', json: { path } }).catch(() => {});
  async function replacePhoto(old, file) {
    if (file.size > 19 * 1024 * 1024) { toast(`${file.name} is too big (over 19 MB)`, true); return; }
    let r;
    busy++; drawPhotos();
    try { r = await api('/api/upload/photo', { method: 'POST', body: file }); } catch (e) { toast(e.message, true); }
    busy--; drawPhotos();
    if (!r) return;
    const side = (label, path) => `<div style="flex:1;min-width:0;text-align:center"><img src="${photoUrl(path, 700)}" alt="${label}" style="width:100%;height:300px;object-fit:contain;background:var(--blush);border-radius:12px"><div class="mut" style="font-size:12px">${label}</div></div>`;
    const yes = await new Promise(resolve => {
      let ok = false;
      const d = modal(`<h2 class="h3">Replace photo?</h2><div style="display:flex;gap:12px">${side('Before', old)}${side('After', r.path)}</div>
        <p style="font-size:13px">Colors, cover and position stay the same. The old photo is removed when you save.</p>
        ${inOrders && !f.news.has(old) ? '<p style="font-size:13px;font-weight:600;color:var(--warn-ink)">Past and current orders of this saree in this color will show the new photo.</p>' : ''}
        <div style="display:flex;gap:10px;justify-content:flex-end"><button class="btnq" data-no>Cancel</button><button class="btn" data-yes>Replace</button></div>`, { width: 560, onClose: () => resolve(ok) });
      d.el.querySelector('[data-no]').onclick = d.close;
      d.el.querySelector('[data-yes]').onclick = () => { ok = true; d.close(); };
    });
    const at = f.photos.indexOf(old);
    if (!yes || at < 0 || !document.getElementById('cPhotos')) { discard(r.path); return; }
    f.photos[at] = r.path; f.news.add(r.path);
    // Order and cart lines follow from the saved photo, also after a second swap.
    const from = Object.keys(f.replaced).find(k => f.replaced[k] === old) || old;
    f.replaced[from] = r.path;
    f.colors = f.colors.map(c => c.photoPath === old ? { ...c, photoPath: r.path } : c);
    delete f.sugg[old];
    f.sugg[r.path] = r.colors; // offered only: the labels stay as they were
    if (f.news.delete(old)) discard(old);
    shot = at; markDirty(); drawPhotos(); drawColors(); drawReady();
  }

  // ----- videos: cut into 8 MB parts so a long video never has to fit in memory on the phone -----
  const fmtSize = b => b >= 1048576 ? (b / 1048576).toFixed(1) + ' MB' : Math.round(b / 1024) + ' KB';
  const drawVideos = () => {
    $('#cVideos').innerHTML = `<div style="display:flex;align-items:baseline;gap:12px;margin-bottom:14px"><h2 class="h3" style="margin:0">Videos (${f.videos.length})</h2><span class="mut" style="font-size:13px;flex:1">Videos are kept as they are, with no compression.</span></div>
      <div style="display:flex;gap:14px;flex-wrap:wrap;align-items:flex-start">
      ${f.videos.map((v, i) => `<div style="width:150px"><div class="vthumb">${v.thumbPath ? `<img src="/video-thumb?p=${encodeURIComponent(v.thumbPath)}" alt="">` : ''}<span class="vdur">${f.videos.length > 1 ? videoName(i, f.videos.length) + ' \u00B7 ' : ''}${fmtDur(v.durationMs)}</span><button class="xbtn" data-rmv="${i}" title="Remove video">&times;</button></div><div class="mut" style="font-size:12px;margin-top:4px">${fmtSize(v.sizeBytes)}</div></div>`).join('')}
      ${uploading.map(u => `<div style="width:150px"><div class="vthumb" style="display:flex;align-items:center;justify-content:center"><b style="color:var(--plumd)">${u.pct}%</b></div><div class="mut" style="font-size:12px;margin-top:4px;word-break:break-all">${esc(u.name)}</div></div>`).join('')}
      <div class="drop" id="vdrop" style="width:150px;height:96px;display:flex;flex-direction:column;align-items:center;justify-content:center;box-sizing:border-box"><b style="color:var(--plumd);font-size:14px">+ Add videos</b><span style="font-size:12px">MP4 or MOV</span></div><input type="file" id="vfile" accept="video/*" multiple hidden></div>`;
    const vf = $('#vfile'), vd = $('#vdrop');
    vd.onclick = () => vf.click();
    vf.onchange = () => { addVideos([...vf.files]); vf.value = ''; };
    vd.ondragover = e => { e.preventDefault(); vd.classList.add('over'); };
    vd.ondragleave = () => vd.classList.remove('over');
    vd.ondrop = e => { e.preventDefault(); vd.classList.remove('over'); addVideos([...e.dataTransfer.files]); };
    $('#cVideos').querySelectorAll('[data-rmv]').forEach(b => b.onclick = () => {
      const [v] = f.videos.splice(Number(b.dataset.rmv), 1);
      if (f.newVideos.has(v.path)) { f.newVideos.delete(v.path); api('/api/upload/discard', { method: 'POST', json: { path: v.path } }).catch(() => {}); }
      markDirty(); drawVideos();
    });
  };
  async function addVideos(files) {
    const vids = files.filter(x => x.type.startsWith('video/') || /\.(mp4|mov|m4v|webm|3gp|mkv)$/i.test(x.name));
    if (files.length - vids.length) toast(`${files.length - vids.length} file(s) skipped: not videos`, true);
    for (const file of vids) {
      const u = { name: file.name, pct: 0 }; uploading.push(u); vidBusy++; drawVideos();
      const uid = crypto.randomUUID(), PART = 8 * 1024 * 1024;
      try {
        if (file.size > 500 * 1024 * 1024) throw new Error(`${file.name} is too big (over 500 MB)`);
        const parts = Math.max(1, Math.ceil(file.size / PART));
        for (let n = 0; n < parts; n++) {
          await api(`/api/upload/video-part?id=${uid}&n=${n}`, { method: 'POST', body: file.slice(n * PART, Math.min(file.size, (n + 1) * PART)) });
          u.pct = Math.round((n + 1) * 100 / parts); drawVideos();
        }
        const ext = (file.name.match(/\.([A-Za-z0-9]+)$/) || [, 'mp4'])[1].toLowerCase();
        const v = await api('/api/upload/video-finish', { method: 'POST', json: { id: uid, size: file.size, ext } });
        f.videos.push(v); f.newVideos.add(v.path); markDirty();
      } catch (e) { toast(e.message, true); api('/api/upload/video-abort', { method: 'POST', json: { id: uid } }).catch(() => {}); }
      uploading = uploading.filter(x => x !== u); vidBusy--; drawVideos();
    }
  }

  const drawColors = () => {
    const rows = f.photos.map(p => {
      const chosen = chosenFor(p), sug = (f.sugg[p] || []).filter(s => !chosen.some(c => c.name.toLowerCase() === s.name.toLowerCase()));
      return colorRow(`<img src="${photoUrl(p, 160)}" alt="">`, p, chosen, sug);
    }).join('');
    $('#cColors').innerHTML = `<div style="display:flex;align-items:center;margin-bottom:14px"><h2 class="h3" style="margin:0;flex:1">Colors</h2><span style="font-size:13px;font-weight:600;color:var(--plum)">&#10022; Detected from photos</span></div>
      <div class="crow">${rows || ''}${colorRow('<div style="width:67px;font-size:12px;font-weight:700;color:var(--mut);line-height:1.2">Whole saree</div>', '', chosenFor(''), [])}</div>
      <datalist id="colorNames">${colorList.map(c => `<option value="${esc(c.name)}">`).join('')}</datalist>`;
    $('#cColors').querySelectorAll('[data-rmc]').forEach(b => b.onclick = () => { const [p, n] = JSON.parse(b.dataset.rmc); f.colors = f.colors.filter(c => !(c.photoPath === p && c.name === n)); markDirty(); drawColors(); drawReady(); });
    $('#cColors').querySelectorAll('[data-add]').forEach(b => b.onclick = () => { const [p, n] = JSON.parse(b.dataset.add); const s = (f.sugg[p] || []).find(x => x.name === n); if (s) addColor({ name: s.name, hex: s.hex, source: 'SUGGESTED', photoPath: p }); markDirty(); drawColors(); drawReady(); });
    $('#cColors').querySelectorAll('[data-type]').forEach(inp => {
      const commit = () => { const name = inp.value.trim(); if (!name) return; const known = colorList.find(c => c.name.toLowerCase() === name.toLowerCase()); addColor({ name: known ? known.name : name, hex: known ? known.hex : '', source: 'TYPED', photoPath: inp.dataset.type }); markDirty(); drawColors(); drawReady(); };
      inp.onkeydown = e => { if (e.key === 'Enter') { e.preventDefault(); commit(); } };
      inp.onchange = commit;
    });
  };
  const colorRow = (lead, p, chosen, sug) => `<div>${lead}</div><div style="display:flex;gap:8px;flex-wrap:wrap;align-items:center">
    ${chosen.map(c => `<span class="chip">${swatch(c.hex)}${esc(c.name)} <span class="x" data-rmc='${esc(JSON.stringify([p, c.name]))}' style="cursor:pointer" title="Remove">&times;</span></span>`).join('')}
    ${sug.map(s => `<button class="chip sug" data-add='${esc(JSON.stringify([p, s.name]))}'>${swatch(s.hex)}${esc(s.name)} +</button>`).join('')}
    ${!chosen.length && !sug.length ? '<span class="mut" style="font-size:13px">No color yet</span>' : ''}
    <input class="inp" data-type="${esc(p)}" list="colorNames" placeholder="Type a color" style="width:150px;height:36px;border-radius:18px"></div>`;

  // ----- inputs -----
  $('#name').oninput = e => { f.name = e.target.value; markDirty(); drawReady(); };
  $('#code').oninput = e => { f.code = e.target.value; markDirty(); };
  $('#price').oninput = e => { f.price = e.target.value.replace(/[^\d-]/g, ''); markDirty(); drawSell(); drawReady(); };
  $('#margin').oninput = e => { f.margin = e.target.value.replace(/[^\d-]/g, ''); marginTouched = true; markDirty(); drawSell(); };
  $('#notes').oninput = e => { f.notes = e.target.value; markDirty(); };
  const bindTop = () => {
    const fw = document.getElementById('fw');
    if (fw) fw.onchange = e => {
      f.wholesalerId = Number(e.target.value); markDirty();
      if (!id && !marginTouched) { f.margin = String((whs.find(w => w.id === f.wholesalerId) || {}).defaultMargin ?? 200); $('#margin').value = f.margin; drawSell(); }
    };
    document.getElementById('save').onclick = () => save(false);
    const sn = document.getElementById('saveNext'); if (sn) sn.onclick = () => save(true);
  };

  async function save(next) {
    if (saving) return;
    if (busy || vidBusy) { toast('Wait for the uploads to finish', true); return; }
    saving = true; saveError = ''; drawReady();
    const body = { wholesalerId: f.wholesalerId, name: f.name, code: f.code, price: f.price === '' ? null : parseInt(f.price, 10), margin: parseInt(f.margin, 10) || 0, status: f.status, notes: f.notes, photos: f.photos, videos: f.videos.map(v => ({ path: v.path, thumbPath: v.thumbPath, durationMs: v.durationMs, sizeBytes: v.sizeBytes })), colors: f.colors, replaced: f.replaced };
    if (id) body.rev = f.rev;
    try {
      const r = await api(id ? '/api/sarees/' + id : '/api/sarees', { method: id ? 'PUT' : 'POST', json: body });
      dirty = false; f.news.clear(); f.newVideos.clear(); toast('Saved to the phone');
      if (next) { leaveGuard = null; resetForm(); } else { location.hash = '#/sarees/' + r.id; }
    } catch (e) {
      saveError = e.message; drawReady();
      if (e.status === 409) toast('Changed elsewhere. Reload to see the latest.', true);
      else document.getElementById('cReady').scrollIntoView({ block: 'nearest' });
    } finally { saving = false; }
  }

  function resetForm() {
    Object.assign(f, { name: '', code: '', price: '', notes: '', status: 'NOT_POSTED', photos: [], videos: [], colors: [], sugg: {} });
    f.news = new Set(); f.newVideos = new Set(); shot = 0; saveError = ''; marginTouched = false;
    f.margin = String((whs.find(w => w.id === f.wholesalerId) || {}).defaultMargin ?? 200);
    $('#name').value = ''; $('#code').value = ''; $('#price').value = ''; $('#margin').value = f.margin; $('#notes').value = ''; $('#notes').mdRefresh();
    drawAll(); $('#name').focus(); leaveGuard = guard;
  }

  const drawAll = () => { drawPhotos(); drawVideos(); drawColors(); drawStatus(); drawSell(); drawReady(); };
  const guard = () => {
    if (!dirty) return true;
    if (!confirm('Leave without saving? The changes and any photos or videos you added here will be lost.')) { history.replaceState(null, '', location.hash); return false; }
    f.news.forEach(p => api('/api/upload/discard', { method: 'POST', json: { path: p } }).catch(() => {}));
    f.newVideos.forEach(p => api('/api/upload/discard', { method: 'POST', json: { path: p } }).catch(() => {}));
    return true;
  };
  leaveGuard = guard;
  window.onbeforeunload = () => (dirty ? 'Leave without saving?' : undefined);

  drawTop(); bindTop(); drawAll();
  // The phone's way: photos with no color yet get their colors worked out and the main one starts chosen.
  if (id) for (const p of f.photos) if (!chosenFor(p).length) {
    api('/api/photo-colors?p=' + encodeURIComponent(p)).then(r => { setSugg(p, r.colors); drawColors(); drawReady(); }).catch(() => {});
  }
  if (!id) $('#name').focus();

  // If the saree changes elsewhere while this form is open, say so instead of overwriting later.
  pages.sarees.refresh = async () => {
    if (!id) return;
    try { const d = await api('/api/sarees/' + id); document.getElementById('banner').innerHTML = d.rev !== f.rev ? '<div class="banner"><span style="flex:1">This saree was changed on the phone or another laptop. Saving here will be refused.</span><a class="btn2" href="javascript:location.reload()" style="height:36px">Reload</a></div>' : ''; }
    catch (e) { if (e.status === 404) document.getElementById('banner').innerHTML = '<div class="banner">This saree was deleted on the phone.</div>'; }
  };
}
