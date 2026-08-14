/**
 * Test cho logic gop so lieu doanh thu.
 *
 * Nham vao lib/statsCore.js - phan logic thuan, khong cham Firestore.
 */

'use strict';

const assert = require('assert');
const core = require('../lib/statsCore');

function makeOrder(status, total, items) {
  return {
    orderStatus: status,
    pricing: { total: total },
    items: items || [],
  };
}

function item(productId, name, qty, lineTotal) {
  return {
    productId: productId,
    productName: name,
    quantity: qty,
    totalPrice: lineTotal,
  };
}

// ---------------------------------------------------------------------------
// toDateKey / dayRange - gio Viet Nam
// ---------------------------------------------------------------------------

describe('toDateKey - tinh theo gio Viet Nam', () => {
  it('don dat 20h ngay 14 (gio VN) van thuoc ngay 14', () => {
    // 20:00 gio VN ngay 14/08 = 13:00 UTC cung ngay
    assert.strictEqual(core.toDateKey(new Date('2026-08-14T13:00:00Z')), '2026-08-14');
  });

  it('don dat 23h30 gio VN van thuoc ngay do, khong nhay sang hom sau', () => {
    // 23:30 gio VN ngay 14/08 = 16:30 UTC cung ngay
    assert.strictEqual(core.toDateKey(new Date('2026-08-14T16:30:00Z')), '2026-08-14');
  });

  it('don dat 00h30 gio VN thuoc ngay moi', () => {
    // 00:30 gio VN ngay 15/08 = 17:30 UTC ngay 14/08
    assert.strictEqual(core.toDateKey(new Date('2026-08-14T17:30:00Z')), '2026-08-15');
  });
});

describe('dayRange', () => {
  it('mot ngay dai dung 24 gio', () => {
    const r = core.dayRange('2026-08-14');
    assert.strictEqual(r.end.getTime() - r.start.getTime(), 24 * 60 * 60 * 1000);
  });

  it('bat dau luc 00:00 gio VN, tuc 17:00 UTC hom truoc', () => {
    const r = core.dayRange('2026-08-14');
    assert.strictEqual(r.start.toISOString(), '2026-08-13T17:00:00.000Z');
  });
});

// ---------------------------------------------------------------------------
// aggregateOrders
// ---------------------------------------------------------------------------

describe('aggregateOrders', () => {
  it('cong doanh thu tu cac don da xac nhan tro len', () => {
    const stats = core.aggregateOrders('2026-08-14', [
      makeOrder('CONFIRMED', 1000000),
      makeOrder('SHIPPING', 2000000),
      makeOrder('DELIVERED', 3000000),
    ]);

    assert.strictEqual(stats.revenueVnd, 6000000);
    assert.strictEqual(stats.orderCount, 3);
  });

  it('don CHO XAC NHAN dem so don nhung chua tinh doanh thu', () => {
    const stats = core.aggregateOrders('2026-08-14', [
      makeOrder('PENDING', 5000000),
      makeOrder('DELIVERED', 1000000),
    ]);

    assert.strictEqual(stats.orderCount, 2);
    assert.strictEqual(stats.revenueVnd, 1000000, 'don PENDING khong duoc tinh doanh thu');
  });

  it('don huy dem rieng, khong tinh vao doanh thu lan so don', () => {
    const stats = core.aggregateOrders('2026-08-14', [
      makeOrder('DELIVERED', 1000000),
      makeOrder('CANCELLED', 9000000),
      makeOrder('CANCELLED', 8000000),
    ]);

    assert.strictEqual(stats.revenueVnd, 1000000);
    assert.strictEqual(stats.orderCount, 1);
    assert.strictEqual(stats.cancelledCount, 2);
  });

  it('dem tong so san pham ban ra', () => {
    const stats = core.aggregateOrders('2026-08-14', [
      makeOrder('DELIVERED', 3000000, [item('p1', 'iPhone', 2, 2000000), item('p2', 'Pixel', 1, 1000000)]),
    ]);

    assert.strictEqual(stats.itemCount, 3);
  });

  it('khong dem san pham cua don da huy', () => {
    const stats = core.aggregateOrders('2026-08-14', [
      makeOrder('CANCELLED', 3000000, [item('p1', 'iPhone', 5, 5000000)]),
    ]);

    assert.strictEqual(stats.itemCount, 0);
  });

  it('xep top san pham theo so luong ban', () => {
    const stats = core.aggregateOrders('2026-08-14', [
      makeOrder('DELIVERED', 0, [item('p1', 'iPhone', 1, 1000)]),
      makeOrder('DELIVERED', 0, [item('p2', 'Pixel', 5, 5000)]),
      makeOrder('DELIVERED', 0, [item('p3', 'Xiaomi', 3, 3000)]),
    ]);

    assert.deepStrictEqual(
      stats.topProducts.map((p) => p.productId),
      ['p2', 'p3', 'p1']
    );
  });

  it('cong don so luong cua cung san pham qua nhieu don', () => {
    const stats = core.aggregateOrders('2026-08-14', [
      makeOrder('DELIVERED', 0, [item('p1', 'iPhone', 2, 2000)]),
      makeOrder('DELIVERED', 0, [item('p1', 'iPhone', 3, 3000)]),
    ]);

    assert.strictEqual(stats.topProducts.length, 1);
    assert.strictEqual(stats.topProducts[0].quantity, 5);
    assert.strictEqual(stats.topProducts[0].revenueVnd, 5000);
  });

  it('chi giu toi da 5 san pham ban chay', () => {
    const orders = [];
    for (let i = 1; i <= 8; i++) {
      orders.push(makeOrder('DELIVERED', 0, [item('p' + i, 'SP' + i, i, i * 1000)]));
    }

    const stats = core.aggregateOrders('2026-08-14', orders);
    assert.strictEqual(stats.topProducts.length, 5);
  });

  it('ngay khong co don tra ve toan so 0', () => {
    const stats = core.aggregateOrders('2026-08-14', []);

    assert.strictEqual(stats.revenueVnd, 0);
    assert.strictEqual(stats.orderCount, 0);
    assert.strictEqual(stats.itemCount, 0);
    assert.strictEqual(stats.cancelledCount, 0);
    assert.deepStrictEqual(stats.topProducts, []);
  });

  it('khong vo khi don thieu pricing hoac items', () => {
    const stats = core.aggregateOrders('2026-08-14', [{ orderStatus: 'DELIVERED' }]);
    assert.strictEqual(stats.revenueVnd, 0);
    assert.strictEqual(stats.orderCount, 1);
  });
});

