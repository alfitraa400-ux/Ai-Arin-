import {
  loadFirebaseServices,
  generateArinReplyOnline,
  syncUserProfileToCloud,
  pushAllStateToCloud,
  pullAllStateFromCloud,
  getSavedWebAppId,
  saveWebAppId
} from './firebase-config.js';
import {
  saveLocalEncryptedState,
  loadLocalEncryptedState,
  createEncryptedBackup,
  listBackupMetadata,
  restoreBackupById,
  mergeById,
  mergeWorldStates,
  mergeLifeStates
} from './storage-crypto.js';
import {
  SEASON_LABELS,
  WEATHER_LABELS,
  LOCATION_EMOJI,
  createInitialWorld,
  advanceWorldDays,
  catchUpOfflineWorld,
  addDynamicLocation,
  addDynamicNpc,
  addDynamicQuest,
  completeQuest,
  renderWorldMapCanvas
} from './world-engine.js';
import {
  VIRTUAL_EMOTIONS,
  dayCycleFromHour,
  createInitialLife,
  tickVirtualLife,
  applyCareAction,
  reactLifeToChat,
  avatarVitalityFactor
} from './life-engine.js';
import { ArinVoiceAndAvatar, VOICE_MOODS, detectVoiceMood } from './voice-avatar.js';

const $ = (id) => document.getElementById(id);

let fbBundle = null;
let currentUser = null;
let deferredInstallPrompt = null;
let hasPendingSync = false;
let isSyncing = false;

let state = {
  messages: [],
  memories: [],
  world: createInitialWorld('local'),
  life: createInitialLife('local'),
  preferences: {
    developerName: 'Alfa',
    themeMode: 'DARK',
    autoSpeak: true,
    voiceProfile: 'Sulafat',
    speechRate: 0.95,
    speechPitch: 1.05
  }
};

const avatarEngine = new ArinVoiceAndAvatar($('avatarCanvas'), ({ speaking, mood }) => {
  const badge = $('avatarExpressionBadge');
  if (badge) {
    const emo = VIRTUAL_EMOTIONS[state.life.emotion] || VIRTUAL_EMOTIONS.SENANG;
    badge.textContent = speaking
      ? `${mood.emoji} Berbicara • ${mood.label}`
      : `${emo.emoji} ${emo.label} • ${state.life.isRestMode ? 'Istirahat Virtual' : 'Siap Menemani'}`;
  }
  const chatMood = $('chatMoodChip');
  if (chatMood) chatMood.textContent = `🎙️ ${mood.label}`;
});

function showToast(msg, ms = 3200) {
  const el = $('toast');
  if (!el) return;
  el.textContent = msg;
  el.classList.remove('hidden');
  clearTimeout(showToast._t);
  showToast._t = setTimeout(() => el.classList.add('hidden'), ms);
}

function el(tag, className, text) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text !== undefined && text !== null) node.textContent = String(text);
  return node;
}

function activeUid() {
  return currentUser?.uid || 'local';
}

function updateNetworkUI() {
  const online = navigator.onLine;
  $('offlineBanner').classList.toggle('hidden', online);
  const dot = $('syncDot');
  dot.classList.toggle('offline', !online);
  dot.classList.toggle('pending', online && hasPendingSync);
  $('headerStatus').textContent = !online
    ? 'Offline • Data tersimpan lokal terenkripsi'
    : currentUser
      ? `Online • ${currentUser.displayName || currentUser.email || 'Google Terhubung'}`
      : 'Online • Mode Lokal (Masuk Google untuk Sinkron)';
}

async function persistLocal(markPending = true) {
  if (markPending) hasPendingSync = true;
  await saveLocalEncryptedState(state, activeUid());
  updateNetworkUI();
}

function switchTab(tabId) {
  document.querySelectorAll('.nav-item').forEach((btn) => {
    btn.classList.toggle('active', btn.dataset.tab === tabId);
  });
  document.querySelectorAll('.tab-panel').forEach((panel) => {
    panel.classList.toggle('active', panel.id === `tab-${tabId}`);
  });
  if (tabId === 'world') renderWorldMapCanvas($('worldMapCanvas'), state.world);
  if (tabId === 'settings') renderBackups();
}

