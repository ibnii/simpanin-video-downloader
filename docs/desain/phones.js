// Layar contoh Simpanin untuk tiap arah desain. Semua HP memakai satu state yang sama.
const P = {
  yt: 'YouTube', tt: 'TikTok', pd: 'PineDrama', ig: 'Instagram', wa: 'WhatsApp',
};

const PATHS = {
  download: '<path d="M12 4v11M7 10.5l5 5 5-5M5 20h14"/>',
  status: '<circle cx="12" cy="12" r="3.2"/><path d="M12 3.5a8.5 8.5 0 0 1 8.5 8.5M18 18a8.5 8.5 0 0 1-12 0M3.5 12A8.5 8.5 0 0 1 7 5.2"/>',
  history: '<path d="M9 6h11M9 12h11M9 18h11M4.5 6h.01M4.5 12h.01M4.5 18h.01"/>',
  settings: '<path d="M4 7h9M19 7h1M4 17h1M11 17h9"/><circle cx="16" cy="7" r="2.6"/><circle cx="8" cy="17" r="2.6"/>',
  paste: '<path d="M9 4.5H6.5A1.5 1.5 0 0 0 5 6v13a1.5 1.5 0 0 0 1.5 1.5h11A1.5 1.5 0 0 0 19 19V6a1.5 1.5 0 0 0-1.5-1.5H15"/><rect x="9" y="3" width="6" height="4" rx="1"/>',
  close: '<path d="M6 6l12 12M18 6L6 18"/>',
  back: '<path d="M20 12H5M11 5.5L4.5 12l6.5 6.5"/>',
  check: '<path d="M5 12.5l4.5 4.5L19 7.5"/>',
  lock: '<rect x="6" y="11" width="12" height="9" rx="1.5"/><path d="M8.5 11V8a3.5 3.5 0 0 1 7 0v3"/>',
  play: '<path d="M8 5.5v13l10.5-6.5z" fill="currentColor"/>',
  music: '<path d="M9.5 17.5V6l9-2v11.5"/><circle cx="7" cy="17.5" r="2.5"/><circle cx="16" cy="15.5" r="2.5"/>',
  more: '<path d="M12 5.5h.01M12 12h.01M12 18.5h.01" stroke-width="3"/>',
  retry: '<path d="M19 12a7 7 0 1 1-2.2-5.1M19 4v4h-4"/>',
  chev: '<path d="M9 6l6 6-6 6"/>',
  search: '<circle cx="11" cy="11" r="6"/><path d="M15.5 15.5L20 20"/>',
  warn: '<path d="M12 4L3 19.5h18zM12 10v4.5M12 17h.01"/>',
  folder: '<path d="M4 18.5v-12h5.5l2 2.5H20v9.5z"/>',
  photo: '<rect x="4" y="5" width="16" height="14" rx="1.5"/><path d="M4.5 16l4.5-4.5 4 4 2.5-2.5 4 4"/>',
};
const ic = (n, c = '') => `<svg class="ic ${c}" viewBox="0 0 24 24" aria-hidden="true">${PATHS[n]}</svg>`;

// Sampul contoh: bidang geometris, bukan tiruan foto.
const COVERS = {
  hujan: ['#1D3F73', '#F2B84B', '#8FB6E8', '<circle cx="70" cy="34" r="17" fill="B"/><path d="M0 92L46 58l54 40v52H0z" fill="C"/>', 'Cinta di Musim Hujan'],
  nyonya: ['#7A1531', '#F6C9B6', '#D9486A', '<path d="M50 14a34 34 0 0 1 34 34v102H16V48a34 34 0 0 1 34-34z" fill="C"/><circle cx="50" cy="52" r="17" fill="B"/>', 'Rahasia Nyonya Kedua'],
  mie: ['#E8A22B', '#FFF3D6', '#B7361F', '<path d="M12 74h76a38 38 0 0 1-76 0z" fill="C"/><path d="M22 66q7-9 14 0t14 0 14 0 14 0" fill="none" stroke="B" stroke-width="6"/>'],
  senja: ['#F08A5B', '#FFE3A8', '#5C3A73', '<circle cx="50" cy="80" r="25" fill="B"/><path d="M0 84h100v66H0z" fill="C"/>'],
  kopi: ['#3E2A22', '#F3E2C9', '#B98352', '<circle cx="50" cy="74" r="34" fill="B"/><circle cx="50" cy="74" r="25" fill="C"/>'],
  oren: ['#2F7F79', '#F5A24B', '#FBE6C8', '<path d="M22 112V48l18 16h20l18-16v64z" fill="B"/><path d="M40 112a10 10 0 0 1 20 0z" fill="C"/>'],
  bola: ['#1F6B4F', '#F4F1E4', '#2F8A66', '<path d="M0 40h100v30H0zM0 100h100v30H0z" fill="C"/><circle cx="50" cy="75" r="22" fill="B"/>'],
  kota: ['#F3C98B', '#2C4A6E', '#D9704A', '<path d="M8 150V70h26v80zM40 150V40h24v110z" fill="B"/><path d="M68 150V86h26v64z" fill="C"/>'],
  s1: ['#C7D9A8', '#3F7A45', '#F5F1DC', '<circle cx="50" cy="52" r="24" fill="B"/><path d="M46 60h8v90h-8z" fill="C"/>'],
  s2: ['#2E3A66', '#F4D35E', '#7C8FD0', '<path d="M0 110L30 66l22 28 18-22 30 38v40H0z" fill="C"/><circle cx="72" cy="38" r="10" fill="B"/>'],
  s3: ['#F2C6CF', '#C23B5A', '#FFF6EF', '<rect x="26" y="44" width="48" height="62" rx="6" fill="B"/><circle cx="50" cy="75" r="14" fill="C"/>'],
};
function cover(id, titled) {
  if (id === 'bunny') return '<img src="bunny.png" alt="">';
  const [a, b, c, art, title] = COVERS[id];
  const svg = art.replaceAll('"B"', `"${b}"`).replaceAll('"C"', `"${c}"`);
  return `<svg viewBox="0 0 100 150" preserveAspectRatio="xMidYMid slice" style="background:${a}" aria-hidden="true">${svg}</svg>${titled && title ? `<b class="ctitle">${title}</b>` : ''}`;
}
const thumb = (h, cls = '', titled = false) =>
  `<span class="th ${cls}">${h.k === 'a' ? `<span class="aud">${ic('music')}</span>` : cover(h.c, titled)}${h.k === 'v' && !titled ? `<i class="pl">${ic('play')}</i>` : ''}</span>`;

