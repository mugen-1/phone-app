package com.example.phoneshopapp.ui.payment;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.phoneshopapp.OrderSuccessActivity;
import com.example.phoneshopapp.R;
import com.example.phoneshopapp.data.payment.PaymentRepository;
import com.example.phoneshopapp.utils.CurrencyUtils;
import com.example.phoneshopapp.utils.LuhnValidator;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.Locale;
import java.util.Random;

/**
 * Cổng thanh toán mô phỏng cho đơn ví điện tử.
 *
 * <p>
 * <b>Không có giao dịch thật nào ở đây.</b> Màn hình cố ý dựng giống cổng thanh
 * toán thật — chọn ngân hàng, nhập số thẻ, nhập OTP — nhưng số thẻ là số giả và
 * OTP nào cũng qua. Chính vì trông giống thật nên banner đỏ ở đầu màn là bắt
 * buộc và không có đường nào ẩn nó đi.
 * </p>
 *
 * <p>
 * Tích hợp cổng thật (VNPay, MoMo) cần ký HMAC-SHA512 bằng secret đặt ở server và
 * cần URL công khai nhận IPN — cả hai đều là Cloud Function, tức phải nâng Blaze.
 * </p>
 */
public class SimulatedGatewayActivity extends AppCompatActivity {

    private static final String TAG = "SimulatedGateway";

    private static final String EXTRA_ORDER_ID = "order_id";
    private static final String EXTRA_TOTAL_VND = "total_vnd";

    /** Chờ giả lập cho giống lúc cổng thật đang xử lý. */
    private static final long FAKE_PROCESSING_MILLIS = 2000L;

    /** OTP duy nhất được chấp nhận, ghi sẵn ngay trên màn hình. */
    private static final String ACCEPTED_OTP = "000000";

    private final PaymentRepository paymentRepository = new PaymentRepository();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private String orderId;
    private long totalVnd;

    private BankOptionAdapter bankAdapter;
    private TextInputEditText inputCardNumber;
    private TextInputEditText inputOtp;
    private TextInputLayout layoutOtp;
    private MaterialButton btnPay;
    private ProgressBar progressBar;
    private View layoutDemoSwitch;
    private RadioGroup radioGroupOutcome;

    @NonNull
    public static Intent intentFor(@NonNull Context context,
                                   @NonNull String orderId,
                                   long totalVnd) {
        Intent intent = new Intent(context, SimulatedGatewayActivity.class);
        intent.putExtra(EXTRA_ORDER_ID, orderId);
        intent.putExtra(EXTRA_TOTAL_VND, totalVnd);
        return intent;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_simulated_gateway);

        orderId = getIntent().getStringExtra(EXTRA_ORDER_ID);
        totalVnd = getIntent().getLongExtra(EXTRA_TOTAL_VND, 0L);

