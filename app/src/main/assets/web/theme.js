/* Light, dark or as this computer is set. Kept in this browser only; the phone has its own choice.
   Loaded in <head>, so the page is never drawn light first and then turned dark. */
const THEMES = [['system', 'System default'], ['light', 'Light'], ['dark', 'Dark']];
/* This release is light only: the choice is hidden and nothing turns the page dark; a saved choice is kept. */
const LIGHT_ONLY = true;
const darkQuery = matchMedia('(prefers-color-scheme: dark)');
function themeChoice() {
  try { const c = localStorage.getItem('saayu-appearance'); return THEMES.some(t => t[0] === c) ? c : 'system'; } catch (e) { return 'system'; }
}
function applyTheme(choice = themeChoice()) {
  const dark = !LIGHT_ONLY && (choice === 'dark' || (choice === 'system' && darkQuery.matches));
  document.documentElement.dataset.theme = dark ? 'dark' : 'light';
}
function setTheme(choice) {
  try { localStorage.setItem('saayu-appearance', choice); } catch (e) { /* private window: it holds until the page closes */ }
  applyTheme(choice);
}
applyTheme();
darkQuery.addEventListener('change', () => applyTheme());
window.addEventListener('storage', e => { if (e.key === 'saayu-appearance') applyTheme(); });
