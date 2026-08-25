package com.example.phoneshopapp.ui.payment;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.phoneshopapp.R;
import com.google.android.material.card.MaterialCardView;

import java.util.Arrays;
import java.util.List;

/**
 * Danh sách ngân hàng của cổng thanh toán mô phỏng.
 *
 * <p>
 * Danh sách tĩnh, chỉ để màn hình trông giống cổng thật. Không có ngân hàng nào
 * được gọi tới, và chọn cái nào cũng cho ra cùng một kết quả.
 * </p>
 */
public class BankOptionAdapter extends RecyclerView.Adapter<BankOptionAdapter.ViewHolder> {

    /** Một lựa chọn ngân hàng: tên hiển thị và màu ô chữ cái đầu. */
    public static class BankOption {
        final String label;
        final int color;

        BankOption(String label, int color) {
            this.label = label;
            this.color = color;
        }
    }

    /**
     * Vài ngân hàng phổ biến ở Việt Nam.
     *
     * <p>
     * Chỉ dùng tên viết tắt, không dùng logo — xem ghi chú trong
     * {@code item_bank_option.xml}.
     * </p>
     */
    private static final List<BankOption> OPTIONS = Arrays.asList(
            new BankOption("Vietcombank", Color.parseColor("#00693E")),
            new BankOption("VietinBank", Color.parseColor("#0072BC")),
            new BankOption("Techcombank", Color.parseColor("#E30613")),
            new BankOption("MB Bank", Color.parseColor("#1E3A8A")),
            new BankOption("ACB", Color.parseColor("#0057A6")));

    private int selectedPosition = 0;

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_bank_option, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(OPTIONS.get(position), position == selectedPosition);
    }

    @Override
    public int getItemCount() {
        return OPTIONS.size();
    }

    /** Ngân hàng đang chọn, dùng để ghi vào ghi chú giao dịch. */
    @NonNull
    public String getSelectedBankLabel() {
        return OPTIONS.get(selectedPosition).label;
    }

    class ViewHolder extends RecyclerView.ViewHolder {

        private final MaterialCardView card;
        private final TextView initial;
        private final TextView label;
        private final ImageView check;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            card = itemView.findViewById(R.id.cardBank);
            initial = itemView.findViewById(R.id.textBankInitial);
            label = itemView.findViewById(R.id.textBankLabel);
            check = itemView.findViewById(R.id.imageBankCheck);

            itemView.setOnClickListener(v -> {
                int position = getAdapterPosition();
                if (position == RecyclerView.NO_POSITION || position == selectedPosition) {
                    return;
                }

                int previous = selectedPosition;
                selectedPosition = position;

                // Chỉ vẽ lại đúng hai dòng đổi trạng thái, không quét cả danh sách
                notifyItemChanged(previous);
                notifyItemChanged(position);
            });
        }

        void bind(@NonNull BankOption option, boolean selected) {
            label.setText(option.label);
            initial.setText(option.label.substring(0, 1));

            // mutate() để tô màu ô này không lan sang các dòng dùng chung drawable
            initial.getBackground().mutate().setTint(option.color);

            check.setVisibility(selected ? View.VISIBLE : View.INVISIBLE);
            card.setStrokeColor(ContextCompat.getColor(card.getContext(),
                    selected ? R.color.primary : R.color.stroke_light));
        }
    }
}
