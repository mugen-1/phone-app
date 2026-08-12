package com.example.phoneshopapp.ui.admin;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.example.phoneshopapp.R;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Dải ảnh ngang trong dialog thêm/sửa sản phẩm của Admin.
 *
 * <p>
 * Hiển thị các ảnh đã chọn kèm nút gỡ, và một ô "Thêm ảnh" ở cuối khi chưa đạt
 * giới hạn. Ảnh đầu tiên được đánh dấu là ảnh bìa — đây cũng là ảnh dùng cho
 * danh sách sản phẩm, giỏ hàng và đơn hàng.
 * </p>
 *
 * <p>
 * Thứ tự ảnh đổi được bằng cách kéo thả, nên admin chọn ảnh bìa bằng cách kéo
 * ảnh mình muốn lên đầu.
 * </p>
 */
public class ProductImagesEditAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    /** Số ảnh tối đa mỗi sản phẩm. */
    public static final int MAX_IMAGES = 5;

    private static final int TYPE_IMAGE = 0;
    private static final int TYPE_ADD = 1;

    /** Sự kiện phát ra từ dải ảnh. */
    public interface Listener {
        /** Người dùng bấm ô "Thêm ảnh". */
        void onAddImageClicked();

        /**
         * Người dùng gỡ một ảnh khỏi sản phẩm.
         *
         * @param imageUrl URL vừa bị gỡ
         */
        void onImageRemoved(@NonNull String imageUrl);
    }

    private final List<String> imageUrls = new ArrayList<>();
    private final Listener listener;

    public ProductImagesEditAdapter(@NonNull Listener listener) {
        this.listener = listener;
    }

    /**
     * Nạp danh sách ảnh có sẵn khi mở dialog sửa sản phẩm.
     *
     * @param urls danh sách URL hiện có
     */
    public void setImages(List<String> urls) {
        imageUrls.clear();
        if (urls != null) {
            for (String url : urls) {
                if (url != null && !url.trim().isEmpty() && imageUrls.size() < MAX_IMAGES) {
                    imageUrls.add(url.trim());
                }
            }
        }
        notifyDataSetChanged();
    }

    /**
     * Thêm một ảnh vào cuối danh sách.
     *
     * @param url URL ảnh đã được xác nhận tải được
     * @return false nếu đã đạt giới hạn hoặc ảnh bị trùng
     */
    public boolean addImage(@NonNull String url) {
        String trimmed = url.trim();

        if (imageUrls.size() >= MAX_IMAGES || imageUrls.contains(trimmed)) {
            return false;
        }

        imageUrls.add(trimmed);
        notifyDataSetChanged();
        return true;
    }

    /** Danh sách ảnh theo đúng thứ tự hiện tại để lưu vào Firestore. */
    public List<String> getImages() {
        return new ArrayList<>(imageUrls);
    }

    /**
     * Đổi vị trí hai ảnh khi kéo thả.
     *
     * @param from vị trí ban đầu
     * @param to   vị trí đích
     * @return false nếu một trong hai vị trí là ô "Thêm ảnh"
     */
    public boolean moveImage(int from, int to) {
        if (from < 0 || to < 0 || from >= imageUrls.size() || to >= imageUrls.size()) {
            return false;
        }

        Collections.swap(imageUrls, from, to);
        notifyItemMoved(from, to);

        // Nhãn "Ảnh bìa" gắn với vị trí 0 nên phải vẽ lại hai ô đầu
        notifyItemChanged(from);
        notifyItemChanged(to);
        return true;
    }

    @Override
    public int getItemViewType(int position) {
        return position < imageUrls.size() ? TYPE_IMAGE : TYPE_ADD;
    }

    @Override
    public int getItemCount() {
        // Ô "Thêm ảnh" biến mất khi đã đủ số ảnh tối đa
        return imageUrls.size() + (imageUrls.size() < MAX_IMAGES ? 1 : 0);
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());

        if (viewType == TYPE_ADD) {
            return new AddViewHolder(inflater.inflate(R.layout.item_product_image_add, parent, false));
        }
        return new ImageViewHolder(inflater.inflate(R.layout.item_product_image_edit, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        if (holder instanceof AddViewHolder) {
            ((AddViewHolder) holder).card.setOnClickListener(v -> listener.onAddImageClicked());
            return;
        }

        ImageViewHolder imageHolder = (ImageViewHolder) holder;
        String url = imageUrls.get(position);

        Glide.with(imageHolder.thumb.getContext())
                .load(url)
                .placeholder(R.drawable.ic_image_placeholder)
                .error(R.drawable.ic_image_placeholder)
                .into(imageHolder.thumb);

        imageHolder.coverBadge.setVisibility(position == 0 ? View.VISIBLE : View.GONE);

        imageHolder.btnRemove.setOnClickListener(v -> {
            int pos = imageHolder.getAdapterPosition();
            if (pos == RecyclerView.NO_POSITION || pos >= imageUrls.size()) {
                return;
            }
            String removed = imageUrls.remove(pos);
            notifyDataSetChanged();
            listener.onImageRemoved(removed);
        });
    }

    static class ImageViewHolder extends RecyclerView.ViewHolder {
        final ImageView thumb;
        final ImageView btnRemove;
        final TextView coverBadge;

        ImageViewHolder(@NonNull View itemView) {
            super(itemView);
            thumb = itemView.findViewById(R.id.imageThumb);
            btnRemove = itemView.findViewById(R.id.btnRemoveImage);
            coverBadge = itemView.findViewById(R.id.textCoverBadge);
        }
    }

    static class AddViewHolder extends RecyclerView.ViewHolder {
        final View card;

        AddViewHolder(@NonNull View itemView) {
            super(itemView);
            card = itemView.findViewById(R.id.cardAddImage);
        }
    }
}
