#!/usr/bin/env node
/**
 * create-admin.js
 *
 * Tao tai khoan admin, hoac nang mot tai khoan da co len quyen admin.
 *
 * VI SAO CAN SCRIPT NAY
 *   App khong co man dang ky admin — moi tai khoan dang ky trong app deu ra
 *   role "user" (xem data/auth/AuthRepository.java). Nang quyen phai lam tu ben
 *   ngoai. Lam tay tren Firebase Console cung duoc nhung phai qua hai noi
 *   (Authentication de tao tai khoan, Firestore de sua role), va rat de sai o
 *   buoc noi uid giua hai noi do.
 *
 * SCRIPT NAY LAM GI
 *   1. Tao tai khoan trong Authentication (bo qua neu email da ton tai).
 *   2. Ghi document users/{uid} voi role = "admin", dung hinh dang ma app doc.
 *   Chay lai nhieu lan duoc: email da co thi chi nang quyen, khong tao trung.
 *
 * CACH CHAY
 *   node scripts/create-admin.js --email nguyen@gmail.com
 *   node scripts/create-admin.js --email nguyen@gmail.com --apply
 *   node scripts/create-admin.js --email nguyen@gmail.com --password 123456 --apply
 *
 * THAM SO
 *   --email     BAT BUOC. Email dang nhap.
 *   --password  Mat khau. Mac dinh "admin123456". Firebase bat toi thieu 6 ky tu.
 *               Bo qua neu tai khoan da ton tai — script khong doi mat khau cu.
 *   --name      Ho ten hien thi. Mac dinh suy ra tu email.
 *   --phone     So dien thoai. Mac dinh de trong.
 *   --apply     Thuc su ghi. Khong co co nay thi chi in ra du dinh lam gi.
 *
 * HA QUYEN VE USER THUONG
 *   Doi role trong Firestore Console tu "admin" ve "user", hoac chay
 *   node scripts/create-admin.js --email <mail> --role user --apply
 *
 * XAC THUC (chon 1 trong 2)
 *   1. set GOOGLE_APPLICATION_CREDENTIALS=D:\path\serviceAccountKey.json
 *   2. Dat file serviceAccountKey.json ngay trong thu muc scripts/
 */

'use strict';

const fs = require('fs');
const path = require('path');
const admin = require('firebase-admin');

// ---------------------------------------------------------------------------
// Tham so
// ---------------------------------------------------------------------------

const APPLY = process.argv.includes('--apply');

/** Firebase Authentication tu choi mat khau ngan hon nguong nay. */
const MIN_PASSWORD_LENGTH = 6;

const DEFAULT_PASSWORD = 'admin123456';

function readArg(name, fallback) {
  const index = process.argv.indexOf(name);
  if (index === -1 || index === process.argv.length - 1) return fallback;
  return process.argv[index + 1];
}

function parseArgs() {
  const email = readArg('--email', null);

  if (!email || !email.includes('@')) {
    console.error('Thieu hoac sai --email.');
    console.error('Vi du: node scripts/create-admin.js --email nguyen@gmail.com --apply');
    process.exit(1);
  }

  const password = readArg('--password', DEFAULT_PASSWORD);
  if (password.length < MIN_PASSWORD_LENGTH) {
    console.error('Mat khau phai tu ' + MIN_PASSWORD_LENGTH + ' ky tu tro len.');
    process.exit(1);
  }

  const role = readArg('--role', 'admin');
  if (role !== 'admin' && role !== 'user') {
    console.error('--role chi nhan "admin" hoac "user".');
    process.exit(1);
  }

  return {
    email: email.trim().toLowerCase(),
    password: password,
    // Ten mac dinh lay phan truoc dau @, du dung de hien thi trong app
    name: readArg('--name', email.split('@')[0]),
    phone: readArg('--phone', ''),
    role: role,
  };
}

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
// Chay
// ---------------------------------------------------------------------------

/** Tim tai khoan theo email, tra ve null neu chua co. */
async function findUser(email) {
  try {
    return await admin.auth().getUserByEmail(email);
  } catch (err) {
    if (err.code === 'auth/user-not-found') {
      return null;
    }
    throw err;
  }
}

async function main() {
  const args = parseArgs();

  initFirebase();
  const db = admin.firestore();

  console.log('');
  console.log('='.repeat(72));
  console.log('Email      : ' + args.email);
  console.log('Ho ten     : ' + args.name);
  console.log('Quyen      : ' + args.role);
  console.log('Che do     : ' + (APPLY ? 'GHI THAT (--apply)' : 'XEM TRUOC (khong ghi gi)'));
  console.log('='.repeat(72));

  const existing = await findUser(args.email);

  if (existing) {
    console.log('\nTai khoan DA TON TAI trong Authentication.');
    console.log('  uid: ' + existing.uid);
    console.log('  Script se GIU NGUYEN mat khau cu, chi dat role = ' + args.role);
  } else {
    console.log('\nTai khoan CHUA CO, se tao moi.');
    console.log('  Mat khau: ' + args.password);
  }

  if (!APPLY) {
    console.log('\nDay moi la xem truoc, CHUA ghi gi.');
    console.log('Ghi that: them --apply vao cuoi lenh.');
    return;
  }

  let uid;

  if (existing) {
    uid = existing.uid;
  } else {
    const created = await admin.auth().createUser({
      email: args.email,
      password: args.password,
      displayName: args.name,
      emailVerified: true,
    });
    uid = created.uid;
    console.log('\nDa tao tai khoan Authentication, uid = ' + uid);
  }

  // Hinh dang document phai khop AuthRepository.register() ben Android, neu khong
  // app doc ra thieu field va man Ho so hien trong
  const docRef = db.collection('users').doc(uid);
  const snapshot = await docRef.get();

  const data = {
    uid: uid,
    email: args.email,
    fullName: args.name,
    phone: args.phone,
    role: args.role,
  };

  // Giu nguyen moc tao neu document da co, chi them khi tao lan dau
  if (!snapshot.exists) {
    data.createdAt = admin.firestore.Timestamp.now();
  }

  await docRef.set(data, { merge: true });

  console.log('Da ghi users/' + uid + ' voi role = ' + args.role);
  console.log('');
  console.log('='.repeat(72));
  console.log('XONG. Dang nhap trong app bang:');
  console.log('  Email    : ' + args.email);
  if (!existing) {
    console.log('  Mat khau : ' + args.password);
  } else {
    console.log('  Mat khau : (mat khau cu, script khong doi)');
  }
  console.log('');
  console.log('Neu dang dang nhap san trong app thi phai DANG XUAT roi dang nhap lai —');
  console.log('quyen duoc doc mot lan luc dang nhap va nho trong SharedPreferences.');
  console.log('='.repeat(72));
}

main()
  .then(() => process.exit(0))
  .catch((err) => {
    console.error('\nLoi:', err.message || err);
    process.exit(1);
  });
