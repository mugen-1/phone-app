package com.example.phoneshopapp.data.order;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Logic thuần của việc tạo/huỷ đơn — port từ {@code functions/lib/orderCore.js}.
 *
 * <p>
 * <b>GIỮ NGUYÊN THỨ TỰ KIỂM TRA</b> so với bản Node: tra giá → kiểm tra tồn tại
 * → kiểm tra còn bán → kiểm tra tồn kho. Đổi thứ tự là đổi luôn câu báo lỗi mà
 * người dùng nhận được trong các ca hỏng chồng nhau.
 * </p>
 *
 * <p>
 * Mọi hàm ở đây đều thuần: nhận dữ liệu đã đọc sẵn, không tự đọc/ghi Firestore.
 * Nhờ vậy viết unit test được mà không cần emulator.
 * </p>
 */
public final class OrderCore {

    /** Phí ship mặc định khi chưa cấu hình document config/shipping. */
    public static final long DEFAULT_SHIPPING_FEE_VND = 30000L;

    /** Ngưỡng miễn phí ship mặc định. */
    public static final long DEFAULT_FREE_THRESHOLD_VND = 500000L;

    /** Phương thức thanh toán hợp lệ, khớp enum models/PaymentMethod.java. */
    private static final Set<String> PAYMENT_METHODS =
            new HashSet<>(java.util.Arrays.asList("COD", "BANK_TRANSFER", "EWALLET"));

    /** Trạng thái đơn cho phép huỷ, khớp enum models/OrderStatus.java. */
    private static final Set<String> CANCELLABLE_STATUSES =
            new HashSet<>(java.util.Arrays.asList("PENDING", "CONFIRMED"));

    /** Số lượng tối đa mỗi dòng hàng, chặn đơn rác. */
    public static final int MAX_QUANTITY_PER_ITEM = 20;

    /** Số dòng hàng tối đa mỗi đơn. */
    public static final int MAX_ITEMS_PER_ORDER = 50;

    private OrderCore() {
        // Lớp tiện ích, không cho khởi tạo
    }

    /**
     * Kiểm tra dữ liệu đầu vào trước khi mở transaction.
     *
     * <p>
     * Lưu ý: input KHÔNG chứa giá. Giá được tra ở bước sau.
     * </p>
     *
     * @param request dữ liệu client dựng
     * @return danh sách dòng hàng đã chuẩn hoá
     * @throws OrderServiceException khi dữ liệu không hợp lệ
     */
    @NonNull
    public static List<CreateOrderRequest.Line> validateInput(@Nullable CreateOrderRequest request)
            throws OrderServiceException {
        if (request == null) {
            throw new OrderServiceException("Thiếu dữ liệu đơn hàng.");
        }

        List<CreateOrderRequest.Line> items = request.getItems();
        if (items == null || items.isEmpty()) {
            throw new OrderServiceException("Đơn hàng không có sản phẩm nào.");
        }
        if (items.size() > MAX_ITEMS_PER_ORDER) {
            throw new OrderServiceException("Đơn hàng có quá nhiều dòng sản phẩm.");
        }

        Set<String> seen = new HashSet<>();
        List<CreateOrderRequest.Line> normalized = new ArrayList<>(items.size());

        for (int i = 0; i < items.size(); i++) {
            CreateOrderRequest.Line raw = items.get(i);
            int position = i + 1;

            if (raw == null) {
                throw new OrderServiceException(
                        "Dòng sản phẩm thứ " + position + " không hợp lệ.");
            }

            String productId = raw.getProductId();
            if (productId == null || productId.trim().isEmpty()) {
                throw new OrderServiceException(
                        "Thiếu mã sản phẩm ở dòng thứ " + position + ".");
            }

            // variantId có thể null với sản phẩm không có biến thể
            String variantId = raw.getVariantId() != null && !raw.getVariantId().trim().isEmpty()
                    ? raw.getVariantId()
                    : null;

            int quantity = raw.getQuantity();
            if (quantity < 1 || quantity > MAX_QUANTITY_PER_ITEM) {
                throw new OrderServiceException(
                        "Số lượng ở dòng thứ " + position + " không hợp lệ.");
            }

            // Chặn gửi trùng cùng một productId+variantId để không tính sai tồn kho
            String key = productId + "|" + (variantId != null ? variantId : "");
            if (!seen.add(key)) {
                throw new OrderServiceException("Có sản phẩm bị gửi trùng trong đơn hàng.");
            }

            normalized.add(new CreateOrderRequest.Line(productId, variantId, quantity));
        }

        String addressId = request.getAddressId();
        if (addressId == null || addressId.trim().isEmpty()) {
            throw new OrderServiceException("Chưa chọn địa chỉ giao hàng.");
        }

        if (!PAYMENT_METHODS.contains(request.getPaymentMethod())) {
            throw new OrderServiceException("Phương thức thanh toán không hợp lệ.");
        }

        return normalized;
    }

