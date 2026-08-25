package com.example.phoneshopapp.ui.search;

import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.phoneshopapp.Product;
import com.example.phoneshopapp.data.search.SearchEngine;
import com.example.phoneshopapp.data.search.SearchFilter;
import com.example.phoneshopapp.data.search.SearchRepository;
import com.example.phoneshopapp.utils.UiState;

import java.util.ArrayList;

import java.util.List;
import java.util.Map;

/**
 * Trạng thái của màn tìm kiếm.
 *
 * <p>
 * Danh mục sản phẩm nằm ở đây chứ không ở Activity: xoay máy là Activity dựng
 * lại từ đầu, giữ danh mục trong đó thì mỗi lần xoay lại quét lại cả kho.
 * </p>
 *
 * <p>
 * Phân trang ở màn này là phân trang CỤC BỘ: cả danh mục đã nằm sẵn trong bộ
 * nhớ, cuộn tới đâu chỉ là hiện thêm phần tử tới đó, không gọi thêm truy vấn nào.
 * Vẫn chia trang vì đổ một lúc vài trăm ô vào RecyclerView thì lần vẽ đầu tiên
 * giật thấy rõ.
 * </p>
 */
public class SearchViewModel extends ViewModel {

    private static final String TAG = "SearchViewModel";

    /** Số kết quả hiện thêm mỗi lần cuộn tới đáy. */
    private static final int PAGE_SIZE = 20;

    /** Số sản phẩm gợi ý khi tìm không ra gì. */
    private static final int SUGGESTION_COUNT = 4;

    private final MutableLiveData<UiState<List<Product>>> uiState = new MutableLiveData<>(UiState.loading());
    private final MutableLiveData<List<String>> trendingKeywords = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<SearchFilter> filter = new MutableLiveData<>(SearchFilter.NONE);
    private final MutableLiveData<List<Product>> suggestions = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Integer> matchCount = new MutableLiveData<>(0);
    private final MutableLiveData<String> transientMessage = new MutableLiveData<>(null);

    /** Toàn bộ sản phẩm đã kéo về máy. */
    private final List<Product> corpus = new ArrayList<>();

    /** Kết quả sau khi lọc và sắp xếp, chưa cắt trang. */
    private List<Product> matches = new ArrayList<>();

    /** Tồn kho theo sản phẩm, null khi chưa cần tới nên chưa tải. */
    @Nullable
    private Map<String, Integer> stockByProduct;

    private String query = "";
    private int visibleCount = PAGE_SIZE;

    private boolean corpusLoading;
    private boolean corpusLoaded;
    private boolean stockLoading;

    public SearchViewModel() {
        loadCorpus();
        loadTrendingKeywords();
    }

    // -------------------------------------------------------------------------
    // Tải dữ liệu
    // -------------------------------------------------------------------------

    /** Kéo danh mục sản phẩm về máy, một lần cho cả phiên tìm kiếm. */
    public void loadCorpus() {
        if (corpusLoading) {
            return;
        }

        corpusLoading = true;
        uiState.setValue(UiState.loading());

        SearchRepository.loadCorpus(new SearchRepository.CorpusCallback() {
            @Override
            public void onSuccess(@NonNull List<Product> products) {
                corpusLoading = false;
                corpusLoaded = true;

                corpus.clear();
                corpus.addAll(products);

                suggestions.setValue(SearchEngine.popularPicks(corpus, SUGGESTION_COUNT));
                recompute();
            }

            @Override
            public void onFailure(Exception e) {
                corpusLoading = false;
                Log.e(TAG, "Khong tai duoc danh muc tim kiem", e);
                uiState.setValue(UiState.error(e.getMessage()));
            }
        });
    }

    /** Tải lại từ đầu khi người dùng bấm "Thử lại". */
    public void retry() {
        SearchRepository.invalidate();
        corpusLoaded = false;
        stockByProduct = null;
        loadCorpus();
    }

    private void loadTrendingKeywords() {
        SearchRepository.loadTrendingKeywords(keywords -> trendingKeywords.setValue(keywords));
    }

    /**
     * Tải tồn kho theo biến thể, chỉ khi bộ lọc thật sự cần.
     *
     * <p>
     * Lọc hỏng mà không tải được thì bỏ luôn tiêu chí tồn kho và nói rõ, chứ
     * không im lặng trả về danh sách như thể đã lọc — người dùng sẽ tưởng cả kho
     * còn hàng.
     * </p>
     */
    private void loadStockThenRecompute() {
        if (stockLoading) {
            return;
        }

        stockLoading = true;
        SearchRepository.loadStockByProduct(new SearchRepository.StockCallback() {
            @Override
            public void onSuccess(@NonNull Map<String, Integer> stock) {
                stockLoading = false;
                stockByProduct = stock;
                recompute();
            }

            @Override
            public void onFailure(Exception e) {
                stockLoading = false;
                Log.e(TAG, "Khong tai duoc ton kho cho bo loc", e);

                SearchFilter current = currentFilter();
                filter.setValue(current.withStockOption(SearchFilter.StockOption.ALL));
                transientMessage.setValue("stock_failed");
                recompute();
            }
        });
    }

