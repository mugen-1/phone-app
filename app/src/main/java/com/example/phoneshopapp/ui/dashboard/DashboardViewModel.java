package com.example.phoneshopapp.ui.dashboard;

import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.phoneshopapp.Product;
import com.example.phoneshopapp.ProductManager;
import com.example.phoneshopapp.data.ProductPage;
import com.example.phoneshopapp.utils.UiState;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Màn Sản phẩm: tải theo trang, lọc và sắp xếp trên phần đã tải.
 *
 * <p>
 * <b>Đánh đổi cần biết:</b> bộ lọc và ô tìm chạy trên những trang đã tải về, chứ
 * không phải trên toàn bộ kho. Đẩy hết xuống Firestore thì mỗi tổ hợp lọc là một
 * composite index, mà lọc theo khoảng giá cộng nhiều thương hiệu cùng lúc thì
 * Firestore không làm được trong một query. Bù lại, cuộn tiếp là các trang sau
 * cũng được lọc và ghép vào, nên người dùng vẫn tới được kết quả — chỉ là phải
 * cuộn.
 * </p>
 */
public class DashboardViewModel extends ViewModel {

    private static final String TAG = "DashboardViewModel";

    /** Trạng thái của lưới sản phẩm sau khi đã lọc. */
    private final MutableLiveData<UiState<List<Product>>> uiState;

    private final MutableLiveData<List<String>> categories;
    private final MutableLiveData<String> selectedCategory;
    private final MutableLiveData<String> selectedSort;

    /** Đang kéo-để-làm-mới, chỉ dùng cho vòng xoay của SwipeRefreshLayout. */
    private final MutableLiveData<Boolean> isRefreshing;

    /** Đang tải thêm trang phía dưới, dùng cho chân danh sách. */
    private final MutableLiveData<Boolean> isLoadingMore;

    private final MutableLiveData<Integer> resultCount;

    private final ProductManager productManager;

    /** Toàn bộ sản phẩm của các trang đã tải, theo đúng thứ tự tải về. */
    private final List<Product> loadedProducts = new ArrayList<>();

    /** Document cuối của trang gần nhất. Null nghĩa là chưa tải trang nào. */
    @Nullable
    private DocumentSnapshot pageCursor;

    private boolean hasMore = true;

    /** Có lệnh tải đang chạy — chặn cuộn nhanh gọi chồng nhiều trang cùng lúc. */
    private boolean loading;

    private double minPrice = 0;
    private double maxPrice = Double.MAX_VALUE;
    private Set<String> selectedBrands = new HashSet<>();
    private String searchQuery = "";

    public DashboardViewModel() {
        uiState = new MutableLiveData<>(UiState.loading());
        categories = new MutableLiveData<>(new ArrayList<>());
        selectedCategory = new MutableLiveData<>("All");
        selectedSort = new MutableLiveData<>("default");
        isRefreshing = new MutableLiveData<>(false);
        isLoadingMore = new MutableLiveData<>(false);
        resultCount = new MutableLiveData<>(0);

        productManager = ProductManager.getInstance();

        loadFirstPage();
    }

    // -------------------------------------------------------------------------
    // Phân trang
    // -------------------------------------------------------------------------

    /** Tải lại từ trang đầu, bỏ hết những gì đã tải. */
    public void loadFirstPage() {
        restartPaging(true);
    }

    /**
     * @param showSkeleton true thì chuyển màn về khung xương trong lúc chờ
     */
    private void restartPaging(boolean showSkeleton) {
        if (loading) {
            return;
        }

        loadedProducts.clear();
        pageCursor = null;
        hasMore = true;

        if (showSkeleton) {
            uiState.setValue(UiState.loading());
        }
        fetchPage(true);
    }

    /**
     * Tải trang kế tiếp và ghép vào cuối.
     *
     * <p>
     * Im lặng bỏ qua khi đang tải hoặc đã hết trang: cuộn tới đáy bắn sự kiện
     * liên tục, để lọt là gửi cùng một truy vấn vài lần và tính đủ vài lần đọc.
     * </p>
     */
    public void loadNextPage() {
        if (loading || !hasMore) {
            return;
        }

        isLoadingMore.setValue(true);
        fetchPage(false);
    }

