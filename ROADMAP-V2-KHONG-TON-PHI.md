# ROADMAP v2 — AppPhoneShop (bản không tốn phí)

> **Cập nhật:** 14/08/2026 (bản 2.1 — đã đối chiếu với code thật trong repo)
> **Ràng buộc:** đồ án cá nhân, không vận hành thương mại → **không dùng bất kỳ dịch vụ nào cần Blaze plan, bây giờ và về sau**
> **Đã commit:** Phase 0.1 → 3.3 (đầy đủ, kể cả Dashboard doanh thu ở commit ea27a6b)

---

## A. RÀNG BUỘC CHI PHÍ — CÁI GÌ FREE, CÁI GÌ KHÔNG

| Dịch vụ | Spark plan (free) | Ghi chú |
|---|---|---|
| Firebase Auth | ✅ Free | 50.000 MAU, email + Google + anonymous |
| Cloud Firestore | ✅ Free | 1 GiB, 50k đọc/ngày, 20k ghi/ngày |
| Firebase Cloud Messaging | ✅ Free không giới hạn | Nhưng **gửi từ server** cần Functions |
| Analytics · Crashlytics · Performance | ✅ Free không giới hạn | |
| Firebase Hosting | ✅ Free | 10 GB, 360 MB/ngày |
| **Cloud Functions** | ❌ **Cần Blaze** | Chỉ chạy được trên emulator |
| **Cloud Storage** | ❌ **Cần Blaze** (từ 03/02/2026) | Đã bỏ ở Phase 3.1 |
| **Cloud Scheduler** | ❌ **Cần Blaze** | Scheduled function không dùng được |
| Google Play Store | ❌ Phí 25 USD một lần | Không phát hành, chỉ build APK |

**Nguyên tắc xuyên suốt roadmap này:** mọi thứ phải chạy được khi chỉ có Firestore + Auth + FCM, không cần bất kỳ server nào đang bật.

---

## B. TRẠNG THÁI THẬT CỦA REPO (đã đối chiếu code ngày 14/08/2026)

### B1. Đã xong và đã commit — Phase 0.1 → 3.2

Xác nhận từ `git log`: 12 commit theo đúng phase, mỗi phase một commit, message tiếng Việt. Phase 3.1 có 2 commit vì bản đầu dùng Firebase Storage đã được thay bằng bản URL — code Storage đã dọn sạch, `grep FirebaseStorage` trả về 0 kết quả.

### B2. Phase 3.3 — đã commit đầy đủ

Đã xác nhận qua `git log`: commit `ea27a6b "Phase 3.3: Dashboard doanh thu cho Admin"`.
`git status` trống. 7 file từng untracked (`DashboardTabFragment.java`,
`fragment_dashboard_tab.xml`, `item_kpi_card.xml`, `functions/stats.js`,
`functions/lib/statsCore.js`, `functions/test/dashboardStats.test.js`,
`scripts/backfill-daily-stats.js`) đều đã tracked. Không còn việc gì phải làm cho
mục này — 4 trong 7 file trên sẽ bị xoá lại ở Phase 3.9 (Việc 3), không phải vì
chưa commit mà vì phụ thuộc Cloud Scheduler cần Blaze.

### B3. Đã verify: KHÔNG có nhiễu CRLF

Số liệu ban đầu (275 files) lấy từ việc giải nén zip trên máy Linux không có
`core.autocrlf` — không phản ánh đúng hành vi git thật trên máy Windows của bạn.

Verify lại trực tiếp trên máy: `core.autocrlf = true` đã bật sẵn, `git diff
--shortstat` và `git diff --ignore-all-space` ra cùng kết quả (rỗng khi repo sạch,
hoặc cùng số file khi có thay đổi thật). Dòng cảnh báo `LF will be replaced by
CRLF` chỉ là thông báo, không phải lỗi.

Vẫn nên thêm `.gitattributes` — không phải để dọn nhiễu (không có), mà để cố định
hành vi khi clone trên máy khác và bảo vệ `scripts/*.ps1` (cần CRLF mới chạy đúng).
Việc 5 phút, đã đưa vào Phase 3.9 Việc 1, không phải việc chặn đường.

### B4. Đã có sẵn `USE_LOCAL_EMULATOR` — nhưng chỉ chạy trên AVD

Commit `4398976` thêm vào `FunctionsClient.java`:
```java
private static final boolean USE_LOCAL_EMULATOR = true;
private static final String EMULATOR_HOST = "10.0.2.2";
private static final int EMULATOR_PORT = 5001;
if (USE_LOCAL_EMULATOR && BuildConfig.DEBUG) { functions.useEmulator(...); }
```

Chặn hai lớp bằng `BuildConfig.DEBUG` là làm đúng — bản release không bao giờ trỏ về emulator.

Nhưng `10.0.2.2` là địa chỉ loopback riêng của Android Emulator. Hệ quả thật:

| Môi trường | Đặt hàng được không |
|---|---|
| AVD + laptop bật `firebase emulators:start` | ✅ Được |
| **Điện thoại thật** cắm USB | ❌ Không — `10.0.2.2` không tồn tại trên thiết bị thật |
| Bất kỳ đâu khi laptop tắt emulator | ❌ Không |

Cộng thêm `firestore.rules` đang để `ordersServerOnly() = true`, nên nếu deploy rules lên production thì app chỉ sống được khi có laptop chạy kèm.

→ **Phase 4.0 vẫn cần**, nhưng viết lại: tận dụng cấu trúc `FunctionsClient` đã có thay vì dựng lại từ đầu.

### B5. Những gì roadmap v2 bản đầu ghi sai — đã sửa trong bản này

| Chỗ | Bản 2.0 ghi | Thực tế | Đã sửa ở |
|---|---|---|---|
| Abstraction ảnh | "phase 4.0 tạo pattern tương tự" | `ProductImageSource` + `UrlImageSource` + `ProductImagePickerController` **đã có** | Phase 5.3 |
| `PaymentMethod` | "thêm `BANK_QR`, `SIMULATED_GATEWAY`" | Đã có `COD`, `BANK_TRANSFER`, `EWALLET` → thêm mới sẽ trùng nghĩa | Phase 5.1 |
| `FirestoreCollections` | không nhắc | Thiếu 5 collection mới: `vouchers`, `stock_logs`, `stats_daily`, `rate_limits`, `config` | Phase 3.9 |
| App chạy được không | "không đặt hàng được" | Chạy được trên AVD khi emulator bật | Phase 4.0 |

`PaymentStatus` hiện đúng như bản 2.0 mô tả (chỉ có `PENDING`/`PAID`/`FAILED`) — Phase 5.1 không cần sửa.

## C. BẢNG PHASE MỚI

