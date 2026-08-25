package com.example.phoneshopapp.ui.payment;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.util.Log;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.phoneshopapp.R;
import com.example.phoneshopapp.data.config.BankAccountRepository;
import com.example.phoneshopapp.data.image.ProductImageSource;
import com.example.phoneshopapp.data.image.UrlImageSource;
import com.example.phoneshopapp.data.payment.PaymentRepository;
import com.example.phoneshopapp.models.BankAccountConfig;
import com.example.phoneshopapp.models.PaymentMethod;
import com.example.phoneshopapp.utils.CurrencyUtils;
import com.example.phoneshopapp.utils.QrBitmapUtils;
import com.example.phoneshopapp.utils.QrImageSaver;
import com.example.phoneshopapp.utils.VietQrGenerator;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;

import java.util.Locale;

/**
 * Màn thanh toán, rẽ nhánh theo cách trả tiền của đơn.
 *
 * <p>
 * Đơn ví điện tử được chuyển thẳng sang {@code SimulatedGatewayActivity} và màn
 * này đóng lại ngay. Phần giao diện ở đây phục vụ riêng nhánh chuyển khoản
 * VietQR.
 * </p>
 */
public class PaymentActivity extends AppCompatActivity {

    private static final String TAG = "PaymentActivity";

    public static final String EXTRA_ORDER_ID = "order_id";

    /**
     * Thời gian giữ mã chuyển khoản.
     *
     * <p>
     * Hết giờ chỉ huỷ <b>lượt thanh toán</b>, không huỷ đơn — hàng vẫn giữ trong
     * kho và người mua quay lại trả sau được.
     * </p>
     */
    private static final long COUNTDOWN_MILLIS = 15 * 60 * 1000L;

    /** Còn dưới mốc này thì đồng hồ chuyển đỏ. */
    private static final long COUNTDOWN_WARNING_MILLIS = 2 * 60 * 1000L;

    private final PaymentRepository paymentRepository = new PaymentRepository();
    private final BankAccountRepository bankAccountRepository = new BankAccountRepository();
    private final ProductImageSource imageSource = new UrlImageSource();

    private String orderId;
    private String orderCode;
    private long totalVnd;
    private String transferDescription;

    private BankAccountConfig bankAccount;
    private Bitmap qrBitmap;

    @Nullable
    private CountDownTimer countDownTimer;

    private TextView textCountdown;
    private ImageView imageQr;
    private TextView textQrError;
    private TextView textBankName;
    private TextView textAccountName;
    private TextView textAccountNumber;
    private TextView textAmount;
    private TextView textDescription;
    private MaterialButton btnSaveQr;
    private MaterialButton btnDeclareTransferred;

    /** Mở màn thanh toán cho một đơn. */
    public static Intent intentFor(@NonNull Context context, @NonNull String orderId) {
        Intent intent = new Intent(context, PaymentActivity.class);
        intent.putExtra(EXTRA_ORDER_ID, orderId);
        return intent;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_payment);

