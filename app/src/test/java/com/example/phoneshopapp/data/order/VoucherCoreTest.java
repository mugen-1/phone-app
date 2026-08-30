package com.example.phoneshopapp.data.order;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Kiểm tra {@link VoucherCore}.
 *
 * <p>
 * Mã giảm giá là chỗ người dùng chủ động dò tìm sơ hở: dùng lại mã đã hết lượt,
 * áp mã của đơn đầu tiên cho đơn thứ mười, hoặc ghép mã vào giỏ toàn hàng không
 * thuộc ngành hàng được khuyến mãi. Mỗi ca ở đây là một cách shop mất tiền.
 * </p>
 *
 * <p>
 * Mốc thời gian truyền vào bằng tham số {@code nowMs} chứ không đọc đồng hồ hệ
 * thống, nên test hạn dùng chạy được mà không phải chờ tới ngày mai.
 * </p>
 */
public class VoucherCoreTest {

    private static final long NOW = 1_700_000_000_000L;
    private static final long MOT_NGAY = 24L * 60L * 60L * 1000L;

    private static final List<VoucherCore.Line> GIO_HANG_1_TRIEU =
            Collections.singletonList(new VoucherCore.Line("Flagship", 1_000_000L));

    /** Voucher giảm 10% không kèm điều kiện gì. */
    private static Map<String, Object> voucher10PhanTram() {
        Map<String, Object> voucher = new HashMap<>();
        voucher.put("type", "PERCENT");
        voucher.put("value", 10);
        voucher.put("isActive", true);
        return voucher;
    }

    private static VoucherResult danhGia(Map<String, Object> voucher) {
        return VoucherCore.evaluateVoucher(voucher, GIO_HANG_1_TRIEU, 1_000_000L, 0L, 0L, NOW);
    }

    // -------------------------------------------------------------------------
    // normalizeCode
    // -------------------------------------------------------------------------

    @Test
    public void normalizeCode_boKhoangTrangVaVietHoa() {
        assertEquals("SALE10", VoucherCore.normalizeCode("  sale10 "));
        assertEquals("SALE10", VoucherCore.normalizeCode("SaLe10"));
    }

    @Test
    public void normalizeCode_chuoiRong_traVeNull() {
        assertNull(VoucherCore.normalizeCode(null));
        assertNull(VoucherCore.normalizeCode("   "));
    }

    // -------------------------------------------------------------------------
    // toMillis
    // -------------------------------------------------------------------------

    @Test
    public void toMillis_docDuocDateVaSo() {
        assertEquals(Long.valueOf(NOW), VoucherCore.toMillis(new Date(NOW)));
        assertEquals(Long.valueOf(NOW), VoucherCore.toMillis(NOW));
    }

    @Test
    public void toMillis_kieuLa_traVeNull() {
        assertNull(VoucherCore.toMillis(null));
        assertNull(VoucherCore.toMillis("hôm qua"));
    }

    // -------------------------------------------------------------------------
    // evaluateVoucher — ca hợp lệ
    // -------------------------------------------------------------------------

    @Test
    public void danhGia_maHopLe_apDungDuoc() {
        VoucherResult result = danhGia(voucher10PhanTram());

        assertTrue(result.isValid());
        assertNull(result.getReason());
        assertEquals(100_000L, result.getDiscountVnd());
    }

    // -------------------------------------------------------------------------
    // evaluateVoucher — từng lý do từ chối
    // -------------------------------------------------------------------------

    @Test
    public void danhGia_maKhongTonTai_tuChoi() {
        VoucherResult result = danhGia(null);
        assertFalse(result.isValid());
        assertEquals(VoucherCore.REASON_NOT_FOUND, result.getReason());
        assertEquals(0L, result.getDiscountVnd());
    }

    @Test
    public void danhGia_maBiTat_tuChoi() {
        Map<String, Object> voucher = voucher10PhanTram();
        voucher.put("isActive", false);

        assertEquals(VoucherCore.REASON_INACTIVE, danhGia(voucher).getReason());
    }

    @Test
    public void danhGia_chuaToiNgayBatDau_tuChoi() {
        Map<String, Object> voucher = voucher10PhanTram();
        voucher.put("startAt", new Date(NOW + MOT_NGAY));

        assertEquals(VoucherCore.REASON_NOT_STARTED, danhGia(voucher).getReason());
    }

    @Test
    public void danhGia_maHetHan_tuChoi() {
        Map<String, Object> voucher = voucher10PhanTram();
        voucher.put("endAt", new Date(NOW - 1L));

        assertEquals(VoucherCore.REASON_EXPIRED, danhGia(voucher).getReason());
    }

