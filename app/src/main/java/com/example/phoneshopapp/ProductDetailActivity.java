package com.example.phoneshopapp;

import android.app.Dialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RatingBar;
import android.widget.TextView;
import android.widget.Toast;
import android.util.Log;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;
import com.example.phoneshopapp.adapter.ReviewAdapter;
import com.example.phoneshopapp.adapters.ColorVariantAdapter;
import com.example.phoneshopapp.adapters.ProductImagesAdapter;
import com.example.phoneshopapp.adapters.StorageVariantAdapter;
import com.example.phoneshopapp.data.cart.CartManager;
import com.example.phoneshopapp.data.variant.VariantRepository;
import com.example.phoneshopapp.models.Review;
import com.example.phoneshopapp.models.CartItem;
import com.example.phoneshopapp.models.ProductVariant;
import com.example.phoneshopapp.managers.ReviewManager;
import com.example.phoneshopapp.repositories.callbacks.ReviewListCallback;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import java.util.ArrayList;
import java.util.List;

public class ProductDetailActivity extends AppCompatActivity {

  public static final String EXTRA_PRODUCT_ID = "product_id";

  private MaterialToolbar toolbar;
  private ViewPager2 viewPagerProductImages;
  private LinearLayout layoutImageIndicator;
  private ProductImagesAdapter productImagesAdapter;
  private TextView textProductName, textProductPrice, textProductCategory, textProductDescription, textQuantity;
  private TextView textSpecScreen, textSpecProcessor, textSpecRam, textSpecStorage; // Spec TextViews
  private MaterialButton btnAddToCart, btnBuyNow, btnPlus, btnMinus, btnFavorite;

  // Review UI components
  private TextView textAverageRating, textReviewCount, textEmptyReviews;
  private RatingBar ratingBarAverage;
  private Button buttonWriteReview;
  private RecyclerView recyclerViewReviews;
  private ReviewAdapter reviewAdapter;
  private List<Review> reviewList;

  // Variant UI components
  private LinearLayout layoutVariantSection;
  private TextView textSelectedVariant;
  private RecyclerView recyclerColorVariants;
  private RecyclerView recyclerStorageVariants;
  private LinearLayout layoutAvailability;
  private TextView textAvailability;
  private android.view.View viewAvailabilityDot;

  // Variant data
  private List<ProductVariant> allVariants;
  private ProductVariant selectedVariant;
  private String selectedColor;
  private String selectedStorage;
  private String selectedRam;
  private ColorVariantAdapter colorAdapter;
  private StorageVariantAdapter storageAdapter;
  private VariantRepository variantRepository;

  private Product product;
  private ProductManager productManager;
  private CartManager cartManager;
  private ReviewManager reviewManager;
  
  // Favorite functionality
  private com.example.phoneshopapp.data.favorite.FavoriteManager favoriteManager;
  private boolean isFavorite = false;

  @Override
  protected void onCreate(Bundle savedInstanceState) {
    super.onCreate(savedInstanceState);
    setContentView(R.layout.activity_product_detail);

    // Initialize views
    initViews();

    // Setup toolbar with back button
    setupToolbar();

    // Initialize cart manager
    cartManager = CartManager.getInstance();
    cartManager.initialize(this);

    // Initialize review manager
    reviewManager = ReviewManager.getInstance(this);
    
    // Initialize favorite manager
    favoriteManager = com.example.phoneshopapp.data.favorite.FavoriteManager.getInstance();
    favoriteManager.initialize(this);

    // Load product data
    loadProductData();

    // Setup click listeners
    setupClickListeners();
  }

