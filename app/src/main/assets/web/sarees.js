'use strict';
/* Sarees: list, detail, add and edit. */

const TICK = '<svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"><path d="M5 12l5 5 9-10"/></svg>';
const PLUS = '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M12 5v14M5 12h14"/></svg>';
const SEARCH = '<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"><circle cx="11" cy="11" r="6"/><path d="M20 20l-4-4"/></svg>';

/** Shows WhatsApp style text (*bold*, _italic_ ...) the way WhatsApp would. The phone's own reader does the parsing. */
async function markupHtml(text) {
  if (!text) return '';
  const r = await api('/api/markup', { method: 'POST', json: { text, action: 'parse' } });
  const open = {}, close = {};
  r.spans.forEach(s => { (open[s.start] = open[s.start] || []).push(s.kind); (close[s.end] = close[s.end] || []).push(s.kind); });
  const tag = { BOLD: 'b', ITALIC: 'i', STRIKE: 's', MONO: 'code' };
  let out = '';
  for (let i = 0; i <= r.text.length; i++) {
    (close[i] || []).forEach(k => { out += `</${tag[k]}>`; });
    (open[i] || []).forEach(k => { out += `<${tag[k]}>`; });
    if (i < r.text.length) out += esc(r.text[i]);
  }
  return out.replace(/\n/g, '<br>');
}

function swatch(hex) { return hex ? `<span class="sw" style="background:${esc(hex)}"></span>` : ''; }

/* =========================== LIST =========================== */
// The day the saree was first added, in the laptop's time zone. Editing never changes it.
function addedOn(ms) {
  if (!(ms > 0)) return 'Not available';
  const d = new Date(ms);
  return `${d.getDate()} ${['January', 'February', 'March', 'April', 'May', 'June', 'July', 'August', 'September', 'October', 'November', 'December'][d.getMonth()]} ${d.getFullYear()}`;
}

const list = { all: [], q: '', filter: 'ALL', view: localStorage.getItem('saayu.view') || 'grid', sel: new Set(), wh: [] };

function listCard(s) {
  const on = list.sel.has(s.id);
  return `<div class="scard${on ? ' sel' : ''}" data-id="${s.id}">
    <div class="ph">${s.cover ? `<img loading="lazy" src="${photoUrl(s.cover, 420)}" alt="">` : noPhoto('')}
      <span class="tick" data-tick="${s.id}" title="Select">${on ? TICK : ''}</span>
      ${s.photoCount ? `<span class="cnt">${s.photoCount} photo${s.photoCount > 1 ? 's' : ''}</span>` : ''}</div>
    <div class="b"><div style="font-weight:700;font-size:16px">${esc(s.name)}</div>
      <div class="mut" style="font-size:13px">${s.code ? 'Code ' + esc(s.code) : 'No code'}</div>
      <div class="mut" style="font-size:12px">Added on ${addedOn(s.createdAt)}</div>
      <div style="margin:8px 0 10px"><b style="color:var(--plum);font-size:19px">${rupees(s.price)}</b> <span class="mut" style="font-size:13px">cost ${rupees(s.wholesalePrice)}</span></div>
      ${statusPill(s.status)}</div></div>`;
}

function listRow(s) {
  const on = list.sel.has(s.id);
  return `<div class="srow" data-id="${s.id}"><div style="position:relative;width:56px;height:70px;border-radius:8px;overflow:hidden;background:#EFE5EA">${s.cover ? `<img loading="lazy" src="${photoUrl(s.cover, 160)}" style="width:100%;height:100%;object-fit:cover" alt="">` : ''}</div>
    <div><div style="font-weight:700">${esc(s.name)}</div><div class="mut" style="font-size:13px">${s.code ? 'Code ' + esc(s.code) : 'No code'} &middot; ${s.photoCount} photo${s.photoCount === 1 ? '' : 's'}</div><div class="mut" style="font-size:12px">Added on ${addedOn(s.createdAt)}</div></div>
    <div><b style="color:var(--plum)">${rupees(s.price)}</b><div class="mut" style="font-size:12px">cost ${rupees(s.wholesalePrice)}</div></div>
    <div>${statusPill(s.status)}</div>
    <div style="text-align:right"><span class="tick" data-tick="${s.id}" style="display:inline-flex;width:24px;height:24px;border-radius:7px;border:2px solid ${on ? 'var(--plum)' : '#C9B8C1'};background:${on ? 'var(--plum)' : '#fff'};color:#fff;align-items:center;justify-content:center">${on ? TICK : ''}</span></div></div>`;
}

