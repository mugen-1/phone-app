package com.example.phoneshopapp.data.stats;

import java.util.Collections;
import java.util.List;

/**
 * Số liệu doanh thu đã gộp, phục vụ tab Tổng quan của Admin.
 *
 * <p>
 * Toàn bộ số liệu ở đây được tính ngay trên thiết bị từ collection
 * {@code orders} — xem {@link DashboardStatsRepository}. Trước đây phần này đọc
 * từ bảng gộp sẵn {@code stats_daily}, nhưng bảng đó phải nhờ scheduled function
 * (Cloud Scheduler) đổ dữ liệu, mà Cloud Scheduler bắt buộc Blaze plan nên
 * không bao giờ chạy được ở đồ án này.
 * </p>
 */
public class DashboardStats {

    /** Số liệu của một ngày, dùng vẽ biểu đồ cột doanh thu. */
    public static class DailyStat {
        private final String date;
        private final long revenueVnd;
        private final int orderCount;
        private final int itemCount;
        private final int cancelledCount;

        DailyStat(String date, long revenueVnd, int orderCount, int itemCount, int cancelledCount) {
            this.date = date;
            this.revenueVnd = revenueVnd;
            this.orderCount = orderCount;
            this.itemCount = itemCount;
            this.cancelledCount = cancelledCount;
        }

        /** Khoá ngày dạng {@code yyyy-MM-dd} theo giờ Việt Nam. */
        public String getDate() { return date; }

        public long getRevenueVnd() { return revenueVnd; }

        public int getOrderCount() { return orderCount; }

        public int getItemCount() { return itemCount; }

        public int getCancelledCount() { return cancelledCount; }
    }

    /** Một dòng trong bảng xếp hạng sản phẩm bán chạy. */
    public static class TopProduct {
        private final String productId;
        private final String productName;
        private int quantity;
        private long revenueVnd;

        TopProduct(String productId, String productName) {
            this.productId = productId;
            this.productName = productName;
        }

        void add(int quantity, long revenueVnd) {
            this.quantity += quantity;
            this.revenueVnd += revenueVnd;
        }

        public String getProductId() { return productId; }

        public String getProductName() { return productName; }

        public int getQuantity() { return quantity; }

        public long getRevenueVnd() { return revenueVnd; }
    }

    private final List<DailyStat> daily;
    private final List<TopProduct> topProducts;
    private final long revenueVnd;
    private final int orderCount;
    private final int itemCount;
    private final int cancelledCount;
    private final long averageOrderVnd;
    private final double cancelRate;
    private final boolean truncated;

    DashboardStats(List<DailyStat> daily, List<TopProduct> topProducts, long revenueVnd,
                   int orderCount, int itemCount, int cancelledCount, boolean truncated) {
        this.daily = daily;
        this.topProducts = topProducts;
        this.revenueVnd = revenueVnd;
        this.orderCount = orderCount;
        this.itemCount = itemCount;
        this.cancelledCount = cancelledCount;
        this.truncated = truncated;

        // Giá trị đơn trung bình chỉ tính trên đơn không huỷ
        this.averageOrderVnd = orderCount > 0 ? Math.round((double) revenueVnd / orderCount) : 0L;

        // Tỷ lệ huỷ tính trên TỔNG đơn đã tạo, gồm cả đơn huỷ
        int totalCreated = orderCount + cancelledCount;
        this.cancelRate = totalCreated > 0 ? (double) cancelledCount / totalCreated : 0d;
    }

    /** Một phần tử cho mỗi ngày trong khoảng, ngày không có đơn vẫn có mặt với số 0. */
    public List<DailyStat> getDaily() { return Collections.unmodifiableList(daily); }

    /** Tối đa 5 sản phẩm, xếp theo số lượng bán rồi tới doanh thu. */
    public List<TopProduct> getTopProducts() { return Collections.unmodifiableList(topProducts); }

    /** Tổng doanh thu, chỉ tính đơn đã xác nhận trở đi. */
    public long getRevenueVnd() { return revenueVnd; }

    /** Số đơn không tính đơn đã huỷ. */
    public int getOrderCount() { return orderCount; }

    public int getItemCount() { return itemCount; }

    public int getCancelledCount() { return cancelledCount; }

    public long getAverageOrderVnd() { return averageOrderVnd; }

    /** Tỷ lệ huỷ trong khoảng 0..1. */
    public double getCancelRate() { return cancelRate; }

    /** Không còn đơn nào trong khoảng đang xem. */
    public boolean isEmpty() { return orderCount == 0 && cancelledCount == 0; }

    /**
     * True khi số đơn trong khoảng vượt {@link DashboardStatsRepository#MAX_ORDERS}
     * nên số liệu bị cắt bớt. Ở quy mô đồ án gần như không xảy ra.
     */
    public boolean isTruncated() { return truncated; }
}
