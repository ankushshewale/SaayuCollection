'use strict';
/* Home: what needs attention, quick actions and the business overview. */

const home = { period: 'MONTH' };

page('home', {
  title: 'Home', crumb: '',
  async render(el) {
    const whs = await wholesalers(true);
    if (store.wholesaler && !whs.some(w => w.id === store.wholesaler)) store.wholesaler = 0;
    const opts = ['<option value="0">All suppliers</option>'].concat(whs.map(w => `<option value="${w.id}"${w.id === store.wholesaler ? ' selected' : ''}>${esc(w.name)}</option>`)).join('');
    const today = `${weekdayText(Date.now())} ${dateText(Date.now())}`;
    setTop({ crumb: esc(today), title: 'Hello, Saayu!', actions: `<select class="pill" id="wsel" aria-label="Supplier">${opts}</select>` });
    document.getElementById('wsel').onchange = e => { store.wholesaler = Number(e.target.value); draw(); };
    let n = null, parcels = 0;
    const load = async () => { n = await api(`/api/home?wholesaler=${store.wholesaler}&period=${home.period}`); parcels = (await api('/api/shipping/count')).count; };
    const go = (filter) => { ol.filter = filter; location.hash = '#/orders'; };
    const draw = async () => {
      try { await load(); } catch (e) { toast(e.message, true); return; }
      const row = (label, count, filter, urgent) => `<div class="orow" data-go="${filter}" style="grid-template-columns:minmax(0,1fr) 60px;cursor:pointer"><div style="font-weight:600">${label}</div><div style="text-align:right;font-size:20px;font-weight:700;color:${count ? (urgent ? 'var(--bad)' : 'var(--plum)') : 'var(--mut)'}">${count}</div></div>`;
      const stat = (label, value, hl, href, note) => `<${href ? 'a href="' + href + '"' : 'div'} class="card" style="padding:16px 18px;text-decoration:none;color:inherit;${hl ? 'background:var(--blush);border-color:var(--blush-line)' : ''}"><div class="mut" style="font-size:13px">${label}</div><div style="font-size:24px;font-weight:700;${hl ? 'color:var(--plumd)' : ''}">${value}</div>${note ? `<div class="mut" style="font-size:12px">${note}</div>` : ''}</${href ? 'a' : 'div'}>`;
      const money = await api('/api/money?wholesaler=' + store.wholesaler);
      const advances = money.advances.reduce((a, r) => a + r.paidIn, 0), credits = money.credits.reduce((a, r) => a + r.paidOut, 0), old = money.review.length;
      const mrow = (href, label, sub, amount) => `<a class="orow" href="${href}" style="grid-template-columns:minmax(0,1fr) 120px;text-decoration:none;color:inherit"><div><div style="font-weight:600">${label}</div><div class="mut" style="font-size:12px">${sub}</div></div><div style="text-align:right;font-size:20px;font-weight:700">${rupees(amount)}</div></a>`;
      const liveAdv = money.advances.filter(r => !r.cancelled), liveSum = liveAdv.reduce((a, r) => a + r.paidIn, 0);
      const advanceNote = liveAdv.length ? `${money.advances.length} order${money.advances.length === 1 ? '' : 's'}: ${rupees(advances - liveSum)} cancelled + ${rupees(liveSum)} active` : "You are holding customers' money";
      const toReceive = n.toReceive ? mrow('#/orders/pending', 'To receive from customers', n.toReceiveOrders + (n.toReceiveOrders === 1 ? ' order' : ' orders'), n.toReceive) : '';
      const moneyToSettle = advances || credits || old || n.toReceive ? `<section class="card"><h2 class="h3">Money to settle</h2>${toReceive}${advances || credits ? mrow('#/money/advances', 'Customer advances', advanceNote, advances) + mrow('#/money/credits', 'Supplier credits', 'Suppliers are holding your money', credits) : ''}${old ? `<a href="#/money/review" class="btn2" style="margin-top:10px;width:100%;height:auto;min-height:40px;white-space:normal;justify-content:center;text-align:center;padding:8px 14px">${old} old cancelled order${old === 1 ? '' : 's'} to review</a>` : ''}</section>` : '';
      const el2 = document.getElementById('homeBody');
      el2.innerHTML = `<div class="two" style="grid-template-columns:minmax(0,1fr) minmax(0,1.3fr)"><div class="stack">
        ${moneyToSettle}<section class="card"><h2 class="h3">Needs attention</h2>${row('Delayed orders', n.delayed, 'DELAYED', true)}${row('Orders to send', n.toSend, 'TO_SEND')}${row('Awaiting shipment', n.awaitingShipment, 'READY')}${parcels ? `<div class="orow" id="homeParcels" style="grid-template-columns:minmax(0,1fr) 60px;cursor:pointer"><div style="font-weight:600">Parcel labels to review</div><div style="text-align:right;font-size:20px;font-weight:700;color:var(--plum)">${parcels}</div></div>` : ''}${n.allCaughtUp && !parcels ? '<div style="color:var(--ok,var(--ok-ink));font-weight:600;font-size:14px;margin-top:10px">All caught up!</div>' : ''}</section>
        <section class="card"><h2 class="h3">Quick actions</h2><div style="display:flex;gap:10px;flex-wrap:wrap"><a class="btn" href="#/cart">${icon('cart', 18)}${n.cartCount ? `Open cart (${n.cartCount})` : 'Open cart'}</a><a class="btn2" href="#/sarees/new">${PLUS}Add saree</a><a class="btn2" href="#/sarees">Choose a saree for an order</a></div></section></div>
        <div class="stack"><section class="card" style="padding-bottom:20px"><div style="display:flex;align-items:center;margin-bottom:14px"><h2 class="h3" style="margin:0;flex:1">Business overview</h2><div style="display:flex;gap:6px">${[['MONTH', 'This month'], ['TODAY', 'Today']].map(([k, l]) => `<button class="chip${home.period === k ? '' : ' off'}" data-p="${k}" style="${home.period === k ? 'background:var(--fill);color:#fff' : ''}">${l}</button>`).join('')}</div></div>
          <div style="background:var(--fill);color:#fff;border-radius:16px;padding:18px 22px"><div style="font-size:13px;opacity:.85">Delivered gross profit</div><div style="font-size:36px;font-weight:700">${rupees(n.deliveredProfit)}</div>${n.unpaidOrders ? `<div style="font-size:13px">+ ${rupees(n.unpaidProfit)} on ${n.unpaidOrders} delivered ${n.unpaidOrders === 1 ? 'order' : 'orders'} not yet paid for</div>` : ''}</div>
          <div style="display:grid;grid-template-columns:1fr 1fr;gap:12px;margin-top:12px">${stat('Orders placed', n.ordersPlaced)}${stat('Received', rupees(n.received), false, '', n.refundedToCustomers ? `after ${rupees(n.refundedToCustomers)} refunded` : '')}${stat('Paid out', rupees(n.paidOut), false, '', n.refundedByWholesalers ? `after ${rupees(n.refundedByWholesalers)} refunded` : '')}${stat('Unrealised profit', rupees(n.unrealisedProfit), true, '', `${n.undeliveredOrders} ${n.undeliveredOrders === 1 ? 'order' : 'orders'} not delivered`)}</div>
          <p class="mut" style="font-size:12px;margin:12px 0 0">Unrealised profit counts all dates. Delivered profit counts orders delivered in the period.</p></section></div></div>`;
      const hp = el2.querySelector('#homeParcels'); if (hp) hp.onclick = () => { location.hash = '#/parcels'; };
      el2.querySelectorAll('[data-go]').forEach(r => r.onclick = () => go(r.dataset.go));
      el2.querySelectorAll('[data-p]').forEach(b => b.onclick = () => { home.period = b.dataset.p; draw(); });
    };
    el.innerHTML = '<div id="homeBody"></div>';
    pages.home.refresh = draw;
    await draw();
  },
  async refresh() {},
});
