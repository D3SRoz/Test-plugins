// Original pixel art, drawn in code: the sunset scene, the name, product pictures and player faces.
const Art = (() => {
const rng = s => () => { s = s + 0x6d2b79f5 | 0; let t = Math.imul(s ^ s >>> 15, 1 | s); t = t + Math.imul(t ^ t >>> 7, 61 | t) ^ t; return ((t ^ t >>> 14) >>> 0) / 2 ** 32; };
const shade = (hex, k) => '#' + [1, 3, 5].map(i => Math.max(0, Math.min(255, Math.round(parseInt(hex.slice(i, i + 2), 16) * k))).toString(16).padStart(2, '0')).join('');

// Pictures as rows of letters; each letter is a colour, a dot is empty.
const C = { k: '#2b211d', w: '#fdfaf4', r: '#d5382a', R: '#9d2016', p: '#f59fc0', P: '#dd6f9a', o: '#ee8130', O: '#b9551a', y: '#ffd24a', b: '#8a5a38', B: '#5f3b24', t: '#ecd3ac', g: '#5da843', G: '#3d7a2c', s: '#a7a3a0', S: '#6f6b6a', c: '#4aa3cf', C: '#256e99' };
const PIX = {
  petal: '...pp.....|..pppp.....|..ppPp..pp.|...pP..pppp|......ppPpp|.pp....pPp.|pppp.....p.|pPpp..pp...|.pP..pppp..|.....pPpp..|......Pp...',
  ember: '.....o.....|....oo...y.|.y..ooo....|...oooo....|..ooyooo...|..oyyyoo.o.|.ooyyyyoo..|.oyywwyyo..|.oyywwyyo..|..oyyyyo...|...OOOO....',
  fox: 'o........o.|oo......oo.|oooooooooo.|oooooooooo.|ookooookoo.|owwooooww..|.wwwkkwww..|..wwwwww...|..oooooo.oo|..oooooooow|..o.oo.o.ww',
  mushroom: '...rrrrr...|..rrwwrrr..|.rrrwwrrrr.|rrrrrrrrwwr|rwwrrrrrwwr|rwwrrrrrrrr|RRRRRRRRRRR|...ttttt...|...tkttkt..|...ttttt...|...ttttt...',
  rocket: '.....r.....|....rrr....|....www....|....rrr....|....www....|....rrr....|....www....|...RrrrR...|...R.b.R...|.....y.....|....y.y....',
  cake: '....y.y....|....r.c....|....r.c....|.wwwwwwwww.|wwwrwwwrwww|wpwwwpwwwpw|bbwbbbwbbwb|bbbbbbbbbbb|rrrrrrrrrrr|bbbbbbbbbbb|BBBBBBBBBBB',
  chest: '...........|.BBBBBBBBB.|BbbbbbbbbbB|BbbbbbbbbbB|BBBBBsBBBBB|BbbbssSbbbB|BbbbbSbbbbB|BbbbbbbbbbB|BbbbbbbbbbB|BBBBBBBBBBB|...........',
  announcements: '.........r.|.......rrr.|..k..rrrrr.|.wwrrrrrrr.|wwwrrrrrrr.|wwwrrrrrrr.|.wwrrrrrrr.|..kk.rrrrr.|..kk...rrr.|..kk.....r.|...........',
  rules: '...........|.RRRRRRRR..|.RrrrrrrRw.|.RryyyyrRw.|.RrrrrrrRw.|.RryyyyrRw.|.RrrrrrrRw.|.RrrrrrrRw.|.RRRRRRRRw.|..wwwwwwww.|...........',
  general: '...........|ccccccccc..|ccccccccc..|cwcwcwccc..|ccccccccc..|ccccccccc..|..cc.wwwww.|..c..wwwww.|.....wwwww.|........w..|...........',
  introductions: '...........|.t.t.t.....|.t.t.t.t...|.t.t.t.t...|.ttttttt.t.|.tttttttt..|.tttttttt..|..tttttt...|...tttt....|...cccc....|...cccc....',
  builds: '.....r.....|....rrr....|...rrrrr...|..rrrrrrr..|.rrrrrrrrr.|..ttttttt..|..tctttct..|..ttttttt..|..tttBttt..|..tttBttt..|ggggggggggg',
  trading: '...........|rrwwrrwwrr.|rrwwrrwwrr.|r.ww.r.ww..|B........B.|B.y.g.r..B.|B.y.g.r..B.|BbbbbbbbbB.|BbbbbbbbbB.|BBBBBBBBBB.|...........',
  suggestions: '...yyyyy...|..yywwyyy..|..ywyyyyy..|..yyyyyyy..|..yyyyyyy..|...yyyyy...|....yyy....|....sss....|....SSS....|....sss....|.....S.....',
  bugs: '..k.....k..|...k...k...|...kkkkk...|.k.rrkrr.k.|..krrkrrk..|...rkkkr...|.kkrrkrrkk.|...rkkkr...|..krrkrrk..|.k..rrr..k.|...........',
  appeals: '...sssss...|..s.....s..|..s.....s..|..s.....s..|.yyyyyyyyy.|.yyyykyyyy.|.yyykkkyyy.|.yyyykyyyy.|.yyyykyyyy.|.yyyyyyyyy.|...........',
};
const rects = (rows, pal) => rows.map((r, y) => [...r].map((c, x) => pal[c] ? `<rect x="${x}" y="${y}" width="1.03" height="1.03" fill="${pal[c]}"/>` : '').join('')).join('');
const pic = name => {
  const tower = /^tower([1-3])$/.exec(name);
  if (tower) return hero(+tower[1]);
  return `<svg viewBox="0 0 11 11" shape-rendering="crispEdges" aria-hidden="true">${rects((PIX[name] || PIX.chest).split('|'), C)}</svg>`;
};
// A face for each username, always the same for the same name.
const face = name => {
  let h = 7; for (const c of String(name).toLowerCase()) h = Math.imul(h, 31) + c.charCodeAt(0) | 0;
  const r = rng(h), of = a => a[Math.floor(r() * a.length)];
  const skin = of(['#f1c9a5', '#d9a077', '#b0764c', '#7d4e30', '#8bbf6a', '#e8b48a']), hair = of(['#3a2417', '#7a4a24', '#d8a13c', '#1f1c22', '#b5452a', '#e9e2d6', '#3f7d9b']), eye = of(['#2f5fa8', '#3a7a3a', '#5a3216', '#6a3a8a']);
  const top = of(['hhhhhhhh|hhhhhhhh', 'hhhhhhhh|hhssshhh', 'hhhhhhhh|hssssssh', 'ssssssss|ssssssss']), beard = r() < .3 ? 'shhhhhhs|sshhhhss' : 'ssskksss|ssssssss';
  const rows = `${top}|${r() < .5 ? 'hssssssh' : 'ssssssss'}|ssssssss|swesse${'w'}s|sssnnsss|${beard}`.split('|');
  return `<svg class="face" viewBox="0 0 8 8" shape-rendering="crispEdges" aria-hidden="true"><path fill="${skin}" d="M0 0h8v8H0z"/>${rects(rows, { h: hair, s: skin, w: '#fff', e: eye, n: shade(skin, .8), k: shade(skin, .6) })}</svg>`;
};

// Pixel letters for the name in the header and on the home page.
const GLYPH = { A: '01110 10001 10001 11111 10001 10001 10001', B: '11110 10001 10001 11110 10001 10001 11110', C: '01111 10000 10000 10000 10000 10000 01111', D: '11110 10001 10001 10001 10001 10001 11110', E: '11111 10000 10000 11110 10000 10000 11111', F: '11111 10000 10000 11110 10000 10000 10000', G: '01111 10000 10000 10011 10001 10001 01111', H: '10001 10001 10001 11111 10001 10001 10001', I: '11111 00100 00100 00100 00100 00100 11111', J: '00111 00010 00010 00010 00010 10010 01100', K: '10001 10010 10100 11000 10100 10010 10001', L: '10000 10000 10000 10000 10000 10000 11111', M: '10001 11011 10101 10101 10001 10001 10001', N: '10001 11001 10101 10011 10001 10001 10001', O: '01110 10001 10001 10001 10001 10001 01110', P: '11110 10001 10001 11110 10000 10000 10000', Q: '01110 10001 10001 10001 10101 10010 01101', R: '11110 10001 10001 11110 10100 10010 10001', S: '01111 10000 10000 01110 00001 00001 11110', T: '11111 00100 00100 00100 00100 00100 00100', U: '10001 10001 10001 10001 10001 10001 01110', V: '10001 10001 10001 10001 10001 01010 00100', W: '10001 10001 10001 10101 10101 11011 10001', X: '10001 10001 01010 00100 01010 10001 10001', Y: '10001 10001 01010 00100 00100 00100 00100', Z: '11111 00001 00010 00100 01000 10000 11111',
  0: '01110 10001 10011 10101 11001 10001 01110', 1: '00100 01100 00100 00100 00100 00100 01110', 2: '01110 10001 00001 00110 01000 10000 11111', 3: '11110 00001 00001 01110 00001 00001 11110', 4: '10010 10010 10010 11111 00010 00010 00010', 5: '11111 10000 11110 00001 00001 10001 01110', 6: '01110 10000 10000 11110 10001 10001 01110', 7: '11111 00001 00010 00100 00100 00100 00100', 8: '01110 10001 10001 01110 10001 10001 01110', 9: '01110 10001 10001 01111 00001 00001 01110', ' ': '000 000 000 000 000 000 000' };
// Returns '' when the name has a character without a pixel shape; the page then shows plain text.
function wordmark(name) {
  const rows = ['#fff6d8', '#ffeaa6', '#ffd970', '#ffc457', '#ffa550', '#ff8a4c', '#ff7448'];
  let x = 0; const cells = [];
  for (const ch of name.toUpperCase()) {
    const g = GLYPH[ch]?.split(' '); if (!g) return '';
    g.forEach((r, y) => [...r].forEach((b, i) => b === '1' && cells.push([x + i, y])));
    x += g[0].length + 1;
  }
  const all = (dx, dy, w, h, f) => cells.map(([a, b]) => `<rect x="${a + dx}" y="${b + dy}" width="${w}" height="${h}" fill="${typeof f === 'string' ? f : f(a, b)}"/>`).join('');
  return `<svg class="mark" viewBox="-.6 -.6 ${x + .2} 9.4" shape-rendering="crispEdges" aria-hidden="true">${all(-.5, -.5, 2, 3.1, '#0a2026')}${all(0, 0, 1.02, 2, '#a8361c')}${all(0, 0, 1.02, 1.02, (a, b) => rows[b])}${all(0, 0, 1.02, .22, (a, b) => cells.some(c => c[0] === a && c[1] === b - 1) ? 'none' : '#fff')}</svg>`;
}

// A player in each rank's outfit.
function hero(n) {
  const [coat, trim, legs, hair] = [['#3fae5f', '#d9b26a', '#6b4a32', '#7a4a24'], ['#3f86dd', '#e8eef5', '#2c3a5c', '#2a2024'], ['#d8402f', '#ffcf5c', '#3a2430', '#b5562a']][n - 1], r = rng(n * 31), skin = ['#e8b48a', '#a9714a', '#f0c8a2'][n - 1];
  let o = '';
  const box = (x, y, w, h, c, k = 1) => { for (let i = 0; i < w; i++) for (let j = 0; j < h; j++) o += `<rect x="${x + i}" y="${y + j}" width="1.03" height="1.03" fill="${shade(c, k * (.95 + r() * .1))}"/>`; };
  box(4, 4, 8, 8, skin); box(4, 4, 8, 2, hair); box(4, 6, 1, 3, hair); box(11, 6, 1, 3, hair);
  box(5, 8, 1, 1, '#ffffff'); box(6, 8, 1, 1, '#33506b'); box(9, 8, 1, 1, '#33506b'); box(10, 8, 1, 1, '#ffffff'); box(7, 10, 2, 1, skin, .72);
  box(4, 12, 8, 12, coat); box(0, 12, 4, 9, coat, .84); box(12, 12, 4, 9, coat, .74); box(0, 21, 4, 3, skin, .92); box(12, 21, 4, 3, skin, .84);
  box(4, 24, 4, 12, legs); box(8, 24, 4, 12, legs, .84); box(4, 33, 4, 3, legs, .6); box(8, 33, 4, 3, legs, .5); box(4, 21, 8, 1, trim);
  if (n === 1) { box(7, 12, 2, 9, trim); }
  if (n === 2) { box(4, 12, 1, 9, trim); box(11, 12, 1, 9, trim); box(3, 3, 10, 1, coat); box(4, 2, 8, 2, coat, 1.1); box(3, 4, 1, 7, coat, .9); box(12, 4, 1, 7, coat, .8); box(0, 12, 4, 2, trim, .9); box(12, 12, 4, 2, trim, .8); }
  if (n === 3) { box(4, 22, 8, 9, coat, .92); box(7, 12, 2, 19, trim); box(4, 30, 8, 1, trim); box(0, 11, 4, 3, trim, .95); box(12, 11, 4, 3, trim, .85); box(4, 2, 8, 2, trim); box(4, 1, 1, 1, trim); box(7, 0, 2, 2, trim, 1.05); box(11, 1, 1, 1, trim); box(7, 2, 2, 1, '#d8402f'); }
  return `<svg viewBox="-1 -1 18 38" shape-rendering="crispEdges" aria-hidden="true">${o}</svg>`;
}

// The sunset bay. Drawn small in whole pixels, then scaled up by the browser. Fits any width.
const SKIES = [
  [[0, '#14526b'], [.35, '#2b7f8f'], [.62, '#e79a78'], [.82, '#ffb36b'], [1, '#ffd98c']], [[0, '#2f86c9'], [.5, '#6fbfe6'], [1, '#d8f1ee']],
  [[0, '#141b3c'], [.55, '#2b4275'], [1, '#5d7fae']], [[0, '#43305e'], [.45, '#a84f73'], [.8, '#f08a6a'], [1, '#ffc98a']], [[0, '#0f5a58'], [.5, '#3f9c86'], [1, '#e8e3a0']],
];
function scene(cv, seed = 0) {
  const strip = seed > 0;
  const box = cv.getBoundingClientRect(), H = strip ? 96 : 190, W = Math.max(110, Math.min(900, Math.round(H * box.width / Math.max(1, box.height)))), g = cv.getContext('2d'), r = rng(strip ? seed * 7 : 12), Y = strip ? 66 : 128;
  cv.width = W; cv.height = H;
  const R = (x, y, w, h, c) => { g.fillStyle = c; g.fillRect(Math.round(x), Math.round(y), Math.round(w), Math.round(h)); };
  const mix = (a, b, t) => '#' + [1, 3, 5].map(i => Math.round(parseInt(a.slice(i, i + 2), 16) * (1 - t) + parseInt(b.slice(i, i + 2), 16) * t).toString(16).padStart(2, '0')).join('');
  const ramp = (stops, t) => { let i = 0; while (i < stops.length - 2 && t > stops[i + 1][0]) i++; const [a, c] = stops[i], [b, d] = stops[i + 1]; return mix(c, d, Math.max(0, Math.min(1, (t - a) / (b - a)))); };
  const sky = SKIES[seed % 5], tint = c => mix(c, sky[1][1], strip ? .3 : 0);
  for (let y = 0; y < Y; y += 3) R(0, y, W, 3, ramp(sky, y / Y));
  for (let i = 0; i < W / 9; i++) { const y = r() * Y * .3; R(r() * W, y, 1, 1, '#d9f2ee'); }
  const sx = W * (strip ? .25 + (seed * 37 % 50) / 100 : .5), sr = strip ? 13 : 25;
  for (let y = -sr; y < sr; y++) { const w = Math.round(Math.sqrt(sr * sr - y * y) / 2) * 2; R(sx - w - 4, Y - sr * .55 + y, w * 2 + 8, 1, 'rgba(255,240,190,.25)'); R(sx - w, Y - sr * .55 + y, w * 2, 1, '#fff3c4'); }
  const cloud = (x, y, s) => { [[2, 0, 7], [0, 1, 13], [-3, 2, 19]].forEach(([a, b, w], i) => R(x + a * s, y + b * 2 * s, w * s, 2 * s, ['#ffe9cf', '#ffd0ae', '#ef9f86'][i])); };
  for (let x = 6, i = 0; x < W; x += 58 + r() * 30, i++) cloud(x, Y * ((W > 230 ? .34 : .56) + (i % 3) * .08), i % 2 ? 1 : 2);
  // Stepped mountains, paler with distance.
  [[.36, '#c98079', 23, 3], [.25, '#8f6674', 15, 4], [.15, '#3f5f6e', 9, 5]].forEach(([h, c, f, st], k) => {
    for (let x = 0; x < W; x += st) { const d = Math.abs(x - W / 2) / (W / 2), v = (Math.sin(x / f + k * 2) * .5 + Math.sin(x / f / 2.7 + k) * .3 + 1) * (.45 + d * .7) * h * Y * .75, top = Y - Math.round(v / st) * st; R(x, top, st, Y - top, tint(c)); R(x, top, st, 1, mix(tint(c), sky[sky.length - 1][1], .5)); }
  });
  // Water with the sun's path on it.
  for (let y = Y; y < H; y += 2) R(0, y, W, 2, ramp([[0, sky[sky.length - 2][1]], [.14, '#4f8a90'], [.45, '#1f5866'], [1, strip ? '#1b3a48' : '#1a1b24']], (y - Y) / (H - Y)));
  for (let y = Y + 1; y < H - 8; y += 3) { const w = (sr + (y - Y) * .3) * (.4 + r() * .6); R(sx - w + r() * 6, y, w * 2 - r() * 10, 1, y - Y < 30 ? '#ffe3a1' : 'rgba(255,190,130,.5)'); for (let i = 0; i < W / 40; i++) R(r() * W, y, 4 + r() * 9, 1, 'rgba(160,220,215,.22)'); }
  const B = 8, block = (x, y, m) => { // one 8 by 8 textured block
    const [c, e] = { grass: ['#6d4b3a', '#5cab58'], dirt: ['#6d4b3a'], stone: ['#5d6b73'], plank: ['#c48a55'], log: ['#573a2c'], roof: ['#b8412a'], brick: ['#9fa9a8'], leaf: ['#ef8fa8'], grass2: ['#4b9a52'], glass: ['#ffdf80'], gold: ['#ffcf5c'] }[m];
    for (let a = 0; a < 4; a++) for (let b = 0; b < 4; b++) R(x + a * 2, y + b * 2, 2, 2, shade(e && (b === 0 || (b === 1 && r() < .5)) ? e : c, m === 'glass' ? 1 : .88 + r() * .2));
    if (m === 'plank') R(x, y + 7, B, 1, '#8f5f38'); if (m === 'brick') { R(x, y + 7, B, 1, '#74807f'); R(x + 3, y, 1, 7, '#74807f'); }
    if (m === 'glass') { R(x + 3, y, 1, B, '#573a2c'); R(x, y + 3, B, 1, '#573a2c'); }
  };
  const base = Math.floor(H / B), put = (cx, cy, m) => block(cx * B, H - cy * B, m);
  const n0 = Math.ceil(W / B), tree1 = at => { for (let j = 3; j < 6; j++) put(at, j, 'log'); for (let a = -2; a <= 2; a++) for (let b = 0; b < 3; b++) if (Math.abs(a) + (b === 2 ? 1 : 0) < 3) put(at + a, 6 + b, seed % 3 === 1 ? 'grass2' : 'leaf'); };
  if (strip) { for (let x = 0; x < n0; x++) if (Math.abs(x - n0 * .5) > n0 * (.18 + (seed % 3) * .05)) { put(x, 1, 'dirt'); put(x, 2, 'grass'); } tree1(seed % 2 ? 2 : n0 - 3); return; }
  const n = Math.floor(W / B), wide = W > 230, side = wide ? Math.min(17, Math.floor(n * .29)) : 5;
  const hL = i => Math.max(1, (wide ? 6 : 4) - Math.floor(i * i / (wide ? 46 : 8))), hR = i => Math.max(1, (wide ? 7 : 5) - Math.floor(i * i / (wide ? 40 : 8)));
  const ground = (at, h) => { for (let j = 1; j <= h; j++) put(at, j, j === h ? 'grass' : j > h - 3 ? 'dirt' : 'stone'); };
  const tree = (at, h, t) => { for (let j = 1; j <= t; j++) put(at, h + j, 'log'); for (let a = -2; a <= 2; a++) for (let b = 0; b < 4; b++) if (Math.abs(a) + (b === 3 ? 1.5 : b === 0 ? 1 : 0) < 3 && !(Math.abs(a) === 2 && r() < .25)) put(at + a, h + t + b, 'leaf'); };
  const lamp = (at, h) => { const x = at * B, y = H - h * B; const q = g.createRadialGradient(x + 4, y - 14, 1, x + 4, y - 14, 20); q.addColorStop(0, 'rgba(255,220,120,.6)'); q.addColorStop(1, 'rgba(255,220,120,0)'); g.fillStyle = q; g.fillRect(x - 18, y - 36, 44, 44); R(x + 3, y - 12, 2, 12, '#573a2c'); R(x + 1, y - 17, 6, 6, '#ffe28a'); R(x + 1, y - 18, 6, 1, '#573a2c'); };
  if (wide) { // cottage and cherry trees on the left, watchtower on the right
    tree(1, hL(1), 4);
    for (let a = 4; a < 9; a++) for (let b = 1; b <= 3; b++) put(a, hL(5) - 1 + b, a === 4 || a === 8 ? 'log' : a === 6 && b > 1 ? 'glass' : 'plank');
    for (let k = 0; k < 3; k++) for (let a = 3 + k; a < 10 - k; a++) put(a, hL(5) + 3 + k, 'roof');
    const t = n - 6, h = hR(5) - 1;
    for (let b = 1; b <= 9; b++) for (let a = 0; a < 4; a++) put(t + a, h + b, (b === 4 || b === 7) && a === 1 ? 'glass' : 'brick');
    for (let a = -1; a < 5; a++) { put(t + a, h + 10, 'brick'); if (a % 2) put(t + a, h + 11, 'brick'); }
    R((t + 2) * B - 1, H - (h + 15) * B, 2, 32, '#573a2c'); R((t + 2) * B + 1, H - (h + 15) * B, 15, 9, '#ff7448'); R((t + 2) * B + 12, H - (h + 15) * B + 3, 4, 3, '#ffb36b');
    tree(n - side + 5, hR(side - 6), 2);
  } else { tree(0, hL(0), 3); tree(n, hR(0), 4); }
  for (let i = 0; i < side; i++) { ground(i, hL(i)); ground(n - i, hR(i)); }
  if (wide) { lamp(10, hL(10)); lamp(side - 3, hL(side - 3)); lamp(n - 9, hR(9)); lamp(n - side + 2, hR(side - 2)); }
  else { lamp(3, hL(3)); lamp(n - 3, hR(3)); }
  // Jetty and a small boat
  const jx = side * B, jy = H - B * 1.2; for (let i = 0; i < (wide ? 5 : 1); i++) { R(jx + i * B, jy, B, 3, '#c48a55'); R(jx + i * B + 3, jy + 3, 2, 9, '#573a2c'); }
  const bx = W * (wide ? .6 : .52), by = H - (wide ? 32 : 30); R(bx - 12, by, 24, 3, '#6d4b3a'); R(bx - 9, by + 3, 18, 2, '#573a2c'); R(bx, by - 22, 1, 22, '#3a2620'); for (let i = 0; i < 9; i++) R(bx + 2, by - 21 + i * 2, 2 + i * 1.3, 2, i % 4 < 2 ? '#fff3dd' : '#ff7448'); 
}

// Line icons for the boards, and the logo cube.
const LINE = {
  announcements: 'M4 10v4h3l8 5V5l-8 5zM18.5 9a4 4 0 0 1 0 6', rules: 'M5 4h11a3 3 0 0 1 3 3v13H8a3 3 0 0 1-3-3zM5 17a3 3 0 0 1 3-3h11M9 8h6', general: 'M4 5h16v11h-9l-5 4v-4H4zM8 9h8M8 12h5',
  introductions: 'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM8.5 14.5a4.5 4.5 0 0 0 7 0M9 9.5v.5M15 9.5v.5', builds: 'M3 11l9-7 9 7M6 9v11h12V9M10 20v-6h4v6', trading: 'M4 8h14l-4-4M20 16H6l4 4', suggestions: 'M9 18h6M10 21h4M12 3a6 6 0 0 0-3.5 10.9V15h7v-1.1A6 6 0 0 0 12 3z',
  bugs: 'M8 9a4 4 0 0 1 8 0v6a4 4 0 0 1-8 0zM8 12H4M20 12h-4M8 8L5 5M16 8l3-3M8 16l-3 3M16 16l3 3', appeals: 'M6 11h12v9H6zM8.5 11V7.500a3.500 3.500 0 0 1 7 0V11M12 14.500v2',
};
const icon = n => `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="${LINE[n] || LINE.general}"/></svg>`;
return { pic, face, icon, wordmark, scene, names: Object.keys(PIX).slice(0, 7).concat('tower1', 'tower2', 'tower3') };
})();
