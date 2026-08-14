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

### Dashboard doanh thu gộp số liệu ngay trên thiết bị

Tab **Tổng quan** trong màn Quản trị đọc thẳng collection `orders` theo khoảng ngày đang chọn rồi tính doanh thu, số đơn, tỷ lệ huỷ và top 5 bán chạy ngay trên máy — xem
[`DashboardStatsRepository`](app/src/main/java/com/example/phoneshopapp/data/stats/DashboardStatsRepository.java).
Không cần Cloud Function, không cần chạy script gì trước khi mở.

**Vì sao bỏ tầng gộp sẵn:** bản đầu gộp số liệu mỗi ngày vào bảng `stats_daily` bằng scheduled function. Scheduled function cần Cloud Scheduler, mà Cloud Scheduler bắt buộc Blaze plan — nghĩa là bảng đó không bao giờ có dữ liệu, dashboard sẽ luôn trắng trừ khi nhớ chạy script backfill bằng tay trước mỗi lần demo.

**Đánh đổi có chủ ý:** đọc thẳng `orders` tốn nhiều lượt đọc hơn khi số đơn lớn, và tầng này chặn ở `MAX_ORDERS = 1000` đơn mỗi lần xem (vượt thì báo cho admin biết số liệu đã bị cắt). Ở quy mô đồ án, con số đó không bao giờ chạm tới, còn Spark plan cho 50.000 lượt đọc mỗi ngày. Đúng thứ tự ưu tiên đã chốt trong [CLAUDE.md](CLAUDE.md): **chức năng và giao diện > tối ưu hạ tầng**.

## Giấy phép

Dự án này được phát triển cho mục đích học tập và không sử dụng cho mục đích thương mại.