function renderAll() {
  renderChat();
  renderMemories();
  renderWorld();
  renderLife();
  renderBackups();
  renderPreferences();
  avatarEngine.setLifeState(avatarVitalityFactor(state.life), state.life.isRestMode);
  avatarEngine.setVoiceConfig({
    profile: state.preferences.voiceProfile,
    rate: state.preferences.speechRate,
    pitch: state.preferences.speechPitch
  });
  updateNetworkUI();
}

function renderChat() {
  const box = $('chatMessages');
  box.textContent = '';
  const emo = VIRTUAL_EMOTIONS[state.life.emotion] || VIRTUAL_EMOTIONS.SENANG;
  $('chatLifeChip').textContent = `${emo.emoji} ${emo.label} • Energi ${state.life.energy}%`;
  $('chatWorldChip').textContent = `🌍 ${state.world.worldName} • Hari ${state.world.worldDay}`;

  for (const m of state.messages) {
    const bubble = el('div', `msg ${m.sender === 'ARIN' ? 'msg-arin' : 'msg-user'}`);
    bubble.appendChild(el('div', '', m.text));
    const meta = el('div', 'msg-meta');
    const timeStr = new Date(m.timestamp || Date.now()).toLocaleTimeString('id-ID', { hour: '2-digit', minute: '2-digit' });
    meta.appendChild(el('span', '', `${m.sender === 'ARIN' ? 'Arin' : 'Kamu'} • ${timeStr}`));
    if (m.sender === 'ARIN') {
      const speakBtn = el('button', 'msg-speak-btn', '🔊 Dengar');
      speakBtn.type = 'button';
      speakBtn.addEventListener('click', () => {
        avatarEngine.speak(m.text);
        $('avatarSpeechCaption').textContent = `“${m.text.slice(0, 140)}”`;
      });
      meta.appendChild(speakBtn);
    }
    bubble.appendChild(meta);
    box.appendChild(bubble);
  }
  box.scrollTop = box.scrollHeight;
}

function renderMemories() {
  const q = ($('memorySearch').value || '').trim().toLowerCase();
  const list = state.memories.filter((m) =>
    !q || `${m.category} ${m.title} ${m.content}`.toLowerCase().includes(q)
  );
  $('memoryCountBadge').textContent = `${state.memories.length} item`;
  const container = $('memoryList');
  container.textContent = '';
  if (!list.length) {
    container.appendChild(el('p', 'subtle small-note', 'Belum ada memori yang cocok.'));
    return;
  }
  for (const mem of list) {
    const row = el('div', 'list-row');
    const info = el('div', '');
    info.appendChild(el('strong', '', `${mem.title} (${mem.category})`));
    info.appendChild(el('p', '', mem.content));
    const delBtn = el('button', 'btn btn-ghost btn-sm', 'Hapus');
    delBtn.type = 'button';
    delBtn.addEventListener('click', async () => {
      state.memories = state.memories.filter((x) => x.id !== mem.id);
      await persistLocal(true);
      renderMemories();
      showToast('Memori dihapus dari penyimpanan lokal.');
    });
    row.appendChild(info);
    row.appendChild(delBtn);
    container.appendChild(row);
  }
}

