// Browser chrome colour comes from the design system, not from a literal.
(function () {
  const m = document.querySelector('meta[name=theme-color]');
  if (m) m.content = getComputedStyle(document.documentElement).getPropertyValue('--sky-700').trim();
  if ('serviceWorker' in navigator) navigator.serviceWorker.register('/sw.js').catch(() => {});
})();
// Copy / Share for the Bari Code plate. Buttons carry data-copy="12345678" or data-share="12345678".
(function () {
  function flash(btn, text) {
    const span = btn.querySelector('span');
    const old = span.textContent;
    span.textContent = text;
    setTimeout(() => { span.textContent = old; }, 1800);
  }
  async function copyText(text) {
    if (navigator.clipboard && window.isSecureContext) { await navigator.clipboard.writeText(text); return; }
    const ta = document.createElement('textarea');
    ta.value = text; ta.setAttribute('readonly', ''); ta.style.position = 'fixed'; ta.style.opacity = '0';
    document.body.appendChild(ta); ta.select(); document.execCommand('copy'); ta.remove();
  }
  document.addEventListener('click', async (e) => {
    const copyBtn = e.target.closest('[data-copy]');
    if (copyBtn) {
      try { await copyText(copyBtn.dataset.copy); flash(copyBtn, 'Copied'); } catch (_) { flash(copyBtn, 'Press and hold to copy'); }
      return;
    }
    const shareBtn = e.target.closest('[data-share]');
    if (shareBtn) {
      const code = shareBtn.dataset.share;
      const url = location.origin + '/find?code=' + encodeURIComponent(code);
      const text = 'Find my building on Bari360 with Bari Code ' + code;
      if (navigator.share) {
        try { await navigator.share({title: 'Bari360', text, url}); } catch (_) { /* cancelled */ }
      } else {
        try { await copyText(text + ' ' + url); flash(shareBtn, 'Link copied'); } catch (_) { flash(shareBtn, 'Could not share'); }
      }
    }
  });
})();
