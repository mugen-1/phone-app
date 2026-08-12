# Chạy app và deploy — hướng dẫn từ đầu

> Tài liệu này đi từ trạng thái hiện tại của repo đến lúc app chạy đầy đủ.
> Đọc mục 0 trước để biết bạn đang ở đâu, rồi chọn **một trong ba đường** ở mục 1.

---

## 0. Bạn đang ở đâu

Code đã xong từ phase 0.1 đến 3.1. Nhưng **chưa có gì được deploy lên Firebase**:

| Thành phần | Trạng thái |
|---|---|
| Code Android | ✅ build pass |
| Cloud Functions (`createOrder`, `cancelOrder`, `validateVoucher`, `healthCheck`) | ❌ chưa deploy |
| Firestore Rules | ❌ chưa deploy |
| Firestore Indexes | ❌ chưa deploy |
| Storage Rules | ❌ chưa deploy |
| Migrate giá sang `priceVnd` | ❌ chưa chạy |
| Seed 3 voucher mẫu | ❌ chưa chạy |
| Firebase CLI trên máy | ❌ chưa cài |

**Hệ quả quan trọng:** app hiện gọi Cloud Functions để đặt hàng. Functions chưa tồn tại nên nếu bạn chạy app ngay bây giờ và bấm **Đặt hàng**, sẽ nhận lỗi *"Không tìm thấy dữ liệu yêu cầu"* (mã `NOT_FOUND`).

Đây là điều bình thường ở giai đoạn này, không phải bug.

---

## 1. Chọn đường đi

| Đường | Dùng khi | Cần thẻ tín dụng? | Thời gian |
|---|---|---|---|
| **A — Chỉ xem giao diện** | Muốn xem app chạy, chưa cần đặt hàng | Không | 5 phút |
| **B — Emulator ở máy** | Muốn test đặt hàng, voucher mà chưa muốn deploy | Không | 20 phút |
| **C — Deploy thật lên cloud** | Muốn app chạy hoàn chỉnh như thật | **Có** (Blaze) | 45 phút |

Làm được A rồi hãy sang B, xong B mới sang C. Mỗi đường sau đều dùng lại kết quả của đường trước.

---

# Đường A — Chỉ xem giao diện

Nhanh nhất, không cần cài thêm gì.

### A1. Chạy app

Mở PowerShell tại thư mục gốc project (`d:\nhomandroid`):

```powershell
.\scripts\app.ps1
```

Script tự làm hết: phát hiện emulator đã chạy chưa, khởi động nếu cần, build APK, cài và mở app.

Nếu muốn ép chạy lại từ đầu:

```powershell
.\scripts\run-app.ps1
```

### A2. Chạy được gì, chưa chạy được gì

**Chạy bình thường:**
- Đăng ký, đăng nhập, quên mật khẩu
- Xem danh sách sản phẩm, tìm kiếm, lọc
- Xem chi tiết sản phẩm, chọn biến thể màu/dung lượng
- Thêm vào giỏ, sửa số lượng, xoá khỏi giỏ
- Yêu thích, quản lý địa chỉ, sửa hồ sơ
- Xem đơn hàng cũ (nếu tài khoản đã từng có đơn)

**Chưa chạy được** (cần Cloud Functions ở đường B hoặc C):
- Đặt hàng
- Huỷ đơn
- Áp mã giảm giá
- Upload ảnh sản phẩm ở tab Admin (cần Storage)

### A3. Nếu script báo lỗi

**`adb` không tìm thấy** — Android SDK có ở máy (`C:\Users\Admin\AppData\Local\Android\Sdk`) nhưng chưa nằm trong PATH. Thêm vào PATH của phiên hiện tại:

```powershell
$env:Path += ";C:\Users\Admin\AppData\Local\Android\Sdk\platform-tools"
```

Muốn thêm vĩnh viễn thì vào Windows Settings → System → About → Advanced system settings → Environment Variables.

**Không có emulator nào** — mở Android Studio → Device Manager → Create Device, chọn một máy ảo API 31 trở lên (project đặt `minSdk 31`).

**Build fail** — chạy trực tiếp để xem lỗi đầy đủ:

```powershell
.\gradlew assembleDebug
```

---

# Đường B — Chạy đầy đủ bằng emulator ở máy

Test được đặt hàng, huỷ đơn, voucher mà **không cần nâng Blaze**, không tốn tiền.

### B1. Cài Firebase CLI

