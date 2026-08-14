/**
 * Thong ke doanh thu cho Admin.
 *
 * Vi sao gop truoc thay vi doc thang orders moi lan mo dashboard: so don tang
 * dan theo thoi gian, doc het moi lan mo se ngay cang cham va ton read quota.
 * Gop san moi ngay thi dashboard chi doc toi da vai chuc document.
 */

'use strict';

const { getFirestore } = require('firebase-admin/firestore');
const { onCall, HttpsError } = require('firebase-functions/v2/https');
const { onSchedule } = require('firebase-functions/v2/scheduler');
const logger = require('firebase-functions/logger');

const statsCore = require('./lib/statsCore');

const COL = {
  ORDERS: 'orders',
  STATS_DAILY: 'stats_daily',
  USERS: 'users',
};

/** So ngay toi da mot lan xem dashboard, chan doc qua nhieu document. */
const MAX_RANGE_DAYS = 90;

/**
 * Doc du lieu snapshot, tra null neu document khong ton tai.
 *
 * @param {object} snap DocumentSnapshot
 * @return {?object} du lieu hoac null
 */
function dataOrNull(snap) {
  return snap && snap.exists ? snap.data() : null;
}

/**
 * Bat buoc nguoi goi la admin, doc role tu du lieu SERVER.
 *
 * @param {object} db Firestore instance
 * @param {object} request request cua onCall
 * @return {Promise<string>} uid cua admin
 */
async function requireAdmin(db, request) {
  if (!request.auth || !request.auth.uid) {
    throw new HttpsError('unauthenticated', 'Bạn cần đăng nhập để xem thống kê.');
  }

  const uid = request.auth.uid;
  const userSnap = await db.collection(COL.USERS).doc(uid).get();
  const userData = dataOrNull(userSnap);

  if (!userData || userData.role !== 'admin') {
    logger.warn('Chan getDashboardStats vi khong phai admin', { uid: uid });
    throw new HttpsError('permission-denied', 'Chỉ quản trị viên mới xem được thống kê.');
  }

  return uid;
}

/**
 * Gop don hang cua mot ngay va ghi vao stats_daily/{dateKey}.
 *
 * Dung chung cho scheduled function va script backfill.
 *
 * @param {object} db Firestore instance
 * @param {string} dateKey khoa ngay dang yyyy-MM-dd
 * @return {Promise<object>} ban ghi da ghi
 */
async function aggregateDay(db, dateKey) {
  const { start, end } = statsCore.dayRange(dateKey);

  const snapshot = await db
    .collection(COL.ORDERS)
    .where('createdAt', '>=', start)
    .where('createdAt', '<', end)
    .get();

  const orders = snapshot.docs.map((doc) => doc.data());
  const stats = statsCore.aggregateOrders(dateKey, orders);

  await db.collection(COL.STATS_DAILY).doc(dateKey).set(stats);

  return stats;
}

// ---------------------------------------------------------------------------
// aggregateDailyStats - chay 0h hang ngay
// ---------------------------------------------------------------------------

/**
 * Gop so lieu cua NGAY HOM TRUOC vao luc 0h05 moi ngay.
 *
 * Chay lech 5 phut so voi nua dem de chac chan moi don cua ngay hom truoc da
 * ghi xong.
 *
 * LUU Y: scheduled function can Blaze plan de deploy (dung Cloud Scheduler).
 * O gia doan Spark, dung scripts/backfill-daily-stats.js de gop thu cong.
 */
const aggregateDailyStats = onSchedule(
  {
    schedule: '5 0 * * *',
    timeZone: 'Asia/Ho_Chi_Minh',
  },
  async () => {
    const db = getFirestore();

    const yesterday = new Date(Date.now() - 24 * 60 * 60 * 1000);
    const dateKey = statsCore.toDateKey(yesterday);

    const stats = await aggregateDay(db, dateKey);

    logger.info('aggregateDailyStats xong', {
      date: dateKey,
      revenueVnd: stats.revenueVnd,
      orderCount: stats.orderCount,
    });
  }
);

// ---------------------------------------------------------------------------
// getDashboardStats
// ---------------------------------------------------------------------------

/**
 * Lay so lieu dashboard trong mot khoang ngay.
 *
 * Input:  { from: "yyyy-MM-dd", to: "yyyy-MM-dd" }
 * Output: { daily: [...], summary: {...} }
 */
const getDashboardStats = onCall(async (request) => {
  const db = getFirestore();
  await requireAdmin(db, request);

  const data = request.data || {};
  const from = data.from;
  const to = data.to;

  if (!statsCore.isValidDateKey(from) || !statsCore.isValidDateKey(to)) {
    throw new HttpsError('invalid-argument', 'Khoảng ngày không hợp lệ.');
  }
  if (from > to) {
    throw new HttpsError('invalid-argument', 'Ngày bắt đầu phải trước ngày kết thúc.');
  }

  const dateKeys = statsCore.listDateKeys(from, to, MAX_RANGE_DAYS);

  const refs = dateKeys.map((key) => db.collection(COL.STATS_DAILY).doc(key));
  const snaps = refs.length > 0 ? await db.getAll(...refs) : [];

  // Ngay chua co ban ghi tra ve so 0 de bieu do khong bi dut quang
  const daily = dateKeys.map((key, i) => {
    const existing = dataOrNull(snaps[i]);
    return (
      existing || {
        date: key,
        revenueVnd: 0,
        orderCount: 0,
        itemCount: 0,
        cancelledCount: 0,
        topProducts: [],
      }
    );
  });

  return {
    daily: daily,
    summary: statsCore.summarize(daily),
  };
});

module.exports = {
  aggregateDailyStats,
  getDashboardStats,
  aggregateDay,
};
