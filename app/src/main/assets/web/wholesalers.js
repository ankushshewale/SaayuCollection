'use strict';
/* Wholesalers: list with what is owed, paying, add and edit. */

const wl = { all: [] };

async function wlLoad(el) {
  wl.all = (await api('/api/wholesaler-overview')).wholesalers;
  wholesalerCache = null;
  const total = wl.all.reduce((a, w) => a + w.owed, 0);
  el.innerHTML = !wl.all.length
    ? `<div class="card" style="text-align:center;padding:48px"><h2 class="h3">No wholesalers yet</h2><p class="mut" style="margin:0 0 16px">Add the wholesaler you buy sarees from.</p><a class="btn" href="#/wholesalers/new">${PLUS}Add wholesaler</a></div>`
    : `<div class="card" style="display:flex;align-items:center;gap:20px;background:var(--blush);border-color:#EAC9CD"><div style="flex:1"><div class="mut" style="font-size:13px;font-weight:600">You owe wholesalers</div><div style="font-size:32px;font-weight:700;color:var(--plumd)">${rupees(total)}</div></div><div class="mut" style="font-size:13px;max-width:320px;line-height:1.5">Owed once an order is sent to the wholesaler and not yet paid for.</div></div>
      <div class="grid" style="grid-template-columns:repeat(auto-fill,minmax(340px,1fr))">${wl.all.map(w => `<div class="card" data-id="${w.id}" style="cursor:pointer"><div style="display:flex;align-items:center;gap:12px"><div class="av">${esc(initials(w.name))}</div><div style="flex:1;min-width:0"><div style="font-weight:700;font-size:17px">${esc(w.name)}</div><div class="mut" style="font-size:13px">${w.sareeCount} saree${w.sareeCount === 1 ? '' : 's'} &middot; delivery ${w.deliveryDays} days &middot; margin ${rupees(w.margin)}</div></div></div>
        <div style="display:flex;align-items:center;margin-top:16px"><div style="flex:1"><div class="mut" style="font-size:12px">To pay</div><div style="font-size:22px;font-weight:700;${w.owed ? 'color:var(--plum)' : 'color:var(--mut)'}">${rupees(w.owed)}</div></div>${w.owed ? `<a class="btn" href="#/wholesalers/${w.id}" data-pay style="height:40px;font-size:14px">Pay wholesaler</a>` : '<span class="pill-s" style="background:#E4F2EA;color:#1E6B45">All paid</span>'}</div></div>`).join('')}</div>`;
  el.querySelectorAll('[data-id]').forEach(c => c.onclick = () => { location.hash = '#/wholesalers/' + c.dataset.id; });
}

page('wholesalers', {
  title: 'Wholesalers', crumb: '',
  async render(el, args) {
    if (args[0] === 'new') return wholesalerForm(el, 0);
    if (args[0]) return args[1] === 'edit' ? wholesalerForm(el, Number(args[0])) : wholesalerDetail(el, Number(args[0]));
    setTop({ title: 'Wholesalers', actions: `<a class="btn" href="#/wholesalers/new">${PLUS}Add wholesaler</a>` });
    pages.wholesalers.refresh = () => wlLoad(el);
    await wlLoad(el);
  },
  async refresh() {},
});

