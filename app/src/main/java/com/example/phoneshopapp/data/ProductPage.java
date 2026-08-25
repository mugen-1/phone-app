package com.example.phoneshopapp.data;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.phoneshopapp.Product;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Một trang sản phẩm đọc được từ Firestore.
 *
 * <p>
 * Con trỏ trang là {@link DocumentSnapshot} cuối cùng chứ không phải một số thứ
 * tự. Firestore không có {@code offset} rẻ tiền — bỏ qua N document vẫn tính đủ
 * N lượt đọc vào quota, mà Spark plan chỉ có 50.000 lượt mỗi ngày.
 * {@code startAfter(snapshot)} thì nhảy thẳng, không tính lượt đọc nào cho phần
 * bỏ qua.
 * </p>
 */
public final class ProductPage {

    private final List<Product> products;
    private final DocumentSnapshot lastVisible;
    private final boolean hasMore;

    ProductPage(@NonNull List<Product> products,
                @Nullable DocumentSnapshot lastVisible,
                boolean hasMore) {
        this.products = new ArrayList<>(products);
        this.lastVisible = lastVisible;
        this.hasMore = hasMore;
    }

    /** Sản phẩm của riêng trang này, KHÔNG gồm các trang đã tải trước đó. */
    @NonNull
    public List<Product> getProducts() {
        return Collections.unmodifiableList(products);
    }

    /**
     * Document cuối của trang, truyền lại vào lần tải kế tiếp.
     *
     * @return null khi trang rỗng
     */
    @Nullable
    public DocumentSnapshot getLastVisible() {
        return lastVisible;
    }

    /**
     * Còn trang sau hay không.
     *
     * <p>
     * Suy ra từ việc trang này có đầy hay không, chứ không đếm tổng số document —
     * đếm tổng là một lượt truy vấn nữa, và tính sai ở đây chỉ tốn thêm đúng một
     * lần tải trả về rỗng.
     * </p>
     */
    public boolean hasMore() {
        return hasMore;
    }

    public boolean isEmpty() {
        return products.isEmpty();
    }
}
