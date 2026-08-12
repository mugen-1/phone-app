package com.example.phoneshopapp.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.phoneshopapp.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Adapter cho ViewPager2 hiển thị các ảnh của một sản phẩm.
 *
 * <p>
 * Khi sản phẩm chưa có ảnh nào, adapter vẫn trả về 1 trang để ViewPager2 hiện
 * ảnh giữ chỗ thay vì để trống hoàn toàn.
 * </p>
 */
public class ProductImagesAdapter extends RecyclerView.Adapter<ProductImagesAdapter.ImageViewHolder> {

    private final List<String> imageUrls = new ArrayList<>();

    /**
     * Cập nhật danh sách ảnh.
     *
     * @param urls danh sách URL, có thể rỗng
     */
    public void updateImages(List<String> urls) {
        imageUrls.clear();
        if (urls != null) {
            imageUrls.addAll(urls);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ImageViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_product_image_page, parent, false);
        return new ImageViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ImageViewHolder holder, int position) {
        if (imageUrls.isEmpty()) {
            holder.image.setImageResource(R.drawable.ic_image_placeholder);
            return;
        }

        Glide.with(holder.image.getContext())
                .load(imageUrls.get(position))
                .placeholder(R.drawable.ic_image_placeholder)
                .error(R.drawable.ic_image_placeholder)
                .into(holder.image);
    }

    @Override
    public int getItemCount() {
        // Luôn có ít nhất một trang để không hiện khoảng trắng
        return Math.max(1, imageUrls.size());
    }

    /** Số ảnh thật, dùng để quyết định có vẽ chấm chỉ báo hay không. */
    public int getRealImageCount() {
        return imageUrls.size();
    }

    static class ImageViewHolder extends RecyclerView.ViewHolder {
        final ImageView image;

        ImageViewHolder(@NonNull View itemView) {
            super(itemView);
            image = itemView.findViewById(R.id.imageProductPage);
        }
    }
}
