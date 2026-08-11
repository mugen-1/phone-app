/**
 * Cac callable function lien quan don hang.
 *
 * Nguyen tac: client KHONG duoc gui gia hay tong tien len. Server tu tra gia tu
 * Firestore, tu tinh phi ship, tru ton kho nguyen tu trong transaction.
 */

'use strict';

const { getFirestore, FieldValue } = require('firebase-admin/firestore');
const { onCall, HttpsError } = require('firebase-functions/v2/https');
const logger = require('firebase-functions/logger');

const core = require('./lib/orderCore');
const voucherCore = require('./lib/voucherCore');

// Ten collection - phai khop data/FirestoreCollections.java ben Android
const COL = {
  PHONES: 'PhoneDB',
  PRODUCT_VARIANTS: 'product_variants',
  CARTS: 'carts',
  ORDERS: 'orders',
  ORDER_SEQUENCE: 'order_sequence',
  ADDRESSES: 'addresses',
  USERS: 'users',
  CONFIG: 'config',
  VOUCHERS: 'vouchers',
};

const REDEMPTIONS_SUBCOL = 'redemptions';

const SEQUENCE_DOC_ID = 'counter';
const SHIPPING_CONFIG_DOC_ID = 'shipping';

/**
 * Lay uid tu context, nem 'unauthenticated' neu chua dang nhap.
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
// createOrder
// ---------------------------------------------------------------------------

/**
 * Tao don hang.
 *
 * Input:  { items: [{ productId, variantId, quantity }], addressId,
 *           paymentMethod, voucherCode|null, customer: { fullName, phone, email, note } }
 * Output: { orderId, orderCode, total }
 */
const createOrder = onCall(async (request) => {
  const uid = requireAuth(request);
  const input = core.validateInput(request.data);
  const customer = (request.data && request.data.customer) || {};

  const db = getFirestore();

  const result = await db.runTransaction(async (tx) => {
    // ---- GIAI DOAN DOC: Firestore bat buoc doc het truoc khi ghi ----

    const productIds = [...new Set(input.items.map((i) => i.productId))];
    const variantIds = [...new Set(input.items.map((i) => i.variantId).filter(Boolean))];

    const productRefs = productIds.map((id) => db.collection(COL.PHONES).doc(id));
    const variantRefs = variantIds.map((id) => db.collection(COL.PRODUCT_VARIANTS).doc(id));
    const addressRef = db.collection(COL.ADDRESSES).doc(input.addressId);
    const shippingRef = db.collection(COL.CONFIG).doc(SHIPPING_CONFIG_DOC_ID);
    const counterRef = db.collection(COL.ORDER_SEQUENCE).doc(SEQUENCE_DOC_ID);
    const cartQuery = db.collection(COL.CARTS).where('userId', '==', uid);

    // Voucher: doc ca document ma va so luot user nay da dung
    const voucherRef = input.voucherCode
      ? db.collection(COL.VOUCHERS).doc(input.voucherCode)
      : null;
    const redemptionRef = voucherRef
      ? voucherRef.collection(REDEMPTIONS_SUBCOL).doc(uid)
      : null;

    const allRefs = [...productRefs, ...variantRefs, addressRef, shippingRef, counterRef];
    if (voucherRef) allRefs.push(voucherRef, redemptionRef);

    const snaps = allRefs.length > 0 ? await tx.getAll(...allRefs) : [];

    let cursor = 0;
    const productsById = new Map();
    for (const id of productIds) {
      productsById.set(id, dataOrNull(snaps[cursor++]));
    }
    const variantsById = new Map();
    for (const id of variantIds) {
      variantsById.set(id, dataOrNull(snaps[cursor++]));
    }
    const addressData = dataOrNull(snaps[cursor++]);
    const shippingConfig = dataOrNull(snaps[cursor++]);
    const counterData = dataOrNull(snaps[cursor++]);
    const voucherData = voucherRef ? dataOrNull(snaps[cursor++]) : null;
    const redemptionData = redemptionRef ? dataOrNull(snaps[cursor++]) : null;

    // Doc gio hang de xoa sau khi tao don thanh cong
    const cartSnap = await tx.get(cartQuery);

    // Dem so don da dat, dung cho dieu kien firstOrderOnly cua voucher
    let userOrderCount = 0;
    if (voucherRef && voucherData && voucherData.firstOrderOnly === true) {
      const userOrdersSnap = await tx.get(db.collection(COL.ORDERS).where('userId', '==', uid));
      userOrderCount = userOrdersSnap.size;
    }

    // ---- GIAI DOAN TINH: khong cham Firestore ----

    const now = new Date();
    const nextSeq = (counterData && Number.isFinite(counterData.value) ? counterData.value : 0) + 1;
    const orderCode = core.formatOrderCode(nextSeq);

    // Validate LAI voucher ngay trong transaction. Khong tin ket qua
    // validateVoucher goi truoc do vi luot dung hoac han su dung co the da doi.
    let voucherResult = null;

    const built = core.buildOrder({
      uid: uid,
      input: input,
      variantsById: variantsById,
      productsById: productsById,
      addressData: addressData,
      shippingConfig: shippingConfig,
      customer: customer,
      orderCode: orderCode,
      now: now,
      evaluateDiscount: (lines, subtotalVnd) => {
        if (!input.voucherCode) return null;

        voucherResult = voucherCore.evaluateVoucher({
          voucher: voucherData,
          lines: lines,
          subtotalVnd: subtotalVnd,
          userRedeemedCount:
            redemptionData && Number.isFinite(redemptionData.count) ? redemptionData.count : 0,
          userOrderCount: userOrderCount,
          nowMs: now.getTime(),
        });

        if (!voucherResult.valid) {
          logger.info('createOrder tu choi voucher', {
            uid: uid,
            code: input.voucherCode,
            reason: voucherResult.reason,
          });
          throw new HttpsError('failed-precondition', voucherResult.message);
        }

        return voucherResult;
      },
    });

    // ---- GIAI DOAN GHI ----

    // Tru ton kho tung variant
    for (const upd of built.stockUpdates) {
      tx.update(db.collection(COL.PRODUCT_VARIANTS).doc(upd.variantId), {
        'inventory.stockQuantity': upd.after,
      });
    }

    // Tang bo dem ma don
    tx.set(counterRef, { value: nextSeq, updatedAt: now }, { merge: true });

    // Ghi don hang, dung create() de chan ghi de neu ma don trung
    const orderRef = db.collection(COL.ORDERS).doc(orderCode);
    tx.create(orderRef, built.orderDoc);

    // Tru luot voucher nguyen tu cung voi viec tao don
    if (voucherRef && voucherResult && voucherResult.valid) {
      tx.update(voucherRef, { usedCount: FieldValue.increment(1) });
      tx.set(
        redemptionRef,
        {
          uid: uid,
          count: FieldValue.increment(1),
          lastOrderCode: orderCode,
          lastRedeemedAt: now,
        },
        { merge: true }
      );
    }

    // Xoa gio hang cua user
    cartSnap.forEach((doc) => tx.delete(doc.ref));

    return {
      orderId: orderCode,
      orderCode: orderCode,
      total: built.totalVnd,
      discountVnd: built.discountVnd,
    };
  });

  logger.info('createOrder thanh cong', {
    uid: uid,
    orderCode: result.orderCode,
    total: result.total,
  });

  return result;
});

