'use strict';
/* Cart, checkout, orders list and order detail with every action. */

const METHODS = [['UPI', 'UPI'], ['CASH', 'Cash'], ['BANK_TRANSFER', 'Bank transfer']];
const dayTime = ms => ms ? dateTimeText(ms) : '';
const methodSelect = (id = 'method') => `<select class="inp" id="${id}">${METHODS.map(([k, l]) => `<option value="${k}">${l}</option>`).join('')}</select>`;
const thumb = (p, w = 160, h = 76) => `<div style="width:${w / 2.1 | 0}px;height:${h}px;border-radius:10px;overflow:hidden;background:var(--line2);flex:none">${p ? `<img src="${photoUrl(p, w)}" style="width:100%;height:100%;object-fit:cover" alt="">` : ''}</div>`;

/* =========================== CART =========================== */
async function cartPage(el) {
  let c;
  const load = async () => { c = await api('/api/cart'); };
  await load();
  const draw = () => {
    setTop({ title: 'Cart', actions: c.lines.length ? `<button class="btnq" id="clear" style="color:var(--bad)">Clear cart</button>${c.archived ? '' : '<a class="btn" href="#/cart/checkout">Checkout</a>'}` : '' });
    if (!c.lines.length) { el.innerHTML = `<div class="card" style="text-align:center;padding:56px"><h2 class="h3">Your cart is empty</h2><p class="mut" style="margin:0 0 16px">Open a saree and click Add to cart.</p><a class="btn" href="#/sarees">Browse Catalogue</a></div>`; return; }
    el.innerHTML = `<div class="two" style="grid-template-columns:minmax(0,1fr) 380px"><section class="card"><div class="mut" style="font-size:13px;margin-bottom:6px">All sarees in one order come from ${esc(c.wholesalerName)}.</div>${c.archived ? '<div class="banner" style="margin-bottom:10px">This supplier is archived. Clear the cart, or reactivate the supplier to order.</div>' : ''}
      ${c.lines.map(l => `<div class="cline" data-l="${l.id}">${thumb(l.photo, 160, 96)}<div style="min-width:0"><div style="font-weight:700">${esc(l.name)}</div><div class="mut" style="font-size:13px">${l.code ? 'Code ' + esc(l.code) : ''}${l.color ? ' &middot; ' + esc(l.color) : ''}</div></div>
        <div class="qty"><button data-q="-1">&minus;</button><span>${l.quantity}</span><button data-q="1">+</button></div>
        <div><label class="lbl" style="margin:0 0 2px;font-size:11px">Selling price &#8377;</label><input class="inp" data-p style="height:36px" inputmode="numeric" value="${l.unitPrice}"></div>
        <div style="font-weight:700;text-align:right">${rupees(l.total)}</div><button class="xbtn" style="position:static" data-rm title="Remove">&times;</button></div>`).join('')}</section>
      <section class="card" style="position:sticky;top:0"><h2 class="h3">Summary</h2><div class="kv"><span>Sarees</span><span>${c.count}</span></div><div class="kv"><span>Supplier</span><span>${esc(c.wholesalerName)}</span></div>
        <div style="border-top:1px solid var(--line2);margin-top:8px;padding-top:12px;display:flex;align-items:center"><span style="flex:1;font-weight:600">Total</span><span style="font-size:26px;font-weight:700;color:var(--plum)">${rupees(c.total)}</span></div>
        ${c.archived ? '' : '<a class="btn" href="#/cart/checkout" style="width:100%;justify-content:center;margin-top:16px">Continue to checkout</a>'}</section></div>`;
    el.querySelectorAll('.cline').forEach(row => {
      const id = Number(row.dataset.l);
      const line = c.lines.find(l => l.id === id);
      row.querySelectorAll('[data-q]').forEach(b => b.onclick = async () => { await api('/api/cart/lines/' + id, { method: 'PUT', json: { quantity: line.quantity + Number(b.dataset.q) } }); await load(); draw(); refreshCartBadge(); });
      row.querySelector('[data-p]').onchange = async e => {
        const v = parseInt(e.target.value, 10);
        try { await api('/api/cart/lines/' + id, { method: 'PUT', json: { price: v } }); } catch (x) { toast(x.message, true); }
        await load(); draw();
      };
      row.querySelector('[data-rm]').onclick = async () => { await api('/api/cart/lines/' + id, { method: 'DELETE' }); await load(); draw(); refreshCartBadge(); };
    });
    const clear = document.getElementById('clear');
    if (clear) clear.onclick = async () => { if (await confirmBox('Clear the cart?', 'All sarees will be removed from the cart.', 'Clear', true)) { await api('/api/cart/clear', { method: 'POST', json: {} }); await load(); draw(); refreshCartBadge(); } };
  };
  draw();
  pages.cart.refresh = async () => { const ae = document.activeElement; if (ae && ae.matches && ae.matches('[data-p]')) return; await load(); draw(); };
}

/* =========================== CHECKOUT =========================== */
/** "Place this order?": where the money comes from, before anything is saved. Resolves true only on Place order. */
function confirmAdvanceOrder(c, f, picked, used, taken = null) {
  const per = new Map();
  picked.forEach(([id, v]) => per.set(Number(id), (per.get(Number(id)) || 0) + v));
  const left = Math.max(0, f.sources.reduce((a, s) => a + s.available, 0) - used);
  const row = (a, b) => `<div class="kv"><span>${a}</span><span>${b}</span></div>`;
  return new Promise(done => {
    let answer = false;
    const m = modal(`<h2 class="h3">Place this order?</h2><div class="stack" style="gap:8px;margin-bottom:10px">${c.lines.map(l => `<div style="display:flex;gap:10px;align-items:center">${thumb(l.photo, 160, 56)}<span><b>${esc(l.name)}</b><div class="mut" style="font-size:13px">${l.color ? esc(l.color) + ' &middot; ' : ''}&times; ${l.quantity} &middot; ${rupees(l.total)}</div>${mainOnlyNote(l)}</span></div>`).join('')}</div>
      ${row('Order total', rupees(c.total))}${[...per].sort((a, b) => a[0] - b[0]).map(([id, v]) => row('From advance (#' + id + ')', rupees(v))).join('')}${row('Cash received now', rupees(taken === null ? Math.max(0, c.total - used) : taken))}${taken === null ? '' : row('Still to receive', rupees(Math.max(0, c.total - used - taken)))}${row('Advance left', rupees(left))}
      <div class="row-end" style="margin-top:18px"><button class="btnq" data-x>Back</button><button class="btn" data-ok>Place order</button></div>`, { width: 460, onClose: () => done(answer) });
    m.el.querySelector('[data-x]').onclick = m.close;
    m.el.querySelector('[data-ok]').onclick = () => { answer = true; m.close(); };
  });
}

