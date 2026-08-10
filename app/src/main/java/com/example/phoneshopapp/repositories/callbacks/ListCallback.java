package com.example.phoneshopapp.repositories.callbacks;

import java.util.List;

/**
 * Callback cho thao tác trả về một danh sách.
 *
 * <p>
 * Thay cho loạt interface trùng chức năng trước đây (AddressesCallback,
 * AddressListCallback, OrdersCallback, OrderListCallback, ReviewListCallback) —
 * tất cả đều có đúng khuôn "một danh sách hoặc một thông báo lỗi".
 * </p>
 *
 * @param <T> kiểu phần tử trong danh sách trả về
 */
public interface ListCallback<T> {

    /**
     * Thao tác thành công.
     *
     * @param data danh sách kết quả, rỗng nếu không có bản ghi nào
     */
    void onSuccess(List<T> data);

    /**
     * Thao tác thất bại.
     *
     * @param message thông báo lỗi hiển thị được cho người dùng
     */
    void onError(String message);
}
