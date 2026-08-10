/**
 * Test cho logic tao don hang.
 *
 * Test o day nham vao lib/orderCore.js - phan logic thuan, khong cham Firestore.
 * Nho vay chay duoc bang `npm test` ma khong can emulator.
 *
 * Phan I/O (transaction, tru ton kho that) test bang emulator, xem functions/README.md.
 */

'use strict';

const assert = require('assert');
const core = require('../lib/orderCore');

// ---------------------------------------------------------------------------
// Du lieu mau
// ---------------------------------------------------------------------------

const UID = 'user-abc';

function makeProduct(overrides) {
  return Object.assign(
    {
      name: 'iPhone 15 Pro',
      price: '25.990.000₫',
      priceVnd: 25990000,
      imageUrl: 'https://example.com/ip15.jpg',
    },
    overrides || {}
  );
}

function makeVariant(overrides) {
  const base = {
    productId: 'p1',
    attributes: { color: 'Titan Tự nhiên', colorHex: '#8A8A8A', ram: '8GB', storage: '256GB' },
    display: { name: 'Titan Tự nhiên - 8GB/256GB', shortName: '256GB' },
    inventory: { isAvailable: true, sku: 'IP15P-256', stockQuantity: 10 },
  };
  return Object.assign(base, overrides || {});
}

function makeAddress(overrides) {
  return Object.assign(
    {
      userId: UID,
      recipientName: 'Nguyễn Văn A',
      phone: '0900000000',
      fullAddress: '123 Lê Lợi, Quận 1, TP.HCM',
    },
    overrides || {}
  );
}

