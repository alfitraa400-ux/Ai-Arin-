// Interactive animated AI Arin avatar (Canvas + real hero artwork + living lip-sync)
// and 100% original modern fantasy-heroine voice identity (7 moods + 4 timbres).

export const VOICE_PROFILES = {
  Sulafat: { label: 'Hangat & Elegan', baseRate: 0.95, basePitch: 1.06 },
  Vindemiatrix: { label: 'Lembut & Tenang', baseRate: 0.92, basePitch: 1.02 },
  Aoede: { label: 'Natural & Mengalir', baseRate: 0.99, basePitch: 1.05 },
  Leda: { label: 'Muda & Ceria', baseRate: 1.02, basePitch: 1.12 }
};

export const VOICE_MOODS = [
  { id: 'MENYAPA', label: 'Menyapa', emoji: '🌅', rateMul: 1.00, pitchMul: 1.04, sample: 'Halo, senang sekali bertemu denganmu hari ini. Semoga langkahmu selalu ringan dan penuh harapan.' },
  { id: 'MENJELASKAN', label: 'Menjelaskan', emoji: '📖', rateMul: 0.95, pitchMul: 1.00, sample: 'Mari kita pelajari pelan-pelan ya. Pertama, pahami inti masalahnya, lalu susun langkah paling sederhana.' },
  { id: 'MEMBANTU', label: 'Membantu', emoji: '🤝', rateMul: 0.98, pitchMul: 1.02, sample: 'Tentu saja, aku siap membantumu sekarang. Ceritakan saja bagian mana yang kamu butuhkan dulu.' },
  { id: 'MENYEMANGATI', label: 'Semangat', emoji: '✨', rateMul: 0.97, pitchMul: 1.04, sample: 'Kamu sudah berjalan sejauh ini, dan itu luar biasa. Percayalah pada langkahmu, kita pasti bisa.' },
  { id: 'SERIUS', label: 'Serius', emoji: '🛡️', rateMul: 0.92, pitchMul: 0.95, sample: 'Bagian ini sangat penting. Mari kita fokus dan periksa setiap detail dengan cermat demi keamananmu.' },
  { id: 'BERCANDA', label: 'Bercanda', emoji: '😊', rateMul: 1.03, pitchMul: 1.06, sample: 'Hehe, kalau dipikir-pikir ide itu lucu juga ya. Untung aku selalu siap menemani hari santaimu.' },
  { id: 'TERKEJUT', label: 'Terkejut', emoji: '😲', rateMul: 1.05, pitchMul: 1.08, sample: 'Oh, benarkah begitu? Wah, aku tidak menyangka hasilnya bisa sebagus itu!' }
];

export function detectVoiceMood(text = '') {
  const lower = text.toLowerCase();
  if (/^(halo|hai|selamat )|senang bertemu/.test(lower)) return VOICE_MOODS[0];
  if (/penting|peringatan|hati-hati|keamanan|fokus|serius/.test(lower)) return VOICE_MOODS[4];
  if (/semangat|pasti bisa|luar biasa|hebat|jangan menyerah/.test(lower)) return VOICE_MOODS[3];
  if (/hehe|wkwk|haha|lucu|bercanda/.test(lower)) return VOICE_MOODS[5];
  if (/wah,|oh,|benarkah|tidak menyangka|kaget/.test(lower)) return VOICE_MOODS[6];
  if (/pertama,|langkah|artinya|karena|cara |contoh/.test(lower)) return VOICE_MOODS[1];
  return VOICE_MOODS[2];
}

export class ArinVoiceAndAvatar {
  constructor(canvas, onStateChange = () => {}) {
    this.canvas = canvas;
    this.ctx = canvas?.getContext('2d');
    this.onStateChange = onStateChange;
    this.speaking = false;
    this.mouthOpen = 0;
    this.vitality = 0.85;
    this.isRestMode = false;
    this.mood = VOICE_MOODS[2];
    this.profile = 'Sulafat';
    this.speechRate = 0.95;
    this.speechPitch = 1.05;
    this.rafId = null;
    this.heroImg = new Image();
    this.heroLoaded = false;
    this.heroImg.onload = () => { this.heroLoaded = true; };
    this.heroImg.src = '/assets/aistudio/img_arin_hero_37260040.jpg';
    this.particles = Array.from({ length: 18 }, (_, i) => ({
      x: Math.random(),
      y: Math.random(),
      r: 1.5 + (i % 3),
      speed: 0.001 + Math.random() * 0.0022,
      phase: Math.random() * Math.PI * 2
    }));
    this.startLoop();
  }

