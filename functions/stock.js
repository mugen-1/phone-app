/**
 * Callable lien quan ton kho.
 *
 * Dieu chinh kho phai chay o server vi hai ly do: chi admin duoc phep, va viec
 * doc ton hien tai roi ghi ton moi phai nguyen tu — hai admin sua cung luc ma
 * lam o client se ghi de len nhau.
 */

'use strict';

const { getFirestore } = require('firebase-admin/firestore');
const { onCall, HttpsError } = require('firebase-functions/v2/https');
const logger = require('firebase-functions/logger');

const stockCore = require('./lib/stockCore');

const COL = {
  PRODUCT_VARIANTS: 'product_variants',
  STOCK_LOGS: 'stock_logs',
  USERS: 'users',
};

/**
 * Lay uid, nem 'unauthenticated' neu chua dang nhap.
 *
 * @param {object} request request cua onCall
 * @return {string} uid
 */
function requireAuth(request) {
  if (!request.auth || !request.auth.uid) {
    throw new HttpsError('unauthenticated', 'Bạn cần đăng nhập để thực hiện thao tác này.');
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

// ---------------------------------------------------------------------------
// adjustStock
// ---------------------------------------------------------------------------

/**
 * Dieu chinh ton kho cua mot phien ban san pham.
 *
 * Input:  { variantId, delta, reason, note|null }
 *         reason thuoc: NHAP_HANG | KIEM_KE | HANG_LOI | TRA_HANG | DIEU_CHINH
 * Output: { variantId, before, after, delta }
 */
const adjustStock = onCall(async (request) => {
  const uid = requireAuth(request);
  const input = stockCore.validateAdjustInput(request.data);

  const db = getFirestore();

  const result = await db.runTransaction(async (tx) => {
    // ---- DOC ----
    const variantRef = db.collection(COL.PRODUCT_VARIANTS).doc(input.variantId);
    const userRef = db.collection(COL.USERS).doc(uid);

    const [variantSnap, userSnap] = await tx.getAll(variantRef, userRef);

    // Kiem tra quyen admin bang du lieu SERVER, khong tin client
    const userData = dataOrNull(userSnap);
    if (!userData || userData.role !== 'admin') {
      logger.warn('Chan adjustStock vi khong phai admin', { uid: uid });
      throw new HttpsError('permission-denied', 'Chỉ quản trị viên mới được điều chỉnh tồn kho.');
    }

    const variantData = dataOrNull(variantSnap);

    // ---- TINH ----
    const { before, after } = stockCore.computeNewStock(variantData, input.delta);
    const now = new Date();

    // ---- GHI ----
    tx.update(variantRef, { 'inventory.stockQuantity': after });

    tx.create(
      db.collection(COL.STOCK_LOGS).doc(),
      stockCore.buildStockLog({
        input: input,
        before: before,
        after: after,
        adminUid: uid,
        variantData: variantData,
        now: now,
      })
    );

    return {
      variantId: input.variantId,
      before: before,
      after: after,
      delta: input.delta,
    };
  });

  logger.info('adjustStock thanh cong', {
    uid: uid,
    variantId: result.variantId,
    delta: result.delta,
    after: result.after,
  });

  return result;
});

module.exports = { adjustStock };
