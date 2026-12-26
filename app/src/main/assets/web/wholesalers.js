'use strict';
/* Wholesalers: list with what is owed and held, the account, paying, add and edit. */

const wl = { all: [] };

async function wlLoad(el) {
  wl.all = (await api('/api/wholesaler-overview')).wholesalers;
  wholesalerCache = null;
  const shown = wl.all.filter(w => !w.removed || w.owed || w.credit || w.toReview);
  const sum = k => shown.reduce((a, w) => a + w.totals[k], 0);
  const totals = { confirmation: sum('confirmation'), customer: sum('customer'), review: sum('review'), payable: sum('payable') };
  const total = sum('owed'), credit = shown.reduce((a, w) => a + w.credit, 0);
  el.innerHTML = !wl.all.length
    ? `<div class="card" style="text-align:center;padding:48px"><h2 class="h3">No suppliers yet</h2><p class="mut" style="margin:0 0 16px">Add the supplier you buy sarees from.</p><a class="btn" href="#/wholesalers/new">${PLUS}Add supplier</a></div>`
    : `<div class="card" style="background:var(--blush);border-color:var(--blush-line);max-width:560px"><div class="kv"><span style="font-weight:700">Owed</span><span style="font-size:28px;font-weight:700;color:var(--plumd);white-space:nowrap">${rupees(total)}</span></div>${payBreakdown(totals)}${credit ? `<div class="kv"><span>Credit held (separate)</span><span>${rupees(credit)}</span></div><div class="mut" style="font-size:13px">Credit is never netted against what you owe.</div>` : ''}</div>
      ${wlSection('Active', wl.all.filter(w => !w.removed))}${wlSection(`Archived (${wl.all.filter(w => w.removed).length})`, wl.all.filter(w => w.removed))}`;
  el.querySelectorAll('[data-id]').forEach(c => c.onclick = e => { if (!e.target.closest('a,button')) location.hash = '#/wholesalers/' + c.dataset.id; });
  el.querySelectorAll('[data-back]').forEach(b => b.onclick = () => {
    const w = wl.all.find(x => x.id === Number(b.dataset.back));
    wlReactivate(w.id, w.name, w.sareeCount, () => wlLoad(el));
  });
}

function wlSection(title, list) {
  if (!list.length) return '';
  return `<h2 class="h3" style="margin:6px 0 -4px">${title}</h2><div class="grid" style="grid-template-columns:repeat(auto-fill,minmax(min(340px,100%),1fr))">${list.map(w => `<div class="card" data-id="${w.id}" style="cursor:pointer"><div style="display:flex;align-items:center;gap:12px"><div class="av">${esc(initials(w.name))}</div><div style="flex:1;min-width:0"><div style="font-weight:700;font-size:17px">${esc(w.name)}</div><div class="mut" style="font-size:13px">${w.removed ? `Archived &middot; ${plural(w.sareeCount, 'saree')} hidden` : `${plural(w.sareeCount, 'saree')} &middot; delivery ${w.deliveryDays} days &middot; margin ${rupees(w.margin)}`}</div></div></div>
        <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;margin-top:16px"><div style="flex:1;display:flex;gap:8px;flex-wrap:wrap">${wlChips(w)}</div>${w.removed ? `<button class="btn2" data-back="${w.id}" style="height:40px;font-size:14px">Reactivate</button>` : ''}</div>
        ${!w.removed || w.owed ? `<div style="margin-top:12px">${w.owed ? `<div class="kv"><span>Owed</span><span style="font-weight:700">${rupees(w.owed)}</span></div>` : ''}${w.owed ? payBreakdown(w.totals) : ''}
          ${w.totals.payable ? `<a class="btn" href="#/wholesalers/${w.id}/pay" data-pay style="width:100%;justify-content:center;margin-top:10px">Pay supplier &middot; ${rupees(w.totals.payable)}</a>` : `<button class="btn" disabled style="width:100%;justify-content:center;margin-top:10px">Pay supplier</button><div class="mut" style="font-size:13px;margin-top:4px">${esc(w.reason)}</div>`}
          ${w.needsReview ? `<div class="mut" style="font-size:13px">${plural(w.needsReview, 'order')} shipped with money owing and not on the older-debt list.</div>` : ''}</div>` : ''}</div>`).join('')}</div>`;
}

