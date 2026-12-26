'use strict';
/* The optional logo on downloaded pictures. The phone draws it (LogoStamp.kt); this page only chooses, and shows a
   preview with the same sums as LogoLayout in Logo.kt. The wording and rules follow the phone's LogoEditor.kt. */

const LOGO = { min: .12, max: .45, size: .26, small: .24, margin: .03, pad: .05, corner: .08, longest: 11000 };
const LOGO_STORE = 'saayu.logoStyle';

/** Only how the logo looked last time: never whether it was on, or which pictures. */
function logoStyle(kind = 'photo') {
  const read = key => { try { return JSON.parse(localStorage.getItem(key)) || {}; } catch (e) { return {}; } };
  // The look is shared; where it sits is remembered apart for parcel labels, so one does not move the other.
  const s = read(LOGO_STORE), at = read(`${LOGO_STORE}.${kind}`);
  const num = (v, d, lo, hi) => (typeof v === 'number' && isFinite(v) ? Math.min(hi, Math.max(lo, v)) : d);
  return { form: s.form === 'peacock' ? 'peacock' : 'full', bg: ['clear', 'white', 'burgundy'].includes(s.bg) ? s.bg : 'white', below: at.below !== false,
    x: num(at.x, 1, 0, 1), y: num(at.y, 1, 0, 1), size: num(at.size, LOGO.size, LOGO.min, LOGO.max) };
}

/**
 * The logo of one dialog. [kind] is 'photo' or 'parcel'; [items]() gives the pictures as { key, src, thumb };
 * [changed] runs when the choice may have changed. mount(host) puts the "Logo" row there; query(keys) is what
 * a download link of those pictures needs added, or ''.
 */
