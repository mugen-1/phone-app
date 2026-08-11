/**
 * Logic thuan cua he thong voucher.
 *
 * Tach khoi Firestore de unit test duoc. Moi ham nhan du lieu da doc san va tra
 * ve ket qua, khong tu doc/ghi gi.
 *
 * NGUYEN TAC BAO MAT: thong bao tra ve cho nguoi dung KHONG phan biet "ma khong
 * ton tai" voi "ma da het han" - lam vay la lo cho ke do biet ma nao co that.
 * Ma loi chi tiet chi dung de ghi log o server.
 */

'use strict';

/** Cac ma loi noi bo, chi dung de log o server. */
const REASON = {
  NOT_FOUND: 'NOT_FOUND',
  INACTIVE: 'INACTIVE',
  NOT_STARTED: 'NOT_STARTED',
  EXPIRED: 'EXPIRED',
  MIN_ORDER_NOT_MET: 'MIN_ORDER_NOT_MET',
  USAGE_LIMIT_REACHED: 'USAGE_LIMIT_REACHED',
  USER_LIMIT_REACHED: 'USER_LIMIT_REACHED',
  NOT_FIRST_ORDER: 'NOT_FIRST_ORDER',
  CATEGORY_MISMATCH: 'CATEGORY_MISMATCH',
};

/**
 * Thong bao hien cho nguoi dung, gom theo nhom de khong lo ma nao co that.
 *
 * NOT_FOUND, INACTIVE, NOT_STARTED, EXPIRED deu tra ve CUNG MOT cau: nguoi
 * ngoai khong the phan biet ma sai voi ma that nhung het han.
 *
 * Cac truong hop con lai thi ma chac chan la co that va da qua vong kiem tra
 * ton tai, nen noi ro ly do de nguoi dung biet cach xu ly.
 */
const USER_MESSAGE = {
  NOT_FOUND: 'Mã giảm giá không hợp lệ hoặc đã hết hạn.',
  INACTIVE: 'Mã giảm giá không hợp lệ hoặc đã hết hạn.',
  NOT_STARTED: 'Mã giảm giá không hợp lệ hoặc đã hết hạn.',
  EXPIRED: 'Mã giảm giá không hợp lệ hoặc đã hết hạn.',
  MIN_ORDER_NOT_MET: 'Đơn hàng chưa đạt giá trị tối thiểu để dùng mã này.',
  USAGE_LIMIT_REACHED: 'Mã giảm giá đã hết lượt sử dụng.',
  USER_LIMIT_REACHED: 'Bạn đã dùng hết số lượt cho mã này.',
  NOT_FIRST_ORDER: 'Mã này chỉ áp dụng cho đơn hàng đầu tiên.',
  CATEGORY_MISMATCH: 'Mã này không áp dụng cho sản phẩm trong giỏ của bạn.',
};

/** Rate limit chong do ma: toi da 10 lan trong 10 phut moi user. */
const RATE_LIMIT = {
  maxAttempts: 10,
  windowMs: 10 * 60 * 1000,
};

/**
 * Chuan hoa ma voucher: bo khoang trang, viet hoa.
 *
 * @param {*} raw ma do nguoi dung nhap
 * @return {?string} ma da chuan hoa, null neu rong
 */
function normalizeCode(raw) {
  if (typeof raw !== 'string') return null;
  const code = raw.trim().toUpperCase();
  return code === '' ? null : code;
}

/**
 * Doi gia tri thoi gian cua Firestore (Timestamp hoac Date) sang milli giay.
 *
 * @param {*} value gia tri goc
 * @return {?number} moc thoi gian, null neu khong doc duoc
 */
function toMillis(value) {
  if (!value) return null;
  if (typeof value.toMillis === 'function') return value.toMillis();
  if (value instanceof Date) return value.getTime();
  if (typeof value === 'number') return value;
  return null;
}

/**
 * Tao ket qua tu choi kem ma ly do de log.
 *
 * @param {string} reason ma ly do trong REASON
 * @return {{valid: boolean, reason: string, message: string, discountVnd: number}}
 */
function reject(reason) {
  return {
    valid: false,
    reason: reason,
    message: USER_MESSAGE[reason] || USER_MESSAGE.NOT_FOUND,
    discountVnd: 0,
  };
}

/**
 * Tinh so tien duoc giam theo loai voucher.
 *
 * PERCENT: giam theo phan tram, chan tran boi maxDiscountVnd neu co.
 * FIXED:   giam so tien co dinh, khong bao gio vuot qua tong tien hang.
 *
 * @param {object} voucher du lieu voucher
 * @param {number} eligibleSubtotalVnd tong tien phan hang duoc ap ma
 * @return {number} so tien giam, don vi dong
 */
function calcDiscountVnd(voucher, eligibleSubtotalVnd) {
  let discount;

  if (voucher.type === 'PERCENT') {
    const percent = Number.isFinite(voucher.value) ? voucher.value : 0;
    discount = Math.round((eligibleSubtotalVnd * percent) / 100);

    if (Number.isFinite(voucher.maxDiscountVnd) && voucher.maxDiscountVnd > 0) {
      discount = Math.min(discount, voucher.maxDiscountVnd);
    }
  } else {
    // FIXED
    discount = Number.isFinite(voucher.value) ? Math.round(voucher.value) : 0;
  }

  // Khong bao gio giam qua so tien hang duoc ap ma
  return Math.max(0, Math.min(discount, eligibleSubtotalVnd));
}