function renderWorld() {
  const w = state.world;
  $('worldNameTitle').textContent = w.worldName;
  $('worldSummaryText').textContent = `Hari ${w.worldDay} • ${SEASON_LABELS[w.season] || w.season} • ${WEATHER_LABELS[w.weather] || w.weather}`;
  $('worldTechBadge').textContent = `Teknologi Lv. ${w.economy?.techLevel || 1}`;
  $('worldGoldStat').textContent = w.economy?.gold || 0;
  $('worldLocStat').textContent = w.locations.length;
  $('worldNpcStat').textContent = w.npcs.filter((n) => n.alive).length;
  $('worldQuestStat').textContent = w.quests.filter((q) => q.status !== 'SELESAI').length;
  renderWorldMapCanvas($('worldMapCanvas'), w);

  const qList = $('worldQuestList');
  qList.textContent = '';
  for (const q of w.quests.slice(0, 8)) {
    const row = el('div', 'list-row');
    const info = el('div', '');
    info.appendChild(el('strong', '', `${q.status === 'SELESAI' ? '✅' : '📜'} ${q.title}`));
    info.appendChild(el('p', '', `${q.synopsis} (Hadiah: +${q.rewardGold} emas)`));
    row.appendChild(info);
    if (q.status !== 'SELESAI') {
      const doneBtn = el('button', 'btn btn-primary btn-sm', 'Selesai');
      doneBtn.type = 'button';
      doneBtn.addEventListener('click', async () => {
        completeQuest(state.world, q.id);
        await persistLocal(true);
        renderWorld();
        showToast('Misi selesai! Dunia Arin berkembang.');
      });
      row.appendChild(doneBtn);
    }
    qList.appendChild(row);
  }

  const nList = $('worldNpcList');
  nList.textContent = '';
  for (const npc of w.npcs.slice(0, 14)) {
    const home = w.locations.find((l) => l.id === npc.homeLocationId)?.name || 'Lembah Arin';
    const partner = npc.partnerId ? w.npcs.find((p) => p.id === npc.partnerId)?.name : null;
    const row = el('div', 'list-row');
    const info = el('div', '');
    info.appendChild(el('strong', '', `${npc.alive ? '🧑' : '🕊️'} ${npc.name} — ${npc.job} (${npc.ageYears} th)`));
    info.appendChild(el('p', '', `${npc.personality} • ${home}${partner ? ` • Pasangan: ${partner}` : ''}`));
    row.appendChild(info);
    nList.appendChild(row);
  }

  const eList = $('worldLogList');
  eList.textContent = '';
  for (const ev of w.events.slice(0, 10)) {
    const row = el('div', 'list-row');
    const info = el('div', '');
    info.appendChild(el('strong', '', `Hari ${ev.day}: ${ev.title}`));
    info.appendChild(el('p', '', ev.detail));
    row.appendChild(info);
    eList.appendChild(row);
  }
}

function renderLife() {
  const l = state.life;
  const emo = VIRTUAL_EMOTIONS[l.emotion] || VIRTUAL_EMOTIONS.SENANG;
  $('lifeCycleSubtitle').textContent = `${dayCycleFromHour(l.localHour)} (${String(l.localHour).padStart(2, '0')}:00) • ${l.isRestMode ? 'Mode Istirahat Virtual' : 'Mode Aktif'}`;
  $('lifeEmotionBadge').textContent = `${emo.emoji} ${emo.label}`;
  $('lifeExpressionQuote').textContent = `“${l.lastStatusExpression}”`;

  const meters = [
    ['Energi', l.energy, false],
    ['Lapar', l.hunger, l.hunger >= 65],
    ['Haus', l.thirst, l.thirst >= 65],
    ['Kantuk', l.sleepiness, l.sleepiness >= 70],
    ['Semangat', l.motivation, false],
    ['Stres', l.stress, l.stress >= 60],
    ['Kebahagiaan', l.happiness, false],
    ['Kesehatan Virtual', l.virtualHealth, l.virtualHealth < 55]
  ];
  const grid = $('lifeMetersGrid');
  grid.textContent = '';
  for (const [label, val, warn] of meters) {
    const m = el('div', 'meter');
    const head = el('div', 'meter-head');
    head.appendChild(el('span', '', label));
    head.appendChild(el('strong', '', `${val}%`));
    const bar = el('div', 'meter-bar');
    const fill = el('div', `meter-fill${warn ? ' warn' : ''}`);
    fill.style.width = `${Math.max(4, Math.min(100, val))}%`;
    bar.appendChild(fill);
    m.appendChild(head);
    m.appendChild(bar);
    grid.appendChild(m);
  }

  const expList = $('lifeExperienceList');
  expList.textContent = '';
  for (const ex of (l.positiveExperiences || []).slice(0, 10)) {
    const eMeta = VIRTUAL_EMOTIONS[ex.emotion] || VIRTUAL_EMOTIONS.SENANG;
    const row = el('div', 'list-row');
    const info = el('div', '');
    info.appendChild(el('strong', '', `${eMeta.emoji} ${eMeta.label}`));
    info.appendChild(el('p', '', ex.summary));
    row.appendChild(info);
    expList.appendChild(row);
  }
}

