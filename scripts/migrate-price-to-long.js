#!/usr/bin/env node
/**
 * migrate-price-to-long.js
 *
 * Them field `priceVnd` (so nguyen VND) vao cac document dang luu gia dang chuoi.
 *
 * Boi canh: truoc phase 1.3, gia san pham chi duoc luu dang chuoi ("1.290.000d")
 * va parse o client bang Double.parseDouble() -> nem NumberFormatException voi
 * dinh dang Viet Nam -> hien thi 0d. Tu phase 1.3 app doc field `priceVnd`.
 *
 * CACH CHAY
 *   node scripts/migrate-price-to-long.js              # xem truoc, KHONG ghi gi
 *   node scripts/migrate-price-to-long.js --apply      # thuc su ghi
 *
 * XAC THUC (chon 1 trong 2)
 *   1. Bien moi truong tro toi file service account JSON:
 *        set GOOGLE_APPLICATION_CREDENTIALS=D:\path\serviceAccountKey.json
 *   2. Dat file serviceAccountKey.json ngay trong thu muc scripts/
 *      (file nay DA nam trong .gitignore, tuyet doi khong commit)
 *
 * CAI DAT
 *   npm install firebase-admin
 */

'use strict';

const fs = require('fs');
const path = require('path');
const admin = require('firebase-admin');

// ---------------------------------------------------------------------------
// Cau hinh
// ---------------------------------------------------------------------------

const APPLY = process.argv.includes('--apply');

/** Cac collection can migrate va ten field chuoi gia tuong ung. */
const TARGETS = [
  { collection: 'PhoneDB', sourceField: 'price', targetField: 'priceVnd' },
  { collection: 'product_variants', sourceField: 'price', targetField: 'priceVnd' },
];

// ---------------------------------------------------------------------------
// Khoi tao Firebase Admin
// ---------------------------------------------------------------------------

function initFirebase() {
  const localKey = path.join(__dirname, 'serviceAccountKey.json');

  if (process.env.GOOGLE_APPLICATION_CREDENTIALS) {
    admin.initializeApp({ credential: admin.credential.applicationDefault() });
    console.log('Xac thuc: GOOGLE_APPLICATION_CREDENTIALS');
    return;
  }

  if (fs.existsSync(localKey)) {
    admin.initializeApp({ credential: admin.credential.cert(require(localKey)) });
    console.log('Xac thuc: scripts/serviceAccountKey.json');
    return;
  }

  console.error(
    'Khong tim thay thong tin xac thuc.\n' +
    'Dat bien GOOGLE_APPLICATION_CREDENTIALS hoac de serviceAccountKey.json trong scripts/'
  );
  process.exit(1);
}

// ---------------------------------------------------------------------------
// Parse gia — phai khop chinh xac voi CurrencyUtils.parseVnd() ben Android
// ---------------------------------------------------------------------------

/**
 * Chuyen chuoi gia ve so nguyen VND.
 * Bo moi ky tu khong phai chu so: ky hieu tien te, khoang trang, dau phan cach
 * hang nghin (ca "." lan ","). Tra ve null neu khong parse duoc.
 */
function parseVnd(raw) {
  if (raw === null || raw === undefined) return null;

  // Da la so san thi lam tron ve so nguyen
  if (typeof raw === 'number') {
    return Number.isFinite(raw) ? Math.round(raw) : null;
  }

  if (typeof raw !== 'string') return null;

  const digitsOnly = raw.replace(/[^0-9]/g, '');
  if (digitsOnly === '') return null;

  const value = Number(digitsOnly);
  if (!Number.isSafeInteger(value)) return null;

  return value;
}

// ---------------------------------------------------------------------------
// Migrate 1 collection
// ---------------------------------------------------------------------------

