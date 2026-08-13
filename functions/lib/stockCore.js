/**
 * Logic thuan cua viec dieu chinh ton kho.
 *
 * Tach khoi Firestore de unit test duoc ma khong can emulator.
 */

'use strict';

const { HttpsError } = require('firebase-functions/v2/https');

/**
 * Ly do dieu chinh kho.
 *
 * Bat buoc chon mot trong nam ly do nay de sau con truy duoc vi sao ton kho
 * thay doi. Cho nhap ly do tu do se khien bao cao kho vo nghia.
 */
const STOCK_REASONS = {
  NHAP_HANG: 'Nhập hàng mới',
  KIEM_KE: 'Kiểm kê định kỳ',
  HANG_LOI: 'Hàng lỗi, huỷ bỏ',
  TRA_HANG: 'Khách trả hàng',
  DIEU_CHINH: 'Điều chỉnh thủ công',
};

/** Bien dong toi da moi lan, chan go nham them mot so 0. */
const MAX_DELTA = 10000;

/** Nguong canh bao sap het hang. */
const LOW_STOCK_THRESHOLD = 5;

/**
 * Kiem tra input client gui len.
 *
 * @param {object} data payload tu client
 * @return {{variantId: string, delta: number, reason: string, note: ?string}}
 */
function validateAdjustInput(data) {
  if (!data || typeof data !== 'object') {
    throw new HttpsError('invalid-argument', 'Thiếu dữ liệu điều chỉnh kho.');
  }

  const variantId = data.variantId;
  if (typeof variantId !== 'string' || variantId.trim() === '') {
    throw new HttpsError('invalid-argument', 'Thiếu mã phiên bản sản phẩm.');
  }

  const delta = data.delta;
  if (!Number.isInteger(delta) || delta === 0) {
    throw new HttpsError('invalid-argument', 'Số lượng điều chỉnh phải là số nguyên khác 0.');
  }
  if (Math.abs(delta) > MAX_DELTA) {
    throw new HttpsError(
      'invalid-argument',
      'Số lượng điều chỉnh vượt quá giới hạn ' + MAX_DELTA + '.'
    );
  }

  const reason = data.reason;
  if (!Object.prototype.hasOwnProperty.call(STOCK_REASONS, reason)) {
    throw new HttpsError('invalid-argument', 'Lý do điều chỉnh không hợp lệ.');
  }

  // Ghi chu tuy chon, cat bot neu qua dai
  const note =
    typeof data.note === 'string' && data.note.trim() !== ''
      ? data.note.trim().slice(0, 200)
      : null;

  return { variantId: variantId.trim(), delta: delta, reason: reason, note: note };
}

/**
 * Doc ton kho hien tai cua variant. Du lieu long trong nhom `inventory`.
 *
 * @param {?object} variantData du lieu variant
 * @return {number} so luong ton, 0 neu thieu du lieu
 */
function readStock(variantData) {
  const inv = variantData && variantData.inventory;
  const stock = inv ? inv.stockQuantity : undefined;
  return Number.isFinite(stock) ? stock : 0;
}

/**
 * Tinh ton kho moi sau khi cong delta.
 *
 * @param {?object} variantData du lieu variant doc trong transaction
 * @param {number} delta bien dong, am la tru
 * @return {{before: number, after: number}}
 */
function computeNewStock(variantData, delta) {
  if (!variantData) {
    throw new HttpsError('not-found', 'Không tìm thấy phiên bản sản phẩm.');
  }

  const before = readStock(variantData);
  const after = before + delta;

  // Ton kho am la sai du lieu, khong phai truong hop hop le
  if (after < 0) {
    throw new HttpsError(
      'failed-precondition',
      'Không thể trừ ' + Math.abs(delta) + ' vì tồn kho chỉ còn ' + before + '.'
    );
  }

  return { before: before, after: after };
}

/**
 * Dung ban ghi lich su dieu chinh kho.
 *
 * @param {object} args tham so
 * @param {object} args.input ket qua validateAdjustInput
 * @param {number} args.before ton kho truoc khi doi
 * @param {number} args.after ton kho sau khi doi
 * @param {string} args.adminUid uid nguoi thuc hien
 * @param {?object} args.variantData du lieu variant, de luu kem ten cho de tra cuu
 * @param {Date} args.now moc thoi gian
 * @return {object} document ghi vao stock_logs
 */
function buildStockLog(args) {
  const { input, before, after, adminUid, variantData, now } = args;

  const display = (variantData && variantData.display) || {};

  return {
    variantId: input.variantId,
    productId: (variantData && variantData.productId) || null,
    // Luu san ten de man lich su khong phai doc them variant
    variantName: display.name || null,
    variantShortName: display.shortName || null,
    delta: input.delta,
    before: before,
    after: after,
    reason: input.reason,
    reasonLabel: STOCK_REASONS[input.reason],
    note: input.note,
    adminUid: adminUid,
    createdAt: now,
  };
}

/**
 * Ton kho co dang o muc canh bao khong.
 *
 * @param {number} stock so luong ton
 * @return {boolean} true khi con it hon hoac bang nguong canh bao
 */
function isLowStock(stock) {
  return stock > 0 && stock <= LOW_STOCK_THRESHOLD;
}

module.exports = {
  STOCK_REASONS,
  MAX_DELTA,
  LOW_STOCK_THRESHOLD,
  validateAdjustInput,
  readStock,
  computeNewStock,
  buildStockLog,
  isLowStock,
};
