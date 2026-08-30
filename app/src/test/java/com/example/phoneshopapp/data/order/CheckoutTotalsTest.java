package com.example.phoneshopapp.data.order;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Chặn tái phát lỗi lệch tiền giữa màn Thanh toán và đơn hàng thật.
 *
 * <p>
 * <b>Lỗi gốc:</b> {@code CheckoutActivity} đặt cứng phí ship 30.000đ và tự cộng
 * tổng bằng công thức riêng, trong khi {@code LocalOrderService} đọc
 * {@code config/shipping} và miễn phí ship cho đơn đạt ngưỡng. Mua một chiếc
 * điện thoại 31.990.000đ thì màn Thanh toán hiện tổng 32.020.000đ còn Firestore
 * ghi 31.990.000đ. Lệch trên gần như mọi đơn, vì gần như mọi đơn đều vượt ngưỡng.
 * </p>
 *
 * <p>
 * <b>Cách chặn:</b> cả hai bên giờ gọi chung {@link OrderCore#calcTotals}. Test ở
 * đây dựng lại đúng đường đi của từng bên — màn Thanh toán cộng tiền từ giỏ hàng,
 * tầng đặt hàng cộng tiền từ giá tra lại trên Firestore — rồi đòi hai bên ra
 * <b>cùng một bộ số</b>. Ai sau này tách phép tính ra làm riêng một chỗ nữa thì
 * những ca dưới đây đỏ ngay.
 * </p>
 */
public class CheckoutTotalsTest {

    /** Giá một chiếc Galaxy S24 Ultra trong dữ liệu mẫu. */
    private static final long GIA_MAY = 31_990_000L;

    /** Một món phụ kiện rẻ, dùng cho ca đơn dưới ngưỡng miễn ship. */
    private static final long GIA_PHU_KIEN = 150_000L;

    // -------------------------------------------------------------------------
    // Dựng lại hai đường tính
    // -------------------------------------------------------------------------

    /**
     * Đường của màn Thanh toán: cộng {@code productPriceVnd * quantity} của từng
     * dòng trong giỏ, rồi gọi hàm chung.
     */
    private static OrderCore.Totals duongManThanhToan(Map<Long, Integer> gioHang,
                                                      Map<String, Object> config,
                                                      long discountVnd) {
        long subtotal = 0L;
        for (Map.Entry<Long, Integer> dong : gioHang.entrySet()) {
            subtotal += dong.getKey() * dong.getValue();
        }
        return OrderCore.calcTotals(subtotal, config, discountVnd);
    }

    /**
     * Đường của tầng đặt hàng: cộng giá tra lại từ Firestore cho từng dòng, rồi
     * gọi cùng hàm đó.
     */
    private static OrderCore.Totals duongTangDatHang(Map<Long, Integer> gioHang,
                                                     Map<String, Object> config,
                                                     long discountVnd) {
        long subtotal = 0L;
        for (Map.Entry<Long, Integer> dong : gioHang.entrySet()) {
            Map<String, Object> productData = new HashMap<>();
            productData.put("priceVnd", dong.getKey());

            try {
                subtotal += OrderCore.resolvePriceVnd(null, productData, "san pham")
                        * dong.getValue();
            } catch (OrderServiceException e) {
                throw new AssertionError("Du lieu test phai co gia hop le", e);
            }
        }
        return OrderCore.calcTotals(subtotal, config, discountVnd);
    }

    private static Map<Long, Integer> gioHang(long gia, int soLuong) {
        Map<Long, Integer> gio = new LinkedHashMap<>();
        gio.put(gia, soLuong);
        return gio;
    }

    // -------------------------------------------------------------------------
    // Hai bên phải ra cùng một con số
    // -------------------------------------------------------------------------

    @Test
    public void donTrenNguong_haiBenRaCungMotBoSo() {
        Map<Long, Integer> gio = gioHang(GIA_MAY, 1);

        assertEquals(duongTangDatHang(gio, null, 0L), duongManThanhToan(gio, null, 0L));
    }

    @Test
    public void donDuoiNguong_haiBenRaCungMotBoSo() {
        Map<Long, Integer> gio = gioHang(GIA_PHU_KIEN, 1);

        assertEquals(duongTangDatHang(gio, null, 0L), duongManThanhToan(gio, null, 0L));
    }

    @Test
    public void coMaGiamGia_haiBenRaCungMotBoSo() {
        Map<Long, Integer> gio = gioHang(GIA_MAY, 1);

        assertEquals(duongTangDatHang(gio, null, 500_000L),
                duongManThanhToan(gio, null, 500_000L));
    }

    @Test
    public void shopDoiPhiShip_haiBenDeuDoiTheo() {
        // Đây là ca mà bản cũ sai kể cả với đơn nhỏ: màn Thanh toán không đọc
        // config/shipping nên admin đổi phí xong màn đó vẫn hiện 30.000đ
        Map<String, Object> config = new HashMap<>();
        config.put("feeVnd", 45_000L);
        config.put("freeThresholdVnd", 1_000_000L);

        Map<Long, Integer> gio = gioHang(GIA_PHU_KIEN, 2);

        OrderCore.Totals manHinh = duongManThanhToan(gio, config, 0L);
        assertEquals(duongTangDatHang(gio, config, 0L), manHinh);
        assertEquals(45_000L, manHinh.shippingFeeVnd);
    }

    @Test
    public void gioNhieuDong_haiBenRaCungMotBoSo() {
        Map<Long, Integer> gio = new LinkedHashMap<>();
        gio.put(GIA_MAY, 2);
        gio.put(GIA_PHU_KIEN, 3);

        assertEquals(duongTangDatHang(gio, null, 1_000_000L),
                duongManThanhToan(gio, null, 1_000_000L));
    }

    // -------------------------------------------------------------------------
    // Đúng con số trong báo cáo lỗi
    // -------------------------------------------------------------------------

    @Test
    public void donMotChiecDienThoai_duocMienShipVaTongDungBangTienHang() {
        OrderCore.Totals totals = duongManThanhToan(gioHang(GIA_MAY, 1), null, 0L);

        assertEquals(GIA_MAY, totals.subtotalVnd);
        assertEquals(0L, totals.shippingFeeVnd);
        assertEquals(GIA_MAY, totals.totalVnd);

        // Con số sai của bản cũ: 31.990.000 + 30.000
        assertNotEquals(32_020_000L, totals.totalVnd);
    }

    @Test
    public void donNhoHonNguong_vanThuPhiShip() {
        OrderCore.Totals totals = duongManThanhToan(gioHang(GIA_PHU_KIEN, 1), null, 0L);

        assertEquals(GIA_PHU_KIEN, totals.subtotalVnd);
        assertEquals(OrderCore.DEFAULT_SHIPPING_FEE_VND, totals.shippingFeeVnd);
        assertEquals(GIA_PHU_KIEN + OrderCore.DEFAULT_SHIPPING_FEE_VND, totals.totalVnd);
    }

    @Test
    public void dungBangNguong_daDuocMienShip() {
        OrderCore.Totals totals = duongManThanhToan(
                gioHang(OrderCore.DEFAULT_FREE_THRESHOLD_VND, 1), null, 0L);

        assertEquals(0L, totals.shippingFeeVnd);
        assertEquals(OrderCore.DEFAULT_FREE_THRESHOLD_VND, totals.totalVnd);
    }

    @Test
    public void thieuMotDongDuoiNguong_vanPhaiTraPhiShip() {
        OrderCore.Totals totals = duongManThanhToan(
                gioHang(OrderCore.DEFAULT_FREE_THRESHOLD_VND - 1L, 1), null, 0L);

        assertEquals(OrderCore.DEFAULT_SHIPPING_FEE_VND, totals.shippingFeeVnd);
    }

    // -------------------------------------------------------------------------
    // Ranh giới 500.000đ — viết bằng số thật, không qua hằng số
    // -------------------------------------------------------------------------
    //
    // Ba ca dưới đây cố ý gõ thẳng 499.999 / 500.000 / 500.001 thay vì dùng
    // DEFAULT_FREE_THRESHOLD_VND. Test dùng hằng số thì ai đổi hằng số cũng vẫn
    // xanh — nó chỉ kiểm công thức, không kiểm LUẬT. Ba ca này chốt đúng luật
    // kinh doanh đang công bố với khách: miễn ship từ 500.000đ.
    //
    // Điều kiện trong calcShippingFeeVnd là `subtotal >= nguong`, không phải `>`,
    // nên đơn ĐÚNG BẮNG 500.000đ được miễn ship.

    @Test
    public void moc500k_thieuDungMotDong_vanPhaiTraPhiShip() {
        Map<Long, Integer> gio = gioHang(499_999L, 1);
        OrderCore.Totals totals = duongManThanhToan(gio, null, 0L);

        assertEquals(30_000L, totals.shippingFeeVnd);
        assertEquals(529_999L, totals.totalVnd);
        assertEquals(duongTangDatHang(gio, null, 0L), totals);
    }

    @Test
    public void moc500k_dungBangMoc_duocMienShip() {
        Map<Long, Integer> gio = gioHang(500_000L, 1);
        OrderCore.Totals totals = duongManThanhToan(gio, null, 0L);

        assertEquals(0L, totals.shippingFeeVnd);
        assertEquals(500_000L, totals.totalVnd);
        assertEquals(duongTangDatHang(gio, null, 0L), totals);
    }

    @Test
    public void moc500k_honDungMotDong_duocMienShip() {
        Map<Long, Integer> gio = gioHang(500_001L, 1);
        OrderCore.Totals totals = duongManThanhToan(gio, null, 0L);

        assertEquals(0L, totals.shippingFeeVnd);
        assertEquals(500_001L, totals.totalVnd);
        assertEquals(duongTangDatHang(gio, null, 0L), totals);
    }

    @Test
    public void moc500k_congTuNhieuDong_vanTinhTrenTongTienHang() {
        // 3 x 170.000 = 510.000: vượt mốc nhờ cộng dồn chứ không nhờ một món đắt
        Map<Long, Integer> gio = gioHang(170_000L, 3);
        OrderCore.Totals totals = duongManThanhToan(gio, null, 0L);

        assertEquals(510_000L, totals.subtotalVnd);
        assertEquals(0L, totals.shippingFeeVnd);
    }

    @Test
    public void luatMienShipDangCongBo_la500kVaPhi30k() {
        // Đổi một trong hai con số này là đổi lời hứa với khách, không phải
        // sửa code vặt — test đỏ ở đây là để buộc người sửa phải có chủ đích
        assertEquals(500_000L, OrderCore.DEFAULT_FREE_THRESHOLD_VND);
        assertEquals(30_000L, OrderCore.DEFAULT_SHIPPING_FEE_VND);
    }

    // -------------------------------------------------------------------------
    // Bốn dòng tiền phải khớp nhau
    // -------------------------------------------------------------------------

    @Test
    public void tongLuonBangTienHangCongShipTruGiam() {
        // Bốn con số hiện trên màn Thanh toán phải cộng trừ ra đúng nhau, nếu
        // không thì người dùng tự cộng lại sẽ thấy sai
        Map<Long, Integer> gio = new LinkedHashMap<>();
        gio.put(GIA_PHU_KIEN, 2);

        OrderCore.Totals totals = duongManThanhToan(gio, null, 100_000L);

        assertEquals(totals.subtotalVnd + totals.shippingFeeVnd - totals.discountVnd,
                totals.totalVnd);
    }

    @Test
    public void giamNhieuHonCaDon_tongVeKhongChuKhongAm() {
        OrderCore.Totals totals = duongManThanhToan(gioHang(GIA_PHU_KIEN, 1), null, 5_000_000L);

        assertEquals(0L, totals.totalVnd);
    }

    // -------------------------------------------------------------------------
    // Cấu hình thiếu hoặc hỏng
    // -------------------------------------------------------------------------

    @Test
    public void chuaCauHinhPhiShip_haiBenCungLuiVeMacDinh() {
        // Màn Thanh toán đọc config hỏng thì để null; tầng đặt hàng gặp document
        // chưa tồn tại cũng để null. Hai bên phải lùi về cùng một mặc định.
        Map<Long, Integer> gio = gioHang(GIA_PHU_KIEN, 1);

        assertEquals(duongTangDatHang(gio, null, 0L), duongManThanhToan(gio, null, 0L));
        assertEquals(OrderCore.DEFAULT_SHIPPING_FEE_VND,
                duongManThanhToan(gio, null, 0L).shippingFeeVnd);
    }

    @Test
    public void configThieuNuaField_layNotPhanConLaiTuMacDinh() {
        Map<String, Object> chiCoPhi = new HashMap<>();
        chiCoPhi.put("feeVnd", 45_000L);

        Map<Long, Integer> gio = gioHang(GIA_PHU_KIEN, 1);
        OrderCore.Totals totals = duongManThanhToan(gio, chiCoPhi, 0L);

        assertEquals(45_000L, totals.shippingFeeVnd);
        assertEquals(duongTangDatHang(gio, chiCoPhi, 0L), totals);
    }

    // -------------------------------------------------------------------------
    // Chỉ còn đúng một đường tính
    // -------------------------------------------------------------------------

    @Test
    public void moiCaTrongBangDeuKhopGiuaHaiBen() {
        long[][] cases = {
                //  giá,            số lượng, giảm giá
                {GIA_MAY, 1, 0L},
                {GIA_MAY, 3, 2_000_000L},
                {GIA_PHU_KIEN, 1, 0L},
                {GIA_PHU_KIEN, 4, 50_000L},
                {OrderCore.DEFAULT_FREE_THRESHOLD_VND, 1, 0L},
                {OrderCore.DEFAULT_FREE_THRESHOLD_VND - 1L, 1, 0L},
                {1L, 1, 999_999L},
        };

        for (long[] c : cases) {
            Map<Long, Integer> gio = gioHang(c[0], (int) c[1]);
            String moTa = "gia=" + c[0] + " sl=" + c[1] + " giam=" + c[2];

            assertEquals(moTa, duongTangDatHang(gio, null, c[2]),
                    duongManThanhToan(gio, null, c[2]));
        }
    }
}
