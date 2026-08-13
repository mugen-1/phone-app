# Chạy app — lộ trình miễn phí hoàn toàn

> Tài liệu này đi từ trạng thái hiện tại của repo đến lúc app chạy đầy đủ để demo,
> **không tốn một đồng nào, bây giờ và về sau.**

---

## 0. Cam kết chi phí — đọc kỹ mục này

### Quy tắc vàng: KHÔNG BAO GIỜ bấm nút "Upgrade" / "Nâng cấp" trong Firebase Console

Firebase có hai gói:

| Gói | Thẻ tín dụng | Có thể bị tính tiền? |
|---|---|---|
| **Spark** (đang dùng) | Không cần | ❌ **Không bao giờ** |
| Blaze | Bắt buộc | Có, nếu vượt free tier |

**Vì sao Spark tuyệt đối an toàn:** không có thẻ gắn vào project thì Google **không có gì để tính tiền**. Khi bạn dùng vượt hạn mức miễn phí, Firebase **từ chối request** chứ không phát sinh hoá đơn. Đây là đảm bảo về mặt kỹ thuật, không phải lời hứa.

Hạn mức Spark mỗi ngày — dư sức cho đồ án:

| Dịch vụ | Hạn mức miễn phí |
|---|---|
| Firestore đọc | 50.000 lượt/ngày |
| Firestore ghi | 20.000 lượt/ngày |
| Firestore lưu trữ | 1 GB |
| Authentication | Không giới hạn (email/mật khẩu) |

Một buổi demo dùng khoảng vài trăm lượt đọc. Bạn không chạm nổi 1% hạn mức.

### Thứ duy nhất tốn phí — và ta không đụng tới

**Cloud Functions bắt buộc gói Blaze.** Đó là lý do lộ trình này chạy Functions bằng **emulator ở máy bạn** — hoàn toàn miễn phí, và mọi chức năng (đặt hàng, huỷ đơn, mã giảm giá) đều hoạt động thật.

Điều này **không phải bản rút gọn**. Logic trừ tồn kho, kiểm tra voucher, transaction... chạy đúng y như khi deploy lên cloud. Khác biệt duy nhất là code chạy trên laptop của bạn thay vì server Google.

### Bảng an toàn — dán vào đầu

| Việc | Chi phí | Làm không? |
|---|---|---|
| Chạy app, build APK | 0đ | ✅ |
| `firebase emulators:start` | 0đ | ✅ |
| `firebase deploy --only firestore:rules` | 0đ | ✅ |
| `firebase deploy --only firestore:indexes` | 0đ | ✅ |
| Chạy script migrate, seed voucher | 0đ | ✅ |
| Bật Cloud Storage | **Cần kiểm tra** — xem mục 4 | ⚠️ |
| `firebase deploy --only functions` | **Cần Blaze** | ❌ **KHÔNG** |
| Bấm Upgrade to Blaze | **Cần thẻ** | ❌ **KHÔNG** |

---

## 1. Bạn đang ở đâu

Code đã xong từ phase 0.1 đến 3.1, build pass. Nhưng **chưa deploy gì**:

| Thành phần | Trạng thái |
|---|---|
| Code Android | ✅ build pass |
| Firebase CLI trên máy | ❌ chưa cài |
| Firestore Rules | ❌ chưa deploy |
| Firestore Indexes | ❌ chưa deploy |
| Migrate giá sang `priceVnd` | ❌ chưa chạy |
| Seed 3 voucher mẫu | ❌ chưa chạy |
| Cloud Functions | ⏸ sẽ chạy bằng emulator |

**Hệ quả:** chạy app ngay bây giờ mà bấm **Đặt hàng** sẽ lỗi, vì app gọi Cloud Function chưa tồn tại. Bình thường, không phải bug — bước B sẽ giải quyết.

---

# BƯỚC A — Chạy app xem giao diện

Nhanh nhất, không cần cài gì thêm. **5 phút.**

### A1. Chạy

Mở PowerShell tại `d:\nhomandroid`:

```powershell
.\scripts\app.ps1
```

Script tự phát hiện emulator, khởi động nếu cần, build APK, cài và mở app.

### A2. Chạy được gì

**Bình thường:** đăng ký, đăng nhập, xem sản phẩm, chi tiết, chọn biến thể, giỏ hàng, yêu thích, địa chỉ, hồ sơ.

