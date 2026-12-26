'use strict';
/* The message composer. The phone writes the words and runs the privacy checks (/api/compose); this page keeps
   the ticks and whatever is typed. Nothing is sent from here: it is copied, or opened in WhatsApp. */

const PRICE_VARIANTS = [['msg', 'Message'], ['both', 'Message + terms'], ['terms', 'Terms only']];
const DELIVERY_TICKS = ['customerName', 'contact', 'address', 'taluka', 'district', 'state', 'pincode'];
let composer = null; // the open composer, so leaving the page can ask first

const tickKey = (kind, audience) => `saayu.share.${kind}.${audience}`;
function savedTicks(kind, audience) {
  try { return JSON.parse(localStorage.getItem(tickKey(kind, audience))) || {}; } catch (e) { return {}; }
}
/** The same choices as one short string, for a download link. */
const tickQuery = t => Object.entries(t).map(([k, v]) => `${k}=${v ? 1 : 0}`).join(',');

window.addEventListener('beforeunload', e => { if (composer && composer.unsent()) { e.preventDefault(); e.returnValue = ''; } });

/**
 * [ask] names the message: { kind, audience?, ids? | order? }.
 * [extra] is escaped markup for the pictures and downloads beside the message; [more] is escaped markup for more buttons.
 * [primary] is 'wa' (copy and open WhatsApp) or 'copy'.
 * [pick] makes it two steps in the one dialog, so ticks and typed words survive Back:
 *   { panel (escaped markup of step 1), skip, wire(panel, changed), blocker(), nextLabel(), apply(dialog) }
 * apply puts what was picked into [ask] and into the pictures of step 2. With skip there is no step 1.
 */