  setLifeState(vitality, isRestMode) {
    this.vitality = Math.max(0.35, Math.min(1, vitality || 0.85));
    this.isRestMode = Boolean(isRestMode);
  }

  setVoiceConfig({ profile, rate, pitch }) {
    if (profile && VOICE_PROFILES[profile]) this.profile = profile;
    if (rate) this.speechRate = Number(rate);
    if (pitch) this.speechPitch = Number(pitch);
  }

  pickBestIndonesianVoice() {
    if (!('speechSynthesis' in window)) return null;
    const voices = window.speechSynthesis.getVoices() || [];
    const idVoices = voices.filter((v) => v.lang?.toLowerCase().startsWith('id'));
    const femaleHint = (v) => /female|wanita|damayanti|gadis|siti|arin|neural|natural|google bahasa/i.test(v.name);
    return idVoices.find(femaleHint) || idVoices[0] || voices.find(femaleHint) || voices[0] || null;
  }

  speak(rawText, moodObj = null) {
    const clean = String(rawText || '').replace(/[\p{Emoji_Presentation}\p{Extended_Pictographic}]/gu, '').trim();
    if (!clean) return;
    const mood = moodObj || detectVoiceMood(clean);
    this.mood = mood;

    if (!('speechSynthesis' in window)) {
      this.speaking = true;
      this.onStateChange({ speaking: true, mood });
      setTimeout(() => { this.speaking = false; this.onStateChange({ speaking: false, mood }); }, 2200);
      return;
    }

    window.speechSynthesis.cancel();
    const prof = VOICE_PROFILES[this.profile] || VOICE_PROFILES.Sulafat;
    const utter = new SpeechSynthesisUtterance(clean);
    const voice = this.pickBestIndonesianVoice();
    if (voice) utter.voice = voice;
    utter.lang = voice?.lang || 'id-ID';
    utter.rate = Math.max(0.7, Math.min(1.35, this.speechRate * prof.baseRate * mood.rateMul * (this.isRestMode ? 0.94 : 1)));
    utter.pitch = Math.max(0.75, Math.min(1.35, this.speechPitch * prof.basePitch * mood.pitchMul * (this.isRestMode ? 0.97 : 1)));

    utter.onstart = () => {
      this.speaking = true;
      this.onStateChange({ speaking: true, mood });
    };
    utter.onboundary = () => {
      this.mouthOpen = 0.55 + Math.random() * 0.45;
    };
    utter.onend = () => {
      this.speaking = false;
      this.mouthOpen = 0;
      this.onStateChange({ speaking: false, mood });
    };
    utter.onerror = () => {
      this.speaking = false;
      this.mouthOpen = 0;
      this.onStateChange({ speaking: false, mood });
    };
    window.speechSynthesis.speak(utter);
  }

  stop() {
    if ('speechSynthesis' in window) window.speechSynthesis.cancel();
    this.speaking = false;
    this.mouthOpen = 0;
    this.onStateChange({ speaking: false, mood: this.mood });
  }

  listenOnce(onResult, onError) {
    const Rec = window.SpeechRecognition || window.webkitSpeechRecognition;
    if (!Rec) {
      onError?.('Browser ini belum mendukung input suara otomatis.');
      return null;
    }
    const rec = new Rec();
    rec.lang = 'id-ID';
    rec.interimResults = false;
    rec.maxAlternatives = 1;
    rec.onresult = (e) => {
      const text = e.results?.[0]?.[0]?.transcript || '';
      if (text.trim()) onResult?.(text.trim());
    };
    rec.onerror = (e) => onError?.(`Gagal mengenali suara: ${e.error || 'unknown'}`);
    rec.start();
    return rec;
  }

  startLoop() {
    const draw = (t) => {
      this.renderFrame(t * 0.001);
      this.rafId = requestAnimationFrame(draw);
    };
    this.rafId = requestAnimationFrame(draw);
  }

