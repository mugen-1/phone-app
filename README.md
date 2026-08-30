# AppPhoneShop

Ứng dụng Android cho cửa hàng điện thoại, giúp quản lý sản phẩm, đơn hàng và khách hàng.

## Mô tả

AppPhoneShop là một ứng dụng di động Android được phát triển bằng Java và Gradle, sử dụng Firebase để lưu trữ dữ liệu. Ứng dụng cung cấp giao diện thân thiện cho việc quản lý cửa hàng điện thoại, bao gồm các tính năng như đăng nhập, xem sản phẩm, đặt hàng và quản lý kho.

## Yêu cầu hệ thống

- **Android Studio**: Phiên bản Arctic Fox hoặc mới hơn
- **JDK**: Phiên bản 11 hoặc 17
- **Android SDK**: API level 21 trở lên
- **Windows PowerShell**: Để chạy các script tự động

## Cài đặt

1. Clone repository:

   ```bash
   git clone https://github.com/nguyentronglinh045/AppPhoneShop.git
   cd AppPhoneShop
   ```

2. Mở dự án trong Android Studio hoặc sử dụng các script tự động.

## Thiết lập môi trường

File `app/google-services.json` chứa cấu hình Firebase riêng cho từng project và **không được commit vào git** (đã thêm vào `.gitignore`). Để build được project:

