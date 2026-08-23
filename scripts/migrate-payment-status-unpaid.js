#!/usr/bin/env node
/**
 * migrate-payment-status-unpaid.js
 *
 * Doi paymentInfo.status tu "PENDING" sang "UNPAID" cho cac don tao TRUOC khi
 * phase 5.1 doi nghia cua hai trang thai nay.
 *
 * BOI CANH
 *   Truoc phase 5.1, enum PaymentStatus chi co PENDING/PAID/FAILED nen moi don
 *   moi tao deu ghi "PENDING" voi nghia "chua tra tien".
 *   Tu phase 5.1 nghia da doi:
 *     UNPAID  = chua tra dong nao, chua khoi tao giao dich nao
 *     PENDING = da chuyen khoan, DANG CHO admin doi chieu sao ke
 *   Khong migrate thi don COD cu hien nham nhan "Cho xac nhan thanh toan"
 *   trong khi thuc te chua ai tra dong nao.
 *
 * PHAM VI — CHI dong vao document thoa DU ca ba dieu kien:
 *   1. paymentInfo.status === "PENDING"
 *   2. paymentInfo.paidAt == null        (da tra roi thi khong dung vao)
 *   3. createdAt < moc thoi gian --before
 *   Don tao SAU moc do da ghi "UNPAID" san, khong can sua.
 *
 * CACH CHAY
 *   node scripts/migrate-payment-status-unpaid.js                    # xem truoc, KHONG ghi
 *   node scripts/migrate-payment-status-unpaid.js --limit 5 --apply  # chay thu 5 ban ghi
 *   node scripts/migrate-payment-status-unpaid.js --apply            # ap dung toan bo
 *
 * THAM SO
 *   --apply           thuc su ghi. Khong co co nay thi chi in ra du dinh lam gi.
 *   --limit N         chi xu ly toi da N document. Dung de chay thu truoc.
 *   --before ISO      moc thoi gian, mac dinh la luc chay script.
 *                     Vi du: --before 2026-08-24T00:00:00+07:00
 *
 * XAC THUC (chon 1 trong 2)
 *   1. set GOOGLE_APPLICATION_CREDENTIALS=D:\path\serviceAccountKey.json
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

const COLLECTION = 'orders';
const FROM_STATUS = 'PENDING';
const TO_STATUS = 'UNPAID';

/** Firestore chi cho toi da 500 thao tac moi batch. */
const BATCH_SIZE = 400;

function readArg(name) {
  const index = process.argv.indexOf(name);
  if (index === -1 || index === process.argv.length - 1) return null;
  return process.argv[index + 1];
}

function parseLimit() {
  const raw = readArg('--limit');
  if (raw === null) return Infinity;

  const value = Number(raw);
  if (!Number.isInteger(value) || value <= 0) {
    console.error('--limit phai la so nguyen duong');
    process.exit(1);
  }
  return value;
}

function parseBefore() {
  const raw = readArg('--before');
  if (raw === null) return new Date();

  const value = new Date(raw);
  if (Number.isNaN(value.getTime())) {
    console.error('--before khong phai moc thoi gian hop le: ' + raw);
    process.exit(1);
  }
  return value;
}

// ---------------------------------------------------------------------------
// Xac thuc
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
// Loc document can sua
// ---------------------------------------------------------------------------

/** Doi gia tri thoi gian cua Firestore ve Date, chap nhan ca Timestamp lan Date. */
function toDate(value) {
  if (!value) return null;
  if (typeof value.toDate === 'function') return value.toDate();
  if (value instanceof Date) return value;
  return null;
}

/**
 * Document nay co can sua khong, va neu khong thi vi sao.
 * @returns {{ eligible: boolean, reason: string }}
 */
function inspect(data, before) {
  const payment = data.paymentInfo;

  if (!payment || typeof payment !== 'object') {
    return { eligible: false, reason: 'khong co paymentInfo' };
  }

  if (payment.status !== FROM_STATUS) {
    return { eligible: false, reason: 'status = ' + payment.status };
  }

  // Da co moc tra tien thi day la don DA tra that, khong phai du lieu cu
  if (payment.paidAt) {
    return { eligible: false, reason: 'da co paidAt, khong dung vao' };
  }

  const createdAt = toDate(data.createdAt);
  if (createdAt === null) {
    return { eligible: false, reason: 'khong doc duoc createdAt' };
  }

  if (createdAt >= before) {
    return { eligible: false, reason: 'tao sau moc --before' };
  }

  return { eligible: true, reason: '' };
}

// ---------------------------------------------------------------------------
// Chay
// ---------------------------------------------------------------------------

async function main() {
  const limit = parseLimit();
  const before = parseBefore();

  initFirebase();
  const db = admin.firestore();

  console.log('');
  console.log('='.repeat(72));
  console.log('Collection : ' + COLLECTION);
  console.log('Doi        : paymentInfo.status  ' + FROM_STATUS + ' -> ' + TO_STATUS);
  console.log('Moc        : chi don tao truoc ' + before.toISOString());
  console.log('Gioi han   : ' + (limit === Infinity ? 'khong gioi han' : limit + ' document'));
  console.log('Che do     : ' + (APPLY ? 'GHI THAT (--apply)' : 'XEM TRUOC (khong ghi gi)'));
  console.log('='.repeat(72));

  const snapshot = await db.collection(COLLECTION).get();

  if (snapshot.empty) {
    console.log('\n(collection rong hoac khong ton tai)');
    return;
  }

  const toWrite = [];
  const skipReasons = {};

  snapshot.forEach((doc) => {
    if (toWrite.length >= limit) return;

    const result = inspect(doc.data(), before);

    if (result.eligible) {
      toWrite.push(doc.ref);
    } else {
      skipReasons[result.reason] = (skipReasons[result.reason] || 0) + 1;
    }
  });

  console.log('\nTong document doc duoc : ' + snapshot.size);
  console.log('Se sua                 : ' + toWrite.length);
  console.log('Bo qua                 : ' + (snapshot.size - toWrite.length));

  Object.keys(skipReasons).sort().forEach((reason) => {
    console.log('   - ' + reason + ': ' + skipReasons[reason]);
  });

  if (toWrite.length === 0) {
    console.log('\nKhong co gi de sua.');
    return;
  }

  if (!APPLY) {
    console.log('\nDay moi la xem truoc, CHUA ghi gi.');
    console.log('Chay thu vai ban ghi : node scripts/migrate-payment-status-unpaid.js --limit 5 --apply');
    console.log('Ap dung toan bo      : node scripts/migrate-payment-status-unpaid.js --apply');
    return;
  }

  let written = 0;
  for (let i = 0; i < toWrite.length; i += BATCH_SIZE) {
    const batch = db.batch();
    const slice = toWrite.slice(i, i + BATCH_SIZE);

    slice.forEach((ref) => {
      // Chi dung dung mot field, khong ghi de ca object paymentInfo
      batch.update(ref, { 'paymentInfo.status': TO_STATUS });
    });

    await batch.commit();
    written += slice.length;
    console.log('Da ghi ' + written + '/' + toWrite.length);
  }

  console.log('\nXong. Da sua ' + written + ' document.');
}

main()
  .then(() => process.exit(0))
  .catch((err) => {
    console.error('\nLoi:', err);
    process.exit(1);
  });
