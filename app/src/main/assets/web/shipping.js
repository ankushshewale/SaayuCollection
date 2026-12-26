'use strict';
/* Shipping Inbox: the queue on the left, the label in the middle, docket and order on the right.
   Label text never becomes part of the page: only the docket, shown escaped. Every check is the phone's. */

let parcelCount = 0;
const shipUrl = (id, max) => `/api/shipping/photo/${id}?max=${max || 1600}`;
const shipPost = (path, json = {}) => api('/api/shipping/' + path, { method: 'POST', json });
const shipBadge = (level, text) => `<span class="pill-s ${level}">${esc(text)}</span>`;
const shipMsg = (level, text) => `<div class="smsg ${level}">${esc(text)}</div>`;

/** How each photo is being looked at. View only: the stored photo is never changed. */
const shipViews = {};
const viewOf = id => shipViews[id] || (shipViews[id] = { z: 1, r: 0, x: 0, y: 0 });
/** The part last read of each photo, shown beside the docket. */
const shipParts = {};

/** The part of the photo that is in view, as fractions of the upright picture; the same sum as the phone's. */
function visibleRegion(view, img, v) {
  const W = view.clientWidth, H = view.clientHeight, iw = img.naturalWidth, ih = img.naturalHeight;
  if (!W || !H || !iw || !ih) return null;
  const fit = Math.min(W / iw, H / ih), w = iw * fit, h = ih * fit;
  const points = [[0, 0], [W, 0], [0, H], [W, H]].map(([x, y]) => {
    const qx = (x - W / 2 - v.x) / v.z, qy = (y - H / 2 - v.y) / v.z;
    const [px, py] = v.r === 90 ? [qy, -qx] : v.r === 180 ? [-qx, -qy] : v.r === 270 ? [-qy, qx] : [qx, qy];
    return [(px + w / 2) / w, (py + h / 2) / h];
  });
  const clamp = n => Math.max(0, Math.min(1, n));
  const xs = points.map(p => p[0]), ys = points.map(p => p[1]);
  const r = { left: clamp(Math.min(...xs)), top: clamp(Math.min(...ys)), right: clamp(Math.max(...xs)), bottom: clamp(Math.max(...ys)) };
  return r.right - r.left < .01 || r.bottom - r.top < .01 ? null : r;
}

function labelViewer(box, photoId, tall = true, onRead = null, src = null) {
  const v = viewOf(photoId);
  box.innerHTML = `<div class="sview${tall ? '' : ' short'}"><div class="sin"><img src="${src || shipUrl(photoId)}" alt="Parcel label" draggable="false"></div></div>
    ${onRead ? '<button class="btn" data-read style="width:100%;margin-top:8px;justify-content:center">Read number from this view</button>' : ''}
    <div class="stools"><button data-t="in">Zoom +</button><button data-t="out">Zoom &minus;</button><button data-t="rot">Rotate</button><button data-t="reset">Reset</button></div>
    <div class="mut" style="font-size:12px">${onRead ? 'Fill the frame with the number and barcode. The photo is never changed.' : 'View only: the original photo is kept unchanged.'}</div>`;
  const view = box.querySelector('.sview'), inner = box.querySelector('.sin'), img = box.querySelector('img');
  const apply = () => { inner.style.transform = `translate(${v.x}px,${v.y}px) scale(${v.z}) rotate(${v.r}deg)`; view.style.cursor = 'grab'; };
  const read = box.querySelector('[data-read]');
  if (read) read.onclick = async () => {
    const region = visibleRegion(view, img, v);
    if (!region) return;
    read.disabled = true; read.textContent = 'Reading on the phone\u2026';
    try { await onRead(region); } finally { read.disabled = false; read.textContent = 'Read number from this view'; }
  };
  box.querySelectorAll('[data-t]').forEach(b => b.onclick = () => {
    const t = b.dataset.t;
    if (t === 'in') v.z = Math.min(8, v.z * 1.3);
    if (t === 'out') { v.z = Math.max(1, v.z / 1.3); if (v.z === 1) { v.x = 0; v.y = 0; } }
    if (t === 'rot') v.r = (v.r + 90) % 360;
    if (t === 'reset') Object.assign(v, { z: 1, r: 0, x: 0, y: 0 });
    apply();
  });
  view.onpointerdown = e => {
    const from = { x: e.clientX, y: e.clientY, vx: v.x, vy: v.y };
    view.setPointerCapture(e.pointerId);
    view.onpointermove = ev => { v.x = from.vx + ev.clientX - from.x; v.y = from.vy + ev.clientY - from.y; apply(); };
    view.onpointerup = () => { view.onpointermove = null; };
  };
  apply();
}

/* =========================== THE INBOX =========================== */
const sinbox = { sel: null, picks: {}, photo: {}, all: false, later: new Set(), success: null, upload: null, timer: 0 };

