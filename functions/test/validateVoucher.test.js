/**
 * Test cho logic voucher.
 *
 * Nham vao lib/voucherCore.js - phan logic thuan, khong cham Firestore.
 * Phu day du 9 ma loi liet ke trong roadmap phase 2.3.
 */

'use strict';

const assert = require('assert');
const vc = require('../lib/voucherCore');

// ---------------------------------------------------------------------------
// Du lieu mau
// ---------------------------------------------------------------------------

const NOW = new Date('2026-06-15T10:00:00Z').getTime();
const DAY = 24 * 60 * 60 * 1000;

function makeVoucher(overrides) {
  return Object.assign(
    {
      code: 'GIAM10',
      type: 'PERCENT',
      value: 10,
      maxDiscountVnd: 0,
      minOrderVnd: 0,
      startAt: new Date(NOW - 7 * DAY),
      endAt: new Date(NOW + 7 * DAY),
      usageLimit: 100,
      usedCount: 0,
      perUserLimit: 1,
      applicableCategories: [],
      firstOrderOnly: false,
      isActive: true,
    },
    overrides || {}
  );
}

function evaluate(overrides) {
  const base = {
    voucher: makeVoucher(),
    lines: [{ categoryName: 'Điện thoại', lineTotalVnd: 1000000 }],
    subtotalVnd: 1000000,
    userRedeemedCount: 0,
    userOrderCount: 0,
    nowMs: NOW,
  };
  return vc.evaluateVoucher(Object.assign(base, overrides || {}));
}

// ---------------------------------------------------------------------------
// Du 9 ma loi
// ---------------------------------------------------------------------------

describe('evaluateVoucher - du 9 ma loi', () => {
  it('NOT_FOUND khi ma khong ton tai', () => {
    const r = evaluate({ voucher: null });
    assert.strictEqual(r.valid, false);
    assert.strictEqual(r.reason, 'NOT_FOUND');
  });

  it('INACTIVE khi ma bi tat', () => {
    const r = evaluate({ voucher: makeVoucher({ isActive: false }) });
    assert.strictEqual(r.reason, 'INACTIVE');
  });

  it('NOT_STARTED khi chua toi ngay bat dau', () => {
    const r = evaluate({ voucher: makeVoucher({ startAt: new Date(NOW + DAY) }) });
    assert.strictEqual(r.reason, 'NOT_STARTED');
  });

  it('EXPIRED khi da qua han', () => {
    const r = evaluate({ voucher: makeVoucher({ endAt: new Date(NOW - DAY) }) });
    assert.strictEqual(r.reason, 'EXPIRED');
  });

  it('MIN_ORDER_NOT_MET khi don chua dat gia tri toi thieu', () => {
    const r = evaluate({ voucher: makeVoucher({ minOrderVnd: 2000000 }) });
    assert.strictEqual(r.reason, 'MIN_ORDER_NOT_MET');
  });

  it('USAGE_LIMIT_REACHED khi het luot tong', () => {
    const r = evaluate({ voucher: makeVoucher({ usageLimit: 5, usedCount: 5 }) });
    assert.strictEqual(r.reason, 'USAGE_LIMIT_REACHED');
  });

  it('USER_LIMIT_REACHED khi user het luot rieng', () => {
    const r = evaluate({ voucher: makeVoucher({ perUserLimit: 2 }), userRedeemedCount: 2 });
    assert.strictEqual(r.reason, 'USER_LIMIT_REACHED');
  });

  it('NOT_FIRST_ORDER khi ma chi danh cho don dau ma user da tung dat', () => {
    const r = evaluate({ voucher: makeVoucher({ firstOrderOnly: true }), userOrderCount: 3 });
    assert.strictEqual(r.reason, 'NOT_FIRST_ORDER');
  });

  it('CATEGORY_MISMATCH khi gio khong co san pham thuoc nganh hang ap dung', () => {
    const r = evaluate({
      voucher: makeVoucher({ applicableCategories: ['Laptop'] }),
      lines: [{ categoryName: 'Điện thoại', lineTotalVnd: 1000000 }],
    });
    assert.strictEqual(r.reason, 'CATEGORY_MISMATCH');
  });
});

// ---------------------------------------------------------------------------
// Chong do ma: khong lo ma nao co that
// ---------------------------------------------------------------------------

