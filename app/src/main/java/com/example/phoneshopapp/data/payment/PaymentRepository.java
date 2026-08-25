package com.example.phoneshopapp.data.payment;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.phoneshopapp.data.FirestoreCollections;
import com.example.phoneshopapp.models.PaymentMethod;
import com.example.phoneshopapp.models.PaymentStatus;
import com.example.phoneshopapp.models.PaymentTransaction;
import com.example.phoneshopapp.utils.PaymentStateMachine;
import com.google.android.gms.tasks.Task;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Mọi thao tác ghi liên quan tới thanh toán của một đơn.
 *
 * <p>
 * Đây là chỗ duy nhất được đổi {@code paymentInfo.status}. Mỗi lần đổi đều hỏi
 * {@link PaymentStateMachine} trước, nên không có nhánh nào nhảy cóc — ví dụ ghi
 * nhận đã thu tiền cho một lượt chuyển khoản chưa ai đối chiếu.
 * </p>
 */
public class PaymentRepository {

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    /** Đơn hàng vừa đọc được, rút gọn còn phần màn thanh toán cần. */
    public static class PaymentSnapshot {
        private final String orderId;
        private final String orderCode;
        private final long totalVnd;
        private final PaymentMethod method;
        private final PaymentStatus status;
        private final String failureNote;
        private final String orderStatus;

        PaymentSnapshot(String orderId, String orderCode, long totalVnd,
                        PaymentMethod method, PaymentStatus status, String failureNote,
                        String orderStatus) {
            this.orderId = orderId;
            this.orderCode = orderCode;
            this.totalVnd = totalVnd;
            this.method = method;
            this.status = status;
            this.failureNote = failureNote;
            this.orderStatus = orderStatus;
        }

        public String getOrderId() { return orderId; }

        public String getOrderCode() { return orderCode; }

        public long getTotalVnd() { return totalVnd; }

        @Nullable
        public PaymentMethod getMethod() { return method; }

        @Nullable
        public PaymentStatus getStatus() { return status; }

        /** Ghi chú admin để lại khi từ chối, hiện ở màn chờ xác nhận. */
        @Nullable
        public String getFailureNote() { return failureNote; }

        /**
         * Trạng thái của đơn, tên hằng số như lưu trên Firestore.
         *
         * <p>
         * Cần ở màn chờ xác nhận: admin từ chối thanh toán là đơn bị huỷ luôn và
         * kho được hoàn (xem {@code PaymentAdminRepository.reject}), lúc đó mời
         * người mua "thanh toán lại" là mời vào một đường cụt — rules chặn không
         * cho khởi động lại lượt trả từ trạng thái FAILED.
         * </p>
         */
        @Nullable
        public String getOrderStatus() { return orderStatus; }
    }

