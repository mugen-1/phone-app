package com.example.phoneshopapp.data.config;

import androidx.annotation.NonNull;

import com.example.phoneshopapp.data.FirestoreCollections;
import com.example.phoneshopapp.models.BankAccountConfig;
import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

/**
 * Đọc và ghi tài khoản nhận tiền ở {@code config/bank_account}.
 *
 * <p>
 * Rules cho mọi người đã đăng nhập đọc được (màn thanh toán cần) nhưng chỉ admin
 * ghi được. Số tài khoản nhận tiền không phải bí mật — nó vốn được in ra cho
 * khách chuyển khoản — nên để user đọc là đúng.
 * </p>
 */
public class BankAccountRepository {

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    /** Đọc cấu hình hiện tại. Document chưa tồn tại thì trả về bản rỗng. */
    @NonNull
    public Task<BankAccountConfig> load() {
        return db.collection(FirestoreCollections.CONFIG)
                .document(BankAccountConfig.DOC_ID)
                .get()
                .continueWith(task -> {
                    DocumentSnapshot doc = task.getResult();
                    if (doc == null || !doc.exists()) {
                        // Chưa cấu hình lần nào. Trả bản rỗng để màn admin mở được
                        // form trống, thay vì báo lỗi khiến không ai nhập được lần đầu.
                        return new BankAccountConfig();
                    }
                    return BankAccountConfig.fromDocument(doc);
                });
    }

    /**
     * Ghi đè cấu hình. Chỉ admin gọi được, rules chặn phần còn lại.
     *
     * <p>
     * Dùng {@code set()} chứ không {@code update()}: document có thể chưa tồn tại
     * ở lần cấu hình đầu tiên, mà {@code update()} vào document chưa có sẽ lỗi.
     * </p>
     */
    @NonNull
    public Task<Void> save(@NonNull BankAccountConfig config) {
        return db.collection(FirestoreCollections.CONFIG)
                .document(BankAccountConfig.DOC_ID)
                .set(config.toMap());
    }
}