async function wholesalerDetail(el, id) {
  let l;
  const skipped = new Set();
  let method = 'UPI', paying = false;
  const load = async () => { l = await api('/api/wholesalers/' + id); };
  try { await load(); } catch (e) {
    setTop({ crumb: '<a href="#/wholesalers" style="text-decoration:none">Wholesalers</a>', title: 'Wholesaler' });
    el.innerHTML = '<div class="card"><h2 class="h3">Wholesaler not found</h2><a class="btn2" href="#/wholesalers">Back to wholesalers</a></div>'; return;
  }
  const draw = () => {
    const sel = l.owing.filter(o => !skipped.has(o.orderId));
    const selTotal = sel.reduce((a, o) => a + o.owed, 0);
    setTop({ crumb: `<a href="#/wholesalers" style="text-decoration:none">Wholesalers</a> / ${esc(l.name)}`, title: 'Pay ' + l.name,
      actions: `<a class="btn2" href="#/wholesalers/${id}/edit">Edit wholesaler</a><button class="btnq" id="remove" style="color:var(--bad)">Remove</button>` });
    el.innerHTML = `<div class="two" style="grid-template-columns:minmax(0,1fr) 380px"><div class="stack">
      <section class="card"><h2 class="h3">Orders to pay</h2>${l.owing.length ? l.owing.map(o => `<label class="orow" style="grid-template-columns:28px minmax(0,1fr) 110px;cursor:pointer"><input type="checkbox" data-o="${o.orderId}" ${skipped.has(o.orderId) ? '' : 'checked'} style="accent-color:var(--plum);width:18px;height:18px">
        <div><div style="font-weight:700">${esc(o.sareeName)}</div><div class="mut" style="font-size:12px">${esc(o.customerName)} &middot; order #${o.orderId} &middot; sent ${o.sentAt ? dateText(o.sentAt) : '-'}</div></div><div style="font-weight:700;text-align:right">${rupees(o.owed)}</div></label>`).join('') : '<p class="mut" style="margin:0">Nothing to pay. All sent orders are paid for.</p>'}</section>
      <section class="card"><h2 class="h3">Payment history</h2>${l.history.length ? l.history.map(h => `<div class="orow" style="grid-template-columns:minmax(0,1fr) 100px 120px;cursor:default"><div><div style="font-weight:600">${esc(h.sareeName)}</div><div class="mut" style="font-size:12px">${esc(h.customerName)} &middot; order #${h.orderId}</div></div><div class="mut" style="font-size:13px">${esc((METHODS.find(m => m[0] === h.method) || [0, h.method])[1])}<br>${dateText(h.paidAt)}</div><div style="text-align:right;font-weight:700">${rupees(h.amount)}</div></div>`).join('') : '<p class="mut" style="margin:0">No payments yet.</p>'}</section></div>
      <div class="stack"><section class="card" style="position:sticky;top:0"><div class="kv"><span>Total to pay</span><span style="font-size:20px;color:var(--plum)">${rupees(l.totalOwed)}</span></div><div class="kv"><span>Paid this month</span><span>${rupees(l.paidThisMonth)}</span></div>
        ${l.owing.length ? `<div style="border-top:1px solid var(--line2);margin-top:10px;padding-top:14px"><label class="lbl">Method</label>${methodSelect()}
          <button class="btn" id="pay" style="width:100%;justify-content:center;margin-top:14px"${sel.length ? '' : ' disabled'}>Mark ${sel.length} as paid &middot; ${rupees(selTotal)}</button>
          <div class="mut" style="font-size:12px;margin-top:8px;line-height:1.5">This records that you paid. Send the money yourself, then click here.</div></div>` : ''}
        <div style="border-top:1px solid var(--line2);margin-top:14px;padding-top:10px;font-size:14px;line-height:1.7"><div class="mut">${esc(l.whatsapp) || 'No WhatsApp number'}</div><div class="mut">Delivery ${l.deliveryDays} days &middot; margin ${rupees(l.margin)} &middot; ${l.freeShipping ? 'free shipping' : 'shipping charged'}</div><div class="mut">${l.sareeCount} saree${l.sareeCount === 1 ? '' : 's'}</div></div></section></div></div>`;
    el.querySelectorAll('[data-o]').forEach(c => c.onchange = () => { const o = Number(c.dataset.o); c.checked ? skipped.delete(o) : skipped.add(o); draw(); });
    const m = document.getElementById('method'); if (m) { m.value = method; m.onchange = () => { method = m.value; }; }
    const pay = document.getElementById('pay');
    if (pay) pay.onclick = async () => {
      if (paying || !sel.length) return;
      if (!await confirmBox('Mark as paid?', `Record ${rupees(selTotal)} paid to ${l.name} for ${sel.length} order${sel.length > 1 ? 's' : ''}.`, 'Mark paid')) return;
      paying = true;
      try { const r = await api(`/api/wholesalers/${id}/pay`, { method: 'POST', json: { orderIds: sel.map(o => o.orderId), method } }); toast(`${rupees(r.paid)} recorded as paid`); skipped.clear(); }
      catch (e) { toast(e.message, true); }
      paying = false; await load(); draw();
    };
    document.getElementById('remove').onclick = async () => {
      if (!await confirmBox('Remove this wholesaler?', `${l.name} will no longer be offered. Its ${l.sareeCount} saree${l.sareeCount === 1 ? '' : 's'} and old orders stay on the phone.${l.totalOwed ? ` You still owe ${rupees(l.totalOwed)}.` : ''}`, 'Remove', true)) return;
      try { await api('/api/wholesalers/' + id, { method: 'DELETE' }); if (store.wholesaler === id) store.wholesaler = 0; wholesalerCache = null; toast('Wholesaler removed'); location.hash = '#/wholesalers'; } catch (e) { toast(e.message, true); }
    };
  };
  draw();
  pages.wholesalers.refresh = async () => {
    try { await load(); const keep = new Set(l.owing.map(o => o.orderId)); [...skipped].forEach(o => { if (!keep.has(o)) skipped.delete(o); }); draw(); }
    catch (e) { if (e.status === 404) { toast('This wholesaler was removed', true); location.hash = '#/wholesalers'; } }
  };
}

async function wholesalerForm(el, id) {
  let w = { name: '', whatsapp: '', deliveryDays: 6, margin: 200, freeShipping: true };
  if (id) { try { w = await api('/api/wholesalers/' + id); } catch (e) { el.innerHTML = '<div class="card"><h2 class="h3">Wholesaler not found</h2><a class="btn2" href="#/wholesalers">Back</a></div>'; setTop({ title: 'Edit wholesaler' }); return; } }
  let dirty = false, saving = false;
  setTop({ crumb: `<a href="#/wholesalers" style="text-decoration:none">Wholesalers</a> / ${id ? 'Edit' : 'New'}`, title: id ? 'Edit wholesaler' : 'New wholesaler',
    actions: `<a class="btnq" href="#/wholesalers${id ? '/' + id : ''}">Cancel</a><button class="btn" id="save">Save wholesaler</button>` });
  el.innerHTML = `<div style="max-width:640px" class="stack"><section class="card"><label class="lbl">Wholesaler name</label><input class="inp" id="name" value="${esc(w.name)}">
    <label class="lbl" style="margin-top:14px">WhatsApp number</label><input class="inp" id="wa" inputmode="tel" value="${esc(w.whatsapp)}" placeholder="Orders are sent to this number">
    <div class="g2" style="margin-top:14px"><div><label class="lbl">Delivery days</label><input class="inp" id="days" inputmode="numeric" value="${w.deliveryDays}"></div><div><label class="lbl">Usual margin &#8377;</label><input class="inp" id="margin" inputmode="numeric" value="${w.margin}"></div></div>
    <label class="check" style="margin-top:16px;cursor:pointer"><input type="checkbox" id="free" ${w.freeShipping ? 'checked' : ''} style="accent-color:var(--plum)"> The wholesaler ships free</label><div class="err" id="err"></div></section>
    <div class="mut" style="font-size:13px">The terms for customers are the same for all wholesalers. They are in Settings.</div></div>`;
  el.querySelectorAll('input').forEach(i => i.addEventListener('input', () => { dirty = true; }));
  leaveGuard = () => !dirty || confirm('Leave without saving?');
  window.onbeforeunload = () => (dirty ? 'Leave without saving?' : undefined);
  document.getElementById('save').onclick = async () => {
    if (saving) return;
    saving = true; document.getElementById('err').textContent = '';
    try {
      const r = await api(id ? '/api/wholesalers/' + id : '/api/wholesalers', { method: id ? 'PUT' : 'POST', json: { name: document.getElementById('name').value, whatsapp: document.getElementById('wa').value, deliveryDays: parseInt(document.getElementById('days').value, 10) || 0, margin: parseInt(document.getElementById('margin').value, 10) || 0, freeShipping: document.getElementById('free').checked } });
      dirty = false; window.onbeforeunload = null; wholesalerCache = null; toast('Saved to the phone'); location.hash = '#/wholesalers/' + r.id;
    } catch (e) { document.getElementById('err').textContent = e.message; }
    finally { saving = false; }
  };
  document.getElementById('name').focus();
}
