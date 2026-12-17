(() => {
  'use strict';
  const origin = 'https://jwgl.ygu.edu.cn';
  const endpoint = '/jsxsd/xskb/xskb_list.do';
  const result = {status:'unknown',source:location.href,navigateUrl:'',schoolTerm:'',templateId:'',allWeeks:false,semesters:[],currentWeek:0};
  const candidates = [];
  const visited = new Set();
  let documents = 0, frames = 0, login = false, home = false, limited = false, detectedWeek = 0;
  const parseWeekNum = raw => {
    if (typeof raw !== 'string') return 0;
    const n = Number.parseInt(raw.trim(), 10);
    return Number.isInteger(n) && n >= 1 && n <= 30 ? n : 0;
  };
  const detectWeekFromDoc = doc => {
    for (const id of ['li_showWeek', 'dqzc', 'curWeek', 'zc_show', 'showWeek']) {
      const el = doc.getElementById(id);
      if (!el) continue;
      const m = /第?\s*(\d{1,2})\s*周?/.exec((el.textContent || '').trim());
      const n = m ? parseWeekNum(m[1]) : 0;
      if (n > 0) return n;
    }
    const snippet = (doc.body?.innerText || '').slice(0, 2048);
    const headerMatch = /(?:当前(?:教学)?周[次]?|本周)\s*[：:为是]?\s*第?\s*(\d{1,2})\s*(?:教学)?周|第\s*(\d{1,2})\s*教学周/.exec(snippet);
    if (headerMatch) {
      const n = parseWeekNum(headerMatch[1] || headerMatch[2] || '');
      if (n > 0) return n;
    }
    return 0;
  };
  const safeUrl = value => {
    try {
      const url = new URL(value);
      return url.origin === origin && url.pathname.startsWith('/jsxsd/') &&
        !url.username && !url.password && !/\\|[\x00-\x20\x7f]|%(?:2e|2f|5c|25)/i.test(url.pathname);
    } catch { return false; }
  };
  const visible = element => {
    for(let node=element,depth=0;node;node=node.parentElement){
      if(++depth>128){limited=true;return false;}
      const style=node.ownerDocument.defaultView.getComputedStyle(node);
      if(style.display==='none'||style.visibility==='hidden'||style.opacity==='0')return false;
    }
    return element.getClientRects().length>0;
  };
  const inspect = (doc,depth) => {
    if(depth>4||++documents>16){limited=true;return;}
    if(visited.has(doc))return;
    visited.add(doc);
    let source;
    try{source=doc.defaultView.location.href;if(!safeUrl(source))return;}catch{return;}
    if(doc.readyState==='loading')return;
    if(doc.querySelector('input[type="password"]')||
      /用户没有登录|请重新登录/.test((doc.body?.innerText||'').slice(0,2048)))login=true;
    if(/^\/jsxsd\/framework\/xsMainV(?:_new)?\.htmlx$/.test(new URL(source).pathname))home=true;
    if(detectedWeek===0)detectedWeek=detectWeekFromDoc(doc);
    const forms=doc.querySelectorAll('form');
    if(forms.length>64){limited=true;return;}
    for(const form of forms){
      if(!visible(form))continue;
      const action=form.getAttribute('action');
      if(!action)continue;
      let url;
      try{url=new URL(action,source);}catch{continue;}
      if(!safeUrl(url.href)||url.pathname!==endpoint)continue;
      const value = key => {
        const fields=form.querySelectorAll('[name="'+key+'"]');
        if(fields.length!==1)return '';
        const field=fields[0];
        return typeof field.value==='string'&&field.value.length<=256 ? field.value : '';
      };
      const term=value('xnxq01id');
      const template=value('kbjcmsid');
      if(!/^\d{4}-\d{4}-[1-3]$/.test(term)||!/^[-A-Za-z0-9_]{1,128}$/.test(template))continue;
      const semesters=[];
      const select=form.querySelector('select[name="xnxq01id"]');
      if(select&&select.options.length<=64)for(const option of select.options){
        if(/^\d{4}-\d{4}-[1-3]$/.test(option.value))semesters.push(option.value);
      }
      const week=value('zc');
      const sourceWeek=new URL(source).searchParams.get('zc');
      const allWeeks=week===''&&(sourceWeek===null||sourceWeek==='');
      const formWeek=(sourceWeek===null||sourceWeek==='')?parseWeekNum(week):0;
      const currentWeek=formWeek||detectedWeek;
      if(detectedWeek===0&&formWeek>0)detectedWeek=formWeek;
      url.search='';
      url.hash='';
      url.searchParams.set('viweType','0');
      for(const key of ['showallprint','showkchprint','showkink','showfzmprint'])url.searchParams.set(key,'0');
      url.searchParams.set('baseUrl','/jsxsd');
      const labels=value('xsfMapListJsonStr');
      if(labels&&!/[\x00-\x1f\x7f]/.test(labels))url.searchParams.set('xsfMapListJsonStr',labels);
      url.searchParams.set('xnxq01id',term);
      url.searchParams.set('zc','');
      url.searchParams.set('kbjcmsid',template);
      candidates.push({status:'timetable',source,navigateUrl:url.href,schoolTerm:term,templateId:template,allWeeks,semesters,currentWeek});
    }
    const children=doc.querySelectorAll('iframe,frame');
    for(const frame of children){
      if(++frames>16){limited=true;return;}
      if(!visible(frame))continue;
      try{if(frame.contentDocument)inspect(frame.contentDocument,depth+1);}catch{}
    }
  };
  try{inspect(document,0);}catch{return JSON.stringify(result);}
  if(limited){result.status='limit';return JSON.stringify(result);}
  const unique=new Map();
  for(const candidate of candidates)unique.set(candidate.schoolTerm+'|'+candidate.templateId+'|'+candidate.allWeeks,candidate);
  if(unique.size>1){result.status='multiple';return JSON.stringify(result);}
  if(unique.size===1)return JSON.stringify([...unique.values()][0]);
  result.currentWeek=detectedWeek;
  if(login)result.status='login';else if(home)result.status='home';
  else if(document.readyState==='loading')result.status='loading';
  return JSON.stringify(result);
})()
