// Dunia Arin simulation engine matching Android ArinWorldModels.kt schema
export const SEASONS = ['SEMI', 'PANAS', 'GUGUR', 'HUJAN'];
export const SEASON_LABELS = { SEMI: 'Musim Semi', PANAS: 'Musim Panas', GUGUR: 'Musim Gugur', HUJAN: 'Musim Hujan' };
export const WEATHERS = ['CERAH', 'BERAWAN', 'HUJAN', 'BADAI', 'KABUT'];
export const WEATHER_LABELS = { CERAH: 'Cerah', BERAWAN: 'Berawan', HUJAN: 'Hujan', BADAI: 'Badai', KABUT: 'Berkabut' };
export const LOCATION_TYPES = ['DESA', 'KOTA', 'HUTAN', 'SUNGAI', 'GUNUNG', 'LAUT', 'PELABUHAN', 'JALAN', 'BANGUNAN'];
export const LOCATION_EMOJI = {
  DESA: '🏘️', KOTA: '🏰', HUTAN: '🌲', SUNGAI: '🌊', GUNUNG: '⛰️',
  LAUT: '🌅', PELABUHAN: '⚓', JALAN: '🛤️', BANGUNAN: '🏛️'
};

const LOC_NAMES = [
  'Desa Cahaya', 'Hutan Bintang', 'Sungai Perak', 'Gunung Embun', 'Pelabuhan Senja',
  'Kota Harmoni', 'Teluk Kristal', 'Menara Pengetahuan', 'Lembah Angin', 'Pasar Lentera'
];
const NPC_NAMES = ['Raka', 'Laras', 'Bima', 'Citra', 'Damar', 'Nadia', 'Saka', 'Kirana', 'Tama', 'Wulan', 'Arjuna', 'Selma'];
const NPC_JOBS = ['Petani', 'Pedagang', 'Penjelajah', 'Pandai Besi', 'Cendekiawan', 'Arsitek', 'Nelayan', 'Tabib'];
const PERSONALITIES = ['Ramah & Rajin', 'Penasaran & Cerdas', 'Berani & Setia', 'Tenang & Bijak', 'Ceria & Kreatif'];

function pick(arr) { return arr[Math.floor(Math.random() * arr.length)]; }

export function createInitialWorld(ownerUid = 'local') {
  const now = Date.now();
  return {
    ownerUid,
    worldName: 'Lembah Arin',
    worldDay: 1,
    hour: new Date().getHours(),
    season: 'SEMI',
    weather: 'CERAH',
    directorFocus: 'Membangun pemukiman awal & menjaga harmoni penduduk',
    economy: { gold: 120, food: 80, wood: 65, techLevel: 1 },
    dataVersion: 1,
    lastTickAtMs: now,
    locations: [
      { id: 'loc_1', name: 'Desa Cahaya', type: 'DESA', gridX: 2, gridY: 2, description: 'Pemukiman awal yang hangat dan ramah.', level: 1, prosperity: 55, discoveredDay: 1 },
      { id: 'loc_2', name: 'Hutan Bintang', type: 'HUTAN', gridX: 5, gridY: 1, description: 'Hutan lebat kaya kayu dan cahaya kunang-kunang.', level: 1, prosperity: 42, discoveredDay: 1 },
      { id: 'loc_3', name: 'Sungai Perak', type: 'SUNGAI', gridX: 4, gridY: 4, description: 'Aliran air jernih penghidup Lembah Arin.', level: 1, prosperity: 48, discoveredDay: 1 }
    ],
    npcs: [
      { id: 'npc_1', name: 'Laras', job: 'Cendekiawan', ageYears: 24, personality: 'Penasaran & Cerdas', happiness: 82, homeLocationId: 'loc_1', alive: true, partnerId: null },
      { id: 'npc_2', name: 'Raka', job: 'Arsitek', ageYears: 26, personality: 'Ramah & Rajin', happiness: 79, homeLocationId: 'loc_1', alive: true, partnerId: null },
      { id: 'npc_3', name: 'Citra', job: 'Pedagang', ageYears: 23, personality: 'Ceria & Kreatif', happiness: 84, homeLocationId: 'loc_3', alive: true, partnerId: null }
    ],
    quests: [
      { id: 'q_1', title: 'Perluas Jalan Raya', synopsis: 'Hubungkan Desa Cahaya menuju Sungai Perak agar perdagangan lancar.', rewardGold: 80, rewardTech: 1, status: 'AKTIF', dayCreated: 1 }
    ],
    events: [
      { id: 'ev_1', day: 1, title: 'Fajar Pertama Lembah Arin', detail: 'AI Arin memulai dunia virtual bersama 3 penduduk dan 3 wilayah awal.', timestampMs: now }
    ]
  };
}