| GĐ | Phase | Nội dung | Thay cho | Ước tính |
|---|---|---|---|---|
| **3** | 3.9 | .gitattributes + bổ sung hằng số + gỡ aggregation, dashboard query trực tiếp | *(mới, làm trước tiên)* | 30' |
| **4** | 4.0 | Chế độ chạy độc lập (client-side transaction) | *(mới)* | 4h |
| | 4.1 | FCM client + notification channel | 4.1 cũ | 2h |
| | 4.2 | WorkManager theo dõi đơn → local notification | 4.2 cũ (Functions trigger) | 3h |
| | 4.3 | Trung tâm thông báo + timeline đơn | 4.3 cũ | 3h |
| **5** | 5.1 | Payment state machine | 5.1 cũ (giữ) | 1.5h |
| | 5.2 | Sinh VietQR chuyển khoản (offline, không API) | 5.2 cũ (VNPay ký server) | 3h |
| | 5.3 | Màn hình mô phỏng cổng thanh toán | 5.3 cũ (Custom Tab) | 3h |
| | 5.4 | Admin đối soát + xác nhận thanh toán thủ công | 5.4 cũ (IPN webhook) | 3h |
| **6** | 6.1 | Phân trang + skeleton + empty/error state | 6.1 cũ (giữ) | 3h |
| | 6.2 | Dark mode | 6.2 cũ (giữ) | 2h |
| | 6.3 | Search nâng cao | 6.3 cũ (giữ) | 3h |
| **7** | 7.1 | R8 + Crashlytics + dọn debug | 7.1 cũ (giữ) | 2h |
| | 7.2 | Unit test + instrumented test | 7.2 cũ (rút gọn) | 4h |
| | 7.3 | Build APK demo + tài liệu đồ án | 7.3 cũ (bỏ Play Store) | 2.5h |
| **8** | 8.1 | Đăng nhập Google | *(mới, free)* | 1.5h |
| | 8.2 | So sánh sản phẩm | *(mới, free)* | 2.5h |
| | 8.3 | Chat hỗ trợ realtime | *(mới, free)* | 3h |
| | 8.4 | Gợi ý sản phẩm cá nhân hoá | *(mới, free)* | 3h |
| | 8.5 | Đa ngôn ngữ Việt/Anh | *(mới, free)* | 2h |

---

# GIAI ĐOẠN 3 (bổ sung) — DỌN DẸP TRƯỚC KHI ĐI TIẾP

## PROMPT 3.9 — Bổ sung hằng số, gỡ scheduled function, dashboard query trực tiếp

```
PHASE 3.9 — Bổ sung hằng số collection, gỡ aggregateDailyStats, chuyển dashboard
sang query trực tiếp orders. CHỈ LÀM PHASE NÀY. Làm trước Phase 4.0.

Ghi chú: verify thực tế trên máy cho thấy KHÔNG có nhiễu CRLF — core.autocrlf=true
đã tự chuẩn hoá, git diff --shortstat và --ignore-all-space đều ra cùng 6 file.
Không cần renormalize. Chỉ thêm .gitattributes để cố định hành vi khi clone máy
khác và bảo vệ scripts/*.ps1 (cần CRLF mới chạy đúng).

VIỆC 1 — .gitattributes (5 phút, không phải việc chặn đường):
1. Tạo .gitattributes ở project root:
       * text=auto eol=lf
       *.bat text eol=crlf
       *.ps1 text eol=crlf
       *.jar binary
       *.png binary
       *.jpg binary
       *.webp binary
       *.keystore binary
       *.jks binary
2. Commit riêng: "Them .gitattributes co dinh line ending"

VIỆC 2 — Bổ sung hằng số còn thiếu:
Đã xác nhận qua grep: chỉ có ĐÚNG 1 chỗ hardcode thật trong code Android —
StockHistoryActivity.COLLECTION_STOCK_LOGS = "stock_logs" (tự khai ở phase 3.2).
functions/ dùng object COL riêng, đó là runtime Node.js khác, KHÔNG phải cùng vấn
đề, không đụng vào.

3. Thêm vào data/FirestoreCollections.java hằng số còn thiếu: STOCK_LOGS, VOUCHERS,
   RATE_LIMITS, CONFIG. KHÔNG thêm STATS_DAILY — xem việc 3 bên dưới, bảng này sẽ
   bị gỡ trong chính phase này.
4. Sửa StockHistoryActivity dùng FirestoreCollections.STOCK_LOGS thay vì hằng số
   tự khai riêng.
5. Grep lại toàn bộ code Android xác nhận không còn chuỗi collection nào hardcode
   ngoài FirestoreCollections.
6. Commit riêng: "Bo sung hang so collection con thieu"

VIỆC 3 — Gỡ aggregateDailyStats, chuyển dashboard sang query trực tiếp orders:
aggregateDailyStats là scheduled function (Cloud Scheduler) → bắt buộc Blaze →
nằm trong danh sách cấm vừa chốt ở CLAUDE.md, sẽ không bao giờ chạy được.

QUYẾT ĐỊNH: không giữ lại tầng aggregation (bảng stats_daily) dù chỉ đọc qua
callable, vì nó tạo phụ thuộc "phải nhớ chạy backfill-daily-stats.js trước mỗi
lần demo" — với quy mô đồ án cá nhân, số lượng đơn hàng không bao giờ đủ lớn để
query trực tiếp trên orders bị chậm hay tốn quota (Spark cho 50k đọc/ngày), nên
tầng tối ưu này chỉ thêm một điểm dễ hỏng mà không cần thiết.

7. Xoá functions/stats.js, functions/lib/statsCore.js, functions/test/dashboardStats.test.js,
   scripts/backfill-daily-stats.js. Grep xác nhận 0 file nào còn import các module này
   trước khi xoá.
8. Đọc lại ui/admin/DashboardTabFragment.java hiện đang gọi callable getDashboardStats
   kiểu gì (đọc file thật, không đoán) — sau đó viết lại tầng dữ liệu cho dashboard
   theo đúng OrderService/OrderServiceProvider đã có/sẽ có ở phase 4.0:
   nếu phase 4.0 CHƯA làm thì tạm thời viết một hàm client-side query trực tiếp
   Firestore, đặt trong data/order/ hoặc chỗ hợp lý tương ứng với cấu trúc hiện tại.
   Query orders theo khoảng ngày (from, to) người dùng chọn trên dashboard, where
   orderStatus != CANCELLED, tính tổng doanh thu/số đơn/giá trị đơn trung bình/
   tỷ lệ huỷ và top 5 sản phẩm bán chạy TRÊN THIẾT BỊ (client-side aggregation),
   không cần server.
9. Với khoảng ngày dài (vd 30 ngày) mà số đơn nhiều, cân nhắc giới hạn query bằng
   limit hợp lý và cảnh báo trong code nếu vượt quá — nhưng KHÔNG cần tối ưu quá
   mức ở quy mô đồ án, ưu tiên chức năng chạy đúng trước.
10. Cập nhật DashboardTabFragment.java để hiển thị KPI card + biểu đồ từ nguồn dữ
    liệu mới, giữ nguyên giao diện đã làm ở phase 3.3, chỉ đổi tầng dữ liệu phía sau.
11. Cập nhật README.md: xoá mọi nhắc tới stats_daily/backfill script, ghi rõ dashboard
    giờ query trực tiếp, đúng ràng buộc "chức năng và giao diện > tối ưu hạ tầng"
    vừa thêm vào CLAUDE.md.
12. Chạy lại test functions còn lại (không còn dashboardStats.test.js) và
    ./gradlew assembleDebug, xác nhận pass.
13. Test tay: mở tab Dashboard, xác nhận số liệu đúng với đơn hàng thật đang có
    trong Firestore (không phải số liệu cũ từ stats_daily).
14. Commit riêng: "Bo tang aggregation stats_daily, dashboard query truc tiep orders"

Kết quả mong đợi: 3 commit sạch (gitattributes, hằng số, dashboard), git status
trống, dashboard không còn phụ thuộc backfill script hay scheduled function nào.

Sau đó DỪNG chờ review.
```