**Chưa được** (bước B sẽ mở): đặt hàng, huỷ đơn, áp mã giảm giá.

### A3. Nếu lỗi

**`adb` không tìm thấy** — thêm vào PATH của phiên hiện tại:

```powershell
$env:Path += ";C:\Users\Admin\AppData\Local\Android\Sdk\platform-tools"
```

**Chưa có máy ảo** — Android Studio → Device Manager → Create Device, chọn API 31 trở lên (project đặt `minSdk 31`).

**Build fail** — chạy trực tiếp để xem lỗi đầy đủ: `.\gradlew assembleDebug`

---

# BƯỚC B — Emulator: mở khoá đặt hàng và voucher

**20 phút, 0đ.**

### B1. Cài Firebase CLI

```powershell
npm install -g firebase-tools
firebase --version
```

Lệnh thứ hai phải in ra số phiên bản. Báo *"không nhận diện được lệnh"* thì đóng PowerShell mở lại.

### B2. Đăng nhập và gắn project

```powershell
firebase login
firebase use --add
```

Chọn project `phoneshopapp-4b145`, alias `default`.

> ⚠️ Trong lúc dùng CLI, nếu có dòng nào hỏi nâng cấp gói — **luôn từ chối**.

### B3. Lấy khoá service account

Cần cho script migrate/seed, và giúp emulator kết nối Firestore ổn định.

1. Firebase Console → ⚙️ → **Project settings** → tab **Service accounts**
2. **Generate new private key** → **Generate key**
3. Đổi tên file tải về thành `serviceAccountKey.json`, đặt vào thư mục `scripts/`

> 🔒 File này là **chìa khoá toàn quyền** vào project. Đã nằm trong `.gitignore` nên không bị commit. Đừng gửi qua chat, đừng up lên đâu. Lỡ lộ thì vào Service accounts thu hồi ngay.
>
> Tạo khoá này **không tốn phí** và **không cần Blaze**.

### B4. Cài dependencies cho functions

```powershell
cd functions
npm install
npm test
cd ..
```

`npm test` phải in ra **63 passing**.

### B5. Trỏ app về emulator

Mở [FunctionsClient.java](app/src/main/java/com/example/phoneshopapp/data/remote/FunctionsClient.java), thêm **một dòng** vào constructor:

```java
private FunctionsClient() {
    this.functions = FirebaseFunctions.getInstance(REGION);
    // CHỈ DÙNG KHI CHẠY EMULATOR - xem CHAY-VA-DEPLOY.md
    this.functions.useEmulator("10.0.2.2", 5001);
}
```

**`10.0.2.2` là địa chỉ máy tính nhìn từ Android emulator.** Con số này cố định, không phụ thuộc WiFi — đây là lý do nên demo bằng máy ảo Android trên chính laptop.

Nếu buộc phải test trên **điện thoại thật**: chạy `ipconfig`, lấy dòng IPv4 Address (ví dụ `192.168.1.15`), thay vào chỗ `10.0.2.2`. Điện thoại và laptop phải cùng WiFi.

### B6. Khởi động emulator

Mở **cửa sổ PowerShell riêng**, để chạy suốt buổi làm việc:

```powershell
$env:GOOGLE_APPLICATION_CREDENTIALS = "d:\nhomandroid\scripts\serviceAccountKey.json"
firebase emulators:start --only functions
```

Đợi đến khi thấy `✔ functions: Loaded functions definitions from source`.

Xem log tại <http://localhost:4000>.

> **Dữ liệu ở đâu:** chạy `--only functions` nghĩa là Functions vẫn đọc/ghi **Firestore thật trên cloud** (miễn phí, trong hạn mức Spark). Nhờ vậy bạn có sẵn dữ liệu sản phẩm thật để test. Đặt hàng thử sẽ tạo đơn thật và trừ tồn kho thật — cần biết rõ điều này.

### B7. Kiểm tra đường dây

Chạy app ở cửa sổ PowerShell thứ hai:

```powershell
.\scripts\app.ps1
```

Đăng nhập bằng **tài khoản admin** → tab **Admin** → **nhấn giữ** dòng "Quản lý hệ thống".

- Hiện `Cloud Functions OK (ts=...)` → thông rồi, làm tiếp
- Hiện lỗi → xem mục **Xử lý sự cố**

### B8. Test đặt hàng

