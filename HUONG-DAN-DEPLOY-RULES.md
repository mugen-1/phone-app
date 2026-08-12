# Hướng dẫn deploy Firestore Security Rules

> Tài liệu này thuộc **Phase 0.2**. Claude Code KHÔNG tự chạy deploy — bạn deploy thủ công sau khi đọc và test xong.

---

## 0. Đọc trước — 3 điều dễ làm hỏng app

### 0.1. Tài khoản admin phải có `role: "admin"` trong Firestore

Rules xác định admin bằng cách đọc `/users/{uid}.role`. Nếu tài khoản admin của bạn chưa có field này trong Firestore (hoặc ghi sai chính tả, ví dụ `Admin`, `ADMIN`), thì **sau khi deploy admin sẽ mất toàn bộ quyền quản lý sản phẩm và đơn hàng**.

Kiểm tra trước khi deploy:

1. Firebase Console → Firestore Database → collection `users`.
2. Tìm document có id đúng bằng UID của tài khoản admin.
3. Xác nhận có field `role` (kiểu string) = `admin` — chữ thường, không dư khoảng trắng.

Rules so sánh phân biệt hoa thường (`== 'admin'`), khác với code Android đang dùng `equalsIgnoreCase`. Nếu dữ liệu đang là `Admin`, hãy sửa lại thành `admin` trong Console.

### 0.2. Cờ `ordersServerOnly()` đã bật `true` từ phase 2.2 — THỨ TỰ DEPLOY RẤT QUAN TRỌNG

Trong `firestore.rules`, đầu file có:

```javascript
function ordersServerOnly() {
  return true;
}
```

Nghĩa là **client bị chặn hoàn toàn create/update trên `orders`**. Đơn hàng chỉ được tạo bởi Cloud Function `createOrder` và huỷ bởi `cancelOrder` — cả hai chạy bằng Admin SDK nên bỏ qua rules.

> ⚠️ **Deploy đúng thứ tự này, không được đảo:**
>
> 1. `firebase deploy --only functions` — đưa `createOrder` + `cancelOrder` lên trước
> 2. Test đặt thử một đơn trên app, xác nhận chạy được
> 3. `firebase deploy --only firestore:rules` — mới khoá client
>
> Deploy rules trước khi có functions = **chức năng đặt hàng chết hoàn toàn**, user bấm Đặt hàng nhận `PERMISSION_DENIED`.

Muốn quay lui tạm thời (ví dụ functions gặp sự cố), đổi cờ về `false` rồi deploy lại rules — client sẽ tự tạo đơn được như trước, nhưng lưu ý lúc đó client tự khai giá nên **không an toàn về tiền**.

### 0.3. Hai ngoại lệ hẹp được mở có chủ đích

`ReviewRepositoryImpl` sau khi tạo đánh giá sẽ ghi thêm từ client:

| Nơi ghi | Field | Rule mở tương ứng |
|---|---|---|
| `orders/{orderId}` | `hasReview`, `reviewId`, `updatedAt` | chủ đơn, chỉ đúng 3 field này |
| `PhoneDB/{productId}` | `averageRating`, `totalReviews` | user đã đăng nhập, chỉ đúng 2 field này |

Nếu đóng hai ngoại lệ này thì luồng đánh giá sản phẩm sẽ hỏng. Đây là đánh đổi tạm thời; giai đoạn sau nên chuyển sang Cloud Function trigger rồi đóng lại.

Rủi ro còn lại của ngoại lệ `PhoneDB`: user đã đăng nhập có thể tự ghi đè `averageRating`/`totalReviews` của bất kỳ sản phẩm nào. Không mất tiền, nhưng làm sai số liệu hiển thị. Chấp nhận tạm ở giai đoạn này.

---

## 1. Tóm tắt rules theo collection

