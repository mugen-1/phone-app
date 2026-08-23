package com.example.phoneshopapp.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.phoneshopapp.models.PaymentMethod;
import com.example.phoneshopapp.models.PaymentStatus;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Canh những bước chuyển trạng thái thanh toán nào được phép.
 *
 * <p>
 * Không có lớp này thì mỗi chỗ trong app tự {@code setStatus()} theo ý mình, và
 * chỉ cần một nhánh code sai là đơn nhảy thẳng từ {@code FAILED} sang {@code PAID}
 * — tức shop ghi nhận đã thu tiền cho một giao dịch chưa từng thành công. Mọi
 * đường đổi trạng thái thanh toán phải hỏi {@link #canTransition} trước.
 * </p>
 *
 * <p>
 * Bảng dưới đây là nguồn sự thật duy nhất; sơ đồ trong {@link PaymentStatus} chỉ
 * là bản vẽ lại cho dễ đọc.
 * </p>
 */
public final class PaymentStateMachine {

    /** Trạng thái nào đi tiếp được sang những trạng thái nào. */
    private static final Map<PaymentStatus, Set<PaymentStatus>> ALLOWED;

    static {
        Map<PaymentStatus, Set<PaymentStatus>> map = new EnumMap<>(PaymentStatus.class);

        // Chưa trả: bắt đầu chuyển khoản, hoặc thu tiền mặt khi giao (COD đi
        // thẳng sang PAID vì không qua bước cổng nào), hoặc huỷ đơn.
        map.put(PaymentStatus.UNPAID, EnumSet.of(
                PaymentStatus.PENDING,
                PaymentStatus.PAID,
                PaymentStatus.CANCELLED));

        // Đang chờ admin đối chiếu sao kê.
        map.put(PaymentStatus.PENDING, EnumSet.of(
                PaymentStatus.PAID,
                PaymentStatus.FAILED,
                PaymentStatus.CANCELLED));

        // Đã thu tiền. Chỉ còn đường hoàn lại.
        map.put(PaymentStatus.PAID, EnumSet.of(
                PaymentStatus.REFUND_PENDING));

        // Hỏng thì phải trả lại từ đầu, mỗi lần thử là một bản ghi giao dịch mới.
        // KHÔNG cho đi thẳng sang PAID.
        map.put(PaymentStatus.FAILED, EnumSet.of(
                PaymentStatus.PENDING,
                PaymentStatus.CANCELLED));

        // Admin hoàn xong, hoặc từ chối yêu cầu hoàn và trả đơn về đã thanh toán.
        map.put(PaymentStatus.REFUND_PENDING, EnumSet.of(
                PaymentStatus.REFUNDED,
                PaymentStatus.PAID));

        // Hai trạng thái cuối, không đi đâu được nữa.
        map.put(PaymentStatus.CANCELLED, EnumSet.noneOf(PaymentStatus.class));
        map.put(PaymentStatus.REFUNDED, EnumSet.noneOf(PaymentStatus.class));

        ALLOWED = Collections.unmodifiableMap(map);
    }

    private PaymentStateMachine() {
        // Lớp tiện ích, không cho khởi tạo
    }

    /**
     * Bước chuyển này có hợp lệ với cách thanh toán đang dùng không.
     *
     * <p>
     * Bảng trình tự ở trên KHÔNG biết gì về {@link PaymentMethod}, nên nó cho
     * {@code UNPAID → PAID} với mọi cách trả. Nhánh đó chỉ đúng cho COD: shipper
     * thu tiền mặt, không có bước cổng nào ở giữa. Với chuyển khoản hay ví mô
     * phỏng mà đi tắt như vậy là <b>bỏ qua toàn bộ khâu đối chiếu sao kê</b> —
     * đơn tự nhận đã thu tiền mà admin chưa hề xác nhận.
     * </p>
     *
     * <p>
     * Vì thế mọi đường ghi trạng thái thanh toán phải gọi bản có
     * {@link PaymentMethod} này, chứ không phải bản hai tham số.
     * </p>
     *
     * @param method cách thanh toán của đơn, null coi như không hợp lệ
     * @param from   trạng thái đang có
     * @param to     trạng thái muốn chuyển sang
     */
    public static boolean canTransition(@Nullable PaymentMethod method,
                                        @Nullable PaymentStatus from,
                                        @Nullable PaymentStatus to) {
        if (method == null || !canTransition(from, to)) {
            return false;
        }

        // Đi tắt bỏ qua PENDING: chỉ COD được phép
        if (from == PaymentStatus.UNPAID && to == PaymentStatus.PAID) {
            return method == PaymentMethod.COD;
        }

        return true;
    }

    /**
     * Có được phép chuyển từ trạng thái này sang trạng thái kia không.
     *
     * <p>
     * Chuyển sang chính nó bị coi là KHÔNG hợp lệ. Ghi đè một trạng thái bằng
     * đúng nó thường là dấu hiệu code chạy hai lần — chặn ở đây thì lỗi lộ ra
     * ngay thay vì âm thầm tạo hai bản ghi giao dịch trùng nhau.
     * </p>
     *
     * @param from trạng thái đang có, null coi như không hợp lệ
     * @param to   trạng thái muốn chuyển sang, null coi như không hợp lệ
     */
    public static boolean canTransition(@Nullable PaymentStatus from, @Nullable PaymentStatus to) {
        if (from == null || to == null) {
            return false;
        }

        Set<PaymentStatus> targets = ALLOWED.get(from);
        return targets != null && targets.contains(to);
    }

    /**
     * Các trạng thái đi tiếp được từ một trạng thái. Dùng để dựng menu cho admin.
     *
     * @return tập chỉ đọc, rỗng nếu đây là trạng thái cuối
     */
    @NonNull
    public static Set<PaymentStatus> allowedTargets(@Nullable PaymentStatus from) {
        if (from == null) {
            return Collections.emptySet();
        }

        Set<PaymentStatus> targets = ALLOWED.get(from);
        return targets == null ? Collections.emptySet() : Collections.unmodifiableSet(targets);
    }

    /**
     * Trạng thái đã chốt hẳn, không đổi được nữa.
     *
     * @return true với {@code CANCELLED} và {@code REFUNDED}
     */
    public static boolean isTerminal(@Nullable PaymentStatus status) {
        return allowedTargets(status).isEmpty() && status != null;
    }

    /**
     * Ném lỗi nếu bước chuyển không hợp lệ.
     *
     * <p>
     * Dùng ở tầng ghi dữ liệu, nơi mà đi tiếp với trạng thái sai còn tệ hơn là
     * dừng lại — sai ở đây nghĩa là sổ sách thu chi ghi nhầm.
     * </p>
     *
     * @throws IllegalStateException khi không được phép chuyển
     */
    public static void requireTransition(@Nullable PaymentMethod method,
                                         @Nullable PaymentStatus from,
                                         @Nullable PaymentStatus to) {
        if (!canTransition(method, from, to)) {
            throw new IllegalStateException("Khong the chuyen trang thai thanh toan tu "
                    + (from == null ? "null" : from.name())
                    + " sang "
                    + (to == null ? "null" : to.name())
                    + " voi cach thanh toan "
                    + (method == null ? "null" : method.name()));
        }
    }

    /**
     * Bản chỉ kiểm tra trình tự, KHÔNG kiểm cách thanh toán.
     *
     * <p>
     * Chỉ dùng cho những chỗ thật sự không biết {@link PaymentMethod} là gì.
     * Đường ghi dữ liệu phải dùng bản có method ở trên.
     * </p>
     *
     * @throws IllegalStateException khi không được phép chuyển
     */
    public static void requireTransition(@Nullable PaymentStatus from, @Nullable PaymentStatus to) {
        if (!canTransition(from, to)) {
            // Dùng name() chứ không để enum tự nối chuỗi: toString() đã bị ghi đè
            // thành tên tiếng Việt cho người dùng đọc, còn log lỗi thì cần đúng
            // tên hằng số để tra ngược ra code.
            throw new IllegalStateException("Khong the chuyen trang thai thanh toan tu "
                    + (from == null ? "null" : from.name())
                    + " sang "
                    + (to == null ? "null" : to.name()));
        }
    }
}