const HIST = [
  { id: 1, p: 'pd', t: 'Cinta di Musim Hujan', st: 'run', pr: 66, sub: '12 dari 18 episode', c: 'hujan', k: 's', n: 18, d: 12 },
  { id: 2, p: 'yt', t: 'Big Buck Bunny 60fps 4K', st: 'run', pr: 45, sub: '1080p, 45%', c: 'bunny', k: 'v' },
  { id: 3, p: 'tt', t: 'Resep mie goreng tek-tek', st: 'fail', sub: 'Koneksi terputus. Periksa internet, lalu coba lagi.', c: 'mie', k: 'v' },
  { id: 4, p: 'ig', t: 'Senja di Parangtritis', st: 'done', sub: '24,5 MB', place: 'Galeri', c: 'senja', k: 'v' },
  { id: 5, p: 'pd', t: 'Rahasia Nyonya Kedua', st: 'done', sub: '24 episode', place: 'Pribadi', c: 'nyonya', k: 's', n: 24, d: 24 },
  { id: 6, p: 'yt', t: 'Kopi susu, versi akustik', st: 'done', sub: '4,1 MB', place: 'Pribadi', c: 'kopi', k: 'a' },
  { id: 7, p: 'tt', t: 'Kucing oren di pasar', st: 'done', sub: '8,7 MB', place: 'Galeri', c: 'oren', k: 'v' },
];
// Koleksi per platform: judul, sampul, jenis (s = drama), ukuran MB, jumlah episode.
const COL = {
  yt: [['Big Buck Bunny 60fps 4K', 'bunny', 'v', 310], ['Kopi susu, versi akustik', 'kopi', 'a', 4.1], ['Keliling kota lama', 'kota', 'v', 186], ['Gol terbaik pekan ini', 'bola', 'v', 92], ['Hujan untuk tidur', 'hujan', 'a', 58]],
  tt: [['Kucing oren di pasar', 'oren', 'v', 8.7], ['Trik lipat baju', 's3', 'v', 5.2], ['Pendakian pagi', 's2', 'v', 11.4], ['Resep mie kuah', 'mie', 'i', 1.3]],
  pd: [['Rahasia Nyonya Kedua', 'nyonya', 's', 1800, 24], ['Cinta di Musim Hujan', 'hujan', 's', 960, 12]],
  ig: [['Senja di Parangtritis', 'senja', 'v', 24.5], ['Pohon depan rumah', 's1', 'i', 2.1], ['Sudut kota', 'kota', 'i', 1.8], ['Kopi pagi', 'kopi', 'i', 1.6], ['Puncak malam', 's2', 'v', 16.2], ['Oren tidur', 'oren', 'i', 1.2]],
  wa: [['Status video', 's2', 'v', 3.2], ['Status foto', 's3', 'i', 0.4], ['Status foto', 's1', 'i', 0.3]],
};
const KINDS = { v: 'Video', i: 'Foto', a: 'Audio', s: 'Drama' };
const size = (mb) => (mb >= 1000 ? `${(mb / 1000).toFixed(1)} GB` : mb >= 10 ? `${Math.round(mb)} MB` : `${mb.toFixed(1)} MB`).replace('.', ',');
const colMeta = (k) => `${COL[k].length} ${k === 'pd' ? 'drama' : 'file'}, ${size(COL[k].reduce((n, x) => n + x[3], 0))}`;
const colItem = ([t, c, k]) => ({ t, c, k });
const QUAL = [
  ['2160p', '1,6 GB', '4K'], ['1440p', '820 MB', 'Sangat tajam'], ['1080p', '310 MB', 'Tajam'], ['720p', '170 MB', 'Cukup untuk HP'], ['480p', '92 MB', 'Hemat kuota'], ['360p', '54 MB', 'Paling kecil'],
];
const AUDIO = [['Audio M4A', '10 MB', 'Kualitas asli'], ['Audio MP3', '12 MB', 'Cocok di semua pemutar']];
const DONE_EPS = 12, FREE_EPS = 40, ALL_EPS = 48;

const S = {
  screen: 'home', q: '1080p', sel: new Set([13, 14, 15, 16, 17, 18]), gal: true, filter: null,
  plat: 'yt', kind: null,
  stat: new Set([0, 3]), statFilter: 'Semua', galp: new Set(['yt', 'tt', 'ig', 'wa']), wifi: false, more: false, hue: 155, snack: '',
};

const act = (a, v = '') => `data-act="${a}" data-v="${v}"`;
const sw = (on) => `<span class="sw ${on ? 'on' : ''}"><i></i></span>`;
const bar = (n) => `<span class="bar"><i style="width:${n}%"></i></span>`;
const running = () => HIST.filter((h) => h.st === 'run');
const shown = () => HIST.filter((h) => !S.filter || h.p === S.filter);
const meta = (h) => [P[h.p], h.sub, h.place].filter(Boolean).join(' · ');

/* ---------- potongan bersama ---------- */

const TABS = [['home', 'Unduh', 'download'], ['status', 'Status', 'status'], ['riwayat', 'Riwayat', 'history'], ['atur', 'Pengaturan', 'settings']];
const TABS5 = [TABS[0], ['koleksi', 'Koleksi', 'folder'], ...TABS.slice(1)];
const tabBar = (tabs = TABS5) => `<nav class="nav">${tabs.map(([s, l, i]) =>
  `<button class="${tabOf() === s ? 'on' : ''}" ${act('go', s)}><span class="ni">${ic(i)}${s === 'riwayat' ? '<em>2</em>' : ''}</span><span>${l}</span></button>`).join('')}</nav>`;
const focused = () => ['kualitas', 'episode', 'proses', 'gagal', 'pembaruan'].includes(S.screen);
const tabOf = () => (['status', 'riwayat', 'atur'].includes(S.screen) ? S.screen : ['koleksi', 'platform'].includes(S.screen) ? 'koleksi' : S.screen === 'pembaruan' ? 'atur' : 'home');

const dock = (label = 'Tempel link') => `<div class="dock"><button class="field" ${act('paste')}><span>Ketik link…</span></button><button class="btn" ${act('paste')}>${ic('paste')}${label}</button></div>`;

