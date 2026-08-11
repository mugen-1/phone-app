/**
 * Logic thuan cua viec tao/huy don hang.
 *
 * Tach rieng khoi Firestore de unit test duoc ma khong can emulator: moi ham o
 * day nhan du lieu da doc san va tra ve ket qua, khong tu doc/ghi gi.
 */

'use strict';

const { HttpsError } = require('firebase-functions/v2/https');

/** Phi ship mac dinh khi chua cau hinh document config/shipping. */
const DEFAULT_SHIPPING = {
  feeVnd: 30000,
  freeThresholdVnd: 500000,
};

/** Phuong thuc thanh toan hop le, khop enum models/PaymentMethod.java. */
const PAYMENT_METHODS = ['COD', 'BANK_TRANSFER', 'EWALLET'];

/** Trang thai don cho phep huy, khop enum models/OrderStatus.java. */
const CANCELLABLE_STATUSES = ['PENDING', 'CONFIRMED'];

/** So luong toi da moi dong hang, chan don rac. */
const MAX_QUANTITY_PER_ITEM = 20;

/** So dong hang toi da moi don. */
const MAX_ITEMS_PER_ORDER = 50;

/**
 * Kiem tra input client gui len.
 *
 * Luu y: input KHONG chua gia. Server tu tra gia o buoc sau.
 *
 * @param {object} data payload tu client
 * @return {{items: Array, addressId: string, paymentMethod: string, voucherCode: ?string}}
 */
function validateInput(data) {
  if (!data || typeof data !== 'object') {
    throw new HttpsError('invalid-argument', 'Thiếu dữ liệu đơn hàng.');
  }

  const items = data.items;
  if (!Array.isArray(items) || items.length === 0) {
    throw new HttpsError('invalid-argument', 'Đơn hàng không có sản phẩm nào.');
  }
  if (items.length > MAX_ITEMS_PER_ORDER) {
    throw new HttpsError('invalid-argument', 'Đơn hàng có quá nhiều dòng sản phẩm.');
  }

  const seen = new Set();
  const normalized = items.map((raw, idx) => {
    if (!raw || typeof raw !== 'object') {
      throw new HttpsError('invalid-argument', 'Dòng sản phẩm thứ ' + (idx + 1) + ' không hợp lệ.');
    }

    const productId = raw.productId;
    if (typeof productId !== 'string' || productId.trim() === '') {
      throw new HttpsError('invalid-argument', 'Thiếu mã sản phẩm ở dòng thứ ' + (idx + 1) + '.');
    }

    // variantId co the null voi san pham khong co bien the
    const variantId =
      typeof raw.variantId === 'string' && raw.variantId.trim() !== '' ? raw.variantId : null;

    const quantity = raw.quantity;
    if (!Number.isInteger(quantity) || quantity < 1 || quantity > MAX_QUANTITY_PER_ITEM) {
      throw new HttpsError(
        'invalid-argument',
        'Số lượng ở dòng thứ ' + (idx + 1) + ' không hợp lệ.'
      );
    }

    // Chan gui trung cung mot productId+variantId de khong tinh sai ton kho
    const key = productId + '|' + (variantId || '');
    if (seen.has(key)) {
      throw new HttpsError('invalid-argument', 'Có sản phẩm bị gửi trùng trong đơn hàng.');
    }
    seen.add(key);

    return { productId: productId, variantId: variantId, quantity: quantity };
  });

  const addressId = data.addressId;
  if (typeof addressId !== 'string' || addressId.trim() === '') {
    throw new HttpsError('invalid-argument', 'Chưa chọn địa chỉ giao hàng.');
  }

  const paymentMethod = data.paymentMethod;
  if (!PAYMENT_METHODS.includes(paymentMethod)) {
    throw new HttpsError('invalid-argument', 'Phương thức thanh toán không hợp lệ.');
  }

  const voucherCode =
    typeof data.voucherCode === 'string' && data.voucherCode.trim() !== ''
      ? data.voucherCode.trim().toUpperCase()
      : null;

  return {
    items: normalized,
    addressId: addressId,
    paymentMethod: paymentMethod,
    voucherCode: voucherCode,
  };
}

/**
 * Doc gia san pham tu du lieu SERVER.
 *
 * Thu tu uu tien:
 *   1. product_variants/{variantId}.priceVnd  - khi bien the co gia rieng
 *   2. PhoneDB/{productId}.priceVnd           - gia chung cua san pham
 *   3. parse chuoi PhoneDB/{productId}.price  - document chua chay migrate
 *
 * @param {?object} variantData du lieu variant, null neu khong co bien the
 * @param {object} productData du lieu san pham
 * @param {string} productName ten san pham, dung cho thong bao loi
 * @return {number} gia mot don vi, don vi dong
 */
function resolvePriceVnd(variantData, productData, productName) {
  if (variantData && Number.isFinite(variantData.priceVnd)) {
    return Math.round(variantData.priceVnd);
  }

  if (productData && Number.isFinite(productData.priceVnd)) {
    return Math.round(productData.priceVnd);
  }

  const parsed = parseVnd(productData ? productData.price : null);
  if (parsed === null) {
    throw new HttpsError(
      'failed-precondition',
      'Sản phẩm "' + productName + '" chưa có giá hợp lệ. Vui lòng liên hệ cửa hàng.'
    );
  }
  return parsed;
}