    /**
     * Đọc giá sản phẩm từ dữ liệu SERVER.
     *
     * <p>
     * Thứ tự ưu tiên — giữ nguyên như bản Node:
     * </p>
     * <ol>
     *   <li>{@code product_variants/{variantId}.priceVnd} — biến thể có giá riêng</li>
     *   <li>{@code PhoneDB/{productId}.priceVnd} — giá chung của sản phẩm</li>
     *   <li>parse chuỗi {@code PhoneDB/{productId}.price} — document chưa chạy migrate</li>
     * </ol>
     *
     * @param variantData dữ liệu variant, null nếu không có biến thể
     * @param productData dữ liệu sản phẩm
     * @param productName tên sản phẩm, dùng cho thông báo lỗi
     * @return giá một đơn vị, đơn vị đồng
     * @throws OrderServiceException khi sản phẩm chưa có giá đọc được
     */
    public static long resolvePriceVnd(@Nullable Map<String, Object> variantData,
                                       @Nullable Map<String, Object> productData,
                                       String productName) throws OrderServiceException {
        Long variantPrice = readLongOrNull(variantData, "priceVnd");
        if (variantPrice != null) {
            return variantPrice;
        }

        Long productPrice = readLongOrNull(productData, "priceVnd");
        if (productPrice != null) {
            return productPrice;
        }

        Long parsed = parseVnd(productData != null ? productData.get("price") : null);
        if (parsed == null) {
            throw new OrderServiceException("Sản phẩm \"" + productName
                    + "\" chưa có giá hợp lệ. Vui lòng liên hệ cửa hàng.");
        }
        return parsed;
    }