---

# GIAI ĐOẠN 4 — CHẠY ĐỘC LẬP & THÔNG BÁO

## PROMPT 4.0 — Chế độ chạy độc lập không cần server

```
PHASE 4.0 — Cho app chạy độc lập không cần Cloud Functions. CHỈ LÀM PHASE NÀY.
Làm SAU Phase 3.9.

BỐI CẢNH THẬT (đã kiểm tra code, đừng giả định lại):
- Cloud Functions bắt buộc Blaze plan (cần thẻ tín dụng). Project ở Spark plan nên
  KHÔNG deploy được. Các function ở phase 2.x/3.x chỉ chạy trên emulator.
- data/remote/FunctionsClient.java ĐÃ CÓ sẵn cơ chế:
      USE_LOCAL_EMULATOR = true, EMULATOR_HOST = "10.0.2.2", EMULATOR_PORT = 5001
      chặn hai lớp bằng BuildConfig.DEBUG
  Cách làm này đúng, GIỮ NGUYÊN, không viết lại.
- Nhưng 10.0.2.2 là loopback riêng của Android Emulator (AVD). Trên điện thoại thật
  địa chỉ này không tồn tại → app không đặt hàng được.
- firestore.rules đang có ordersServerOnly() = true.

MỤC TIÊU: app chạy hoàn chỉnh không cần laptop, đồng thời GIỮ NGUYÊN toàn bộ code
Functions trong repo (đó là phần thể hiện kiến trúc, không xoá).

Việc cần làm:

1. Tạo interface data/order/OrderService.java:
       Task<CreateOrderResult> createOrder(CreateOrderRequest req);
       Task<Void> cancelOrder(String orderId);
       Task<VoucherResult> validateVoucher(String code, List<CartItem> items);

2. Tạo data/order/FunctionsOrderService.java — chuyển code gọi callable hiện có
   trong CheckoutActivity/OrderDetailActivity vào đây. Dùng lại FunctionsClient
   đã có, KHÔNG viết lại phần cấu hình emulator.

3. Tạo data/order/LocalOrderService.java — chạy hoàn toàn bằng Firestore client SDK:
   - Dùng FirebaseFirestore.runTransaction(). Client SDK có transaction thật, đủ
     chặn oversell khi 2 người đặt cùng lúc.
   - Port logic từ functions/lib/orderCore.js sang Java, GIỮ NGUYÊN THỨ TỰ KIỂM TRA:
     tra giá từ product_variants/PhoneDB (chuỗi ưu tiên priceVnd → priceVnd →
     parse price như đã làm ở phase 2.2), kiểm tra tồn tại + isAvailable,
     kiểm tra stockQuantity, tính ship theo config/shipping, trừ kho,
     tăng order_sequence, ghi orders, xoá cart.
   - QUAN TRỌNG: giá LUÔN đọc từ Firestore bên trong transaction, KHÔNG lấy từ giỏ
     hàng phía client. Giữ đúng nguyên tắc này kể cả khi chạy client-side.
   - Port validateVoucher từ functions/lib/voucherCore.js: đủ 9 điều kiện lỗi đã
     định nghĩa ở phase 2.3, ghi vouchers/{code}/redemptions/{uid} trong cùng
     transaction với tạo đơn.
   - Port cancelOrder: hoàn stockQuantity trong transaction.
   - Rate limit voucher: bỏ phần rate_limits server-side, thay bằng đếm local
     trong PreferencesManager (10 lần/10 phút). Ghi rõ trong comment đây là biện
     pháp yếu hơn, chấp nhận vì không có server.

4. Tạo data/order/OrderServiceProvider.java:
   - Thêm buildConfigField boolean USE_CLOUD_FUNCTIONS vào app/build.gradle,
     mặc định false. buildFeatures.buildConfig đã bật ở commit 4398976, không cần
     bật lại.
   - false → LocalOrderService, true → FunctionsOrderService.
   - CheckoutActivity và OrderDetailActivity CHỈ gọi qua provider này.

5. Sửa FunctionsClient cho chạy được trên điện thoại thật (giữ nguyên cấu trúc cũ):
   - Thêm hằng số EMULATOR_HOST_LAN để trống, kèm comment hướng dẫn điền IP LAN
     của laptop khi test trên thiết bị thật (ví dụ 192.168.1.x).
   - Nếu EMULATOR_HOST_LAN không rỗng thì ưu tiên dùng nó, ngược lại dùng 10.0.2.2.
   - Vẫn chặn bằng BuildConfig.DEBUG như hiện tại.

6. Cập nhật firestore.rules:
   - ordersServerOnly() → false.
   - Siết orders create vì giờ client ghi thẳng:
     * request.resource.data.userId == request.auth.uid
     * orderStatus phải == 'PENDING' khi tạo
     * paymentStatus phải == 'PENDING' khi tạo
     * kiểm tra kiểu dữ liệu và độ dài orderCode
   - orders update: user CHỈ đổi được orderStatus PENDING/CONFIRMED → CANCELLED,
     không đụng field khác. Admin đổi được mọi trạng thái.
   - product_variants update: cho ghi khi chỉ đụng stockQuantity
     (affectedKeys().hasOnly(['stockQuantity'])). Ghi comment giải thích đây là nợ
     kỹ thuật có chủ ý vì trừ kho chạy client-side.
   - vouchers: cho read (client cần đọc để validate), vẫn deny write, riêng
     usedCount cho increment qua transaction.
   - Giữ nguyên cờ ordersServerOnly() trong file để sau này bật lại được, chỉ đổi
     giá trị, KHÔNG xoá hàm.

7. Ghi vào README.md mục "Kiến trúc và đánh đổi":
   - Vì sao có 2 implementation, cách chuyển đổi.
   - Đánh đổi khi chạy client-side: user có kiến thức có thể can thiệp trừ kho và
     voucher. Rules giảm thiểu nhưng không loại bỏ hoàn toàn.
   - Cách bật lại Functions: USE_CLOUD_FUNCTIONS = true + nâng Blaze + deploy.

8. Chạy ./gradlew assembleDebug.

Test bắt buộc trước khi báo xong: đặt 1 đơn thành công với USE_CLOUD_FUNCTIONS =
false và emulator TẮT HOÀN TOÀN. Đây là điều kiện nghiệm thu của phase này.

Sau đó DỪNG chờ review.
```

