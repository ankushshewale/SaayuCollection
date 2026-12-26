'use strict';
/* Advances, credits, refunds, out of stock and the review of old cancelled orders. The phone does every check again. */

const REASONS = ['Out of stock', 'Customer cancelled', 'Other'];

/** A saree's thumbnail, a neutral block without a photo, and the number of sarees when more than one. */
const sareeThumb = (photo, count) => `<span class="sthumbx">${photo ? `<img loading="lazy" src="${photoUrl(photo, 160)}" alt="">` : '<span class="nophoto">No photo</span>'}${count > 1 ? `<b>&times;${count}</b>` : ''}</span>`;
const mainOnlyNote = i => i.mainOnly ? '<div class="mut" style="font-size:11px">Ordered color photo not available. Main photo shown.</div>' : '';
const sareeLine = i => `<div class="sline">${sareeThumb(i.photo)}<span><b>${esc(i.name)}</b><div class="mut" style="font-size:13px">${i.color ? esc(i.color) + ' ' : ''}&times; ${i.quantity}</div>${mainOnlyNote(i)}</span></div>`;

/**
 * Fills the places that only name an order: [data-pic="12"] gets one thumbnail for it,
 * [data-lines="12"] a line for each of its sarees.
 */
async function hydratePics(root) {
  const spots = [...root.querySelectorAll('[data-pic],[data-lines]')];
  if (!spots.length) return;
  let found;
  try { found = (await api('/api/pics?orders=' + [...new Set(spots.map(e => e.dataset.pic || e.dataset.lines))].join(','))).orders; }
  catch (e) { return; }
  spots.forEach(e => {
    const items = found[e.dataset.pic || e.dataset.lines] || [];
    if (e.dataset.pic) e.innerHTML = sareeThumb(items[0] && items[0].photo, items.reduce((a, i) => a + i.quantity, 0)) + (items[0] && 'note' in e.dataset ? mainOnlyNote(items[0]) : '');
    else if ('from' in e.dataset) { if (items.length) e.innerHTML = items.map(i => sourceSaree(i, e.dataset.lines)).join(''); }
    else e.innerHTML = items.map(sareeLine).join('');
  });
}

/** A saree of a cancelled order that holds an advance: ordered colour, and the order it came from. */
const sourceSaree = (i, orderId) => `<div class="sline">${sareeThumb(i.photo)}<span><b>${esc(i.name)}</b><div class="mut" style="font-size:13px">${i.color ? esc(i.color) + ' &middot; ' : ''}&times; ${i.quantity}</div>${mainOnlyNote(i)}<div style="font-size:13px;font-weight:600">From cancelled order #${orderId} &rsaquo;</div></span></div>`;

const sourceLine = s => [s.sareeName, s.customerName, s.cancelledAt ? 'cancelled ' + dateText(s.cancelledAt) : ''].filter(Boolean).join(' \u00B7 ');

/**
 * Money held elsewhere that can pay part of this. Off until a source and an amount are chosen.
 * Draws itself into [host]; [chosen] is {orderId: rupees}.
 */
function balanceCard(host, title, sources, chosen, limit, onChange) {
  if (!host) return;
  const available = sources.reduce((a, s) => a + Math.max(0, s.available), 0);
  const ids = Object.keys(chosen);
  if (!available && !ids.length) { host.innerHTML = ''; return; }
  const used = ids.reduce((a, k) => a + chosen[k], 0);
  host.innerHTML = `<div class="card" style="padding:12px 14px;display:flex;align-items:center;gap:12px;flex-wrap:wrap"><div style="flex:1;min-width:200px">${ids.length
    ? `<b>${esc(title[0].toUpperCase() + title.slice(1))} ${rupees(used)}</b><div class="mut" style="font-size:13px">From ${ids.map(k => 'order #' + k).join(', ')} &middot; ${available - used > 0 ? rupees(available - used) + ' left over' : 'nothing left over'}</div>`
    : `<b>Use ${esc(title)}</b><div class="mut" style="font-size:13px">${rupees(available)} available &middot; ${sources.filter(s => s.available > 0).map(s => 'order #' + s.orderId).join(', ')}</div>`}</div>
    <button type="button" class="btn2" data-choose style="height:36px;font-size:14px">${ids.length ? 'Change' : 'Choose'}</button>${ids.length ? '<button type="button" class="btnq" data-remove>Remove</button>' : ''}</div>`;
  host.querySelector('[data-choose]').onclick = () => balanceDialog(title, sources, chosen, limit, onChange);
  const rm = host.querySelector('[data-remove]');
  if (rm) rm.onclick = () => onChange({});
}

