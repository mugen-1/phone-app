package com.example.phoneshopapp;

import com.example.phoneshopapp.utils.CurrencyUtils;

import android.content.Intent;
import android.os.Bundle;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import com.example.phoneshopapp.data.notification.FcmTokenRepository;
import com.example.phoneshopapp.utils.NotificationPermissionHelper;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textview.MaterialTextView;

public class OrderSuccessActivity extends AppCompatActivity {

    private MaterialTextView textOrderId;
    private MaterialTextView textTotalAmount;
    private MaterialTextView textEstimatedDelivery;
    private MaterialButton btnViewOrder;
    private MaterialButton btnContinueShopping;

    private String orderId;
    private long totalAmount;

    /** Đăng ký sẵn trước khi Activity STARTED, không đăng ký được lúc bấm nút. */
    private ActivityResultLauncher<String> notificationPermissionLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_order_success);

        notificationPermissionLauncher = registerForActivityResult(
                new ActivityResultContracts.RequestPermission(),
                granted -> NotificationPermissionHelper.onPermissionResult(
                        this, granted,
                        // Được đồng ý thì lưu token ngay để nhận thông báo từ lần này
                        FcmTokenRepository::syncCurrentToken));

        initViews();
        getIntentData();
        setupClickListeners();
        displayOrderInfo();

        // Hỏi quyền đúng lúc: vừa đặt hàng xong nên giá trị của thông báo đã rõ,
        // tỷ lệ đồng ý cao hơn nhiều so với hỏi ngay khi mở app
        NotificationPermissionHelper.requestIfNeeded(this, notificationPermissionLauncher);
    }

    private void initViews() {
        textOrderId = findViewById(R.id.textOrderId);
        textTotalAmount = findViewById(R.id.textTotalAmount);
        textEstimatedDelivery = findViewById(R.id.textEstimatedDelivery);
        btnViewOrder = findViewById(R.id.btnViewOrder);
        btnContinueShopping = findViewById(R.id.btnContinueShopping);
    }

    private void getIntentData() {
        Intent intent = getIntent();
        if (intent != null) {
            orderId = intent.getStringExtra("order_id");
            totalAmount = intent.getLongExtra("total_amount", 0L);
        }
    }

    private void setupClickListeners() {
        btnViewOrder.setOnClickListener(v -> {
            // TODO: Navigate to MyOrdersActivity or OrderDetailActivity
            Intent intent = new Intent(this, MyOrdersActivity.class);
            startActivity(intent);
            finish();
        });

        btnContinueShopping.setOnClickListener(v -> {
            // Navigate back to home
            Intent intent = new Intent(this, MainActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            finish();
        });
    }

    private void displayOrderInfo() {
        if (orderId != null) {
            textOrderId.setText("Mã đơn hàng: " + orderId);
        }

        if (totalAmount > 0) {
            textTotalAmount.setText("Tổng tiền: " + CurrencyUtils.formatVnd(totalAmount));
        }

        // Mock estimated delivery time (2-3 days from now)
        long currentTime = System.currentTimeMillis();
        long deliveryTime = currentTime + (2 * 24 * 60 * 60 * 1000); // 2 days
        java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.getDefault());
        String deliveryDate = sdf.format(new java.util.Date(deliveryTime));
        textEstimatedDelivery.setText("Dự kiến giao hàng: " + deliveryDate);
    }

    @Override
    public void onBackPressed() {
        super.onBackPressed();
        // Redirect to home instead of going back to checkout
        Intent intent = new Intent(this, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
        finish();
    }
}