    private void fetchPage(boolean isFirstPage) {
        loading = true;

        productManager.loadPage(pageCursor, new ProductManager.OnPageLoadedListener() {
            @Override
            public void onSuccess(@NonNull ProductPage page) {
                loading = false;
                isRefreshing.setValue(false);
                isLoadingMore.setValue(false);

                loadedProducts.addAll(page.getProducts());
                hasMore = page.hasMore();

                // Trang rỗng vẫn phải giữ con trỏ cũ, nếu không lần tải sau quay
                // về đầu collection và lặp lại đúng những sản phẩm đang hiện
                if (page.getLastVisible() != null) {
                    pageCursor = page.getLastVisible();
                }

                Log.d(TAG, "Da tai " + loadedProducts.size() + " san pham, con nua: " + hasMore);

                extractCategories();
                applyFiltersAndSort();
            }

            @Override
            public void onFailure(Exception e) {
                loading = false;
                isRefreshing.setValue(false);
                isLoadingMore.setValue(false);

                Log.e(TAG, "Tai trang san pham that bai", e);

                // Hỏng khi tải thêm thì giữ nguyên những gì đang hiện — xoá sạch
                // danh sách chỉ vì trang thứ ba lỗi là phạt người dùng oan
                if (isFirstPage) {
                    uiState.setValue(UiState.error(e.getMessage()));
                }
            }
        });
    }

    public boolean isLoading() {
        return loading;
    }

    public boolean hasMore() {
        return hasMore;
    }

    // -------------------------------------------------------------------------
    // Lọc và sắp xếp
    // -------------------------------------------------------------------------

    private void extractCategories() {
        Set<String> categorySet = new HashSet<>();
        categorySet.add("All");

        for (Product product : loadedProducts) {
            if (product.getCategory() != null && !product.getCategory().isEmpty()) {
                categorySet.add(product.getCategory());
            }
        }

        List<String> categoryList = new ArrayList<>(categorySet);
        Collections.sort(categoryList, (a, b) -> {
            if (a.equals("All")) return -1;
            if (b.equals("All")) return 1;
            return a.compareTo(b);
        });

        categories.setValue(categoryList);
    }

    public void setSelectedCategory(String category) {
        selectedCategory.setValue(category);
        applyFiltersAndSort();
    }

    public void setSelectedSort(String sort) {
        selectedSort.setValue(sort);
        applyFiltersAndSort();
    }

    public void setPriceRange(double min, double max) {
        this.minPrice = min;
        this.maxPrice = max;
        applyFiltersAndSort();
    }

    public void setSelectedBrands(Set<String> brands) {
        this.selectedBrands = new HashSet<>(brands);
        applyFiltersAndSort();
    }

    public void clearFilters() {
        selectedCategory.setValue("All");
        selectedSort.setValue("default");
        minPrice = 0;
        maxPrice = Double.MAX_VALUE;
        selectedBrands.clear();
        searchQuery = "";
        applyFiltersAndSort();
    }

    /**
     * Đặt từ khoá tìm kiếm.
     *
     * <p>
     * Bản cũ có một nhánh lọc riêng cho tìm kiếm, bỏ qua khoảng giá và thương
     * hiệu — gõ chữ vào ô tìm là bộ lọc đang bật lặng lẽ mất tác dụng. Giờ từ
     * khoá chỉ là một điều kiện nữa trong cùng một hàm lọc, nên trang mới tải về
     * cũng được áp đúng những điều kiện đang bật.
     * </p>
     */
    public void searchProducts(@Nullable String query) {
        searchQuery = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        applyFiltersAndSort();
    }

