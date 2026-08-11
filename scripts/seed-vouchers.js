#!/usr/bin/env node
/**
 * seed-vouchers.js
 *
 * Tao 3 voucher mau de demo/test he thong ma giam gia (phase 2.3).
 *
 * CACH CHAY
 *   node scripts/seed-vouchers.js              # xem truoc, KHONG ghi gi
 *   node scripts/seed-vouchers.js --apply      # thuc su ghi
 *
 * XAC THUC (chon 1 trong 2)
 *   1. set GOOGLE_APPLICATION_CREDENTIALS=D:\path\serviceAccountKey.json
 *   2. Dat serviceAccountKey.json trong thu muc scripts/ (da nam trong .gitignore)
 *
 * CAI DAT
 *   npm install firebase-admin
 *
 * LUU Y: collection vouchers bi Firestore rules chan hoan toan phia client.
 * Chi script nay (dung Admin SDK) va Cloud Functions moi ghi/doc duoc.
 */

'use strict';

const fs = require('fs');
const path = require('path');
const admin = require('firebase-admin');

const APPLY = process.argv.includes('--apply');
const COLLECTION = 'vouchers';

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
// Du lieu 3 voucher mau
// ---------------------------------------------------------------------------

const DAY = 24 * 60 * 60 * 1000;
const now = Date.now();

/**
 * Document id CHINH LA ma voucher viet hoa. Cloud Function tra ma bang
 * vouchers.doc(code) nen khong can index hay query.
 */
const VOUCHERS = [
  {
    code: 'GIAM10',
    type: 'PERCENT',
    value: 10,                       // giam 10%
    maxDiscountVnd: 500000,          // nhung toi da 500.000d
    minOrderVnd: 1000000,            // don tu 1 trieu tro len
    startAt: new Date(now - DAY),
    endAt: new Date(now + 30 * DAY),
    usageLimit: 100,                 // tong 100 luot
    usedCount: 0,
    perUserLimit: 1,                 // moi nguoi 1 luot
    applicableCategories: [],        // rong = ap dung tat ca
    firstOrderOnly: false,
    isActive: true,
    description: 'Giam 10% toi da 500.000d cho don tu 1 trieu',
  },
  {
    code: 'CHAOBAN50K',
    type: 'FIXED',
    value: 50000,                    // giam thang 50.000d
    maxDiscountVnd: 0,               // khong ap dung voi type FIXED
    minOrderVnd: 500000,
    startAt: new Date(now - DAY),
    endAt: new Date(now + 90 * DAY),
    usageLimit: 0,                   // 0 = khong gioi han tong luot
    usedCount: 0,
    perUserLimit: 1,
    applicableCategories: [],
    firstOrderOnly: true,            // chi cho don dau tien
    isActive: true,
    description: 'Giam 50.000d cho don hang dau tien tu 500.000d',
  },
  {
    code: 'PHONE5',
    type: 'PERCENT',
    value: 5,
    maxDiscountVnd: 1000000,
    minOrderVnd: 0,
    startAt: new Date(now - DAY),
    endAt: new Date(now + 14 * DAY),
    usageLimit: 50,
    usedCount: 0,
    perUserLimit: 3,
    applicableCategories: ['Điện thoại'], // chi ap cho nganh hang nay
    firstOrderOnly: false,
    isActive: true,
    description: 'Giam 5% cho rieng nganh hang Dien thoai',
  },
];

// ---------------------------------------------------------------------------
// Main
// ---------------------------------------------------------------------------

async function main() {
  initFirebase();
  const db = admin.firestore();

  console.log('\nChe do: ' + (APPLY ? 'GHI THAT (--apply)' : 'XEM TRUOC (khong ghi gi)'));
  console.log('Collection: ' + COLLECTION);
  console.log('='.repeat(72));

  let willWrite = 0;
  let skipped = 0;

  for (const v of VOUCHERS) {
    const ref = db.collection(COLLECTION).doc(v.code);
    const snap = await ref.get();

    if (snap.exists) {
      // Khong ghi de: usedCount va redemptions cua ma dang chay se bi mat
      console.log('BO QUA  ' + v.code.padEnd(14) + ' (da ton tai)');
      skipped += 1;
      continue;
    }

    console.log('SE TAO  ' + v.code.padEnd(14) + ' ' + v.description);
    console.log('        type=' + v.type + ' value=' + v.value +
      ' minOrder=' + v.minOrderVnd +
      ' perUser=' + v.perUserLimit +
      ' firstOrderOnly=' + v.firstOrderOnly);
    willWrite += 1;

    if (APPLY) {
      await ref.set(Object.assign({}, v, { createdAt: new Date() }));
    }
  }

  console.log('='.repeat(72));
  console.log('Se tao / da tao : ' + willWrite);
  console.log('Bo qua          : ' + skipped);

  if (!APPLY && willWrite > 0) {
    console.log('\nDay moi la ban xem truoc. Chay lai voi --apply de ghi that:');
    console.log('  node scripts/seed-vouchers.js --apply');
  }

  if (skipped > 0) {
    console.log('\nMa da ton tai khong bi ghi de de khong mat usedCount va redemptions.');
    console.log('Muon tao lai thi xoa document do tren Firebase Console truoc.');
  }

  process.exit(0);
}

main().catch((err) => {
  console.error('\nLoi khi seed voucher:', err);
  process.exit(1);
});
