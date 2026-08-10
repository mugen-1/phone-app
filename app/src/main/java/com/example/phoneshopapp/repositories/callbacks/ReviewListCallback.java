package com.example.phoneshopapp.repositories.callbacks;

import com.example.phoneshopapp.models.Review;

/**
 * @deprecated Dùng {@link ListCallback} thay cho interface này.
 *             Giữ lại để code cũ không vỡ; sẽ xoá khi không còn nơi nào dùng.
 */
@Deprecated
public interface ReviewListCallback extends ListCallback<Review> {
    // Không khai báo thêm gì: toàn bộ hợp đồng nằm ở ListCallback
}