| Collection | Read | Create | Update | Delete |
|---|---|---|---|---|
| `PhoneDB` | công khai | admin | admin, hoặc user đã đăng nhập chỉ sửa `averageRating`/`totalReviews` | admin |
| `product_variants` | công khai | admin | admin | admin |
| `carts` | chủ sở hữu | chủ sở hữu | chủ sở hữu | chủ sở hữu |
| `addresses` | chủ sở hữu | chủ sở hữu | chủ sở hữu | chủ sở hữu |
| `favorites` | chủ sở hữu | chủ sở hữu | chủ sở hữu | chủ sở hữu |
| `orders` | chủ đơn hoặc admin | **không ai** (chỉ Cloud Function) | admin; chủ đơn chỉ 3 field review | **không ai** |
| `order_sequence` | ❌ | ❌ | ❌ | ❌ |
| `reviews` | công khai | user đã mua (đối chiếu `orders/{orderId}.userId`) | tác giả hoặc admin | tác giả hoặc admin |
| `users` | chính chủ hoặc admin | chính chủ, `role` bắt buộc `"user"` | chính chủ, `role` phải giữ nguyên | **không ai** |
| còn lại (kể cả `test`) | ❌ | ❌ | ❌ | ❌ |

Đơn hàng không cho xoá từ client vì là chứng từ — cần huỷ thì đổi `orderStatus` sang `CANCELLED`.

---

## 2. Test ở Rules Playground trước khi deploy

Firebase Console → **Firestore Database** → tab **Rules** → nút **Rules Playground**.

Dán nội dung `firestore.rules` vào ô soạn thảo (chưa bấm Publish), rồi chạy lần lượt các case dưới. Chuẩn bị sẵn 2 UID thật: một user thường (`UID_USER`) và một admin (`UID_ADMIN`).

### Nhóm A — Sản phẩm

| # | Thao tác | Location | Auth | Kỳ vọng |
|---|---|---|---|---|
| A1 | get | `/PhoneDB/product-123` | không đăng nhập | ✅ Allow |
| A2 | create | `/PhoneDB/product-999` | `UID_USER` | ❌ Deny |
| A3 | create | `/PhoneDB/product-999` | `UID_ADMIN` | ✅ Allow |
| A4 | delete | `/PhoneDB/product-123` | `UID_USER` | ❌ Deny |

### Nhóm B — Giỏ hàng / địa chỉ / yêu thích

Dùng `/carts/cart-1` với document giả lập có `userId: "UID_USER"`.

| # | Thao tác | Auth | Kỳ vọng |
|---|---|---|---|
| B1 | get `/carts/cart-1` | `UID_USER` | ✅ Allow |
| B2 | get `/carts/cart-1` | UID khác | ❌ Deny |
| B3 | create `/carts/cart-2` với `userId: "UID_USER"` | `UID_USER` | ✅ Allow |
| B4 | create `/carts/cart-3` với `userId: "UID_KHAC"` | `UID_USER` | ❌ Deny |

Lặp lại tương tự cho `/addresses/...` và `/favorites/...` — cùng một khuôn rule.

### Nhóm C — Đơn hàng

| # | Thao tác | Auth | Kỳ vọng |
|---|---|---|---|
| C1 | get `/orders/ORD_1` (doc có `userId: "UID_USER"`) | `UID_USER` | ✅ Allow |
| C2 | get `/orders/ORD_1` | UID khác | ❌ Deny |
| C3 | get `/orders/ORD_1` | `UID_ADMIN` | ✅ Allow |
| C4 | create `/orders/ORD_2` với `userId: "UID_USER"` | `UID_USER` | ❌ Deny (cờ `ordersServerOnly` = `true`) |
| C5 | delete `/orders/ORD_1` | `UID_ADMIN` | ❌ Deny |
| C6 | get `/order_sequence/counter` | `UID_ADMIN` | ❌ Deny |

> C4 ra Deny là đúng: từ phase 2.2, đơn hàng chỉ được tạo qua Cloud Function `createOrder`.

### Nhóm D — Đánh giá