## PROMPT 4.1 — FCM client

```
PHASE 4.1 — Thiết lập Firebase Cloud Messaging phía client. CHỈ LÀM PHASE NÀY.

Ghi chú chi phí: FCM hoàn toàn free không giới hạn trên Spark plan. Phần bị giới hạn
là GỬI TỰ ĐỘNG TỪ SERVER (cần Functions) — phase 4.2 thay bằng WorkManager.

Việc cần làm:
1. Thêm dependency firebase-messaging (qua BoM 34.3.0 đang có).
2. AndroidManifest.xml:
   - <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
   - Khai báo service PhoneShopMessagingService với intent-filter
     com.google.firebase.MESSAGING_EVENT.
   - Meta-data default notification icon và color.
3. Tạo 3 NotificationChannel trong PhoneShopApplication:
   - "orders"     : Trạng thái đơn hàng (IMPORTANCE_HIGH)
   - "promotions" : Khuyến mãi (IMPORTANCE_DEFAULT)
   - "system"     : Hệ thống (IMPORTANCE_LOW)
4. Tạo services/PhoneShopMessagingService.java:
   - onNewToken(): ghi thẳng vào users/{uid}/fcmTokens/{token} bằng client SDK
     (rules đã cho owner ghi sub-collection của chính mình — kiểm tra và bổ sung
     rule nếu chưa có).
   - onMessageReceived(): dựng notification, deep link vào OrderDetailActivity
     theo orderId trong data payload.
5. Tạo utils/NotificationHelper.java — hàm dùng chung để dựng và bắn notification.
   Phase 4.2 sẽ gọi lại chính helper này, đừng viết trùng logic.
6. Xin quyền POST_NOTIFICATIONS đúng lúc: KHÔNG hỏi khi mở app. Hỏi sau khi đặt đơn
   thành công (OrderSuccessActivity). Bị từ chối 2 lần thì hiện nút dẫn tới Settings.
7. Xoá token khi logout (xoá document users/{uid}/fcmTokens/{token}).
8. Nối vào dialog_notification_settings.xml đang có: bật/tắt từng loại, lưu vào
   users/{uid}.notificationPrefs.
9. Chạy ./gradlew assembleDebug.

Test thủ công: gửi thử từ Firebase Console → Messaging → Notification composer
(chức năng này free, không cần Functions).

Sau đó DỪNG chờ review.
```

## PROMPT 4.2 — WorkManager theo dõi đơn (thay Functions trigger)

```
PHASE 4.2 — Tự động thông báo khi đơn đổi trạng thái, KHÔNG dùng Cloud Functions.
CHỈ LÀM PHASE NÀY.

Bối cảnh: roadmap gốc dùng Firestore trigger onDocumentUpdated để gửi FCM. Trigger
là Cloud Function → cần Blaze. Thay bằng WorkManager chạy trên chính thiết bị.

Cách hoạt động thay thế:
- WorkManager định kỳ truy vấn Firestore xem đơn của user có đổi trạng thái không.
- Có thay đổi → bắn LOCAL notification (không qua FCM server).
- Người dùng thấy trải nghiệm giống hệt push notification thật.

Việc cần làm:
1. Thêm dependency androidx.work:work-runtime:2.9.1.
2. Tạo workers/OrderStatusWorker.java extends Worker:
   - Đọc lastSeenStatus của từng đơn từ Room hoặc SharedPreferences (chọn
     SharedPreferences cho đơn giản, key = orderId).
   - Query orders where userId == uid and orderStatus in
     [CONFIRMED, SHIPPING, DELIVERED, CANCELLED], giới hạn 20 đơn gần nhất.
   - So sánh với lastSeenStatus, khác → gọi NotificationHelper (đã tạo ở 4.1)
     bắn notification, rồi cập nhật lastSeenStatus.
   - Kiểm tra notificationPrefs.orders trước khi bắn.
   - Ghi bản sao vào collection notifications (phục vụ phase 4.3).
3. Đăng ký PeriodicWorkRequest 15 phút (đây là chu kỳ tối thiểu Android cho phép),
   có Constraints yêu cầu NetworkType.CONNECTED. Đăng ký trong PhoneShopApplication
   bằng enqueueUniquePeriodicWork với ExistingPeriodicWorkPolicy.KEEP.
4. Bổ sung đường nhanh khi app đang mở: đặt SnapshotListener lên orders của user
   trong MainActivity, đổi trạng thái là bắn notification ngay lập tức, không đợi
   15 phút. Nhớ removeListener trong onDestroy tránh leak.
   Chống trùng: cả listener và worker đều ghi qua NotificationHelper, helper kiểm tra
   lastSeenStatus trước khi bắn nên không bắn 2 lần.
5. Thông báo tiếng Việt theo trạng thái:
   CONFIRMED  → "Đơn #{code} đã được xác nhận"
   SHIPPING   → "Đơn #{code} đang được giao"
   DELIVERED  → "Đơn #{code} đã giao thành công. Đánh giá sản phẩm nhé!"
   CANCELLED  → "Đơn #{code} đã bị huỷ"
6. Thông báo khuyến mãi cho admin: KHÔNG viết code gửi hàng loạt (cần server).
   Thay bằng mục hướng dẫn trong màn Admin: nút mở link Firebase Console →
   Notification composer, kèm ghi chú "gửi thủ công qua Console, free".
7. Ghi vào README: vì sao dùng WorkManager thay Functions trigger, và hạn chế
   (trễ tối đa 15 phút khi app đóng — đánh đổi có chủ ý để không tốn phí).
8. Chạy ./gradlew assembleDebug.

Sau đó DỪNG chờ review.
```

## PROMPT 4.3 — Trung tâm thông báo + timeline đơn

```
PHASE 4.3 — Trung tâm thông báo in-app và timeline trạng thái đơn.
CHỈ LÀM PHASE NÀY. Không có phần nào tốn phí.

Việc cần làm:
1. Tạo NotificationCenterActivity:
   - RecyclerView đọc collection notifications của user, orderBy createdAt desc,
     phân trang 20 item.
   - Chưa đọc: nền nhấn + chấm tròn. Bấm vào → đánh dấu đã đọc + deep link.
   - Swipe để xoá (dùng lại ui/favorites/SwipeToDeleteCallback.java).
   - Nút "Đánh dấu tất cả đã đọc".
   - Empty state có hình minh hoạ.
2. Firestore rules cho notifications: owner read/write chính mình (vì client tự ghi
   ở phase 4.2, không còn server ghi hộ).
3. Icon chuông + badge số chưa đọc trên toolbar HomeFragment, cập nhật realtime bằng
   snapshot listener. Remove listener trong onDestroyView.
4. Timeline trạng thái trong OrderDetailActivity:
   - Đọc từ statusHistory có sẵn trong models/Order.java.
   - Dạng dọc: chấm tròn + đường nối, mốc đã qua tô đậm, mốc hiện tại có hiệu ứng
     pulse, mốc tương lai màu xám.
   - Mỗi mốc kèm thời gian "HH:mm dd/MM/yyyy".
5. Đăng ký deep link cho OrderDetailActivity trong AndroidManifest để notification
   mở đúng màn kể cả khi app đóng.
6. Chạy ./gradlew assembleDebug.

Sau đó DỪNG chờ review.
```