/** Asks, then brings an archived wholesaler back. If an active one has its name, asks for another. */
async function wlReactivate(id, name, sareeCount, done) {
  if (!await confirmBox(`Reactivate ${name}?`, `Its ${plural(sareeCount, 'saree')} go back into the Catalogue and new orders. Orders, payments and credit stay as they are.`, 'Reactivate')) return;
  const send = async newName => {
    await api(`/api/wholesalers/${id}/reactivate`, { method: 'POST', json: newName ? { name: newName } : {} });
    wholesalerCache = null; toast('Supplier reactivated'); await done();
  };
  try { await send(); }
  catch (e) {
    if (!e.data?.nameTaken) { toast(e.message, true); return; }
    const m = modal(`<h2 class="h3" style="margin-bottom:8px">Rename and reactivate</h2><p class="mut" style="margin:0 0 14px;line-height:1.5">${esc(e.message)}. Give the one coming back a different name. The two are not merged.</p><label class="lbl">Supplier name</label><input class="inp" id="rn" value="${esc(name)}"><div class="err" id="rnerr"></div>
      <div class="row-end" style="flex-wrap:wrap"><button class="btnq" data-no>Cancel</button><button class="btn" data-yes>Rename and reactivate</button></div>`);
    m.el.querySelector('[data-no]').onclick = () => m.close();
    m.el.querySelector('[data-yes]').onclick = async () => {
      const v = m.el.querySelector('#rn').value.trim();
      if (!v) { m.el.querySelector('#rnerr').textContent = 'Enter the supplier name'; return; }
      try { await send(v); m.close(); } catch (x) { m.el.querySelector('#rnerr').textContent = x.message; }
    };
    m.el.querySelector('#rn').focus();
  }
}

page('wholesalers', {
  title: 'Suppliers', crumb: '',
  async render(el, args) {
    if (args[0] === 'new') return wholesalerForm(el, 0);
    if (args[0] && args[1] === 'edit') return wholesalerForm(el, Number(args[0]));
    if (args[0]) return args[1] === 'pay' ? wholesalerDetail(el, Number(args[0])) : wholesalerAccount(el, Number(args[0]));
    setTop({ title: 'Suppliers', actions: `<a class="btn" href="#/wholesalers/new">${PLUS}Add supplier</a>` });
    pages.wholesalers.refresh = () => wlLoad(el);
    await wlLoad(el);
  },
  async refresh() {},
});

const plural = (n, word) => `${n} ${word}${n === 1 ? '' : 's'}`;

/** Where the money owed stands; lines with nothing in them are left out. */
const payBreakdown = t => [['Waiting for supplier confirmation', t.confirmation], ['Waiting for customer payment', t.customer], ['Needs review', t.review], ['Payable now', t.payable]]
  .filter(r => r[1] > 0 || r[0] === 'Payable now').map(r => `<div class="kv"><span>${r[0]}</span><span>${rupees(r[1])}</span></div>`).join('');

/** Held and owed, never netted. */
function wlChips(w) {
  const chips = [];
  if (w.credit) chips.push(`<span class="pill-s ok">Credit ${rupees(w.credit)}</span>`);
  if (w.toReview) chips.push(`<span class="pill-s warn">${w.toReview} to review</span>`);
  return chips.join('') || (w.owed ? '' : '<span class="pill-s" style="background:var(--grey-soft);color:var(--mut)">Nothing held or owed</span>');
}

