'use strict';
/* Customers: list, detail, add and edit, delivery addresses. */

const initials = n => (n.trim().split(/\s+/).slice(0, 2).map(w => w[0] || '').join('') || '?').toUpperCase();
const dateText = ms => ms ? new Date(ms).toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' }) : '-';
const digits = v => v.replace(/\D/g, '');

/* =========================== LIST =========================== */
const cl = { all: [], q: '', filter: 'ALL' };

function clFiltered() {
  const q = cl.q.trim().toLowerCase();
  return cl.all.filter(c => (cl.filter === 'ALL' || (cl.filter === 'REPEAT' && c.repeat) || (cl.filter === 'OWES' && c.owes)) &&
    (!q || c.name.toLowerCase().includes(q) || c.mobile.includes(q)));
}

function clDraw(el) {
  const shown = clFiltered();
  const chip = (k, label, n) => `<button class="chip${cl.filter === k ? '' : ' off'}" data-f="${k}" style="${cl.filter === k ? 'background:var(--fill);color:#fff' : ''}">${label} ${n}</button>`;
  const body = !cl.all.length
    ? `<div class="card" style="text-align:center;padding:48px"><h2 class="h3">No customers yet</h2><p class="mut" style="margin:0 0 16px">Add a customer, or they are added when you place an order.</p><a class="btn" href="#/customers/new">${PLUS}Add customer</a></div>`
    : !shown.length ? `<div class="card mut" style="text-align:center;padding:32px">No customers match.</div>`
    : `<div class="slist"><div class="thead"><span></span><span>Customer</span><span>Mobile</span><span>Orders</span><span>Last order</span><span></span></div>${shown.map(c => `<div class="crow2" data-id="${c.id}">
        <div class="av">${esc(initials(c.name))}</div><div style="min-width:0"><div style="font-weight:700;overflow:hidden;text-overflow:ellipsis;white-space:nowrap">${esc(c.name)}</div><div class="mut" style="font-size:12px">${c.addressCount} address${c.addressCount === 1 ? '' : 'es'}</div></div>
        <div>${esc(c.mobile) || '<span class="mut">-</span>'}</div><div style="font-weight:600">${c.orderCount}</div><div class="mut" style="font-size:13px">${dateText(c.lastOrderAt)}</div>
        <div>${c.owes ? '<span class="pill-s" style="background:var(--bad-soft2);color:var(--bad)">Owes payment</span>' : c.repeat ? '<span class="pill-s" style="background:var(--ok-soft);color:var(--ok-ink)">Repeat</span>' : ''}${c.advance ? ` <span class="pill-s" style="background:var(--warn-soft);color:var(--warn-ink)">Advance ${rupees(c.advance)}</span>` : ''}</div></div>`).join('')}</div>`;
  el.innerHTML = `<div class="tabs">${chip('ALL', 'All', cl.all.length)}${chip('REPEAT', 'Repeat', cl.all.filter(c => c.repeat).length)}${chip('OWES', 'Owes payment', cl.all.filter(c => c.owes).length)}</div>${body}`;
  el.querySelectorAll('[data-f]').forEach(b => b.onclick = () => { cl.filter = b.dataset.f; clDraw(el); });
  el.querySelectorAll('[data-id]').forEach(r => r.onclick = () => { location.hash = '#/customers/' + r.dataset.id; });
}

async function clLoad(el) { cl.all = (await api('/api/customers')).customers; clDraw(el); }

page('customers', {
  title: 'Customers', crumb: '',
  async render(el, args) {
    if (args[0] === 'new') return customerForm(el, 0);
    if (args[0]) return args[1] === 'edit' ? customerForm(el, Number(args[0])) : args[1] === 'address' ? addressForm(el, Number(args[0]), Number(args[2] || 0)) : customerDetail(el, Number(args[0]));
    setTop({ title: 'Customers', actions: `<div class="srch">${SEARCH}<input id="q" placeholder="Search name or mobile" value="${esc(cl.q)}"></div><a class="btn" href="#/customers/new">${PLUS}Add customer</a>` });
    document.getElementById('q').oninput = e => { cl.q = e.target.value; clDraw(el); };
    pages.customers.refresh = () => clLoad(el);
    await clLoad(el);
  },
  async refresh() {},
});