---

# GIAI ĐOẠN 5 — THANH TOÁN (mô phỏng, không tốn phí)

> **Đã cắt khỏi roadmap gốc:** tích hợp VNPay/MoMo thật. Lý do: ký HMAC-SHA512 cần secret key đặt ở server, IPN webhook cần URL public — cả hai đều là Cloud Function → Blaze plan.
>
> **Thay bằng:** VietQR sinh offline (chuẩn công khai, không cần API, không cần đăng ký) + màn hình mô phỏng cổng thanh toán + admin xác nhận thủ công. Đây cũng đúng cách nhiều shop nhỏ ở Việt Nam vận hành thật.

## PROMPT 5.1 — Payment state machine

```
PHASE 5.1 — Thiết kế state machine thanh toán. CHỈ LÀM PHASE NÀY.

Việc cần làm:
1. Mở rộng models/PaymentStatus.java:
   UNPAID → PENDING → PAID
                    → FAILED
                    → CANCELLED
   PAID   → REFUND_PENDING → REFUNDED
   Javadoc mô tả rõ điều kiện chuyển mỗi trạng thái.
   LƯU Ý: phase 2.2 hiện dùng PENDING làm trạng thái khởi tạo vì enum chưa có UNPAID.
   Sau khi thêm UNPAID, sửa lại chỗ tạo đơn cho đúng ngữ nghĩa.
2. models/PaymentMethod.java hiện đã có COD, BANK_TRANSFER, EWALLET.
   KHÔNG thêm enum mới trùng nghĩa. Thay vào đó:
   - BANK_TRANSFER: giữ nguyên tên, nâng cấp thành luồng VietQR ở phase 5.2/5.3.
     Chỉ cập nhật displayName thành "Chuyển khoản VietQR".
   - EWALLET: đổi displayName thành "Ví điện tử (mô phỏng)", dùng cho cổng mô phỏng.
   KHÔNG thêm VNPAY/MOMO vì không tích hợp thật — để tên giả sẽ gây hiểu nhầm khi
   người khác đọc code.
3. Mở rộng models/PaymentInfo.java: transactionRef, paidAt, confirmedByAdminUid,
   note, proofImageUrl (URL ảnh chuyển khoản người dùng dán vào — dùng lại
   data/image/ProductImageSource đã có sẵn từ phase 3.1).
4. Tạo collection payment_transactions:
   { orderId, uid, method, amountVnd, status, transactionRef, note,
     confirmedByAdminUid, createdAt, confirmedAt }
5. Tạo utils/PaymentStateMachine.java: canTransition(from, to) chặn chuyển trạng thái
   không hợp lệ (ví dụ FAILED → PAID). Kèm unit test đầy đủ cặp hợp lệ/không hợp lệ.
6. Firestore rules: payment_transactions — user read của mình, create được với
   status PENDING; chỉ admin update sang PAID/FAILED.
7. Chạy ./gradlew assembleDebug.

Sau đó DỪNG chờ review.
```

## PROMPT 5.2 — Sinh mã VietQR offline

```
PHASE 5.2 — Sinh mã VietQR chuyển khoản, hoàn toàn offline. CHỈ LÀM PHASE NÀY.

Bối cảnh: VietQR theo chuẩn EMVCo, cấu trúc mã là chuẩn công khai — sinh được ngay
trên thiết bị bằng thư viện QR, KHÔNG cần gọi API nào, KHÔNG cần đăng ký dịch vụ,
KHÔNG tốn phí. Mã sinh ra quét bằng app ngân hàng thật vẫn ra đúng thông tin.

Việc cần làm:
1. Thêm dependency com.google.zxing:core:3.5.3 (thư viện QR, miễn phí, Apache 2.0).
2. Tạo utils/VietQrGenerator.java:
   - build(bankBin, accountNumber, amountVnd, description) → chuỗi EMVCo.
   - Cấu trúc TLV theo chuẩn EMVCo: payload format indicator, point of initiation,
     merchant account info (GUID A000000727 của NAPAS), transaction currency 704,
     transaction amount, country code VN, additional data (nội dung chuyển khoản).
   - Tính CRC-16/CCITT-FALSE ở cuối chuỗi — làm sai bước này thì app ngân hàng báo
     mã không hợp lệ.
   - Viết unit test đối chiếu CRC với ít nhất 2 chuỗi mẫu.
3. Tạo utils/QrBitmapUtils.java: chuỗi EMVCo → Bitmap bằng ZXing QRCodeWriter,
   kích thước 512x512, margin 1.
4. Cấu hình tài khoản nhận tiền đọc từ document config/bank_account:
   { bankBin, bankName, accountNumber, accountName }
   Admin sửa được trong màn Quản trị. KHÔNG hardcode số tài khoản trong code.
5. Nội dung chuyển khoản tự sinh theo mẫu: "PHONESHOP {orderCode}" — đây là khoá để
   admin đối soát ở phase 5.4.
6. Chạy ./gradlew assembleDebug.

Ghi chú: phase này chỉ làm phần sinh mã. Màn hình hiển thị ở phase 5.3.

Sau đó DỪNG chờ review.
```

## PROMPT 5.3 — Màn hình thanh toán

```
PHASE 5.3 — Màn hình thanh toán: VietQR và cổng mô phỏng. CHỈ LÀM PHASE NÀY.

Việc cần làm:

1. Tạo PaymentActivity, nhận orderId, rẽ nhánh theo paymentMethod:

   a) BANK_TRANSFER — chuyển khoản VietQR:
      - Hiện QR sinh từ VietQrGenerator, kèm thông tin text để user tự nhập tay
        (tên ngân hàng, số TK, chủ TK, số tiền, nội dung CK).
      - Nút "Sao chép số tài khoản" và "Sao chép nội dung".
      - Nút "Lưu ảnh QR về máy" (lưu vào MediaStore, không cần quyền ở API 31+).
      - Đếm ngược 15 phút, hết giờ chuyển paymentStatus sang CANCELLED.
      - Nút "Tôi đã chuyển khoản" → cho user dán URL ảnh chụp màn hình chuyển khoản.
        Dùng lại data/image/ProductImageSource + UrlImageSource ĐÃ CÓ từ phase 3.1
        (tham khảo cách ui/admin/ProductImagePickerController.java gọi nó).
        Tạo payment_transactions với status PENDING, sang màn chờ xác nhận.

   b) EWALLET — cổng thanh toán mô phỏng:
      - Tạo SimulatedGatewayActivity giao diện giống cổng thanh toán thật:
        chọn ngân hàng (danh sách logo tĩnh trong drawable), nhập số thẻ giả
        (validate Luhn), nhập OTP 6 số (chấp nhận bất kỳ mã nào là 000000).
      - Banner đỏ cố định trên đầu màn: "CHẾ ĐỘ MÔ PHỎNG — Không có giao dịch thật".
        Banner này BẮT BUỘC, không được ẩn. Đây là ranh giới trung thực của demo.
      - Delay giả lập 2 giây rồi trả kết quả. Có nút ẩn để chọn kết quả
        Thành công/Thất bại phục vụ demo cả 2 nhánh.
      - Thành công → cập nhật paymentStatus = PAID, orderStatus = CONFIRMED
        trong một transaction, qua PaymentStateMachine.

2. Tạo PaymentPendingActivity — màn chờ xác nhận cho nhánh BANK_TRANSFER:
   - SnapshotListener lên orders/{orderId}.paymentInfo.status.
   - PAID → OrderSuccessActivity.
   - FAILED → hiện lý do + nút Thử lại.
   - Vẫn PENDING → hiện "Đang chờ shop xác nhận, thường trong vài giờ" + nút về
     màn đơn hàng. Không bắt user ngồi chờ.

3. CheckoutActivity: hiện đủ 3 lựa chọn COD / BANK_TRANSFER / EWALLET,
   mỗi lựa chọn có mô tả ngắn một dòng.

4. Chạy ./gradlew assembleDebug.

Sau đó DỪNG chờ review.
```