function renderBackups() {
  const container = $('backupList');
  container.textContent = '';
  const list = listBackupMetadata();
  if (!list.length) {
    container.appendChild(el('p', 'subtle small-note', 'Belum ada backup lokal terenkripsi.'));
    return;
  }
  for (const b of list) {
    const row = el('div', 'list-row');
    const info = el('div', '');
    info.appendChild(el('strong', '', `${b.label} (#${b.checksumShort})`));
    info.appendChild(el('p', '', `${new Date(b.savedAt).toLocaleString('id-ID')} • ${b.summary}`));
    const btn = el('button', 'btn btn-secondary btn-sm', 'Pulihkan');
    btn.type = 'button';
    btn.addEventListener('click', async () => {
      try {
        state = await restoreBackupById(b.id, activeUid());
        renderAll();
        showToast('Backup berhasil dipulihkan!');
      } catch (err) {
        showToast(`Gagal memulihkan backup: ${err.message}`);
      }
    });
    row.appendChild(info);
    row.appendChild(btn);
    container.appendChild(row);
  }
}

function renderPreferences() {
  $('autoSpeakToggle').checked = Boolean(state.preferences.autoSpeak);
  $('speechRateRange').value = state.preferences.speechRate;
  $('speechRateVal').textContent = `${Math.round(state.preferences.speechRate * 100)}%`;
  $('speechPitchRange').value = state.preferences.speechPitch;
  $('speechPitchVal').textContent = `${Math.round(state.preferences.speechPitch * 100)}%`;
  $('devNameInput').value = state.preferences.developerName || 'Alfa';
  $('voiceProfileSelect').value = state.preferences.voiceProfile || 'Sulafat';
  $('webAppIdInput').value = getSavedWebAppId();
}

function buildLocalFallbackReply(userText, reason = '') {
  const lower = userText.toLowerCase();
  const restPrefix = state.life.isRestMode
    ? 'Aku sedang dalam mode istirahat virtual, tetapi tetap siap menjawabmu ya. '
    : '';
  if (/halo|hai|selamat/.test(lower)) {
    return `${restPrefix}Halo! Senang bisa mengobrol lagi denganmu. Di ${state.world.worldName} sekarang Hari ${state.world.worldDay} (${WEATHER_LABELS[state.world.weather] || 'Cerah'}). Ada yang bisa kubantu?`;
  }
  if (/dunia|npc|lokasi|misi/.test(lower)) {
    return `${restPrefix}${state.world.worldName} kini berada di Hari ${state.world.worldDay} dengan ${state.world.locations.length} lokasi, ${state.world.npcs.filter((n) => n.alive).length} penduduk aktif, dan ${state.world.economy.gold} emas. Kamu bisa membukanya di tab Dunia untuk membangun lokasi atau menjalankan misi baru.`;
  }
  if (/status|energi|lapar|haus|kantuk|mood|hidup/.test(lower)) {
    return `${restPrefix}Kondisi virtualku saat ini: Energi ${state.life.energy}%, Lapar ${state.life.hunger}%, Haus ${state.life.thirst}%, Kantuk ${state.life.sleepiness}%, Mood ${(VIRTUAL_EMOTIONS[state.life.emotion] || VIRTUAL_EMOTIONS.SENANG).label}. ${state.life.lastStatusExpression}`;
  }
  if (/backup|sinkron|simpan/.test(lower)) {
    return `${restPrefix}Semua pesan, memori, Dunia Arin, dan Kehidupan Virtual otomatis disimpan terenkripsi AES-256-GCM di perangkat ini. Masuk Google di tab Backup untuk mengaktifkan sinkronisasi dua arah dengan aplikasi Android AI Arin.`;
  }
  const detail = reason ? ` (Detail: ${String(reason).slice(0, 180)})` : '';
  return `${restPrefix}Aku menerima pesanmu: "${userText}". Saat ini balasan memakai mesin lokal karena koneksi Gemini AI lewat Firebase AI Logic sedang gagal atau offline${detail}.`;
}

