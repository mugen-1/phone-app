package com.example.phoneshopapp.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.example.phoneshopapp.models.PaymentMethod;
import com.example.phoneshopapp.models.PaymentStatus;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

/**
 * Kiểm tra bảng chuyển trạng thái thanh toán.
 *
 * <p>
 * Cách kiểm: liệt kê thẳng ra tập cặp hợp lệ, rồi quét TOÀN BỘ tích Descartes của
 * các trạng thái và khẳng định mọi cặp ngoài danh sách đều bị chặn. Nhờ vậy thêm
 * một hằng số mới vào {@link PaymentStatus} mà quên khai đường đi là test đỏ ngay,
 * thay vì lọt vì không ai nghĩ ra phải viết thêm ca kiểm thử.
 * </p>
 */
public class PaymentStateMachineTest {

    /** Toàn bộ cặp được phép. Sửa bảng trong lớp chính thì phải sửa cả ở đây. */
    private static final String[][] VALID_PAIRS = {
            {"UNPAID", "PENDING"},
            {"UNPAID", "PAID"},
            {"UNPAID", "CANCELLED"},
            {"PENDING", "PAID"},
            {"PENDING", "FAILED"},
            {"PENDING", "CANCELLED"},
            {"PAID", "REFUND_PENDING"},
            {"FAILED", "PENDING"},
            {"FAILED", "CANCELLED"},
            {"REFUND_PENDING", "REFUNDED"},
            {"REFUND_PENDING", "PAID"},
    };

    private static Set<String> validPairKeys() {
        Set<String> keys = new HashSet<>();
        for (String[] pair : VALID_PAIRS) {
            keys.add(pair[0] + "->" + pair[1]);
        }
        return keys;
    }

    @Test
    public void moiCapHopLe_deuDuocPhep() {
        for (String[] pair : VALID_PAIRS) {
            PaymentStatus from = PaymentStatus.valueOf(pair[0]);
            PaymentStatus to = PaymentStatus.valueOf(pair[1]);

            assertTrue("Phai cho phep " + pair[0] + " -> " + pair[1],
                    PaymentStateMachine.canTransition(from, to));
        }
    }

    @Test
    public void moiCapNgoaiDanhSach_deuBiChan() {
        Set<String> valid = validPairKeys();

        for (PaymentStatus from : PaymentStatus.values()) {
            for (PaymentStatus to : PaymentStatus.values()) {
                String key = from.name() + "->" + to.name();
                if (valid.contains(key)) {
                    continue;
                }

                assertFalse("Phai chan " + key,
                        PaymentStateMachine.canTransition(from, to));
            }
        }
    }

    /** Bước nguy hiểm nhất: ghi nhận đã thu tiền cho giao dịch từng hỏng. */
    @Test
    public void failed_khongDuocNhayThangSangPaid() {
        assertFalse(PaymentStateMachine.canTransition(
                PaymentStatus.FAILED, PaymentStatus.PAID));
    }

    @Test
    public void chuyenSangChinhNo_luonBiChan() {
        for (PaymentStatus status : PaymentStatus.values()) {
            assertFalse("Khong duoc chuyen " + status + " sang chinh no",
                    PaymentStateMachine.canTransition(status, status));
        }
    }

    @Test
    public void trangThaiNull_biChan() {
        assertFalse(PaymentStateMachine.canTransition(null, PaymentStatus.PAID));
        assertFalse(PaymentStateMachine.canTransition(PaymentStatus.UNPAID, null));
        assertFalse(PaymentStateMachine.canTransition(null, null));
    }

    @Test
    public void chiCoHaiTrangThaiCuoi() {
        assertTrue(PaymentStateMachine.isTerminal(PaymentStatus.CANCELLED));
        assertTrue(PaymentStateMachine.isTerminal(PaymentStatus.REFUNDED));

        assertFalse(PaymentStateMachine.isTerminal(PaymentStatus.UNPAID));
        assertFalse(PaymentStateMachine.isTerminal(PaymentStatus.PENDING));
        assertFalse(PaymentStateMachine.isTerminal(PaymentStatus.PAID));
        assertFalse(PaymentStateMachine.isTerminal(PaymentStatus.FAILED));
        assertFalse(PaymentStateMachine.isTerminal(PaymentStatus.REFUND_PENDING));
    }

    /** Mọi trạng thái phải tới được từ UNPAID, nếu không là có nhánh chết. */
    @Test
    public void moiTrangThai_deuToiDuocTuUnpaid() {
        Set<PaymentStatus> reached = new HashSet<>();
        reached.add(PaymentStatus.UNPAID);

        // Lan truyền tới khi không thêm được trạng thái nào nữa
        boolean grown = true;
        while (grown) {
            grown = false;
            for (PaymentStatus from : new HashSet<>(reached)) {
                for (PaymentStatus to : PaymentStateMachine.allowedTargets(from)) {
                    if (reached.add(to)) {
                        grown = true;
                    }
                }
            }
        }

        assertEquals("Co trang thai khong bao gio toi duoc",
                PaymentStatus.values().length, reached.size());
    }

