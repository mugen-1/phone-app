package com.example.phoneshopapp.data.search;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Bộ lọc đang áp cho màn tìm kiếm.
 *
 * <p>
 * Bất biến: mỗi lần đổi một tiêu chí là tạo một bản mới. Bộ lọc bị sửa tại chỗ
 * trong khi hộp thoại đang mở thì bấm "Huỷ" không còn lùi lại được, và danh
 * sách phía sau đã lọc theo thứ người dùng chưa kịp đồng ý.
 * </p>
 *
 * <p>
 * Giá lưu bằng {@code long} VND thay vì {@code int}: hơn 2 tỷ đồng thì
 * {@code int} tràn, mà điện thoại thì không đắt vậy — nhưng cùng một lớp này
 * sau còn dùng cho tổng đơn.
 * </p>
 */
public final class SearchFilter {

    /** Lọc theo tình trạng còn hàng. */
    public enum StockOption {
        ALL,
        IN_STOCK,
        OUT_OF_STOCK
    }

    /** Không lọc gì, sắp xếp theo độ liên quan. */
    public static final SearchFilter NONE = new SearchFilter(
            null, null, Collections.emptySet(), 0f, StockOption.ALL, SortOption.RELEVANCE);

    @Nullable
    private final Long minPriceVnd;
    @Nullable
    private final Long maxPriceVnd;

    private final Set<String> brands;
    private final float minRating;
    private final StockOption stockOption;
    private final SortOption sortOption;

    private SearchFilter(@Nullable Long minPriceVnd,
                         @Nullable Long maxPriceVnd,
                         @NonNull Set<String> brands,
                         float minRating,
                         @NonNull StockOption stockOption,
                         @NonNull SortOption sortOption) {
        this.minPriceVnd = minPriceVnd;
        this.maxPriceVnd = maxPriceVnd;
        this.brands = Collections.unmodifiableSet(new LinkedHashSet<>(brands));
        this.minRating = minRating;
        this.stockOption = stockOption;
        this.sortOption = sortOption;
    }

    // -------------------------------------------------------------------------
    // Tạo bản mới từ bản hiện tại
    // -------------------------------------------------------------------------

    public SearchFilter withPriceRange(@Nullable Long min, @Nullable Long max) {
        return new SearchFilter(min, max, brands, minRating, stockOption, sortOption);
    }

    public SearchFilter withBrands(@NonNull Set<String> newBrands) {
        return new SearchFilter(minPriceVnd, maxPriceVnd, newBrands, minRating, stockOption, sortOption);
    }

    public SearchFilter withMinRating(float rating) {
        return new SearchFilter(minPriceVnd, maxPriceVnd, brands, rating, stockOption, sortOption);
    }

    public SearchFilter withStockOption(@NonNull StockOption option) {
        return new SearchFilter(minPriceVnd, maxPriceVnd, brands, minRating, option, sortOption);
    }

    public SearchFilter withSortOption(@NonNull SortOption option) {
        return new SearchFilter(minPriceVnd, maxPriceVnd, brands, minRating, stockOption, option);
    }

    // -------------------------------------------------------------------------
    // Đọc
    // -------------------------------------------------------------------------

    @Nullable
    public Long getMinPriceVnd() {
        return minPriceVnd;
    }

    @Nullable
    public Long getMaxPriceVnd() {
        return maxPriceVnd;
    }

    @NonNull
    public Set<String> getBrands() {
        return brands;
    }

    public float getMinRating() {
        return minRating;
    }

    @NonNull
    public StockOption getStockOption() {
        return stockOption;
    }

    @NonNull
    public SortOption getSortOption() {
        return sortOption;
    }

    /**
     * Số tiêu chí đang thu hẹp kết quả, dùng cho con số trên huy hiệu.
     *
     * <p>
     * Sắp xếp KHÔNG tính vào đây: nó đổi thứ tự chứ không giấu sản phẩm nào đi,
     * đếm vào thì huy hiệu lúc nào cũng sáng và mất hết ý nghĩa cảnh báo "bạn
     * đang không nhìn thấy toàn bộ kết quả".
     * </p>
     */
    public int activeCount() {
        int count = 0;
        if (minPriceVnd != null || maxPriceVnd != null) {
            count++;
        }
        if (!brands.isEmpty()) {
            count++;
        }
        if (minRating > 0f) {
            count++;
        }
        if (stockOption != StockOption.ALL) {
            count++;
        }
        return count;
    }

    /** Có tiêu chí nào đang lọc không. */
    public boolean hasAnyFilter() {
        return activeCount() > 0;
    }

    /** Có cần biết tồn kho thật để lọc không — quyết định việc tải thêm biến thể. */
    public boolean needsStockData() {
        return stockOption != StockOption.ALL;
    }
}
