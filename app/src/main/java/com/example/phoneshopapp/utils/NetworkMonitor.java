package com.example.phoneshopapp.utils;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Theo dõi máy có mạng hay không.
 *
 * <p>
 * Cần vì Firestore đã bật lưu trữ ngoại tuyến: mất mạng thì query vẫn trả về dữ
 * liệu từ bộ nhớ đệm chứ không ném lỗi, nên màn hình không có cách nào tự biết
 * số liệu đang cũ. Không báo gì thì người dùng tưởng shop hết hàng, trong khi
 * thực ra là điện thoại đang rớt sóng.
 * </p>
 *
 * <p>
 * Dùng {@code registerNetworkCallback} chứ không hỏi một lần lúc mở màn: mạng
 * rớt giữa chừng là chuyện thường, hỏi một lần thì banner không bao giờ hiện.
 * Callback bắn về trên luồng nền nên mọi thông báo đều được đẩy qua handler của
 * luồng chính.
 * </p>
 */
public final class NetworkMonitor {

    /** Nhận trạng thái mạng mỗi khi đổi, luôn trên luồng chính. */
    public interface Listener {
        void onConnectivityChanged(boolean online);
    }

    private final ConnectivityManager connectivityManager;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Nullable
    private ConnectivityManager.NetworkCallback callback;

    public NetworkMonitor(@NonNull Context context) {
        this.connectivityManager = (ConnectivityManager)
                context.getApplicationContext().getSystemService(Context.CONNECTIVITY_SERVICE);
    }

    /** Hiện tại có đường ra Internet không. */
    public boolean isOnline() {
        if (connectivityManager == null) {
            // Không lấy được dịch vụ hệ thống thì coi như có mạng: thà bỏ lỡ
            // banner còn hơn dán một cảnh báo sai lên màn hình đang chạy tốt
            return true;
        }

        Network network = connectivityManager.getActiveNetwork();
        if (network == null) {
            return false;
        }

        NetworkCapabilities capabilities = connectivityManager.getNetworkCapabilities(network);
        return capabilities != null
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    /**
     * Bắt đầu theo dõi. Bắn ngay trạng thái hiện tại rồi bắn tiếp mỗi lần đổi.
     *
     * <p>
     * <b>Bắt buộc</b> gọi {@link #stop()} trong {@code onDestroyView()} — callback
     * còn đăng ký là hệ thống còn giữ tham chiếu tới màn hình đã huỷ.
     * </p>
     */
    public void start(@NonNull Listener listener) {
        if (connectivityManager == null || callback != null) {
            return;
        }

        listener.onConnectivityChanged(isOnline());

        callback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(@NonNull Network network) {
                mainHandler.post(() -> listener.onConnectivityChanged(true));
            }

            @Override
            public void onLost(@NonNull Network network) {
                // Hỏi lại thay vì báo cứng false: rớt Wi-Fi mà còn 4G thì vẫn online
                mainHandler.post(() -> listener.onConnectivityChanged(isOnline()));
            }
        };

        NetworkRequest request = new NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build();
        connectivityManager.registerNetworkCallback(request, callback);
    }

    /** Ngừng theo dõi, gọi trong onDestroyView. */
    public void stop() {
        if (connectivityManager == null || callback == null) {
            return;
        }

        try {
            connectivityManager.unregisterNetworkCallback(callback);
        } catch (IllegalArgumentException ignored) {
            // Đã gỡ rồi thì thôi, không cần làm gì
        }
        callback = null;
    }
}
