/**
 * Callable lien quan voucher.
 *
 * validateVoucher CHI XEM TRUOC - khong tru luot, khong ghi redemptions.
 * Viec tru luot chi xay ra trong transaction cua createOrder, de tranh tinh
 * huong xem truoc thanh cong roi don khong bao gio duoc tao ma van mat luot.
 */

'use strict';

const { getFirestore } = require('firebase-admin/firestore');
const { onCall, HttpsError } = require('firebase-functions/v2/https');
const logger = require('firebase-functions/logger');

const orderCore = require('./lib/orderCore');
const voucherCore = require('./lib/voucherCore');

const COL = {
  PHONES: 'PhoneDB',
  PRODUCT_VARIANTS: 'product_variants',
  ORDERS: 'orders',
  VOUCHERS: 'vouchers',
  RATE_LIMITS: 'rate_limits',
  CONFIG: 'config',
};

const REDEMPTIONS_SUBCOL = 'redemptions';
const SHIPPING_CONFIG_DOC_ID = 'shipping';

/**
 * Lay uid, nem 'unauthenticated' neu chua dang nhap.
 *
 * @param {object} request request cua onCall
 * @return {string} uid
 */
function requireAuth(request) {
  if (!request.auth || !request.auth.uid) {
    throw new HttpsError('unauthenticated', 'Bạn cần đăng nhập để dùng mã giảm giá.');
  }
  return request.auth.uid;
}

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
 * Ap rate limit chong do ma cho mot user.
 *
 * Bo dem luu o rate_limits/{uid}. Vuot nguong thi nem 'resource-exhausted'.
 *
 * @param {object} db Firestore instance
 * @param {string} uid uid nguoi goi
 */
async function enforceRateLimit(db, uid) {
  const ref = db.collection(COL.RATE_LIMITS).doc(uid);

  await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    const state = dataOrNull(snap);
    const nowMs = Date.now();

    const check = voucherCore.checkRateLimit(
      state ? state.validateVoucher : null,
      nowMs
    );

    if (!check.allowed) {
      logger.warn('Chan do ma voucher vi vuot rate limit', { uid: uid });
      throw new HttpsError(
        'resource-exhausted',
        'Bạn đã thử quá nhiều mã. Vui lòng đợi ít phút rồi thử lại.'
      );
    }

    tx.set(ref, { validateVoucher: check.nextState }, { merge: true });
  });
}

/**
 * Tinh cac dong hang tu gia THAT tren server.
 *
 * Dung chung cho validateVoucher: client gui len productId/variantId/quantity,
 * server tu tra gia va nganh hang.
 *
 * @param {object} db Firestore instance
 * @param {Array} items danh sach dong hang da validate
 * @return {Promise<{lines: Array, subtotalVnd: number}>}
 */
async function resolveLines(db, items) {
  const productIds = [...new Set(items.map((i) => i.productId))];
  const variantIds = [...new Set(items.map((i) => i.variantId).filter(Boolean))];

  const productSnaps = await Promise.all(
    productIds.map((id) => db.collection(COL.PHONES).doc(id).get())
  );
  const variantSnaps = await Promise.all(
    variantIds.map((id) => db.collection(COL.PRODUCT_VARIANTS).doc(id).get())
  );

  const productsById = new Map();
  productIds.forEach((id, i) => productsById.set(id, dataOrNull(productSnaps[i])));

  const variantsById = new Map();
  variantIds.forEach((id, i) => variantsById.set(id, dataOrNull(variantSnaps[i])));

  const lines = [];
  let subtotalVnd = 0;

  for (const line of items) {
    const productData = productsById.get(line.productId);
    if (!productData) {
      throw new HttpsError(
        'failed-precondition',
        'Sản phẩm trong giỏ không còn tồn tại. Vui lòng kiểm tra lại giỏ hàng.'
      );
    }

    const productName = productData.name || line.productId;
    const variantData = line.variantId ? variantsById.get(line.variantId) : null;
    const unitPriceVnd = orderCore.resolvePriceVnd(variantData, productData, productName);
    const lineTotalVnd = unitPriceVnd * line.quantity;

    subtotalVnd += lineTotalVnd;
    lines.push({ categoryName: productData.category || null, lineTotalVnd: lineTotalVnd });
  }

  return { lines: lines, subtotalVnd: subtotalVnd };
}

