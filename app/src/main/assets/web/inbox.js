'use strict';
/* Saree Inbox: review drafts shared to the phone and add the Ready ones to the catalogue.
   Supplier messages are shown as text only. */

const INBOX_STATE = { COLLECTING: ['Collecting', 'var(--warn-soft)', 'var(--warn-ink)'], READY: ['Ready', 'var(--ok-soft)', 'var(--ok-ink)'], ADDED: ['Added', 'var(--grey-soft)', 'var(--mut)'] };
const inboxPill = s => { const [l, bg, fg] = INBOX_STATE[s]; return `<span class="pill-s" style="background:${bg};color:${fg}">${l}</span>`; };
const inboxView = { filter: 'READY' };

page('inbox', {
  title: 'Saree Inbox', crumb: '',
  async render(el, parts) {
    if (parts[0]) await inboxDraft(el, Number(parts[0]));
    else await inboxList(el);
  },
});

async function inboxList(el) {
  const def = pages.inbox;
  // Why a card has no picture. An added draft's photos belong to its saree, so it never says "No photo".
  const videoPic = d => d.videoThumb ? `<img loading="lazy" src="/video-thumb?p=${encodeURIComponent(d.videoThumb)}" alt="">` : '';
  const blank = d => d.state !== 'ADDED' ? noPhoto('') : `<div class="nophoto moved">${d.sareeDeleted ? 'Saree deleted' : 'Photos moved to catalogue'}</div>`;
  const draw = async () => {
    const all = (await api('/api/inbox')).drafts;
    const shown = all.filter(d => d.state === inboxView.filter);
    el.innerHTML = `<div class="tabs">${Object.keys(INBOX_STATE).map(k => `<button class="chip${inboxView.filter === k ? '' : ' off'}" data-f="${k}">${INBOX_STATE[k][0]} (${all.filter(d => d.state === k).length})</button>`).join('')}</div>
      ${shown.length ? byDay(shown, d => d.at).map(([day, group]) => `<div class="dayhead">${day}</div><div class="grid">${group.map(d => `<div class="scard" data-id="${d.id}" tabindex="0" role="link" aria-label="${esc(d.title)}">
        <div class="ph">${d.cover ? `<img loading="lazy" src="${photoUrl(d.cover, 420)}" alt="">` : videoPic(d) || blank(d)}${d.sareeDeleted ? '' : `<span class="cnt">${d.photoCount} photo${d.photoCount === 1 ? '' : 's'}${d.videoCount ? ` \u00B7 ${d.videoCount} video${d.videoCount === 1 ? '' : 's'}` : ''}</span>`}</div>
        <div class="b"><div style="font-weight:700;margin-bottom:6px">${esc(d.title)}</div>${inboxPill(d.state)} <span class="mut" style="font-size:12px">Changed ${dateTimeText(d.updatedAt)}</span></div></div>`).join('')}</div>`).join('')
        : `<div class="card"><p class="mut" style="margin:0">${inboxView.filter === 'READY' ? 'No drafts are Ready. Mark a draft Ready on the phone.' : 'Nothing here.'}</p></div>`}`;
    el.querySelectorAll('[data-f]').forEach(b => b.onclick = () => { inboxView.filter = b.dataset.f; draw(); });
    // A picture that cannot be loaded gets the same words.
    el.querySelectorAll('[data-id] img').forEach(img => { img.onerror = () => { img.outerHTML = blank(all.find(d => d.id === Number(img.closest('[data-id]').dataset.id))); }; });
    el.querySelectorAll('[data-id]').forEach(c => {
      c.onclick = () => { location.hash = '#/inbox/' + c.dataset.id; };
      c.onkeydown = e => { if (e.key === 'Enter') c.onclick(); };
    });
  };
  await draw();
  def.refresh = draw;
}

