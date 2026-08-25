package com.example.phoneshopapp.ui.home;

import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.example.phoneshopapp.Category;
import com.example.phoneshopapp.Product;
import com.example.phoneshopapp.ProductManager;
import com.example.phoneshopapp.R;
import com.example.phoneshopapp.data.ProductPage;
import com.example.phoneshopapp.utils.UiState;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.ArrayList;
import java.util.List;

/**
 * Trang chủ: tải sản phẩm theo trang rồi chia ra các dải nội dung.
 *
 * <p>
 * Bản cũ gọi Firestore <b>hai lần toàn bộ collection</b> mỗi lần mở màn — một
 * lần cho danh mục, một lần cho sản phẩm — rồi {@code onResume} lại ép tải mới
 * thêm lần nữa mỗi khi người dùng quay về. Trên Spark plan với 50.000 lượt đọc
 * một ngày, chỉ vài chục người dùng là hết quota. Giờ chỉ còn một đường tải theo
 * trang, và danh mục suy ra từ chính những trang đó.
 * </p>
 *
 * <p>
 * Bộ nhớ đệm tĩnh cũ đã bỏ hẳn. Firestore đã bật lưu trữ ngoại tuyến ở
 * {@code PhoneShopApplication}, nên lần tải lại gần như không tốn lượt đọc nào —
 * giữ thêm một tầng đệm nữa trong ViewModel chỉ tạo thêm chỗ để dữ liệu cũ mắc
 * kẹt.
 * </p>
 */
public class HomeViewModel extends ViewModel {

    private static final String TAG = "HomeViewModel";

    /** Trạng thái của lưới "Sản phẩm phổ biến" — dải chính của trang. */
    private final MutableLiveData<UiState<List<Product>>> uiState;

    private final MutableLiveData<List<Category>> categories;
    private final MutableLiveData<List<Product>> bestDeals;
    private final MutableLiveData<List<Product>> flashSaleProducts;
    private final MutableLiveData<Boolean> isLoadingMore;

    private final ProductManager productManager;

    /** Sản phẩm của mọi trang đã tải, theo đúng thứ tự tải về. */
    private final List<Product> loadedProducts = new ArrayList<>();

    @Nullable
    private DocumentSnapshot pageCursor;

    private boolean hasMore = true;
    private boolean loading;

    public HomeViewModel() {
        uiState = new MutableLiveData<>(UiState.loading());
        categories = new MutableLiveData<>(new ArrayList<>());
        bestDeals = new MutableLiveData<>(new ArrayList<>());
        flashSaleProducts = new MutableLiveData<>(new ArrayList<>());
        isLoadingMore = new MutableLiveData<>(false);

        productManager = ProductManager.getInstance();

        loadFirstPage();
    }

    // -------------------------------------------------------------------------
    // Phân trang
    // -------------------------------------------------------------------------

    public void loadFirstPage() {
        if (loading) {
            return;
        }

        loadedProducts.clear();
        pageCursor = null;
        hasMore = true;

        uiState.setValue(UiState.loading());
        fetchPage(true);
    }

    /** Tải trang kế tiếp, bỏ qua nếu đang tải hoặc đã hết. */
    public void loadNextPage() {
        if (loading || !hasMore) {
            return;
        }

        isLoadingMore.setValue(true);
        fetchPage(false);
    }

    /**
     * Tải lại từ đầu.
     *
     * <p>
     * Chỉ gọi khi người dùng chủ động yêu cầu. Cố ý KHÔNG gọi trong
     * {@code onResume()} như bản cũ: mỗi lần chuyển tab rồi quay lại mà tải lại
     * toàn bộ là cách nhanh nhất để đốt hết quota đọc trong ngày.
     * </p>
     */
    public void refresh() {
        loadFirstPage();
    }

