package com.example.phoneshopapp.ui.admin;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.phoneshopapp.R;
import com.example.phoneshopapp.data.payment.PaymentAdminRepository;
import com.example.phoneshopapp.databinding.ItemPaymentReviewBinding;
import com.example.phoneshopapp.models.PaymentTransaction;
import com.example.phoneshopapp.utils.CurrencyUtils;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Hàng chờ đối soát chuyển khoản trong tab Thanh toán của Admin.
 *
 * <p>
 * Mỗi dòng phải trả lời đủ cho admin ba câu trước khi bấm duyệt: khoản này của
 * đơn nào, bao nhiêu tiền, và tìm nó trong sao kê bằng chuỗi gì. Vì thế nội dung
 * chuyển khoản được để nổi bật và cho bôi đen chép ra, chứ không nằm lẫn trong
 * đám chữ phụ.
 * </p>
 */
public class PaymentReviewAdapter
        extends RecyclerView.Adapter<PaymentReviewAdapter.PaymentViewHolder> {

    // Nhãn quá hạn là chữ trắng trên khối màu, nên lấy token khối màu chứ không
    // lấy token chữ — token chữ ở chế độ tối là màu sáng, chữ trắng đè lên đó
    // không đọc được.
    private static final int COLOR_OVERDUE_WARNING = R.color.warning_container;
    private static final int COLOR_OVERDUE_CRITICAL = R.color.error_container;

    private static final SimpleDateFormat TIME_FORMAT =
            new SimpleDateFormat("HH:mm dd/MM/yyyy", new Locale("vi", "VN"));

    /** Sự kiện phát ra từ một dòng chờ duyệt. */
    public interface Listener {
        void onConfirm(@NonNull PaymentTransaction transaction);

        void onReject(@NonNull PaymentTransaction transaction);

        /** Bấm vào ảnh chứng từ để xem cỡ lớn. */
        void onViewProof(@NonNull String imageUrl);
    }

    private final List<PaymentTransaction> items = new ArrayList<>();
    private final Listener listener;

    /** Đang có lệnh duyệt chạy dở — khoá nút để không bấm hai lần. */
    private boolean processing;

    public PaymentReviewAdapter(@NonNull Listener listener) {
        this.listener = listener;
    }

    public void submit(@Nullable List<PaymentTransaction> data) {
        items.clear();
        if (data != null) {
            items.addAll(data);
        }
        notifyDataSetChanged();
    }

    /** Khoá/mở toàn bộ nút thao tác trong lúc chờ Firestore trả kết quả. */
    public void setProcessing(boolean processing) {
        if (this.processing == processing) {
            return;
        }
        this.processing = processing;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public PaymentViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemPaymentReviewBinding binding = ItemPaymentReviewBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new PaymentViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull PaymentViewHolder holder, int position) {
        PaymentTransaction tx = items.get(position);
        ItemPaymentReviewBinding b = holder.binding;

        String orderId = tx.getOrderId() != null ? tx.getOrderId() : "";
        b.textOrderCode.setText(b.getRoot().getContext()
                .getString(R.string.payment_admin_order_code, orderId));

        b.textAmount.setText(CurrencyUtils.formatVnd(tx.getAmountVnd()));

        Date createdAt = tx.getCreatedAt();
        b.textCreatedAt.setText(b.getRoot().getContext().getString(
                R.string.payment_admin_declared_at,
                createdAt != null ? TIME_FORMAT.format(createdAt) : "—"));

        String ref = tx.getTransactionRef();
        b.textTransferRef.setText(b.getRoot().getContext().getString(
                R.string.payment_admin_transfer_ref,
                ref != null && !ref.trim().isEmpty() ? ref : "—"));

        bindOverdue(b, createdAt);
        bindProof(b, tx.getProofImageUrl());

        b.btnConfirm.setEnabled(!processing);
        b.btnReject.setEnabled(!processing);
        b.btnConfirm.setOnClickListener(v -> listener.onConfirm(tx));
        b.btnReject.setOnClickListener(v -> listener.onReject(tx));
    }

    /**
     * Nhãn cảnh báo quá hạn.
     *
     * <p>
     * Mã hoá bằng cả chữ lẫn màu chứ không chỉ màu — nhìn lướt thì màu đủ, nhưng
     * người phân biệt màu kém vẫn phải đọc được là quá bao lâu.
     * </p>
     */
    private void bindOverdue(@NonNull ItemPaymentReviewBinding b, @Nullable Date createdAt) {
        if (createdAt == null) {
            b.textOverdueBadge.setVisibility(View.GONE);
            return;
        }

        long waited = System.currentTimeMillis() - createdAt.getTime();

        if (waited >= PaymentAdminRepository.OVERDUE_CRITICAL_MS) {
            b.textOverdueBadge.setVisibility(View.VISIBLE);
            b.textOverdueBadge.setText(R.string.payment_admin_overdue_critical);
            b.textOverdueBadge.setBackgroundColor(ContextCompat.getColor(
                    b.getRoot().getContext(), COLOR_OVERDUE_CRITICAL));
        } else if (waited >= PaymentAdminRepository.OVERDUE_WARNING_MS) {
            b.textOverdueBadge.setVisibility(View.VISIBLE);
            b.textOverdueBadge.setText(R.string.payment_admin_overdue_warning);
            b.textOverdueBadge.setBackgroundColor(ContextCompat.getColor(
                    b.getRoot().getContext(), COLOR_OVERDUE_WARNING));
        } else {
            b.textOverdueBadge.setVisibility(View.GONE);
        }
    }

    /** Ảnh chuyển khoản người mua dán vào, có thể không có. */
    private void bindProof(@NonNull ItemPaymentReviewBinding b, @Nullable String proofUrl) {
        boolean hasProof = proofUrl != null && !proofUrl.trim().isEmpty();

        b.imageProof.setVisibility(hasProof ? View.VISIBLE : View.GONE);
        b.textProofMissing.setVisibility(hasProof ? View.GONE : View.VISIBLE);

        if (!hasProof) {
            // Gỡ listener cũ: ViewHolder được dùng lại, để nguyên là bấm vào ô
            // trống lại mở ảnh của dòng trước đó
            b.imageProof.setOnClickListener(null);
            return;
        }

        Glide.with(b.imageProof.getContext())
                .load(proofUrl)
                .placeholder(R.drawable.ic_image_placeholder)
                .error(R.drawable.ic_image_placeholder)
                .centerCrop()
                .into(b.imageProof);

        b.imageProof.setOnClickListener(v -> listener.onViewProof(proofUrl));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class PaymentViewHolder extends RecyclerView.ViewHolder {
        final ItemPaymentReviewBinding binding;

        PaymentViewHolder(@NonNull ItemPaymentReviewBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }
    }
}