    private void applyFiltersAndSort() {
        List<Product> filtered = new ArrayList<>();
        String category = selectedCategory.getValue();

        for (Product product : loadedProducts) {
            if (category != null && !category.equals("All")) {
                if (product.getCategory() == null || !product.getCategory().equals(category)) {
                    continue;
                }
            }

            // Loc theo khoang gia, dung gia dang so nguyen VND
            if (product.getPriceVnd() < minPrice || product.getPriceVnd() > maxPrice) {
                continue;
            }

            if (!selectedBrands.isEmpty()) {
                if (product.getBrand() == null || !selectedBrands.contains(product.getBrand())) {
                    continue;
                }
            }

            if (!matchesQuery(product)) {
                continue;
            }

            filtered.add(product);
        }

        applySortToList(filtered);
        resultCount.setValue(filtered.size());

        if (filtered.isEmpty()) {
            uiState.setValue(UiState.empty());
        } else {
            uiState.setValue(UiState.success(filtered));
        }

        Log.d(TAG, "Loc xong: " + filtered.size() + "/" + loadedProducts.size() + " san pham");
    }

    private boolean matchesQuery(@NonNull Product product) {
        if (searchQuery.isEmpty()) {
            return true;
        }

        return contains(product.getName())
                || contains(product.getBrand())
                || contains(product.getCategory());
    }

    private boolean contains(@Nullable String value) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(searchQuery);
    }

    private void applySortToList(List<Product> products) {
        String sort = selectedSort.getValue();
        if (sort == null || sort.equals("default")) {
            return;
        }

        Comparator<Product> comparator = null;

        switch (sort) {
            case "price_asc":
                comparator = (a, b) -> Long.compare(a.getPriceVnd(), b.getPriceVnd());
                break;
            case "price_desc":
                comparator = (a, b) -> Long.compare(b.getPriceVnd(), a.getPriceVnd());
                break;
            case "name_asc":
                comparator = (a, b) -> {
                    String nameA = a.getName() != null ? a.getName() : "";
                    String nameB = b.getName() != null ? b.getName() : "";
                    return nameA.compareToIgnoreCase(nameB);
                };
                break;
            case "name_desc":
                comparator = (a, b) -> {
                    String nameA = a.getName() != null ? a.getName() : "";
                    String nameB = b.getName() != null ? b.getName() : "";
                    return nameB.compareToIgnoreCase(nameA);
                };
                break;
        }

        if (comparator != null) {
            Collections.sort(products, comparator);
        }
    }

    /**
     * Kéo để làm mới: bỏ hết trang đã tải và bắt đầu lại từ trang đầu.
     *
     * <p>
     * Cố ý KHÔNG chuyển về khung xương. Vòng xoay của SwipeRefreshLayout đã nói
     * đủ rằng đang tải, mà thay danh sách bằng khung xương giữa lúc người dùng
     * còn đang giữ ngón tay kéo thì nội dung nhảy một cái rất khó chịu.
     * </p>
     */
    public void refresh() {
        isRefreshing.setValue(true);
        restartPaging(false);
    }

    // -------------------------------------------------------------------------
    // Getters
    // -------------------------------------------------------------------------

    public LiveData<UiState<List<Product>>> getUiState() {
        return uiState;
    }

    public LiveData<List<String>> getCategories() {
        return categories;
    }

    public LiveData<String> getSelectedCategory() {
        return selectedCategory;
    }

    public LiveData<Boolean> getIsRefreshing() {
        return isRefreshing;
    }

    public LiveData<Boolean> getIsLoadingMore() {
        return isLoadingMore;
    }

    public LiveData<Integer> getResultCount() {
        return resultCount;
    }

    public Set<String> getAllBrands() {
        Set<String> brands = new HashSet<>();
        for (Product p : loadedProducts) {
            if (p.getBrand() != null && !p.getBrand().isEmpty()) {
                brands.add(p.getBrand());
            }
        }
        return brands;
    }

    public long getMaxProductPrice() {
        long max = 0;
        for (Product p : loadedProducts) {
            if (p.getPriceVnd() > max) {
                max = p.getPriceVnd();
            }
        }
        return max;
    }
}