function balanceDialog(title, sources, chosen, limit, onApply) {
  const list = sources.filter(s => s.available > 0);
  const m = modal(`<h2 class="h3" style="margin-bottom:6px">Use ${esc(title)}</h2><p class="mut" style="margin:0 0 12px;font-size:13px">Tick a source, then enter the amount. ${rupees(limit)} is due.</p>
    <div class="stack" style="gap:10px">${list.map(s => `<div class="card" style="padding:12px 14px"><label class="check" style="cursor:pointer"><input type="checkbox" data-s="${s.orderId}" ${chosen[s.orderId] ? 'checked' : ''} style="accent-color:var(--plum)"> <span data-pic="${s.orderId}"></span> <b>Order #${s.orderId} &middot; ${rupees(s.available)} available</b></label>
      <div class="mut" style="font-size:13px">${esc(sourceLine(s))}</div><div data-box="${s.orderId}" style="display:flex;gap:8px;margin-top:8px"><input class="inp" data-v="${s.orderId}" inputmode="numeric" placeholder="Amount to use" value="${chosen[s.orderId] || ''}"><button type="button" class="btn2" data-all="${s.orderId}">Use all</button></div></div>`).join('')}</div>
    <div class="err" id="berr"></div><div class="row-end" style="margin-top:18px"><button class="btnq" data-x>Cancel</button><button class="btn" data-ok></button></div>`, { width: 500 });
  const q = s => m.el.querySelector(s);
  const read = () => Object.fromEntries(list.filter(s => q(`[data-s="${s.orderId}"]`).checked).map(s => [s.orderId, parseInt(q(`[data-v="${s.orderId}"]`).value, 10) || 0]));
  const check = () => {
    list.forEach(s => { q(`[data-box="${s.orderId}"]`).style.display = q(`[data-s="${s.orderId}"]`).checked ? 'flex' : 'none'; });
    const a = read(), total = Object.values(a).reduce((x, y) => x + y, 0);
    const over = list.find(s => (a[s.orderId] || 0) > s.available);
    const problem = over ? `Only ${rupees(over.available)} is on order #${over.orderId}` : total > limit ? `Only ${rupees(limit)} is due` : '';
    q('#berr').textContent = problem;
    q('[data-ok]').textContent = 'Apply ' + rupees(total);
    q('[data-ok]').disabled = !!problem || !Object.keys(a).length || Object.values(a).some(v => v <= 0);
  };
  m.el.querySelectorAll('input').forEach(i => i.oninput = i.onchange = check);
  m.el.querySelectorAll('[data-all]').forEach(b => b.onclick = () => {
    const s = list.find(x => x.orderId === Number(b.dataset.all));
    const others = Object.entries(read()).filter(([k]) => Number(k) !== s.orderId).reduce((x, [, v]) => x + v, 0);
    q(`[data-v="${s.orderId}"]`).value = Math.min(s.available, Math.max(0, limit - others));
    check();
  });
  q('[data-x]').onclick = m.close;
  q('[data-ok]').onclick = () => { const a = read(); m.close(); onApply(a); };
  check();
  hydratePics(m.el);
}

const reasonFields = preset => `<label class="lbl">Why?</label><div style="display:flex;gap:8px;flex-wrap:wrap">${REASONS.map(r => `<button type="button" class="chip${r === preset ? '' : ' off'}" data-r="${r}">${r}</button>`).join('')}</div>
  <input class="inp" id="rnote" placeholder="What happened" style="margin-top:10px;display:none">`;