function buildArgs(overrides) {
  const input = core.validateInput({
    items: [{ productId: 'p1', variantId: 'v1', quantity: 2 }],
    addressId: 'addr1',
    paymentMethod: 'COD',
  });

  const base = {
    uid: UID,
    input: input,
    productsById: new Map([['p1', makeProduct()]]),
    variantsById: new Map([['v1', makeVariant()]]),
    addressData: makeAddress(),
    shippingConfig: null,
    customer: { fullName: 'Nguyễn Văn A', phone: '0900000000', email: 'a@example.com', note: '' },
    orderCode: 'DH000001',
    now: new Date('2026-01-15T10:00:00Z'),
  };

  return Object.assign(base, overrides || {});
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
// Case 1: Dat hang thanh cong
// ---------------------------------------------------------------------------

describe('createOrder - dat hang thanh cong', () => {
  it('tinh dung subtotal, phi ship va tong tien', () => {
    const result = core.buildOrder(buildArgs());

    // 25.990.000 x 2 = 51.980.000
    assert.strictEqual(result.orderDoc.pricing.subtotal, 51980000);
    // Tren nguong 500.000 nen mien phi ship
    assert.strictEqual(result.orderDoc.pricing.shippingFee, 0);
    assert.strictEqual(result.orderDoc.pricing.discount, 0);
    assert.strictEqual(result.orderDoc.pricing.total, 51980000);
    assert.strictEqual(result.totalVnd, 51980000);
  });

  it('dat trang thai ban dau va statusHistory dung', () => {
    const result = core.buildOrder(buildArgs());

    assert.strictEqual(result.orderDoc.orderStatus, 'PENDING');
    assert.strictEqual(result.orderDoc.paymentInfo.status, 'PENDING');
    assert.strictEqual(result.orderDoc.paymentInfo.method, 'COD');
    assert.strictEqual(result.orderDoc.statusHistory.length, 1);
    assert.strictEqual(result.orderDoc.statusHistory[0].status, 'PENDING');
  });

  it('sinh danh sach tru ton kho dung so luong', () => {
    const result = core.buildOrder(buildArgs());

    assert.strictEqual(result.stockUpdates.length, 1);
    assert.deepStrictEqual(result.stockUpdates[0], {
      variantId: 'v1',
      before: 10,
      after: 8,
    });
  });

  it('sao chep thong tin variant vao dong hang', () => {
    const item = core.buildOrder(buildArgs()).orderDoc.items[0];

    assert.strictEqual(item.variantId, 'v1');
    assert.strictEqual(item.variantShortName, '256GB');
    assert.strictEqual(item.variantStorage, '256GB');
    assert.strictEqual(item.price, 25990000);
    assert.strictEqual(item.totalPrice, 51980000);
  });

  it('tinh phi ship khi don duoi nguong mien phi', () => {
    const args = buildArgs({
      productsById: new Map([['p1', makeProduct({ priceVnd: 100000 })]]),
      input: core.validateInput({
        items: [{ productId: 'p1', variantId: 'v1', quantity: 1 }],
        addressId: 'addr1',
        paymentMethod: 'COD',
      }),
    });

    const result = core.buildOrder(args);

    assert.strictEqual(result.orderDoc.pricing.subtotal, 100000);
    assert.strictEqual(result.orderDoc.pricing.shippingFee, 30000);
    assert.strictEqual(result.orderDoc.pricing.total, 130000);
  });
});

// ---------------------------------------------------------------------------
// Case 2: Het hang
// ---------------------------------------------------------------------------

describe('createOrder - het hang', () => {
  it('nem failed-precondition khi ton kho khong du', () => {
    const args = buildArgs({
      variantsById: new Map([['v1', makeVariant({ inventory: { isAvailable: true, stockQuantity: 1 } })]]),
    });

    assert.strictEqual(codeOf(() => core.buildOrder(args)), 'failed-precondition');
  });

  it('thong bao loi co kem ten san pham va so luong con lai', () => {
    const args = buildArgs({
      variantsById: new Map([['v1', makeVariant({ inventory: { isAvailable: true, stockQuantity: 1 } })]]),
    });

    try {
      core.buildOrder(args);
      assert.fail('Le ra phai nem loi');
    } catch (e) {
      assert.ok(e.message.includes('iPhone 15 Pro'), 'thieu ten san pham: ' + e.message);
      assert.ok(e.message.includes('1'), 'thieu so luong con lai: ' + e.message);
    }
  });

  it('nem failed-precondition khi ton kho bang 0', () => {
    const args = buildArgs({
      variantsById: new Map([['v1', makeVariant({ inventory: { isAvailable: true, stockQuantity: 0 } })]]),
    });

    assert.strictEqual(codeOf(() => core.buildOrder(args)), 'failed-precondition');
  });

  it('nem failed-precondition khi variant dang ngung ban', () => {
    const args = buildArgs({
      variantsById: new Map([
        ['v1', makeVariant({ inventory: { isAvailable: false, stockQuantity: 99 } })],
      ]),
    });

    assert.strictEqual(codeOf(() => core.buildOrder(args)), 'failed-precondition');
  });
});

// ---------------------------------------------------------------------------
// Case 3: Input khong hop le / khong dang nhap
// ---------------------------------------------------------------------------

describe('createOrder - input khong hop le', () => {
  it('nem invalid-argument khi gio hang rong', () => {
    assert.strictEqual(
      codeOf(() => core.validateInput({ items: [], addressId: 'a', paymentMethod: 'COD' })),
      'invalid-argument'
    );
  });

  it('nem invalid-argument khi thieu dia chi', () => {
    assert.strictEqual(
      codeOf(() =>
        core.validateInput({
          items: [{ productId: 'p1', variantId: 'v1', quantity: 1 }],
          paymentMethod: 'COD',
        })
      ),
      'invalid-argument'
    );
  });

  it('nem invalid-argument khi phuong thuc thanh toan la khong hop le', () => {
    assert.strictEqual(
      codeOf(() =>
        core.validateInput({
          items: [{ productId: 'p1', variantId: 'v1', quantity: 1 }],
          addressId: 'a',
          paymentMethod: 'BITCOIN',
        })
      ),
      'invalid-argument'
    );
  });

  it('nem invalid-argument khi so luong am hoac bang 0', () => {
    for (const q of [0, -1, 1.5, '2']) {
      assert.strictEqual(
        codeOf(() =>
          core.validateInput({
            items: [{ productId: 'p1', variantId: 'v1', quantity: q }],
            addressId: 'a',
            paymentMethod: 'COD',
          })
        ),
        'invalid-argument',
        'quantity=' + q + ' le ra phai bi tu choi'
      );
    }
  });

  it('nem invalid-argument khi gui trung cung san pham va variant', () => {
    assert.strictEqual(
      codeOf(() =>
        core.validateInput({
          items: [
            { productId: 'p1', variantId: 'v1', quantity: 1 },
            { productId: 'p1', variantId: 'v1', quantity: 5 },
          ],
          addressId: 'a',
          paymentMethod: 'COD',
        })
      ),
      'invalid-argument'
    );
  });

  it('bo qua gia client gui len, chi giu productId/variantId/quantity', () => {
    const input = core.validateInput({
      items: [{ productId: 'p1', variantId: 'v1', quantity: 1, price: 1, totalPrice: 1 }],
      addressId: 'a',
      paymentMethod: 'COD',
      total: 1,
    });

    assert.deepStrictEqual(Object.keys(input.items[0]).sort(), [
      'productId',
      'quantity',
      'variantId',
    ]);
  });
});

// ---------------------------------------------------------------------------
// Case 4: Dia chi khong thuoc ve nguoi dat
// ---------------------------------------------------------------------------

describe('createOrder - kiem tra dia chi', () => {
  it('nem permission-denied khi dia chi cua nguoi khac', () => {
    const args = buildArgs({ addressData: makeAddress({ userId: 'ke-khac' }) });

    assert.strictEqual(codeOf(() => core.buildOrder(args)), 'permission-denied');
  });

  it('nem failed-precondition khi dia chi khong ton tai', () => {
    const args = buildArgs({ addressData: null });

    assert.strictEqual(codeOf(() => core.buildOrder(args)), 'failed-precondition');
  });
});

// ---------------------------------------------------------------------------
// Gia lay tu server
// ---------------------------------------------------------------------------

describe('resolvePriceVnd - server tu tra gia', () => {
  it('uu tien priceVnd cua variant khi co', () => {
    const price = core.resolvePriceVnd(
      makeVariant({ priceVnd: 30000000 }),
      makeProduct({ priceVnd: 25990000 }),
      'X'
    );
    assert.strictEqual(price, 30000000);
  });

  it('dung priceVnd cua san pham khi variant khong co gia rieng', () => {
    const price = core.resolvePriceVnd(makeVariant(), makeProduct({ priceVnd: 25990000 }), 'X');
    assert.strictEqual(price, 25990000);
  });

  it('parse chuoi price khi document chua chay migrate', () => {
    const product = makeProduct();
    delete product.priceVnd;
    const price = core.resolvePriceVnd(null, product, 'X');
    assert.strictEqual(price, 25990000);
  });

  it('nem failed-precondition khi khong co gia hop le', () => {
    assert.strictEqual(
      codeOf(() => core.resolvePriceVnd(null, { name: 'X' }, 'X')),
      'failed-precondition'
    );
  });
});

describe('parseVnd - khop voi CurrencyUtils ben Android', () => {
  it('parse dung cac dinh dang gia dang dung', () => {
    assert.strictEqual(core.parseVnd('1.290.000₫'), 1290000);
    assert.strictEqual(core.parseVnd('1,290,000'), 1290000);
    assert.strictEqual(core.parseVnd('1290000'), 1290000);
    assert.strictEqual(core.parseVnd('$999'), 999);
    assert.strictEqual(core.parseVnd('25.990.000 đ'), 25990000);
  });

  it('tra null khi khong parse duoc', () => {
    assert.strictEqual(core.parseVnd(''), null);
    assert.strictEqual(core.parseVnd('abc'), null);
    assert.strictEqual(core.parseVnd(null), null);
    assert.strictEqual(core.parseVnd(undefined), null);
  });
});

// ---------------------------------------------------------------------------
// cancelOrder
// ---------------------------------------------------------------------------

describe('cancelOrder - dieu kien huy don', () => {
  it('cho huy khi don dang PENDING hoac CONFIRMED', () => {
    for (const status of ['PENDING', 'CONFIRMED']) {
      assert.doesNotThrow(() =>
        core.assertCancellable({ userId: UID, orderStatus: status }, UID, false)
      );
    }
  });

  it('chan huy khi don da giao hoac dang giao', () => {
    for (const status of ['SHIPPING', 'DELIVERED', 'CANCELLED']) {
      assert.strictEqual(
        codeOf(() => core.assertCancellable({ userId: UID, orderStatus: status }, UID, false)),
        'failed-precondition',
        'status=' + status
      );
    }
  });

  it('chan huy don cua nguoi khac', () => {
    assert.strictEqual(
      codeOf(() => core.assertCancellable({ userId: 'ke-khac', orderStatus: 'PENDING' }, UID, false)),
      'permission-denied'
    );
  });

  it('cho admin huy don cua nguoi khac', () => {
    assert.doesNotThrow(() =>
      core.assertCancellable({ userId: 'ke-khac', orderStatus: 'PENDING' }, UID, true)
    );
  });

  it('nem not-found khi don khong ton tai', () => {
    assert.strictEqual(codeOf(() => core.assertCancellable(null, UID, false)), 'not-found');
  });
});

describe('formatOrderCode', () => {
  it('sinh ma don co dem 0 o dau', () => {
    assert.strictEqual(core.formatOrderCode(1), 'DH000001');
    assert.strictEqual(core.formatOrderCode(123456), 'DH123456');
  });
});
