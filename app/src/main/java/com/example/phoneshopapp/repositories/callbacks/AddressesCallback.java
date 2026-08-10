package com.example.phoneshopapp.repositories.callbacks;

import com.example.phoneshopapp.models.Address;

/**
 * @deprecated Dùng {@link ListCallback} thay cho interface này.
 *             Giữ lại để code cũ không vỡ; sẽ xoá khi không còn nơi nào dùng.
 */
@Deprecated
public interface AddressesCallback extends ListCallback<Address> {
    // Không khai báo thêm gì: toàn bộ hợp đồng nằm ở ListCallback
}