async function checkoutPage(el) {
  const c = await api('/api/cart');
  setTop({ crumb: '<a href="#/cart" style="text-decoration:none">Cart</a> / Checkout', title: 'Customer and payment' });
  if (!c.lines.length) { el.innerHTML = `<div class="card"><h2 class="h3">Your cart is empty</h2><a class="btn2" href="#/sarees">Browse Catalogue</a></div>`; return; }
  const customers = (await api('/api/customers')).customers;
  const f = { customerId: Number(localStorage.getItem('saayu.cartCustomer') || 0), addressId: 0, lineAddress: {}, addresses: [], sources: [], advance: {}, discount: {}, part: false, cash: {} };
  if (!customers.some(x => x.id === f.customerId)) f.customerId = 0;
  let placing = false;
  const loadAddresses = async () => {
    f.addresses = []; f.addressId = 0; f.lineAddress = {}; f.sources = []; f.advance = {}; f.discount = {}; f.cash = {};
    if (f.customerId) { f.sources = (await api('/api/advance?customer=' + f.customerId)).sources; f.addresses = (await api('/api/customers/' + f.customerId)).addresses; f.addressId = (f.addresses.find(a => a.isDefault) || f.addresses[0] || {}).id || 0; }
  };
  await loadAddresses();
  /** The cart lines of each delivery address, with their total and cost. */
  const addressGroups = () => {
    const groups = new Map();
    c.lines.forEach(l => { const a = f.lineAddress[l.id] || f.addressId; const g = groups.get(a) || { total: 0, cost: 0 }; g.total += l.total; g.cost += l.wholesalePrice * l.quantity; groups.set(a, g); });
    return groups;
  };
  const offFor = (address, total) => { const v = f.discount[address]; const off = v ? discountRupees(v, total) : 0; return off < total ? off : 0; };
  const totals = () => { let off = 0; addressGroups().forEach((g, a) => { off += offFor(a, g.total); }); return { off, pays: c.total - off }; };
  const draw = () => {
    el.innerHTML = `<div class="two" style="grid-template-columns:minmax(0,1fr) 380px"><div class="stack">
      <section class="card"><h2 class="h3">Customer</h2><div style="display:flex;gap:12px"><select class="inp" id="cust"><option value="0">Choose the customer</option>${customers.map(x => `<option value="${x.id}"${x.id === f.customerId ? ' selected' : ''}>${esc(x.name)}${x.mobile ? ' - ' + esc(x.mobile) : ''}</option>`).join('')}</select><a class="btn2" href="#/customers/new" style="white-space:nowrap">New customer</a></div></section>
      <section class="card"><h2 class="h3">Delivery address</h2>${!f.customerId ? '<p class="mut" style="margin:0">Choose the customer first.</p>' : !f.addresses.length ? `<p class="mut" style="margin:0 0 12px">This customer has no delivery address.</p><a class="btn2" href="#/customers/${f.customerId}/address/0">Add an address</a>` :
        `<div class="stack" style="gap:10px">${f.addresses.map(a => `<label class="opt${a.id === f.addressId ? ' on' : ''}"><input type="radio" name="addr" value="${a.id}"${a.id === f.addressId ? ' checked' : ''}><div><b>${esc(a.label)}</b>${a.isDefault ? ' <span class="pill-s" style="background:var(--blush);color:var(--plumd)">Default</span>' : ''}<div style="font-size:14px;line-height:1.5">${esc(a.receiverName)}${a.receiverMobile ? ' &middot; ' + esc(a.receiverMobile) : ''}<br>${esc(a.text)}</div></div></label>`).join('')}</div>
        ${f.addresses.length > 1 && c.lines.length > 1 ? `<div style="margin-top:16px;border-top:1px solid var(--line2);padding-top:14px"><div class="lbl">Send a saree to a different address (it becomes a separate order)</div>${c.lines.map(l => `<div style="display:flex;align-items:center;gap:12px;margin-top:8px"><span style="flex:1">${esc(l.name)}${l.color ? ' (' + esc(l.color) + ')' : ''}</span><select class="inp" data-line="${l.id}" style="width:220px;height:38px">${f.addresses.map(a => `<option value="${a.id}"${(f.lineAddress[l.id] || f.addressId) === a.id ? ' selected' : ''}>${esc(a.label)}</option>`).join('')}</select></div>`).join('')}</div>` : ''}`}</section>
      <section class="card"><h2 class="h3">Payment</h2><div style="display:flex;gap:8px;margin-bottom:14px;flex-wrap:wrap"><button type="button" class="chip${f.part ? ' off' : ''}" data-part="">Full advance</button><button type="button" class="chip${f.part ? '' : ' off'}" data-part="1">Part payment</button></div>
        <div id="cash" class="stack" style="gap:10px;margin-bottom:14px"></div><label class="lbl">How did the customer pay?</label>${methodSelect()}
        <div id="adv" class="stack" style="gap:8px;margin-top:14px"></div>
        <label class="check" id="paidRow" style="margin-top:16px;cursor:pointer"><input type="checkbox" id="paid" style="accent-color:var(--plum)"> <span id="paidText">I received the full payment of ${rupees(c.total)}</span></label>
        <div class="mut" style="font-size:12px;margin-top:6px">${f.part ? 'The supplier is paid only after the customer has paid the balance.' : 'The order goes to the supplier only after the customer has paid in full.'}</div><div class="err" id="err"></div></section></div>
      <section class="card" style="position:sticky;top:0"><h2 class="h3">Order summary</h2>${c.lines.map(l => `<div class="kv"><span>${esc(l.name)}${l.color ? ' &middot; ' + esc(l.color) : ''} &times; ${l.quantity}</span><span>${rupees(l.total)}</span></div>`).join('')}
        <div id="offSum"></div>
        <div style="border-top:1px solid var(--line2);margin-top:8px;padding-top:12px;display:flex;align-items:center"><span style="flex:1;font-weight:600" id="totalLabel">Total</span><span id="total" style="font-size:26px;font-weight:700;color:var(--plum)">${rupees(c.total)}</span></div>
        <div id="disc" class="stack" style="gap:14px;margin-top:14px"></div>
        <button class="btn" id="place" style="width:100%;justify-content:center;margin-top:16px">Place order</button></section></div>`;
    document.getElementById('cust').onchange = async e => { f.customerId = Number(e.target.value); localStorage.setItem('saayu.cartCustomer', String(f.customerId)); await loadAddresses(); draw(); };
    el.querySelectorAll('[name=addr]').forEach(r => r.onchange = () => { f.addressId = Number(r.value); f.lineAddress = {}; f.advance = {}; f.discount = {}; f.cash = {}; draw(); });
    el.querySelectorAll('[data-part]').forEach(b => b.onclick = () => { f.part = !!b.dataset.part; draw(); });
    el.querySelectorAll('[data-line]').forEach(s => s.onchange = () => { const v = Number(s.value); if (v === f.addressId) delete f.lineAddress[s.dataset.line]; else f.lineAddress[s.dataset.line] = v; f.advance = {}; f.discount = {}; f.cash = {}; drawDiscounts(); drawCash(); drawAdvance(); });
    drawDiscounts();
    drawCash();
    drawAdvance();
    document.getElementById('place').onclick = async () => {
      if (placing) return;
      // Using an advance moves money, so it is shown once more first.
      const picked = Object.values(f.advance).flatMap(use => Object.entries(use)).filter(([, v]) => v > 0);
      const used = picked.reduce((a, [, v]) => a + v, 0);
      const pays = totals().pays;
      const taken = f.part ? Object.values(f.cash).reduce((a, v) => a + v, 0) : 0;
      const ready = f.customerId && f.addresses.length && (f.part ? (!taken || document.getElementById('paid').checked) : (used >= pays || document.getElementById('paid').checked));
      if (used && ready && !await confirmAdvanceOrder({ ...c, total: pays }, f, picked, used, f.part ? taken : null)) return;
      if (placing) return;
      placing = true; document.getElementById('err').textContent = '';
      try {
        const r = await api('/api/checkout', { method: 'POST', json: { customerId: f.customerId, addressId: f.addressId, lineAddress: f.lineAddress, advance: f.advance, ...(f.part ? { partCash: Object.fromEntries([...addressGroups().keys()].map(a => [a, f.cash[a] || 0])) } : {}), discount: Object.fromEntries(Object.entries(f.discount).map(([a, v]) => [a, discountSend(v)]).filter(([, v]) => v)), paidConfirmed: document.getElementById('paid').checked, method: document.getElementById('method').value } });
        localStorage.removeItem('saayu.cartCustomer'); refreshCartBadge();
        toast(r.ids.length === 1 ? 'Order placed' : r.ids.length + ' orders placed');
        location.hash = r.ids.length === 1 ? '#/orders/' + r.ids[0] : '#/orders';
      } catch (e) { document.getElementById('err').textContent = e.message; }
      finally { placing = false; }
    };
  };
  const drawDiscounts = () => {
    const box = document.getElementById('disc');
    if (!box || !f.customerId) return;
    box.innerHTML = '';
    const groups = addressGroups();
    groups.forEach((g, address) => {
      if (groups.size > 1) box.insertAdjacentHTML('beforeend', `<div class="mut" style="font-size:13px">Order to ${esc((f.addresses.find(a => a.id === address) || {}).label || '?')} &middot; ${rupees(g.total)}</div>`);
      const host = document.createElement('div'); box.appendChild(host);
      f.discount[address] = f.discount[address] || { percent: false, value: 0, belowOk: false };
      // A changed total means any advance is chosen again and the money confirmed again.
      discountBlock(host, f.discount[address], g.total, g.cost, () => { delete f.advance[address]; document.getElementById('paid').checked = false; drawCash(); drawAdvance(); });
    });
  };
  /** With part payment, the advance taken now for each delivery address. */
  const drawCash = () => {
    const box = document.getElementById('cash');
    if (!box) return;
    box.innerHTML = '';
    if (!f.part || !f.customerId) return;
    const groups = addressGroups();
    groups.forEach((g, address) => {
      const total = g.total - offFor(address, g.total);
      const host = document.createElement('div');
      host.innerHTML = `${groups.size > 1 ? `<div class="mut" style="font-size:13px">Order to ${esc((f.addresses.find(a => a.id === address) || {}).label || '?')} &middot; ${rupees(total)}</div>` : ''}<label class="lbl">Advance you are taking &#8377;</label><input class="inp" inputmode="numeric" value="${f.cash[address] || ''}"><div data-rest style="font-size:13px;margin-top:6px"></div>`;
      const input = host.querySelector('input');
      const rest = () => {
        const now = (f.cash[address] || 0) + Object.values(f.advance[address] || {}).reduce((a, v) => a + v, 0);
        host.querySelector('[data-rest]').innerHTML = `<b>Still to receive ${rupees(Math.max(0, total - now))}</b>${now > 0 && now < g.cost ? `<div style="color:var(--warn-ink)">The advance is below your cost of ${rupees(g.cost)}. Pay the supplier only after the balance arrives.</div>` : ''}`;
      };
      input.oninput = () => { input.value = input.value.replace(/\D/g, '').slice(0, 7); f.cash[address] = Number(input.value || 0); document.getElementById('paid').checked = false; rest(); drawAdvance(); };
      rest();
      box.appendChild(host);
    });
  };
  /** One order for each delivery address, each with the advance chosen for it. */
  const drawAdvance = () => {
    const box = document.getElementById('adv');
    if (!box) return;
    const groups = new Map([...addressGroups()].map(([a, g]) => [a, g.total - offFor(a, g.total)]));
    const { off, pays } = totals();
    document.getElementById('offSum').innerHTML = off ? `<div class="kv"><span>Original price</span><span>${rupees(c.total)}</span></div><div class="kv"><span>Discount</span><span>&minus;${rupees(off)}</span></div>` : '';
    document.getElementById('totalLabel').textContent = off ? 'Customer pays' : 'Total';
    document.getElementById('total').textContent = rupees(pays);
    box.innerHTML = '';
    let used = 0;
    groups.forEach((total, address) => {
      const elsewhere = id => Object.entries(f.advance).filter(([a]) => Number(a) !== address).reduce((x, [, use]) => x + (use[id] || 0), 0);
      const free = f.sources.map(s => ({ ...s, available: s.available - elsewhere(s.orderId) }));
      const chosen = f.advance[address] || {};
      used += Object.values(chosen).reduce((x, y) => x + y, 0);
      if (!f.customerId || !f.sources.length) return;
      const host = document.createElement('div');
      if (groups.size > 1) box.insertAdjacentHTML('beforeend', `<div class="mut" style="font-size:13px">Order to ${esc((f.addresses.find(a => a.id === address) || {}).label || '?')} &middot; ${rupees(total)}</div>`);
      box.appendChild(host);
      balanceCard(host, 'advance', free, chosen, total, use => { if (Object.keys(use).length) f.advance[address] = use; else delete f.advance[address]; drawAdvance(); });
    });
    const collect = f.part ? Object.values(f.cash).reduce((a, v) => a + v, 0) : Math.max(0, pays - used);
    document.getElementById('paidRow').style.display = !f.part && used && !collect ? 'none' : '';
    document.getElementById('paidText').textContent = f.part ? `I received ${rupees(collect)}` : used ? `I received the ${rupees(collect)}` : `I received the full payment of ${rupees(pays)}`;
  };
  draw();
  pages.cart.refresh = async () => {};
}

