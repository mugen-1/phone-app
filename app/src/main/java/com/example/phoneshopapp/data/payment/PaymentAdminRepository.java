package com.example.phoneshopapp.data.payment;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.phoneshopapp.data.FirestoreCollections;
import com.example.phoneshopapp.models.AuditLogEntry;
import com.example.phoneshopapp.models.PaymentMethod;
import com.example.phoneshopapp.models.PaymentStatus;
import com.example.phoneshopapp.models.PaymentTransaction;
import com.example.phoneshopapp.utils.PaymentStateMachine;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Đối soát thanh toán phía admin.
 *
 * <p>
 * Roadmap gốc để IPN webhook của cổng thanh toán tự chốt trạng thái. Webhook là
 * một HTTPS Cloud Function, tức Blaze plan, nên chỗ đó được thay bằng người thật
 * đối chiếu sao kê rồi bấm duyệt — cũng là cách phần lớn shop nhỏ đang vận hành.
 * </p>
 *
 * <p>
 * Mỗi lần duyệt hay từ chối là <b>một transaction Firestore duy nhất</b> chạm vào
 * bốn chỗ: bản ghi lượt trả, document đơn, tồn kho (khi từ chối) và nhật ký
 * {@code audit_log}. Tách ra nhiều lần ghi thì chỉ cần mất mạng giữa chừng là sổ
 * sách lệch — ví dụ lượt trả ghi PAID mà đơn vẫn nằm chờ.
 * </p>
 */
public class PaymentAdminRepository {

    /** Quá mốc này mà chưa ai duyệt thì cảnh báo cam. */
    public static final long OVERDUE_WARNING_MS = 24L * 60 * 60 * 1000;

    /** Quá mốc này là đỏ — khách đã chờ tới ngày thứ ba. */
    public static final long OVERDUE_CRITICAL_MS = 72L * 60 * 60 * 1000;

    /**
     * Trần số lượt chờ duyệt tải về một lần.
     *
     * <p>
     * Spark plan chỉ có 50.000 lượt đọc mỗi ngày, mà listener này chạy lại mỗi
     * lần dữ liệu đổi. Hàng chờ vượt quá con số này nghĩa là shop đã bỏ đối soát
     * quá lâu, lúc đó cắt bớt danh sách không phải vấn đề lớn nhất.
     * </p>
     */
    private static final int PENDING_LIMIT = 200;

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    /** Nhận lại hàng chờ duyệt mỗi khi có thay đổi. */
    public interface PendingListener {
        void onChanged(@NonNull List<PaymentTransaction> transactions);

        void onError(@NonNull Exception e);
    }

