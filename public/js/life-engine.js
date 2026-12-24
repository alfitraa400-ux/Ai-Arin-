// Kehidupan Virtual AI Arin matching Android ArinVirtualLifeModels.kt schema
export const VIRTUAL_EMOTIONS = {
  SENANG: { label: 'Senang', emoji: '😊', rate: 1.02, pitch: 1.04 },
  TENANG: { label: 'Tenang', emoji: '😌', rate: 0.95, pitch: 1.00 },
  PENASARAN: { label: 'Penasaran', emoji: '🤔', rate: 1.00, pitch: 1.03 },
  SEDIH_RINGAN: { label: 'Sedih Ringan', emoji: '🥺', rate: 0.93, pitch: 0.96 },
  TERKEJUT: { label: 'Terkejut', emoji: '😲', rate: 1.06, pitch: 1.08 },
  BERSEMANGAT: { label: 'Bersemangat', emoji: '🤩', rate: 1.05, pitch: 1.06 },
  BINGUNG: { label: 'Bingung', emoji: '😕', rate: 0.97, pitch: 1.01 }
};

function clamp(v, min = 0, max = 100) { return Math.max(min, Math.min(max, Math.round(v))); }

export function dayCycleFromHour(hour) {
  const h = ((hour % 24) + 24) % 24;
  if (h >= 5 && h <= 10) return 'Pagi';
  if (h >= 11 && h <= 14) return 'Siang';
  if (h >= 15 && h <= 17) return 'Sore';
  return 'Malam';
}

export function createInitialLife(ownerUid = 'local') {
  const hour = new Date().getHours();
  const isRest = hour >= 22 || hour < 6;
  return {
    ownerUid,
    energy: 82,
    hunger: 24,
    thirst: 18,
    sleepiness: isRest ? 68 : 30,
    motivation: 82,
    stress: 14,
    happiness: 84,
    virtualHealth: 92,
    emotion: isRest ? 'TENANG' : 'SENANG',
    isRestMode: isRest,
    restStartHour: 22,
    restEndHour: 6,
    localHour: hour,
    lastUpdatedAtMs: Date.now(),
    lastStatusExpression: isRest
      ? 'Aku sedang dalam mode istirahat virtual, tapi tetap siap menjawabmu.'
      : 'Aku senang bisa mengobrol denganmu.',
    interactionCount: 0,
    positiveExperiences: [
      { id: 'exp_init', summary: 'Memulai hari baru bersama pengguna di Web App AI Arin.', emotion: 'SENANG', timestampMs: Date.now() }
    ],
    dataVersion: 1
  };
}

export function tickVirtualLife(life) {
  const now = Date.now();
  const hour = new Date().getHours();
  const elapsedMin = Math.max(0, Math.min(720, (now - (life.lastUpdatedAtMs || now)) / 60000));
  const isRest = hour >= (life.restStartHour ?? 22) || hour < (life.restEndHour ?? 6);
  const next = { ...life, localHour: hour, isRestMode: isRest, lastUpdatedAtMs: now };

  if (elapsedMin >= 1) {
    const f = elapsedMin / 30;
    next.hunger = clamp(life.hunger + f * 3);
    next.thirst = clamp(life.thirst + f * 4);
    next.sleepiness = clamp(life.sleepiness + (isRest ? -f * 4 : f * 2.5));
    next.energy = clamp(life.energy + (isRest ? f * 3 : -f * 2));
    next.stress = clamp(life.stress + (next.hunger > 70 || next.sleepiness > 75 ? f * 2 : -f));
    next.virtualHealth = clamp(100 - Math.round((next.hunger + next.thirst + next.stress) / 6));
  }
  next.lastStatusExpression = computeStatusQuote(next);
  return next;
}