1. Vào [Firebase Console](https://console.firebase.google.com/) → chọn project (hoặc tạo project mới).
2. Vào **Project settings** → mục **Your apps** → chọn app Android `com.example.phoneshopapp`.
3. Tải file `google-services.json`.
4. Đặt file vừa tải vào thư mục `app/` (cùng cấp với `build.gradle` của module app), ghi đè lên `app/google-services.json.template` nếu cần — tên file phải là `google-services.json`.
5. Sync lại Gradle và build như bình thường.

## Chạy dự án

Dự án cung cấp các script PowerShell trong thư mục `scripts/` để chạy nhanh chóng:

### 1. Script thông minh (Khuyến nghị)

```powershell
.\scripts\app.ps1
```

- Tự động phát hiện trạng thái emulator
- Nếu emulator chưa chạy: Khởi động đầy đủ (build, install, run)
- Nếu emulator đã chạy: Chỉ build và reload nhanh
- Các tùy chọn:
  - `-Force`: Buộc chạy đầy đủ quy trình
  - `-NoLogs`: Không hiển thị logcat
  - `-KillStale`: Dọn dẹp các tiến trình adb/logcat cũ

### 2. Chạy đầy đủ (Khởi động từ đầu)

```powershell
.\scripts\run-app.ps1
```

- Khởi động emulator
- Build APK
- Cài đặt và chạy ứng dụng
- Hiển thị logcat
- Các tùy chọn:
  - `-NoLogs`: Không hiển thị logcat
  - `-KillStale`: Dọn dẹp tiến trình cũ

### 3. Build và reload nhanh (Khi emulator đã chạy)

```powershell
.\scripts\build-and-reload.ps1
```

- Chỉ build và reload ứng dụng
- Yêu cầu emulator phải đang chạy

## Cấu trúc dự án

```
AppPhoneShop/
├── app/                    # Module chính
│   ├── src/
│   │   ├── main/
│   │   │   ├── java/       # Source code Java
│   │   │   ├── res/        # Resources (layout, drawable, etc.)
│   │   │   └── AndroidManifest.xml
│   │   └── androidTest/    # Unit tests
│   ├── build.gradle        # Build config cho app
│   └── google-services.json # Firebase config
├── scripts/                # PowerShell scripts
│   ├── app.ps1            # Script thông minh
│   ├── run-app.ps1        # Chạy đầy đủ
│   └── build-and-reload.ps1 # Reload nhanh
├── build.gradle           # Root build config
└── settings.gradle        # Project settings
```

## Công nghệ sử dụng

- **Ngôn ngữ**: Java
- **Build tool**: Gradle
- **Database**: Firebase Firestore
- **UI**: XML Layouts với View Binding
- **Architecture**: MVVM (Model-View-ViewModel)

## Phát triển

1. Mở dự án trong Android Studio
2. Đồng bộ Gradle files
3. Chạy trên emulator hoặc thiết bị thật
4. Sử dụng Firebase console để quản lý dữ liệu

## Chạy test

### Unit test — không cần máy thật

```bash
./gradlew testAll
```

Chạy toàn bộ unit test trên JVM, mất vài giây. Báo cáo đọc được ở
`app/build/reports/tests/testDebugUnitTest/index.html`.

Những gì được phủ:

| Lớp test | Phủ cái gì |
|---|---|
| `OrderCoreTest` | Luật tạo và huỷ đơn: kiểm tra đầu vào, thứ tự ưu tiên giá, phí ship theo ngưỡng miễn phí, tổng đơn, tồn kho biến thể, quyền huỷ đơn |
| `VoucherCoreTest` | Toàn bộ 9 điều kiện của mã giảm giá, cách tính tiền giảm, chống dò mã |
| `CurrencyUtilsTest` | Đọc và định dạng tiền VND, các định dạng cũ còn sót trong dữ liệu |
| `VietQrGeneratorTest` | CRC-16 và cấu trúc TLV của mã VietQR |
| `PaymentStateMachineTest` | Mọi cặp chuyển trạng thái thanh toán hợp lệ và không hợp lệ |
| `VietnameseTextUtilsTest` | Bỏ dấu tiếng Việt, giữ nguyên độ dài chuỗi để tô sáng kết quả không lệch |
| `LuhnValidatorTest` | Kiểm tra số thẻ ở cổng thanh toán mô phỏng |

### Test giao diện — cần máy thật hoặc máy ảo đang cắm

`PurchaseFlowTest` đi hết luồng mua hàng: đăng nhập → mở sản phẩm → thêm giỏ →
đặt đơn COD → màn thành công. Nó nói chuyện với Firestore thật nên cần:

- một thiết bị đang cắm, có mạng;
- một tài khoản demo **đã lưu sẵn ít nhất một địa chỉ giao hàng**;
- dữ liệu sản phẩm đã seed bằng `node scripts/seed-products.js --apply`.

```bash
./gradlew connectedDebugAndroidTest   -Pandroid.testInstrumentationRunnerArguments.demoEmail=demo@example.com   -Pandroid.testInstrumentationRunnerArguments.demoPassword=matkhau
```

Mật khẩu truyền bằng tham số dòng lệnh, không viết trong code. Thiếu tham số
thì test tự bỏ qua chứ không báo đỏ.

### Những gì CHƯA được test tự động

`LocalOrderService` — phần ghép nối với Firestore transaction — không có unit
test. Toàn bộ **luật nghiệp vụ** bên trong nó đã nằm ở `OrderCore` và
`VoucherCore` và được test đầy đủ; phần còn lại là đọc/ghi Firestore, muốn test
thì phải dựng Firestore emulator kèm Robolectric. `PurchaseFlowTest` đi qua chính
đường đó trên máy thật nên vẫn có một lớp bảo vệ.

## Kiến trúc và đánh đổi

### Hai bản cài đặt cho tầng đặt hàng

Việc đặt đơn, huỷ đơn và kiểm tra mã giảm giá đi qua interface
[`OrderService`](app/src/main/java/com/example/phoneshopapp/data/order/OrderService.java), có hai bản cài đặt:

| Bản | Chạy ở đâu | Dùng được khi |
|---|---|---|
| [`LocalOrderService`](app/src/main/java/com/example/phoneshopapp/data/order/LocalOrderService.java) | Firestore client SDK, ngay trên máy | **Luôn luôn** — không cần server nào bật |
| [`FunctionsOrderService`](app/src/main/java/com/example/phoneshopapp/data/order/FunctionsOrderService.java) | Cloud Functions | Đã nâng Blaze + deploy, hoặc đang chạy emulator ở máy |

Chọn bản nào do cờ `USE_CLOUD_FUNCTIONS` trong `app/build.gradle` quyết định, lấy qua
[`OrderServiceProvider`](app/src/main/java/com/example/phoneshopapp/data/order/OrderServiceProvider.java). Mặc định `false`.

Màn hình chỉ gọi qua provider nên đổi qua lại không phải sửa gì ở phần giao diện.

**Vì sao mặc định là bản client-side:** Cloud Functions bắt buộc Blaze plan. Ở gói Spark, functions chỉ chạy được trên emulator tại máy, mà địa chỉ `10.0.2.2` là loopback riêng của Android Emulator — trên điện thoại thật không tồn tại. Để mặc định là `FunctionsOrderService` thì app không đặt hàng được ngoài AVD kèm laptop.

**Toàn bộ code Functions vẫn giữ nguyên trong repo.** Đó là phần thể hiện kiến trúc đúng, và là đường nâng cấp có sẵn.

### Đánh đổi khi chạy client-side

Bản `LocalOrderService` port nguyên logic từ `functions/lib/orderCore.js` và `functions/lib/voucherCore.js`, **giữ nguyên nguyên tắc quan trọng nhất: giá luôn được đọc từ Firestore ngay bên trong transaction, không bao giờ lấy từ giỏ hàng phía client.** Con số trên màn thanh toán chỉ là ước tính.

Nhưng vì client tự trừ kho và tự cộng lượt voucher, những chỗ sau **yếu hơn** bản server, đây là nợ kỹ thuật có chủ ý:

- **Tồn kho:** rules chỉ cho user thường ghi đúng nhóm `inventory` và bắt giữ nguyên cờ `isAvailable`, nhưng không kiểm được số lượng trừ có đúng không. Người dùng có kiến thức vẫn tự đặt lại `stockQuantity` được.
- **Voucher:** client phải đọc được document mã để kiểm tra. Rules chỉ cho `get` theo đúng mã đã biết, **không cho `list`** — không lấy được danh sách mã, nhưng vẫn dò được từng mã một.
- **Chống dò mã:** bộ đếm `rate_limits/{uid}` phía server được thay bằng đếm trong `PreferencesManager` (10 lần/10 phút). Xoá dữ liệu app là reset được.
- **Transaction hẹp hơn:** client SDK không chạy được query bên trong transaction, nên giỏ hàng và số đơn đã đặt phải đọc TRƯỚC khi mở transaction — hai dữ liệu đó không nằm trong phạm vi nguyên tử.

Phần **chặn oversell vẫn chắc**: client SDK có transaction thật, hai người đặt cùng lúc thì một người bị `ABORTED` và phải thử lại.

### Thông báo đơn hàng chạy bằng WorkManager, không dùng Firestore trigger

Cách làm thông thường là một Cloud Function `onDocumentUpdated` bám vào `orders`: admin đổi trạng thái, function bắn FCM tới thiết bị của khách. Trigger là Cloud Function nên bắt buộc Blaze plan — project giữ Spark nên không dùng được.

Thay bằng hai đường, cả hai đều chạy trên chính thiết bị và đều đi qua `OrderStatusNotifier`:

| Đường | Khi nào | Độ trễ |
|---|---|---|
| `OrderStatusWatcher` — snapshot listener gắn trong `MainActivity` | App đang mở | Tức thì |
| `OrderStatusWorker` — `PeriodicWorkRequest` | App đóng hoặc chạy nền | Tối đa ~15 phút |

Thiết bị định kỳ đọc 20 đơn gần nhất của mình, so với trạng thái đã ghi trong SharedPreferences `order_status_seen`, khác thì bắn local notification. Người dùng nhìn thấy y hệt push thật.

**Hạn chế, chấp nhận có chủ ý:**

- **Trễ tới 15 phút khi app đóng.** 15 phút là chu kỳ ngắn nhất Android cho phép với `PeriodicWorkRequest`, và hệ thống còn được hoãn thêm nếu máy đang tiết kiệm pin hoặc ở Doze. Đây là đánh đổi để không tốn phí hạ tầng.
- **Máy tắt nguồn thì không có thông báo nào.** Không có server đẩy xuống, không chạy thì không biết.
- **Tốn thêm lượt đọc Firestore.** Mỗi lần quét là tối đa 20 lượt đọc cho mỗi thiết bị đang đăng nhập. Với quy mô đồ án thì còn rất xa hạn mức 50k lượt đọc/ngày của Spark.
- **`notifications` do client tự ghi**, nên user tự tạo được thông báo giả cho chính mình. Vô hại vì dữ liệu chỉ hiển thị lại cho đúng người đó.

Lần chạy đầu tiên của mỗi user chỉ ghi nhận hiện trạng mà **không** bắn gì — nếu không, người vừa cài lại app sẽ ăn một loạt thông báo cho các đơn họ đã biết từ lâu.

**Thông báo khuyến mãi hàng loạt** không viết trong app, vì gửi tới nhiều thiết bị cần server gọi FCM Admin SDK. Admin gửi tay qua Firebase Console → Messaging → Notification composer (miễn phí, không giới hạn); nút mở thẳng Console nằm ở góc phải tiêu đề màn Admin.

### Cách bật lại Cloud Functions

1. Nâng project lên Blaze plan.
2. `firebase deploy --only functions`
3. Đổi `buildConfigField "boolean", "USE_CLOUD_FUNCTIONS", "true"` trong `app/build.gradle`.
4. Đổi `ordersServerOnly()` về `true` trong `firestore.rules`, rồi deploy rules.

Làm đúng thứ tự này — deploy rules trước khi functions sống là làm chết chức năng đặt hàng.

## Lỗi đang mở — ưu tiên cao

> Khác với mục "Nợ kỹ thuật đã biết" bên dưới: những thứ ở đây là chức năng **đang
> hỏng**, không phải đánh đổi đã cân nhắc. Sửa trước khi demo.

### Ví điện tử chưa từng thanh toán được — gãy ngay ở client

Chọn "Ví điện tử (mô phỏng)" rồi bấm thanh toán ở cổng giả lập thì **luôn báo lỗi**,
không bao giờ tới được màn thành công. Lỗi nằm ở phía app, chưa kịp đi tới Firestore.

Đường đi hỏng:

1. `SimulatedGatewayActivity` gọi `PaymentRepository.markPaidBySimulatedGateway()`.
2. Hàm này gọi `PaymentStateMachine.requireTransition(EWALLET, UNPAID, PAID)`.
3. `canTransition()` có nhánh: `if (from == UNPAID && to == PAID) return method == COD;`
   → với `EWALLET` trả về `false` → **ném lỗi ngay tại đó**.

Đơn ví điện tử không có đường nào đi qua `PENDING` trước: chỉ màn VietQR mới gọi
`declareTransferred()`, nên lúc bấm thanh toán trạng thái vẫn là `UNPAID`.

Trớ trêu là `firestore.rules` được viết cho đúng luồng mà máy trạng thái đang chặn —
`isSimulatedGatewayPaying()` đòi trạng thái cũ **phải đúng bằng `UNPAID`**. Hai bên
mâu thuẫn ngược nhau, và bên chặt hơn (máy trạng thái) thắng trước.

**Phạm vi:** chỉ nhánh EWALLET. COD và chuyển khoản VietQR không đi qua đường này.

**Chưa sửa.** Sửa được ở một trong hai phía — nới máy trạng thái cho EWALLET đi tắt,
hoặc cho luồng ví đi qua `PENDING` như chuyển khoản — nhưng phải sửa **cùng lúc với
rules**, vì hai bên đang khoá nhau. Ai chạm vào phải đọc cả hai.

**Đang được canh bởi:** `PaymentMethodTripwireTest.mayTrangThaiDangChatHonRules_ewalletCungKhongDuocDiTat()`
— test khoá lại đúng hành vi hiện tại, để việc sửa một bên không đi qua im lặng.

*Phát hiện bằng cách đọc lại đường đi của code khi làm chốt báo động cho rule EWALLET.
Chưa quan sát được lúc chạy thật, vì việc tạo đơn còn đang bị một lỗi rules khác chặn
(xem hai commit sửa rules chưa deploy).*

## Nợ kỹ thuật đã biết

### Ảnh sản phẩm nhập bằng URL, chưa upload từ máy

Admin thêm ảnh sản phẩm bằng cách dán URL ảnh có sẵn trên mạng, không upload trực tiếp từ thiết bị.

**Lý do:** project đang ở Firebase Spark plan. Từ 03/02/2026 Cloud Storage bắt buộc Blaze plan, Spark gọi vào sẽ nhận lỗi 402/403.

**Đã chuẩn bị sẵn để nâng cấp:** toàn bộ giao diện chỉ gọi qua interface
[`ProductImageSource`](app/src/main/java/com/example/phoneshopapp/data/image/ProductImageSource.java),
không gọi thẳng cách lấy ảnh cụ thể. Khi nâng Blaze:

1. Viết `FirebaseImageSource implements ProductImageSource` — tải ảnh từ máy lên Cloud Storage rồi trả về download URL
2. Đổi một dòng trong `ProductsTabFragment`:
   ```java
   private final ProductImageSource imageSource = new UrlImageSource();
   // đổi thành: new FirebaseImageSource()
   ```
3. Viết `storage.rules` và deploy

Phần giao diện — dải ảnh, kéo thả đổi thứ tự, nhãn ảnh bìa, xem toàn màn hình — **không phải sửa gì**.

### Cloud Functions chạy bằng emulator

`FunctionsClient.USE_LOCAL_EMULATOR` đang đặt `true`, Functions chạy ở máy thay vì deploy lên cloud (cũng vì Blaze plan). Xem [CHAY-VA-DEPLOY.md](CHAY-VA-DEPLOY.md).

### Phí ship đọc ở hai thời điểm khác nhau

Màn Thanh toán đọc `config/shipping` **lúc mở màn**, còn transaction đặt hàng
đọc lại chính document đó **lúc bấm đặt**. Admin đổi phí ship đúng trong khe thời
gian giữa hai thời điểm đó thì con số khách vừa nhìn và con số ghi vào đơn sẽ
lệch nhau.

**Chưa đóng.** Đóng hẳn thì phải khoá cấu hình trong lúc đặt hàng, hoặc đọc lại
rồi bắt khách xác nhận số mới — cả hai đều nặng hơn nhiều so với thiệt hại của
một tình huống hiếm. Số do transaction tính **luôn là số được tính tiền**, và màn
"Đặt hàng thành công" hiện đúng số đó, nên khách không bị thu sai — chỉ là con số
xem trước có thể cũ.

Ai sửa phần tính tiền sau này cần biết giới hạn này là **đã cân nhắc**, không
phải sót. Đừng gỡ phần đọc `config/shipping` ở màn Thanh toán để "cho đơn giản":
chính việc ghi cứng 30.000đ ở tầng giao diện đã gây ra lệch trên gần như mọi đơn
trước đây. Phép tính chỉ được nằm ở `OrderCore.calcTotals()`, không nhân bản thêm
một chỗ nào nữa — `CheckoutTotalsTest` sẽ đỏ nếu ai làm thế.

### Dashboard doanh thu gộp số liệu ngay trên thiết bị

Tab **Tổng quan** trong màn Quản trị đọc thẳng collection `orders` theo khoảng ngày đang chọn rồi tính doanh thu, số đơn, tỷ lệ huỷ và top 5 bán chạy ngay trên máy — xem
[`DashboardStatsRepository`](app/src/main/java/com/example/phoneshopapp/data/stats/DashboardStatsRepository.java).
Không cần Cloud Function, không cần chạy script gì trước khi mở.

**Vì sao bỏ tầng gộp sẵn:** bản đầu gộp số liệu mỗi ngày vào bảng `stats_daily` bằng scheduled function. Scheduled function cần Cloud Scheduler, mà Cloud Scheduler bắt buộc Blaze plan — nghĩa là bảng đó không bao giờ có dữ liệu, dashboard sẽ luôn trắng trừ khi nhớ chạy script backfill bằng tay trước mỗi lần demo.

**Đánh đổi có chủ ý:** đọc thẳng `orders` tốn nhiều lượt đọc hơn khi số đơn lớn, và tầng này chặn ở `MAX_ORDERS = 1000` đơn mỗi lần xem (vượt thì báo cho admin biết số liệu đã bị cắt). Ở quy mô đồ án, con số đó không bao giờ chạm tới, còn Spark plan cho 50.000 lượt đọc mỗi ngày. Đúng thứ tự ưu tiên đã chốt trong [CLAUDE.md](CLAUDE.md): **chức năng và giao diện > tối ưu hạ tầng**.

## Giấy phép

Dự án này được phát triển cho mục đích học tập và không sử dụng cho mục đích thương mại.