| # | Thao tác | Auth | Kỳ vọng |
|---|---|---|---|
| D1 | get `/reviews/rv-1` | không đăng nhập | ✅ Allow |
| D2 | create `/reviews/rv-2` với `orderId` trỏ tới đơn của chính mình, `rating: 5` | `UID_USER` | ✅ Allow |
| D3 | create `/reviews/rv-3` với `orderId` trỏ tới đơn của **người khác** | `UID_USER` | ❌ Deny |
| D4 | create `/reviews/rv-4` với `rating: 9` | `UID_USER` | ❌ Deny |
| D5 | create `/reviews/rv-5` với `orderId` không tồn tại | `UID_USER` | ❌ Deny |

Case D2/D3 cần có document `/orders/{orderId}` thật trong database để `get()` trong rules đọc được — Playground đọc dữ liệu thật, không đọc dữ liệu giả lập bạn gõ vào ô document.

### Nhóm E — Hồ sơ người dùng

| # | Thao tác | Auth | Kỳ vọng |
|---|---|---|---|
| E1 | get `/users/UID_USER` | `UID_USER` | ✅ Allow |
| E2 | get `/users/UID_USER` | UID khác | ❌ Deny |
| E3 | create `/users/UID_USER` với `role: "user"` | `UID_USER` | ✅ Allow |
| E4 | create `/users/UID_USER` với `role: "admin"` | `UID_USER` | ❌ Deny — **case quan trọng nhất** |
| E5 | update `/users/UID_USER` đổi `role` thành `"admin"` | `UID_USER` | ❌ Deny |
| E6 | update `/users/UID_USER` đổi `fullName` | `UID_USER` | ✅ Allow |

Nếu E4 hoặc E5 ra Allow thì **dừng lại, không deploy** — bất kỳ user nào cũng tự nâng mình lên admin được.

### Nhóm F — Chặn mặc định

| # | Thao tác | Auth | Kỳ vọng |
|---|---|---|---|
| F1 | create `/test/abc` | `UID_ADMIN` | ❌ Deny |
| F2 | get `/collection_la/abc` | `UID_ADMIN` | ❌ Deny |

---

## 3. Lệnh deploy

### 3.1. Cài và đăng nhập Firebase CLI (chỉ làm lần đầu)

```powershell
npm install -g firebase-tools
firebase login
```

### 3.2. Gắn project

Repo chưa có `.firebaserc` (file này nằm trong `.gitignore`). Chạy trong thư mục gốc project:

```powershell
firebase use --add
```

Chọn project `phoneshopapp-4b145`, đặt alias là `default`.

### 3.3. Deploy rules

```powershell
firebase deploy --only firestore:rules
```

### 3.4. Deploy indexes

```powershell
firebase deploy --only firestore:indexes
```

Index xây xong mất vài phút với dữ liệu nhỏ. Theo dõi ở Console → Firestore → tab **Indexes**, chờ trạng thái chuyển từ *Building* sang *Enabled*.

### 3.5. Deploy cả hai cùng lúc

```powershell
firebase deploy --only firestore
```

### 3.6. Deploy Storage rules (phase 3.1)

```powershell
firebase deploy --only storage
```

`storage.rules` cho **đọc công khai** path `products/` (app phải hiện ảnh khi chưa đăng nhập) và **chỉ admin được ghi**, bắt buộc `contentType` là `image/*` và dung lượng tối đa 5MB.

Storage rules xác định admin bằng `firestore.get()` đọc `/users/{uid}.role` — **dùng chung nguồn phân quyền với `firestore.rules`**, nên mục 0.1 ở đầu tài liệu (role phải là `admin` chữ thường) áp dụng luôn cho Storage.

> ⚠️ Lần đầu dùng Storage phải **bật Cloud Storage** trong Firebase Console → Build → Storage → Get started. Chưa bật thì `firebase deploy --only storage` sẽ báo lỗi bucket không tồn tại.

---

## 4. Về file `firestore.indexes.json`

Chỉ khai báo **2 composite index**, cả hai đều cho collection `reviews`:

