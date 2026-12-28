const test = require('node:test'), assert = require('node:assert'), http = require('node:http'), net = require('node:net'), { spawn } = require('node:child_process'), fs = require('node:fs'), os = require('node:os'), path = require('node:path');
const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'site-'));
const kids = [];
test.after(() => { kids.forEach(k => k.kill()); fs.rmSync(dir, { recursive: true, force: true }); });
async function boot(port, env = {}) {
  const k = spawn(process.execPath, [path.join(__dirname, '..', 'server.js')], { env: { ...process.env, PORT: port, SITE_URL: `http://localhost:${port}`, DB_FILE: path.join(dir, port + '.db'), TRUST_PROXY: '1', TEBEX_PUBLIC_TOKEN: '', TEBEX_PRIVATE_KEY: '', ...env }, stdio: ['ignore', 'pipe', 'inherit'] });
  kids.push(k); await new Promise(r => k.stdout.once('data', r));
  let n = 0;
  return () => { // one visitor with their own cookie and address
    let cookie = ''; const ip = '10.0.0.' + ++n;
    return async (method, p, body, headers = {}) => {
      const r = await fetch(`http://localhost:${port}/api${p}`, { method, headers: { 'Content-Type': 'application/json', 'X-Forwarded-For': ip, cookie, ...headers }, body: method === 'GET' ? undefined : typeof body === 'string' ? body : JSON.stringify(body || {}) });
      const c = r.headers.get('set-cookie'); if (c) cookie = c.split(';')[0];
      return { status: r.status, cookie: c, ...(await r.json()) };
    };
  };
}
test('forums, permissions and test orders', async () => {
  const visitor = await boot(4801), owner = visitor(), ann = visitor(), bob = visitor(), guest = visitor();
  assert.equal((await guest('GET', '/site')).fresh, true);
  const reg = await owner('POST', '/register', { name: 'Boss', password: 'longenough1' });
  assert.equal(reg.me.role, 'owner'); assert.match(reg.cookie, /HttpOnly; SameSite=Lax/);
  assert.equal((await ann('POST', '/register', { name: 'Ann_1', password: 'longenough1' })).me.role, 'player');
  assert.equal((await guest('POST', '/register', { name: 'ann_1', password: 'longenough1' })).status, 409);
  await bob('POST', '/register', { name: 'Bob', password: 'longenough1' });
  assert.equal((await guest('POST', '/threads', { board: 'general', title: 'Hello', body: 'x' })).status, 401);
  assert.equal((await ann('POST', '/threads', { board: 'announcements', title: 'Hello', body: 'x' })).status, 403);
  assert.equal((await ann('POST', '/threads', { board: 'general', title: 'Hello there', body: 'x' }, { 'Sec-Fetch-Site': 'cross-site' })).status, 403);
  assert.equal((await ann('POST', '/threads', 'a=1', { 'Content-Type': 'text/plain' })).status, 403);

  const t = (await ann('POST', '/threads', { board: 'general', title: 'Hello there', body: 'first post 100%' })).id;
  const reply = (await bob('POST', '/posts', { thread: t, body: 'hi' })).id;
  assert.equal((await ann('PATCH', '/posts/' + reply, { body: 'no' })).status, 403);
  assert.equal((await ann('PATCH', '/threads/' + t, { pinned: true })).status, 403);
  const first = (await guest('GET', '/threads/' + t)).posts[0];
  assert.equal((await ann('DELETE', '/posts/' + first.id)).status, 403, 'thread with replies');
  await bob('POST', `/posts/${first.id}/like`);
  assert.equal((await bob('GET', '/threads/' + t)).posts[0].liked, 1);
  assert.equal((await guest('GET', '/search?q=100%25')).threads.length, 1);
  assert.equal((await guest('GET', '/search?q=%25%25')).threads.length, 0);
  await owner('PATCH', '/threads/' + t, { locked: true });
  assert.equal((await bob('POST', '/posts', { thread: t, body: 'late' })).status, 403);
  assert.equal((await bob('DELETE', '/posts/' + reply)).status, 403);

  // Appeals are private to the author and staff everywhere they could leak.
  const a = (await ann('POST', '/threads', { board: 'appeals', title: 'Secret appeal', body: 'please unban' })).id;
  const ap = (await ann('GET', '/threads/' + a)).posts[0].id, annId = (await ann('GET', '/site')).me.id;
  assert.equal((await owner('GET', '/threads/' + a)).status, 200);
  assert.equal((await bob('GET', '/threads/' + a)).status, 404);
  assert.equal((await bob('POST', '/posts', { thread: a, body: 'hi' })).status, 404);
  assert.equal((await bob('POST', `/posts/${ap}/like`)).status, 404);
  assert.equal((await bob('GET', '/search?q=Secret')).threads.length, 0);
  assert.equal((await bob('GET', '/boards/appeals')).threads.length, 0);
  assert.ok(!JSON.stringify([await bob('GET', '/site'), await bob('GET', '/users/' + annId)]).includes('Secret'));

  // Staff rules
  const bobId = (await bob('GET', '/site')).me.id, ownerId = reg.me.id;
  assert.equal((await ann('GET', '/admin')).status, 403);
  await owner('PATCH', '/admin/users/' + bobId, { role: 'admin' });
  assert.equal((await bob('PATCH', '/admin/users/' + ownerId, { banned: true })).status, 403);
  assert.equal((await bob('PATCH', '/admin/users/' + annId, { role: 'admin' })).status, 403);
  assert.equal((await bob('PATCH', '/admin/users/' + annId, { role: 'constructor' })).status, 403);
  assert.equal((await owner('PATCH', '/admin/settings', { name: 'S', ip: 'x', tagline: 't', currency: 'USD', discord: 'javascript:alert(1)' })).status, 400);
  await bob('PATCH', '/admin/users/' + annId, { banned: true });
  assert.equal((await ann('POST', '/threads', { board: 'general', title: 'Hello again', body: 'x' })).status, 403);
  await ann('POST', `/posts/${first.id}/like`);
  const { password } = await bob('PATCH', '/admin/users/' + annId, { reset: true });
  assert.equal((await ann('GET', '/site')).me, null, 'reset signs out');
  assert.equal((await ann('POST', '/login', { name: 'Ann_1', password: 'longenough1' })).status, 401);
  assert.equal((await ann('POST', '/login', { name: 'ann_1', password })).status, 200);

  // Staff page, who's online, vote links
  const m = await guest('GET', '/members');
  assert.deepEqual(m.staff.map(x => x.name), ['Boss', 'Bob']); assert.ok(!JSON.stringify(m).includes('pass')); assert.ok(!m.top.some(x => x.name === 'Server'));
  assert.deepEqual((await guest('GET', '/site')).online.map(x => x.name), ['Boss', 'Bob']);
  assert.equal((await owner('PATCH', '/admin/settings', { name: 'S', ip: 'x', tagline: 't', currency: 'USD', votes: 'https://ok.com javascript:alert(1)' })).status, 400);
  assert.equal((await owner('PATCH', '/admin/settings', { name: 'S', ip: 'x', tagline: 't', currency: 'USD', votes: 'https://ok.com\nhttps://b.com' })).status, 200);
  assert.equal((await guest('GET', '/site')).settings.votes, 'https://ok.com\nhttps://b.com');
  assert.ok((await guest('GET', '/news')).news.length > 0);

  // Store: prices come from the server, never the browser.
  const { products } = await guest('GET', '/products');
  assert.ok(!('tebex_id' in products[0]));
  await bob('POST', '/orders', { player: 'Bob', items: [{ id: products[0].id, qty: 2, price: 1 }] });
  assert.equal((await bob('GET', '/orders')).orders[0].total, products[0].price * 2);
  for (const items of [[], [{ id: 1, qty: -1 }], [{ id: 1, qty: 1.5 }], [{ id: 999, qty: 1 }]]) assert.equal((await bob('POST', '/orders', { player: 'Bob', items })).status, 400);
  assert.equal((await guest('GET', '/orders')).status, 401);
  assert.equal((await guest('GET', '/constructor')).status, 404);
  let last; for (let i = 0; i < 11; i++) last = await guest('POST', '/login', { name: 'Boss', password: 'wrong' });
  assert.equal(last.status, 429);
  assert.equal((await fetch('http://localhost:4801/../server.js')).status, 404);
});
test('Tebex checkout and player count', async () => {
  const calls = [];
  const fake = http.createServer((q, s) => { let b = ''; q.on('data', d => b += d).on('end', () => { calls.push([q.method, q.url, b && JSON.parse(b), q.headers.authorization]); s.end(JSON.stringify({ data: q.method === 'GET' ? [{ id: 55, total_price: 12.34, currency: 'EUR' }] : { ident: 'bk', links: { checkout: 'https://pay.tebex.io/bk' } } })); }); }).listen(4803);
  const mc = net.createServer(s => s.once('data', () => { const j = Buffer.from(JSON.stringify({ players: { online: 7, max: 50 } })); s.write(Buffer.concat([Buffer.from([j.length + 2, 0, j.length]), j])); })).listen(4804);
  const visitor = await boot(4802, { TEBEX_API: 'http://localhost:4803', TEBEX_PUBLIC_TOKEN: 'pub', TEBEX_PRIVATE_KEY: 'priv' }), o = visitor();
  await o('POST', '/register', { name: 'Boss', password: 'longenough1' });
  assert.equal((await o('POST', '/orders', { player: 'Boss', items: [{ id: 1, qty: 1 }] })).status, 400, 'unlinked product');
  const p = (await o('GET', '/admin')).products[0];
  await o('PATCH', '/admin/products/1', { ...p, tebex_id: '55' });
  await new Promise(r => setTimeout(r, 200));
  assert.equal((await o('GET', '/products')).products[0].price, 1234);
  assert.equal((await o('GET', '/site')).settings.currency, 'EUR');
  calls.length = 0;
  assert.equal((await o('POST', '/orders', { player: 'Boss', items: [{ id: 1, qty: 2 }] })).url, 'https://pay.tebex.io/bk');
  assert.equal(calls[0][1], '/accounts/pub/baskets'); assert.equal(calls[0][2].username, 'Boss'); assert.equal(calls[0][2].ip_address, '10.0.0.1'); assert.match(calls[0][3], /^Basic /);
  assert.deepEqual([calls[1][1], calls[1][2]], ['/baskets/bk/packages', { package_id: '55', quantity: 2 }]);
  await o('PATCH', '/admin/settings', { name: 'S', ip: 'localhost:4804', tagline: 't', currency: 'EUR' });
  assert.equal((await o('GET', '/status')).players.online, 7);
  fake.close(); fake.closeAllConnections(); mc.close();
});
