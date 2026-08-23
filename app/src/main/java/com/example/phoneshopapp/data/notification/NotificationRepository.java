package com.example.phoneshopapp.data.notification;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.phoneshopapp.data.FirestoreCollections;
import com.example.phoneshopapp.models.AppNotification;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.WriteBatch;

import java.util.ArrayList;
import java.util.List;

/**
 * Đọc và cập nhật collection {@code notifications} của người đang đăng nhập.
 *
 * <p>
 * Bản ghi ở đây do chính client tạo ra ở {@link OrderStatusNotifier} — project
 * không có Cloud Function nào ghi hộ. Rules chỉ cho mỗi người đụng vào bản ghi
 * mang {@code userId} của mình.
 * </p>
 */
public final class NotificationRepository {

    /** Số thông báo tải mỗi lần cuộn tới đáy. */
    public static final int PAGE_SIZE = 20;

    /**
     * Trần số bản ghi cho thao tác "đánh dấu tất cả đã đọc".
     *
     * <p>
     * Một {@link WriteBatch} chỉ chứa tối đa 500 thao tác. Chặn ở đây cho gọn
     * thay vì chia lô — người dùng thường không tích đến vài trăm thông báo chưa
     * đọc, và nếu có thì bấm thêm lần nữa là hết.
     * </p>
     */
    private static final int MARK_ALL_LIMIT = 400;

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    /** Con trỏ trang: document cuối của trang vừa tải. Null là chưa tải trang nào. */
    @Nullable
    private DocumentSnapshot lastVisible;

    /** Hết dữ liệu thì thôi không gọi Firestore nữa. */
    private boolean reachedEnd;

    /** Kết quả tải một trang. */
    public interface PageCallback {
        void onSuccess(@NonNull List<AppNotification> items, boolean hasMore);

        void onError(@NonNull Exception e);
    }

    /** Số thông báo chưa đọc, bắn lại mỗi khi dữ liệu đổi. */
    public interface UnreadCountListener {
        void onCountChanged(int count);
    }

    /** Uid người đang đăng nhập, null nếu chưa đăng nhập. */
    @Nullable
    public static String currentUid() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user != null ? user.getUid() : null;
    }

    /** Đặt lại con trỏ trang. Gọi trước khi tải lại từ đầu. */
    public void reset() {
        lastVisible = null;
        reachedEnd = false;
    }

    /**
     * Tải trang thông báo kế tiếp.
     *
     * <p>
     * Cần composite index {@code userId ASC + createdAt DESC} trên collection
     * notifications, đã khai trong {@code firestore.indexes.json}.
     * </p>
     */
    public void loadNextPage(@NonNull PageCallback callback) {
        String uid = currentUid();
        if (uid == null) {
            callback.onSuccess(new ArrayList<>(), false);
            return;
        }

        if (reachedEnd) {
            callback.onSuccess(new ArrayList<>(), false);
            return;
        }

        Query query = db.collection(FirestoreCollections.NOTIFICATIONS)
                .whereEqualTo("userId", uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(PAGE_SIZE);

        if (lastVisible != null) {
            query = query.startAfter(lastVisible);
        }

        query.get()
                .addOnSuccessListener(snapshot -> {
                    List<DocumentSnapshot> docs = snapshot.getDocuments();
                    List<AppNotification> items = new ArrayList<>();
                    for (DocumentSnapshot doc : docs) {
                        items.add(AppNotification.fromDocument(doc));
                    }

                    if (!docs.isEmpty()) {
                        lastVisible = docs.get(docs.size() - 1);
                    }

                    // Trả về ít hơn một trang đầy nghĩa là đã chạm đáy
                    reachedEnd = docs.size() < PAGE_SIZE;
                    callback.onSuccess(items, !reachedEnd);
                })
                .addOnFailureListener(callback::onError);
    }

    /** Đánh dấu một thông báo đã đọc. */
    @NonNull
    public Task<Void> markRead(@NonNull String notificationId) {
        return db.collection(FirestoreCollections.NOTIFICATIONS)
                .document(notificationId)
                .update("isRead", true);
    }

    /** Xoá hẳn một thông báo. */
    @NonNull
    public Task<Void> delete(@NonNull String notificationId) {
        return db.collection(FirestoreCollections.NOTIFICATIONS)
                .document(notificationId)
                .delete();
    }

    /**
     * Đánh dấu tất cả thông báo chưa đọc thành đã đọc.
     *
     * <p>
     * Hai điều kiện bằng nhau trên hai field khác nhau thì Firestore tự ghép
     * index đơn field, không cần khai composite index.
     * </p>
     */
    @NonNull
    public Task<Void> markAllRead() {
        String uid = currentUid();
        if (uid == null) {
            return Tasks.forResult(null);
        }

        return db.collection(FirestoreCollections.NOTIFICATIONS)
                .whereEqualTo("userId", uid)
                .whereEqualTo("isRead", false)
                .limit(MARK_ALL_LIMIT)
                .get()
                .continueWithTask(task -> {
                    QuerySnapshot snapshot = task.getResult();
                    if (snapshot == null || snapshot.isEmpty()) {
                        return Tasks.forResult(null);
                    }

                    WriteBatch batch = db.batch();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        batch.update(doc.getReference(), "isRead", true);
                    }
                    return batch.commit();
                });
    }

    /**
     * Theo dõi số thông báo chưa đọc theo thời gian thực.
     *
     * @return đăng ký để gỡ trong onDestroyView, null nếu chưa đăng nhập
     */
    @Nullable
    public ListenerRegistration listenUnreadCount(@NonNull UnreadCountListener listener) {
        String uid = currentUid();
        if (uid == null) {
            return null;
        }

        return db.collection(FirestoreCollections.NOTIFICATIONS)
                .whereEqualTo("userId", uid)
                .whereEqualTo("isRead", false)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null || snapshot == null) {
                        // Mất mạng thì giữ nguyên số cũ, đừng nháy badge về 0
                        return;
                    }
                    listener.onCountChanged(snapshot.size());
                });
    }
}