function autoExtractMemory(userText) {
  const match = userText.match(/(?:namaku|panggil aku|aku suka|favoritku adalah)\s+([^.,!?]{2,60})/i);
  if (!match) return;
  const content = userText.trim().slice(0, 200);
  if (state.memories.some((m) => m.content.toLowerCase() === content.toLowerCase())) return;
  state.memories.unshift({
    id: `mem_${Date.now()}`,
    category: 'Preferensi',
    title: match[0].slice(0, 40),
    content,
    updatedAt: Date.now()
  });
}

async function handleSendChat(rawText) {
  const text = (rawText || '').trim();
  if (!text) return;

  state.messages.push({
    id: `msg_${Date.now()}_u`,
    sender: 'USER',
    text,
    expression: 'SENANG',
    favorite: false,
    inputSource: 'web_pwa',
    timestamp: Date.now()
  });
  autoExtractMemory(text);
  state.life = reactLifeToChat(state.life, text);
  await persistLocal(true);
  renderChat();
  renderMemories();
  renderLife();

  let replyText = '';
  let sourceTag = 'Lokal';
  if (navigator.onLine && fbBundle?.ai) {
    try {
      const memSummary = state.memories.slice(0, 6).map((m) => `${m.title}: ${m.content}`).join('; ');
      const sys = `Kamu adalah AI Arin, asisten pribadi wanita muda bernuansa pahlawan fantasi modern yang hangat, lembut, cerdas, dan rendah hati. Gunakan Bahasa Indonesia alami ("aku"/"kamu"). Dunia Arin: ${state.world.worldName} Hari ${state.world.worldDay} (${WEATHER_LABELS[state.world.weather]}). Kondisi virtual Arin: Energi ${state.life.energy}%, Mood ${(VIRTUAL_EMOTIONS[state.life.emotion] || VIRTUAL_EMOTIONS.SENANG).label}${state.life.isRestMode ? ', sedang mode istirahat virtual' : ''}. Memori pengguna: ${memSummary || 'belum ada'}.`;
      const res = await generateArinReplyOnline(fbBundle, sys, text);
      replyText = res.text;
      sourceTag = res.model;
    } catch (err) {
      console.warn('Online AI fallback to local:', err);
      replyText = buildLocalFallbackReply(text, err?.message || String(err));
    }
  } else {
    const why = !navigator.onLine
      ? 'Perangkat sedang offline'
      : fbBundle?.aiInitError?.message || 'Firebase AI Logic belum siap';
    replyText = buildLocalFallbackReply(text, why);
  }

  const mood = detectVoiceMood(replyText);
  state.messages.push({
    id: `msg_${Date.now()}_a`,
    sender: 'ARIN',
    text: replyText,
    expression: mood.id,
    favorite: false,
    inputSource: sourceTag,
    timestamp: Date.now()
  });
  await persistLocal(true);
  renderChat();
  $('avatarSpeechCaption').textContent = `“${replyText.slice(0, 150)}”`;
  if (state.preferences.autoSpeak) avatarEngine.speak(replyText, mood);
  if (navigator.onLine && currentUser && fbBundle) syncNow(true);
}

async function syncNow(silent = false) {
  if (!navigator.onLine) {
    if (!silent) showToast('Tidak ada koneksi internet. Silakan periksa jaringan Anda.');
    return;
  }
  if (!currentUser || !fbBundle) {
    if (!silent) showToast('Masuk dengan Google dulu di tab Backup untuk sinkronisasi Cloud.');
    return;
  }
  if (isSyncing) return;
  isSyncing = true;
  $('syncStatusText').textContent = 'Status: Menyinkronkan ke Firebase...';
  $('syncBtnLabel').textContent = '...';
  try {
    await syncUserProfileToCloud(fbBundle, currentUser);
    const cloud = await pullAllStateFromCloud(fbBundle, currentUser.uid);
    state.messages = mergeById(state.messages, cloud.messages, (x) => x.cloudId || x.id)
      .sort((a, b) => (a.timestamp || 0) - (b.timestamp || 0));
    state.memories = mergeById(state.memories, cloud.memories, (x) => x.cloudId || x.id);
    if (cloud.world) state.world = mergeWorldStates(state.world, cloud.world);
    if (cloud.life) state.life = mergeLifeStates(state.life, cloud.life);
    const pushed = await pushAllStateToCloud(fbBundle, currentUser.uid, state);
    hasPendingSync = false;
    await persistLocal(false);
    await createEncryptedBackup(state, activeUid(), 'Sinkronisasi Cloud');
    renderAll();
    const okMsg = `Sinkronisasi selesai (${pushed.messages} chat, ${pushed.memories} memori, Dunia & Hidup aman).`;
    $('syncStatusText').textContent = `Status: ${okMsg}`;
    if (!silent) showToast(okMsg);
  } catch (err) {
    console.error('Sync failed:', err);
    $('syncStatusText').textContent = `Status gagal: ${err.message}`;
    if (!silent) showToast(`Sinkronisasi gagal: ${err.message}`);
  } finally {
    isSyncing = false;
    $('syncBtnLabel').textContent = 'Sinkron';
    updateNetworkUI();
  }
}