/**
 * Tinh tong tien cua phan hang duoc ap voucher.
 *
 * applicableCategories rong nghia la ap dung cho tat ca.
 *
 * @param {object} voucher du lieu voucher
 * @param {Array<{categoryName: ?string, lineTotalVnd: number}>} lines cac dong hang
 * @return {number} tong tien phan duoc ap ma
 */
function calcEligibleSubtotalVnd(voucher, lines) {
  const categories = Array.isArray(voucher.applicableCategories)
    ? voucher.applicableCategories
    : [];

  if (categories.length === 0) {
    return lines.reduce((sum, l) => sum + l.lineTotalVnd, 0);
  }

  const allowed = new Set(categories.map((c) => String(c).trim().toLowerCase()));

  return lines.reduce((sum, l) => {
    const cat = l.categoryName ? String(l.categoryName).trim().toLowerCase() : '';
    return allowed.has(cat) ? sum + l.lineTotalVnd : sum;
  }, 0);
}

/**
 * Kiem tra voucher va tinh so tien giam.
 *
 * Thu tu kiem tra co chu dich: cac dieu kien khong lo thong tin (ton tai, con
 * hieu luc) chay truoc, roi moi den cac dieu kien noi ro ly do.
 *
 * @param {object} args tham so
 * @param {?object} args.voucher du lieu document vouchers/{code}, null neu khong co
 * @param {Array<{categoryName: ?string, lineTotalVnd: number}>} args.lines cac dong hang
 * @param {number} args.subtotalVnd tong tien hang cua ca don
 * @param {number} args.userRedeemedCount so lan user nay da dung ma
 * @param {number} args.userOrderCount tong so don user nay da dat
 * @param {number} args.nowMs moc thoi gian hien tai
 * @return {{valid: boolean, reason: ?string, message: string, discountVnd: number}}
 */
function evaluateVoucher(args) {
  const { voucher, lines, subtotalVnd, userRedeemedCount, userOrderCount, nowMs } = args;

  // 1. Ton tai
  if (!voucher) {
    return reject(REASON.NOT_FOUND);
  }

  // 2. Con bat
  if (voucher.isActive === false) {
    return reject(REASON.INACTIVE);
  }

  // 3. Da toi ngay bat dau chua
  const startAt = toMillis(voucher.startAt);
  if (startAt !== null && nowMs < startAt) {
    return reject(REASON.NOT_STARTED);
  }

  // 4. Con han khong
  const endAt = toMillis(voucher.endAt);
  if (endAt !== null && nowMs > endAt) {
    return reject(REASON.EXPIRED);
  }

  // 5. Con luot tong khong
  const usageLimit = voucher.usageLimit;
  const usedCount = Number.isFinite(voucher.usedCount) ? voucher.usedCount : 0;
  if (Number.isFinite(usageLimit) && usageLimit > 0 && usedCount >= usageLimit) {
    return reject(REASON.USAGE_LIMIT_REACHED);
  }

  // 6. User con luot khong
  const perUserLimit = voucher.perUserLimit;
  if (Number.isFinite(perUserLimit) && perUserLimit > 0 && userRedeemedCount >= perUserLimit) {
    return reject(REASON.USER_LIMIT_REACHED);
  }

  // 7. Chi danh cho don dau tien
  if (voucher.firstOrderOnly === true && userOrderCount > 0) {
    return reject(REASON.NOT_FIRST_ORDER);
  }

  // 8. Nganh hang co khop khong
  const eligibleSubtotalVnd = calcEligibleSubtotalVnd(voucher, lines);
  if (eligibleSubtotalVnd <= 0) {
    return reject(REASON.CATEGORY_MISMATCH);
  }

  // 9. Dat gia tri don toi thieu chua
  // Doi chieu voi tong tien CA DON, khong phai chi phan duoc ap ma
  const minOrderVnd = Number.isFinite(voucher.minOrderVnd) ? voucher.minOrderVnd : 0;
  if (subtotalVnd < minOrderVnd) {
    return reject(REASON.MIN_ORDER_NOT_MET);
  }

  const discountVnd = calcDiscountVnd(voucher, eligibleSubtotalVnd);

  return {
    valid: true,
    reason: null,
    message: 'Đã áp dụng mã giảm giá.',
    discountVnd: discountVnd,
  };
}

/**
 * Kiem tra rate limit chong do ma.
 *
 * @param {?object} state du lieu document rate_limits/{uid}
 * @param {number} nowMs moc thoi gian hien tai
 * @return {{allowed: boolean, nextState: {count: number, windowStartMs: number}}}
 */
function checkRateLimit(state, nowMs) {
  const windowStartMs = state && Number.isFinite(state.windowStartMs) ? state.windowStartMs : 0;
  const count = state && Number.isFinite(state.count) ? state.count : 0;

  // Het cua so thi bat dau dem lai tu dau
  if (nowMs - windowStartMs >= RATE_LIMIT.windowMs) {
    return { allowed: true, nextState: { count: 1, windowStartMs: nowMs } };
  }

  if (count >= RATE_LIMIT.maxAttempts) {
    return { allowed: false, nextState: { count: count, windowStartMs: windowStartMs } };
  }

  return { allowed: true, nextState: { count: count + 1, windowStartMs: windowStartMs } };
}

module.exports = {
  REASON,
  USER_MESSAGE,
  RATE_LIMIT,
  normalizeCode,
  toMillis,
  calcDiscountVnd,
  calcEligibleSubtotalVnd,
  evaluateVoucher,
  checkRateLimit,
};
