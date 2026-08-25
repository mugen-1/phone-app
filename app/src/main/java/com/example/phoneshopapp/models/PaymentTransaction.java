package com.example.phoneshopapp.models;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.phoneshopapp.utils.PaymentStateMachine;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/**
 * Một lượt trả tiền cho đơn hàng.
 *
 * <p>
 * Khác {@link PaymentInfo} ở chỗ: {@code PaymentInfo} nằm trong document đơn và
 * chỉ giữ tình trạng <b>hiện tại</b>, còn mỗi lượt trả — kể cả lượt hỏng rồi trả
 * lại — là một document riêng ở đây. Nhờ vậy admin đối chiếu sao kê ngân hàng vẫn
 * lần ra được lượt nào ứng với khoản tiền nào, thay vì chỉ thấy kết quả cuối.
 * </p>
 *
 * <p>
 * Ánh xạ tay chứ không dùng {@code toObject()} — quy ước JavaBean của Firestore
 * hay đổi tên field boolean và enum không phải lúc nào cũng khớp.
 * </p>
 */
public class PaymentTransaction {

    private String id;
    private String orderId;
    private String uid;
    private PaymentMethod method;
    private long amountVnd;
    private PaymentStatus status;
    private String transactionRef;
    private String note;
    private String proofImageUrl;
    private String confirmedByAdminUid;
    private Date createdAt;
    private Date confirmedAt;

    public PaymentTransaction() {
        // Constructor rỗng
    }

    /** Dựng bản ghi cho một lượt trả vừa khởi tạo. */
    @NonNull
    public static PaymentTransaction newPending(@NonNull String orderId,
                                                @NonNull String uid,
                                                @NonNull PaymentMethod method,
                                                long amountVnd,
                                                @Nullable String transactionRef) {
        PaymentTransaction tx = new PaymentTransaction();
        tx.orderId = orderId;
        tx.uid = uid;
        tx.method = method;
        tx.amountVnd = amountVnd;
        tx.status = PaymentStatus.PENDING;
        tx.transactionRef = transactionRef;
        tx.createdAt = new Date();
        return tx;
    }

    /** Đọc lại từ Firestore, bỏ qua field thiếu thay vì ném lỗi. */
    @NonNull
    public static PaymentTransaction fromDocument(@NonNull DocumentSnapshot doc) {
        PaymentTransaction tx = new PaymentTransaction();
        tx.id = doc.getId();
        tx.orderId = doc.getString("orderId");
        tx.uid = doc.getString("uid");
        tx.transactionRef = doc.getString("transactionRef");
        tx.note = doc.getString("note");
        tx.proofImageUrl = doc.getString("proofImageUrl");
        tx.confirmedByAdminUid = doc.getString("confirmedByAdminUid");
        tx.createdAt = doc.getDate("createdAt");
        tx.confirmedAt = doc.getDate("confirmedAt");

        Long amount = doc.getLong("amountVnd");
        tx.amountVnd = amount != null ? amount : 0L;

        // Enum lạ thì để null còn hơn ném lỗi làm hỏng cả danh sách giao dịch
        String methodStr = doc.getString("method");
        if (methodStr != null) {
            try {
                tx.method = PaymentMethod.valueOf(methodStr);
            } catch (IllegalArgumentException ignored) {
                tx.method = null;
            }
        }

        String statusStr = doc.getString("status");
        if (statusStr != null) {
            try {
                tx.status = PaymentStatus.valueOf(statusStr);
            } catch (IllegalArgumentException ignored) {
                tx.status = null;
            }
        }

        return tx;
    }

    /**
     * Chuyển thành map để ghi xuống Firestore.
     *
     * <p>
     * Enum ghi bằng {@code name()} chứ không phải {@code toString()} —
     * {@code toString()} đã bị ghi đè thành tên tiếng Việt, ghi xuống là đọc lại
     * bằng {@code valueOf()} sẽ hỏng.
     * </p>
     */
    @NonNull
    public Map<String, Object> toMap() {
        Map<String, Object> map = new HashMap<>();
        map.put("orderId", orderId);
        map.put("uid", uid);
        map.put("method", method != null ? method.name() : null);
        map.put("amountVnd", amountVnd);
        map.put("status", status != null ? status.name() : null);
        map.put("transactionRef", transactionRef);
        map.put("note", note);
        map.put("proofImageUrl", proofImageUrl);
        map.put("confirmedByAdminUid", confirmedByAdminUid);
        map.put("createdAt", createdAt);
        map.put("confirmedAt", confirmedAt);
        return map;
    }

    public String getId() { return id; }

    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }

    public String getUid() { return uid; }
    public void setUid(String uid) { this.uid = uid; }

    public PaymentMethod getMethod() { return method; }
    public void setMethod(PaymentMethod method) { this.method = method; }

    public long getAmountVnd() { return amountVnd; }
    public void setAmountVnd(long amountVnd) { this.amountVnd = amountVnd; }

    public PaymentStatus getStatus() { return status; }

    public String getTransactionRef() { return transactionRef; }
    public void setTransactionRef(String transactionRef) { this.transactionRef = transactionRef; }

    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }

    /**
     * Ảnh chụp màn hình chuyển khoản người mua dán vào, có thể null.
     *
     * <p>
     * Chép lại vào chính bản ghi lượt trả chứ không chỉ để trong
     * {@code orders.paymentInfo}: màn đối soát của admin liệt kê hàng chục lượt
     * chờ duyệt, đọc thêm document đơn cho từng dòng là tốn đúng ngần ấy lượt
     * đọc quota mỗi lần mở tab.
     * </p>
     */
    public String getProofImageUrl() { return proofImageUrl; }
    public void setProofImageUrl(String proofImageUrl) { this.proofImageUrl = proofImageUrl; }

    public String getConfirmedByAdminUid() { return confirmedByAdminUid; }

    public Date getCreatedAt() { return createdAt; }

    public Date getConfirmedAt() { return confirmedAt; }

    /**
     * Đổi trạng thái lượt trả này, có canh bảng chuyển trạng thái.
     *
     * @param target    trạng thái mới
     * @param adminUid  uid admin thao tác, null nếu do hệ thống tự đổi
     * @throws IllegalStateException khi bước chuyển không hợp lệ
     */
    public void transitionTo(@NonNull PaymentStatus target, @Nullable String adminUid) {
        // Bản có method: chặn đơn chuyển khoản đi tắt UNPAID -> PAID
        PaymentStateMachine.requireTransition(this.method, this.status, target);
        this.status = target;

        if (target == PaymentStatus.PAID || target == PaymentStatus.FAILED) {
            this.confirmedAt = new Date();
            this.confirmedByAdminUid = adminUid;
        }
    }
}