async function handleGoogleSignIn() {
  if (!navigator.onLine) {
    showToast('Tidak ada koneksi internet. Silakan periksa jaringan Anda.');
    return;
  }
  try {
    fbBundle = await loadFirebaseServices();
    const provider = new fbBundle.authMod.GoogleAuthProvider();
    provider.setCustomParameters({ prompt: 'select_account' });
    try {
      await fbBundle.authMod.signInWithPopup(fbBundle.auth, provider);
    } catch (popupErr) {
      if (popupErr?.code === 'auth/popup-blocked' || popupErr?.code === 'auth/operation-not-supported-in-this-environment') {
        await fbBundle.authMod.signInWithRedirect(fbBundle.auth, provider);
      } else {
        throw popupErr;
      }
    }
  } catch (err) {
    showToast(`Login Google belum tersedia: ${err.message}. Pastikan domain hosting diizinkan di Firebase Auth.`, 5200);
  }
}

function wireEvents() {
  document.querySelectorAll('.nav-item').forEach((btn) => {
    btn.addEventListener('click', () => switchTab(btn.dataset.tab));
  });
  $('openAccountBtn').addEventListener('click', () => switchTab('settings'));
  $('syncQuickBtn').addEventListener('click', () => syncNow(false));
  $('syncNowBtn').addEventListener('click', () => syncNow(false));
  $('restoreCloudBtn').addEventListener('click', () => syncNow(false));

  // PWA Install Banner
  window.addEventListener('beforeinstallprompt', (e) => {
    e.preventDefault();
    deferredInstallPrompt = e;
    $('installBanner').classList.remove('hidden');
  });
  $('installBtn').addEventListener('click', async () => {
    if (!deferredInstallPrompt) return;
    deferredInstallPrompt.prompt();
    await deferredInstallPrompt.userChoice;
    deferredInstallPrompt = null;
    $('installBanner').classList.add('hidden');
  });
  $('dismissInstallBtn').addEventListener('click', () => $('installBanner').classList.add('hidden'));

  // Online / Offline listeners
  window.addEventListener('online', () => {
    updateNetworkUI();
    showToast('Koneksi kembali! Menjalankan sinkronisasi otomatis...');
    if (currentUser) syncNow(true);
  });
  window.addEventListener('offline', () => {
    updateNetworkUI();
    showToast('Tidak ada koneksi internet. Silakan periksa jaringan Anda.');
  });

  // Chat composer & voice
  $('chatForm').addEventListener('submit', (e) => {
    e.preventDefault();
    const input = $('chatInput');
    const val = input.value;
    input.value = '';
    handleSendChat(val);
  });
  $('micBtn').addEventListener('click', () => {
    $('micBtn').classList.add('listening');
    avatarEngine.listenOnce(
      (spoken) => {
        $('micBtn').classList.remove('listening');
        handleSendChat(spoken);
      },
      (errMsg) => {
        $('micBtn').classList.remove('listening');
        showToast(errMsg);
      }
    );
  });
  $('avatarTalkBtn').addEventListener('click', () => {
    avatarEngine.listenOnce(
      (spoken) => {
        switchTab('avatar');
        handleSendChat(spoken);
      },
      (errMsg) => showToast(errMsg)
    );
  });
  $('avatarStopBtn').addEventListener('click', () => avatarEngine.stop());

  // 7 Voice mood preview chips
  const moodGrid = $('voiceMoodGrid');
  for (const mood of VOICE_MOODS) {
    const chip = el('button', 'chip', `${mood.emoji} ${mood.label}`);
    chip.type = 'button';
    chip.addEventListener('click', () => {
      document.querySelectorAll('#voiceMoodGrid .chip').forEach((c) => c.classList.remove('active'));
      chip.classList.add('active');
      $('avatarSpeechCaption').textContent = `“${mood.sample}”`;
      avatarEngine.speak(mood.sample, mood);
    });
    moodGrid.appendChild(chip);
  }
  $('voiceProfileSelect').addEventListener('change', async (e) => {
    state.preferences.voiceProfile = e.target.value;
    avatarEngine.setVoiceConfig({ profile: e.target.value });
    await persistLocal(true);
    showToast(`Karakter suara diubah ke ${e.target.value}.`);
  });

  // Memories
  $('memoryForm').addEventListener('submit', async (e) => {
    e.preventDefault();
    const category = $('memoryCategory').value.trim() || 'Catatan';
    const title = $('memoryTitle').value.trim();
    const content = $('memoryContent').value.trim();
    if (!title || !content) return;
    state.memories.unshift({ id: `mem_${Date.now()}`, category, title, content, updatedAt: Date.now() });
    $('memoryForm').reset();
    await persistLocal(true);
    renderMemories();
    showToast('Memori disimpan!');
  });
  $('memorySearch').addEventListener('input', renderMemories);

  // Dunia Arin actions
  $('worldNextDayBtn').addEventListener('click', async () => {
    state.world = advanceWorldDays(state.world, 1);
    await persistLocal(true);
    renderWorld();
    showToast(`Dunia berlanjut ke Hari ${state.world.worldDay}!`);
  });
  $('worldAddLocBtn').addEventListener('click', async () => {
    const loc = addDynamicLocation(state.world);
    await persistLocal(true);
    renderWorld();
    showToast(`Lokasi baru dibuat: ${loc.name}`);
  });
  $('worldAddNpcBtn').addEventListener('click', async () => {
    const npc = addDynamicNpc(state.world);
    await persistLocal(true);
    renderWorld();
    showToast(`Penduduk baru bergabung: ${npc.name}`);
  });
  $('worldAddQuestBtn').addEventListener('click', async () => {
    const q = addDynamicQuest(state.world);
    await persistLocal(true);
    renderWorld();
    showToast(`Misi baru: ${q.title}`);
  });

  // Kehidupan Virtual care actions
  document.querySelectorAll('[data-care]').forEach((btn) => {
    btn.addEventListener('click', async () => {
      state.life = applyCareAction(state.life, btn.dataset.care);
      avatarEngine.setLifeState(avatarVitalityFactor(state.life), state.life.isRestMode);
      await persistLocal(true);
      renderLife();
      renderChat();
      showToast(state.life.lastStatusExpression);
    });
  });

  // Backup & Settings
  $('createBackupBtn').addEventListener('click', async () => {
    await createEncryptedBackup(state, activeUid(), 'Backup Manual');
    renderBackups();
    showToast('Backup lokal terenkripsi AES-256-GCM berhasil dibuat.');
  });
  $('exportBackupBtn').addEventListener('click', () => {
    const blob = new Blob([JSON.stringify(state, null, 2)], { type: 'application/json' });
    const a = document.createElement('a');
    a.href = URL.createObjectURL(blob);
    a.download = `ai-arin-backup-${new Date().toISOString().slice(0, 10)}.json`;
    a.click();
    URL.revokeObjectURL(a.href);
  });
  $('importBackupInput').addEventListener('change', async (e) => {
    const file = e.target.files?.[0];
    if (!file) return;
    try {
      const imported = JSON.parse(await file.text());
      if (imported.world) state.world = mergeWorldStates(state.world, imported.world);
      if (imported.life) state.life = mergeLifeStates(state.life, imported.life);
      if (Array.isArray(imported.messages)) state.messages = mergeById(state.messages, imported.messages);
      if (Array.isArray(imported.memories)) state.memories = mergeById(state.memories, imported.memories);
      await persistLocal(true);
      renderAll();
      showToast('Backup JSON berhasil digabungkan tanpa duplikasi!');
    } catch (err) {
      showToast(`File backup tidak valid: ${err.message}`);
    }
  });
  $('speechRateRange').addEventListener('input', (e) => { $('speechRateVal').textContent = `${Math.round(e.target.value * 100)}%`; });
  $('speechPitchRange').addEventListener('input', (e) => { $('speechPitchVal').textContent = `${Math.round(e.target.value * 100)}%`; });
  $('savePrefsBtn').addEventListener('click', async () => {
    state.preferences.autoSpeak = $('autoSpeakToggle').checked;
    state.preferences.speechRate = Number($('speechRateRange').value);
    state.preferences.speechPitch = Number($('speechPitchRange').value);
    state.preferences.developerName = $('devNameInput').value.trim() || 'Alfa';
    await persistLocal(true);
    renderAll();
    showToast('Preferensi suara & aplikasi disimpan.');
  });

  $('googleSignInBtn').addEventListener('click', handleGoogleSignIn);
  $('googleSignOutBtn').addEventListener('click', async () => {
    if (fbBundle) await fbBundle.authMod.signOut(fbBundle.auth);
    currentUser = null;
    $('googleSignOutBtn').classList.add('hidden');
    $('googleSignInBtn').classList.remove('hidden');
    $('authUserText').textContent = 'Keluar dari akun Google. Mode lokal aktif.';
    $('accountBadge').textContent = '⚙️';
    updateNetworkUI();
  });
  $('saveWebAppIdBtn').addEventListener('click', () => {
    saveWebAppId($('webAppIdInput').value);
    location.reload();
  });
}

