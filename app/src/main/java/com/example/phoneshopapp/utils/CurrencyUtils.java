package com.example.phoneshopapp.utils;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/**
 * Tiện ích xử lý tiền tệ VND.
 *
 * <p>
 * Nguyên tắc: tiền luôn được lưu và tính bằng {@code long} (đơn vị đồng, không
 * có phần thập phân). Dùng {@code double} cho tiền gây sai số làm tròn khi cộng
 * dồn nhiều dòng đơn hàng.
 * </p>
 */
public final class CurrencyUtils {

    /** Locale Việt Nam dùng cho mọi định dạng tiền hiển thị. */
    private static final Locale VN_LOCALE = new Locale("vi", "VN");

    /** Ký hiệu tiền tệ hiển thị sau con số, theo quy ước Việt Nam. */
    private static final String VND_SYMBOL = "₫";

    private CurrencyUtils() {
        // Lớp tiện ích, không cho khởi tạo
    }

    /**
     * Chuyển chuỗi giá về số nguyên VND.
     *
     * <p>
     * Chấp nhận các dạng đang có trong dữ liệu: {@code "1.290.000₫"},
     * {@code "1,290,000"}, {@code "1290000"}, {@code "$999"},
     * {@code "25.990.000 đ"}. Mọi ký tự không phải chữ số đều bị loại bỏ, kể cả
     * dấu chấm và dấu phẩy — vì trong định dạng Việt Nam chúng là dấu phân cách
     * hàng nghìn chứ không phải dấu thập phân.
     * </p>
     *
     * @param raw chuỗi giá gốc
     * @return số tiền VND dạng số nguyên
     * @throws IllegalArgumentException khi chuỗi rỗng hoặc không chứa chữ số nào.
     *                                  Cố tình KHÔNG trả về 0 để lỗi dữ liệu lộ ra
     *                                  ngay thay vì âm thầm hiển thị giá 0đ.
     */
    public static long parseVnd(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new IllegalArgumentException("Chuỗi giá rỗng, không parse được");
        }

        // Bỏ toàn bộ ký tự không phải chữ số: ký hiệu tiền tệ, khoảng trắng,
        // dấu phân cách hàng nghìn (cả "." lẫn ",")
        String digitsOnly = raw.replaceAll("[^0-9]", "");

        if (digitsOnly.isEmpty()) {
            throw new IllegalArgumentException("Chuỗi giá không chứa chữ số nào: " + raw);
        }

        try {
            return Long.parseLong(digitsOnly);
        } catch (NumberFormatException e) {
            // Chỉ xảy ra khi chuỗi số dài quá sức chứa của long
            throw new IllegalArgumentException("Giá trị vượt quá giới hạn cho phép: " + raw, e);
        }
    }

    /**
     * Chuyển chuỗi giá về số nguyên VND, trả về giá trị mặc định khi không parse
     * được thay vì ném ngoại lệ.
     *
     * <p>
     * Dùng ở những chỗ không được phép crash vì một bản ghi dữ liệu hỏng — ví dụ
     * khi nạp danh sách sản phẩm từ Firestore. Ở các chỗ cần chặn dữ liệu sai
     * (nhập liệu, thanh toán) hãy dùng {@link #parseVnd(String)}.
     * </p>
     *
     * @param raw          chuỗi giá gốc
     * @param defaultValue giá trị trả về khi không parse được
     * @return số tiền VND, hoặc {@code defaultValue} nếu chuỗi không hợp lệ
     */
    public static long parseVndOrDefault(String raw, long defaultValue) {
        try {
            return parseVnd(raw);
        } catch (IllegalArgumentException e) {
            return defaultValue;
        }
    }

    /**
     * Định dạng số tiền VND để hiển thị.
     *
     * @param vnd số tiền dạng số nguyên
     * @return chuỗi dạng {@code "1.290.000 ₫"} theo quy ước Việt Nam
     */
    public static String formatVnd(long vnd) {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(VN_LOCALE);
        symbols.setGroupingSeparator('.');

        DecimalFormat formatter = new DecimalFormat("#,##0", symbols);
        return formatter.format(vnd) + " " + VND_SYMBOL;
    }

    /**
     * Định dạng số tiền VND kèm dấu trừ ở đầu, dùng cho dòng giảm giá.
     *
     * @param vnd số tiền được giảm (truyền vào số dương)
     * @return chuỗi dạng {@code "-1.290.000 ₫"}
     */
    public static String formatVndNegative(long vnd) {
        return "-" + formatVnd(vnd);
    }
}
