// Encrypted local persistence (AES-256-GCM via WebCrypto), SHA-256 integrity envelope,
// multi-version backup ring, corruption auto-recovery, and conflict-free merge helpers.

const PRIMARY_KEY = 'arin_pwa_state_enc_v1';
const BACKUP_RING_KEY = 'arin_pwa_backups_enc_v1';
const DEVICE_SECRET_KEY = 'arin_pwa_device_key_v1';
const MAX_LOCAL_BACKUPS = 8;

function toBase64(bytes) {
  let s = '';
  const arr = bytes instanceof Uint8Array ? bytes : new Uint8Array(bytes);
  for (let i = 0; i < arr.length; i++) s += String.fromCharCode(arr[i]);
  return btoa(s);
}

function fromBase64(b64) {
  const bin = atob(b64);
  const out = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
  return out;
}

async function getCryptoKey(ownerUid = 'local') {
  if (!window.crypto?.subtle) return null;
  let secret = localStorage.getItem(DEVICE_SECRET_KEY);
  if (!secret) {
    const rand = new Uint8Array(32);
    crypto.getRandomValues(rand);
    secret = toBase64(rand);
    localStorage.setItem(DEVICE_SECRET_KEY, secret);
  }
  const rawMaterial = new TextEncoder().encode(`${secret}::${ownerUid}::arin-aes-gcm`);
  const hash = await crypto.subtle.digest('SHA-256', rawMaterial);
  return crypto.subtle.importKey('raw', hash, { name: 'AES-GCM' }, false, ['encrypt', 'decrypt']);
}

export async function sha256Hex(text) {
  if (!window.crypto?.subtle) {
    let h = 2166136261;
    for (let i = 0; i < text.length; i++) {
      h ^= text.charCodeAt(i);
      h = Math.imul(h, 16777619);
    }
    return (h >>> 0).toString(16);
  }
  const buf = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(text));
  return Array.from(new Uint8Array(buf)).map((b) => b.toString(16).padStart(2, '0')).join('');
}

export async function encryptEnvelope(payloadObj, ownerUid = 'local', reason = 'auto') {
  const payloadJson = JSON.stringify(payloadObj);
  const checksum = await sha256Hex(payloadJson);
  const envelope = JSON.stringify({
    v: 1,
    reason,
    checksum,
    savedAt: Date.now(),
    payload: payloadJson
  });

  const key = await getCryptoKey(ownerUid);
  if (!key) return JSON.stringify({ enc: false, data: envelope });

  const iv = crypto.getRandomValues(new Uint8Array(12));
  const cipher = await crypto.subtle.encrypt(
    { name: 'AES-GCM', iv },
    key,
    new TextEncoder().encode(envelope)
  );
  return JSON.stringify({ enc: true, iv: toBase64(iv), ct: toBase64(cipher) });
}

export async function decryptEnvelope(raw, ownerUid = 'local') {
  if (!raw) return null;
  const wrapper = JSON.parse(raw);
  let envelopeText;
  if (wrapper.enc) {
    const key = await getCryptoKey(ownerUid);
    if (!key) return null;
    const plain = await crypto.subtle.decrypt(
      { name: 'AES-GCM', iv: fromBase64(wrapper.iv) },
      key,
      fromBase64(wrapper.ct)
    );
    envelopeText = new TextDecoder().decode(plain);
  } else {
    envelopeText = wrapper.data;
  }

  const env = JSON.parse(envelopeText);
  const actual = await sha256Hex(env.payload);
  if (env.checksum !== actual) {
    throw new Error('Checksum backup tidak cocok (data terindikasi rusak).');
  }
  return {
    data: JSON.parse(env.payload),
    savedAt: env.savedAt,
    reason: env.reason,
    checksum: env.checksum
  };
}

export async function saveLocalEncryptedState(state, ownerUid = 'local') {
  const raw = await encryptEnvelope(state, ownerUid, 'primary');
  localStorage.setItem(PRIMARY_KEY, raw);
}

