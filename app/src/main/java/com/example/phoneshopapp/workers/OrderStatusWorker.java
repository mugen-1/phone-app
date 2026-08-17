package com.example.phoneshopapp.workers;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.example.phoneshopapp.data.notification.OrderStatusNotifier;
import com.example.phoneshopapp.data.notification.OrderStatusWatcher;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.concurrent.TimeUnit;

/**
 * Theo dõi trạng thái đơn hàng ngay trên máy, thay cho Firestore trigger.
 *
 * <p>
 * Roadmap gốc dùng {@code onDocumentUpdated} để gửi FCM khi admin đổi trạng thái
 * đơn. Trigger là Cloud Function, mà Cloud Functions bắt buộc Blaze plan — project
 * này giữ nguyên Spark nên không dùng được. Cách thay thế: chính thiết bị định kỳ
 * hỏi Firestore xem đơn của mình có gì mới không, rồi tự bắn local notification.
 * Người dùng nhìn thấy y hệt push thật.
 * </p>
 *
 * <p>
 * <b>Đánh đổi có chủ ý:</b> khi app đóng, thông báo có thể trễ tối đa 15 phút —
 * đó là chu kỳ ngắn nhất Android cho phép với công việc định kỳ, và hệ thống còn
 * được phép hoãn thêm nếu máy đang tiết kiệm pin. Đổi lại là không tốn một đồng
 * hạ tầng nào. Lúc app đang mở thì {@code OrderStatusWatcher} báo tức thì.
 * </p>
 */
public class OrderStatusWorker extends Worker {

    private static final String TAG = "OrderStatusWorker";

    /** Tên duy nhất, để đăng ký nhiều lần cũng chỉ có một công việc chạy. */
    public static final String WORK_NAME = "order_status_watch";

    /** Chu kỳ tối thiểu Android cho phép với PeriodicWorkRequest. */
    private static final long INTERVAL_MINUTES = 15;

    /** Chờ Firestore trả lời tối đa bấy nhiêu, quá thì để lần sau làm lại. */
    private static final long QUERY_TIMEOUT_SECONDS = 30;

    public OrderStatusWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    /**
     * Đăng ký công việc định kỳ. Gọi trong {@code Application.onCreate()}.
     *
     * <p>
     * Dùng {@link ExistingPeriodicWorkPolicy#KEEP} nên mỗi lần mở app không đặt
     * lại lịch từ đầu — nếu REPLACE thì người dùng mở app liên tục sẽ khiến chu kỳ
     * 15 phút không bao giờ đếm hết và worker chẳng bao giờ chạy.
     * </p>
     */
    public static void schedule(@NonNull Context context) {
        Constraints constraints = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();

        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(
                OrderStatusWorker.class, INTERVAL_MINUTES, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build();

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request);
    }

    @NonNull
    @Override
    public Result doWork() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            // Chưa đăng nhập thì không có đơn nào để theo dõi. Trả success để
            // WorkManager giữ lịch chạy tiếp, đăng nhập xong là có việc ngay.
            return Result.success();
        }

        String uid = user.getUid();

        try {
            // doWork() vốn đã chạy trên luồng nền nên chặn ở đây là hợp lệ
            QuerySnapshot snapshot = Tasks.await(
                    OrderStatusWatcher.recentOrders(uid).get(),
                    QUERY_TIMEOUT_SECONDS,
                    TimeUnit.SECONDS);

            int fired = OrderStatusNotifier.process(
                    getApplicationContext(), uid, OrderStatusWatcher.toOrderRefs(snapshot));

            Log.d(TAG, "Quet don xong, ban " + fired + " thong bao");
            return Result.success();

        } catch (InterruptedException e) {
            // Giữ lại cờ ngắt để tầng trên biết luồng đã bị yêu cầu dừng
            Thread.currentThread().interrupt();
            return Result.retry();

        } catch (Exception e) {
            // Mất mạng, hết giờ chờ, hoặc thiếu index đều rơi vào đây
            Log.w(TAG, "Khong quet duoc don hang, se thu lai", e);
            return Result.retry();
        }
    }
}
