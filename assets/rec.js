/* rec.js —— 录制脚本：把用户在网页上的点击/输入 回传给 App */
(function () {
  if (window.__AB_REC_ON) return;
  window.__AB_REC_ON = true;

  var norm = function (s) { return (s == null ? '' : String(s)).replace(/\s+/g, ' ').trim(); };
  var textOf = function (el) {
    if (!el) return '';
    if (el.tagName === 'IMG') return norm(el.getAttribute('alt') || el.getAttribute('title') || '');
    if (el.tagName === 'INPUT') return norm(el.value || el.getAttribute('placeholder') || '');
    return norm(el.innerText || el.textContent || '');
  };
  var send = function (type, param, idx, exact) {
    try {
      if (window.Android && Android.rec) Android.rec(type, String(param || '').slice(0, 40), String(idx || ''), exact ? '1' : '0');
    } catch (e) { }
  };
  var clickable = function (el) {
    var p = el;
    for (var i = 0; i < 3 && p; i++) {
      if (p.tagName === 'A' || p.tagName === 'BUTTON' || p.tagName === 'LABEL' ||
        (p.tagName === 'INPUT' && /submit|button/i.test(p.type || '')) ||
        (p.getAttribute && (p.getAttribute('role') === 'button' || p.hasAttribute('onclick'))) ||
        (p.tagName === 'IMG' && p.closest && p.closest('a')) ||
        (p.tagName === 'IMG')) return p;
      p = p.parentNode;
    }
    return null;
  };
  var inputIndex = function (el) {
    var list = document.querySelectorAll('input:not([type=hidden]):not([type=submit]):not([type=button]),textarea,select');
    for (var i = 0; i < list.length; i++) if (list[i] === el) return i + 1;
    return 1;
  };

  document.addEventListener('click', function (e) {
    if (e && e.isTrusted === false) return;      // 忽略脚本自己触发的点击
    var el = clickable(e.target);
    if (!el) return;
    if (el.tagName === 'INPUT' || el.tagName === 'TEXTAREA' || el.tagName === 'SELECT') return;
    if (el.tagName === 'IMG') { send('click_image', '', '', false); return; }
    var t = textOf(el);
    if (!t || t.length > 40) t = t.slice(0, 40);
    if (t) send('click_text', t, '', false);
  }, true);

  document.addEventListener('change', function (e) {
    var el = e.target;
    if (!el || !el.tagName) return;
    if (el.tagName !== 'INPUT' && el.tagName !== 'TEXTAREA') return;
    var v = norm(el.value);
    if (!v) return;
    send('submit', v, inputIndex(el), false);
  }, true);
})();