page('parcels', {
  title: 'Shipping Inbox', crumb: '',
  async render(el) {
    let b = null, stale = false;
    clearInterval(sinbox.timer); sinbox.success = null;
    const here = () => el.isConnected && current === pages.parcels;
    const parcel = () => b.pending.find(p => p.id === sinbox.sel);
    const ready = id => b.ready.find(o => o.id === id);
    const picksOf = p => (sinbox.picks[p.id] || (p.preselected ? [p.preselected] : [])).filter(ready);

    /** Gets the queue, and what stops a confirm of the parcel on screen. */
    const load = async () => {
      b = await api('/api/shipping');
      if (!b.pending.some(p => p.id === sinbox.sel)) sinbox.sel = (b.pending.find(p => !sinbox.later.has(p.id)) || b.pending[0] || {}).id || null;
      const p = parcel();
      if (p) b = await api(`/api/shipping?parcel=${p.id}&picks=${picksOf(p).join(',')}`);
    };
    const reload = async () => { await load(); draw(); };
    const change = async (path, json) => {
      try { await shipPost(path, json); } catch (e) { toast(e.message, true); }
      await reload();
    };

    const upload = async files => {
      const images = [...files].filter(f => f.type.startsWith('image/') || /\.(heic|heif)$/i.test(f.name));
      if (!images.length) { toast('Choose picture files', true); return; }
      let failed = 0;
      for (let i = 0; i < images.length; i++) {
        sinbox.upload = `Uploading ${i + 1} of ${images.length} to the phone`; draw();
        try { await api('/api/upload/parcel', { method: 'POST', body: images[i] }); } catch (e) { failed++; }
      }
      sinbox.upload = null;
      if (failed) toast(`${failed} could not be added`, true);
      await reload();
    };

    const orderCard = (o, on, why, level) => `<button class="scand${on ? ' on' : ''}" data-pick="${o.id}" aria-pressed="${on}">${o.cover ? `<img src="${photoUrl(o.cover, 160)}" alt="">` : '<span class="nothumb"></span>'}
      <span><b>#${o.id} ${esc(o.name)}</b><br>${esc(o.items)}<br><span class="mut">${esc(o.address)} &middot; ${esc(o.mobile)}</span><br>${shipBadge(level, why)}</span></button>`;

    const facts = (p, o) => {
      const paid = (a, c) => `${rupees(a)} of ${rupees(c)} ${a >= c ? '&#10003;' : '&#10007;'}`;
      return `<div class="sfacts"><div class="kv"><span><b>#${o.id} ${esc(o.name)}</b></span><span>${esc(o.items)}</span></div>
        <div class="kv"><span>Customer paid</span><span>${paid(o.received, o.price)}</span></div><div class="kv"><span>Paid to supplier</span><span>${paid(o.paidOut, o.wholesalePrice)}</span></div>
        <div class="kv"><span>After confirm</span><span>Shipped &middot; ${esc(p.courier || '-')} ${esc(p.docket || '-')}</span></div></div>`;
    };

    const queue = () => {
      const unsorted = b.unsorted.map(u => `<div class="smsg warn"><b>Shared, not sorted yet: ${u.count} ${u.count === 1 ? 'image' : 'images'}</b>
        <button class="btn2 small" data-sort="${u.id}" style="margin-top:8px">These are parcel labels</button><div style="font-size:12px;margin-top:6px">For sarees, sort them on the phone.</div></div>`).join('');
      const progress = b.done ? `<div><b>${b.done} of ${b.total} shipped</b><div class="sbar"><i style="width:${b.done / b.total * 100}%"></i></div></div>` : '';
      const status = p => !p.isRead ? shipBadge('warn', 'Reading') : p.duplicate ? shipBadge('bad', 'Duplicate docket') : sinbox.later.has(p.id) ? shipBadge('warn', 'Decide later') : p.level === 'bad' ? shipBadge('bad', p.confidence) : !p.docket && p.choices.length ? shipBadge('warn', 'Choose number') : shipBadge('ok', 'To review');
      return `<div class="scol squeue">${unsorted}${sinbox.upload ? shipMsg('info', sinbox.upload) : ''}${b.reading ? shipMsg('info', `Reading labels on the phone: ${b.reading.done} of ${b.reading.total}`) : ''}${progress}
        ${b.pending.map(p => `<button class="scand${p.id === sinbox.sel && !sinbox.success ? ' on' : ''}" data-open="${p.id}">${p.photos.length ? `<img src="${shipUrl(p.photos[0], 160)}" alt="">` : '<span class="nothumb"></span>'}<span><b>Parcel ${p.id}</b><br><span class="mut">${esc(p.docket || 'No docket')}</span><br>${status(p)}</span></button>`).join('')}
        ${shippedList(b.shipped)}</div>`;
    };

    const review = p => {
      const picks = picksOf(p);
      const ids = p.candidates.map(c => c.orderId);
      const cands = p.candidates.map(c => ({ o: ready(c.orderId), why: c.why })).filter(c => c.o);
      const canCombine = cands.length > 1 && cands.every(c => c.o.key === cands[0].o.key);
      const others = b.ready.filter(o => !ids.includes(o.id));
      const check = b.check || { blocker: 'Checking', warnings: [] };
      const docket = `<div class="card"><h2 class="h3">Courier and docket</h2><div class="sflex">${[...b.couriers, 'Other'].map(c => `<button class="chip${(c === 'Other' ? p.courier && !b.couriers.includes(p.courier) : p.courier === c) ? ' picked' : ' off'}" data-courier="${esc(c)}">${esc(c)}</button>`).join('')}</div>
        ${p.courier && !b.couriers.includes(p.courier) ? `<input class="inp" id="scourier" value="${p.courier === 'Other' ? '' : esc(p.courier)}" placeholder="Courier name" aria-label="Courier name" style="margin-top:10px">` : ''}
        ${shipParts[p.id] ? '<canvas id="spart" aria-label="Part of the label that was read" style="max-width:100%;max-height:96px;display:block;margin-top:10px"></canvas>' : ''}
        <div class="sflex" style="margin-top:10px;flex-wrap:nowrap"><input class="inp" id="sdocket" value="${esc(p.docket)}" placeholder="Type the docket number" aria-label="Docket number"><button class="btn2" id="scopy"${p.docket ? '' : ' disabled'}>Copy</button></div>
        <div style="margin-top:8px">${shipBadge(p.level, p.confidence)}</div>
        ${p.conflict ? shipMsg('bad', 'Neither is filled in. Look at the label and choose.') : !p.isRead || p.docket ? '' : p.choices.length ? shipMsg('warn', 'No barcode confirms this number. Compare it with the label before using it.') : shipMsg('bad', 'The number could not be read. Zoom to it and read again, type it, or add a clearer photo.')}
        ${p.choices.length ? `<div class="sflex" style="margin-top:8px">${p.choices.map(c => `<button class="chip off" data-use="${esc(c.value)}">${esc(c.source)}: ${esc(c.value)}</button>`).join('')}</div>` : ''}
        ${p.isRead && !p.docket ? '<button class="btn2 small" id="sclearer" style="margin-top:8px">Add a clearer photo</button>' : ''}
        ${p.duplicate ? `${shipMsg('bad', `This docket is already on shipped order #${p.duplicate}. It cannot be attached again.`)}<a class="btn2 small" href="#/orders/${p.duplicate}">Open that order</a>` : ''}</div>`;
      let order;
      if (p.sameAs) order = `<div class="card">${shipMsg('warn', `Looks like parcel ${p.sameAs}. Is this another photo of the same parcel?`)}<div class="sflex"><button class="btn2 small" id="sgroup">Yes, group them</button><button class="btnq" id="ssep">No, keep separate</button></div></div>`;
      else if (p.duplicate) order = '<div class="card"><h2 class="h3">Order</h2><p class="mut" style="margin:0">Fix the duplicate docket first.</p></div>';
      else {
        const extra = picks.filter(i => !ids.includes(i)).map(ready);
        order = `<div class="card"><h2 class="h3">Ready-to-ship orders</h2>${cands.length > 1 ? shipMsg('warn', `${cands.length} orders match. Check the saree and colour; ${p.preselected ? 'check the choice.' : 'none is preselected.'}`) : ''}
          ${cands.map(c => orderCard(c.o, picks.includes(c.o.id), c.why, 'ok')).join('')}
          ${canCombine ? `<button class="btn2 small" id="scombine">${picks.length > 1 ? '&#10003; One parcel holds all ' + picks.length + ' orders (undo)' : `These ${cands.length} orders are in this one parcel`}</button>` : ''}
          ${!cands.length ? shipMsg('info', `${p.isRead ? 'No ready-to-ship order matches this label.' : 'The label has not been read yet.'} The photo stays here and is matched again later. Orders that are not ready are never offered.`) : ''}
          ${extra.map(o => orderCard(o, true, 'Picked from all ready orders', 'warn')).join('')}
          <button class="btnq" id="sall">${sinbox.all ? 'Hide' : 'Choose another ready order'}</button>
          ${sinbox.all ? others.filter(o => !picks.includes(o.id)).map(o => orderCard(o, false, 'Not matched by the label', 'warn')).join('') || '<div class="mut">No other ready orders.</div>' : ''}</div>`;
      }
      const shown = Math.min(sinbox.photo[p.id] || 0, p.photos.length - 1);
      return `<div class="scol smid"><div id="sviewer"></div>
        <div class="sflex">${p.photos.length > 1 ? p.photos.map((_, i) => `<button class="chip${i === shown ? ' picked' : ' off'}" data-photo="${i}">Photo ${i + 1}</button>`).join('') : ''}<span style="flex:1"></span><button class="btnq" id="sdiscard">Discard this parcel</button></div></div>
        <div class="sright"><div class="scol">${docket}${order}</div>
        <div class="sfoot"><div class="swarn">${check.warnings.map(w => shipMsg(w.level, w.text)).join('')}</div>${picks.map(i => facts(p, ready(i))).join('')}
        <div class="sflex"><button class="btnq" id="slater">Decide later</button><span style="flex:1"></span><button class="btn" id="sreview"${check.blocker ? ' disabled' : ''}>Review and mark shipped</button></div>
        ${check.blocker ? `<div class="mut" style="font-size:12px;text-align:right">${esc(check.blocker)}</div>` : ''}</div></div>`;
    };

    const next = () => b.pending.find(p => !sinbox.later.has(p.id));
    const success = s => {
      const n = next();
      return `<div class="scol smid" style="grid-column:2/-1;align-items:center"><div class="card" style="max-width:520px;width:100%;text-align:center"><div style="font-size:34px;color:var(--ok)">&#10003;</div>
        <h2 class="h3">Order ${s.ids.map(i => '#' + i).join(' and ')} marked shipped</h2><p class="mut">${esc(s.courier)} ${esc(s.docket)}. Photo saved. Nothing was sent to the customer.</p>
        ${b.done ? `<p><b>${b.done} of ${b.total} shipped</b></p>` : ''}
        ${n ? `${s.count ? shipMsg('info', `Opening the next parcel for review in ${s.count}s. It will not be confirmed for you.`) : ''}<div class="sflex" style="justify-content:center"><button class="btn" id="snext">Next pending parcel</button>${s.count ? '<button class="btn2" id="sstay">Stay here</button>' : ''}</div>` : `<p>${b.pending.length} still pending.</p>`}
        <div class="sflex" style="justify-content:center;margin-top:10px"><a class="btn2" href="#/orders/${s.ids[0]}">View order</a></div></div></div>`;
    };

    const stop = () => { clearInterval(sinbox.timer); if (sinbox.success) sinbox.success.count = 0; };
    const goNext = () => { stop(); const n = next(); sinbox.success = null; sinbox.sel = n ? n.id : null; sinbox.all = false; reload(); };

    const confirmParcel = p => {
      // What was on screen is what is sent: a change since then is refused by the phone.
      const picks = picksOf(p).map(ready), rev = p.rev, check = b.check;
      const owing = picks.filter(o => o.price > o.received);
      const m = modal(`<h2 class="h3">Mark ${picks.length > 1 ? 'orders ' + picks.map(o => '#' + o.id).join(' and ') : 'order #' + picks[0].id} as shipped?</h2>
        <div class="sflex">${p.photos.map(i => `<img class="sthumb" src="${shipUrl(i, 160)}" alt="Parcel photo">`).join('')}<span class="mut">The original photo is saved with the order.</span></div>
        ${check.warnings.map(w => shipMsg(w.level, w.text)).join('') || shipMsg('ok', 'No warnings')}${picks.map(o => facts(p, o)).join('')}
        ${owing.map(o => shipMsg('warn', `Order #${o.id}: ${rupees(o.price - o.received)} still due from the customer (total ${rupees(o.price)}, received ${rupees(o.received)})`)).join('')}
        <p class="mut">No message is sent to the customer.</p><div class="row-end">${owing.length
          ? '<button class="btnq" data-ok>Ship anyway</button><button class="btn" data-x>Don\'t ship</button>'
          : '<button class="btnq" data-x>Back</button><button class="btn" data-ok>Confirm and mark shipped</button>'}</div>`, { width: 520 });
      m.el.querySelector('[data-x]').onclick = m.close;
      const ok = m.el.querySelector('[data-ok]');
      ok.onclick = async () => {
        ok.disabled = true;
        try {
          await shipPost(`parcel/${p.id}/confirm`, { rev, picks: picks.map(o => ({ id: o.id, key: o.key, due: Math.max(0, o.price - o.received) })) });
        } catch (e) {
          m.el.innerHTML = `${shipMsg('bad', `Not saved. ${e.message} The photo is still in the Shipping Inbox and nothing was changed.`)}<div class="row-end"><button class="btn" data-x>OK</button></div>`;
          m.el.querySelector('[data-x]').onclick = m.close;
          await reload(); return;
        }
        m.close();
        delete sinbox.picks[p.id];
        sinbox.success = { ids: picks.map(o => o.id), courier: p.courier, docket: p.docket, count: 5 };
        await reload();
        clearInterval(sinbox.timer);
        sinbox.timer = setInterval(() => {
          if (!here() || !sinbox.success || !next()) { stop(); return; }
          if (--sinbox.success.count <= 0) goNext(); else draw();
        }, 1000);
      };
    };

    const pickFiles = done => {
      const input = document.createElement('input');
      input.type = 'file'; input.accept = 'image/*,.heic,.heif'; input.multiple = true;
      input.onchange = () => done(input.files);
      input.click();
    };

    function draw() {
      if (!here()) return;
      // Do not take a half typed number away; draw again when the box is left.
      const active = document.activeElement;
      if (active && el.contains(active) && active.matches('input')) { stale = true; return; }
      stale = false;
      setTop({ title: 'Shipping Inbox', actions: '<button class="btn2" id="sadd">Add label photos</button>' });
      document.getElementById('sadd').onclick = () => pickFiles(upload);
      const p = parcel();
      const scrolls = [...el.querySelectorAll('.scol')].map(c => c.scrollTop);
      el.innerHTML = `<div class="ship">${queue()}${sinbox.success ? success(sinbox.success) : p ? review(p) : `<div class="scol smid" style="grid-column:2/-1">${shipMsg('ok', 'No parcels pending.')}<p class="mut">Add label photos here or share them to the app on the phone. You can also drop pictures on this page.</p></div>`}</div>`;
      el.querySelectorAll('.scol').forEach((c, i) => { c.scrollTop = scrolls[i] || 0; });
      const q = s => el.querySelector(s), on = (s, f) => el.querySelectorAll(s).forEach(x => { x.onclick = () => f(x); });
      on('[data-open]', x => { stop(); sinbox.success = null; sinbox.sel = Number(x.dataset.open); sinbox.all = false; reload(); });
      on('[data-sort]', x => change('sort', { share: Number(x.dataset.sort) }));
      on('#snext', goNext);
      on('#sstay', () => { stop(); draw(); });
      if (!p || sinbox.success) return;
      const at = `parcel/${p.id}/`;
      if (p.photos.length) {
        const shot = p.photos[Math.min(sinbox.photo[p.id] || 0, p.photos.length - 1)];
        labelViewer(q('#sviewer'), shot, true, async region => {
          try { await shipPost(at + 'reread', { photo: shot, ...region }); shipParts[p.id] = { shot, region }; } catch (e) { toast(e.message, true); }
          await reload();
        });
      }
      const part = shipParts[p.id], canvas = q('#spart');
      if (part && canvas) {
        const source = new Image();
        source.onload = () => {
          const { left, top, right, bottom } = part.region;
          canvas.width = Math.max(1, (right - left) * source.naturalWidth); canvas.height = Math.max(1, (bottom - top) * source.naturalHeight);
          canvas.getContext('2d').drawImage(source, left * source.naturalWidth, top * source.naturalHeight, canvas.width, canvas.height, 0, 0, canvas.width, canvas.height);
        };
        source.src = shipUrl(part.shot);
      }
      on('[data-photo]', x => { sinbox.photo[p.id] = Number(x.dataset.photo); draw(); });
      on('[data-courier]', x => change(at + 'courier', { courier: x.dataset.courier }));
      on('[data-use]', x => change(at + 'docket', { docket: x.dataset.use }));
      const typed = (box, path, key) => {
        if (!box) return;
        const before = box.value;
        box.onkeydown = e => { if (e.key === 'Enter') box.blur(); };
        box.onblur = () => { if (box.value.trim() && box.value !== before) change(at + path, { [key]: box.value.trim() }); else if (stale) draw(); };
      };
      typed(q('#sdocket'), 'docket', 'docket');
      typed(q('#scourier'), 'courier', 'courier');
      on('#scopy', async () => toast(await copyText(p.docket) ? 'Docket copied' : 'Could not copy'));
      on('#sclearer', () => pickFiles(async files => {
        if (!files[0]) return;
        try { await api('/api/upload/parcel-photo?parcel=' + p.id, { method: 'POST', body: files[0] }); sinbox.photo[p.id] = p.photos.length; } catch (e) { toast(e.message, true); }
        await reload();
      }));
      on('[data-pick]', x => { sinbox.picks[p.id] = [Number(x.dataset.pick)]; reload(); });
      on('#scombine', () => { sinbox.picks[p.id] = picksOf(p).length > 1 ? [] : p.candidates.map(c => c.orderId); reload(); });
      on('#sall', () => { sinbox.all = !sinbox.all; draw(); });
      on('#sgroup', () => change(at + 'group', { into: p.sameAs }));
      on('#ssep', () => change(at + 'keep-separate'));
      on('#slater', () => { sinbox.later.add(p.id); const n = next(); sinbox.sel = n ? n.id : p.id; reload(); });
      on('#sdiscard', async () => { if (await confirmBox('Discard this parcel?', 'Its photo is deleted from the phone. No order is changed.', 'Discard', true)) change(at + 'discard'); });
      on('#sreview', () => confirmParcel(p));
    }

    el.ondragover = e => { if (here()) e.preventDefault(); };
    el.ondrop = e => { if (!here()) return; e.preventDefault(); upload(e.dataTransfer.files); };
    await reload();
    pages.parcels.refresh = async () => { if (here() && !sinbox.upload) await reload(); };
  },
  async refresh() {},
});

/* =========================== THE ORDER PAGE'S SHIPMENT CARD =========================== */
/** Orders shipped from the inbox, under the day they were shipped. */
function shippedList(rows) {
  if (!rows.length) return '';
  return '<div class="mut" style="font-size:13px">Recently shipped from here</div>' + byDay(rows, s => s.shippedAt).map(([day, group]) => `<div class="dayhead">${day}</div>
    <div class="shiplist">${group.map(s => `<a href="#/orders/${s.id}">${sareeThumb(s.photo, s.units)}<span><b>${esc(s.name)}</b>
      <div style="font-size:13px">${esc([s.courier, s.docket].filter(Boolean).join(' \u00B7 '))}</div>
      <div class="mut" style="font-size:12px">#${s.id} &middot; ${s.units} saree${s.units === 1 ? '' : 's'}</div>${mainOnlyNote(s)}${s.delivered ? '<span class="pill-s" style="background:var(--ok-soft);color:var(--ok-ink)">Delivered</span>' : ''}</span><i>&rsaquo;</i></a>`).join('')}</div>`).join('');
}

async function shipmentCard(box, orderId, customerWa, changed) {
  let s;
  try { s = (await api('/api/shipping/order/' + orderId)).shipment; } catch (e) { return; }
  if (!s || !box.isConnected) return;
  box.hidden = false;
  box.innerHTML = `<h2 class="h3">Shipment</h2><div class="kv"><span>${esc(s.courier)}</span><span>${esc(s.docket)}</span></div>
    ${s.photos.length ? `<div class="sflex" style="margin:8px 0">${s.photos.map(i => `<button class="sthumbb" data-photo="${i}" aria-label="Open parcel photo"><img class="sthumb" src="${shipUrl(i, 160)}" alt="Parcel photo"></button>`).join('')}</div>` : '<div class="mut" style="font-size:13px;margin:8px 0">No parcel photo.</div>'}
    ${s.photos.filter(i => s.removable.includes(i)).map(i => `<button class="btnq slink" data-remove="${i}">Remove the photo added later</button>`).join('')}
    <button class="btnq slink" id="sadd-label">Add label photo</button>
    ${s.sameParcel.length ? `<div class="mut" style="font-size:13px;margin-bottom:8px">Same parcel as ${s.sameParcel.map(i => `<a href="#/orders/${i}">#${i}</a>`).join(', ')}</div>` : ''}
    <div class="spair"><button class="btn" id="strack">Track shipment</button><button class="btn2" id="sshare">Reshare</button></div>
    ${s.canFix ? '<button class="btnq" id="sfix">Correct docket or undo shipped</button>' : ''}
    ${s.history.length ? `<div class="mut" style="font-size:12px;line-height:1.6;margin-top:10px"><b>History</b><br>${s.history.map(esc).join('<br>')}</div>` : ''}`;
  box.querySelectorAll('[data-photo]').forEach(x => x.onclick = () => {
    const m = modal('<div data-v></div><div class="row-end"><button class="btn" data-x>Close</button></div>', { width: 720 });
    labelViewer(m.el.querySelector('[data-v]'), Number(x.dataset.photo));
    m.el.querySelector('[data-x]').onclick = m.close;
  });
  box.querySelector('#sadd-label').onclick = () => {
    const input = document.createElement('input');
    input.type = 'file'; input.accept = 'image/*,.heic,.heif';
    input.onchange = () => { if (input.files[0]) addLabelDialog(orderId, input.files[0], changed); };
    input.click();
  };
  box.querySelectorAll('[data-remove]').forEach(x => x.onclick = () => removePhotoDialog(orderId, Number(x.dataset.remove), s, changed));
  box.querySelector('#strack').onclick = () => trackDialog(s);
  box.querySelector('#sshare').onclick = () => reshareDialog(orderId, s);
  const fix = box.querySelector('#sfix'); if (fix) fix.onclick = () => fixDialog(orderId, s, changed);
}

function trackDialog(s) {
  const url = s.trackingUrl;
  const note = !url ? 'No official page for this courier. Copy the number only.'
    : url.includes('indiapost') ? 'Copies the number and opens India Post. Paste it in the tracking box and complete the check there.'
      : 'Opens the courier\'s page with the number filled in. The number is also copied.';
  const m = modal(`<h2 class="h3">Track shipment</h2><p>${esc(s.courier)} &middot; <b>${esc(s.docket)}</b></p><p class="mut">${note}</p>${url ? `<div class="surl">${esc(url)}</div>` : ''}
    <div class="row-end" style="margin-top:14px"><button class="btnq" data-x>Close</button><button class="btn2" data-copy>Copy number</button>${url ? '<a class="btn" data-open target="_blank" rel="noopener noreferrer">Copy and open</a>' : ''}</div>`);
  const copy = async () => toast(await copyText(s.docket) ? 'Number copied' : 'Could not copy', false);
  m.el.querySelector('[data-x]').onclick = m.close;
  m.el.querySelector('[data-copy]').onclick = copy;
  const open = m.el.querySelector('[data-open]'); if (open) { open.href = url; open.addEventListener('click', copy); }
}

function reshareDialog(orderId, s) {
  const href = i => `/api/shipping/photo/${i}?download=1` + logo.query([`parcel-${i}`]);
  let box0 = null;
  const logo = logoControl({ kind: 'parcel', items: () => s.photos.map(i => ({ key: `parcel-${i}`, src: shipUrl(i), thumb: shipUrl(i, 160) })),
    changed: () => box0?.querySelectorAll('[data-parcel]').forEach(a => { a.href = href(a.dataset.parcel); }) });
  openComposer({
    ask: { kind: 'shipped', order: orderId }, title: 'Reshare tracking', intro: 'Nothing on the order changes.',
    extra: s.photos.length ? `<label class="check" style="cursor:pointer"><input type="checkbox" id="swith" style="accent-color:var(--plum)"> Include parcel photo</label>
      <div id="sphoto" hidden>${shipMsg('warn', 'The label shows your supplier\'s name and phone and any handwritten amount. The customer will see them. Download the photo and attach it in WhatsApp yourself.')}
        <div class="lghost"></div>
        <div class="sflex">${s.photos.map((i, n) => `<a class="btn2 small" data-parcel="${i}" href="/api/shipping/photo/${i}?download=1" download>Download photo${s.photos.length > 1 ? ' ' + (n + 1) : ''}</a>`).join('')}</div></div>` : '',
    wire: m => { box0 = m.el; const host = m.el.querySelector('.lghost'); if (host) logo.mount(host); const c = m.el.querySelector('#swith'); if (c) c.onchange = () => { m.el.querySelector('#sphoto').hidden = !c.checked; }; },
  });
}

function fixDialog(orderId, s, changed) {
  const m = modal(`<h2 class="h3">Fix a mistake</h2>${shipMsg('warn', 'If the customer already has this number they keep it. Nothing is sent to them; you can reshare yourself.')}
    ${s.sameParcel.length ? shipMsg('warn', `Applies to every order in this parcel: this one and ${s.sameParcel.map(i => '#' + i).join(', ')}.`) : ''}
    <label class="lbl">Reason (required, kept in history)</label><input class="inp" id="swhy">
    <label class="lbl" style="margin-top:12px">Docket number</label><div class="sflex" style="flex-wrap:nowrap"><input class="inp" id="snum" value="${esc(s.docket)}"><button class="btn2" data-save>Correct docket</button></div>
    <p class="mut" style="font-size:13px;margin-top:14px">Undo returns the order to ready to ship and the photo to the Shipping Inbox. The shipped and expected dates are cleared and kept in history; shipping again sets new ones.</p>
    <div class="err" id="derr"></div><div class="row-end"><button class="btnq" data-x>Close</button><button class="btn2" data-undo>Undo shipped</button></div>`, { width: 520 });
  const q = x => m.el.querySelector(x);
  const send = async (path, json, done) => {
    q('#derr').textContent = '';
    try { await shipPost(`order/${orderId}/${path}`, json); m.close(); toast(done); await changed(); }
    catch (e) { q('#derr').textContent = e.message; }
  };
  q('[data-x]').onclick = m.close;
  q('[data-save]').onclick = () => send('docket', { docket: q('#snum').value, reason: q('#swhy').value }, 'Docket corrected');
  q('[data-undo]').onclick = () => send('undo', { reason: q('#swhy').value }, 'Back to ready to ship');
}

/** The picked photo beside what the order says, before anything is saved. The photo is sent as it is. */
async function addLabelDialog(orderId, file, changed) {
  const url = URL.createObjectURL(file);
  const m = modal(`<h2 class="h3">Add label photo</h2><div data-v></div>
    <a href="${url}" target="_blank" rel="noopener">Open the photo full size</a><div data-body>${shipMsg('info', 'Reading the label on the phone\u2026')}</div>
    <div class="err" data-err></div><div class="row-end"><button class="btnq" data-x>Close</button><button class="btn" data-ok disabled>Attach photo</button></div>`, { width: 600, onClose: () => URL.revokeObjectURL(url) });
  const q = x => m.el.querySelector(x), body = q('[data-body]'), ok = q('[data-ok]'), err = q('[data-err]');
  q('[data-x]').onclick = m.close;
  // What has been ticked and typed stays when the photo is read again.
  const s = { c: null, areas: [], reading: false, seen: false, fill: false, typed: '', courier: '', docket: '' };
  const send = (path, extra = {}) => api(`/api/upload/${path}?` + new URLSearchParams({ order: orderId, areas: s.areas.join(';'), ...extra }), { method: 'POST', body: file });
  const ready = () => {
    const c = s.c;
    ok.disabled = !(c && !c.blocker && !s.reading && s.seen && (!c.mustType || s.typed.trim())
      && (!s.fill || ((!c.missingCourier || s.courier.trim()) && (!c.missingDocket || s.docket.trim()))));
  };
  const draw = () => {
    const c = s.c;
    const found = (c.suggestion ? [{ value: c.suggestion, source: '' }] : []).concat(c.choices);
    const order = c.docket.replace(/[\s-]/g, '').toUpperCase();
    const usable = !c.blocker && (c.mustType || (c.missingDocket && s.fill));
    const kv = (a, b) => `<div class="kv"><span>${a}</span><span>${esc(b)}</span></div>`;
    body.innerHTML = `${kv('This order', `${c.courier || 'No courier'} \u00b7 ${c.docket || 'No docket'}`)}${kv('On the photo', `${c.readCourier || 'Courier not read'}${found.length ? '' : ' \u00b7 No number read'}`)}
      ${c.viewEmpty ? shipMsg('warn', 'No number found in this view. Zoom closer or type it.') : ''}
      ${found.length ? `<div class="mut" style="font-size:13px;margin-top:6px">${c.suggestion ? 'Barcode and printed number agree' : 'Numbers read'}</div>
        <div class="sflex" style="margin-top:6px">${found.map(f => `<button class="chip ${f.value === order || f.value === s.typed || f.value === s.docket ? '' : 'off'}" data-use="${esc(f.value)}" ${usable ? '' : 'disabled'}>${esc((f.source ? f.source + ': ' : '') + f.value + (f.value === order ? ' \u2713 matches' : ''))}</button>`).join('')}</div>
        ${!c.blocker && c.missingDocket && !s.fill ? '<div class="mut" style="font-size:12px">Tick the box below to use one of these.</div>' : ''}` : ''}
      ${c.blocker ? shipMsg('bad', c.blocker) : `
      ${c.orderIds.length > 1 ? shipMsg('warn', `These orders share the parcel, and all get the photo: ${c.orderIds.map(i => '#' + i).join(', ')}.`) : ''}
      ${c.mustType ? `${shipMsg('warn', 'The reading does not show this order\'s docket. Look at the photo and type the number printed on it.')}<input class="inp" data-k="typed" value="${esc(s.typed)}" placeholder="Docket on the photo" aria-label="Docket on the photo">` : ''}
      ${c.missingCourier || c.missingDocket ? `<label class="check" style="margin-top:10px;cursor:pointer"><input type="checkbox" data-k="fill" ${s.fill ? 'checked' : ''} style="accent-color:var(--plum)"> Also add the missing tracking details to the order</label>
        ${s.fill && c.missingCourier ? `<input class="inp" data-k="courier" value="${esc(s.courier)}" list="scouriers" placeholder="Courier" aria-label="Courier" style="margin-top:8px"><datalist id="scouriers">${c.couriers.map(n => `<option value="${esc(n)}">`).join('')}</datalist>` : ''}
        ${s.fill && c.missingDocket ? `<input class="inp" data-k="docket" value="${esc(s.docket)}" placeholder="Docket number" aria-label="Docket number" style="margin-top:8px">` : ''}` : ''}
      <label class="check" style="margin-top:10px;cursor:pointer"><input type="checkbox" data-k="seen" ${s.seen ? 'checked' : ''} style="accent-color:var(--plum)"> I checked the photo: it is this order's label</label>
      <p class="mut" style="font-size:12px">Status, dates and payments stay as they are, tracking is never replaced, and nothing is sent.</p>`}`;
    body.querySelectorAll('[data-use]').forEach(b => b.onclick = () => { s[c.mustType ? 'typed' : 'docket'] = b.dataset.use; err.textContent = ''; draw(); });
    ready();
  };
  body.oninput = e => {
    const k = e.target.dataset.k;
    if (!k || e.target.type === 'checkbox') return;
    s[k] = e.target.value; err.textContent = ''; ready();
  };
  body.onchange = e => { const k = e.target.dataset.k; if (k && e.target.type === 'checkbox') { s[k] = e.target.checked; err.textContent = ''; draw(); } };
  const check = async () => {
    s.reading = true; err.textContent = ''; ready();
    try { s.c = await send('label-check'); draw(); }
    finally { s.reading = false; if (s.c) ready(); }
  };
  ok.onclick = async () => {
    ok.disabled = true;
    const c = s.c;
    try {
      await send('label-attach', { stamp: c.stamp, typed: s.typed, courier: s.fill && c.missingCourier ? s.courier : '', docket: s.fill && c.missingDocket ? s.docket : '' });
      m.close(); toast('Label photo added'); await changed();
    } catch (e) { err.textContent = e.message; ready(); }
  };
  delete shipViews.added;
  labelViewer(q('[data-v]'), 'added', false, async region => {
    const before = s.areas;
    s.areas = before.concat([[region.left, region.top, region.right, region.bottom].join(',')]).slice(-8);
    try { await check(); } catch (e) { s.areas = before; err.textContent = e.message; }
  }, url);
  try { await check(); } catch (e) { body.innerHTML = shipMsg('bad', e.message); }
}

function removePhotoDialog(orderId, photoId, s, changed) {
  const m = modal(`<h2 class="h3">Remove this photo?</h2>${shipMsg('warn', `The photo added later is deleted from the phone. The order, its tracking and other photos stay.${s.sameParcel.length ? ' It is also removed from ' + s.sameParcel.map(i => '#' + i).join(', ') + '.' : ''}`)}
    <label class="lbl">Reason (required, kept in history)</label><input class="inp" data-why><div class="err" data-err></div>
    <div class="row-end"><button class="btnq" data-x>Close</button><button class="btn" data-ok>Remove photo</button></div>`, { width: 520 });
  const q = x => m.el.querySelector(x);
  q('[data-x]').onclick = m.close;
  q('[data-ok]').onclick = async () => {
    try { await shipPost(`order/${orderId}/remove-photo`, { photo: photoId, reason: q('[data-why]').value }); m.close(); toast('Photo removed'); await changed(); }
    catch (e) { q('[data-err]').textContent = e.message; }
  };
}