function openComposer({ ask, title, intro = '', extra = '', more = '', primary = 'wa', variant = '', onUsed, onTicks, wire, pick = null }) {
  const kind = ask.kind, audience = ask.audience || (['wholesalerOrder', 'wholesalerReminder', 'claim', 'cancelWholesaler'].includes(kind) ? 'wholesaler' : kind === 'product' || kind === 'statusMany' ? 'status' : 'customer');
  // The hand edit, the built text it was made against, the last text taken, and the edit set aside for Undo.
  let edit = null, base = null, sent = null, undo = null;
  let data = null, findings = [], pending = 0, run = 0, timer = 0, open = false, showNew = false;
  let builds = 0, askedFor = ''; // two steps only: what the words on step 2 were last asked for, answered or not

  const main = `<h2 class="h3" style="margin-bottom:4px">${esc(title)}</h2><p class="mut cto" style="margin:0 0 12px;font-size:13px;line-height:1.5"></p>
    ${intro ? `<p class="mut" style="margin:-6px 0 12px;font-size:13px;line-height:1.5">${esc(intro)}</p>` : ''}
    ${variant ? `<div class="seg cvar" role="group" aria-label="Which message">${PRICE_VARIANTS.map(([v, l]) => `<button type="button" data-v="${v}">${l}</button>`).join('')}</div>` : ''}
    <div class="cgrid compose${extra ? ' two-up' : ''}">${extra ? `<div class="cextra">${extra}</div>` : ''}<div class="cmain">
      <div class="cstale banner" hidden></div>
      <div class="cfind" aria-live="polite"></div>
      <label class="lbl" for="mtext">Message</label><textarea class="inp" id="mtext"></textarea>
      <div class="cticks"></div></div></div>
    <p class="mut cnote" style="margin:10px 0 0;font-size:12px"></p>
    <div class="row-end" style="margin-top:14px;flex-wrap:wrap"><button class="btnq" data-x>Close</button>${more}<button class="${primary === 'copy' ? 'btn' : 'btn2'}" data-copy>Copy message</button>${primary === 'wa' ? '<a class="btn" data-wa target="_blank" rel="noopener">Open WhatsApp</a>' : ''}</div>`;
  const two = !!pick && !pick.skip;
  const m = modal(!two ? main : `<div class="cstep1">${pick.panel}<div class="cg-foot"><span class="cpick-why mut" role="status"></span><button class="btnq" data-x1 style="margin-left:auto">Cancel</button><button class="btn" data-next></button></div></div>
    <div class="cstep2" hidden><button type="button" class="btnq cback" data-back>&lsaquo; Back</button>${main}</div>`,
    { width: extra ? 860 : 580, canClose: () => { if (!unsent()) return true; askDiscard(() => m.close()); return false; }, onClose: () => { if (composer === self) composer = null; } });
  const q = s => m.el.querySelector(s);
  const area = q('#mtext');
  richEditor(area);
  const unsent = () => edit !== null && edit !== sent;
  const blocked = () => findings.some(f => f.block);
  const self = { unsent, ask: askDiscard, close: () => m.close() };
  composer = self;

  function askDiscard(then) {
    if (document.querySelector('.cdiscard')) return;
    const c = modal(`<div class="cdiscard"><h2 class="h3">Discard your changes?</h2><p class="mut" style="margin:0">The message you typed has not been copied or opened.</p>
      <div class="row-end" style="margin-top:18px"><button class="btn2" data-keep>Keep editing</button><button class="btn" data-drop>Discard</button></div></div>`, { width: 420 });
    c.el.querySelector('[data-keep]').onclick = () => { c.close(); area.focus(); };
    c.el.querySelector('[data-drop]').onclick = () => { edit = null; c.close(); then(); };
  }

  async function build() {
    const mine = ++run, latest = ++builds;
    askedFor = JSON.stringify(ask);
    // With two steps, typing while the words for a new choice are on the way must not throw them away.
    const wanted = () => (pick ? latest === builds : mine === run);
    pending++; paint();
    try {
      const r = await api('/api/compose', { method: 'POST', json: { ...ask, audience, variant, ticks: savedTicks(kind, audience) } });
      if (wanted()) {
        data = r;
        if (edit === null) { area.value = r.text; findings = r.findings; } else scheduleCheck(0);
        drawTicks(); q('.cto').textContent = r.to;
      }
    } catch (e) { if (latest === builds) askedFor = ''; toast(e.message, true); if (!data) { if (two) go(1); else m.close(); } }
    pending--; paint();
  }

  function scheduleCheck(wait = 300) {
    clearTimeout(timer);
    const mine = ++run;
    if (!open) { pending++; open = true; }
    timer = setTimeout(async () => {
      try {
        const r = await api('/api/compose/check', { method: 'POST', json: { ...ask, audience, text: area.value } });
        if (mine === run) findings = r.findings;
      } catch (e) { toast(e.message, true); if (mine === run) findings = [{ line: '', why: 'The message could not be checked. Change it or try again.', block: true }]; }
      if (mine === run) { open = false; pending--; paint(); }
    }, wait);
    paint();
  }

  function type(value) {
    if (value === data.text) { edit = null; base = null; undo = null; } else { base = edit === null ? data.text : base; edit = value; undo = null; }
    scheduleCheck();
  }
  function setText(value) { area.value = value; scheduleCheck(0); }

  function drawTicks() {
    const rows = data.ticks, delivery = rows.filter(t => DELIVERY_TICKS.includes(t.key));
    const box = t => `<label class="check" style="min-height:32px;cursor:pointer"><input type="checkbox" data-t="${t.key}"${t.on ? ' checked' : ''}${t.disabled ? ' disabled' : ''} style="accent-color:var(--plum)"> ${esc(t.label)}${t.disabled ? ` <span class="mut" style="font-size:12px">(${esc(t.disabled)})</span>` : ''}</label>`;
    const wasOpen = q('.cticks details')?.open;
    q('.cticks').innerHTML = rows.length ? `<div class="lbl" style="margin-top:12px">In the message</div><div class="cbox">${rows.filter(t => !delivery.includes(t)).map(box).join('')}</div>
      ${delivery.length ? `<details${wasOpen ? ' open' : ''}><summary style="cursor:pointer;font-size:13px;color:var(--plum);font-weight:600;margin-top:6px">Delivery details: ${delivery.filter(t => t.on).length} of ${delivery.length}</summary><div class="cbox">${delivery.map(box).join('')}</div></details>` : ''}` : '';
    q('.cticks').querySelectorAll('[data-t]').forEach(c => c.onchange = () => {
      const t = savedTicks(kind, audience); t[c.dataset.t] = c.checked;
      try { localStorage.setItem(tickKey(kind, audience), JSON.stringify(t)); } catch (e) { /* private window: the choice holds for this message only */ }
      build(); if (onTicks) onTicks(t, m.el);
    });
  }

  function paint() {
    area.mdRefresh();
    const stale = !!data && edit !== null && base !== data.text;
    const s = q('.cstale');
    s.hidden = !stale && undo === null;
    if (stale) {
      s.innerHTML = `<div style="flex:1">Your selections changed. Your edit is kept.${showNew ? `<pre class="cnew">${esc(data.text)}</pre>` : ''}</div><button class="btnq" data-s="keep">Keep my edit</button><button class="btn2" data-s="use">Use new message</button><button class="btnq" data-s="see">${showNew ? 'Hide new message' : 'See new message'}</button>`;
    } else if (undo !== null) s.innerHTML = '<div style="flex:1">Using the new message.</div><button class="btn2" data-s="undo">Undo</button>';
    s.querySelectorAll('[data-s]').forEach(b => b.onclick = () => {
      const what = b.dataset.s;
      if (what === 'keep') { base = data.text; paint(); }
      if (what === 'see') { showNew = !showNew; paint(); }
      if (what === 'use') { undo = edit; edit = null; base = null; showNew = false; setText(data.text); }
      if (what === 'undo') { edit = undo; base = data.text; undo = null; setText(edit); }
    });
    const f = q('.cfind');
    f.innerHTML = findings.map((x, i) => `<div class="smsg ${x.block ? 'bad' : 'warn'}"><b>${x.block ? 'Blocked: copy and WhatsApp are off.' : 'Check before sending.'}</b> ${esc(x.why)}${x.line ? `<div style="margin-top:4px">&ldquo;${esc(x.line)}&rdquo;</div><button type="button" class="btnq" data-rm="${i}" style="padding-left:0">Remove this line</button>` : ''}</div>`).join('')
      + (blocked() ? '<p class="mut" style="margin:0 0 8px;font-size:12px">If the line comes from the saree&rsquo;s details, terms or your template, fix it there too so it does not come back.</p>' : '');
    f.querySelectorAll('[data-rm]').forEach(b => b.onclick = () => {
      const line = findings[Number(b.dataset.rm)].line.trim();
      const kept = area.value.split('\n').filter(l => l.trim() !== line).join('\n').replace(/\n{3,}/g, '\n\n').trim();
      area.value = kept; findings = []; type(kept);
    });
    const off = !data || pending > 0 || blocked();
    q('[data-copy]').disabled = off || !area.value.trim();
    const wa = q('[data-wa]');
    if (wa) { wa.setAttribute('aria-disabled', String(off)); wa.classList.toggle('off', off); }
    q('.cnote').textContent = blocked() ? 'Blocked: remove the supplier or price information shown above.'
      : primary === 'copy' ? 'You paste it in WhatsApp. You press Send.'
        : data && !data.wa ? 'No WhatsApp number saved. Copy the message instead.' : 'You press Send in WhatsApp.';
    m.el.querySelectorAll('[data-v]').forEach(b => b.setAttribute('aria-pressed', String(b.dataset.v === variant)));
  }

  function paintPick() {
    const why = pick.blocker(), next = q('[data-next]');
    q('.cpick-why').textContent = why;
    next.textContent = pick.nextLabel(); next.disabled = !!why;
  }
  function go(step) {
    m.el.classList.toggle('picking', step === 1);
    q('.cstep1').hidden = step !== 1; q('.cstep2').hidden = step === 1;
    if (step === 1) { paintPick(); q('[data-next]').focus(); return; }
    pick.apply(m.el); q('[data-back]').focus();
    if (askedFor !== JSON.stringify(ask)) build();
  }

  function used(text) { sent = text; if (onUsed) onUsed(); paint(); }

  area.oninput = () => { if (data) type(area.value); };
  q('[data-x]').onclick = () => m.tryClose();
  q('[data-copy]').onclick = async () => {
    const text = area.value;
    if (await copyText(text)) { toast('Message copied'); used(text); } else toast('Could not copy. Select the text and copy it by hand.', true);
  };
  const wa = q('[data-wa]');
  if (wa) wa.onclick = e => {
    if (wa.classList.contains('off')) { e.preventDefault(); return; }
    if (!data.wa) { e.preventDefault(); toast('No WhatsApp number saved. Copy the message instead.', true); return; }
    wa.href = `https://wa.me/${data.wa}?text=${encodeURIComponent(area.value)}`;
    used(area.value);
  };
  m.el.querySelectorAll('[data-v]').forEach(b => b.onclick = () => {
    if (b.dataset.v === variant) return;
    const go = () => { variant = b.dataset.v; edit = null; base = null; undo = null; build(); };
    if (unsent()) askDiscard(go); else go();
  });
  if (onTicks) onTicks(savedTicks(kind, audience), m.el);
  if (wire) wire(m);
  if (two) {
    pick.wire(q('.cstep1'), paintPick);
    q('[data-x1]').onclick = () => m.tryClose();
    q('[data-next]').onclick = () => go(2);
    q('[data-back]').onclick = () => go(1);
    go(1);
  } else {
    if (pick) pick.apply(m.el);
    build();
  }
  return m;
}
