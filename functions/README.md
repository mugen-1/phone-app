# Cloud Functions — AppPhoneShop

Tầng backend tin cậy cho app. Những việc **không được phép tin client** đều đặt ở đây: trừ tồn kho, validate voucher, ký chữ ký thanh toán, gửi FCM.

---

## ⚠️ Yêu cầu Blaze plan

Cloud Functions **bắt buộc Firebase Blaze plan** (trả theo dùng). Free tier khá rộng nhưng vẫn phải gắn thẻ thanh toán.

- Không nâng lên Blaze thì **không deploy được**, nhưng **vẫn chạy được emulator ở máy local** — đủ để phát triển và test toàn bộ giai đoạn 2.
- Sau khi bật Blaze, nên đặt **budget alert** ngay: Google Cloud Console → Billing → Budgets & alerts.

---

## Cài đặt lần đầu

```powershell
# Firebase CLI (nếu chưa có)
npm install -g firebase-tools
firebase login

# Dependencies của functions
cd functions
npm install
```

Gắn project (chạy ở thư mục gốc, `.firebaserc` nằm trong `.gitignore`):

```powershell
firebase use --add
```

Chọn project `phoneshopapp-4b145`, alias `default`.

---

## Chạy emulator

Từ thư mục gốc project:

```powershell
firebase emulators:start --only functions
```

Muốn chạy kèm Firestore và Auth để test đầy đủ:

```powershell
firebase emulators:start --only functions,firestore,auth
```

Cổng đã khai trong `firebase.json`: functions `5001`, firestore `8080`, auth `9099`, UI `4000`. Mở <http://localhost:4000> để xem giao diện emulator.

### Trỏ app Android vào emulator

Mặc định app gọi thẳng Functions trên cloud. Muốn test với emulator, thêm tạm vào `FunctionsClient` (nhớ gỡ trước khi build release):

```java
functions.useEmulator("10.0.2.2", 5001);
```

`10.0.2.2` là địa chỉ máy host nhìn từ Android emulator. Thiết bị thật thì thay bằng IP LAN của máy tính.

---

## Deploy

```powershell
firebase deploy --only functions
```

Deploy một function cụ thể:

```powershell
firebase deploy --only functions:healthCheck
```

Lần deploy đầu tiên Firebase sẽ hỏi bật một số API của Google Cloud — đồng ý.

---

## Xem log

```powershell
firebase functions:log
firebase functions:log --only healthCheck
```

---

## Lint

`firebase.json` khai `predeploy` chạy lint trước mỗi lần deploy, nên lint fail là deploy dừng.

```powershell
cd functions
npm run lint
```

---

## Region

Toàn bộ functions đặt ở **`asia-southeast1`** (Singapore) qua `setGlobalOptions` trong `index.js` — gần Việt Nam nhất, giảm độ trễ.

**Region phải khớp hai đầu.** Phía Android, `FunctionsClient` gọi `FirebaseFunctions.getInstance("asia-southeast1")`. Nếu một bên đổi region mà bên kia không đổi, mọi lời gọi sẽ trả `NOT_FOUND` — đây là lỗi rất hay gặp và thông báo lỗi không nói rõ nguyên nhân.

---

## Function hiện có

| Tên | Loại | Đăng nhập | Mô tả |
|---|---|---|---|
| `healthCheck` | callable | không cần | Trả `{ ok: true, ts: <epoch millis> }`. Dùng xác nhận đường dây client → server. |

### Test `healthCheck` từ app

Vào tab **Admin** → **nhấn giữ** tiêu đề "Quản lý hệ thống". Toast sẽ hiện `ts` khi thành công, hoặc thông báo lỗi tiếng Việt khi thất bại.

Đây là điểm chạm ẩn tạm thời, sẽ gỡ ở phase 7.1.

### Test bằng shell

```powershell
cd functions
npm run shell
# trong shell:
healthCheck({})
```

---

## Quy ước cho các function sau

- Mọi function đọc/ghi dữ liệu nhạy cảm phải kiểm tra `request.auth` trước tiên.
- Thao tác admin phải đọc `role` từ `users/{uid}` để xác thực, không tin dữ liệu client gửi lên.
- Không bao giờ nhận số tiền từ client — server tự tra giá từ Firestore.
- Secret (`VNP_HASH_SECRET`, `VNP_TMN_CODE`…) đặt bằng Firebase Secret Manager, tuyệt đối không để trong code hay `.env` được commit.