const trail = (h) => h.st === 'run' ? `<button class="ib" aria-label="Batalkan" ${act('snack', 'Unduhan dibatalkan')}>${ic('close')}</button>`
  : h.st === 'fail' ? `<button class="ib" aria-label="Coba lagi" ${act('snack', 'Mencoba lagi')}>${ic('retry')}</button>`
    : `<button class="ib" aria-label="Menu lainnya" ${act('snack', 'Bagikan, pindahkan, atau hapus')}>${ic('more')}</button>`;
const row = (h) => `<div class="row p-${h.p} ${h.st}">${thumb(h)}<div class="rt"><b>${h.t}</b><small>${meta(h)}</small>${h.st === 'run' ? bar(h.pr) : ''}</div>${trail(h)}</div>`;

const chips = () => `<div class="chips">${[[null, 'Semua'], ...['yt', 'tt', 'pd', 'ig'].map((k) => [k, P[k]])].map(([k, l]) =>
  `<button class="chip ${S.filter === k ? 'on' : ''}" ${act('filter', k ?? '')}>${l}</button>`).join('')}</div>`;

const histList = (heads = ['Berjalan', 'Perlu dicek', 'Selesai']) => {
  const g = [shown().filter((h) => h.st === 'run'), shown().filter((h) => h.st === 'fail'), shown().filter((h) => h.st === 'done')];
  return g.map((list, i) => (list.length ? `<h3>${heads[i]}</h3><div class="list">${list.map(row).join('')}</div>` : '')).join('');
};

const galRow = (explain) => `<button class="galrow" role="switch" aria-checked="${S.gal}" ${act('gal')}><span><b>Simpan ke galeri</b>${explain ? `<small>${S.gal ? 'Tetap ada walau Simpanin dihapus' : 'Hanya di Simpanin, ikut hilang jika aplikasi dihapus'}</small>` : ''}</span>${sw(S.gal)}</button>`;
const foot = (label, off, explain = true) => `<div class="foot">${galRow(explain)}<button class="btn big" ${off ? 'disabled' : ''} ${act('dl')}>${label}</button></div>`;
const qLabel = () => 'Unduh ' + S.q.replace('Audio', 'audio');
const selCount = () => S.sel.size;
const epLabel = () => (selCount() ? `Unduh ${selCount()} episode` : 'Pilih episode');
const BUNNY = { c: 'bunny', k: 'x' }, DRAMA = HIST[0];

const topBar = (title, extra = '', icon = 'close', to = 'home') => `<header class="top"><button class="ib" aria-label="Kembali" ${act('go', to)}>${ic(icon)}</button><b>${title}</b>${extra}</header>`;

function eps(cell) {
  let out = '';
  for (let n = 1; n <= ALL_EPS; n++) {
    const st = n <= DONE_EPS ? 'got' : n > FREE_EPS ? 'locked' : S.sel.has(n) ? 'sel' : 'free';
    out += cell(n, st);
  }
  return out;
}
const epCell = (n, st) => `<button class="ep ${st}" ${st === 'locked' ? 'disabled' : act('ep', n)} aria-label="Episode ${n}${st === 'got' ? ', sudah diunduh' : st === 'locked' ? ', terkunci' : st === 'sel' ? ', dipilih' : ''}"><span>${n}</span>${st === 'locked' ? ic('lock') : st === 'sel' || st === 'got' ? ic('check') : ''}</button>`;
const quick = () => `<div class="chips quick"><button class="chip" ${act('next', 6)}>6 berikutnya</button><button class="chip" ${act('next', 28)}>Semua yang belum</button><button class="chip" ${act('next', 0)}>Kosongkan</button></div>`;

const STAT = ['s1', 's2', 'senja', 's3', 'oren', 'mie', 'kopi', 's2', 's1'];
function statusBody(square) {
  return `<div class="stgrid ${square ? 'sq' : ''}">${STAT.map((c, i) => ({ c, i, v: i % 3 === 1 })).filter((x) => S.statFilter === 'Semua' || (S.statFilter === 'Video') === x.v).map(({ c, i, v }) =>
    `<button class="st ${S.stat.has(i) ? 'on' : ''}" ${act('stat', i)} aria-label="Status ${v ? 'video' : 'foto'} ${i + 1}">${cover(c)}${v ? `<i class="pl">${ic('play')}</i>` : ''}<i class="tick">${S.stat.has(i) ? ic('check') : ''}</i></button>`).join('')}</div>`;
}
const statFilters = () => `<div class="chips">${['Semua', 'Foto', 'Video'].map((l) => `<button class="chip ${S.statFilter === l ? 'on' : ''}" ${act('statf', l)}>${l}</button>`).join('')}</div>`;
const statFoot = () => (S.stat.size ? `<div class="foot slim"><button class="btn big" ${act('savestat')}>Simpan ${S.stat.size} status</button></div>` : '');

const setRow = (l, sub, right, a) => `<button class="srow" ${a}><span><b>${l}</b>${sub ? `<small>${sub}</small>` : ''}</span>${right}</button>`;
function settingsBody(d) {
  return `<h3>Simpan ke galeri</h3><div class="sgroup">${Object.entries(P).map(([k, l]) => setRow(l, '', sw(S.galp.has(k)), act('galp', k))).join('')}</div>
  <p class="note">Jika dimatikan, file hanya terlihat di Riwayat dan ikut terhapus saat aplikasi dihapus. Berlaku untuk unduhan berikutnya.</p>
  <h3>Unduhan</h3><div class="sgroup">${setRow('Kualitas video utama', '', `<span class="val">1080p</span>`, act('snack', 'Membuka pilihan kualitas'))}${setRow('Hanya lewat Wi-Fi', '', sw(S.wifi), act('wifi'))}</div>
  <h3>Tampilan</h3><div class="seg">${[['', 'Ikuti sistem'], ['light', 'Terang'], ['dark', 'Gelap']].map(([m, l]) => `<button class="${(m && document.body.dataset.mode === m) ? 'on' : ''}" ${act('mode', m)}>${l}</button>`).join('')}</div>
  ${d === 'luwes' ? `<div class="seeds"><span>Warna mengikuti wallpaper</span>${[155, 35, 255, 320].map((h) => `<button style="--h:${h}" class="${S.hue === h ? 'on' : ''}" aria-label="Contoh warna ${h}" ${act('hue', h)}></button>`).join('')}</div>` : ''}
  ${d === 'kini' ? '' : `<h3>Aplikasi</h3><div class="sgroup">${setRow('Pembaruan Simpanin', `Versi ${APP_VERSION}`, `<span class="val">${UPD.st === 'new' ? '<em class="newtag">Ada yang baru</em>' : ''}${ic('chev')}</span>`, act('go', 'pembaruan'))}</div>`}
  <h3>Mesin unduh</h3><div class="sgroup">${setRow('Perbarui mesin', 'Versi 2026.12.20', `<span class="val">${ic('retry')}</span>`, act('snack', 'Mesin unduh sudah terbaru'))}</div>`;
}