    @Nullable
    private static String currentUid() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user != null ? user.getUid() : null;
    }

    @NonNull
    private DocumentReference orderRef(@NonNull String orderId) {
        return db.collection(FirestoreCollections.ORDERS).document(orderId);
    }

    /** Đọc một lần thông tin thanh toán của đơn. */
    @NonNull
    public Task<PaymentSnapshot> load(@NonNull String orderId) {
        return orderRef(orderId).get().continueWith(task -> toSnapshot(task.getResult()));
    }

    /**
     * Theo dõi trạng thái thanh toán theo thời gian thực.
     *
     * <p>
     * Màn chờ xác nhận dùng cái này: admin bấm duyệt bên máy khác là màn hình của
     * khách đổi ngay, không phải kéo để làm mới.
     * </p>
     *
     * @return đăng ký để gỡ trong onDestroy
     */
    @NonNull
    public ListenerRegistration observe(@NonNull String orderId,
                                        @NonNull OnSnapshot listener) {
        return orderRef(orderId).addSnapshotListener((snapshot, error) -> {
            if (error != null || snapshot == null || !snapshot.exists()) {
                return;
            }
            listener.onChanged(toSnapshot(snapshot));
        });
    }

    /** Nhận trạng thái thanh toán mỗi khi đơn đổi. */
    public interface OnSnapshot {
        void onChanged(@NonNull PaymentSnapshot snapshot);
    }

    @NonNull
    private static PaymentSnapshot toSnapshot(@Nullable DocumentSnapshot doc) {
        if (doc == null || !doc.exists()) {
            return new PaymentSnapshot(null, null, 0L, null, null, null, null);
        }

        Map<String, Object> payment = readMap(doc.getData(), "paymentInfo");
        Map<String, Object> pricing = readMap(doc.getData(), "pricing");

        return new PaymentSnapshot(
                doc.getId(),
                doc.getString("orderCode") != null ? doc.getString("orderCode") : doc.getId(),
                readLong(pricing, "total"),
                parseMethod(readString(payment, "method")),
                parseStatus(readString(payment, "status")),
                readString(payment, "note"),
                doc.getString("orderStatus"));
    }

    // -------------------------------------------------------------------------
    // Chuyển khoản VietQR
    // -------------------------------------------------------------------------

    /**
     * Người mua báo đã chuyển khoản.
     *
     * <p>
     * Ghi hai chỗ trong một lần ghi nguyên tử: tạo bản ghi lượt trả trong
     * {@code payment_transactions}, và đưa đơn sang {@code PENDING} để admin thấy
     * mà đối soát. Tách rời hai thao tác này thì có lúc tồn tại lượt trả mồ côi
     * không gắn với đơn nào.
     * </p>
     *
     * @param proofImageUrl URL ảnh chụp màn hình chuyển khoản, có thể null
     */
    @NonNull
    public Task<Void> declareTransferred(@NonNull String orderId,
                                         @NonNull String transactionRef,
                                         @Nullable String proofImageUrl) {
        String uid = currentUid();
        if (uid == null) {
            return com.google.android.gms.tasks.Tasks.forException(
                    new IllegalStateException("Chua dang nhap"));
        }

        DocumentReference order = orderRef(orderId);
        DocumentReference tx = db.collection(FirestoreCollections.PAYMENT_TRANSACTIONS).document();

        return db.runTransaction(transaction -> {
            DocumentSnapshot orderDoc = transaction.get(order);
            PaymentSnapshot snapshot = toSnapshot(orderDoc);

            PaymentStateMachine.requireTransition(
                    snapshot.getMethod(), snapshot.getStatus(), PaymentStatus.PENDING);

            PaymentTransaction record = PaymentTransaction.newPending(
                    orderId, uid, snapshot.getMethod(), snapshot.getTotalVnd(), transactionRef);
            // Chép ảnh chứng từ vào luôn bản ghi lượt trả: màn đối soát ở phase 5.4
            // liệt kê hàng chục lượt chờ duyệt, đọc thêm document đơn cho từng dòng
            // là tốn đúng ngần ấy lượt đọc quota mỗi lần admin mở tab.
            record.setProofImageUrl(proofImageUrl);
            transaction.set(tx, record.toMap());

            Map<String, Object> updates = new HashMap<>();
            updates.put("paymentInfo.status", PaymentStatus.PENDING.name());
            updates.put("paymentInfo.transactionRef", transactionRef);
            updates.put("paymentInfo.proofImageUrl", proofImageUrl);
            updates.put("updatedAt", new Date());
            transaction.update(order, updates);

            return null;
        });
    }

    /**
     * Hết giờ chuyển khoản, huỷ lượt thanh toán.
     *
     * <p>
     * Chỉ đụng tới trạng thái thanh toán, <b>không</b> huỷ đơn hàng. Người mua vẫn
     * quay lại trả sau được, và hàng vẫn đang giữ trong kho cho họ.
     * </p>
     */
    @NonNull
    public Task<Void> expire(@NonNull String orderId) {
        DocumentReference order = orderRef(orderId);

        return db.runTransaction(transaction -> {
            PaymentSnapshot snapshot = toSnapshot(transaction.get(order));

            // Admin có thể đã duyệt xong ngay trước lúc đồng hồ chạy hết.
            // Không ném lỗi, chỉ lặng lẽ bỏ qua.
            if (!PaymentStateMachine.canTransition(
                    snapshot.getMethod(), snapshot.getStatus(), PaymentStatus.CANCELLED)) {
                return null;
            }

            Map<String, Object> updates = new HashMap<>();
            updates.put("paymentInfo.status", PaymentStatus.CANCELLED.name());
            updates.put("updatedAt", new Date());
            transaction.update(order, updates);

            return null;
        });
    }

    // -------------------------------------------------------------------------
    // Cổng thanh toán mô phỏng
    // -------------------------------------------------------------------------

    /**
     * Cổng mô phỏng báo trả tiền thành công.
     *
     * <p>
     * <b>Không có giao dịch thật nào ở đây.</b> Đây là đường dành riêng cho ví mô
     * phỏng, nên {@link PaymentStateMachine} chỉ cho đi tắt {@code UNPAID → PAID}
     * với đúng {@link PaymentMethod#EWALLET} và {@link PaymentMethod#COD}. Đơn
     * chuyển khoản gọi vào đây sẽ bị ném lỗi ngay.
     * </p>
     *
     * <p>
     * Đưa luôn đơn sang {@code CONFIRMED} trong cùng transaction: tiền coi như đã
     * về thì không có lý do gì để đơn còn nằm chờ xác nhận.
     * </p>
     */
    @NonNull
    public Task<Void> markPaidBySimulatedGateway(@NonNull String orderId,
                                                 @NonNull String transactionRef) {
        String uid = currentUid();
        if (uid == null) {
            return com.google.android.gms.tasks.Tasks.forException(
                    new IllegalStateException("Chua dang nhap"));
        }

        DocumentReference order = orderRef(orderId);
        DocumentReference tx = db.collection(FirestoreCollections.PAYMENT_TRANSACTIONS).document();

        return db.runTransaction(transaction -> {
            DocumentSnapshot orderDoc = transaction.get(order);
            PaymentSnapshot snapshot = toSnapshot(orderDoc);

            if (snapshot.getMethod() != PaymentMethod.EWALLET) {
                throw new com.google.firebase.firestore.FirebaseFirestoreException(
                        "Cong mo phong chi dung cho vi dien tu",
                        com.google.firebase.firestore.FirebaseFirestoreException.Code.ABORTED);
            }

            PaymentStateMachine.requireTransition(
                    snapshot.getMethod(), snapshot.getStatus(), PaymentStatus.PAID);

            PaymentTransaction record = PaymentTransaction.newPending(
                    orderId, uid, snapshot.getMethod(), snapshot.getTotalVnd(), transactionRef);
            record.transitionTo(PaymentStatus.PAID, null);
            record.setNote("Cong thanh toan mo phong");
            transaction.set(tx, record.toMap());

            Date now = new Date();

            Map<String, Object> updates = new HashMap<>();
            updates.put("paymentInfo.status", PaymentStatus.PAID.name());
            updates.put("paymentInfo.paidAt", now);
            updates.put("paymentInfo.transactionRef", transactionRef);
            updates.put("orderStatus", "CONFIRMED");
            updates.put("statusHistory", appendConfirmed(orderDoc, now));
            updates.put("updatedAt", now);
            transaction.update(order, updates);

            return null;
        });
    }

    /** Nối một mốc CONFIRMED vào lịch sử trạng thái đang có. */
    @NonNull
    private static List<Map<String, Object>> appendConfirmed(@Nullable DocumentSnapshot orderDoc,
                                                             @NonNull Date now) {
        List<Map<String, Object>> history = new ArrayList<>();

        if (orderDoc != null) {
            Object raw = orderDoc.get("statusHistory");
            if (raw instanceof List) {
                for (Object entry : (List<?>) raw) {
                    if (entry instanceof Map) {
                        //noinspection unchecked
                        history.add(new HashMap<>((Map<String, Object>) entry));
                    }
                }
            }
        }

        Map<String, Object> confirmed = new HashMap<>();
        confirmed.put("status", "CONFIRMED");
        confirmed.put("timestamp", now);
        confirmed.put("note", "Da thanh toan qua cong mo phong");
        history.add(confirmed);

        return history;
    }

    // -------------------------------------------------------------------------
    // Đọc dữ liệu lồng nhau
    // -------------------------------------------------------------------------

    @Nullable
    private static Map<String, Object> readMap(@Nullable Map<String, Object> data,
                                               @NonNull String key) {
        if (data == null) {
            return null;
        }
        Object value = data.get(key);
        if (value instanceof Map) {
            //noinspection unchecked
            return (Map<String, Object>) value;
        }
        return null;
    }

    @Nullable
    private static String readString(@Nullable Map<String, Object> data, @NonNull String key) {
        if (data == null) {
            return null;
        }
        Object value = data.get(key);
        return value instanceof String ? (String) value : null;
    }

    private static long readLong(@Nullable Map<String, Object> data, @NonNull String key) {
        if (data == null) {
            return 0L;
        }
        Object value = data.get(key);
        return value instanceof Number ? ((Number) value).longValue() : 0L;
    }

    @Nullable
    private static PaymentMethod parseMethod(@Nullable String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return PaymentMethod.valueOf(raw);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @Nullable
    private static PaymentStatus parseStatus(@Nullable String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return PaymentStatus.valueOf(raw);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