export function advanceWorldDays(world, days = 1) {
  const next = JSON.parse(JSON.stringify(world));
  const safeDays = Math.max(1, Math.min(30, days));
  for (let i = 0; i < safeDays; i++) {
    next.worldDay = (next.worldDay || 1) + 1;
    const seasonIdx = Math.floor((next.worldDay - 1) / 7) % SEASONS.length;
    next.season = SEASONS[seasonIdx];
    next.weather = pick(WEATHERS);
    next.economy.gold = (next.economy.gold || 0) + Math.round(12 + (next.npcs.length * 4) + (next.economy.techLevel * 6));
    next.economy.food = Math.min(999, (next.economy.food || 0) + 8);
    next.economy.wood = Math.min(999, (next.economy.wood || 0) + 6);

    if (next.economy.gold >= next.economy.techLevel * 220 && next.economy.techLevel < 20) {
      next.economy.techLevel += 1;
      pushWorldEvent(next, 'Kemajuan Teknologi!', `Lembah Arin mencapai Teknologi Level ${next.economy.techLevel}.`);
    }

    // Aging & gentle NPC life progression every 4 days
    if (next.worldDay % 4 === 0) {
      for (const npc of next.npcs) {
        if (!npc.alive) continue;
        npc.ageYears += 1;
        npc.happiness = Math.min(100, Math.max(30, npc.happiness + Math.floor(Math.random() * 9) - 3));
        if (npc.ageYears >= 85 && Math.random() < 0.25) {
          npc.alive = false;
          pushWorldEvent(next, 'Kenangan Penduduk', `${npc.name} berpulang dengan tenang di usia ${npc.ageYears} tahun.`);
        }
      }
      // Romance / partnership chance
      const singles = next.npcs.filter((n) => n.alive && !n.partnerId && n.ageYears >= 20);
      if (singles.length >= 2 && Math.random() < 0.45) {
        singles[0].partnerId = singles[1].id;
        singles[1].partnerId = singles[0].id;
        pushWorldEvent(next, 'Kabar Bahagia', `${singles[0].name} dan ${singles[1].name} resmi menjadi pasangan.`);
      }
    }

    // Auto expand world occasionally
    if (next.worldDay % 5 === 0 && next.locations.length < 18) {
      addDynamicLocation(next);
    }
    if (next.worldDay % 6 === 0 && next.npcs.filter((n) => n.alive).length < 22) {
      addDynamicNpc(next);
    }
  }
  next.hour = new Date().getHours();
  next.lastTickAtMs = Date.now();
  next.dataVersion = (next.dataVersion || 1) + 1;
  return next;
}

export function catchUpOfflineWorld(world) {
  const now = Date.now();
  const elapsedHours = Math.floor((now - (world.lastTickAtMs || now)) / 3600000);
  if (elapsedHours < 1) return { world, daysPassed: 0 };
  const days = Math.min(7, Math.max(1, Math.floor(elapsedHours / 4)));
  return { world: advanceWorldDays(world, days), daysPassed: days };
}

export function addDynamicLocation(world) {
  const unused = LOC_NAMES.filter((n) => !world.locations.some((l) => l.name === n));
  const type = pick(LOCATION_TYPES);
  const name = unused.length ? pick(unused) : `${type.charAt(0) + type.slice(1).toLowerCase()} Baru ${world.locations.length + 1}`;
  const loc = {
    id: `loc_${Date.now()}_${Math.floor(Math.random() * 999)}`,
    name,
    type,
    gridX: Math.floor(Math.random() * 7),
    gridY: Math.floor(Math.random() * 4),
    description: `Wilayah ${type.toLowerCase()} baru yang ditemukan Arin pada Hari ${world.worldDay}.`,
    level: 1,
    prosperity: 35 + Math.floor(Math.random() * 30),
    discoveredDay: world.worldDay
  };
  world.locations.push(loc);
  pushWorldEvent(world, `Wilayah Baru: ${loc.name}`, `${loc.name} (${loc.type}) resmi ditambahkan ke peta dunia.`);
  world.dataVersion = (world.dataVersion || 1) + 1;
  return loc;
}

export function addDynamicNpc(world) {
  const name = pick(NPC_NAMES) + (world.npcs.length >= NPC_NAMES.length ? ` ${world.npcs.length + 1}` : '');
  const job = pick(NPC_JOBS);
  const home = pick(world.locations);
  const npc = {
    id: `npc_${Date.now()}_${Math.floor(Math.random() * 999)}`,
    name,
    job,
    ageYears: 18 + Math.floor(Math.random() * 20),
    personality: pick(PERSONALITIES),
    happiness: 72 + Math.floor(Math.random() * 20),
    homeLocationId: home?.id || 'loc_1',
    alive: true,
    partnerId: null
  };
  world.npcs.push(npc);
  pushWorldEvent(world, `Penduduk Baru: ${npc.name}`, `${npc.name} (${npc.job}) mulai tinggal di ${home?.name || 'Lembah Arin'}.`);
  world.dataVersion = (world.dataVersion || 1) + 1;
  return npc;
}