/* ---------- layar proses dan gagal ---------- */

function loading(d) {
  if (d === 'kini') return `<h1>Unduh</h1><div class="mid"><span class="spin"></span><b>Memproses YouTube...</b><p>YouTube bisa butuh sampai 30 detik saat pertama kali.</p><button class="btn out" ${act('go', 'home')}>Batal</button></div>`;
  return `${topBar('YouTube')}<div class="pad"><span class="skel media"></span><span class="skel l1"></span><span class="skel l2"></span><div class="stage"><b>Membaca link</b><p>YouTube bisa butuh sampai 30 detik saat pertama kali. Anda boleh pindah layar, hasilnya menunggu di sini.</p>${'<span class="bar ind"><i></i></span>'}</div></div><div class="foot slim"><button class="btn out big" ${act('go', 'home')}>Batal</button></div>`;
}
function failed(d) {
  if (d === 'kini') return `<h1>Unduh</h1><div class="mid">${ic('warn', 'bad')}<p class="em">Konten ini privat, jadi tidak bisa diunduh.</p><button class="btn" ${act('paste')}>Coba lagi</button><button class="btn txt" ${act('go', 'home')}>Kembali</button></div>`;
  return `${topBar('Instagram')}<div class="pad failbox">${ic('warn', 'bad')}<h2>Konten ini privat</h2><p>Pemilik akun membatasi siapa yang bisa melihatnya. Mencoba lagi tidak akan membantu.</p><p class="link">instagram.com/reel/C9xQ…</p></div><div class="foot slim"><button class="btn big" ${act('paste')}>${ic('paste')}Tempel link lain</button></div>`;
}

/* ---------- arah desain ---------- */

const D = {};

D.kini = {
  nav: () => tabBar(TABS),
  home: () => `<h1>Unduh</h1><div class="pad"><button class="tf" ${act('paste')}>https://...</button><button class="btn big" ${act('paste')}>${ic('paste')}Tempel link</button><small class="mut">YouTube, TikTok, PineDrama, Instagram</small></div>`,
  kualitas: () => `${topBar('YouTube')}<div class="pad">${thumb(BUNNY, 'wide')}<div><b class="tt">Big Buck Bunny 60fps 4K - Official Blender Foundation Short Film</b><small class="mut">Blender · 10:35</small></div><b class="lb">Video</b><div class="chips wrap">${QUAL.map(([q]) => `<button class="chip ${S.q === q ? 'on' : ''}" ${act('q', q)}>${S.q === q ? ic('check') : ''}${q}</button>`).join('')}</div><b class="lb">Audio</b><div class="chips wrap">${AUDIO.map(([q]) => `<button class="chip ${S.q === q ? 'on' : ''}" ${act('q', q)}>${S.q === q ? ic('check') : ''}${q}</button>`).join('')}</div></div>${foot(qLabel(), false, false)}`,
  episode: () => `<header class="top ephead"><button class="ib" aria-label="Kembali" ${act('go', 'home')}>${ic('back')}</button>${thumb(DRAMA, 'p34')}<span><b>${DRAMA.t}</b><small>48 episode · 8 terkunci</small></span></header><div class="links"><button ${act('next', 28)}>Pilih semua</button><button ${act('next', 6)}>Pilih rentang</button></div><div class="eps">${eps((n, st) => epCell(n, st === 'got' ? (S.sel.has(n) ? 'sel' : 'free') : st))}</div>${foot(epLabel(), !selCount(), false)}`,
  riwayat: () => `<h1>Riwayat</h1>${chips()}<h3>Berjalan</h3>${shown().filter((h) => h.st === 'run').map(row).join('')}<h3>Selesai</h3>${shown().filter((h) => h.st !== 'run').map(row).join('')}`,
  status: () => `<h1>Status WhatsApp</h1>${statFilters()}${statusBody(true)}${statFoot()}`,
};

D.rapi = {
  nav: () => (focused() ? '' : tabBar()),
  home: () => `<h1>Unduh</h1><div class="pad"><div class="combo"><button class="tf" ${act('paste')}>Ketik atau tempel link</button><button class="btn" ${act('paste')}>${ic('paste')}Tempel</button></div><small class="mut">YouTube, TikTok, PineDrama, Instagram. Bisa juga lewat tombol Bagikan di aplikasinya.</small></div>
    <h3>Sedang berjalan</h3><div class="list">${running().map(row).join('')}</div>
    <h3 class="more">Terakhir disimpan<button ${act('go', 'koleksi')}>Lihat semua</button></h3><div class="strip">${HIST.filter((h) => h.st === 'done').map((h) => `<button ${act('go', 'riwayat')}>${thumb(h)}<small>${h.t}</small></button>`).join('')}</div>`,
  kualitas: () => `${topBar('YouTube')}<div class="pad">${thumb(BUNNY, 'wide')}<div><b class="tt">Big Buck Bunny 60fps 4K</b><small class="mut">Blender · 10:35</small></div><b class="lb">Video</b><div class="tiles">${QUAL.map(([q, s]) => `<button class="tile ${S.q === q ? 'on' : ''}" ${act('q', q)}><b>${q}</b><small>${s}</small></button>`).join('')}</div><b class="lb">Audio saja</b><div class="tiles two">${AUDIO.map(([q, s]) => `<button class="tile ${S.q === q ? 'on' : ''}" ${act('q', q)}><b>${q.replace('Audio ', '')}</b><small>${s}</small></button>`).join('')}</div></div>${foot(qLabel())}`,
  episode: () => `<header class="top ephead"><button class="ib" aria-label="Kembali" ${act('go', 'home')}>${ic('back')}</button>${thumb(DRAMA, 'p34')}<span><b>${DRAMA.t}</b><small>48 episode, 12 sudah ada, 8 terkunci</small></span></header>${quick()}<div class="eps">${eps(epCell)}</div>${foot(epLabel(), !selCount())}`,
  riwayat: () => `<div class="hrow"><h1>Riwayat</h1><button class="ib" aria-label="Cari" ${act('snack', 'Cari di riwayat')}>${ic('search')}</button></div>${chips()}${histList()}`,
  status: () => `<h1>Status WhatsApp</h1>${statFilters()}${statusBody()}${statFoot()}`,
};