    private void fetchPage(boolean isFirstPage) {
        loading = true;

        productManager.loadPage(pageCursor, new ProductManager.OnPageLoadedListener() {
            @Override
            public void onSuccess(@NonNull ProductPage page) {
                loading = false;
                isLoadingMore.setValue(false);

                loadedProducts.addAll(page.getProducts());
                hasMore = page.hasMore();

                if (page.getLastVisible() != null) {
                    pageCursor = page.getLastVisible();
                }

                Log.d(TAG, "Trang chu da co " + loadedProducts.size()
                        + " san pham, con nua: " + hasMore);

                publishSections();
            }

            @Override
            public void onFailure(Exception e) {
                loading = false;
                isLoadingMore.setValue(false);

                Log.e(TAG, "Tai trang san pham that bai", e);

                // Trang sau hỏng thì giữ nguyên phần đã hiện, đừng xoá trắng màn hình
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

    /** Đã có sản phẩm nào trên màn hình chưa. */
    public boolean hasData() {
        return !loadedProducts.isEmpty();
    }

    // -------------------------------------------------------------------------
    // Chia dải nội dung
    // -------------------------------------------------------------------------

    /**
     * Chia số sản phẩm đã tải ra ba dải và cập nhật danh mục.
     *
     * <p>
     * Dải nào không có sản phẩm nào mang cờ tương ứng thì hiện tạm toàn bộ danh
     * sách — giữ nguyên cách cư xử cũ, vì dữ liệu mẫu hiện tại phần lớn chưa đặt
     * cờ {@code isFeatured}/{@code isBestDeal}, bỏ đi là trang chủ trắng trơn.
     * </p>
     */
    private void publishSections() {
        List<Product> featured = new ArrayList<>();
        List<Product> deals = new ArrayList<>();
        List<Product> flashSale = new ArrayList<>();

        for (Product product : loadedProducts) {
            if (product.isFeatured()) {
                featured.add(product);
            }
            if (product.isBestDeal()) {
                deals.add(product);
            }
            if (product.isFlashSale()) {
                flashSale.add(product);
            }
        }

        if (featured.isEmpty()) {
            featured.addAll(loadedProducts);
        }
        if (deals.isEmpty()) {
            deals.addAll(loadedProducts);
        }
        if (flashSale.isEmpty()) {
            flashSale.addAll(loadedProducts);
        }

        publishCategories();

        bestDeals.setValue(deals);
        flashSaleProducts.setValue(flashSale);

        if (featured.isEmpty()) {
            uiState.setValue(UiState.empty());
        } else {
            uiState.setValue(UiState.success(featured));
        }
    }

    /** Danh mục suy ra từ sản phẩm đã tải, không gọi thêm truy vấn nào. */
    private void publishCategories() {
        List<Category> categoryList = new ArrayList<>();
        List<String> seen = new ArrayList<>();

        for (Product product : loadedProducts) {
            String category = product.getCategory();
            if (category != null && !category.isEmpty() && !seen.contains(category)) {
                seen.add(category);
                categoryList.add(new Category(category, getCategoryIcon(category)));
            }
        }

        categories.setValue(categoryList);
    }

    /** Ghép tên danh mục với một biểu tượng có sẵn. */
    private int getCategoryIcon(String category) {
        if (category == null) return R.drawable.ic_home_black_24dp;

        String lowerCategory = category.toLowerCase();

        if (lowerCategory.contains("phone") || lowerCategory.contains("smartphone")) {
            return R.drawable.ic_home_black_24dp;
        } else if (lowerCategory.contains("tablet") || lowerCategory.contains("ipad")) {
            return R.drawable.ic_dashboard_black_24dp;
        } else if (lowerCategory.contains("accessory") || lowerCategory.contains("accessories")) {
            return R.drawable.ic_notifications_black_24dp;
        } else if (lowerCategory.contains("watch")) {
            return R.drawable.ic_home_black_24dp;
        } else if (lowerCategory.contains("audio") || lowerCategory.contains("headphone")) {
            return R.drawable.ic_dashboard_black_24dp;
        } else {
            return R.drawable.ic_notifications_black_24dp; // Default icon
        }
    }

    // -------------------------------------------------------------------------
    // Getters
    // -------------------------------------------------------------------------

    public LiveData<UiState<List<Product>>> getUiState() {
        return uiState;
    }

    public LiveData<List<Category>> getCategories() {
        return categories;
    }

    public LiveData<List<Product>> getBestDeals() {
        return bestDeals;
    }

    public LiveData<List<Product>> getFlashSaleProducts() {
        return flashSaleProducts;
    }

    public LiveData<Boolean> getIsLoadingMore() {
        return isLoadingMore;
    }
}