page('cart', {
  title: 'Cart', crumb: '',
  async render(el, args) { return args[0] === 'checkout' ? checkoutPage(el) : cartPage(el); },
  async refresh() {},
});

/** The "Add to cart" dialog used on the saree page. [s] is a saree detail from the API. */
/** One tile per color name. The cover stands in only when the saree has a single color. */
function colorTiles(s) {
  const tiles = [];
  s.colors.forEach(c => {
    let t = tiles.find(x => x.name === c.name);
    if (!t) tiles.push(t = { name: c.name, hex: c.hex, photo: '' });
    if (!t.photo && c.photoPath) t.photo = c.photoPath;
  });
  if (tiles.length === 1 && !tiles[0].photo) tiles[0].photo = s.photos[0] || '';
  return tiles;
}

const EXPAND_ICON = '<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M14 4h6v6M20 4l-7 7M10 20H4v-6M4 20l7-7"/></svg>';
const gridIcon = n => '<svg width="16" height="16" viewBox="0 0 18 18" fill="currentColor" aria-hidden="true">' + (n === 4
  ? [[1, 1], [10, 1], [1, 10], [10, 10]].map(([x, y]) => `<rect x="${x}" y="${y}" width="7" height="7" rx="1.5"/>`)
  : [0, 1, 2].flatMap(r => [0, 1, 2].map(c => `<rect x="${1 + c * 6}" y="${1 + r * 6}" width="4" height="4" rx="1"/>`))).join('') + '</svg>';

/** The full photo of one color after another: arrows move, a click zooms, Escape closes only this. */
function colorViewer(tiles, start, isPicked, pick) {
  const shown = tiles.filter(t => t.photo);
  if (!shown.length) return;
  let at = Math.max(0, shown.indexOf(start));
  const v = document.createElement('div');
  v.className = 'cview';
  v.innerHTML = `<div class="cv-top"><button data-v="close" aria-label="Close">&#10005;</button><div><b></b><small></small></div></div>
    <div class="cv-stage"><img alt=""></div>
    <div class="cv-foot"><button data-v="prev" aria-label="Previous color">&#8249;</button><button class="cv-pick" data-v="pick"></button><button data-v="next" aria-label="Next color">&#8250;</button></div>`;
  const stage = v.querySelector('.cv-stage'), q = x => v.querySelector(x);
  const show = () => {
    const t = shown[at];
    stage.classList.remove('zoom');
    q('.cv-top b').textContent = t.name;
    q('.cv-top small').textContent = `${at + 1} of ${shown.length}`;
    q('.cv-stage img').src = photoUrl(t.photo);
    q('.cv-pick').textContent = isPicked(t) ? '\u2713 Selected' : 'Select';
    q('.cv-pick').classList.toggle('on', isPicked(t));
    q('[data-v=prev]').disabled = at === 0;
    q('[data-v=next]').disabled = at === shown.length - 1;
  };
  const close = () => { v.remove(); document.removeEventListener('keydown', key, true); };
  const move = d => { at = Math.max(0, Math.min(shown.length - 1, at + d)); show(); };
  const key = e => {
    if (!v.isConnected) { document.removeEventListener('keydown', key, true); return; }
    if (e.key === 'Escape') close(); else if (e.key === 'ArrowLeft') move(-1); else if (e.key === 'ArrowRight') move(1); else return;
    e.stopPropagation(); e.preventDefault();
  };
  document.addEventListener('keydown', key, true);
  stage.onclick = e => {
    const img = q('.cv-stage img'), r = img.getBoundingClientRect();
    const fx = (e.clientX - r.left) / r.width, fy = (e.clientY - r.top) / r.height;
    if (stage.classList.toggle('zoom')) { stage.scrollLeft = fx * img.clientWidth - stage.clientWidth / 2; stage.scrollTop = fy * img.clientHeight - stage.clientHeight / 2; }
  };
  q('[data-v=close]').onclick = close;
  q('[data-v=prev]').onclick = () => move(-1);
  q('[data-v=next]').onclick = () => move(1);
  q('[data-v=pick]').onclick = () => { pick(shown[at]); show(); };
  document.body.appendChild(v);
  show();
}

function addToCartDialog(s) {
  const tiles = colorTiles(s);
  let color = tiles[0] ? tiles[0].name : '', qty = 1;
  let columns = localStorage.getItem('saayu.colorColumns') === '4' ? 4 : 6;
  const m = modal('', { width: 780 });
  m.el.classList.add('cartdlg');
  m.el.innerHTML = `<h2 class="h3">Add to cart</h2><div class="mut" style="font-size:13px;margin:2px 0 10px">${esc([s.name, s.code, rupees(s.price)].filter(Boolean).join(' \u00B7 '))}</div>
    ${tiles.length ? `<div class="cg-bar"><span class="cg-now"></span><span class="seg">${[4, 6].map(n => `<button data-cols="${n}" aria-label="${n} columns">${gridIcon(n)}</button>`).join('')}</span></div>
    <div class="cgrid">${tiles.map((t, i) => `<div class="cg-cell"><button class="cg-tile" data-i="${i}"><span class="cg-pic">${t.photo ? `<img alt="" loading="lazy" src="${photoUrl(t.photo, 400)}">` : `<i class="cg-sw" style="background:${esc(t.hex || '#ddd')}"></i>`}<b></b></span><span class="cg-name">${esc(t.name)}</span></button>${t.photo ? `<button class="cg-exp" data-x-i="${i}" aria-label="See full photo of ${esc(t.name)}">${EXPAND_ICON}</button>` : ''}</div>`).join('')}</div>` : ''}
    <div class="cg-foot"><span class="lbl" style="margin:0">Quantity</span><div class="qty"><button data-q="-1">&minus;</button><span>1</span><button data-q="1">+</button></div>
      <button class="btnq" data-x style="margin-left:auto">Cancel</button><button class="btn" data-add>Add to cart</button></div>`;
  // Marks and numbers are changed in place, so the grid keeps its scroll position.
  const draw = () => {
    m.el.querySelectorAll('.cg-tile').forEach(b => { const on = tiles[b.dataset.i].name === color; b.classList.toggle('on', on); b.setAttribute('aria-pressed', on); b.querySelector('b').textContent = on ? '\u2713' : ''; });
    m.el.querySelectorAll('[data-cols]').forEach(b => b.setAttribute('aria-pressed', Number(b.dataset.cols) === columns));
    const grid = m.el.querySelector('.cgrid');
    if (grid) { grid.style.gridTemplateColumns = `repeat(${columns},minmax(0,1fr))`; m.el.querySelector('.cg-now').textContent = 'Color: ' + color; }
    m.el.querySelector('.qty span').textContent = qty;
  };
  const pick = t => { color = t.name; draw(); };
  m.el.querySelectorAll('.cg-tile').forEach(b => b.onclick = () => pick(tiles[b.dataset.i]));
  m.el.querySelectorAll('.cg-exp').forEach(b => b.onclick = () => colorViewer(tiles, tiles[b.dataset.xI], t => t.name === color, pick));
  m.el.querySelectorAll('[data-cols]').forEach(b => b.onclick = () => { columns = Number(b.dataset.cols); localStorage.setItem('saayu.colorColumns', String(columns)); draw(); });
    m.el.querySelectorAll('[data-q]').forEach(b => b.onclick = () => { qty = Math.max(1, Math.min(99, qty + Number(b.dataset.q))); draw(); });
    m.el.querySelector('[data-x]').onclick = m.close;
    m.el.querySelector('[data-add]').onclick = async () => {
      const send = startNew => api('/api/cart/add', { method: 'POST', json: { sareeId: s.id, color, quantity: qty, startNew } });
      try { await send(false); m.close(); toast('Added to cart'); refreshCartBadge(); }
      catch (e) {
        if (!e.status || e.status !== 409) { toast(e.message, true); return; }
        m.close();
        if (await confirmBox('Start a new cart?', `Your cart has another supplier's sarees. One order can only hold one supplier's sarees. Start a new cart with ${s.name}? The old cart will be emptied.`, 'Start new cart')) {
          try { await send(true); toast('Added to a new cart'); refreshCartBadge(); } catch (x) { toast(x.message, true); }
        }
      }
    };
  draw();
}