function wireReason(el, preset, changed) {
  let reason = preset;
  el.querySelectorAll('[data-r]').forEach(b => b.onclick = () => {
    reason = b.dataset.r;
    el.querySelectorAll('[data-r]').forEach(x => { x.className = 'chip' + (x === b ? '' : ' off'); });
    el.querySelector('#rnote').style.display = reason === 'Other' ? 'block' : 'none';
    changed();
  });
  return () => { const note = el.querySelector('#rnote').value.trim(); return reason === 'Other' && note ? 'Other: ' + note : reason; };
}

/** Cancel the whole order. [onCancel] gets the reason. */
function cancelDialog(d, onCancel) {
  const m = modal(`<h2 class="h3" style="margin-bottom:10px">Cancel this order?</h2><div class="stack" style="gap:8px;margin-bottom:12px">${d.items.map(sareeLine).join('')}</div>${reasonFields('')}
    <div style="margin-top:12px;font-size:14px;line-height:1.7">${d.received > 0 ? `<div>${rupees(d.received)} from the customer stays as their advance.</div>` : ''}${d.paidOut > 0 ? `<div>${rupees(d.paidOut)} you paid stays as credit with the supplier.</div>` : ''}<div class="mut">No money is received or paid.</div></div>
    <div class="row-end" style="margin-top:18px"><button class="btnq" data-x>Keep order</button><button class="btn" data-ok disabled>Cancel order</button></div>`, { width: 480 });
  const ok = m.el.querySelector('[data-ok]');
  const reason = wireReason(m.el, '', () => { ok.disabled = false; });
  m.el.querySelector('[data-x]').onclick = m.close;
  ok.onclick = () => { m.close(); onCancel(reason()); };
}

