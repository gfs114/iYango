(function () {
  'use strict';
  const origin = 'https://jwgl.ygu.edu.cn';
  const allowedUrl = value => {
    if (typeof value !== 'string' || /[\\\x00-\x20\x7f]|%(?:[01][0-9a-f]|7f)/i.test(value)) return false;
    if (value !== origin + '/jsxsd' && !value.startsWith(origin + '/jsxsd/')) return false;
    const path = value.split('?')[0].split('#')[0];
    return !/\/\.{1,2}(?:\/|$)|%(?:2e|2f|5c|25)/i.test(path);
  };
  const safeStr = value => (value === null || value === undefined ? '' : String(value).trim().slice(0, 512));
  const fields = ['kw0410id', 'kw0413id', 'ksccmc', 'kch', 'kskcmc', 'kssj', 'js_mc', 'ksxq', 'xqmc', 'jsxm', 'zwh', 'zkzh', 'bzywmc'];
  const visited = new Set();
  let documents = 0, frames = 0;

  const findExamDoc = (doc, depth) => {
    if (!doc || depth > 4 || ++documents > 16 || visited.has(doc)) return null;
    visited.add(doc);
    let href = '';
    try {
      href = doc.defaultView.location.href;
      if (!allowedUrl(href) || doc.defaultView.location.origin !== origin) return null;
    } catch {
      return null;
    }
    const pathname = new URL(href).pathname;
    if (pathname.indexOf('/jsxsd/xsks/xsksap_query') === 0 || doc.querySelector('#dataTable[data-url*="xsksap_list"]')) {
      return { doc, href };
    }
    const list = doc.querySelectorAll('iframe,frame');
    for (const frame of list) {
      if (++frames > 16) break;
      try {
        const hit = findExamDoc(frame.contentDocument, depth + 1);
        if (hit) return hit;
      } catch {}
    }
    return null;
  };

  const detectFlags = (doc, depth, flags) => {
    if (!doc || depth > 4 || flags.docs++ > 16 || flags.seen.has(doc)) return;
    flags.seen.add(doc);
    let href = '';
    try {
      href = doc.defaultView.location.href;
      if (!allowedUrl(href) || doc.defaultView.location.origin !== origin) return;
    } catch {
      return;
    }
    if (doc.readyState === 'loading') flags.loading = true;
    if (doc.querySelector('input[type="password"]') ||
      /用户没有登录|请重新登录/.test((doc.body && doc.body.innerText ? doc.body.innerText : '').slice(0, 2048))) {
      flags.login = true;
    }
    if (/^\/jsxsd\/framework\/xsMainV(?:_new)?\.htmlx$/.test(new URL(href).pathname)) {
      flags.home = true;
    }
    const list = doc.querySelectorAll('iframe,frame');
    for (const frame of list) {
      if (flags.frames++ > 16) break;
      try {
        if (frame.contentDocument) detectFlags(frame.contentDocument, depth + 1, flags);
      } catch {}
    }
  };

  const extractRowsFromDoc = (doc) => {
    const out = [];
    try {
      const win = doc.defaultView;
      const cache = win && win.layui && win.layui.table && win.layui.table.cache && win.layui.table.cache.dataTable;
      if (Array.isArray(cache) && cache.length > 0) {
        const max = Math.min(cache.length, 300);
        for (let i = 0; i < max; i++) {
          const item = cache[i];
          if (!item || typeof item !== 'object') continue;
          const row = {};
          for (const key of fields) row[key] = safeStr(item[key]);
          if (row.kskcmc || row.kssj) out.push(row);
        }
        return out;
      }
    } catch {}

    const trs = doc.querySelectorAll('.layui-table-body tbody tr, .layui-table-main tbody tr');
    const maxRows = Math.min(trs.length, 300);
    for (let i = 0; i < maxRows; i++) {
      const tr = trs[i];
      const row = {};
      for (const key of fields) row[key] = '';
      const cells = tr.querySelectorAll('td[data-field]');
      for (const td of cells) {
        const key = td.getAttribute('data-field');
        if (fields.includes(key)) {
          row[key] = safeStr(td.innerText || td.textContent || '');
        }
      }
      if (row.kskcmc || row.kssj) out.push(row);
    }
    return out;
  };

  const reply = payload => JSON.stringify(payload);

  try {
    const topHref = document.location.href;
    if (!allowedUrl(topHref)) return reply({ status: 'error', source: '', semester: '', category: '', rows: [] });

    const examHit = findExamDoc(document, 0);
    if (examHit) {
      const doc = examHit.doc;
      if (doc.readyState === 'loading') {
        return reply({ status: 'loading', source: examHit.href, semester: '', category: '', rows: [] });
      }
      const termSelect = doc.querySelector('select[name="xnxqid"]');
      const catSelect = doc.querySelector('select[name="xqlb"]');
      const semester = termSelect ? safeStr(termSelect.value) : '';
      const category = catSelect ? safeStr(catSelect.value) : '';
      const loadingEl = doc.querySelector('.layui-table-init, .loading-mask');
      if (loadingEl) {
        const style = doc.defaultView.getComputedStyle(loadingEl);
        if (style.display !== 'none' && style.visibility !== 'hidden') {
          return reply({ status: 'loading', source: examHit.href, semester, category, rows: [] });
        }
      }
      const rows = extractRowsFromDoc(doc);
      if (rows.length > 0) {
        return reply({ status: 'ready', source: examHit.href, semester, category, rows });
      }
      const emptyMarker = doc.querySelector('.layui-none');
      if (emptyMarker) {
        return reply({ status: 'empty', source: examHit.href, semester, category, rows: [] });
      }
      return reply({ status: 'loading', source: examHit.href, semester, category, rows: [] });
    }

    const flags = { docs: 0, frames: 0, seen: new Set(), login: false, home: false, loading: false };
    detectFlags(document, 0, flags);
    if (flags.login) return reply({ status: 'login', source: topHref, semester: '', category: '', rows: [] });
    if (flags.home) return reply({ status: 'home', source: topHref, semester: '', category: '', rows: [] });
    if (flags.loading) return reply({ status: 'loading', source: topHref, semester: '', category: '', rows: [] });
    return reply({ status: 'unknown', source: topHref, semester: '', category: '', rows: [] });
  } catch {
    return reply({ status: 'error', source: document.location.href || '', semester: '', category: '', rows: [] });
  }
})()
