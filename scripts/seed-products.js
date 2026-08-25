#!/usr/bin/env node
/**
 * seed-products.js
 *
 * Dung du lieu san pham mau cho mot project Firestore trong: san pham trong
 * PhoneDB, bien the trong product_variants, cau hinh phi ship trong
 * config/shipping va tu khoa pho bien trong config/trending_keywords.
 *
 * KHI NAO CAN
 *   Sau khi chuyen app sang mot Firebase project moi, hoac khi muon co du lieu
 *   de demo ma khong phai go tay tung san pham qua man Admin.
 *
 * CACH CHAY
 *   node scripts/seed-products.js              # xem truoc, KHONG ghi gi
 *   node scripts/seed-products.js --apply      # thuc su ghi
 *   node scripts/seed-products.js --apply --force   # ghi de ca san pham da ton tai
 *
 * THAM SO
 *   --apply   thuc su ghi. Khong co co nay thi chi in ra du dinh lam gi.
 *   --force   ghi de san pham trung id. Mac dinh la BO QUA de khong de len
 *             san pham that ma admin da tu them.
 *
 * XAC THUC (chon 1 trong 2)
 *   1. set GOOGLE_APPLICATION_CREDENTIALS=D:\path\serviceAccountKey.json
 *   2. Dat file serviceAccountKey.json ngay trong thu muc scripts/
 *      (file nay DA nam trong .gitignore, tuyet doi khong commit)
 *
 * CAI DAT
 *   npm install        (chay o thu muc goc)
 *
 * ANH SAN PHAM
 *   Dung anh placeholder sinh tu placehold.co chu khong phai anh that: script
 *   nay khong the tai anh len dau (Cloud Storage can Blaze plan), va nhung anh
 *   that lay tren mang thi hay chet link. Doi sang anh that bang cach vao tab
 *   Admin -> sua san pham -> dan URL anh.
 */

'use strict';

const fs = require('fs');
const path = require('path');
const admin = require('firebase-admin');

// ---------------------------------------------------------------------------
// Cau hinh
// ---------------------------------------------------------------------------

const APPLY = process.argv.includes('--apply');
const FORCE = process.argv.includes('--force');

/** Phi ship mac dinh, khop voi OrderCore.DEFAULT_* ben Android. */
const SHIPPING_CONFIG = {
  feeVnd: 30000,
  freeThresholdVnd: 500000,
};

/**
 * Tu khoa pho bien cho man tim kiem (phase 6.3).
 *
 * Mot document duy nhat, app doc dung mot lan roi nho lai — re hon nhieu so voi
 * viec dem luot tim cua tung nguoi dung, ma dem thi phai GHI Firestore moi lan
 * go tim kiem.
 */
const TRENDING_KEYWORDS = {
  keywords: [
    'iPhone 15',
    'Galaxy S24',
    'Xiaomi',
    'Pin trau',
    'Duoi 10 trieu',
    'Chup anh dep',
  ],
};

/** Mau nen anh placeholder theo thuong hieu, cho danh sach trong nhin do don dieu. */
const BRAND_COLORS = {
  Samsung: '1428A0',
  Apple: '333333',
  Xiaomi: 'FF6900',
  OPPO: '046A38',
};

function imageUrl(brand, label) {
  const bg = BRAND_COLORS[brand] || '2E7D32';
  // encodeURIComponent doi khoang trang thanh %20. KHONG thay khoang trang bang
  // dau '+' truoc do: '+' se bi ma hoa thanh %2B va anh hien ra dau cong that.
  return 'https://placehold.co/600x600/' + bg + '/FFFFFF/png?text='
    + encodeURIComponent(label);
}

/** Dinh dang so tien kieu Viet Nam, dung cho field `price` dang chuoi. */
function formatVnd(vnd) {
  return vnd.toString().replace(/\B(?=(\d{3})+(?!\d))/g, '.') + '\u20ab';
}

// ---------------------------------------------------------------------------
// Du lieu mau
// ---------------------------------------------------------------------------