async function inboxDraft(el, id) {
  const def = pages.inbox;
  def.refresh = null;
  const whs = await wholesalers(true);
  let d, f, dirty = false, working = false, error = '';
  // With no margin saved or typed, the chosen wholesaler's default is shown. 0 is a margin; blank is none.
  const defaultMargin = wid => { const w = whs.find(x => x.id === wid); return w ? String(w.defaultMargin) : ''; };

  const take = data => {
    d = data;
    f = { wholesalerId: d.wholesalerId, name: d.name, code: d.code, notes: d.notes, price: d.price === null ? '' : String(d.price), margin: d.margin === null ? '' : String(d.margin), labels: {} };
    d.photos.forEach(p => { f.labels[p.id] = p.label; });
    f.marginIsDefault = d.margin === null && d.state !== 'ADDED';
    if (f.marginIsDefault) f.margin = defaultMargin(f.wholesalerId);
    dirty = false;
  };
  const load = async () => take(await api('/api/inbox/' + id));
  try { await load(); }
  catch (e) { el.innerHTML = `<div class="card"><h2 class="h3">${esc(e.message)}</h2><a class="btn2" href="#/inbox">Back to the inbox</a></div>`; return; }

  const num = v => (/^\d+$/.test(v) ? Number(v) : null);
  const selling = () => (num(f.price) === null || num(f.margin) === null ? '' : String(num(f.price) + num(f.margin)));
  const body = () => ({ rev: d.rev, wholesalerId: f.wholesalerId, name: f.name, code: f.code, notes: f.notes, price: num(f.price), margin: num(f.margin), labels: f.labels });

  const draw = () => {
    const added = d.state === 'ADDED', ready = d.state === 'READY', off = added ? ' disabled' : '';
    setTop({
      crumb: `<a href="#/inbox" style="text-decoration:none">Saree Inbox</a> / Draft`, title: d.name || 'Inbox draft',
      actions: `${inboxPill(d.state)}${added ? (d.sareeId ? `<a class="btn" href="#/sarees/${d.sareeId}">Open the saree</a>` : '') : `<button class="btn2" id="iSave">Save draft</button><button class="btn" id="iAdd"${ready ? '' : ' disabled'}>Add to catalogue</button>`}`,
    });
    el.innerHTML = `<div id="iBanner"></div>
      ${!added && !ready ? '<div class="banner">This draft is still collecting. Mark it Ready on the phone before adding it to the catalogue. You can review it now.</div>' : ''}
      ${added && !d.sareeId ? '<div class="banner">The saree made from this draft was deleted.</div>' : ''}
      ${d.missingCount ? `<div class="banner">${d.missingCount} shared file(s) could not be saved on the phone.</div>` : ''}
      ${d.sameName ? '<div class="banner">Another saree or draft has this name.</div>' : ''}
      ${d.sameCode ? '<div class="banner">Another saree or draft of this wholesaler has this code.</div>' : ''}
      ${error ? `<div class="banner" role="alert" style="background:var(--bad-soft);color:var(--bad)">${esc(error)}</div>` : ''}
      <div class="two"><div class="stack">
        <section class="card"><h2 class="h3">Supplier's messages, as received</h2>${d.messages.map(m => `<div style="display:flex;gap:10px;align-items:flex-start;margin-bottom:10px"><div style="flex:1;white-space:pre-wrap;word-break:break-word;background:var(--cream);border:1px solid var(--line);border-radius:12px;padding:12px;font-size:14px;line-height:1.55">${esc(m.text)}</div>${added ? '' : `<button class="btnq" data-del="${m.id}" aria-label="Remove message">&times;</button>`}</div>`).join('') || '<p class="mut" style="margin:0">No messages.</p>'}</section>
        <section class="card"><h2 class="h3">Photos${added ? '' : ` (${d.photos.length})`}</h2>
          ${added ? `<p class="mut" style="margin:0">${d.sareeId ? 'The photos are on the saree now.' : 'The saree was deleted, and its photos with it.'}</p>` : `<p class="mut" style="margin:0 0 14px;font-size:13px">Give each photo its own color or label. Left empty, the color is read from the photo. Click a photo to see it large.</p>
          <div style="display:flex;gap:16px;flex-wrap:wrap">${d.photos.map((p, i) => `<div style="width:200px"><div style="position:relative;height:260px;border-radius:12px;overflow:hidden;background:var(--line2)"><img src="${photoUrl(p.path, 500)}" alt="Photo ${i + 1}" data-big="${esc(p.path)}" style="width:100%;height:100%;object-fit:cover;cursor:zoom-in"><button class="xbtn" data-del="${p.id}" aria-label="Remove photo ${i + 1}">&times;</button></div>
            <input class="inp" data-label="${p.id}" aria-label="Color or label of photo ${i + 1}" placeholder="Color or label" value="${esc(f.labels[p.id])}" style="margin-top:8px">${p.alsoIn.length ? `<div class="err">Also on <a href="#/inbox/${p.alsoIn[0]}">another draft</a></div>` : ''}</div>`).join('')}</div>`}</section></div>
      <div class="stack">
        ${!added && d.videos.length ? `<section class="card"><h2 class="h3">Videos (${d.videos.length})</h2><div style="display:flex;gap:16px;flex-wrap:wrap">${d.videos.map((v, i) => `<div style="width:200px"><div style="position:relative"><video controls preload="none" src="/video?p=${encodeURIComponent(v.path)}"${v.thumbPath ? ` poster="/video-thumb?p=${encodeURIComponent(v.thumbPath)}"` : ''} style="width:100%;height:260px;border-radius:12px;background:#000"></video><button class="xbtn" data-del="${v.id}" aria-label="Remove ${videoName(i, d.videos.length)}">&times;</button></div>
            <div class="mut" style="font-size:12px;margin-top:4px">${videoName(i, d.videos.length)} &middot; ${fmtDur(v.durationMs)}</div></div>`).join('')}</div></section>` : ''}
        <section class="card"><h2 class="h3">Details</h2>
          <label class="lbl" for="iWh">Wholesaler</label><select class="inp" id="iWh"${off}><option value="0">Choose a wholesaler</option>${whs.map(w => `<option value="${w.id}"${w.id === f.wholesalerId ? ' selected' : ''}>${esc(w.name)}</option>`).join('')}</select>
          <div style="display:grid;grid-template-columns:minmax(0,1fr) 120px;gap:14px;margin-top:14px"><div><label class="lbl" for="iName">Saree name</label><input class="inp" id="iName" value="${esc(f.name)}"${off}></div><div><label class="lbl" for="iCode">Code</label><input class="inp" id="iCode" value="${esc(f.code)}"${off}></div></div>
          <label class="lbl" for="iNotes" style="margin-top:14px">Details for customers</label><textarea class="inp" id="iNotes" rows="7" placeholder="Fabric, work, blouse. Shown to customers, so leave out the supplier's own terms."${off}>${esc(f.notes)}</textarea></section>
        <section class="card"><h2 class="h3">Price</h2><div style="display:grid;grid-template-columns:1fr 1fr 1fr;gap:12px">
          <div><label class="lbl" for="iPrice">Wholesale &#8377;</label><input class="inp" id="iPrice" inputmode="numeric" value="${esc(f.price)}"${off}></div>
          <div><label class="lbl" for="iMargin">Margin &#8377;</label><input class="inp" id="iMargin" inputmode="numeric" value="${esc(f.margin)}"${off}></div>
          <div><label class="lbl" for="iSell">Selling &#8377;</label><input class="inp" id="iSell" inputmode="numeric" value="${selling()}"${off}></div></div></section></div></div>`;
    bind();
  };

  const bind = () => {
    const q = s => el.querySelector(s);
    const on = (s, fn) => { const x = q(s); if (x) x.oninput = e => { fn(e.target.value); dirty = true; }; };
    const digits = v => v.replace(/\D/g, '').slice(0, 7);
    on('#iName', v => { f.name = v; });
    on('#iCode', v => { f.code = v; });
    if (q('#iNotes')) richEditor(q('#iNotes'));
    on('#iNotes', v => { f.notes = v; });
    on('#iPrice', v => { f.price = q('#iPrice').value = digits(v); q('#iSell').value = selling(); });
    on('#iMargin', v => { f.marginIsDefault = false; f.margin = q('#iMargin').value = digits(v); q('#iSell').value = selling(); });
    on('#iSell', v => {
      q('#iSell').value = digits(v);
      const s = num(q('#iSell').value), p = num(f.price);
      f.marginIsDefault = false;
      f.margin = s !== null && p !== null && s >= p ? String(s - p) : '';
      q('#iMargin').value = f.margin;
    });
    const wh = q('#iWh'); if (wh) wh.onchange = e => {
      f.wholesalerId = Number(e.target.value); dirty = true;
      if (f.marginIsDefault) { f.margin = q('#iMargin').value = defaultMargin(f.wholesalerId); q('#iSell').value = selling(); }
    };
    el.querySelectorAll('[data-label]').forEach(i => i.oninput = e => { f.labels[i.dataset.label] = e.target.value; dirty = true; });
    el.querySelectorAll('[data-big]').forEach(i => i.onclick = () => modal(`<img src="${photoUrl(i.dataset.big)}" alt="" style="max-width:100%;max-height:80vh;display:block;margin:auto">`, { width: 900 }));
    el.querySelectorAll('[data-del]').forEach(b => b.onclick = () => remove(Number(b.dataset.del)));
    const sv = document.getElementById('iSave'); if (sv) sv.onclick = async () => { if (await save()) toast('Draft saved'); };
    const add = document.getElementById('iAdd'); if (add) add.onclick = convert;
  };

  const fail = async e => {
    error = e.message;
    if (e.status === 409) { try { await load(); } catch (x) { /* shown below */ } error = 'This draft was changed on the phone or another laptop. The latest is shown; make your change again.'; }
    draw(); el.scrollTop = 0; document.getElementById('content').scrollTop = 0;
  };

  async function save() {
    if (working) return false;
    working = true; error = '';
    try {
      if (f.margin === '' && el.querySelector('#iSell').value !== '') throw new Error('The selling price needs a wholesale price, and cannot be below it.');
      take(await api('/api/inbox/' + id, { method: 'PUT', json: body() })); draw(); return true;
    } catch (e) { await fail(e); return false; }
    finally { working = false; }
  }

  async function remove(itemId) {
    if (!await confirmBox('Remove this?', 'It is deleted from the draft on the phone.', 'Remove', true)) return;
    if (dirty && !await save()) return;
    try { take(await api(`/api/inbox/${id}/items/${itemId}?rev=${d.rev}`, { method: 'DELETE' })); error = ''; draw(); }
    catch (e) { await fail(e); }
  }

  async function convert() {
    // A margin cleared on purpose stays blank and is asked for, instead of being filled in again by a save.
    if (f.wholesalerId && f.margin === '') return fail(new Error('Enter the margin. Use 0 to sell at the wholesale price.'));
    const btn = document.getElementById('iAdd'); btn.disabled = true;
    // A default margin that is only on screen has to be saved before it can be used.
    if ((dirty || (f.marginIsDefault && f.margin !== '')) && !await save()) return;
    try {
      const r = await api(`/api/inbox/${id}/convert`, { method: 'POST', json: { rev: d.rev } });
      dirty = false; toast('Added to the catalogue'); location.hash = '#/sarees/' + r.sareeId;
    } catch (e) { await fail(e); }
  }

  draw();
  leaveGuard = () => !dirty || confirm('Leave without saving? The changes to this draft will be lost.');
  window.onbeforeunload = () => (dirty ? 'Leave without saving?' : undefined);
  def.refresh = async () => {
    if (working) return;
    let latest;
    try { latest = await api('/api/inbox/' + id); }
    catch (e) { if (e.status === 404) { dirty = false; toast('This draft was deleted', true); location.hash = '#/inbox'; } return; }
    if (latest.rev === d.rev) return;
    if (!dirty) { take(latest); draw(); return; }
    el.querySelector('#iBanner').innerHTML = '<div class="banner"><span style="flex:1">This draft was changed on the phone or another laptop. Saving here will be refused.</span><a class="btn2" href="javascript:location.reload()" style="height:36px">Reload</a></div>';
  };
}
