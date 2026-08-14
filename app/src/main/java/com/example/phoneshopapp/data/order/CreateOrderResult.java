package com.example.phoneshopapp.data.order;

/**
 * Kết quả tạo đơn thành công.
 *
 * <p>
 * Tổng tiền ở đây là số do tầng dưới tính lại từ giá thật trong Firestore, không
 * phải số màn hình thanh toán tự cộng. Màn hình chỉ hiển thị con số này.
 * </p>
 */
public class CreateOrderResult {

    private final String orderId;
    private final String orderCode;
    private final long totalVnd;
    private final long discountVnd;

    public CreateOrderResult(String orderId, String orderCode, long totalVnd, long discountVnd) {
        this.orderId = orderId;
        this.orderCode = orderCode;
        this.totalVnd = totalVnd;
        this.discountVnd = discountVnd;
    }

    /** Mã document đơn hàng, hiện trùng với orderCode. */
    public String getOrderId() { return orderId; }

    /** Mã đơn hiển thị cho người dùng, dạng {@code DH000123}. */
    public String getOrderCode() { return orderCode; }

    public long getTotalVnd() { return totalVnd; }

    public long getDiscountVnd() { return discountVnd; }
}
