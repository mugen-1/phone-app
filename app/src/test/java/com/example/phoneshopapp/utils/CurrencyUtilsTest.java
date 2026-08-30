package com.example.phoneshopapp.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

/**
 * Kiểm tra {@link CurrencyUtils}.
 *
 * <p>
 * Tiền là chỗ sai một chữ số là sai cả đơn hàng, mà dữ liệu giá trong Firestore
 * lại tồn tại nhiều định dạng khác nhau do tích tụ qua các phase: có document
 * ghi {@code "31.990.000₫"}, có document ghi {@code "25990000"}, có document
 * còn sót {@code "$999"} từ dữ liệu mẫu ban đầu.
 * </p>
 */
public class CurrencyUtilsTest {

    // -------------------------------------------------------------------------
    // parseVnd — các định dạng có thật trong dữ liệu
    // -------------------------------------------------------------------------

    @Test
    public void parseVnd_dinhDangVietNam_boDauChamPhanCachHangNghin() {
        assertEquals(31990000L, CurrencyUtils.parseVnd("31.990.000₫"));
        assertEquals(25990000L, CurrencyUtils.parseVnd("25.990.000 đ"));
        assertEquals(1290000L, CurrencyUtils.parseVnd("1.290.000 ₫"));
    }

    @Test
    public void parseVnd_dauPhayCungLaPhanCachHangNghin_khongPhaiThapPhan() {
        // Quy ước Việt Nam: "1,290,000" là một triệu hai chín, không phải 1.29
        assertEquals(1290000L, CurrencyUtils.parseVnd("1,290,000"));
    }

    @Test
    public void parseVnd_soTran_giuNguyen() {
        assertEquals(1290000L, CurrencyUtils.parseVnd("1290000"));
        assertEquals(0L, CurrencyUtils.parseVnd("0"));
    }

    @Test
    public void parseVnd_kyHieuTienTeKhac_vanDocDuocPhanSo() {
        assertEquals(999L, CurrencyUtils.parseVnd("$999"));
    }

    @Test
    public void parseVnd_khoangTrangThua_khongAnhHuong() {
        assertEquals(500000L, CurrencyUtils.parseVnd("  500.000 ₫  "));
    }

    // -------------------------------------------------------------------------
    // parseVnd — ca lỗi
    // -------------------------------------------------------------------------

    @Test
    public void parseVnd_chuoiNull_nemNgoaiLe() {
        assertThrows(IllegalArgumentException.class, () -> CurrencyUtils.parseVnd(null));
    }

    @Test
    public void parseVnd_chuoiRong_nemNgoaiLe() {
        assertThrows(IllegalArgumentException.class, () -> CurrencyUtils.parseVnd(""));
        assertThrows(IllegalArgumentException.class, () -> CurrencyUtils.parseVnd("   "));
    }

    @Test
    public void parseVnd_khongCoChuSoNao_nemNgoaiLe() {
        // Cố ý KHÔNG trả về 0: trả 0 thì một sản phẩm hỏng dữ liệu sẽ âm thầm
        // được bán với giá 0 đồng
        assertThrows(IllegalArgumentException.class, () -> CurrencyUtils.parseVnd("Liên hệ"));
        assertThrows(IllegalArgumentException.class, () -> CurrencyUtils.parseVnd("₫"));
    }

    @Test
    public void parseVnd_soVuotQuaSucChuaCuaLong_nemNgoaiLe() {
        assertThrows(IllegalArgumentException.class,
                () -> CurrencyUtils.parseVnd("99999999999999999999999"));
    }

    // -------------------------------------------------------------------------
    // parseVndOrDefault
    // -------------------------------------------------------------------------

    @Test
    public void parseVndOrDefault_chuoiHong_traVeGiaTriMacDinh() {
        assertEquals(-1L, CurrencyUtils.parseVndOrDefault("Liên hệ", -1L));
        assertEquals(0L, CurrencyUtils.parseVndOrDefault(null, 0L));
    }

    @Test
    public void parseVndOrDefault_chuoiTot_khongDungGiaTriMacDinh() {
        assertEquals(31990000L, CurrencyUtils.parseVndOrDefault("31.990.000₫", -1L));
    }

    // -------------------------------------------------------------------------
    // formatVnd
    // -------------------------------------------------------------------------

    @Test
    public void formatVnd_dungDauChamPhanCachVaKyHieuDungSau() {
        assertEquals("1.290.000 ₫", CurrencyUtils.formatVnd(1290000L));
        assertEquals("0 ₫", CurrencyUtils.formatVnd(0L));
        assertEquals("999 ₫", CurrencyUtils.formatVnd(999L));
    }

    @Test
    public void formatVndNegative_themDauTruODau() {
        assertEquals("-50.000 ₫", CurrencyUtils.formatVndNegative(50000L));
    }

    // -------------------------------------------------------------------------
    // Vòng tròn parse -> format -> parse
    // -------------------------------------------------------------------------

    @Test
    public void formatRoiParseLai_raDungSoBanDau() {
        // Giá hiển thị trên màn hình phải quay ngược về đúng con số đã tính, nếu
        // không thì mỗi lần dữ liệu đi qua một màn là tiền lại lệch một ít
        long[] cases = {0L, 1L, 999L, 30000L, 500000L, 31990000L, 999999999L};
        for (long value : cases) {
            assertEquals(value, CurrencyUtils.parseVnd(CurrencyUtils.formatVnd(value)));
        }
    }
}
