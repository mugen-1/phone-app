package com.example.phoneshopapp.data.order;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.Timestamp;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Logic thuần của hệ thống voucher — port từ {@code functions/lib/voucherCore.js}.
 *
 * <p>
 * <b>NGUYÊN TẮC BẢO MẬT:</b> thông báo trả cho người dùng KHÔNG phân biệt "mã
 * không tồn tại" với "mã đã hết hạn" — làm vậy là lộ cho kẻ dò biết mã nào có
 * thật. Mã lý do chi tiết chỉ dùng để ghi log.
 * </p>
 */
public final class VoucherCore {

    /** Các mã lý do nội bộ, chỉ dùng để log. */
    public static final String REASON_NOT_FOUND = "NOT_FOUND";
    public static final String REASON_INACTIVE = "INACTIVE";
    public static final String REASON_NOT_STARTED = "NOT_STARTED";
    public static final String REASON_EXPIRED = "EXPIRED";
    public static final String REASON_MIN_ORDER_NOT_MET = "MIN_ORDER_NOT_MET";
    public static final String REASON_USAGE_LIMIT_REACHED = "USAGE_LIMIT_REACHED";
    public static final String REASON_USER_LIMIT_REACHED = "USER_LIMIT_REACHED";
    public static final String REASON_NOT_FIRST_ORDER = "NOT_FIRST_ORDER";
    public static final String REASON_CATEGORY_MISMATCH = "CATEGORY_MISMATCH";

    /**
     * Thông báo hiện cho người dùng, gom theo nhóm để không lộ mã nào có thật.
     *
     * <p>
     * NOT_FOUND, INACTIVE, NOT_STARTED, EXPIRED đều trả về CÙNG MỘT câu. Các
     * trường hợp còn lại thì mã chắc chắn có thật và đã qua vòng kiểm tra tồn
     * tại, nên nói rõ lý do để người dùng biết cách xử lý.
     * </p>
     */
    private static final Map<String, String> USER_MESSAGE = new HashMap<>();

    static {
        String notReal = "Mã giảm giá không hợp lệ hoặc đã hết hạn.";
        USER_MESSAGE.put(REASON_NOT_FOUND, notReal);
        USER_MESSAGE.put(REASON_INACTIVE, notReal);
        USER_MESSAGE.put(REASON_NOT_STARTED, notReal);
        USER_MESSAGE.put(REASON_EXPIRED, notReal);
        USER_MESSAGE.put(REASON_MIN_ORDER_NOT_MET,
                "Đơn hàng chưa đạt giá trị tối thiểu để dùng mã này.");
        USER_MESSAGE.put(REASON_USAGE_LIMIT_REACHED, "Mã giảm giá đã hết lượt sử dụng.");
        USER_MESSAGE.put(REASON_USER_LIMIT_REACHED, "Bạn đã dùng hết số lượt cho mã này.");
        USER_MESSAGE.put(REASON_NOT_FIRST_ORDER, "Mã này chỉ áp dụng cho đơn hàng đầu tiên.");
        USER_MESSAGE.put(REASON_CATEGORY_MISMATCH,
                "Mã này không áp dụng cho sản phẩm trong giỏ của bạn.");
    }

    /** Rate limit chống dò mã: tối đa 10 lần trong 10 phút mỗi user. */
    public static final int RATE_LIMIT_MAX_ATTEMPTS = 10;
    public static final long RATE_LIMIT_WINDOW_MS = 10L * 60L * 1000L;

    /** Một dòng hàng đã tra được giá, dùng để đối chiếu điều kiện voucher. */
    public static class Line {
        private final String categoryName;
        private final long lineTotalVnd;

        public Line(@Nullable String categoryName, long lineTotalVnd) {
            this.categoryName = categoryName;
            this.lineTotalVnd = lineTotalVnd;
        }

        @Nullable
        public String getCategoryName() { return categoryName; }

        public long getLineTotalVnd() { return lineTotalVnd; }
    }

    private VoucherCore() {
        // Lớp tiện ích, không cho khởi tạo
    }