## PROMPT 5.4 — Admin đối soát thanh toán

```
PHASE 5.4 — Màn hình admin đối soát và xác nhận thanh toán. CHỈ LÀM PHASE NÀY.

Bối cảnh: roadmap gốc dùng IPN webhook để tự động xác nhận — webhook là HTTPS
Cloud Function, cần Blaze. Thay bằng admin xác nhận thủ công. Đây cũng là cách
nhiều shop nhỏ vận hành thật, không phải giải pháp chống chế.

Việc cần làm:
1. Tab "Thanh toán" trong AdminFragment:
   - Danh sách payment_transactions status = PENDING, sắp xếp cũ nhất trước.
   - Mỗi item: mã đơn, số tiền, thời gian, nội dung CK dự kiến, ảnh chứng từ user
     đã dán (nếu có, hiển thị bằng Glide, bấm xem fullscreen).
   - Nút "Xác nhận đã nhận tiền" và "Từ chối" kèm ô ghi lý do.
2. Xác nhận → transaction cập nhật đồng thời:
   payment_transactions.status = PAID, confirmedByAdminUid, confirmedAt
   orders.paymentInfo.status = PAID
   orders.orderStatus = CONFIRMED (nếu đang PENDING)
   Đi qua PaymentStateMachine.canTransition, chặn chuyển sai.
3. Từ chối → status = FAILED, hoàn lại stockQuantity trong cùng transaction,
   ghi lý do vào note. User nhận notification qua cơ chế phase 4.2.
4. Bộ lọc theo khoảng ngày + ô tìm theo mã đơn.
5. Cảnh báo quá hạn: giao dịch PENDING quá 24 giờ hiện badge cam, quá 72 giờ hiện
   badge đỏ, đưa lên đầu danh sách.
6. Ghi mọi thao tác xác nhận/từ chối vào collection audit_log:
   { action, adminUid, orderId, amountVnd, note, createdAt }
7. Firestore rules cho audit_log: admin read, write chỉ tạo mới, không sửa không xoá.
8. Chạy ./gradlew assembleDebug.

Sau đó DỪNG chờ review.
```

---

# GIAI ĐOẠN 6 — UI/UX & HIỆU NĂNG

> Toàn bộ giai đoạn này không đụng gì tới dịch vụ tính phí. Giữ nguyên như roadmap gốc.

## PROMPT 6.1 — Phân trang + loading state

```
PHASE 6.1 — Phân trang sản phẩm và chuẩn hoá trạng thái tải. CHỈ LÀM PHASE NÀY.

Vấn đề: ProductData.java load toàn bộ collection PhoneDB một lần rồi cache 1 phút.
Ngoài chậm, còn ăn read quota — Spark plan chỉ có 50.000 lượt đọc/ngày.

Việc cần làm:
1. Chuyển ProductData/ProductManager sang phân trang Firestore:
   - Trang đầu limit(20), trang sau startAfter(lastVisibleDocument).
   - Giữ DocumentSnapshot cuối, không dùng offset.
2. Infinite scroll cho HomeFragment và DashboardFragment (OnScrollListener, load khi
   còn 5 item cuối).
3. Bật Firestore offline persistence (setPersistenceEnabled(true)) — vừa chạy được
   khi mất mạng, vừa giảm mạnh số lượt đọc tính vào quota.
4. Tạo utils/UiState.java: Loading / Success<T> / Empty / Error. Áp dụng cho
   HomeViewModel, DashboardViewModel.
5. Skeleton loading: item_product_skeleton.xml với shimmer
   (com.facebook.shimmer:shimmer:0.5.0), thay cho ProgressBar.
6. Empty và error state dùng chung layout_state_view.xml: icon + tiêu đề + mô tả +
   nút hành động.
7. Mất mạng: kiểm tra ConnectivityManager, hiện banner thay vì danh sách trắng.
8. Chạy ./gradlew assembleDebug.

Sau đó DỪNG chờ review.
```

## PROMPT 6.2 — Dark mode

```
PHASE 6.2 — Dark mode. CHỈ LÀM PHASE NÀY.

Việc cần làm:
1. Chuyển theme sang Theme.Material3.DayNight.NoActionBar.
2. Tạo semantic token trong res/values/colors.xml và res/values-night/colors.xml:
   surface, surfaceVariant, onSurface, onSurfaceVariant, outline, primary, onPrimary,
   error, success, warning.
   KHÔNG dùng #000000 và #FFFFFF thuần — dùng #0A0A0B cho nền tối, #FAFAFA cho nền
   sáng.
3. Rà soát toàn bộ layout, thay mọi màu hardcode bằng token. Liệt kê file đã sửa.
4. Kiểm tra contrast đạt WCAG AA (>= 4.5:1 chữ thường, >= 3:1 chữ lớn) ở CẢ HAI
   chế độ. Báo cáo chỗ chưa đạt.
5. Mục chọn chế độ trong ProfileFragment: Sáng / Tối / Theo hệ thống, lưu vào
   PreferencesManager, áp dụng bằng AppCompatDelegate.setDefaultNightMode().
6. Chỗ dễ sót: status bar, navigation bar, Toolbar, BottomNavigationView, Dialog,
   Snackbar, ripple, divider, icon tint, và màn SimulatedGatewayActivity ở phase 5.3.
7. Chạy ./gradlew assembleDebug.

Sau đó DỪNG chờ review.
```

## PROMPT 6.3 — Search nâng cao