Thêm sản phẩm vào giỏ → Thanh toán → chọn địa chỉ → Đặt hàng.

Nhìn cửa sổ emulator, phải thấy `createOrder thanh cong` kèm mã đơn `DH000001`.

---

# BƯỚC C NHẸ — Khoá bảo mật và chuẩn hoá dữ liệu

**15 phút, 0đ.** Đây là phần miễn phí của việc deploy — chỉ dùng lệnh không cần Blaze.

### C1. Kiểm tra tài khoản admin — LÀM TRƯỚC, ĐỪNG BỎ QUA

Rules xác định admin bằng field `role`, so sánh **phân biệt hoa thường**.

1. Firestore Console → collection `users`
2. Tìm document có id đúng bằng UID tài khoản admin của bạn
3. Xác nhận có field `role` (string) = `admin` — **chữ thường**, không thừa khoảng trắng

Đang là `Admin` hay `ADMIN` thì sửa thành `admin`.

> Không làm bước này, sau khi deploy rules ở C4 admin sẽ **mất toàn bộ quyền** quản lý sản phẩm và đơn hàng.

### C2. Migrate giá sang `priceVnd`

Sản phẩm cũ lưu giá dạng chuỗi (`"25.990.000₫"`). App từ phase 1.3 đọc field số `priceVnd`. Chưa migrate thì sản phẩm hiện giá `0 ₫`.

Cài thư viện (chạy ở thư mục gốc):

```powershell
npm install firebase-admin
```

**Xem trước** — không ghi gì:

```powershell
node scripts/migrate-price-to-long.js
```

Đọc bảng in ra: cột trái là chuỗi giá gốc, cột phải là số sẽ ghi. Có dòng nào ở mục **KHÔNG PARSE ĐƯỢC** thì vào Firestore Console sửa tay giá đó rồi chạy lại.

**Ghi thật:**

```powershell
node scripts/migrate-price-to-long.js --apply
```

> An toàn: script chỉ **thêm** field `priceVnd`, giữ nguyên field `price` cũ. Chạy lại nhiều lần được — document đã có `priceVnd` sẽ bị bỏ qua.

### C3. Seed voucher mẫu

```powershell
node scripts/seed-vouchers.js
node scripts/seed-vouchers.js --apply
```

Tạo 3 mã:

| Mã | Nội dung |
|---|---|
| `GIAM10` | Giảm 10%, tối đa 500.000đ, đơn từ 1 triệu |
| `CHAOBAN50K` | Giảm 50.000đ, chỉ đơn đầu tiên, đơn từ 500.000đ |
| `PHONE5` | Giảm 5%, chỉ ngành hàng "Điện thoại" |

> Script **không ghi đè** mã đã tồn tại, để không mất `usedCount` và lịch sử dùng.

### C4. Deploy Rules và Indexes

```powershell
firebase deploy --only firestore:rules
firebase deploy --only firestore:indexes
```

Cả hai lệnh này **miễn phí, không cần Blaze**.

Index xây mất vài phút. Theo dõi ở Firestore Console → tab **Indexes**, chờ *Building* → *Enabled*.

### C5. Vì sao đặt hàng vẫn chạy sau khi khoá rules

Rules mới chặn hoàn toàn client ghi vào `orders`. Nhưng Functions chạy bằng **Admin SDK**, mà Admin SDK **bỏ qua rules hoàn toàn** — kể cả khi chạy trong emulator ở máy bạn.

Nên: rules khoá chặt dữ liệu trước người ngoài, còn app của bạn vẫn đặt hàng bình thường qua emulator. Đây chính là lý do lộ trình này chạy được mà không tốn phí.

### C6. Sau khi deploy — chạy lại checklist

Bằng **tài khoản user thường**:

- [ ] Giá sản phẩm hiển thị đúng, không phải `0 ₫`
- [ ] Thêm/sửa/xoá sản phẩm trong giỏ
- [ ] Thêm/sửa/xoá địa chỉ
- [ ] Áp mã `GIAM10` với đơn trên 1 triệu → thấy dòng giảm giá
- [ ] Áp mã bậy `ABCXYZ` → báo *"Mã giảm giá không hợp lệ hoặc đã hết hạn"*
- [ ] Đặt hàng COD thành công, thấy mã `DH000001`
- [ ] Giỏ hàng tự trống sau khi đặt
- [ ] Firestore Console → `product_variants` → `inventory.stockQuantity` đã bị trừ
- [ ] Huỷ đơn → tồn kho được hoàn lại
- [ ] Đánh giá sản phẩm đã mua