    // -------------------------------------------------------------------------
    // Từ khoá và bộ lọc
    // -------------------------------------------------------------------------

    /** Đặt từ khoá đã qua chống dội (debounce) ở phía Activity. */
    public void setQuery(@Nullable String newQuery) {
        String normalized = newQuery != null ? newQuery.trim() : "";
        if (normalized.equals(query)) {
            return;
        }

        query = normalized;
        visibleCount = PAGE_SIZE;
        recompute();
    }

    @NonNull
    public String getQuery() {
        return query;
    }

    public void setFilter(@NonNull SearchFilter newFilter) {
        filter.setValue(newFilter);
        visibleCount = PAGE_SIZE;

        if (newFilter.needsStockData() && stockByProduct == null) {
            uiState.setValue(UiState.loading());
            loadStockThenRecompute();
            return;
        }
        recompute();
    }

    /** Bỏ mọi tiêu chí lọc, giữ nguyên từ khoá. */
    public void clearFilter() {
        setFilter(SearchFilter.NONE);
    }

    @NonNull
    public SearchFilter currentFilter() {
        SearchFilter value = filter.getValue();
        return value != null ? value : SearchFilter.NONE;
    }

    // -------------------------------------------------------------------------
    // Tính kết quả
    // -------------------------------------------------------------------------

    private void recompute() {
        if (!corpusLoaded) {
            return;
        }

        SearchFilter active = currentFilter();
        SearchEngine.StockResolver resolver = stockByProduct != null ? this::stockOf : null;

        matches = SearchEngine.run(corpus, query, active, resolver);
        matchCount.setValue(matches.size());

        publishVisible();
    }

    /**
     * Tồn kho thật của một sản phẩm.
     *
     * <p>
     * Ưu tiên tổng tồn của các biến thể; sản phẩm chưa có biến thể nào thì lùi về
     * field {@code stockQuantity} trên chính document sản phẩm — dữ liệu seed vẫn
     * điền field đó.
     * </p>
     */
    private int stockOf(@NonNull Product product) {
        if (stockByProduct != null && product.getId() != null) {
            Integer fromVariants = stockByProduct.get(product.getId());
            if (fromVariants != null) {
                return fromVariants;
            }
        }
        return product.getStockQuantity();
    }

    private void publishVisible() {
        if (matches.isEmpty()) {
            uiState.setValue(UiState.empty());
            return;
        }

        int end = Math.min(visibleCount, matches.size());
        uiState.setValue(UiState.success(new ArrayList<>(matches.subList(0, end))));
    }

    /** Hiện thêm một trang kết quả, không gọi mạng. */
    public void loadMore() {
        if (!hasMore()) {
            return;
        }
        visibleCount += PAGE_SIZE;
        publishVisible();
    }

    public boolean hasMore() {
        return visibleCount < matches.size();
    }

    public boolean isLoading() {
        return corpusLoading || stockLoading;
    }

    /** Thương hiệu có thật trong kho, để dựng dải chip lọc. */
    @NonNull
    public List<String> getAvailableBrands() {
        return SearchEngine.collectBrands(corpus);
    }

    /** Giá thấp nhất trong kho, dùng làm mốc trái của thanh trượt. */
    public long getCorpusMinPrice() {
        return SearchEngine.minPrice(corpus);
    }

    /** Giá cao nhất trong kho, dùng làm mốc phải của thanh trượt. */
    public long getCorpusMaxPrice() {
        return SearchEngine.maxPrice(corpus);
    }

    public boolean isCorpusReady() {
        return corpusLoaded && !corpus.isEmpty();
    }

    /** Đã đọc xong thông báo tạm thời, xoá đi để không hiện lại khi xoay máy. */
    public void consumeMessage() {
        transientMessage.setValue(null);
    }

    // -------------------------------------------------------------------------
    // Getters
    // -------------------------------------------------------------------------

    public LiveData<UiState<List<Product>>> getUiState() {
        return uiState;
    }

    public LiveData<List<String>> getTrendingKeywords() {
        return trendingKeywords;
    }

    public LiveData<SearchFilter> getFilter() {
        return filter;
    }

    public LiveData<List<Product>> getSuggestions() {
        return suggestions;
    }

    public LiveData<Integer> getMatchCount() {
        return matchCount;
    }

    public LiveData<String> getTransientMessage() {
        return transientMessage;
    }
}