/* =========================== DETAIL =========================== */
async function customerDetail(el, id) {
  let c;
  const load = async () => { c = await api('/api/customers/' + id); };
  try { await load(); } catch (e) {
    setTop({ crumb: '<a href="#/customers" style="text-decoration:none">Customers</a>', title: 'Customer' });
    el.innerHTML = `<div class="card"><h2 class="h3">Customer not found</h2><p class="mut" style="margin:0 0 14px">They may have been deleted on the phone.</p><a class="btn2" href="#/customers">Back to customers</a></div>`; return;
  }
  /* One card for each cancelled order that holds money, so every action names its source order. */
  const advanceCards = c => {
    const held = c.orders.filter(o => o.advance > 0).sort((a, b) => a.id - b.id);
    return (held.length > 1 ? `<b>Advance you are holding: ${rupees(c.advance)}</b>` : '') + held.map(o => `<section class="card"><div class="kv"><span>Customer advance</span><span style="font-size:20px;color:var(--plum)">${rupees(o.advance)}</span></div>
      <a class="advsrc" href="#/orders/${o.id}" data-lines="${o.id}" data-from><b style="font-size:13px">From cancelled order #${o.id} &rsaquo;</b></a>
      <div class="advacts"><button class="btn" data-use>Use in new order</button><button class="btn2" data-ref="${o.id}">Refund customer</button></div></section>`).join('');
  };
  const newOrder = () => { localStorage.setItem('saayu.cartCustomer', String(id)); toast(`Add sarees to the cart from the Catalogue, then check out for ${c.name}`); location.hash = '#/sarees'; };
  const draw = () => {
    setTop({ crumb: `<a href="#/customers" style="text-decoration:none">Customers</a> / ${esc(c.name)}`, title: c.name,
      actions: `<button class="btn" id="newOrder">New order for ${esc(c.name.split(' ')[0])}</button><a class="btn2" href="#/customers/${id}/edit">Edit customer</a><button class="btnq" id="del" style="color:var(--bad)">Delete</button>` });
    el.innerHTML = `<div class="two" style="grid-template-columns:minmax(0,1fr) 420px"><div class="stack">
      <section class="card"><h2 class="h3">Orders</h2>${c.orders.length ? c.orders.map(o => `<div class="orow hist" data-o="${o.id}"><div style="width:48px;height:60px;border-radius:8px;overflow:hidden;background:var(--line2)">${o.cover ? `<img src="${photoUrl(o.cover, 120)}" style="width:100%;height:100%;object-fit:cover" alt="">` : ''}</div>
          <div style="min-width:0"><div style="font-weight:700">${esc(o.sareeName)}</div><div class="mut" style="font-size:12px">${o.colorName ? esc(o.colorName) + ' &middot; ' : ''}${dateText(o.orderedAt)}</div>${o.advance ? `<div style="font-size:12px;font-weight:600;color:var(--warn-ink)">Advance ${rupees(o.advance)}</div>` : ''}${mainOnlyNote(o)}</div>
          <div style="font-weight:700">${rupees(o.price)}</div><div><span class="pill-s" style="background:${o.cancelled ? 'var(--grey-soft)' : 'var(--blush)'};color:${o.cancelled ? 'var(--mut)' : 'var(--plumd)'}">${esc(o.state)}</span></div></div>`).join('') : '<p class="mut" style="margin:0">No orders yet.</p>'}</section>
      <section class="card"><div style="display:flex;align-items:center;margin-bottom:12px"><h2 class="h3" style="margin:0;flex:1">Delivery addresses</h2><a class="btn2" href="#/customers/${id}/address/0" style="height:36px;font-size:14px">Add address</a></div>
        <div class="agrid">${c.addresses.map(a => `<div class="addr${a.isDefault ? ' def' : ''}"><div style="display:flex;align-items:center;gap:8px"><b>${esc(a.label)}</b>${a.isDefault ? '<span class="pill-s" style="background:var(--blush);color:var(--plumd)">Default</span>' : ''}</div>
          <div style="font-size:14px;line-height:1.5">${esc(a.receiverName)}${a.receiverMobile ? ' &middot; ' + esc(a.receiverMobile) : ''}<br>${esc(a.text)}</div>
          <div style="display:flex;gap:14px;font-size:13px;font-weight:600"><a href="#/customers/${id}/address/${a.id}">Edit</a>${a.isDefault ? '' : `<a href="#" data-def="${a.id}">Make default</a>`}<a href="#" data-hide="${a.id}" style="color:var(--bad)">Remove</a></div></div>`).join('') || '<p class="mut" style="margin:0;grid-column:1/-1">No address yet. Add one so orders can be shipped.</p>'}</div></section></div>
      <div class="stack">${advanceCards(c)}<section class="card"><div style="display:flex;gap:16px;align-items:center"><div class="av big">${esc(initials(c.name))}</div><div><div style="font-size:20px;font-weight:700">${esc(c.name)}</div><div class="mut">${esc(c.mobile) || 'No mobile number'}</div></div></div>
        <div style="border-top:1px solid var(--line2);margin-top:16px;padding-top:6px"><div class="kv"><span>Orders</span><span>${c.orderCount}</span></div><div class="kv"><span>Spent</span><span>${rupees(c.spent)}</span></div></div></section>
        <section class="card"><h2 class="h3">Notes</h2><div style="font-size:14px;line-height:1.6;white-space:pre-wrap">${esc(c.notes) || '<span class="mut">No notes.</span>'}</div></section></div></div>`;
    el.querySelectorAll('[data-o]').forEach(r => r.onclick = () => { location.hash = '#/orders/' + r.dataset.o; });
    el.querySelectorAll('[data-def]').forEach(a => a.onclick = async e => { e.preventDefault(); try { await api(`/api/customers/${id}/addresses/${a.dataset.def}/default`, { method: 'POST', json: {} }); await load(); draw(); } catch (x) { toast(x.message, true); } });
    el.querySelectorAll('[data-hide]').forEach(a => a.onclick = async e => {
      e.preventDefault();
      if (!await confirmBox('Remove this address?', 'It will no longer be offered for new orders. Orders already placed keep their delivery address.', 'Remove', true)) return;
      try { await api(`/api/customers/${id}/addresses/${a.dataset.hide}`, { method: 'DELETE' }); await load(); draw(); } catch (x) { toast(x.message, true); }
    });
    document.getElementById('newOrder').onclick = newOrder;
    el.querySelectorAll('[data-use]').forEach(b => b.onclick = newOrder);
    el.querySelectorAll('[data-ref]').forEach(b => b.onclick = () => {
      const orderId = Number(b.dataset.ref);
      refundDialog(orderId, 'customer', c.name, c.orders.find(o => o.id === orderId).advance, async () => { await load(); draw(); });
    });
    hydratePics(el);
    document.getElementById('del').onclick = async () => {
      if (!await confirmBox('Delete this customer?', `${c.name} and any cancelled orders will be removed. A customer with payment history is kept. This cannot be undone.`, 'Delete', true)) return;
      try { await api('/api/customers/' + id, { method: 'DELETE' }); toast('Customer deleted'); location.hash = '#/customers'; }
      catch (e) { if (e.status === 409) await confirmBox('Cannot delete', e.message, 'OK'); else toast(e.message, true); }
    };
  };
  draw();
  pages.customers.refresh = async () => {
    try { await load(); draw(); } catch (e) { if (e.status === 404) { toast('This customer was deleted', true); location.hash = '#/customers'; } }
  };
}