    @Test
    public void allowedTargets_khongSuaDuocTuBenNgoai() {
        try {
            PaymentStateMachine.allowedTargets(PaymentStatus.UNPAID)
                    .add(PaymentStatus.REFUNDED);
            fail("Tap tra ve phai la chi doc");
        } catch (UnsupportedOperationException expected) {
            // Đúng như mong đợi
        }
    }

    // -----------------------------------------------------------------------
    // Cổng gác theo cách thanh toán
    // -----------------------------------------------------------------------

    /**
     * Chỉ COD được đi tắt UNPAID -> PAID.
     *
     * <p>
     * Đây là lỗ hổng nguy hiểm nhất của bảng trình tự trần: cho chuyển khoản đi
     * tắt là đơn tự nhận đã thu tiền mà admin chưa đối chiếu sao kê lần nào.
     * </p>
     */
    @Test
    public void chiCod_duocDiTatSangPaid() {
        assertTrue(PaymentStateMachine.canTransition(
                PaymentMethod.COD, PaymentStatus.UNPAID, PaymentStatus.PAID));

        assertFalse(PaymentStateMachine.canTransition(
                PaymentMethod.BANK_TRANSFER, PaymentStatus.UNPAID, PaymentStatus.PAID));
        assertFalse(PaymentStateMachine.canTransition(
                PaymentMethod.EWALLET, PaymentStatus.UNPAID, PaymentStatus.PAID));
    }

    /** Chuyển khoản và ví vẫn phải đi được đường vòng qua PENDING. */
    @Test
    public void khongPhaiCod_vanDiDuocQuaPending() {
        for (PaymentMethod method : PaymentMethod.values()) {
            assertTrue("Phai cho " + method + " di UNPAID -> PENDING",
                    PaymentStateMachine.canTransition(
                            method, PaymentStatus.UNPAID, PaymentStatus.PENDING));

            assertTrue("Phai cho " + method + " di PENDING -> PAID",
                    PaymentStateMachine.canTransition(
                            method, PaymentStatus.PENDING, PaymentStatus.PAID));
        }
    }

    /** Cổng gác chỉ siết đúng một nhánh, không đụng các nhánh còn lại. */
    @Test
    public void congGac_chiSietNhanhDiTat() {
        for (String[] pair : VALID_PAIRS) {
            PaymentStatus from = PaymentStatus.valueOf(pair[0]);
            PaymentStatus to = PaymentStatus.valueOf(pair[1]);

            boolean isShortcut = from == PaymentStatus.UNPAID && to == PaymentStatus.PAID;

            for (PaymentMethod method : PaymentMethod.values()) {
                boolean expected = !isShortcut || method == PaymentMethod.COD;

                assertEquals(method + " " + pair[0] + " -> " + pair[1],
                        expected,
                        PaymentStateMachine.canTransition(method, from, to));
            }
        }
    }

    /** Cặp đã bị bảng trình tự chặn thì method nào cũng không mở ra được. */
    @Test
    public void congGac_khongNoiLongCapDaBiChan() {
        for (PaymentMethod method : PaymentMethod.values()) {
            assertFalse(PaymentStateMachine.canTransition(
                    method, PaymentStatus.FAILED, PaymentStatus.PAID));
            assertFalse(PaymentStateMachine.canTransition(
                    method, PaymentStatus.CANCELLED, PaymentStatus.PAID));
            assertFalse(PaymentStateMachine.canTransition(
                    method, PaymentStatus.REFUNDED, PaymentStatus.PAID));
        }
    }

    @Test
    public void methodNull_biChan() {
        assertFalse(PaymentStateMachine.canTransition(
                null, PaymentStatus.UNPAID, PaymentStatus.PENDING));
    }

    @Test
    public void requireTransition_coMethod_nemLoiKhiDiTatSai() {
        // COD đi tắt thì qua êm
        PaymentStateMachine.requireTransition(
                PaymentMethod.COD, PaymentStatus.UNPAID, PaymentStatus.PAID);

        try {
            PaymentStateMachine.requireTransition(
                    PaymentMethod.BANK_TRANSFER, PaymentStatus.UNPAID, PaymentStatus.PAID);
            fail("Chuyen khoan khong duoc di tat sang PAID");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("BANK_TRANSFER"));
        }
    }

    @Test
    public void requireTransition_nemLoiKhiSai() {
        // Hợp lệ thì đi qua êm
        PaymentStateMachine.requireTransition(PaymentStatus.UNPAID, PaymentStatus.PENDING);

        try {
            PaymentStateMachine.requireTransition(PaymentStatus.FAILED, PaymentStatus.PAID);
            fail("Phai nem IllegalStateException");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("FAILED"));
        }
    }
}
