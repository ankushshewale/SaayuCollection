'use strict';
/* Settings: your number, customer message, terms, clean-up, backup and restore. */

const sizeText = n => n >= 1048576 ? (n / 1048576).toFixed(1) + ' MB' : n >= 1024 ? Math.round(n / 1024) + ' KB' : n + ' B';
const timeText = ms => ms ? dateTimeText(ms) : 'Never';

let settingsBusy = false;

/**
 * A restore after the upload: the preview, then the safety backup (made on the phone), then the confirmation here.
 * Nothing is replaced until the phone has checked that backup.
 */
function restoreFlow(el, first, done) {
  let status = first, missingOk = false, replaceOk = false, settingsToo = true, timer = 0;
  const day = t => t ? dateText(t) : 'None';
  const stop = () => { clearTimeout(timer); leaveGuard = () => true; };
  const cancel = () => { stop(); api('/api/restore', { method: 'DELETE' }).catch(() => {}); done(); };
  const poll = () => { clearTimeout(timer); timer = setTimeout(async () => {
    if (!el.querySelector('#rFlow')) return cancel();
    try { status = await api('/api/restore/status'); draw(); } catch (e) { poll(); }
  }, 1500); };
  const draw = () => {
    if (status.state === 'idle' || status.state === 'failed') { stop(); toast(status.message || 'The restore was cancelled on the phone. Nothing was changed.', true); return done(); }
    const p = status.preview;
    if (!p) return poll();
    const rows = [['Sarees', 'sarees'], ['Photos', 'photos'], ['Suppliers', 'suppliers'], ['Customers', 'customers'], ['Orders', 'orders'], ['Payments', 'payments']]
      .map(([label, k]) => `<tr><td>${label}</td><td>${p.backup[k]}</td><td>${p.phone[k]}</td></tr>`).join('');
    const kv = (k, v) => `<div class="kv"><span>${k}</span><span>${v}</span></div>`;
    const ready = status.state === 'safety';
    const waiting = status.state === 'preview' && status.awaitingPhone || status.state === 'working';
    el.innerHTML = `<section class="card" id="rFlow" style="max-width:640px"><h2 class="h3">Restore preview</h2>
      ${kv('Made', p.created ? dateTimeText(p.created) : 'Date not available')}${kv('Database check', 'Passed')}${kv('Photos in file', p.photosInFile)}
      ${p.videosInBackup ? '' : kv('Videos (not in file)', `${p.videosMatched} match, kept`)}${p.videosMissing ? kv('Missing videos', p.videosMissing) : ''}${p.missingAfter - p.videosMissing > 0 ? kv('Missing photos', p.missingAfter - p.videosMissing) : ''}${kv('Conflicting files', p.conflicting)}
      <table style="width:100%;margin:10px 0;text-align:left"><tr><th></th><th>In this backup</th><th>On phone now</th></tr>${rows}<tr><td>Newest order</td><td>${day(p.backup.newestOrder)}</td><td>${day(p.phone.newestOrder)}</td></tr></table>
      ${p.loss ? `<div class="banner">${esc(p.loss)}</div>` : ''}
      ${p.missingNow.length ? `<div class="banner">Some files were already missing before this restore.</div><ul>${p.missingNow.map(n => `<li>${esc(n)}</li>`).join('')}</ul>${ready ? '' : `<label class="check"><input type="checkbox" id="rMissing"${missingOk ? ' checked' : ''}> I understand these files cannot be saved</label>`}` : ''}
      ${status.error ? `<div class="banner">Restore stopped. ${esc(status.error)} Nothing on the phone was changed.</div>` : ''}
      <h3 class="h3" style="margin-top:14px">Required safety backup, saved on the phone</h3>
      <p class="mut" style="line-height:1.6">${ready ? `Saved and read back by the phone: ${esc(status.fileName)} (${status.files} files).` : waiting ? 'Continue on your phone: open the app, choose phone storage or an attached drive, and save the file.' : 'The phone writes a copy of everything it has now to its own storage or an attached drive, then reads it back.'}</p>
      ${ready ? `${p.hasSettings ? `<label class="check"><input type="checkbox" id="rSettings"${settingsToo ? ' checked' : ''}> Also restore settings</label>` : ''}<label class="check"><input type="checkbox" id="rReplace"${replaceOk ? ' checked' : ''}> I want to replace everything on the phone</label>` : ''}
      <div style="display:flex;gap:10px;justify-content:flex-end;margin-top:14px;flex-wrap:wrap"><button class="btn2" id="rCancel">Cancel: nothing changes</button>
      ${ready ? `<button class="btn" id="rGo"${replaceOk ? '' : ' disabled'}>Replace everything</button>` : waiting ? '' : `<button class="btn" id="rSafety"${!p.missingNow.length || missingOk ? '' : ' disabled'}>Make safety backup on the phone</button>`}</div></section>`;
    const $ = id => el.querySelector('#' + id);
    $('rCancel').onclick = cancel;
    if ($('rMissing')) $('rMissing').onchange = () => { missingOk = $('rMissing').checked; draw(); };
    if ($('rSettings')) $('rSettings').onchange = () => { settingsToo = $('rSettings').checked; };
    if ($('rReplace')) $('rReplace').onchange = () => { replaceOk = $('rReplace').checked; draw(); };
    if ($('rSafety')) $('rSafety').onclick = async () => { try { status = await api('/api/restore/safety', { method: 'POST', json: { missingConfirmed: missingOk } }); draw(); } catch (e) { toast(e.message, true); } };
    if ($('rGo')) $('rGo').onclick = async () => {
      $('rGo').disabled = true;
      try {
        await api('/api/restore/confirm', { method: 'POST', json: { replace: true, settings: settingsToo } });
        stop();
        el.innerHTML = '<div class="card" style="max-width:560px"><h2 class="h3">Restoring</h2><p class="mut" style="line-height:1.6">The phone is restarting to put the backup in place. It says on its screen whether that worked. Then turn the Laptop view on again and reload this page.</p></div>';
      } catch (e) { toast(e.message, true); status = await api('/api/restore/status'); draw(); }
    };
    poll();
  };
  draw();
}