export async function loadLocalEncryptedState(ownerUid = 'local') {
  const raw = localStorage.getItem(PRIMARY_KEY);
  if (raw) {
    try {
      const env = await decryptEnvelope(raw, ownerUid);
      if (env?.data) return { state: env.data, recovered: false };
    } catch (err) {
      console.warn('Primary encrypted state corrupted, attempting backup recovery:', err);
    }
  }
  const backups = listBackupMetadata();
  for (const b of backups) {
    try {
      const env = await decryptEnvelope(b.raw, ownerUid);
      if (env?.data) {
        await saveLocalEncryptedState(env.data, ownerUid);
        return { state: env.data, recovered: true, recoveredFrom: b.label };
      }
    } catch {
      // try older backup
    }
  }
  return { state: null, recovered: false };
}

export function listBackupMetadata() {
  try {
    return JSON.parse(localStorage.getItem(BACKUP_RING_KEY) || '[]');
  } catch {
    return [];
  }
}

export async function createEncryptedBackup(state, ownerUid = 'local', label = 'Backup Otomatis') {
  const raw = await encryptEnvelope(state, ownerUid, label);
  const parsed = await decryptEnvelope(raw, ownerUid);
  const entry = {
    id: `bk_${Date.now()}`,
    label,
    savedAt: parsed.savedAt,
    checksumShort: parsed.checksum.slice(0, 10),
    summary: `Chat: ${(state.messages || []).length} • Memori: ${(state.memories || []).length} • Dunia Hari ${state.world?.worldDay || 1}`,
    raw
  };
  const ring = [entry, ...listBackupMetadata()].slice(0, MAX_LOCAL_BACKUPS);
  localStorage.setItem(BACKUP_RING_KEY, JSON.stringify(ring));
  return entry;
}

export async function restoreBackupById(backupId, ownerUid = 'local') {
  const item = listBackupMetadata().find((b) => b.id === backupId);
  if (!item) throw new Error('Backup tidak ditemukan.');
  const env = await decryptEnvelope(item.raw, ownerUid);
  await saveLocalEncryptedState(env.data, ownerUid);
  return env.data;
}

export function mergeById(localArr = [], cloudArr = [], keyFn = (x) => x.id) {
  const map = new Map();
  for (const item of [...localArr, ...cloudArr]) {
    if (!item) continue;
    const key = keyFn(item);
    const prev = map.get(key);
    if (!prev) {
      map.set(key, item);
      continue;
    }
    const prevVer = prev.dataVersion || 0;
    const nextVer = item.dataVersion || 0;
    const prevTs = prev.updatedAt || prev.timestamp || 0;
    const nextTs = item.updatedAt || item.timestamp || 0;
    if (nextVer > prevVer || (nextVer === prevVer && nextTs >= prevTs)) {
      map.set(key, { ...prev, ...item });
    }
  }
  return Array.from(map.values());
}

export function mergeWorldStates(localW, cloudW) {
  if (!localW) return cloudW;
  if (!cloudW) return localW;
  const newer = (cloudW.dataVersion || 0) > (localW.dataVersion || 0) ? cloudW : localW;
  const older = newer === cloudW ? localW : cloudW;
  return {
    ...older,
    ...newer,
    dataVersion: Math.max(localW.dataVersion || 1, cloudW.dataVersion || 1) + 1,
    locations: mergeById(older.locations, newer.locations, (x) => x.id || x.name),
    npcs: mergeById(older.npcs, newer.npcs, (x) => x.id || x.name),
    quests: mergeById(older.quests, newer.quests, (x) => x.id || x.title),
    events: mergeById(older.events, newer.events, (x) => x.id || x.title).slice(-40)
  };
}

export function mergeLifeStates(localL, cloudL) {
  if (!localL) return cloudL;
  if (!cloudL) return localL;
  const pickNewer = (cloudL.lastUpdatedAtMs || 0) > (localL.lastUpdatedAtMs || 0) ? cloudL : localL;
  return {
    ...pickNewer,
    positiveExperiences: mergeById(
      localL.positiveExperiences,
      cloudL.positiveExperiences,
      (x) => x.id || x.summary
    ).slice(-24),
    dataVersion: Math.max(localL.dataVersion || 1, cloudL.dataVersion || 1)
  };
}
