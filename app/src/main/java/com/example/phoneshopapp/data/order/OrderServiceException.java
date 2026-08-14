package com.example.phoneshopapp.data.order;

import androidx.annotation.NonNull;

/**
 * Lỗi nghiệp vụ của tầng đặt hàng, kèm sẵn câu tiếng Việt hiển thị được.
 *
 * <p>
 * Dùng cho những lỗi người dùng cần biết và xử lý được: hết hàng, sai địa chỉ,
 * mã giảm giá không dùng được. Lỗi hạ tầng (mất mạng, Firestore từ chối) thì để
 * nguyên ngoại lệ gốc và đi qua {@link OrderErrors#toUserMessage}.
 * </p>
 */
public class OrderServiceException extends Exception {

    private final String userMessage;

    public OrderServiceException(@NonNull String userMessage) {
        super(userMessage);
        this.userMessage = userMessage;
    }

    /** Câu hiển thị thẳng cho người dùng, đã viết sẵn bằng tiếng Việt. */
    @NonNull
    public String getUserMessage() {
        return userMessage;
    }
}