function logoControl({ kind = 'photo', items, changed }) {
  let c = null, host = null; // c is null until "Add logo"
  const parcel = kind === 'parcel';
  const has = key => !!c && c.on && (!c.selected || c.ticks.has(key));
  const count = () => items().filter(i => has(i.key)).length;
  const summary = () => {
    const n = items().length;
    if (!c || !c.on) return 'Off. Added only to the copies you share.';
    if (n === 1) return count() === 1 ? 'On.' : 'Off for this photo.';
    return `Logo on ${count()} of ${n} photos`;
  };

  function query(keys = items().map(i => i.key)) {
    const on = keys.filter(has);
    if (!on.length) return '';
    const r = v => Math.round(v * 1000) / 1000;
    const place = p => ({ x: r(p.x), y: parcel ? 1 : r(p.y), size: r(p.size) });
    const own = {};
    on.forEach(k => { if (c.own.has(k)) own[k] = place(c.own.get(k)); });
    const text = () => encodeURIComponent(JSON.stringify({ on: true, below: c.below, form: c.form, bg: c.bg, ...place(c), sel: c.selected ? on : null, own }));
    let out = text();
    // The address has a limit: with very many photos placed one by one, the last of those places are left out.
    while (out.length > LOGO.longest && Object.keys(own).length) { delete own[Object.keys(own).pop()]; out = text(); }
    return '&logo=' + out;
  }

  function draw() {
    if (!host || !host.isConnected) return;
    host.innerHTML = `<div class="lg-row"><div style="flex:1;min-width:0"><b>Logo</b><div class="mut">${summary()}</div></div>
      <button type="button" class="linkbtn" data-logo${items().length ? '' : ' disabled'}>${c && c.on ? 'Change' : 'Add logo'}</button></div>`;
    host.querySelector('[data-logo]').onclick = () => {
      if (!c || !c.on) c = { ...logoStyle(kind), on: true, selected: false, ticks: null, own: new Map() };
      edit();
    };
  }

  function edit() {
    const all = items();
    let shown = 0;
    const m = modal(`<div class="lg"><h2 class="h3">Logo</h2><div class="lg-body">
        <div class="lg-left"><div class="lg-box"><div class="lg-stage"><img class="lg-photo" alt="Preview" draggable="false"><div class="lg-mark" title="Logo, drag to move"><img alt="Logo" draggable="false"></div></div></div>
          <label class="lg-size"><span class="mut">Size</span><input type="range" min="${LOGO.min * 100}" max="${LOGO.max * 100}" step="1" aria-label="Logo size"><b></b></label></div>
        <div class="lg-right"></div></div>
      <div class="row-end lg-foot"><button type="button" class="btn2" data-remove>Remove logo</button><button type="button" class="btn" data-done>Done</button></div></div>`,
      { width: 900, onClose: () => {
        window.removeEventListener('hashchange', leave); seen.disconnect();
        if (c.on) {
          try {
            localStorage.setItem(LOGO_STORE, JSON.stringify({ form: c.form, bg: c.bg }));
            localStorage.setItem(`${LOGO_STORE}.${kind}`, JSON.stringify({ x: c.x, y: c.y, size: c.size, below: c.below }));
          } catch (e) { /* private window */ }
        }
        draw(); changed();
      } });
    const q = s => m.el.querySelector(s);
    const box = q('.lg-box'), stage = q('.lg-stage'), photo = q('.lg-photo'), mark = q('.lg-mark'), art = mark.firstElementChild, range = q('.lg-size input');
    const leave = () => m.close();
    window.addEventListener('hashchange', leave);

    const item = () => all[shown];
    const place = () => c.own.get(item().key) || c;
    const form = () => (c.bg === 'burgundy' ? 'peacock' : c.form);
    const move = change => { const p = place(); Object.assign(p, change); layout(); };

    /** The picture with the logo where it will be: the same sums as LogoLayout.rect and LogoStamp.withStrip. */
    let at = null;
    function layout() {
      range.value = Math.round(place().size * 100);
      q('.lg-size b').textContent = Math.round(place().size * 100) + '%';
      const src = c.bg === 'burgundy' ? 'logo_gold.png' : `logo_${form()}.png`;
      if (art.getAttribute('src') !== src) art.src = src;
      const nw = photo.naturalWidth, nh = photo.naturalHeight, on = has(item().key);
      stage.style.visibility = nw ? '' : 'hidden';
      mark.hidden = !on || !art.complete || !art.naturalWidth;
      if (!nw) return;
      const plate = c.bg !== 'clear', inner = plate ? 1 - 2 * LOGO.pad : 1;
      const hpw = art.naturalWidth ? inner * art.naturalHeight / art.naturalWidth + (plate ? 2 * LOGO.pad : 0) : 1;
      const p = place(), strip = parcel && c.below && on;
      const full = strip ? nh + p.size * nw * hpw + 2 * LOGO.margin * nw : nh;
      const scale = Math.min(box.clientWidth / nw, box.clientHeight / full);
      const W = nw * scale, H = nh * scale, margin = LOGO.margin * W;
      stage.style.width = W + 'px'; stage.style.height = full * scale + 'px';
      photo.style.height = H + 'px';
      let w = Math.min(p.size * W, W - 2 * margin), left, top;
      if (strip) {
        w = p.size * W; left = margin + p.x * (W - 2 * margin - w); top = H + margin;
      } else {
        const roomH = Math.max(1, H - 2 * margin);
        if (w * hpw > roomH) w = roomH / hpw;
        left = margin + p.x * (W - 2 * margin - w); top = margin + (parcel ? 1 : p.y) * (H - 2 * margin - w * hpw);
      }
      at = { W, H, margin, w, h: w * hpw, left, top };
      Object.assign(mark.style, { left: left + 'px', top: top + 'px', width: w + 'px', height: w * hpw + 'px',
        borderRadius: plate ? w * LOGO.corner + 'px' : '0', background: c.bg === 'white' ? '#fff' : c.bg === 'burgundy' ? '#79051C' : 'transparent',
        boxShadow: plate ? `0 ${w * .006}px ${w * .02}px rgba(0,0,0,.33)` : 'none' });
      const pad = plate ? w * LOGO.pad : 0;
      Object.assign(art.style, { left: pad + 'px', top: pad + 'px', width: w - 2 * pad + 'px', height: w * hpw - 2 * pad + 'px' });
      mark.classList.toggle('free', !parcel);
    }

    const seg = (name, list, value) => `<div class="seg" role="group">${list.map(([v, l]) => `<button type="button" data-k="${name}" data-v="${v}" aria-pressed="${v === value}">${l}</button>`).join('')}</div>`;
    const sides = () => seg('x', [['0', 'Left'], ['0.5', 'Centre'], ['1', 'Right']], String(place().x));
    function options() {
      const it = item(), many = all.length > 1, own = c.own.has(it.key), p = place();
      const focused = document.activeElement?.closest?.('.lg-right') ? document.activeElement.dataset : null;
      const again = focused && focused.k ? `[data-k="${focused.k}"]${focused.v === undefined ? '' : `[data-v="${focused.v}"]`}` : '';
      let h = '';
      if (form() === 'full' && p.size < LOGO.small) h += '<p class="mut lg-note">The words are hard to read this small. The peacock reads better.</p>';
      if (many) {
        h += `<b>Logo on ${count()} of ${all.length} photos</b>${seg('sel', [['all', 'All photos'], ['some', 'Selected photos']], c.selected ? 'some' : 'all')}
          <div class="lg-thumbs">${all.map((t, i) => {
            const on = has(t.key);
            return `<span class="lg-thumb${i === shown ? ' on' : ''}"><button type="button" data-k="show" data-v="${i}" aria-label="Show photo ${i + 1}"><img loading="lazy" src="${esc(t.thumb)}" alt=""></button>
              ${c.selected ? `<button type="button" class="lg-tick${on ? ' on' : ''}" data-k="tick" data-v="${i}" aria-pressed="${on}" aria-label="${on ? `Logo on photo ${i + 1}, remove` : `Add logo to photo ${i + 1}`}"><i>${on ? '&#10003;' : ''}</i></button>` : ''}
              ${c.own.has(t.key) ? '<i class="lg-dot"></i>' : ''}${on ? '<i class="lg-has">Logo</i>' : ''}</span>`;
          }).join('')}</div>
          ${parcel ? '' : `<label class="check" style="cursor:pointer"><input type="checkbox" data-k="own"${own ? ' checked' : ''} style="accent-color:var(--plum)"> Place and size differently on this photo</label>`}`;
      }
      h += `<b class="lg-h">Logo</b>${seg('form', [['full', 'Full logo'], ['peacock', 'Peacock']], form())}
        <b class="lg-h">Background</b>${seg('bg', [['clear', 'Transparent'], ['white', 'White'], ['burgundy', 'Deep Burgundy']], c.bg)}
        ${c.bg === 'burgundy' ? '<p class="mut lg-note">Deep Burgundy uses the gold peacock. There is no approved full logo for this background.</p>' : ''}`;
      if (parcel) {
        h += `<b class="lg-h">Position</b>${seg('below', [['yes', 'Strip below'], ['no', 'On the photo']], c.below ? 'yes' : 'no')}
          ${c.below ? '' : '<p class="mut lg-note">The logo may cover part of the label.</p>'}${sides()}`;
      } else {
        h += `<b class="lg-h">Position (or drag the logo)</b><div class="lg-pos">${[0, .5, 1].map((y, r) => [0, .5, 1].map((x, k) =>
          `<button type="button" data-k="pos" data-v="${x},${y}" aria-pressed="${p.x === x && p.y === y}" aria-label="${['Top', 'Middle', 'Bottom'][r]} ${['left', 'centre', 'right'][k]}"><i></i></button>`).join('')).join('')}</div>`;
      }
      q('.lg-right').innerHTML = h;
      if (again) q('.lg-right ' + again)?.focus();
    }
    function show() {
      const src = item().src;
      if (photo.getAttribute('src') !== src) photo.src = src;
      options(); layout();
    }

    q('.lg-right').addEventListener('click', e => {
      const b = e.target.closest('button[data-k]');
      if (!b) return;
      const { k, v } = b.dataset;
      if (k === 'sel') { c.selected = v === 'some'; if (c.selected && !c.ticks) c.ticks = new Set(all.map(i => i.key)); }
      if (k === 'show') shown = Number(v);
      if (k === 'tick') { const key = all[Number(v)].key; if (!c.ticks.delete(key)) c.ticks.add(key); }
      if (k === 'form' && c.bg !== 'burgundy') c.form = v;
      if (k === 'bg') c.bg = v;
      if (k === 'below') c.below = v === 'yes';
      if (k === 'x') move({ x: Number(v), y: 1 });
      if (k === 'pos') { const [x, y] = v.split(',').map(Number); move({ x, y }); }
      show();
    });
    q('.lg-right').addEventListener('change', e => {
      if (e.target.dataset.k !== 'own') return;
      const key = item().key;
      if (e.target.checked) { const p = place(); c.own.set(key, { x: p.x, y: p.y, size: p.size }); } else c.own.delete(key);
      show();
    });
    range.oninput = () => { move({ size: Number(range.value) / 100 }); options(); };

    mark.onpointerdown = e => {
      if (parcel || !at) return;
      e.preventDefault();
      mark.setPointerCapture(e.pointerId);
      const from = { x: e.clientX, y: e.clientY, left: at.left, top: at.top };
      const share = (v, room) => Math.min(1, Math.max(0, (v - at.margin) / Math.max(1, room)));
      mark.onpointermove = ev => move({ x: share(from.left + ev.clientX - from.x, at.W - 2 * at.margin - at.w), y: share(from.top + ev.clientY - from.y, at.H - 2 * at.margin - at.h) });
      mark.onpointerup = mark.onpointercancel = () => { mark.onpointermove = mark.onpointerup = mark.onpointercancel = null; options(); };
    };

    photo.onload = art.onload = layout;
    const seen = new ResizeObserver(layout);
    seen.observe(box);
    q('[data-done]').onclick = () => m.close();
    q('[data-remove]').onclick = () => { c.on = false; m.close(); };
    show();
  }

  return { query, draw, mount(el) { host = el; draw(); } };
}
