package com.example.phoneshopapp.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

/**
 * Kiểm tra bộ dựng chuỗi VietQR.
 *
 * <p>
 * Trọng tâm là CRC. Sai CRC thì chuỗi vẫn dài đúng, vẫn đủ trường, vẫn vẽ ra ảnh
 * QR quét được — chỉ có điều app ngân hàng từ chối. Đây là loại lỗi không nhìn ra
 * bằng mắt nên bắt buộc phải có test.
 * </p>
 */
public class VietQrGeneratorTest {

    // -----------------------------------------------------------------------
    // CRC-16/CCITT-FALSE
    // -----------------------------------------------------------------------

    /**
     * Vector kiểm tra chính thức của CRC-16/CCITT-FALSE.
     *
     * <p>
     * Chuỗi {@code "123456789"} cho ra {@code 0x29B1} — đây là giá trị công bố
     * trong đặc tả của biến thể này, tra cứu độc lập được. Ca này chốt rằng cài
     * đặt đang dùng đúng biến thể, chứ không phải một biến thể CRC-16 khác cũng
     * trả về bốn ký tự hex trông rất hợp lệ.
     * </p>
     */
    @Test
    public void crc16_khopVectorChuan() {
        assertEquals("29B1", VietQrGenerator.crc16("123456789"));
    }

    /** Chuỗi rỗng thì không xử lý byte nào, CRC bằng đúng giá trị khởi tạo. */
    @Test
    public void crc16_chuoiRong_traVeGiaTriKhoiTao() {
        assertEquals("FFFF", VietQrGenerator.crc16(""));
    }

    @Test
    public void crc16_luonBonKyTuHexVietHoa() {
        String[] inputs = {"", "A", "123456789", "00020101021238560010A000000727"};

        for (String input : inputs) {
            String crc = VietQrGenerator.crc16(input);
            assertTrue("CRC phai la 4 ky tu hex viet hoa, nhan duoc: " + crc,
                    crc.matches("[0-9A-F]{4}"));
        }
    }

    // -----------------------------------------------------------------------
    // Chuỗi VietQR hoàn chỉnh
    // -----------------------------------------------------------------------

    /**
     * Hai chuỗi mẫu dựng sẵn, đối chiếu từng ký tự.
     *
     * <p>
     * Giá trị mong đợi lấy từ một cài đặt độc lập viết bằng Python, không phải
     * chép lại kết quả của chính lớp đang kiểm tra. Hai cài đặt khác nhau cho ra
     * cùng một chuỗi thì khả năng cùng sai một kiểu là rất thấp.
     * </p>
     */
    @Test
    public void build_khopChuoiMau1() {
        String expected = "00020101021238560010A0000007270126000697041501121133666688880208QRIBFTTA"
                + "5303704540717900005802VN62230819PHONESHOP ORD00012363043461";

        String actual = VietQrGenerator.build(
                "970415", "113366668888", 1790000L, "PHONESHOP ORD000123");

        assertEquals(expected, actual);
    }

    @Test
    public void build_khopChuoiMau2() {
        String expected = "00020101021238540010A00000072701240006970436011010212345670208QRIBFTTA"
                + "530370454065000005802VN62230819PHONESHOP ORD00099963046F8C";

        String actual = VietQrGenerator.build(
                "970436", "1021234567", 500000L, "PHONESHOP ORD000999");

        assertEquals(expected, actual);
    }

    /** CRC nằm ở bốn ký tự cuối và phải tính trên toàn bộ phần trước, kể cả "6304". */
    @Test
    public void build_crcCuoiChuoi_tinhTrenCaTagVaDoDai() {
        String qr = VietQrGenerator.build("970415", "113366668888", 1790000L, "PHONESHOP ORD000123");

        int crcStart = qr.length() - 4;
        String body = qr.substring(0, crcStart);
        String crc = qr.substring(crcStart);

        assertTrue("Phai co tag 6304 ngay truoc CRC", body.endsWith("6304"));
        assertEquals(VietQrGenerator.crc16(body), crc);
    }

    @Test
    public void build_chuaDuCacTruongBatBuoc() {
        String qr = VietQrGenerator.build("970415", "113366668888", 50000L, "PHONESHOP ORD1");

        assertTrue("Payload format indicator", qr.startsWith("000201"));
        assertTrue("Ma mot lan (12) vi co kem so tien", qr.contains("010212"));
        assertTrue("GUID cua NAPAS", qr.contains("A000000727"));
        assertTrue("Chuyen khoan toi so tai khoan", qr.contains("QRIBFTTA"));
        assertTrue("Tien te VND", qr.contains("5303704"));
        assertTrue("Quoc gia", qr.contains("5802VN"));
    }

    /** Số tiền dài ngắn khác nhau thì phần độ dài của trường 54 phải đổi theo. */
    @Test
    public void build_doDaiTruongSoTien_khopSoChuSo() {
        assertTrue(VietQrGenerator.build("970415", "1133", 5000L, null).contains("54045000"));
        assertTrue(VietQrGenerator.build("970415", "1133", 1790000L, null).contains("54071790000"));
    }

