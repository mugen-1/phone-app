package com.example.phoneshopapp.data.order;

import android.content.Context;

import androidx.annotation.NonNull;

import com.example.phoneshopapp.BuildConfig;

/**
 * Chọn bản cài đặt {@link OrderService} theo cờ build.
 *
 * <p>
 * Cờ {@code BuildConfig.USE_CLOUD_FUNCTIONS} khai trong {@code app/build.gradle}:
 * </p>
 * <ul>
 *   <li>{@code false} (mặc định) → {@link LocalOrderService}: app chạy độc lập,
 *       không cần laptop bật emulator, đặt hàng được trên điện thoại thật.</li>
 *   <li>{@code true} → {@link FunctionsOrderService}: cần Blaze plan và đã deploy
 *       functions, hoặc đang chạy emulator ở máy.</li>
 * </ul>
 *
 * <p>
 * Màn hình CHỈ được lấy service qua đây, không tự {@code new} bản nào.
 * </p>
 */
public final class OrderServiceProvider {

    private static volatile OrderService instance;

    private OrderServiceProvider() {
        // Lớp tiện ích, không cho khởi tạo
    }

    /**
     * @param context context bất kỳ, chỉ dùng application context bên trong
     * @return bản cài đặt đang bật
     */
    @NonNull
    public static OrderService get(@NonNull Context context) {
        OrderService local = instance;
        if (local == null) {
            synchronized (OrderServiceProvider.class) {
                local = instance;
                if (local == null) {
                    local = BuildConfig.USE_CLOUD_FUNCTIONS
                            ? new FunctionsOrderService()
                            : new LocalOrderService(context);
                    instance = local;
                }
            }
        }
        return local;
    }
}