const rakHead = (t) => `<div class="hrow"><h1>${t}</h1><button class="ib" aria-label="Cari" ${act('snack', 'Cari di koleksi')}>${ic('search')}</button></div>`;
const rakSeg = () => `<div class="seg">${[['home', 'Terbaru'], ['koleksi', 'Per platform']].map(([v, l]) => `<button class="${(S.screen === 'koleksi') === (v === 'koleksi') ? 'on' : ''}" ${act('go', v)}>${l}</button>`).join('')}</div>`;
D.rak = {
  nav: () => (focused() ? '' : `${['home', 'riwayat', 'koleksi'].includes(S.screen) ? dock() : ''}<nav class="nav">${[['home', 'Koleksi', 'photo'], ['status', 'Status', 'status'], ['atur', 'Pengaturan', 'settings']].map(([s, l, i]) => `<button class="${(['riwayat', 'koleksi'].includes(tabOf()) ? 'home' : tabOf()) === s ? 'on' : ''}" ${act('go', s)}><span class="ni">${ic(i)}</span><span>${l}</span></button>`).join('')}</nav>`),
  home: () => `${rakHead('Koleksi')}${rakSeg()}<div class="shelf">${shown().map((h, i) => `<button class="poster ${h.k === 's' ? 'tall' : ''} ${h.st}" ${act('open', h.k === 's' ? 'episode' : '')}>${thumb(h, '', h.k === 's')}
      ${h.st === 'run' ? `<span class="ov">${h.pr}%${bar(h.pr)}</span>` : h.st === 'fail' ? `<span class="ov bad">${ic('retry')}Coba lagi</span>` : ''}<span class="cap"><b>${h.t}</b><small>${h.st === 'fail' ? 'Koneksi terputus' : [P[h.p], h.k === 's' || h.st === 'run' ? h.sub : h.place].filter(Boolean).join(', ')}</small></span></button>`).join('')}</div>`,
  kualitas: () => `<div class="bleed">${thumb(BUNNY)}<button class="ib float" aria-label="Tutup" ${act('go', 'home')}>${ic('close')}</button></div><div class="sheet"><b class="tt">Big Buck Bunny 60fps 4K</b><small class="mut">YouTube, Blender, 10:35</small><div class="radios">${(S.more ? QUAL : QUAL.slice(2, 5)).concat(S.more ? AUDIO : [AUDIO[1]]).map(([q, s, n]) => `<button class="radio ${S.q === q ? 'on' : ''}" ${act('q', q)}><i></i><span><b>${q}</b><small>${n}</small></span><em>${s}</em></button>`).join('')}</div>${S.more ? '' : `<button class="btn txt" ${act('more')}>Semua kualitas</button>`}</div>${foot(qLabel())}`,
  episode: () => `<div class="bleed drama">${cover('hujan')}<button class="ib float" aria-label="Kembali" ${act('go', 'home')}>${ic('back')}</button><div class="over"><h1>${DRAMA.t}</h1><small>48 episode, 12 sudah ada, 8 terkunci</small></div></div>${quick()}<div class="eps">${eps(epCell)}</div>${foot(epLabel(), !selCount())}`,
  status: () => `${`<h1>Status</h1>`}${statFilters()}${statusBody()}${statFoot()}`,
};
D.rak.riwayat = D.rak.home;

