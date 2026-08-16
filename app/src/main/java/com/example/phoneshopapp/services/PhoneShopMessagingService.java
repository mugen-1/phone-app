package com.example.phoneshopapp.services;

import android.util.Log;

import androidx.annotation.NonNull;

import com.example.phoneshopapp.data.notification.FcmTokenRepository;
import com.example.phoneshopapp.utils.NotificationHelper;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Map;

/**
 * Nhận thông báo đẩy từ Firebase Cloud Messaging.
 *
 * <p>
 * FCM miễn phí không giới hạn trên Spark plan. Phần cần trả phí là <b>gửi tự
 * động từ server</b> — project không dùng, thay bằng theo dõi tại máy ở phase
 * 4.2. Service này vẫn cần để nhận thông báo gửi tay từ Firebase Console.
 * </p>
 */
public class PhoneShopMessagingService extends FirebaseMessagingService {

    private static final String TAG = "PhoneShopMessaging";

    /** Khoá trong data payload dùng để deep link vào màn chi tiết đơn. */
    private static final String KEY_ORDER_ID = "orderId";

    @Override
    public void onNewToken(@NonNull String token) {
        super.onNewToken(token);
        Log.d(TAG, "Nhan FCM token moi");

        FcmTokenRepository.saveToken(token);
    }

    @Override
    public void onMessageReceived(@NonNull RemoteMessage message) {
        super.onMessageReceived(message);

        Map<String, String> data = message.getData();
        String orderId = data.get(KEY_ORDER_ID);

        String title = null;
        String body = null;

        // Thông báo gửi từ Console có phần notification; gửi kiểu data-only thì không
        if (message.getNotification() != null) {
            title = message.getNotification().getTitle();
            body = message.getNotification().getBody();
        }

        if (title == null) {
            title = data.get("title");
        }
        if (body == null) {
            body = data.get("body");
        }

        if (title == null && body == null) {
            Log.w(TAG, "Bo qua message khong co noi dung hien thi");
            return;
        }

        NotificationHelper.showOrderNotification(
                this,
                orderId,
                title != null ? title : getString(com.example.phoneshopapp.R.string.app_name),
                body != null ? body : "");
    }
}