function listFiltered() {
  const q = list.q.trim().toLowerCase();
  return list.all.filter(s => (list.filter === 'ALL' || s.status === list.filter) &&
    (!q || s.name.toLowerCase().includes(q) || s.code.toLowerCase().includes(q) || s.colors.some(c => c.toLowerCase().includes(q))));
}

function listDraw(el) {
  const shown = listFiltered();
  const count = st => list.all.filter(s => s.status === st).length;
  const chip = (k, label, n) => `<button class="chip${list.filter === k ? '' : ' off'}" data-f="${k}" style="${list.filter === k ? 'background:var(--plum);color:#fff' : ''}">${label} ${n}</button>`;
  const selected = [...list.sel].filter(id => list.all.some(s => s.id === id));
  list.sel = new Set(selected);
  const bar = selected.length ? `<div class="bar"><b>${selected.length} selected</b><a href="#" data-all style="font-size:14px;font-weight:600">Select all ${shown.length}</a><a href="#" data-none style="font-size:14px;font-weight:600">Clear</a><div class="grow"></div>
      <a class="btn2" href="/api/status-zip?ids=${selected.join(',')}" download>Download ${selected.length} for Status</a><button class="btn2" data-sold>Mark sold</button></div>` : '';
  const body = !list.all.length
    ? `<div class="card" style="text-align:center;padding:48px"><h2 class="h3">No sarees yet</h2><p class="mut" style="margin:0 0 16px">Click Add saree to add your first one.</p><a class="btn" href="#/sarees/new">${PLUS}Add saree</a></div>`
    : !shown.length ? `<div class="card mut" style="text-align:center;padding:32px">No sarees match your search.</div>`
    : list.view === 'grid' ? `<div class="grid">${shown.map(listCard).join('')}</div>` : `<div class="slist">${shown.map(listRow).join('')}</div>`;
  el.innerHTML = `<div class="tabs">${chip('ALL', 'All', list.all.length)}${chip('AVAILABLE', 'Available', count('AVAILABLE'))}${chip('SOLD_OUT', 'Sold out', count('SOLD_OUT'))}${chip('NOT_POSTED', 'Not posted', count('NOT_POSTED'))}
    <div class="grow"></div><div style="display:flex;border:1px solid #D9CBD2;border-radius:10px;overflow:hidden;background:#fff">
      <button data-v="grid" class="tb" style="width:auto;padding:0 12px;border:0;border-radius:0;${list.view === 'grid' ? 'background:var(--blush);color:var(--plum)' : ''}">Grid</button>
      <button data-v="list" class="tb" style="width:auto;padding:0 12px;border:0;border-radius:0;${list.view === 'list' ? 'background:var(--blush);color:var(--plum)' : ''}">List</button></div></div>${bar}${body}`;
  el.querySelectorAll('[data-f]').forEach(b => b.onclick = () => { list.filter = b.dataset.f; listDraw(el); });
  el.querySelectorAll('[data-v]').forEach(b => b.onclick = () => { list.view = b.dataset.v; localStorage.setItem('saayu.view', list.view); listDraw(el); });
  el.querySelectorAll('[data-tick]').forEach(t => t.onclick = e => { e.stopPropagation(); const id = Number(t.dataset.tick); list.sel.has(id) ? list.sel.delete(id) : list.sel.add(id); listDraw(el); });
  el.querySelectorAll('[data-id]').forEach(c => c.onclick = () => { location.hash = '#/sarees/' + c.dataset.id; });
  const all = el.querySelector('[data-all]'); if (all) all.onclick = e => { e.preventDefault(); shown.forEach(s => list.sel.add(s.id)); listDraw(el); };
  const none = el.querySelector('[data-none]'); if (none) none.onclick = e => { e.preventDefault(); list.sel.clear(); listDraw(el); };
  const sold = el.querySelector('[data-sold]');
  if (sold) sold.onclick = async () => {
    if (!await confirmBox('Mark as sold out?', `${selected.length} saree${selected.length > 1 ? 's' : ''} will be marked sold out.`, 'Mark sold')) return;
    try { const r = await api('/api/sarees/mark-sold', { method: 'POST', json: { ids: selected } }); toast(`${r.changed} marked sold out`); list.sel.clear(); await listLoad(el); }
    catch (e) { toast(e.message, true); }
  };
}

