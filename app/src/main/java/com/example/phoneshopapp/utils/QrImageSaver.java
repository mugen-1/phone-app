package com.example.phoneshopapp.utils;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.IOException;
import java.io.OutputStream;

/**
 * Lưu ảnh mã QR vào thư viện ảnh của máy.
 *
 * <p>
 * Dùng MediaStore nên <b>không cần xin quyền nào</b> — từ Android 10 trở lên, ghi
 * ảnh của chính app vào thư viện chung không còn đòi
 * {@code WRITE_EXTERNAL_STORAGE}. App này đặt minSdk 31 nên luôn đi đường đó.
 * </p>
 */
public final class QrImageSaver {

    private static final String TAG = "QrImageSaver";

    /** Thư mục con trong Pictures, để ảnh của shop không lẫn vào ảnh chụp màn hình. */
    private static final String ALBUM_NAME = "PhoneShop";

    private static final int JPEG_QUALITY = 100;

    private QrImageSaver() {
        // Lớp tiện ích, không cho khởi tạo
    }

    /**
     * Lưu ảnh vào Pictures/PhoneShop.
     *
     * @param context  context bất kỳ
     * @param bitmap   ảnh cần lưu
     * @param fileName tên file chưa có phần đuôi
     * @return Uri ảnh vừa lưu, hoặc null nếu lưu hỏng
     */
    @Nullable
    public static Uri save(@NonNull Context context,
                           @NonNull Bitmap bitmap,
                           @NonNull String fileName) {
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, fileName + ".png");
        values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
        values.put(MediaStore.Images.Media.RELATIVE_PATH,
                Environment.DIRECTORY_PICTURES + "/" + ALBUM_NAME);
        // Đánh dấu đang ghi dở để thư viện ảnh không hiện ảnh vỡ giữa chừng
        values.put(MediaStore.Images.Media.IS_PENDING, 1);

        ContentResolver resolver = context.getContentResolver();
        Uri uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);

        if (uri == null) {
            Log.w(TAG, "Khong tao duoc ban ghi anh trong MediaStore");
            return null;
        }

        try (OutputStream out = resolver.openOutputStream(uri)) {
            if (out == null) {
                throw new IOException("Khong mo duoc luong ghi");
            }

            // PNG không mất nét: mã QR mà bị nén nhoè là máy quét đọc sai
            bitmap.compress(Bitmap.CompressFormat.PNG, JPEG_QUALITY, out);

        } catch (IOException e) {
            Log.w(TAG, "Ghi anh that bai, don lai ban ghi rong", e);
            // Không dọn thì thư viện còn lại một mục ảnh hỏng vĩnh viễn
            resolver.delete(uri, null, null);
            return null;
        }

        values.clear();
        values.put(MediaStore.Images.Media.IS_PENDING, 0);
        resolver.update(uri, values, null, null);

        return uri;
    }
}
