package com.example.phoneshopapp.ui.admin;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.phoneshopapp.R;
import com.example.phoneshopapp.models.ProductVariant;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

/**
 * Danh sách tồn kho theo từng phiên bản sản phẩm trong tab Kho của Admin.
 *
 * <p>
 * Mỗi dòng hiển thị tên phiên bản, SKU, số tồn và một nhãn trạng thái. Trạng
 * thái được mã hoá bằng cả chữ lẫn màu để admin quét nhanh thấy mặt hàng nào
 * cần nhập thêm.
 * </p>
 */
public class StockAdapter extends RecyclerView.Adapter<StockAdapter.StockViewHolder> {

    /** Ngưỡng cảnh báo sắp hết, khớp LOW_STOCK_THRESHOLD bên Cloud Functions. */
    public static final int LOW_STOCK_THRESHOLD = 5;

    /** Bước điều chỉnh nhanh khi bấm nút +/−. */
    private static final int QUICK_STEP = 1;

    /**
     * Nhãn trạng thái tồn kho: chữ trắng trên khối màu.
     *
     * <p>
     * Lấy từ token {@code *_container} chứ không tô mã màu thẳng — ba màu này cố
     * ý giữ nguyên ở cả chế độ sáng lẫn tối, nhưng để trong bảng màu thì sau này
     * đổi một chỗ là đổi hết, và nhìn vào bảng màu là biết chúng tồn tại.
     * </p>
     */
    private static final int[] STATUS_COLOR_RES = {
            R.color.error_container,
            R.color.warning_container,
            R.color.success_container
    };

    /** Sự kiện phát ra từ dòng tồn kho. */
    public interface Listener {
        /**
         * Điều chỉnh nhanh bằng nút +/−.
         *
         * @param variant phiên bản cần đổi
         * @param delta   biến động, +1 hoặc −1
         */
        void onQuickAdjust(@NonNull ProductVariant variant, int delta);

        /**
         * Bấm vào dòng để mở dialog nhập số lượng và lý do.
         *
         * @param variant phiên bản cần đổi
         */
        void onOpenAdjustDialog(@NonNull ProductVariant variant);
    }

    private final List<ProductVariant> variants = new ArrayList<>();
    private final Listener listener;

    public StockAdapter(@NonNull Listener listener) {
        this.listener = listener;
    }

    public void submit(List<ProductVariant> data) {
        variants.clear();
        if (data != null) {
            variants.addAll(data);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public StockViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_stock_variant, parent, false);
        return new StockViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull StockViewHolder holder, int position) {
        ProductVariant variant = variants.get(position);
        int stock = variant.getStockQuantity();

        holder.name.setText(buildDisplayName(variant));

        String sku = variant.getSku();
        holder.sku.setText(sku != null && !sku.trim().isEmpty() ? "SKU: " + sku : "");
        holder.sku.setVisibility(sku != null && !sku.trim().isEmpty() ? View.VISIBLE : View.GONE);

        holder.quantity.setText(
                holder.itemView.getContext().getString(R.string.stock_quantity_label, stock));

        bindStatus(holder, stock);

        // Hết hàng thì không cho bớt nữa, server cũng sẽ từ chối
        holder.btnMinus.setEnabled(stock > 0);

        holder.btnMinus.setOnClickListener(v -> listener.onQuickAdjust(variant, -QUICK_STEP));
        holder.btnPlus.setOnClickListener(v -> listener.onQuickAdjust(variant, QUICK_STEP));
        holder.itemView.setOnClickListener(v -> listener.onOpenAdjustDialog(variant));
    }

    /** Nhãn trạng thái kèm màu, để nhìn lướt cũng thấy mặt hàng cần chú ý. */
    private void bindStatus(StockViewHolder holder, int stock) {
        int labelRes;
        int colorRes;

        if (stock <= 0) {
            labelRes = R.string.stock_status_out;
            colorRes = STATUS_COLOR_RES[0];
        } else if (stock <= LOW_STOCK_THRESHOLD) {
            labelRes = R.string.stock_status_low;
            colorRes = STATUS_COLOR_RES[1];
        } else {
            labelRes = R.string.stock_status_ok;
            colorRes = STATUS_COLOR_RES[2];
        }

        holder.status.setText(labelRes);
        holder.status.setBackgroundColor(
                ContextCompat.getColor(holder.itemView.getContext(), colorRes));
    }

    /**
     * Tên hiển thị của phiên bản.
     *
     * <p>
     * Ưu tiên tên đầy đủ, lùi dần về tên ngắn rồi mã phiên bản — dữ liệu cũ có
     * thể thiếu nhóm display.
     * </p>
     */
    private String buildDisplayName(ProductVariant variant) {
        if (variant.getName() != null && !variant.getName().trim().isEmpty()) {
            return variant.getName();
        }
        if (variant.getShortName() != null && !variant.getShortName().trim().isEmpty()) {
            return variant.getShortName();
        }
        return variant.getVariantId();
    }

    @Override
    public int getItemCount() {
        return variants.size();
    }

    static class StockViewHolder extends RecyclerView.ViewHolder {
        final TextView name;
        final TextView sku;
        final TextView quantity;
        final TextView status;
        final MaterialButton btnMinus;
        final MaterialButton btnPlus;

        StockViewHolder(@NonNull View itemView) {
            super(itemView);
            name = itemView.findViewById(R.id.textVariantName);
            sku = itemView.findViewById(R.id.textVariantSku);
            quantity = itemView.findViewById(R.id.textStockQuantity);
            status = itemView.findViewById(R.id.textStockStatus);
            btnMinus = itemView.findViewById(R.id.btnStockMinus);
            btnPlus = itemView.findViewById(R.id.btnStockPlus);
        }
    }
}
