package com.example.phoneshopapp.data.stats;

import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.phoneshopapp.BuildConfig;
import com.example.phoneshopapp.data.FirestoreCollections;
import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * Tính số liệu dashboard bằng cách đọc thẳng collection {@code orders} rồi gộp
 * ngay trên thiết bị.
 *
 * <p>
 * <b>Vì sao gộp trên thiết bị:</b> bản trước gộp sẵn theo ngày vào bảng
 * {@code stats_daily} bằng scheduled function. Scheduled function cần Cloud
 * Scheduler, mà Cloud Scheduler bắt buộc Blaze plan — project đang ở Spark nên
 * bảng đó không bao giờ được đổ dữ liệu, dashboard sẽ luôn trắng trừ khi nhớ
 * chạy script backfill bằng tay trước mỗi lần demo. Với số đơn của một đồ án,
 * đọc thẳng orders vừa đúng số vừa không phụ thuộc gì cả.
 * </p>
 *
 * <p>
 * Quyền đọc: {@code firestore.rules} cho admin đọc toàn bộ orders, nên tầng này
 * chỉ chạy đúng khi người đăng nhập là admin — đúng chỗ đang gọi nó (tab Quản trị).
 * </p>
 */
public class DashboardStatsRepository {

    private static final String TAG = "DashboardStats";

    /**
     * Trần số đơn đọc về một lần xem. Chặn trường hợp khoảng ngày dài mà dữ liệu
     * quá nhiều thì tốn read quota và chậm máy. Vượt trần thì số liệu bị cắt và
     * cờ {@code truncated} được bật để màn hình báo cho admin biết.
     */
    public static final int MAX_ORDERS = 1000;

    /** Chỉ những trạng thái này mới được tính vào doanh thu. */
    private static final List<String> REVENUE_STATUSES =
            Arrays.asList("CONFIRMED", "SHIPPING", "DELIVERED");

    private static final String STATUS_CANCELLED = "CANCELLED";

    /** Số sản phẩm trong bảng xếp hạng bán chạy. */
    private static final int TOP_PRODUCTS_LIMIT = 5;

    /** Gộp theo giờ Việt Nam, nếu không đơn đặt lúc 8h tối bị tính sang ngày hôm sau. */
    private static final String VN_TIMEZONE = "Asia/Ho_Chi_Minh";

    /**
     * Việc gộp chạy ngoài main thread cho khỏi giật giao diện khi khoảng ngày dài.
     * Listener gắn ở màn hình vẫn nhận kết quả trên main thread như thường.
     */
    private static final Executor AGGREGATION_EXECUTOR = Executors.newSingleThreadExecutor();

    private final FirebaseFirestore db;

    public DashboardStatsRepository() {
        this(FirebaseFirestore.getInstance());
    }

    DashboardStatsRepository(FirebaseFirestore db) {
        this.db = db;
    }

    /**
     * Đọc và gộp số liệu của {@code rangeDays} ngày gần nhất, tính cả hôm nay.
     *
     * @param rangeDays số ngày muốn xem, ví dụ 7 hoặc 30
     * @return task trả về số liệu đã gộp
     */
    public Task<DashboardStats> load(int rangeDays) {
        int days = Math.max(1, rangeDays);

        Calendar cal = Calendar.getInstance(TimeZone.getTimeZone(VN_TIMEZONE));
        // Mốc kết thúc là 0h ngày mai, để đơn đặt trong hôm nay vẫn được tính
        atStartOfDay(cal);
        cal.add(Calendar.DAY_OF_MONTH, 1);
        Date end = cal.getTime();

        cal.add(Calendar.DAY_OF_MONTH, -days);
        Date start = cal.getTime();

        // Chỉ lọc theo createdAt, KHÔNG lọc orderStatus ở query: đơn huỷ vẫn phải
        // đếm để tính tỷ lệ huỷ và vẽ biểu đồ tròn. Lọc trạng thái làm ở dưới.
        // Một mình createdAt thì Firestore dùng index mặc định, không cần khai
        // thêm composite index.
        return db.collection(FirestoreCollections.ORDERS)
                .whereGreaterThanOrEqualTo("createdAt", start)
                .whereLessThan("createdAt", end)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(MAX_ORDERS)
                .get()
                .continueWith(AGGREGATION_EXECUTOR, task -> aggregate(task.getResult(), start, days));
    }