function creditCard(r) {
  const amount = (label, value, strong) => `<div><div class="mut" style="font-size:12px">${label}</div><div style="font-weight:700;${strong ? 'font-size:19px;color:var(--plum)' : ''}">${rupees(value)}</div></div>`;
  return `<div class="card csrc"><div class="csrc-head"><a href="#/orders/${r.orderId}"><b>Order #${r.orderId} &rsaquo;</b></a><span class="mut">${r.cancelledAt ? dateText(r.cancelledAt) : 'Date not recorded'}</span></div>
    <div style="font-size:14px">${[r.customerName, r.reason || 'Reason not recorded', r.splitFrom ? 'part of order #' + r.splitFrom : ''].filter(Boolean).map(esc).join(' &middot; ')}</div>
    <div class="csrc-lines">${r.lines.map(i => `<div class="sline">${sareeThumb(i.photo, i.quantity)}<span><b>${esc(i.name)}</b><div class="mut" style="font-size:13px">${[i.code, i.color, 'Qty ' + i.quantity].filter(Boolean).map(esc).join(' &middot; ')}</div>${mainOnlyNote(i)}</span></div>`).join('')}</div>
    <div class="csrc-sums">${amount('Credit', r.credit)}${amount('Used', r.used)}${amount('Refunded', r.refunded)}${amount('Remaining', r.remaining, true)}</div>
    ${r.remaining === 0 ? '<div class="mut" style="font-size:12px;font-weight:700">Settled</div>' : r.lines.length > 1 ? '<div class="mut" style="font-size:12px">Credit is recorded for the order as a whole, not per saree.</div>' : ''}</div>`;
}

function creditHistory(list, sources) {
  if (!list.length) return '<div class="card mut">No credit history.</div>';
  // Every history line comes out of one of the source orders, so its sarees are already here.
  const sarees = Object.fromEntries(sources.map(r => [r.orderId, r.lines]));
  return `<div class="card"><div class="mut" style="font-size:13px;margin-bottom:6px">Newest first. Right: the change, then the credit held after it.</div>${list.map(e => {
    const used = e.kind === 'USED';
    const title = used ? 'Used on order #' + e.usedOn : e.kind === 'REFUNDED' ? 'Refunded to you &middot; ' + esc((METHODS.find(m => m[0] === e.method) || [0, e.method])[1]) : 'Credit from cancelled order #' + e.orderId;
    const sub = e.kind === 'ARRIVED' ? esc(e.reason || 'Reason not recorded') : ['From order #' + e.orderId, e.note].filter(Boolean).map(esc).join(' &middot; ');
    const lines = sarees[e.orderId] || [], first = lines[0] || {};
    return `<a class="chist" href="#/orders/${used ? e.usedOn : e.orderId}"><span>${sareeThumb(first.photo, lines.reduce((n, i) => n + i.quantity, 0))}${first.mainOnly ? '<span class="mut" style="font-size:10px">Main photo</span>' : ''}</span><span class="mut">${e.date ? dateText(e.date) : 'Date not recorded'}</span><span><b>${title} &rsaquo;</b><span class="mut">${sub}</span></span><span style="text-align:right"><b>${e.change > 0 ? '+' : ''}${rupees(e.change)}</b><span class="mut">${rupees(e.held)}</span></span></a>`;
  }).join('')}</div>`;
}

