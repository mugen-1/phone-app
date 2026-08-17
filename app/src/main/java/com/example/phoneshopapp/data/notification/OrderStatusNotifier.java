package com.example.phoneshopapp.data.notification;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.phoneshopapp.R;
import com.example.phoneshopapp.data.FirestoreCollections;
import com.example.phoneshopapp.utils.NotificationHelper;
import com.example.phoneshopapp.utils.PreferencesManager;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Chốt chặn duy nhất quyết định có bắn thông báo đổi trạng thái đơn hay không.
 *
 * <p>
 * Có hai nguồn cùng theo dõi đơn: {@code OrderStatusWorker} chạy nền mỗi 15 phút
 * và {@code OrderStatusWatcher} lắng nghe realtime khi app đang mở. Cả hai đều
 * gọi vào {@link #process}, và ở đây so trạng thái mới với trạng thái đã thấy lần
 * trước trong SharedPreferences trước khi bắn. Nhờ vậy hai nguồn chạm cùng một
 * đơn cũng chỉ có đúng một thông báo.
 * </p>
 *
 * <p>
 * Ghi lại trạng thái đã thấy và bắn thông báo phải nằm gọn trong một khối
 * {@code synchronized}: worker chạy trên luồng nền còn listener trên luồng chính,
 * nếu không khoá thì cả hai cùng đọc được "chưa thấy" rồi cùng bắn.
 * </p>
 */
public final class OrderStatusNotifier {

    private static final String TAG = "OrderStatusNotifier";

    /**
     * File prefs riêng, không dùng chung với {@code PreferencesManager}.
     *
     * <p>
     * Dữ liệu ở đây là bộ nhớ kỹ thuật sinh ra rất nhiều key (mỗi đơn một key),
     * để lẫn vào prefs phiên đăng nhập sẽ khó dọn và khó đọc khi gỡ lỗi.
     * </p>
     */
    private static final String PREF_NAME = "order_status_seen";

    /** Đánh dấu đã nạp trạng thái nền lần đầu cho một user. */
    private static final String KEY_SEEDED_PREFIX = "seeded_";

    /** Chỉ những trạng thái này mới đáng bắn thông báo; PENDING là lúc vừa đặt xong. */
    private static final List<String> NOTIFIABLE_STATUSES =
            Arrays.asList("CONFIRMED", "SHIPPING", "DELIVERED", "CANCELLED");

    private OrderStatusNotifier() {
        // Lớp tiện ích, không cho khởi tạo
    }

    /**
     * Một đơn hàng rút gọn, chỉ giữ đúng phần cần để so trạng thái.
     *
     * <p>
     * Cố tình không dùng thẳng {@code models.Order}: chốt chặn này chỉ cần ba
     * chuỗi, nhận cả object đơn hàng vào sẽ buộc worker phải ánh xạ đầy đủ
     * document mới gọi được.
     * </p>
     */
    public static final class OrderRef {
        private final String orderId;
        private final String orderCode;
        private final String status;

        public OrderRef(@NonNull String orderId, @Nullable String orderCode, @Nullable String status) {
            this.orderId = orderId;
            // Đơn cũ có thể chưa có orderCode, lấy tạm orderId cho có cái để hiện
            this.orderCode = (orderCode != null && !orderCode.trim().isEmpty()) ? orderCode : orderId;
            this.status = status;
        }
    }

    /**
     * Đối chiếu danh sách đơn với trạng thái đã thấy, bắn thông báo cho phần đổi.
     *
     * <p>
     * Lần chạy đầu tiên của mỗi user chỉ ghi nhận trạng thái mà không bắn gì. Nếu
     * bắn, người vừa cài lại app hoặc vừa đăng nhập sẽ ăn một loạt thông báo cho
     * những đơn họ đã biết từ lâu.
     * </p>
     *
     * @param context context bất kỳ
     * @param uid     user đang đăng nhập
     * @param orders  các đơn gần nhất đọc được từ Firestore
     * @return số thông báo đã bắn
     */
    public static synchronized int process(@NonNull Context context,
                                           @NonNull String uid,
                                           @NonNull List<OrderRef> orders) {
        SharedPreferences prefs =
                context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);

        boolean seeded = prefs.getBoolean(KEY_SEEDED_PREFIX + uid, false);
        SharedPreferences.Editor editor = prefs.edit();
        int fired = 0;

        for (OrderRef order : orders) {
            if (order.status == null || !NOTIFIABLE_STATUSES.contains(order.status)) {
                continue;
            }

            String lastSeen = prefs.getString(order.orderId, null);
            if (order.status.equals(lastSeen)) {
                continue;
            }

            editor.putString(order.orderId, order.status);

            // Lần nạp đầu chỉ ghi nhận hiện trạng, coi như người dùng đã biết
            if (!seeded) {
                continue;
            }

            if (notifyOne(context, uid, order)) {
                fired++;
            }
        }

        if (!seeded) {
            editor.putBoolean(KEY_SEEDED_PREFIX + uid, true);
            Log.d(TAG, "Nap trang thai nen lan dau cho user, khong ban thong bao");
        }

        // commit() chứ không apply(): worker có thể bị hệ thống kết thúc ngay sau
        // doWork(), apply() ghi bất đồng bộ có nguy cơ mất và bắn lại lần sau
        editor.commit();

        return fired;
    }

    /**
     * Bắn thông báo cho một đơn và lưu bản sao vào Firestore.
     *
     * @return có thật sự bắn hay không
     */
    private static boolean notifyOne(@NonNull Context context,
                                     @NonNull String uid,
                                     @NonNull OrderRef order) {
        // Người dùng tắt thông báo trong Cài đặt app thì vẫn ghi nhận trạng thái ở
        // trên (để bật lại không bị dội thông báo cũ), chỉ không bắn ra ngoài
        if (!PreferencesManager.getInstance(context).areNotificationsEnabled()) {
            return false;
        }

        String body = bodyFor(context, order.status, order.orderCode);
        if (body == null) {
            return false;
        }

        String title = context.getString(R.string.notif_order_title);

        NotificationHelper.showOrderNotification(context, order.orderId, title, body);
        saveCopy(uid, order, title, body);

        return true;
    }

    /** Câu thông báo tiếng Việt tương ứng từng trạng thái. */
    @Nullable
    private static String bodyFor(@NonNull Context context,
                                  @Nullable String status,
                                  @NonNull String orderCode) {
        if (status == null) {
            return null;
        }

        switch (status) {
            case "CONFIRMED":
                return context.getString(R.string.notif_order_confirmed, orderCode);
            case "SHIPPING":
                return context.getString(R.string.notif_order_shipping, orderCode);
            case "DELIVERED":
                return context.getString(R.string.notif_order_delivered, orderCode);
            case "CANCELLED":
                return context.getString(R.string.notif_order_cancelled, orderCode);
            default:
                return null;
        }
    }

    /**
     * Lưu bản sao thông báo lên Firestore để phase 4.3 dựng trung tâm thông báo.
     *
     * <p>
     * Ghi kiểu "bắn rồi quên": thất bại chỉ ghi log chứ không chặn thông báo đã
     * hiện. Mất một dòng lịch sử nhẹ hơn nhiều so với việc người dùng không được
     * báo là đơn đã giao.
     * </p>
     */
    private static void saveCopy(@NonNull String uid,
                                 @NonNull OrderRef order,
                                 @NonNull String title,
                                 @NonNull String body) {
        Map<String, Object> doc = new HashMap<>();
        doc.put("userId", uid);
        doc.put("orderId", order.orderId);
        doc.put("orderCode", order.orderCode);
        doc.put("type", "ORDER_STATUS");
        doc.put("status", order.status);
        doc.put("title", title);
        doc.put("body", body);
        doc.put("isRead", false);
        doc.put("createdAt", new Date());

        FirebaseFirestore.getInstance()
                .collection(FirestoreCollections.NOTIFICATIONS)
                .add(doc)
                .addOnFailureListener(e ->
                        Log.w(TAG, "Khong luu duoc ban sao thong bao", e));
    }

    /**
     * Xoá toàn bộ trạng thái đã ghi nhận. Gọi khi đăng xuất.
     *
     * <p>
     * Không xoá thì lần đăng nhập lại vẫn im lặng đúng như mong muốn, nhưng file
     * prefs phình mãi theo số đơn từng thấy.
     * </p>
     */
    public static synchronized void clear(@NonNull Context context) {
        context.getApplicationContext()
                .getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .commit();
    }
}
