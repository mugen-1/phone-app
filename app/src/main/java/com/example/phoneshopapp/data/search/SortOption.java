package com.example.phoneshopapp.data.search;

import androidx.annotation.StringRes;

import com.example.phoneshopapp.R;

/**
 * Cách sắp xếp kết quả tìm kiếm.
 *
 * <p>
 * Nhãn để ở đây dưới dạng mã tài nguyên chứ không phải chuỗi cứng, để màn hình
 * chỉ việc duyệt {@code values()} là dựng xong dải chip — thêm một kiểu sắp xếp
 * mới sau này không phải sửa layout.
 * </p>
 */
public enum SortOption {

    /** Mặc định: sát từ khoá nhất lên trước. */
    RELEVANCE(R.string.search_sort_relevance),

    PRICE_ASC(R.string.search_sort_price_asc),

    PRICE_DESC(R.string.search_sort_price_desc),

    /**
     * Mới nhất theo field {@code createdAt} của sản phẩm.
     *
     * <p>
     * Sản phẩm chưa có field này (dữ liệu tạo trước phase 6.3) xếp xuống cuối,
     * giữ nguyên thứ tự tương đối — thà đứng cuối còn hơn biến mất.
     * </p>
     */
    NEWEST(R.string.search_sort_newest),

    /**
     * Bán chạy theo field {@code soldCount}.
     *
     * <p>
     * Client KHÔNG tự cộng được field này: {@code firestore.rules} chỉ cho user
     * thường ghi {@code averageRating}/{@code totalReviews} lên document sản
     * phẩm, mọi field khác phải là admin. Nên khi cả kho chưa có số bán nào,
     * {@link SearchEngine} lùi về xếp theo số lượt đánh giá — cũng là dấu vết
     * của đơn hàng thật vì app chỉ cho đánh giá khi đã mua.
     * </p>
     */
    BEST_SELLING(R.string.search_sort_best_selling);

    @StringRes
    private final int labelRes;

    SortOption(@StringRes int labelRes) {
        this.labelRes = labelRes;
    }

    @StringRes
    public int getLabelRes() {
        return labelRes;
    }
}
