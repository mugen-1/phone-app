package com.example.phoneshopapp.data.notification;

import android.util.Log;

import androidx.annotation.NonNull;

import com.example.phoneshopapp.data.FirestoreCollections;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.messaging.FirebaseMessaging;

import java.util.HashMap;
import java.util.Map;

/**
 * Lưu và gỡ token thiết bị dùng cho thông báo đẩy.
 *
 * <p>
 * Token nằm ở {@code users/{uid}/fcmTokens/{token}}. Mỗi thiết bị một document
 * nên một tài khoản đăng nhập trên nhiều máy vẫn nhận đủ thông báo.
 * </p>
 *
 * <p>
 * Client tự ghi thẳng Firestore vì project không dùng Cloud Functions — rules đã
 * mở đúng phạm vi này cho chính chủ tài khoản.
 * </p>
 */
public final class FcmTokenRepository {

    private static final String TAG = "FcmTokenRepository";

    /** Sub-collection chứa token của từng thiết bị. */
    public static final String SUBCOLLECTION_FCM_TOKENS = "fcmTokens";

    private FcmTokenRepository() {
        // Lớp tiện ích, không cho khởi tạo
    }

    /**
     * Lưu token của thiết bị hiện tại vào hồ sơ người dùng đang đăng nhập.
     *
     * <p>
     * Chưa đăng nhập thì bỏ qua — token sẽ được lưu lại ở lần đăng nhập kế tiếp
     * qua {@link #syncCurrentToken()}.
     * </p>
     *
     * @param token token do Firebase cấp
     */
    public static void saveToken(@NonNull String token) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            Log.d(TAG, "Chua dang nhap, chua luu token");
            return;
        }

        Map<String, Object> data = new HashMap<>();
        data.put("token", token);
        data.put("platform", "android");
        data.put("updatedAt", new java.util.Date());

        tokenDocument(user.getUid(), token)
                .set(data)
                .addOnSuccessListener(v -> Log.d(TAG, "Da luu FCM token"))
                .addOnFailureListener(e -> Log.e(TAG, "Khong luu duoc FCM token", e));
    }

    /**
     * Lấy token hiện tại của thiết bị rồi lưu lên Firestore.
     *
     * <p>
     * Gọi sau khi đăng nhập thành công: {@code onNewToken()} chỉ chạy khi
     * Firebase cấp token mới, nên nếu chỉ dựa vào nó thì tài khoản vừa đăng nhập
     * trên thiết bị cũ sẽ không có token nào được ghi.
     * </p>
     */
    public static void syncCurrentToken() {
        FirebaseMessaging.getInstance().getToken()
                .addOnSuccessListener(FcmTokenRepository::saveToken)
                .addOnFailureListener(e -> Log.e(TAG, "Khong lay duoc FCM token", e));
    }

    /**
     * Gỡ token của thiết bị này khỏi tài khoản đang đăng nhập.
     *
     * <p>
     * Phải gọi TRƯỚC khi đăng xuất, vì sau khi đăng xuất thì rules không cho ghi
     * vào hồ sơ đó nữa. Không gỡ thì người đăng nhập sau trên cùng máy sẽ nhận
     * nhầm thông báo của người trước.
     * </p>
     *
     * @param onDone chạy sau khi xong, dù thành công hay thất bại
     */
    public static void removeCurrentToken(@NonNull Runnable onDone) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            onDone.run();
            return;
        }

        String uid = user.getUid();

        FirebaseMessaging.getInstance().getToken()
                .addOnSuccessListener(token -> tokenDocument(uid, token)
                        .delete()
                        .addOnSuccessListener(v -> {
                            Log.d(TAG, "Da go FCM token");
                            onDone.run();
                        })
                        .addOnFailureListener(e -> {
                            Log.e(TAG, "Khong go duoc FCM token", e);
                            // Vẫn cho đăng xuất, không chặn người dùng vì lỗi phụ
                            onDone.run();
                        }))
                .addOnFailureListener(e -> {
                    Log.e(TAG, "Khong lay duoc token de go", e);
                    onDone.run();
                });
    }

    private static com.google.firebase.firestore.DocumentReference tokenDocument(
            String uid, String token) {
        return FirebaseFirestore.getInstance()
                .collection(FirestoreCollections.USERS)
                .document(uid)
                .collection(SUBCOLLECTION_FCM_TOKENS)
                .document(token);
    }
}