Bằng **tài khoản admin**:

- [ ] Tab Admin hiện ra
- [ ] Thêm/sửa/xoá sản phẩm
- [ ] Quản lý biến thể
- [ ] Xem toàn bộ đơn hàng, đổi trạng thái đơn

---

# 4. Ảnh sản phẩm — kiểm tra trước khi quyết

Đây là chỗ **duy nhất** trong lộ trình có thể vướng phí, nên làm riêng.

### Kiểm tra 30 giây

Firebase Console → **Build** → **Storage** → bấm **Get started**.

**Trường hợp 1 — hiện màn hình chọn location:** miễn phí, project của bạn dùng Storage trên Spark được.

1. Chọn location `asia-southeast1`
2. Về PowerShell chạy:

```powershell
firebase deploy --only storage
```

Xong. Admin chọn ảnh từ máy được, ảnh nén WEBP rồi upload, màn chi tiết vuốt xem nhiều ảnh.

Hạn mức Storage trên Spark: 5GB lưu trữ, 1GB tải xuống/ngày — thoải mái cho đồ án.

**Trường hợp 2 — hiện thông báo đòi nâng lên Blaze:**

**Đóng lại, không nâng cấp.** Project tạo sau tháng 10/2024 bị Firebase đổi chính sách. Bucket của bạn tên `phoneshopapp-4b145.firebasestorage.app` (kiểu mới) nên khả năng cao rơi vào trường hợp này.

### Đường lui khi không bật được Storage

**Chức năng thêm ảnh vẫn dùng được bình thường** — tôi giữ nguyên ô nhập **"URL ảnh"** trong dialog thêm/sửa sản phẩm làm đường lui.