  private void initViews() {
    toolbar = findViewById(R.id.toolbar);
    viewPagerProductImages = findViewById(R.id.viewPagerProductImages);
    layoutImageIndicator = findViewById(R.id.layoutImageIndicator);
    setupProductImagesPager();
    textProductName = findViewById(R.id.textProductName);
    textProductPrice = findViewById(R.id.textProductPrice);
    textProductCategory = findViewById(R.id.textProductCategory);
    textProductDescription = findViewById(R.id.textProductDescription);
    textQuantity = findViewById(R.id.textQuantity);
    btnAddToCart = findViewById(R.id.btnAddToCart);
    btnBuyNow = findViewById(R.id.btnBuyNow);
    btnPlus = findViewById(R.id.btnPlus);
    btnMinus = findViewById(R.id.btnMinus);
    btnFavorite = findViewById(R.id.btnFavorite);

    // Initialize Spec TextViews
    textSpecScreen = findViewById(R.id.textSpecScreen);
    textSpecProcessor = findViewById(R.id.textSpecProcessor);
    textSpecRam = findViewById(R.id.textSpecRam);
    textSpecStorage = findViewById(R.id.textSpecStorage);

    // Initialize variant UI components
    layoutVariantSection = findViewById(R.id.layoutVariantSection);
    textSelectedVariant = findViewById(R.id.textSelectedVariant);
    recyclerColorVariants = findViewById(R.id.recyclerColorVariants);
    recyclerStorageVariants = findViewById(R.id.recyclerStorageVariants);
    layoutAvailability = findViewById(R.id.layoutAvailability);
    textAvailability = findViewById(R.id.textAvailability);
    viewAvailabilityDot = findViewById(R.id.viewAvailabilityDot);

    // Initialize review UI components
    textAverageRating = findViewById(R.id.textAverageRating);
    textReviewCount = findViewById(R.id.textReviewCount);
    ratingBarAverage = findViewById(R.id.ratingBarAverage);
    buttonWriteReview = findViewById(R.id.buttonWriteReview);
    recyclerViewReviews = findViewById(R.id.recyclerViewReviews);
    textEmptyReviews = findViewById(R.id.textEmptyReviews);

    // Initialize variant repository
    variantRepository = new VariantRepository();
    allVariants = new ArrayList<>();

    // Setup RecyclerViews
    setupReviewRecyclerView();
    setupVariantRecyclerViews();
  }

  private void setupToolbar() {
    setSupportActionBar(toolbar);

    // Enable back button
    if (getSupportActionBar() != null) {
      getSupportActionBar().setDisplayHomeAsUpEnabled(true);
      getSupportActionBar().setDisplayShowHomeEnabled(true);
    }

    // Handle back button clicks
    toolbar.setNavigationOnClickListener(v -> {
      Log.d("ProductDetail", "Back button clicked");
      onBackPressed();
    });
  }

  private void loadProductData() {
    // Lấy product ID từ Intent (now String)
    String productId = getIntent().getStringExtra(EXTRA_PRODUCT_ID);

    if (productId == null || productId.isEmpty()) {
      Toast.makeText(this, "Không tìm thấy sản phẩm", Toast.LENGTH_SHORT).show();
      finish();
      return;
    }

    // Lấy thông tin sản phẩm từ Firebase
    productManager = ProductManager.getInstance();
    loadProductFromFirebase(productId);
  }

  private void loadProductFromFirebase(String productId) {
    productManager.loadProductsFromFirebase(new ProductManager.OnProductsLoadedListener() {
      @Override
      public void onSuccess(List<Product> products) {
        // Tìm product theo ID trong danh sách từ Firebase
        product = findProductById(products, productId);

        if (product == null) {
          Toast.makeText(ProductDetailActivity.this, "Không tìm thấy sản phẩm", Toast.LENGTH_SHORT).show();
          finish();
          return;
        }

        // Hiển thị thông tin sản phẩm
        displayProductInfo();
      }

      @Override
      public void onFailure(Exception e) {
        Toast.makeText(ProductDetailActivity.this, "Lỗi tải sản phẩm: " + e.getMessage(), Toast.LENGTH_LONG)
            .show();
        finish();
      }
    });
  }

  private Product findProductById(List<Product> products, String productId) {
    for (Product product : products) {
      if (product.getId() != null && product.getId().equals(productId)) {
        return product;
      }
    }
    return null;
  }