/**
 * Tam san pham, trai deu bon thuong hieu va bon muc gia.
 *
 * Ba co isFeatured / isBestDeal / hasVariants duoc rai xen ke de ba muc tren
 * man Trang chu deu co hang, chu khong don ve mot cho.
 */
const PRODUCTS = [
  {
    id: 'samsung-galaxy-s24-ultra',
    name: 'Samsung Galaxy S24 Ultra',
    brand: 'Samsung',
    category: 'Flagship',
    priceVnd: 31990000,
    description: 'Ban cao cap nhat cua dong Galaxy S24. Khung titan, but S Pen tich hop, camera 200MP va man hinh Dynamic AMOLED 2X sang nhat tu truoc toi nay.',
    specScreen: '6.8 inch Dynamic AMOLED 2X, 120Hz',
    specProcessor: 'Snapdragon 8 Gen 3',
    specRam: '12GB',
    specStorage: '256GB',
    isFeatured: true,
    isBestDeal: false,
    stockQuantity: 25,
    variants: [
      { color: 'Titan Xam', colorHex: '#6E6E6E', ram: '12GB', storage: '256GB', stock: 10 },
      { color: 'Titan Xam', colorHex: '#6E6E6E', ram: '12GB', storage: '512GB', stock: 6, priceVnd: 35990000 },
      { color: 'Titan Tim', colorHex: '#8E7CC3', ram: '12GB', storage: '256GB', stock: 9 },
    ],
  },
  {
    id: 'samsung-galaxy-s24',
    name: 'Samsung Galaxy S24',
    brand: 'Samsung',
    category: 'Flagship',
    priceVnd: 19990000,
    description: 'Kich thuoc gon trong long ban tay nhung van du suc manh flagship. Galaxy AI dich cuoc goi truc tiep va chinh anh bang mot cham.',
    specScreen: '6.2 inch Dynamic AMOLED 2X, 120Hz',
    specProcessor: 'Exynos 2400',
    specRam: '8GB',
    specStorage: '256GB',
    isFeatured: true,
    isBestDeal: true,
    stockQuantity: 40,
    variants: [
      { color: 'Vang Kem', colorHex: '#F5E6CA', ram: '8GB', storage: '128GB', stock: 15, priceVnd: 18990000 },
      { color: 'Vang Kem', colorHex: '#F5E6CA', ram: '8GB', storage: '256GB', stock: 12 },
      { color: 'Den', colorHex: '#1C1C1C', ram: '8GB', storage: '256GB', stock: 13 },
    ],
  },
  {
    id: 'apple-iphone-15-pro-max',
    name: 'iPhone 15 Pro Max',
    brand: 'Apple',
    category: 'Flagship',
    priceVnd: 34990000,
    description: 'Khung titan chuan hang khong vu tru, chip A17 Pro va camera tele 5x. Cong USB-C ho tro truyen du lieu toc do cao.',
    specScreen: '6.7 inch Super Retina XDR, 120Hz',
    specProcessor: 'Apple A17 Pro',
    specRam: '8GB',
    specStorage: '256GB',
    isFeatured: true,
    isBestDeal: false,
    stockQuantity: 18,
    variants: [
      { color: 'Titan Tu Nhien', colorHex: '#BFB5A6', ram: '8GB', storage: '256GB', stock: 7 },
      { color: 'Titan Tu Nhien', colorHex: '#BFB5A6', ram: '8GB', storage: '512GB', stock: 4, priceVnd: 40990000 },
      { color: 'Titan Xanh', colorHex: '#3E4A54', ram: '8GB', storage: '256GB', stock: 7 },
    ],
  },
  {
    id: 'apple-iphone-15',
    name: 'iPhone 15',
    brand: 'Apple',
    category: 'Flagship',
    priceVnd: 22990000,
    description: 'Dynamic Island cho toan bo dong may, camera chinh 48MP va cong USB-C. Vo kinh mo nhuom mau xuyen suot.',
    specScreen: '6.1 inch Super Retina XDR',
    specProcessor: 'Apple A16 Bionic',
    specRam: '6GB',
    specStorage: '128GB',
    isFeatured: false,
    isBestDeal: true,
    stockQuantity: 30,
    variants: [
      { color: 'Hong', colorHex: '#F2C7CB', ram: '6GB', storage: '128GB', stock: 16 },
      { color: 'Den', colorHex: '#1C1C1C', ram: '6GB', storage: '256GB', stock: 14, priceVnd: 25990000 },
    ],
  },
  {
    id: 'xiaomi-14',
    name: 'Xiaomi 14',
    brand: 'Xiaomi',
    category: 'Flagship',
    priceVnd: 17990000,
    description: 'Ong kinh Leica Summilux, chip Snapdragon 8 Gen 3 va sac nhanh 90W. Vien man hinh mong deu bon canh.',
    specScreen: '6.36 inch LTPO OLED, 120Hz',
    specProcessor: 'Snapdragon 8 Gen 3',
    specRam: '12GB',
    specStorage: '256GB',
    isFeatured: false,
    isBestDeal: true,
    stockQuantity: 22,
    variants: [
      { color: 'Xanh La', colorHex: '#3F6F4B', ram: '12GB', storage: '256GB', stock: 12 },
      { color: 'Den', colorHex: '#1C1C1C', ram: '12GB', storage: '512GB', stock: 10, priceVnd: 19990000 },
    ],
  },
  {
    id: 'xiaomi-redmi-note-13-pro',
    name: 'Xiaomi Redmi Note 13 Pro',
    brand: 'Xiaomi',
    category: 'Tam trung',
    priceVnd: 6990000,
    description: 'Camera 200MP trong tam gia duoi bay trieu. Pin 5100mAh va sac 67W du dung tron ngay.',
    specScreen: '6.67 inch AMOLED, 120Hz',
    specProcessor: 'Snapdragon 7s Gen 2',
    specRam: '8GB',
    specStorage: '256GB',
    isFeatured: false,
    isBestDeal: true,
    stockQuantity: 60,
    variants: [
      { color: 'Tim', colorHex: '#9B7EBD', ram: '8GB', storage: '128GB', stock: 30, priceVnd: 6490000 },
      { color: 'Tim', colorHex: '#9B7EBD', ram: '8GB', storage: '256GB', stock: 30 },
    ],
  },
  {
    id: 'oppo-reno11-f',
    name: 'OPPO Reno11 F',
    brand: 'OPPO',
    category: 'Tam trung',
    priceVnd: 8490000,
    description: 'Thiet ke mong nhe, camera chan dung 64MP va sac SUPERVOOC 67W. Chong nuoc chuan IP65.',
    specScreen: '6.7 inch AMOLED, 120Hz',
    specProcessor: 'MediaTek Dimensity 7050',
    specRam: '8GB',
    specStorage: '256GB',
    isFeatured: true,
    isBestDeal: false,
    stockQuantity: 35,
    variants: [],
  },
  {
    id: 'samsung-galaxy-a15',
    name: 'Samsung Galaxy A15',
    brand: 'Samsung',
    category: 'Pho thong',
    priceVnd: 4290000,
    description: 'May pho thong co man hinh Super AMOLED va pin 5000mAh. Lua chon an toan cho nguoi dung co ban.',
    specScreen: '6.5 inch Super AMOLED, 90Hz',
    specProcessor: 'MediaTek Helio G99',
    specRam: '6GB',
    specStorage: '128GB',
    isFeatured: false,
    isBestDeal: false,
    stockQuantity: 80,
    variants: [],
  },
];