    /**
     * Chuyển giá trị giá về số nguyên VND. Khớp với {@code CurrencyUtils.parseVnd}.
     *
     * @param raw giá trị gốc, có thể là số hoặc chuỗi
     * @return số tiền, hoặc null nếu không parse được
     */
    @Nullable
    public static Long parseVnd(@Nullable Object raw) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof Number) {
            return Math.round(((Number) raw).doubleValue());
        }
        if (!(raw instanceof String)) {
            return null;
        }

        String digits = ((String) raw).replaceAll("[^0-9]", "");
        if (digits.isEmpty()) {
            return null;
        }
        try {
            return Long.parseLong(digits);
        } catch (NumberFormatException e) {
            // Chuỗi số quá dài để chứa trong long — coi như không đọc được giá
            return null;
        }
    }

    /**
     * Tính phí ship theo cấu hình.
     *
     * @param subtotalVnd tổng tiền hàng
     * @param config dữ liệu document config/shipping, null thì dùng mặc định
     * @return phí ship, đơn vị đồng
     */
    public static long calcShippingFeeVnd(long subtotalVnd, @Nullable Map<String, Object> config) {
        Long fee = readLongOrNull(config, "feeVnd");
        Long threshold = readLongOrNull(config, "freeThresholdVnd");

        long feeVnd = fee != null ? fee : DEFAULT_SHIPPING_FEE_VND;
        long thresholdVnd = threshold != null ? threshold : DEFAULT_FREE_THRESHOLD_VND;

        return subtotalVnd >= thresholdVnd ? 0L : feeVnd;
    }

    /**
     * Tổng tiền cuối cùng của đơn.
     *
     * <p>
     * Kẹp sàn ở 0: voucher giảm nhiều hơn tiền hàng cộng ship thì khách trả 0 đồng,
     * chứ không phải shop trả ngược cho khách. Cảnh này xảy ra thật với mã giảm
     * số tiền cố định đặt trên đơn nhỏ.
     * </p>
     *
     * <p>
     * Tách thành hàm riêng ở phase 7.2 để viết test được công thức này mà không
     * phải dựng cả một transaction Firestore.
     * </p>
     *
     * @param subtotalVnd    tiền hàng
     * @param shippingFeeVnd phí ship đã tính theo {@link #calcShippingFeeVnd}
     * @param discountVnd    số tiền giảm đã duyệt
     * @return số tiền khách phải trả, không bao giờ âm
     */
    public static long calcTotalVnd(long subtotalVnd, long shippingFeeVnd, long discountVnd) {
        return Math.max(0L, subtotalVnd + shippingFeeVnd - discountVnd);
    }

    /**
     * Bốn con số của một đơn, tính xong một lần.
     *
     * <p>
     * Trước đây màn Thanh toán tự cộng lấy tổng bằng một công thức riêng, còn
     * {@code LocalOrderService} tính bằng công thức khác. Hai nơi cùng tính một thứ
     * thì sớm muộn cũng lệch — và nó đã lệch thật: màn Thanh toán cộng phí ship
     * cố định 30.000đ trong khi đơn đủ điều kiện được miễn ship, nên con số
     * khách nhìn trước khi bấm không bằng con số ghi vào đơn.
     * </p>
     *
     * <p>
     * Giờ chỉ còn đúng một chỗ tính. Hai bên chỉ khác nhau ở nguồn {@code subtotal}:
     * màn Thanh toán cộng từ giỏ hàng, tầng đặt hàng cộng từ giá tra lại trên
     * Firestore.
     * </p>
     *
     * @param subtotalVnd tiền hàng
     * @param config      dữ liệu document {@code config/shipping}, null thì dùng mặc định
     * @param discountVnd số tiền giảm đã duyệt
     */
    @NonNull
    public static Totals calcTotals(long subtotalVnd,
                                    @Nullable Map<String, Object> config,
                                    long discountVnd) {
        long shippingFeeVnd = calcShippingFeeVnd(subtotalVnd, config);
        return new Totals(subtotalVnd, shippingFeeVnd, discountVnd,
                calcTotalVnd(subtotalVnd, shippingFeeVnd, discountVnd));
    }

    /** Bốn dòng tiền hiện trên màn Thanh toán và ghi vào đơn. */
    public static final class Totals {
        public final long subtotalVnd;
        public final long shippingFeeVnd;
        public final long discountVnd;
        public final long totalVnd;

        Totals(long subtotalVnd, long shippingFeeVnd, long discountVnd, long totalVnd) {
            this.subtotalVnd = subtotalVnd;
            this.shippingFeeVnd = shippingFeeVnd;
            this.discountVnd = discountVnd;
            this.totalVnd = totalVnd;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof Totals)) {
                return false;
            }
            Totals other = (Totals) o;
            return subtotalVnd == other.subtotalVnd
                    && shippingFeeVnd == other.shippingFeeVnd
                    && discountVnd == other.discountVnd
                    && totalVnd == other.totalVnd;
        }

        @Override
        public int hashCode() {
            return java.util.Objects.hash(subtotalVnd, shippingFeeVnd, discountVnd, totalVnd);
        }

        @Override
        public String toString() {
            return "Totals{hang=" + subtotalVnd + ", ship=" + shippingFeeVnd
                    + ", giam=" + discountVnd + ", tong=" + totalVnd + "}";
        }
    }

    /**
     * Đọc tồn kho của một variant. Dữ liệu variant lồng nhau trong nhóm {@code inventory}.
     *
     * @param variantData dữ liệu variant
     * @return số lượng tồn, 0 nếu thiếu dữ liệu
     */
    public static long readVariantStock(@Nullable Map<String, Object> variantData) {
        Map<String, Object> inventory = readMap(variantData, "inventory");
        Long stock = readLongOrNull(inventory, "stockQuantity");
        return stock != null ? stock : 0L;
    }

    /**
     * Kiểm tra variant còn bán được không.
     *
     * @param variantData dữ liệu variant
     * @return true nếu đang mở bán
     */
    public static boolean isVariantAvailable(@Nullable Map<String, Object> variantData) {
        Map<String, Object> inventory = readMap(variantData, "inventory");
        if (inventory == null) {
            // Thiếu cờ isAvailable thì coi như đang bán, tránh chặn nhầm dữ liệu cũ
            return true;
        }
        Object value = inventory.get("isAvailable");
        return !Boolean.FALSE.equals(value);
    }

    /**
     * Kiểm tra đơn có được phép huỷ không.
     *
     * @param orderData dữ liệu đơn, null nếu không tìm thấy
     * @param uid uid người gọi
     * @param isAdmin người gọi có phải admin không
     * @throws OrderServiceException khi không được huỷ
     */
    public static void assertCancellable(@Nullable Map<String, Object> orderData, String uid,
                                         boolean isAdmin) throws OrderServiceException {
        if (orderData == null) {
            throw new OrderServiceException("Không tìm thấy đơn hàng.");
        }
        if (!isAdmin && !uid.equals(orderData.get("userId"))) {
            throw new OrderServiceException("Đơn hàng này không thuộc về bạn.");
        }
        if (!CANCELLABLE_STATUSES.contains(String.valueOf(orderData.get("orderStatus")))) {
            throw new OrderServiceException("Đơn hàng đang ở trạng thái không thể huỷ.");
        }
    }

    /**
     * Sinh mã đơn từ giá trị bộ đếm.
     *
     * @param seq giá trị bộ đếm sau khi tăng
     * @return mã đơn dạng {@code DH000123}
     */
    public static String formatOrderCode(long seq) {
        return String.format(Locale.US, "DH%06d", seq);
    }

    /** Đọc một số nguyên, trả null khi thiếu hoặc sai kiểu. */
    @Nullable
    static Long readLongOrNull(@Nullable Map<String, Object> data, String key) {
        if (data == null) {
            return null;
        }
        Object value = data.get(key);
        return value instanceof Number ? Math.round(((Number) value).doubleValue()) : null;
    }

    /** Đọc một map con, trả null khi thiếu hoặc sai kiểu. */
    @Nullable
    @SuppressWarnings("unchecked")
    static Map<String, Object> readMap(@Nullable Map<String, Object> data, String key) {
        if (data == null) {
            return null;
        }
        Object value = data.get(key);
        return value instanceof Map ? (Map<String, Object>) value : null;
    }
}
