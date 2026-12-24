// Firebase Web configuration targeting the exact same project & Firestore database as Android AI Arin.
// No GEMINI_API_KEY is stored or used; AI requests route through Firebase AI Logic (GoogleAIBackend).
export const FIREBASE_PROJECT_ID = 'gen-lang-client-0566229334';
export const FIRESTORE_DATABASE_ID = 'ai-studio-android-aiarin-0c37cae1-e405-4341-9946-d402f5969d25';
const WEB_APP_ID_STORAGE_KEY = 'arin_pwa_web_app_id';

export function getSavedWebAppId() {
  try {
    return (localStorage.getItem(WEB_APP_ID_STORAGE_KEY) || '').trim();
  } catch {
    return '';
  }
}

export function saveWebAppId(appId) {
  try {
    const clean = (appId || '').trim();
    if (clean) localStorage.setItem(WEB_APP_ID_STORAGE_KEY, clean);
    else localStorage.removeItem(WEB_APP_ID_STORAGE_KEY);
  } catch {
    // ignore storage quota errors
  }
}

export function buildFirebaseConfig() {
  const savedWebAppId = getSavedWebAppId();
  return {
    apiKey: 'AIzaSyDyyPhp-0k7edbFKtIcRsBxiH93LrRNG6A',
    authDomain: `${FIREBASE_PROJECT_ID}.firebaseapp.com`,
    projectId: FIREBASE_PROJECT_ID,
    storageBucket: `${FIREBASE_PROJECT_ID}.firebasestorage.app`,
    messagingSenderId: '417065522600',
    appId: savedWebAppId || '1:417065522600:web:8ad7ac33f2fe84ca88799d'
  };
}

const SDK_VERSION = '12.8.0';
let cachedBundle = null;

export async function loadFirebaseServices() {
  if (cachedBundle) return cachedBundle;

  const [appMod, authMod, fsMod] = await Promise.all([
    import(`https://www.gstatic.com/firebasejs/${SDK_VERSION}/firebase-app.js`),
    import(`https://www.gstatic.com/firebasejs/${SDK_VERSION}/firebase-auth.js`),
    import(`https://www.gstatic.com/firebasejs/${SDK_VERSION}/firebase-firestore.js`)
  ]);

  const config = buildFirebaseConfig();
  const app = appMod.getApps().length ? appMod.getApp() : appMod.initializeApp(config);
  const auth = authMod.getAuth(app);

  let db;
  try {
    db = fsMod.initializeFirestore(
      app,
      {
        localCache: fsMod.persistentLocalCache({
          tabManager: fsMod.persistentMultipleTabManager()
        })
      },
      FIRESTORE_DATABASE_ID
    );
  } catch {
    db = fsMod.getFirestore(app, FIRESTORE_DATABASE_ID);
  }

  let aiMod = null;
  let ai = null;
  let aiInitError = null;
  try {
    aiMod = await import(`https://www.gstatic.com/firebasejs/${SDK_VERSION}/firebase-ai.js`);
    ai = aiMod.getAI(app, { backend: new aiMod.GoogleAIBackend() });
  } catch (err) {
    aiInitError = err;
    console.warn('Firebase AI Logic web module unavailable:', err);
  }

  cachedBundle = {
    app,
    auth,
    db,
    ai,
    aiInitError,
    authMod,
    fsMod,
    aiMod,
    hasCustomWebAppId: Boolean(getSavedWebAppId())
  };
  return cachedBundle;
}

export async function generateArinReplyOnline(bundle, systemInstruction, promptText) {
  if (!bundle?.ai || !bundle?.aiMod) {
    throw new Error('Firebase AI Logic belum aktif pada browser ini.');
  }
  const { getGenerativeModel } = bundle.aiMod;
  const models = [
    { name: 'gemini-4-hydrogen', thinkingLevel: 'LOW' },
    { name: 'gemini-3.5-flash-lite', thinkingLevel: 'MINIMAL' }
  ];

  let lastErr = null;
  for (const cfg of models) {
    try {
      const model = getGenerativeModel(bundle.ai, {
        model: cfg.name,
        systemInstruction,
        generationConfig: {
          temperature: 0.7,
          maxOutputTokens: 2048
        }
      });
      const result = await model.generateContent(promptText);
      const text = result?.response?.text?.() || '';
      if (text.trim()) return { text: text.trim(), model: cfg.name };
    } catch (err) {
      lastErr = err;
      const msg = String(err?.message || '').toLowerCase();
      if (msg.includes('400') || msg.includes('403') || msg.includes('app check') || msg.includes('api key')) {
        throw err;
      }
    }
  }
  throw lastErr || new Error('Respon Gemini AI kosong.');
}

