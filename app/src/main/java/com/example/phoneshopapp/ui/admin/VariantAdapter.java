package com.example.phoneshopapp.ui.admin;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.example.phoneshopapp.R;
import com.example.phoneshopapp.models.ProductVariant;
import java.util.List;

/**
 * Adapter for displaying product variants in RecyclerView
 */
public class VariantAdapter extends RecyclerView.Adapter<VariantAdapter.VariantViewHolder> {
  private final List<ProductVariant> variants;
  private final OnEditListener onEditListener;
  private final OnDeleteListener onDeleteListener;

  public interface OnEditListener {
    void onEdit(ProductVariant variant);
  }

  public interface OnDeleteListener {
    void onDelete(ProductVariant variant);
  }

  public VariantAdapter(List<ProductVariant> variants, OnEditListener onEditListener,
      OnDeleteListener onDeleteListener) {
    this.variants = variants;
    this.onEditListener = onEditListener;
    this.onDeleteListener = onDeleteListener;
  }

  @NonNull
  @Override
  public VariantViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
    View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_variant, parent, false);
    return new VariantViewHolder(view);
  }

  @Override
  public void onBindViewHolder(@NonNull VariantViewHolder holder, int position) {
    ProductVariant variant = variants.get(position);

    // Display variant name
    holder.textVariantName.setText(variant.getName() != null ? variant.getName() : variant.getShortName());

    // Display RAM and Storage
    String details = variant.getRam() + " / " + variant.getStorage();
    holder.textVariantDetails.setText(details);

    // Display stock quantity with appropriate color based on availability
    String stockText = "Tồn kho: " + variant.getStockQuantity();
    holder.textVariantStock.setText(stockText);

    // Display availability status
    // Nhãn "Còn hàng/Hết hàng" là chữ trắng trên khối màu nên dùng token
    // *_container; còn dòng tồn kho là CHỮ trên nền thẻ nên dùng token chữ.
    // Lẫn hai nhóm này là chỗ dark mode hỏng đầu tiên.
    android.content.Context ctx = holder.itemView.getContext();

    if (variant.isAvailable()) {
      holder.textVariantAvailable.setText("Còn hàng");
      holder.textVariantAvailable.setBackgroundColor(
          ContextCompat.getColor(ctx, R.color.success_container));

      // Set stock quantity text color based on quantity
      if (variant.getStockQuantity() > 0) {
        holder.textVariantStock.setTextColor(ContextCompat.getColor(ctx, R.color.success));
      } else {
        holder.textVariantStock.setTextColor(ContextCompat.getColor(ctx, R.color.warning));
      }
    } else {
      holder.textVariantAvailable.setText("Hết hàng");
      holder.textVariantAvailable.setBackgroundColor(
          ContextCompat.getColor(ctx, R.color.error_container));
      holder.textVariantStock.setTextColor(
          ContextCompat.getColor(ctx, R.color.on_surface_disabled));
    }

    // Set color indicator
    if (variant.getColorHex() != null && !variant.getColorHex().isEmpty()) {
      try {
        holder.colorIndicator.setBackgroundColor(Color.parseColor(variant.getColorHex()));
      } catch (IllegalArgumentException e) {
        // Mã màu hỏng: tô ô xám trung tính thay vì để trống, người quản trị nhìn
        // ra ngay là phiên bản này thiếu dữ liệu màu
        holder.colorIndicator.setBackgroundColor(
            ContextCompat.getColor(ctx, R.color.on_surface_disabled));
      }
    } else {
      holder.colorIndicator.setBackgroundColor(
          ContextCompat.getColor(ctx, R.color.on_surface_disabled));
    }

    // Set click listeners
    holder.btnEdit.setOnClickListener(v -> onEditListener.onEdit(variant));
    holder.btnDelete.setOnClickListener(v -> onDeleteListener.onDelete(variant));
  }

  @Override
  public int getItemCount() {
    return variants.size();
  }

  static class VariantViewHolder extends RecyclerView.ViewHolder {
    View colorIndicator;
    TextView textVariantName, textVariantDetails, textVariantStock, textVariantAvailable;
    ImageButton btnEdit, btnDelete;

    VariantViewHolder(View itemView) {
      super(itemView);
      colorIndicator = itemView.findViewById(R.id.colorIndicator);
      textVariantName = itemView.findViewById(R.id.textVariantName);
      textVariantDetails = itemView.findViewById(R.id.textVariantDetails);
      textVariantStock = itemView.findViewById(R.id.textVariantStock);
      textVariantAvailable = itemView.findViewById(R.id.textVariantAvailable);
      btnEdit = itemView.findViewById(R.id.btnEditVariant);
      btnDelete = itemView.findViewById(R.id.btnDeleteVariant);
    }
  }
}
