package com.example.phoneshopapp.utils;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.storage.FirebaseStorage;
import com.google.firebase.storage.StorageMetadata;
import com.google.firebase.storage.StorageReference;
import com.google.firebase.storage.UploadTask;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.SecureRandom;

/**
 * Nén và tải ảnh sản phẩm lên Firebase Storage.
 *
 * <p>
 * Ảnh gốc từ máy người dùng thường 3–8MB. Upload thẳng vừa tốn băng thông của
 * admin, vừa làm app khách tải chậm. Lớp này thu nhỏ cạnh dài về tối đa 1200px
 * và encode WEBP chất lượng 80 trước khi upload — kích thước thường giảm còn
 * dưới 300KB mà mắt thường không phân biệt được.
 * </p>
 *
 * <p>
 * Việc chọn ảnh dùng Android Photo Picker
 * ({@code ActivityResultContracts.PickVisualMedia}) nên KHÔNG cần xin quyền
 * {@code READ_EXTERNAL_STORAGE} — người dùng chỉ cấp quyền cho đúng ảnh họ chọn.
 * </p>
 */
public final class ImageUploader {

    private static final String TAG = "ImageUploader";

    /** Thư mục gốc chứa ảnh sản phẩm trên Storage. Phải khớp storage.rules. */
    private static final String PRODUCTS_PATH = "products";

    /** Cạnh dài tối đa sau khi thu nhỏ, tính bằng pixel. */
    private static final int MAX_DIMENSION_PX = 1200;

    /** Chất lượng nén WEBP, 0–100. */
    private static final int WEBP_QUALITY = 80;

    /** Số ảnh tối đa mỗi sản phẩm. */
    public static final int MAX_IMAGES_PER_PRODUCT = 5;

    private static final SecureRandom RANDOM = new SecureRandom();

    private ImageUploader() {
        // Lớp tiện ích, không cho khởi tạo
    }

    /** Callback cho một lượt upload. */
    public interface UploadCallback {
        /**
         * Upload xong.
         *
         * @param downloadUrl URL tải ảnh, lưu vào Firestore
         */
        void onSuccess(String downloadUrl);

        /**
         * Upload thất bại.
         *
         * @param message thông báo tiếng Việt hiển thị được cho người dùng
         */
        void onError(String message);

        /**
         * Tiến độ upload.
         *
         * @param percent phần trăm đã tải, 0–100
         */
        void onProgress(int percent);
    }

    /** Callback cho thao tác xoá ảnh. */
    public interface DeleteCallback {
        void onSuccess();

        void onError(String message);
    }

