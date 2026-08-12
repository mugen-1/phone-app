package com.example.phoneshopapp.ui.admin;

import android.content.Context;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.example.phoneshopapp.R;
import com.example.phoneshopapp.utils.ImageUploader;

import java.util.ArrayList;
import java.util.List;

/**
 * Quản lý khu chọn ảnh trong dialog thêm/sửa sản phẩm của Admin.
 *
 * <p>
 * Cả hai dialog dùng chung bộ id nên chỉ cần một lớp này. Controller giữ danh
 * sách URL ảnh đã tải lên, vẽ lại dải xem trước mỗi khi danh sách đổi, và hiển
 * thị tiến độ trong lúc upload.
 * </p>
 *
 * <p>
 * Ảnh được upload NGAY khi chọn, không đợi bấm Lưu. Nhờ vậy admin thấy được ảnh
 * thật trước khi lưu, và nếu upload hỏng thì biết ngay thay vì mất cả form.
 * </p>
 */
public class ProductImagePickerController {

    /** Nơi phát yêu cầu mở Photo Picker — Fragment giữ launcher nên phải uỷ quyền ra ngoài. */
    public interface PickRequest {
        /**
         * Mở trình chọn ảnh.
         *
         * @param remainingSlots số ảnh còn được phép chọn thêm
         */
        void requestPick(int remainingSlots);
    }

    private final Context context;
    private final String productId;
    private final PickRequest pickRequest;

    private final LinearLayout layoutPreviews;
    private final TextView textNoImages;
    private final Button btnPick;
    private final ProgressBar progressUpload;
    private final TextView textStatus;

    /** URL ảnh đã tải lên. Phần tử đầu là ảnh đại diện. */
    private final List<String> imageUrls = new ArrayList<>();

    private boolean uploading = false;

    public ProductImagePickerController(@NonNull Context context,
                                        @NonNull View dialogView,
                                        @NonNull String productId,
                                        @NonNull PickRequest pickRequest) {
        this.context = context;
        this.productId = productId;
        this.pickRequest = pickRequest;

        this.layoutPreviews = dialogView.findViewById(R.id.layoutImagePreviews);
        this.textNoImages = dialogView.findViewById(R.id.textNoImages);
        this.btnPick = dialogView.findViewById(R.id.btnPickImages);
        this.progressUpload = dialogView.findViewById(R.id.progressImageUpload);
        this.textStatus = dialogView.findViewById(R.id.textUploadStatus);

        btnPick.setOnClickListener(v -> onPickClicked());
        renderPreviews();
    }

    /**
     * Nạp danh sách ảnh có sẵn khi mở dialog sửa sản phẩm.
     *
     * @param urls danh sách URL hiện có
     */
    public void setInitialUrls(@Nullable List<String> urls) {
        imageUrls.clear();
        if (urls != null) {
            for (String url : urls) {
                if (url != null && !url.trim().isEmpty() && imageUrls.size() < ImageUploader.MAX_IMAGES_PER_PRODUCT) {
                    imageUrls.add(url);
                }
            }
        }
        renderPreviews();
    }

    /** Danh sách URL để lưu vào Firestore. */
    public List<String> getImageUrls() {
        return new ArrayList<>(imageUrls);
    }

    /** Đang có ảnh nào tải dở không — dùng để chặn bấm Lưu giữa chừng. */
    public boolean isUploading() {
        return uploading;
    }

    private void onPickClicked() {
        int remaining = ImageUploader.MAX_IMAGES_PER_PRODUCT - imageUrls.size();

        if (remaining <= 0) {
            Toast.makeText(context,
                    context.getString(R.string.image_limit_reached, ImageUploader.MAX_IMAGES_PER_PRODUCT),
                    Toast.LENGTH_SHORT).show();
            return;
        }

        pickRequest.requestPick(remaining);
    }

