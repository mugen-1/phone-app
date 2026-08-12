package com.example.phoneshopapp.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.phoneshopapp.R;

import java.util.ArrayList;
import java.util.List;

/**
 * Adapter cho ViewPager2 hiển thị các ảnh của một sản phẩm.
 *
 * <p>
 * Dùng cho cả ảnh trong màn chi tiết lẫn chế độ xem toàn màn hình — chỉ khác
 * layout của mỗi trang, nên layout được truyền vào từ ngoài.
 * </p>
 *
 * <p>
 * Khi sản phẩm chưa có ảnh nào, adapter vẫn trả về 1 trang để ViewPager2 hiện
 * ảnh giữ chỗ thay vì để trống hoàn toàn.
 * </p>
 */
public class ProductImagesAdapter extends RecyclerView.Adapter<ProductImagesAdapter.ImageViewHolder> {

    /** Sự kiện nhấn vào ảnh, dùng để mở chế độ xem toàn màn hình. */
    public interface OnImageClickListener {
        /**
         * @param position vị trí ảnh vừa nhấn
         */
        void onImageClick(int position);
    }

    private final List<String> imageUrls = new ArrayList<>();

    @LayoutRes
    private final int pageLayoutRes;

    private final int imageViewId;

    @Nullable
    private OnImageClickListener clickListener;

    /** Adapter cho màn chi tiết sản phẩm. */
    public ProductImagesAdapter() {
        this(R.layout.item_product_image_page, R.id.imageProductPage);
    }

    /**
     * @param pageLayoutRes layout của mỗi trang
     * @param imageViewId   id của ImageView trong layout đó
     */
    public ProductImagesAdapter(@LayoutRes int pageLayoutRes, int imageViewId) {
        this.pageLayoutRes = pageLayoutRes;
        this.imageViewId = imageViewId;
    }

    public void setOnImageClickListener(@Nullable OnImageClickListener listener) {
        this.clickListener = listener;
    }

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
                .inflate(pageLayoutRes, parent, false);
        return new ImageViewHolder(view, imageViewId);
    }

    @Override
    public void onBindViewHolder(@NonNull ImageViewHolder holder, int position) {
        if (imageUrls.isEmpty()) {
            holder.image.setImageResource(R.drawable.ic_image_placeholder);
            holder.image.setOnClickListener(null);
            return;
        }

        Glide.with(holder.image.getContext())
                .load(imageUrls.get(position))
                .placeholder(R.drawable.ic_image_placeholder)
                .error(R.drawable.ic_image_placeholder)
                .into(holder.image);

        holder.image.setOnClickListener(v -> {
            if (clickListener != null) {
                clickListener.onImageClick(holder.getAdapterPosition());
            }
        });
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

        ImageViewHolder(@NonNull View itemView, int imageViewId) {
            super(itemView);
            image = itemView.findViewById(imageViewId);
        }
    }
}