    /**
     * Nén ảnh rồi tải lên Storage.
     *
     * @param context   context để đọc nội dung Uri
     * @param productId mã sản phẩm, dùng làm thư mục chứa
     * @param imageUri  Uri ảnh do Photo Picker trả về
     * @param callback  nơi nhận tiến độ và kết quả
     */
    public static void upload(@NonNull Context context,
                              @NonNull String productId,
                              @NonNull Uri imageUri,
                              @NonNull UploadCallback callback) {
        byte[] data;
        try {
            data = compressToWebp(context, imageUri);
        } catch (IOException e) {
            Log.e(TAG, "Khong doc/nen duoc anh", e);
            callback.onError("Không đọc được ảnh đã chọn. Vui lòng thử ảnh khác.");
            return;
        } catch (OutOfMemoryError e) {
            Log.e(TAG, "Het bo nho khi nen anh", e);
            callback.onError("Ảnh quá lớn để xử lý. Vui lòng chọn ảnh nhỏ hơn.");
            return;
        }

        if (data == null) {
            callback.onError("Không đọc được ảnh đã chọn. Vui lòng thử ảnh khác.");
            return;
        }

        StorageReference ref = FirebaseStorage.getInstance()
                .getReference()
                .child(buildObjectPath(productId));

        StorageMetadata metadata = new StorageMetadata.Builder()
                .setContentType("image/webp")
                .build();

        UploadTask task = ref.putBytes(data, metadata);

        task.addOnProgressListener(snapshot -> {
            long total = snapshot.getTotalByteCount();
            if (total > 0) {
                int percent = (int) (100 * snapshot.getBytesTransferred() / total);
                callback.onProgress(percent);
            }
        });

        task.addOnSuccessListener(snapshot -> ref.getDownloadUrl()
                .addOnSuccessListener(uri -> {
                    Log.d(TAG, "Upload xong: " + uri);
                    callback.onSuccess(uri.toString());
                })
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Upload xong nhung khong lay duoc download URL", e);
                    callback.onError("Tải ảnh lên xong nhưng không lấy được đường dẫn. Vui lòng thử lại.");
                }));

        task.addOnFailureListener(e -> {
            Log.e(TAG, "Upload that bai", e);
            callback.onError("Không tải được ảnh lên. Kiểm tra kết nối mạng và quyền quản trị.");
        });
    }

    /**
     * Xoá một ảnh trên Storage theo URL.
     *
     * <p>
     * URL được xác thực thuộc bucket của chính app trước khi xoá. Nếu không kiểm
     * tra, một URL trỏ sang bucket khác có thể khiến thao tác xoá đi sai chỗ.
     * </p>
     *
     * @param downloadUrl URL ảnh đã lưu trong Firestore
     * @param callback    nơi nhận kết quả
     */
    public static void deleteImage(@Nullable String downloadUrl, @NonNull DeleteCallback callback) {
        if (downloadUrl == null || downloadUrl.trim().isEmpty()) {
            callback.onError("Không có đường dẫn ảnh để xoá.");
            return;
        }

        StorageReference ref;
        try {
            ref = FirebaseStorage.getInstance().getReferenceFromUrl(downloadUrl);
        } catch (IllegalArgumentException e) {
            // getReferenceFromUrl ném lỗi khi URL không thuộc bucket của app này
            Log.w(TAG, "URL khong thuoc bucket cua app: " + downloadUrl, e);
            callback.onError("Đường dẫn ảnh không hợp lệ.");
            return;
        }

        // Chặn xoá ngoài thư mục products/ dù URL có hợp lệ về bucket
        if (!ref.getPath().startsWith("/" + PRODUCTS_PATH + "/")) {
            Log.w(TAG, "Chan xoa ngoai thu muc products/: " + ref.getPath());
            callback.onError("Đường dẫn ảnh không hợp lệ.");
            return;
        }

        ref.delete()
                .addOnSuccessListener(v -> callback.onSuccess())
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Xoa anh that bai", e);
                    callback.onError("Không xoá được ảnh trên máy chủ.");
                });
    }

    /**
     * Sinh đường dẫn lưu ảnh.
     *
     * <p>
     * Tên file gắn timestamp và chuỗi ngẫu nhiên nên mỗi lần upload là một file
     * mới. Nếu dùng tên cố định, CDN và Glide sẽ cache ảnh cũ và admin đổi ảnh
     * xong vẫn thấy ảnh trước đó.
     * </p>
     *
     * @param productId mã sản phẩm
     * @return đường dẫn dạng {@code products/{productId}/{timestamp}_{random}.webp}
     */
    private static String buildObjectPath(String productId) {
        String random = Long.toHexString(RANDOM.nextLong() & 0xFFFFFFFFL);
        return PRODUCTS_PATH + "/" + productId + "/" + System.currentTimeMillis() + "_" + random + ".webp";
    }

    /**
     * Đọc ảnh từ Uri, thu nhỏ và encode WEBP.
     *
     * @param context  context để mở InputStream
     * @param imageUri Uri ảnh
     * @return mảng byte đã nén, null nếu không giải mã được
     * @throws IOException khi không đọc được nội dung Uri
     */
    private static byte[] compressToWebp(Context context, Uri imageUri) throws IOException {
        // Lượt 1: chỉ đọc kích thước để tính hệ số thu nhỏ, chưa nạp ảnh vào bộ nhớ
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        try (InputStream in = context.getContentResolver().openInputStream(imageUri)) {
            if (in == null) {
                return null;
            }
            BitmapFactory.decodeStream(in, null, bounds);
        }

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null;
        }

        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight);

        // Lượt 2: nạp ảnh ở kích thước đã giảm
        Bitmap decoded;
        try (InputStream in = context.getContentResolver().openInputStream(imageUri)) {
            if (in == null) {
                return null;
            }
            decoded = BitmapFactory.decodeStream(in, null, options);
        }

        if (decoded == null) {
            return null;
        }

        Bitmap scaled = scaleToMaxDimension(decoded);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        scaled.compress(Bitmap.CompressFormat.WEBP_LOSSY, WEBP_QUALITY, out);

        if (scaled != decoded) {
            scaled.recycle();
        }
        decoded.recycle();

        return out.toByteArray();
    }

    /**
     * Tính hệ số giảm mẫu cho BitmapFactory, luôn là luỹ thừa của 2.
     *
     * @param width  chiều rộng ảnh gốc
     * @param height chiều cao ảnh gốc
     * @return hệ số inSampleSize
     */
    private static int calculateInSampleSize(int width, int height) {
        int sampleSize = 1;
        int longEdge = Math.max(width, height);

        while (longEdge / sampleSize > MAX_DIMENSION_PX * 2) {
            sampleSize *= 2;
        }
        return sampleSize;
    }

    /**
     * Thu nhỏ ảnh sao cho cạnh dài không vượt {@link #MAX_DIMENSION_PX}, giữ
     * nguyên tỉ lệ. Ảnh đã nhỏ hơn thì trả về nguyên bản.
     *
     * @param source ảnh nguồn
     * @return ảnh đã thu nhỏ, hoặc chính ảnh nguồn nếu không cần thu
     */
    private static Bitmap scaleToMaxDimension(Bitmap source) {
        int width = source.getWidth();
        int height = source.getHeight();
        int longEdge = Math.max(width, height);

        if (longEdge <= MAX_DIMENSION_PX) {
            return source;
        }

        float ratio = (float) MAX_DIMENSION_PX / longEdge;
        int targetWidth = Math.max(1, Math.round(width * ratio));
        int targetHeight = Math.max(1, Math.round(height * ratio));

        return Bitmap.createScaledBitmap(source, targetWidth, targetHeight, true);
    }
}
