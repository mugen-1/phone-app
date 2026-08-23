package com.example.phoneshopapp.models;

/**
 * Trạng thái thanh toán của một đơn hàng.
 *
 * <p>
 * Luồng đi hợp lệ giữa các trạng thái do {@code utils/PaymentStateMachine.java}
 * canh, đừng đổi trạng thái bằng {@code setStatus()} trần mà không hỏi nó trước.
 * </p>
 *
 * <pre>
 *   UNPAID ──┬─→ PENDING ──┬─→ PAID ──→ REFUND_PENDING ──→ REFUNDED
 *            │             ├─→ FAILED ──┐                     │
 *            │             └─→ CANCELLED│                     │
 *            ├─→ PAID (COD)             └──→ PENDING (thử lại)│
 *            └─→ CANCELLED                                     │
 *                                    REFUND_PENDING ──→ PAID (từ chối hoàn)
 * </pre>
 *
 * <p>
 * <b>Lưu ý khi đọc dữ liệu cũ:</b> đơn tạo trước phase 5.1 ghi {@code PENDING} làm
 * trạng thái khởi tạo, vì lúc đó enum chưa có {@code UNPAID}. Những đơn đó vẫn đọc
 * được bình thường, chỉ là mang nghĩa "chưa trả" chứ không phải "đang chờ xác nhận".
 * </p>
 */
public enum PaymentStatus {

    /**
     * Chưa trả đồng nào, cũng chưa bắt đầu giao dịch nào.
     *
     * <p>
     * Đây là trạng thái khởi tạo của mọi đơn. Đơn COD nằm ở đây cho tới lúc giao
     * hàng thu tiền xong.
     * </p>
     */
    UNPAID("Chưa thanh toán"),

    /**
     * Đã khởi tạo giao dịch, đang chờ xác nhận.
     *
     * <p>
     * Người mua đã quét VietQR chuyển khoản hoặc đã đi qua cổng mô phỏng, nhưng
     * admin chưa đối chiếu sao kê. Chỉ rời khỏi đây khi có người xác nhận.
     * </p>
     */
    PENDING("Chờ xác nhận thanh toán"),

    /** Tiền đã về. Admin đối chiếu xong, hoặc shipper đã thu tiền mặt. */
    PAID("Đã thanh toán"),

    /**
     * Giao dịch hỏng: quá hạn chuyển khoản, sai số tiền, cổng mô phỏng trả lỗi.
     *
     * <p>
     * KHÔNG đi thẳng sang {@code PAID} được. Muốn trả lại thì phải tạo lượt mới,
     * tức quay về {@code PENDING} — như vậy mỗi lần trả đều có một bản ghi riêng
     * trong {@code payment_transactions} để đối chiếu.
     * </p>
     */
    FAILED("Thanh toán thất bại"),

    /** Người mua huỷ đơn trước khi trả tiền. Trạng thái cuối, không đi đâu nữa. */
    CANCELLED("Đã huỷ thanh toán"),

    /** Đã nhận yêu cầu hoàn tiền, admin chưa chuyển lại. */
    REFUND_PENDING("Chờ hoàn tiền"),

    /** Đã hoàn tiền xong. Trạng thái cuối, không đi đâu nữa. */
    REFUNDED("Đã hoàn tiền");

    private final String displayName;

    PaymentStatus(String displayName) {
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
     * Firestore lưu tên hằng số ({@code UNPAID}) chứ không lưu tên hiển thị, nên
     * đường đọc dữ liệu dùng {@code valueOf()}. Hàm này chỉ để tra chuỗi người
     * dùng thấy trên màn hình.
     * </p>
     */
    public static PaymentStatus fromString(String text) {
        for (PaymentStatus status : PaymentStatus.values()) {
            if (status.displayName.equalsIgnoreCase(text)) {
                return status;
            }
        }
        return UNPAID; // Không khớp thì coi như chưa trả, đây là mặc định an toàn nhất
    }
}