// ---------------------------------------------------------------------------
// Xac thuc
// ---------------------------------------------------------------------------

function initFirebase() {
  const localKey = path.join(__dirname, 'serviceAccountKey.json');

  if (process.env.GOOGLE_APPLICATION_CREDENTIALS) {
    admin.initializeApp({ credential: admin.credential.applicationDefault() });
    console.log('Xac thuc: GOOGLE_APPLICATION_CREDENTIALS');
    return;
  }

  if (fs.existsSync(localKey)) {
    const key = require(localKey);
    admin.initializeApp({ credential: admin.credential.cert(key) });
    console.log('Xac thuc: scripts/serviceAccountKey.json');
    console.log('Project  : ' + key.project_id);
    return;
  }

  console.error(
    'Khong tim thay thong tin xac thuc.\n' +
    'Dat bien GOOGLE_APPLICATION_CREDENTIALS hoac de serviceAccountKey.json trong scripts/'
  );
  process.exit(1);
}

// ---------------------------------------------------------------------------
// Dung document
// ---------------------------------------------------------------------------

/**
 * Dung document cho PhoneDB.
 *
 * Ten field phai khop chinh xac voi data/ProductData.documentToProduct() ben
 * Android — sai mot chu la app doc ra null va san pham hien thieu thong tin.
 */
