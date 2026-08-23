package com.example.phoneshopapp.models;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.firestore.DocumentSnapshot;

import java.util.Date;

/**
 * Một dòng trong trung tâm thông báo.
 *
 * <p>
 * Tên là {@code AppNotification} chứ không phải {@code Notification} để không đụng
 * {@link android.app.Notification} — hai lớp cùng tên trong một file import là
 * nguồn lỗi rất khó thấy.
 * </p>
 *
 * <p>
 * Cố tình ánh xạ tay từ {@link DocumentSnapshot} thay vì dùng {@code toObject()}.
 * Firestore đặt tên field theo quy ước JavaBean, nên getter {@code isRead()} sẽ bị
 * ánh xạ thành field {@code read} chứ không phải {@code isRead} như tài liệu đang
 * ghi — ánh xạ tay thì tên field luôn đúng như những gì client ghi xuống.
 * </p>
 */
public class AppNotification {

    private String id;
    private String userId;
    private String orderId;
    private String orderCode;
    private String type;
    private String status;
    private String title;
    private String body;
    private boolean read;
    private Date createdAt;

    public AppNotification() {
        // Constructor rỗng
    }

    /** Dựng từ document Firestore, bỏ qua field thiếu thay vì ném lỗi. */
    @NonNull
    public static AppNotification fromDocument(@NonNull DocumentSnapshot doc) {
        AppNotification item = new AppNotification();
        item.id = doc.getId();
        item.userId = doc.getString("userId");
        item.orderId = doc.getString("orderId");
        item.orderCode = doc.getString("orderCode");
        item.type = doc.getString("type");
        item.status = doc.getString("status");
        item.title = doc.getString("title");
        item.body = doc.getString("body");

        Boolean readFlag = doc.getBoolean("isRead");
        item.read = readFlag != null && readFlag;

        item.createdAt = doc.getDate("createdAt");
        return item;
    }

    public String getId() { return id; }

    public String getUserId() { return userId; }

    @Nullable
    public String getOrderId() { return orderId; }

    public String getOrderCode() { return orderCode; }

    public String getType() { return type; }

    /** Trạng thái đơn lúc bắn thông báo, dùng để chọn màu chấm tròn. */
    @Nullable
    public String getStatus() { return status; }

    public String getTitle() { return title; }

    public String getBody() { return body; }

    public boolean isRead() { return read; }

    /** Đổi tại chỗ sau khi đánh dấu đã đọc, để không phải tải lại cả trang. */
    public void setRead(boolean read) { this.read = read; }

    @Nullable
    public Date getCreatedAt() { return createdAt; }
}
