package com.example.phoneshopapp;

import android.app.Application;
import android.util.Log;
import com.example.phoneshopapp.utils.NotificationHelper;
import com.example.phoneshopapp.utils.ThemeManager;
import com.example.phoneshopapp.workers.OrderStatusWorker;
import com.google.firebase.FirebaseApp;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreSettings;

/**
 * Application class để khởi tạo Firebase và các services cần thiết
 */
public class PhoneShopApplication extends Application {
    private static final String TAG = "PhoneShopApplication";

    @Override
    public void onCreate() {
        super.onCreate();
        
        Log.d(TAG, "Application onCreate started");

        // Đặt trước mọi thứ khác: Activity đầu tiên phải được vẽ bằng đúng chế độ
        // người dùng đã chọn, chứ không vẽ bằng mặc định rồi nháy sang chế độ kia.
        ThemeManager.applySaved(this);

        try {
            // Initialize Firebase
            FirebaseApp.initializeApp(this);
            Log.d(TAG, "Firebase initialized successfully");
            
            // Configure Firestore settings
            FirebaseFirestore firestore = FirebaseFirestore.getInstance();
            FirebaseFirestoreSettings settings = new FirebaseFirestoreSettings.Builder()
                .setPersistenceEnabled(true)
                .build();
            firestore.setFirestoreSettings(settings);
            
            Log.d(TAG, "Firestore configured successfully");

            // Tạo sẵn kênh thông báo, phải có trước khi bắn notification đầu tiên
            NotificationHelper.createChannels(this);
            Log.d(TAG, "Notification channels created");

            // Theo dõi đơn hàng chạy nền, thay cho Firestore trigger (cần Blaze)
            OrderStatusWorker.schedule(this);
            Log.d(TAG, "Order status worker scheduled");

        } catch (Exception e) {
            Log.e(TAG, "Failed to initialize Firebase", e);
        }
        
        Log.d(TAG, "Application onCreate completed");
    }
}
