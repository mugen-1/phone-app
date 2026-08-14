/**
 * Logic thuan cua viec gop so lieu doanh thu theo ngay.
 *
 * Tach khoi Firestore de unit test duoc ma khong can emulator.
 */

'use strict';

/** Trang thai don duoc tinh la doanh thu that. */
const REVENUE_STATUSES = ['CONFIRMED', 'SHIPPING', 'DELIVERED'];

/** So san pham ban chay luu moi ngay. */
const TOP_PRODUCTS_LIMIT = 5;

/** Mui gio Viet Nam, tinh theo phut lech so voi UTC. */
const VN_OFFSET_MINUTES = 7 * 60;

/**
 * Doi moc thoi gian sang khoa ngay dang yyyy-MM-dd theo gio Viet Nam.
 *
 * Dung gio Viet Nam chu khong phai UTC, neu khong don dat luc 8h toi se bi
 * tinh sang ngay hom sau.
 *
 * @param {Date} date moc thoi gian
 * @return {string} khoa ngay
 */
function toDateKey(date) {
  const shifted = new Date(date.getTime() + VN_OFFSET_MINUTES * 60 * 1000);
  const y = shifted.getUTCFullYear();
  const m = String(shifted.getUTCMonth() + 1).padStart(2, '0');
  const d = String(shifted.getUTCDate()).padStart(2, '0');
  return y + '-' + m + '-' + d;
}

/**
 * Khoang thoi gian cua mot ngay theo gio Viet Nam, tra ve moc UTC de query.
 *
 * @param {string} dateKey khoa ngay dang yyyy-MM-dd
 * @return {{start: Date, end: Date}} start la 00:00, end la 00:00 ngay ke tiep
 */
function dayRange(dateKey) {
  const [y, m, d] = dateKey.split('-').map(Number);
  const startUtcMs = Date.UTC(y, m - 1, d) - VN_OFFSET_MINUTES * 60 * 1000;
  return {
    start: new Date(startUtcMs),
    end: new Date(startUtcMs + 24 * 60 * 60 * 1000),
  };
}

/**
 * Doi gia tri thoi gian cua Firestore (Timestamp hoac Date) sang Date.
 *
 * @param {*} value gia tri goc
 * @return {?Date} moc thoi gian, null neu khong doc duoc
 */
function toDate(value) {
  if (!value) return null;
  if (typeof value.toDate === 'function') return value.toDate();
  if (value instanceof Date) return value;
  if (typeof value === 'number') return new Date(value);
  return null;
}

/**
 * Doc tong tien cua don.
 *
 * @param {object} order du lieu don
 * @return {number} tong tien, 0 neu thieu du lieu
 */
function readOrderTotal(order) {
  const total = order && order.pricing ? order.pricing.total : undefined;
  return Number.isFinite(total) ? total : 0;
}

/**
 * Gop danh sach don cua mot ngay thanh mot ban ghi thong ke.
 *
 * Don da huy khong tinh vao doanh thu nhung van dem rieng, de tinh ty le huy.
 *
 * @param {string} dateKey khoa ngay
 * @param {Array<object>} orders danh sach don trong ngay
 * @return {object} document ghi vao stats_daily/{dateKey}
 */
function aggregateOrders(dateKey, orders) {
  const list = Array.isArray(orders) ? orders : [];

  let revenueVnd = 0;
  let orderCount = 0;
  let itemCount = 0;
  let cancelledCount = 0;

  // productId -> { productId, productName, quantity, revenueVnd }
  const productMap = new Map();

  for (const order of list) {
    const status = order.orderStatus;

    if (status === 'CANCELLED') {
      cancelledCount += 1;
      continue;
    }

    // Don cho xac nhan chua chac thanh doanh thu, chi dem so don
    orderCount += 1;

    if (!REVENUE_STATUSES.includes(status)) {
      continue;
    }

    revenueVnd += readOrderTotal(order);

    const items = Array.isArray(order.items) ? order.items : [];
    for (const item of items) {
      const qty = Number.isFinite(item.quantity) ? item.quantity : 0;
      const lineTotal = Number.isFinite(item.totalPrice) ? item.totalPrice : 0;

      itemCount += qty;

      const id = item.productId || 'unknown';
      const entry = productMap.get(id) || {
        productId: id,
        productName: item.productName || id,
        quantity: 0,
        revenueVnd: 0,
      };
      entry.quantity += qty;
      entry.revenueVnd += lineTotal;
      productMap.set(id, entry);
    }
  }

  // Ban chay xep theo so luong ban, hoa thi xep theo doanh thu
  const topProducts = [...productMap.values()]
    .sort((a, b) => b.quantity - a.quantity || b.revenueVnd - a.revenueVnd)
    .slice(0, TOP_PRODUCTS_LIMIT);

  return {
    date: dateKey,
    revenueVnd: revenueVnd,
    orderCount: orderCount,
    itemCount: itemCount,
    cancelledCount: cancelledCount,
    topProducts: topProducts,
    updatedAt: new Date(),
  };
}

