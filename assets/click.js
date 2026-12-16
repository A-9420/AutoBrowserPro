/* 极简链接接管：file:// 首页里的 http 链接在 Chromium 下无法自行跳转，这里捕获并交给主程序加载。
   不挂任何定时器、不监听触摸移动、不写日志，避免卡顿。 */
(function () {
    if (window.__AB_CLICK) return;
    window.__AB_CLICK = 1;
    document.addEventListener('click', function (e) {
        var n = e.target;
        while (n && n !== document) {
            if (n.tagName === 'A') {
                var h = n.getAttribute('href') || n.href || '';
                if (/^http/i.test(h)) {
                    e.preventDefault();
                    e.stopPropagation();
                    var lab = '';
                    try { lab = (n.textContent || '').replace(/\s+/g, ' ').trim().slice(0, 20); } catch (q2) { }
                    try { Android.openUrl(h, lab); }
                    catch (q3) { try { Android.openUrl(h); } catch (q) { } }
                }
                return;
            }
            n = n.parentNode;
        }
    }, true);
})();
