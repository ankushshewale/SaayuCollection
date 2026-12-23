'use strict';
/* Settings: your number, customer message, terms, clean-up, backup and restore. */

const TOOLS = '<button class="tb" data-a="bold" title="Bold"><b>B</b></button><button class="tb" data-a="italic" title="Italic"><i>I</i></button><button class="tb" data-a="strike" title="Strikethrough"><s>S</s></button><button class="tb" data-a="mono" title="Monospace" style="font-family:monospace">M</button><button class="tb" data-a="bullet" title="Bulleted list">&bull;</button><button class="tb" data-a="number" title="Numbered list">1.</button><button class="tb" data-a="quote" title="Quote">&ldquo;</button>';

function bindTools(bar, ta, changed) {
  bar.querySelectorAll('[data-a]').forEach(b => {
    b.onmousedown = e => e.preventDefault();
    b.onclick = async () => {
      try {
        const r = await api('/api/markup', { method: 'POST', json: { text: ta.value, start: ta.selectionStart, end: ta.selectionEnd, action: b.dataset.a } });
        ta.value = r.text; ta.focus(); ta.setSelectionRange(r.selStart, r.selEnd); changed();
      } catch (e) { toast(e.message, true); }
    };
  });
}

const sizeText = n => n >= 1048576 ? (n / 1048576).toFixed(1) + ' MB' : n >= 1024 ? Math.round(n / 1024) + ' KB' : n + ' B';
const timeText = ms => ms ? new Date(ms).toLocaleString('en-IN', { day: 'numeric', month: 'short', year: 'numeric', hour: 'numeric', minute: '2-digit' }) : 'Never';

let settingsBusy = false;