export function safeDocId(raw, prefix = 'doc') {
  const cleaned = String(raw || '').replace(/[^a-zA-Z0-9_-]/g, '_').slice(0, 96);
  return cleaned || `${prefix}_${Date.now()}`;
}

export async function syncUserProfileToCloud(bundle, user) {
  const { db, fsMod } = bundle;
  const uid = user.uid;
  const ref = fsMod.doc(db, 'users', uid);
  const snap = await fsMod.getDoc(ref);
  const safeName = (user.displayName || 'Pengguna Arin').trim().slice(0, 80);
  const safeEmail = (user.email || '').trim().slice(0, 160);
  const safePhoto = (user.photoURL || '').trim().slice(0, 512);
  if (snap.exists()) {
    const updates = { displayName: safeName, updatedAt: fsMod.serverTimestamp() };
    if (safeEmail) updates.email = safeEmail;
    if (safePhoto) updates.photoUrl = safePhoto;
    await fsMod.updateDoc(ref, updates);
  } else {
    const payload = {
      userId: uid,
      displayName: safeName,
      createdAt: fsMod.serverTimestamp(),
      updatedAt: fsMod.serverTimestamp()
    };
    if (safeEmail) payload.email = safeEmail;
    if (safePhoto) payload.photoUrl = safePhoto;
    await fsMod.setDoc(ref, payload);
  }
}

export async function pushAllStateToCloud(bundle, uid, state) {
  const { db, fsMod } = bundle;
  const results = { messages: 0, memories: 0, world: false, life: false, settings: false, backup: false };

  // 1. Messages (batch-safe bounded to 80 latest)
  const msgs = (state.messages || []).slice(-80);
  for (const m of msgs) {
    if (!m.text?.trim()) continue;
    const id = safeDocId(m.cloudId || `msg_${m.id}`, 'msg');
    const ref = fsMod.doc(db, 'users', uid, 'messages', id);
    const snap = await fsMod.getDoc(ref);
    const payload = {
      text: m.text.trim().slice(0, 8000),
      expression: (m.expression || 'SENANG').slice(0, 40),
      favorite: Boolean(m.favorite),
      inputSource: (m.inputSource || 'web_pwa').slice(0, 40),
      updatedAt: fsMod.serverTimestamp()
    };
    if (snap.exists()) {
      await fsMod.updateDoc(ref, payload);
    } else {
      await fsMod.setDoc(ref, {
        ...payload,
        userId: uid,
        sender: m.sender === 'ARIN' ? 'ARIN' : 'USER',
        createdAt: fsMod.serverTimestamp()
      });
    }
    results.messages++;
  }

  // 2. Memories (bounded to 80 latest)
  const mems = (state.memories || []).slice(-80);
  for (const mem of mems) {
    if (!mem.content?.trim()) continue;
    const id = safeDocId(mem.cloudId || `mem_${mem.id}`, 'mem');
    const ref = fsMod.doc(db, 'users', uid, 'memories', id);
    const snap = await fsMod.getDoc(ref);
    const payload = {
      category: (mem.category || 'Catatan').trim().slice(0, 80),
      title: (mem.title || mem.content.slice(0, 60)).trim().slice(0, 160),
      content: mem.content.trim().slice(0, 8000),
      updatedAt: fsMod.serverTimestamp()
    };
    if (snap.exists()) {
      await fsMod.updateDoc(ref, payload);
    } else {
      await fsMod.setDoc(ref, {
        ...payload,
        userId: uid,
        createdAt: fsMod.serverTimestamp()
      });
    }
    results.memories++;
  }

  // 3. Preferences/settings matching firestore.rules exact keys
  const p = state.preferences || {};
  const prefRef = fsMod.doc(db, 'users', uid, 'preferences', 'settings');
  const prefSnap = await fsMod.getDoc(prefRef);
  const prefData = {
    developerName: (p.developerName || 'Alfa').trim().slice(0, 80),
    themeMode: ['DARK', 'LIGHT', 'SYSTEM'].includes(p.themeMode) ? p.themeMode : 'DARK',
    autoSpeak: Boolean(p.autoSpeak ?? true),
    speechRate: Math.min(2, Math.max(0.5, Number(p.speechRate || 0.95))),
    speechPitch: Math.min(2, Math.max(0.5, Number(p.speechPitch || 1.05))),
    encryptBackups: true,
    serverHubSyncEnabled: true,
    updatedAt: fsMod.serverTimestamp()
  };
  if (prefSnap.exists()) await fsMod.updateDoc(prefRef, prefData);
  else await fsMod.setDoc(prefRef, { ...prefData, userId: uid, createdAt: fsMod.serverTimestamp() });
  results.settings = true;

  // 4. Dunia Arin (/users/{uid}/world/state)
  if (state.world) {
    const worldRef = fsMod.doc(db, 'users', uid, 'world', 'state');
    const worldJson = JSON.stringify({ ...state.world, ownerUid: uid }).slice(0, 470000);
    const wSnap = await fsMod.getDoc(worldRef);
    const wData = {
      worldName: (state.world.worldName || 'Lembah Arin').slice(0, 80),
      worldDay: Math.max(1, Math.round(state.world.worldDay || 1)),
      techLevel: Math.min(20, Math.max(1, Math.round(state.world.economy?.techLevel || 1))),
      schemaVersion: 1,
      payloadJson: worldJson,
      updatedAt: fsMod.serverTimestamp()
    };
    if (wSnap.exists()) await fsMod.updateDoc(worldRef, wData);
    else await fsMod.setDoc(worldRef, { ...wData, userId: uid, createdAt: fsMod.serverTimestamp() });
    results.world = true;

    // Cloud rotating backup slot (backup_1..backup_5)
    const slot = `backup_${(Math.round(state.world.dataVersion || 1) % 5) + 1}`;
    const bRef = fsMod.doc(db, 'users', uid, 'world', slot);
    const bSnap = await fsMod.getDoc(bRef);
    if (bSnap.exists()) await fsMod.updateDoc(bRef, wData);
    else await fsMod.setDoc(bRef, { ...wData, userId: uid, createdAt: fsMod.serverTimestamp() });
    results.backup = true;
  }

  // 5. Kehidupan Virtual (/users/{uid}/world/life_state)
  if (state.life) {
    const lifeRef = fsMod.doc(db, 'users', uid, 'world', 'life_state');
    const lSnap = await fsMod.getDoc(lifeRef);
    const lData = {
      worldName: 'Kehidupan Arin',
      worldDay: Math.max(1, Math.round(state.world?.worldDay || 1)),
      techLevel: 1,
      schemaVersion: 1,
      payloadJson: JSON.stringify({ ...state.life, ownerUid: uid }).slice(0, 470000),
      updatedAt: fsMod.serverTimestamp()
    };
    if (lSnap.exists()) await fsMod.updateDoc(lifeRef, lData);
    else await fsMod.setDoc(lifeRef, { ...lData, userId: uid, createdAt: fsMod.serverTimestamp() });
    results.life = true;
  }

  return results;
}

