package com.example.phoneshopapp.utils;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatDelegate;

import com.example.phoneshopapp.R;

/**
 * Chế độ sáng / tối của app.
 *
 * <p>
 * Lựa chọn lưu trong {@link PreferencesManager} chứ không chỉ nằm trong bộ nhớ:
 * {@code AppCompatDelegate} quên sạch sau khi tiến trình bị hệ thống thu hồi, và
 * người dùng mở lại app thấy chế độ tự nhảy về mặc định.
 * </p>
 *
 * <p>
 * Gọi {@link #applySaved(Context)} trong {@code Application.onCreate()} — đặt
 * muộn hơn, ví dụ trong Activity, thì màn hình đầu tiên đã vẽ xong bằng chế độ cũ
 * rồi mới nháy sang chế độ đúng.
 * </p>
 */
public final class ThemeManager {

    /** Luôn nền sáng, bất kể cài đặt hệ thống. */
    public static final String MODE_LIGHT = "light";

    /** Luôn nền tối. */
    public static final String MODE_DARK = "dark";

    /** Đi theo cài đặt của hệ thống. Đây là mặc định. */
    public static final String MODE_AUTO = "auto";

    /** Thứ tự này khớp với thứ tự các mục trong hộp thoại chọn chế độ. */
    public static final String[] MODES = {MODE_LIGHT, MODE_DARK, MODE_AUTO};

    private ThemeManager() {
        // Lớp tiện ích, không cho khởi tạo
    }

    /** Áp dụng chế độ đã lưu. Gọi càng sớm càng tốt trong vòng đời app. */
    public static void applySaved(@NonNull Context context) {
        apply(PreferencesManager.getInstance(context).getThemeMode());
    }

    /**
     * Đổi chế độ và lưu lại.
     *
     * <p>
     * {@code setDefaultNightMode} tự dựng lại các Activity đang mở, nên màn hình
     * đổi ngay mà không cần khởi động lại app.
     * </p>
     */
    public static void setMode(@NonNull Context context, @NonNull String mode) {
        PreferencesManager.getInstance(context).setThemeMode(mode);
        apply(mode);
    }

    private static void apply(@Nullable String mode) {
        AppCompatDelegate.setDefaultNightMode(nightModeOf(mode));
    }

    /** Đổi tên chế độ của app thành hằng số của AppCompat. */
    public static int nightModeOf(@Nullable String mode) {
        if (MODE_LIGHT.equals(mode)) {
            return AppCompatDelegate.MODE_NIGHT_NO;
        }
        if (MODE_DARK.equals(mode)) {
            return AppCompatDelegate.MODE_NIGHT_YES;
        }
        // Giá trị lạ hoặc chưa đặt đều rơi về đi theo hệ thống
        return AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
    }

    /** Vị trí của chế độ trong {@link #MODES}, dùng để tích sẵn mục đang chọn. */
    public static int indexOf(@Nullable String mode) {
        for (int i = 0; i < MODES.length; i++) {
            if (MODES[i].equals(mode)) {
                return i;
            }
        }
        return MODES.length - 1; // auto
    }

    /** Tên hiển thị của chế độ đang chọn. */
    @StringRes
    public static int labelOf(@Nullable String mode) {
        if (MODE_LIGHT.equals(mode)) {
            return R.string.theme_mode_light;
        }
        if (MODE_DARK.equals(mode)) {
            return R.string.theme_mode_dark;
        }
        return R.string.theme_mode_auto;
    }

    /** Tên hiển thị của chế độ đang lưu. */
    @StringRes
    public static int savedLabel(@NonNull Context context) {
        return labelOf(PreferencesManager.getInstance(context).getThemeMode());
    }
}