// Garis rute: tiap unduhan adalah satu jalur, tiap episode satu stasiun.
const route = (h) => {
  const n = h.k === 's' ? h.n : 2, d = h.k === 's' ? h.d : 0;
  const dots = Array.from({ length: n }, (_, i) => `<i class="${h.st === 'done' || i < d || (h.k !== 's' && i === 0) ? 'past' : ''} ${h.k === 's' && h.st === 'run' && i === d ? 'now' : ''}"></i>`).join('');
  return `<span class="track"><u style="width:${h.st === 'done' ? 100 : h.k === 's' ? (d / (n - 1)) * 100 : h.pr}%"></u>${dots}${h.k !== 's' && h.st === 'run' ? `<i class="now train" style="left:${h.pr}%"></i>` : ''}</span>`;
};
D.rute = {
  nav: () => (['home', 'riwayat'].includes(S.screen) ? dock() : ''),
  home: () => `<header class="rh"><h1>Simpanin</h1><button class="ib" aria-label="Koleksi" ${act('go', 'koleksi')}>${ic('folder')}</button><button class="ib" aria-label="Status WhatsApp" ${act('go', 'status')}>${ic('status')}</button><button class="ib" aria-label="Pengaturan" ${act('go', 'atur')}>${ic('settings')}</button></header>
    <div class="lines">${running().map((h) => `<div class="line p-${h.p}"><div class="lh"><span class="code">${P[h.p]}</span><b>${h.k === 's' ? h.d + ' dari ' + h.n : h.pr + '%'}</b><button class="ib" aria-label="Batalkan" ${act('snack', 'Unduhan dibatalkan')}>${ic('close')}</button></div><button class="lt" ${act('open', h.k === 's' ? 'episode' : '')}>${h.t}</button>${route(h)}<div class="ends"><span>${h.k === 's' ? 'Eps 1' : 'Link'}</span><span>${h.k === 's' ? 'Eps ' + h.n : 'Galeri'}</span></div></div>`).join('')}</div>
    <h3>Terhenti</h3>${HIST.filter((h) => h.st === 'fail').map((h) => `<div class="stop p-${h.p} fail"><i class="dot"></i><div><b>${h.t}</b><small>${h.sub}</small></div>${trail(h)}</div>`).join('')}
    <h3 class="more">Sampai<button ${act('go', 'koleksi')}>Per platform</button></h3><div class="stops">${HIST.filter((h) => h.st === 'done').map((h) => `<div class="stop p-${h.p}"><i class="dot"></i><div><b>${h.t}</b><small>${meta(h)}</small></div>${trail(h)}</div>`).join('')}</div>`,
  kualitas: () => `${topBar('YouTube')}<div class="pad p-yt"><div class="mini">${thumb(BUNNY)}<div><b class="tt">Big Buck Bunny 60fps 4K</b><small class="mut">Blender, 10:35</small></div></div><div class="qroute">${QUAL.concat(AUDIO).map(([q, s, n], i) => `<button class="qs ${S.q === q ? 'on' : ''} ${i === 6 ? 'branch' : ''}" ${act('q', q)}><i></i><b>${q}</b><small>${n}</small><em>${s}</em></button>`).join('')}</div></div>${foot(qLabel())}`,
  episode: () => `${topBar(DRAMA.t, '', 'back')}<p class="sum">48 episode, 12 sudah ada, 8 terkunci</p>${quick()}<div class="snake p-pd">${eps((n, st) => {
    const r = Math.floor((n - 1) / 6), c = (n - 1) % 6, rev = r % 2, col = rev ? 6 - c : c + 1;
    const next = n < DONE_EPS + 1 ? 'past' : n > FREE_EPS ? 'off' : '';
    const more = [next, c === 5 && n < ALL_EPS && 'turn', c === 0 && 'first', rev && 'rev'].filter(Boolean).join(' ');
    return epCell(n, st).replace('class="ep', `style="grid-column:${col};grid-row:${r + 1}" class="ep ${more}`);
  })}</div>${foot(epLabel(), !selCount())}`,
  status: () => `${topBar('Status WhatsApp', '', 'back')}${statFilters()}${statusBody()}${statFoot()}`,
  aturTop: () => topBar('Pengaturan', '', 'back'),
};
D.rute.riwayat = D.rute.home;

D.spanduk = {
  nav: () => (focused() ? '' : tabBar()),
  home: () => `<section class="ban"><h1>Simpanin</h1><p>YouTube, TikTok, PineDrama, Instagram</p><button class="btn huge" ${act('paste')}>${ic('paste')}Tempel link</button><button class="btn txt" ${act('paste')}>atau ketik sendiri</button></section>
    <h3>Lagi diunduh</h3><div class="cook">${running().map((h) => `<div class="ck p-${h.p}"><strong>${h.k === 's' ? h.d + '/' + h.n : h.pr + '%'}</strong><div><b>${h.t}</b><small>${P[h.p]}</small></div>${trail(h)}${bar(h.pr)}</div>`).join('')}</div><h3 class="more">Sudah jadi<button ${act('go', 'koleksi')}>Lihat semua</button></h3>${HIST.filter((h) => h.st === 'done').slice(0, 3).map(row).join('')}`,
  kualitas: () => `${topBar('YouTube')}<div class="pad"><div class="mini">${thumb(BUNNY)}<div><b class="tt">Big Buck Bunny 60fps 4K</b><small class="mut">Blender, 10:35</small></div></div><h2 class="mh vid">Video</h2><div class="menu">${QUAL.map(([q, s]) => `<button class="mi ${S.q === q ? 'on' : ''}" ${act('q', q)}><b>${q}</b><u></u><span>${s}</span></button>`).join('')}</div><h2 class="mh aud">Audio</h2><div class="menu">${AUDIO.map(([q, s]) => `<button class="mi ${S.q === q ? 'on' : ''}" ${act('q', q)}><b>${q.replace('Audio ', '')}</b><u></u><span>${s}</span></button>`).join('')}</div></div>${foot(qLabel())}`,
  episode: () => `${topBar(DRAMA.t, '', 'back')}<p class="sum">48 episode, 12 sudah ada, 8 terkunci</p>${quick()}<div class="eps">${eps(epCell)}</div>${foot(epLabel(), !selCount())}`,
  riwayat: () => `<h1>Riwayat</h1>${chips()}${histList(['Lagi diunduh', 'Gagal', 'Sudah jadi'])}`,
  status: () => `<h1>Status WA</h1>${statFilters()}${statusBody()}${statFoot()}`,
};

D.luwes = {
  nav: () => (focused() || (S.screen === 'status' && S.stat.size) ? '' : `<div class="ftool"><nav>${TABS5.slice(0, 4).map(([s, l, i]) => `<button class="${tabOf() === s ? 'on' : ''}" aria-label="${l}" ${act('go', s)}>${ic(i)}${tabOf() === s ? `<span>${l}</span>` : ''}</button>`).join('')}</nav><button class="fab" aria-label="Tempel link" ${act('paste')}>${ic('paste')}</button></div>`),
  home: () => `<div class="hrow"><h1>Mau simpan apa?</h1><button class="ib" aria-label="Pengaturan" ${act('go', 'atur')}>${ic('settings')}</button></div><button class="hero" ${act('open', 'episode')}><span class="htop">${thumb(DRAMA)}<span><small>PineDrama</small><b>${DRAMA.t}</b></span></span><strong>12<small>dari 18 episode</small></strong>${bar(66)}</button>
    <div class="list">${HIST.slice(1, 3).map(row).join('')}</div>
    <h3 class="more">Terakhir disimpan<button ${act('go', 'koleksi')}>Lihat semua</button></h3><div class="caro">${HIST.filter((h) => h.st === 'done').map((h) => `<button ${act('go', 'riwayat')}>${thumb(h)}<small>${h.t}</small></button>`).join('')}</div>`,
  kualitas: () => `${topBar('YouTube')}<div class="pad">${thumb(BUNNY, 'wide')}<div><b class="tt">Big Buck Bunny 60fps 4K</b><small class="mut">Blender, 10:35</small></div><div class="qgrid">${(S.more ? QUAL.concat(AUDIO) : [QUAL[2], QUAL[3], QUAL[4], AUDIO[1]]).map(([q, s, n]) => `<button class="qb ${S.q === q ? 'on' : ''}" ${act('q', q)}><b>${q.replace('Audio ', '')}</b><small>${S.q === q ? n : s}</small></button>`).join('')}</div>${S.more ? '' : `<button class="btn txt" ${act('more')}>Kualitas lainnya</button>`}</div>${foot(qLabel())}`,
  episode: () => `<header class="top ephead"><button class="ib" aria-label="Kembali" ${act('go', 'home')}>${ic('back')}</button><span><b>${DRAMA.t}</b><small>48 episode, 12 sudah ada</small></span>${thumb(DRAMA, 'p34')}</header>${quick()}<div class="eps">${eps(epCell)}</div>${foot(epLabel(), !selCount())}`,
  aturTop: () => topBar('Pengaturan', '', 'back'),
  riwayat: () => `<div class="hrow"><h1>Riwayat</h1><button class="ib" aria-label="Cari" ${act('snack', 'Cari di riwayat')}>${ic('search')}</button></div>${chips()}${histList()}`,
  status: () => `<h1>Status</h1>${statFilters()}${statusBody()}${statFoot()}`,
};

/* ---------- koleksi per platform ---------- */

const PK = Object.keys(COL);
const pics = (k, n) => COL[k].slice(0, n).map((x) => thumb(colItem(x), '', x[2] === 's')).join('');
const COLLECT = {
  rapi: () => `<h1>Koleksi</h1>${PK.map((k) => `<button class="crow" ${act('plat', k)}><span class="chead"><span><b>${P[k]}</b><small>${colMeta(k)}</small></span>${ic('chev')}</span><span class="cpics">${pics(k, 4)}</span></button>`).join('')}`,
  rak: () => `${rakHead('Koleksi')}${rakSeg()}${PK.map((k) => `<div class="shelfrow"><button class="chead" ${act('plat', k)}><span><b>${P[k]}</b><small>${colMeta(k)}</small></span>${ic('chev')}</button><div class="strip">${COL[k].map((x) => `<button aria-label="${x[0]}" ${act('snack', 'Membuka file')}>${thumb(colItem(x), '', x[2] === 's')}</button>`).join('')}</div></div>`).join('')}`,
  rute: () => `${topBar('Koleksi', '', 'back')}<div class="cmap">${PK.map((k) => `<button class="cline p-${k}" ${act('plat', k)}><span class="chead"><b>${P[k]}</b><small>${colMeta(k)}</small>${ic('chev')}</span><span class="track"><u style="width:100%"></u>${COL[k].map(() => '<i class="past"></i>').join('')}</span><span class="ends"><span>${COL[k].at(-1)[0]}</span><span>${COL[k][0][0]}</span></span></button>`).join('')}</div>`,
  spanduk: () => `<h1>Koleksi</h1><div class="blocks">${PK.map((k) => `<button class="blk b-${k}" ${act('plat', k)}><b>${P[k]}</b><span>${colMeta(k)}</span></button>`).join('')}</div>`,
  luwes: () => `<h1>Koleksi</h1><div class="mosaic">${PK.map((k) => `<button class="mos m-${k}" ${act('plat', k)}><span class="mpics">${pics(k, 3)}</span><b>${P[k]}</b><small>${colMeta(k)}</small></button>`).join('')}</div>`,
};
function platformScreen() {
  const all = COL[S.plat], kinds = [...new Set(all.map((x) => x[2]))];
  const list = all.filter((x) => !S.kind || x[2] === S.kind);
  return `${topBar(P[S.plat], `<button class="ib" aria-label="Cari" ${act('snack', `Cari di ${P[S.plat]}`)}>${ic('search')}</button>`, 'back', 'koleksi')}<p class="sum">${colMeta(S.plat)}</p>
  ${kinds.length > 1 ? `<div class="chips">${[null, ...kinds].map((k) => `<button class="chip ${S.kind === k ? 'on' : ''}" ${act('kind', k ?? '')}>${k ? KINDS[k] : 'Semua'}</button>`).join('')}</div>` : ''}
  <div class="files ${S.plat === 'pd' ? 'drama' : ''}">${list.map((x) => `<button ${x[2] === 's' ? act('go', 'episode') : act('snack', 'Membuka file')}>${thumb(colItem(x), '', x[2] === 's')}<b>${x[0]}</b><small>${x[4] ? `${x[4]} episode, ` : ''}${size(x[3])}</small></button>`).join('')}</div>`;
}

/* ---------- pembaruan aplikasi dari GitHub Releases ---------- */

const REPO = 'ibnii/simpanin-video-downloader', APP_VERSION = '1.1.0';
const UPD = { st: 'idle', mode: 'asli', rel: null, at: null, err: '' };
const esc = (t) => String(t).replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);
// Angka dibandingkan satu per satu, karena sebagai teks "1.10.0" dianggap lebih kecil dari "1.9.0".
function newer(a, b) {
  const [x, y] = [a, b].map((v) => v.replace(/^v/, '').split('.').map((n) => parseInt(n, 10) || 0));
  for (let i = 0; i < 3; i++) if ((x[i] || 0) !== (y[i] || 0)) return (x[i] || 0) > (y[i] || 0);
  return false;
}
const SAMPLE = { v: '1.2.0', date: '2026-12-27', mb: 89, notes: ['Tampilan baru.', 'Halaman Koleksi per platform.', 'Episode yang sudah diunduh kini diberi tanda.'] };
let checkId = 0;
async function checkUpdate() {
  const id = ++checkId;
  Object.assign(UPD, { st: 'check', rel: null, err: '' });
  window.redraw();
  const wait = new Promise((r) => setTimeout(r, 700));
  let next;
  try {
    if (UPD.mode === 'gagal') throw new Error('offline');
    let rel = SAMPLE;
    if (UPD.mode === 'asli') {
      const res = await fetch(`https://api.github.com/repos/${REPO}/releases/latest`, { headers: { Accept: 'application/vnd.github+json' }, cache: 'no-cache', signal: AbortSignal.timeout(15000) });
      if (res.status === 404) throw new Error('none');
      if (res.status === 403 || res.status === 429) throw new Error('limit');
      if (!res.ok) throw new Error('server');
      const j = await res.json();
      const apk = j.assets.find((a) => a.name.endsWith('arm64-v8a.apk'));
      rel = { v: j.tag_name.replace(/^v/, ''), date: j.published_at, mb: apk ? apk.size / 1e6 : null,
        // Hanya daftar pertama yang berisi perubahan. Daftar lain di catatan rilis berisi batasan dan cara pasang.
        notes: ((j.body || '').replaceAll('\r', '').match(/(^[-*] .*\n?)+/m)?.[0] || '').split('\n').filter(Boolean).map((l) => l.slice(2).replace(/[*`]/g, '')).slice(0, 5) };
    }
    next = { st: newer(rel.v, APP_VERSION) ? 'new' : 'ok', rel };
  } catch (e) {
    next = { st: 'fail', err: { limit: 'GitHub membatasi pengecekan untuk sementara. Coba lagi nanti.', none: 'Belum ada rilis di GitHub.', server: 'GitHub sedang bermasalah. Coba lagi nanti.' }[e.message] || 'Tidak bisa menghubungi GitHub. Periksa internet, lalu coba lagi.' };
  }
  await wait;
  if (id !== checkId) return;
  Object.assign(UPD, next, { at: new Date().toLocaleTimeString('id-ID', { hour: '2-digit', minute: '2-digit' }) });
  window.redraw();
}
function updateScreen() {
  const u = UPD, rel = u.rel, date = rel && new Date(rel.date).toLocaleDateString('id-ID', { day: 'numeric', month: 'long', year: 'numeric' });
  const head = { idle: 'Mengecek pembaruan', check: 'Mengecek pembaruan', ok: 'Sudah versi terbaru', new: `Versi ${esc(rel?.v)} tersedia`, fail: 'Pengecekan gagal' }[u.st];
  const sub = { idle: 'Menghubungi GitHub.', check: 'Menghubungi GitHub.', ok: `Simpanin ${APP_VERSION}`, new: `Terpasang: ${APP_VERSION}`, fail: u.err }[u.st];
  const busy = u.st === 'check' || u.st === 'idle';
  return `${topBar('Pembaruan', '', 'back', 'atur')}<div class="upd u-${u.st}" aria-live="polite"><span class="uic">${busy ? '<span class="spin"></span>' : ic({ ok: 'check', new: 'download', fail: 'warn' }[u.st])}</span><h2>${head}</h2><p>${sub}</p></div>
  ${rel ? `<h3>${u.st === 'new' ? 'Yang baru' : `Isi versi ${esc(rel.v)}`}</h3><ul class="notes">${rel.notes.map((n) => `<li>${esc(n)}</li>`).join('')}</ul><p class="note">Dirilis ${date}${u.st === 'new' && rel.mb ? `, ukuran ${Math.round(rel.mb)} MB` : ''}. Riwayat dan pengaturan tetap ada setelah diperbarui.</p>` : ''}
  <div class="foot slim">${u.st === 'new' ? `<button class="btn big" ${act('snack', 'Mengunduh pembaruan, lalu Android meminta izin memasang')}>${ic('download')}Unduh dan pasang</button>` : `<button class="btn big ${u.st === 'fail' ? '' : 'out'}" ${busy ? 'disabled' : ''} ${act('check')}>${busy ? 'Mengecek…' : u.st === 'fail' ? 'Coba lagi' : 'Cek lagi'}</button>`}${u.at && !busy ? `<small class="last">Terakhir dicek pukul ${u.at}</small>` : ''}</div>`;
}
const notYet = () => '<div class="mid"><b>Belum ada di versi sekarang</b><p>Halaman ini baru ada di lima arah desain.</p></div>';

/* ---------- rangka HP ---------- */

function screenHTML(d) {
  const x = D[d], s = S.screen;
  if (d === 'kini' && ['koleksi', 'platform', 'pembaruan'].includes(s)) return notYet();
  if (s === 'koleksi') return COLLECT[d]();
  if (s === 'platform') return platformScreen();
  if (s === 'pembaruan') return updateScreen();
  if (s === 'proses') return loading(d);
  if (s === 'gagal') return failed(d);
  if (s === 'atur') return `${x.aturTop ? x.aturTop() : '<h1>Pengaturan</h1>'}${settingsBody(d)}`;
  return x[s]();
}

// Membuka layar Pembaruan selalu memicu satu pengecekan.
let checkedHere = false;
// Kaki layar dipisah dari isi supaya tetap menempel di bawah saat isi digulir.
function drawPhone(el) {
  const d = el.dataset.d;
  const old = el.querySelector('.body');
  if (S.screen !== 'pembaruan') checkedHere = false;
  else if (!checkedHere) { checkedHere = true; queueMicrotask(checkUpdate); }
  const keep = old && el.dataset.s === S.screen ? old.scrollTop : 0;
  const tpl = document.createElement('template');
  tpl.innerHTML = screenHTML(d);
  const feet = [...tpl.content.querySelectorAll('.foot')];
  feet.forEach((f) => f.remove());
  el.innerHTML = `<div class="sb"><span>20.41</span><span class="sbi"><i></i><i></i></span></div><div class="body s-${S.screen}" tabindex="-1"></div><div class="under">${S.snack ? `<div class="snack" role="status">${S.snack}</div>` : ''}</div>`;
  const body = el.querySelector('.body');
  body.append(tpl.content);
  const under = el.querySelector('.under');
  feet.forEach((f) => under.append(f));
  under.insertAdjacentHTML('beforeend', `${D[d].nav()}<div class="hb"></div>`);
  el.dataset.s = S.screen;
  el.style.setProperty('--h', S.hue);
  body.scrollTop = keep;
}

let snackTimer, loadTimer;
const toggleIn = (set, v) => (set.has(v) ? set.delete(v) : set.add(v));
function snack(text) {
  S.snack = text;
  clearTimeout(snackTimer);
  snackTimer = setTimeout(() => { S.snack = ''; window.redraw(); }, 2600);
}
const ACTIONS = {
  plat: (v) => { S.plat = v; S.kind = null; S.screen = 'platform'; },
  kind: (v) => { S.kind = v || null; },
  check: () => { checkUpdate(); },
  go: (v) => { S.screen = v; },
  open: (v) => { if (v) S.screen = v; else snack('Membuka file'); },
  paste: () => { S.screen = 'proses'; loadTimer = setTimeout(() => { if (S.screen === 'proses') { S.screen = 'kualitas'; window.redraw(); } }, 1800); },
  q: (v) => { S.q = v; },
  more: () => { S.more = true; },
  gal: () => { S.gal = !S.gal; },
  dl: () => { const t = S.screen === 'episode' ? `${S.sel.size} episode masuk antrean` : 'Masuk antrean unduhan'; S.screen = 'riwayat'; snack(t); },
  ep: (v) => toggleIn(S.sel, +v),
  next: (v) => { S.sel = new Set(Array.from({ length: +v }, (_, i) => DONE_EPS + 1 + i)); },
  filter: (v) => { S.filter = v || null; },
  stat: (v) => toggleIn(S.stat, +v),
  statf: (v) => { S.statFilter = v; },
  savestat: () => { snack(`${S.stat.size} status disimpan`); S.stat = new Set(); },
  galp: (v) => toggleIn(S.galp, v),
  wifi: () => { S.wifi = !S.wifi; },
  hue: (v) => { S.hue = +v; },
  mode: (v) => { document.body.dataset.mode = v || (matchMedia('(prefers-color-scheme: dark)').matches ? 'dark' : 'light'); },
  snack,
};
document.addEventListener('click', (e) => {
  const b = e.target.closest('.phone [data-act]');
  if (!b || b.disabled) return;
  clearTimeout(loadTimer);
  const phone = b.closest('.phone'), idx = [...phone.querySelectorAll('[data-act]')].indexOf(b), before = S.screen;
  ACTIONS[b.dataset.act](b.dataset.v);
  window.redraw();
  if (before === S.screen) phone.querySelectorAll('[data-act]')[idx]?.focus({ preventScroll: true });
});