/**
 * Chuyen chuoi gia ve so nguyen VND. Khop voi CurrencyUtils.parseVnd ben Android.
 *
 * @param {*} raw gia tri goc
 * @return {?number} so tien, hoac null neu khong parse duoc
 */
function parseVnd(raw) {
  if (raw === null || raw === undefined) return null;
  if (typeof raw === 'number') return Number.isFinite(raw) ? Math.round(raw) : null;
  if (typeof raw !== 'string') return null;

  const digits = raw.replace(/[^0-9]/g, '');
  if (digits === '') return null;

  const value = Number(digits);
  return Number.isSafeInteger(value) ? value : null;
}

/**
 * Tinh phi ship theo cau hinh.
 *
 * @param {number} subtotalVnd tong tien hang
 * @param {?object} config du lieu document config/shipping
 * @return {number} phi ship, don vi dong
 */
function calcShippingFeeVnd(subtotalVnd, config) {
  const fee = config && Number.isFinite(config.feeVnd) ? config.feeVnd : DEFAULT_SHIPPING.feeVnd;
  const threshold =
    config && Number.isFinite(config.freeThresholdVnd)
      ? config.freeThresholdVnd
      : DEFAULT_SHIPPING.freeThresholdVnd;

  return subtotalVnd >= threshold ? 0 : Math.round(fee);
}

/**
 * Doc ton kho cua mot variant. Du lieu variant long nhau trong nhom `inventory`.
 *
 * @param {object} variantData du lieu variant
 * @return {number} so luong ton
 */
function readVariantStock(variantData) {
  const inv = variantData && variantData.inventory;
  const stock = inv ? inv.stockQuantity : undefined;
  return Number.isFinite(stock) ? stock : 0;
}

/**
 * Kiem tra variant con ban duoc khong.
 *
 * @param {object} variantData du lieu variant
 * @return {boolean} true neu dang mo ban
 */
function isVariantAvailable(variantData) {
  const inv = variantData && variantData.inventory;
  // Thieu co isAvailable thi coi nhu dang ban, tranh chan nham du lieu cu
  return !inv || inv.isAvailable !== false;
}

/**
 * Dung noi dung don hang tu du lieu da doc trong transaction.
 *
 * Nem HttpsError khi het hang, san pham khong ton tai, hoac dia chi khong thuoc
 * ve nguoi dat.
 *
 * @param {object} args tham so
 * @param {string} args.uid uid nguoi dat
 * @param {object} args.input ket qua validateInput
 * @param {Map<string, ?object>} args.variantsById du lieu variant theo id, null neu khong ton tai
 * @param {Map<string, ?object>} args.productsById du lieu san pham theo id, null neu khong ton tai
 * @param {?object} args.addressData du lieu dia chi
 * @param {?object} args.shippingConfig du lieu config/shipping
 * @param {object} args.customer thong tin lien he lay tu form
 * @param {string} args.orderCode ma don da sinh
 * @param {Date} args.now moc thoi gian
 * @param {?function} args.evaluateDiscount ham tinh giam gia, nhan (lines, subtotalVnd)
 * @return {{orderDoc: object, stockUpdates: Array, totalVnd: number, lines: Array}}
 */
