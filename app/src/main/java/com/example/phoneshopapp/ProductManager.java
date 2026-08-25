package com.example.phoneshopapp;

import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.example.phoneshopapp.data.ProductData;
import com.example.phoneshopapp.data.ProductPage;
import com.google.firebase.firestore.DocumentSnapshot;
import java.util.List;

public class ProductManager {
  private static final String TAG = "ProductManager";
  private static ProductManager instance;

  // Singleton pattern để đảm bảo chỉ có 1 instance
  public static ProductManager getInstance() {
    if (instance == null) {
      instance = new ProductManager();
    }
    return instance;
  }

  private ProductManager() {
    // Private constructor
  }

  // Interface cho callback khi load Firebase data
  public interface OnProductsLoadedListener {
    void onSuccess(List<Product> products);

    void onFailure(Exception e);
  }

  // Load products từ Firebase (method chính)
  public void loadProductsFromFirebase(OnProductsLoadedListener listener) {
    Log.d(TAG, "Loading products from Firebase via ProductManager...");

    ProductData.loadProductsFromFirebase(new ProductData.OnProductsLoadedListener() {
      @Override
      public void onSuccess(List<Product> products) {
        Log.d(TAG, "ProductManager received " + products.size() + " products from Firebase");
        listener.onSuccess(products);
      }

      @Override
      public void onFailure(Exception e) {
        Log.e(TAG, "ProductManager failed to load from Firebase", e);
        listener.onFailure(e);
      }
    });
  }

  /** Kết quả tải một trang sản phẩm. */
  public interface OnPageLoadedListener {
    void onSuccess(@NonNull ProductPage page);

    void onFailure(Exception e);
  }

  /**
   * Tải một trang sản phẩm.
   *
   * <p>
   * Không giữ con trỏ trang ở đây: mỗi màn hình cuộn tới một chỗ khác nhau, để
   * con trỏ chung trong singleton thì mở màn Sản phẩm rồi quay lại Trang chủ là
   * hai bên giẫm lên nhau. Con trỏ do ViewModel của từng màn giữ.
   * </p>
   *
   * @param startAfter document cuối của trang trước, null nếu là trang đầu
   */
  public void loadPage(@Nullable DocumentSnapshot startAfter,
                       @NonNull OnPageLoadedListener listener) {
    ProductData.loadPage(startAfter, new ProductData.OnPageLoadedListener() {
      @Override
      public void onSuccess(@NonNull ProductPage page) {
        listener.onSuccess(page);
      }

      @Override
      public void onFailure(Exception e) {
        Log.e(TAG, "Tai trang san pham that bai", e);
        listener.onFailure(e);
      }
    });
  }

  // Force refresh từ Firebase
  public void forceRefreshFromFirebase(OnProductsLoadedListener listener) {
    Log.d(TAG, "Force refreshing products from Firebase...");
    ProductData.forceRefreshFromFirebase(new ProductData.OnProductsLoadedListener() {
      @Override
      public void onSuccess(List<Product> products) {
        Log.d(TAG, "ProductManager force refresh successful - " + products.size() + " products");
        listener.onSuccess(products);
      }

      @Override
      public void onFailure(Exception e) {
        Log.e(TAG, "ProductManager force refresh failed", e);
        listener.onFailure(e);
      }
    });
  }

  // Helper interface for single product lookup
  public interface OnSingleProductLoadedListener {
    void onSuccess(Product product);

    void onFailure(Exception e);
  }

  /**
   * Tìm một sản phẩm theo mã.
   *
   * <p>
   * Đọc thẳng document thay vì tải cả collection rồi lọc như bản cũ. Từ khi
   * danh sách chuyển sang phân trang, cách cũ còn sai chứ không chỉ chậm: sản
   * phẩm nằm ngoài trang đầu sẽ không tìm thấy.
   * </p>
   */
  public void findProductById(String productId, OnSingleProductLoadedListener listener) {
    if (productId == null || productId.trim().isEmpty()) {
      listener.onFailure(new Exception("Thiếu mã sản phẩm"));
      return;
    }

    ProductData.loadProductById(productId, new ProductData.OnSingleProductLoadedListener() {
      @Override
      public void onSuccess(@NonNull Product product) {
        listener.onSuccess(product);
      }

      @Override
      public void onFailure(Exception e) {
        Log.e(TAG, "Khong tim thay san pham " + productId, e);
        listener.onFailure(e);
      }
    });
  }
}