  renderFrame(sec) {
    if (!this.canvas || !this.ctx) return;
    const ctx = this.ctx;
    const w = this.canvas.width;
    const h = this.canvas.height;
    ctx.clearRect(0, 0, w, h);

    const swayX = Math.sin(sec * (1.1 + this.vitality * 0.4)) * (this.speaking ? 5 : 2.5);
    const breathY = Math.sin(sec * (1.8 + (this.isRestMode ? -0.4 : 0.3))) * (this.speaking ? 4 : 3);
    const cx = w / 2 + swayX * 0.35;
    const cy = h * 0.45 + breathY * 0.4;

    // Aura glow behind Arin
    const auraColor = this.isRestMode
      ? 'rgba(130, 125, 255, 0.28)'
      : this.speaking
        ? 'rgba(77, 226, 255, 0.42)'
        : 'rgba(100, 195, 255, 0.24)';
    const glow = ctx.createRadialGradient(cx, cy, 40, cx, cy, 195);
    glow.addColorStop(0, auraColor);
    glow.addColorStop(1, 'rgba(6, 11, 22, 0)');
    ctx.fillStyle = glow;
    ctx.fillRect(0, 0, w, h);

    // Floating fantasy particles
    for (const p of this.particles) {
      p.y -= p.speed * (0.5 + this.vitality);
      if (p.y < -0.05) { p.y = 1.05; p.x = Math.random(); }
      const px = p.x * w + Math.sin(sec * 1.4 + p.phase) * 10;
      const py = p.y * h;
      ctx.fillStyle = this.speaking ? 'rgba(77, 226, 255, 0.55)' : 'rgba(255, 190, 230, 0.35)';
      ctx.beginPath(); ctx.arc(px, py, p.r, 0, Math.PI * 2); ctx.fill();
    }

    // Hero circular portrait frame with breathing & living pulse
    const radius = 148 + (this.speaking ? Math.sin(sec * 12) * 3.5 : 0);
    ctx.save();
    ctx.beginPath();
    ctx.arc(cx, cy, radius, 0, Math.PI * 2);
    ctx.closePath();
    ctx.clip();

    if (this.heroLoaded) {
      const iw = this.heroImg.naturalWidth || 1;
      const ih = this.heroImg.naturalHeight || 1;
      const scale = Math.max((radius * 2.18) / iw, (radius * 2.18) / ih);
      const dw = iw * scale;
      const dh = ih * scale;
      ctx.filter = this.isRestMode ? 'brightness(0.86) saturate(0.9)' : `brightness(${0.92 + this.vitality * 0.14})`;
      ctx.drawImage(this.heroImg, cx - dw / 2, cy - dh * 0.36 + breathY * 0.8, dw, dh);
      ctx.filter = 'none';
    } else {
      ctx.fillStyle = '#152749';
      ctx.fillRect(0, 0, w, h);
    }
    ctx.restore();

    // Animated ring halo around portrait
    ctx.strokeStyle = this.speaking ? '#4de2ff' : this.isRestMode ? '#9b8aff' : 'rgba(77, 226, 255, 0.65)';
    ctx.lineWidth = this.speaking ? 4 : 2.5;
    ctx.beginPath();
    ctx.arc(cx, cy, radius + 5, 0, Math.PI * 2);
    ctx.stroke();

    // Smooth voice waveform visualizer at bottom of avatar (lip-sync indicator)
    const targetMouth = this.speaking ? (0.35 + Math.abs(Math.sin(sec * 14)) * 0.65) : 0.06;
    this.mouthOpen += (targetMouth - this.mouthOpen) * 0.25;
    const barCount = 19;
    const startX = w / 2 - ((barCount - 1) * 11) / 2;
    const baseY = h - 42;
    for (let i = 0; i < barCount; i++) {
      const distCenter = 1 - Math.abs(i - (barCount - 1) / 2) / ((barCount - 1) / 2);
      const wave = this.speaking
        ? (0.25 + Math.abs(Math.sin(sec * 11 + i * 0.55)) * this.mouthOpen) * (0.4 + distCenter * 0.8) * 34
        : 4 + Math.sin(sec * 2 + i * 0.4) * 2;
      ctx.fillStyle = this.speaking ? '#4de2ff' : 'rgba(158, 179, 214, 0.45)';
      ctx.fillRect(startX + i * 11 - 2.5, baseY - wave / 2, 5, wave);
    }
  }
}