/** Permanent delete, only for a supplier nothing refers to. The phone decides; this only asks and shows. */
async function wlDelete(id, button, reload) {
  const gone = () => { if (store.wholesaler === id) store.wholesaler = 0; wholesalerCache = null; location.hash = '#/wholesalers'; };
  const show = (r, changed) => {
    if (r.result === 'gone') { toast('This supplier was already deleted'); return gone(); }
    const archive = (r.result === 'linked' || r.result === 'beforeLock') && !r.archived;
    const why = r.result === 'only' ? 'It is your only supplier. Add another supplier first.'
      : r.result === 'beforeLock' ? 'It was added before supplier changes were locked, and there are orders. The app cannot tell whether a saree with orders was once moved away from it. Nothing is changed or guessed.'
        : `${changed ? 'Not deleted. It was used a moment ago.' : 'It is part of your records:'}<div style="margin-top:8px">${r.lines.map(l => `<div class="kv"><span>${esc(l[0])}</span><span>${esc(l[1])}</span></div>`).join('')}</div>`;
    const m = modal(`<h2 class="h3" style="margin-bottom:8px">&ldquo;${esc(r.name)}&rdquo; cannot be deleted</h2><div class="mut" style="line-height:1.6">${why}</div>
      ${r.archived ? '<p class="mut">It stays archived. Nothing changed.</p>' : archive ? '<p class="mut">Archive hides its sarees from the Catalogue and new orders. Orders, money and photos stay.</p>' : ''}
      <div class="row-end" style="margin-top:18px"><button class="btnq" id="dx">Close</button>${archive ? '<button class="btn" id="da">Archive instead</button>' : ''}</div>`, { width: 480 });
    m.el.querySelector('#dx').onclick = m.close;
    if (archive) m.el.querySelector('#da').onclick = async () => {
      try { await api('/api/wholesalers/' + id, { method: 'DELETE' }); m.close(); toast('Supplier archived'); gone(); } catch (e) { toast(e.message, true); }
    };
  };
  button.disabled = true;
  try {
    const r = await api(`/api/wholesalers/${id}/delete-check`);
    if (r.result !== 'eligible') return show(r, false);
    const text = `It has no sarees, drafts, orders, payments or credit. Its name, WhatsApp number, delivery days and margin are removed.${r.oldWords ? ' Old, unused terms and message words stored for this supplier by an early version are removed too. Your shared terms and templates stay.' : ''} This cannot be undone; a backup made earlier still has it.`;
    if (!await confirmBox(`Delete “${r.name}”?`, text, `Delete “${r.name}”`, true)) return;
    const done = await api(`/api/wholesalers/${id}/delete-permanently`, { method: 'POST', json: {} });
    if (done.deleted) { toast('Supplier deleted'); return gone(); }
    await reload().catch(() => {});
    show(done, true);
  } catch (e) { toast(e.message, true); } finally { button.disabled = false; }
}

/** What one wholesaler holds of yours and, separately, what you owe them. View only. */
async function wholesalerAccount(el, id) {
  let a, tab = 'outstanding';
  const load = async () => { a = await api(`/api/wholesalers/${id}/account`); };
  try { await load(); } catch (e) {
    setTop({ crumb: '<a href="#/wholesalers" style="text-decoration:none">Suppliers</a>', title: 'Supplier' });
    el.innerHTML = '<div class="card"><h2 class="h3">Supplier not found</h2><a class="btn2" href="#/wholesalers">Back to suppliers</a></div>'; return;
  }
  const draw = () => {
    setTop({ crumb: `<a href="#/wholesalers" style="text-decoration:none">Suppliers</a> / ${esc(a.name)}`, title: a.name,
      actions: a.removed ? '<button class="btn" id="wl-back">Reactivate</button>' : `${a.totals.payable ? `<a class="btn" href="#/wholesalers/${id}/pay">Pay ${rupees(a.totals.payable)}</a>` : `<a class="btn2" href="#/wholesalers/${id}/pay">Payments</a>`}<a class="btn2" href="#/wholesalers/${id}/edit">Edit supplier</a><button class="btnq" id="wl-remove" style="color:var(--bad)">Archive</button>` });
    const list = (rows, none) => rows.length ? rows.map(creditCard).join('') : `<div class="card mut">${none}</div>`;
    const tabs = [['outstanding', `Outstanding (${a.outstanding.length})`], ['settled', `Settled (${a.settled.length})`], ['history', 'History']];
    const n = a.toReview.length;
    el.innerHTML = `<div class="stack" style="max-width:860px">
      <div class="ctot"><div class="card held"><div class="mut">Credit held for you</div><b>${rupees(a.credit)}</b><div class="mut">${a.outstanding.length ? plural(a.outstanding.length, 'cancelled order') : '&nbsp;'}</div></div>
        <div class="card"><div class="mut">You owe</div><b>${rupees(a.owed)}</b><div class="mut">${a.owingCount ? plural(a.owingCount, 'sent order') : '&nbsp;'}</div></div></div>
      ${a.owed ? `<div class="card">${payBreakdown(a.totals)}</div>` : ''}
      <div class="mut" style="font-size:13px">${a.removed ? 'Archived. Its sarees are hidden from the Catalogue and new orders. Orders, payments and credit are unchanged.' : 'Shown separately. Credit is taken off a payment only when you choose it.'}</div>
      <div class="tabs">${tabs.map(t => `<button class="chip${tab === t[0] ? '' : ' off'}" data-tab="${t[0]}" aria-pressed="${tab === t[0]}">${t[1]}</button>`).join('')}</div>
      ${tab === 'outstanding' ? list(a.outstanding, 'No credit is held.') : tab === 'settled' ? list(a.settled, 'Nothing has been settled yet.') : creditHistory(a.history, [...a.outstanding, ...a.settled])}
      ${n && tab === 'outstanding' ? `<a class="banner" href="#/money/review">${n} old cancelled order${n === 1 ? ' is' : 's are'} not reviewed yet and not counted. <b>Review &rsaquo;</b></a>` : ''}
      <button class="btnq" id="wl-delete" style="color:var(--bad);align-self:flex-start">Delete supplier</button></div>`;
    document.getElementById('wl-delete').onclick = e => wlDelete(id, e.target, async () => { await load(); draw(); });
    el.querySelectorAll('[data-tab]').forEach(b => b.onclick = () => { tab = b.dataset.tab; draw(); });
    const back = document.getElementById('wl-back');
    if (back) back.onclick = async () => {
      const row = (await api('/api/wholesaler-overview')).wholesalers.find(w => w.id === id);
      wlReactivate(id, a.name, row ? row.sareeCount : 0, async () => { await load(); draw(); });
    };
    const remove = document.getElementById('wl-remove');
    if (remove) remove.onclick = async () => {
      const w = await api('/api/wholesalers/' + id);
      if (!await confirmBox('Archive this supplier?', `${w.name} will no longer be offered. Its ${plural(w.sareeCount, 'saree')} are hidden from the Catalogue and new orders; orders and money stay as they are. You can reactivate it under Archived.${w.totalOwed ? ` You still owe ${rupees(w.totalOwed)}.` : ''}${a.credit ? ` It still holds ${rupees(a.credit)} of your money.` : ''}`, 'Archive', true)) return;
      try { await api('/api/wholesalers/' + id, { method: 'DELETE' }); if (store.wholesaler === id) store.wholesaler = 0; wholesalerCache = null; toast('Supplier archived'); location.hash = '#/wholesalers'; } catch (e) { toast(e.message, true); }
    };
  };
  draw();
  pages.wholesalers.refresh = async () => { try { await load(); draw(); } catch (e) { /* keeps what is shown */ } };
}

