package com.example.phoneshopapp.data.order;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.phoneshopapp.data.remote.FunctionsClient;
import com.example.phoneshopapp.models.CartItem;
import com.google.android.gms.tasks.Task;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Bản chạy qua Cloud Functions — mọi việc nặng làm ở server.
 *
 * <p>
 * Đây là bản đúng nhất về mặt bảo mật: client không đụng được vào tồn kho hay
 * lượt voucher. Nhưng Cloud Functions bắt buộc Blaze plan nên bản này CHỈ dùng
 * được khi đã nâng gói và deploy, hoặc khi có emulator chạy ở máy — xem
 * {@link FunctionsClient}.
 * </p>
 *
 * <p>
 * Code trong lớp này chuyển nguyên từ CheckoutActivity và OrderDetailActivity
 * sang, không đổi payload để vẫn khớp với functions đang có trong repo.
 * </p>
 */
public class FunctionsOrderService implements OrderService {

    @NonNull
    @Override
    public Task<CreateOrderResult> createOrder(@NonNull CreateOrderRequest request) {
        return FunctionsClient.getInstance()
                .call("createOrder", buildCreateOrderPayload(request))
                .continueWith(task -> {
                    Map<?, ?> data = asMap(task.getResult());
                    if (data == null || data.get("orderId") == null) {
                        throw new OrderServiceException(
                                "Không nhận được phản hồi từ máy chủ. Vui lòng kiểm tra lại "
                                        + "đơn hàng trong mục Đơn hàng của tôi.");
                    }

                    String orderId = String.valueOf(data.get("orderId"));
                    String orderCode = data.get("orderCode") != null
                            ? String.valueOf(data.get("orderCode")) : orderId;

                    return new CreateOrderResult(orderId, orderCode,
                            readLong(data.get("total")), readLong(data.get("discountVnd")));
                });
    }

    @NonNull
    @Override
    public Task<Void> cancelOrder(@NonNull String orderId) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("orderId", orderId);

        return FunctionsClient.getInstance()
                .call("cancelOrder", payload)
                .continueWith(task -> {
                    // Ném lại lỗi nếu có, ngược lại coi như xong
                    task.getResult();
                    return null;
                });
    }

    @NonNull
    @Override
    public Task<VoucherResult> validateVoucher(@Nullable String code,
                                               @NonNull List<CartItem> items) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("code", code);
        payload.put("items", buildItemsPayload(items));

        return FunctionsClient.getInstance()
                .call("validateVoucher", payload)
                .continueWith(task -> {
                    Map<?, ?> data = asMap(task.getResult());
                    if (data == null) {
                        throw new OrderServiceException(
                                "Không nhận được phản hồi từ máy chủ. Vui lòng thử lại.");
                    }

                    boolean valid = Boolean.TRUE.equals(data.get("valid"));
                    String message = data.get("message") != null
                            ? String.valueOf(data.get("message")) : "";
                    String reason = data.get("reason") != null
                            ? String.valueOf(data.get("reason")) : null;

                    // Số tiền giảm CHỈ lấy từ server
                    return new VoucherResult(valid, reason, message,
                            valid ? readLong(data.get("discountVnd")) : 0L);
                });
    }

    /** Payload gửi lên server. KHÔNG kèm giá hay tổng tiền. */
    private Map<String, Object> buildCreateOrderPayload(CreateOrderRequest request) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (CreateOrderRequest.Line line : request.getItems()) {
            Map<String, Object> row = new HashMap<>();
            row.put("productId", line.getProductId());
            row.put("variantId", line.getVariantId());
            row.put("quantity", line.getQuantity());
            items.add(row);
        }

        Map<String, Object> customer = new HashMap<>();
        customer.put("fullName", request.getCustomer().getFullName());
        customer.put("phone", request.getCustomer().getPhone());
        customer.put("email", request.getCustomer().getEmail());
        customer.put("note", request.getCustomer().getNote());

        Map<String, Object> payload = new HashMap<>();
        payload.put("items", items);
        payload.put("addressId", request.getAddressId());
        payload.put("paymentMethod", request.getPaymentMethod());
        // Server validate LẠI mã này trong transaction, không tin kết quả xem trước
        payload.put("voucherCode", request.getVoucherCode());
        payload.put("customer", customer);
        return payload;
    }

    /** Danh sách sản phẩm gửi lên để server tự tra giá. Không kèm giá. */
    private List<Map<String, Object>> buildItemsPayload(List<CartItem> items) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (CartItem item : items) {
            Map<String, Object> row = new HashMap<>();
            row.put("productId", item.getProductId());
            row.put("variantId", item.getVariantId());
            row.put("quantity", item.getQuantity());
            rows.add(row);
        }
        return rows;
    }

    @Nullable
    private Map<?, ?> asMap(@Nullable Object result) {
        return result instanceof Map ? (Map<?, ?>) result : null;
    }

    private long readLong(@Nullable Object value) {
        return value instanceof Number ? ((Number) value).longValue() : 0L;
    }
}
