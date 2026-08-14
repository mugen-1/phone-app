package com.example.phoneshopapp.data.order;

import androidx.annotation.Nullable;

/**
 * Kết quả kiểm tra mã giảm giá.
 *
 * <p>
 * {@code message} là câu hiển thị thẳng cho người dùng, đã gom nhóm sẵn để không
 * lộ mã nào có thật — xem {@link VoucherCore}. {@code reason} là mã lý do chi
 * tiết, CHỈ dùng để ghi log.
 * </p>
 */
public class VoucherResult {

    private final boolean valid;
    private final String reason;
    private final String message;
    private final long discountVnd;

    public VoucherResult(boolean valid, @Nullable String reason, String message, long discountVnd) {
        this.valid = valid;
        this.reason = reason;
        this.message = message;
        this.discountVnd = discountVnd;
    }

    public boolean isValid() { return valid; }

    /** Mã lý do từ chối, chỉ dùng để log. Null khi hợp lệ. */
    @Nullable
    public String getReason() { return reason; }

    /** Câu hiển thị được cho người dùng. */
    public String getMessage() { return message; }

    /** Số tiền được giảm, 0 khi mã không hợp lệ. */
    public long getDiscountVnd() { return discountVnd; }
}