async function wholesalerDetail(el, id) {
  let l;
  const skipped = new Set();
  let method = 'UPI', paying = false, credit = {};
  const load = async () => { l = await api('/api/wholesalers/' + id); };
  try { await load(); } catch (e) {
    setTop({ crumb: '<a href="#/wholesalers" style="text-decoration:none">Suppliers</a>', title: 'Supplier' });
    el.innerHTML = '<div class="card"><h2 class="h3">Supplier not found</h2><a class="btn2" href="#/wholesalers">Back to suppliers</a></div>'; return;
  }
  const draw = () => {
    const sel = l.owing.filter(o => o.payable > 0 && !skipped.has(o.orderId));
    const selTotal = sel.reduce((a, o) => a + o.payable, 0);
    const used = Object.values(credit).reduce((a, b) => a + b, 0);
    const cash = Math.max(0, selTotal - used);
    setTop({ crumb: `<a href="#/wholesalers" style="text-decoration:none">Suppliers</a> / <a href="#/wholesalers/${id}" style="text-decoration:none">${esc(l.name)}</a>`, title: 'Pay ' + l.name, actions: '' });
    el.innerHTML = `<div class="two" style="grid-template-columns:minmax(0,1fr) 380px"><div class="stack">
      <section class="card"><h2 class="h3">Orders to pay</h2>${l.owing.length ? l.owing.map(o => `<label class="orow" style="grid-template-columns:28px 48px minmax(0,1fr) 110px;cursor:pointer"><input type="checkbox" data-o="${o.orderId}" ${o.payable ? (skipped.has(o.orderId) ? '' : 'checked') : 'disabled'} style="accent-color:var(--plum);width:18px;height:18px"><span data-pic="${o.orderId}"></span>
        <div><div style="font-weight:700">${esc(o.sareeName)}</div><div class="mut" style="font-size:12px">${esc(o.customerName)} &middot; order #${o.orderId} &middot; sent ${o.sentAt ? dateText(o.sentAt) : '-'}</div>${o.block ? `<div style="font-size:12px;font-weight:700">${esc(o.block)}</div>` : o.payable < o.owed ? `<div style="font-size:12px;font-weight:700">Payable now ${rupees(o.payable)}</div>` : ''}</div><div style="font-weight:700;text-align:right">${rupees(o.owed)}</div></label>`).join('') : '<p class="mut" style="margin:0">Nothing to pay. All sent orders are paid for.</p>'}</section>
      <section class="card"><h2 class="h3">Payment history</h2>${l.history.length ? l.history.map(h => `<div class="orow" style="grid-template-columns:48px minmax(0,1fr) 100px 120px;cursor:default"><span data-pic="${h.orderId}"></span><div><div style="font-weight:600">${esc(h.sareeName)}</div><div class="mut" style="font-size:12px">${esc(h.customerName)} &middot; order #${h.orderId}</div></div><div class="mut" style="font-size:13px">${h.kind === 'TRANSFER' ? 'Credit from #' + h.linkedOrderId : h.kind === 'REFUND' ? 'Refunded to you' : esc((METHODS.find(m => m[0] === h.method) || [0, h.method])[1])}<br>${dateText(h.paidAt)}</div><div style="text-align:right;font-weight:700">${rupees(h.amount)}</div></div>`).join('') : '<p class="mut" style="margin:0">No payments yet.</p>'}</section></div>
      <div class="stack"><section class="card" style="position:sticky;top:0"><div class="kv"><span>Total owed</span><span style="font-size:20px;color:var(--plum)">${rupees(l.totalOwed)}</span></div>${l.owing.length ? payBreakdown(l.totals) : ''}<div class="kv"><span>Paid this month</span><span>${rupees(l.paidThisMonth)}</span></div>${l.credit ? `<div class="kv"><span>Your credit here</span><span>${rupees(l.credit)}</span></div>` : ''}
        ${l.owing.length ? `<div style="border-top:1px solid var(--line2);margin-top:10px;padding-top:14px"><div id="cred" style="margin-bottom:12px"></div><label class="lbl">Method</label>${methodSelect()}
          <button class="btn" id="pay" style="width:100%;justify-content:center;margin-top:14px"${sel.length ? '' : ' disabled'}>${used && !cash ? `Use credit for ${sel.length}` : `Mark ${sel.length} as paid`} &middot; ${rupees(used && !cash ? selTotal : cash)}</button>
          <div class="mut" style="font-size:12px;margin-top:8px;line-height:1.5">This records that you paid. Send the money yourself, then click here.</div></div>` : ''}
        <div style="border-top:1px solid var(--line2);margin-top:14px;padding-top:10px;font-size:14px;line-height:1.7"><div class="mut">${esc(l.whatsapp) || 'No WhatsApp number'}</div><div class="mut">Delivery ${l.deliveryDays} days &middot; margin ${rupees(l.margin)} &middot; ${l.freeShipping ? 'free shipping' : 'shipping charged'}</div><div class="mut">${l.sareeCount} saree${l.sareeCount === 1 ? '' : 's'}</div></div></section></div></div>`;
    hydratePics(el);
    el.querySelectorAll('[data-o]').forEach(c => c.onchange = () => { const o = Number(c.dataset.o); c.checked ? skipped.delete(o) : skipped.add(o); credit = {}; draw(); });
    balanceCard(document.getElementById('cred'), 'credit', l.creditSources, credit, selTotal, use => { credit = use; draw(); });
    const m = document.getElementById('method'); if (m) { m.value = method; m.onchange = () => { method = m.value; }; }
    const pay = document.getElementById('pay');
    if (pay) pay.onclick = async () => {
      if (paying || !sel.length) return;
      if (!await confirmBox('Mark as paid?', `Record ${rupees(cash)} paid to ${l.name} for ${sel.length} order${sel.length > 1 ? 's' : ''}${used ? `, and ${rupees(used)} of credit used` : ''}.`, 'Mark paid')) return;
      paying = true;
      try { const r = await api(`/api/wholesalers/${id}/pay`, { method: 'POST', json: { orderIds: sel.map(o => o.orderId), method, credit } }); toast(`${rupees(r.paid)} recorded as paid`); skipped.clear(); credit = {}; }
      catch (e) { toast(e.message, true); }
      paying = false; await load(); draw();
    };
  };
  draw();
  pages.wholesalers.refresh = async () => {
    try { await load(); const keep = new Set(l.owing.map(o => o.orderId)); [...skipped].forEach(o => { if (!keep.has(o)) skipped.delete(o); }); draw(); }
    catch (e) { if (e.status === 404) { toast('This supplier was archived', true); location.hash = '#/wholesalers'; } }
  };
}

async function wholesalerForm(el, id) {
  let w = { name: '', whatsapp: '', deliveryDays: 6, margin: 200, freeShipping: true };
  if (id) { try { w = await api('/api/wholesalers/' + id); } catch (e) { el.innerHTML = '<div class="card"><h2 class="h3">Supplier not found</h2><a class="btn2" href="#/wholesalers">Back</a></div>'; setTop({ title: 'Edit supplier' }); return; } }
  let dirty = false, saving = false;
  setTop({ crumb: `<a href="#/wholesalers" style="text-decoration:none">Suppliers</a> / ${id ? 'Edit' : 'New'}`, title: id ? 'Edit supplier' : 'New supplier',
    actions: `<a class="btnq" href="#/wholesalers${id ? '/' + id : ''}">Cancel</a><button class="btn" id="save">Save supplier</button>` });
  el.innerHTML = `<div style="max-width:640px" class="stack"><section class="card"><label class="lbl">Supplier name</label><input class="inp" id="name" value="${esc(w.name)}">
    <label class="lbl" style="margin-top:14px">WhatsApp number</label><input class="inp" id="wa" inputmode="tel" value="${esc(w.whatsapp)}" placeholder="Orders are sent to this number">
    <div class="g2" style="margin-top:14px"><div><label class="lbl">Delivery days</label><input class="inp" id="days" inputmode="numeric" value="${w.deliveryDays}"></div><div><label class="lbl">Usual margin &#8377;</label><input class="inp" id="margin" inputmode="numeric" value="${w.margin}"></div></div>
    <label class="check" style="margin-top:16px;cursor:pointer"><input type="checkbox" id="free" ${w.freeShipping ? 'checked' : ''} style="accent-color:var(--plum)"> The supplier ships free</label><div class="err" id="err"></div></section>
    <div class="mut" style="font-size:13px">The terms for customers are the same for all suppliers. They are in Message Templates.</div></div>`;
  el.querySelectorAll('input').forEach(i => i.addEventListener('input', () => { dirty = true; }));
  leaveGuard = () => !dirty || confirm('Leave without saving?');
  window.onbeforeunload = () => (dirty ? 'Leave without saving?' : undefined);
  document.getElementById('save').onclick = async () => {
    if (saving) return;
    saving = true; document.getElementById('err').textContent = '';
    try {
      const r = await api(id ? '/api/wholesalers/' + id : '/api/wholesalers', { method: id ? 'PUT' : 'POST', json: { name: document.getElementById('name').value, whatsapp: document.getElementById('wa').value, deliveryDays: parseInt(document.getElementById('days').value, 10) || 0, margin: parseInt(document.getElementById('margin').value, 10) || 0, freeShipping: document.getElementById('free').checked } });
      dirty = false; window.onbeforeunload = null; wholesalerCache = null; toast('Saved to the phone'); location.hash = '#/wholesalers/' + r.id;
    } catch (e) {
      const other = e.data?.archivedId;
      if (!other) document.getElementById('err').textContent = e.message;
      else if (await confirmBox(`${e.data.name} is archived`, `It has ${plural(e.data.sareeCount, 'saree')}. Reactivate it to get them back, or use another name.`, 'Reactivate it')) {
        try {
          await api(`/api/wholesalers/${other}/reactivate`, { method: 'POST', json: {} });
          dirty = false; window.onbeforeunload = null; wholesalerCache = null; toast('Supplier reactivated'); location.hash = '#/wholesalers/' + other;
        } catch (x) { document.getElementById('err').textContent = x.message; }
      }
    }
    finally { saving = false; }
  };
  document.getElementById('name').focus();
}