// ---------------------------------------------------------------------------
// cancelOrder
// ---------------------------------------------------------------------------

/**
 * Huy don hang va hoan lai ton kho.
 *
 * Chi cho huy khi orderStatus la PENDING hoac CONFIRMED.
 *
 * Input:  { orderId, reason|null }
 * Output: { orderId, orderStatus }
 */
const cancelOrder = onCall(async (request) => {
  const uid = requireAuth(request);

  const orderId = request.data && request.data.orderId;
  if (typeof orderId !== 'string' || orderId.trim() === '') {
    throw new HttpsError('invalid-argument', 'Thiếu mã đơn hàng.');
  }

  const reason =
    request.data && typeof request.data.reason === 'string' && request.data.reason.trim() !== ''
      ? request.data.reason.trim()
      : 'Khách hàng huỷ đơn';

  const db = getFirestore();

  const result = await db.runTransaction(async (tx) => {
    // ---- DOC ----
    const orderRef = db.collection(COL.ORDERS).doc(orderId);
    const userRef = db.collection(COL.USERS).doc(uid);

    const [orderSnap, userSnap] = await tx.getAll(orderRef, userRef);
    const orderData = dataOrNull(orderSnap);
    const userData = dataOrNull(userSnap);
    const isAdmin = !!userData && userData.role === 'admin';

    core.assertCancellable(orderData, uid, isAdmin);

    // Doc ton kho hien tai cua cac variant trong don de hoan lai
    const items = Array.isArray(orderData.items) ? orderData.items : [];
    const variantIds = [...new Set(items.map((i) => i.variantId).filter(Boolean))];

    const variantRefs = variantIds.map((id) => db.collection(COL.PRODUCT_VARIANTS).doc(id));
    const variantSnaps = variantRefs.length > 0 ? await tx.getAll(...variantRefs) : [];

    const stockById = new Map();
    variantIds.forEach((id, idx) => {
      const data = dataOrNull(variantSnaps[idx]);
      // Variant da bi xoa thi bo qua, khong the hoan kho vao cho khong ton tai
      stockById.set(id, data ? core.readVariantStock(data) : null);
    });

    // ---- GHI ----
    const now = new Date();

    // Hoan lai so luong da tru, cong don theo tung dong hang
    const restoreById = new Map();
    for (const item of items) {
      if (!item.variantId) continue;
      const qty = Number.isFinite(item.quantity) ? item.quantity : 0;
      restoreById.set(item.variantId, (restoreById.get(item.variantId) || 0) + qty);
    }

    for (const [variantId, qty] of restoreById) {
      const current = stockById.get(variantId);
      if (current === null || current === undefined) {
        logger.warn('Bo qua hoan kho vi variant khong con ton tai', { variantId: variantId });
        continue;
      }
      tx.update(db.collection(COL.PRODUCT_VARIANTS).doc(variantId), {
        'inventory.stockQuantity': current + qty,
      });
    }

    tx.update(orderRef, {
      orderStatus: 'CANCELLED',
      updatedAt: now,
      statusHistory: FieldValue.arrayUnion({
        status: 'CANCELLED',
        timestamp: now,
        note: reason,
      }),
    });

    return { orderId: orderId, orderStatus: 'CANCELLED' };
  });

  logger.info('cancelOrder thanh cong', { uid: uid, orderId: orderId });

  return result;
});

module.exports = { createOrder, cancelOrder };
