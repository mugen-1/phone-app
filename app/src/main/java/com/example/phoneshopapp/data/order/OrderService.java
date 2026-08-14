package com.example.phoneshopapp.data.order;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.phoneshopapp.models.CartItem;
import com.google.android.gms.tasks.Task;

import java.util.List;

/**
 * Tầng nghiệp vụ đơn hàng: đặt đơn, huỷ đơn, kiểm tra mã giảm giá.
 *
 * <p>
 * Có hai bản cài đặt, chọn bằng {@link OrderServiceProvider}:
 * </p>
 * <ul>
 *   <li>{@link LocalOrderService} — chạy hoàn toàn bằng Firestore client SDK,
 *       không cần server nào đang bật. Đây là bản mặc định.</li>
 *   <li>{@link FunctionsOrderService} — gọi Cloud Functions. Chỉ dùng được khi
 *       đã nâng Blaze plan và deploy functions, hoặc khi chạy emulator ở máy.</li>
 * </ul>
 *
 * <p>
 * Màn hình KHÔNG được gọi thẳng vào bản cài đặt nào — luôn đi qua provider, để
 * đổi qua lại chỉ tốn một cờ build.
 * </p>
 */
public interface OrderService {

    /**
     * Tạo đơn: tra giá, kiểm tra tồn kho, tính phí ship, áp mã giảm giá, trừ kho
     * và xoá giỏ hàng — tất cả trong một transaction.
     *
     * @param request dữ liệu đơn, không kèm giá
     * @return task trả về mã đơn và tổng tiền do tầng dưới tính
     */
    @NonNull
    Task<CreateOrderResult> createOrder(@NonNull CreateOrderRequest request);

    /**
     * Huỷ đơn và hoàn lại tồn kho trong cùng một transaction.
     *
     * @param orderId mã đơn cần huỷ
     * @return task hoàn tất khi đơn đã chuyển sang CANCELLED
     */
    @NonNull
    Task<Void> cancelOrder(@NonNull String orderId);

    /**
     * Xem trước mã giảm giá được bao nhiêu, chưa ghi gì cả.
     *
     * <p>
     * Kết quả ở đây chỉ để hiển thị. Lúc đặt đơn mã sẽ được kiểm tra LẠI trong
     * transaction vì lượt dùng và hạn sử dụng có thể đã đổi.
     * </p>
     *
     * @param code mã người dùng nhập
     * @param items các dòng hàng đang chọn
     * @return task trả về kết quả kiểm tra
     */
    @NonNull
    Task<VoucherResult> validateVoucher(@Nullable String code, @NonNull List<CartItem> items);
}
