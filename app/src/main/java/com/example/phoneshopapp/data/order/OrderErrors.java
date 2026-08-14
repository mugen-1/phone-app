package com.example.phoneshopapp.data.order;

import androidx.annotation.Nullable;

import com.example.phoneshopapp.data.remote.FunctionsClient;
import com.google.firebase.firestore.FirebaseFirestoreException;

/**
 * Đổi ngoại lệ của tầng đặt hàng sang câu tiếng Việt hiển thị được.
 *
 * <p>
 * Màn hình gọi hàm này thay vì tự đoán loại lỗi, nhờ vậy đổi giữa
 * {@link LocalOrderService} và {@link FunctionsOrderService} không phải sửa gì ở
 * phần hiển thị.
 * </p>
 */
public final class OrderErrors {

    private OrderErrors() {
        // Lớp tiện ích, không cho khởi tạo
    }

    /**
     * @param e ngoại lệ bắt được từ Task thất bại
     * @return câu hiển thị được cho người dùng
     */
    public static String toUserMessage(@Nullable Exception e) {
        if (e == null) {
            return "Đã xảy ra lỗi không xác định. Vui lòng thử lại.";
        }

        // Lỗi nghiệp vụ đã có sẵn câu tiếng Việt, dùng thẳng
        if (e instanceof OrderServiceException) {
            return ((OrderServiceException) e).getUserMessage();
        }

        // Task bọc nguyên nhân thật vào cause, phải mở ra mới thấy
        Throwable cause = e.getCause();
        if (cause instanceof OrderServiceException) {
            return ((OrderServiceException) cause).getUserMessage();
        }

        if (e instanceof FirebaseFirestoreException) {
            return fromFirestore((FirebaseFirestoreException) e);
        }
        if (cause instanceof FirebaseFirestoreException) {
            return fromFirestore((FirebaseFirestoreException) cause);
        }

        // Còn lại là lỗi phía Cloud Functions, đã có sẵn bảng dịch
        return FunctionsClient.toVietnameseMessage(e);
    }

    private static String fromFirestore(FirebaseFirestoreException e) {
        switch (e.getCode()) {
            case PERMISSION_DENIED:
                return "Bạn không có quyền thực hiện thao tác này.";
            case UNAUTHENTICATED:
                return "Bạn cần đăng nhập để thực hiện thao tác này.";
            case UNAVAILABLE:
                return "Không kết nối được tới máy chủ. Vui lòng kiểm tra mạng và thử lại.";
            case DEADLINE_EXCEEDED:
                return "Máy chủ phản hồi quá lâu. Vui lòng thử lại.";
            case ABORTED:
                // Transaction hết lượt thử lại vì có người đặt cùng lúc
                return "Có người vừa đặt cùng lúc, vui lòng thử lại.";
            case ALREADY_EXISTS:
                return "Đơn hàng này đã được tạo. Vui lòng kiểm tra mục Đơn hàng của tôi.";
            case NOT_FOUND:
                return "Không tìm thấy dữ liệu yêu cầu.";
            case RESOURCE_EXHAUSTED:
                return "Bạn đã thao tác quá nhiều lần. Vui lòng thử lại sau ít phút.";
            default:
                return "Không thực hiện được thao tác. Vui lòng thử lại.";
        }
    }
}
