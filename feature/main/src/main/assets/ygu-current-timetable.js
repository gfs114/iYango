(function () {
  'use strict';
  const origin = 'https://jwgl.ygu.edu.cn';
  const maxHtml = 2097152;
  const candidates = [];
  let scanned = 0, tableCount = 0, frameCount = 0, serialized = 0, outputSize = 0;
  let pending = false;
  const limit = {};
  const unsupportedClip = {};
  const unsafeGrid = {};
  const allowedUrl = value => {
    if (typeof value !== 'string' || /[\\\x00-\x20\x7f]|%(?:[01][0-9a-f]|7f)/i.test(value)) return false;
    if (value !== origin + '/jsxsd' && !value.startsWith(origin + '/jsxsd/')) return false;
    const path = value.split('?')[0].split('#')[0];
    return !/\/\.{1,2}(?:\/|$)|%(?:2e|2f|5c|25)/i.test(path);
  };
  const completelyClipped = style => {
    if (style.clipPath === 'none') return false;
    const match = /^inset\(([^()]*)\)$/.exec(style.clipPath);
    if (!match) throw unsupportedClip;
    const tokens = match[1].trim().split(/\s+/);
    if (tokens.length < 1 || tokens.length > 4 || tokens.some(token => !/^(?:0(?:px|%)?|\d+(?:\.\d+)?%)$/.test(token))) throw unsupportedClip;
    const values = tokens.map(token => Number.parseFloat(token));
    const top = values[0], right = values.length > 1 ? values[1] : top;
    const bottom = values.length > 2 ? values[2] : top, left = values.length > 3 ? values[3] : right;
    if (top + bottom >= 100 || left + right >= 100) return true;
    if (values.some(value => value !== 0)) throw unsupportedClip;
    return false;
  };
  const visible = element => {
    let displayContents = false;
    for (let node = element, depth = 0; node && node.nodeType === 1; node = node.parentElement) {
      if (++depth > 128) throw limit;
      if (node.hidden || node.getAttribute('aria-hidden') === 'true' || node.classList.contains('kbcontent1')) return false;
      const style = node.ownerDocument.defaultView.getComputedStyle(node);
      if (style.display === 'none' || Number(style.opacity) === 0) return false;
      if (node === element && (style.visibility === 'hidden' || style.visibility === 'collapse')) return false;
      if (style.contentVisibility === 'hidden' || completelyClipped(style)) return false;
      if (style.clip !== 'auto') throw unsupportedClip;
      if (style.display !== 'contents' && style.display !== 'inline' && node.tagName !== 'HR' && node.tagName !== 'BR') {
        const clips = value => ['hidden','clip','auto','scroll'].includes(value);
        if (clips(style.overflowX) && node.clientWidth === 0 || clips(style.overflowY) && node.clientHeight === 0) return false;
      }
      if (node === element) displayContents = style.display === 'contents';
    }
    if ((element.tagName === 'IFRAME' || element.tagName === 'FRAME') &&
      (element.clientWidth === 0 || element.clientHeight === 0)) return false;
    return displayContents || element.getClientRects().length > 0;
  };
  const candidateVisible = element => {
    if (!visible(element)) {
      if (element.tagName === 'TABLE' && hasVisibleOverride(element)) throw unsafeGrid;
      return false;
    }
    const rect = element.getBoundingClientRect();
    let left = rect.left, right = rect.right, top = rect.top, bottom = rect.bottom;
    for (let node = element.parentElement, depth = 0; node; node = node.parentElement) {
      if (++depth > 128) throw limit;
      const style = node.ownerDocument.defaultView.getComputedStyle(node);
      if (style.display === 'contents' || style.display === 'inline') continue;
      const clipX = style.overflowX === 'hidden' || style.overflowX === 'clip';
      const clipY = style.overflowY === 'hidden' || style.overflowY === 'clip';
      const scrollX = style.overflowX === 'auto' || style.overflowX === 'scroll';
      const scrollY = style.overflowY === 'auto' || style.overflowY === 'scroll';
      if (!clipX && !clipY && !scrollX && !scrollY) continue;
      const box = node.getBoundingClientRect();
      const scaleX = node.offsetWidth > 0 ? box.width / node.offsetWidth : 1;
      const scaleY = node.offsetHeight > 0 ? box.height / node.offsetHeight : 1;
      const clipLeft = box.left + node.clientLeft * scaleX;
      const clipTop = box.top + node.clientTop * scaleY;
      const clipRight = clipLeft + node.clientWidth * scaleX;
      const clipBottom = clipTop + node.clientHeight * scaleY;
      if (clipX) { left = Math.max(left, clipLeft); right = Math.min(right, clipRight); }
      if (clipY) { top = Math.max(top, clipTop); bottom = Math.min(bottom, clipBottom); }
      if (clipX || clipY) {
        if (rect.width === 0 || rect.height === 0) throw unsupportedClip;
        if (left >= right || top >= bottom) return false;
      }
      if (scrollX) { left = clipLeft; right = clipRight; }
      if (scrollY) { top = clipTop; bottom = clipBottom; }
    }
    return true;
  };
  const escapeText = text => text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
  const blocked = new Set(['FORM','INPUT','TEXTAREA','SELECT','OPTION','BUTTON','SCRIPT','STYLE','NOSCRIPT','IFRAME','FRAME','OBJECT','EMBED','TEMPLATE']);
  const gridTags = new Set(['TABLE','THEAD','TBODY','TFOOT','TR','TH','TD','COLGROUP','COL']);
  const tags = new Set(['TABLE','THEAD','TBODY','TFOOT','TR','TH','TD','DIV','SPAN','FONT','P','BR','HR','B','STRONG','EM','I']);
  const labels = new Set(['老师','教师','授课教师','教室','地点','上课地点','周次','课程名称']);
  const hasVisibleOverride = (node, depth = 0) => {
    if (++scanned > 50000 || depth > 64) throw limit;
    for (const child of node.children) {
      if (blocked.has(child.tagName) || child.hidden || child.getAttribute('aria-hidden') === 'true' || child.classList.contains('kbcontent1')) continue;
      if (visible(child) || hasVisibleOverride(child, depth + 1)) return true;
    }
    return false;
  };
  const readable = node => {
    if (blocked.has(node.tagName)) return false;
    if (!gridTags.has(node.tagName) && (node.hidden || node.getAttribute('aria-hidden') === 'true' || node.classList.contains('kbcontent1'))) return false;
    if (visible(node)) return true;
    if (gridTags.has(node.tagName)) throw unsafeGrid;
    const visibility = node.ownerDocument.defaultView.getComputedStyle(node).visibility;
    if ((visibility === 'hidden' || visibility === 'collapse') && hasVisibleOverride(node)) throw unsafeGrid;
    return false;
  };
  const readText = (node, depth) => {
    if (++scanned > 50000 || depth > 64) throw limit;
    if (node.nodeType === 3) {
      if ((node.nodeValue || '').length > maxHtml) throw limit;
      return node.nodeValue || '';
    }
    if (node.nodeType !== 1 || !readable(node)) return '';
    if (node.tagName === 'BR' || node.tagName === 'HR') return '\n';
    let text = '';
    for (const child of node.childNodes) {
      text += readText(child, depth + 1);
      if (text.length > maxHtml) throw limit;
    }
    return text;
  };
  const append = text => {
    outputSize += text.length;
    if (outputSize > maxHtml) throw limit;
    return text;
  };
  const serialize = (node, depth, inCourseList = false) => {
    if (++serialized > 20000 || depth > 64) throw limit;
    if (node.nodeType === 3) return append(escapeText(inCourseList ? (node.nodeValue || '').replace(/\s+/g, ' ') : node.nodeValue || ''));
    if (node.nodeType !== 1 || !readable(node)) return '';
    const courseList = node.tagName === 'LI' && node.classList.contains('courselists-item');
    const tag = courseList ? 'div' : tags.has(node.tagName) ? node.tagName.toLowerCase() : '';
    let attrs = '';
    if (tag === 'td' || tag === 'th') {
      for (const attr of ['rowspan','colspan']) {
        const value = node.getAttribute(attr);
        if (value !== null) {
          if (!/^[1-9][0-9]{0,2}$/.test(value)) throw limit;
          attrs += ' ' + attr + '="' + value + '"';
        }
      }
    }
    if (depth > 0 && (node.classList.contains('kbcontent') || courseList)) attrs += ' class="kbcontent"';
    const title = node.getAttribute('title');
    if (depth > 0 && labels.has(title)) attrs += ' title="' + title + '"';
    let result = tag ? append('<' + tag + attrs + '>') : '';
    for (const child of node.childNodes) result += serialize(child, depth + 1, inCourseList || courseList);
    if (tag && tag !== 'br' && tag !== 'hr') result += append('</' + tag + '>');
    return result;
  };
  const usable = table => {
    let weekdays = false, sections = false, hiddenGrid = false;
    const rows = table.rows;
    if (rows.length > 100) throw limit;
    for (const row of rows) {
      if (row.closest('table') !== table) continue;
      if (!visible(row)) { hiddenGrid = true; continue; }
      const days = new Set();
      for (const cell of row.cells) {
        if (!visible(cell)) { hiddenGrid = true; continue; }
        const text = readText(cell, 0).trim();
        if (text.length > maxHtml) throw limit;
        const day = /^(?:星期|周|礼拜)\s*([一二三四五六日天])/.exec(text);
        if (day) days.add(day[1] === '天' ? '日' : day[1]);
        if (/^第?\s*([0-9一二三四五六七八九十]{1,3})(?:\s*[-~～,，、－]\s*[0-9一二三四五六七八九十]{1,3})?\s*节?$/.test(text)) sections = true;
      }
      if (days.size >= 5) weekdays = true;
    }
    if (hiddenGrid && (weekdays || sections)) throw unsafeGrid;
    return weekdays && sections;
  };
  const inspect = (doc, depth) => {
    if (depth > 4) throw limit;
    const source = doc.location.href;
    if (!allowedUrl(source) || doc.location.origin !== origin) return;
    if (doc.readyState === 'loading') { pending = true; return; }
    const frames = [];
    const walker = doc.createTreeWalker(doc.documentElement, 1);
    let node = walker.currentNode;
    while (node) {
      if (++scanned > 50000) throw limit;
      if (node.tagName === 'TABLE') {
        if (++tableCount > 128) throw limit;
        if (candidateVisible(node) && usable(node)) {
          serialized = 0; outputSize = 0;
          const html = serialize(node, 0);
          if (!candidates.some(item => item.html === html)) candidates.push({source, html});
        }
      } else if (node.tagName === 'IFRAME' || node.tagName === 'FRAME') {
        if (++frameCount > 16) throw limit;
        if (candidateVisible(node)) frames.push(node);
      }
      node = walker.nextNode();
    }
    for (const frame of frames) {
      try {
        const child = frame.contentDocument;
        if (child && allowedUrl(child.location.href) && child.location.origin === origin) inspect(child, depth + 1);
      } catch (error) { if (error === limit || error === unsupportedClip || error === unsafeGrid) throw error; }
    }
  };
  const response = (status, source, html) => JSON.stringify({status, source, html});
  try {
    if (!allowedUrl(document.location.href)) return response('error', '', '');
    inspect(document, 0);
    if (pending) return response('loading', document.location.href, '');
    if (candidates.length > 1) return response('multiple', document.location.href, '');
    if (candidates.length === 0) return response('none', document.location.href, '');
    return response('ready', candidates[0].source, candidates[0].html);
  } catch (error) {
    return response(error === limit ? 'limit' : 'error', document.location.href, '');
  }
})()
