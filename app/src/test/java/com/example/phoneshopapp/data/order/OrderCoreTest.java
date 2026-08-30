package com.example.phoneshopapp.data.order;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Kiểm tra {@link OrderCore} — toàn bộ luật nghiệp vụ của việc tạo và huỷ đơn.
 *
 * <p>
 * Đây là chỗ đáng test nhất trong app: sai một điều kiện ở đây là bán hàng
 * không có trong kho, tính sai tiền, hoặc cho huỷ một đơn đã giao. Vì
 * {@code OrderCore} nhận dữ liệu đã đọc sẵn dưới dạng {@code Map} thay vì tự
 * đọc Firestore, mọi ca kiểm tra ở đây chạy thẳng trên JVM, không cần máy ảo
 * cũng không cần emulator.
 * </p>
 */
public class OrderCoreTest {

    // -------------------------------------------------------------------------
    // Dữ liệu dựng sẵn
    // -------------------------------------------------------------------------

    private static CreateOrderRequest.Customer customer() {
        return new CreateOrderRequest.Customer("Nguyễn Văn A", "0901234567",
                "a@example.com", "");
    }

    private static CreateOrderRequest request(List<CreateOrderRequest.Line> lines) {
        return new CreateOrderRequest(lines, "addr-1", "COD", null, customer());
    }

    private static CreateOrderRequest.Line line(String productId, String variantId, int qty) {
        return new CreateOrderRequest.Line(productId, variantId, qty);
    }

    /** Dữ liệu variant đúng cấu trúc lồng nhau mà Firestore đang lưu. */
    private static Map<String, Object> variant(long stock, boolean available) {
        Map<String, Object> inventory = new HashMap<>();
        inventory.put("stockQuantity", stock);
        inventory.put("isAvailable", available);

        Map<String, Object> data = new HashMap<>();
        data.put("inventory", inventory);
        return data;
    }

    // -------------------------------------------------------------------------
    // validateInput
    // -------------------------------------------------------------------------

    @Test
    public void validateInput_donHopLe_traVeDanhSachDaChuanHoa() throws Exception {
        List<CreateOrderRequest.Line> lines = OrderCore.validateInput(
                request(Arrays.asList(line("p1", "v1", 2), line("p2", null, 1))));

        assertEquals(2, lines.size());
        assertEquals("p1", lines.get(0).getProductId());
        assertEquals(2, lines.get(0).getQuantity());
        // variantId rỗng được chuẩn hoá về null cho sản phẩm không có biến thể
        assertEquals(null, lines.get(1).getVariantId());
    }

    @Test
    public void validateInput_variantIdChuoiRong_chuanHoaVeNull() throws Exception {
        List<CreateOrderRequest.Line> lines =
                OrderCore.validateInput(request(Collections.singletonList(line("p1", "   ", 1))));
        assertEquals(null, lines.get(0).getVariantId());
    }

    @Test
    public void validateInput_thieuDuLieuDon_baoLoi() {
        assertThrows(OrderServiceException.class, () -> OrderCore.validateInput(null));
    }

    @Test
    public void validateInput_donKhongCoSanPham_baoLoi() {
        assertThrows(OrderServiceException.class,
                () -> OrderCore.validateInput(request(new ArrayList<>())));
    }

    @Test
    public void validateInput_quaNhieuDongHang_baoLoi() {
        List<CreateOrderRequest.Line> lines = new ArrayList<>();
        for (int i = 0; i <= OrderCore.MAX_ITEMS_PER_ORDER; i++) {
            lines.add(line("p" + i, null, 1));
        }
        assertThrows(OrderServiceException.class, () -> OrderCore.validateInput(request(lines)));
    }

    @Test
    public void validateInput_thieuMaSanPham_baoLoi() {
        assertThrows(OrderServiceException.class,
                () -> OrderCore.validateInput(request(Collections.singletonList(line("", null, 1)))));
    }

    @Test
    public void validateInput_soLuongNgoaiKhoang_baoLoi() {
        assertThrows(OrderServiceException.class,
                () -> OrderCore.validateInput(request(Collections.singletonList(line("p1", null, 0)))));
        assertThrows(OrderServiceException.class,
                () -> OrderCore.validateInput(request(Collections.singletonList(
                        line("p1", null, OrderCore.MAX_QUANTITY_PER_ITEM + 1)))));
    }

    @Test
    public void validateInput_guiTrungCungMotVariant_baoLoi() {
        // Không chặn thì tồn kho bị trừ hai lần cho cùng một dòng hàng
        assertThrows(OrderServiceException.class,
                () -> OrderCore.validateInput(request(
                        Arrays.asList(line("p1", "v1", 1), line("p1", "v1", 2)))));
    }

