'use strict';
/* The one editor for WhatsApp formatted text: the style buttons stay put, the words scroll by themselves and
   Preview shows them styled. The phone's own reader and rules do the work (/api/markup). */

/** Shows WhatsApp style text (*bold*, _italic_ ...) the way WhatsApp would. The phone's own reader does the parsing. */
async function markupHtml(text) {
  if (!text) return '';
  const r = await api('/api/markup', { method: 'POST', json: { text, action: 'parse' } });
  const open = {}, close = {};
  r.spans.forEach(s => { (open[s.start] = open[s.start] || []).push(s.kind); (close[s.end] = close[s.end] || []).push(s.kind); });
  const tag = { BOLD: 'b', ITALIC: 'i', STRIKE: 's', MONO: 'code' };
  let out = '';
  for (let i = 0; i <= r.text.length; i++) {
    (close[i] || []).forEach(k => { out += `</${tag[k]}>`; });
    (open[i] || []).forEach(k => { out += `<${tag[k]}>`; });
    if (i < r.text.length) out += esc(r.text[i]);
  }
  return out.replace(/\n/g, '<br>');
}

const STYLE_TOOLS = [
  ['bold', 'Bold', '<b>B</b>'], ['italic', 'Italic', '<i>I</i>'], ['strike', 'Strikethrough', '<s>S</s>'],
  ['mono', 'Monospace', '<span style="font-family:monospace">M</span>'], ['bullet', 'Bulleted list', '&bull;'],
  ['number', 'Numbered list', '1.'], ['quote', 'Quote', '&ldquo;'],
];

/** Scrolls inside the box, only as far as needed, so the line with the end of the selection can be seen. */
function showCaret(ta) {
  const cs = getComputedStyle(ta), copy = document.createElement('div');
  ['fontFamily', 'fontSize', 'fontWeight', 'lineHeight', 'letterSpacing', 'paddingTop', 'paddingRight', 'paddingBottom', 'paddingLeft'].forEach(p => { copy.style[p] = cs[p]; });
  Object.assign(copy.style, { position: 'absolute', visibility: 'hidden', whiteSpace: 'pre-wrap', overflowWrap: 'break-word', boxSizing: 'border-box', width: ta.clientWidth + 'px', left: '-9999px', top: '0' });
  copy.textContent = ta.value.slice(0, ta.selectionEnd);
  const mark = document.createElement('span'); mark.textContent = '\u200b'; copy.appendChild(mark);
  document.body.appendChild(copy);
  const top = mark.offsetTop, line = mark.offsetHeight; copy.remove();
  if (top < ta.scrollTop) ta.scrollTop = top - 4;
  else if (top + line > ta.scrollTop + ta.clientHeight) ta.scrollTop = top + line + 4 - ta.clientHeight;
}

/**
 * Puts the buttons and the preview around [ta]. A button changes the text and then raises `input`, so the page
 * hears of it the same way as of typing. Call `ta.mdRefresh()` after setting the value in code.
 */
function richEditor(ta) {
  const box = document.createElement('div');
  box.className = 'md';
  box.innerHTML = `<div class="mdbar" role="toolbar" aria-label="Formatting">${STYLE_TOOLS.map(([a, name, face]) => `<button type="button" class="tb" data-a="${a}" title="${name}" aria-label="${name}">${face}</button>`).join('')}<span class="grow"></span><button type="button" class="tb mdsee" aria-pressed="false">Preview</button></div><div class="mdview" tabindex="0" role="region" aria-label="Preview" hidden></div>`;
  ta.before(box);
  const view = box.querySelector('.mdview'), see = box.querySelector('.mdsee'), tools = [...box.querySelectorAll('[data-a]')];
  box.insertBefore(ta, view);
  ta.classList.add('mdtext');
  let shown = false, drawn = null, run = 0;
  const lock = () => tools.forEach(b => { b.disabled = shown || ta.disabled; });

  async function draw() {
    if (drawn === ta.value) return;
    const mine = ++run;
    drawn = ta.value;
    try {
      const html = await markupHtml(ta.value);
      if (mine === run) view.innerHTML = html || '<span class="mut">Nothing to show.</span>';
    } catch (e) { drawn = null; toast(e.message, true); }
  }
  ta.mdRefresh = () => { lock(); if (shown) draw(); };

  see.onmousedown = e => e.preventDefault();
  see.onclick = () => {
    shown = !shown;
    if (shown) view.style.height = ta.offsetHeight + 'px';
    ta.hidden = shown; view.hidden = !shown;
    see.textContent = shown ? 'Edit' : 'Preview'; see.setAttribute('aria-pressed', String(shown));
    lock();
    if (shown) draw(); else ta.focus({ preventScroll: true });
  };
  tools.forEach(b => {
    b.onmousedown = e => e.preventDefault(); // the box keeps the cursor and the selection
    b.onclick = async () => {
      const before = ta.value, keep = ta.scrollTop;
      try {
        const r = await api('/api/markup', { method: 'POST', json: { text: before, start: ta.selectionStart, end: ta.selectionEnd, action: b.dataset.a } });
        if (ta.value !== before) return; // typed on while the phone was answering: the words win
        ta.value = r.text; ta.focus({ preventScroll: true }); ta.setSelectionRange(r.selStart, r.selEnd);
        ta.scrollTop = keep; showCaret(ta);
        ta.dispatchEvent(new Event('input', { bubbles: true }));
      } catch (e) { toast(e.message, true); }
    };
  });
  lock();
  return box;
}
