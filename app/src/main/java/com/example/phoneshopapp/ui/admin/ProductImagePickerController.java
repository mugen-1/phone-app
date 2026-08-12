package com.example.phoneshopapp.ui.admin;

import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.phoneshopapp.R;
import com.example.phoneshopapp.data.image.ProductImageSource;

import java.util.List;

/**
 * Quản lý khu chọn ảnh trong dialog thêm/sửa sản phẩm của Admin.
 *
 * <p>
 * Cả hai dialog dùng chung bộ id nên chỉ cần một lớp này. Controller nối dải
 * ảnh (RecyclerView ngang) với nguồn ảnh, và cho phép kéo thả đổi thứ tự.
 * </p>
 *
 * <p>
 * Việc lấy ảnh đi qua {@link ProductImageSource}, không gọi thẳng cách lấy cụ
 * thể. Sau này đổi sang tải ảnh từ máy lên Cloud Storage thì lớp này không phải
 * sửa gì.
 * </p>
 */
public class ProductImagePickerController implements ProductImagesEditAdapter.Listener {

    private final Fragment host;
    private final ProductImageSource imageSource;
    private final ProductImagesEditAdapter adapter;
    private final TextView textHint;

    public ProductImagePickerController(@NonNull Fragment host,
                                        @NonNull View dialogView,
                                        @NonNull ProductImageSource imageSource) {
        this.host = host;
        this.imageSource = imageSource;
        this.adapter = new ProductImagesEditAdapter(this);
        this.textHint = dialogView.findViewById(R.id.textImagesHint);

        RecyclerView recycler = dialogView.findViewById(R.id.recyclerProductImages);
        recycler.setLayoutManager(
                new LinearLayoutManager(host.requireContext(), RecyclerView.HORIZONTAL, false));
        recycler.setAdapter(adapter);

        attachDragToReorder(recycler);
        updateHint();
    }

    /**
     * Nạp danh sách ảnh có sẵn khi mở dialog sửa sản phẩm.
     *
     * @param urls danh sách URL hiện có
     */
    public void setInitialUrls(@Nullable List<String> urls) {
        adapter.setImages(urls);
        updateHint();
    }

    /** Danh sách URL theo đúng thứ tự để lưu vào Firestore. */
    public List<String> getImageUrls() {
        return adapter.getImages();
    }

    @Override
    public void onAddImageClicked() {
        if (adapter.getImages().size() >= ProductImagesEditAdapter.MAX_IMAGES) {
            toast(host.getString(R.string.image_limit_reached, ProductImagesEditAdapter.MAX_IMAGES));
            return;
        }

        imageSource.pickImage(host, new ProductImageSource.Callback() {
            @Override
            public void onSuccess(@NonNull String imageUrl) {
                if (!host.isAdded()) {
                    return;
                }
                if (!adapter.addImage(imageUrl)) {
                    toast(host.getString(R.string.image_duplicate));
                }
                updateHint();
            }

            @Override
            public void onError(@Nullable String message) {
                // message null nghĩa là người dùng chủ động huỷ, không cần báo
                if (host.isAdded() && message != null) {
                    toast(message);
                }
            }
        });
    }

    @Override
    public void onImageRemoved(@NonNull String imageUrl) {
        updateHint();

        // Nguồn URL không quản lý file nên không có gì để dọn.
        // Nguồn tự lưu trữ (Cloud Storage) sẽ xoá file ở đây để không tích rác.
        if (imageSource.supportsDelete()) {
            imageSource.delete(imageUrl, new ProductImageSource.Callback() {
                @Override
                public void onSuccess(@NonNull String url) {
                    // Ảnh đã biến mất khỏi dải, không cần báo gì thêm
                }

                @Override
                public void onError(@Nullable String message) {
                    if (host.isAdded() && message != null) {
                        toast(message);
                    }
                }
            });
        }
    }

    /**
     * Cho phép kéo thả đổi thứ tự ảnh.
     *
     * <p>
     * Ô "Thêm ảnh" ở cuối không được phép kéo và cũng không nhận ảnh thả vào,
     * nếu không thứ tự sẽ lệch so với danh sách thật.
     * </p>
     */
    private void attachDragToReorder(RecyclerView recycler) {
        ItemTouchHelper helper = new ItemTouchHelper(
                new ItemTouchHelper.SimpleCallback(
                        ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT, 0) {

                    @Override
                    public int getMovementFlags(@NonNull RecyclerView rv,
                                                @NonNull RecyclerView.ViewHolder holder) {
                        // Khoá ô "Thêm ảnh" tại chỗ
                        if (holder instanceof ProductImagesEditAdapter.AddViewHolder) {
                            return makeMovementFlags(0, 0);
                        }
                        return super.getMovementFlags(rv, holder);
                    }

                    @Override
                    public boolean onMove(@NonNull RecyclerView rv,
                                          @NonNull RecyclerView.ViewHolder from,
                                          @NonNull RecyclerView.ViewHolder target) {
                        if (target instanceof ProductImagesEditAdapter.AddViewHolder) {
                            return false;
                        }
                        return adapter.moveImage(
                                from.getAdapterPosition(),
                                target.getAdapterPosition());
                    }

                    @Override
                    public void onSwiped(@NonNull RecyclerView.ViewHolder holder, int direction) {
                        // Không dùng vuốt để xoá — đã có nút X, tránh xoá nhầm khi kéo
                    }

                    @Override
                    public boolean isItemViewSwipeEnabled() {
                        return false;
                    }
                });

        helper.attachToRecyclerView(recycler);
    }

    /** Cập nhật dòng gợi ý dưới dải ảnh theo số ảnh hiện có. */
    private void updateHint() {
        if (textHint == null) {
            return;
        }

        int count = adapter.getImages().size();
        if (count == 0) {
            textHint.setText(R.string.image_none_selected);
        } else {
            textHint.setText(host.getString(R.string.image_count_hint, count,
                    ProductImagesEditAdapter.MAX_IMAGES));
        }
    }

    private void toast(String message) {
        Toast.makeText(host.requireContext(), message, Toast.LENGTH_SHORT).show();
    }
}
