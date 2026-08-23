package com.example.phoneshopapp.models;

/**
 * Cách người mua trả tiền.
 *
 * <p>
 * Cố tình KHÔNG có hằng số VNPAY hay MOMO. Project không tích hợp cổng thật —
 * ký HMAC-SHA512 cần secret đặt ở server và IPN webhook cần URL công khai, cả hai
 * đều là Cloud Function nên phải nâng Blaze. Đặt tên cổng thật vào đây sẽ khiến
 * người đọc code sau này tưởng app có tích hợp thật.
 * </p>
 */
public enum PaymentMethod {

    /** Trả tiền mặt lúc nhận hàng. */
    COD("Thanh toán khi nhận hàng"),

    /**
     * Chuyển khoản bằng mã VietQR sinh ngay trên máy.
     *
     * <p>
     * VietQR theo chuẩn EMVCo công khai nên dựng mã offline được, không gọi API
     * nào và không tốn phí. Luồng đầy đủ làm ở phase 5.2/5.3.
     * </p>
     */
    BANK_TRANSFER("Chuyển khoản VietQR"),

    /**
     * Cổng ví điện tử mô phỏng.
     *
     * <p>
     * Tên hiển thị nói rõ "(mô phỏng)" để người dùng thử app không tưởng đây là
     * ví thật rồi chờ tiền trừ trong tài khoản.
     * </p>
     */
    EWALLET("Ví điện tử (mô phỏng)");

    private final String displayName;

    PaymentMethod(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    @Override
    public String toString() {
        return displayName;
    }

    /**
     * Tra ngược từ tên hiển thị.
     *
     * <p>
     * Firestore lưu tên hằng số ({@code BANK_TRANSFER}) chứ không lưu tên hiển
     * thị, nên đổi chuỗi hiển thị ở trên không làm hỏng dữ liệu đã ghi.
     * </p>
     */
    public static PaymentMethod fromString(String text) {
        for (PaymentMethod method : PaymentMethod.values()) {
            if (method.displayName.equalsIgnoreCase(text)) {
                return method;
            }
        }
        return COD; // Default fallback
    }
}