    /**
     * Nhận danh sách ảnh người dùng vừa chọn và tải lần lượt lên Storage.
     *
     * <p>
     * Upload tuần tự chứ không song song: dễ báo tiến độ "ảnh thứ n/N", và tránh
     * mở nhiều kết nối cùng lúc trên mạng di động yếu.
     * </p>
     *
     * @param uris danh sách Uri từ Photo Picker
     */
    public void onImagesPicked(@Nullable List<Uri> uris) {
        if (uris == null || uris.isEmpty()) {
            return;
        }

        // Cắt bớt nếu người dùng chọn quá số ô còn trống
        int remaining = ImageUploader.MAX_IMAGES_PER_PRODUCT - imageUrls.size();
        List<Uri> accepted = uris.size() > remaining ? uris.subList(0, remaining) : uris;

        if (uris.size() > remaining) {
            Toast.makeText(context,
                    context.getString(R.string.image_limit_reached, ImageUploader.MAX_IMAGES_PER_PRODUCT),
                    Toast.LENGTH_SHORT).show();
        }

        uploadSequentially(new ArrayList<>(accepted), 0);
    }

    /**
     * Tải từng ảnh một, xong ảnh này mới sang ảnh kế.
     *
     * @param queue danh sách còn phải tải
     * @param index vị trí ảnh đang tải
     */
    private void uploadSequentially(List<Uri> queue, int index) {
        if (index >= queue.size()) {
            uploading = false;
            setUploadUiVisible(false);
            btnPick.setEnabled(true);
            Toast.makeText(context,
                    context.getString(R.string.image_upload_done, queue.size()),
                    Toast.LENGTH_SHORT).show();
            return;
        }

        uploading = true;
        btnPick.setEnabled(false);
        setUploadUiVisible(true);
        progressUpload.setProgress(0);
        textStatus.setText(context.getString(R.string.image_uploading, index + 1, queue.size()));

        ImageUploader.upload(context, productId, queue.get(index), new ImageUploader.UploadCallback() {
            @Override
            public void onSuccess(String downloadUrl) {
                imageUrls.add(downloadUrl);
                renderPreviews();
                uploadSequentially(queue, index + 1);
            }

            @Override
            public void onError(String message) {
                uploading = false;
                btnPick.setEnabled(true);
                setUploadUiVisible(false);
                Toast.makeText(context, message, Toast.LENGTH_LONG).show();
                // Dừng hẳn hàng đợi: mạng hỏng thì các ảnh sau cũng hỏng theo
            }

            @Override
            public void onProgress(int percent) {
                progressUpload.setProgress(percent);
            }
        });
    }

    /** Vẽ lại dải ảnh xem trước theo danh sách hiện tại. */
    private void renderPreviews() {
        layoutPreviews.removeAllViews();
        textNoImages.setVisibility(imageUrls.isEmpty() ? View.VISIBLE : View.GONE);

        LayoutInflater inflater = LayoutInflater.from(context);

        for (int i = 0; i < imageUrls.size(); i++) {
            final String url = imageUrls.get(i);

            View item = inflater.inflate(R.layout.item_image_preview, layoutPreviews, false);
            ImageView image = item.findViewById(R.id.imagePreview);
            TextView badge = item.findViewById(R.id.textPrimaryBadge);
            View btnRemove = item.findViewById(R.id.btnRemoveImage);

            Glide.with(context)
                    .load(url)
                    .placeholder(R.drawable.ic_image_placeholder)
                    .error(R.drawable.ic_image_placeholder)
                    .into(image);

            // Ảnh đầu tiên là ảnh đại diện
            badge.setVisibility(i == 0 ? View.VISIBLE : View.GONE);

            btnRemove.setOnClickListener(v -> removeImage(url));

            layoutPreviews.addView(item);
        }
    }

    /**
     * Gỡ ảnh khỏi danh sách và xoá luôn file trên Storage.
     *
     * <p>
     * Xoá file ngay để không tích rác: ảnh đã gỡ khỏi sản phẩm thì không còn ai
     * tham chiếu tới nữa. Nếu xoá trên máy chủ thất bại thì vẫn gỡ khỏi danh
     * sách — quan trọng là sản phẩm không còn trỏ tới ảnh đó.
     * </p>
     */
    private void removeImage(String url) {
        imageUrls.remove(url);
        renderPreviews();

        ImageUploader.deleteImage(url, new ImageUploader.DeleteCallback() {
            @Override
            public void onSuccess() {
                // Không cần báo gì, ảnh đã biến mất khỏi dải xem trước
            }

            @Override
            public void onError(String message) {
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void setUploadUiVisible(boolean visible) {
        int visibility = visible ? View.VISIBLE : View.GONE;
        progressUpload.setVisibility(visibility);
        textStatus.setVisibility(visibility);
    }
}
