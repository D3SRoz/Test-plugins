// SMSMCraft forums and store. Needs Node 22.13 or newer and nothing else: npm install is not required.
const http = require('node:http'), fs = require('node:fs'), path = require('node:path'), net = require('node:net'), dns = require('node:dns').promises, crypto = require('node:crypto');
const { DatabaseSync } = require('node:sqlite');
const { create } = require('./public/core.js');

const envFile = path.join(__dirname, '.env');
if (fs.existsSync(envFile)) process.loadEnvFile(envFile);
const E = process.env;
const PORT = Number(E.PORT || 3000);
const SITE = (E.SITE_URL || `http://localhost:${PORT}`).replace(/\/$/, '');
const TEBEX = (E.TEBEX_API || 'https://headless.tebex.io/api').replace(/\/$/, '');
const TOKEN = E.TEBEX_PUBLIC_TOKEN || '', SECRET = E.TEBEX_PRIVATE_KEY || '';

const file = E.DB_FILE || path.join(__dirname, 'data', 'site.db');
fs.mkdirSync(path.dirname(file), { recursive: true });
const sql = new DatabaseSync(file);
sql.exec('PRAGMA journal_mode=WAL; PRAGMA synchronous=NORMAL;');
const cache = new Map();
const prep = q => cache.get(q) || (cache.set(q, sql.prepare(q)), cache.get(q));
const db = {
  exec: q => sql.exec(q),
  all: (q, p = []) => prep(q).all(...p),
  get: (q, p = []) => prep(q).get(...p),
  run: (q, p = []) => { const r = prep(q).run(...p); return { id: Number(r.lastInsertRowid), changes: Number(r.changes) }; },
};
const core = create(db, {
  token: () => crypto.randomBytes(32).toString('base64url'),
  digest: t => crypto.createHash('sha256').update(t).digest('hex'),
  hash(p) { const salt = crypto.randomBytes(16); return salt.toString('hex') + ':' + crypto.scryptSync(p, salt, 32).toString('hex'); },
  verify(p, stored) { const [s, h] = stored.split(':'); return crypto.timingSafeEqual(crypto.scryptSync(p, Buffer.from(s, 'hex'), 32), Buffer.from(h, 'hex')); },
});

// --- limits per visitor: [how many, in how many minutes]
const LIMITS = { login: [10, 15], register: [5, 60], checkout: [15, 15], write: [40, 10] };
const hits = new Map();
setInterval(() => { const t = Date.now(); for (const [k, v] of hits) if (v.until < t) hits.delete(k); }, 6e4).unref();
function limit(kind, ip) {
  const [max, mins] = LIMITS[kind], k = kind + ip, t = Date.now();
  let h = hits.get(k);
  if (!h || h.until < t) hits.set(k, h = { n: 0, until: t + mins * 6e4 });
  if (++h.n > max) throw new core.ApiError(429, 'Too many tries. Wait a few minutes and try again.');
}