/** Pick the unavailable sarees, check the money, then save. */
function outOfStockDialog(d, id, onDone) {
  const units = {};
  let plan = null, asked = 0;
  const m = modal('', { width: 560 });
  const post = (path, json) => api(`/api/orders/${id}/${path}`, { method: 'POST', json });
  const pick = () => {
    m.el.innerHTML = `<h2 class="h3" style="margin-bottom:6px">Which are out of stock?</h2><p class="mut" style="margin:0 0 12px;font-size:13px">The rest of the order stays as it is.</p>
      <div class="stack" style="gap:10px">${d.items.map(i => `<div class="card" style="padding:12px 14px;display:flex;align-items:center;gap:12px;flex-wrap:wrap"><label class="check" style="cursor:pointer;flex:1;min-width:220px"><input type="checkbox" data-i="${i.id}" ${units[i.id] ? 'checked' : ''} style="accent-color:var(--plum)"> ${sareeThumb(i.photo)} <span style="min-width:0"><b>${esc(i.name)}</b><div class="mut" style="font-size:13px">${i.color ? esc(i.color) + ' &middot; ' : ''}${i.quantity} &times; ${rupees(i.unitPrice)}</div>${mainOnlyNote(i)}</span></label>
        ${i.quantity > 1 ? `<span class="mut" style="font-size:13px">How many</span><input class="inp" data-n="${i.id}" inputmode="numeric" style="width:70px" value="${units[i.id] || ''}">` : ''}</div>`).join('')}</div>
      <div style="margin-top:14px">${reasonFields('Out of stock')}</div><div class="row-end" style="margin-top:18px"><button class="btnq" data-x>Close</button><button class="btn" data-next>Review</button></div>`;
    let reason = wireReason(m.el, 'Out of stock', () => {});
    const next = m.el.querySelector('[data-next]');
    const update = () => { next.disabled = !Object.keys(units).length; };
    d.items.forEach(i => {
      const box = m.el.querySelector(`[data-i="${i.id}"]`), n = m.el.querySelector(`[data-n="${i.id}"]`);
      box.onchange = () => { if (box.checked) units[i.id] = units[i.id] || 1; else delete units[i.id]; if (n) n.value = units[i.id] || ''; update(); };
      if (n) n.oninput = () => { const v = Math.min(i.quantity, parseInt(n.value, 10) || 0); if (v > 0) units[i.id] = v; else delete units[i.id]; box.checked = v > 0; update(); };
    });
    update();
    m.el.querySelector('[data-x]').onclick = m.close;
    next.onclick = async () => {
      const mine = ++asked;
      try { const r = await post('split-plan', { units }); if (mine !== asked) return; plan = r.plan; } catch (e) { toast(e.message, true); return; }
      if (!plan) { toast('This order has changed. Close and try again.', true); return; }
      review(reason());
    };
  };
  const review = reason => {
    const p = plan, count = Object.values(units).reduce((a, b) => a + b, 0);
    const kv = (a, b) => `<div class="kv"><span>${a}</span><span>${b}</span></div>`;
    const ask = (key, range, text) => p.whole || range.fixed ? '' : `<label class="lbl" style="margin-top:10px">${text} ${rupees(range.min)} to ${rupees(range.max)}</label><input class="inp" id="${key}" inputmode="numeric">`;
    const leaving = d.items.filter(i => units[i.id]).map(i => sareeLine({ ...i, quantity: units[i.id] })).join('');
    m.el.innerHTML = `<h2 class="h3" style="margin-bottom:10px">Check before saving</h2><b style="font-size:13px">Being cancelled</b><div class="stack" style="gap:8px;margin:6px 0 12px">${leaving}</div>${p.whole
      ? `<p style="margin:0 0 8px">Every saree is chosen, so the whole order is cancelled.</p>${p.paid ? kv('Customer advance', rupees(p.paid)) : ''}${p.paidOut ? kv('Supplier credit', rupees(p.paidOut)) : ''}`
      : `${ask('cm', p.customer, "Only part is paid. How much of the customer's money goes with these sarees?")}${ask('wm', p.wholesaler, 'How much of your payment goes with them?')}<div class="g2" style="margin-top:12px"><div class="card" style="padding:12px 14px" id="stays"></div><div class="card" style="padding:12px 14px" id="goes"></div></div>`}
      <div class="mut" style="font-size:13px;margin-top:10px">No money is received or paid.</div><div class="err" id="derr"></div>
      <div class="row-end" style="margin-top:18px"><button class="btnq" data-back>Back</button><button class="btn" data-save>${p.whole ? 'Cancel the order' : 'Cancel ' + count + (count === 1 ? ' saree' : ' sarees')}</button></div>`;
    const value = (key, range) => {
      if (p.whole || range.fixed) return range.min;
      const v = parseInt(m.el.querySelector('#' + key).value, 10);
      return v >= range.min && v <= range.max ? v : null;
    };
    const save = m.el.querySelector('[data-save]');
    const update = () => {
      const c = value('cm', p.customer), w = value('wm', p.wholesaler);
      save.disabled = !p.whole && (c === null || w === null);
      if (p.whole) return;
      m.el.querySelector('#stays').innerHTML = `<b>Stays on this order</b>${kv('Sells for', rupees(p.newSelling))}${kv('Costs', rupees(p.newCost))}${c === null ? '' : kv('Customer paid', rupees(p.paid - c))}${w === null ? '' : kv('You paid', rupees(p.paidOut - w))}`;
      m.el.querySelector('#goes').innerHTML = `<b>Cancelled</b>${kv('Sells for', rupees(p.removedSelling))}${kv('Costs', rupees(p.removedCost))}${c === null ? '' : kv('Customer advance', rupees(c))}${w === null ? '' : kv('Supplier credit', rupees(w))}`;
    };
    m.el.querySelectorAll('input').forEach(i => { i.oninput = update; });
    update();
    m.el.querySelector('[data-back]').onclick = pick;
    save.onclick = async () => {
      save.disabled = true;
      try {
        await post('cancel-units', { units, reason, snapshot: p.snapshot, customerMoney: p.whole || p.customer.fixed ? null : value('cm', p.customer), wholesalerMoney: p.whole || p.wholesaler.fixed ? null : value('wm', p.wholesaler) });
        m.close(); toast('Saved'); await onDone();
      } catch (e) { m.el.querySelector('#derr').textContent = e.message; save.disabled = false; }
    };
  };
  pick();
}