/* =========================== ORDERS LIST =========================== */
const OFILTERS = [['ALL', 'All', null], ['TO_SEND', 'To send', ['TO_SEND']], ['WITH', 'With supplier', ['SENT', 'CONFIRMED', 'READY_TO_SHIP']], ['READY', 'Ready to ship', ['READY_TO_SHIP']], ['SHIPPED', 'Shipped', ['SHIPPED']], ['DELAYED', 'Delayed', ['DELAYED']], ['ISSUES', 'Issues', ['ISSUE']], ['PENDING', 'Money pending', null], ['ARCHIVED', 'Archived', null]];
const ol = { all: [], filter: 'ALL', q: '' };
const stateColors = { BALANCE_DUE: ['var(--warn-soft)', 'var(--warn-ink)'], TO_SEND: ['var(--ok-soft)', 'var(--ok-ink)'], DELAYED: ['var(--bad-soft2)', 'var(--bad)'], ISSUE: ['var(--bad-soft2)', 'var(--bad)'], CANCELLED: ['var(--grey-soft)', 'var(--mut)'], DELIVERED: ['var(--ok-soft)', 'var(--ok-ink)'], CONFIRMED: ['var(--warn-soft)', 'var(--warn-ink)'] };
const statePill = (state, label) => { const [bg, fg] = stateColors[state] || ['var(--blush)', 'var(--plumd)']; return `<span class="pill-s" style="background:${bg};color:${fg}">${esc(label)}</span>`; };

function dayLabel(ms) {
  const d = new Date(ms), now = new Date();
  const start = x => new Date(x.getFullYear(), x.getMonth(), x.getDate()).getTime();
  const diff = Math.round((start(now) - start(d)) / 86400000);
  const full = `${weekdayText(ms)}, ${dateText(ms)}`;
  return diff === 0 ? ['Today', full] : diff === 1 ? ['Yesterday', full] : [full, ''];
}

const pendingMoney = o => {
  const due = o.cancelled ? 0 : Math.max(0, o.price - o.received);
  const t = [due ? 'Due ' + rupees(due) : '', o.advance ? 'Advance ' + rupees(o.advance) : '', o.credit ? 'Credit ' + rupees(o.credit) : ''].filter(Boolean).join(' \u00B7 ');
  return t ? `<div style="font-size:12px;font-weight:600;color:var(--warn-ink)">${t} pending</div>` : '';
};

function olDraw(el) {
  const wid = store.wholesaler;
  const q = ol.q.trim().toLowerCase();
  const visible = ol.all.filter(o => !wid || o.wholesalerId === wid);
  const inFilter = (o, f) => { const def = OFILTERS.find(x => x[0] === f); if (f === 'ARCHIVED') return o.archived; if (f === 'PENDING') return o.advance > 0 || o.credit > 0 || (!o.cancelled && o.price > o.received); /* money still held is never hidden by archiving */ return !o.archived && (!def[2] || def[2].includes(o.state)); };
  const shown = visible.filter(o => inFilter(o, ol.filter) && (!q || o.customerName.toLowerCase().includes(q) || o.sareeName.toLowerCase().includes(q) || String(o.id) === q));
  const owed = ol.filter === 'PENDING' ? shown.reduce((a, o) => a + (o.cancelled ? 0 : Math.max(0, o.price - o.received)), 0) : 0;
  const chips = OFILTERS.filter(([k]) => (k !== 'ARCHIVED' && k !== 'PENDING') || ol.filter === k || visible.some(o => inFilter(o, k))).map(([k, label]) => `<button class="chip${ol.filter === k ? '' : ' off'}" data-f="${k}" style="${ol.filter === k ? 'background:var(--fill);color:#fff' : ''}">${label} ${visible.filter(o => inFilter(o, k)).length}</button>`).join('');
  const days = [];
  shown.forEach(o => { const key = new Date(o.orderedAt).toDateString(); let g = days[days.length - 1]; if (!g || g.key !== key) { g = { key, ms: o.orderedAt, rows: [] }; days.push(g); } g.rows.push(o); });
  const body = !ol.all.length ? `<div class="card" style="text-align:center;padding:48px"><h2 class="h3">No orders yet</h2><p class="mut" style="margin:0 0 16px">Add sarees to the cart and check out.</p><a class="btn" href="#/sarees">Browse Catalogue</a></div>`
    : !shown.length ? '<div class="card mut" style="text-align:center;padding:32px">No orders here.</div>'
    : days.map(g => {
      const live = g.rows.filter(o => !o.cancelled), sales = live.reduce((a, o) => a + o.price, 0), profit = live.reduce((a, o) => a + o.price - o.wholesalePrice, 0);
      const [l, sub] = dayLabel(g.ms);
      return `<div class="dayh"><b style="font-size:16px">${l}</b><span class="mut">${sub}</span><span style="flex:1"></span><span class="mut">${g.rows.length} order${g.rows.length > 1 ? 's' : ''}${live.length ? ' &middot; Sales ' + rupees(sales) + ' &middot; ' : ''}</span>${live.length ? `<b style="color:var(--ok)">Profit ${rupees(profit)}</b>` : ''}</div>
        <div class="slist" style="margin-bottom:18px">${g.rows.map(o => `<div class="orw" data-id="${o.id}"><div style="width:56px;height:70px;border-radius:8px;overflow:hidden;background:var(--line2)">${o.cover ? `<img loading="lazy" src="${photoUrl(o.cover, 160)}" style="width:100%;height:100%;object-fit:cover" alt="">` : ''}</div>
          <div style="min-width:0"><div style="font-weight:700;overflow:hidden;text-overflow:ellipsis;white-space:nowrap">${esc(o.sareeName)}${o.extraItems ? ` <span class="mut" style="font-weight:600">+${o.extraItems} more</span>` : ''}</div><div class="mut" style="font-size:13px">${esc(o.customerName)} &middot; #${o.id}${ol.filter === 'PENDING' && o.archived ? ' &middot; <b>Archived</b>' : ''}</div>${pendingMoney(o)}${mainOnlyNote(o)}</div>
          <div style="font-weight:700">${rupees(o.price)}</div><div>${statePill(o.state, o.stateLabel)}</div>
          <div class="mut" style="font-size:13px;text-align:right">${o.cancelled ? '' : 'Profit ' + rupees(o.price - o.wholesalePrice)}</div></div>`).join('')}</div>`;
    }).join('');
  el.innerHTML = `<a class="card sentry" href="#/parcels">${icon('parcels')}<b style="flex:1">Shipping Inbox</b><span>${ol.parcels ? ol.parcels + ' to review' : ''} &rsaquo;</span></a><div class="tabs" style="margin-bottom:16px">${chips}</div>${owed ? `<div style="font-weight:700;margin-bottom:10px">To receive \u00b7 ${rupees(owed)}</div>` : ''}${body}`;
  el.querySelectorAll('[data-f]').forEach(b => b.onclick = () => { ol.filter = b.dataset.f; olDraw(el); });
  el.querySelectorAll('[data-id]').forEach(r => r.onclick = () => { location.hash = '#/orders/' + r.dataset.id; });
}

async function olLoad(el) {
  ol.all = (await api('/api/orders')).orders;
  ol.parcels = (await api('/api/shipping/count')).count;
  olDraw(el);
}

/* =========================== ORDER DETAIL =========================== */
function stateBanner(d) {
  const due = rupees(d.wholesalerDue);
  const balance = rupees(d.remaining);
  const map = {
    BALANCE_DUE: [d.partPayment ? `The agreed advance of ${rupees(d.requiredNow)} has not been received. Do not send to the supplier until it is.` : 'The full payment has not been received. Do not send to the supplier until it is paid in full.', 'var(--warn-soft)', 'var(--warn-ink)'],
    TO_SEND: [d.remaining ? 'Advance received. Send the order to the supplier.' : 'Paid in full. Send the order to the supplier.', 'var(--ok-soft)', 'var(--ok-ink)'],
    SENT: ['Sent to the supplier. Click "Supplier confirmed" when it says it can ship.', 'var(--blush)', 'var(--plumd)'],
    CONFIRMED: [d.waitsForBalance ? `Get the ${balance} balance before you pay the supplier.` : `The supplier confirmed. Pay ${due} to the supplier so it can ship.`, 'var(--warn-soft)', 'var(--warn-ink)'],
    READY_TO_SHIP: ['Paid to the supplier. Add the courier and tracking number when it ships.', 'var(--blush)', 'var(--plumd)'],
    SHIPPED: [`In transit${d.expectedAt ? '. Expected by ' + dateText(d.expectedAt) : ''}. Mark delivered when the customer confirms.`, 'var(--blush)', 'var(--plumd)'],
    DELAYED: [`Late. It was expected by ${d.expectedAt ? dateText(d.expectedAt) : '-'}. Ask the supplier or courier for an update.`, 'var(--bad-soft2)', 'var(--bad)'],
    ISSUE: [d.issueNote, 'var(--bad-soft2)', 'var(--bad)'],
    CANCELLED: [(d.undone ? 'This cancellation was undone.' : 'Cancelled' + (d.cancelledAt ? ' on ' + dateText(d.cancelledAt) : '') + (d.cancelReason ? ' \u00B7 ' + d.cancelReason : '') + '.') + (d.archived ? ' It is archived.' : ''), 'var(--grey-soft)', 'var(--mut)'],
    DELIVERED: [`Delivered${d.deliveredAt ? ' on ' + dateText(d.deliveredAt) : ''}.`, 'var(--ok-soft)', 'var(--ok-ink)'],
  };
  const [t, bg, fg] = map[d.state] || map.TO_SEND;
  return `<div class="sbn" style="background:${bg};color:${fg}">${esc(t)}</div>`;
}

