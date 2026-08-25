package com.example.phoneshopapp.models;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/**
 * Một dòng nhật ký thao tác quản trị liên quan tới tiền.
 *
 * <p>
 * Sinh ra để trả lời đúng một câu hỏi: <b>ai đã duyệt khoản này?</b> Trạng thái
 * trong {@code payment_transactions} chỉ cho biết kết quả cuối cùng, còn nếu
 * admin duyệt nhầm rồi đơn bị khiếu nại thì không có gì đối chứng. Rules chặn cả
 * sửa lẫn xoá collection này, nên một khi đã ghi là không gỡ được.
 * </p>
 */
public class AuditLogEntry {

    /** Admin xác nhận đã nhận được tiền của một lượt chuyển khoản. */
    public static final String ACTION_PAYMENT_CONFIRMED = "PAYMENT_CONFIRMED";

    /** Admin từ chối một lượt chuyển khoản, kèm lý do trong {@code note}. */
    public static final String ACTION_PAYMENT_REJECTED = "PAYMENT_REJECTED";

    private final String action;
    private final String adminUid;
    private final String orderId;
    private final long amountVnd;
    private final String note;
    private final Date createdAt;

    public AuditLogEntry(@NonNull String action,
                         @NonNull String adminUid,
                         @NonNull String orderId,
                         long amountVnd,
                         @Nullable String note) {
        this.action = action;
        this.adminUid = adminUid;
        this.orderId = orderId;
        this.amountVnd = amountVnd;
        this.note = note;
        this.createdAt = new Date();
    }

    public String getAction() { return action; }

    public String getAdminUid() { return adminUid; }

    public String getOrderId() { return orderId; }

    public long getAmountVnd() { return amountVnd; }

    @Nullable
    public String getNote() { return note; }

    public Date getCreatedAt() { return createdAt; }

    /** Chuyển thành map để ghi xuống Firestore. */
    @NonNull
    public Map<String, Object> toMap() {
        Map<String, Object> map = new HashMap<>();
        map.put("action", action);
        map.put("adminUid", adminUid);
        map.put("orderId", orderId);
        map.put("amountVnd", amountVnd);
        map.put("note", note);
        map.put("createdAt", createdAt);
        return map;
    }
}