/** Records money really returned. [side] is 'customer' or 'wholesaler'. */
function refundDialog(id, side, who, most, onDone) {
  const today = new Date(Date.now() - new Date().getTimezoneOffset() * 60000).toISOString().slice(0, 10);
  // Money already kept as advance is refunded from there, not from what was paid over the total.
  const from = side === 'held' ? 'held' : '';
  if (side === 'held') side = 'customer';
  const title = side === 'customer' ? 'Refund customer' : 'Supplier refunded me';
  const m = modal(`<h2 class="h3" style="margin-bottom:6px">${title}</h2><div class="stack" style="gap:8px;margin-bottom:10px" data-lines="${id}"></div><p class="mut" style="margin:0 0 12px;font-size:13px;line-height:1.5">${side === 'customer' ? 'Money you return to ' + esc(who) : 'Money ' + esc(who) + ' returns to you'} from order #${id}. Up to ${rupees(most)}. Send the money yourself, then record it here.</p>
    <label class="lbl">Amount &#8377;</label><div style="display:flex;gap:8px"><input class="inp" id="amt" inputmode="numeric"><button type="button" class="btn2" data-all>Full ${rupees(most)}</button></div>
    <label class="lbl" style="margin-top:12px">Method</label>${methodSelect()}<label class="lbl" style="margin-top:12px">Date</label><input class="inp" type="date" id="day" value="${today}" max="${today}">
    <label class="lbl" style="margin-top:12px">Reference (optional)</label><input class="inp" id="note"><div class="err" id="derr"></div>
    <div class="row-end" style="margin-top:18px"><button class="btnq" data-x>Cancel</button><button class="btn" data-ok>Save refund</button></div>`, { width: 460 });
  const q = s => m.el.querySelector(s);
  hydratePics(m.el);
  q('[data-all]').onclick = () => { q('#amt').value = most; };
  q('[data-x]').onclick = m.close;
  q('[data-ok]').onclick = async () => {
    const day = q('#day').value;
    const paidAt = !day || day === today ? Date.now() : new Date(day + 'T12:00').getTime();
    q('[data-ok]').disabled = true;
    try {
      await api(`/api/orders/${id}/refund`, { method: 'POST', json: { side, from, amount: parseInt(q('#amt').value, 10) || 0, expected: most, method: q('#method').value, note: q('#note').value, paidAt } });
      m.close(); toast('Refund saved'); await onDone();
    } catch (e) { q('#derr').textContent = e.message; q('[data-ok]').disabled = false; }
  };
}

/** Keeping what was paid over the total for a later order: only as agreed, and no money moves. */
function keepDialog(d, id, reload) {
  const most = d.money.overpaid;
  const m = modal(`<h2 class="h3" style="margin-bottom:6px">Keep for the next order</h2><div class="stack" style="gap:8px;margin-bottom:10px">${d.items.map(sareeLine).join('')}</div>
    <p class="mut" style="margin:0 0 10px;font-size:13px">Order #${id} &middot; ${esc(d.customerName)}</p><label class="lbl">Amount to keep &#8377;</label><input class="inp" id="kamt" inputmode="numeric" value="${most}">
    <label class="check" style="cursor:pointer;margin-top:12px"><input type="checkbox" id="kok" style="accent-color:var(--plum)"> <span id="ktext"></span></label>
    <div class="mut" style="font-size:12px;margin-top:6px">No money moves. You can still refund it later.</div><div class="err" id="kerr"></div>
    <div class="row-end" style="margin-top:18px"><button class="btnq" data-x>Cancel</button><button class="btn" data-ok disabled>Save</button></div>`, { width: 460 });
  const q = s => m.el.querySelector(s);
  const amount = () => parseInt(q('#kamt').value, 10) || 0;
  const check = () => { q('#ktext').textContent = `${d.customerName} agreed to keep ${rupees(amount())} for the next order`; q('[data-ok]').disabled = !q('#kok').checked || amount() < 1 || amount() > most; };
  q('#kamt').oninput = () => { q('#kok').checked = false; check(); };
  q('#kok').onchange = check;
  q('[data-x]').onclick = m.close;
  q('[data-ok]').onclick = async () => {
    q('[data-ok]').disabled = true;
    try { await api(`/api/orders/${id}/keep`, { method: 'POST', json: { amount: amount(), expected: most } }); m.close(); toast('Kept for the next order'); await reload(); }
    catch (e) { q('#kerr').textContent = e.message; }
  };
  check();
}