function timelineHtml(d) {
  const paidFull = d.remaining === 0, cleared = d.received >= d.requiredNow, advanced = d.partPayment && cleared, sent = !!d.sentAt, shipped = !!d.shippedAt, delivered = !!d.deliveredAt;
  const confirmed = ['CONFIRMED', 'SHIPPED', 'DELIVERED'].includes(d.status);
  const paidW = confirmed && d.paidOut >= d.wholesalePrice;
  const lastIn = d.payments.filter(p => p.direction === 'IN' && p.amount > 0).sort((a, b) => b.paidAt - a.paidAt)[0];
  const steps = [
    ['Order placed', dayTime(d.orderedAt), true, false],
    [paidFull ? 'Payment received' : advanced ? 'Advance received' : 'Payment', paidFull && lastIn ? `${rupees(d.received)} · ${dayTime(lastIn.paidAt)}` : advanced ? `${rupees(d.received)} received · balance ${rupees(d.remaining)}` : `Waiting for ${rupees(d.requiredNow - d.received)}`, paidFull || cleared, !cleared],
    ['Sent to supplier', sent ? dayTime(d.sentAt) : cleared ? 'Ready to send' : d.partPayment ? 'Locked until the advance is received' : 'Locked until fully paid', sent, cleared && !sent],
    ['Supplier confirmed', confirmed ? 'Confirmed' : 'Waiting for the supplier', confirmed, sent && !confirmed],
    ['Paid to supplier', paidW ? rupees(d.paidOut) : confirmed ? `Pay ${rupees(d.wholesalerDue)}` : 'After the supplier confirms', paidW, confirmed && !paidW && !shipped],
    ['Shipped', shipped ? `${dateText(d.shippedAt)} · ${d.courier} · ${d.tracking}` : 'Courier and tracking number', shipped, paidW && !shipped],
    ['Delivered', delivered ? dateText(d.deliveredAt) : d.expectedAt ? 'Expected by ' + dateText(d.expectedAt) : 'Mark when it arrives', delivered, shipped && !delivered],
  ];
  // A cancelled order only shows what did happen: nothing on it is waiting any more.
  return steps.filter(s => d.status !== 'CANCELLED' || s[2]).map(([t, sub, done, act]) => `<div class="step${done ? ' done' : act ? ' act' : ''}"><div class="dot">${done ? TICK : ''}</div><div><div style="font-weight:700;${done || act ? '' : 'color:var(--mut)'}">${esc(t)}</div><div class="mut" style="font-size:13px">${esc(sub)}</div></div></div>`).join('');
}