/* =========================== ADD / EDIT =========================== */
const addrFields = (a, p = '') => `
  <label class="lbl" style="margin-top:14px">Address</label><textarea class="inp" id="${p}address" style="height:76px">${esc(a.address || '')}</textarea>
  <div class="g2" style="margin-top:14px"><div><label class="lbl">City / Village</label><input class="inp" id="${p}city" value="${esc(a.city || '')}"></div><div><label class="lbl">Taluka</label><input class="inp" id="${p}taluka" value="${esc(a.taluka || '')}"></div></div>
  <div class="g2" style="margin-top:14px"><div><label class="lbl">District</label><input class="inp" id="${p}district" value="${esc(a.district || '')}"></div><div><label class="lbl">State</label><input class="inp" id="${p}state" value="${esc(a.state || '')}"></div></div>
  <div style="margin-top:14px;width:50%;padding-right:7px"><label class="lbl">Pincode</label><input class="inp" id="${p}pincode" inputmode="numeric" value="${esc(a.pincode || '')}"></div>`;
const readAddr = (el, p = '') => Object.fromEntries(['address', 'city', 'taluka', 'district', 'state', 'pincode'].map(k => [k, el.querySelector('#' + p + k).value]));

/** The paste box: reads a message the customer filled in and fills the fields. */
function pasteBox() {
  return `<section class="card" style="background:var(--blush);border-color:var(--blush-line)"><h2 class="h3" style="color:var(--plumd)">Paste customer details</h2>
    <textarea class="inp" id="paste" style="height:92px;font-size:14px" placeholder="Paste the message the customer filled in: Name, Mobile, Address, Taluka, District, State, Pin code"></textarea>
    <div style="display:flex;gap:10px;align-items:center;margin-top:12px"><button class="btn2" id="read" style="height:40px;font-size:14px">Read details</button><span class="mut" id="readNote" style="font-size:13px"></span></div><div id="pasteOut"></div></section>`;
}

