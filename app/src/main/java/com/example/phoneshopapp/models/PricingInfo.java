package com.example.phoneshopapp.models;

import com.example.phoneshopapp.utils.CurrencyUtils;

/**
 * Các con số tiền của một đơn hàng.
 *
 * <p>
 * Toàn bộ dùng {@code long} (đơn vị đồng). Document Firestore cũ lưu các field
 * này dạng Double vẫn đọc được: bộ chuyển đổi của Firestore tự ép Double sang
 * long khi giá trị nằm trong phạm vi cho phép.
 * </p>
 */
public class PricingInfo {
    private long subtotal;
    private long shippingFee;
    private long discount;
    private long total;

    public PricingInfo() {
        // Default constructor required for calls to DataSnapshot.getValue(PricingInfo.class)
    }

    public PricingInfo(long subtotal, long shippingFee, long discount) {
        this.subtotal = subtotal;
        this.shippingFee = shippingFee;
        this.discount = discount;
        this.total = subtotal + shippingFee - discount;
    }

    // Getters and setters
    public long getSubtotal() { return subtotal; }
    public void setSubtotal(long subtotal) {
        this.subtotal = subtotal;
        calculateTotal();
    }

    public long getShippingFee() { return shippingFee; }
    public void setShippingFee(long shippingFee) {
        this.shippingFee = shippingFee;
        calculateTotal();
    }

    public long getDiscount() { return discount; }
    public void setDiscount(long discount) {
        this.discount = discount;
        calculateTotal();
    }

    public long getTotal() { return total; }
    public void setTotal(long total) { this.total = total; }

    // Helper methods
    public void calculateTotal() {
        this.total = subtotal + shippingFee - discount;
    }

    public String getFormattedSubtotal() {
        return CurrencyUtils.formatVnd(subtotal);
    }

    public String getFormattedShippingFee() {
        return CurrencyUtils.formatVnd(shippingFee);
    }

    public String getFormattedDiscount() {
        return CurrencyUtils.formatVnd(discount);
    }

    public String getFormattedTotal() {
        return CurrencyUtils.formatVnd(total);
    }

    public boolean hasDiscount() {
        return discount > 0;
    }

    public boolean isFreeShipping() {
        return shippingFee <= 0;
    }
}