    /** Không có nội dung chuyển khoản thì bỏ hẳn nhóm 62, không để nhóm rỗng. */
    @Test
    public void build_khongCoNoiDung_boHanNhom62() {
        String qr = VietQrGenerator.build("970415", "113366668888", 50000L, null);
        assertFalse(qr.contains("6200"));
    }

    // -----------------------------------------------------------------------
    // Kiểm tra tham số
    // -----------------------------------------------------------------------

    @Test
    public void build_soTienKhongDuong_nemLoi() {
        long[] badAmounts = {0L, -1L, -50000L};

        for (long amount : badAmounts) {
            try {
                VietQrGenerator.build("970415", "113366668888", amount, null);
                fail("Phai nem loi voi so tien " + amount);
            } catch (IllegalArgumentException expected) {
                // Đúng như mong đợi
            }
        }
    }

    @Test
    public void build_bankBinKhongPhaiSo_nemLoi() {
        try {
            VietQrGenerator.build("97O415", "113366668888", 50000L, null);
            fail("Phai nem loi khi bankBin co chu cai");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("bankBin"));
        }
    }

    @Test
    public void build_soTaiKhoanRong_nemLoi() {
        try {
            VietQrGenerator.build("970415", "  ", 50000L, null);
            fail("Phai nem loi khi so tai khoan rong");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("accountNumber"));
        }
    }

    // -----------------------------------------------------------------------
    // TLV và chuẩn hoá nội dung
    // -----------------------------------------------------------------------

    @Test
    public void tlv_doDaiLuonHaiChuSo() {
        assertEquals("0002VN", VietQrGenerator.tlv("00", "VN"));
        assertEquals("5300", VietQrGenerator.tlv("53", ""));
        assertEquals("0110ABCDEFGHIJ", VietQrGenerator.tlv("01", "ABCDEFGHIJ"));
    }

    @Test
    public void tlv_giaTriQua99KyTu_nemLoi() {
        StringBuilder tooLong = new StringBuilder();
        for (int i = 0; i < 100; i++) {
            tooLong.append('X');
        }

        try {
            VietQrGenerator.tlv("62", tooLong.toString());
            fail("Phai nem loi khi gia tri dai hon 99 ky tu");
        } catch (IllegalArgumentException expected) {
            // Đúng như mong đợi
        }
    }

    @Test
    public void sanitize_boDauTiengViet() {
        assertEquals("Thanh toan don hang",
                VietQrGenerator.sanitizeDescription("Thanh toán đơn hàng"));
        assertEquals("DDong Da",
                VietQrGenerator.sanitizeDescription("ĐĐống Đa"));
    }

    /**
     * Ký tự lạ được thay bằng khoảng trắng chứ không bị xoá trắng.
     *
     * <p>
     * Xoá trắng sẽ dính hai từ vào nhau ({@code "ORD-123 ABC"} thành
     * {@code "ORD123ABC"}), làm hỏng chuỗi đối soát nhiều hơn là giữ khoảng trắng.
     * Mã đơn thật không có dấu gạch nên trường hợp này không xảy ra trong luồng
     * bình thường.
     * </p>
     */
    @Test
    public void sanitize_boKyTuLaVaGopKhoangTrang() {
        assertEquals("PHONESHOP ORD 000123",
                VietQrGenerator.sanitizeDescription("PHONESHOP  ORD-000123!!"));
        // Dấu chấm ngăn cách hàng nghìn cũng thành khoảng trắng: "50.000" -> "50 000"
        assertEquals("Thanh toan 50 000 VND",
                VietQrGenerator.sanitizeDescription("  Thanh toán 50.000 VNĐ  "));
    }

    @Test
    public void sanitize_catBotKhiQuaDai() {
        StringBuilder raw = new StringBuilder();
        for (int i = 0; i < 60; i++) {
            raw.append("ab ");
        }

        String cleaned = VietQrGenerator.sanitizeDescription(raw.toString());
        assertTrue("Phai cat con toi da 99 ky tu, dang la " + cleaned.length(),
                cleaned.length() <= 99);
    }

    @Test
    public void sanitize_null_traVeChuoiRong() {
        assertEquals("", VietQrGenerator.sanitizeDescription(null));
    }

    // -----------------------------------------------------------------------
    // Nội dung chuyển khoản — khoá đối soát của phase 5.4
    // -----------------------------------------------------------------------

    @Test
    public void buildDescription_dungMauDoiSoat() {
        assertEquals("PHONESHOP ORD000123", VietQrGenerator.buildDescription("ORD000123"));
    }

    /** Mẫu nội dung phải sống sót qua bước chuẩn hoá, nếu không là đối soát hỏng. */
    @Test
    public void buildDescription_khongBiChuanHoaLamHong() {
        String description = VietQrGenerator.buildDescription("ORD000123");
        assertEquals(description, VietQrGenerator.sanitizeDescription(description));
    }
}
