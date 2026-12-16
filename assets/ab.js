/* ab.js —— 页面自动化接口（执行脚本时注入）
   AB.wait / click / input / get / all / exists / waitText / sleep / toast / stop / pause
   AB.clickText(文字, 完全匹配, 第几个, 前置文字, 后置文字)
   AB.clickImage(第几个, 前置文字, 后置文字)
   AB.submit(第几个输入框, 内容)
   AB.findText(文字, 完全匹配, 第几个, 前置文字, 后置文字)  —— 返回元素或 null
*/
(function () {
  if (window.AB && window.AB.__version === '3.1.0') return;
  window.__AB_STOP = false;
  window.__AB_PAUSE = false;

  var norm = function (s) { return (s == null ? '' : String(s)).replace(/\s+/g, ' ').trim(); };
  var textOf = function (el) {
    if (!el) return '';
    if (el.tagName === 'IMG') return norm(el.getAttribute('alt') || el.getAttribute('title') || '');
    if (el.tagName === 'INPUT') return norm(el.value || el.getAttribute('placeholder') || '');
    return norm(el.innerText || el.textContent || '');
  };
  var visible = function (el) {
    if (!el || !el.getBoundingClientRect) return false;
    var r = el.getBoundingClientRect();
    if (r.width <= 0 || r.height <= 0) return false;
    var cs = null;
    try { cs = getComputedStyle(el); } catch (e) { }
    return !(cs && (cs.visibility === 'hidden' || cs.display === 'none'));
  };

  var isButtonish = function (el) {
    if (!el || !el.tagName) return false;
    var t = el.tagName;
    if (t === 'A' || t === 'BUTTON' || t === 'IMG' || t === 'LABEL') return true;
    if (t === 'INPUT') {
      var ty = (el.getAttribute('type') || '').toLowerCase();
      return ty === 'submit' || ty === 'button' || ty === 'image';
    }
    if (el.getAttribute && (el.getAttribute('role') === 'button' || el.hasAttribute('onclick'))) return true;
    try { if (getComputedStyle(el).cursor === 'pointer') return true; } catch (e) { }
    return false;
  };

  /* 在整棵 DOM 里按文档顺序找：可选前置/后置文字限定区间 */
  var domOrder = function () {
    var out = [];
    try {
      var all = document.querySelectorAll('*');
      for (var i = 0; i < all.length && i < 6000; i++) out.push(all[i]);
    } catch (e) { }
    return out;
  };

  var searchText = function (text, exact, idx, before, after) {
    text = norm(text);
    if (!text) return null;
    var inRange = !(before || after);
    var hits = [];
    var nodes = domOrder();
    for (var i = 0; i < nodes.length; i++) {
      var el = nodes[i];
      if (!visible(el)) continue;
      var t = textOf(el);
      if (before && t && t.indexOf(norm(before)) >= 0) { inRange = true; continue; }
      if (after && t && t.indexOf(norm(after)) >= 0) { inRange = false; continue; }
      if (!inRange) continue;
      if (!isButtonish(el)) continue;
      var ok = exact ? (t === text) : (t.indexOf(text) >= 0);
      if (ok) hits.push(el);
    }
    return pick(hits, idx);
  };

  var pick = function (hits, idx) {
    if (!hits.length) return null;
    idx = parseInt(idx, 10);
    if (!isFinite(idx) || idx === 0) return hits[0];
    if (idx > 0) return hits[Math.min(idx - 1, hits.length - 1)];
    return hits[Math.max(0, hits.length + idx)];
  };

  var findImages = function (before, after) {
    var inRange = !(before || after);
    var out = [];
    var nodes = domOrder();
    for (var i = 0; i < nodes.length; i++) {
      var el = nodes[i];
      var t = textOf(el);
      if (before && t && t.indexOf(norm(before)) >= 0) { inRange = true; continue; }
      if (after && t && t.indexOf(norm(after)) >= 0) { inRange = false; continue; }
      if (!inRange) continue;
      if (el.tagName === 'IMG' && visible(el) && (el.closest('a') || el.getAttribute('onclick'))) out.push(el);
    }
    return out;
  };

  var nativeSet = function (el, val) {
    val = String(val == null ? '' : val);
    try {
      el.focus();
      var proto = null;
      if (el.tagName === 'INPUT') proto = HTMLInputElement.prototype;
      else if (el.tagName === 'TEXTAREA') proto = HTMLTextAreaElement.prototype;
      if (proto) {
        var d = Object.getOwnPropertyDescriptor(proto, 'value');
        if (d && d.set) d.set.call(el, val); else el.value = val;
      } else if (el.isContentEditable) {
        el.textContent = val;
      } else {
        el.value = val;
      }
      el.dispatchEvent(new Event('input', { bubbles: true }));
      el.dispatchEvent(new Event('change', { bubbles: true }));
      el.dispatchEvent(new Event('keyup', { bubbles: true }));
      try { el.blur(); } catch (e) { }
    } catch (e) {
      try { el.value = val; } catch (x) { }
    }
  };

  var fire = function (el) {
    try { el.scrollIntoView({ block: 'center', inline: 'center' }); } catch (e) { }
    var r;
    try { r = el.getBoundingClientRect(); } catch (e) { r = { left: 0, top: 0, width: 1, height: 1 }; }
    var x = r.left + r.width / 2, y = r.top + r.height / 2;
    try {
      if (typeof TouchEvent === 'function' && typeof Touch === 'function') {
        var t = new Touch({ identifier: 1, target: el, clientX: x, clientY: y, pageX: x, pageY: y, radiusX: 2, radiusY: 2, force: 1 });
        el.dispatchEvent(new TouchEvent('touchstart', { bubbles: true, cancelable: true, touches: [t], targetTouches: [t], changedTouches: [t] }));
        el.dispatchEvent(new TouchEvent('touchend', { bubbles: true, cancelable: true, touches: [], targetTouches: [], changedTouches: [t] }));
      }
    } catch (e) { }
    try {
      ['mousedown', 'mouseup'].forEach(function (type) {
        el.dispatchEvent(new MouseEvent(type, { bubbles: true, cancelable: true, clientX: x, clientY: y, view: window }));
      });
    } catch (e) { }
    try { el.click(); } catch (e) { }
    return el;
  };

  var sleepGate = function (ms) {
    ms = ms || 0;
    var t0 = Date.now();
    return new Promise(function (res, rej) {
      (function step() {
        if (window.__AB_STOP) return rej(new Error('已停止'));
        if (window.__AB_PAUSE) { setTimeout(step, 200); return; }
        if (Date.now() - t0 >= ms) return res();
        setTimeout(step, Math.min(200, ms - (Date.now() - t0)));
      })();
    });
  };

  var waitFor = function (check, timeout) {
    timeout = timeout || 15000;
    var t0 = Date.now();
    return new Promise(function (res, rej) {
      (function step() {
        if (window.__AB_STOP) return rej(new Error('已停止'));
        if (window.__AB_PAUSE) { setTimeout(step, 200); return; }
        var v = null;
        try { v = check(); } catch (e) { }
        if (v) return res(v);
        if (Date.now() - t0 > timeout) return rej(new Error('等待超时'));
        setTimeout(step, 180);
      })();
    });
  };

  var q = function (sel) {
    if (!sel) return null;
    sel = String(sel).trim();
    try {
      if (sel.length > 1 && sel.charAt(0) === '/' && sel.charAt(1) === '/') {
        var r = document.evaluate(sel, document, null, XPathResult.FIRST_ORDERED_NODE_TYPE, null);
        return r ? r.singleNodeValue : null;
      }
      return document.querySelector(sel);
    } catch (e) { return null; }
  };

  window.AB = {
    __version: '4.14.57',
    find: q,
    all: function (sel) { try { return Array.prototype.slice.call(document.querySelectorAll(sel)); } catch (e) { return []; } },
    count: function (sel) { return this.all(sel).length; },
    exists: function (sel) { return !!q(sel); },
    sleep: sleepGate,

    wait: function (sel, timeout) {
      return waitFor(function () { return q(sel); }, timeout).catch(function (e) { throw new Error('元素未找到 ' + sel + '（' + e.message + '）'); });
    },

    waitText: function (txt, timeout) {
      return waitFor(function () {
        var b = document.body;
        return (b && (b.innerText || '').indexOf(txt) >= 0) ? txt : null;
      }, timeout || 15000).catch(function (e) { throw new Error('文字未出现：' + txt); });
    },

    findText: function (text, exact, idx, before, after) {
      return searchText(text, exact, idx, before, after);
    },

    click: function (sel, timeout) {
      return this.wait(sel, timeout || 10000).then(function (el) { return sleepGate(120).then(function () { return fire(el); }); });
    },

    clickText: function (text, exact, idx, before, after) {
      var el = null;
      if (!norm(text)) {
        // 留空 = 匹配所有：在限定范围内点第一个可点元素
        var nodes = domOrder();
        var inRange = !(before || after);
        var hits = [];
        for (var i = 0; i < nodes.length; i++) {
          var n = nodes[i];
          var t = textOf(n);
          if (before && t && t.indexOf(norm(before)) >= 0) { inRange = true; continue; }
          if (after && t && t.indexOf(norm(after)) >= 0) { inRange = false; continue; }
          if (!inRange) continue;
          if (visible(n) && isButtonish(n)) hits.push(n);
        }
        el = pick(hits, idx);
        if (!el) throw new Error('页面里没有可点击的元素');
        return sleepGate(100).then(function () { fire(el); return true; });
      }
      el = searchText(text, exact, idx, before, after);
      if (!el) throw new Error('没有找到可点击的文字：' + text);
      return sleepGate(100).then(function () { fire(el); return true; });
    },

    clickImage: function (idx, before, after) {
      var el = pick(findImages(before, after), idx);
      if (!el) throw new Error('没有找到可点击的图片');
      return sleepGate(100).then(function () { fire(el); return true; });
    },

    input: function (sel, val, timeout) {
      return this.wait(sel, timeout || 10000).then(function (el) { nativeSet(el, val); return true; });
    },

    submit: function (idx, val) {
      var inputs = this.all('input:not([type=hidden]):not([type=submit]):not([type=button]),textarea,select').filter(visible);
      if (!inputs.length) throw new Error('页面中没有输入框');
      var el = pick(inputs, idx);
      nativeSet(el, val);
      var form = el.form;
      var done = false;
      if (form) {
        var btn = null;
        try { btn = form.querySelector('input[type=submit],button[type=submit],button'); } catch (e) { }
        if (btn && visible(btn)) { fire(btn); done = true; }
        if (!done) {
          try { form.submit(); done = true; } catch (e) { }
        }
      }
      if (!done) {
        try {
          // 没有 form 的页面：找页面上像提交按钮的元素点一下（提交/登录/确定/下一步…）
        var words = ['提交', '登录', '登陆', '确定', '确认', '下一步', '发送', '保存', '搜索', '查询', '查询结果'];
        var btn = searchText(words[0], false, 0, '', '');
        for (var wi = 1; wi < words.length && !btn; wi++) {
          btn = searchText(words[wi], false, 0, '', '');
        }
        if (btn) { fire(btn); return true; }
        var cand = [];
        var nodes = domOrder();
        for (var ni = 0; ni < nodes.length; ni++) {
          var e2 = nodes[ni];
          if (!visible(e2)) continue;
          var tg = (e2.tagName || '').toLowerCase();
          if (tg === 'button' || (e2.getAttribute && (e2.getAttribute('type') || '').toLowerCase() === 'submit')) cand.push(e2);
        }
        if (cand.length) { fire(cand[cand.length - 1]); return true; }
        ['keydown', 'keypress', 'keyup'].forEach(function (t) {
            el.dispatchEvent(new KeyboardEvent(t, { bubbles: true, cancelable: true, key: 'Enter', keyCode: 13, which: 13 }));
          });
        } catch (e) { }
      }
      return sleepGate(150).then(function () { return true; });
    },

    /** 多输入框提交：values 每项填一个输入框；btnText 非空则点这段文字；否则走表单提交/回车 */
    submitMulti: function (values, btnText, idx, isRegex, compat) {
      var inputs = this.all('input:not([type=hidden]):not([type=submit]):not([type=button]),textarea,select').filter(visible);
      if (!inputs.length) throw new Error('页面中没有输入框');
      var start = null;
      idx = parseInt(idx, 10);
      if (isFinite(idx) && idx > 0) start = idx - 1;
      else if (isFinite(idx) && idx < 0) start = Math.max(0, inputs.length + idx);
      if (start === null) {
        // 未指定第几个：按脚本顺序接着往下填（多条「输入框提交」依次填第 1、2、3 个）
        var pos = parseInt(window.__AB_INPUT_POS || 0, 10);
        if (!isFinite(pos) || pos < 0 || pos >= inputs.length) pos = 0;
        start = pos;
        // 若该位置已被本流程填过同值，跳过重复
      }
      var filled = 0;
      for (var i = 0; i < values.length; i++) {
        var el = inputs[start + i];
        if (!el) break;
        var v = values[i];
        if (v === null || (v + '').replace(/\s/g, '') === '') continue;
        if (isRegex) v = this.regexValue(v);
        if (v === null) continue;
        nativeSet(el, v);
        filled++;
        var j = 0;
        while (!(el.value + '').replace(/\s/g, '') && j < 3) { nativeSet(el, v); j++; }
      }
      window.__AB_INPUT_POS = Math.min(start + filled, inputs.length);
      var last = inputs[Math.min(start + values.length - 1, inputs.length - 1)] || inputs[start] || inputs[0];
      // 还有空着的输入框就不点提交，等后面的脚本陆续填完再提交
      var stillEmpty = 0;
      for (var ke = 0; ke < inputs.length; ke++) {
        var ve = inputs[ke].value === undefined ? '' : String(inputs[ke].value);
        if (ve.replace(/\s/g, '') === '') stillEmpty++;
      }
      if (stillEmpty > 0 && !btnText) return true;
      var self = this;
      return sleepGate(150).then(function () {
        if (btnText) {
          var target = searchText(btnText, false, 0, '', '');
          if (target) { fire(target); return true; }
        }
        var form = last.form;
        if (form) {
          // 4.14.90「表单提交优化」：先走原生 requestSubmit，触发完整的 submit 事件与校验，
          // 不行再退回点提交按钮 / form.submit()
          if (compat) {
            try {
              if (typeof form.requestSubmit === 'function') {
                var sub = form.querySelector('input[type=submit],button[type=submit],button');
                if (sub && visible(sub)) form.requestSubmit(sub);
                else form.requestSubmit();
                return true;
              }
            } catch (e) { }
          }
          var sb = null;
          try { sb = form.querySelector('input[type=submit],button[type=submit],button'); } catch (e) { }
          if (sb && visible(sb)) { fire(sb); return true; }
          try { form.submit(); return true; } catch (e) { }
        }
        // 没有 form 的页面：找页面上像提交按钮的元素点一下（提交/登录/确定/下一步…）
        var words = ['提交', '登录', '登陆', '确定', '确认', '下一步', '发送', '保存', '搜索'];
        for (var wi = 0; wi < words.length; wi++) {
          var tb = searchText(words[wi], false, 0, '', '');
          if (tb) { fire(tb); return true; }
        }
        var cand = [], nodes = domOrder();
        for (var ni = 0; ni < nodes.length; ni++) {
          var e2 = nodes[ni];
          if (!visible(e2)) continue;
          var tg = (e2.tagName || '').toLowerCase();
          var ty = e2.getAttribute ? (e2.getAttribute('type') || '').toLowerCase() : '';
          if (tg === 'button' || ty === 'submit') cand.push(e2);
        }
        if (cand.length) { fire(cand[cand.length - 1]); return true; }
        ['keydown', 'keypress', 'keyup'].forEach(function (t) {
          last.dispatchEvent(new KeyboardEvent(t, { bubbles: true, cancelable: true, key: 'Enter', keyCode: 13, which: 13 }));
        });
        return true;
      });
    },

    regexValue: function (pat) {
      try {
        var re = new RegExp(pat);
        var txt = (document.body && (document.body.innerText || document.body.textContent)) || '';
        var m = re.exec(txt);
        if (!m) return null;
        return m.length > 1 && m[1] !== undefined ? m[1] : m[0];
      } catch (e) {
        return pat;
      }
    },

    /** 网页文字替换：把页面上第 idx 个（留空为全部）oldTxt 换成 newTxt */
    replaceText: function (oldTxt, newTxt, idx) {
      oldTxt = norm(oldTxt);
      if (!oldTxt) throw new Error('原文字为空');
      var targets = [];
      var nodes = domOrder();
      for (var i = 0; i < nodes.length; i++) {
        var el = nodes[i];
        if (!visible(el)) continue;
        if (el.children && el.children.length) continue;
        var t = el.textContent || '';
        if (t.indexOf(oldTxt) >= 0) targets.push(el);
      }
      if (!targets.length) throw new Error('页面上没有找到「' + oldTxt + '」');
      var list = targets;
      var n = parseInt(idx, 10);
      if (isFinite(n) && n > 0) list = [targets[Math.min(n - 1, targets.length - 1)]];
      for (var j = 0; j < list.length; j++) {
        list[j].textContent = String(list[j].textContent).split(oldTxt).join(newTxt == null ? '' : newTxt);
      }
      return sleepGate(100).then(function () { return list.length; });
    },

    /** 取「marker 之后」的第一个数字 */
    readNumber: function (marker) {
      var body = (document.body && (document.body.innerText || document.body.textContent)) || '';
      var txt = norm(body);
      if (marker) {
        var i = txt.indexOf(norm(marker));
        if (i < 0) return null;
        txt = txt.substring(i + norm(marker).length);
      }
      var m = /-?\d+(?:\.\d+)?/.exec(txt);
      return m ? parseFloat(m[0]) : null;
    },

    /** 数值对比：取数值与 value 比较，成立则点 clickText */
    compareClick: function (marker, judge, value, clickText) {
      var n = this.readNumber(marker);
      if (n === null) throw new Error('没有找到可对比的数值');
      var ok = judge === 0 ? (n < value) : judge === 1 ? (n === value) : (n > value);
      if (!ok) throw new Error('数值对比不成立（页面 ' + n + '）');
      if (clickText) return this.clickText(clickText, false, 0, '', '');
      return sleepGate(100).then(function () { return true; });
    },

    get: function (sel) {
      var el = q(sel);
      if (!el) return null;
      return textOf(el);
    },

    attr: function (sel, name) { var el = q(sel); return el ? el.getAttribute(name) : null; },
    scroll: function (y) { window.scrollTo(0, typeof y === 'number' ? y : document.body.scrollHeight); },
    bottom: function () { window.scrollTo(0, document.body.scrollHeight); },
    url: function (u) { location.href = u; },
    reload: function () { location.reload(); },

    toast: function (m) {
      var s = String(m);
      try { if (window.Android && Android.toast) { Android.toast(s); return; } } catch (e) { }
      console.log('[AB] ' + s);
    },

    log: function () {
      var parts = Array.prototype.slice.call(arguments).map(function (v) {
        try { return (typeof v === 'string') ? v : JSON.stringify(v); } catch (e) { return String(v); }
      });
      console.log('[AB] ' + parts.join(' '));
    },

    /** 逻辑脚本-数值对比：取页面第一个数字（marker 之后的数字） */
    readNum: function (marker) {
      try { var n = this.readNumber(marker); return n === null ? '' : n; } catch (e) { return ''; }
    },

    stop: function () { window.__AB_STOP = true; },
    pause: function (v) { window.__AB_PAUSE = (v !== false); }
  };
  /** 验证码：往第 idx 个输入框直接写入（idx 从 1 开始） */
  /** 验证码：自动猜「验证码输入框」是第几个（返回 1 起的序号，猜不到返回 0） */
  window.__AB_capIndex = function () {
    try {
      var list = window.AB.all('input[type=text],input[type=tel],input[type=password],input[type=number],input:not([type]),textarea');
      var i, el, meta;
      for (i = 0; i < list.length; i++) {
        el = list[i];
        meta = (el.name || '') + ' ' + (el.id || '') + ' ' + (el.placeholder || '') + ' ' + (el.getAttribute('autocomplete') || '');
        if (/code|captcha|verify|vcode|yzm|checkcode|验证码|校验码/i.test(meta)) return i + 1;
      }
      // 退而求其次：密码框之后第一个文本输入框（绝大多数站点验证码紧跟密码）
      var p = -1;
      for (i = 0; i < list.length; i++) if ((list[i].type || '').toLowerCase() === 'password') { p = i; break; }
      if (p >= 0) {
        for (i = p + 1; i < list.length; i++) {
          if ((list[i].type || '').toLowerCase() !== 'password') return i + 1;
        }
      }
      return 0;
    } catch (e) { return 0; }
  };
  window.__AB_fill = function (idx, val) {
    try {
      var list = window.AB.all('input[type=text],input[type=tel],input[type=password],input[type=number],input:not([type]),textarea');
      var el = list[Math.max(0, (parseInt(idx || 1, 10) - 1))];
      if (!el) return false;
      try { if (el.readOnly) el.removeAttribute('readonly'); } catch (e) { }
      try { if (el.disabled) el.disabled = false; } catch (e) { }
      nativeSet(el, val);
      return true;
    } catch (e) { return false; }
  };
})();
