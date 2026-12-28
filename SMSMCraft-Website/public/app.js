{
const $ = (s, e = document) => e.querySelector(s), main = $('#main'), dlg = $('#dlg');
const esc = v => String(v ?? '').replace(/[&<>"']/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
const store = { get(k, d) { try { return JSON.parse(localStorage.getItem('smsm-' + k)) ?? d; } catch { return d; } }, set(k, v) { try { localStorage.setItem('smsm-' + k, JSON.stringify(v)); } catch {} } };
const DEMO = window.SmDemo;

let site, products = [], cart = store.get('cart', []), view = {}, turn = 0;
if (!Array.isArray(cart)) cart = [];

async function api(method, path, body) {
  if (DEMO) return DEMO.api(method, path, body);
  let r;
  try { r = await fetch('api' + path, { method, headers: { 'Content-Type': 'application/json' }, body: method === 'GET' ? undefined : JSON.stringify(body || {}) }); }
  catch { throw new Error("Can't reach the site. Check your connection and try again."); }
  const j = await r.json().catch(() => ({}));
  if (!r.ok) throw new Error(j.error || 'Something went wrong. Try again.');
  return j;
}

// ---------- words and small pieces
const money = c => { try { return new Intl.NumberFormat(undefined, { style: 'currency', currency: site.settings.currency }).format(c / 100); } catch { return (c / 100).toFixed(2) + ' ' + site.settings.currency; } };
const plural = (n, w, m = w + 's') => `${n.toLocaleString()} ${n === 1 ? w : m}`;
function ago(t) {
  const s = (Date.now() - t) / 1000;
  if (s < 60) return 'just now';
  if (s < 3600) return `${Math.floor(s / 60)} min ago`;
  if (s < 86400) return `${Math.floor(s / 3600)} h ago`;
  if (s < 86400 * 7) return plural(Math.floor(s / 86400), 'day') + ' ago';
  return new Date(t).toLocaleDateString(undefined, { day: 'numeric', month: 'short', year: 'numeric' });
}
const time = t => `<time datetime="${new Date(t).toISOString()}" title="${esc(new Date(t).toLocaleString())}">${ago(t)}</time>`;
const ROLE = { player: 'Player', mod: 'Moderator', admin: 'Admin', owner: 'Owner' };
const role = r => r === 'player' ? '' : `<span class="tag ${esc(r)}">${ROLE[r]}</span>`;
const who = (id, name) => `<a href="#u-${id}">${esc(name)}</a>`;
const level = () => site.me ? { player: 1, mod: 2, admin: 3, owner: 4 }[site.me.role] : 0;
// **bold**, *italic*, `code`, ``` blocks, > quotes and https links. Everything is escaped first.
function format(src) {
  const line = s => s.split(/(`[^`\n]+`)/).map((p, i) => i % 2 ? `<code>${p.slice(1, -1)}</code>` :
    p.replace(/https?:\/\/[^\s<]+[^\s<.,)!?]/g, u => `<a href="${u}" target="_blank" rel="nofollow ugc noopener">${u}</a>`).replace(/\*\*([^*\n]+)\*\*/g, '<strong>$1</strong>').replace(/(^|[\s(])\*([^*\n]+)\*/g, '$1<em>$2</em>')).join('');
  src = src.replace(/^\[countdown (\d{4}-\d\d-\d\d) (\d\d:\d\d)\]$/gm, '\n\n\u0001$1T$2\u0001\n\n');
  return esc(src).split(/```\n?([\s\S]*?)```/).map((part, i) => i % 2 ? `<pre><code>${part}</code></pre>` : part.split(/\n{2,}/).filter(s => s.trim()).map(p => {
    const cd = /^\u0001([\dT:-]+)\u0001$/.exec(p.trim()); if (cd) return clock(cd[1]);
    const rows = p.trim().split('\n'), out = []; let q = [], n = [];
    const flush = () => { if (q.length) out.push(`<blockquote>${line(q.join('\n')).replace(/\n/g, '<br>')}</blockquote>`); if (n.length) out.push(`<p>${line(n.join('\n')).replace(/\n/g, '<br>')}</p>`); q = []; n = []; };
    for (const r of rows) { const isQ = r.startsWith('&gt;'); if (isQ ? n.length : q.length) flush(); (isQ ? q : n).push(isQ ? r.slice(4).trim() : r); }
    flush(); return out.join('');
  }).join('')).join('');
}
// [countdown 2027-01-31 18:00] on a line of its own becomes a live timer. The time is UTC.
const left = at => { const s = Math.max(0, Math.floor((Date.parse(at + 'Z') - Date.now()) / 1000)); return [[Math.floor(s / 86400), 'days'], [Math.floor(s / 3600) % 24, 'hours'], [Math.floor(s / 60) % 60, 'minutes'], [s % 60, 'seconds']]; };
const clock = at => Number.isNaN(Date.parse(at + 'Z')) ? '' : `<div class="clock" data-at="${at}" role="timer">${left(at).map(([n, w]) => `<span><b>${String(n).padStart(2, '0')}</b>${w}</span>`).join('')}</div>`;
setInterval(() => { for (const c of document.querySelectorAll('.clock')) left(c.dataset.at).forEach(([n], i) => { c.children[i].firstChild.textContent = String(n).padStart(2, '0'); }); }, 1000);
let toastTimer;
function toast(msg) { $('#toast').textContent = msg; clearTimeout(toastTimer); toastTimer = setTimeout(() => $('#toast').textContent = '', 4000); }
// Each board, rank and product picture has its own colour.
const TONE = { announcements: '#c4472c', rules: '#8a6212', general: '#17717c', introductions: '#2d7d4f', builds: '#2f6fb0', trading: '#a5532a', suggestions: '#8a6212', bugs: '#b03a4f', appeals: '#50666b',
  tower1: '#3fae5f', tower2: '#3f86dd', tower3: '#e0503d', petal: '#2a6f77', ember: '#1d3f55', fox: '#2d7d6a', mushroom: '#e0a83a', rocket: '#2f6fb0', cake: '#d9705f', chest: '#2d7d4f' };
const tone = k => `style="--c:${TONE[k] || '#17717c'}"`;
const tile = b => `<span class="tile" ${tone(b)}>${Art.icon(b)}</span>`;
const mark = () => Art.wordmark(site.settings.name) || `<span class="plain">${esc(site.settings.name)}</span>`;
const head = (title, about = '', crumb = '', side = '') => `<div class="wrap head"><div>${crumb && `<p class="crumb">${crumb}</p>`}<h1>${title}</h1>${about && `<p class="soft">${about}</p>`}</div>${side}</div>`;
const pager = (base, page, pages) => pages < 2 ? '' : `<nav class="pager" aria-label="Pages"><button data-act="page" data-n="${page - 1}" ${page < 2 ? 'disabled' : ''}>Newer</button><span>Page ${page} of ${pages}</span><button data-act="page" data-n="${page + 1}" ${page >= pages ? 'disabled' : ''}>Next</button></nav>`.replace('Newer', base === 'thread' ? 'Previous' : 'Newer').replace('>Next<', base === 'thread' ? '>Next<' : '>Older<');
const threadRow = (t, showBoard) => `<li>${Art.face(t.author)}<div>${t.pinned ? '<span class="tag pin">Pinned</span>' : ''}${t.locked ? '<span class="tag">Locked</span>' : ''}<a class="t" href="#t-${t.id}">${esc(t.title)}</a>
  <div class="small soft">${who(t.user_id, t.author)}${showBoard ? ` <a class="in-board" ${tone(t.slug)} href="#b-${esc(t.slug)}">${esc(t.board)}</a>` : ','} ${t.replies ? `last reply by ${esc(t.last)} ` : ''}${time(t.bumped)}</div></div><div class="num"><b>${t.replies}</b>${t.replies === 1 ? 'reply' : 'replies'}</div></li>`;
const threadList = (list, showBoard) => `<ul class="list">${list.map(t => threadRow(t, showBoard)).join('')}</ul>`;
const signIn = (why) => `<div class="note row"><span>${why}</span><button class="go push" data-act="login">Sign in</button></div>`;

// A picture for each news post: a scene, the headline in block letters, a player and the IP.
function poster(n, big) {
  const lines = []; for (const w of n.title.split(/[:|(–-]/)[0].trim().split(/\s+/)) { const l = lines.at(-1); if (l && (l + ' ' + w).length <= 11) lines[lines.length - 1] = l + ' ' + w; else if (lines.length < 3) lines.push(w); }
  return `<div class="poster" aria-hidden="true"><canvas class="scene" data-seed="${n.id % 9 + 1}"></canvas><div class="words">${lines.map(l => Art.wordmark(l) || `<span class="plain">${esc(l)}</span>`).join('')}</div><div class="man">${Art.pic('tower' + (n.id % 3 + 1))}</div><p>Join: <b>${esc(site.settings.ip)}</b></p></div>`;
}
const GLYPHS = { play: '<svg viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M6 3.500v17l14-8.500z"/></svg>', chat: '<svg viewBox="0 0 24 24" aria-hidden="true"><path fill="currentColor" d="M3 4h18v13h-9l-5 4v-4H3zM7 9v3h3V9zm7 0v3h3V9z" fill-rule="evenodd"/></svg>' };
// ---------- frame
function frame() {
  const here = (location.hash || '#home').slice(1), n = cart.reduce((a, i) => a + i.qty, 0), s = site.settings;
  const link = (h, label, on) => `<a href="#${h}" ${on ? 'aria-current="page"' : ''}>${label}</a>`;
  const store = `<a class="shop-pill" href="#store" ${here === 'store' ? 'aria-current="page"' : ''}>Store</a>`;
  $('#top').innerHTML = `<div class="wrap"><nav aria-label="Main">${link('home', 'Home', here === 'home')}${link('forums', 'Forums', /^(forums|b-|t-|new|search)/.test(here) && here !== 'b-rules')}${s.votes ? link('vote', 'Vote', here === 'vote') : ''}${store}${link('staff', 'Staff', here === 'staff')}${link('b-rules', 'Rules', here === 'b-rules')}${level() > 1 ? link('admin', `Manage${site.reports ? `<span class="n" title="Open reports">${site.reports}</span>` : ''}`, here === 'admin') : ''}</nav>
    <div class="me"><button class="bare" data-act="cart">Cart${n ? `<span class="n">${n}</span>` : ''}</button>${site.me ? `<a class="bare" href="#account" aria-label="Your account, ${esc(site.me.name)}">${Art.face(site.me.name)}<span class="who">${esc(site.me.name)}</span></a>` : '<button class="bare" data-act="login">Log in</button><button class="bare" data-act="register">Sign up</button>'}</div></div>`;
  const key = JSON.stringify([s.name, s.ip, s.discord]);
  if ($('#banner').dataset.key !== key) {
    $('#banner').dataset.key = key;
    $('#banner').innerHTML = `<canvas class="scene" data-seed="0" aria-hidden="true"></canvas><div class="wrap"><a class="logo" href="#home" aria-label="${esc(s.name)}, home">${mark()}</a>
      <div class="play"><span>Learn how to join and start playing in a minute</span><button class="go" data-act="join">Play now</button></div>
      <button class="pill" data-act="copy"><small>Click to copy the IP address</small><span class="bar"><b id="ip">${esc(s.ip)}</b><i id="status">Copy</i></span></button>
      ${s.discord ? `<a class="pill flip" href="${esc(s.discord)}" target="_blank" rel="noopener"><small>Click to join</small><span class="bar"><i>${GLYPHS.chat}</i><b>Join our Discord</b></span></a>` : `<a class="pill flip" href="#forums"><small>Come and say hello</small><span class="bar"><i>${GLYPHS.chat}</i><b>Join the forums</b></span></a>`}</div>`;
    paint($('#banner'));
    if (!DEMO) api('GET', '/status').then(({ players }) => { if (players) { $('#status').textContent = players.online.toLocaleString(); $('#status').title = 'Players online'; } }).catch(() => {});
  }
  $('#foot').innerHTML = `<div class="wrap"><section><p class="logo">${mark()}</p><button class="bare" data-act="copy">${esc(s.ip)}, click to copy</button></section><section><h2>About us</h2><p>${esc(s.about)}</p></section><section><h2>Links</h2><nav aria-label="Footer"><a href="#forums">Forums</a><a href="#staff">Staff</a><a href="#b-rules">Rules</a><a href="#b-appeals">Ban appeals</a><a href="#b-bugs">Bug reports</a>${s.discord ? `<a href="${esc(s.discord)}" target="_blank" rel="noopener">Discord</a>` : ''}</nav></section><section><h2>Support us</h2><p>Every purchase helps keep the server running.</p><a class="btn go" href="#store">Visit store</a></section>
    <p class="legal">NOT AN OFFICIAL MINECRAFT WEBSITE. NOT APPROVED BY OR ASSOCIATED WITH MOJANG OR MICROSOFT.</p></div>`;
}

// ---------- pages
const pages = {
  async home() {
    const s = site.settings, { news } = await api('GET', '/news');
    const short = b => { const out = []; let c = 0; for (const p of b.split(/\n{2,}/)) { if (c > 380) { out.push('…'); break; } out.push(p); c += p.length; } return out.join('\n\n'); };
    draw(`<h1 class="sr">${esc(s.name)}</h1>${site.fresh ? '<div class="wrap" style="padding-top:20px"><div class="note row"><span><strong>This site has no owner yet.</strong> The first account registered gets full control, so register yours now.</span><button class="go push" data-act="register">Register</button></div></div>' : ''}
      <div class="wrap cols first"><div>${news.length > 1 ? `<div class="trio">${news.slice(0, 3).map(n => `<a href="#t-${n.id}" aria-label="${esc(n.title)}">${poster(n)}<span>Posted ${new Date(n.created).toLocaleDateString(undefined, { day: 'numeric', month: 'long' })}</span></a>`).join('')}</div>` : ''}
      ${news.map(n => { const d = new Date(n.created); return `<article class="news"><header><time class="date" datetime="${d.toISOString()}"><b>${d.getDate()}</b>${d.toLocaleDateString(undefined, { month: 'short' })}</time><div><h2><a href="#t-${n.id}">${esc(n.title)}</a></h2><p class="small soft">${who(n.user_id, n.author)}, ${time(n.created)}, ${plural(n.replies, 'comment')}</p></div></header><a href="#t-${n.id}" tabindex="-1" aria-hidden="true">${poster(n)}</a><div class="body">${format(short(n.body))}</div><a class="btn go" href="#t-${n.id}">Keep reading</a></article>`; }).join('') || '<p class="note">No news yet.</p>'}<p><a class="btn" href="#b-announcements">All news</a></p></div>
      <aside class="side">${numbers()}${loginBox()}${staffOnline()}${latest()}${membersOnline()}</aside></div>`);
  },
  async staff() {
    const { staff, top } = await api('GET', '/members'), team = r => staff.filter(x => x.role === r);
    draw(`${head('Staff', 'The people who look after the server and these forums.')}<div class="wrap cols"><div>${[['owner', 'Owner'], ['admin', 'Admins'], ['mod', 'Moderators']].filter(([k]) => team(k).length).map(([k, l]) => `<section class="team"><h2>${l}</h2><div>${team(k).map(u => `<a href="#u-${u.id}">${Art.face(u.name)}<b>${esc(u.name)}</b>${role(u.role)}</a>`).join('')}</div></section>`).join('') || '<p class="note">No staff yet.</p>'}</div>
      <aside class="side"><section class="box"><h2>Top members</h2><ol class="mini">${top.map(u => `<li>${Art.face(u.name)}<div><a class="t" href="#u-${u.id}">${esc(u.name)}</a><span class="small soft">${plural(u.likes, 'like')}</span></div><b>${plural(u.posts, 'post')}</b></li>`).join('')}</ol></section></aside></div>`);
  },
  async vote() {
    const l = site.settings.votes.split('\n').filter(v => /^https:\/\//.test(v));
    draw(`${head('Vote', 'Voting is free and helps new players find us.')}<div class="wrap pad">${l.length ? `<ul class="list">${l.map((v, i) => `<li><span class="tile" style="--c:#8a6212">${i + 1}</span><div><strong>${esc(v.slice(8).split('/')[0].replace(/^www\./, ''))}</strong></div><a class="btn go" href="${esc(v)}" target="_blank" rel="noopener">Vote</a></li>`).join('')}</ul>` : '<p class="note">No vote sites yet.</p>'}</div>`);
  },
  async forums() {
    const groups = [...new Set(site.boards.map(b => b.grp))], col = { Server: '#c4472c', Community: '#17717c', Help: '#8a6212' };
    draw(`${head('Forums', '', '', '<a class="btn go" href="#new">New thread</a>')}<div class="wrap cols"><div class="boards">
      ${groups.map(g => `<section style="--c:${col[g] || '#17717c'}"><h2>${esc(g)}</h2><ul>${site.boards.filter(b => b.grp === g).map(b => `<li><div class="node">${Art.pic(b.slug)}<div><a class="t" href="#b-${esc(b.slug)}">${esc(b.name)}</a>${b.latest && Date.now() - b.latest.bumped < 1728e5 ? '<span class="new">New</span>' : ''}<p class="small soft">${esc(b.about)}</p><p class="small"><b>${b.threads}</b> <span class="soft">${b.threads === 1 ? 'thread' : 'threads'}</span> &nbsp;<b>${b.posts}</b> <span class="soft">${b.posts === 1 ? 'post' : 'posts'}</span></p></div></div><div class="last small">${b.latest ? `${Art.face(b.latest.last)}<div><a href="#t-${b.latest.id}">${esc(b.latest.title)}</a><span class="soft">${esc(b.latest.last)}, ${time(b.latest.bumped)}</span></div>` : `<span class="soft">${b.private ? 'Private' : 'No threads yet'}</span>`}</div></li>`).join('')}</ul></section>`).join('')}</div>
      <aside class="side"><section class="box"><h2>Search</h2>${search()}</section>${loginBox()}${latest()}${staffOnline()}${membersOnline()}${numbers()}</aside></div>`);
  },
  async board(slug) {
    const q = view.q ||= { page: 1, sort: 'active' };
    const d = await api('GET', `/boards/${encodeURIComponent(slug)}?page=${q.page}&sort=${q.sort}`), b = d.board, can = !b.staff_only || level() > 1;
    draw(`${head(esc(b.name), esc(b.about), '<a href="#forums">Forums</a>', can ? `<a class="btn go" href="#new-${esc(b.slug)}">New thread</a>` : '')}<div class="pad"><div class="wrap">
      <div class="tools">${search()}<label class="row push" style="gap:8px">Sort <select id="sort" data-on="sort" style="margin:0">${[['active', 'Latest reply'], ['new', 'Newest thread'], ['replies', 'Most replies']].map(([v, l]) => `<option value="${v}" ${q.sort === v ? 'selected' : ''}>${l}</option>`).join('')}</select></label></div>
      ${d.threads.length ? threadList(d.threads) : `<div class="empty"><h3>${b.private ? 'You have no appeals' : 'No threads here yet'}</h3>${can ? `<a class="btn go" href="#new-${esc(b.slug)}">Start the first one</a>` : ''}</div>`}${pager('board', d.page, d.pages)}</div></div>`);
  },
  async thread(id) {
    const q = view.q ||= { page: 1 };
    const d = await api('GET', `/threads/${id}?page=${q.page}`), t = d.thread; q.page = d.page; view.data = d;
    draw(`${head(esc(t.title), '', `<a href="#forums">Forums</a> / <a href="#b-${esc(t.slug)}">${esc(t.board)}</a>`)}<div class="pad"><div class="wrap">
      ${d.mod ? `<div class="tools"><button data-act="flag" data-k="pinned">${t.pinned ? 'Unpin' : 'Pin'}</button><button data-act="flag" data-k="locked">${t.locked ? 'Unlock' : 'Lock'}</button><label class="row" style="gap:8px">Move to <select id="move" data-on="move" style="margin:0">${site.boards.map(b => `<option value="${esc(b.slug)}" ${b.slug === t.slug ? 'selected' : ''}>${esc(b.name)}</option>`).join('')}</select></label></div>` : ''}
      ${d.posts.map(p => `<article class="post" id="p${p.id}"><aside>${Art.face(p.author)}${who(p.user_id, p.author)}${role(p.role)}<span class="soft small">${plural(p.count, 'post')}</span></aside><div class="in"><div class="small soft">${time(p.created)}${p.edited ? ', edited' : ''}</div><div class="body">${format(p.body)}</div>
        <div class="acts"><button class="bare ${p.liked ? 'on' : ''}" data-act="like" data-id="${p.id}" aria-pressed="${!!p.liked}">Like${p.likes ? ` (${p.likes})` : ''}</button>${d.canReply ? `<button class="bare" data-act="quote" data-id="${p.id}">Quote</button>` : ''}${p.mine ? `<button class="bare" data-act="edit" data-id="${p.id}">Edit</button><button class="bare" data-act="del" data-id="${p.id}">Delete</button>` : ''}${site.me && site.me.id !== p.user_id ? `<button class="bare" data-act="report" data-id="${p.id}">Report</button>` : ''}</div></div></article>`).join('')}
      ${pager('thread', d.page, d.pages)}
      <div style="margin-top:28px">${d.canReply ? `<form data-form="reply"><label>Your reply<textarea id="reply-${t.id}" name="body" maxlength="10000" required></textarea></label><p class="err" role="alert"></p><div class="row"><button class="go">Post reply</button><span class="small soft">**bold**, *italic*, \`code\`, &gt; quote</span></div></form>` : t.locked ? '<p class="note">This thread is locked, so nobody can reply.</p>' : site.me ? '<p class="note">Your account is suspended, so you can\'t reply. You can appeal by contacting staff in game.</p>' : signIn('Sign in to reply.')}</div></div></div>`);
  },
  async compose(slug) {
    const open = site.boards.filter(b => !b.staff_only || level() > 1);
    draw(`${head('New thread', '', '<a href="#forums">Forums</a>')}<div class="pad"><div class="wrap" style="max-width:820px">${site.me ? `<form data-form="thread"><label>Board<select id="new-board" name="board">${open.map(b => `<option value="${esc(b.slug)}" ${b.slug === (slug || 'general') ? 'selected' : ''}>${esc(b.name)}</option>`).join('')}</select></label><label>Title<input id="new-title" name="title" maxlength="100" required></label><label>Post<textarea id="new-body" name="body" maxlength="10000" style="min-height:260px" required></textarea></label><p class="small soft">**bold**, *italic*, \`code\`, &gt; quote. Links work on their own.</p><p class="err" role="alert"></p><div><button class="go">Post thread</button></div></form>` : signIn('Sign in to start a thread.')}</div></div>`);
  },
  async search() {
    const q = view.q ||= { text: view.text || '' };
    const d = q.text.length > 1 ? await api('GET', '/search?q=' + encodeURIComponent(q.text)) : null;
    draw(`${head('Search', '', '<a href="#forums">Forums</a>')}<div class="pad"><div class="wrap"><div class="tools">${search(q.text)}</div>${!d ? '<p class="note">Type at least two letters.</p>' : d.threads.length ? threadList(d.threads, true) : `<div class="empty"><h3>Nothing matches “${esc(q.text)}”</h3><p>Try a shorter word.</p></div>`}</div></div>`);
  },
  async store() {
    await loadProducts();
    const q = view.q ||= { cat: '' }, cats = [...new Set(products.map(p => p.category))], count = c => products.filter(p => !c || p.category === c).length;
    const shown = cats.filter(c => !q.cat || c === q.cat), n = cart.reduce((a, i) => a + i.qty, 0), sum = cart.reduce((a, i) => a + i.qty * (products.find(p => p.id === i.id)?.price || 0), 0);
    draw(`${head('Store', 'Everything here is for looks or shared with everyone online. Nothing sold makes a player stronger.')}<div class="pad"><div class="wrap shop"><aside class="side"><section class="box"><h2>Categories</h2><div class="cats">${['', ...cats].map(c => `<button data-act="cat" data-k="${esc(c)}" aria-pressed="${q.cat === c}">${esc(c || 'Everything')}<span>${count(c)}</span></button>`).join('')}</div></section>
      <section class="box"><h2>Your cart</h2><p id="cart-sum">${cartLine(n, sum)}</p><button class="go" data-act="cart">View cart</button></section><section class="box help"><h2>Need help?</h2><p>Problem with a purchase? Post in Bug reports or ask a staff member in game.</p><a class="btn" href="#b-bugs">Get support</a></section></aside>
      <div>${shown.map(c => { const l = products.filter(p => p.category === c), r = l.filter(p => /^tower/.test(p.art)), g = l.filter(p => !/^tower/.test(p.art)); return `<section class="shelf"><h2>${esc(c)}</h2>${r.length ? `<div class="ranks">${r.map(rank).join('')}</div>` : ''}${g.length ? `<div class="goods">${g.map(good).join('')}</div>` : ''}</section>`; }).join('') || '<div class="empty"><h3>The store is empty</h3><p>Check back soon.</p></div>'}</div></div></div>`);
  },
  async thanks() { cart = []; saveCart(); draw(`${head('Thank you', 'Your items arrive in game once Tebex confirms the payment, usually within a few minutes. Your receipt comes by email from Tebex.')}<div class="pad"><div class="wrap"><a class="btn go" href="#forums">Back to the forums</a></div></div>`); },
  async user(id) {
    const { user: u, threads } = await api('GET', '/users/' + id);
    draw(`${head(esc(u.name), `${ROLE[u.role]}${u.banned ? ', suspended' : ''}. Joined ${new Date(u.created).toLocaleDateString(undefined, { month: 'long', year: 'numeric' })}. ${plural(u.posts, 'post')}, ${plural(u.likes, 'like')} received.`)}<div class="pad"><div class="wrap cols"><div><div class="top"><h2>Threads</h2></div>${threads.length ? threadList(threads, true) : '<p class="note">No threads yet.</p>'}</div><div><div class="top"><h2>About</h2></div><div style="width:140px;margin-bottom:16px">${Art.face(u.name)}</div><div class="body">${u.bio ? format(u.bio) : '<p class="soft">Nothing written yet.</p>'}</div></div></div></div>`);
  },
  async account() {
    if (!site.me) { draw(`${head('Your account')}<div class="pad"><div class="wrap">${signIn('Sign in to see your account and past orders.')}</div></div>`); return; }
    const { orders } = await api('GET', '/orders');
    draw(`${head(esc(site.me.name), '', '', `<div class="row"><a class="btn" href="#u-${site.me.id}">View profile</a><button data-act="logout">Sign out</button></div>`)}<div class="pad"><div class="wrap cols"><div><div class="top"><h2>Order history</h2></div>${orders.length ? orderList(orders) : '<div class="empty"><h3>No orders yet</h3><a class="btn go" href="#store">Go to the store</a></div>'}</div>
      <div style="display:grid;gap:36px"><form data-form="bio"><h2>About you</h2><label>Shown on your profile<textarea id="bio" name="bio" maxlength="300">${esc(site.me.bio)}</textarea></label><p class="err" role="alert"></p><div><button class="go">Save</button></div></form>
      ${DEMO ? '' : `<form data-form="password"><h2>Change password</h2><label>Current password<input id="pw-old" name="old" type="password" autocomplete="current-password" required></label><label>New password, at least 8 characters<input id="pw-new" name="password" type="password" autocomplete="new-password" minlength="8" required></label><p class="err" role="alert"></p><div><button>Change password</button></div></form>`}</div></div></div>`);
  },
  async admin() {
    if (level() < 2) throw new Error('Only staff can open this page.');
    const q = view.q ||= { tab: 'reports', find: '' }, d = view.data = await api('GET', '/admin?q=' + encodeURIComponent(q.find)), boss = level() > 2;
    const tabs = [['reports', `Reports (${d.reports.length})`], ['players', 'Players'], ...(boss ? [['products', 'Products'], ['orders', 'Orders'], ['settings', 'Settings']] : [])];
    const lv = { player: 1, mod: 2, admin: 3, owner: 4 };
    const body = {
      reports: () => d.reports.length ? `<ul class="adm">${d.reports.map(r => `<li><div><strong>${esc(r.author)}</strong> in <a href="#t-${r.thread_id}">${esc(r.title)}</a><div class="soft">“${esc(r.body.slice(0, 200))}”</div><div>${esc(r.reporter)} says: ${esc(r.reason)}</div></div><button data-act="closeReport" data-id="${r.id}">Mark as handled</button></li>`).join('')}</ul>` : '<div class="empty"><h3>No open reports</h3></div>',
      players: () => `<form class="tools" data-form="find" style="display:flex"><input id="find" name="q" value="${esc(q.find)}" placeholder="Username" aria-label="Find a player" style="max-width:300px"><button>Find</button></form><ul class="adm">${d.users.map(u => `<li><div class="row">${Art.face(u.name).replace('class="face"', 'class="face" width="36" height="36"')}${who(u.id, u.name)}${role(u.role)}${u.banned ? '<span class="tag">Suspended</span>' : ''}</div>${lv[u.role] < level() ? `${boss ? `<select data-on="role" data-id="${u.id}" aria-label="Role for ${esc(u.name)}">${['player', 'mod', 'admin'].filter(r => lv[r] < level()).map(r => `<option value="${r}" ${r === u.role ? 'selected' : ''}>${ROLE[r]}</option>`).join('')}</select><button data-act="reset" data-id="${u.id}" data-name="${esc(u.name)}">Reset password</button>` : ''}<button data-act="ban" data-id="${u.id}" data-v="${u.banned ? 0 : 1}">${u.banned ? 'Lift suspension' : 'Suspend'}</button>` : ''}</li>`).join('')}</ul>`,
      products: () => `<div class="tools"><button class="go" data-act="product">Add a product</button></div><ul class="adm">${d.products.map(p => `<li><div class="row"><span style="width:40px">${Art.pic(p.art)}</span><span><strong>${esc(p.name)}</strong> ${p.hidden ? '<span class="tag">Hidden</span>' : ''}<br><span class="soft">${esc(p.category)}, ${money(p.price)}${p.tebex_id ? `, Tebex package ${esc(p.tebex_id)}` : ', not linked to Tebex'}</span></span></div><button data-act="product" data-id="${p.id}">Edit</button></li>`).join('')}</ul>`,
      orders: () => `<p class="soft" style="margin-bottom:16px">Paid orders, refunds and deliveries are tracked in your Tebex panel. This list shows checkouts started here.</p>${d.orders.length ? orderList(d.orders) : '<div class="empty"><h3>No orders yet</h3></div>'}`,
      settings: () => { const s = site.settings; return `<form data-form="settings" style="max-width:640px"><label>Server name<input id="set-name" name="name" value="${esc(s.name)}" maxlength="40" required></label><label>Server IP players copy<input id="set-ip" name="ip" value="${esc(s.ip)}" maxlength="100" required></label><label>Tagline<input id="set-tag" name="tagline" value="${esc(s.tagline)}" maxlength="160" required></label><label>Discord invite link, optional<input id="set-discord" name="discord" value="${esc(s.discord)}" placeholder="https://discord.gg/…"></label><label>Vote site links, one on each line, optional<textarea id="set-votes" name="votes" maxlength="1000" style="min-height:90px">${esc(s.votes)}</textarea></label><label>About us, shown at the bottom of every page<textarea id="set-about" name="about" maxlength="600" style="min-height:90px">${esc(s.about)}</textarea></label><label>Store currency<input id="set-cur" name="currency" value="${esc(s.currency)}" maxlength="3" required></label><p class="err" role="alert"></p><div><button class="go">Save settings</button></div></form>`; },
    };
    draw(`${head('Manage the site')}<div class="pad"><div class="wrap"><div class="tabs">${tabs.map(([k, l]) => `<button data-act="tab" data-k="${k}" aria-pressed="${q.tab === k}">${l}</button>`).join('')}</div>${body[q.tab]()}</div></div>`);
  },
};
const search = (v = '') => `<form data-form="search" role="search"><input id="q" name="q" value="${esc(v)}" placeholder="Search threads and posts" aria-label="Search the forums" minlength="2" maxlength="60" required><button>Search</button></form>`;
const buy = p => { const n = cart.find(i => i.id === p.id)?.qty; return `<button class="go" data-act="add" data-id="${p.id}">${n ? `Add another (${n})` : 'Add to cart'}</button>`; };
const rank = p => `<article class="rank" ${tone(p.art)}><h3>${esc(p.name)}</h3><div class="pic"><span class="name">[${esc(p.name)}] ${esc(site.me?.name || 'You')}</span>${Art.pic(p.art)}</div><div class="in"><p>${esc(p.about)}</p><ul>${p.perks.split('\n').filter(Boolean).map(x => `<li>${esc(x)}</li>`).join('')}</ul><span class="price">${money(p.price)}</span>${buy(p)}</div></article>`;
const good = p => `<article class="good" ${tone(p.art)}><div class="pic">${Art.pic(p.art)}</div><div class="in"><h3>${esc(p.name)}</h3><p>${esc(p.about)}</p>${p.perks ? `<p class="soft">${esc(p.perks.split('\n').join(', '))}</p>` : ''}<div class="row"><span class="price">${money(p.price)}</span>${buy(p)}</div></div></article>`;
const cartLine = (n, sum) => n ? `${plural(n, 'item')}, <b>${money(sum)}</b>` : 'Nothing in it yet.';
const loginBox = () => site.me || DEMO ? '' : `<section class="box"><h2>Log in</h2><form data-form="login"><label>Username<input id="s-name" name="name" autocomplete="username" autocapitalize="none" maxlength="16" required></label><label>Password<input id="s-pass" name="password" type="password" autocomplete="current-password" required></label><p class="err" role="alert"></p><button class="go">Log in</button></form></section>`;
const staffOnline = () => { const l = site.online.filter(u => u.role !== 'player'); return `<section class="box"><h2>Staff online</h2>${l.length ? `<ul class="mini">${l.map(u => `<li>${Art.face(u.name)}<div><a class="t" href="#u-${u.id}">${esc(u.name)}</a><span class="small soft">${ROLE[u.role]}</span></div></li>`).join('')}</ul>` : '<p class="soft">No staff on the site right now.</p>'}</section>`; };
const membersOnline = () => `<section class="box"><h2>Members online</h2><p>${site.online.map(u => who(u.id, u.name)).join(', ') || '<span class="soft">Nobody signed in right now.</span>'}</p></section>`;
const numbers = () => `<section class="box"><h2>Forum statistics</h2><dl>${[['Threads', site.boards.reduce((a, b) => a + b.threads, 0).toLocaleString()], ['Posts', site.boards.reduce((a, b) => a + b.posts, 0).toLocaleString()], ['Members', site.members.toLocaleString()], ...(site.newest ? [['Latest member', who(site.newest.id, site.newest.name)]] : [])].map(([k, v]) => `<div><dt>${k}</dt><dd>${v}</dd></div>`).join('')}</dl></section>`;
const latest = () => `<section class="box"><h2>Latest posts</h2><ul class="mini">${site.latest.slice(0, 5).map(t => `<li>${Art.face(t.last)}<div><a class="t" href="#t-${t.id}">${esc(t.title)}</a><span class="small soft">${esc(t.last)}, ${time(t.bumped)}</span></div></li>`).join('')}</ul></section>`;
const orderList = l => `<ul class="adm">${l.map(o => `<li><div><strong>${o.items.map(i => `${i.qty > 1 ? i.qty + ' × ' : ''}${esc(i.name)}`).join(', ')}</strong><div class="soft">For ${esc(o.player)}, ${time(o.created)}</div></div><span class="tag">${o.status === 'test' ? 'Test order, not charged' : 'Sent to Tebex checkout'}</span><strong>${(o.total / 100).toFixed(2)} ${esc(o.currency)}</strong></li>`).join('')}</ul>`;
async function loadProducts() { products = (await api('GET', '/products')).products; const n = cart.length; cart = cart.filter(i => products.some(p => p.id === i.id)); if (n !== cart.length) saveCart(); }
function saveCart() { store.set('cart', cart); frame(); }

// ---------- drawing
const drafts = (() => { try { return JSON.parse(sessionStorage.getItem('smsm-drafts')) || {}; } catch { return {}; } })();
const keep = () => { try { sessionStorage.setItem('smsm-drafts', JSON.stringify(drafts)); } catch {} };
const isDraft = id => /^(reply-\d+|new-title|new-body)$/.test(id);
function draw(html) {
  main.innerHTML = html;
  for (const e of main.querySelectorAll('input[id],textarea[id]')) if (isDraft(e.id) && drafts[e.id]) e.value = drafts[e.id];
  paint(main);
  document.title = [$('h1', main)?.textContent.trim(), site.settings.name].filter((v, i, a) => v && a.indexOf(v) === i).join(' - ');
}
const paint = (root = document) => { for (const c of root.querySelectorAll('canvas.scene')) Art.scene(c, +c.dataset.seed); };
let paintTimer, wideWas = innerWidth;
addEventListener('resize', () => { if (innerWidth === wideWas) return; wideWas = innerWidth; clearTimeout(paintTimer); paintTimer = setTimeout(() => paint(), 150); });

async function show(fresh) {
  const my = ++turn, h = location.hash.slice(1) || 'home';
  if (h === 'main') return;
  const m = /^(b|t|u|new)-([\w-]+)$/.exec(h);
  const [page, arg] = m ? [{ b: 'board', t: 'thread', u: 'user', new: 'compose' }[m[1]], m[2]] : [h === 'new' ? 'compose' : h];
  if (view.h !== h) { view = { h, q: view.next, text: view.text }; fresh = true; }
  try {
    const s = await api('GET', '/site'); if (my !== turn) return;
    site = s; frame();
    await (Object.hasOwn(pages, page) ? pages[page](arg) : Promise.reject(new Error("That page doesn't exist.")));
  } catch (e) {
    if (my !== turn) return;
    if (!site) { main.innerHTML = `<div class="wrap wait"><p>${esc(e.message)}</p><p><button data-act="retry">Try again</button></p></div>`; return; }
    draw(`${head("This page won't open", esc(e.message))}<div class="pad"><div class="wrap"><a class="btn go" href="#forums">Go to the forums</a></div></div>`);
  }
  if (fresh) scrollTo(0, 0);
}
const go = h => { if (location.hash === '#' + h) show(true); else location.hash = h; };

// ---------- dialogs
function open(title, html) {
  dlg.innerHTML = `<div class="in"><header><h2 id="dlg-title">${title}</h2><button class="bare" data-act="close">Close</button></header>${html}</div>`;
  if (!dlg.open) dlg.showModal();
}
function auth(kind) {
  const reg = kind === 'register';
  open(reg ? 'Register' : 'Sign in', `<form data-form="${kind}"><label>Minecraft username<input id="a-name" name="name" autocomplete="username" autocapitalize="none" spellcheck="false" maxlength="16" required></label>${DEMO ? '<p class="small soft">This preview has no passwords. The real site asks for one.</p>' : `<label>Password${reg ? ', at least 8 characters' : ''}<input id="a-pass" name="password" type="password" autocomplete="${reg ? 'new' : 'current'}-password" ${reg ? 'minlength="8"' : ''} required></label>`}<p class="err" role="alert"></p><button class="go">${reg ? 'Register' : 'Sign in'}</button></form><p>${reg ? 'Already have an account?' : 'New here?'} <button class="bare on" data-act="${reg ? 'login' : 'register'}">${reg ? 'Sign in' : 'Register'}</button></p>${reg ? '' : '<p class="small soft">Forgot your password? Ask an admin in game to reset it.</p>'}`);
}
async function showCart() {
  await loadProducts();
  const lines = cart.map(i => ({ ...products.find(p => p.id === i.id), qty: i.qty }));
  if (!lines.length) return open('Your cart', '<p>Your cart is empty.</p><a class="btn go" href="#store" data-act="close">Go to the store</a>');
  const old = $('#c-player')?.value;
  open('Your cart', `<ul class="cart">${lines.map(p => `<li><span class="pic" ${tone(p.art)}>${Art.pic(p.art)}</span><div><strong>${esc(p.name)}</strong><div class="soft">${money(p.price)}</div></div><div class="qty"><button data-act="qty" data-id="${p.id}" data-n="-1" aria-label="One fewer ${esc(p.name)}">−</button><span>${p.qty}</span><button data-act="qty" data-id="${p.id}" data-n="1" aria-label="One more ${esc(p.name)}" ${p.qty > 19 ? 'disabled' : ''}>+</button></div></li>`).join('')}</ul>
    <p class="sum"><span>Total</span><span class="price">${money(lines.reduce((a, p) => a + p.price * p.qty, 0))}</span></p>
    <form data-form="checkout"><label>Minecraft username that gets the items<input id="c-player" name="player" value="${esc(old ?? site.me?.name ?? '')}" autocapitalize="none" spellcheck="false" maxlength="17" required></label><p class="err" role="alert"></p><button class="go">${site.payments ? 'Continue to payment' : 'Place test order'}</button><p class="small soft">${site.payments ? 'You pay on Tebex, which handles the payment and your receipt.' : "Payments aren't connected yet, so this charges nothing and delivers nothing."}</p></form>`);
}
function productForm(p = { category: 'Cosmetics', name: '', about: '', perks: '', price: 0, art: 'chest', tebex_id: '', hidden: 0 }) {
  open(p.id ? 'Edit product' : 'Add a product', `<form data-form="product" data-id="${p.id || ''}"><label>Name<input id="p-name" name="name" value="${esc(p.name)}" maxlength="60" required></label><div class="fields"><label>Category<input id="p-cat" name="category" value="${esc(p.category)}" maxlength="30" required></label><label>Price in ${esc(site.settings.currency)}<input id="p-price" name="price" type="number" min="0" max="10000" step="0.01" value="${(p.price / 100).toFixed(2)}" required></label></div><label>Description<textarea id="p-about" name="about" maxlength="300" style="min-height:80px" required>${esc(p.about)}</textarea></label><label>Perks, one on each line<textarea id="p-perks" name="perks" maxlength="1000" style="min-height:90px">${esc(p.perks)}</textarea></label><div class="fields"><label>Picture<select id="p-art" name="art">${Art.names.map(n => `<option ${n === p.art ? 'selected' : ''} value="${n}">${/^tower/.test(n) ? 'Rank outfit ' + n.slice(5) : n[0].toUpperCase() + n.slice(1)}</option>`).join('')}</select></label><label>Tebex package ID<input id="p-tebex" name="tebex_id" value="${esc(p.tebex_id)}" maxlength="60"></label></div><p class="small soft">Once a product is linked, its price comes from Tebex.</p><label class="check"><input id="p-hidden" type="checkbox" name="hidden" ${p.hidden ? 'checked' : ''}>Hide from the store</label><p class="err" role="alert"></p><div class="row"><button class="go">Save</button>${p.id ? `<button type="button" class="push" data-act="delProduct" data-id="${p.id}">Delete</button>` : ''}</div></form>`);
}

// ---------- actions
const findPost = id => view.data.posts.find(p => p.id === +id);
const done = async (msg) => { dlg.close(); await show(); if (msg) toast(msg); };
const acts = {
  join() { const s = site.settings; open('Join the server', `<ol class="steps"><li>Open Minecraft and choose Multiplayer.</li><li>Choose Add Server and paste this address: <strong>${esc(s.ip)}</strong></li><li>Save it, pick ${esc(s.name)} from the list and join.</li></ol><button class="go" data-act="copy">Copy the IP</button>`); },
  skip: () => main.focus(), retry: () => show(), login: () => auth('login'), register: () => auth('register'), close: () => dlg.close(), cart: showCart,
  async copy() { const t = site.settings.ip; try { await navigator.clipboard.writeText(t); toast(`Copied ${t}`); } catch { getSelection().selectAllChildren($('#ip')); toast('Press Ctrl+C or hold to copy the IP'); } },
  page: e => { view.q.page = +e.dataset.n; return show(true); },
  cat: async e => { view.q.cat = e.dataset.k; await show(); $('.cats [aria-pressed=true]')?.focus(); },
  tab: e => { view.q.tab = e.dataset.k; return show(); },
  async like(e) { if (!site.me) return auth('login'); await api('POST', `/posts/${e.dataset.id}/like`); await show(); $(`[data-act=like][data-id="${e.dataset.id}"]`)?.focus(); },
  quote(e) { const p = findPost(e.dataset.id), a = $('textarea', $('[data-form=reply]')); a.value += (a.value ? '\n\n' : '') + `**${p.author}** wrote:\n` + p.body.replace(/^>.*\n?/gm, '').trim().split('\n').map(l => '> ' + l).join('\n') + '\n\n'; a.dispatchEvent(new Event('input', { bubbles: true })); a.focus(); },
  edit(e) { const p = findPost(e.dataset.id); open('Edit post', `<form data-form="edit" data-id="${p.id}"><label>Post<textarea id="e-body" name="body" maxlength="10000" style="min-height:220px" required>${esc(p.body)}</textarea></label><p class="err" role="alert"></p><button class="go">Save changes</button></form>`); },
  del(e) { const p = findPost(e.dataset.id); open(p.first ? 'Delete this thread?' : 'Delete this post?', `<p>${p.first ? 'The whole thread and its replies will be gone for good.' : 'It will be gone for good.'}</p><div class="row"><button class="go" data-act="delYes" data-id="${p.id}">Delete</button><button data-act="close">Keep it</button></div>`); },
  async delYes(e) { const slug = view.data.thread.slug, r = await api('DELETE', '/posts/' + e.dataset.id); if (r.gone) { dlg.close(); go('b-' + slug); toast('Thread deleted'); } else await done('Post deleted'); },
  report(e) { open('Report this post', `<form data-form="report" data-id="${e.dataset.id}"><label>What's wrong with it?<textarea id="r-reason" name="reason" maxlength="300" style="min-height:100px" required></textarea></label><p class="err" role="alert"></p><button class="go">Send to staff</button></form>`); },
  async flag(e) { const k = e.dataset.k; await api('PATCH', '/threads/' + view.data.thread.id, { [k]: !view.data.thread[k] }); await show(); },
  add(e) { const id = +e.dataset.id, i = cart.find(x => x.id === id); if (i) { if (i.qty > 19) return toast('You can buy up to 20 at once'); i.qty++; } else cart.push({ id, qty: 1 }); saveCart(); const p = products.find(x => x.id === id); e.textContent = `Add another (${i ? i.qty : 1})`; const sum = $('#cart-sum'); if (sum) sum.innerHTML = cartLine(cart.reduce((a, x) => a + x.qty, 0), cart.reduce((a, x) => a + x.qty * (products.find(p => p.id === x.id)?.price || 0), 0)); toast(`${p.name} is in your cart`); },
  async qty(e) { const i = cart.find(x => x.id === +e.dataset.id); i.qty += +e.dataset.n; if (i.qty < 1) cart.splice(cart.indexOf(i), 1); saveCart(); await showCart(); $(`[data-act=qty][data-id="${e.dataset.id}"][data-n="${e.dataset.n}"]`, dlg)?.focus(); if (/^#?(store|home)?$/.test(location.hash)) show(); },
  async logout() { await api('POST', '/logout'); go('home'); },
  async closeReport(e) { await api('POST', '/admin/reports/' + e.dataset.id); await show(); },
  async ban(e) { await api('PATCH', '/admin/users/' + e.dataset.id, { banned: e.dataset.v === '1' }); await show(); },
  reset(e) { open('Reset password?', `<p>${esc(e.dataset.name)} will be signed out and will need the new password you get next.</p><div class="row"><button class="go" data-act="resetYes" data-id="${e.dataset.id}">Reset password</button><button data-act="close">Cancel</button></div>`); },
  async resetYes(e) { const { password } = await api('PATCH', '/admin/users/' + e.dataset.id, { reset: true }); open('New password', `<p>Give this to the player and ask them to change it. It won't be shown again.</p><p class="note"><strong>${esc(password)}</strong></p>`); },
  product: e => productForm(e.dataset.id ? view.data.products.find(p => p.id === +e.dataset.id) : undefined),
  async delProduct(e) { if (!e.dataset.sure) { e.dataset.sure = 1; e.textContent = 'Really delete?'; return; } await api('DELETE', '/admin/products/' + e.dataset.id); await done('Product deleted'); },
};
const changes = {
  sort: e => { view.q = { page: 1, sort: e.value }; return show(); },
  async move(e) { await api('PATCH', '/threads/' + view.data.thread.id, { board: e.value }); await show(); toast('Thread moved'); },
  async role(e) { await api('PATCH', '/admin/users/' + e.dataset.id, { role: e.value }); await show(); toast('Role changed'); },
};
const drop = (...ids) => { ids.forEach(i => delete drafts[i]); keep(); };
const forms = {
  search(d) { view.next = { text: d.q.trim() }; if (location.hash === '#search') { view.q = view.next; show(); } else go('search'); },
  find(d) { view.q.find = d.q; return show(); },
  async login(d) { await api('POST', '/login', d); await done(); },
  async register(d) { await api('POST', '/register', d); await done(`Welcome, ${d.name}`); },
  async thread(d) { const { id } = await api('POST', '/threads', d); drop('new-title', 'new-body'); go('t-' + id); },
  async reply(d) { const t = view.data.thread.id, { id } = await api('POST', '/posts', { thread: t, body: d.body }); drop('reply-' + t); view.q.page = 'last'; await show(); $('#p' + id)?.scrollIntoView({ block: 'center' }); },
  async edit(d, f) { await api('PATCH', '/posts/' + f.dataset.id, d); await done('Post saved'); },
  async report(d, f) { await api('POST', `/posts/${f.dataset.id}/report`, d); await done('Sent to staff. Thank you.'); },
  async bio(d) { await api('PATCH', '/me', d); await done('Saved'); },
  async password(d) { await api('PATCH', '/me', d); await done('Password changed'); },
  async settings(d) { await api('PATCH', '/admin/settings', d); await done('Settings saved'); },
  async product(d, f) { const b = { ...d, price: Math.round(d.price * 100), hidden: !!d.hidden }; await api(f.dataset.id ? 'PATCH' : 'POST', '/admin/products' + (f.dataset.id ? '/' + f.dataset.id : ''), b); await done('Product saved'); },
  async checkout(d) {
    const r = await api('POST', '/orders', { player: d.player, items: cart });
    if (r.url) { location.href = r.url; return; }
    cart = []; saveCart(); show(); open('Test order placed', `<p>Order ${r.order} for ${esc(d.player)} is saved${site.me ? ' in your account' : ''}. Nothing was charged.</p><button class="go" data-act="close">Done</button>`);
  },
};
document.addEventListener('click', async ev => {
  const e = ev.target.closest('[data-act]'); if (!e) return;
  if (e.dataset.act === 'skip') ev.preventDefault();
  try { await acts[e.dataset.act](e); } catch (x) { const m = dlg.open && $('.err', dlg); m ? m.textContent = x.message : toast(x.message); }
});
document.addEventListener('change', async ev => { const f = changes[ev.target.dataset.on]; if (f) try { await f(ev.target); } catch (x) { toast(x.message); show(); } });
document.addEventListener('input', ev => { if (isDraft(ev.target.id)) { drafts[ev.target.id] = ev.target.value; keep(); } });
document.addEventListener('submit', async ev => {
  ev.preventDefault();
  const f = ev.target, err = $('.err', f), b = $('button:not([type=button])', f);
  if (err) err.textContent = ''; b.disabled = true;
  try { await forms[f.dataset.form](Object.fromEntries(new FormData(f)), f); } catch (x) { err ? err.textContent = x.message : toast(x.message); }
  b.disabled = false;
});
dlg.addEventListener('click', e => { if (e.target === dlg) dlg.close(); });
addEventListener('hashchange', () => { if (dlg.open) dlg.close(); show(); });
window.SmApp = { show };
DEMO ? DEMO.start(show) : show(true);
}