async function orderDetail(el, id) {
  let d;
  const load = async () => { d = await api('/api/orders/' + id); };
  try { await load(); } catch (e) {
    setTop({ crumb: '<a href="#/orders" style="text-decoration:none">Orders</a>', title: 'Order' });
    el.innerHTML = `<div class="card"><h2 class="h3">Order not found</h2><a class="btn2" href="#/orders">Back to orders</a></div>`; return;
  }
  const act = async (path, json = {}, okMsg = 'Done') => {
    try { await api(`/api/orders/${id}/${path}`, { method: 'POST', json }); toast(okMsg); await load(); draw(); return true; }
    catch (e) { toast(e.message, true); if (e.status === 409) { await load(); draw(); } return false; }
  };

  const actionsFor = d => {
    const L = []; // [label, handler, kind]
    const cancel = ['Cancel order', cancelOrder, 'quiet'];
    const wDue = rupees(d.wholesalerDue);
    switch (d.state) {
      case 'BALANCE_DUE': L.push(['Record payment', recordPayment, 'primary'], ['Send payment reminder', paymentReminder, 'secondary'], cancel); break;
      case 'TO_SEND': L.push(['Send to supplier', sendDialog, 'primary'], ['Edit prices', () => pricesDialog(false), 'secondary'], cancel); break;
      case 'SENT': L.push(['Supplier confirmed', () => act('confirm', {}, 'Marked confirmed'), 'primary'], ['Confirmed with new price', () => pricesDialog(true), 'secondary'], cancel); break;
      case 'CONFIRMED': L.push(d.waitsForBalance ? ['Record payment', recordPayment, 'primary'] : [`Pay supplier ${wDue}`, payWholesaler, 'primary'], ['Edit prices', () => pricesDialog(false), 'secondary'], cancel); break;
      case 'READY_TO_SHIP': L.push(['Add shipping details', shipDialog, 'primary'], ['Edit prices', () => pricesDialog(false), 'secondary'], cancel); break;
      case 'SHIPPED': case 'DELAYED':
        if (d.status === 'SENT_TO_WHOLESALER') L.push(['Supplier confirmed', () => act('confirm', {}, 'Marked confirmed'), 'primary'], ['Confirmed with new price', () => pricesDialog(true), 'secondary']);
        else if (d.status === 'CONFIRMED') L.push(d.canShip ? ['Add shipping details', shipDialog, 'primary'] : d.waitsForBalance ? ['Record payment', recordPayment, 'primary'] : [`Pay supplier ${wDue}`, payWholesaler, 'primary']);
        else L.push(['Mark as delivered', markDelivered, 'primary'], ['Copy tracking number', async () => toast(await copyText(d.tracking) ? 'Tracking number copied' : 'Could not copy', false), 'secondary']);
        if (d.status !== 'SENT_TO_WHOLESALER' && d.status !== 'CONFIRMED' && d.payable) L.push([`Pay supplier ${rupees(d.payable)}`, payWholesaler, 'quiet']);
        break;
      case 'CANCELLED':
        if (d.archived) L.push(['Unarchive order', () => act('unarchive', {}, 'Order unarchived'), 'primary']);
        else if (!d.money.archiveBlocker) L.push(['Archive order', () => act('archive', {}, 'Order archived'), 'primary']);
        break;
      case 'DELIVERED': if (d.payable) L.push([`Pay supplier ${rupees(d.payable)}`, payWholesaler, 'secondary']); L.push(['Report a problem', reportDialog, 'quiet-plum']); break;
      case 'ISSUE': L.push(['Send claim to supplier', claim, 'primary'], ['Mark issue resolved', () => act('resolve', {}, 'Marked resolved'), 'secondary']); break;
    }
    // A balance can be taken and asked for at any stage.
    if (d.status !== 'CANCELLED' && d.remaining && d.state !== 'BALANCE_DUE') {
      if (!L.some(b => b[0] === 'Record payment')) L.push(['Record payment', recordPayment, 'quiet-plum']);
      L.push(['Send payment reminder', paymentReminder, 'quiet-plum']);
    }
    if (d.status === 'SENT_TO_WHOLESALER' || d.status === 'CONFIRMED') L.push(['Remind supplier', remindSupplier, 'quiet-plum']);
    // Only before the parcel is on its way can a saree still turn out to be unavailable.
    if (!d.shippedAt && L.includes(cancel)) L.splice(L.indexOf(cancel), 0, ['Item out of stock', () => outOfStockDialog(d, id, async () => { await load(); draw(); }), 'quiet-plum']);
    return L;
  };

  const draw = () => {
    const btns = actionsFor(d);
    const handlers = btns.map(b => b[1]);
    const profit = d.price - d.wholesalePrice;
    setTop({ crumb: `<a href="#/orders" style="text-decoration:none">Orders</a> / #${d.id}`, title: d.items[0] ? d.items[0].name + (d.items.length > 1 ? ` +${d.items.length - 1} more` : '') : 'Order #' + d.id,
      actions: `<span style="display:flex;align-items:center;gap:8px">${statePill(d.state, d.stateLabel)}${d.status === 'CANCELLED' ? '' : d.remaining ? `<span class="pill-s" style="background:var(--warn-soft);color:var(--warn-ink)">${rupees(d.remaining)} due</span>` : '<span class="pill-s" style="background:var(--ok-soft);color:var(--ok-ink)">Paid</span>'}</span>` });
    el.innerHTML = `<div class="two" style="grid-template-columns:minmax(0,1fr) 400px"><div class="stack">${stateBanner(d)}
      <section class="card"><h2 class="h3">Progress</h2><div style="padding-top:4px">${timelineHtml(d)}</div></section>
      <section class="card"><h2 class="h3">Items</h2>${d.items.map(i => `<div class="cline" style="grid-template-columns:76px minmax(0,1fr) auto auto">${thumb(i.photo, 160, 96)}<div><div style="font-weight:700">${esc(i.name)}</div><div class="mut" style="font-size:13px">${i.code ? 'Code ' + esc(i.code) : ''}${i.color ? ' &middot; ' + esc(i.color) : ''}</div>${mainOnlyNote(i)}${i.color || i.mainOnly ? `<button type="button" class="btnq" data-photo="${i.id}" style="padding-left:0">${i.mainOnly ? 'Choose photo' : 'Change photo'}</button>` : ''}</div><div>&times; ${i.quantity}</div><div style="text-align:right;font-weight:700">${rupees(i.unitPrice * i.quantity)}<div class="mut" style="font-size:12px;font-weight:400">cost ${rupees(i.unitWholesalePrice * i.quantity)}</div></div></div>`).join('')}</section></div>
      <div class="stack"><section class="card acts">${btns.map(([label, , kind], i) => kind === 'primary' ? `<button class="btn" data-a="${i}">${esc(label)}</button>` : kind === 'secondary' ? `<button class="btn2" data-a="${i}">${esc(label)}</button>` : `<button class="btnq" data-a="${i}" style="${kind === 'quiet' ? 'color:var(--bad)' : ''}">${esc(label)}</button>`).join('') || `<div class="mut">${d.money.archiveBlocker ? 'Archive: ' + esc(d.money.archiveBlocker) : 'Nothing more to do on this order.'}</div>`}
        ${d.status !== 'CANCELLED' ? '<hr style="border:0;border-top:1px solid var(--line2);width:100%;margin:4px 0"><button class="btn2" id="custMsg">Send details + terms to customer</button>' : ''}</section>
      <section class="card" id="shipCard" hidden></section>
      <section class="card"><h2 class="h3">Money</h2>${d.discount ? `<div class="kv"><span>Original price</span><span>${rupees(d.price + d.discount)}</span></div><div class="kv"><span>Discount${d.discountPercent ? ' ' + d.discountPercent + '%' : ''}</span><span>&minus;${rupees(d.discount)}</span></div>` : ''}<div class="kv"><span>Order total</span><span>${rupees(d.price)}</span></div><div class="kv"><span>Customer paid</span><span>${rupees(d.received + d.held)}</span></div>${d.held ? `<div class="kv"><span>Of that, held for later</span><span>${rupees(d.held)}</span></div>` : ''}${d.remaining && d.status !== 'CANCELLED' ? `<div class="kv"><span>Still to receive</span><span style="color:var(--bad)">${rupees(d.remaining)}</span></div>` : ''}
        <div class="kv"><span>Supplier cost</span><span>${rupees(d.wholesalePrice)}</span></div><div class="kv"><span>Paid to supplier</span><span>${rupees(d.paidOut)}</span></div>
        ${d.status !== 'CANCELLED' ? `<div style="border-top:1px solid var(--line2);margin-top:6px;padding-top:10px;display:flex;align-items:center"><span style="flex:1;font-weight:700;color:var(--ok)">Profit</span><span style="font-size:22px;font-weight:700;color:var(--ok)">${rupees(profit)}</span></div>` : ''}
        ${d.payments.length ? `<div class="mut" style="font-size:12px;margin-top:12px;line-height:1.7">${d.payments.map(p => `${esc(p.label)} ${rupees(p.amount)}${p.kind === 'TRANSFER' ? '' : ' &middot; ' + METHODS.find(m => m[0] === p.method)[1]} &middot; ${dayTime(p.paidAt)}${p.note ? ' &middot; ' + esc(p.note) : ''}`).join('<br>')}</div>` : ''}</section>
      ${orderMoneyHtml(d)}${messagesCard()}
      <section class="card"><h2 class="h3">Customer and delivery</h2><div style="font-weight:700"><a href="#/customers/${d.customerId}" style="text-decoration:none">${esc(d.customerName)}</a></div>
        <div style="font-size:14px;line-height:1.6;margin-top:6px">${d.delivery.label ? '<b>' + esc(d.delivery.label) + '</b><br>' : ''}${esc(d.delivery.name)}${d.delivery.mobile ? ' &middot; ' + esc(d.delivery.mobile) : ''}<br>${esc(d.delivery.address) || '<span class="mut">No address</span>'}</div>
        ${d.canChangeAddress ? '<button class="btn2" id="chAddr" style="height:36px;font-size:14px;margin-top:12px">Change address</button>' : ''}<div class="mut" style="font-size:13px;margin-top:12px">Supplier: ${esc(d.wholesalerName)}</div></section></div></div>`;
    el.querySelectorAll('[data-a]').forEach(b => b.onclick = () => handlers[Number(b.dataset.a)]());
    el.querySelectorAll('[data-photo]').forEach(b => b.onclick = () => choosePhoto(d.items.find(i => i.id === Number(b.dataset.photo))));
    const cm = document.getElementById('custMsg'); if (cm) cm.onclick = () => openComposer({ ask: { kind: 'orderDetails', order: id }, title: 'Details and terms for the customer', intro: 'Send this once the customer has decided to order.' });
    el.querySelectorAll('[data-pay]').forEach(b => b.onclick = () => paymentMessage(d.payments.find(p => p.id === Number(b.dataset.pay))));
    const th = document.getElementById('thanks'); if (th) th.onclick = thankYou;
    const ca = document.getElementById('chAddr'); if (ca) ca.onclick = changeAddress;
    wireOrderMoney(el, d, id, async () => { await load(); draw(); });
    if (d.status === 'SHIPPED' || d.status === 'DELIVERED') shipmentCard(document.getElementById('shipCard'), id, d.customerWa, async () => { await load(); draw(); });
  };

  /* ---- dialogs ---- */
  function formDialog(title, body, okLabel, onSubmit, { width = 460, intro = '', sarees = false } = {}) {
    const m = modal(`<h2 class="h3" style="margin-bottom:6px">${esc(title)}</h2>${intro ? `<p class="mut" style="margin:0 0 14px;font-size:13px;line-height:1.5">${intro}</p>` : ''}${sarees ? `<div class="stack" style="gap:8px;margin-bottom:12px">${d.items.map(sareeLine).join('')}</div>` : ''}${body}<div class="err" id="derr"></div><div class="row-end" style="margin-top:18px"><button class="btnq" data-x>Cancel</button><button class="btn" data-ok>${esc(okLabel)}</button></div>`, { width });
    m.el.querySelector('[data-x]').onclick = m.close;
    const ok = m.el.querySelector('[data-ok]');
    ok.onclick = async () => {
      ok.disabled = true; m.el.querySelector('#derr').textContent = '';
      try { await onSubmit(m); } catch (e) { m.el.querySelector('#derr').textContent = e.message; if (e.status === 409) { await load(); draw(); } }
      ok.disabled = false;
    };
    const first = m.el.querySelector('input,textarea'); if (first) first.focus();
    return m;
  }
  const post = (path, json) => api(`/api/orders/${id}/${path}`, { method: 'POST', json });

  function recordPayment() {
    let advance = {};
    const pm = formDialog('Record payment', `<div class="kv"><span>Still to receive</span><span>${rupees(d.remaining)}</span></div><div id="adv" style="margin-top:10px"></div><label class="lbl" style="margin-top:12px">Amount received &#8377;</label><input class="inp" id="amt" inputmode="numeric" value="${d.remaining}">
      <label class="lbl" style="margin-top:12px">Method</label>${methodSelect()}<label class="lbl" style="margin-top:12px">Reference (optional)</label><input class="inp" id="note">`, 'Save payment',
      async m => {
        const amount = parseInt(m.el.querySelector('#amt').value, 10) || 0;
        const used = Object.values(advance).reduce((a, b) => a + b, 0);
        // Using an advance moves money, so it is shown once more first.
        if (used && used + amount <= d.remaining && !await confirmAdvancePayment(amount)) return;
        await post('payment', { amount, method: m.el.querySelector('#method').value, note: m.el.querySelector('#note').value, advance, expected: d.remaining }); m.close(); toast('Payment saved'); await load(); draw(); }, { sarees: true });
    const show = () => balanceCard(pm.el.querySelector('#adv'), 'advance', d.money.advanceSources, advance, d.remaining, use => {
      advance = use;
      pm.el.querySelector('#amt').value = Math.max(0, d.remaining - Object.values(use).reduce((a, b) => a + b, 0)) || '';
      show();
    });
    show();

    function confirmAdvancePayment(amount) {
      const picked = Object.entries(advance).filter(([, v]) => v > 0).sort((a, b) => a[0] - b[0]);
      const used = picked.reduce((a, [, v]) => a + v, 0);
      const left = Math.max(0, d.money.advanceSources.reduce((a, s) => a + s.available, 0) - used);
      const row = (a, b) => `<div class="kv"><span>${a}</span><span>${b}</span></div>`;
      return new Promise(done => {
        let answer = false;
        const c = modal(`<h2 class="h3">Save this payment?</h2><div class="stack" style="gap:8px;margin-bottom:10px">${d.items.map(sareeLine).join('')}</div>
          ${row('Due on order #' + id, rupees(d.remaining))}${picked.map(([k, v]) => row('From advance (#' + k + ')', rupees(v))).join('')}${row('Cash received now', rupees(amount))}${row('<b>Total applied</b>', '<b>' + rupees(used + amount) + '</b>')}${row('Still to receive', rupees(Math.max(0, d.remaining - used - amount)))}${row('Advance left', rupees(left))}
          <div class="row-end" style="margin-top:18px"><button class="btnq" data-x>Back</button><button class="btn" data-ok>Save payment</button></div>`, { width: 460, onClose: () => done(answer) });
        c.el.querySelector('[data-x]').onclick = c.close;
        c.el.querySelector('[data-ok]').onclick = () => { answer = true; c.close(); };
      });
    }
  }
  function paymentReminder() { openComposer({ ask: { kind: 'paymentReminder', order: id }, title: 'Payment reminder', intro: 'A gentle message asking the customer to pay the rest.' }); }

  // Picks which of the saree's photos one line shows. Nothing else about the order changes.
  async function choosePhoto(item) {
    let saree;
    try { saree = await api('/api/sarees/' + item.sareeId); } catch (e) { toast(e.message, true); return; }
    let picked = item.mainOnly ? '' : item.photo;
    const names = p => [...new Set(saree.colors.filter(c => c.photoPath === p).map(c => c.name))].join(', ') || 'No color name';
    const m = modal(`<h2 class="h3">Photo for this item</h2><p class="mut" style="margin:0 0 12px;font-size:13px">${item.color ? 'Ordered color: ' + esc(item.color) + '. ' : ''}Only the photo on this order line changes.</p>
      <div style="display:grid;grid-template-columns:repeat(auto-fill,minmax(140px,1fr));gap:10px;max-height:50vh;overflow:auto">${saree.photos.map(p => `<button type="button" data-ph="${esc(p)}" aria-pressed="${p === picked}" style="padding:3px;border:3px solid ${p === picked ? 'var(--plum)' : 'transparent'};border-radius:12px;background:none;cursor:pointer;font:inherit;color:inherit"><img src="${photoUrl(p, 400)}" alt="" style="width:100%;aspect-ratio:4/5;object-fit:contain;background:var(--blush);border-radius:8px"><div class="mut" style="font-size:12px">${esc(names(p))}</div></button>`).join('') || '<p class="mut">This saree has no photo. Add one in the Catalogue first.</p>'}</div>
      <div class="err" data-perr></div><div class="row-end" style="margin-top:14px"><button class="btnq" data-x>Cancel</button><button class="btn" data-ok disabled>Save</button></div>`, { width: 640 });
    const ok = m.el.querySelector('[data-ok]');
    m.el.querySelectorAll('[data-ph]').forEach(b => b.onclick = () => {
      picked = b.dataset.ph; ok.disabled = !item.mainOnly && picked === item.photo;
      m.el.querySelectorAll('[data-ph]').forEach(x => { x.setAttribute('aria-pressed', String(x === b)); x.style.borderColor = x === b ? 'var(--plum)' : 'transparent'; });
    });
    m.el.querySelector('[data-x]').onclick = m.close;
    ok.onclick = async () => { try { await post('photo', { itemId: item.id, path: picked }); m.close(); await load(); draw(); } catch (e) { m.el.querySelector('[data-perr]').textContent = e.message; } };
  }

  function sendDialog() {
    // A main photo standing in for a missing color is not downloaded.
    const shots = [...new Set(d.items.filter(i => !i.mainOnly).map(i => i.photo).filter(Boolean))];
    const without = d.items.filter(i => i.mainOnly || !i.photo).map(i => i.name + (i.color ? ` (${i.color})` : ''));
    const zip = () => `/api/orders/${id}/photos-zip` + logo.query().replace('&', '?');
    let link = null;
    const logo = logoControl({ items: () => shots.map(p => ({ key: p, src: photoUrl(p), thumb: photoUrl(p, 200) })), changed: () => { if (link) link.href = zip(); } });
    const m = openComposer({
      ask: { kind: 'wholesalerOrder', order: id }, title: 'Send to supplier',
      intro: (d.wholesalerArchived ? `${d.wholesalerName} is archived. Check that they still supply before you send this. ` : '') + 'Download the photos (each saree in its chosen color), then send the message and photos in WhatsApp. Come back and mark it as sent.',
      extra: `<div class="stack" style="gap:8px;margin-bottom:10px">${d.items.map(sareeLine).join('')}</div><div class="lghost"></div>${without.length ? `<div class="smsg warn">Not in the download, no photo for: ${esc(without.join(', '))}. Use &ldquo;Choose photo&rdquo; on the order to fix it, or send without it.</div>` : ''}<a class="btn2" data-zip href="/api/orders/${id}/photos-zip" download>Download photos</a><div class="err" data-serr></div>`,
      more: '<button class="btn2" data-sent>I sent it, mark as sent</button>',
    });
    link = m.el.querySelector('[data-zip]');
    logo.mount(m.el.querySelector('.lghost'));
    m.el.querySelector('[data-sent]').onclick = async () => {
      try { await post('sent', {}); m.close(); toast('Marked as sent'); await load(); draw(); } catch (e) { m.el.querySelector('[data-serr]').textContent = e.message; if (e.status === 409) { await load(); draw(); } }
    };
  }

  function pricesDialog(confirm) {
    const canW = d.canEditWholesalerPrice;
    const start = { percent: d.discountPercent > 0, value: d.discountPercent || d.discount, belowOk: false };
    const off = { ...start };
    const pm = formDialog(confirm ? 'Confirmed with new price' : 'Edit prices', `${!canW ? '<div class="banner" style="margin-bottom:12px">The supplier has been paid, so its price can no longer change.</div>' : ''}
      ${d.items.map(i => `<div style="margin-bottom:12px"><div style="font-weight:700">${esc(i.name)}${i.color ? ' &middot; ' + esc(i.color) : ''} &times; ${i.quantity}</div><div class="g2" style="margin-top:6px"><div><label class="lbl" style="font-size:12px">Supplier cost &#8377;</label><input class="inp" data-w="${i.id}" inputmode="numeric" value="${i.unitWholesalePrice}"${canW ? '' : ' disabled'}></div><div><label class="lbl" style="font-size:12px">Customer's price &#8377;</label><input class="inp" data-c="${i.id}" inputmode="numeric" value="${i.unitPrice}" disabled></div></div></div>`).join('')}
      <label class="check" style="cursor:pointer;margin-top:4px"><input type="checkbox" id="chc" style="accent-color:var(--plum)"> Change the customer's price too</label><div class="mut" style="font-size:12px;margin-top:4px">Off by default: the customer keeps the price she paid.</div><div id="pdisc" style="margin-top:14px"></div>`,
      confirm ? 'Save and mark confirmed' : 'Save prices',
      async m => {
        const chc = m.el.querySelector('#chc').checked;
        const lines = d.items.map(i => ({ itemId: i.id, wholesale: parseInt(m.el.querySelector(`[data-w="${i.id}"]`).value, 10) || 0, customer: parseInt(m.el.querySelector(`[data-c="${i.id}"]`).value, 10) || 0 }));
        // An untouched discount keeps its rupees.
        const touched = off.percent !== start.percent || off.value !== start.value || off.belowOk;
        const original = lines.reduce((a, l, n) => a + (chc ? l.customer : d.items[n].unitPrice) * d.items[n].quantity, 0);
        const total = original - Math.min(original, touched ? discountRupees(off, original) : d.discount);
        const received = d.received, reapply = Math.min(d.held, Math.max(0, total - received));
        let use = 0;
        if (reapply > 0) {
          const choice = await reapplyDialog(total, reapply);
          if (choice === null) { m.el.querySelector('[data-ok]').disabled = false; return; }
          use = choice;
        }
        await post('prices', { lines, changeCustomer: chc, confirm, ...(touched ? { discount: discountSend(off) || { amount: 0 } } : {}), reapply: use, expectedHeld: d.held }); m.close(); toast('Prices saved'); await load(); draw();
      }, { width: 520 });
    const block = () => {
      const chc = pm.el.querySelector('#chc').checked;
      const sum = (sel, key) => d.items.reduce((a, i) => a + (parseInt(pm.el.querySelector(`[${sel}="${i.id}"]`).value, 10) || 0) * i.quantity, 0);
      discountBlock(pm.el.querySelector('#pdisc'), off, chc ? sum('data-c') : d.items.reduce((a, i) => a + i.unitPrice * i.quantity, 0), sum('data-w'), () => {});
    };
    pm.el.querySelector('#chc').onchange = e => { pm.el.querySelectorAll('[data-c]').forEach(i => { i.disabled = !e.target.checked; }); block(); };
    pm.el.querySelectorAll('[data-c],[data-w]').forEach(i => i.addEventListener('change', block));
    block();
  }

  /** Money kept from this order can go back against a higher total, only as the customer agreed. Resolves with the rupees, or null to go back. */
  function reapplyDialog(total, reapply) {
    return new Promise(done => {
      let answer = null;
      const row = (a, b) => `<div class="kv"><span>${a}</span><span>${b}</span></div>`;
      const m = modal(`<h2 class="h3">Price goes up ${rupees(total - d.price)}</h2><div class="stack" style="gap:8px;margin-bottom:10px">${d.items.map(sareeLine).join('')}</div>
        ${row('Order total', rupees(d.price) + ' &rarr; ' + rupees(total))}${row('Held for ' + esc(d.customerName), rupees(d.held) + ' &rarr; ' + rupees(d.held - reapply))}${row('Balance due after saving', rupees(Math.max(0, total - d.received - reapply)))}
        <label class="check" style="cursor:pointer;margin-top:10px"><input type="checkbox" id="agreed" style="accent-color:var(--plum)"> ${esc(d.customerName)} agreed to use ${rupees(reapply)} of the held amount for this order</label>
        <div class="mut" style="font-size:12px;margin-top:6px">No new payment is recorded and no cash moves.</div>
        <div class="row-end" style="margin-top:18px;flex-wrap:wrap"><button class="btnq" data-x>Keep the old price</button><button class="btn2" data-no>Save without using it</button><button class="btn" data-ok disabled>Save and reapply ${rupees(reapply)}</button></div>`, { width: 520, onClose: () => done(answer) });
      const q = s => m.el.querySelector(s);
      q('#agreed').onchange = e => { q('[data-ok]').disabled = !e.target.checked; };
      q('[data-x]').onclick = m.close;
      q('[data-no]').onclick = () => { answer = 0; m.close(); };
      q('[data-ok]').onclick = () => { answer = reapply; m.close(); };
    });
  }

  function payWholesaler() {
    let credit = {};
    const cash = () => d.payable - Object.values(credit).reduce((a, b) => a + b, 0);
    const pm = formDialog('Pay supplier', `<div class="kv"><span>Amount due</span><span style="font-size:20px;color:var(--plum)">${rupees(d.payable)}</span></div><div class="mut" style="font-size:12px;margin-bottom:12px">The amount is always the exact amount due.</div>
      <div id="cred" style="margin-bottom:12px"></div><div class="kv" id="cashRow" hidden></div><label class="lbl">Method</label>${methodSelect()}<label class="lbl" style="margin-top:12px">Reference (optional)</label><input class="inp" id="note">`, 'Save payment',
      async m => { await post('pay-wholesaler', { method: m.el.querySelector('#method').value, note: m.el.querySelector('#note').value, credit }); m.close(); toast('Payment saved'); await load(); draw(); }, { sarees: true });
    const show = () => {
      const row = pm.el.querySelector('#cashRow');
      row.hidden = !Object.keys(credit).length;
      row.innerHTML = `<span>Cash to pay</span><span>${rupees(cash())}</span>`;
      balanceCard(pm.el.querySelector('#cred'), 'credit', d.money.creditSources, credit, d.payable, use => { credit = use; show(); });
    };
    show();
  }

  /** Resolves true only when the person chooses to ship with money still due. */
  function shipAnyway(due) {
    return new Promise(done => {
      const m = modal(`<h2 class="h3">${rupees(due)} still due from the customer</h2><p>Order total ${rupees(d.price)} &middot; received ${rupees(d.received)}</p>
        <div class="row-end"><button class="btnq" data-go>Ship anyway</button><button class="btn" data-x>Don't ship</button></div>`, { width: 420, onClose: () => done(false) });
      // The first answer wins, so choosing is told before the dialog closes.
      const end = v => { done(v); m.close(); };
      m.el.querySelector('[data-go]').onclick = () => end(true);
      m.el.querySelector('[data-x]').onclick = () => end(false);
    });
  }

  function shipDialog() {
    let courier = '';
    const couriers = ['India Post', 'Shree Anjani Courier'];
    const m = formDialog('Shipping details', `<label class="lbl">Courier</label><div style="display:flex;gap:8px;flex-wrap:wrap" id="cour">${[...couriers, 'Other'].map(c => `<button type="button" class="chip off" data-c="${c}">${c}</button>`).join('')}</div>
      <input class="inp" id="other" placeholder="Courier name" style="margin-top:10px;display:none"><label class="lbl" style="margin-top:14px">Tracking number</label><input class="inp" id="trk"><div class="smsg warn" id="sdup" hidden></div>
      <label class="lbl" style="margin-top:14px">Parcel photo (optional; it cannot be added after shipping)</label><input type="file" id="sfile" accept="image/*,.heic,.heif">`, 'Mark as shipped',
      async m => {
        const name = (courier === 'Other' ? m.el.querySelector('#other').value : courier).trim(), tracking = m.el.querySelector('#trk').value.trim();
        const file = m.el.querySelector('#sfile').files[0];
        await load();
        const due = Math.max(0, d.price - d.received);
        if (due && name && tracking && !(await shipAnyway(due))) return;
        if (file) await api(`/api/upload/ship?order=${id}&courier=${encodeURIComponent(name)}&tracking=${encodeURIComponent(tracking)}&due=${due}`, { method: 'POST', body: file });
        else await post('ship', { courier: name, tracking, due });
        m.close(); toast('Marked as shipped'); await load(); draw();
        openComposer({ ask: { kind: 'shipped', order: id }, title: 'Tell the customer', intro: 'The order is shipped. You can send this message to the customer.' });
      }, { intro: `Expected delivery in about ${d.deliveryDays} days.` });
    m.el.querySelector('#trk').onchange = async e => {
      const note = m.el.querySelector('#sdup');
      try {
        const other = (await api(`/api/shipping/docket?number=${encodeURIComponent(e.target.value)}&except=${id}`)).orderId;
        note.hidden = !other; note.textContent = other ? `This number is already on order #${other}.` : '';
      } catch (x) { note.hidden = true; }
    };
    m.el.querySelectorAll('[data-c]').forEach(b => b.onclick = () => {
      courier = b.dataset.c; m.el.querySelectorAll('[data-c]').forEach(x => { x.className = 'chip' + (x === b ? '' : ' off'); });
      m.el.querySelector('#other').style.display = courier === 'Other' ? 'block' : 'none';
    });
  }

  async function markDelivered() { if (await confirmBox('Mark as delivered?', 'Do this once the customer has received the parcel.', 'Mark delivered')) { await act('delivered', {}, 'Marked delivered'); if (d.status === 'DELIVERED') thankYou(); } }
  function cancelOrder() { cancelDialog(d, reason => act('cancel', { reason }, 'Order cancelled')); }
  function reportDialog() {
    formDialog('Report a problem', '<label class="lbl">What went wrong?</label><textarea class="inp" id="note" style="height:100px" placeholder="For example: border torn, wrong color"></textarea>', 'Save',
      async m => { await post('issue', { note: m.el.querySelector('#note').value }); m.close(); toast('Problem noted'); await load(); draw(); });
  }
  function remindSupplier() { openComposer({ ask: { kind: 'wholesalerReminder', order: id }, title: 'Reminder for the supplier', intro: 'The same order again, asking them to ship it.' }); }
  /* Optional messages about money really received or returned. Nothing is sent by itself. */
  function paymentMessage(p) {
    const refund = p.kind === 'REFUND';
    openComposer({ ask: { kind: refund ? 'refundConfirmation' : 'paymentReceipt', order: id, payment: p.id }, title: refund ? 'Refund confirmation' : 'Payment receipt', intro: 'Optional. Check it, then send it yourself.' });
  }
  function thankYou() { openComposer({ ask: { kind: 'deliveredThanks', order: id }, title: 'Send a thank-you?', intro: 'Optional. Close this to skip it.' }); }
  const messagesCard = () => {
    const rows = d.payments.filter(p => p.direction === 'IN' && p.kind !== 'TRANSFER'), delivered = d.status === 'DELIVERED';
    if (!rows.length && !delivered) return '';
    return `<details class="card"><summary style="cursor:pointer;font-weight:700">Optional messages to the customer</summary><div class="stack" style="gap:8px;margin-top:12px">${rows.map(p => `<button class="btn2" data-pay="${p.id}" style="height:auto;min-height:40px;font-size:14px">${p.kind === 'REFUND' ? 'Refund confirmation' : 'Receipt'} &middot; ${rupees(Math.abs(p.amount))} &middot; ${dateText(p.paidAt)}</button>`).join('')}${delivered ? '<button class="btn2" id="thanks" style="height:40px;font-size:14px">Thank-you message</button>' : ''}</div></details>`;
  };
  function claim() { openComposer({ ask: { kind: 'claim', order: id }, title: 'Claim to the supplier', intro: 'Tell the supplier about the problem. Share the unboxing video in WhatsApp.' }); }

  async function changeAddress() {
    const cu = await api('/api/customers/' + d.customerId);
    formDialog('Change delivery address', `<div class="stack" style="gap:10px">${cu.addresses.map((a, i) => `<label class="opt"><input type="radio" name="na" value="${a.id}"${i === 0 ? ' checked' : ''}><div><b>${esc(a.label)}</b><div style="font-size:14px;line-height:1.5">${esc(a.receiverName)}<br>${esc(a.text)}</div></div></label>`).join('') || '<p class="mut">No addresses saved.</p>'}</div>
      ${d.status !== 'PLACED' && d.status !== 'PAID' ? '<div class="mut" style="font-size:12px;margin-top:10px">If you already sent this order to the supplier, tell them about the new address.</div>' : ''}`, 'Use this address',
      async m => { const r = m.el.querySelector('[name=na]:checked'); if (!r) throw new Error('Choose an address'); await post('address', { addressId: Number(r.value) }); m.close(); toast('Address changed'); await load(); draw(); });
  }

  draw();
  pages.orders.refresh = async () => { try { await load(); draw(); } catch (e) { if (e.status === 404) { toast('This order was removed', true); location.hash = '#/orders'; } } };
}

page('orders', {
  title: 'Orders', crumb: '',
  async render(el, args) {
    if (args[0] === 'pending') ol.filter = 'PENDING';
    else if (args[0]) return orderDetail(el, Number(args[0]));
    const whs = await wholesalers(true);
    if (store.wholesaler && !whs.some(w => w.id === store.wholesaler)) store.wholesaler = 0;
    const opts = ['<option value="0">All suppliers</option>'].concat(whs.map(w => `<option value="${w.id}"${w.id === store.wholesaler ? ' selected' : ''}>${esc(w.name)}</option>`)).join('');
    setTop({ title: 'Orders', actions: `<div class="srch">${SEARCH}<input id="q" placeholder="Search customer, saree or order number" value="${esc(ol.q)}"></div><select class="pill" id="wsel" aria-label="Supplier">${opts}</select><a class="btn" href="#/cart">${icon('cart', 18)}Cart</a>` });
    document.getElementById('q').oninput = e => { ol.q = e.target.value; olDraw(el); };
    document.getElementById('wsel').onchange = e => { store.wholesaler = Number(e.target.value); olDraw(el); };
    pages.orders.refresh = () => olLoad(el);
    await olLoad(el);
  },
  async refresh() {},
});