async function migrateCollection(db, target) {
  const { collection, sourceField, targetField } = target;

  console.log('\n' + '='.repeat(72));
  console.log('Collection: ' + collection);
  console.log('='.repeat(72));

  const snapshot = await db.collection(collection).get();

  if (snapshot.empty) {
    console.log('  (collection rong hoac khong ton tai)');
    return { willWrite: 0, skipped: 0, failed: 0, missing: 0 };
  }

  const toWrite = [];
  const failed = [];
  let skipped = 0;
  let missing = 0;

  snapshot.forEach((doc) => {
    const data = doc.data();

    // Da co field dich roi thi bo qua — script chay lai duoc nhieu lan
    if (typeof data[targetField] === 'number') {
      skipped += 1;
      return;
    }

    if (!(sourceField in data)) {
      missing += 1;
      return;
    }

    const parsed = parseVnd(data[sourceField]);
    if (parsed === null) {
      failed.push({ id: doc.id, raw: data[sourceField] });
      return;
    }

    toWrite.push({ id: doc.id, raw: data[sourceField], value: parsed });
  });

  // ---- Bang xem truoc ----
  console.log('  Tong document          : ' + snapshot.size);
  console.log('  Da co ' + targetField + ' (bo qua) : ' + skipped);
  console.log('  Khong co field ' + sourceField + '   : ' + missing);
  console.log('  Parse loi              : ' + failed.length);
  console.log('  Se ghi                 : ' + toWrite.length);

  if (toWrite.length > 0) {
    console.log('\n  --- Xem truoc (toi da 20 dong) ---');
    toWrite.slice(0, 20).forEach((r) => {
      console.log(
        '  ' + r.id.padEnd(28) + ' ' +
        String(r.raw).padEnd(20) + ' ->  ' + r.value
      );
    });
    if (toWrite.length > 20) {
      console.log('  ... con ' + (toWrite.length - 20) + ' document nua');
    }
  }

  if (failed.length > 0) {
    console.log('\n  --- KHONG PARSE DUOC (can sua tay) ---');
    failed.forEach((r) => {
      console.log('  ' + r.id.padEnd(28) + ' gia tri: ' + JSON.stringify(r.raw));
    });
  }

  // ---- Ghi that ----
  if (APPLY && toWrite.length > 0) {
    console.log('\n  Dang ghi...');
    // Firestore gioi han 500 thao tac moi batch
    const CHUNK = 400;
    for (let i = 0; i < toWrite.length; i += CHUNK) {
      const batch = db.batch();
      toWrite.slice(i, i + CHUNK).forEach((r) => {
        batch.update(db.collection(collection).doc(r.id), { [targetField]: r.value });
      });
      await batch.commit();
      console.log('  Da ghi ' + Math.min(i + CHUNK, toWrite.length) + '/' + toWrite.length);
    }
    console.log('  Xong.');
  }

  return { willWrite: toWrite.length, skipped, failed: failed.length, missing };
}

// ---------------------------------------------------------------------------
// Main
// ---------------------------------------------------------------------------

async function main() {
  initFirebase();
  const db = admin.firestore();

  console.log('\nChe do: ' + (APPLY ? 'GHI THAT (--apply)' : 'XEM TRUOC (khong ghi gi)'));

  const totals = { willWrite: 0, skipped: 0, failed: 0, missing: 0 };

  for (const target of TARGETS) {
    const r = await migrateCollection(db, target);
    totals.willWrite += r.willWrite;
    totals.skipped += r.skipped;
    totals.failed += r.failed;
    totals.missing += r.missing;
  }

  console.log('\n' + '='.repeat(72));
  console.log('TONG KET');
  console.log('='.repeat(72));
  console.log('  Se ghi / da ghi : ' + totals.willWrite);
  console.log('  Bo qua          : ' + totals.skipped);
  console.log('  Thieu field gia : ' + totals.missing);
  console.log('  Parse loi       : ' + totals.failed);

  if (!APPLY && totals.willWrite > 0) {
    console.log('\nDay moi la ban xem truoc. Chay lai voi --apply de ghi that:');
    console.log('  node scripts/migrate-price-to-long.js --apply');
  }

  if (totals.failed > 0) {
    console.log('\nCanh bao: co document khong parse duoc gia. Sua tay tren Console roi chay lai.');
  }

  process.exit(0);
}

main().catch((err) => {
  console.error('\nLoi khi chay migrate:', err);
  process.exit(1);
});