function buildOrder(args) {
  const {
    uid,
    input,
    variantsById,
    productsById,
    addressData,
    shippingConfig,
    customer,
    orderCode,
    now,
    evaluateDiscount,
  } = args;

  if (!addressData) {
    throw new HttpsError('failed-precondition', 'Không tìm thấy địa chỉ giao hàng.');
  }
  if (addressData.userId !== uid) {
    throw new HttpsError('permission-denied', 'Địa chỉ giao hàng không thuộc về bạn.');
  }

  const orderItems = [];
  const stockUpdates = [];
  const lines = [];
  let subtotalVnd = 0;

  for (const line of input.items) {
    const productData = productsById.get(line.productId);
    if (!productData) {
      throw new HttpsError(
        'failed-precondition',
        'Sản phẩm trong giỏ không còn tồn tại. Vui lòng kiểm tra lại giỏ hàng.'
      );
    }

    const productName = productData.name || line.productId;

    let variantData = null;
    if (line.variantId) {
      variantData = variantsById.get(line.variantId);
      if (!variantData) {
        throw new HttpsError(
          'failed-precondition',
          'Phiên bản của sản phẩm "' + productName + '" không còn tồn tại.'
        );
      }
      if (variantData.productId !== line.productId) {
        throw new HttpsError(
          'invalid-argument',
          'Phiên bản không khớp với sản phẩm "' + productName + '".'
        );
      }
      if (!isVariantAvailable(variantData)) {
        throw new HttpsError(
          'failed-precondition',
          'Sản phẩm "' + productName + '" hiện đang ngừng bán.'
        );
      }

      const stock = readVariantStock(variantData);
      if (stock < line.quantity) {
        throw new HttpsError(
          'failed-precondition',
          'Sản phẩm "' + productName + '" chỉ còn ' + stock + ' sản phẩm.'
        );
      }

      stockUpdates.push({
        variantId: line.variantId,
        before: stock,
        after: stock - line.quantity,
      });
    }

    const unitPriceVnd = resolvePriceVnd(variantData, productData, productName);
    const lineTotalVnd = unitPriceVnd * line.quantity;
    subtotalVnd += lineTotalVnd;

    const attrs = (variantData && variantData.attributes) || {};
    const display = (variantData && variantData.display) || {};

    // Nganh hang cua dong hang, dung de doi chieu applicableCategories cua voucher
    lines.push({
      categoryName: productData.category || null,
      lineTotalVnd: lineTotalVnd,
    });

    orderItems.push({
      productId: line.productId,
      productName: productName,
      price: unitPriceVnd,
      quantity: line.quantity,
      imageUrl: productData.imageUrl || null,
      totalPrice: lineTotalVnd,
      variantId: line.variantId,
      variantName: display.name || null,
      variantShortName: display.shortName || null,
      variantColor: attrs.color || null,
      variantColorHex: attrs.colorHex || null,
      variantRam: attrs.ram || null,
      variantStorage: attrs.storage || null,
    });
  }

  const shippingFeeVnd = calcShippingFeeVnd(subtotalVnd, shippingConfig);

  // Voucher duoc validate LAI ngay trong transaction (phase 2.3). Khong tin ket
  // qua validateVoucher goi truoc do vi du lieu co the da doi.
  const discountResult = typeof evaluateDiscount === 'function'
    ? evaluateDiscount(lines, subtotalVnd)
    : null;
  const discountVnd = discountResult && Number.isFinite(discountResult.discountVnd)
    ? discountResult.discountVnd
    : 0;

  // Tong khong bao gio am du giam gia co lon den dau
  const totalVnd = Math.max(0, subtotalVnd + shippingFeeVnd - discountVnd);

  const estimatedDelivery = new Date(now.getTime() + 3 * 24 * 60 * 60 * 1000);

  const orderDoc = {
    orderId: orderCode,
    orderCode: orderCode,
    userId: uid,
    customerInfo: {
      fullName: customer.fullName || addressData.recipientName || '',
      phone: customer.phone || addressData.phone || '',
      email: customer.email || '',
      address: addressData.fullAddress || '',
      note: customer.note || '',
    },
    addressId: input.addressId,
    items: orderItems,
    pricing: {
      subtotal: subtotalVnd,
      shippingFee: shippingFeeVnd,
      discount: discountVnd,
      total: totalVnd,
    },
    paymentInfo: {
      // models/PaymentStatus.java hien chi co PENDING/PAID/FAILED.
      // Phase 5.1 se mo rong them UNPAID va doi gia tri nay.
      method: input.paymentMethod,
      status: 'PENDING',
      paidAt: null,
      transactionId: null,
    },
    voucherCode: input.voucherCode,
    orderStatus: 'PENDING',
    statusHistory: [
      {
        status: 'PENDING',
        timestamp: now,
        note: 'Đơn hàng được tạo',
      },
    ],
    hasReview: false,
    reviewId: null,
    createdAt: now,
    updatedAt: now,
    estimatedDelivery: estimatedDelivery,
  };

  return {
    orderDoc: orderDoc,
    stockUpdates: stockUpdates,
    totalVnd: totalVnd,
    lines: lines,
    subtotalVnd: subtotalVnd,
    discountVnd: discountVnd,
  };
}

/**
 * Kiem tra don co duoc phep huy khong.
 *
 * @param {?object} orderData du lieu don
 * @param {string} uid uid nguoi goi
 * @param {boolean} isAdmin nguoi goi co phai admin khong
 */
function assertCancellable(orderData, uid, isAdmin) {
  if (!orderData) {
    throw new HttpsError('not-found', 'Không tìm thấy đơn hàng.');
  }
  if (!isAdmin && orderData.userId !== uid) {
    throw new HttpsError('permission-denied', 'Đơn hàng này không thuộc về bạn.');
  }
  if (!CANCELLABLE_STATUSES.includes(orderData.orderStatus)) {
    throw new HttpsError(
      'failed-precondition',
      'Đơn hàng đang ở trạng thái không thể huỷ.'
    );
  }
}

/**
 * Sinh ma don tu gia tri bo dem.
 *
 * @param {number} seq gia tri bo dem sau khi tang
 * @return {string} ma don dang DH000123
 */
function formatOrderCode(seq) {
  return 'DH' + String(seq).padStart(6, '0');
}

module.exports = {
  DEFAULT_SHIPPING,
  PAYMENT_METHODS,
  CANCELLABLE_STATUSES,
  MAX_QUANTITY_PER_ITEM,
  MAX_ITEMS_PER_ORDER,
  validateInput,
  parseVnd,
  resolvePriceVnd,
  calcShippingFeeVnd,
  readVariantStock,
  isVariantAvailable,
  buildOrder,
  assertCancellable,
  formatOrderCode,
};
