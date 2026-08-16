package com.example.phoneshopapp.utils;

import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.phoneshopapp.R;

/**
 * Xin quyền hiện thông báo đúng lúc.
 *
 * <p>
 * Cố tình KHÔNG hỏi ngay khi mở app. Hỏi ngay lúc vừa vào là lúc người dùng chưa
 * hiểu vì sao cần, tỷ lệ từ chối rất cao — mà Android chỉ cho hỏi hai lần rồi
 * khoá vĩnh viễn. Thời điểm hỏi là ngay sau khi đặt hàng thành công, khi giá trị
 * của thông báo đã rõ ràng.
 * </p>
 *
 * <p>
 * Bị từ chối đủ hai lần thì không hỏi nữa mà chỉ đưa lối vào Cài đặt hệ thống.
 * </p>
 */
public final class NotificationPermissionHelper {

    private static final String PERMISSION = "android.permission.POST_NOTIFICATIONS";

    /** Số lần bị từ chối trước khi chuyển sang gợi ý mở Cài đặt. */
    private static final int MAX_ASK_COUNT = 2;

    private NotificationPermissionHelper() {
        // Lớp tiện ích, không cho khởi tạo
    }

    /**
     * Hỏi quyền nếu còn hỏi được.
     *
     * @param activity activity đang hiển thị
     * @param launcher launcher đã đăng ký sẵn cho POST_NOTIFICATIONS
     */
    public static void requestIfNeeded(@NonNull AppCompatActivity activity,
                                       @NonNull ActivityResultLauncher<String> launcher) {
        // Dưới Android 13 không có quyền này, thông báo hiện luôn
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return;
        }

        if (NotificationHelper.hasNotificationPermission(activity)) {
            return;
        }

        PreferencesManager prefs = PreferencesManager.getInstance(activity);
        int askCount = prefs.getNotificationAskCount();

        if (askCount >= MAX_ASK_COUNT) {
            showSettingsDialog(activity);
            return;
        }

        // Giải thích trước khi bung hộp thoại hệ thống, để người dùng biết vì sao
        new AlertDialog.Builder(activity)
                .setTitle(R.string.notif_permission_title)
                .setMessage(R.string.notif_permission_message)
                .setPositiveButton(R.string.notif_permission_allow, (d, w) -> {
                    prefs.setNotificationAskCount(askCount + 1);
                    launcher.launch(PERMISSION);
                })
                .setNegativeButton(R.string.notif_permission_later, (d, w) ->
                        prefs.setNotificationAskCount(askCount + 1))
                .show();
    }

    /**
     * Từ chối quá số lần cho phép thì chỉ còn đường vào Cài đặt hệ thống.
     *
     * @param activity activity đang hiển thị
     */
    public static void showSettingsDialog(@NonNull AppCompatActivity activity) {
        new AlertDialog.Builder(activity)
                .setTitle(R.string.notif_permission_settings_title)
                .setMessage(R.string.notif_permission_settings_message)
                .setPositiveButton(R.string.notif_permission_open_settings, (d, w) ->
                        openAppSettings(activity))
                .setNegativeButton(R.string.notif_permission_later, null)
                .show();
    }

    /** Mở màn hình thông tin ứng dụng để người dùng tự bật quyền. */
    public static void openAppSettings(@NonNull AppCompatActivity activity) {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.fromParts("package", activity.getPackageName(), null));
        activity.startActivity(intent);
    }

    /**
     * Xử lý kết quả người dùng chọn ở hộp thoại hệ thống.
     *
     * @param activity activity đang hiển thị
     * @param granted  người dùng có đồng ý không
     * @param onGranted chạy khi được đồng ý, có thể null
     */
    public static void onPermissionResult(@NonNull AppCompatActivity activity,
                                          boolean granted,
                                          @Nullable Runnable onGranted) {
        if (granted && onGranted != null) {
            onGranted.run();
        }
    }
}