/**
 * Reads the pasted message into the form. Only empty fields are filled; the rest is offered as buttons.
 * [ids] maps the reader's field names to this form's inputs.
 */
async function readPaste(el, ids, changed) {
  const $ = s => el.querySelector(s);
  const text = $('#paste').value.trim();
  if (!text) { toast('Paste the message first', true); return; }
  const input = k => $('#' + ids[k]);
  const current = Object.fromEntries(Object.keys(ids).map(k => [k, input(k).value]));
  const p = await api('/api/customer-parse', { method: 'POST', json: { text, current } });
  if (!p.found) { $('#readNote').textContent = 'Nothing found in this message.'; $('#pasteOut').innerHTML = ''; return; }
  Object.keys(ids).forEach(k => { input(k).value = p[k] || ''; });
  changed();
  $('#readNote').textContent = 'Filled empty fields. Please check them.';
  let chips = p.chips;
  const draw = () => {
    $('#pasteOut').innerHTML = p.notes.map(n => `<div style="font-size:13px;margin-top:8px">${esc(n)}</div>`).join('')
      + `<div style="display:flex;flex-wrap:wrap;gap:8px;margin-top:${chips.length ? 10 : 0}px">${chips.map((c, i) => `<button class="btn2" data-chip="${i}" style="height:auto;min-height:34px;font-size:13px">${esc(c.label)}</button>`).join('')}</div>`;
    el.querySelectorAll('[data-chip]').forEach(b => b.onclick = () => {
      const chip = chips[Number(b.dataset.chip)];
      chips = chips.filter(c => c !== chip);
      if (chip.field === 'add') { const a = input('address'); a.value = a.value.trim() ? a.value + ', ' + chip.value : chip.value; }
      else {
        const box = input(chip.field), old = box.value;
        box.value = chip.value;
        if (old && old.toLowerCase() !== chip.value.toLowerCase()) chips.push({ field: chip.field, value: old, label: `Put back: ${old}` });
      }
      changed();
      draw();
    });
  };
  draw();
}

async function customerForm(el, id) {
  let c = { name: '', mobile: '', notes: '' };
  if (id) {
    try { c = await api('/api/customers/' + id); } catch (e) { el.innerHTML = '<div class="card"><h2 class="h3">Customer not found</h2><a class="btn2" href="#/customers">Back</a></div>'; setTop({ title: 'Edit customer' }); return; }
  }
  let dirty = false, saving = false;
  setTop({ crumb: `<a href="#/customers" style="text-decoration:none">Customers</a> / ${id ? 'Edit' : 'New'}`, title: id ? 'Edit customer' : 'New customer',
    actions: `<a class="btnq" href="#/customers${id ? '/' + id : ''}">Cancel</a><button class="btn" id="save">Save customer</button>` });
  el.innerHTML = `<div style="max-width:760px" class="stack">${id ? '' : pasteBox()}
    <section class="card"><div class="g2"><div><label class="lbl">Name</label><input class="inp" id="name" value="${esc(c.name)}"></div><div><label class="lbl">Mobile</label><input class="inp" id="mobile" inputmode="tel" value="${esc(c.mobile)}"></div></div>
      <div id="nameErr" class="err"></div>
      <label class="lbl" style="margin-top:14px">Notes</label><textarea class="inp" id="notes" style="height:90px">${esc(c.notes)}</textarea></section>
    ${id ? '<div class="mut" style="font-size:13px">Delivery addresses are on the customer page.</div>' : `<section class="card"><h2 class="h3" style="margin:0">Delivery address</h2><div class="mut" style="font-size:13px;margin:4px 0 0">Optional. You can add it later.</div>
      <label class="lbl" style="margin-top:14px">Name of this address</label><input class="inp" id="label" placeholder="Home">${addrFields({})}</section>`}</div>`;
  const $ = s => el.querySelector(s);
  el.querySelectorAll('input,textarea').forEach(i => i.addEventListener('input', () => { dirty = true; }));
  $('#mobile').oninput = e => { e.target.value = e.target.value.replace(/[^\d+ ]/g, ''); };
  if (!id) {
    $('#read').onclick = () => readPaste(el, { name: 'name', mobile: 'mobile', address: 'address', city: 'city', taluka: 'taluka', district: 'district', state: 'state', pincode: 'pincode' }, () => { dirty = true; });
  }
  leaveGuard = () => !dirty || confirm('Leave without saving?');
  window.onbeforeunload = () => (dirty ? 'Leave without saving?' : undefined);
  document.getElementById('save').onclick = async () => {
    if (saving) return;
    saving = true; $('#nameErr').textContent = ''; $('#name').classList.remove('bad');
    const body = { name: $('#name').value, mobile: $('#mobile').value, notes: $('#notes').value };
    if (!id) body.address = { label: $('#label').value, ...readAddr(el) };
    try {
      const r = await api(id ? '/api/customers/' + id : '/api/customers', { method: id ? 'PUT' : 'POST', json: body });
      dirty = false; window.onbeforeunload = null; toast('Saved to the phone'); location.hash = '#/customers/' + r.id;
    } catch (e) { $('#nameErr').textContent = e.message; $('#name').classList.add('bad'); $('#name').focus(); }
    finally { saving = false; }
  };
  if (!id) $('#paste').focus(); else $('#name').focus();
}