async function listLoad(el) {
  list.all = (await api('/api/sarees?w=' + store.wholesaler)).sarees;
  listDraw(el);
}

page('sarees', {
  title: 'Sarees', crumb: '',
  async render(el, args) {
    if (args[0] === 'new') return formPage(el, 0);
    if (args[0]) return args[1] === 'edit' ? formPage(el, Number(args[0])) : detailPage(el, Number(args[0]));
    list.wh = await wholesalers(true);
    if (store.wholesaler && !list.wh.some(w => w.id === store.wholesaler)) store.wholesaler = 0;
    const opts = [`<option value="0">All wholesalers</option>`].concat(list.wh.map(w => `<option value="${w.id}"${w.id === store.wholesaler ? ' selected' : ''}>${esc(w.name)}</option>`)).join('');
    setTop({ title: 'Sarees', actions: `<div class="srch">${SEARCH}<input id="q" placeholder="Search name, code or color" value="${esc(list.q)}"></div><select class="pill" id="wsel" aria-label="Wholesaler">${opts}</select><a class="btn" href="#/sarees/new">${PLUS}Add saree</a>` });
    document.getElementById('q').oninput = e => { list.q = e.target.value; listDraw(el); };
    document.getElementById('wsel').onchange = async e => { store.wholesaler = Number(e.target.value); list.sel.clear(); await listLoad(el); };
    pages.sarees.refresh = () => listLoad(el);
    await listLoad(el);
  },
  async refresh() {},
});