    @Test
    public void danhGia_dungNgayCuoiCung_vanApDuocs() {
        // Ranh giới: hết hạn là "now > endAt", đúng thời khắc endAt vẫn còn dùng được
        Map<String, Object> voucher = voucher10PhanTram();
        voucher.put("endAt", new Date(NOW));

        assertTrue(danhGia(voucher).isValid());
    }

    @Test
    public void danhGia_hetLuotTong_tuChoi() {
        Map<String, Object> voucher = voucher10PhanTram();
        voucher.put("usageLimit", 100);
        voucher.put("usedCount", 100);

        assertEquals(VoucherCore.REASON_USAGE_LIMIT_REACHED, danhGia(voucher).getReason());
    }

    @Test
    public void danhGia_conMotLuotCuoi_vanApDuoc() {
        Map<String, Object> voucher = voucher10PhanTram();
        voucher.put("usageLimit", 100);
        voucher.put("usedCount", 99);

        assertTrue(danhGia(voucher).isValid());
    }

    @Test
    public void danhGia_userDaDungHetLuotCuaMinh_tuChoi() {
        Map<String, Object> voucher = voucher10PhanTram();
        voucher.put("perUserLimit", 1);

        VoucherResult result = VoucherCore.evaluateVoucher(
                voucher, GIO_HANG_1_TRIEU, 1_000_000L, 1L, 5L, NOW);

        assertEquals(VoucherCore.REASON_USER_LIMIT_REACHED, result.getReason());
    }

    @Test
    public void danhGia_maChoDonDauTien_nguoiDaMuaRoiThiTuChoi() {
        Map<String, Object> voucher = voucher10PhanTram();
        voucher.put("firstOrderOnly", true);

        VoucherResult daMua = VoucherCore.evaluateVoucher(
                voucher, GIO_HANG_1_TRIEU, 1_000_000L, 0L, 3L, NOW);
        assertEquals(VoucherCore.REASON_NOT_FIRST_ORDER, daMua.getReason());

        VoucherResult chuaMua = VoucherCore.evaluateVoucher(
                voucher, GIO_HANG_1_TRIEU, 1_000_000L, 0L, 0L, NOW);
        assertTrue(chuaMua.isValid());
    }

    @Test
    public void danhGia_gioHangKhongCoNganhHangDuocKhuyenMai_tuChoi() {
        Map<String, Object> voucher = voucher10PhanTram();
        voucher.put("applicableCategories", Collections.singletonList("Tablet"));

        assertEquals(VoucherCore.REASON_CATEGORY_MISMATCH, danhGia(voucher).getReason());
    }

    @Test
    public void danhGia_chuaDatGiaTriDonToiThieu_tuChoi() {
        Map<String, Object> voucher = voucher10PhanTram();
        voucher.put("minOrderVnd", 2_000_000L);

        assertEquals(VoucherCore.REASON_MIN_ORDER_NOT_MET, danhGia(voucher).getReason());
    }

    @Test
    public void danhGia_dungBangGiaTriDonToiThieu_apDuoc() {
        Map<String, Object> voucher = voucher10PhanTram();
        voucher.put("minOrderVnd", 1_000_000L);

        assertTrue(danhGia(voucher).isValid());
    }

    @Test
    public void danhGia_moiLyDoTuChoiDeuCoCauGiaiThichChoNguoiDung() {
        // Từ chối mà không nói vì sao thì người dùng bấm lại đúng mã đó mãi
        Map<String, Object> voucher = voucher10PhanTram();
        voucher.put("isActive", false);

        VoucherResult result = danhGia(voucher);
        assertFalse(result.getMessage().isEmpty());
    }

    // -------------------------------------------------------------------------
    // calcDiscountVnd
    // -------------------------------------------------------------------------

    @Test
    public void tinhGiam_theoPhanTram() {
        assertEquals(100_000L, VoucherCore.calcDiscountVnd(voucher10PhanTram(), 1_000_000L));
    }

    @Test
    public void tinhGiam_phanTram_chanTranBoiMaxDiscount() {
        Map<String, Object> voucher = voucher10PhanTram();
        voucher.put("maxDiscountVnd", 50_000L);

        // 10% của 3 triệu là 300k, nhưng trần là 50k
        assertEquals(50_000L, VoucherCore.calcDiscountVnd(voucher, 3_000_000L));
    }