  private void displayProductInfo() {
    Log.d("ProductDetail", "=== DISPLAYING PRODUCT INFO ===");
    Log.d("ProductDetail", "Product Name: " + product.getName());
    Log.d("ProductDetail", "Product ID: " + product.getId());
    Log.d("ProductDetail", "Product Price: " + product.getPrice());
    Log.d("ProductDetail", "Product PriceVnd: " + product.getPriceVnd());
    Log.d("ProductDetail", "Product Category: " + product.getCategory());
    Log.d("ProductDetail", "Product ImageUrl: " + product.getImageUrl());
    Log.d("ProductDetail", "Product ImageResourceId: " + product.getImageResourceId());

    textProductName.setText(product.getName());
    textProductPrice.setText(product.getPrice());
    textProductCategory.setText(product.getCategory());
    textProductDescription.setText(product.getDescription());

    // Display technical specifications
    textSpecScreen.setText(product.getSpecScreen() != null ? product.getSpecScreen() : "N/A");
    textSpecProcessor.setText(product.getSpecProcessor() != null ? product.getSpecProcessor() : "N/A");
    textSpecRam.setText(product.getSpecRam() != null ? product.getSpecRam() : "N/A");
    textSpecStorage.setText(product.getSpecStorage() != null ? product.getSpecStorage() : "N/A");

    // getAllImageUrls() gộp imageUrls và imageUrl, loại trùng nên sản phẩm cũ
    // chỉ có một ảnh vẫn hiển thị bình thường
    displayProductImages(product.getAllImageUrls());

    // Update toolbar title
    if (getSupportActionBar() != null) {
      getSupportActionBar().setTitle(product.getName());
    }

    Log.d("ProductDetail", "Product info displayed successfully");

    // Check and update favorite state
    checkFavoriteState();

    // Load variants if product has variants
    if (product.isHasVariants()) {
      Log.d("ProductDetail", "Product has variants, loading...");
      loadProductVariants();
    } else {
      Log.d("ProductDetail", "Product has no variants");
      layoutVariantSection.setVisibility(android.view.View.GONE);
    }

    // Load reviews from Firebase
    loadRealReviews();
  }

  private void loadProductVariants() {
    variantRepository.loadVariantsByProductId(product.getId(),
        new VariantRepository.OnVariantsLoadedListener() {
          @Override
          public void onSuccess(List<ProductVariant> variants) {
            Log.d("ProductDetail", "Loaded " + variants.size() + " variants");
            allVariants.clear();
            allVariants.addAll(variants);

            if (!variants.isEmpty()) {
              layoutVariantSection.setVisibility(android.view.View.VISIBLE);
              displayVariants();
            } else {
              layoutVariantSection.setVisibility(android.view.View.GONE);
            }
          }

          @Override
          public void onFailure(Exception e) {
            Log.e("ProductDetail", "Failed to load variants", e);
            layoutVariantSection.setVisibility(android.view.View.GONE);
            Toast.makeText(ProductDetailActivity.this,
                "Lỗi tải phiên bản: " + e.getMessage(),
                Toast.LENGTH_SHORT).show();
          }
        });
  }

  private void displayVariants() {
    // Update adapters with variant data
    colorAdapter.setColors(allVariants);
    storageAdapter.setStorageOptions(allVariants);

    // Reset selection
    textSelectedVariant.setText("Vui lòng chọn phiên bản");
  }

  private void updateSelectedVariant() {
    // Find the variant matching selected color and storage/RAM
    if (selectedColor == null || selectedStorage == null || selectedRam == null) {
      selectedVariant = null;
      textSelectedVariant.setText("Vui lòng chọn phiên bản");
      layoutAvailability.setVisibility(android.view.View.GONE);
      return;
    }

    // Find matching variant
    for (ProductVariant variant : allVariants) {
      if (variant.getColor().equals(selectedColor) &&
          variant.getStorage().equals(selectedStorage) &&
          variant.getRam().equals(selectedRam)) {
        selectedVariant = variant;
        break;
      }
    }

    if (selectedVariant != null) {
      // Update display
      textSelectedVariant.setText("Đã chọn: " + selectedVariant.getShortName());

      // Update specs based on selected variant
      textSpecRam.setText(selectedVariant.getRam());
      textSpecStorage.setText(selectedVariant.getStorage());

      // Update availability
      updateAvailabilityDisplay();
    } else {
      textSelectedVariant.setText("Phiên bản đã chọn không có sẵn");
      layoutAvailability.setVisibility(android.view.View.GONE);
    }
  }

  private void updateAvailabilityDisplay() {
    if (selectedVariant == null) {
      layoutAvailability.setVisibility(android.view.View.GONE);
      return;
    }

    layoutAvailability.setVisibility(android.view.View.VISIBLE);

    if (selectedVariant.isInStock()) {
      textAvailability.setText("Còn hàng (" + selectedVariant.getStockQuantity() + " sản phẩm)");
      textAvailability.setTextColor(getColor(R.color.success_color));
      android.graphics.drawable.GradientDrawable dotDrawable = (android.graphics.drawable.GradientDrawable) viewAvailabilityDot
          .getBackground();
      dotDrawable.setColor(getColor(R.color.success_color));
    } else {
      textAvailability.setText("Hết hàng");
      textAvailability.setTextColor(getColor(R.color.error_color));
      android.graphics.drawable.GradientDrawable dotDrawable = (android.graphics.drawable.GradientDrawable) viewAvailabilityDot
          .getBackground();
      dotDrawable.setColor(getColor(R.color.error_color));
    }
  }