        orderId = getIntent().getStringExtra(EXTRA_ORDER_ID);
        if (orderId == null || orderId.trim().isEmpty()) {
            Toast.makeText(this, R.string.payment_order_missing, Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        bindViews();
        loadOrder();
    }

    private void bindViews() {
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        textCountdown = findViewById(R.id.textCountdown);
        imageQr = findViewById(R.id.imageQr);
        textQrError = findViewById(R.id.textQrError);
        textBankName = findViewById(R.id.textBankName);
        textAccountName = findViewById(R.id.textAccountName);
        textAccountNumber = findViewById(R.id.textAccountNumber);
        textAmount = findViewById(R.id.textAmount);
        textDescription = findViewById(R.id.textDescription);
        btnSaveQr = findViewById(R.id.btnSaveQr);
        btnDeclareTransferred = findViewById(R.id.btnDeclareTransferred);

        btnSaveQr.setOnClickListener(v -> saveQrToGallery());
        btnDeclareTransferred.setOnClickListener(v -> askForProof());

        findViewById(R.id.btnCopyAccount).setOnClickListener(v ->
                copyToClipboard(getString(R.string.payment_clip_account),
                        bankAccount != null ? bankAccount.getAccountNumber() : null));

        findViewById(R.id.btnCopyDescription).setOnClickListener(v ->
                copyToClipboard(getString(R.string.payment_clip_description), transferDescription));
    }

    /** Đọc đơn trước, rồi mới đọc tài khoản nhận tiền — cần số tiền để dựng mã. */
    private void loadOrder() {
        paymentRepository.load(orderId)
                .addOnSuccessListener(snapshot -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }

                    if (snapshot.getOrderId() == null) {
                        Toast.makeText(this, R.string.payment_order_missing,
                                Toast.LENGTH_LONG).show();
                        finish();
                        return;
                    }

                    // Đơn ví điện tử đi lối khác hẳn, chuyển ngay kẻo người dùng
                    // kịp nhìn thấy màn chuyển khoản nhấp nháy
                    if (snapshot.getMethod() == PaymentMethod.EWALLET) {
                        startActivity(SimulatedGatewayActivity.intentFor(
                                this, orderId, snapshot.getTotalVnd()));
                        finish();
                        return;
                    }

                    orderCode = snapshot.getOrderCode();
                    totalVnd = snapshot.getTotalVnd();
                    transferDescription = VietQrGenerator.buildDescription(orderCode);

                    loadBankAccount();
                    startCountdown();
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Khong doc duoc don hang", e);
                    Toast.makeText(this, R.string.payment_load_failed, Toast.LENGTH_LONG).show();
                    finish();
                });
    }

    private void loadBankAccount() {
        bankAccountRepository.load()
                .addOnSuccessListener(config -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }

                    bankAccount = config;
                    renderAccountInfo();
                    renderQr();
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Khong doc duoc tai khoan nhan tien", e);
                    showQrError(getString(R.string.payment_bank_load_failed));
                });
    }

    private void renderAccountInfo() {
        textBankName.setText(getString(R.string.payment_bank_name,
                emptyToDash(bankAccount.getBankName())));
        textAccountName.setText(getString(R.string.payment_account_name,
                emptyToDash(bankAccount.getAccountName())));
        textAccountNumber.setText(getString(R.string.payment_account_number,
                emptyToDash(bankAccount.getAccountNumber())));
        textAmount.setText(getString(R.string.payment_amount, CurrencyUtils.formatVnd(totalVnd)));
        textDescription.setText(getString(R.string.payment_description, transferDescription));
    }

    private void renderQr() {
        if (bankAccount == null || !bankAccount.isUsable()) {
            // Admin chưa cấu hình tài khoản. Nói thẳng thay vì hiện ô trống,
            // để người dùng biết là lỗi phía shop chứ không phải máy họ.
            showQrError(getString(R.string.payment_bank_not_configured));
            return;
        }

        String payload = VietQrGenerator.build(
                bankAccount.getBankBin(),
                bankAccount.getAccountNumber(),
                totalVnd,
                transferDescription);

        qrBitmap = QrBitmapUtils.encode(payload);

        if (qrBitmap == null) {
            showQrError(getString(R.string.payment_qr_failed));
            return;
        }

        imageQr.setImageBitmap(qrBitmap);
        imageQr.setVisibility(View.VISIBLE);
        textQrError.setVisibility(View.GONE);
        btnSaveQr.setEnabled(true);
    }

    private void showQrError(@NonNull String message) {
        imageQr.setVisibility(View.GONE);
        btnSaveQr.setEnabled(false);
        textQrError.setVisibility(View.VISIBLE);
        textQrError.setText(message);
    }

    // -------------------------------------------------------------------------
    // Đếm ngược
    // -------------------------------------------------------------------------

    private void startCountdown() {
        countDownTimer = new CountDownTimer(COUNTDOWN_MILLIS, 1000L) {
            @Override
            public void onTick(long millisLeft) {
                long minutes = millisLeft / 60000L;
                long seconds = (millisLeft % 60000L) / 1000L;

                textCountdown.setText(String.format(Locale.US, "%02d:%02d", minutes, seconds));
                textCountdown.setTextColor(ContextCompat.getColor(PaymentActivity.this,
                        millisLeft <= COUNTDOWN_WARNING_MILLIS
                                ? R.color.error_color : R.color.primary));
            }

            @Override
            public void onFinish() {
                textCountdown.setText(R.string.payment_expired_short);
                onCountdownExpired();
            }
        }.start();
    }

    /** Hết giờ: khoá thao tác rồi báo cho Firestore biết lượt trả này bỏ. */
    private void onCountdownExpired() {
        btnDeclareTransferred.setEnabled(false);

        paymentRepository.expire(orderId)
                .addOnFailureListener(e -> Log.w(TAG, "Khong danh dau het han duoc", e));

        new AlertDialog.Builder(this)
                .setTitle(R.string.payment_expired_title)
                .setMessage(R.string.payment_expired_message)
                .setPositiveButton(R.string.payment_expired_back, (d, w) -> finish())
                .setCancelable(false)
                .show();
    }

    // -------------------------------------------------------------------------
    // Thao tác của người dùng
    // -------------------------------------------------------------------------

    private void copyToClipboard(@NonNull String label, @Nullable String value) {
        if (value == null || value.trim().isEmpty()) {
            return;
        }

        ClipboardManager clipboard = getSystemService(ClipboardManager.class);
        if (clipboard == null) {
            return;
        }

        clipboard.setPrimaryClip(ClipData.newPlainText(label, value));
        Toast.makeText(this, getString(R.string.payment_copied, label), Toast.LENGTH_SHORT).show();
    }

    private void saveQrToGallery() {
        if (qrBitmap == null) {
            return;
        }

        Uri uri = QrImageSaver.save(this, qrBitmap, "VietQR_" + orderCode);

        Toast.makeText(this,
                uri != null ? R.string.payment_qr_saved : R.string.payment_qr_save_failed,
                Toast.LENGTH_LONG).show();
    }

    /**
     * Hỏi ảnh chứng minh đã chuyển khoản rồi mới ghi nhận.
     *
     * <p>
     * Ảnh là tuỳ chọn: bắt buộc phải có thì người chuyển khoản bằng máy tính sẽ
     * kẹt, vì họ không có ảnh nào trên điện thoại để dán URL. Có ảnh thì admin đối
     * soát nhanh hơn, không có thì vẫn dò được bằng nội dung chuyển khoản.
     * </p>
     */
    private void askForProof() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.payment_proof_title)
                .setMessage(R.string.payment_proof_message)
                .setPositiveButton(R.string.payment_proof_add, (d, w) -> pickProofImage())
                .setNeutralButton(R.string.payment_proof_skip, (d, w) -> declareTransferred(null))
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void pickProofImage() {
        imageSource.pickImage(this, new ProductImageSource.Callback() {
            @Override
            public void onSuccess(@NonNull String imageUrl) {
                declareTransferred(imageUrl);
            }

            @Override
            public void onError(@Nullable String message) {
                if (message != null) {
                    Toast.makeText(PaymentActivity.this, message, Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private void declareTransferred(@Nullable String proofImageUrl) {
        btnDeclareTransferred.setEnabled(false);

        paymentRepository.declareTransferred(orderId, transferDescription, proofImageUrl)
                .addOnSuccessListener(unused -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    startActivity(PaymentPendingActivity.intentFor(this, orderId));
                    finish();
                })
                .addOnFailureListener(e -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    Log.e(TAG, "Khong ghi nhan duoc chuyen khoan", e);
                    btnDeclareTransferred.setEnabled(true);
                    Toast.makeText(this, R.string.payment_declare_failed,
                            Toast.LENGTH_LONG).show();
                });
    }

    @NonNull
    private static String emptyToDash(@Nullable String value) {
        return value == null || value.trim().isEmpty() ? "—" : value;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Timer giữ tham chiếu tới Activity, không huỷ là rò rỉ khi xoay màn hình
        if (countDownTimer != null) {
            countDownTimer.cancel();
            countDownTimer = null;
        }
    }
}
