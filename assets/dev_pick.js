(function(){
  if (window.__AB_DEV_PICK) {
    window.__AB_DEV_PICK = false;
    try { document.removeEventListener('click', window.__AB_DEV_H, true); } catch (e) {}
    return '已退出审查元素';
  }
  var last = null;
  function pathOf(e) {
    var s = [], n = 0;
    while (e && e.nodeType === 1 && n < 6) {
      var t = e.tagName.toLowerCase();
      if (e.id) t += '#' + e.id;
      else if (e.className && typeof e.className === 'string') {
        var c = e.className.trim().split(/\s+/).slice(0, 2).join('.');
        if (c) t += '.' + c;
      }
      s.unshift(t); e = e.parentElement; n++;
    }
    return s.join(' > ');
  }
  window.__AB_DEV_H = function(ev) {
    ev.preventDefault(); ev.stopPropagation();
    var e = ev.target;
    try {
      if (last && last.__abOld !== undefined) last.style.outline = last.__abOld;
      last = e; window.__AB_DEV_EL = e; e.__abOld = e.style.outline; e.style.outline = '2px solid #ff3b30';
      var r = e.getBoundingClientRect();
      var o = {
        tag: e.tagName.toLowerCase(), id: e.id || '',
        cls: (typeof e.className === 'string' ? e.className : ''),
        text: (e.innerText || e.value || '').trim().slice(0, 800),
        html: e.outerHTML.slice(0, 6000),
        path: pathOf(e), href: e.href || '', src: e.src || '',
        rect: Math.round(r.left) + ',' + Math.round(r.top) + '  ' + Math.round(r.width) + '×' + Math.round(r.height)
      };
      Android.devPick(JSON.stringify(o));
    } catch (err) { Android.devPick('{"text":"读取元素失败: ' + err + '"}'); }
    return false;
  };
  document.addEventListener('click', window.__AB_DEV_H, true);
  window.__AB_DEV_PICK = true;
  return '审查元素已开启：点网页里任意元素，再点一次本按钮退出';
})()
