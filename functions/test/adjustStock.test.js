/**
 * Test cho logic dieu chinh ton kho.
 *
 * Nham vao lib/stockCore.js - phan logic thuan, khong cham Firestore.
 */

'use strict';

const assert = require('assert');
const core = require('../lib/stockCore');

const NOW = new Date('2026-08-14T10:00:00Z');

function makeVariant(stock, overrides) {
  return Object.assign(
    {
      productId: 'p1',
      display: { name: 'Titan Tự nhiên - 8GB/256GB', shortName: '256GB' },
      inventory: { isAvailable: true, sku: 'IP15P-256', stockQuantity: stock },
    },
    overrides || {}
  );
}

function input(overrides) {
  return Object.assign(
    { variantId: 'v1', delta: 10, reason: 'NHAP_HANG', note: null },
    overrides || {}
  );
}

/** Bat HttpsError va tra ve code cua no. */
function codeOf(fn) {
  try {
    fn();
  } catch (e) {
    return e.code || 'no-code';
  }
  return null;
}

// ---------------------------------------------------------------------------
// validateAdjustInput
// ---------------------------------------------------------------------------

describe('validateAdjustInput', () => {
  it('chap nhan input hop le', () => {
    const r = core.validateAdjustInput({ variantId: 'v1', delta: 5, reason: 'NHAP_HANG' });
    assert.strictEqual(r.variantId, 'v1');
    assert.strictEqual(r.delta, 5);
    assert.strictEqual(r.reason, 'NHAP_HANG');
    assert.strictEqual(r.note, null);
  });

  it('chap nhan delta am de tru kho', () => {
    const r = core.validateAdjustInput({ variantId: 'v1', delta: -3, reason: 'HANG_LOI' });
    assert.strictEqual(r.delta, -3);
  });

  it('nem invalid-argument khi thieu variantId', () => {
    assert.strictEqual(
      codeOf(() => core.validateAdjustInput({ delta: 5, reason: 'NHAP_HANG' })),
      'invalid-argument'
    );
  });

  it('nem invalid-argument khi delta bang 0', () => {
    assert.strictEqual(
      codeOf(() => core.validateAdjustInput({ variantId: 'v1', delta: 0, reason: 'NHAP_HANG' })),
      'invalid-argument'
    );
  });

  it('nem invalid-argument khi delta khong phai so nguyen', () => {
    for (const d of [1.5, '5', null, NaN]) {
      assert.strictEqual(
        codeOf(() => core.validateAdjustInput({ variantId: 'v1', delta: d, reason: 'NHAP_HANG' })),
        'invalid-argument',
        'delta=' + d + ' le ra phai bi tu choi'
      );
    }
  });

  it('nem invalid-argument khi delta vuot gioi han', () => {
    assert.strictEqual(
      codeOf(() =>
        core.validateAdjustInput({ variantId: 'v1', delta: 10001, reason: 'NHAP_HANG' })
      ),
      'invalid-argument'
    );
  });

  it('nem invalid-argument khi ly do khong thuoc danh sach', () => {
    for (const r of ['LY_DO_LA', '', null, 'nhap_hang']) {
      assert.strictEqual(
        codeOf(() => core.validateAdjustInput({ variantId: 'v1', delta: 5, reason: r })),
        'invalid-argument',
        'reason=' + r + ' le ra phai bi tu choi'
      );
    }
  });

  it('chap nhan du 5 ly do trong danh sach', () => {
    for (const r of ['NHAP_HANG', 'KIEM_KE', 'HANG_LOI', 'TRA_HANG', 'DIEU_CHINH']) {
      assert.doesNotThrow(
        () => core.validateAdjustInput({ variantId: 'v1', delta: 1, reason: r }),
        'reason=' + r + ' le ra phai duoc chap nhan'
      );
    }
  });

  it('cat bot ghi chu qua dai', () => {
    const long = 'x'.repeat(500);
    const r = core.validateAdjustInput({
      variantId: 'v1',
      delta: 1,
      reason: 'KIEM_KE',
      note: long,
    });
    assert.strictEqual(r.note.length, 200);
  });
});

// ---------------------------------------------------------------------------
// computeNewStock
// ---------------------------------------------------------------------------

