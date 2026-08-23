package com.example.phoneshopapp.models;

import com.example.phoneshopapp.utils.PaymentStateMachine;

import java.util.Date;

public class PaymentInfo {
    private PaymentMethod method;
    private PaymentStatus status;
    private Date paidAt;
    private String transactionId; // For non-COD methods

    /**
     * Nội dung chuyển khoản người mua ghi khi quét VietQR.
     *
     * <p>
     * Khác {@link #transactionId} ở chỗ: transactionId do app sinh ra, còn cái này
     * là chuỗi admin dò trong sao kê ngân hàng để đối chiếu.
     * </p>
     */
    private String transactionRef;

    /** Uid admin đã bấm xác nhận. Để truy ra ai duyệt khi số liệu lệch. */
    private String confirmedByAdminUid;

    /** Ghi chú của admin lúc xác nhận hoặc từ chối. */
    private String note;

    /**
     * Ảnh chụp màn hình chuyển khoản do người mua dán vào.
     *
     * <p>
     * Là URL ảnh có sẵn trên mạng, KHÔNG phải file upload — Cloud Storage cần
     * Blaze plan. Dùng lại đường nhập ảnh bằng URL ở {@code data/image/}.
     * </p>
     */
    private String proofImageUrl;

    public PaymentInfo() {
        // Default constructor required for calls to DataSnapshot.getValue(PaymentInfo.class)
    }

    public PaymentInfo(PaymentMethod method) {
        this.method = method;
        // UNPAID chứ không PENDING: đơn vừa tạo là chưa trả gì cả, còn PENDING
        // mang nghĩa đã khởi tạo giao dịch và đang chờ admin đối chiếu.
        this.status = PaymentStatus.UNPAID;
    }

    public PaymentInfo(PaymentMethod method, PaymentStatus status) {
        this.method = method;
        this.status = status;
    }

    // Getters and setters
    public PaymentMethod getMethod() { return method; }
    public void setMethod(PaymentMethod method) { this.method = method; }

    public PaymentStatus getStatus() { return status; }
    public void setStatus(PaymentStatus status) { this.status = status; }

    public Date getPaidAt() { return paidAt; }
    public void setPaidAt(Date paidAt) { this.paidAt = paidAt; }

    public String getTransactionId() { return transactionId; }
    public void setTransactionId(String transactionId) { this.transactionId = transactionId; }

    public String getTransactionRef() { return transactionRef; }
    public void setTransactionRef(String transactionRef) { this.transactionRef = transactionRef; }

    public String getConfirmedByAdminUid() { return confirmedByAdminUid; }
    public void setConfirmedByAdminUid(String confirmedByAdminUid) {
        this.confirmedByAdminUid = confirmedByAdminUid;
    }

    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }

    public String getProofImageUrl() { return proofImageUrl; }
    public void setProofImageUrl(String proofImageUrl) { this.proofImageUrl = proofImageUrl; }

    // Helper methods
    public String getMethodDisplayName() {
        return method != null ? method.getDisplayName() : "N/A";
    }

    public String getStatusDisplayName() {
        return status != null ? status.getDisplayName() : "N/A";
    }

    public boolean isPaid() {
        return status == PaymentStatus.PAID;
    }

    public boolean isPending() {
        return status == PaymentStatus.PENDING;
    }

    /** Chưa trả đồng nào và cũng chưa khởi tạo giao dịch nào. */
    public boolean isUnpaid() {
        return status == PaymentStatus.UNPAID;
    }

    public boolean isFailed() {
        return status == PaymentStatus.FAILED;
    }

    public boolean isCOD() {
        return method == PaymentMethod.COD;
    }

    /**
     * Chuyển sang một trạng thái mới sau khi hỏi bảng chuyển trạng thái.
     *
     * <p>
     * Mọi chỗ đổi trạng thái thanh toán nên đi qua đây thay vì gọi thẳng
     * {@link #setStatus}, để không có nhánh nào tự ý nhảy cóc — ví dụ ghi nhận đã
     * thu tiền cho một giao dịch từng thất bại.
     * </p>
     *
     * <p>
     * Kiểm tra có tính đến {@link #method}: chỉ COD mới được đi tắt
     * {@code UNPAID → PAID}. Chuyển khoản và ví mô phỏng bắt buộc qua
     * {@code PENDING} rồi chờ admin đối chiếu.
     * </p>
     *
     * @throws IllegalStateException khi bước chuyển không hợp lệ
     */
    public void transitionTo(PaymentStatus target) {
        PaymentStateMachine.requireTransition(this.method, this.status, target);
        this.status = target;

        if (target == PaymentStatus.PAID) {
            this.paidAt = new Date();
        }
    }

    /**
     * @deprecated Đặt thẳng trạng thái, bỏ qua mọi kiểm tra. Dùng
     *             {@link #transitionTo(PaymentStatus)}. Giữ lại để không phá các
     *             chỗ gọi cũ, sẽ gỡ khi phase 5.3 viết lại luồng thanh toán.
     */
    @Deprecated
    public void markAsPaid() {
        transitionTo(PaymentStatus.PAID);
    }

    /**
     * @deprecated Xem {@link #markAsPaid()}. Dùng
     *             {@link #transitionTo(PaymentStatus)}.
     */
    @Deprecated
    public void markAsFailed() {
        transitionTo(PaymentStatus.FAILED);
    }
}