describe('Chong do ma - thong bao khong phan biet ma sai voi ma het han', () => {
  it('NOT_FOUND, INACTIVE, NOT_STARTED, EXPIRED tra ve cung mot cau', () => {
    const messages = [
      evaluate({ voucher: null }).message,
      evaluate({ voucher: makeVoucher({ isActive: false }) }).message,
      evaluate({ voucher: makeVoucher({ startAt: new Date(NOW + DAY) }) }).message,
      evaluate({ voucher: makeVoucher({ endAt: new Date(NOW - DAY) }) }).message,
    ];

    const unique = [...new Set(messages)];
    assert.strictEqual(unique.length, 1, 'Bon truong hop nay phai cung mot thong bao');
  });

  it('ma loi chi tiet van khac nhau de log o server', () => {
    const reasons = [
      evaluate({ voucher: null }).reason,
      evaluate({ voucher: makeVoucher({ isActive: false }) }).reason,
      evaluate({ voucher: makeVoucher({ startAt: new Date(NOW + DAY) }) }).reason,
      evaluate({ voucher: makeVoucher({ endAt: new Date(NOW - DAY) }) }).reason,
    ];

    assert.strictEqual([...new Set(reasons)].length, 4);
  });
});

// ---------------------------------------------------------------------------
// Tinh so tien giam
// ---------------------------------------------------------------------------

describe('calcDiscountVnd', () => {
  it('PERCENT: giam dung phan tram', () => {
    const r = evaluate({ voucher: makeVoucher({ type: 'PERCENT', value: 10 }) });
    assert.strictEqual(r.valid, true);
    assert.strictEqual(r.discountVnd, 100000);
  });

  it('PERCENT: chan tran boi maxDiscountVnd', () => {
    const r = evaluate({
      voucher: makeVoucher({ type: 'PERCENT', value: 50, maxDiscountVnd: 200000 }),
      lines: [{ categoryName: 'Điện thoại', lineTotalVnd: 10000000 }],
      subtotalVnd: 10000000,
    });
    assert.strictEqual(r.discountVnd, 200000);
  });

  it('FIXED: giam dung so tien co dinh', () => {
    const r = evaluate({ voucher: makeVoucher({ type: 'FIXED', value: 50000 }) });
    assert.strictEqual(r.discountVnd, 50000);
  });

  it('FIXED: khong giam qua tong tien hang', () => {
    const r = evaluate({
      voucher: makeVoucher({ type: 'FIXED', value: 99999999 }),
      lines: [{ categoryName: 'Điện thoại', lineTotalVnd: 500000 }],
      subtotalVnd: 500000,
    });
    assert.strictEqual(r.discountVnd, 500000);
  });

  it('lam tron ve so nguyen dong', () => {
    const r = evaluate({
      voucher: makeVoucher({ type: 'PERCENT', value: 33 }),
      lines: [{ categoryName: 'Điện thoại', lineTotalVnd: 1000001 }],
      subtotalVnd: 1000001,
    });
    assert.ok(Number.isInteger(r.discountVnd), 'discountVnd phai la so nguyen');
  });
});

// ---------------------------------------------------------------------------
// Nganh hang
// ---------------------------------------------------------------------------

describe('calcEligibleSubtotalVnd - loc theo nganh hang', () => {
  it('applicableCategories rong thi ap cho tat ca', () => {
    const total = vc.calcEligibleSubtotalVnd(makeVoucher({ applicableCategories: [] }), [
      { categoryName: 'Điện thoại', lineTotalVnd: 1000 },
      { categoryName: 'Laptop', lineTotalVnd: 2000 },
    ]);
    assert.strictEqual(total, 3000);
  });

  it('chi cong phan hang thuoc nganh duoc ap', () => {
    const total = vc.calcEligibleSubtotalVnd(makeVoucher({ applicableCategories: ['Laptop'] }), [
      { categoryName: 'Điện thoại', lineTotalVnd: 1000 },
      { categoryName: 'Laptop', lineTotalVnd: 2000 },
    ]);
    assert.strictEqual(total, 2000);
  });

  it('so khop khong phan biet hoa thuong va khoang trang thua', () => {
    const total = vc.calcEligibleSubtotalVnd(makeVoucher({ applicableCategories: ['  laptop '] }), [
      { categoryName: 'Laptop', lineTotalVnd: 2000 },
    ]);
    assert.strictEqual(total, 2000);
  });

  it('giam gia tinh tren phan duoc ap, khong phai ca don', () => {
    const r = evaluate({
      voucher: makeVoucher({ type: 'PERCENT', value: 10, applicableCategories: ['Laptop'] }),
      lines: [
        { categoryName: 'Điện thoại', lineTotalVnd: 9000000 },
        { categoryName: 'Laptop', lineTotalVnd: 1000000 },
      ],
      subtotalVnd: 10000000,
    });
    // 10% cua 1.000.000 chu khong phai cua 10.000.000
    assert.strictEqual(r.discountVnd, 100000);
  });
});

