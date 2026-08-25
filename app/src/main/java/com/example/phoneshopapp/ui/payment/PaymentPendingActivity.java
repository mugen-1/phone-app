package com.example.phoneshopapp.ui.payment;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.phoneshopapp.MyOrdersActivity;
import com.example.phoneshopapp.OrderSuccessActivity;
import com.example.phoneshopapp.R;
import com.example.phoneshopapp.data.payment.PaymentRepository;
import com.example.phoneshopapp.models.PaymentStatus;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.firestore.ListenerRegistration;

/**
 * Màn chờ shop xác nhận đã nhận được tiền chuyển khoản.
 *
 * <p>
 * Không có webhook nào báo về vì project không dùng Cloud Functions. Thay vào đó
 * màn này lắng nghe thẳng document đơn: admin bấm duyệt ở máy khác là màn hình
 * của khách đổi ngay.
 * </p>
 *
 * <p>
 * Cố ý <b>không</b> bắt người dùng ngồi chờ. Đối soát thủ công có thể mất vài
 * giờ, nên luôn có lối thoát về danh sách đơn, và thông báo đẩy ở phase 4.2 sẽ
 * gọi họ quay lại khi có kết quả.
 * </p>
 */
public class PaymentPendingActivity extends AppCompatActivity {

    private static final String EXTRA_ORDER_ID = "order_id";

    private final PaymentRepository paymentRepository = new PaymentRepository();

    private String orderId;

    @Nullable
    private ListenerRegistration listener;

    private ImageView imageStatus;
    private TextView textStatusTitle;
    private TextView textStatusMessage;
    private TextView textOrderCode;
    private MaterialButton btnRetry;

    @NonNull
    public static Intent intentFor(@NonNull Context context, @NonNull String orderId) {
        Intent intent = new Intent(context, PaymentPendingActivity.class);
        intent.putExtra(EXTRA_ORDER_ID, orderId);
        return intent;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_payment_pending);

        orderId = getIntent().getStringExtra(EXTRA_ORDER_ID);
        if (orderId == null || orderId.trim().isEmpty()) {
            finish();
            return;
        }

        bindViews();
        observeOrder();
    }

    private void bindViews() {
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> goToMyOrders());

        imageStatus = findViewById(R.id.imageStatus);
        textStatusTitle = findViewById(R.id.textStatusTitle);
        textStatusMessage = findViewById(R.id.textStatusMessage);
        textOrderCode = findViewById(R.id.textOrderCode);
        btnRetry = findViewById(R.id.btnRetry);

        btnRetry.setOnClickListener(v -> {
            startActivity(PaymentActivity.intentFor(this, orderId));
            finish();
        });

        findViewById(R.id.btnMyOrders).setOnClickListener(v -> goToMyOrders());

        showWaiting();
    }

    private void observeOrder() {
        listener = paymentRepository.observe(orderId, snapshot -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }

            PaymentStatus status = snapshot.getStatus();
            if (status == null) {
                return;
            }

            switch (status) {
                case PAID:
                    goToSuccess(snapshot.getTotalVnd());
                    break;
                case FAILED:
                    showFailed(snapshot.getFailureNote(),
                            "CANCELLED".equals(snapshot.getOrderStatus()));
                    break;
                case CANCELLED:
                    showCancelled();
                    break;
                default:
                    textOrderCode.setText(getString(R.string.pending_order_code,
                            snapshot.getOrderCode()));
                    break;
            }
        });
    }

    private void showWaiting() {
        imageStatus.setImageResource(R.drawable.ic_check_circle);
        imageStatus.setColorFilter(ContextCompat.getColor(this, R.color.status_pending));
        textStatusTitle.setText(R.string.pending_waiting_title);
        textStatusMessage.setText(R.string.pending_waiting_message);
        btnRetry.setVisibility(View.GONE);
    }

    /**
     * Shop từ chối lượt chuyển khoản.
     *
     * @param note          lý do admin ghi lại, có thể null
     * @param orderCancelled đơn đã bị huỷ kèm theo hay chưa
     */
    private void showFailed(@Nullable String note, boolean orderCancelled) {
        imageStatus.setImageResource(R.drawable.ic_check_circle);
        imageStatus.setColorFilter(ContextCompat.getColor(this, R.color.error_color));
        textStatusTitle.setText(R.string.pending_failed_title);

        // Ghi chú của admin nói rõ vì sao bị từ chối — hữu ích hơn nhiều so với
        // một câu báo lỗi chung chung
        String reason = note != null && !note.trim().isEmpty()
                ? note : getString(R.string.pending_failed_message);

        // Admin từ chối là đơn bị huỷ và kho đã hoàn lại, không còn gì để trả
        // tiền nữa. Giấu nút thử lại thay vì để người mua bấm rồi ăn lỗi quyền.
        if (orderCancelled) {
            textStatusMessage.setText(
                    getString(R.string.pending_failed_cancelled_message, reason));
            btnRetry.setVisibility(View.GONE);
        } else {
            textStatusMessage.setText(reason);
            btnRetry.setVisibility(View.VISIBLE);
        }
    }

    private void showCancelled() {
        imageStatus.setImageResource(R.drawable.ic_check_circle);
        imageStatus.setColorFilter(ContextCompat.getColor(this, R.color.text_disabled));
        textStatusTitle.setText(R.string.pending_cancelled_title);
        textStatusMessage.setText(R.string.pending_cancelled_message);
        btnRetry.setVisibility(View.VISIBLE);
    }

    private void goToSuccess(long totalVnd) {
        Intent intent = new Intent(this, OrderSuccessActivity.class);
        intent.putExtra("order_id", orderId);
        intent.putExtra("total_amount", totalVnd);
        intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(intent);
        finish();
    }

    private void goToMyOrders() {
        Intent intent = new Intent(this, MyOrdersActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(intent);
        finish();
    }

    @Override
    public void onBackPressed() {
        // Về danh sách đơn thay vì quay lại màn quét QR đã hết vai trò
        goToMyOrders();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (listener != null) {
            listener.remove();
            listener = null;
        }
    }
}