/**
 * Ngay dang va so da ban cua du lieu mau.
 *
 * Suy ra tu vi tri trong PRODUCTS chu khong ghi tay vao tung san pham: hai kieu
 * sap xep "Moi nhat" va "Ban chay" o man tim kiem chi can moi san pham mot con
 * so khac nhau la demo duoc, khong can so lieu that.
 *
 * soldCount CHI script nay hoac admin ghi duoc — firestore.rules chan user
 * thuong sua document san pham, tru dung hai field diem danh gia.
 */
function sampleSalesInfo(product) {
  const position = Math.max(0, PRODUCTS.indexOf(product));
  const daysAgo = position * 5;

  return {
    createdAt: new Date(Date.now() - daysAgo * 24 * 60 * 60 * 1000),
    soldCount: Math.max(1, 120 - position * 13),
  };
}

function buildProductDoc(product) {
  const label = product.name;

  return {
    name: product.name,
    // Giu ca hai: `price` dang chuoi cho man hinh cu, `priceVnd` cho moi phep tinh tien
    price: formatVnd(product.priceVnd),
    priceVnd: product.priceVnd,
    imageUrl: imageUrl(product.brand, label),
    imageUrls: [
      imageUrl(product.brand, label),
      imageUrl(product.brand, label + ' 2'),
    ],
    description: product.description,
    category: product.category,
    brand: product.brand,
    specScreen: product.specScreen,
    specProcessor: product.specProcessor,
    specRam: product.specRam,
    specStorage: product.specStorage,
    isFeatured: product.isFeatured,
    isBestDeal: product.isBestDeal,
    hasVariants: product.variants.length > 0,
    stockQuantity: product.stockQuantity,
    averageRating: 0,
    totalReviews: 0,
    ...sampleSalesInfo(product),
  };
}

/**
 * Dung document cho product_variants.
 *
 * Cau truc long ba nhom attributes / display / inventory, khop voi
 * data/variant/VariantRepository.documentToVariant().
 */
function buildVariantDoc(product, variant) {
  const shortName = variant.ram + '/' + variant.storage;

  const doc = {
    productId: product.id,
    attributes: {
      color: variant.color,
      colorHex: variant.colorHex,
      ram: variant.ram,
      storage: variant.storage,
    },
    display: {
      name: product.name + ' ' + shortName + ' ' + variant.color,
      shortName: shortName + ' - ' + variant.color,
    },
    inventory: {
      isAvailable: variant.stock > 0,
      sku: buildSku(product.id, variant),
      stockQuantity: variant.stock,
    },
  };

  // Chi ghi priceVnd khi bien the co gia rieng. Khong co thi OrderCore tu lui
  // ve gia chung cua san pham.
  if (variant.priceVnd) {
    doc.priceVnd = variant.priceVnd;
  }

  return doc;
}

function buildSku(productId, variant) {
  return [
    productId.toUpperCase(),
    variant.ram.replace(/[^0-9]/g, ''),
    variant.storage.replace(/[^0-9A-Za-z]/g, ''),
    variant.color.replace(/[^A-Za-z]/g, '').toUpperCase().slice(0, 4),
  ].join('-');
}

