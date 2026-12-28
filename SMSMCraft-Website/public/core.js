// All forum and store rules live here. server.js runs it on SQLite; the preview runs the same file in the browser.
// db = { all(sql, params), get(sql, params), run(sql, params) -> { id, changes }, exec(sql) }
(function (root) {
const LEVEL = { player: 1, mod: 2, admin: 3, owner: 4 };
const PAGE = 20, POSTS = 15, DAY = 864e5;

const SCHEMA = `
CREATE TABLE IF NOT EXISTS settings(key TEXT PRIMARY KEY, value TEXT NOT NULL);
CREATE TABLE IF NOT EXISTS users(id INTEGER PRIMARY KEY, name TEXT NOT NULL UNIQUE COLLATE NOCASE, pass TEXT NOT NULL,
  role TEXT NOT NULL DEFAULT 'player', banned INTEGER NOT NULL DEFAULT 0, bio TEXT NOT NULL DEFAULT '', created INTEGER NOT NULL, seen INTEGER NOT NULL DEFAULT 0);
CREATE TABLE IF NOT EXISTS sessions(token TEXT PRIMARY KEY, user_id INTEGER NOT NULL, expires INTEGER NOT NULL);
CREATE TABLE IF NOT EXISTS boards(id INTEGER PRIMARY KEY, slug TEXT NOT NULL UNIQUE, grp TEXT NOT NULL, name TEXT NOT NULL,
  about TEXT NOT NULL, staff_only INTEGER NOT NULL DEFAULT 0, private INTEGER NOT NULL DEFAULT 0, pos INTEGER NOT NULL);
CREATE TABLE IF NOT EXISTS threads(id INTEGER PRIMARY KEY, board_id INTEGER NOT NULL, user_id INTEGER NOT NULL, title TEXT NOT NULL,
  pinned INTEGER NOT NULL DEFAULT 0, locked INTEGER NOT NULL DEFAULT 0, views INTEGER NOT NULL DEFAULT 0, created INTEGER NOT NULL, bumped INTEGER NOT NULL);
CREATE TABLE IF NOT EXISTS posts(id INTEGER PRIMARY KEY, thread_id INTEGER NOT NULL, user_id INTEGER NOT NULL, body TEXT NOT NULL,
  created INTEGER NOT NULL, edited INTEGER);
CREATE TABLE IF NOT EXISTS likes(post_id INTEGER NOT NULL, user_id INTEGER NOT NULL, PRIMARY KEY(post_id, user_id));
CREATE TABLE IF NOT EXISTS reports(id INTEGER PRIMARY KEY, post_id INTEGER NOT NULL, user_id INTEGER NOT NULL, reason TEXT NOT NULL,
  created INTEGER NOT NULL, closed INTEGER NOT NULL DEFAULT 0);
CREATE TABLE IF NOT EXISTS products(id INTEGER PRIMARY KEY, category TEXT NOT NULL, name TEXT NOT NULL, about TEXT NOT NULL,
  perks TEXT NOT NULL DEFAULT '', price INTEGER NOT NULL, art TEXT NOT NULL DEFAULT 'chest', tebex_id TEXT NOT NULL DEFAULT '',
  hidden INTEGER NOT NULL DEFAULT 0, pos INTEGER NOT NULL DEFAULT 0);
CREATE TABLE IF NOT EXISTS orders(id INTEGER PRIMARY KEY, user_id INTEGER, player TEXT NOT NULL, items TEXT NOT NULL,
  total INTEGER NOT NULL, currency TEXT NOT NULL, status TEXT NOT NULL, created INTEGER NOT NULL);
CREATE INDEX IF NOT EXISTS i_threads ON threads(board_id, pinned, bumped);
CREATE INDEX IF NOT EXISTS i_posts ON posts(thread_id, id);
CREATE INDEX IF NOT EXISTS i_posts_user ON posts(user_id);
`;

const SETTINGS = { name: 'SMSMCraft', ip: 'SMSMCraft.com', tagline: 'Build something with us. Talk about it here, then log in and play.', discord: '', currency: 'USD', votes: '', about: 'SMSMCraft is a Minecraft community for people who like to build, explore and hang out. Hop on, say hello and find a spot to call your own.' };

const BOARDS = [
  ['announcements', 'Server', 'Announcements', 'Updates, events and maintenance from staff.', 1, 0],
  ['rules', 'Server', 'Rules and guides', 'How things work here. Read before you join.', 1, 0],
  ['general', 'Community', 'General chat', 'Anything about the server or the game.', 0, 0],
  ['introductions', 'Community', 'Introductions', 'New here? Say hello.', 0, 0],
  ['builds', 'Community', 'Build showcase', 'Bases, farms, towns and works in progress.', 0, 0],
  ['trading', 'Community', 'Trading post', 'Offer items or find a builder.', 0, 0],
  ['suggestions', 'Help', 'Suggestions', 'Ideas for making the server better.', 0, 0],
  ['bugs', 'Help', 'Bug reports', 'Something broken? Tell us how to repeat it.', 0, 0],
  ['appeals', 'Help', 'Ban appeals', 'Private: only you and staff can read your thread.', 0, 1],
];

const PRODUCTS = [
  ['Ranks', 'Settler', 'A first step up, with a tag beside your name.', 'Settler chat tag\nGreen name colour\nUse /hat with any block', 499, 'tower1'],
  ['Ranks', 'Ranger', 'More ways to stand out around spawn.', 'Everything in Settler\nBlue name colour\nLeaf particle trail\nSit on stairs with /sit', 999, 'tower2'],
  ['Ranks', 'Warden', 'The full set of looks, plus a spot on the spawn wall.', 'Everything in Ranger\nRed name colour\nAll particle trails\nYour name on the spawn wall', 1999, 'tower3'],
  ['Cosmetics', 'Petal trail', 'Pink petals drift behind you as you walk.', '', 299, 'petal'],
  ['Cosmetics', 'Ember trail', 'Sparks follow your steps. Nothing catches fire.', '', 299, 'ember'],
  ['Cosmetics', 'Fox companion', 'A small fox that follows you. It cannot fight or carry items.', '', 599, 'fox'],
  ['Cosmetics', 'Mushroom hat', 'A red cap to wear over any helmet.', '', 199, 'mushroom'],
  ['For everyone', 'Spawn fireworks', 'A five-minute show at spawn for everyone online.', '', 399, 'rocket'],
  ['For everyone', 'Party hour', 'Music, games and confetti at spawn for the whole server.', '', 799, 'cake'],
];

const WELCOME = `Welcome to the SMSMCraft forums.

**New here?** Read the rules, then post in Introductions so people know who you are.

**Need help?** Bug reports and ban appeals each have a board under Help. Ban appeals are private between you and staff.

**Want to support the server?** Everything in the store is cosmetic or shared with everyone online. Nothing sold here makes a player stronger.`;
const RULES = `**1. Be decent.** No harassment, hate speech or spam, in chat or here.

**2. Do not grief or steal.** If you did not build it, ask first.

**3. Play fair.** No hacked clients, x-ray or duplication exploits.

**4. Keep it suitable for all ages.** That includes builds, skins and signs.

**5. Listen to staff.** If you disagree with a decision, open a thread in Ban appeals.`;

class ApiError extends Error { constructor(status, msg) { super(msg); this.status = status; } }
const fail = (status, msg) => { throw new ApiError(status, msg); };
const text = (v, min, max, label) => {
  const s = typeof v === 'string' ? v.trim() : '';
  if (s.length < min) fail(400, min === 1 ? `${label} can't be empty.` : `${label} needs at least ${min} characters.`);
  if (s.length > max) fail(400, `${label} can be at most ${max} characters.`);
  return s;
};
const pageNo = v => Math.max(1, Math.min(1e6, parseInt(v, 10) || 1));

// deps: hash(password), verify(password, stored), token() -> random string, digest(token) -> string kept in the database
function create(db, deps) {
  const now = deps.now || Date.now;
  db.exec(SCHEMA);
  if (!db.all('PRAGMA table_info(users)').some(c => c.name === 'seen')) db.exec('ALTER TABLE users ADD COLUMN seen INTEGER NOT NULL DEFAULT 0');
  if (!db.get('SELECT 1 x FROM boards')) seed();

  function seed() {
    for (const [k, v] of Object.entries(SETTINGS)) db.run('INSERT INTO settings VALUES(?,?)', [k, v]);
    BOARDS.forEach((b, i) => db.run('INSERT INTO boards(slug,grp,name,about,staff_only,private,pos) VALUES(?,?,?,?,?,?,?)', [...b, i]));
    PRODUCTS.forEach((p, i) => db.run('INSERT INTO products(category,name,about,perks,price,art,pos) VALUES(?,?,?,?,?,?,?)', [...p, i]));
    const sys = db.run("INSERT INTO users(name,pass,role,created) VALUES('Server','!','admin',?)", [now()]).id;
    [['announcements', 'Welcome to the forums', WELCOME], ['rules', 'Server rules', RULES]].forEach(([b, t, body]) => {
      const id = addThread(db.get('SELECT id FROM boards WHERE slug=?', [b]).id, sys, t, body);
      db.run('UPDATE threads SET pinned=1, locked=1 WHERE id=?', [id]);
    });
  }
  function addThread(board, user, title, body, at = now()) {
    const id = db.run('INSERT INTO threads(board_id,user_id,title,created,bumped) VALUES(?,?,?,?,?)', [board, user, title, at, at]).id;
    db.run('INSERT INTO posts(thread_id,user_id,body,created) VALUES(?,?,?,?)', [id, user, body, at]);
    return id;
  }
  const settings = () => Object.assign({ ...SETTINGS }, Object.fromEntries(db.all('SELECT key,value FROM settings').map(r => [r.key, r.value])));
  const lvl = u => (u ? LEVEL[u.role] : 0);
  const staff = u => lvl(u) >= 2;
  const need = (u, n = 1) => { if (!u) fail(401, 'Sign in first.'); if (u.banned) fail(403, 'This account is suspended.'); if (lvl(u) < n) fail(403, "You don't have permission to do that."); };
  // Private boards: a thread is visible to its author and to staff only.
  const see = u => (staff(u) ? '1=1' : `(b.private=0 OR t.user_id=${u ? Number(u.id) : -1})`);
  const pub = u => u && { id: u.id, name: u.name, role: u.role, banned: u.banned, bio: u.bio };

  function userFor(token) {
    if (!token) return null;
    const u = db.get('SELECT u.* FROM sessions s JOIN users u ON u.id=s.user_id WHERE s.token=? AND s.expires>?', [deps.digest(token), now()]) || null;
    if (u && now() - u.seen > 6e4) db.run('UPDATE users SET seen=? WHERE id=?', [now(), u.id]);
    return u;
  }
  function startSession(user, ctx) {
    const t = deps.token();
    db.run('DELETE FROM sessions WHERE expires<?', [now()]);
    db.run('INSERT INTO sessions VALUES(?,?,?)', [deps.digest(t), user.id, now() + 30 * DAY]);
    ctx.setToken(t);
    return { me: pub(user) };
  }
  function thread(id, u) {
    const t = db.get(`SELECT t.*, b.slug, b.name board, b.private, b.staff_only FROM threads t JOIN boards b ON b.id=t.board_id WHERE t.id=? AND ${see(u)}`, [id]);
    return t || fail(404, 'That thread does not exist, or is private.');
  }
  function post(id, u) {
    const p = db.get('SELECT p.*, x.role FROM posts p JOIN users x ON x.id=p.user_id WHERE p.id=?', [id]) || fail(404, 'That post is gone.');
    return { ...p, t: thread(p.thread_id, u) };
  }
  // Staff may act on their own posts and on those of people below them.
  const canTouch = (u, authorId, authorRole) => u.id === authorId || (staff(u) && lvl(u) > LEVEL[authorRole]);
  const LIST = `SELECT t.id,t.title,t.pinned,t.locked,t.views,t.created,t.bumped,t.user_id,a.name author,a.role,b.name board,b.slug,
    (SELECT COUNT(*)-1 FROM posts WHERE thread_id=t.id) replies,
    (SELECT x.name FROM posts p JOIN users x ON x.id=p.user_id WHERE p.thread_id=t.id ORDER BY p.id DESC LIMIT 1) last
    FROM threads t JOIN boards b ON b.id=t.board_id JOIN users a ON a.id=t.user_id`;

  function wipeThread(id) {
    db.run('DELETE FROM likes WHERE post_id IN (SELECT id FROM posts WHERE thread_id=?)', [id]);
    db.run('DELETE FROM reports WHERE post_id IN (SELECT id FROM posts WHERE thread_id=?)', [id]);
    db.run('DELETE FROM posts WHERE thread_id=?', [id]);
    db.run('DELETE FROM threads WHERE id=?', [id]);
  }

  function priceCart(body) {
    const player = typeof body.player === 'string' ? body.player.trim() : '';
    if (!/^\.?[A-Za-z0-9_]{3,16}$/.test(player)) fail(400, 'Enter the Minecraft username that should receive this.');
    if (!Array.isArray(body.items) || !body.items.length || body.items.length > 30) fail(400, 'Your cart is empty.');
    const seen = new Set();
    const items = body.items.map(i => {
      const p = db.get('SELECT * FROM products WHERE id=? AND hidden=0', [Number(i && i.id) || 0]) || fail(400, 'Something in your cart is no longer sold.');
      if (seen.has(p.id)) fail(400, 'An item is in your cart twice.');
      seen.add(p.id);
      const qty = Number(i.qty);
      if (!Number.isInteger(qty) || qty < 1 || qty > 20) fail(400, 'Choose a quantity from 1 to 20.');
      return { id: p.id, name: p.name, price: p.price, qty, tebex_id: p.tebex_id };
    });
    return { player, items, total: items.reduce((a, i) => a + i.price * i.qty, 0) };
  }
  function saveOrder(cart, user, status) {
    const items = cart.items.map(({ name, price, qty }) => ({ name, price, qty }));
    return db.run('INSERT INTO orders(user_id,player,items,total,currency,status,created) VALUES(?,?,?,?,?,?,?)',
      [user ? user.id : null, cart.player, JSON.stringify(items), cart.total, settings().currency, status, now()]).id;
  }
  const readOrder = o => ({ ...o, items: JSON.parse(o.items) });

  function productInput(b) {
    const price = Number(b.price);
    if (!Number.isInteger(price) || price < 0 || price > 1e6) fail(400, 'Enter a price from 0 to 10,000.');
    return [text(b.category, 1, 30, 'Category'), text(b.name, 1, 60, 'Name'), text(b.about, 1, 300, 'Description'), text(b.perks || '', 0, 1000, 'Perks'),
      price, text(b.art || 'chest', 1, 20, 'Picture'), text(b.tebex_id || '', 0, 60, 'Tebex package ID'), b.hidden ? 1 : 0];
  }

  const routes = {
    'GET /site': (u) => {
      const boards = db.all('SELECT * FROM boards ORDER BY pos').map(b => {
        const c = db.get(`SELECT COUNT(*) threads, COALESCE(SUM((SELECT COUNT(*) FROM posts WHERE thread_id=t.id)),0) posts FROM threads t JOIN boards b ON b.id=t.board_id WHERE b.id=? AND ${see(u)}`, [b.id]);
        return { ...b, ...c, latest: db.get(`${LIST} WHERE b.id=? AND ${see(u)} ORDER BY t.bumped DESC LIMIT 1`, [b.id]) || null };
      });
      return {
        settings: settings(), me: pub(u), boards,
        latest: db.all(`${LIST} WHERE ${see(u)} AND b.private=0 ORDER BY t.bumped DESC LIMIT 6`),
        members: db.get("SELECT COUNT(*) n FROM users WHERE pass<>'!'").n,
        newest: db.get("SELECT id,name FROM users WHERE pass<>'!' ORDER BY id DESC LIMIT 1") || null,
        online: db.all("SELECT id,name,role FROM users WHERE seen>? AND banned=0 ORDER BY CASE role WHEN 'owner' THEN 0 WHEN 'admin' THEN 1 WHEN 'mod' THEN 2 ELSE 3 END, name LIMIT 60", [now() - 15 * 6e4]),
        fresh: !db.get("SELECT 1 x FROM users WHERE role='owner'"),
        reports: staff(u) ? db.get('SELECT COUNT(*) n FROM reports WHERE closed=0').n : 0,
      };
    },
    'GET /members': () => ({
      staff: db.all("SELECT id,name,role,bio,seen FROM users WHERE role<>'player' AND pass<>'!' ORDER BY CASE role WHEN 'owner' THEN 0 WHEN 'admin' THEN 1 ELSE 2 END, name"),
      top: db.all(`SELECT u.id, u.name, u.role, COUNT(p.id) posts, (SELECT COUNT(*) FROM likes l JOIN posts x ON x.id=l.post_id WHERE x.user_id=u.id) likes
        FROM users u JOIN posts p ON p.user_id=u.id WHERE u.pass<>'!' AND u.banned=0 GROUP BY u.id ORDER BY posts DESC, likes DESC LIMIT 10`),
    }),
    'GET /news': () => ({ news: db.all(`SELECT t.id, t.title, t.created, a.name author, a.id user_id, p.body, (SELECT COUNT(*)-1 FROM posts WHERE thread_id=t.id) replies
      FROM threads t JOIN boards b ON b.id=t.board_id JOIN posts p ON p.id=(SELECT MIN(id) FROM posts WHERE thread_id=t.id) JOIN users a ON a.id=t.user_id
      WHERE b.slug='announcements' ORDER BY t.created DESC, t.id DESC LIMIT 4`) }),
    'GET /boards/:id': (u, slug, q) => {
      const b = db.get('SELECT * FROM boards WHERE slug=?', [slug]) || fail(404, 'That board does not exist.');
      const page = pageNo(q.page);
      const order = { new: 't.created DESC', replies: 'replies DESC, t.bumped DESC' }[q.sort] || 't.bumped DESC';
      const total = db.get(`SELECT COUNT(*) n FROM threads t JOIN boards b ON b.id=t.board_id WHERE b.id=? AND ${see(u)}`, [b.id]).n;
      return { board: b, page, pages: Math.max(1, Math.ceil(total / PAGE)), threads: db.all(`${LIST} WHERE b.id=? AND ${see(u)} ORDER BY t.pinned DESC, ${order} LIMIT ? OFFSET ?`, [b.id, PAGE, (page - 1) * PAGE]) };
    },
    'GET /threads/:id': (u, id, q) => {
      const t = thread(id, u);
      const total = db.get('SELECT COUNT(*) n FROM posts WHERE thread_id=?', [t.id]).n, pages = Math.ceil(total / POSTS);
      const page = q.page === 'last' ? pages : Math.min(pages, pageNo(q.page));
      if (page === 1) db.run('UPDATE threads SET views=views+1 WHERE id=?', [t.id]);
      const first = db.get('SELECT MIN(id) id FROM posts WHERE thread_id=?', [t.id]).id;
      const posts = db.all(`SELECT p.*, a.name author, a.role, a.banned, (SELECT COUNT(*) FROM posts WHERE user_id=a.id) count,
        (SELECT COUNT(*) FROM likes WHERE post_id=p.id) likes, EXISTS(SELECT 1 FROM likes WHERE post_id=p.id AND user_id=?) liked
        FROM posts p JOIN users a ON a.id=p.user_id WHERE p.thread_id=? ORDER BY p.id LIMIT ? OFFSET ?`, [u ? u.id : -1, t.id, POSTS, (page - 1) * POSTS])
        .map(p => ({ ...p, first: p.id === first, mine: !!u && !u.banned && canTouch(u, p.user_id, p.role) && (!t.locked || staff(u)) }));
      return { thread: t, page, pages, posts, canReply: !!u && !u.banned && (!t.locked || staff(u)), mod: staff(u) && !u.banned };
    },
    'GET /search': (u, _, q) => {
      const s = text(q.q, 2, 60, 'Search'), like = '%' + s.replace(/[\\%_]/g, '\\$&') + '%';
      return { q: s, threads: db.all(`${LIST} WHERE ${see(u)} AND (t.title LIKE ? ESCAPE '\\' OR EXISTS(SELECT 1 FROM posts p WHERE p.thread_id=t.id AND p.body LIKE ? ESCAPE '\\')) ORDER BY t.bumped DESC LIMIT 40`, [like, like]) };
    },
    'GET /users/:id': (u, id) => {
      const x = db.get('SELECT id,name,role,banned,bio,created FROM users WHERE id=?', [id]) || fail(404, 'That player does not exist.');
      x.posts = db.get('SELECT COUNT(*) n FROM posts WHERE user_id=?', [id]).n;
      x.likes = db.get('SELECT COUNT(*) n FROM likes l JOIN posts p ON p.id=l.post_id WHERE p.user_id=?', [id]).n;
      return { user: x, threads: db.all(`${LIST} WHERE t.user_id=? AND ${see(u)} ORDER BY t.created DESC LIMIT 10`, [id]) };
    },
    'POST /threads': (u, _, q, b) => {
      need(u);
      const board = db.get('SELECT * FROM boards WHERE slug=?', [String(b.board)]) || fail(404, 'That board does not exist.');
      if (board.staff_only) need(u, 2);
      return { id: addThread(board.id, u.id, text(b.title, 4, 100, 'The title'), text(b.body, 1, 10000, 'Your post')) };
    },
    'PATCH /threads/:id': (u, id, q, b) => {
      need(u, 2); thread(id, u);
      for (const k of ['pinned', 'locked']) if (k in b) db.run(`UPDATE threads SET ${k}=? WHERE id=?`, [b[k] ? 1 : 0, id]);
      if (b.board) db.run('UPDATE threads SET board_id=? WHERE id=?', [(db.get('SELECT id FROM boards WHERE slug=?', [String(b.board)]) || fail(404, 'That board does not exist.')).id, id]);
      return {};
    },
    'POST /posts': (u, _, q, b) => {
      need(u); const t = thread(Number(b.thread) || 0, u);
      if (t.locked) need(u, 2);
      const id = db.run('INSERT INTO posts(thread_id,user_id,body,created) VALUES(?,?,?,?)', [t.id, u.id, text(b.body, 1, 10000, 'Your reply'), now()]).id;
      db.run('UPDATE threads SET bumped=? WHERE id=?', [now(), t.id]);
      return { id };
    },
    'PATCH /posts/:id': (u, id, q, b) => {
      need(u); const p = post(id, u);
      if (!canTouch(u, p.user_id, p.role)) fail(403, "You can't edit that post.");
      if (p.t.locked) need(u, 2);
      db.run('UPDATE posts SET body=?, edited=? WHERE id=?', [text(b.body, 1, 10000, 'Your post'), now(), id]);
      return {};
    },
    // Deleting the opening post deletes the thread. A player can only do that while nobody has replied.
    'DELETE /posts/:id': (u, id) => {
      need(u); const p = post(id, u);
      if (!canTouch(u, p.user_id, p.role)) fail(403, "You can't delete that post.");
      if (p.t.locked) need(u, 2);
      const s = db.get('SELECT MIN(id) first, COUNT(*) n FROM posts WHERE thread_id=?', [p.thread_id]);
      if (s.first === p.id) {
        if (s.n > 1 && !staff(u)) fail(403, 'People have replied, so only staff can delete this thread.');
        wipeThread(p.thread_id); return { gone: true };
      }
      for (const t of ['likes', 'reports']) db.run(`DELETE FROM ${t} WHERE post_id=?`, [id]);
      db.run('DELETE FROM posts WHERE id=?', [id]);
      db.run('UPDATE threads SET bumped=(SELECT MAX(created) FROM posts WHERE thread_id=?) WHERE id=?', [p.thread_id, p.thread_id]);
      return {};
    },
    'POST /posts/:id/like': (u, id) => {
      need(u); post(id, u);
      if (!db.run('DELETE FROM likes WHERE post_id=? AND user_id=?', [id, u.id]).changes) db.run('INSERT INTO likes VALUES(?,?)', [id, u.id]);
      return {};
    },
    'POST /posts/:id/report': (u, id, q, b) => {
      need(u); post(id, u);
      if (db.get('SELECT 1 x FROM reports WHERE post_id=? AND user_id=? AND closed=0', [id, u.id])) fail(400, 'You already reported this post.');
      db.run('INSERT INTO reports(post_id,user_id,reason,created) VALUES(?,?,?,?)', [id, u.id, text(b.reason, 3, 300, 'The reason'), now()]);
      return {};
    },
    'POST /register': (u, _, q, b, ctx) => {
      const name = String(b.name || '').trim();
      if (!/^[A-Za-z0-9_]{3,16}$/.test(name)) fail(400, 'Use your Minecraft username: 3 to 16 letters, numbers or underscores.');
      if (typeof b.password !== 'string' || b.password.length < 8 || b.password.length > 200) fail(400, 'Use a password with at least 8 characters.');
      if (db.get('SELECT 1 x FROM users WHERE name=?', [name])) fail(409, 'That username already has an account here.');
      // The first person to register runs the site.
      const role = db.get("SELECT 1 x FROM users WHERE role='owner'") ? 'player' : 'owner';
      const id = db.run('INSERT INTO users(name,pass,role,created) VALUES(?,?,?,?)', [name, deps.hash(b.password), role, now()]).id;
      return startSession(db.get('SELECT * FROM users WHERE id=?', [id]), ctx);
    },
    'POST /login': (u, _, q, b, ctx) => {
      const x = db.get('SELECT * FROM users WHERE name=?', [String(b.name || '').trim()]);
      if (!x || x.pass === '!' || !deps.verify(String(b.password || '').slice(0, 200), x.pass)) fail(401, "That username and password don't match.");
      return startSession(x, ctx);
    },
    'POST /logout': (u, _, q, b, ctx) => { if (ctx.token) db.run('DELETE FROM sessions WHERE token=?', [deps.digest(ctx.token)]); ctx.setToken(''); return {}; },
    'PATCH /me': (u, _, q, b, ctx) => {
      need(u);
      if ('bio' in b) db.run('UPDATE users SET bio=? WHERE id=?', [text(b.bio, 0, 300, 'Your bio'), u.id]);
      if (b.password) {
        if (!deps.verify(String(b.old || ''), u.pass)) fail(403, 'Your current password is wrong.');
        if (typeof b.password !== 'string' || b.password.length < 8 || b.password.length > 200) fail(400, 'Use a password with at least 8 characters.');
        db.run('UPDATE users SET pass=? WHERE id=?', [deps.hash(b.password), u.id]);
        db.run('DELETE FROM sessions WHERE user_id=?', [u.id]);
        startSession(u, ctx);
      }
      return {};
    },
    'GET /products': () => ({ products: db.all('SELECT * FROM products WHERE hidden=0 ORDER BY pos,id').map(({ tebex_id, ...p }) => p) }),
    'POST /orders': (u, _, q, b) => ({ order: saveOrder(priceCart(b), u, 'test') }),
    'GET /orders': u => { need(u); return { orders: db.all('SELECT * FROM orders WHERE user_id=? ORDER BY id DESC LIMIT 100', [u.id]).map(readOrder) }; },

    'GET /admin': (u, _, q) => {
      need(u, 2);
      const out = {
        reports: db.all(`SELECT r.*, x.name reporter, a.name author, p.body, p.thread_id, t.title FROM reports r JOIN posts p ON p.id=r.post_id
          JOIN users a ON a.id=p.user_id JOIN users x ON x.id=r.user_id JOIN threads t ON t.id=p.thread_id WHERE r.closed=0 ORDER BY r.id`),
        users: db.all("SELECT id,name,role,banned,created FROM users WHERE pass<>'!' AND name LIKE ? ESCAPE '\\' ORDER BY id DESC LIMIT 50", ['%' + String(q.q || '').replace(/[\\%_]/g, '\\$&') + '%']),
      };
      if (lvl(u) >= 3) Object.assign(out, { products: db.all('SELECT * FROM products ORDER BY pos,id'), orders: db.all('SELECT * FROM orders ORDER BY id DESC LIMIT 50').map(readOrder) });
      return out;
    },
    'POST /admin/reports/:id': (u, id) => { need(u, 2); db.run('UPDATE reports SET closed=1 WHERE id=?', [id]); return {}; },
    'PATCH /admin/users/:id': (u, id, q, b) => {
      need(u, 2);
      const x = db.get('SELECT * FROM users WHERE id=?', [id]) || fail(404, 'That player does not exist.');
      if (LEVEL[x.role] >= lvl(u)) fail(403, 'You can only manage people below your own role.');
      if ('banned' in b) db.run('UPDATE users SET banned=? WHERE id=?', [b.banned ? 1 : 0, id]);
      if (b.role) {
        need(u, 3);
        if (!Object.hasOwn(LEVEL, b.role) || LEVEL[b.role] >= lvl(u)) fail(403, "You can't give that role.");
        db.run('UPDATE users SET role=? WHERE id=?', [b.role, id]);
      }
      if (b.reset) {
        need(u, 3);
        const password = deps.token().slice(0, 12);
        db.run('UPDATE users SET pass=? WHERE id=?', [deps.hash(password), id]);
        db.run('DELETE FROM sessions WHERE user_id=?', [id]);
        return { password };
      }
      return {};
    },
    'PATCH /admin/settings': (u, _, q, b) => {
      need(u, 3);
      const s = { name: text(b.name, 1, 40, 'Server name'), ip: text(b.ip, 1, 100, 'Server IP'), tagline: text(b.tagline, 1, 160, 'Tagline'), discord: text(b.discord || '', 0, 200, 'Discord link'), currency: text(b.currency, 3, 3, 'Currency').toUpperCase(),
        votes: text(b.votes || '', 0, 1000, 'Vote links').split(/\s+/).filter(Boolean).join('\n'), about: text(b.about || '', 0, 600, 'About text') };
      if (s.votes && s.votes.split('\n').some(v => !/^https:\/\/[^\s/]+/.test(v))) fail(400, 'Every vote link must start with https://');
      if (s.discord && !/^https:\/\/\S+$/.test(s.discord)) fail(400, 'The Discord link must start with https://');
      if (!/^[A-Z]{3}$/.test(s.currency)) fail(400, 'Use a three-letter currency code, such as USD.');
      for (const [k, v] of Object.entries(s)) db.run('INSERT INTO settings VALUES(?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value', [k, v]);
      return {};
    },
    'POST /admin/products': (u, _, q, b) => { need(u, 3); return { id: db.run('INSERT INTO products(category,name,about,perks,price,art,tebex_id,hidden,pos) VALUES(?,?,?,?,?,?,?,?,(SELECT COALESCE(MAX(pos),0)+1 FROM products))', productInput(b)).id }; },
    'PATCH /admin/products/:id': (u, id, q, b) => { need(u, 3); db.run('UPDATE products SET category=?,name=?,about=?,perks=?,price=?,art=?,tebex_id=?,hidden=? WHERE id=?', [...productInput(b), id]); return {}; },
    'DELETE /admin/products/:id': (u, id) => { need(u, 3); db.run('DELETE FROM products WHERE id=?', [id]); return {}; },
  };

  // ctx = { token, setToken(t) }
  function handle(method, path, query, body, ctx) {
    const s = path.split('/').filter(Boolean);
    let key = `${method} /${s.join('/')}`, id = null;
    if (!Object.hasOwn(routes, key)) {
      const i = s[0] === 'admin' ? 2 : 1;
      id = s[i]; s[i] = ':id'; key = `${method} /${s.join('/')}`;
    }
    if (!Object.hasOwn(routes, key)) fail(404, 'Not found.');
    if (id !== null && !key.startsWith('GET /boards')) { if (!/^\d{1,12}$/.test(id)) fail(404, 'Not found.'); id = Number(id); }
    const b = body && typeof body === 'object' && !Array.isArray(body) ? body : {};
    return routes[key](userFor(ctx.token), id, query || {}, b, ctx);
  }
  return { handle, settings, priceCart, saveOrder, userFor, addThread, ApiError };
}
const api = { create, ApiError };
if (typeof module !== 'undefined' && module.exports) module.exports = api; else root.SmCore = api;
})(typeof globalThis !== 'undefined' ? globalThis : this);
