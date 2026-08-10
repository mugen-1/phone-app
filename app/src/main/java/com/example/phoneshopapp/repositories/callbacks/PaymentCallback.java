package com.example.phoneshopapp.repositories.callbacks;

import com.example.phoneshopapp.models.PaymentInfo;

/**
 * @deprecated Dùng {@link ResultCallback} thay cho interface này.
 *             Giữ lại để code cũ không vỡ; sẽ xoá khi không còn nơi nào dùng.
 */
@Deprecated
public interface PaymentCallback extends ResultCallback<PaymentInfo> {
    // Không khai báo thêm gì: toàn bộ hợp đồng nằm ở ResultCallback
}