async function addressForm(el, customerId, addressId) {
  let c;
  try { c = await api('/api/customers/' + customerId); } catch (e) { el.innerHTML = '<div class="card"><h2 class="h3">Customer not found</h2><a class="btn2" href="#/customers">Back</a></div>'; setTop({ title: 'Address' }); return; }
  const existing = addressId ? c.addresses.find(a => a.id === addressId) : null;
  if (addressId && !existing) { el.innerHTML = '<div class="card"><h2 class="h3">Address not found</h2><a class="btn2" href="#/customers/' + customerId + '">Back</a></div>'; setTop({ title: 'Address' }); return; }
  const a = existing || { label: '', receiverName: c.name, receiverMobile: c.mobile, isDefault: !c.addresses.length };
  let dirty = false, saving = false;
  setTop({ crumb: `<a href="#/customers" style="text-decoration:none">Customers</a> / <a href="#/customers/${customerId}" style="text-decoration:none">${esc(c.name)}</a>`, title: existing ? 'Edit address' : 'New address',
    actions: `<a class="btnq" href="#/customers/${customerId}">Cancel</a><button class="btn" id="save">Save address</button>` });
  el.innerHTML = `<div style="max-width:760px" class="stack">${pasteBox()}<section class="card">
    <label class="lbl">Name of this address</label><input class="inp" id="label" placeholder="Home or Office" value="${esc(a.label)}">
    <div class="g2" style="margin-top:14px"><div><label class="lbl">Receiver name</label><input class="inp" id="rname" value="${esc(a.receiverName)}"></div><div><label class="lbl">Receiver mobile</label><input class="inp" id="rmobile" inputmode="tel" value="${esc(a.receiverMobile)}"></div></div>
    ${addrFields(a)}<label class="check" style="margin-top:16px;cursor:pointer"><input type="checkbox" id="def" ${a.isDefault ? 'checked' : ''}> Use as the default address</label>
    <div id="err" class="err"></div><div class="mut" style="font-size:12px;margin-top:10px">Changing an address later does not change orders already placed.</div></section></div>`;
  const $ = s => el.querySelector(s);
  el.querySelectorAll('input,textarea').forEach(i => i.addEventListener('input', () => { dirty = true; }));
  $('#read').onclick = () => readPaste(el, { name: 'rname', mobile: 'rmobile', address: 'address', city: 'city', taluka: 'taluka', district: 'district', state: 'state', pincode: 'pincode' }, () => { dirty = true; });
  leaveGuard = () => !dirty || confirm('Leave without saving?');
  window.onbeforeunload = () => (dirty ? 'Leave without saving?' : undefined);
  document.getElementById('save').onclick = async () => {
    if (saving) return;
    saving = true; $('#err').textContent = '';
    const body = { label: $('#label').value, receiverName: $('#rname').value, receiverMobile: $('#rmobile').value, isDefault: $('#def').checked, ...readAddr(el) };
    try {
      await api(existing ? `/api/customers/${customerId}/addresses/${addressId}` : `/api/customers/${customerId}/addresses`, { method: existing ? 'PUT' : 'POST', json: body });
      dirty = false; window.onbeforeunload = null; toast('Address saved'); location.hash = '#/customers/' + customerId;
    } catch (e) { $('#err').textContent = e.message; }
    finally { saving = false; }
  };
  $('#label').focus();
}