  // ================ Favorite Functionality ================
  
  private void checkFavoriteState() {
    if (product == null) return;
    
    // FavoriteManager.isFavorite() returns boolean directly
    isFavorite = favoriteManager.isFavorite(product.getId());
    updateFavoriteButton();
  }
  
  private void updateFavoriteButton() {
    if (btnFavorite == null) return;
    
    if (isFavorite) {
      btnFavorite.setIconResource(R.drawable.ic_favorite_filled);
      btnFavorite.setIconTint(android.content.res.ColorStateList.valueOf(getColor(R.color.favorite_active)));
    } else {
      btnFavorite.setIconResource(R.drawable.ic_favorite_border);
      btnFavorite.setIconTint(android.content.res.ColorStateList.valueOf(getColor(R.color.favorite_inactive)));
    }
  }
  
  private void toggleFavorite() {
    if (product == null) return;
    
    // Optimistic UI update
    isFavorite = !isFavorite;
    updateFavoriteButton();
    
    // Sync with backend using FavoriteManager.OnFavoriteOperationListener
    favoriteManager.toggleFavorite(product, new com.example.phoneshopapp.data.favorite.FavoriteManager.OnFavoriteOperationListener() {
      @Override
      public void onSuccess(String message) {
        // Silent success
      }
      
      @Override
      public void onFailure(String error) {
        // Revert on error
        isFavorite = !isFavorite;
        updateFavoriteButton();
        Toast.makeText(ProductDetailActivity.this, "Lỗi: " + error, Toast.LENGTH_SHORT).show();
      }
    });
  }
  
  // ================ End Favorite Functionality ================