export function addDynamicQuest(world) {
  const target = pick(world.locations);
  const templates = [
    { title: `Festival di ${target.name}`, synopsis: `Bantu penduduk menyiapkan perayaan hangat di ${target.name}.`, rewardGold: 95 },
    { title: `Ekspedisi ${target.name}`, synopsis: `Jelajahi potensi sumber daya dan jalur perdagangan baru di ${target.name}.`, rewardGold: 110 },
    { title: `Riset Cahaya Arin`, synopsis: `Kumpulkan catatan penduduk untuk mendorong teknologi Lembah Arin.`, rewardGold: 120 }
  ];
  const tpl = pick(templates);
  const quest = {
    id: `q_${Date.now()}_${Math.floor(Math.random() * 999)}`,
    title: tpl.title,
    synopsis: tpl.synopsis,
    rewardGold: tpl.rewardGold,
    rewardTech: 1,
    status: 'AKTIF',
    dayCreated: world.worldDay
  };
  world.quests.unshift(quest);
  pushWorldEvent(world, `Misi Baru: ${quest.title}`, quest.synopsis);
  world.dataVersion = (world.dataVersion || 1) + 1;
  return quest;
}

export function completeQuest(world, questId) {
  const q = world.quests.find((item) => item.id === questId);
  if (!q || q.status === 'SELESAI') return false;
  q.status = 'SELESAI';
  world.economy.gold = (world.economy.gold || 0) + (q.rewardGold || 60);
  world.economy.techLevel = Math.min(20, (world.economy.techLevel || 1) + 1);
  pushWorldEvent(world, `Misi Selesai: ${q.title}`, `Hadiah +${q.rewardGold} Emas & peningkatan perkembangan dunia.`);
  world.dataVersion = (world.dataVersion || 1) + 1;
  return true;
}

export function pushWorldEvent(world, title, detail) {
  world.events.unshift({
    id: `ev_${Date.now()}_${Math.floor(Math.random() * 999)}`,
    day: world.worldDay,
    title,
    detail,
    timestampMs: Date.now()
  });
  world.events = world.events.slice(0, 35);
}

export function renderWorldMapCanvas(canvas, world) {
  if (!canvas || !world) return;
  const ctx = canvas.getContext('2d');
  const w = canvas.width;
  const h = canvas.height;
  ctx.clearRect(0, 0, w, h);

  // Sky / ground gradient based on local hour
  const hour = world.hour ?? new Date().getHours();
  const isNight = hour >= 19 || hour < 5;
  const bg = ctx.createLinearGradient(0, 0, w, h);
  if (isNight) {
    bg.addColorStop(0, '#071127');
    bg.addColorStop(1, '#0e1b3a');
  } else {
    bg.addColorStop(0, '#0f2447');
    bg.addColorStop(1, '#103549');
  }
  ctx.fillStyle = bg;
  ctx.fillRect(0, 0, w, h);

  // Soft grid lines
  ctx.strokeStyle = 'rgba(110, 185, 255, 0.12)';
  ctx.lineWidth = 1;
  for (let gx = 1; gx < 7; gx++) {
    const x = (gx / 7) * w;
    ctx.beginPath(); ctx.moveTo(x, 0); ctx.lineTo(x, h); ctx.stroke();
  }
  for (let gy = 1; gy < 4; gy++) {
    const y = (gy / 4) * h;
    ctx.beginPath(); ctx.moveTo(0, y); ctx.lineTo(w, y); ctx.stroke();
  }

  const pts = world.locations.map((loc, idx) => {
    const x = ((loc.gridX % 7) + 0.5) * (w / 7);
    const y = ((loc.gridY % 4) + 0.5) * (h / 4);
    return { loc, x, y, idx };
  });

  // Connect roads between consecutive locations
  ctx.strokeStyle = 'rgba(77, 226, 255, 0.35)';
  ctx.lineWidth = 2;
  ctx.setLineDash([5, 5]);
  for (let i = 1; i < pts.length; i++) {
    ctx.beginPath();
    ctx.moveTo(pts[i - 1].x, pts[i - 1].y);
    ctx.lineTo(pts[i].x, pts[i].y);
    ctx.stroke();
  }
  ctx.setLineDash([]);

  // Draw location nodes
  pts.forEach(({ loc, x, y }) => {
    ctx.fillStyle = 'rgba(77, 226, 255, 0.18)';
    ctx.beginPath(); ctx.arc(x, y, 18, 0, Math.PI * 2); ctx.fill();
    ctx.fillStyle = '#0e1d36';
    ctx.beginPath(); ctx.arc(x, y, 13, 0, Math.PI * 2); ctx.fill();
    ctx.strokeStyle = '#4de2ff';
    ctx.lineWidth = 1.6;
    ctx.stroke();

    ctx.font = '14px system-ui';
    ctx.textAlign = 'center';
    ctx.textBaseline = 'middle';
    ctx.fillText(LOCATION_EMOJI[loc.type] || '📍', x, y + 1);

    ctx.font = '600 10px system-ui';
    ctx.fillStyle = '#edf4ff';
    ctx.fillText(loc.name.slice(0, 14), x, y + 24);
  });
}