        if (orderId == null || orderId.trim().isEmpty()) {
            Toast.makeText(this, R.string.payment_order_missing, Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        bindViews();
    }

    private void bindViews() {
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> confirmAbort());

        TextView textAmount = findViewById(R.id.textAmount);
        textAmount.setText(getString(R.string.gateway_amount, CurrencyUtils.formatVnd(totalVnd)));

        inputCardNumber = findViewById(R.id.inputCardNumber);
        inputOtp = findViewById(R.id.inputOtp);
        layoutOtp = findViewById(R.id.layoutOtp);
        btnPay = findViewById(R.id.btnPay);
        progressBar = findViewById(R.id.progressGateway);
        layoutDemoSwitch = findViewById(R.id.layoutDemoSwitch);
        radioGroupOutcome = findViewById(R.id.radioGroupOutcome);

        RecyclerView recyclerBanks = findViewById(R.id.recyclerBanks);
        bankAdapter = new BankOptionAdapter();
        recyclerBanks.setLayoutManager(new LinearLayoutManager(this));
        recyclerBanks.setAdapter(bankAdapter);

        btnPay.setOnClickListener(v -> onPayClicked());

        // Công tắc chọn kết quả nằm sau thao tác nhấn giữ banner: người xem demo
        // không vô tình thấy, nhưng người trình bày bật ra được để diễn nhánh lỗi
        findViewById(R.id.bannerSimulation).setOnLongClickListener(v -> {
            layoutDemoSwitch.setVisibility(
                    layoutDemoSwitch.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            return true;
        });
    }

    private void onPayClicked() {
        String cardNumber = text(inputCardNumber);
        String otp = text(inputOtp);

        if (!LuhnValidator.isValid(cardNumber)) {
            // Số thẻ giả, nhưng vẫn bắt qua Luhn cho giống cổng thật
            inputCardNumber.setError(getString(R.string.gateway_card_invalid));
            return;
        }

        if (!ACCEPTED_OTP.equals(otp)) {
            layoutOtp.setError(getString(R.string.gateway_otp_invalid));
            return;
        }
        layoutOtp.setError(null);

        setProcessing(true);

        // Chờ giả lập rồi mới trả kết quả
        handler.postDelayed(this::finishProcessing, FAKE_PROCESSING_MILLIS);
    }

    private void finishProcessing() {
        if (isFinishing() || isDestroyed()) {
            return;
        }

        boolean success = radioGroupOutcome.getCheckedRadioButtonId() == R.id.radioOutcomeSuccess;

        if (!success) {
            setProcessing(false);
            showFailure();
            return;
        }

        String reference = buildReference();

        paymentRepository.markPaidBySimulatedGateway(orderId, reference)
                .addOnSuccessListener(unused -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    goToSuccess();
                })
                .addOnFailureListener(e -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    Log.e(TAG, "Khong ghi nhan duoc thanh toan mo phong", e);
                    setProcessing(false);
                    Toast.makeText(this, R.string.gateway_write_failed, Toast.LENGTH_LONG).show();
                });
    }

    /** Mã giao dịch giả, đủ để phân biệt các lượt trả với nhau trong nhật ký. */
    @NonNull
    private String buildReference() {
        int suffix = new Random().nextInt(900000) + 100000;
        return String.format(Locale.US, "SIM-%s-%d", bankAdapter.getSelectedBankLabel()
                .replaceAll("\\s+", "").toUpperCase(Locale.US), suffix);
    }

    private void showFailure() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.gateway_failed_title)
                .setMessage(R.string.gateway_failed_message)
                .setPositiveButton(R.string.gateway_failed_retry, null)
                .setNegativeButton(R.string.gateway_failed_back, (d, w) -> finish())
                .show();
    }

    private void goToSuccess() {
        Intent intent = new Intent(this, OrderSuccessActivity.class);
        intent.putExtra("order_id", orderId);
        intent.putExtra("total_amount", totalVnd);
        intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivity(intent);
        finish();
    }

    private void setProcessing(boolean processing) {
        progressBar.setVisibility(processing ? View.VISIBLE : View.GONE);
        btnPay.setEnabled(!processing);
        inputCardNumber.setEnabled(!processing);
        inputOtp.setEnabled(!processing);
    }

    /**
     * Hỏi lại trước khi thoát giữa chừng.
     *
     * <p>
     * Đơn đã tạo rồi, thoát ở đây chỉ là chưa trả tiền chứ không mất đơn. Nói rõ
     * để người dùng không tưởng mình vừa làm hỏng đơn hàng.
     * </p>
     */
    private void confirmAbort() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.gateway_abort_title)
                .setMessage(R.string.gateway_abort_message)
                .setPositiveButton(R.string.gateway_abort_confirm, (d, w) -> finish())
                .setNegativeButton(R.string.gateway_abort_stay, null)
                .show();
    }

    @Override
    public void onBackPressed() {
        confirmAbort();
    }

    @NonNull
    private static String text(@NonNull TextInputEditText field) {
        return field.getText() == null ? "" : field.getText().toString().trim();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Bỏ tác vụ chờ giả lập, không thì nó chạy tiếp trên Activity đã huỷ
        handler.removeCallbacksAndMessages(null);
    }
}