// --- Tebex takes the payment and runs the commands on the Minecraft server.
async function tebex(method, url, body, auth) {
  const headers = { Accept: 'application/json', 'Content-Type': 'application/json' };
  if (auth && SECRET) headers.Authorization = 'Basic ' + Buffer.from(`${TOKEN}:${SECRET}`).toString('base64');
  const r = await fetch(TEBEX + url, { method, headers, body: body && JSON.stringify(body), signal: AbortSignal.timeout(15000) });
  const j = await r.json().catch(() => ({}));
  if (!r.ok) { console.error('Tebex', method, url.replace(TOKEN, '***'), r.status, JSON.stringify(j).slice(0, 400)); throw new core.ApiError(502, "The payment page didn't open. Nothing was charged. Try again in a minute."); }
  return j.data;
}
// The price a player sees must be the price Tebex charges, so Tebex's price wins for linked items.
async function syncPrices() {
  if (!TOKEN) return;
  try {
    const list = await tebex('GET', `/accounts/${TOKEN}/packages`);
    for (const p of list) {
      const cents = Math.round(Number(p.total_price) * 100);
      if (Number.isFinite(cents)) for (const id of [p.id, p.ident]) if (id) db.run('UPDATE products SET price=? WHERE tebex_id=?', [cents, String(id)]);
    }
    if (list[0]?.currency) db.run("UPDATE settings SET value=? WHERE key='currency'", [list[0].currency]);
  } catch (e) { console.error('Could not read prices from Tebex:', e.message); }
}
async function checkout(body, user, ip) {
  const cart = core.priceCart(body);
  if (!TOKEN) return { order: core.saveOrder(cart, user, 'test') };
  const missing = cart.items.find(i => !i.tebex_id);
  if (missing) throw new core.ApiError(400, `${missing.name} isn't ready to buy yet. Remove it to carry on.`);
  const basket = await tebex('POST', `/accounts/${TOKEN}/baskets`, {
    username: cart.player, complete_url: `${SITE}/#thanks`, cancel_url: `${SITE}/#store`, complete_auto_redirect: true,
    ...(SECRET && net.isIP(ip) ? { ip_address: ip } : {}),
  }, true);
  let latest = basket;
  for (const i of cart.items) latest = await tebex('POST', `/baskets/${encodeURIComponent(basket.ident)}/packages`, { package_id: i.tebex_id, quantity: i.qty }, true);
  const url = latest?.links?.checkout || basket.links?.checkout;
  if (!/^https:\/\//.test(url || '')) throw new core.ApiError(502, "The payment page didn't open. Nothing was charged.");
  core.saveOrder(cart, user, 'sent');
  return { url };
}

// --- asks the Minecraft server for its player count (Server List Ping)
const varint = n => { const o = []; do { let b = n & 127; n >>>= 7; if (n) b |= 128; o.push(b); } while (n); return Buffer.from(o); };
const packet = (...parts) => { const b = Buffer.concat(parts); return Buffer.concat([varint(b.length), b]); };
function readVarint(buf, at) { let v = 0, s = 0, b; do { if (at >= buf.length) return null; b = buf[at++]; v |= (b & 127) << s; s += 7; } while (b & 128 && s < 35); return [v, at]; }
async function ping(address) {
  let [, host, port] = address.match(/^([^:\s]+)(?::(\d+))?$/) || [];
  if (!host || !(host.includes('.') || host === 'localhost')) return null;
  if (!port && !net.isIP(host)) { try { const [r] = await dns.resolveSrv('_minecraft._tcp.' + host); if (r) { host = r.name; port = r.port; } } catch {} }
  port = Number(port || 25565);
  return new Promise(done => {
    let buf = Buffer.alloc(0);
    const s = net.connect({ host, port }), end = v => { clearTimeout(timer); s.destroy(); done(v); };
    const timer = setTimeout(() => end(null), 4000);
    s.on('error', () => end(null)).on('close', () => end(null)).on('connect', () => {
      const h = Buffer.from(host), p = Buffer.alloc(2); p.writeUInt16BE(port);
      s.write(Buffer.concat([packet(varint(0), varint(767), varint(h.length), h, p, varint(1)), packet(varint(0))]));
    }).on('data', d => {
      buf = Buffer.concat([buf, d]);
      if (buf.length > 1e6) return end(null);
      const len = readVarint(buf, 0); if (!len || buf.length < len[1] + len[0]) return;
      try {
        const id = readVarint(buf, len[1]), str = readVarint(buf, id[1]);
        const { players } = JSON.parse(buf.subarray(str[1], str[1] + str[0]));
        end({ online: Number(players.online) || 0, max: Number(players.max) || 0 });
      } catch { end(null); }
    });
  });
}
let status = { at: 0, ip: '', wait: null };
function serverStatus() {
  const { ip } = core.settings();
  if (status.ip !== ip || Date.now() - status.at > 6e4) status = { at: Date.now(), ip, wait: ping(ip) };
  return status.wait;
}

// --- web server
const MIME = { '.html': 'text/html; charset=utf-8', '.js': 'text/javascript; charset=utf-8', '.css': 'text/css; charset=utf-8' };
const FILES = new Map(fs.readdirSync(path.join(__dirname, 'public')).filter(f => MIME[path.extname(f)]).map(f => ['/' + f, path.join(__dirname, 'public', f)]));
const HEADERS = {
  'Content-Security-Policy': "default-src 'self'; style-src 'self' 'unsafe-inline' https://fonts.googleapis.com; font-src https://fonts.gstatic.com; img-src 'self' data:; frame-ancestors 'none'; base-uri 'none'; form-action 'self'",
  'X-Content-Type-Options': 'nosniff', 'Referrer-Policy': 'strict-origin-when-cross-origin',
};
function readBody(req) {
  return new Promise((ok, no) => {
    const parts = []; let n = 0;
    req.on('data', d => { n += d.length; if (n > 65536) { no(new core.ApiError(413, 'That is too long.')); req.resume(); } else parts.push(d); })
      .on('error', no).on('end', () => { try { ok(n ? JSON.parse(Buffer.concat(parts)) : {}); } catch { no(new core.ApiError(400, 'Bad request.')); } });
  });
}
async function api(req, res, url) {
  const send = (code, data) => { res.writeHead(code, { ...HEADERS, 'Content-Type': 'application/json', 'Cache-Control': 'no-store' }); res.end(JSON.stringify(data)); };
  try {
    const p = url.pathname.slice(4), m = req.method;
    const ip = (E.TRUST_PROXY === '1' && String(req.headers['x-forwarded-for'] || '').split(',').pop().trim()) || req.socket.remoteAddress.replace(/^::ffff:/, '');
    const token = /(?:^|;\s*)sid=([\w-]+)/.exec(req.headers.cookie || '')?.[1] || '';
    const setToken = t => res.setHeader('Set-Cookie', `sid=${t}; Path=/; HttpOnly; SameSite=Lax; Max-Age=${t ? 2592000 : 0}${SITE.startsWith('https') ? '; Secure' : ''}`);
    let body;
    if (m !== 'GET') {
      // Another website can't send JSON here with a visitor's cookie.
      if (!/^application\/json/.test(req.headers['content-type'] || '') || (req.headers['sec-fetch-site'] && req.headers['sec-fetch-site'] !== 'same-origin')) throw new core.ApiError(403, 'Bad request.');
      limit({ '/login': 'login', '/register': 'register', '/orders': 'checkout' }[p] || 'write', ip);
      body = await readBody(req);
    }
    if (m === 'GET' && p === '/status') return send(200, { players: await serverStatus() });
    if (m === 'POST' && p === '/orders') return send(200, await checkout(body && typeof body === 'object' ? body : {}, core.userFor(token), ip));
    const out = core.handle(m, p, Object.fromEntries(url.searchParams), body, { token, setToken });
    if (p === '/site') out.payments = !!TOKEN;
    if (p.startsWith('/admin/products')) syncPrices();
    send(200, out);
  } catch (e) {
    if (!e.status) console.error(e);
    if (!res.headersSent) send(e.status || 500, { error: e.status ? e.message : 'Something went wrong on our side. Try again.' });
  }
}
const server = http.createServer((req, res) => {
  let url; try { url = new URL(req.url, 'http://x'); } catch { res.writeHead(400).end(); return; }
  if (url.pathname.startsWith('/api/')) return void api(req, res, url);
  const f = FILES.get(url.pathname === '/' ? '/index.html' : url.pathname);
  if (!f || !['GET', 'HEAD'].includes(req.method)) { res.writeHead(404, HEADERS).end('Not found'); return; }
  res.writeHead(200, { ...HEADERS, 'Content-Type': MIME[path.extname(f)], 'Cache-Control': 'no-cache' });
  req.method === 'HEAD' ? res.end() : fs.createReadStream(f).pipe(res);
});
syncPrices(); setInterval(syncPrices, 6e5).unref();
server.listen(PORT, () => {
  console.log(`Site running at http://localhost:${PORT}`);
  if (!db.get("SELECT 1 x FROM users WHERE role='owner'")) console.log('Register now: the first account becomes the owner.');
  console.log(TOKEN ? 'Tebex payments are on.' : 'No Tebex token yet, so the store takes test orders only.');
});