/**
 * Doc so lan user da dung mot ma va tong so don user da dat.
 *
 * @param {object} db Firestore instance
 * @param {string} code ma voucher da chuan hoa
 * @param {string} uid uid nguoi dung
 * @return {Promise<{userRedeemedCount: number, userOrderCount: number}>}
 */
async function readUserCounters(db, code, uid) {
  const redemptionRef = db
    .collection(COL.VOUCHERS)
    .doc(code)
    .collection(REDEMPTIONS_SUBCOL)
    .doc(uid);

  const [redemptionSnap, orderCountSnap] = await Promise.all([
    redemptionRef.get(),
    db.collection(COL.ORDERS).where('userId', '==', uid).count().get(),
  ]);

  const redemption = dataOrNull(redemptionSnap);

  return {
    userRedeemedCount: redemption && Number.isFinite(redemption.count) ? redemption.count : 0,
    userOrderCount: orderCountSnap.data().count,
  };
}

// ---------------------------------------------------------------------------
// validateVoucher
// ---------------------------------------------------------------------------

/**
 * Xem truoc ket qua ap ma. KHONG tru luot.
 *
 * Input:  { code, items: [{ productId, variantId, quantity }] }
 * Output: { valid, discountVnd, finalTotalVnd, message }
 */
const validateVoucher = onCall(async (request) => {
  const uid = requireAuth(request);
  const db = getFirestore();

  // Chan do ma truoc khi cham vao du lieu voucher
  await enforceRateLimit(db, uid);

  const code = voucherCore.normalizeCode(request.data && request.data.code);
  if (!code) {
    throw new HttpsError('invalid-argument', 'Vui lòng nhập mã giảm giá.');
  }

  // Dung lai bo validate cua don hang de chan input rac, chi can phan items
  const input = orderCore.validateInput({
    items: request.data && request.data.items,
    addressId: 'placeholder',
    paymentMethod: 'COD',
  });

  const { lines, subtotalVnd } = await resolveLines(db, input.items);

  const [voucherSnap, counters, shippingSnap] = await Promise.all([
    db.collection(COL.VOUCHERS).doc(code).get(),
    readUserCounters(db, code, uid),
    db.collection(COL.CONFIG).doc(SHIPPING_CONFIG_DOC_ID).get(),
  ]);

  const result = voucherCore.evaluateVoucher({
    voucher: dataOrNull(voucherSnap),
    lines: lines,
    subtotalVnd: subtotalVnd,
    userRedeemedCount: counters.userRedeemedCount,
    userOrderCount: counters.userOrderCount,
    nowMs: Date.now(),
  });

  // Ma loi chi tiet chi ghi o server, KHONG tra ve cho client
  if (!result.valid) {
    logger.info('validateVoucher tu choi', { uid: uid, code: code, reason: result.reason });
  }

  const shippingFeeVnd = orderCore.calcShippingFeeVnd(subtotalVnd, dataOrNull(shippingSnap));
  const finalTotalVnd = Math.max(0, subtotalVnd + shippingFeeVnd - result.discountVnd);

  return {
    valid: result.valid,
    discountVnd: result.discountVnd,
    finalTotalVnd: finalTotalVnd,
    message: result.message,
  };
});

module.exports = {
  validateVoucher,
  // Xuat de orders.js dung lai trong transaction
  COL: COL,
  REDEMPTIONS_SUBCOL: REDEMPTIONS_SUBCOL,
  dataOrNull: dataOrNull,
};