describe('computeNewStock', () => {
  it('cong dung khi nhap them hang', () => {
    const r = core.computeNewStock(makeVariant(10), 5);
    assert.deepStrictEqual(r, { before: 10, after: 15 });
  });

  it('tru dung khi bot hang', () => {
    const r = core.computeNewStock(makeVariant(10), -4);
    assert.deepStrictEqual(r, { before: 10, after: 6 });
  });

  it('cho phep tru ve dung 0', () => {
    const r = core.computeNewStock(makeVariant(3), -3);
    assert.strictEqual(r.after, 0);
  });

  it('nem failed-precondition khi ket qua am', () => {
    assert.strictEqual(
      codeOf(() => core.computeNewStock(makeVariant(3), -4)),
      'failed-precondition'
    );
  });

  it('thong bao loi noi ro con bao nhieu', () => {
    try {
      core.computeNewStock(makeVariant(3), -10);
      assert.fail('Le ra phai nem loi');
    } catch (e) {
      assert.ok(e.message.includes('3'), 'thieu so ton hien tai: ' + e.message);
      assert.ok(e.message.includes('10'), 'thieu so muon tru: ' + e.message);
    }
  });

  it('nem not-found khi variant khong ton tai', () => {
    assert.strictEqual(codeOf(() => core.computeNewStock(null, 5)), 'not-found');
  });

  it('coi ton kho la 0 khi thieu du lieu inventory', () => {
    const r = core.computeNewStock({ productId: 'p1' }, 7);
    assert.deepStrictEqual(r, { before: 0, after: 7 });
  });
});

// ---------------------------------------------------------------------------
// buildStockLog
// ---------------------------------------------------------------------------

describe('buildStockLog', () => {
  it('ghi du thong tin de tra cuu sau nay', () => {
    const log = core.buildStockLog({
      input: input({ delta: -2, reason: 'HANG_LOI', note: 'Vỡ màn hình' }),
      before: 10,
      after: 8,
      adminUid: 'admin-1',
      variantData: makeVariant(10),
      now: NOW,
    });

    assert.strictEqual(log.variantId, 'v1');
    assert.strictEqual(log.productId, 'p1');
    assert.strictEqual(log.delta, -2);
    assert.strictEqual(log.before, 10);
    assert.strictEqual(log.after, 8);
    assert.strictEqual(log.reason, 'HANG_LOI');
    assert.strictEqual(log.adminUid, 'admin-1');
    assert.strictEqual(log.note, 'Vỡ màn hình');
    assert.strictEqual(log.createdAt, NOW);
  });

  it('luu san ten phien ban de man lich su khoi phai doc them', () => {
    const log = core.buildStockLog({
      input: input(),
      before: 0,
      after: 10,
      adminUid: 'admin-1',
      variantData: makeVariant(0),
      now: NOW,
    });

    assert.strictEqual(log.variantShortName, '256GB');
    assert.strictEqual(log.variantName, 'Titan Tự nhiên - 8GB/256GB');
  });

  it('luu nhan tieng Viet cua ly do', () => {
    const log = core.buildStockLog({
      input: input({ reason: 'KIEM_KE' }),
      before: 5,
      after: 15,
      adminUid: 'admin-1',
      variantData: makeVariant(5),
      now: NOW,
    });

    assert.strictEqual(log.reasonLabel, core.STOCK_REASONS.KIEM_KE);
  });

  it('khong vo khi variant thieu nhom display', () => {
    const log = core.buildStockLog({
      input: input(),
      before: 0,
      after: 10,
      adminUid: 'admin-1',
      variantData: { productId: 'p1' },
      now: NOW,
    });

    assert.strictEqual(log.variantName, null);
    assert.strictEqual(log.variantShortName, null);
  });
});

// ---------------------------------------------------------------------------
// isLowStock
// ---------------------------------------------------------------------------

describe('isLowStock', () => {
  it('bao sap het khi con tu 1 den 5', () => {
    for (let i = 1; i <= 5; i++) {
      assert.strictEqual(core.isLowStock(i), true, 'stock=' + i);
    }
  });

  it('khong bao sap het khi con tren 5', () => {
    assert.strictEqual(core.isLowStock(6), false);
    assert.strictEqual(core.isLowStock(100), false);
  });

  it('het hang (0) khong tinh la sap het, do la nhom rieng', () => {
    assert.strictEqual(core.isLowStock(0), false);
  });

  it('nguong canh bao dung bang 5', () => {
    assert.strictEqual(core.LOW_STOCK_THRESHOLD, 5);
  });
});