  private void setupClickListeners() {
    // Favorite button
    if (btnFavorite != null) {
      btnFavorite.setOnClickListener(v -> toggleFavorite());
    }
    
    // Quantity controls
    if (btnPlus != null && textQuantity != null) {
      btnPlus.setOnClickListener(v -> {
        int q = getCurrentQuantity();
        if (q < 99) {
          textQuantity.setText(String.valueOf(q + 1));
        }
      });
    }

    if (btnMinus != null && textQuantity != null) {
      btnMinus.setOnClickListener(v -> {
        int q = getCurrentQuantity();
        if (q > 1) {
          textQuantity.setText(String.valueOf(q - 1));
        }
      });
    }

    // Add to Cart button
    btnAddToCart.setOnClickListener(v -> {
      Log.d("ProductDetail", "=== ADD TO CART BUTTON CLICKED ===");

      if (product == null) {
        Log.e("ProductDetail", "Product is null");
        Toast.makeText(this, "Sản phẩm không hợp lệ", Toast.LENGTH_SHORT).show();
        return;
      }

      // Validate variant selection if product has variants
      if (product.isHasVariants()) {
        if (selectedVariant == null) {
          Toast.makeText(this, "Vui lòng chọn phiên bản sản phẩm (màu sắc, dung lượng, RAM) trước khi thêm vào giỏ hàng",
              Toast.LENGTH_LONG).show();
          return;
        }

        if (!selectedVariant.isInStock()) {
          Toast.makeText(this, "Phiên bản sản phẩm đã chọn đã hết hàng", Toast.LENGTH_SHORT).show();
          return;
        }

        Log.d("ProductDetail", "Selected Variant: " + selectedVariant.getShortName());
        Log.d("ProductDetail", "Variant ID: " + selectedVariant.getVariantId());
      }

      Log.d("ProductDetail", "Product: " + product.getName());
      Log.d("ProductDetail", "Product ID: " + product.getId());
      Log.d("ProductDetail", "Product Price: " + product.getPrice());

      int quantity = getCurrentQuantity();
      Log.d("ProductDetail", "Quantity: " + quantity);

      // Check stock quantity for variant
      if (selectedVariant != null && quantity > selectedVariant.getStockQuantity()) {
        Toast.makeText(this, "Chỉ còn " + selectedVariant.getStockQuantity() + " sản phẩm",
            Toast.LENGTH_SHORT).show();
        return;
      }

      // Disable button to prevent multiple clicks
      btnAddToCart.setEnabled(false);
      btnAddToCart.setText("Đang thêm...");

      // Debug: Verify CartManager state
      debugCartManagerState();

      // Debug: Test creating CartItem first
      debugCreateCartItem(product, quantity);

      cartManager.addToCart(product, quantity, selectedVariant, new CartManager.OnCartOperationListener() {
        @Override
        public void onSuccess(String message) {
          Log.d("ProductDetail", "Add to cart SUCCESS: " + message);
          runOnUiThread(() -> {
            Toast.makeText(ProductDetailActivity.this, message, Toast.LENGTH_SHORT).show();
            btnAddToCart.setEnabled(true);
            btnAddToCart.setText("Thêm vào giỏ hàng");
          });
        }

        @Override
        public void onFailure(String error) {
          Log.e("ProductDetail", "Add to cart FAILED: " + error);
          runOnUiThread(() -> {
            Toast.makeText(ProductDetailActivity.this, error, Toast.LENGTH_LONG).show();
            btnAddToCart.setEnabled(true);
            btnAddToCart.setText("Thêm vào giỏ hàng");
          });
        }
      });
    });

    // Buy Now button
    btnBuyNow.setOnClickListener(v -> {
      if (product == null) {
        Toast.makeText(this, "Sản phẩm không hợp lệ", Toast.LENGTH_SHORT).show();
        return;
      }

      // Validate variant selection if product has variants
      if (product.isHasVariants()) {
        if (selectedVariant == null) {
          Toast.makeText(this, "Vui lòng chọn phiên bản sản phẩm (màu sắc, dung lượng, RAM) trước khi mua",
              Toast.LENGTH_LONG).show();
          return;
        }

        if (!selectedVariant.isInStock()) {
          Toast.makeText(this, "Phiên bản sản phẩm đã chọn đã hết hàng", Toast.LENGTH_SHORT).show();
          return;
        }
      }

      int quantity = getCurrentQuantity();

      // Check stock quantity for variant
      if (selectedVariant != null && quantity > selectedVariant.getStockQuantity()) {
        Toast.makeText(this, "Chỉ còn " + selectedVariant.getStockQuantity() + " sản phẩm",
            Toast.LENGTH_SHORT).show();
        return;
      }

      // First add to cart, then proceed to checkout
      btnBuyNow.setEnabled(false);
      btnBuyNow.setText("Đang xử lý...");

      cartManager.addToCart(product, quantity, selectedVariant, new CartManager.OnCartOperationListener() {
        @Override
        public void onSuccess(String message) {
          runOnUiThread(() -> {
            Toast.makeText(ProductDetailActivity.this, "Đã thêm vào giỏ hàng",
                Toast.LENGTH_SHORT).show();
            btnBuyNow.setEnabled(true);
            btnBuyNow.setText("Mua ngay");
            
            // Navigate to CartActivity with auto-selection info via Intent
            Intent cartIntent = new Intent(ProductDetailActivity.this, CartActivity.class);
            cartIntent.putExtra("AUTO_SELECT_PRODUCT_ID", product.getId());
            cartIntent.putExtra("AUTO_SELECT_VARIANT_ID", selectedVariant != null ? selectedVariant.getVariantId() : "");
            startActivity(cartIntent);
          });
        }

        @Override
        public void onFailure(String error) {
          runOnUiThread(() -> {
            Toast.makeText(ProductDetailActivity.this, error, Toast.LENGTH_LONG).show();
            btnBuyNow.setEnabled(true);
            btnBuyNow.setText("Mua ngay");
          });
        }
      });
    });

    // Write Review button - DISABLED: Users must review through MyOrders only
    // User can only review after order is DELIVERED
    buttonWriteReview.setVisibility(android.view.View.GONE);
    // Alternative: show but disable
    // buttonWriteReview.setEnabled(false);
    // buttonWriteReview.setText("Mua hàng để đánh giá");
  }

