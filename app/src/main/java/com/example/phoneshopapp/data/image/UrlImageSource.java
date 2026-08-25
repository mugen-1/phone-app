package com.example.phoneshopapp.data.image;

import android.app.Dialog;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.example.phoneshopapp.R;
import com.google.android.material.textfield.TextInputEditText;

/**
 * Lấy ảnh sản phẩm bằng cách dán URL ảnh có sẵn trên mạng.
 *
 * <p>
 * Điểm chính: URL chỉ được chấp nhận khi Glide <b>tải được ảnh thật</b>. Nút
 * thêm bị khoá cho tới lúc ảnh hiện lên trong khung xem trước. Nhờ vậy không
 * lưu nhầm URL hỏng khiến sản phẩm hiển thị ô ảnh vỡ ngoài cửa hàng.
 * </p>
 *
 * <p>
 * Đây là nguồn ảnh cho giai đoạn Spark plan. Khi nâng Blaze, viết
 * {@code FirebaseImageSource implements ProductImageSource} rồi đổi dòng khởi
 * tạo — phần giao diện không phải sửa gì.
 * </p>
 */
public class UrlImageSource implements ProductImageSource {

    /** Thời gian chờ sau khi ngừng gõ mới thử tải ảnh, tính bằng ms. */
    private static final long PREVIEW_DEBOUNCE_MS = 500;

    @Override
    public void pickImage(@NonNull Fragment host, @NonNull Callback callback) {
        pickImage(host.requireContext(), callback);
    }

    @Override
    public void pickImage(@NonNull Context context, @NonNull Callback callback) {
        Dialog dialog = new Dialog(context);
        View view = LayoutInflater.from(context).inflate(R.layout.dialog_input_image_url, null);
        dialog.setContentView(view);

        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        new UrlPreviewController(context, view, dialog, callback).attach();

        dialog.show();
    }

    @Override
    public boolean supportsDelete() {
        // Ảnh nằm trên máy chủ của bên khác, gỡ khỏi sản phẩm là xong
        return false;
    }

    @Override
    public void delete(@NonNull String imageUrl, @NonNull Callback callback) {
        // Không có file nào thuộc quyền quản lý của app để xoá.
        // Báo thành công để chỗ gọi coi như hoàn tất.
        callback.onSuccess(imageUrl);
    }

    /**
     * Kiểm tra URL có đúng dạng liên kết web không.
     *
     * <p>
     * Lọc trước khi thử tải để khỏi tốn một vòng gọi mạng cho chuỗi rõ ràng
     * không phải URL.
     * </p>
     *
     * @param url chuỗi người dùng nhập
     * @return true nếu bắt đầu bằng http:// hoặc https://
     */
    static boolean isWebUrl(@Nullable String url) {
        if (url == null) {
            return false;
        }
        String lower = url.trim().toLowerCase();
        return lower.startsWith("http://") || lower.startsWith("https://");
    }

    /**
     * Điều khiển việc xem trước ảnh trong dialog nhập URL.
     *
     * <p>
     * Tách riêng để phần dựng dialog không lẫn với logic chờ gõ xong, tải thử và
     * bật/tắt nút thêm.
     * </p>
     */
    private static final class UrlPreviewController {

        private final Context context;
        private final Dialog dialog;
        private final Callback callback;

        private final TextInputEditText editUrl;
        private final ImageView imagePreview;
        private final ProgressBar progressPreview;
        private final TextView textStatus;
        private final Button btnSave;
        private final Button btnCancel;

        private final Handler handler = new Handler(Looper.getMainLooper());
        private Runnable pendingPreview;

        /** URL đã xác nhận tải được. null nghĩa là chưa có ảnh hợp lệ. */
        private String verifiedUrl;

        UrlPreviewController(Context context, View root, Dialog dialog, Callback callback) {
            this.context = context;
            this.dialog = dialog;
            this.callback = callback;

            this.editUrl = root.findViewById(R.id.editImageUrl);
            this.imagePreview = root.findViewById(R.id.imagePreview);
            this.progressPreview = root.findViewById(R.id.progressPreview);
            this.textStatus = root.findViewById(R.id.textPreviewStatus);
            this.btnSave = root.findViewById(R.id.btnSaveUrl);
            this.btnCancel = root.findViewById(R.id.btnCancelUrl);
        }

        void attach() {
            editUrl.addTextChangedListener(new TextWatcher() {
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
                    schedulePreview(s != null ? s.toString().trim() : "");
                }
            });

            btnCancel.setOnClickListener(v -> {
                cancelPending();
                dialog.dismiss();
                // Người dùng chủ động huỷ, không cần báo lỗi
                callback.onError(null);
            });

            btnSave.setOnClickListener(v -> {
                if (verifiedUrl == null) {
                    return;
                }
                cancelPending();
                dialog.dismiss();
                callback.onSuccess(verifiedUrl);
            });

            dialog.setOnDismissListener(d -> cancelPending());
        }

        /**
         * Hẹn giờ tải thử ảnh. Mỗi lần gõ đều huỷ lần hẹn trước, nên chỉ tải khi
         * người dùng đã ngừng gõ đủ lâu.
         */
        private void schedulePreview(String url) {
            cancelPending();
            setVerified(null);

            if (url.isEmpty()) {
                showIdle(R.string.image_url_preview_empty);
                return;
            }

            if (!isWebUrl(url)) {
                showIdle(R.string.image_url_invalid_scheme);
                return;
            }

            pendingPreview = () -> loadPreview(url);
            handler.postDelayed(pendingPreview, PREVIEW_DEBOUNCE_MS);
        }

        /** Tải thử ảnh; chỉ khi Glide tải được mới cho phép thêm. */
        private void loadPreview(String url) {
            showLoading();

            Glide.with(context)
                    .load(url)
                    .listener(new RequestListener<Drawable>() {
                        @Override
                        public boolean onLoadFailed(@Nullable GlideException e, Object model,
                                                    Target<Drawable> target, boolean isFirstResource) {
                            showIdle(R.string.image_url_load_failed);
                            setVerified(null);
                            return false;
                        }

                        @Override
                        public boolean onResourceReady(Drawable resource, Object model,
                                                       Target<Drawable> target, DataSource dataSource,
                                                       boolean isFirstResource) {
                            progressPreview.setVisibility(View.GONE);
                            textStatus.setVisibility(View.GONE);
                            imagePreview.setVisibility(View.VISIBLE);
                            setVerified(url);
                            return false;
                        }
                    })
                    .into(imagePreview);
        }

        private void showLoading() {
            progressPreview.setVisibility(View.VISIBLE);
            textStatus.setVisibility(View.GONE);
            imagePreview.setVisibility(View.INVISIBLE);
        }

        /**
         * Về trạng thái chưa có ảnh, kèm thông báo lý do.
         *
         * @param messageRes chuỗi giải thích hiển thị giữa khung xem trước
         */
        private void showIdle(int messageRes) {
            progressPreview.setVisibility(View.GONE);
            imagePreview.setVisibility(View.INVISIBLE);
            imagePreview.setImageDrawable(null);
            textStatus.setVisibility(View.VISIBLE);
            textStatus.setText(messageRes);
        }

        /** Chỉ bật nút thêm khi đã có URL tải được thật. */
        private void setVerified(@Nullable String url) {
            verifiedUrl = url;
            btnSave.setEnabled(url != null);
        }

        private void cancelPending() {
            if (pendingPreview != null) {
                handler.removeCallbacks(pendingPreview);
                pendingPreview = null;
            }
        }
    }
}
