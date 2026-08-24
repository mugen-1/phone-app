package com.example.phoneshopapp.utils;

import android.graphics.Bitmap;
import android.graphics.Color;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.util.EnumMap;
import java.util.Map;

/**
 * Vẽ chuỗi thành ảnh mã QR ngay trên thiết bị.
 *
 * <p>
 * Dùng ZXing chạy tại máy, không gọi dịch vụ sinh ảnh QR nào bên ngoài — vừa
 * không tốn phí, vừa không phải chờ mạng, vừa không gửi số tài khoản của shop ra
 * máy chủ của người khác.
 * </p>
 */
public final class QrBitmapUtils {

    /** Cạnh ảnh QR mặc định, đủ nét khi hiện gần hết bề ngang màn hình. */
    public static final int DEFAULT_SIZE_PX = 512;

    /**
     * Viền trắng quanh mã, tính theo ô chứ không phải pixel.
     *
     * <p>
     * ZXing mặc định chừa 4 ô, làm mã bị co lại khá nhiều trong ảnh. Để 1 ô là đủ
     * cho máy quét nhận dạng, phần viền còn lại để layout lo bằng padding.
     * </p>
     */
    private static final int QUIET_ZONE_MODULES = 1;

    private QrBitmapUtils() {
        // Lớp tiện ích, không cho khởi tạo
    }

    /** Vẽ mã QR ở kích thước mặc định. */
    @Nullable
    public static Bitmap encode(@NonNull String content) {
        return encode(content, DEFAULT_SIZE_PX);
    }

    /**
     * Vẽ chuỗi thành ảnh mã QR vuông.
     *
     * @param content nội dung, với VietQR là chuỗi từ {@link VietQrGenerator#build}
     * @param sizePx  cạnh ảnh tính bằng pixel
     * @return ảnh đen trắng, hoặc null nếu nội dung dài quá sức chứa của mã QR
     */
    @Nullable
    public static Bitmap encode(@NonNull String content, int sizePx) {
        if (content.trim().isEmpty() || sizePx <= 0) {
            return null;
        }

        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        // UTF-8 để nội dung chuyển khoản có ký tự lạ vẫn mã hoá được
        hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
        hints.put(EncodeHintType.MARGIN, QUIET_ZONE_MODULES);
        // Mức sửa lỗi M: quét được cả khi ảnh hơi mờ hoặc bị che một góc nhỏ,
        // mà mã vẫn không phình quá to như mức H.
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);

        try {
            BitMatrix matrix = new QRCodeWriter()
                    .encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints);
            return toBitmap(matrix);
        } catch (WriterException | IllegalArgumentException e) {
            // Nội dung vượt sức chứa của mã QR, hoặc kích thước không hợp lệ.
            // Trả null để chỗ gọi hiện thông báo thay vì làm sập màn hình.
            return null;
        }
    }

    /**
     * Đổ ma trận bit thành ảnh.
     *
     * <p>
     * Ghi cả ảnh bằng {@code setPixels} một lần thay vì gọi {@code setPixel} cho
     * từng điểm — với ảnh 512×512 thì đó là hơn 260 nghìn lượt gọi, đủ để thấy
     * giật khi vẽ trên luồng chính.
     * </p>
     */
    @NonNull
    private static Bitmap toBitmap(@NonNull BitMatrix matrix) {
        int width = matrix.getWidth();
        int height = matrix.getHeight();
        int[] pixels = new int[width * height];

        for (int y = 0; y < height; y++) {
            int offset = y * width;
            for (int x = 0; x < width; x++) {
                pixels[offset + x] = matrix.get(x, y) ? Color.BLACK : Color.WHITE;
            }
        }

        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        bitmap.setPixels(pixels, 0, width, 0, 0, width, height);
        return bitmap;
    }
}