/** The links, balances and actions of an order that was cancelled or had sarees taken out. */
function orderMoneyHtml(d) {
  const m = d.money;
  const link = (oid, title, sub) => `<a class="card" href="#/orders/${oid}" style="display:flex;gap:12px;align-items:center;text-decoration:none;color:inherit"><span data-pic="${oid}" data-note style="max-width:96px"></span><span style="min-width:0"><b>${esc(title)} &rsaquo;</b><div class="mut" style="font-size:13px">${esc(sub)}</div></span></a>`;
  let h = m.parts.map(p => link(p.id, p.undone ? `Cancellation undone: order #${p.id}` : `Cancelled part: order #${p.id}`, [rupees(p.price), p.reason, p.cancelledAt ? dateText(p.cancelledAt) : ''].filter(Boolean).join(' \u00B7 '))).join('');
  const moved = r => [r.advance ? rupees(r.advance) + ' advance' : '', r.credit ? rupees(r.credit) + ' credit' : ''].filter(Boolean).join(' and ');
  h += m.replaces.map(r => link(r.orderId, `Replacement for order #${r.orderId}`, `Uses ${moved(r)} from it`)).join('');
  h += m.replacedBy.map(r => link(r.orderId, `Replaced by order #${r.orderId}`, `Used ${moved(r)}`)).join('');
  if (m.originalId) h += link(m.originalId, `Taken out of order #${m.originalId}`, d.undone ? 'Put back. Nothing is owed either way.' : 'The rest of that order is still going ahead');
  if (m.needsReview) h += '<section class="card"><b>Payments not reviewed yet</b><p class="mut" style="margin:4px 0 12px;font-size:13px">Say what happened to this money before it can be used.</p><a class="btn" href="#/money/review">Review old orders</a></section>';
  const bal = (label, amount, sub, side, button, more = '') => `<section class="card"><div class="kv"><span>${label}</span><span style="font-size:20px;color:var(--plum)">${rupees(amount)}</span></div><div class="mut" style="font-size:13px;margin:4px 0 12px">${esc(sub)}</div><button class="btn2" data-refund="${side}">${button}</button>${more}</section>`;
  const HELD = { KEPT: 'Kept as advance, agreed', REAPPLIED: 'Reapplied to this order, agreed', USED: 'Used on another order', REFUNDED: 'Refunded from the advance' };
  const held = d.status === 'CANCELLED' ? '' : `<button class="btnq" data-confirm-held style="margin-left:6px">Send advance confirmation</button><div class="mut" style="font-size:12px;margin-top:10px;line-height:1.7">${m.holds.map(x => `${HELD[x.kind]} &middot; ${dateText(x.at)} &middot; ${rupees(x.amount)}${x.kind === 'REAPPLIED' ? ` &middot; total ${rupees(x.oldTotal)} &rarr; ${rupees(x.newTotal)}` : ''}`).join('<br>')}</div>`;
  if (m.advance) h += bal('Customer advance', m.advance, `You are holding this for ${d.customerName}. It can be used on their next order.`, d.status === 'CANCELLED' ? 'customer' : 'held', 'Refund customer', held);
  if (m.credit) h += bal('Supplier credit', m.credit, `${d.wholesalerName} is holding this for you.`, 'wholesaler', 'Supplier refunded me');
  if (m.overpaid) h += `<section class="card"><button class="btn2" data-refund="customer" style="width:100%;justify-content:center">Record refund of up to ${rupees(m.overpaid)}</button><button class="btn2" data-keep style="width:100%;justify-content:center;margin-top:8px">Keep as customer advance</button></section>`;
  if (d.status === 'CANCELLED' && !d.undone && d.cancelReason) h += '<section class="card" style="display:flex;gap:10px"><button class="btn2" data-tell="customer" style="flex:1;justify-content:center">Tell customer</button><button class="btn2" data-tell="wholesaler" style="flex:1;justify-content:center">Tell supplier</button></section>';
  if (d.splitFrom && !d.undone) h += `<section class="card"><button class="btn2" data-undo style="width:100%;justify-content:center"${m.undoBlocker ? ' disabled' : ''}>Undo this cancellation</button>${m.undoBlocker ? `<div class="mut" style="font-size:12px;margin-top:6px">${esc(m.undoBlocker)}</div>` : ''}</section>`;
  return h;
}

