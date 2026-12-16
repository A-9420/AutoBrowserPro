(function(){
  try{
    var W=window.innerWidth,H=window.innerHeight,removed=0,shown=0;
    var all=document.querySelectorAll('div,section,aside,iframe');
    for(var i=0;i<all.length;i++){
      var el=all[i];
      if(!el.parentNode) continue;
      var cs=getComputedStyle(el);
      var fixed=(cs.position==='fixed'||cs.position==='sticky');
      var r=el.getBoundingClientRect();
      var area=(r.width*r.height)/(W*H);
      if(fixed && area>0.18 && r.width>W*0.7){ el.parentNode.removeChild(el); removed++; continue; }
      if(cs.position==='fixed' && (el.id||'').toLowerCase().indexOf('mask')>=0){ el.parentNode.removeChild(el); removed++; }
    }
    var sel='[class*="mask"],[class*="modal"],[class*="dialog"],[class*="guide"],[class*="openapp"],[class*="open-app"],[id*="mask"],[id*="openapp"]';
    var ms=document.querySelectorAll(sel);
    for(var j=0;j<ms.length;j++){
      var m=ms[j];
      if(!m.parentNode) continue;
      var st=getComputedStyle(m);
      if((st.position==='fixed'||st.position==='absolute') && m.getBoundingClientRect().height>H*0.15){
        m.style.display='none'; removed++;
      }
    }
    document.documentElement.style.overflow='auto';
    if(document.body) document.body.style.overflow='auto';
    var hs=document.querySelectorAll('[style*="overflow"]');
    for(var k=0;k<hs.length;k++){
      var st2=getComputedStyle(hs[k]);
      if(st2.overflow==='hidden' && hs[k].getBoundingClientRect().height>H*0.6){ hs[k].style.overflow='visible'; }
    }
    var boxes=document.querySelectorAll('#content_views,.article_content,article,.markdown_views,.htmledit_views');
    for(var b=0;b<boxes.length;b++){
      var bx=boxes[b];
      bx.style.maxHeight='none'; bx.style.height='auto';
      bx.style.overflow='visible'; bx.style.webkitLineClamp='unset';
      if(getComputedStyle(bx).display==='none'){ bx.style.display='block'; shown++; }
    }
    document.querySelectorAll('.hide-article-box,.read-more-mask,.article-read-more').forEach(function(e){ e.remove(); });
    // 以「关注」按钮为锚点，往上找吸顶容器整块摘掉（CSDN/知乎/掘金这类作者条）
    var btns=document.querySelectorAll('button,a,span,div');
    for(var g=0;g<btns.length;g++){
      var b=btns[g];
      if(!b.parentNode) continue;
      var bt=(b.innerText||'').replace(/\s/g,'');
      if(bt!=='关注' && bt!=='+关注' && bt!=='关注作者') continue;
      var anc=b, lvl=0;
      while(anc && anc!==document.body && lvl<9){
        var acs=getComputedStyle(anc);
        if(acs.position==='sticky'||acs.position==='fixed'){
          if(anc.parentNode){ anc.parentNode.removeChild(anc); removed++; }
          break;
        }
        // 兜底：class 名带 fixed/sticky/affix/toolbar 的容器
        var cn=(anc.className||'')+'';
        if(lvl>=3 && /(fixed|sticky|affix|toolbar|float-bar)/i.test(cn)){
          if(anc.parentNode){ anc.parentNode.removeChild(anc); removed++; }
          break;
        }
        anc=anc.parentNode; lvl++;
      }
    }

    // 吸顶作者条 / 关注条：又窄又贴顶、却一直跟着滚的那种
    var tops=document.querySelectorAll('div,section,header,aside');
    for(var a2=0;a2<tops.length;a2++){
      var td=tops[a2];
      if(!td.parentNode) continue;
      var ts=getComputedStyle(td);
      if(ts.position!=='fixed' && ts.position!=='sticky') continue;
      var tr=td.getBoundingClientRect();
      if(tr.bottom<0 || tr.top>H*0.35) continue;
      if(tr.height>H*0.22 || tr.width<W*0.72) continue;
      var tt=(td.innerText||'').slice(0,40);
      if(/关注|作者|专栏|订阅|粉丝|关注作者/.test(tt)){
        if(/关注/.test(tt)){
          td.parentNode.removeChild(td); removed++;
        } else if(ts.position==='sticky'){
          td.style.position='static'; removed++;
        } else {
          td.style.display='none'; removed++;
        }
      }
    }
    // 文案识别：把写着「打开APP/APP内打开/人机身份验证/阅读全文」的浮层整块摘掉
    var words=['打开APP','打开App','APP内打开','小程序内打开','前往CSDN','阅读全文','下载APP','人机身份验证','安装APP','打开客户端','继续访问'];
    var cands=document.querySelectorAll('div,span,button,a,p,section');
    for(var q=0;q<cands.length;q++){
      var c=cands[q];
      if(c.children && c.children.length>8) continue;
      var t=(c.innerText||'').trim();
      if(!t || t.length>30) continue;
      var hit=-1;
      for(var w=0;w<words.length;w++){ if(t.indexOf(words[w])>=0){ hit=w; break; } }
      if(hit<0) continue;
      var a=c, deep=0;
      while(a && deep<6){
        var st3=getComputedStyle(a);
        var pos=st3.position;
        if(pos==='fixed'||pos==='absolute'||pos==='sticky'){
          if(a.parentNode) a.parentNode.removeChild(a);
          removed++;
          break;
        }
        a=a.parentNode; deep++;
      }
    }
    return 'removed='+removed+' shown='+shown;
  }catch(e){ return 'err'; }
})();