Cách làm:
1. Upload ảnh lên chỗ miễn phí bất kỳ — [imgur.com](https://imgur.com), [postimages.org](https://postimages.org), hoặc Google Drive đặt chế độ công khai
2. Copy link ảnh trực tiếp (đuôi `.jpg` / `.png`)
3. Dán vào ô **"URL ảnh"** trong dialog

Sản phẩm hiển thị ảnh y hệt. Chỉ khác là mỗi sản phẩm một ảnh thay vì nhiều ảnh, và không có nút chọn ảnh từ máy.

Khi nào cần nhiều ảnh thì nâng Blaze sau — code đã sẵn sàng, không phải sửa gì.

---

# 5. Chuẩn bị cho buổi demo

Lộ trình này cần laptop chạy emulator, nên buổi demo phải chuẩn bị. Đọc trước 1 ngày.

### Cấu hình demo ổn định nhất

**Dùng máy ảo Android trên chính laptop**, không dùng điện thoại thật. Lý do: địa chỉ `10.0.2.2` cố định, không phụ thuộc WiFi phòng học — thứ hay hỏng nhất khi demo.

### Thứ tự khởi động

Làm đúng thứ tự, mỗi bước đợi xong mới sang bước sau:

1. **Cửa sổ PowerShell 1** — khởi động emulator, để nguyên không đóng:
   ```powershell
   $env:GOOGLE_APPLICATION_CREDENTIALS = "d:\nhomandroid\scripts\serviceAccountKey.json"
   firebase emulators:start --only functions
   ```
   Đợi dòng `✔ functions: Loaded functions definitions from source`.

2. **Cửa sổ PowerShell 2** — chạy app:
   ```powershell
   .\scripts\app.ps1
   ```

3. **Kiểm tra đường dây**: tab Admin → nhấn giữ "Quản lý hệ thống" → phải hiện `Cloud Functions OK`.

4. **Đặt thử một đơn** cho chắc, rồi huỷ đơn đó đi.

### Checklist trước khi lên demo

- [ ] Chạy thử **toàn bộ** kịch bản demo trước ít nhất 30 phút
- [ ] Laptop cắm sạc — emulator ngốn pin nhanh
- [ ] Tắt cập nhật Windows tự động
- [ ] Chuẩn bị sẵn 2 tài khoản: một user thường, một admin
- [ ] Giỏ hàng có sẵn vài sản phẩm để khỏi mất thời gian thêm lúc demo
- [ ] Biết trước một mã voucher chạy được (`GIAM10` với đơn trên 1 triệu)
- [ ] Không cần WiFi phòng học cho phần Functions, **nhưng cần mạng** để đọc Firestore

> ⚠️ **Quan trọng:** phần Functions chạy ở máy nên không cần mạng, nhưng Firestore vẫn ở cloud. **Mất mạng là app không tải được sản phẩm.** Chuẩn bị sẵn phát WiFi từ điện thoại làm phương án dự phòng.

### Nếu emulator chết giữa buổi demo

Mở PowerShell mới, chạy lại lệnh ở bước 1. App không cần khởi động lại — bấm lại nút là gọi được.

---

# 6. Xử lý sự cố

### `NOT_FOUND` khi đặt hàng

Ba khả năng, kiểm tra theo thứ tự:

1. **Emulator chưa chạy** — mở cửa sổ PowerShell chạy `firebase emulators:start --only functions`
2. **Quên thêm dòng `useEmulator`** trong `FunctionsClient.java` (bước B5)
3. **Sai IP** — dùng máy ảo Android thì phải là `10.0.2.2`, dùng điện thoại thật thì phải là IP LAN của laptop

### `PERMISSION_DENIED` khi đặt hàng

Rules đã deploy nhưng request không đi qua Functions. Kiểm tra emulator có đang chạy không, và app có thật sự gọi tới emulator không (xem log ở <http://localhost:4000>).

### Admin mất quyền sau khi deploy rules

Field `role` trong `users/{uid}` không phải chữ `admin` viết thường. Xem lại bước C1.

Cần khôi phục gấp: Firebase Console → Firestore → Rules → **Version history** → chọn bản trước → khôi phục. Mất 30 giây.

### Sản phẩm hiện giá `0 ₫`

Chưa chạy migrate. Xem bước C2.

### Emulator không khởi động

```powershell
cd functions
npm install
npm run lint
```

Lint lỗi thì emulator không load được code. Sửa xong chạy lại.

### Emulator báo thiếu credentials

Chưa đặt biến môi trường. Chạy lại:

```powershell
$env:GOOGLE_APPLICATION_CREDENTIALS = "d:\nhomandroid\scripts\serviceAccountKey.json"
```

Biến này chỉ tồn tại trong cửa sổ PowerShell hiện tại — mở cửa sổ mới là phải đặt lại.

---

# 7. Tóm tắt lệnh

```powershell
# Chạy app
.\scripts\app.ps1

# Build kiểm tra
.\gradlew assembleDebug

# Test functions
cd functions ; npm test ; cd ..

# Emulator (cửa sổ riêng, để chạy suốt)
$env:GOOGLE_APPLICATION_CREDENTIALS = "d:\nhomandroid\scripts\serviceAccountKey.json"
firebase emulators:start --only functions

# Deploy phần miễn phí
firebase deploy --only firestore:rules
firebase deploy --only firestore:indexes

# Dữ liệu
node scripts/migrate-price-to-long.js --apply
node scripts/seed-vouchers.js --apply
```

**Lệnh KHÔNG được chạy** (tốn phí):

```powershell
firebase deploy --only functions   # cần Blaze
firebase deploy                    # deploy tất cả, có cả functions
```

> Lưu ý `firebase deploy` không kèm `--only` sẽ deploy **mọi thứ**, gồm cả functions → đòi nâng Blaze. Luôn dùng `--only`.

---

# 8. Sau này nếu muốn bỏ emulator

Chỉ đọc mục này khi bạn thực sự muốn app chạy độc lập, không cần laptop.

Việc duy nhất phải làm thêm là nâng Blaze rồi `firebase deploy --only functions`, và gỡ dòng `useEmulator` trong `FunctionsClient.java`.

Chi phí thực tế ở quy mô đồ án vẫn là 0đ (free tier của Blaze rộng hơn Spark), nhưng bắt buộc gắn thẻ. Nếu làm, **đặt budget alert ngay** ở [Google Cloud Console → Billing → Budgets](https://console.cloud.google.com/billing/budgets).

Code không phải sửa gì ngoài một dòng đó.

---

## Xem thêm

- [HUONG-DAN-DEPLOY-RULES.md](HUONG-DAN-DEPLOY-RULES.md) — chi tiết Firestore Rules, 6 nhóm test ở Rules Playground
- [functions/README.md](functions/README.md) — chi tiết Cloud Functions, quy ước viết function mới