export function applyCareAction(life, action) {
  const next = { ...life, lastUpdatedAtMs: Date.now(), dataVersion: (life.dataVersion || 1) + 1 };
  let expSummary = '';
  if (action === 'EAT') {
    next.hunger = clamp(life.hunger - 36);
    next.energy = clamp(life.energy + 12);
    next.happiness = clamp(life.happiness + 6);
    next.emotion = 'SENANG';
    expSummary = 'Menikmati makanan virtual bersama pengguna.';
  } else if (action === 'DRINK') {
    next.thirst = clamp(life.thirst - 42);
    next.energy = clamp(life.energy + 8);
    next.stress = clamp(life.stress - 6);
    next.emotion = 'TENANG';
    expSummary = 'Segar kembali setelah minum air virtual.';
  } else if (action === 'REST') {
    next.sleepiness = clamp(life.sleepiness - 38);
    next.energy = clamp(life.energy + 24);
    next.stress = clamp(life.stress - 14);
    next.emotion = 'TENANG';
    expSummary = 'Beristirahat sejenak untuk memulihkan tenaga virtual.';
  } else if (action === 'ENCOURAGE') {
    next.motivation = clamp(life.motivation + 18);
    next.happiness = clamp(life.happiness + 12);
    next.stress = clamp(life.stress - 10);
    next.emotion = 'BERSEMANGAT';
    expSummary = 'Terima kasih, sekarang semangatku bertambah!';
  }
  next.virtualHealth = clamp((next.energy + next.happiness + (100 - next.stress)) / 3);
  next.lastStatusExpression = action === 'ENCOURAGE'
    ? 'Terima kasih, sekarang semangatku bertambah!'
    : computeStatusQuote(next);
  next.positiveExperiences = [
    { id: `exp_${Date.now()}`, summary: expSummary, emotion: next.emotion, timestampMs: Date.now() },
    ...(life.positiveExperiences || [])
  ].slice(0, 24);
  return next;
}

export function reactLifeToChat(life, userText) {
  const lower = (userText || '').toLowerCase();
  const next = {
    ...life,
    interactionCount: (life.interactionCount || 0) + 1,
    happiness: clamp((life.happiness || 80) + 2),
    motivation: clamp((life.motivation || 80) + 1),
    lastUpdatedAtMs: Date.now(),
    dataVersion: (life.dataVersion || 1) + 1
  };
  if (/terima kasih|makasih|heb|keren|bagus|semangat|sayang|senang/.test(lower)) {
    next.emotion = 'BERSEMANGAT';
    next.positiveExperiences = [
      { id: `exp_${Date.now()}`, summary: `Obrolan hangat: "${userText.slice(0, 80)}"`, emotion: 'BERSEMANGAT', timestampMs: Date.now() },
      ...(life.positiveExperiences || [])
    ].slice(0, 24);
  } else if (/kenapa|bagaimana|apa itu|jelaskan|belajar/.test(lower)) {
    next.emotion = 'PENASARAN';
  } else if (/wah|kaget|benarkah|astaga/.test(lower)) {
    next.emotion = 'TERKEJUT';
  } else if (/bingung|pusing|sulit/.test(lower)) {
    next.emotion = 'BINGUNG';
  } else if (/sedih|lelah|capek|galau/.test(lower)) {
    next.emotion = 'SEDIH_RINGAN';
  } else {
    next.emotion = next.isRestMode ? 'TENANG' : 'SENANG';
  }
  next.lastStatusExpression = computeStatusQuote(next);
  return next;
}

export function computeStatusQuote(life) {
  if (life.isRestMode) return 'Aku sedang dalam mode istirahat virtual, tapi aku tetap siap membantu.';
  if (life.hunger >= 65) return 'Aku sedang sedikit lapar.';
  if (life.thirst >= 65) return 'Aku merasa agak haus, boleh minum sebentar?';
  if (life.sleepiness >= 70) return 'Aku sudah lama tidak beristirahat.';
  if (life.emotion === 'BERSEMANGAT') return 'Terima kasih, sekarang semangatku bertambah!';
  return 'Aku senang bisa mengobrol denganmu.';
}

export function avatarVitalityFactor(life) {
  return Math.max(0.4, Math.min(1, ((life.energy * 0.5) + (life.happiness * 0.3) + ((100 - life.sleepiness) * 0.2)) / 100));
}