    @Test
    public void validateInput_cungSanPhamKhacVariant_vanHopLe() throws Exception {
        List<CreateOrderRequest.Line> lines = OrderCore.validateInput(request(
                Arrays.asList(line("p1", "v1", 1), line("p1", "v2", 1))));
        assertEquals(2, lines.size());
    }

    @Test
    public void validateInput_chuaChonDiaChi_baoLoi() {
        CreateOrderRequest noAddress = new CreateOrderRequest(
                Collections.singletonList(line("p1", null, 1)), "  ", "COD", null, customer());
        assertThrows(OrderServiceException.class, () -> OrderCore.validateInput(noAddress));
    }

    @Test
    public void validateInput_phuongThucThanhToanLa_baoLoi() {
        CreateOrderRequest weird = new CreateOrderRequest(
                Collections.singletonList(line("p1", null, 1)), "addr-1", "BITCOIN", null, customer());
        assertThrows(OrderServiceException.class, () -> OrderCore.validateInput(weird));
    }

    @Test
    public void validateInput_baPhuongThucHopLe_deuQua() throws Exception {
        for (String method : new String[]{"COD", "BANK_TRANSFER", "EWALLET"}) {
            CreateOrderRequest req = new CreateOrderRequest(
                    Collections.singletonList(line("p1", null, 1)), "addr-1", method, null, customer());
            assertEquals(1, OrderCore.validateInput(req).size());
        }
    }

    // -------------------------------------------------------------------------
    // resolvePriceVnd — thứ tự ưu tiên giá
    // -------------------------------------------------------------------------

    @Test
    public void resolvePriceVnd_uuTienGiaCuaVariant() throws Exception {
        Map<String, Object> variantData = new HashMap<>();
        variantData.put("priceVnd", 35990000L);

        Map<String, Object> productData = new HashMap<>();
        productData.put("priceVnd", 31990000L);

        assertEquals(35990000L,
                OrderCore.resolvePriceVnd(variantData, productData, "Galaxy S24 Ultra"));
    }

    @Test
    public void resolvePriceVnd_khongCoGiaVariant_layGiaSanPham() throws Exception {
        Map<String, Object> productData = new HashMap<>();
        productData.put("priceVnd", 31990000L);

        assertEquals(31990000L, OrderCore.resolvePriceVnd(null, productData, "Galaxy S24 Ultra"));
    }

    @Test
    public void resolvePriceVnd_documentChuaMigrate_parseTuChuoiPrice() throws Exception {
        Map<String, Object> productData = new HashMap<>();
        productData.put("price", "31.990.000₫");

        assertEquals(31990000L, OrderCore.resolvePriceVnd(null, productData, "Galaxy S24 Ultra"));
    }

    @Test
    public void resolvePriceVnd_khongDocDuocGia_baoLoiThayViBanGiaKhong() {
        Map<String, Object> productData = new HashMap<>();
        productData.put("price", "Liên hệ");

        assertThrows(OrderServiceException.class,
                () -> OrderCore.resolvePriceVnd(null, productData, "Galaxy S24 Ultra"));
    }

    // -------------------------------------------------------------------------
    // parseVnd(Object)
    // -------------------------------------------------------------------------

    @Test
    public void parseVnd_doiTuongSo_lamTronVeSoNguyen() {
        assertEquals(Long.valueOf(31990000L), OrderCore.parseVnd(31990000L));
        assertEquals(Long.valueOf(1000L), OrderCore.parseVnd(999.6d));
    }

    @Test
    public void parseVnd_khongDocDuoc_traVeNull() {
        assertEquals(null, OrderCore.parseVnd(null));
        assertEquals(null, OrderCore.parseVnd("Liên hệ"));
        assertEquals(null, OrderCore.parseVnd(new Object()));
    }

    // -------------------------------------------------------------------------
    // Phí ship
    // -------------------------------------------------------------------------

    @Test
    public void calcShippingFee_duoiNguong_thuPhi() {
        assertEquals(OrderCore.DEFAULT_SHIPPING_FEE_VND, OrderCore.calcShippingFeeVnd(499999L, null));
    }

    @Test
    public void calcShippingFee_dungBangNguong_mienPhi() {
        // Ranh giới: ">= ngưỡng" chứ không phải "> ngưỡng"
        assertEquals(0L, OrderCore.calcShippingFeeVnd(OrderCore.DEFAULT_FREE_THRESHOLD_VND, null));
    }

    @Test
    public void calcShippingFee_tuanTheoConfigCuaShop() {
        Map<String, Object> config = new HashMap<>();
        config.put("feeVnd", 45000L);
        config.put("freeThresholdVnd", 1000000L);

        assertEquals(45000L, OrderCore.calcShippingFeeVnd(999999L, config));
        assertEquals(0L, OrderCore.calcShippingFeeVnd(1000000L, config));
    }

    @Test
    public void calcShippingFee_configThieuField_dungMacDinh() {
        assertEquals(OrderCore.DEFAULT_SHIPPING_FEE_VND,
                OrderCore.calcShippingFeeVnd(100000L, new HashMap<>()));
    }