page('settings', {
  title: 'Settings', crumb: '',
  async render(el) {
    setTop({ title: 'Settings' });
    const draw = async () => {
      const s = await api('/api/settings');
      const active = document.activeElement && document.activeElement.id;
      el.innerHTML = `<div class="two" style="grid-template-columns:minmax(0,1fr) minmax(0,1fr)"><div class="stack">
        <section class="card"><h2 class="h3">Your mobile number</h2><p class="mut" style="margin:0 0 10px;font-size:13px">Shown on the order details you send to customers.</p><input class="inp" id="mobile" inputmode="tel" value="${esc(s.ownerMobile)}" style="max-width:280px"><span id="mobNote" class="mut" style="font-size:13px;margin-left:10px"></span></section>
        <section class="card"><h2 class="h3">Message to customers</h2><p class="mut" style="margin:0 0 10px;font-size:13px">Sent when a customer asks the price. Put these in where they should appear.</p>
          <div style="display:flex;gap:6px;margin-bottom:8px;flex-wrap:wrap" id="tTools">${TOOLS}</div>
          <textarea class="inp" id="tmpl" style="height:130px">${esc(s.template)}</textarea>
          <div style="display:flex;gap:6px;flex-wrap:wrap;margin-top:8px">${['name', 'code', 'price', 'colors', 'details'].map(k => `<button class="chip sug" data-ph="${k}">{${k}}</button>`).join('')}</div>
          <div class="mut" style="font-size:12px;margin:14px 0 6px;font-weight:600">Preview with a sample saree</div><div id="tPrev" style="background:#E7F3E4;border-radius:12px;padding:12px 14px;white-space:pre-wrap;font-size:14px;line-height:1.5"></div>
          <div class="err" id="tErr"></div><div style="display:flex;gap:10px;margin-top:14px"><button class="btn" id="tSave" disabled>Save message</button><button class="btn2" id="tReset">Reset to default</button></div></section>
        <section class="card"><h2 class="h3">Terms &amp; conditions</h2><p class="mut" style="margin:0 0 10px;font-size:13px">Sent to the customer after they decide. The same for all wholesalers.</p>
          <div style="display:flex;gap:6px;margin-bottom:8px" id="cTools">${TOOLS}</div>
          <textarea class="inp" id="terms" style="height:200px">${esc(s.terms)}</textarea><div style="display:flex;gap:10px;margin-top:14px"><button class="btn" id="cSave" disabled>Save terms</button></div></section>
      </div><div class="stack">
        <section class="card"><h2 class="h3">Storage on the phone</h2><div class="kv"><span>Photos</span><span>${s.photos}</span></div><div class="kv"><span>Space used (photos and videos)</span><span>${sizeText(s.bytes)}</span></div>
          <label class="check" style="margin:14px 0 4px;cursor:pointer"><input type="checkbox" id="auto" ${s.autoClean ? 'checked' : ''} style="accent-color:var(--plum)"> Clean up automatically when the app starts</label>
          <p class="mut" style="font-size:13px;margin:4px 0 12px;line-height:1.5">Removes the photos of sarees that sold out more than 30 days after they were added. The sarees, prices and accounts stay.</p>
          <button class="btn2" id="clean"${s.cleanableSarees ? '' : ' disabled'}>${s.cleanableSarees ? `Remove photos of ${s.cleanableSarees} sold-out saree${s.cleanableSarees > 1 ? 's' : ''}` : 'Nothing to clean up'}</button></section>
        <section class="card"><h2 class="h3">Backup</h2><div class="kv"><span>Last backup</span><span>${timeText(s.lastBackup)}</span></div>
          <label class="check" style="margin:14px 0 4px;cursor:pointer"><input type="checkbox" id="vids" ${s.includeVideos ? 'checked' : ''} style="accent-color:var(--plum)"> Include videos (the file can get very large)</label>
          <p class="mut" style="font-size:13px;margin:4px 0 12px;line-height:1.5">Downloads one file with all sarees, customers, orders and photos. Keep it somewhere safe, like Drive.</p>
          <button class="btn" id="backup">Download a backup</button><div id="bNote" class="mut" style="font-size:13px;margin-top:8px"></div>
          ${s.backups.length ? `<div style="border-top:1px solid var(--line2);margin-top:16px;padding-top:6px"><div class="mut" style="font-size:12px;font-weight:600;margin:8px 0 2px">Backups made on the phone</div>${s.backups.map(b => `<div class="orow" style="grid-template-columns:minmax(0,1fr) 80px;cursor:default"><div><div style="font-weight:600;font-size:14px">${timeText(b.time)}</div><div class="mut" style="font-size:12px">${esc(b.name)} &middot; ${b.sarees} sarees, ${b.photos} photos, ${b.customers} customers, ${b.orders} orders</div></div><div class="mut" style="text-align:right;font-size:13px">${sizeText(b.size)}</div></div>`).join('')}</div>` : ''}</section>
        <section class="card" style="border-color:#E9C9C9"><h2 class="h3">Restore from a backup</h2><p class="mut" style="font-size:13px;margin:0 0 12px;line-height:1.5">Replaces <b>everything</b> on the phone with the backup: sarees, photos, customers and orders made since will be lost. The phone restarts afterwards and the Laptop view switches off.</p>
          <input type="file" id="file" accept=".zip,application/zip" style="display:none"><button class="btn2" id="restore" style="color:var(--bad);border-color:#E9C9C9">Choose a backup file...</button><div id="rNote" class="mut" style="font-size:13px;margin-top:8px"></div></section>
      </div></div>`;
      wire(s); if (active) { const a = document.getElementById(active); if (a) a.focus(); }
    };

    const wire = s => {
      const $ = id => document.getElementById(id);
      // number: saved when you leave the field
      $('mobile').onchange = async () => { try { await api('/api/settings', { method: 'PUT', json: { ownerMobile: $('mobile').value } }); $('mobNote').textContent = 'Saved'; } catch (e) { toast(e.message, true); } };
      // message template
      let tDirty = false, prevTimer = 0;
      const prev = async () => { try { $('tPrev').textContent = (await api('/api/template-preview', { method: 'POST', json: { template: $('tmpl').value } })).preview; } catch (e) { /* keep the last preview */ } };
      const tChanged = () => { tDirty = true; $('tSave').disabled = false; clearTimeout(prevTimer); prevTimer = setTimeout(prev, 250); };
      $('tmpl').oninput = tChanged; bindTools($('tTools'), $('tmpl'), tChanged); prev();
      el.querySelectorAll('[data-ph]').forEach(b => { b.onmousedown = e => e.preventDefault(); b.onclick = () => { const t = $('tmpl'); const tok = '{' + b.dataset.ph + '}'; t.setRangeText(tok, t.selectionStart, t.selectionEnd, 'end'); t.focus(); tChanged(); }; });
      $('tReset').onclick = () => { $('tmpl').value = 'Hi! {name} ({code}) is available for {price}.\n\n{details}'; tChanged(); };
      $('tSave').onclick = async () => { try { await api('/api/settings/template', { method: 'PUT', json: { text: $('tmpl').value } }); tDirty = false; $('tSave').disabled = true; toast('Message saved'); } catch (e) { toast(e.message, true); } };
      // terms
      let cDirty = false;
      const cChanged = () => { cDirty = true; $('cSave').disabled = false; };
      $('terms').oninput = cChanged; bindTools($('cTools'), $('terms'), cChanged);
      $('cSave').onclick = async () => { try { await api('/api/settings/terms', { method: 'PUT', json: { text: $('terms').value } }); cDirty = false; $('cSave').disabled = true; toast('Terms saved'); } catch (e) { toast(e.message, true); } };
      leaveGuard = () => !(tDirty || cDirty) || confirm('Leave without saving?');
      window.onbeforeunload = () => ((tDirty || cDirty) ? 'Leave without saving?' : undefined);
      pages.settings.refresh = async () => { if (!(tDirty || cDirty || settingsBusy)) { try { await draw(); } catch (e) { /* offline */ } } };
      // options
      $('auto').onchange = async () => { try { await api('/api/settings', { method: 'PUT', json: { autoClean: $('auto').checked } }); toast('Saved'); } catch (e) { toast(e.message, true); } };
      $('vids').onchange = async () => { try { await api('/api/settings', { method: 'PUT', json: { includeVideos: $('vids').checked } }); toast('Saved'); } catch (e) { toast(e.message, true); } };
      $('clean').onclick = async () => {
        if (!await confirmBox('Remove old photos?', `Photos of ${s.cleanableSarees} sold-out saree${s.cleanableSarees > 1 ? 's' : ''} will be deleted from the phone. The sarees, prices and accounts stay. This cannot be undone.`, 'Remove photos', true)) return;
        try { const r = await api('/api/settings/clean', { method: 'POST' }); toast(r.cleaned ? `Removed photos of ${r.cleaned} sold-out saree${r.cleaned > 1 ? 's' : ''}` : 'Nothing to clean'); await draw(); } catch (e) { toast(e.message, true); }
      };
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
          const a = document.createElement('a'); a.href = URL.createObjectURL(new Blob(parts, { type: 'application/zip' })); a.download = info.name; document.body.appendChild(a); a.click(); a.remove();
          setTimeout(() => URL.revokeObjectURL(a.href), 60000);
          api('/api/backup', { method: 'DELETE' }).catch(() => {});
          $('bNote').textContent = `Saved ${info.name} (${sizeText(info.size)}) to your Downloads.`;
          toast('Backup downloaded');
        } catch (e) { $('bNote').textContent = ''; toast(e.message, true); }
        busy = settingsBusy = false; $('backup').disabled = false;
      };
      // restore upload
      $('restore').onclick = () => $('file').click();
      $('file').onchange = async () => {
        const f = $('file').files[0]; $('file').value = '';
        if (!f || busy) return;
        if (!await confirmBox('Replace everything with this backup?', `${f.name} (${sizeText(f.size)}). All sarees, photos, customers and orders on the phone will be replaced, and the phone will restart. This cannot be undone. Download a backup first if you are not sure.`, 'Replace everything', true)) return;
        busy = settingsBusy = true; $('restore').disabled = true;
        try {
          const PART = 8 * 1024 * 1024, total = Math.max(1, Math.ceil(f.size / PART));
          for (let n = 0; n < total; n++) {
            $('rNote').textContent = `Uploading... ${Math.round(n / total * 100)}%`;
            await api('/api/restore/part?n=' + n, { method: 'POST', body: f.slice(n * PART, (n + 1) * PART) });
          }
          $('rNote').textContent = 'Restoring on the phone...';
          await api('/api/restore/finish', { method: 'POST', json: { size: f.size } });
          el.innerHTML = '<div class="card" style="max-width:560px"><h2 class="h3">Backup restored</h2><p class="mut" style="line-height:1.6">The phone is restarting with the restored data. When it is back, open the app, turn the Laptop view on again, and reload this page.</p></div>';
        } catch (e) { $('rNote').textContent = ''; toast(e.message, true); api('/api/restore', { method: 'DELETE' }).catch(() => {}); busy = settingsBusy = false; $('restore').disabled = false; }
      };
    };
    await draw();
  },
  async refresh() {},
});
