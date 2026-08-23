package com.example.phoneshopapp.utils;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.app.TaskStackBuilder;
import androidx.core.content.ContextCompat;

import com.example.phoneshopapp.OrderDetailActivity;
import com.example.phoneshopapp.R;

/**
 * Nơi duy nhất dựng và bắn notification của app.
 *
 * <p>
 * Cả {@code PhoneShopMessagingService} (thông báo đẩy từ Firebase) lẫn
 * {@code OrderStatusWorker} ở phase 4.2 (theo dõi đơn tại máy) đều gọi vào đây,
 * nên nội dung và hành vi thông báo chỉ có một chỗ để sửa.
 * </p>
 */
public final class NotificationHelper {

    private static final String TAG = "NotificationHelper";

    /** Trạng thái đơn hàng — mức quan trọng cao, hiện ngay trên màn hình. */
    public static final String CHANNEL_ORDERS = "orders";

    /** Khuyến mãi — mức bình thường. */
    public static final String CHANNEL_PROMOTIONS = "promotions";

    /** Thông báo hệ thống — mức thấp, không phát âm thanh. */
    public static final String CHANNEL_SYSTEM = "system";

    private NotificationHelper() {
        // Lớp tiện ích, không cho khởi tạo
    }

    /**
     * Tạo ba kênh thông báo. Gọi một lần trong {@code Application.onCreate()}.
     *
     * <p>
     * Tạo lại kênh đã tồn tại là thao tác không gây hại — Android bỏ qua, và
     * người dùng vẫn giữ được tuỳ chỉnh riêng của họ cho từng kênh.
     * </p>
     */
    public static void createChannels(@NonNull Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }

        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }

        manager.createNotificationChannel(buildChannel(context,
                CHANNEL_ORDERS,
                R.string.channel_orders_name,
                R.string.channel_orders_desc,
                NotificationManager.IMPORTANCE_HIGH));

        manager.createNotificationChannel(buildChannel(context,
                CHANNEL_PROMOTIONS,
                R.string.channel_promotions_name,
                R.string.channel_promotions_desc,
                NotificationManager.IMPORTANCE_DEFAULT));

        manager.createNotificationChannel(buildChannel(context,
                CHANNEL_SYSTEM,
                R.string.channel_system_name,
                R.string.channel_system_desc,
                NotificationManager.IMPORTANCE_LOW));
    }

    private static NotificationChannel buildChannel(Context context, String id,
                                                    int nameRes, int descRes, int importance) {
        NotificationChannel channel = new NotificationChannel(
                id, context.getString(nameRes), importance);
        channel.setDescription(context.getString(descRes));
        return channel;
    }

    /**
     * Bắn một thông báo liên quan đơn hàng, bấm vào mở thẳng màn chi tiết đơn.
     *
     * @param context context bất kỳ
     * @param orderId mã đơn để deep link, null thì bấm vào không đi đâu
     * @param title   tiêu đề
     * @param body    nội dung
     */
    public static void showOrderNotification(@NonNull Context context,
                                             @Nullable String orderId,
                                             @NonNull String title,
                                             @NonNull String body) {
        PendingIntent contentIntent = null;

        if (orderId != null && !orderId.trim().isEmpty()) {
            Intent intent = new Intent(context, OrderDetailActivity.class);
            intent.putExtra("order_id", orderId);

            // Dựng sẵn ngăn xếp cha (khai bằng parentActivityName trong manifest)
            // thay vì mở một task trống: bấm Back từ thông báo sẽ lùi về danh sách
            // đơn trong app, chứ không thoát thẳng ra ngoài màn hình chính.
            contentIntent = TaskStackBuilder.create(context)
                    .addNextIntentWithParentStack(intent)
                    .getPendingIntent(
                            orderId.hashCode(),
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        }

        // Mỗi đơn một id riêng để thông báo của đơn này không đè lên đơn khác
        int notificationId = orderId != null ? Math.abs(orderId.hashCode()) : 0;

        show(context, CHANNEL_ORDERS, notificationId, title, body, contentIntent);
    }

    /**
     * Bắn một thông báo bất kỳ.
     *
     * @param context        context bất kỳ
     * @param channelId      một trong ba hằng số CHANNEL_* của lớp này
     * @param notificationId id để cập nhật hoặc thay thế thông báo cũ
     * @param title          tiêu đề
     * @param body           nội dung
     * @param contentIntent  hành động khi bấm, có thể null
     */
    public static void show(@NonNull Context context,
                            @NonNull String channelId,
                            int notificationId,
                            @NonNull String title,
                            @NonNull String body,
                            @Nullable PendingIntent contentIntent) {
        if (!hasNotificationPermission(context)) {
            // Chưa được cấp quyền thì bắn cũng không hiện, bỏ qua cho sạch log
            Log.d(TAG, "Bo qua notification vi chua co quyen POST_NOTIFICATIONS");
            return;
        }

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notifications_black_24dp)
                .setColor(ContextCompat.getColor(context, R.color.primary))
                .setContentTitle(title)
                .setContentText(body)
                // Nội dung dài vẫn đọc được khi người dùng kéo thông báo ra
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true);

        if (contentIntent != null) {
            builder.setContentIntent(contentIntent);
        }

        try {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build());
        } catch (SecurityException e) {
            // Người dùng có thể thu quyền ngay giữa lúc app đang chạy
            Log.w(TAG, "Khong ban duoc notification vi thieu quyen", e);
        }
    }

    /**
     * Đã được cấp quyền hiện thông báo chưa.
     *
     * <p>
     * Dưới Android 13 không có quyền này nên luôn coi là đã có; người dùng vẫn
     * tắt được thông báo trong Cài đặt hệ thống.
     * </p>
     */
    public static boolean hasNotificationPermission(@NonNull Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return true;
        }
        return ContextCompat.checkSelfPermission(context, "android.permission.POST_NOTIFICATIONS")
                == PackageManager.PERMISSION_GRANTED;
    }
}