page('settings', {
  title: 'Settings', crumb: '',
  async render(el) {
    setTop({ title: 'Settings' });
    const draw = async () => {
      const s = await api('/api/settings');
      const active = document.activeElement && document.activeElement.id;
      el.innerHTML = `<div class="two" style="grid-template-columns:minmax(0,1fr) minmax(0,1fr)"><div class="stack">
        <section class="card"><h2 class="h3">Your mobile number</h2><p class="mut" style="margin:0 0 10px;font-size:13px">Shown on the order details you send to customers.</p><input class="inp" id="mobile" inputmode="tel" value="${esc(s.ownerMobile)}" style="max-width:280px"><span id="mobNote" class="mut" style="font-size:13px;margin-left:10px"></span></section>
        <section class="card"><h2 class="h3">Messages</h2><p class="mut" style="margin:0 0 10px;font-size:13px">Price message, terms, order and supplier messages.</p><a class="btn2" href="#/messages" style="text-decoration:none">Message Templates</a></section>
      </div><div class="stack">
        ${LIGHT_ONLY ? '' : `<section class="card"><h2 class="h3">Appearance</h2><p class="mut" style="margin:0 0 10px;font-size:13px">For this browser only. The phone has its own choice.</p>
          <div role="radiogroup" aria-label="Appearance">${THEMES.map(([v, label]) => `<label class="check" style="display:flex;gap:10px;align-items:center;min-height:36px;cursor:pointer"><input type="radio" name="theme" value="${v}" ${themeChoice() === v ? 'checked' : ''} style="accent-color:var(--plum)"> ${label}</label>`).join('')}</div></section>`}
        <section class="card"><h2 class="h3">Storage on the phone</h2><div class="kv"><span>Photos</span><span>${s.photos}</span></div><div class="kv"><span>Space used (photos and videos)</span><span>${sizeText(s.bytes)}</span></div>
          <p class="mut" style="font-size:13px;margin:14px 0 0;line-height:1.5">To remove unused photos, open Settings, Phone storage on the phone.</p></section>
        <section class="card"><h2 class="h3">Backup</h2><div class="kv"><span>Last verified backup on the phone</span><span>${s.lastBackup ? timeText(s.lastBackup) : 'None yet'}</span></div>
          ${s.lastLaptopDownload ? `<div class="kv"><span>Last laptop download</span><span>${timeText(s.lastLaptopDownload)} &middot; Not verified by the phone</span></div>` : ''}
          <label class="check" style="margin:14px 0 4px;cursor:pointer"><input type="checkbox" id="vids" ${s.includeVideos ? 'checked' : ''} style="accent-color:var(--plum)"> Include videos (the file can get very large)</label>
          <p class="mut" style="font-size:13px;margin:4px 0 12px;line-height:1.5">Downloads one file with all sarees, customers, orders and photos. Keep it somewhere safe, like Drive.</p>
          <label style="display:flex;gap:10px;align-items:center;justify-content:space-between;margin:0 0 12px">Remind me <select class="pill" id="remind">${[7, 14, 30, 0].map(d => `<option value="${d}"${d === s.reminderDays ? ' selected' : ''}>${d ? `Every ${d} days` : 'Off'}</option>`).join('')}</select></label>
          <button class="btn" id="backup">Download a backup</button><div id="bNote" class="mut" style="font-size:13px;margin-top:8px"></div>
          ${s.backups.length ? `<div style="border-top:1px solid var(--line2);margin-top:16px;padding-top:6px"><div class="mut" style="font-size:12px;font-weight:600;margin:8px 0 2px">Backups made on the phone</div>${s.backups.map(b => `<div class="orow" style="grid-template-columns:minmax(0,1fr) 80px;cursor:default"><div><div style="font-weight:600;font-size:14px">${timeText(b.time)}</div><div style="font-size:12px;font-weight:600">${esc(b.status)}${b.safety ? ' &middot; Safety copy, not counted as Last backup' : ''} &middot; ${esc(b.videos)}</div><div class="mut" style="font-size:12px">${esc(b.name)} &middot; ${b.sarees} sarees, ${b.photos} photos, ${b.customers} customers, ${b.orders} orders</div></div><div class="mut" style="text-align:right;font-size:13px">${sizeText(b.size)}</div></div>`).join('')}</div>` : ''}</section>
        <section class="card" style="border-color:var(--bad-line)"><h2 class="h3">Restore from a backup</h2><p class="mut" style="font-size:13px;margin:0 0 12px;line-height:1.5">Replaces <b>everything</b> on the phone with the backup: sarees, photos, customers and orders made since will be lost. The phone restarts afterwards and the Laptop view switches off.</p>
          <input type="file" id="file" accept=".zip,application/zip,.saayu" style="display:none"><button class="btn2" id="restore" style="color:var(--bad);border-color:var(--bad-line)">Choose a backup file...</button><div id="rNote" class="mut" style="font-size:13px;margin-top:8px"></div></section>
      </div></div>`;
      wire(s); if (active) { const a = document.getElementById(active); if (a) a.focus(); }
    };

    const wire = s => {
      const $ = id => document.getElementById(id);
      el.querySelectorAll('[name=theme]').forEach(r => { r.onchange = () => setTheme(r.value); });
      // number: saved when you leave the field
      $('mobile').onchange = async () => { try { await api('/api/settings', { method: 'PUT', json: { ownerMobile: $('mobile').value } }); $('mobNote').textContent = 'Saved'; } catch (e) { toast(e.message, true); } };
      leaveGuard = () => true;
      window.onbeforeunload = null;
      pages.settings.refresh = async () => { if (!settingsBusy) { try { await draw(); } catch (e) { /* offline */ } } };
      // options
      $('vids').onchange = async () => { try { await api('/api/settings', { method: 'PUT', json: { includeVideos: $('vids').checked } }); toast('Saved'); } catch (e) { toast(e.message, true); } };
      // backup download
      let busy = false;
      $('backup').onclick = async () => {
        if (busy) return; busy = settingsBusy = true; $('backup').disabled = true; $('bNote').textContent = 'The phone is packing your backup...';
        try {
          const info = await api('/api/backup/prepare', { method: 'POST' });
          const parts = [];
          for (let n = 0; n < info.parts; n++) {
            $('bNote').textContent = `Downloading... ${Math.round(n / info.parts * 100)}%`;
            const r = await fetch('/api/backup/part?n=' + n);
            if (r.status === 401) showLogin();
            if (!r.ok) throw new Error('The download stopped. Try again.');
            parts.push(await r.arrayBuffer());
          }
          const got = parts.reduce((n, p) => n + p.byteLength, 0);
          if (got !== info.size) throw new Error('The download was not complete. Try again.');
          const a = document.createElement('a'); a.href = URL.createObjectURL(new Blob(parts, { type: 'application/zip' })); a.download = info.name; document.body.appendChild(a); a.click(); a.remove();
          setTimeout(() => URL.revokeObjectURL(a.href), 60000);
          // Told only now, so a stopped download leaves the earlier date.
          await api('/api/backup/done', { method: 'POST', json: { size: got } }).catch(() => {});
          api('/api/backup', { method: 'DELETE' }).catch(() => {});
          $('bNote').textContent = `Sent ${info.name} (${sizeText(info.size)}) to your Downloads. The phone cannot check that copy.`;
          toast('Backup downloaded');
          $('backup').textContent = 'Download a backup';
        } catch (e) { $('bNote').textContent = `Download failed. ${e.message}`; $('backup').textContent = 'Retry'; toast(e.message, true); }
        busy = settingsBusy = false; $('backup').disabled = false;
      };
      $('remind').onchange = async () => { try { await api('/api/settings', { method: 'PUT', json: { reminderDays: Number($('remind').value) } }); toast('Saved'); } catch (e) { toast(e.message, true); } };
      // restore upload
      $('restore').onclick = () => $('file').click();
      $('file').onchange = async () => {
        const f = $('file').files[0]; $('file').value = '';
        if (!f || busy) return;
        busy = settingsBusy = true; $('restore').disabled = true;
        try {
          const PART = 8 * 1024 * 1024, total = Math.max(1, Math.ceil(f.size / PART));
          for (let n = 0; n < total; n++) {
            $('rNote').textContent = `Uploading... ${Math.round(n / total * 100)}%`;
            await api('/api/restore/part?n=' + n, { method: 'POST', body: f.slice(n * PART, (n + 1) * PART) });
          }
          $('rNote').textContent = 'The phone is checking the backup. Nothing is replaced yet.';
          const status = await api('/api/restore/inspect', { method: 'POST', json: { size: f.size } });
          $('rNote').textContent = '';
          restoreFlow(el, status, () => { busy = settingsBusy = false; draw(); });
        } catch (e) { $('rNote').textContent = ''; toast(e.message, true); api('/api/restore', { method: 'DELETE' }).catch(() => {}); busy = settingsBusy = false; $('restore').disabled = false; }
      };
    };
    await draw();
  },
  async refresh() {},
});

