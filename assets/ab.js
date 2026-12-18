/* ab.js —— 页面自动化接口（执行脚本时注入）
   AB.wait / click / input / get / all / exists / waitText / sleep / toast / stop / pause
   AB.clickText(文字, 完全匹配, 第几个, 前置文字, 后置文字)
   AB.clickImage(第几个, 前置文字, 后置文字)
   AB.submit(第几个输入框, 内容)
   AB.findText(文字, 完全匹配, 第几个, 前置文字, 后置文字)  —— 返回元素或 null
*/
(function () {
  if (window.AB && window.AB.__version === '4.21.3') return;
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

  /* 原版「点击文字」支持用 ; 或 ； 分隔多个候选词，命中任意一个都算 */
  var splitKeys = function (text) {
    var raw = norm(text);
    var parts = raw.split(/[;；]/);
    var out = [];
    for (var i = 0; i < parts.length; i++) {
      var p = norm(parts[i]);
      if (p) out.push(p);
    }
    return out;
  };

  var searchText = function (text, exact, idx, before, after) {
    var keys = splitKeys(text);
    if (!keys.length) return null;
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
      var ok = false;
      for (var k = 0; k < keys.length; k++) {
        if (exact ? (t === keys[k]) : (t.indexOf(keys[k]) >= 0)) { ok = true; break; }
      }
      if (ok) hits.push(el);
    }
    return pick(hits, idx);
  };

  var pick = function (hits, idx) {
    if (!hits.length) return null;
    var n = parseInt(idx, 10);
    if (!isFinite(n)) n = 1;
    if (n === 0) return hits[Math.floor(Math.random() * hits.length)];  /* 原版：0 = 随机一个 */
    if (n > 0) return hits[Math.min(n - 1, hits.length - 1)];
    return hits[Math.max(0, hits.length + n)];  /* 负数 = 倒数第几个 */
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

  /* 从文本里取数字：marker 之后 / before 之前；idx 0 随机、正数第 n 个、负数倒数 */
  var pickNumbers = function (txt, marker, idx, before) {
    var start = 0, end = txt.length;
    if (before) {
      var bi = txt.indexOf(norm(before));
      if (bi < 0) return null;
      end = bi;
    }
    if (marker) {
      var mi = txt.indexOf(norm(marker));
      if (mi < 0 || mi + norm(marker).length > end) return null;
      start = mi + norm(marker).length;
    }
    var seg = txt.substring(start, end);
    var re = /-?\d+(?:\.\d+)?/g, nums = [], m;
    while ((m = re.exec(seg)) !== null) {
      nums.push(parseFloat(m[0]));
      if (nums.length > 500) break;
    }
    if (!nums.length) return null;
    var n = parseInt(idx, 10);
    if (!isFinite(n)) n = 1;
    if (n === 0) return nums[Math.floor(Math.random() * nums.length)];
    if (n > 0) return nums[Math.min(n - 1, nums.length - 1)];
    return nums[Math.max(0, nums.length + n)];
  };

  /* ---- 「输入为正则」随机串生成器：\d \w \s、[a-z]、{n}、{n,m}、* + ?、分组、| ---- */
  var R_ALNUM = 'abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789';
  var R_DIGIT = '0123456789';
  var R_PRINT = R_ALNUM + ' ._-@#';
  var rInt = function (n) { return Math.floor(Math.random() * n); };
  var rFrom = function (set) { return set.charAt(rInt(set.length || 1)); };
  var splitTop = function (pat, sep) {
    var out = [], buf = '', depth = 0, cls = false, esc = false;
    for (var i = 0; i < pat.length; i++) {
      var c = pat.charAt(i);
      if (esc) { buf += c; esc = false; continue; }
      if (c === '\\') { buf += c; esc = true; continue; }
      if (c === '[') cls = true;
      else if (c === ']') cls = false;
      if (!cls && c === '(') depth++;
      else if (!cls && c === ')') depth = Math.max(0, depth - 1);
      if (!cls && depth === 0 && c === sep) { out.push(buf); buf = ''; continue; }
      buf += c;
    }
    out.push(buf);
    return out;
  };
  var randClass = function (cls) {
    var neg = cls.charAt(0) === '^';
    if (neg) cls = cls.substring(1);
    var pool = '', i = 0;
    while (i < cls.length) {
      var c = cls.charAt(i);
      if (c === '\\' && i + 1 < cls.length) {
        var e = cls.charAt(++i);
        if (e === 'd') pool += R_DIGIT;
        else if (e === 'w') pool += R_ALNUM + '_';
        else if (e === 's') pool += ' ';
        else pool += e;
        i++; continue;
      }
      if (i + 2 < cls.length && cls.charAt(i + 1) === '-' && cls.charAt(i + 2) !== ']') {
        var a = c.charCodeAt(0), b = cls.charCodeAt(i + 2);
        if (b >= a && b - a < 256) {
          for (var k = a; k <= b; k++) pool += String.fromCharCode(k);
        } else { pool += c; }
        i += 3; continue;
      }
      pool += c;
      i++;
    }
    if (!pool) pool = ' ';
    if (!neg) return rFrom(pool);
    for (var t = 0; t < 200; t++) {
      var ch = rFrom(R_PRINT + '~!%&*+=/:;,?');
      var ok = false;
      try { ok = new RegExp('^[' + cls + ']$').test(ch); } catch (x) { ok = false; }
      if (!ok) return ch;
    }
    return 'a';
  };
  var genSeq = function (seq) {
    var out = '';
    for (var i = 0; i < seq.length; i++) {
      var c = seq.charAt(i), atom = '';
      if (c === '(') {
        var depth = 1, j = i + 1, inner = '';
        for (; j < seq.length; j++) {
          var d = seq.charAt(j);
          if (d === '\\') { inner += d + seq.charAt(++j); continue; }
          if (d === '(') depth++;
          else if (d === ')') { depth--; if (depth === 0) break; }
          inner += d;
        }
        if (inner.charAt(0) === '?' && (inner.charAt(1) === ':' || inner.charAt(1) === '=' || inner.charAt(1) === '!')) {
          atom = (inner.charAt(1) === ':') ? genSeq(inner.substring(2)) : '';
        } else {
          atom = genRegexStr(inner);
        }
        i = j;
      } else if (c === '[') {
        var k = i + 1, cls = '';
        for (; k < seq.length; k++) {
          var q = seq.charAt(k);
          if (q === '\\') { cls += q + seq.charAt(++k); continue; }
          if (q === ']') break;
          cls += q;
        }
        atom = randClass(cls || ' ');
        i = k;
      } else if (c === '\\') {
        i++;
        var e = seq.charAt(i);
        if (e === 'd') atom = rFrom(R_DIGIT);
        else if (e === 'D') atom = rFrom(R_ALNUM + ' ._-');
        else if (e === 'w') atom = rFrom(R_ALNUM + '_');
        else if (e === 'W') atom = rFrom(' .-@#');
        else if (e === 's') atom = ' ';
        else if (e === 'S') atom = rFrom(R_ALNUM);
        else if (e === 't') atom = '\t';
        else if (e === 'n') atom = '\n';
        else if (e === 'r') atom = '\r';
        else atom = e;
      } else if (c === '^' || c === '$') {
        atom = '';
      } else if (c === '.') {
        atom = rFrom(R_ALNUM);
      } else if (c === '*' || c === '+' || c === '?' || c === '{' || c === '}') {
        atom = c;
      } else {
        atom = c;
      }
      /* 量词：只作用在前一个原子 */
      var min = 1, max = 1;
      var n = seq.charAt(i + 1);
      if (n === '*') { min = 0; max = 3; i++; }
      else if (n === '+') { min = 1; max = 3; i++; }
      else if (n === '?') { min = 0; max = 1; i++; }
      else if (n === '{') {
        var close = seq.indexOf('}', i + 2);
        if (close > 0) {
          var body = seq.substring(i + 2, close);
          var mm = body.split(',');
          min = parseInt(mm[0], 10); if (!isFinite(min)) min = 1;
          if (mm.length === 1) max = min;
          else {
            max = parseInt(mm[1], 10);
            if (!isFinite(max)) max = min + 3;
          }
          if (max < min) max = min;
          if (max > min + 6) max = min + 6;
          i = close;
        }
      }
      var times = min + rInt(Math.max(1, max - min + 1));
      for (var t2 = 0; t2 < times; t2++) out += atom;
    }
    return out;
  };
  function genRegexStr(pat) {
    pat = String(pat == null ? '' : pat);
    var alts = splitTop(pat, '|');
    var one = alts.length > 1 ? alts[rInt(alts.length)] : alts[0];
    return genSeq(one);
  }
  var genRegex = function (pat) { return genRegexStr(pat); };

  window.AB = {
    __version: '4.21.3',
    find: q,
    all: function (sel) { try { return Array.prototype.slice.call(document.querySelectorAll(sel)); } catch (e) { return []; } },
    count: function (sel) { return this.all(sel).length; },
    exists: function (sel) { return !!q(sel); },
    sleep: sleepGate,

    wait: function (sel, timeout) {
      return waitFor(function () { return q(sel); }, timeout).catch(function (e) { throw new Error('元素未找到 ' + sel + '（' + e.message + '）'); });
    },

    waitText: function (txt, timeout, before, after) {
      var self = this;
      return waitFor(function () {
        return self.hasText(txt, before, after) ? txt : null;
      }, timeout || 15000).catch(function (e) { throw new Error('文字未出现：' + txt); });
    },

    /** 页面文字是否出现：统一空白，支持「在...之后 / 在...之前」范围 */
    hasText: function (txt, before, after) {
      var key = norm(txt);
      if (!key) return false;
      var body = (document.body && (document.body.innerText || document.body.textContent)) || '';
      var text = norm(body);
      var b = norm(before), a = norm(after);
      if (b) {
        var bi = text.indexOf(b);
        if (bi < 0) return false;
        text = text.substring(bi + b.length);
      }
      if (a) {
        var ai = text.indexOf(a);
        if (ai < 0) return false;
        text = text.substring(0, ai);
      }
      return text.indexOf(key) >= 0;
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

    /** 多输入框：values 每项填一个输入框；btnText 非空只点这段文字；都没配就只填不提交。
     *  autoSubmit=true 才允许无按钮文字时走表单提交/回车，默认 false，避免只填账号就误提交。 */
    submitMulti: function (values, btnText, idx, isRegex, compat, keep, nativeIdx, autoSubmit, capIdx) {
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
      }
      var filled = 0, lastTarget = null, maxPos = start;
      for (var i = 0; i < values.length; i++) {
        var at = (nativeIdx && nativeIdx.length > i) ? nativeIdx[i] : (start + i);
        /* 本步联动验证码时，验证码框已经由原生识别写好，这里绝不能再清空/覆盖它 */
        if (capIdx !== undefined && capIdx !== null && parseInt(capIdx, 10) === at) {
          if (at > maxPos) maxPos = at;
          continue;
        }
        var el = inputs[at];
        if (!el) continue;
        var v = values[i];
        var empty = (v === null || (v + '').replace(/\s/g, '') === '');
        if (empty) {
          /* 勾「输入空以当前值提交」= 保留页面旧值；不勾 = 明确清空，不能沿用旧值 */
          if (!keep) nativeSet(el, '');
          lastTarget = el;
          if (at > maxPos) maxPos = at;
          continue;
        }
        if (isRegex) {
          v = this.regexValue(v);
          if (v === null || v === '') throw new Error('正则生成失败：' + values[i]);
        }
        nativeSet(el, v);
        filled++;
        lastTarget = el;
        if (at > maxPos) maxPos = at;
        var j = 0;
        while (!(el.value + '').replace(/\s/g, '') && j < 3) { nativeSet(el, v); j++; }
      }
      window.__AB_INPUT_POS = Math.min(maxPos + 1, inputs.length);
      var last = lastTarget || inputs[Math.min(start, inputs.length - 1)] || inputs[0];
      /* 只填不提交是默认行为：账号、密码、验证码分步填时，绝不能填完账号就自动提交。 */
      var self = this;
      return sleepGate(150).then(function () {
        if (btnText) {
          var target = searchText(btnText, false, 0, '', '');
          if (target) { fire(target); return true; }
          throw new Error('没有找到按钮文字：' + btnText + '（已填好输入框，但不会乱提交）');
        }
        if (!autoSubmit) return true;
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

    /** 「输入为正则」：按正则生成一个随机匹配串（不是去页面里搜） */
    regexValue: function (pat) {
      try { return genRegex(String(pat)); } catch (e) { return null; }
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
      var list;
      if (idx === null || idx === undefined || String(idx).trim() === '') {
        list = targets;                     /* 不填 = 替换所有出现的文字 */
      } else {
        var n = parseInt(idx, 10);
        if (!isFinite(n)) list = targets;
        else if (n === 0) list = [targets[Math.floor(Math.random() * targets.length)]]; /* 0 = 随机一个 */
        else if (n > 0) list = [targets[Math.min(n - 1, targets.length - 1)]];
        else list = [targets[Math.max(0, targets.length + n)]];
      }
      for (var j = 0; j < list.length; j++) {
        list[j].textContent = String(list[j].textContent).split(oldTxt).join(newTxt == null ? '' : newTxt);
      }
      return sleepGate(100).then(function () { return list.length; });
    },

    /** 取「marker 之后」的第 idx 个数字；before 为范围起点「在...之前」；idx 0 随机、负数倒数 */
    readNumber: function (marker, idx, before) {
      var body = (document.body && (document.body.innerText || document.body.textContent)) || '';
      var txt = norm(body);
      return pickNumbers(txt, marker, idx, before);
    },

    /** 数值对比：取数值与 value 比较，成立则点 clickText */
    compareClick: function (marker, judge, value, clickText, idx, before) {
      var n = this.readNumber(marker, idx, before);
      if (n === null) throw new Error('没有找到可对比的数值');
      var ok = judge === 0 ? (n < value) : judge === 1 ? (Math.abs(n - value) < 1e-9) : (n > value);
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

    /** 逻辑脚本-数值对比：取 marker 之后的第 idx 个数字；before 为「在...之前」范围 */
    readNum: function (marker, idx, before) {
      try { var n = this.readNumber(marker, idx, before); return n === null ? '' : n; } catch (e) { return ''; }
    },

    stop: function () { window.__AB_STOP = true; },
    pause: function (v) { window.__AB_PAUSE = (v !== false); }
  };
  /** 验证码：往第 idx 个输入框直接写入（idx 从 1 开始） */
  /** 验证码：自动猜「验证码输入框」是第几个（返回 1 起的序号，猜不到返回 0） */
  var capSelector = 'input[type=text],input[type=tel],input[type=password],input[type=number],input:not([type]),textarea';
  var capGlobal = function () { return window.AB.all(capSelector); };
  var capFiltered = function (behind, before) {
    var all = capGlobal();
    var b = norm(behind), a = norm(before);
    if (!b && !a) return { all: all, list: all };
    var nodes = domOrder();
    var bi = -1, ai = nodes.length;
    for (var i = 0; i < nodes.length; i++) {
      var t = textOf(nodes[i]);
      if (b && bi < 0 && t && t.indexOf(b) >= 0) bi = i;
      if (a && ai === nodes.length && t && t.indexOf(a) >= 0) ai = i;
    }
    if ((b && bi < 0) || (a && ai === nodes.length)) return { all: all, list: [] };
    var list = [];
    for (var k = 0; k < all.length; k++) {
      var el = all[k];
      var pos = -1;
      for (var j = 0; j < nodes.length; j++) if (nodes[j] === el) { pos = j; break; }
      if (pos > bi && pos < ai) list.push(el);
    }
    return { all: all, list: list };
  };
  /* 原版「输入框在...之后/之前」+「输入框多个筛选」：返回全局第几个输入框（1 起） */
  window.__AB_capRange = function (behind, before, nth) {
    try {
      var fr = capFiltered(behind, before);
      var list = fr.list;
      if (!list.length) return 0;
      var n = parseInt(nth, 10);
      if (!isFinite(n) || n === 0) n = 1;
      var el = n > 0 ? list[Math.min(n - 1, list.length - 1)] : list[Math.max(0, list.length + n)];
      return fr.all.indexOf(el) + 1;
    } catch (e) { return 0; }
  };
  window.__AB_capIndex = function (behind, before) {
    try {
      var fr = capFiltered(behind, before);
      var list = fr.list, i, el, meta;
      for (i = 0; i < list.length; i++) {
        el = list[i];
        meta = (el.name || '') + ' ' + (el.id || '') + ' ' + (el.placeholder || '') + ' ' + (el.getAttribute('autocomplete') || '');
        if (/code|captcha|verify|vcode|yzm|checkcode|验证码|校验码/i.test(meta)) return fr.all.indexOf(el) + 1;
      }
      var p = -1;
      for (i = 0; i < list.length; i++) if ((list[i].type || '').toLowerCase() === 'password') { p = i; break; }
      if (p >= 0) {
        for (i = p + 1; i < list.length; i++) {
          if ((list[i].type || '').toLowerCase() !== 'password') return fr.all.indexOf(list[i]) + 1;
        }
      }
      return 0;
    } catch (e) { return 0; }
  };  window.__AB_fill = function (idx, val) {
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
