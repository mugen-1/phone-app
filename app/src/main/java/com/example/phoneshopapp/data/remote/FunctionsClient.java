package com.example.phoneshopapp.data.remote;

import com.example.phoneshopapp.BuildConfig;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.gms.tasks.Task;
import com.google.firebase.functions.FirebaseFunctions;
import com.google.firebase.functions.FirebaseFunctionsException;

import java.util.HashMap;
import java.util.Map;

/**
 * Lớp bọc mỏng quanh {@link FirebaseFunctions} để gọi callable function.
 *
 * <p>
 * Hai việc lớp này làm: cố định region của Functions cho khớp với khai báo
 * {@code setGlobalOptions} bên {@code functions/index.js}, và dịch mã lỗi của
 * Firebase sang thông báo tiếng Việt hiển thị được cho người dùng.
 * </p>
 *
 * <p>
 * Region phải khớp hai đầu. Nếu server đặt {@code asia-southeast1} mà client gọi
 * region mặc định {@code us-central1} thì mọi lời gọi đều trả về NOT_FOUND.
 * </p>
 */
public final class FunctionsClient {

    /** Region phải khớp với setGlobalOptions trong functions/index.js. */
    private static final String REGION = "asia-southeast1";

    /**
     * Bật khi chạy Cloud Functions bằng emulator ở máy thay vì deploy lên cloud.
     *
     * <p>
     * Đặt {@code true} cho lộ trình miễn phí: Functions chạy local, không cần
     * Blaze plan. Đặt {@code false} sau khi đã deploy functions lên cloud.
     * Xem CHAY-VA-DEPLOY.md.
     * </p>
     */
    private static final boolean USE_LOCAL_EMULATOR = true;

    /**
     * Host của máy chạy emulator, nhìn từ thiết bị Android.
     *
     * <p>
     * {@code 10.0.2.2} là địa chỉ cố định trỏ về máy tính khi chạy trên Android
     * emulator — không phụ thuộc WiFi. Nếu test trên điện thoại thật, đổi thành
     * IP LAN của máy tính (chạy {@code ipconfig} để xem).
     * </p>
     */
    private static final String EMULATOR_HOST = "10.0.2.2";

    /**
     * IP LAN của máy chạy emulator, dùng khi test trên ĐIỆN THOẠI THẬT.
     *
     * <p>
     * {@code 10.0.2.2} ở trên là loopback riêng của Android Emulator — trên máy
     * thật địa chỉ đó không tồn tại nên mọi lời gọi sẽ treo rồi timeout. Muốn
     * test bằng điện thoại thật thì chạy {@code ipconfig} lấy IP LAN của laptop
     * (dạng {@code 192.168.1.x}) và điền vào đây, đồng thời cho emulator lắng
     * nghe mọi interface: {@code firebase emulators:start --host 0.0.0.0}.
     * </p>
     *
     * <p>
     * Để trống thì dùng {@link #EMULATOR_HOST}. Chỉ có tác dụng ở bản debug.
     * </p>
     */
    private static final String EMULATOR_HOST_LAN = "";

    private static final int EMULATOR_PORT = 5001;

    private static FunctionsClient instance;

    private final FirebaseFunctions functions;

    private FunctionsClient() {
        this.functions = FirebaseFunctions.getInstance(REGION);

        // Chặn hai lớp: bản release không bao giờ trỏ về emulator, kể cả khi
        // quên đặt lại cờ ở trên
        if (USE_LOCAL_EMULATOR && BuildConfig.DEBUG) {
            // Điền EMULATOR_HOST_LAN thì ưu tiên dùng nó (điện thoại thật),
            // để trống thì dùng loopback của AVD
            String host = EMULATOR_HOST_LAN.isEmpty() ? EMULATOR_HOST : EMULATOR_HOST_LAN;
            this.functions.useEmulator(host, EMULATOR_PORT);
        }
    }

    public static synchronized FunctionsClient getInstance() {
        if (instance == null) {
            instance = new FunctionsClient();
        }
        return instance;
    }

    /**
     * Gọi một callable function không có tham số đầu vào.
     *
     * @param name tên function, khớp với tên export bên index.js
     * @return Task chứa dữ liệu trả về, thường là {@code Map<String, Object>}
     */
    public Task<Object> call(@NonNull String name) {
        return call(name, new HashMap<>());
    }

    /**
     * Gọi một callable function kèm tham số đầu vào.
     *
     * @param name tên function, khớp với tên export bên index.js
     * @param data tham số truyền lên, có thể rỗng nhưng không nên null
     * @return Task chứa dữ liệu trả về, thường là {@code Map<String, Object>}
     */
    public Task<Object> call(@NonNull String name, @Nullable Map<String, Object> data) {
        return functions
                .getHttpsCallable(name)
                .call(data == null ? new HashMap<>() : data)
                .continueWith(task -> task.getResult().getData());
    }

    /**
     * Dịch lỗi trả về từ Cloud Functions sang thông báo tiếng Việt.
     *
     * <p>
     * Chỉ dùng cho phần hiển thị. Mã lỗi gốc vẫn nên được ghi log để tra cứu khi
     * có sự cố — thông báo cho người dùng cố tình không lộ chi tiết kỹ thuật.
     * </p>
     *
     * @param e ngoại lệ bắt được từ Task thất bại
     * @return thông báo tiếng Việt hiển thị được cho người dùng
     */
    public static String toVietnameseMessage(@Nullable Exception e) {
        if (e == null) {
            return "Đã xảy ra lỗi không xác định. Vui lòng thử lại.";
        }

        if (!(e instanceof FirebaseFunctionsException)) {
            return "Không thể kết nối đến máy chủ. Vui lòng kiểm tra mạng và thử lại.";
        }

        FirebaseFunctionsException.Code code = ((FirebaseFunctionsException) e).getCode();
        switch (code) {
            case UNAUTHENTICATED:
                return "Bạn cần đăng nhập để thực hiện thao tác này.";
            case PERMISSION_DENIED:
                return "Bạn không có quyền thực hiện thao tác này.";
            case INVALID_ARGUMENT:
                return "Thông tin gửi lên không hợp lệ. Vui lòng kiểm tra lại.";
            case FAILED_PRECONDITION:
                return "Không thể thực hiện lúc này. Vui lòng kiểm tra lại thông tin đơn hàng.";
            case NOT_FOUND:
                return "Không tìm thấy dữ liệu yêu cầu.";
            case ALREADY_EXISTS:
                return "Dữ liệu đã tồn tại.";
            case RESOURCE_EXHAUSTED:
                return "Bạn đã thao tác quá nhiều lần. Vui lòng thử lại sau ít phút.";
            case DEADLINE_EXCEEDED:
                return "Máy chủ phản hồi quá lâu. Vui lòng thử lại.";
            case UNAVAILABLE:
                return "Máy chủ đang bận. Vui lòng thử lại sau ít phút.";
            case CANCELLED:
                return "Thao tác đã bị huỷ.";
            case INTERNAL:
            case UNKNOWN:
            default:
                return "Máy chủ gặp sự cố. Vui lòng thử lại sau.";
        }
    }
}
