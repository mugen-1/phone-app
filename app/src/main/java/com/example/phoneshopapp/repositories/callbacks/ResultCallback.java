package com.example.phoneshopapp.repositories.callbacks;

/**
 * Callback cho thao tác trả về một đối tượng.
 *
 * <p>
 * Thay cho loạt interface trùng chức năng trước đây (AddressCallback,
 * OrderCallback, OrderCreationCallback, PaymentCallback, ReviewCallback) —
 * tất cả đều có đúng khuôn "một kết quả hoặc một thông báo lỗi".
 * </p>
 *
 * @param <T> kiểu dữ liệu trả về khi thành công
 */
public interface ResultCallback<T> {

    /**
     * Thao tác thành công.
     *
     * @param data kết quả trả về
     */
    void onSuccess(T data);

    /**
     * Thao tác thất bại.
     *
     * @param message thông báo lỗi hiển thị được cho người dùng
     */
    void onError(String message);
}
