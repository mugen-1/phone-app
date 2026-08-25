package com.example.phoneshopapp.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Kiểm tra thuật toán Luhn.
 *
 * <p>
 * Các số dùng làm ca kiểm thử là <b>số thẻ thử nghiệm công khai</b> do các tổ
 * chức thẻ công bố cho lập trình viên, không phải số thẻ của ai cả.
 * </p>
 */
public class LuhnValidatorTest {

    /** Số thẻ thử nghiệm công khai, đều phải qua Luhn. */
    private static final String[] VALID_CARDS = {
            "4111111111111111",   // Visa
            "5500005555555559",   // Mastercard
            "378282246310005",    // American Express, 15 chữ số
            "6011111111111117",   // Discover
            "4222222222222",      // Visa 13 chữ số
    };

    @Test
    public void soTheThuNghiem_deuHopLe() {
        for (String card : VALID_CARDS) {
            assertTrue("Phai hop le: " + card, LuhnValidator.isValid(card));
        }
    }

    /**
     * Đổi đúng một chữ số là phải hỏng.
     *
     * <p>
     * Đây chính là việc Luhn sinh ra để làm: bắt lỗi gõ nhầm. Test này quét mọi
     * vị trí của một số thẻ, thay từng chữ số bằng chín giá trị còn lại, và
     * khẳng định không cái nào lọt qua.
     * </p>
     */
    @Test
    public void doiMotChuSo_luonBiBat() {
        String card = "4111111111111111";

        for (int i = 0; i < card.length(); i++) {
            char original = card.charAt(i);

            for (char digit = '0'; digit <= '9'; digit++) {
                if (digit == original) {
                    continue;
                }

                String tampered = card.substring(0, i) + digit + card.substring(i + 1);
                assertFalse("Phai chan " + tampered, LuhnValidator.isValid(tampered));
            }
        }
    }

    @Test
    public void chapNhanKhoangTrangVaGachNoi() {
        assertTrue(LuhnValidator.isValid("4111 1111 1111 1111"));
        assertTrue(LuhnValidator.isValid("4111-1111-1111-1111"));
        assertTrue(LuhnValidator.isValid("  4111111111111111  "));
    }

    @Test
    public void quaNganHoacQuaDai_biChan() {
        assertFalse("11 chu so la qua ngan", LuhnValidator.isValid("41111111111"));
        assertFalse("20 chu so la qua dai", LuhnValidator.isValid("41111111111111111110"));
    }

    @Test
    public void chuoiRongVaNull_biChan() {
        assertFalse(LuhnValidator.isValid(null));
        assertFalse(LuhnValidator.isValid(""));
        assertFalse(LuhnValidator.isValid("   "));
    }

    @Test
    public void chuoiToanChuCai_biChan() {
        assertFalse(LuhnValidator.isValid("abcdefghijklmnop"));
    }

    @Test
    public void normalize_chiGiuChuSo() {
        assertEquals("4111111111111111", LuhnValidator.normalize("4111-1111 1111.1111"));
        assertEquals("", LuhnValidator.normalize(null));
    }

    @Test
    public void mask_chiLoBonChuSoCuoi() {
        assertEquals("•••• 1111", LuhnValidator.mask("4111111111111111"));
        assertEquals("123", LuhnValidator.mask("123"));
        assertEquals("", LuhnValidator.mask(null));
    }
}