// ---------------------------------------------------------------------------
// summarize
// ---------------------------------------------------------------------------

describe('summarize', () => {
  const days = [
    { date: '2026-08-13', revenueVnd: 3000000, orderCount: 3, itemCount: 5, cancelledCount: 1, topProducts: [] },
    { date: '2026-08-14', revenueVnd: 1000000, orderCount: 1, itemCount: 2, cancelledCount: 0, topProducts: [] },
  ];

  it('cong don so lieu nhieu ngay', () => {
    const s = core.summarize(days);
    assert.strictEqual(s.revenueVnd, 4000000);
    assert.strictEqual(s.orderCount, 4);
    assert.strictEqual(s.itemCount, 7);
    assert.strictEqual(s.cancelledCount, 1);
  });

  it('gia tri don trung binh tinh tren don khong huy', () => {
    const s = core.summarize(days);
    assert.strictEqual(s.averageOrderVnd, 1000000);
  });

  it('ty le huy tinh tren TONG don da tao, gom ca don huy', () => {
    const s = core.summarize(days);
    // 1 huy / (4 khong huy + 1 huy) = 0.2
    assert.strictEqual(s.cancelRate, 0.2);
  });

  it('khong chia cho 0 khi chua co don nao', () => {
    const s = core.summarize([]);
    assert.strictEqual(s.averageOrderVnd, 0);
    assert.strictEqual(s.cancelRate, 0);
  });

  it('gop top san pham tu nhieu ngay', () => {
    const s = core.summarize([
      { revenueVnd: 0, orderCount: 0, itemCount: 0, cancelledCount: 0,
        topProducts: [{ productId: 'p1', productName: 'iPhone', quantity: 2, revenueVnd: 2000 }] },
      { revenueVnd: 0, orderCount: 0, itemCount: 0, cancelledCount: 0,
        topProducts: [{ productId: 'p1', productName: 'iPhone', quantity: 3, revenueVnd: 3000 }] },
    ]);

    assert.strictEqual(s.topProducts.length, 1);
    assert.strictEqual(s.topProducts[0].quantity, 5);
  });
});

// ---------------------------------------------------------------------------
// listDateKeys / isValidDateKey
// ---------------------------------------------------------------------------

describe('listDateKeys', () => {
  it('liet ke lien tuc gom ca hai dau', () => {
    const keys = core.listDateKeys('2026-08-12', '2026-08-15');
    assert.deepStrictEqual(keys, ['2026-08-12', '2026-08-13', '2026-08-14', '2026-08-15']);
  });

  it('cung mot ngay tra ve dung mot phan tu', () => {
    assert.deepStrictEqual(core.listDateKeys('2026-08-14', '2026-08-14'), ['2026-08-14']);
  });

  it('vuot qua cuoi thang van dung', () => {
    const keys = core.listDateKeys('2026-01-30', '2026-02-02');
    assert.deepStrictEqual(keys, ['2026-01-30', '2026-01-31', '2026-02-01', '2026-02-02']);
  });

  it('ton trong gioi han so ngay', () => {
    const keys = core.listDateKeys('2026-01-01', '2026-12-31', 10);
    assert.strictEqual(keys.length, 10);
  });
});

describe('isValidDateKey', () => {
  it('chap nhan dinh dang yyyy-MM-dd', () => {
    assert.strictEqual(core.isValidDateKey('2026-08-14'), true);
  });

  it('tu choi dinh dang khac', () => {
    for (const k of ['14-08-2026', '2026/08/14', '2026-8-14', '', null, 20260814]) {
      assert.strictEqual(core.isValidDateKey(k), false, 'key=' + k);
    }
  });
});
