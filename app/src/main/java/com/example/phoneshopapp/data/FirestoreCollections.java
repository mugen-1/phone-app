package com.example.phoneshopapp.data;

/**
 * Tên các collection trên Firestore.
 *
 * <p>
 * Gom về một chỗ để tránh gõ sai chuỗi ở rải rác trong code — sai một ký tự là
 * đọc/ghi nhầm collection mà trình biên dịch không bắt được. Mọi chỗ truy cập
 * Firestore phải dùng hằng số ở đây thay vì viết chuỗi trực tiếp.
 * </p>
 *
 * <p>
 * Danh sách này khớp với các collection được khai báo trong
 * {@code firestore.rules} ở thư mục gốc project.
 * </p>
 */
public final class FirestoreCollections {

    /** Sản phẩm. Tên lịch sử viết hoa kiểu CamelCase, không đổi được vì dữ liệu đang nằm ở đây. */
    public static final String PHONES = "PhoneDB";

    /** Biến thể sản phẩm: màu, RAM, dung lượng. */
    public static final String PRODUCT_VARIANTS = "product_variants";

    /** Giỏ hàng, mỗi document là một dòng hàng của một user. */
    public static final String CARTS = "carts";

    /** Đơn hàng. */
    public static final String ORDERS = "orders";

    /** Bộ đếm sinh mã đơn. Client bị chặn hoàn toàn bởi security rules. */
    public static final String ORDER_SEQUENCE = "order_sequence";

    /** Địa chỉ giao hàng của user. */
    public static final String ADDRESSES = "addresses";

    /** Sản phẩm yêu thích. */
    public static final String FAVORITES = "favorites";

    /** Đánh giá sản phẩm. */
    public static final String REVIEWS = "reviews";

    /** Hồ sơ người dùng, chứa field role dùng cho phân quyền. */
    public static final String USERS = "users";

    /** Mã giảm giá. Client chỉ đọc, mọi thao tác ghi đi qua tầng kiểm tra riêng. */
    public static final String VOUCHERS = "vouchers";

    /** Nhật ký điều chỉnh tồn kho. Chỉ admin đọc, client không ghi được. */
    public static final String STOCK_LOGS = "stock_logs";

    /** Bộ đếm chống spam thao tác, ghi bởi tầng server. */
    public static final String RATE_LIMITS = "rate_limits";

    /** Cấu hình chung của shop: phí ship, tài khoản nhận tiền... */
    public static final String CONFIG = "config";

    /**
     * Bản sao các thông báo đã bắn, để dựng trung tâm thông báo in-app.
     *
     * <p>
     * Client tự ghi vào đây (xem {@code OrderStatusNotifier}) vì project không
     * dùng Cloud Functions — không có tầng server nào ghi hộ.
     * </p>
     */
    public static final String NOTIFICATIONS = "notifications";

    /**
     * Nhật ký từng lượt trả tiền cho đơn.
     *
     * <p>
     * Mỗi lần trả là một document, kể cả lượt hỏng rồi trả lại — để admin đối
     * chiếu sao kê ngân hàng còn lần ra được khoản nào ứng với lượt nào.
     * </p>
     */
    public static final String PAYMENT_TRANSACTIONS = "payment_transactions";

    /**
     * Nhật ký thao tác quản trị không thể chối bỏ.
     *
     * <p>
     * Ghi lại ai duyệt hay từ chối khoản tiền nào. Chỉ được thêm mới, rules chặn
     * cả sửa lẫn xoá — nhật ký sửa được thì không còn là bằng chứng nữa.
     * </p>
     */
    public static final String AUDIT_LOG = "audit_log";

    private FirestoreCollections() {
        // Lớp hằng số, không cho khởi tạo
    }
}
