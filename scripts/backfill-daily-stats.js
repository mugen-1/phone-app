#!/usr/bin/env node
/**
 * backfill-daily-stats.js
 *
 * Gop lai so lieu doanh thu cua cac ngay da qua vao collection stats_daily.
 *
 * VI SAO CAN SCRIPT NAY
 *   Function aggregateDailyStats chay tu dong luc 0h05 moi ngay, nhung
 *   scheduled function bat buoc Blaze plan. O giai doan Spark, day la cach
 *   duy nhat de co du lieu cho dashboard — va chay lai bat cu luc nao cung duoc.
 *
 * CACH CHAY
 *   node scripts/backfill-daily-stats.js                 # xem truoc 30 ngay gan nhat
 *   node scripts/backfill-daily-stats.js --apply         # ghi that
 *   node scripts/backfill-daily-stats.js --days=90 --apply
 *
 * XAC THUC (chon 1 trong 2)
 *   1. set GOOGLE_APPLICATION_CREDENTIALS=D:\path\serviceAccountKey.json
 *   2. Dat serviceAccountKey.json trong thu muc scripts/ (da nam trong .gitignore)
 *
 * CAI DAT
 *   npm install firebase-admin
 */

'use strict';

const fs = require('fs');
const path = require('path');
const admin = require('firebase-admin');

// Dung chung logic gop voi Cloud Function de so lieu khong bao gio lech nhau
const statsCore = require('../functions/lib/statsCore');

const APPLY = process.argv.includes('--apply');

const DAYS_ARG = process.argv.find((a) => a.startsWith('--days='));
const DAYS = DAYS_ARG ? Math.max(1, parseInt(DAYS_ARG.split('=')[1], 10) || 30) : 30;

const COL_ORDERS = 'orders';
const COL_STATS = 'stats_daily';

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
// Main
// ---------------------------------------------------------------------------

async function main() {
  initFirebase();
  const db = admin.firestore();

  console.log('\nChe do : ' + (APPLY ? 'GHI THAT (--apply)' : 'XEM TRUOC (khong ghi gi)'));
  console.log('So ngay: ' + DAYS);
  console.log('='.repeat(78));

  // Liet ke tu ngay xa nhat den hom nay
  const today = new Date();
  const fromDate = new Date(today.getTime() - (DAYS - 1) * 24 * 60 * 60 * 1000);
  const dateKeys = statsCore.listDateKeys(
    statsCore.toDateKey(fromDate),
    statsCore.toDateKey(today),
    DAYS
  );

  let totalRevenue = 0;
  let totalOrders = 0;
  let daysWithData = 0;

  console.log(
    'Ngay'.padEnd(12) +
    'Doanh thu'.padStart(16) +
    'Don'.padStart(6) +
    'SP'.padStart(6) +
    'Huy'.padStart(6)
  );
  console.log('-'.repeat(78));

  for (const dateKey of dateKeys) {
    const { start, end } = statsCore.dayRange(dateKey);

    const snapshot = await db
      .collection(COL_ORDERS)
      .where('createdAt', '>=', start)
      .where('createdAt', '<', end)
      .get();

    const orders = snapshot.docs.map((doc) => doc.data());
    const stats = statsCore.aggregateOrders(dateKey, orders);

    totalRevenue += stats.revenueVnd;
    totalOrders += stats.orderCount;
    if (orders.length > 0) daysWithData += 1;

    console.log(
      dateKey.padEnd(12) +
      formatVnd(stats.revenueVnd).padStart(16) +
      String(stats.orderCount).padStart(6) +
      String(stats.itemCount).padStart(6) +
      String(stats.cancelledCount).padStart(6)
    );

    if (APPLY) {
      await db.collection(COL_STATS).doc(dateKey).set(stats);
    }
  }

  console.log('-'.repeat(78));
  console.log('Tong doanh thu : ' + formatVnd(totalRevenue));
  console.log('Tong so don    : ' + totalOrders);
  console.log('Ngay co du lieu: ' + daysWithData + '/' + dateKeys.length);

  if (!APPLY) {
    console.log('\nDay moi la ban xem truoc. Chay lai voi --apply de ghi that:');
    console.log('  node scripts/backfill-daily-stats.js --apply');
  } else {
    console.log('\nDa ghi ' + dateKeys.length + ' ban ghi vao ' + COL_STATS + '.');
    console.log('Mo tab Tong quan trong app de xem.');
  }

  process.exit(0);
}

/** Dinh dang tien cho de doc trong terminal. */
function formatVnd(value) {
  return new Intl.NumberFormat('vi-VN').format(value) + 'd';
}

main().catch((err) => {
  console.error('\nLoi khi backfill:', err);
  process.exit(1);
});
