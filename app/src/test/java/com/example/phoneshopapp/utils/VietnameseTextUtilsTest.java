package com.example.phoneshopapp.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

/**
 * Kiểm tra {@link VietnameseTextUtils}.
 *
 * <p>
 * Hai thứ phải đúng: bỏ dấu ra đúng chữ, và <b>độ dài chuỗi không đổi</b>. Cái
 * thứ hai nghe như chi tiết vặt nhưng chính nó cho phép màn tìm kiếm tô sáng
 * phần khớp: vị trí tìm được trên chuỗi đã bỏ dấu được dùng thẳng làm vị trí
 * trên chuỗi gốc còn nguyên dấu.
 * </p>
 */
public class VietnameseTextUtilsTest {

    // -------------------------------------------------------------------------
    // fold
    // -------------------------------------------------------------------------

    @Test
    public void fold_boDauVaChuyenVeChuThuong() {
        assertEquals("dien thoai", VietnameseTextUtils.fold("Điện thoại"));
        assertEquals("samsung galaxy s24 ultra",
                VietnameseTextUtils.fold("Samsung Galaxy S24 Ultra"));
    }

    @Test
    public void fold_chuDLaChuCaiRieng_khongPhaiDCoDau() {
        // NFD không tách được đ vì nó không phải chữ d cộng thêm dấu, phải xử lý riêng
        assertEquals("dong", VietnameseTextUtils.fold("Đồng"));
        assertEquals("do", VietnameseTextUtils.fold("đỏ"));
        assertEquals("dd", VietnameseTextUtils.fold("Đđ"));
    }

    @Test
    public void fold_moiThanhDieuTiengViet() {
        assertEquals("a a a a a a", VietnameseTextUtils.fold("à á ả ã ạ a"));
        assertEquals("e e e e e", VietnameseTextUtils.fold("ê ế ệ ề ể"));
        assertEquals("o o o o u u", VietnameseTextUtils.fold("ô ơ ố ộ ư ứ"));
    }

    @Test
    public void fold_giuNguyenDoDaiChuoi() {
        // Điều kiện sống còn của việc tô sáng kết quả tìm kiếm
        String[] cases = {
                "Điện thoại", "Samsung Galaxy S24 Ultra", "Đồng hồ thông minh",
                "iPhone 15 Pro Max 256GB", "ượt ạch"
        };
        for (String original : cases) {
            assertEquals("Lệch độ dài ở: " + original,
                    original.length(), VietnameseTextUtils.fold(original).length());
        }
    }

    @Test
    public void fold_chuoiNullHoacRong_traVeChuoiRong() {
        assertEquals("", VietnameseTextUtils.fold(null));
        assertEquals("", VietnameseTextUtils.fold(""));
    }

    @Test
    public void fold_kySoVaKyTuAscii_giuNguyen() {
        assertEquals("iphone 15 pro max 256gb",
                VietnameseTextUtils.fold("iPhone 15 Pro Max 256GB"));
    }

    // -------------------------------------------------------------------------
    // tokenize
    // -------------------------------------------------------------------------

    @Test
    public void tokenize_tachTheoKhoangTrangVaBoDau() {
        List<String> tokens = VietnameseTextUtils.tokenize("Điện Thoại Samsung");
        assertEquals(3, tokens.size());
        assertEquals("dien", tokens.get(0));
        assertEquals("thoai", tokens.get(1));
        assertEquals("samsung", tokens.get(2));
    }

    @Test
    public void tokenize_nhieuKhoangTrangLienTiep_khongSinhTiengRong() {
        List<String> tokens = VietnameseTextUtils.tokenize("  galaxy    s24  ");
        assertEquals(2, tokens.size());
        assertEquals("galaxy", tokens.get(0));
        assertEquals("s24", tokens.get(1));
    }

    @Test
    public void tokenize_chuoiRongHoacToanKhoangTrang_traVeDanhSachRong() {
        assertTrue(VietnameseTextUtils.tokenize(null).isEmpty());
        assertTrue(VietnameseTextUtils.tokenize("").isEmpty());
        assertTrue(VietnameseTextUtils.tokenize("     ").isEmpty());
    }

    // -------------------------------------------------------------------------
    // equalsFolded
    // -------------------------------------------------------------------------

    @Test
    public void equalsFolded_coDauVaKhongDauLaMot() {
        // Dùng để lịch sử tìm kiếm không giữ hai ô cho cùng một từ khoá
        assertTrue(VietnameseTextUtils.equalsFolded("Điện thoại", "dien thoai"));
        assertTrue(VietnameseTextUtils.equalsFolded("SAMSUNG", "samsung"));
    }

    @Test
    public void equalsFolded_chuKhacNhau_van() {
        assertFalse(VietnameseTextUtils.equalsFolded("điện thoại", "dien thoai xin"));
        assertFalse(VietnameseTextUtils.equalsFolded("samsung", "apple"));
    }

    // -------------------------------------------------------------------------
    // Tình huống thật của màn tìm kiếm
    // -------------------------------------------------------------------------

    @Test
    public void goKhongDau_vanKhopTenSanPhamCoDau() {
        String productName = "Điện thoại Samsung Galaxy S24 Ultra";
        String folded = VietnameseTextUtils.fold(productName);

        for (String token : VietnameseTextUtils.tokenize("dien thoai")) {
            assertTrue("Không khớp tiếng: " + token, folded.contains(token));
        }
    }

    @Test
    public void viTriKhopTrenBanBoDau_dungLuonTrenChuoiGoc() {
        String productName = "Điện thoại Samsung";
        int index = VietnameseTextUtils.fold(productName).indexOf("samsung");

        // Chính là điều làm cho SpannableString tô đúng chỗ
        assertEquals("Samsung", productName.substring(index, index + "samsung".length()));
    }
}
