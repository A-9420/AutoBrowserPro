/* 4.14.96 保守版自动清弹层：
   只清理“打开 App / 下载 App / 阅读全文 / 登录遮罩”这类明确遮挡，
   绝不因为一个元素是 fixed 且面积大就删除；表单、视频、支付、登录框一律跳过。 */
(function(){
  try{
    var W = window.innerWidth || 1, H = window.innerHeight || 1, removed = 0;
    var words = ['打开APP','打开App','APP内打开','小程序内打开','前往APP','下载APP','安装APP',
                 '打开客户端','继续访问','阅读全文','人机身份验证'];

    function textOf(e){
      var t = '';
      try { t = (e.innerText || e.textContent || '').replace(/\s+/g, ' ').trim(); } catch (x) {}
      return t;
    }
    function risky(e){
      if (!e || !e.querySelector) return true;
      try {
        if (e.querySelector('input,textarea,select,video,canvas,[contenteditable="true"]')) return true;
      } catch (x) {}
      var t = textOf(e).slice(0, 100);
      return /登录|注册|支付|付款|密码|验证码|播放|全屏/.test(t);
    }
    function inlineOverlay(e){
      try {
        var cs = getComputedStyle(e);
        return cs.position === 'fixed' || cs.position === 'absolute' || cs.position === 'sticky';
      } catch (x) { return false; }
    }
    function hitWord(t){
      for (var i = 0; i < words.length; i++) if (t.indexOf(words[i]) >= 0) return true;
      return false;
    }
    function kill(e){
      if (!e || !e.parentNode || risky(e)) return false;
      try { e.parentNode.removeChild(e); removed++; return true; } catch (x) { return false; }
    }

    /* 1. 按文案找：文案本身很短，且向上 6 层内出现浮层，才整块摘掉 */
    var cands = document.querySelectorAll('div,span,button,a,p,section');
    for (var i = 0; i < cands.length; i++) {
      var c = cands[i];
      if (!c.parentNode || (c.children && c.children.length > 8)) continue;
      var t = textOf(c);
      if (!t || t.length > 30 || !hitWord(t)) continue;
      var p = c, deep = 0;
      while (p && p !== document.body && deep < 6) {
        if (inlineOverlay(p)) { kill(p); break; }
        p = p.parentNode; deep++;
      }
    }

    /* 2. 已知遮罩/引流类名：必须同时满足“浮层 + 面积不超过半屏 + 含 App/下载/阅读全文文案” */
    var sel = '[class*="openapp"],[class*="open-app"],[class*="openApp"],[id*="openapp"],' +
              '[class*="download-guide"],[class*="download_guide"],[class*="read-more-mask"],' +
              '[class*="article-read-more"],[id*="read-more-mask"]';
    var masks = document.querySelectorAll(sel);
    for (var j = 0; j < masks.length; j++) {
      var m = masks[j];
      if (!m.parentNode) continue;
      var mt = textOf(m);
      var mr = m.getBoundingClientRect ? m.getBoundingClientRect() : null;
      if (inlineOverlay(m) && (!mr || (mr.width * mr.height) <= W * H * 0.55) && hitWord(mt)) kill(m);
      else if (/read-more|article-read-more/i.test((m.className || '') + ' ' + (m.id || ''))) {
        m.style.display = 'none'; removed++;
      }
    }

    /* 3. 只在有正文容器时解锁滚动，避免把登录页/视频页的锁定也拆掉 */
    var article = document.querySelector('#content_views,.article_content,article,.markdown_views,.htmledit_views');
    if (article) {
      try {
        if (getComputedStyle(document.documentElement).overflow === 'hidden')
          document.documentElement.style.overflow = 'auto';
        if (document.body && getComputedStyle(document.body).overflow === 'hidden')
          document.body.style.overflow = 'auto';
      } catch (x) {}
      var boxes = document.querySelectorAll('#content_views,.article_content,article,.markdown_views,.htmledit_views');
      for (var b = 0; b < boxes.length; b++) {
        var bx = boxes[b];
        try {
          var bs = getComputedStyle(bx);
          if (bs.display === 'none' && !risky(bx)) bx.style.display = 'block';
          if (parseInt(bs.maxHeight || '0', 10) > 0) bx.style.maxHeight = 'none';
          if (bs.overflow === 'hidden') bx.style.overflow = 'visible';
        } catch (x) {}
      }
    }
    return 'removed=' + removed;
  } catch (e) { return 'err'; }
})();
