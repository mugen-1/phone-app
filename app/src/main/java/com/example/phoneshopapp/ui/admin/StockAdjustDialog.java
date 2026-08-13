package com.example.phoneshopapp.ui.admin;

import android.app.Dialog;
import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.example.phoneshopapp.R;
import com.example.phoneshopapp.models.ProductVariant;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.textfield.TextInputEditText;

/**
 * Dialog nhập số lượng và lý do điều chỉnh tồn kho.
 *
 * <p>
 * Bắt buộc chọn lý do trong danh sách cố định — cho nhập tự do sẽ khiến báo cáo
 * kho sau này không tổng hợp được. Dòng xem trước cho admin thấy tồn kho sẽ
 * thành bao nhiêu trước khi bấm xác nhận.
 * </p>
 */
public final class StockAdjustDialog {

    /** Kết quả người dùng chọn. */
    public interface Callback {
        /**
         * @param delta  biến động đã tính dấu, dương là nhập thêm
         * @param reason mã lý do, khớp enum bên Cloud Functions
         * @param note   ghi chú tuỳ chọn, null nếu bỏ trống
         */
        void onConfirm(int delta, @NonNull String reason, String note);
    }

    private StockAdjustDialog() {
        // Lớp tiện ích, không cho khởi tạo
    }

    /**
     * Mở dialog điều chỉnh cho một phiên bản.
     *
     * @param context  context để dựng dialog
     * @param variant  phiên bản đang chỉnh
     * @param callback nơi nhận kết quả
     */
    public static void show(@NonNull Context context,
                            @NonNull ProductVariant variant,
                            @NonNull Callback callback) {
        Dialog dialog = new Dialog(context);
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_adjust_stock, null);
        dialog.setContentView(view);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        TextView textName = view.findViewById(R.id.textVariantName);
        TextView textCurrent = view.findViewById(R.id.textCurrentStock);
        TextView textPreview = view.findViewById(R.id.textPreview);
        MaterialButtonToggleGroup toggleMode = view.findViewById(R.id.toggleAdjustMode);
        TextInputEditText editQuantity = view.findViewById(R.id.editQuantity);
        TextInputEditText editNote = view.findViewById(R.id.editNote);
        Spinner spinnerReason = view.findViewById(R.id.spinnerReason);
        Button btnCancel = view.findViewById(R.id.btnCancelAdjust);
        Button btnConfirm = view.findViewById(R.id.btnConfirmAdjust);

        final int currentStock = variant.getStockQuantity();

        textName.setText(displayName(variant));
        textCurrent.setText(context.getString(R.string.stock_adjust_current, currentStock));

        // Mặc định là nhập thêm — thao tác hay dùng nhất
        toggleMode.check(R.id.btnModeIn);

        ArrayAdapter<CharSequence> reasonAdapter = ArrayAdapter.createFromResource(
                context, R.array.stock_reason_labels, android.R.layout.simple_spinner_item);
        reasonAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerReason.setAdapter(reasonAdapter);

        String[] reasonCodes = context.getResources().getStringArray(R.array.stock_reason_codes);

        // Cập nhật dòng xem trước mỗi khi đổi số lượng hoặc đổi chiều
        Runnable updatePreview = () -> {
            int qty = parseQuantity(editQuantity);
            int delta = toggleMode.getCheckedButtonId() == R.id.btnModeOut ? -qty : qty;
            textPreview.setText(
                    context.getString(R.string.stock_adjust_preview, currentStock + delta));
        };

        editQuantity.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                // không dùng
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                // không dùng
            }

            @Override
            public void afterTextChanged(Editable s) {
                updatePreview.run();
            }
        });

        toggleMode.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (isChecked) {
                updatePreview.run();
            }
        });

        updatePreview.run();

        btnCancel.setOnClickListener(v -> dialog.dismiss());

        btnConfirm.setOnClickListener(v -> {
            int qty = parseQuantity(editQuantity);

            if (qty <= 0) {
                Toast.makeText(context, R.string.stock_adjust_invalid_quantity,
                        Toast.LENGTH_SHORT).show();
                return;
            }

            boolean isRemoving = toggleMode.getCheckedButtonId() == R.id.btnModeOut;
            int delta = isRemoving ? -qty : qty;

            // Chặn ngay ở client cho phản hồi nhanh; server vẫn kiểm tra lại
            if (currentStock + delta < 0) {
                Toast.makeText(context,
                        context.getString(R.string.stock_adjust_would_be_negative, currentStock),
                        Toast.LENGTH_LONG).show();
                return;
            }

            int reasonIndex = spinnerReason.getSelectedItemPosition();
            String reason = reasonCodes[Math.max(0, Math.min(reasonIndex, reasonCodes.length - 1))];

            String note = editNote.getText() != null ? editNote.getText().toString().trim() : "";

            dialog.dismiss();
            callback.onConfirm(delta, reason, note.isEmpty() ? null : note);
        });

        dialog.show();
    }

    /** Đọc số lượng, trả 0 khi ô trống hoặc không phải số. */
    private static int parseQuantity(TextInputEditText field) {
        String raw = field.getText() != null ? field.getText().toString().trim() : "";
        if (raw.isEmpty()) {
            return 0;
        }
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** Tên hiển thị, lùi dần khi dữ liệu cũ thiếu nhóm display. */
    private static String displayName(ProductVariant variant) {
        if (variant.getName() != null && !variant.getName().trim().isEmpty()) {
            return variant.getName();
        }
        if (variant.getShortName() != null && !variant.getShortName().trim().isEmpty()) {
            return variant.getShortName();
        }
        return variant.getVariantId();
    }
}