    @Test
    public void tinhGiam_phanTramLe_lamTronVeSoNguyenGanNhat() {
        Map<String, Object> voucher = new HashMap<>();
        voucher.put("type", "PERCENT");
        voucher.put("value", 7.5);

        // 7,5% của 1.999.999 = 149.999,925 -> làm tròn 150.000, không để lẻ xu
        assertEquals(150_000L, VoucherCore.calcDiscountVnd(voucher, 1_999_999L));
    }

    @Test
    public void tinhGiam_soTienCoDinh() {
        Map<String, Object> voucher = new HashMap<>();
        voucher.put("type", "FIXED");
        voucher.put("value", 200_000L);

        assertEquals(200_000L, VoucherCore.calcDiscountVnd(voucher, 1_000_000L));
    }

    @Test
    public void tinhGiam_soTienCoDinhLonHonTienHang_chiGiamToiDaBangTienHang() {
        Map<String, Object> voucher = new HashMap<>();
        voucher.put("type", "FIXED");
        voucher.put("value", 5_000_000L);

        assertEquals(1_000_000L, VoucherCore.calcDiscountVnd(voucher, 1_000_000L));
    }

    @Test
    public void tinhGiam_thieuField_khongGiamGiDuocXemNhuKhongGiam() {
        Map<String, Object> voucher = new HashMap<>();
        voucher.put("type", "FIXED");

        assertEquals(0L, VoucherCore.calcDiscountVnd(voucher, 1_000_000L));
    }

    // -------------------------------------------------------------------------
    // calcEligibleSubtotalVnd
    // -------------------------------------------------------------------------

    @Test
    public void tienDuocApMa_khongKhaiNganhHang_apChoTatCa() {
        List<VoucherCore.Line> lines = Arrays.asList(
                new VoucherCore.Line("Flagship", 1_000_000L),
                new VoucherCore.Line("Tablet", 500_000L));

        assertEquals(1_500_000L,
                VoucherCore.calcEligibleSubtotalVnd(voucher10PhanTram(), lines));
    }

    @Test
    public void tienDuocApMa_chiCongDongHangDungNganh() {
        Map<String, Object> voucher = voucher10PhanTram();
        voucher.put("applicableCategories", Collections.singletonList("Flagship"));

        List<VoucherCore.Line> lines = Arrays.asList(
                new VoucherCore.Line("Flagship", 1_000_000L),
                new VoucherCore.Line("Tablet", 500_000L));

        assertEquals(1_000_000L, VoucherCore.calcEligibleSubtotalVnd(voucher, lines));
    }

    @Test
    public void tienDuocApMa_soSanhNganhHangKhongPhanBietHoaThuong() {
        Map<String, Object> voucher = voucher10PhanTram();
        voucher.put("applicableCategories", Collections.singletonList("  FLAGSHIP "));

        assertEquals(1_000_000L,
                VoucherCore.calcEligibleSubtotalVnd(voucher, GIO_HANG_1_TRIEU));
    }

    @Test
    public void danhGia_maTheoNganhHang_chiGiamTrenPhanHangDungNganh() {
        Map<String, Object> voucher = voucher10PhanTram();
        voucher.put("applicableCategories", Collections.singletonList("Flagship"));

        List<VoucherCore.Line> lines = Arrays.asList(
                new VoucherCore.Line("Flagship", 1_000_000L),
                new VoucherCore.Line("Tablet", 1_000_000L));

        // Giảm 10% của 1 triệu hàng Flagship, không phải 10% của cả 2 triệu
        VoucherResult result =
                VoucherCore.evaluateVoucher(voucher, lines, 2_000_000L, 0L, 0L, NOW);

        assertTrue(result.isValid());
        assertEquals(100_000L, result.getDiscountVnd());
    }

    // -------------------------------------------------------------------------
    // Chống dò mã
    // -------------------------------------------------------------------------

    @Test
    public void chongDoMa_duoiNguong_conDuocThu() {
        assertTrue(VoucherCore.isWithinRateLimit(
                VoucherCore.RATE_LIMIT_MAX_ATTEMPTS - 1, NOW, NOW + 1000L));
    }

    @Test
    public void chongDoMa_chamNguongTrongCuaSo_chan() {
        assertFalse(VoucherCore.isWithinRateLimit(
                VoucherCore.RATE_LIMIT_MAX_ATTEMPTS, NOW, NOW + 1000L));
    }

    @Test
    public void chongDoMa_hetCuaSoThiDemLaiTuDau() {
        assertTrue(VoucherCore.isWithinRateLimit(
                VoucherCore.RATE_LIMIT_MAX_ATTEMPTS + 5,
                NOW, NOW + VoucherCore.RATE_LIMIT_WINDOW_MS));
    }
}
