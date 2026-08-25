package com.example.phoneshopapp.data.image;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

/**
 * Nguồn cung cấp ảnh sản phẩm cho màn quản trị.
 *
 * <p>
 * Toàn bộ code giao diện chỉ được gọi qua interface này, không gọi thẳng vào
 * implementation cụ thể. Nhờ vậy khi đổi cách lấy ảnh — ví dụ sau này nâng lên
 * Blaze plan rồi viết {@code FirebaseImageSource} tải ảnh từ máy lên Cloud
 * Storage — chỉ cần đổi một dòng khởi tạo, không phải sửa UI.
 * </p>
 *
 * <p>
 * Hiện tại chỉ có {@link UrlImageSource}: người dùng dán URL ảnh có sẵn trên
 * mạng. Project đang ở Spark plan nên chưa dùng được Cloud Storage.
 * </p>
 */
public interface ProductImageSource {

    /** Kết quả của thao tác lấy hoặc xoá ảnh. */
    interface Callback {
        /**
         * Thao tác thành công.
         *
         * @param imageUrl URL ảnh để lưu vào Firestore
         */
        void onSuccess(@NonNull String imageUrl);

        /**
         * Thao tác thất bại hoặc bị người dùng huỷ.
         *
         * @param message thông báo tiếng Việt hiển thị được, null nếu người dùng
         *                chủ động huỷ và không cần báo gì
         */
        void onError(@Nullable String message);
    }

    /**
     * Mở giao diện chọn ảnh từ một Activity.
     *
     * <p>
     * Bản gốc nhận {@link androidx.fragment.app.Fragment} vì chỗ dùng đầu tiên là
     * màn admin sửa sản phẩm. Màn thanh toán ở phase 5.3 là Activity thuần, nên
     * cần thêm cửa vào này — bản cài đặt hiện tại chỉ dùng tới context nên tách
     * ra được mà không phải dựng fragment rỗng chỉ để gọi hàm.
     * </p>
     *
     * @param context  context có cửa sổ để hiện dialog
     * @param callback nơi nhận URL ảnh
     */
    void pickImage(@NonNull android.content.Context context, @NonNull Callback callback);

    /**
     * Mở giao diện chọn ảnh và trả về URL qua callback.
     *
     * @param host     fragment đang mở dialog, dùng để lấy context và
     *                 FragmentManager
     * @param callback nơi nhận URL ảnh
     */
    void pickImage(@NonNull Fragment host, @NonNull Callback callback);

    /**
     * Nguồn này có quản lý vòng đời file ảnh không.
     *
     * <p>
     * {@code false} với nguồn URL — ảnh nằm trên máy chủ của bên khác, gỡ khỏi
     * sản phẩm là xong, không có gì để xoá. {@code true} với nguồn tự lưu trữ
     * như Cloud Storage, khi đó gỡ ảnh cần xoá luôn file để không tích rác.
     * </p>
     *
     * @return true nếu {@link #delete} có tác dụng thật
     */
    boolean supportsDelete();

    /**
     * Xoá file ảnh khỏi nơi lưu trữ.
     *
     * <p>
     * Chỉ gọi khi {@link #supportsDelete()} trả về {@code true}.
     * </p>
     *
     * @param imageUrl URL ảnh cần xoá
     * @param callback nơi nhận kết quả
     */
    void delete(@NonNull String imageUrl, @NonNull Callback callback);
}
