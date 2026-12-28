// Original pixel art, drawn in code: the island on the home page, product pictures and player faces.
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
  if (tower) return towerSvg(+tower[1]);
  return `<svg viewBox="0 0 11 11" shape-rendering="crispEdges" aria-hidden="true">${rects((PIX[name] || PIX.chest).split('|'), C)}</svg>`;
};
const towerSvg = n => {
  const mats = [['#4fc06a', '#1f9d5c'], ['#4f8dff', '#2c64e4'], ['#ff6a5e', '#de3d3a']].slice(0, n), r = rng(n * 97);
  let out = '';
  mats.forEach(([top, side], i) => {
    const y = 150 - i * 44, face = (o, ux, uy, vx, vy, col, k) => { for (let a = 0; a < 5; a++) for (let b = 0; b < 5; b++) { const p = (u, v) => `${(o[0] + ux * u + vx * v).toFixed(1)},${(o[1] + uy * u + vy * v).toFixed(1)}`; out += `<path fill="${shade(col, k * (0.93 + r() * .14))}" d="M${p(a, b)}L${p(a + 1.04, b)}L${p(a + 1.04, b + 1.04)}L${p(a, b + 1.04)}z"/>`; } };
    face([22, y], 8, 4.4, 0, 9, side, .82); face([62, y + 22], 8, -4.4, 0, 9, side, .62); face([62, y - 22], 8, 4.4, -8, 4.4, top, 1.08);
  });
  return `<svg viewBox="10 0 104 222" aria-hidden="true">${out}</svg>`;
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

function island(cv, dark) {
  const W = 1180, H = 1000, g = cv.getContext('2d'), T = 26, Z = 30, r = rng(41);
  cv.width = W; cv.height = H;
  const M = { grass: ['#6cbb4c', '#8a5a38'], dirt: ['#8a5a38', '#8a5a38'], stone: ['#a09c9a', '#8f8b8a'], sand: ['#ecdba6', '#dcc88f'], water: ['#4fb4e0', '#3a97c6'], log: ['#6d4a34', '#5a3b29'], petal: ['#f8b1cd', '#ee93b6'], plank: ['#d9ac6c', '#c89858'], roof: ['#c23a2b', '#a92e20'], white: ['#fbf6ec', '#e9e1d2'], red: ['#d5382a', '#bd2c1f'], path: ['#c9a871', '#8a5a38'], glass: ['#ffe39a', '#ffd873'], board: ['#5f3b24', '#7a4d2f'], leaf: ['#4d9438', '#417e2f'] };
  const px = (x, y, z) => [W / 2 - 14 + (x - y) * T, 330 + (x + y) * T * .55 - z * Z];
  const quad = (a, b, c, d, f) => { g.fillStyle = f; g.beginPath(); g.moveTo(...a); g.lineTo(...b); g.lineTo(...c); g.lineTo(...d); g.fill(); };
  const glow = [];
  function cube(x, y, z, m, s = 1, h = 1) {
    const [top, side] = M[m] || [m, m], n = s < 1 ? 1 : 4, q = s / n;
    const P = (a, b, c) => { const p = px(x + a, y + b, z + c); return p; }, e = .02;
    const j = () => m === 'glass' ? 1 : .94 + r() * .12;
    for (let i = 0; i < n; i++) for (let k = 0; k < n; k++) {
      const lip = m === 'grass' && (k === n - 1 || (k === n - 2 && r() < .45)) ? top : side;
      const z0 = h * k / n, z1 = h * (k + 1) / n + e;
      quad(P(i * q, s, z0), P(i * q + q + e, s, z0), P(i * q + q + e, s, z1), P(i * q, s, z1), shade(lip, .86 * j()));
      quad(P(s, i * q, z0), P(s, i * q + q + e, z0), P(s, i * q + q + e, z1), P(s, i * q, z1), shade(lip, .64 * j()));
      quad(P(i * q, k * q, h), P(i * q + q + e, k * q, h), P(i * q + q + e, k * q + q + e, h), P(i * q, k * q + q + e, h), shade(top, 1.04 * j()));
    }
    if (m === 'glass') glow.push([P(0, s, 0), P(s, s, 0), P(s, s, h), P(0, s, h)], [P(s, 0, 0), P(s, s, 0), P(s, s, h), P(s, 0, h)]);
  }
  // Every cube goes in one list and is drawn from back to front.
  const V = [], add = (x, y, z, m, s, h) => V.push([x, y, z, m, s, h]), N = 15;
  const land = (x, y) => Math.hypot((x - 7) / 7.6, (y - 7) / 7.6) + Math.sin(x * 1.7 + y) * .05 < 1;
  const hill = (x, y) => { const d = Math.hypot(x - 2.5, y - 3); return d < 1.7 ? 3 : d < 2.9 ? 2 : d < 4 ? 1 : 0; };
  const pond = (x, y) => Math.hypot(x - 11.4, (y - 3.6) * 1.1) < 2.3;
  const road = (x, y) => (y === 9 && x > 3 && x < 14) || (x === 8 && y > 8);
  for (let x = 0; x < N; x++) for (let y = 0; y < N; y++) if (land(x, y)) {
    const top = hill(x, y), depth = Math.max(1, Math.round(6 - Math.hypot(x - 7, y - 7) * .62 + Math.sin(x * 2 + y * 3)));
    for (let z = -depth; z <= top; z++) if (z === top || !land(x + 1, y) || !land(x, y + 1) || hill(x + 1, y) < z || hill(x, y + 1) < z)
      add(x, y, z, z < -2 ? 'stone' : z < top ? 'dirt' : pond(x, y) ? 'water' : pond(x + 1, y) || pond(x - 1, y) || pond(x, y + 1) || pond(x, y - 1) ? 'sand' : road(x, y) ? 'path' : 'grass', 1, pond(x, y) && z === top ? .75 : 1);
  }
  const tree = (x, y, t = 3) => {
    const b = hill(x, y) + 1;
    for (let i = 0; i < t; i++) add(x, y, b + i, 'log');
    for (let a = -2; a <= 2; a++) for (let c = -2; c <= 2; c++) for (let z = 0; z < 3; z++) { const d = Math.abs(a) + Math.abs(c) + (z === 2 ? 1.6 : z ? 0 : .5); if (d < 3.2 && !(d > 2.6 && r() < .35)) add(x + a, y + c, b + t - 1 + z, 'petal'); }
  };
  tree(2, 3, 4); tree(7, 1); tree(1, 9, 2);
  // Cottage
  for (let x = 5; x < 8; x++) for (let y = 5; y < 8; y++) for (let z = 1; z < 3; z++) if (x === 7 || y === 7) add(x, y, z, x === 6 && y === 7 && z === 1 ? 'board' : (x === 7 && y === 6 && z === 2) || (x === 5 && y === 7 && z === 2) ? 'glass' : 'plank');
  for (let i = 0; i < 2; i++) for (let x = 4 + i; x < 9 - i; x++) for (let y = 4 + i; y < 9 - i; y++) add(x, y, 3 + i, 'roof', 1, .8);
  add(6, 6, 4.8, 'roof', 1, .6);
  // Market stall
  for (const [x, y] of [[10, 10], [12, 10], [10, 11], [12, 11]]) { add(x + .4, y + .4, 1, 'log', .25, 2); }
  for (let x = 10; x < 13; x++) { add(x, 11, 1, 'plank', 1, .8); for (let y = 10; y < 12; y++) add(x, y, 3, x % 2 ? 'white' : 'red', 1, .45); }
  add(10.3, 11.3, 1.8, '#5da843', .4, .4); add(11.2, 11.3, 1.8, '#ffd24a', .4, .4); add(12.1, 11.3, 1.8, '#d5382a', .4, .4);
  // Notice board
  for (const y of [11, 13]) add(4.4, y, 1, 'log', .25, 2.2);
  for (let i = 0; i < 9; i++) for (let k = 0; k < 5; k++) add(4.5, 11 + i * .25, 1.7 + k * .25, k && k < 4 && i % 3 && i < 8 ? '#fdfaf4' : '#7a4d2f', .25, .25);
  // Players
  const man = (x, y, z, shirt, legs, skin, hair) => { add(x, y + .06, z, legs, .3, .6); add(x, y + .36, z, legs, .3, .6); add(x, y - .2, z + .6, skin, .24, .6); add(x, y + .06, z + .6, shirt, .6, .65); add(x, y + .68, z + .6, skin, .24, .6); add(x + .02, y + .08, z + 1.25, skin, .55, .38); add(x, y + .06, z + 1.63, hair, .6, .2); };
  man(8.2, 9.2, 1, '#2f87b5', '#33406e', '#e8b48a', '#4a2c1a'); man(6.2, 12.1, 1, '#d5382a', '#4a3a33', '#9a6240', '#1f1c22'); man(11.2, 9.2, 1, '#f3c13a', '#3c6b3a', '#f1c9a5', '#b5452a');
  for (const [x, y] of [[9, 12], [3, 7], [10, 7], [5, 10], [12, 7], [7, 13]]) add(x + .4, y + .4, 1, 'leaf', .16, .35), add(x + .33, y + .33, 1.35, r() < .5 ? '#ffd24a' : '#fdfaf4', .3, .2);
  V.sort((a, b) => (a[0] + a[1] + (a[4] || 1) + a[2] * .9) - (b[0] + b[1] + (b[4] || 1) + b[2] * .9) || a[2] - b[2]);

  // Clouds sit behind the island; petals blow past in front.
  const cloud = (x, y, k) => { g.fillStyle = dark ? 'rgba(190,205,240,.22)' : 'rgba(255,255,255,.85)'; [[0, 0, 5, 1], [1, -1, 3, 1], [-1, 1, 7, 1]].forEach(([a, b, w, h]) => g.fillRect(x + a * k, y + b * k, w * k, h * k)); };
  g.save(); g.translate(W / 2, 565); g.scale(1.32, 1.32); g.translate(-W / 2, -500);
  for (const v of V) cube(...v);
  if (dark) {
    g.globalCompositeOperation = 'source-atop'; g.fillStyle = 'rgba(16,24,66,.45)'; g.fillRect(-W, -H, W * 3, H * 3); g.globalCompositeOperation = 'source-over';
    for (const q of glow) quad(...q, '#ffdf8a');
  }
  g.restore(); g.globalCompositeOperation = 'destination-over';
  if (dark) { g.fillStyle = '#f7efcf'; g.fillRect(930, 70, 84, 84); g.fillStyle = '#ddd2a8'; g.fillRect(951, 91, 21, 21); g.fillRect(982, 122, 14, 14); g.fillStyle = '#fff'; for (let i = 0; i < 40; i++) g.fillRect(r() * W | 0, r() * 480 | 0, 5, 5); }
  cloud(60, 150, 30); cloud(900, 230, 34); cloud(40, 760, 24); cloud(960, 800, 26);
  g.globalCompositeOperation = 'source-over';
  g.fillStyle = '#f8b1cd'; for (let i = 0; i < 26; i++) { const s = 6 + r() * 7 | 0; g.fillRect(130 + r() * 900 | 0, 260 + r() * 640 | 0, s, s); }
}
// Line icons for the boards, and the logo cube.
const LINE = {
  announcements: 'M4 10v4h3l8 5V5l-8 5zM18.5 9a4 4 0 0 1 0 6', rules: 'M5 4h11a3 3 0 0 1 3 3v13H8a3 3 0 0 1-3-3zM5 17a3 3 0 0 1 3-3h11M9 8h6', general: 'M4 5h16v11h-9l-5 4v-4H4zM8 9h8M8 12h5',
  introductions: 'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18zM8.5 14.5a4.5 4.5 0 0 0 7 0M9 9.5v.5M15 9.5v.5', builds: 'M3 11l9-7 9 7M6 9v11h12V9M10 20v-6h4v6', trading: 'M4 8h14l-4-4M20 16H6l4 4', suggestions: 'M9 18h6M10 21h4M12 3a6 6 0 0 0-3.5 10.9V15h7v-1.1A6 6 0 0 0 12 3z',
  bugs: 'M8 9a4 4 0 0 1 8 0v6a4 4 0 0 1-8 0zM8 12H4M20 12h-4M8 8L5 5M16 8l3-3M8 16l-3 3M16 16l3 3', appeals: 'M6 11h12v9H6zM8.5 11V7.500a3.500 3.500 0 0 1 7 0V11M12 14.500v2',
};
const icon = n => `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="${LINE[n] || LINE.general}"/></svg>`;
const logo = '<svg viewBox="0 0 32 32" aria-hidden="true"><path fill="#ffcb30" d="M16 2l13 7-13 7L3 9z"/><path fill="#2f73ee" d="M3 9l13 7v14L3 23z"/><path fill="#ee4b70" d="M29 9l-13 7v14l13-7z"/></svg>';
return { pic, face, icon, logo, island, names: Object.keys(PIX).slice(0, 7).concat('tower1', 'tower2', 'tower3') };
})();