```powershell
npm install -g firebase-tools
firebase --version
```

Lệnh thứ hai phải in ra số phiên bản. Nếu báo *"không nhận diện được lệnh"*, đóng PowerShell mở lại (npm vừa thêm đường dẫn vào PATH).

### B2. Đăng nhập và gắn project

```powershell
firebase login
```

Trình duyệt sẽ mở ra, đăng nhập bằng tài khoản Google đang sở hữu project Firebase.

```powershell
firebase use --add
```

Chọn project `phoneshopapp-4b145`, đặt alias là `default`.

> File `.firebaserc` sinh ra ở bước này nằm trong `.gitignore`, không bị commit.

### B3. Cài dependencies cho functions

```powershell
cd functions
npm install
cd ..
```

(Nếu `functions/node_modules` đã có sẵn thì bước này chạy rất nhanh.)

Kiểm tra test chạy được:

```powershell
cd functions
npm test
cd ..
```

Phải thấy **63 passing**.

### B4. Trỏ app về emulator

Mở [FunctionsClient.java](app/src/main/java/com/example/phoneshopapp/data/remote/FunctionsClient.java), tìm constructor và thêm **một dòng tạm**:

```java
private FunctionsClient() {
    this.functions = FirebaseFunctions.getInstance(REGION);
    // TẠM THỜI - gỡ trước khi build release
    this.functions.useEmulator("10.0.2.2", 5001);
}
```

`10.0.2.2` là địa chỉ máy tính nhìn từ Android emulator. Nếu test trên **điện thoại thật**, thay bằng IP LAN của máy tính (xem bằng `ipconfig`, lấy dòng IPv4 Address, ví dụ `192.168.1.15`).

> ⚠️ **Nhớ xoá dòng này** trước khi deploy thật hoặc build bản release, nếu không app sẽ tìm server ở máy bạn và luôn báo lỗi kết nối.

### B5. Khởi động emulator

Mở **một cửa sổ PowerShell riêng** và để chạy suốt:

```powershell
firebase emulators:start --only functions
```

Đợi đến khi thấy dòng `✔ functions: Loaded functions definitions from source`.

Mở <http://localhost:4000> để xem giao diện emulator và log.

> **Lưu ý về dữ liệu:** chạy `--only functions` nghĩa là Functions vẫn đọc/ghi **Firestore thật trên cloud**. Đặt hàng thử sẽ tạo đơn thật và trừ tồn kho thật. Đây thường là điều bạn muốn khi test (có sẵn dữ liệu sản phẩm), nhưng cần biết rõ.
>
> Muốn cách ly hoàn toàn, chạy `firebase emulators:start --only functions,firestore,auth` — nhưng Firestore emulator khởi động **rỗng**, bạn sẽ phải tự tạo sản phẩm và tài khoản trong đó.

### B6. Chạy app và kiểm tra đường dây

Ở cửa sổ PowerShell thứ hai:

```powershell
.\scripts\app.ps1
```

Kiểm tra nhanh Functions đã thông chưa: đăng nhập bằng **tài khoản admin** → vào tab **Admin** → **nhấn giữ** dòng chữ "Quản lý hệ thống".

- Hiện Toast `Cloud Functions OK (ts=...)` → đường dây thông, làm tiếp được.
- Hiện lỗi → xem mục **Xử lý sự cố** ở cuối tài liệu.

### B7. Test đặt hàng

Thêm sản phẩm vào giỏ → Thanh toán → chọn địa chỉ → Đặt hàng.

Nhìn sang cửa sổ emulator, phải thấy log `createOrder thanh cong` kèm mã đơn dạng `DH000001`.

---

# Đường C — Deploy thật lên cloud

### C1. Nâng lên Blaze plan

Cloud Functions **bắt buộc** Blaze (trả theo dùng). Free tier khá rộng, nhưng vẫn phải gắn thẻ.