async function init() {
  wireEvents();

  // Register Service Worker for offline PWA support
  if ('serviceWorker' in navigator) {
    navigator.serviceWorker.register('/sw.js', { scope: '/' }).catch((err) => {
      console.warn('SW registration failed:', err);
    });
  }

  // Load encrypted local state with automatic backup recovery
  const loaded = await loadLocalEncryptedState('local');
  if (loaded.state) {
    state = { ...state, ...loaded.state };
    if (loaded.recovered) showToast(`Data dipulihkan otomatis dari ${loaded.recoveredFrom}.`);
  }
  if (!state.messages.length) {
    state.messages.push({
      id: 'msg_welcome',
      sender: 'ARIN',
      text: 'Halo! Aku AI Arin versi Web App (PWA). Aku siap menemani obrolanmu, mengingat memori penting, merawat Dunia Arin, dan menjaga kehidupan virtualku tetap berlanjut setiap hari.',
      expression: 'MENYAPA',
      favorite: false,
      inputSource: 'system',
      timestamp: Date.now()
    });
  }

  // Catch up offline world & life evolution
  const caught = catchUpOfflineWorld(state.world);
  state.world = caught.world;
  if (caught.daysPassed > 0) {
    showToast(`Selama kamu pergi, ${state.world.worldName} berkembang ${caught.daysPassed} hari!`);
  }
  state.life = tickVirtualLife(state.life);
  await persistLocal(false);
  renderAll();

  // Support PWA shortcuts (?tab=world etc.)
  const reqTab = new URLSearchParams(location.search).get('tab');
  if (reqTab && $(`tab-${reqTab}`)) switchTab(reqTab);

  // Lazy connect Firebase when online
  if (navigator.onLine) {
    try {
      fbBundle = await loadFirebaseServices();
      await fbBundle.authMod.getRedirectResult(fbBundle.auth).catch(() => {});
      fbBundle.authMod.onAuthStateChanged(fbBundle.auth, async (user) => {
        currentUser = user;
        if (user) {
          $('authUserText').textContent = `Terhubung: ${user.displayName || ''} (${user.email || user.uid})`;
          $('googleSignInBtn').classList.add('hidden');
          $('googleSignOutBtn').classList.remove('hidden');
          $('accountBadge').textContent = '✅';
          updateNetworkUI();
          await syncNow(true);
        } else {
          $('authUserText').textContent = 'Belum masuk akun Google (berjalan dalam mode lokal terenkripsi).';
          $('googleSignInBtn').classList.remove('hidden');
          $('googleSignOutBtn').classList.add('hidden');
          $('accountBadge').textContent = '⚙️';
          updateNetworkUI();
        }
      });
    } catch (err) {
      console.warn('Firebase Web init deferred:', err);
    }
  }
}

init();
