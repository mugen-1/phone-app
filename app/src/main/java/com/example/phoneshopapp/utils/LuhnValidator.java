package com.example.phoneshopapp.utils;

import androidx.annotation.Nullable;

/**
 * Kiểm tra số thẻ bằng thuật toán Luhn.
 *
 * <p>
 * Luhn là phép kiểm tra chữ số cuối mà mọi số thẻ ngân hàng thật đều thoả. Nó
 * <b>không</b> nói thẻ có tồn tại hay còn tiền không — chỉ bắt được lỗi gõ nhầm
 * một chữ số hoặc đảo hai chữ số liền nhau.
 * </p>
 *
 * <p>
 * Ở đây dùng cho cổng thanh toán mô phỏng: số thẻ là số giả, nhưng vẫn bắt phải
 * qua Luhn để màn hình cư xử giống cổng thật, gõ bừa là báo lỗi ngay.
 * </p>
 */
public final class LuhnValidator {

    /** Ngắn hơn thì không phải số thẻ, dài hơn thì vượt chuẩn ISO/IEC 7812. */
    private static final int MIN_DIGITS = 12;
    private static final int MAX_DIGITS = 19;

    private LuhnValidator() {
        // Lớp tiện ích, không cho khởi tạo
    }

    /**
     * Số thẻ có hợp lệ theo Luhn không.
     *
     * <p>
     * Bỏ qua khoảng trắng và dấu gạch nối để người dùng gõ theo nhóm bốn chữ số
     * vẫn được chấp nhận.
     * </p>
     *
     * @param cardNumber chuỗi người dùng nhập
     */
    public static boolean isValid(@Nullable String cardNumber) {
        String digits = normalize(cardNumber);

        if (digits.length() < MIN_DIGITS || digits.length() > MAX_DIGITS) {
            return false;
        }

        int sum = 0;
        boolean doubleIt = false;

        // Duyệt từ phải sang trái, nhân đôi mỗi chữ số thứ hai
        for (int i = digits.length() - 1; i >= 0; i--) {
            int digit = digits.charAt(i) - '0';

            if (doubleIt) {
                digit *= 2;
                // Nhân đôi ra hai chữ số thì cộng hai chữ số đó lại, tương đương trừ 9
                if (digit > 9) {
                    digit -= 9;
                }
            }

            sum += digit;
            doubleIt = !doubleIt;
        }

        return sum % 10 == 0;
    }

    /** Bỏ khoảng trắng và gạch nối, giữ lại đúng chữ số. */
    public static String normalize(@Nullable String cardNumber) {
        if (cardNumber == null) {
            return "";
        }
        return cardNumber.replaceAll("[^0-9]", "");
    }

    /**
     * Che số thẻ, chỉ để lộ bốn chữ số cuối.
     *
     * <p>
     * Dùng khi hiện lại số thẻ sau lúc nhập. Kể cả là số giả cũng nên che, vì màn
     * hình này mô phỏng cổng thật — thói quen hiện đủ số thẻ ra là thói quen xấu.
     * </p>
     */
    public static String mask(@Nullable String cardNumber) {
        String digits = normalize(cardNumber);
        if (digits.length() <= 4) {
            return digits;
        }
        return "•••• " + digits.substring(digits.length() - 4);
    }
}
