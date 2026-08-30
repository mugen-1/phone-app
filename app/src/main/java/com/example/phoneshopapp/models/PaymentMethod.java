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

    /**
     * Cách trả tiền này là cổng GIẢ hay tiền thật.
     *
     * <p>
     * <b>ĐỌC KỸ TRƯỚC KHI ĐỔI:</b> {@code firestore.rules} dựa vào đúng ranh giới
     * này. Hàm {@code isSimulatedGatewayPaying()} trong rules cho người mua
     * <b>tự đánh dấu đơn của mình là ĐÃ THANH TOÁN</b>, và chỉ mở cho
     * {@link #EWALLET}. Hiện tại điều đó an toàn vì cổng ví là mô phỏng: số thẻ
     * kiểm bằng Luhn giả, OTP nhận bất kỳ, còn có cả công tắc chọn trước kết quả
     * — rule không cấp thêm quyền gì mà giao diện chưa cho sẵn.
     * </p>
     *
     * <p>
     * Ngày nào {@link #EWALLET} nối vào cổng thanh toán THẬT, rule đó thành lỗ
     * hổng mất tiền thật: khách bấm một nút là đơn tự ghi đã trả. Lúc ấy phải gỡ
     * nhánh tự đánh dấu PAID trong {@code firestore.rules} TRƯỚC.
     * </p>
     *
     * <p>
     * Có {@code PaymentMethodTripwireTest} canh chỗ này: đổi giá trị trả về mà
     * quên rules thì test đỏ ngay kèm hướng dẫn.
     * </p>
     *
     * @return true nếu đây là cổng mô phỏng, không có giao dịch thật
     */
    public boolean isSimulated() {
        return this == EWALLET;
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