function wireOrderMoney(el, d, id, reload) {
  hydratePics(el);
  el.querySelectorAll('[data-refund]').forEach(b => b.onclick = () => {
    const side = b.dataset.refund;
    const most = side === 'wholesaler' ? d.money.credit : side === 'held' || d.status === 'CANCELLED' ? d.money.advance : d.money.overpaid;
    refundDialog(id, side, side === 'wholesaler' ? d.wholesalerName : d.customerName, most, reload);
  });
  const keep = el.querySelector('[data-keep]'); if (keep) keep.onclick = () => keepDialog(d, id, reload);
  const ch = el.querySelector('[data-confirm-held]');
  if (ch) ch.onclick = () => openComposer({ ask: { kind: 'advanceHeld', order: id }, title: 'Amount held for a future order', intro: 'Optional. Check it, then send it yourself.' });
  el.querySelectorAll('[data-tell]').forEach(b => b.onclick = () => {
    const c = b.dataset.tell === 'customer';
    openComposer({ ask: { kind: c ? 'cancelCustomer' : 'cancelWholesaler', order: id }, title: c ? 'Tell the customer' : 'Tell the supplier', intro: 'Change the message if you like. Nothing is sent by itself.' });
  });
  const undo = el.querySelector('[data-undo]');
  if (undo) undo.onclick = async () => {
    if (!await confirmBox('Undo this cancellation?', `The sarees go back onto order #${d.splitFrom}. Both entries stay in the history.`, 'Undo', false, d.items.map(sareeLine).join(''))) return;
    try { await api(`/api/orders/${id}/undo`, { method: 'POST', json: {} }); toast('Undone'); location.hash = '#/orders/' + d.splitFrom; } catch (e) { toast(e.message, true); }
  };
}

/** One old cancelled order: say what happened to each side's money. Nothing is preselected. */
function reviewDialog(r, onDone) {
  const side = (key, title) => `<div style="margin-top:12px" data-side="${key}"><b style="font-size:14px">${title}</b>
    ${[['held', 'Still held', 'Counts as a balance'], ['refunded', 'Already refunded', 'Enter the amount and method'], ['later', 'Review later', 'Nothing changes']].map(([v, l, s]) => `<label class="opt" style="margin-top:6px"><input type="radio" name="${key}" value="${v}"><div><b>${l}</b><div class="mut" style="font-size:12px">${s}</div></div></label>`).join('')}
    <div data-more style="display:none;gap:8px;margin-top:8px"><input class="inp" data-amt inputmode="numeric" placeholder="Amount refunded"><select class="inp" data-method>${METHODS.map(([k, l]) => `<option value="${k}">${l}</option>`).join('')}</select></div></div>`;
  const m = modal(`<h2 class="h3">Order #${r.orderId}: what happened?</h2><a href="#/orders/${r.orderId}" data-open style="font-size:13px">Open the order</a><div class="stack" style="gap:8px;margin-top:10px" data-lines="${r.orderId}"></div>
    ${r.paidIn > 0 ? side('customer', `Customer paid ${rupees(r.paidIn)}`) : ''}${r.paidOut > 0 ? side('wholesaler', `You paid the supplier ${rupees(r.paidOut)}`) : ''}
    <div class="mut" style="font-size:12px;margin-top:10px">Money already adjusted against something else? Choose Review later.</div><div class="err" id="derr"></div>
    <div class="row-end" style="margin-top:18px"><button class="btnq" data-x>Cancel</button><button class="btn" data-ok>Save</button></div>`, { width: 500 });
  const answer = key => {
    const box = m.el.querySelector(`[data-side="${key}"]`);
    if (!box) return null;
    const v = box.querySelector('input:checked');
    if (!v) return null;
    return { answer: v.value, amount: parseInt(box.querySelector('[data-amt]').value, 10) || 0, method: box.querySelector('[data-method]').value };
  };
  const check = () => {
    m.el.querySelectorAll('[data-side]').forEach(b => { const v = b.querySelector('input:checked'); b.querySelector('[data-more]').style.display = v && v.value === 'refunded' ? 'flex' : 'none'; });
    const ok = (a, paid) => paid <= 0 || (a && (a.answer !== 'refunded' || (a.amount >= 1 && a.amount <= paid)));
    m.el.querySelector('[data-ok]').disabled = !ok(answer('customer'), r.paidIn) || !ok(answer('wholesaler'), r.paidOut);
  };
  hydratePics(m.el);
  m.el.querySelectorAll('input,select').forEach(i => { i.oninput = i.onchange = check; });
  check();
  m.el.querySelector('[data-x]').onclick = m.close;
  m.el.querySelector('[data-open]').onclick = m.close;
  m.el.querySelector('[data-ok]').onclick = async () => {
    try { await api(`/api/orders/${r.orderId}/review`, { method: 'POST', json: { customer: answer('customer'), wholesaler: answer('wholesaler') } }); m.close(); toast('Saved'); await onDone(); }
    catch (e) { m.el.querySelector('#derr').textContent = e.message; }
  };
}