    @Nullable
    private static String currentUid() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user != null ? user.getUid() : null;
    }

    /**
     * Theo dõi các lượt trả đang chờ đối soát, cũ nhất lên đầu.
     *
     * <p>
     * Sắp xếp tăng dần theo {@code createdAt} vừa đúng yêu cầu "cũ nhất trước",
     * vừa tự đẩy các lượt quá hạn lên đầu danh sách — quá hạn theo định nghĩa là
     * lượt cũ nhất, không cần sắp xếp lại lần nữa ở tầng UI.
     * </p>
     *
     * <p>
     * Cần composite index {@code status ASC + createdAt ASC}, đã khai trong
     * {@code firestore.indexes.json}.
     * </p>
     *
     * @return đăng ký để gỡ trong onDestroyView
     */
    @NonNull
    public ListenerRegistration observePending(@NonNull PendingListener listener) {
        return db.collection(FirestoreCollections.PAYMENT_TRANSACTIONS)
                .whereEqualTo("status", PaymentStatus.PENDING.name())
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limit(PENDING_LIMIT)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        listener.onError(error);
                        return;
                    }
                    if (snapshot == null) {
                        return;
                    }

                    List<PaymentTransaction> items = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        items.add(PaymentTransaction.fromDocument(doc));
                    }
                    listener.onChanged(items);
                });
    }

    // -------------------------------------------------------------------------
    // Xác nhận đã nhận tiền
    // -------------------------------------------------------------------------

    /**
     * Admin đối chiếu sao kê xong và xác nhận tiền đã về.
     *
     * <p>
     * Đơn đang chờ xác nhận thì đưa luôn sang {@code CONFIRMED}: tiền đã về mà đơn
     * còn nằm chờ là trạng thái không có nghĩa. Đơn đã đi xa hơn (đang giao, đã
     * giao) thì giữ nguyên, không kéo ngược.
     * </p>
     *
     * @param transactionId id document trong {@code payment_transactions}
     */
    @NonNull
    public Task<Void> confirm(@NonNull String transactionId) {
        String adminUid = currentUid();
        if (adminUid == null) {
            return Tasks.forException(new IllegalStateException("Chưa đăng nhập"));
        }

        DocumentReference txRef = db.collection(FirestoreCollections.PAYMENT_TRANSACTIONS)
                .document(transactionId);
        DocumentReference auditRef = db.collection(FirestoreCollections.AUDIT_LOG).document();

        return db.runTransaction(transaction -> {
            // ---- ĐỌC ---- (Firestore bắt buộc đọc hết trước khi ghi)
            PaymentTransaction record = requirePending(transaction.get(txRef));

            DocumentReference orderRef = db.collection(FirestoreCollections.ORDERS)
                    .document(record.getOrderId());
            DocumentSnapshot orderDoc = transaction.get(orderRef);
            if (!orderDoc.exists()) {
                throw new IllegalStateException("Không tìm thấy đơn hàng của lượt thanh toán này");
            }

            Map<String, Object> paymentInfo = readMap(orderDoc.getData(), "paymentInfo");
            PaymentMethod method = parseMethod(readString(paymentInfo, "method"));
            PaymentStatus current = parseStatus(readString(paymentInfo, "status"));

            // Chốt thu tiền là bước không lùi lại được, nên hỏi bảng trạng thái
            // trước khi ghi chứ không tin vào những gì màn hình đang hiện
            PaymentStateMachine.requireTransition(method, current, PaymentStatus.PAID);
            record.transitionTo(PaymentStatus.PAID, adminUid);

            // ---- GHI ----
            Date now = new Date();

            transaction.update(txRef, confirmationFields(PaymentStatus.PAID, adminUid, null, now));

            Map<String, Object> orderUpdates = new HashMap<>();
            orderUpdates.put("paymentInfo.status", PaymentStatus.PAID.name());
            orderUpdates.put("paymentInfo.paidAt", now);
            orderUpdates.put("paymentInfo.confirmedByAdminUid", adminUid);
            orderUpdates.put("updatedAt", now);

            if ("PENDING".equals(orderDoc.getString("orderStatus"))) {
                orderUpdates.put("orderStatus", "CONFIRMED");
                orderUpdates.put("statusHistory", FieldValue.arrayUnion(
                        historyEntry("CONFIRMED", "Đã đối soát và xác nhận nhận được tiền", now)));
            }

            transaction.update(orderRef, orderUpdates);

            transaction.set(auditRef, new AuditLogEntry(
                    AuditLogEntry.ACTION_PAYMENT_CONFIRMED,
                    adminUid,
                    record.getOrderId(),
                    record.getAmountVnd(),
                    null).toMap());

            return null;
        });
    }

    // -------------------------------------------------------------------------
    // Từ chối
    // -------------------------------------------------------------------------

    /**
     * Admin không tìm thấy khoản tiền tương ứng trong sao kê và từ chối lượt trả.
     *
     * <p>
     * Từ chối kéo theo <b>huỷ đơn và hoàn tồn kho</b> trong cùng transaction. Hoàn
     * kho mà để đơn sống tiếp thì hàng vừa trả về kho vừa đang được giữ cho một
     * đơn chưa trả tiền, bán tiếp là âm kho.
     * </p>
     *
     * <p>
     * Không cần bắn thông báo ở đây: đơn chuyển sang {@code CANCELLED} là cơ chế
     * theo dõi đơn của phase 4.2 trên máy người mua tự bắn. Admin cũng không ghi
     * được vào {@code notifications} của người khác — rules chỉ cho chính chủ.
     * </p>
     *
     * @param transactionId id document trong {@code payment_transactions}
     * @param reason        lý do từ chối, hiện lại cho người mua ở màn chờ xác nhận
     */
    @NonNull
    public Task<Void> reject(@NonNull String transactionId, @NonNull String reason) {
        String adminUid = currentUid();
        if (adminUid == null) {
            return Tasks.forException(new IllegalStateException("Chưa đăng nhập"));
        }

        String note = reason.trim();
        if (note.isEmpty()) {
            return Tasks.forException(new IllegalStateException("Phải ghi lý do từ chối"));
        }

        DocumentReference txRef = db.collection(FirestoreCollections.PAYMENT_TRANSACTIONS)
                .document(transactionId);
        DocumentReference auditRef = db.collection(FirestoreCollections.AUDIT_LOG).document();

        return db.runTransaction(transaction -> {
            // ---- ĐỌC ----
            PaymentTransaction record = requirePending(transaction.get(txRef));

            DocumentReference orderRef = db.collection(FirestoreCollections.ORDERS)
                    .document(record.getOrderId());
            DocumentSnapshot orderDoc = transaction.get(orderRef);
            if (!orderDoc.exists()) {
                throw new IllegalStateException("Không tìm thấy đơn hàng của lượt thanh toán này");
            }

            Map<String, Object> paymentInfo = readMap(orderDoc.getData(), "paymentInfo");
            PaymentMethod method = parseMethod(readString(paymentInfo, "method"));
            PaymentStatus current = parseStatus(readString(paymentInfo, "status"));

            PaymentStateMachine.requireTransition(method, current, PaymentStatus.FAILED);
            record.transitionTo(PaymentStatus.FAILED, adminUid);

            // Đơn đã huỷ từ trước thì kho đã được hoàn rồi, hoàn lần nữa là cộng khống
            String orderStatus = orderDoc.getString("orderStatus");
            boolean restoreStock = "PENDING".equals(orderStatus) || "CONFIRMED".equals(orderStatus);

            Map<String, Long> newStockByVariant = restoreStock
                    ? readRestoredStock(transaction, orderDoc)
                    : new LinkedHashMap<>();

            // ---- GHI ----
            Date now = new Date();

            transaction.update(txRef, confirmationFields(PaymentStatus.FAILED, adminUid, note, now));

            for (Map.Entry<String, Long> entry : newStockByVariant.entrySet()) {
                transaction.update(
                        db.collection(FirestoreCollections.PRODUCT_VARIANTS).document(entry.getKey()),
                        "inventory.stockQuantity", entry.getValue());
            }

            Map<String, Object> orderUpdates = new HashMap<>();
            orderUpdates.put("paymentInfo.status", PaymentStatus.FAILED.name());
            orderUpdates.put("paymentInfo.note", note);
            orderUpdates.put("paymentInfo.confirmedByAdminUid", adminUid);
            orderUpdates.put("updatedAt", now);

            if (restoreStock) {
                orderUpdates.put("orderStatus", "CANCELLED");
                orderUpdates.put("statusHistory", FieldValue.arrayUnion(
                        historyEntry("CANCELLED", "Từ chối thanh toán: " + note, now)));
            }

            transaction.update(orderRef, orderUpdates);

            transaction.set(auditRef, new AuditLogEntry(
                    AuditLogEntry.ACTION_PAYMENT_REJECTED,
                    adminUid,
                    record.getOrderId(),
                    record.getAmountVnd(),
                    note).toMap());

            return null;
        });
    }

    // -------------------------------------------------------------------------
    // Phần dùng chung
    // -------------------------------------------------------------------------

    /**
     * Đọc lượt trả và bắt buộc nó còn đang chờ duyệt.
     *
     * <p>
     * Hai admin cùng mở tab, cùng bấm duyệt một dòng thì người bấm sau đọc lại
     * trong transaction sẽ thấy trạng thái đã đổi và dừng ở đây, thay vì ghi đè
     * kết quả của người bấm trước.
     * </p>
     */
    @NonNull
    private static PaymentTransaction requirePending(@NonNull DocumentSnapshot txDoc) {
        if (!txDoc.exists()) {
            throw new IllegalStateException("Lượt thanh toán không còn tồn tại");
        }

        PaymentTransaction record = PaymentTransaction.fromDocument(txDoc);
        if (record.getStatus() != PaymentStatus.PENDING) {
            throw new IllegalStateException("Lượt thanh toán này đã được xử lý rồi");
        }
        if (record.getOrderId() == null || record.getOrderId().trim().isEmpty()) {
            throw new IllegalStateException("Lượt thanh toán thiếu mã đơn, không đối soát được");
        }
        return record;
    }

    /**
     * Bốn field admin được phép ghi lên bản ghi lượt trả.
     *
     * <p>
     * Đúng bằng danh sách trong {@code firestore.rules} — thêm field thứ năm vào
     * đây là rules từ chối cả lần ghi.
     * </p>
     */
    @NonNull
    private static Map<String, Object> confirmationFields(@NonNull PaymentStatus status,
                                                          @NonNull String adminUid,
                                                          @Nullable String note,
                                                          @NonNull Date now) {
        Map<String, Object> updates = new HashMap<>();
        updates.put("status", status.name());
        updates.put("note", note);
        updates.put("confirmedByAdminUid", adminUid);
        updates.put("confirmedAt", now);
        return updates;
    }

    /** Một mốc trong timeline trạng thái đơn. */
    @NonNull
    private static Map<String, Object> historyEntry(@NonNull String status,
                                                    @NonNull String note,
                                                    @NonNull Date now) {
        Map<String, Object> entry = new HashMap<>();
        entry.put("status", status);
        entry.put("timestamp", now);
        entry.put("note", note);
        return entry;
    }

    /**
     * Cộng dồn số lượng từng dòng hàng rồi đọc tồn kho hiện tại để tính tồn mới.
     *
     * <p>
     * Cộng dồn theo variant trước khi đọc vì một đơn có thể có hai dòng cùng trỏ
     * về một variant; đọc rồi ghi hai lần trong cùng transaction thì lần sau đè
     * lần trước và mất một phần số lượng hoàn.
     * </p>
     */
    @NonNull
    private Map<String, Long> readRestoredStock(
            @NonNull com.google.firebase.firestore.Transaction transaction,
            @NonNull DocumentSnapshot orderDoc) throws FirebaseFirestoreException {

        Map<String, Long> restoreByVariant = new LinkedHashMap<>();
        Object rawItems = orderDoc.get("items");
        if (rawItems instanceof List) {
            for (Object raw : (List<?>) rawItems) {
                if (!(raw instanceof Map)) {
                    continue;
                }
                //noinspection unchecked
                Map<String, Object> item = (Map<String, Object>) raw;
                Object variantId = item.get("variantId");
                if (variantId == null) {
                    continue;
                }
                String key = String.valueOf(variantId);
                restoreByVariant.put(key, restoreByVariant.getOrDefault(key, 0L)
                        + readLong(item, "quantity"));
            }
        }

        Map<String, Long> newStockByVariant = new LinkedHashMap<>();
        for (Map.Entry<String, Long> entry : restoreByVariant.entrySet()) {
            DocumentSnapshot variantDoc = transaction.get(
                    db.collection(FirestoreCollections.PRODUCT_VARIANTS).document(entry.getKey()));

            // Variant đã bị xoá thì bỏ qua, không hoàn kho vào chỗ không tồn tại
            if (!variantDoc.exists()) {
                continue;
            }

            Map<String, Object> inventory = readMap(variantDoc.getData(), "inventory");
            newStockByVariant.put(entry.getKey(),
                    readLong(inventory, "stockQuantity") + entry.getValue());
        }
        return newStockByVariant;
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
        //noinspection unchecked
        return value instanceof Map ? (Map<String, Object>) value : null;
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