```
PHASE 6.3 — Nâng cấp tìm kiếm. CHỈ LÀM PHASE NÀY.

Việc cần làm:
1. Lịch sử tìm kiếm: 10 từ khoá gần nhất lưu PreferencesManager (local, không tốn
   read quota). Hiện dạng chip khi ô tìm trống, xoá từng mục và xoá tất cả.
2. Debounce 300ms, huỷ request cũ khi gõ tiếp.
3. Từ khoá phổ biến đọc từ document config/trending_keywords (1 document, 1 lượt đọc).
4. Nối dialog_filter.xml vào SearchActivity:
   - Khoảng giá RangeSlider, thương hiệu chip multi-select, đánh giá tối thiểu,
     còn hàng/hết hàng.
   - Sắp xếp: Liên quan / Giá tăng / Giá giảm / Mới nhất / Bán chạy.
   - Badge số filter đang áp dụng, nút "Xoá bộ lọc".
5. Chuẩn hoá tiếng Việt: tạo utils/VietnameseTextUtils.java dùng java.text.Normalizer
   bỏ dấu cả từ khoá lẫn tên sản phẩm, để "dien thoai" khớp "điện thoại".
6. Highlight phần khớp bằng SpannableString.
7. Empty state khi không có kết quả: gợi ý 4 sản phẩm phổ biến.
8. Chạy ./gradlew assembleDebug.

Sau đó DỪNG chờ review.
```

---

# GIAI ĐOẠN 7 — HOÀN THIỆN

## PROMPT 7.1 — R8 + Crashlytics + dọn debug

```
PHASE 7.1 — Hardening bản release. CHỈ LÀM PHASE NÀY.
Crashlytics free không giới hạn trên Spark plan.

Việc cần làm:
1. Bật minifyEnabled true và shrinkResources true cho buildType release.
2. Viết proguard-rules.pro giữ lại: models/** (Firestore deserialization), enum,
   Glide, Gson TypeToken, ZXing.
   Sai bước này thì release crash mà debug vẫn chạy bình thường.
3. Thêm Firebase Crashlytics (plugin + dependency), bật upload mapping file.
4. Dọn code debug:
   - Xoá utils/AuthDebugHelper.java và utils/CartDebugHelper.java sau khi chuyển
     isUserFullyAuthenticated() thành hàm chính thức trong UserManager.
   - Bọc mọi Log.d bằng if (BuildConfig.DEBUG).
   - Xoá nút test healthCheck thêm ở phase 2.1.
5. Kiểm tra không còn secret/URL nội bộ trong BuildConfig hay strings.xml.
6. Chạy ./gradlew assembleRelease, phải pass.

Sau đó DỪNG chờ review.
```

## PROMPT 7.2 — Test

```
PHASE 7.2 — Viết test. CHỈ LÀM PHASE NÀY.
Bỏ phần test Cloud Functions trong roadmap gốc — chuyển sang test LocalOrderService.

Việc cần làm:
1. Unit test (app/src/test/):
   - CurrencyUtilsTest: parse/format các định dạng giá, ca lỗi.
   - VietQrGeneratorTest: CRC-16 đúng với chuỗi mẫu, cấu trúc TLV hợp lệ.
   - PaymentStateMachineTest: mọi cặp chuyển trạng thái hợp lệ và không hợp lệ.
   - VietnameseTextUtilsTest: bỏ dấu.
   - Logic tính tổng đơn: subtotal, ship, giảm giá, làm tròn.
2. Test LocalOrderService bằng firebase-firestore emulator + Robolectric,
   hoặc mock FirebaseFirestore nếu emulator quá phức tạp:
   - Đặt hàng thành công.
   - Hết hàng → báo lỗi, không tạo đơn.
   - Voucher hết hạn / chưa đủ đơn tối thiểu.
   - Huỷ đơn hoàn lại đúng số lượng tồn.
3. Instrumented test (app/src/androidTest/) bằng Espresso cho luồng chính:
   Đăng nhập → mở sản phẩm → chọn variant → thêm giỏ → checkout COD → màn thành công.
4. Thêm task Gradle chạy toàn bộ test, ghi hướng dẫn vào README.

Sau đó DỪNG chờ review.
```

## PROMPT 7.3 — Build APK demo + tài liệu đồ án

```
PHASE 7.3 — Đóng gói và tài liệu. CHỈ LÀM PHASE NÀY.
Bỏ toàn bộ phần phát hành Google Play trong roadmap gốc (phí 25 USD, không cần cho
đồ án cá nhân).

Việc cần làm:
1. Signing config đọc từ keystore.properties (không commit, tạo file .template,
   thêm vào .gitignore). Tạo keystore debug dùng chung cho demo.
2. Đánh giá lại minSdk: hiện 31 (Android 12). Rà soát API nào buộc phải để 31,
   báo cáo có hạ xuống 26 được không và cần sửa gì. Hạ được thì chạy trên nhiều
   máy hơn khi demo.
3. versionCode/versionName tự tăng theo git tag.
4. App icon adaptive đầy đủ density, splash screen dùng
   androidx.core:core-splashscreen.
5. Bật Firebase App Check với Play Integrity (free trên Spark) — chặn request từ
   client giả mạo. Có ý nghĩa vì phase 4.0 đã cho client ghi thẳng Firestore.
6. Viết TAI-LIEU-DO-AN.md:
   - Sơ đồ kiến trúc (Mermaid): client, Firestore, các lớp abstraction.
   - Bảng chức năng đã làm, đối chiếu với app thương mại thật.
   - Mục "Đánh đổi kỹ thuật": vì sao client-side thay vì Cloud Functions, vì sao
     mô phỏng thanh toán thay vì tích hợp thật, giới hạn 15 phút của WorkManager.
     Viết trung thực — người chấm đánh giá cao việc biết rõ giới hạn của mình.
   - Hướng dẫn chạy: clone, thêm google-services.json, build.
   - Danh sách tài khoản demo (admin/user) để người chấm đăng nhập thử.
7. Build APK release, đặt vào thư mục release/ (thêm vào .gitignore, không commit
   file APK).

Sau đó DỪNG chờ review.
```

---

# GIAI ĐOẠN 8 — CHỨC NĂNG BỔ SUNG (tuỳ chọn, đều free)

> Bù lại phần giá trị mất đi khi cắt VNPay và FCM server. Chọn làm cái nào tuỳ thời gian còn lại.

## PROMPT 8.1 — Đăng nhập Google

```
PHASE 8.1 — Đăng nhập bằng Google. CHỈ LÀM PHASE NÀY.
Firebase Auth free tới 50.000 MAU, Google provider không tính phí.

Việc cần làm:
1. Thêm dependency androidx.credentials + googleid (Credential Manager API — cách
   làm hiện hành, KHÔNG dùng GoogleSignInClient đã deprecated).
2. Bật Google provider trong Firebase Console, lấy Web client ID.
3. Thêm nút "Tiếp tục với Google" vào LoginActivity và RegisterActivity.
4. Sau khi đăng nhập lần đầu: tạo document users/{uid} với role = "user",
   lấy displayName và photoUrl từ Google.
5. Xử lý ca email đã tồn tại với password provider: dùng linkWithCredential thay vì
   báo lỗi trùng tài khoản.
6. Chạy ./gradlew assembleDebug.

Sau đó DỪNG chờ review.
```