| Index | Query nguồn |
|---|---|
| `productId` ASC + `createdAt` DESC | `ReviewRepositoryImpl.getReviewsByProductId()` |
| `userId` ASC + `createdAt` DESC | `ReviewRepositoryImpl.getUserReviews()` |

Hai query này **chắc chắn cần index** — bằng chứng nằm ngay trong code: cả hai đều có sẵn nhánh `addOnFailureListener` bắt lỗi `FAILED_PRECONDITION` rồi chạy lại truy vấn không có `orderBy`. Nghĩa là index đang thiếu và app đang chạy ở chế độ dự phòng (danh sách đánh giá hiển thị sai thứ tự). Deploy index xong thì nhánh fallback không còn được dùng nữa.

### Vì sao các query khác không cần index

Các query còn lại chỉ dùng **nhiều điều kiện bằng (equality)**, không kèm `orderBy` trên field khác:

- `addresses`: `userId` + `isDefault`
- `favorites`: `userId` + `productId`
- `carts`: `userId` + `productId` (+ `variantId`)
- `orders`: chỉ `userId` (sắp xếp làm trong code Java, xem `FirebaseOrderRepository.getUserOrders()`)
- `product_variants`: chỉ `productId`

Firestore phục vụ được nhóm này bằng cách gộp các single-field index có sẵn, không cần composite index. Thực tế app đang chạy được với các query này là bằng chứng.

Nếu sau này gặp lỗi `FAILED_PRECONDITION: The query requires an index`, đừng đoán — log lỗi của Firestore luôn kèm sẵn một URL tạo index đúng. Mở URL đó, tạo index, rồi chạy `firebase firestore:indexes` để lấy JSON và thêm vào file này cho khớp.

---

## 5. Sau khi deploy — checklist kiểm tra trên app thật

Chạy app và thử lần lượt bằng **tài khoản user thường**:

- [ ] Mở app khi chưa đăng nhập, danh sách sản phẩm vẫn hiện
- [ ] Đăng nhập, xem chi tiết sản phẩm và các biến thể
- [ ] Thêm sản phẩm vào giỏ, sửa số lượng, xoá khỏi giỏ
- [ ] Thêm/sửa/xoá địa chỉ, đặt địa chỉ mặc định
- [ ] Thêm/bỏ yêu thích
- [ ] Đặt hàng COD thành công (lỗi permission-denied → functions chưa deploy, xem mục 0.2)
- [ ] Huỷ đơn khi đơn đang "Chờ xác nhận", kiểm tra tồn kho được hoàn lại
- [ ] Xem danh sách đơn của mình, mở chi tiết đơn
- [ ] Đánh giá sản phẩm đã mua, kiểm tra sao trung bình sản phẩm có cập nhật
- [ ] Sửa hồ sơ (tên, số điện thoại)

Bằng **tài khoản admin**:

- [ ] Tab Admin hiện ra
- [ ] Thêm / sửa / xoá sản phẩm
- [ ] Chọn ảnh sản phẩm từ máy, thấy thanh tiến độ rồi ảnh hiện trong dải xem trước
- [ ] Xoá một ảnh khỏi dải xem trước
- [ ] Mở màn chi tiết sản phẩm, vuốt ngang xem nhiều ảnh, chấm chỉ báo đổi theo
- [ ] Quản lý biến thể
- [ ] Xem toàn bộ đơn hàng, đổi trạng thái đơn

Nếu bất kỳ mục nào lỗi `PERMISSION_DENIED`, xem log Android (`adb logcat`) để biết collection và thao tác nào bị chặn, đối chiếu lại bảng ở mục 1.

---

## 6. Cách quay lui khi deploy sai

Firebase Console → Firestore → tab **Rules** → **Version history**. Chọn phiên bản trước rồi bấm khôi phục. Rules có lịch sử phiên bản nên việc quay lui rất nhanh — nhưng vẫn nên test kỹ ở Playground trước để không phải dùng đến.
