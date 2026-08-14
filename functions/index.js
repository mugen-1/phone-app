/**
 * Cloud Functions cho AppPhoneShop.
 *
 * Tang backend tin cay: nhung viec khong duoc phep tin client (tru ton kho,
 * validate voucher, ky chu ky thanh toan, gui FCM) se dat o day.
 *
 * Dung firebase-functions v2 (onCall / onRequest tu goi 'firebase-functions/v2/...').
 */

'use strict';

const { initializeApp } = require('firebase-admin/app');
const { onCall } = require('firebase-functions/v2/https');
const { setGlobalOptions } = require('firebase-functions/v2');
const logger = require('firebase-functions/logger');

// Khoi tao Admin SDK mot lan cho toan bo functions
initializeApp();

// Dat region gan Viet Nam de giam do tre, va gioi han so instance de khoi
// bat ngo ve chi phi khi bi goi dot bien
setGlobalOptions({
  region: 'asia-southeast1',
  maxInstances: 10,
});

/**
 * healthCheck - kiem tra duong day client -> server da thong chua.
 *
 * Khong yeu cau dang nhap: muc dich chi de xac nhan ha tang Functions hoat dong
 * truoc khi viet cac function that o phase 2.2 tro di.
 *
 * Tra ve: { ok: true, ts: <epoch millis> }
 */
exports.healthCheck = onCall((request) => {
  const uid = request.auth ? request.auth.uid : null;
  logger.info('healthCheck duoc goi', { uid: uid });

  return {
    ok: true,
    ts: Date.now(),
  };
});

// ---------------------------------------------------------------------------
// Don hang - phase 2.2
// ---------------------------------------------------------------------------

const orders = require('./orders');

exports.createOrder = orders.createOrder;
exports.cancelOrder = orders.cancelOrder;

// ---------------------------------------------------------------------------
// Voucher - phase 2.3
// ---------------------------------------------------------------------------

const vouchers = require('./vouchers');

exports.validateVoucher = vouchers.validateVoucher;

// ---------------------------------------------------------------------------
// Ton kho - phase 3.2
// ---------------------------------------------------------------------------

const stock = require('./stock');

exports.adjustStock = stock.adjustStock;

// ---------------------------------------------------------------------------
// Thong ke doanh thu - phase 3.3
// ---------------------------------------------------------------------------

const stats = require('./stats');

exports.aggregateDailyStats = stats.aggregateDailyStats;
exports.getDashboardStats = stats.getDashboardStats;
