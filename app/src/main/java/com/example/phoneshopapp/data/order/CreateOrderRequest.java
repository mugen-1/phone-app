package com.example.phoneshopapp.data.order;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Dữ liệu client gửi đi để tạo đơn.
 *
 * <p>
 * <b>KHÔNG chứa giá hay tổng tiền.</b> Giá luôn được tra lại từ Firestore ở tầng
 * dưới — kể cả bản chạy client-side. Cho phép client gửi giá lên là mở đường cho
 * việc sửa giá trong lúc đặt hàng.
 * </p>
 */
public class CreateOrderRequest {

    /** Một dòng hàng: mua sản phẩm nào, phiên bản nào, mấy cái. */
    public static class Line {
        private final String productId;
        private final String variantId;
        private final int quantity;

        public Line(@NonNull String productId, @Nullable String variantId, int quantity) {
            this.productId = productId;
            this.variantId = variantId;
            this.quantity = quantity;
        }

        public String getProductId() { return productId; }

        /** Null với sản phẩm không có biến thể. */
        @Nullable
        public String getVariantId() { return variantId; }

        public int getQuantity() { return quantity; }
    }

    /** Thông tin liên hệ lấy từ form thanh toán. */
    public static class Customer {
        private final String fullName;
        private final String phone;
        private final String email;
        private final String note;

        public Customer(String fullName, String phone, String email, String note) {
            this.fullName = fullName != null ? fullName : "";
            this.phone = phone != null ? phone : "";
            this.email = email != null ? email : "";
            this.note = note != null ? note : "";
        }

        public String getFullName() { return fullName; }

        public String getPhone() { return phone; }

        public String getEmail() { return email; }

        public String getNote() { return note; }
    }

    private final List<Line> items;
    private final String addressId;
    private final String paymentMethod;
    private final String voucherCode;
    private final Customer customer;

    public CreateOrderRequest(@NonNull List<Line> items, @NonNull String addressId,
                              @NonNull String paymentMethod, @Nullable String voucherCode,
                              @NonNull Customer customer) {
        this.items = new ArrayList<>(items);
        this.addressId = addressId;
        this.paymentMethod = paymentMethod;
        this.voucherCode = voucherCode;
        this.customer = customer;
    }

    public List<Line> getItems() { return items; }

    public String getAddressId() { return addressId; }

    /** Tên hằng của {@code models/PaymentMethod}, ví dụ {@code COD}. */
    public String getPaymentMethod() { return paymentMethod; }

    /** Mã giảm giá người dùng đã áp, null nếu không có. */
    @Nullable
    public String getVoucherCode() { return voucherCode; }

    public Customer getCustomer() { return customer; }
}