1. [Firebase Console](https://console.firebase.google.com/) → chọn project
2. Góc dưới bên trái → **Upgrade** → chọn **Blaze**
3. Gắn thẻ thanh toán

**Làm ngay sau đó — đặt cảnh báo ngân sách:**

1. [Google Cloud Console → Billing → Budgets & alerts](https://console.cloud.google.com/billing/budgets)
2. **Create budget** → đặt mức ví dụ 200.000đ/tháng
3. Bật cảnh báo email ở 50%, 90%, 100%

Bước này quan trọng: không có nó, một vòng lặp vô tình trong function có thể phát sinh chi phí mà bạn không biết.

### C2. Bật Cloud Storage

Firebase Console → **Build** → **Storage** → **Get started** → chọn location (nên chọn `asia-southeast1` cho gần Việt Nam).

Chưa bật bước này thì `firebase deploy --only storage` sẽ báo lỗi bucket không tồn tại.

### C3. Lấy khoá service account

Hai script `migrate-price-to-long.js` và `seed-vouchers.js` cần quyền admin để ghi Firestore.

1. Firebase Console → biểu tượng ⚙️ → **Project settings**
2. Tab **Service accounts** → **Generate new private key** → **Generate key**
3. File JSON tải về, đổi tên thành `serviceAccountKey.json`
4. Đặt vào thư mục `scripts/`

> 🔒 File này là **chìa khoá toàn quyền** vào Firebase project. Nó đã nằm trong `.gitignore` nên không bị commit — nhưng đừng gửi qua chat, đừng up lên đâu cả. Lỡ lộ thì vào Service accounts thu hồi key ngay.

Cài `firebase-admin` cho script (chạy ở thư mục gốc):

```powershell
npm install firebase-admin
```

### C4. Migrate giá sang `priceVnd`

Sản phẩm cũ lưu giá dạng chuỗi (`"25.990.000₫"`). App từ phase 1.3 đọc field số `priceVnd`.

**Xem trước** (không ghi gì):

```powershell
node scripts/migrate-price-to-long.js
```

Đọc kỹ bảng in ra. Cột bên trái là chuỗi giá gốc, bên phải là số sẽ ghi. Nếu có dòng nào ở mục **KHÔNG PARSE ĐƯỢC**, vào Firestore Console sửa tay giá đó rồi chạy lại.

**Ghi thật:**

```powershell
node scripts/migrate-price-to-long.js --apply
```

> Script này chạy lại nhiều lần được — document đã có `priceVnd` sẽ bị bỏ qua.

### C5. Seed voucher mẫu

**Xem trước:**

```powershell
node scripts/seed-vouchers.js
```

**Tạo thật:**

```powershell
node scripts/seed-vouchers.js --apply
```

Tạo ra 3 mã:

| Mã | Nội dung |
|---|---|
| `GIAM10` | Giảm 10%, tối đa 500.000đ, đơn từ 1 triệu |
| `CHAOBAN50K` | Giảm 50.000đ, chỉ cho đơn đầu tiên, đơn từ 500.000đ |
| `PHONE5` | Giảm 5%, chỉ áp cho ngành hàng "Điện thoại" |

> Script **không ghi đè** mã đã tồn tại, để không mất `usedCount` và lịch sử sử dụng.

### C6. Kiểm tra tài khoản admin

⚠️ **Bước dễ bị bỏ sót nhất.** Rules xác định admin bằng field `role` trong Firestore, so sánh **phân biệt hoa thường**.

1. Firestore Console → collection `users`
2. Tìm document có id đúng bằng UID tài khoản admin của bạn
3. Xác nhận có field `role` (kiểu string) = `admin` — **chữ thường**, không thừa khoảng trắng

Nếu đang là `Admin` hoặc `ADMIN`, sửa thành `admin`. Không sửa thì sau khi deploy rules, admin **mất toàn bộ quyền** quản lý sản phẩm, đơn hàng, và upload ảnh.

### C7. Deploy — ĐÚNG THỨ TỰ NÀY

> 🚨 **Không được đảo thứ tự.** Rules chặn client ghi vào `orders`. Deploy rules trước khi có functions = chức năng đặt hàng chết hoàn toàn.

**Bước 1 — Functions trước:**

```powershell
firebase deploy --only functions
```

Lần đầu Firebase sẽ hỏi bật một số API của Google Cloud — chọn **Yes**. Bước này mất 2–5 phút.

**Bước 2 — Gỡ dòng emulator (nếu đã thêm ở B4):**

Mở `FunctionsClient.java`, **xoá dòng** `this.functions.useEmulator(...)`, rồi build lại:

```powershell
.\scripts\app.ps1
```

**Bước 3 — Test đặt thử một đơn trên app thật.** Phải thành công trước khi sang bước 4.

**Bước 4 — Rules và indexes:**

```powershell
firebase deploy --only firestore:rules
firebase deploy --only firestore:indexes
```

Index xây mất vài phút. Theo dõi ở Firestore Console → tab **Indexes**, chờ trạng thái chuyển từ *Building* sang *Enabled*.

**Bước 5 — Storage rules:**

```powershell
firebase deploy --only storage
```

### C8. Checklist test sau khi deploy

Bằng **tài khoản user thường**:

- [ ] Mở app khi chưa đăng nhập, danh sách sản phẩm vẫn hiện
- [ ] Giá sản phẩm hiển thị đúng (không phải `0 ₫`)
- [ ] Thêm vào giỏ, sửa số lượng, xoá khỏi giỏ
- [ ] Thêm/sửa/xoá địa chỉ, đặt địa chỉ mặc định
- [ ] Áp mã `GIAM10` với đơn trên 1 triệu → thấy dòng giảm giá
- [ ] Áp mã bậy như `ABCXYZ` → báo *"Mã giảm giá không hợp lệ hoặc đã hết hạn"*
- [ ] Đặt hàng COD thành công, thấy mã đơn dạng `DH000001`
- [ ] Giỏ hàng tự trống sau khi đặt
- [ ] Vào Firestore Console kiểm tra `product_variants` → `inventory.stockQuantity` đã bị trừ
- [ ] Huỷ đơn vừa đặt → tồn kho được hoàn lại
- [ ] Đánh giá sản phẩm đã mua

Bằng **tài khoản admin**:

- [ ] Tab Admin hiện ra
- [ ] Thêm sản phẩm mới, chọn ảnh từ máy → thấy thanh tiến độ → ảnh hiện trong dải xem trước
- [ ] Lưu sản phẩm, mở màn chi tiết, vuốt ngang xem nhiều ảnh, chấm chỉ báo đổi theo
- [ ] Sửa sản phẩm, xoá bớt một ảnh
- [ ] Quản lý biến thể
- [ ] Xem toàn bộ đơn hàng, đổi trạng thái đơn

---

## Xử lý sự cố

### `NOT_FOUND` khi gọi function

Hay gặp nhất, và thông báo lỗi không nói rõ nguyên nhân. Ba khả năng:

1. **Chưa deploy functions** — chạy `firebase deploy --only functions`
2. **Sai region** — server đặt ở `asia-southeast1`, client cũng phải vậy. Kiểm tra hằng số `REGION` trong `FunctionsClient.java` khớp với `setGlobalOptions` trong `functions/index.js`
3. **Còn dòng `useEmulator` mà emulator không chạy** — gỡ dòng đó đi

### `PERMISSION_DENIED` khi đặt hàng

Rules đã deploy nhưng functions chưa. Deploy functions, hoặc tạm mở lại: sửa `ordersServerOnly()` trong `firestore.rules` về `return false;` rồi deploy lại rules.

### Admin mất quyền sau khi deploy rules

Field `role` trong `users/{uid}` không đúng chữ `admin` viết thường. Xem lại bước C6.

### Sản phẩm hiển thị giá `0 ₫`

Chưa chạy migrate. Xem lại bước C4.

### Không upload được ảnh

Ba thứ cần kiểm tra theo thứ tự:
1. Đã bật Cloud Storage trong Console chưa (bước C2)
2. Đã deploy `storage.rules` chưa (bước C7)
3. Tài khoản đang đăng nhập có `role: "admin"` không (bước C6)

### Emulator Functions không khởi động

```powershell
cd functions
npm install
npm run lint
```

Lint có lỗi thì emulator không load được code. Sửa lỗi rồi chạy lại.

### Muốn xem log function trên cloud

```powershell
firebase functions:log
firebase functions:log --only createOrder
```

---

## Tóm tắt lệnh hay dùng

```powershell
# Chạy app
.\scripts\app.ps1

# Build kiểm tra
.\gradlew assembleDebug

# Test functions
cd functions ; npm test ; cd ..

# Emulator
firebase emulators:start --only functions

# Deploy (đúng thứ tự)
firebase deploy --only functions
firebase deploy --only firestore:rules
firebase deploy --only firestore:indexes
firebase deploy --only storage

# Xem log
firebase functions:log
```

---

## Xem thêm

- [HUONG-DAN-DEPLOY-RULES.md](HUONG-DAN-DEPLOY-RULES.md) — chi tiết về Firestore Rules, đầy đủ 6 nhóm test ở Rules Playground
- [functions/README.md](functions/README.md) — chi tiết về Cloud Functions, quy ước viết function mới
