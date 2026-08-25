package com.example.phoneshopapp.utils;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;

/**
 * Bỏ dấu tiếng Việt để so khớp tìm kiếm.
 *
 * <p>
 * Người dùng gõ trên bàn phím điện thoại thường bỏ luôn dấu — "dien thoai",
 * "samsung galaxy" — trong khi tên sản phẩm trên Firestore lại có dấu đầy đủ.
 * So khớp thẳng hai chuỗi đó thì không bao giờ trúng, và màn tìm kiếm trả về
 * rỗng dù hàng đang nằm sẵn trong kho.
 * </p>
 *
 * <p>
 * Điểm mấu chốt: {@link #fold(String)} giữ NGUYÊN độ dài chuỗi — mỗi ký tự gốc
 * đổi thành đúng một ký tự đã bỏ dấu. Nhờ vậy vị trí tìm được trên chuỗi đã bỏ
 * dấu cũng chính là vị trí trên chuỗi gốc, và phần tô sáng kết quả
 * ({@code SpannableString}) không bị lệch. Gọi thẳng
 * {@code Normalizer.normalize(s, NFD)} cho cả câu thì chuỗi dài ra vì mỗi dấu
 * tách thành một ký tự riêng, và mọi chỉ số sau đó đều sai.
 * </p>
 *
 * <p>
 * Lớp thuần Java, không chạm gì tới Android, để phase 7.2 viết unit test chạy
 * trên JVM mà không cần máy ảo.
 * </p>
 */
public final class VietnameseTextUtils {

    private VietnameseTextUtils() {
        // Lớp tiện ích
    }

    /**
     * Chuyển chuỗi về dạng thường, không dấu, giữ nguyên độ dài.
     *
     * @return chuỗi đã bỏ dấu; chuỗi rỗng nếu đầu vào null
     */
    public static String fold(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }

        StringBuilder builder = new StringBuilder(input.length());
        for (int i = 0; i < input.length(); i++) {
            builder.append(foldChar(input.charAt(i)));
        }
        return builder.toString();
    }

    /**
     * Bỏ dấu đúng một ký tự.
     *
     * <p>
     * Chữ đ/Đ phải xử lý riêng: nó là một chữ cái độc lập trong bảng chữ cái
     * tiếng Việt chứ không phải chữ d có thêm dấu, nên NFD không tách được gì.
     * </p>
     */
    private static char foldChar(char c) {
        if (c == 'đ' || c == 'Đ') {
            return 'd';
        }

        char lower = Character.toLowerCase(c);
        if (lower < 128) {
            // ASCII: không có dấu để bỏ, khỏi tốn công tách chuẩn hoá
            return lower;
        }

        String decomposed = Normalizer.normalize(String.valueOf(lower), Normalizer.Form.NFD);
        for (int i = 0; i < decomposed.length(); i++) {
            char candidate = decomposed.charAt(i);
            if (Character.getType(candidate) != Character.NON_SPACING_MARK) {
                return candidate;
            }
        }
        return lower;
    }

    /**
     * Tách từ khoá thành các tiếng đã bỏ dấu.
     *
     * <p>
     * Tách theo khoảng trắng để "galaxy s24" khớp được cả "Samsung Galaxy S24
     * Ultra" — người dùng hiếm khi gõ đúng nguyên văn tên sản phẩm.
     * </p>
     *
     * @return danh sách tiếng, rỗng nếu từ khoá chỉ có khoảng trắng
     */
    public static List<String> tokenize(String query) {
        List<String> tokens = new ArrayList<>();
        String folded = fold(query);

        // Tách bằng vòng lặp chứ không bằng biểu thức chính quy: cắt chuỗi là việc
        // chạy lại sau mỗi phím gõ, mà mỗi lần gọi split() là một lần dịch biểu thức
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < folded.length(); i++) {
            char c = folded.charAt(i);

            if (Character.isWhitespace(c)) {
                if (current.length() > 0) {
                    tokens.add(current.toString());
                    current.setLength(0);
                }
                continue;
            }
            current.append(c);
        }

        if (current.length() > 0) {
            tokens.add(current.toString());
        }
        return tokens;
    }

    /** Hai chuỗi giống nhau khi đã bỏ dấu và bỏ hoa thường. */
    public static boolean equalsFolded(String a, String b) {
        return fold(a).equals(fold(b));
    }
}