/** #/messages: every message whose words can be changed. The phone builds the previews, so no message rule lives here. */
page('messages', {
  title: 'Message Templates', crumb: '',
  async render(el) {
    setTop({ crumb: '<a href="#/settings" style="text-decoration:none">Settings</a> / Message Templates', title: 'Message Templates' });
    let all, help, ticks, supplier = false, picked = 'price', dirty = false, timer = 0;
    const load = async () => {
      const [r, s] = await Promise.all([api('/api/messages'), api('/api/settings')]);
      help = r.help; ticks = r.ticks;
      all = [
        { key: 'price', title: 'Customer price message', supplier: false, text: s.template, edited: s.template !== r.price.default, default: r.price.default, fields: r.price.fields, notes: [] },
        { key: 'terms', title: 'Terms and conditions', supplier: false, text: s.terms, edited: !!s.terms.trim(), default: null, fields: [], notes: [] },
        ...r.messages,
      ];
    };
    await load();
    const keepLeaving = () => !dirty || confirm('Leave without saving?');
    leaveGuard = keepLeaving;
    window.onbeforeunload = () => (dirty ? 'Leave without saving?' : undefined);

    const draw = () => {
      const m = all.find(x => x.key === picked), terms = m.key === 'terms';
      el.innerHTML = `<div class="two" style="grid-template-columns:320px minmax(0,1fr)"><div class="stack" style="gap:8px">
        <div style="display:flex;gap:8px"><button class="chip${supplier ? ' off' : ''}" data-side="">Customer</button><button class="chip${supplier ? '' : ' off'}" data-side="1">Supplier</button></div>
        <p class="mut" style="margin:4px 0;font-size:13px;line-height:1.5">The app writes these for you. Change one only if you want your own words. Nothing is sent by itself.</p>
        ${all.filter(x => x.supplier === supplier).map(x => `<button class="card" data-key="${x.key}" style="display:flex;gap:10px;align-items:center;padding:12px 14px;text-align:left;cursor:pointer;font:inherit;color:inherit;${x.key === picked ? 'border-color:var(--plum)' : ''}"><span style="flex:1;font-weight:600">${esc(x.title)}</span><span class="mut" style="font-size:13px">${x.edited ? 'Edited' : 'Default'}</span></button>`).join('')}</div>
        <section class="card"><h2 class="h3">${esc(m.title)}</h2><p class="mut" style="margin:0 0 10px;font-size:13px">${terms ? 'The same for all suppliers. Sent exactly as typed.' : `A line is left out when its detail is missing. ${esc(ticks)}`}</p>
          <textarea class="inp" id="msg" aria-label="${esc(m.title)}" style="min-height:180px">${esc(m.text)}</textarea>
          ${terms ? '' : `<div style="display:flex;gap:6px;flex-wrap:wrap;margin-top:8px">${m.fields.map(f => `<button class="chip sug" data-ph="${f.token}" title="${esc(f.name)}">{${f.token}}</button>`).join('')}</div>
          <details style="margin-top:10px"><summary style="cursor:pointer;font-weight:600;font-size:13px;color:var(--plum)">All details, with names and examples</summary>
            <p class="mut" style="margin:6px 0;font-size:13px">Optional. Click one to add it at the cursor.</p>
            ${m.fields.map(f => `<button type="button" data-ph="${f.token}" style="display:block;width:100%;text-align:left;background:none;border:0;border-bottom:1px solid var(--line2);padding:8px 0;font:inherit;color:inherit;cursor:pointer"><b>${esc(f.name)}</b><div class="mut" style="font-size:13px">{${f.token}} &middot; e.g. ${esc(f.example)}</div>${f.condition ? `<div style="font-size:13px;color:var(--plum)">${esc(f.condition)}</div>` : ''}</button>`).join('')}
            <p class="mut" style="margin:10px 0 0;font-size:13px">${esc(help)}</p></details>
          <div class="mut" style="font-size:12px;margin:14px 0 6px;font-weight:600">Preview with a made-up ${m.key === 'price' ? 'saree' : 'order'}</div><div id="mPrev" style="background:var(--bubble);border-radius:12px;padding:12px 14px;white-space:pre-wrap;overflow-wrap:anywhere;font-size:14px;line-height:1.5"></div>`}
          <div id="mNotes" class="mut" style="font-size:13px;margin-top:8px"></div><div class="err" id="mErr"></div><div style="display:flex;gap:10px;margin-top:14px;flex-wrap:wrap"><button class="btn" id="mSave" disabled>${terms ? 'Save terms' : 'Save message'}</button>${terms ? '' : '<button class="btn2" id="mReset">Reset to default</button>'}</div></section></div>`;
      const ta = document.getElementById('msg'), save = document.getElementById('mSave'), err = document.getElementById('mErr');
      const showNotes = list => { document.getElementById('mNotes').textContent = (list || []).join(' '); };
      showNotes(m.notes);
      let asked = 0;
      const preview = async () => {
        if (terms) return;
        const n = ++asked;
        try {
          const r = m.key === 'price' ? await api('/api/template-preview', { method: 'POST', json: { template: ta.value } })
            : await api('/api/messages/preview', { method: 'POST', json: { key: m.key, text: ta.value } });
          if (n !== asked || !ta.isConnected) return;
          document.getElementById('mPrev').textContent = r.preview; err.textContent = r.problem || ''; showNotes(r.notes); save.disabled = !dirty || !!r.problem;
        } catch (e) { /* keep the last preview */ }
      };
      const changed = () => { ta.mdRefresh(); dirty = ta.value !== m.text; save.disabled = terms ? !dirty : true; clearTimeout(timer); timer = setTimeout(preview, 250); };
      richEditor(ta); ta.oninput = changed; preview();
      el.querySelectorAll('[data-ph]').forEach(b => { b.onmousedown = e => e.preventDefault(); b.onclick = () => { ta.setRangeText('{' + b.dataset.ph + '}', ta.selectionStart, ta.selectionEnd, 'end'); ta.focus(); changed(); }; });
      el.querySelectorAll('[data-side]').forEach(b => b.onclick = () => { if (!keepLeaving()) return; dirty = false; supplier = !!b.dataset.side; picked = all.find(x => x.supplier === supplier).key; draw(); });
      el.querySelectorAll('[data-key]').forEach(b => b.onclick = () => { if (b.dataset.key === picked || !keepLeaving()) return; dirty = false; picked = b.dataset.key; draw(); });
      const reload = async () => { await load(); dirty = false; draw(); };
      const put = (path, json) => api(path, { method: 'PUT', json });
      save.onclick = async () => {
        try {
          if (terms) await put('/api/settings/terms', { text: ta.value });
          else if (m.key === 'price') await put('/api/settings/template', { text: ta.value });
          else await put('/api/messages', { key: m.key, text: ta.value });
          toast(terms ? 'Terms saved' : 'Message saved'); await reload();
        } catch (e) { err.textContent = e.message; }
      };
      const reset = document.getElementById('mReset');
      if (reset) reset.onclick = async () => {
        if (!await confirmBox('Reset to default?', `Your words for \u201c${m.title}\u201d will be replaced by the app\u2019s message.`, 'Reset')) return;
        try {
          if (m.key === 'price') await put('/api/settings/template', { text: m.default });
          else await api('/api/messages/reset', { method: 'POST', json: { key: m.key } });
          await reload();
        } catch (e) { toast(e.message, true); }
      };
    };
    draw();
  },
});