function variantId(product, variant) {
  return [
    product.id,
    variant.ram.replace(/[^0-9]/g, '') + 'gb',
    variant.storage.toLowerCase().replace(/[^0-9a-z]/g, ''),
    variant.color.toLowerCase().replace(/[^a-z]/g, ''),
  ].join('-');
}

// ---------------------------------------------------------------------------
// Chay
// ---------------------------------------------------------------------------

async function main() {
  initFirebase();
  const db = admin.firestore();

  const totalVariants = PRODUCTS.reduce((n, p) => n + p.variants.length, 0);

  console.log('');
  console.log('='.repeat(72));
  console.log('San pham   : ' + PRODUCTS.length);
  console.log('Bien the   : ' + totalVariants);
  console.log('Trung id   : ' + (FORCE ? 'GHI DE (--force)' : 'bo qua'));
  console.log('Che do     : ' + (APPLY ? 'GHI THAT (--apply)' : 'XEM TRUOC (khong ghi gi)'));
  console.log('='.repeat(72));

  // Doc truoc xem cai nao da ton tai, de bao cao cho dung
  const existing = new Set();
  const snapshot = await db.collection('PhoneDB').get();
  snapshot.forEach((doc) => existing.add(doc.id));

  const toWrite = [];
  let skipped = 0;

  for (const product of PRODUCTS) {
    if (existing.has(product.id) && !FORCE) {
      skipped += 1;
      console.log('  [bo qua] ' + product.name + ' — da co tren Firestore');
      continue;
    }

    toWrite.push(product);
    console.log('  [ghi]    ' + product.name.padEnd(30)
      + formatVnd(product.priceVnd).padStart(14)
      + '  ' + product.variants.length + ' bien the');
  }

  console.log('');
  console.log('Se ghi  : ' + toWrite.length + ' san pham');
  console.log('Bo qua  : ' + skipped + ' san pham');

  if (toWrite.length === 0) {
    console.log('\nKhong co gi de ghi. Dung --force neu muon ghi de.');
    return;
  }

  if (!APPLY) {
    console.log('\nDay moi la xem truoc, CHUA ghi gi.');
    console.log('Ghi that: node scripts/seed-products.js --apply');
    return;
  }

  // Mot batch cho tat ca: 8 san pham + ~15 bien the + 1 config, con xa gioi han 500
  const batch = db.batch();

  for (const product of toWrite) {
    batch.set(db.collection('PhoneDB').doc(product.id), buildProductDoc(product));

    for (const variant of product.variants) {
      batch.set(
        db.collection('product_variants').doc(variantId(product, variant)),
        buildVariantDoc(product, variant)
      );
    }
  }

  // Phi ship: app co san mac dinh nen khong bat buoc, nhung ghi ra cho tuong minh
  batch.set(db.collection('config').doc('shipping'), SHIPPING_CONFIG);

  // Tu khoa pho bien cho man tim kiem
  batch.set(db.collection('config').doc('trending_keywords'), TRENDING_KEYWORDS);

  await batch.commit();

  console.log('\nXong.');
  console.log('  PhoneDB          : ' + toWrite.length + ' document');
  console.log('  product_variants : '
    + toWrite.reduce((n, p) => n + p.variants.length, 0) + ' document');
  console.log('  config/shipping  : phi ' + formatVnd(SHIPPING_CONFIG.feeVnd)
    + ', mien phi tu ' + formatVnd(SHIPPING_CONFIG.freeThresholdVnd));
  console.log('  config/trending_keywords : '
    + TRENDING_KEYWORDS.keywords.length + ' tu khoa');
  console.log('\nMo app va keo de lam moi Trang chu de thay san pham.');
}

main()
  .then(() => process.exit(0))
  .catch((err) => {
    console.error('\nLoi:', err);
    process.exit(1);
  });