    // -------------------------------------------------------------------------
    // Tổng tiền đơn
    // -------------------------------------------------------------------------

    @Test
    public void calcTotal_congTienHangVaShipTruGiamGia() {
        assertEquals(530000L, OrderCore.calcTotalVnd(500000L, 30000L, 0L));
        assertEquals(480000L, OrderCore.calcTotalVnd(500000L, 30000L, 50000L));
    }

    @Test
    public void calcTotal_giamGiaLonHonCaDon_khongBaoGioAm() {
        // Mã giảm số tiền cố định 200k đặt trên đơn 100k: khách trả 0, không phải
        // shop trả ngược cho khách
        assertEquals(0L, OrderCore.calcTotalVnd(100000L, 30000L, 500000L));
    }

    @Test
    public void tinhTongDonHoanChinh_tienHangShipGiamGia() {
        // Ráp lại đúng thứ tự mà LocalOrderService thực hiện
        long subtotal = 2L * 6990000L;                                   // 2 chiếc
        long shipping = OrderCore.calcShippingFeeVnd(subtotal, null);    // trên ngưỡng: 0
        long discount = 500000L;

        assertEquals(13980000L, subtotal);
        assertEquals(0L, shipping);
        assertEquals(13480000L, OrderCore.calcTotalVnd(subtotal, shipping, discount));
    }

    // -------------------------------------------------------------------------
    // Tồn kho variant
    // -------------------------------------------------------------------------

    @Test
    public void readVariantStock_docTuNhomInventoryLongNhau() {
        assertEquals(10L, OrderCore.readVariantStock(variant(10L, true)));
    }

    @Test
    public void readVariantStock_thieuDuLieu_coiNhuHetHang() {
        assertEquals(0L, OrderCore.readVariantStock(null));
        assertEquals(0L, OrderCore.readVariantStock(new HashMap<>()));
    }

    @Test
    public void isVariantAvailable_coCoTat_thiKhongBanDuoc() {
        assertFalse(OrderCore.isVariantAvailable(variant(10L, false)));
        assertTrue(OrderCore.isVariantAvailable(variant(10L, true)));
    }

    @Test
    public void isVariantAvailable_thieuCoIsAvailable_coiNhuDangBan() {
        // Dữ liệu cũ chưa có field này, chặn nhầm là làm biến mất hàng đang bán
        assertTrue(OrderCore.isVariantAvailable(null));
        assertTrue(OrderCore.isVariantAvailable(new HashMap<>()));
    }

    // -------------------------------------------------------------------------
    // Huỷ đơn
    // -------------------------------------------------------------------------

    private static Map<String, Object> order(String userId, String status) {
        Map<String, Object> data = new HashMap<>();
        data.put("userId", userId);
        data.put("orderStatus", status);
        return data;
    }

    @Test
    public void assertCancellable_donChoXacNhanCuaChinhMinh_huyDuoc() throws Exception {
        OrderCore.assertCancellable(order("uid-1", "PENDING"), "uid-1", false);
        OrderCore.assertCancellable(order("uid-1", "CONFIRMED"), "uid-1", false);
    }

    @Test
    public void assertCancellable_khongTimThayDon_baoLoi() {
        assertThrows(OrderServiceException.class,
                () -> OrderCore.assertCancellable(null, "uid-1", false));
    }

    @Test
    public void assertCancellable_donCuaNguoiKhac_baoLoi() {
        assertThrows(OrderServiceException.class,
                () -> OrderCore.assertCancellable(order("uid-2", "PENDING"), "uid-1", false));
    }

    @Test
    public void assertCancellable_adminHuyDonCuaNguoiKhac_duoc() throws Exception {
        OrderCore.assertCancellable(order("uid-2", "PENDING"), "admin-uid", true);
    }

    @Test
    public void assertCancellable_donDangGiaoHoacDaGiao_khongHuyDuoc() {
        for (String status : new String[]{"SHIPPING", "DELIVERED", "CANCELLED"}) {
            assertThrows("Trạng thái phải chặn huỷ: " + status, OrderServiceException.class,
                    () -> OrderCore.assertCancellable(order("uid-1", status), "uid-1", false));
        }
    }

    // -------------------------------------------------------------------------
    // Mã đơn
    // -------------------------------------------------------------------------

    @Test
    public void formatOrderCode_dayDuSauChuSo() {
        assertEquals("DH000001", OrderCore.formatOrderCode(1L));
        assertEquals("DH000123", OrderCore.formatOrderCode(123L));
        assertEquals("DH123456", OrderCore.formatOrderCode(123456L));
    }

    @Test
    public void formatOrderCode_vuotSauChuSo_khongCatBot() {
        assertEquals("DH1234567", OrderCore.formatOrderCode(1234567L));
    }
}