// ---------------------------------------------------------------------------
// Truong hop hop le
// ---------------------------------------------------------------------------

describe('evaluateVoucher - ma hop le', () => {
  it('chap nhan ma con han, con luot, dat dieu kien', () => {
    const r = evaluate();
    assert.strictEqual(r.valid, true);
    assert.strictEqual(r.reason, null);
    assert.ok(r.discountVnd > 0);
  });

  it('khong co usageLimit thi khong gioi han luot tong', () => {
    const r = evaluate({ voucher: makeVoucher({ usageLimit: 0, usedCount: 9999 }) });
    assert.strictEqual(r.valid, true);
  });

  it('khong co startAt/endAt thi coi nhu luon trong han', () => {
    const r = evaluate({ voucher: makeVoucher({ startAt: null, endAt: null }) });
    assert.strictEqual(r.valid, true);
  });

  it('firstOrderOnly chap nhan khi user chua dat don nao', () => {
    const r = evaluate({ voucher: makeVoucher({ firstOrderOnly: true }), userOrderCount: 0 });
    assert.strictEqual(r.valid, true);
  });
});

// ---------------------------------------------------------------------------
// normalizeCode
// ---------------------------------------------------------------------------

describe('normalizeCode', () => {
  it('bo khoang trang va viet hoa', () => {
    assert.strictEqual(vc.normalizeCode('  giam10 '), 'GIAM10');
  });

  it('tra null khi rong hoac khong phai chuoi', () => {
    assert.strictEqual(vc.normalizeCode(''), null);
    assert.strictEqual(vc.normalizeCode('   '), null);
    assert.strictEqual(vc.normalizeCode(null), null);
    assert.strictEqual(vc.normalizeCode(123), null);
  });
});

// ---------------------------------------------------------------------------
// Rate limit
// ---------------------------------------------------------------------------

describe('checkRateLimit - chan do ma', () => {
  it('cho qua lan dau va bat dau cua so moi', () => {
    const r = vc.checkRateLimit(null, NOW);
    assert.strictEqual(r.allowed, true);
    assert.strictEqual(r.nextState.count, 1);
    assert.strictEqual(r.nextState.windowStartMs, NOW);
  });

  it('cho qua khi chua toi nguong', () => {
    const r = vc.checkRateLimit({ count: 9, windowStartMs: NOW }, NOW + 1000);
    assert.strictEqual(r.allowed, true);
    assert.strictEqual(r.nextState.count, 10);
  });

  it('chan khi da du 10 lan trong cua so', () => {
    const r = vc.checkRateLimit({ count: 10, windowStartMs: NOW }, NOW + 1000);
    assert.strictEqual(r.allowed, false);
  });

  it('mo lai sau khi het cua so 10 phut', () => {
    const r = vc.checkRateLimit({ count: 10, windowStartMs: NOW }, NOW + 10 * 60 * 1000);
    assert.strictEqual(r.allowed, true);
    assert.strictEqual(r.nextState.count, 1);
  });

  it('cau hinh dung 10 lan moi 10 phut', () => {
    assert.strictEqual(vc.RATE_LIMIT.maxAttempts, 10);
    assert.strictEqual(vc.RATE_LIMIT.windowMs, 10 * 60 * 1000);
  });
});

// ---------------------------------------------------------------------------
// toMillis
// ---------------------------------------------------------------------------

describe('toMillis - doc duoc ca Timestamp lan Date', () => {
  it('doc Firestore Timestamp', () => {
    assert.strictEqual(vc.toMillis({ toMillis: () => 12345 }), 12345);
  });

  it('doc Date', () => {
    assert.strictEqual(vc.toMillis(new Date(12345)), 12345);
  });

  it('tra null khi khong co gia tri', () => {
    assert.strictEqual(vc.toMillis(null), null);
    assert.strictEqual(vc.toMillis(undefined), null);
  });
});
