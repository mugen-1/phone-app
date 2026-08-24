package com.example.phoneshopapp.ui.admin;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import com.example.phoneshopapp.R;
import com.example.phoneshopapp.data.config.BankAccountRepository;
import com.example.phoneshopapp.models.BankAccountConfig;
import com.example.phoneshopapp.utils.QrBitmapUtils;
import com.example.phoneshopapp.utils.VietQrGenerator;
import com.google.android.material.textfield.TextInputEditText;

/**
 * Form cho admin nhập tài khoản nhận tiền của shop.
 *
 * <p>
 * Có ô xem trước mã VietQR cập nhật ngay khi gõ. Không có nó thì admin gõ sai một
 * chữ số cũng không biết, phải đi đặt thử một đơn mới phát hiện — mà lúc đó tiền
 * của khách đã chuyển nhầm nơi rồi.
 * </p>
 */
public final class BankAccountDialog {

    /** Số tiền giả để dựng mã xem trước, không liên quan đơn nào. */
    private static final long PREVIEW_AMOUNT_VND = 10_000L;

    private static final String PREVIEW_ORDER_CODE = "ORD000001";

    private BankAccountDialog() {
        // Lớp tiện ích, không cho khởi tạo
    }

    /** Mở form, tự nạp sẵn cấu hình đang lưu. */
    public static void show(@NonNull Context context) {
        View root = LayoutInflater.from(context).inflate(R.layout.dialog_bank_account, null);

        TextInputEditText inputBin = root.findViewById(R.id.inputBankBin);
        TextInputEditText inputBankName = root.findViewById(R.id.inputBankName);
        TextInputEditText inputAccountNumber = root.findViewById(R.id.inputAccountNumber);
        TextInputEditText inputAccountName = root.findViewById(R.id.inputAccountName);
        ImageView imagePreview = root.findViewById(R.id.imageQrPreview);
        TextView textPreviewStatus = root.findViewById(R.id.textQrPreviewStatus);

        BankAccountRepository repository = new BankAccountRepository();

        // Vẽ lại mã xem trước mỗi lần gõ
        TextWatcher watcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                updatePreview(context, imagePreview, textPreviewStatus,
                        text(inputBin), text(inputAccountNumber));
            }
        };
        inputBin.addTextChangedListener(watcher);
        inputAccountNumber.addTextChangedListener(watcher);

        AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(R.string.bank_account_title)
                .setView(root)
                .setPositiveButton(R.string.bank_account_save, null)
                .setNegativeButton(R.string.action_cancel, null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(Dialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    BankAccountConfig config = new BankAccountConfig(
                            text(inputBin),
                            text(inputBankName),
                            text(inputAccountNumber),
                            text(inputAccountName));

                    if (!BankAccountConfig.isValidBankBin(config.getBankBin())) {
                        inputBin.setError(context.getString(R.string.bank_account_bin_invalid));
                        return;
                    }

                    if (!config.isUsable()) {
                        inputAccountNumber.setError(
                                context.getString(R.string.bank_account_number_invalid));
                        return;
                    }

                    repository.save(config)
                            .addOnSuccessListener(unused -> {
                                Toast.makeText(context, R.string.bank_account_saved,
                                        Toast.LENGTH_SHORT).show();
                                dialog.dismiss();
                            })
                            .addOnFailureListener(e -> Toast.makeText(context,
                                    context.getString(R.string.bank_account_save_failed,
                                            e.getMessage()),
                                    Toast.LENGTH_LONG).show());
                }));

        dialog.show();

        // Nạp cấu hình đang có sau khi dialog đã hiện, để không chặn lúc mở
        repository.load()
                .addOnSuccessListener(config -> {
                    inputBin.setText(config.getBankBin());
                    inputBankName.setText(config.getBankName());
                    inputAccountNumber.setText(config.getAccountNumber());
                    inputAccountName.setText(config.getAccountName());
                })
                .addOnFailureListener(e -> Toast.makeText(context,
                        context.getString(R.string.bank_account_load_failed, e.getMessage()),
                        Toast.LENGTH_LONG).show());
    }

    /** Dựng lại ảnh xem trước từ những gì đang gõ dở. */
    private static void updatePreview(@NonNull Context context,
                                      @NonNull ImageView image,
                                      @NonNull TextView status,
                                      @NonNull String bankBin,
                                      @NonNull String accountNumber) {
        BankAccountConfig draft = new BankAccountConfig(bankBin, null, accountNumber, null);

        if (!draft.isUsable()) {
            image.setVisibility(View.GONE);
            status.setText(R.string.bank_account_preview_empty);
            return;
        }

        String payload = VietQrGenerator.build(
                bankBin,
                accountNumber,
                PREVIEW_AMOUNT_VND,
                VietQrGenerator.buildDescription(PREVIEW_ORDER_CODE));

        Bitmap bitmap = QrBitmapUtils.encode(payload);
        if (bitmap == null) {
            image.setVisibility(View.GONE);
            status.setText(R.string.bank_account_preview_failed);
            return;
        }

        image.setImageBitmap(bitmap);
        image.setVisibility(View.VISIBLE);
        status.setText(context.getString(R.string.bank_account_preview_ok, PREVIEW_AMOUNT_VND));
    }

    @NonNull
    private static String text(@NonNull TextInputEditText field) {
        return field.getText() == null ? "" : field.getText().toString().trim();
    }
}