/* =========================== DETAIL =========================== */
const fmtAt = ms => new Date(ms).toLocaleString('en-IN', { day: 'numeric', month: 'short', year: 'numeric', hour: 'numeric', minute: '2-digit' });
/** The posted log under Share to Status: when it was posted, the "did you post it?" question, and the history. */
function postBoxHtml(posts, ask, hist) {
  posts = posts || [];
  const head = `<div style="display:flex;align-items:center;gap:10px"><div style="flex:1"><div style="font-weight:700;font-size:14px">Posted to Status</div><div class="mut" style="font-size:13px">${posts.length ? `${posts.length} time${posts.length > 1 ? 's' : ''} &middot; last ${esc(fmtAt(posts[0].at))}` : 'Not posted yet'}</div></div>
    <button class="btn2" data-pyes style="height:34px;font-size:13px;padding:0 14px">Mark as posted now</button></div>`;
  const q = ask ? `<div style="margin-top:12px;background:var(--blush);border-radius:12px;padding:12px 14px;display:flex;align-items:center;gap:10px;flex-wrap:wrap"><b style="flex:1;color:var(--plumd);font-size:14px">Did you post it to Status?</b><button class="btn" data-pyes style="height:34px;font-size:13px;padding:0 16px">Yes, posted</button><button class="btn2" data-pno style="height:34px;font-size:13px;padding:0 16px">Not yet</button></div>` : '';
  const hs = posts.length ? `<button data-phist style="background:none;border:0;color:var(--plum);font-weight:600;font-size:13px;cursor:pointer;padding:8px 0 0;font-family:inherit">${hist ? 'Hide history' : 'Show history'}</button>` : '';
  const list = hist ? `<div style="margin-top:6px">${posts.map(p => `<div style="display:flex;align-items:center;font-size:13px;padding:4px 0"><span style="flex:1">${esc(fmtAt(p.at))}</span><button data-prm="${p.id}" style="background:none;border:0;color:var(--err,#B3261E);cursor:pointer;font-size:12px;font-family:inherit">Remove</button></div>`).join('')}</div>` : '';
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
  let s, shot = 0, askPosted = false, showHist = false, pick = null, rowAt = 0;
  const load = async () => { s = await api('/api/sarees/' + id); };
  try { await load(); } catch (e) { el.innerHTML = `<div class="card"><h2 class="h3">Saree not found</h2><p class="mut" style="margin:0 0 14px">It may have been deleted on the phone.</p><a class="btn2" href="#/sarees">Back to sarees</a></div>`; setTop({ crumb: '<a href="#/sarees" style="text-decoration:none">Sarees</a>', title: 'Saree' }); return; }

  const draw = async () => {
    setTop({
      crumb: `<a href="#/sarees" style="text-decoration:none">Sarees</a> / ${esc(s.code || s.name)}`, title: s.name,
      actions: `<button class="btn" id="addCart">Add to cart</button><a class="btn2" href="#/sarees/${id}/edit">Edit saree</a><button class="btn2" id="copyTo">Copy to another wholesaler</button><button class="btnq" id="del" style="color:var(--bad)">Delete</button>`,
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
    // What is being redrawn over: keep the row where it was, and the keyboard where it was.
    const oldRow = el.querySelector('.crow'); if (oldRow) rowAt = oldRow.scrollLeft;
    const hadFocus = !!document.activeElement?.closest?.('.crow');
    // Colors in one row above the photo, information on the right: the number of colors cannot move it.
    el.innerHTML = `<div class="sdetail"><div class="stack">
      <section class="card">
        <div class="crowhead"><h2 class="h3" style="flex:1;margin:0">Colors${groups.length ? ` (${groups.length})` : ''}</h2>
          <button class="carrow" data-go="-1" aria-label="Scroll colors left" hidden>&#8249;</button><button class="carrow" data-go="1" aria-label="Scroll colors right" hidden>&#8250;</button></div>
        ${groups.length ? `<div class="crow" role="group" aria-label="Colors">${groups.map((g, i) => `<button class="cchip" data-chip="${i}" aria-pressed="${g.name === pick}">${swatch(g.hex)}<span>${esc(label(g))}</span></button>`).join('')}</div>` : '<div class="mut" style="font-size:13px">No photos yet.</div>'}
        <div class="gal-big">${s.photos.length ? `<img src="${photoUrl(s.photos[shot], 900)}" alt="">` : noPhoto('')}</div>
        <div class="csel" aria-live="polite"></div>
        <div class="gal-thumbs"></div>
        ${loose.length ? `<div class="mut" style="font-size:13px;margin-top:12px">Also listed, with no photo of its own: ${loose.map(esc).join(', ')}</div>` : ''}
        ${(s.videos || []).length ? `<h2 class="h3" style="margin-top:22px">Videos</h2><div style="display:flex;flex-direction:column;gap:12px">${s.videos.map(v => `<video controls preload="metadata" poster="/video-thumb?p=${encodeURIComponent(v.thumbPath)}" src="/video?p=${encodeURIComponent(v.path)}" style="width:100%;max-width:420px;border-radius:12px;background:#000"></video>`).join('')}</div>` : ''}</section></div>
      <div class="stack">
      <section class="card"><div style="display:flex;align-items:center;margin-bottom:6px"><span style="font-size:34px;font-weight:700;color:var(--plum);flex:1">${rupees(s.price)}</span>${statusPill(s.status)}</div>
        <div style="border-top:1px solid var(--line2);margin-top:8px;padding-top:6px"><div class="kv"><span>Wholesale price</span><span>${rupees(s.wholesalePrice)}</span></div><div class="kv"><span>Your margin</span><span>${rupees(s.margin)}</span></div><div class="kv"><span>Product code</span><span>${esc(s.code || '-')}</span></div><div class="kv"><span>Wholesaler</span><span>${esc(s.wholesalerName)}</span></div><div class="kv"><span>Added on</span><span>${addedOn(s.createdAt)}</span></div></div>
        <div style="display:flex;gap:8px;margin-top:10px;flex-wrap:wrap">${['AVAILABLE', 'SOLD_OUT', 'NOT_POSTED'].map(k => `<button class="chip${s.status === k ? '' : ' off'}" data-status="${k}" style="height:34px;font-size:13px">${STATUS[k][0]}</button>`).join('')}</div></section>
      <section class="card"><h2 class="h3">Details</h2><div class="mk" style="font-size:14px;line-height:1.6;overflow-wrap:anywhere">${notesHtml || '<span class="mut">No details.</span>'}</div></section>
      <section class="card"><h2 class="h3">Share to Status</h2><div class="mut" style="font-size:13px;line-height:1.5;margin-bottom:12px">Photos plus a caption with the name, code and details. Never the price. Download the photos and copy the caption, then post them in WhatsApp.</div>
        <div style="display:flex;gap:10px"><a class="btn" id="dlPhotos" href="/api/status-zip?ids=${id}" download style="flex:1;justify-content:center">Download photos</a><button class="btn2" id="capCopy" style="flex:1;justify-content:center">Copy caption</button></div>
        <div id="postBox" style="margin-top:14px;border-top:1px solid var(--line2);padding-top:12px">${postBoxHtml(s.posts, askPosted, showHist)}</div></section>
      <section class="card"><h2 class="h3">Message for customer</h2><div class="mk" style="background:var(--cream);border:1px solid var(--line);border-radius:12px;padding:14px;font-size:14px;line-height:1.55">${msgHtml}</div>
        <div style="display:flex;gap:10px;margin-top:12px;flex-wrap:wrap"><button class="btn2" id="cMsg">Copy message</button><button class="btn2" id="cTerms"${s.terms ? '' : ' disabled'}>Copy terms</button><button class="btn" id="cBoth">Copy message + terms</button></div>
        ${s.terms ? '' : '<div class="mut" style="font-size:12px;margin-top:8px">No terms saved yet. Add them in Settings.</div>'}</section></div></div>`;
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
      chips.forEach(b => b.setAttribute('aria-pressed', String(groups[b.dataset.chip] === g)));
      if (!g) return;
      const img = el.querySelector('.gal-big img');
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
    const choose = i => { const g = groups[i]; pick = g.name; shot = g.shots[0]; paint(); reveal(chips[i]); };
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
    const big = el.querySelector('.gal-big'); if (big && s.photos.length) { big.style.cursor = 'zoom-in'; big.title = 'Click to open full screen'; big.onclick = openZoom; }
    const redrawPost = () => { el.querySelector('#postBox').innerHTML = postBoxHtml(s.posts, askPosted, showHist); bindPost(); };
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
    const askNow = () => { if (!askPosted) { askPosted = true; redrawPost(); } };
    el.querySelector('#dlPhotos').addEventListener('click', () => setTimeout(askNow, 600));
    el.querySelectorAll('[data-status]').forEach(b => b.onclick = async () => { try { await api(`/api/sarees/${id}/status`, { method: 'POST', json: { status: b.dataset.status } }); await load(); await draw(); } catch (e) { toast(e.message, true); } });
    const cp = async (t, msg) => toast(await copyText(t) ? msg : 'Could not copy. Select the text and copy it by hand.', false);
    el.querySelector('#capCopy').onclick = () => { cp(s.caption, 'Caption copied'); askNow(); };
    el.querySelector('#cMsg').onclick = () => cp(s.message, 'Message copied');
    el.querySelector('#cTerms').onclick = () => cp(s.terms, 'Terms copied');
    el.querySelector('#cBoth').onclick = () => cp(s.terms ? s.message.trimEnd() + '\n\n' + s.terms.trim() : s.message, s.terms ? 'Message and terms copied' : 'Message copied');
    document.getElementById('del').onclick = async () => {
      if (!await confirmBox('Delete this saree?', `${s.name} and its photos will be removed from the phone. This cannot be undone.`, 'Delete', true)) return;
      try { await api('/api/sarees/' + id, { method: 'DELETE' }); toast('Saree deleted'); location.hash = '#/sarees'; } catch (e) { toast(e.message, true); }
    };
    document.getElementById('copyTo').onclick = () => copyDialog(s);
    document.getElementById('addCart').onclick = () => addToCartDialog(s);
  };
  await draw();
  pages.sarees.refresh = async () => {
    try { await load(); if (shot >= s.photos.length) shot = 0; await draw(); }
    catch (e) { if (e.status === 404) { toast('This saree was deleted', true); location.hash = '#/sarees'; } }
  };
}

async function copyDialog(s) {
  const others = (await wholesalers(true)).filter(w => w.id !== s.wholesalerId);
  if (!others.length) { toast('Add another wholesaler first (Wholesalers page).', true); return; }
  const m = modal(`<h2 class="h3" style="margin-bottom:4px">Copy to another wholesaler</h2><div class="mut" style="font-size:13px;margin-bottom:14px">The photos are copied, so each saree keeps its own. Prices start fresh for the new wholesaler.</div>
    <label class="lbl">Wholesaler</label><select class="inp" id="cw">${others.map(w => `<option value="${w.id}" data-m="${w.defaultMargin}">${esc(w.name)}</option>`).join('')}</select>
    <div style="display:grid;grid-template-columns:1fr 1fr 1fr;gap:12px;margin-top:12px"><div><label class="lbl">Code</label><input class="inp" id="cc" value="${esc(s.code)}"></div><div><label class="lbl">Wholesale price &#8377;</label><input class="inp" id="cp" inputmode="numeric"></div><div><label class="lbl">Your margin &#8377;</label><input class="inp" id="cm" inputmode="numeric" value="${others[0].defaultMargin}"></div></div>
    <div class="err" id="ce"></div><div class="row-end" style="margin-top:18px"><button class="btnq" id="cx">Cancel</button><button class="btn" id="cs">Copy saree</button></div>`, { width: 520 });
  const q = i => m.el.querySelector(i);
  q('#cw').onchange = e => { q('#cm').value = e.target.selectedOptions[0].dataset.m; };
  q('#cx').onclick = m.close;
  q('#cs').onclick = async () => {
    try {
      const r = await api(`/api/sarees/${s.id}/copy`, { method: 'POST', json: { wholesalerId: Number(q('#cw').value), code: q('#cc').value, price: Number(q('#cp').value) || 0, margin: Number(q('#cm').value) || 0 } });
      m.close(); toast('Copied'); location.hash = '#/sarees/' + r.id;
    } catch (e) { q('#ce').textContent = e.message; }
  };
  q('#cp').focus();
}

/* =========================== ADD / EDIT =========================== */
async function formPage(el, id) {
  const whs = await wholesalers(true);
  if (!whs.length) { el.innerHTML = '<div class="card"><h2 class="h3">Add a wholesaler first</h2><p class="mut" style="margin:0">Add one on the phone (or the Wholesalers page), then come back.</p></div>'; setTop({ title: 'New saree' }); return; }
  const colorList = (await api('/api/colors')).colors;
  const f = { id, rev: '', wholesalerId: 0, name: '', code: '', price: '', margin: '', status: 'NOT_POSTED', notes: '', photos: [], videos: [], colors: [], sugg: {}, news: new Set(), newVideos: new Set() };
  let marginTouched = false, dirty = false, shot = 0, busy = 0, vidBusy = 0, uploading = [], saving = false, saveError = '', fromMessage = false;
  if (id) {
    let d;
    try { d = await api('/api/sarees/' + id); } catch (e) { el.innerHTML = '<div class="card"><h2 class="h3">Saree not found</h2><a class="btn2" href="#/sarees">Back to sarees</a></div>'; setTop({ title: 'Edit saree' }); return; }
    Object.assign(f, { rev: d.rev, wholesalerId: d.wholesalerId, name: d.name, code: d.code, price: String(d.wholesalePrice), margin: String(d.margin), status: d.status, notes: d.notes, photos: d.photos, videos: d.videos || [], colors: d.colors.map(c => ({ name: c.name, hex: c.hex, source: c.source, photoPath: c.photoPath })) });
    marginTouched = true;
  } else {
    const wh = store.wholesaler && whs.some(w => w.id === store.wholesaler) ? whs.find(w => w.id === store.wholesaler) : whs[0];
    f.wholesalerId = wh.id; f.margin = String(wh.defaultMargin);
  }
  const wname = () => (whs.find(w => w.id === f.wholesalerId) || {}).name || '';
  const chosenFor = p => f.colors.filter(c => c.photoPath === p);
  const markDirty = () => { dirty = true; };

  const drawTop = () => setTop({
    crumb: `<a href="#/sarees" style="text-decoration:none">Sarees</a> / ${id ? 'Edit saree' : 'New saree'}`, title: id ? 'Edit saree' : 'New saree',
    actions: `${whs.length > 1 ? `<select class="pill" id="fw" aria-label="Wholesaler">${whs.map(w => `<option value="${w.id}"${w.id === f.wholesalerId ? ' selected' : ''}>${esc(w.name)}</option>`).join('')}</select>` : `<span class="pill">${esc(wname())}</span>`}
      <a class="btnq" href="#/sarees${id ? '/' + id : ''}" id="cancel">Cancel</a>${id ? '' : '<button class="btn2" id="saveNext">Save and add next</button>'}<button class="btn" id="save">${id ? 'Save changes' : 'Save saree'}</button>`,
  });

  el.innerHTML = `<div id="banner"></div><div class="two"><div class="stack">
    <section class="card" id="cPhotos"></section><section class="card" id="cVideos"></section><section class="card" id="cColors"></section>
    <section class="card"><h2 class="h3">Details for customers</h2><div style="display:flex;gap:6px;margin-bottom:8px" id="tools">
      <button class="tb" data-a="bold" title="Bold"><b>B</b></button><button class="tb" data-a="italic" title="Italic"><i>I</i></button><button class="tb" data-a="strike" title="Strikethrough"><s>S</s></button><button class="tb" data-a="mono" title="Monospace" style="font-family:monospace">M</button><button class="tb" data-a="bullet" title="Bulleted list">&bull;</button><button class="tb" data-a="number" title="Numbered list">1.</button><button class="tb" data-a="quote" title="Quote">&ldquo;</button></div>
      <textarea class="inp" id="notes" style="height:110px" placeholder="Fabric, work, blouse... Shown to customers. Lines with a price are left out of the Status caption."></textarea></section></div>
    <div class="stack">
    <section class="card"><h2 class="h3">Details</h2><div style="display:grid;grid-template-columns:minmax(0,1fr) 120px;gap:14px"><div><label class="lbl">Saree name</label><input class="inp" id="name"></div><div><label class="lbl">Code</label><input class="inp" id="code"></div></div>
      <label class="lbl" style="margin-top:14px">Status</label><div style="display:flex;gap:8px" id="status"></div></section>
    <section class="card"><h2 class="h3">Price</h2><div style="display:grid;grid-template-columns:1fr 1fr;gap:14px"><div><label class="lbl">Wholesale price &#8377;</label><input class="inp" id="price" inputmode="numeric"></div><div><label class="lbl">Your margin &#8377;</label><input class="inp" id="margin" inputmode="numeric"></div></div>
      <div style="margin-top:14px;background:var(--blush);border-radius:12px;padding:14px 18px;display:flex;align-items:center"><span style="font-weight:600;color:var(--plumd);flex:1">Selling price</span><span id="sell" style="font-size:28px;font-weight:700;color:var(--plumd)"></span></div></section>
    <section class="card" id="cReady" style="position:sticky;top:0"></section></div></div>`;
  const $ = s => el.querySelector(s);
  $('#name').value = f.name; $('#code').value = f.code; $('#price').value = f.price; $('#margin').value = f.margin; $('#notes').value = f.notes;
  // The box grows with the text, so nothing needs scrolling while editing.
  const grow = () => { const t = $('#notes'); t.style.height = 'auto'; t.style.height = Math.max(110, t.scrollHeight + 2) + 'px'; };
  grow(); setTimeout(grow, 0);

  const sellPrice = () => { const p = parseInt(f.price, 10); return isNaN(p) ? null : p + (parseInt(f.margin, 10) || 0); };
  const drawSell = () => { const v = sellPrice(); $('#sell').textContent = v === null ? '-' : rupees(v); };
  const drawStatus = () => { $('#status').innerHTML = ['AVAILABLE', 'SOLD_OUT', 'NOT_POSTED'].map(k => `<button class="chip${f.status === k ? '' : ' off'}" data-s="${k}">${STATUS[k][0]}</button>`).join(''); $('#status').querySelectorAll('[data-s]').forEach(b => b.onclick = () => { f.status = b.dataset.s; markDirty(); drawStatus(); }); };

  const drawReady = () => {
    const missing = f.photos.filter(p => !chosenFor(p).length).length;
    const items = [
      [f.photos.length > 0, f.photos.length ? `${f.photos.length} photo${f.photos.length > 1 ? 's' : ''}, cover chosen` : 'No photos yet'],
      [!missing && f.photos.length > 0, missing ? `${missing} photo${missing > 1 ? 's have' : ' has'} no color yet` : 'Colors set for every photo'],
      [f.name.trim() !== '', f.name.trim() ? 'Name entered' : 'Enter the saree name'],
      [sellPrice() !== null, sellPrice() !== null ? 'Price and margin filled' : 'Enter the wholesale price'],
    ];
    $('#cReady').innerHTML = `<h2 class="h3">Ready to save</h2><div style="display:flex;flex-direction:column;gap:10px">${items.map(([ok, t]) => `<div class="check${ok ? '' : ' todo'}"><span class="o">${ok ? TICK : ''}</span>${esc(t)}</div>`).join('')}</div>
      <div class="mut" style="font-size:12px;margin-top:10px">Saved to the phone when you click Save.</div>${saveError ? `<div class="err" style="font-size:14px;margin-top:10px">${esc(saveError)}</div>` : ''}`;
  };

  const drawPhotos = () => {
    const big = f.photos[shot];
    $('#cPhotos').innerHTML = `<div style="display:flex;align-items:baseline;gap:12px;margin-bottom:14px"><h2 class="h3" style="margin:0">Photos (${f.photos.length})</h2><span class="mut" style="font-size:13px;flex:1">The first photo is the cover shown on the list.</span></div>
      <div style="display:flex;gap:20px"><div><div class="cover">${big ? `<img src="${photoUrl(big, 700)}" alt="">` : noPhoto('')}${shot === 0 && big ? '<span style="position:absolute;left:14px;top:14px;background:var(--plum);color:#fff;font-size:12px;font-weight:700;border-radius:12px;padding:3px 10px">Cover</span>' : ''}${big ? '<button class="xbtn" data-rm title="Remove photo">&times;</button>' : ''}</div>
        ${big ? `<div style="display:flex;gap:8px;margin-top:10px;justify-content:center"><button class="btn2" data-mv="-1" style="height:34px;padding:0 14px"${shot === 0 ? ' disabled' : ''}>&lsaquo; Earlier</button><button class="btn2" data-cover style="height:34px;padding:0 14px"${shot === 0 ? ' disabled' : ''}>Make cover</button><button class="btn2" data-mv="1" style="height:34px;padding:0 14px"${shot === f.photos.length - 1 ? ' disabled' : ''}>Later &rsaquo;</button></div>` : ''}</div>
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

  // ----- videos: cut into 8 MB parts so a long video never has to fit in memory on the phone -----
  const fmtDur = ms => { const t = Math.max(0, Math.round(ms / 1000)), h = Math.floor(t / 3600), m = Math.floor(t % 3600 / 60), s2 = t % 60; return h ? `${h}:${String(m).padStart(2, '0')}:${String(s2).padStart(2, '0')}` : `${m}:${String(s2).padStart(2, '0')}`; };
  const fmtSize = b => b >= 1048576 ? (b / 1048576).toFixed(1) + ' MB' : Math.round(b / 1024) + ' KB';
  const drawVideos = () => {
    $('#cVideos').innerHTML = `<div style="display:flex;align-items:baseline;gap:12px;margin-bottom:14px"><h2 class="h3" style="margin:0">Videos (${f.videos.length})</h2><span class="mut" style="font-size:13px;flex:1">Videos are kept as they are, with no compression. They are posted from the phone.</span></div>
      <div style="display:flex;gap:14px;flex-wrap:wrap;align-items:flex-start">
      ${f.videos.map((v, i) => `<div style="width:150px"><div class="vthumb">${v.thumbPath ? `<img src="/video-thumb?p=${encodeURIComponent(v.thumbPath)}" alt="">` : ''}<span class="vdur">${fmtDur(v.durationMs)}</span><button class="xbtn" data-rmv="${i}" title="Remove video">&times;</button></div><div class="mut" style="font-size:12px;margin-top:4px">${fmtSize(v.sizeBytes)}</div></div>`).join('')}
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
  $('#notes').oninput = e => { f.notes = e.target.value; markDirty(); grow(); };
  $('#tools').querySelectorAll('[data-a]').forEach(b => {
    b.onmousedown = e => e.preventDefault();
    b.onclick = async () => {
      const t = $('#notes');
      try {
        const r = await api('/api/markup', { method: 'POST', json: { text: t.value, start: t.selectionStart, end: t.selectionEnd, action: b.dataset.a } });
        t.value = r.text; f.notes = r.text; grow(); t.focus(); t.setSelectionRange(r.selStart, r.selEnd); markDirty();
      } catch (e) { toast(e.message, true); }
    };
  });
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
    const body = { wholesalerId: f.wholesalerId, name: f.name, code: f.code, price: f.price === '' ? null : parseInt(f.price, 10), margin: parseInt(f.margin, 10) || 0, status: f.status, notes: f.notes, photos: f.photos, videos: f.videos.map(v => ({ path: v.path, thumbPath: v.thumbPath, durationMs: v.durationMs, sizeBytes: v.sizeBytes })), colors: f.colors };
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
    $('#name').value = ''; $('#code').value = ''; $('#price').value = ''; $('#margin').value = f.margin; $('#notes').value = ''; grow();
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