/** #/money/advances, #/money/credits and #/money/review, following the wholesaler chosen on Home. */
page('money', {
  title: 'Money to settle', crumb: '',
  async render(el, args) {
    const kind = ['advances', 'credits', 'review'].includes(args[0]) ? args[0] : 'advances';
    const title = { advances: 'Customer advances', credits: 'Supplier credits', review: 'Review old orders' }[kind];
    const whs = await wholesalers(true);
    const only = whs.find(w => w.id === store.wholesaler);
    setTop({ crumb: '<a href="#/home" style="text-decoration:none">Home</a> / Money to settle', title });
    const draw = async () => {
      const data = await api('/api/money?wholesaler=' + store.wholesaler);
      const rows = data[kind];
      const note = { advances: "An advance can be used on the same customer's next order.", credits: 'A credit can be used when paying the same supplier.', review: 'Nothing is assumed or refunded for you.' }[kind];
      const live = rows.filter(r => !r.cancelled), sum = list => list.reduce((a, r) => a + r.paidIn, 0);
      const split = kind === 'advances' && live.length ? `<div style="font-weight:600;font-size:13px">${rows.length} order${rows.length === 1 ? '' : 's'}: ${rupees(sum(rows.filter(r => r.cancelled)))} cancelled + ${rupees(sum(live))} active = ${rupees(sum(rows))}</div>` : '';
      el.innerHTML = `<div style="max-width:760px" class="stack">${split}${only ? `<div class="mut">${esc(only.name)} only</div>` : ''}<div class="mut" style="font-size:13px">${note}</div>${rows.length ? rows.map(r => `<div class="card" data-id="${r.orderId}" style="cursor:pointer;display:flex;gap:12px;align-items:center"><span data-pic="${r.orderId}" data-note style="max-width:96px"></span><div style="flex:1;min-width:0">
        <div style="display:flex;gap:12px"><b style="flex:1">${esc(kind === 'credits' ? r.wholesalerName : r.customerName)}</b>${kind === 'review' ? '' : `<b style="color:var(--plum)">${rupees(kind === 'credits' ? r.paidOut : r.paidIn)}</b>`}</div>
        <div style="font-size:13px">${esc(r.sareeName)}</div><div class="mut" style="font-size:13px">Order #${r.orderId}${kind === 'review' ? `${r.archived ? ' &middot; archived' : ''}<br>Customer paid ${rupees(r.paidIn)} &middot; You paid ${rupees(r.paidOut)}` : ' &middot; ' + esc(kind === 'credits' ? r.customerName : r.wholesalerName) + (kind === 'advances' ? (r.cancelled ? ' &middot; cancelled' : ' &middot; active order') : '')}</div></div></div>`).join('') : `<div class="card mut">${kind === 'review' ? 'Nothing left to review.' : 'Nothing held.'}</div>`}</div>`;
      el.querySelectorAll('[data-id]').forEach(c => c.onclick = () => {
        const r = rows.find(x => x.orderId === Number(c.dataset.id));
        if (kind === 'review') reviewDialog(r, draw); else location.hash = '#/orders/' + r.orderId;
      });
      await hydratePics(el);
    };
    pages.money.refresh = draw;
    await draw();
  },
  async refresh() {},
});