## PROMPT 8.2 — So sánh sản phẩm

```
PHASE 8.2 — So sánh sản phẩm. CHỈ LÀM PHASE NÀY. Không tốn phí.

Việc cần làm:
1. Nút "So sánh" trên item sản phẩm và màn chi tiết, tối đa 3 sản phẩm.
2. Danh sách so sánh lưu local (PreferencesManager), không cần Firestore.
3. Thanh nổi dưới màn hình hiện số sản phẩm đang chọn + nút "So sánh ngay".
4. CompareActivity: bảng ngang, cột đầu là tên thuộc tính, mỗi sản phẩm một cột.
   Thuộc tính so sánh: ảnh, tên, giá, thương hiệu, các trường trong specs, đánh giá
   trung bình, tình trạng kho.
5. Highlight ô có giá trị tốt nhất mỗi hàng (giá thấp nhất, rating cao nhất).
6. Vuốt ngang khi quá 2 sản phẩm, cột thuộc tính ghim cố định bên trái.
7. Chạy ./gradlew assembleDebug.

Sau đó DỪNG chờ review.
```

## PROMPT 8.3 — Chat hỗ trợ realtime

```
PHASE 8.3 — Chat hỗ trợ giữa khách và admin. CHỈ LÀM PHASE NÀY.
Dùng Firestore snapshot listener, không cần server, không tốn phí.

Việc cần làm:
1. Collection conversations/{uid} với sub-collection messages:
   { senderId, senderRole, text, imageUrl, createdAt, isRead }
2. ChatActivity phía khách: bong bóng chat 2 màu, gửi text và URL ảnh,
   auto scroll, hiện "Đã xem".
3. Tab "Tin nhắn" trong AdminFragment: danh sách hội thoại, badge số chưa đọc,
   sắp xếp theo tin mới nhất.
4. Nút chat nổi (FAB) ở HomeFragment và ProductDetailActivity. Từ màn sản phẩm thì
   tin nhắn đầu tự động đính kèm tên + link sản phẩm.
5. Firestore rules: conversations/{uid} — owner và admin read/write, người khác deny.
6. Cảnh báo quota: mỗi tin nhắn là 1 write. Giới hạn 50 tin/ngày/user để không cháy
   quota 20.000 write/ngày của Spark plan.
7. Chạy ./gradlew assembleDebug.

Sau đó DỪNG chờ review.
```

## PROMPT 8.4 — Gợi ý sản phẩm

```
PHASE 8.4 — Gợi ý sản phẩm cá nhân hoá. CHỈ LÀM PHASE NÀY.
Tính toàn bộ trên thiết bị, không cần ML server, không tốn phí.

Việc cần làm:
1. Ghi lại hành vi vào local (Room hoặc SharedPreferences): sản phẩm đã xem,
   danh mục đã xem, khoảng giá đã xem, sản phẩm đã mua.
   KHÔNG ghi lên Firestore — vừa tốn write quota vừa là dữ liệu cá nhân.
2. Tạo utils/RecommendationEngine.java, chấm điểm theo trọng số:
   - Cùng danh mục với sản phẩm xem nhiều nhất: +3
   - Trong khoảng giá thường xem (±30%): +2
   - Cùng thương hiệu đã mua: +2
   - Rating >= 4.0: +1
   - Đã xem rồi: -5 (tránh gợi ý lại)
   - Hết hàng: loại bỏ
3. Section "Gợi ý cho bạn" ở HomeFragment, hiện 10 sản phẩm điểm cao nhất.
   User mới chưa có lịch sử → hiện sản phẩm bán chạy thay thế.
4. Section "Sản phẩm tương tự" cuối ProductDetailActivity.
5. Section "Đã xem gần đây" ở HomeFragment, tối đa 10, có nút xoá lịch sử.
6. Chạy ./gradlew assembleDebug.

Sau đó DỪNG chờ review.
```

## PROMPT 8.5 — Đa ngôn ngữ

```
PHASE 8.5 — Hỗ trợ tiếng Việt và tiếng Anh. CHỈ LÀM PHASE NÀY.

Việc cần làm:
1. Rà soát toàn bộ layout và code, đưa mọi chuỗi hiển thị còn hardcode vào
   res/values/strings.xml. Báo cáo số chuỗi đã chuyển.
2. Tạo res/values-en/strings.xml dịch đầy đủ sang tiếng Anh.
3. Dùng AppCompatDelegate.setApplicationLocales() (per-app language, cách làm hiện
   hành từ API 33, có backport qua AppCompat cho API thấp hơn).
4. Tạo res/xml/locales_config.xml và khai báo android:localeConfig trong manifest.
5. Mục chọn ngôn ngữ trong ProfileFragment: Tiếng Việt / English / Theo hệ thống.
6. Định dạng theo locale: tiền tệ (CurrencyUtils đã có), ngày giờ, số lượng
   (dùng plurals cho "1 sản phẩm" / "3 sản phẩm").
7. Kiểm tra layout không vỡ khi chuỗi tiếng Anh dài hơn — báo cáo chỗ tràn.
8. Chạy ./gradlew assembleDebug.

Sau đó DỪNG chờ review.
```

---

## D. THỨ TỰ THỰC HIỆN

**Bắt buộc:**
0. **Phase 3.9 trước tất cả** — dọn nợ Phase 3.3 và gỡ phụ thuộc Cloud Scheduler trước khi làm gì thêm.
1. **Phase 4.0 ngay sau đó** — chưa làm thì app chỉ chạy được trên AVD kèm laptop bật emulator.
2. Phase 4.1 trước 4.2 (WorkManager dùng lại `NotificationHelper`).
3. Phase 5.1 trước 5.2, 5.3, 5.4.
4. Phase 5.3 dùng `ProductImageSource` từ Phase 3.1 (đã xong).

**Linh hoạt:** Giai đoạn 6 và 8 độc lập, làm xen kẽ tuỳ ưu tiên demo.

**Nếu thiếu thời gian, thứ tự ưu tiên cắt:** 8.5 → 8.4 → 8.3 → 8.2 → 7.2. Giữ lại bằng mọi giá: 4.0, 4.1, 4.2, 5.1–5.4, 6.1, 6.2.

## E. TỔNG CHI PHÍ

**0 đồng**, hiện tại và về sau. Không dịch vụ nào trong roadmap này cần thẻ tín dụng. Các thư viện dùng thêm (ZXing, WorkManager, Shimmer, MPAndroidChart, Credential Manager) đều mã nguồn mở, miễn phí.

Điểm duy nhất cần theo dõi là **quota Firestore của Spark plan**: 50.000 lượt đọc và 20.000 lượt ghi mỗi ngày. Với đồ án demo thì rất khó chạm tới, nhưng Phase 6.1 (phân trang + offline persistence) và giới hạn tin nhắn ở Phase 8.3 đã tính sẵn phần này. Khi hết quota, Spark plan **ngừng phục vụ tới ngày hôm sau chứ không tính tiền** — không có rủi ro phát sinh hoá đơn.