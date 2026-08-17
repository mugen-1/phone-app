package com.example.phoneshopapp.data.notification;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.phoneshopapp.data.FirestoreCollections;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.List;

/**
 * Đường nhanh: khi app đang mở thì báo đổi trạng thái đơn ngay lập tức.
 *
 * <p>
 * {@code OrderStatusWorker} chỉ chạy được mỗi 15 phút — đó là chu kỳ tối thiểu
 * Android cho phép. Chờ tới 15 phút mới biết đơn đã được xác nhận trong lúc đang
 * cầm máy thì rất kỳ, nên gắn thêm snapshot listener này. Cả hai đi qua cùng
 * {@link OrderStatusNotifier} nên không bắn trùng.
 * </p>
 *
 * <p>
 * Listener sống theo vòng đời Activity, <b>bắt buộc</b> gọi
 * {@link ListenerRegistration#remove()} trong {@code onDestroy()}, nếu không
 * Firestore giữ tham chiếu tới Activity và rò rỉ bộ nhớ khi xoay màn hình.
 * </p>
 */
public final class OrderStatusWatcher {

    private static final String TAG = "OrderStatusWatcher";

    /** Số đơn gần nhất cần theo dõi. Đơn cũ hơn thì trạng thái đã chốt từ lâu. */
    static final int RECENT_LIMIT = 20;

    private OrderStatusWatcher() {
        // Lớp tiện ích, không cho khởi tạo
    }

    /**
     * Query các đơn gần nhất của một user.
     *
     * <p>
     * Cần composite index {@code userId ASC + createdAt DESC} trên collection
     * orders, đã khai trong {@code firestore.indexes.json}.
     * </p>
     *
     * <p>
     * Cố ý KHÔNG lọc {@code orderStatus} ngay trên query. Thêm {@code whereIn}
     * vào sẽ phải dựng thêm một index ba field nữa, trong khi phần lọc này rẻ và
     * {@link OrderStatusNotifier} vẫn phải kiểm tra trạng thái lần nữa.
     * </p>
     */
    @NonNull
    public static Query recentOrders(@NonNull String uid) {
        return FirebaseFirestore.getInstance()
                .collection(FirestoreCollections.ORDERS)
                .whereEqualTo("userId", uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(RECENT_LIMIT);
    }

    /** Rút gọn kết quả Firestore về đúng ba field mà chốt chặn cần. */
    @NonNull
    public static List<OrderStatusNotifier.OrderRef> toOrderRefs(@Nullable QuerySnapshot snapshot) {
        List<OrderStatusNotifier.OrderRef> refs = new ArrayList<>();
        if (snapshot == null) {
            return refs;
        }

        for (DocumentSnapshot doc : snapshot.getDocuments()) {
            refs.add(new OrderStatusNotifier.OrderRef(
                    doc.getId(),
                    doc.getString("orderCode"),
                    doc.getString("orderStatus")));
        }
        return refs;
    }

    /**
     * Bắt đầu theo dõi đơn của user đang đăng nhập.
     *
     * @param context context bất kỳ
     * @return đăng ký để gỡ trong onDestroy, hoặc null nếu chưa đăng nhập
     */
    @Nullable
    public static ListenerRegistration start(@NonNull Context context) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            return null;
        }

        final String uid = user.getUid();
        final Context appContext = context.getApplicationContext();

        return recentOrders(uid).addSnapshotListener((snapshot, error) -> {
            if (error != null) {
                // Thiếu index hoặc mất mạng đều rơi vào đây. Worker vẫn chạy nền
                // nên người dùng chỉ chậm thông báo chứ không mất hẳn.
                Log.w(TAG, "Khong lang nghe duoc don hang", error);
                return;
            }

            int fired = OrderStatusNotifier.process(appContext, uid, toOrderRefs(snapshot));
            if (fired > 0) {
                Log.d(TAG, "Ban " + fired + " thong bao doi trang thai (realtime)");
            }
        });
    }
}
