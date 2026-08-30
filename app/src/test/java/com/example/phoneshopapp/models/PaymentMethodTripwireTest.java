package com.example.phoneshopapp.models;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.example.phoneshopapp.utils.PaymentStateMachine;

import org.junit.Test;

import java.util.EnumSet;
import java.util.Set;

/**
 * Chốt báo động cho lỗ hổng có chủ ý ở {@code firestore.rules}.
 *
 * <p>
 * Rules cho người mua <b>tự đánh dấu đơn của mình là ĐÃ THANH TOÁN</b>, nhưng chỉ
 * với {@link PaymentMethod#EWALLET} (xem {@code isSimulatedGatewayPaying()}).
 * Hiện tại vô hại vì cổng ví là giả — {@code SimulatedGatewayActivity} dùng số
 * thẻ Luhn giả, OTP nhận bất kỳ, kèm công tắc chọn trước kết quả. Rule không cấp
 * thêm quyền gì mà giao diện chưa cho sẵn.
 * </p>
 *
 * <p>
 * Rủi ro nằm ở tương lai: ngày nào EWALLET nối vào cổng thanh toán thật mà rule
 * còn nguyên, đó là lỗ hổng mất tiền thật và sẽ không ai nhớ để gỡ. Những test
 * dưới đây tồn tại để lúc đó có người bị chặn lại và đọc được lời nhắn.
 * </p>
 *
 * <p>
 * Đây là chốt báo động, KHÔNG phải hàng rào. Nó không đóng được lỗ hổng — chỉ bảo
 * đảm việc gỡ bỏ ranh giới mô phỏng không đi qua im lặng.
 * </p>
 */
public class PaymentMethodTripwireTest {

    private static final String CANH_BAO =
            "\n"
            + "==================== CHOT BAO DONG ====================\n"
            + "Neu EWALLET da noi cong that, PHAI go rule cho tu danh dau PAID trong\n"
            + "firestore.rules truoc khi sua test nay.\n"
            + "\n"
            + "Cu the: xoa nhanh isSimulatedGatewayPaying() o rule cua orders, va xoa\n"
            + "ngoai le status == 'PAID' && method == 'EWALLET' o rule create cua\n"
            + "payment_transactions. Khong go thi khach bam mot nut la don tu ghi da\n"
            + "tra tien, khong ai doi soat.\n"
            + "=======================================================";

    // -------------------------------------------------------------------------
    // Chốt chính
    // -------------------------------------------------------------------------

    @Test
    public void ewalletVanPhaiLaCongMoPhong() {
        assertTrue(CANH_BAO, PaymentMethod.EWALLET.isSimulated());
    }

    @Test
    public void chiDuyNhatEwalletLaCongMoPhong() {
        // Thêm một cách trả tiền mô phỏng thứ hai cũng phải xem lại rules: phạm vi
        // của lỗ hổng được khoá theo TÊN phương thức, không theo cờ isSimulated()
        Set<PaymentMethod> moPhong = EnumSet.noneOf(PaymentMethod.class);
        for (PaymentMethod method : PaymentMethod.values()) {
            if (method.isSimulated()) {
                moPhong.add(method);
            }
        }

        assertEquals(CANH_BAO, EnumSet.of(PaymentMethod.EWALLET), moPhong);
    }

    @Test
    public void tienThatKhongDuocCoiLaMoPhong() {
        assertFalse(CANH_BAO, PaymentMethod.COD.isSimulated());
        assertFalse(CANH_BAO, PaymentMethod.BANK_TRANSFER.isSimulated());
    }

    // -------------------------------------------------------------------------
    // Đường đi tắt UNPAID -> PAID, khoá cứng hành vi hiện tại
    // -------------------------------------------------------------------------

    /**
     * Chuyển khoản là đường tiền thật duy nhất đi qua app, và nó bắt buộc phải
     * dừng ở {@code PENDING} để admin đối soát sao kê.
     */
    @Test
    public void chuyenKhoanKhongDuocDiTatSangDaThanhToan() {
        assertFalse(CANH_BAO, PaymentStateMachine.canTransition(
                PaymentMethod.BANK_TRANSFER, PaymentStatus.UNPAID, PaymentStatus.PAID));
    }

    /**
     * COD được đi tắt, và đó KHÔNG phải lỗ hổng: shipper thu tiền mặt tận tay,
     * không có cổng nào ở giữa để đối soát. Quan trọng hơn, rules không bao giờ
     * cho một đơn COD tự đánh dấu đã trả — {@code isSimulatedGatewayPaying()} đòi
     * đúng {@code method == 'EWALLET'}. Ghi lại ở đây để người đọc test không
     * tưởng COD là chỗ hở.
     */
    @Test
    public void codDuocDiTatVaDoLaCoChuDich() {
        assertTrue(PaymentStateMachine.canTransition(
                PaymentMethod.COD, PaymentStatus.UNPAID, PaymentStatus.PAID));
    }

    /**
     * Máy trạng thái phía app hiện CHẶT HƠN rules: nó không cho cả EWALLET đi tắt
     * {@code UNPAID → PAID}, trong khi rules lại chỉ mở đúng đường đó.
     *
     * <p>
     * Test này khoá lại sự thật đang có chứ không phải mong muốn. Ai sửa máy
     * trạng thái để mở đường cho EWALLET thì phải đọc lại rules cùng lúc — hai
     * bên đang mâu thuẫn nhau và cần được xử lý như một việc.
     * </p>
     */
    @Test
    public void mayTrangThaiDangChatHonRules_ewalletCungKhongDuocDiTat() {
        assertFalse(CANH_BAO, PaymentStateMachine.canTransition(
                PaymentMethod.EWALLET, PaymentStatus.UNPAID, PaymentStatus.PAID));
    }
}