    /** Gộp các document đơn hàng thành số liệu hiển thị. */
    private DashboardStats aggregate(@Nullable QuerySnapshot snapshot, Date start, int days) {
        List<DocumentSnapshot> docs = snapshot != null
                ? new ArrayList<>(snapshot.getDocuments())
                : Collections.emptyList();

        boolean truncated = docs.size() >= MAX_ORDERS;
        if (truncated && BuildConfig.DEBUG) {
            Log.w(TAG, "Cham tran " + MAX_ORDERS + " don, so lieu bi cat bot");
        }

        // Dựng sẵn đủ ngày trong khoảng để biểu đồ không bị đứt quãng ở ngày trống
        Map<String, DayAccumulator> byDay = new LinkedHashMap<>();
        SimpleDateFormat keyFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        keyFormat.setTimeZone(TimeZone.getTimeZone(VN_TIMEZONE));

        Calendar cursor = Calendar.getInstance(TimeZone.getTimeZone(VN_TIMEZONE));
        cursor.setTime(start);
        for (int i = 0; i < days; i++) {
            byDay.put(keyFormat.format(cursor.getTime()), new DayAccumulator());
            cursor.add(Calendar.DAY_OF_MONTH, 1);
        }

        // Xếp hạng bán chạy tính trên toàn khoảng, không phải gộp top của từng ngày
        Map<String, DashboardStats.TopProduct> productMap = new LinkedHashMap<>();

        long totalRevenue = 0L;
        int totalOrders = 0;
        int totalItems = 0;
        int totalCancelled = 0;

        for (DocumentSnapshot doc : docs) {
            Date createdAt = doc.getDate("createdAt");
            if (createdAt == null) {
                continue;
            }

            DayAccumulator day = byDay.get(keyFormat.format(createdAt));
            String status = doc.getString("orderStatus");

            if (STATUS_CANCELLED.equals(status)) {
                totalCancelled++;
                if (day != null) {
                    day.cancelledCount++;
                }
                continue;
            }

            // Đơn chờ xác nhận chưa chắc thành doanh thu, chỉ đếm số đơn
            totalOrders++;
            if (day != null) {
                day.orderCount++;
            }

            if (!REVENUE_STATUSES.contains(status)) {
                continue;
            }

            long total = readLong(doc.get("pricing.total"));
            totalRevenue += total;
            if (day != null) {
                day.revenueVnd += total;
            }

            for (Map<String, Object> item : readItems(doc)) {
                int quantity = (int) readLong(item.get("quantity"));
                long lineTotal = readLong(item.get("totalPrice"));

                totalItems += quantity;
                if (day != null) {
                    day.itemCount += quantity;
                }

                String productId = item.get("productId") != null
                        ? String.valueOf(item.get("productId"))
                        : "unknown";
                String productName = item.get("productName") != null
                        ? String.valueOf(item.get("productName"))
                        : productId;

                DashboardStats.TopProduct entry = productMap.get(productId);
                if (entry == null) {
                    entry = new DashboardStats.TopProduct(productId, productName);
                    productMap.put(productId, entry);
                }
                entry.add(quantity, lineTotal);
            }
        }

        List<DashboardStats.DailyStat> daily = new ArrayList<>(byDay.size());
        for (Map.Entry<String, DayAccumulator> entry : byDay.entrySet()) {
            DayAccumulator acc = entry.getValue();
            daily.add(new DashboardStats.DailyStat(entry.getKey(), acc.revenueVnd,
                    acc.orderCount, acc.itemCount, acc.cancelledCount));
        }

        // Bán chạy xếp theo số lượng bán, hoà thì xếp theo doanh thu
        List<DashboardStats.TopProduct> tops = new ArrayList<>(productMap.values());
        Collections.sort(tops, (a, b) -> {
            int byQuantity = Integer.compare(b.getQuantity(), a.getQuantity());
            return byQuantity != 0 ? byQuantity : Long.compare(b.getRevenueVnd(), a.getRevenueVnd());
        });
        if (tops.size() > TOP_PRODUCTS_LIMIT) {
            tops = new ArrayList<>(tops.subList(0, TOP_PRODUCTS_LIMIT));
        }

        return new DashboardStats(daily, tops, totalRevenue, totalOrders, totalItems,
                totalCancelled, truncated);
    }

    /** Đọc danh sách dòng hàng, bỏ qua phần tử sai kiểu thay vì làm hỏng cả bản thống kê. */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> readItems(DocumentSnapshot doc) {
        Object raw = doc.get("items");
        if (!(raw instanceof List)) {
            return Collections.emptyList();
        }

        List<Map<String, Object>> items = new ArrayList<>();
        for (Object element : (List<Object>) raw) {
            if (element instanceof Map) {
                items.add((Map<String, Object>) element);
            }
        }
        return items;
    }

    private long readLong(@Nullable Object value) {
        return value instanceof Number ? ((Number) value).longValue() : 0L;
    }

    /** Đưa lịch về 0h00 của ngày đang trỏ tới. */
    private void atStartOfDay(@NonNull Calendar cal) {
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
    }

    /** Bộ đếm tạm của một ngày trong lúc gộp. */
    private static class DayAccumulator {
        long revenueVnd;
        int orderCount;
        int itemCount;
        int cancelledCount;
    }
}