    /**
     * Chuẩn hoá mã voucher: bỏ khoảng trắng, viết hoa.
     *
     * @param raw mã do người dùng nhập
     * @return mã đã chuẩn hoá, null nếu rỗng
     */
    @Nullable
    public static String normalizeCode(@Nullable String raw) {
        if (raw == null) {
            return null;
        }
        String code = raw.trim().toUpperCase(Locale.US);
        return code.isEmpty() ? null : code;
    }

    /**
     * Đổi giá trị thời gian của Firestore (Timestamp hoặc Date) sang milli giây.
     *
     * @param value giá trị gốc
     * @return mốc thời gian, null nếu không đọc được
     */
    @Nullable
    public static Long toMillis(@Nullable Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Timestamp) {
            return ((Timestamp) value).toDate().getTime();
        }
        if (value instanceof Date) {
            return ((Date) value).getTime();
        }
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        return null;
    }

    /**
     * Kiểm tra voucher và tính số tiền giảm.
     *
     * <p>
     * Thứ tự kiểm tra có chủ đích: các điều kiện không lộ thông tin (tồn tại,
     * còn hiệu lực) chạy trước, rồi mới đến các điều kiện nói rõ lý do. Giữ
     * nguyên đúng 9 bước như bản Node.
     * </p>
     *
     * @param voucher dữ liệu document vouchers/{code}, null nếu không có
     * @param lines các dòng hàng đã tra giá
     * @param subtotalVnd tổng tiền hàng của cả đơn
     * @param userRedeemedCount số lần user này đã dùng mã
     * @param userOrderCount tổng số đơn user này đã đặt
     * @param nowMs mốc thời gian hiện tại
     * @return kết quả kiểm tra kèm số tiền giảm
     */
    @NonNull
    public static VoucherResult evaluateVoucher(@Nullable Map<String, Object> voucher,
                                                @NonNull List<Line> lines,
                                                long subtotalVnd,
                                                long userRedeemedCount,
                                                long userOrderCount,
                                                long nowMs) {
        // 1. Tồn tại
        if (voucher == null) {
            return reject(REASON_NOT_FOUND);
        }

        // 2. Còn bật
        if (Boolean.FALSE.equals(voucher.get("isActive"))) {
            return reject(REASON_INACTIVE);
        }

        // 3. Đã tới ngày bắt đầu chưa
        Long startAt = toMillis(voucher.get("startAt"));
        if (startAt != null && nowMs < startAt) {
            return reject(REASON_NOT_STARTED);
        }

        // 4. Còn hạn không
        Long endAt = toMillis(voucher.get("endAt"));
        if (endAt != null && nowMs > endAt) {
            return reject(REASON_EXPIRED);
        }

        // 5. Còn lượt tổng không
        Long usageLimit = OrderCore.readLongOrNull(voucher, "usageLimit");
        Long usedCountRaw = OrderCore.readLongOrNull(voucher, "usedCount");
        long usedCount = usedCountRaw != null ? usedCountRaw : 0L;
        if (usageLimit != null && usageLimit > 0 && usedCount >= usageLimit) {
            return reject(REASON_USAGE_LIMIT_REACHED);
        }

        // 6. User còn lượt không
        Long perUserLimit = OrderCore.readLongOrNull(voucher, "perUserLimit");
        if (perUserLimit != null && perUserLimit > 0 && userRedeemedCount >= perUserLimit) {
            return reject(REASON_USER_LIMIT_REACHED);
        }

        // 7. Chỉ dành cho đơn đầu tiên
        if (Boolean.TRUE.equals(voucher.get("firstOrderOnly")) && userOrderCount > 0) {
            return reject(REASON_NOT_FIRST_ORDER);
        }

        // 8. Ngành hàng có khớp không
        long eligibleSubtotalVnd = calcEligibleSubtotalVnd(voucher, lines);
        if (eligibleSubtotalVnd <= 0) {
            return reject(REASON_CATEGORY_MISMATCH);
        }

        // 9. Đạt giá trị đơn tối thiểu chưa
        // Đối chiếu với tổng tiền CẢ ĐƠN, không phải chỉ phần được áp mã
        Long minOrder = OrderCore.readLongOrNull(voucher, "minOrderVnd");
        long minOrderVnd = minOrder != null ? minOrder : 0L;
        if (subtotalVnd < minOrderVnd) {
            return reject(REASON_MIN_ORDER_NOT_MET);
        }

        return new VoucherResult(true, null, "Đã áp dụng mã giảm giá.",
                calcDiscountVnd(voucher, eligibleSubtotalVnd));
    }

    /**
     * Tính số tiền được giảm theo loại voucher.
     *
     * <p>
     * PERCENT: giảm theo phần trăm, chặn trần bởi {@code maxDiscountVnd} nếu có.
     * FIXED: giảm số tiền cố định, không bao giờ vượt quá tổng tiền hàng.
     * </p>
     *
     * @param voucher dữ liệu voucher
     * @param eligibleSubtotalVnd tổng tiền phần hàng được áp mã
     * @return số tiền giảm, đơn vị đồng
     */
    public static long calcDiscountVnd(@NonNull Map<String, Object> voucher,
                                       long eligibleSubtotalVnd) {
        long discount;

        if ("PERCENT".equals(voucher.get("type"))) {
            Object rawValue = voucher.get("value");
            double percent = rawValue instanceof Number ? ((Number) rawValue).doubleValue() : 0d;
            discount = Math.round(eligibleSubtotalVnd * percent / 100d);

            Long maxDiscount = OrderCore.readLongOrNull(voucher, "maxDiscountVnd");
            if (maxDiscount != null && maxDiscount > 0) {
                discount = Math.min(discount, maxDiscount);
            }
        } else {
            // FIXED
            Long value = OrderCore.readLongOrNull(voucher, "value");
            discount = value != null ? value : 0L;
        }

        // Không bao giờ giảm quá số tiền hàng được áp mã
        return Math.max(0L, Math.min(discount, eligibleSubtotalVnd));
    }

    /**
     * Tính tổng tiền của phần hàng được áp voucher.
     *
     * <p>
     * {@code applicableCategories} rỗng nghĩa là áp dụng cho tất cả.
     * </p>
     *
     * @param voucher dữ liệu voucher
     * @param lines các dòng hàng
     * @return tổng tiền phần được áp mã
     */
    public static long calcEligibleSubtotalVnd(@NonNull Map<String, Object> voucher,
                                               @NonNull List<Line> lines) {
        Object raw = voucher.get("applicableCategories");
        List<?> categories = raw instanceof List ? (List<?>) raw : new ArrayList<>();

        long sum = 0L;

        if (categories.isEmpty()) {
            for (Line line : lines) {
                sum += line.getLineTotalVnd();
            }
            return sum;
        }

        Set<String> allowed = new HashSet<>();
        for (Object category : categories) {
            allowed.add(String.valueOf(category).trim().toLowerCase(Locale.US));
        }

        for (Line line : lines) {
            String category = line.getCategoryName() != null
                    ? line.getCategoryName().trim().toLowerCase(Locale.US)
                    : "";
            if (allowed.contains(category)) {
                sum += line.getLineTotalVnd();
            }
        }
        return sum;
    }

    /**
     * Kiểm tra rate limit chống dò mã.
     *
     * @param count số lần đã thử trong cửa sổ hiện tại
     * @param windowStartMs mốc bắt đầu cửa sổ
     * @param nowMs mốc thời gian hiện tại
     * @return true nếu còn được thử
     */
    public static boolean isWithinRateLimit(int count, long windowStartMs, long nowMs) {
        // Hết cửa sổ thì bắt đầu đếm lại từ đầu
        if (nowMs - windowStartMs >= RATE_LIMIT_WINDOW_MS) {
            return true;
        }
        return count < RATE_LIMIT_MAX_ATTEMPTS;
    }

    /** Dựng kết quả từ chối kèm mã lý do để log. */
    private static VoucherResult reject(String reason) {
        String message = USER_MESSAGE.containsKey(reason)
                ? USER_MESSAGE.get(reason)
                : USER_MESSAGE.get(REASON_NOT_FOUND);
        return new VoucherResult(false, reason, message, 0L);
    }
}