export async function pullAllStateFromCloud(bundle, uid) {
  const { db, fsMod } = bundle;
  const [msgsSnap, memsSnap, worldSnap, lifeSnap, prefSnap] = await Promise.all([
    fsMod.getDocs(fsMod.collection(db, 'users', uid, 'messages')),
    fsMod.getDocs(fsMod.collection(db, 'users', uid, 'memories')),
    fsMod.getDoc(fsMod.doc(db, 'users', uid, 'world', 'state')),
    fsMod.getDoc(fsMod.doc(db, 'users', uid, 'world', 'life_state')),
    fsMod.getDoc(fsMod.doc(db, 'users', uid, 'preferences', 'settings'))
  ]);

  const messages = msgsSnap.docs.map((d) => {
    const x = d.data();
    return {
      id: d.id,
      cloudId: d.id,
      sender: x.sender || 'USER',
      text: x.text || '',
      expression: x.expression || 'SENANG',
      favorite: Boolean(x.favorite),
      inputSource: x.inputSource || 'cloud',
      timestamp: x.updatedAt?.toMillis?.() || x.createdAt?.toMillis?.() || Date.now()
    };
  }).sort((a, b) => a.timestamp - b.timestamp);

  const memories = memsSnap.docs.map((d) => {
    const x = d.data();
    return {
      id: d.id,
      cloudId: d.id,
      category: x.category || 'Catatan',
      title: x.title || 'Memori',
      content: x.content || '',
      updatedAt: x.updatedAt?.toMillis?.() || x.createdAt?.toMillis?.() || Date.now()
    };
  });

  let world = null;
  if (worldSnap.exists()) {
    try { world = JSON.parse(worldSnap.data().payloadJson || 'null'); } catch { world = null; }
  }
  let life = null;
  if (lifeSnap.exists()) {
    try { life = JSON.parse(lifeSnap.data().payloadJson || 'null'); } catch { life = null; }
  }
  const preferences = prefSnap.exists() ? prefSnap.data() : null;

  return { messages, memories, world, life, preferences };
}