  /** Gắn adapter và lắng nghe đổi trang để cập nhật chấm chỉ báo. */
  private void setupProductImagesPager() {
    productImagesAdapter = new ProductImagesAdapter();
    viewPagerProductImages.setAdapter(productImagesAdapter);

    productImagesAdapter.setOnImageClickListener(this::openFullscreenViewer);

    viewPagerProductImages.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
      @Override
      public void onPageSelected(int position) {
        updateIndicatorSelection(position);
      }
    });
  }

  /**
   * Đổ danh sách ảnh vào ViewPager và dựng lại dải chấm chỉ báo.
   *
   * @param urls danh sách ảnh, rỗng thì hiện ảnh giữ chỗ
   */
  private void displayProductImages(List<String> urls) {
    productImagesAdapter.updateImages(urls);
    buildImageIndicator(urls != null ? urls.size() : 0);
  }

  /**
   * Dựng dải chấm chỉ báo.
   *
   * <p>
   * Chỉ hiện khi có từ 2 ảnh trở lên — một chấm đơn độc không mang thông tin gì
   * mà còn che mất ảnh.
   * </p>
   *
   * @param count số ảnh thật
   */
  private void buildImageIndicator(int count) {
    if (count < 2) {
      layoutImageIndicator.removeAllViews();
      layoutImageIndicator.setVisibility(android.view.View.GONE);
      return;
    }

    layoutImageIndicator.setVisibility(android.view.View.VISIBLE);
    buildIndicatorDots(layoutImageIndicator, count, 0);
  }

  /**
   * Dựng dải chấm chỉ báo vào một container.
   *
   * <p>
   * Dùng chung cho ảnh ở màn chi tiết và ảnh toàn màn hình. Chấm đang chọn to và
   * đậm hơn nhờ selector trong drawable/image_indicator_dot.xml.
   * </p>
   *
   * @param container container chứa các chấm
   * @param count     số ảnh
   * @param selected  vị trí đang xem
   */
  private void buildIndicatorDots(LinearLayout container, int count, int selected) {
    container.removeAllViews();

    // Một chấm đơn độc không mang thông tin gì mà còn che mất ảnh
    if (count < 2) {
      container.setVisibility(android.view.View.GONE);
      return;
    }

    container.setVisibility(android.view.View.VISIBLE);
    int spacing = Math.round(4 * getResources().getDisplayMetrics().density);

    for (int i = 0; i < count; i++) {
      android.view.View dot = new android.view.View(this);
      LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
          android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
          android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
      params.setMargins(spacing, 0, spacing, 0);

      dot.setLayoutParams(params);
      dot.setBackgroundResource(R.drawable.image_indicator_dot);
      dot.setSelected(i == selected);

      container.addView(dot);
    }
  }

  /** Tô đậm chấm ứng với trang đang xem ở màn chi tiết. */
  private void updateIndicatorSelection(int position) {
    updateDotSelection(layoutImageIndicator, position);
  }

  /** Tô đậm chấm ứng với trang đang xem trong một container bất kỳ. */
  private void updateDotSelection(LinearLayout container, int position) {
    for (int i = 0; i < container.getChildCount(); i++) {
      container.getChildAt(i).setSelected(i == position);
    }
  }

  /**
   * Mở chế độ xem ảnh toàn màn hình.
   *
   * <p>
   * Dùng Dialog thay vì Activity riêng: nhẹ hơn, không phải khai báo trong
   * manifest, và đóng lại là về đúng vị trí cũ.
   * </p>
   *
   * @param startPosition ảnh đang xem ở màn chi tiết, mở đúng ảnh đó
   */
  private void openFullscreenViewer(int startPosition) {
    List<String> urls = product != null ? product.getAllImageUrls() : new ArrayList<>();
    if (urls.isEmpty()) {
      return;
    }

    Dialog dialog = new Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
    dialog.setContentView(R.layout.dialog_fullscreen_image);

    ViewPager2 pager = dialog.findViewById(R.id.viewPagerFullscreen);
    LinearLayout indicator = dialog.findViewById(R.id.layoutFullscreenIndicator);
    android.view.View root = dialog.findViewById(R.id.rootFullscreen);
    android.view.View btnClose = dialog.findViewById(R.id.btnCloseFullscreen);

    ProductImagesAdapter adapter = new ProductImagesAdapter(
        R.layout.item_product_image_fullscreen, R.id.imageFullscreen);
    adapter.updateImages(urls);
    pager.setAdapter(adapter);
    pager.setCurrentItem(startPosition, false);

    buildIndicatorDots(indicator, urls.size(), startPosition);
    pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
      @Override
      public void onPageSelected(int position) {
        updateDotSelection(indicator, position);
      }
    });

    // Nhấn nền hoặc nút X để đóng. Nhấn vào chính ảnh thì không đóng,
    // tránh đóng nhầm khi người dùng chỉ muốn xem kỹ.
    root.setOnClickListener(v -> dialog.dismiss());
    btnClose.setOnClickListener(v -> dialog.dismiss());

    dialog.show();
  }

  private void setupReviewRecyclerView() {
    reviewList = new ArrayList<>();
    reviewAdapter = new ReviewAdapter(this, reviewList);
    recyclerViewReviews.setLayoutManager(new LinearLayoutManager(this));
    recyclerViewReviews.setAdapter(reviewAdapter);
  }

  private void setupVariantRecyclerViews() {
    // Setup color variants RecyclerView
    colorAdapter = new ColorVariantAdapter((color, position) -> {
      selectedColor = color;
      updateSelectedVariant();
    });
    recyclerColorVariants.setLayoutManager(
        new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
    recyclerColorVariants.setAdapter(colorAdapter);

    // Setup storage variants RecyclerView
    storageAdapter = new StorageVariantAdapter((storage, ram, position) -> {
      selectedStorage = storage;
      selectedRam = ram;
      updateSelectedVariant();
    });
    recyclerStorageVariants.setLayoutManager(
        new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
    recyclerStorageVariants.setAdapter(storageAdapter);
  }

  /**
   * Load reviews from Firebase for the current product
   * Replaces loadSampleReviews() - now using real data
   */
  private void loadRealReviews() {
    if (product == null || product.getId() == null) {
      Log.w("ProductDetail", "Cannot load reviews: product or product ID is null");
      return;
    }

    String productId = product.getId();
    Log.d("ProductDetail", "========== LOADING REVIEWS ==========");
    Log.d("ProductDetail", "Product ID: " + productId);
    Log.d("ProductDetail", "Product Name: " + product.getName());

    reviewManager.loadProductReviews(productId, new ReviewListCallback() {
      @Override
      public void onSuccess(List<com.example.phoneshopapp.models.Review> reviews) {
        Log.d("ProductDetail", "✅ Reviews loaded successfully from Firebase");
        Log.d("ProductDetail", "Total reviews received: " + reviews.size());
        
        runOnUiThread(() -> {
          reviewList.clear();
          
          // Log each review for debugging
          for (int i = 0; i < reviews.size(); i++) {
            com.example.phoneshopapp.models.Review modelReview = reviews.get(i);
            Log.d("ProductDetail", String.format("Review #%d: user=%s, rating=%.1f, comment=%s", 
              i + 1, 
              modelReview.getUserName(), 
              modelReview.getRating(), 
              modelReview.getComment()));
          }
          
          // ReviewManager đã trả về đúng models.Review nên dùng thẳng,
          // không còn phải chuyển đổi qua lớp Review trùng lặp ở package "model"
          reviewList.addAll(reviews);

          Log.d("ProductDetail", "Loaded reviews into adapter: " + reviewList.size());
          updateReviewSummary();
          updateReviewsDisplay();
          Log.d("ProductDetail", "========== REVIEWS DISPLAY UPDATED ==========");
        });
      }

      @Override
      public void onError(String error) {
        Log.e("ProductDetail", "❌ Failed to load reviews: " + error);
        Log.e("ProductDetail", "Error details: " + error);
        runOnUiThread(() -> {
          reviewList.clear();
          updateReviewSummary();
          updateReviewsDisplay();
          Toast.makeText(ProductDetailActivity.this, 
            "Không thể tải đánh giá: " + error, 
            Toast.LENGTH_SHORT).show();
        });
      }
    });
  }

  private void updateReviewSummary() {
    if (reviewList.isEmpty()) {
      textAverageRating.setText("0.0");
      textReviewCount.setText("(0 đánh giá)");
      ratingBarAverage.setRating(0);
      return;
    }

    // Calculate average rating using ReviewManager
    float averageRating = reviewManager.calculateAverageRating(reviewList);

    textAverageRating.setText(String.format("%.1f", averageRating));
    textReviewCount.setText(String.format("(%d đánh giá)", reviewList.size()));
    ratingBarAverage.setRating(averageRating);
  }

  private void updateReviewsDisplay() {
    if (reviewList.isEmpty()) {
      recyclerViewReviews.setVisibility(android.view.View.GONE);
      textEmptyReviews.setVisibility(android.view.View.VISIBLE);
    } else {
      recyclerViewReviews.setVisibility(android.view.View.VISIBLE);
      textEmptyReviews.setVisibility(android.view.View.GONE);
      reviewAdapter.updateReviews(reviewList);
    }
  }

  private void showWriteReviewDialog() {
    Dialog dialog = new Dialog(this);
    dialog.setContentView(R.layout.dialog_write_review);
    dialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);

    RatingBar ratingBarInput = dialog.findViewById(R.id.ratingBarInput);
    EditText editTextComment = dialog.findViewById(R.id.editTextComment);
    Button buttonSubmitReview = dialog.findViewById(R.id.buttonSubmitReview);

    buttonSubmitReview.setOnClickListener(v -> {
      float rating = ratingBarInput.getRating();
      String comment = editTextComment.getText().toString().trim();

      if (rating == 0) {
        Toast.makeText(this, "Vui lòng chọn số sao đánh giá", Toast.LENGTH_SHORT).show();
        return;
      }

      if (comment.isEmpty()) {
        Toast.makeText(this, "Vui lòng nhập nhận xét", Toast.LENGTH_SHORT).show();
        return;
      }

      // Add new review (in real app, save to Firebase)
      UserManager userManager = UserManager.getInstance(this);
      String userName = userManager.isLoggedIn() ? userManager.getCurrentUserId() : "Khách hàng";

      // models.Review nhận thêm orderId ở đầu; đánh giá tạo tại chỗ chưa gắn đơn nào
      Review newReview = new Review(null, "currentUser", userName, product.getId(), rating, comment);
      // Constructor rút gọn của models.Review mặc định bật cờ đã mua hàng,
      // giữ nguyên hành vi cũ (chưa xác minh) cho đánh giá tạo tại chỗ
      newReview.setVerifiedPurchase(false);
      reviewList.add(0, newReview); // Add to top

      updateReviewSummary();
      updateReviewsDisplay();

      Toast.makeText(this, "Đánh giá đã được gửi thành công!", Toast.LENGTH_SHORT).show();
      dialog.dismiss();
    });

    dialog.show();
  }

  private int getCurrentQuantity() {
    try {
      String txt = textQuantity != null ? textQuantity.getText().toString().trim() : "1";
      int q = Integer.parseInt(txt);
      return Math.max(1, Math.min(q, 99));
    } catch (Exception e) {
      return 1;
    }
  }

  // Debug method to check CartManager state
  private void debugCartManagerState() {
    Log.d("ProductDetail", "=== DEBUGGING CART MANAGER STATE ===");
    if (cartManager == null) {
      Log.e("ProductDetail", "CartManager is NULL!");
      return;
    }

    Log.d("ProductDetail", "CartManager instance: " + cartManager.toString());

    // Check UserManager state
    UserManager userManager = UserManager.getInstance(this);
    Log.d("ProductDetail", "UserManager isLoggedIn: " + userManager.isLoggedIn());
    if (userManager.isLoggedIn()) {
      Log.d("ProductDetail", "Current User ID: " + userManager.getCurrentUserId());
    }
  }

  // Debug method to test creating CartItem
  private void debugCreateCartItem(Product product, int quantity) {
    Log.d("ProductDetail", "=== DEBUGGING CART ITEM CREATION ===");
    try {
      UserManager userManager = UserManager.getInstance(this);
      String userId = userManager.getCurrentUserId();

      Log.d("ProductDetail", "About to create CartItem with:");
      Log.d("ProductDetail", "- UserId: " + userId);
      Log.d("ProductDetail", "- Product: " + (product != null ? product.getName() : "NULL"));
      Log.d("ProductDetail", "- Quantity: " + quantity);

      if (product != null && userId != null) {
        CartItem testItem = new CartItem(userId, product, quantity);
        Log.d("ProductDetail", "✅ CartItem created successfully in debug test");
        Log.d("ProductDetail", "CartItem productName: " + testItem.getProductName());
        Log.d("ProductDetail", "CartItem userId: " + testItem.getUserId());
      } else {
        Log.e("ProductDetail", "❌ Cannot create CartItem - product or userId is null");
      }
    } catch (Exception e) {
      Log.e("ProductDetail", "❌ Error creating CartItem in debug test", e);
    }
  }

  @Override
  public boolean onSupportNavigateUp() {
    Log.d("ProductDetail", "onSupportNavigateUp called");
    onBackPressed();
    return true;
  }

  @Override
  public void onBackPressed() {
    Log.d("ProductDetail", "onBackPressed called - returning to previous activity");
    super.onBackPressed();
    // This will return to the previous activity (MainActivity or wherever user came
    // from)
    finish();
  }
}