/**
 * Tong hop nhieu ngay thanh so lieu chung cho dashboard.
 *
 * @param {Array<object>} dailyStats danh sach ban ghi stats_daily
 * @return {object} cac chi so tong hop
 */
function summarize(dailyStats) {
  const list = Array.isArray(dailyStats) ? dailyStats : [];

  let revenueVnd = 0;
  let orderCount = 0;
  let itemCount = 0;
  let cancelledCount = 0;

  const productMap = new Map();

  for (const day of list) {
    revenueVnd += Number.isFinite(day.revenueVnd) ? day.revenueVnd : 0;
    orderCount += Number.isFinite(day.orderCount) ? day.orderCount : 0;
    itemCount += Number.isFinite(day.itemCount) ? day.itemCount : 0;
    cancelledCount += Number.isFinite(day.cancelledCount) ? day.cancelledCount : 0;

    const tops = Array.isArray(day.topProducts) ? day.topProducts : [];
    for (const p of tops) {
      const entry = productMap.get(p.productId) || {
        productId: p.productId,
        productName: p.productName,
        quantity: 0,
        revenueVnd: 0,
      };
      entry.quantity += Number.isFinite(p.quantity) ? p.quantity : 0;
      entry.revenueVnd += Number.isFinite(p.revenueVnd) ? p.revenueVnd : 0;
      productMap.set(p.productId, entry);
    }
  }

  // Giá trị đơn trung bình chỉ tính trên đơn không huỷ
  const averageOrderVnd = orderCount > 0 ? Math.round(revenueVnd / orderCount) : 0;

  // Tỷ lệ huỷ tính trên TỔNG đơn đã tạo, gồm cả đơn huỷ
  const totalCreated = orderCount + cancelledCount;
  const cancelRate = totalCreated > 0 ? cancelledCount / totalCreated : 0;

  const topProducts = [...productMap.values()]
    .sort((a, b) => b.quantity - a.quantity || b.revenueVnd - a.revenueVnd)
    .slice(0, TOP_PRODUCTS_LIMIT);

  return {
    revenueVnd: revenueVnd,
    orderCount: orderCount,
    itemCount: itemCount,
    cancelledCount: cancelledCount,
    averageOrderVnd: averageOrderVnd,
    cancelRate: cancelRate,
    topProducts: topProducts,
  };
}

/**
 * Liet ke cac khoa ngay lien tuc trong khoang, bao gom ca hai dau.
 *
 * @param {string} fromKey ngay bat dau
 * @param {string} toKey ngay ket thuc
 * @param {number} maxDays gioi han so ngay tra ve
 * @return {Array<string>} danh sach khoa ngay
 */
function listDateKeys(fromKey, toKey, maxDays) {
  const limit = Number.isFinite(maxDays) && maxDays > 0 ? maxDays : 366;
  const keys = [];

  const [fy, fm, fd] = fromKey.split('-').map(Number);
  const [ty, tm, td] = toKey.split('-').map(Number);

  let cursor = Date.UTC(fy, fm - 1, fd);
  const end = Date.UTC(ty, tm - 1, td);

  while (cursor <= end && keys.length < limit) {
    const d = new Date(cursor);
    keys.push(
      d.getUTCFullYear() +
        '-' +
        String(d.getUTCMonth() + 1).padStart(2, '0') +
        '-' +
        String(d.getUTCDate()).padStart(2, '0')
    );
    cursor += 24 * 60 * 60 * 1000;
  }

  return keys;
}

/**
 * Kiem tra khoa ngay dung dinh dang yyyy-MM-dd.
 *
 * @param {*} key gia tri can kiem tra
 * @return {boolean} true neu hop le
 */
function isValidDateKey(key) {
  return typeof key === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(key);
}

module.exports = {
  REVENUE_STATUSES,
  TOP_PRODUCTS_LIMIT,
  toDateKey,
  dayRange,
  toDate,
  readOrderTotal,
  aggregateOrders,
  summarize,
  listDateKeys,
  isValidDateKey,
};
