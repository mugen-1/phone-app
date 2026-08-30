package com.example.phoneshopapp.data.config;

import androidx.annotation.NonNull;

import com.example.phoneshopapp.data.FirestoreCollections;
import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.Map;

/**
 * Đọc cấu hình phí ship ở {@code config/shipping}.
 *
 * <p>
 * Lớp này tồn tại để màn Thanh toán và tầng đặt hàng lấy phí ship từ <b>cùng một
 * nguồn</b>. Trước đây màn Thanh toán ghi cứng 30.000đ trong code còn
 * {@code LocalOrderService} đọc document này, nên đơn đủ điều kiện miễn ship hiện
 * ra hai con số khác nhau ở hai màn hình.
 * </p>
 *
 * <p>
 * Trả về {@code Map} thô chứ không phải model riêng: {@code OrderCore} vốn nhận
 * dữ liệu dạng map để tính được mà không cần biết nó đến từ đâu, và giữ nguyên
 * kiểu này cho phép tầng đặt hàng dùng thẳng dữ liệu đọc trong transaction.
 * Document thiếu hoặc chưa cấu hình thì trả null, và {@code OrderCore} lùi về
 * mặc định — đúng bằng cách tầng đặt hàng vẫn xử lý.
 * </p>
 */
public class ShippingConfigRepository {

    /**
     * Mã document cấu hình phí ship.
     *
     * <p>
     * Hằng số dùng chung cho cả tầng đặt hàng lẫn màn Thanh toán. Gõ lại chuỗi
     * "shipping" ở mỗi nơi là cách nhanh nhất để hai bên lại đọc lệch nhau.
     * </p>
     */
    public static final String DOC_ID = "shipping";

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();

    /**
     * Đọc cấu hình phí ship hiện tại.
     *
     * @return dữ liệu document, hoặc null nếu shop chưa cấu hình
     */
    @NonNull
    public Task<Map<String, Object>> load() {
        return db.collection(FirestoreCollections.CONFIG)
                .document(DOC_ID)
                .get()
                .continueWith(task -> {
                    DocumentSnapshot doc = task.getResult();
                    return doc != null && doc.exists() ? doc.getData() : null;
                });
    }
}
