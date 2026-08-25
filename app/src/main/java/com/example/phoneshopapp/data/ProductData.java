package com.example.phoneshopapp.data;

import android.util.Log;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.example.phoneshopapp.Product;
import com.example.phoneshopapp.R;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldPath;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import java.util.ArrayList;
import java.util.List;

public class ProductData {

  private static final String TAG = "ProductData";
  private static final String FIREBASE_COLLECTION = FirestoreCollections.PHONES;

  // Static list để giữ dữ liệu giữa các lần gọi
  private static List<Product> productList = null;
  private static boolean isLoadingFromFirebase = false;
  private static long lastFirebaseLoadTime = 0;
  private static final long FIREBASE_CACHE_DURATION = 1 * 60 * 1000; // 1 phút cache Firebase data để data luôn mới

  // Interface cho callback khi load data từ Firebase
  public interface OnProductsLoadedListener {
    void onSuccess(List<Product> products);

    void onFailure(Exception e);
  }

  /**
   * Số sản phẩm mỗi trang.
   *
   * <p>
   * 20 là khoảng hai màn hình lưới hai cột — đủ để người dùng cuộn một lúc mới
   * chạm đáy, mà vẫn nhỏ hơn nhiều so với việc kéo cả collection về như trước.
   * </p>
   */
  public static final int PAGE_SIZE = 20;

  /** Kết quả tải một trang sản phẩm. */
  public interface OnPageLoadedListener {
    void onSuccess(@NonNull ProductPage page);

    void onFailure(Exception e);
  }

  /** Kết quả tra cứu đúng một sản phẩm. */
  public interface OnSingleProductLoadedListener {
    void onSuccess(@NonNull Product product);

    void onFailure(Exception e);
  }

  /**
   * Tải một trang sản phẩm.
   *
   * <p>
   * Sắp xếp theo mã document chứ không theo một field nào: mã document luôn tồn
   * tại, luôn duy nhất, và KHÔNG cần dựng index — sắp theo field thường thì
   * document nào thiếu field đó sẽ bị Firestore loại khỏi kết quả, tức là sản
   * phẩm biến mất khỏi danh sách mà không có lỗi nào báo ra. Đây cũng đúng bằng
   * thứ tự mặc định mà bản tải toàn bộ trước đây trả về, nên giao diện không đảo
   * lộn.
   * </p>
   *
   * @param startAfter document cuối của trang trước, null nếu đây là trang đầu
   */
  public static void loadPage(@Nullable DocumentSnapshot startAfter,
                              @NonNull OnPageLoadedListener listener) {
    Query query = FirebaseFirestore.getInstance()
        .collection(FIREBASE_COLLECTION)
        .orderBy(FieldPath.documentId())
        .limit(PAGE_SIZE);

    if (startAfter != null) {
      query = query.startAfter(startAfter);
    }

    query.get()
        .addOnSuccessListener(snapshot -> {
          List<DocumentSnapshot> docs = snapshot.getDocuments();
          List<Product> products = new ArrayList<>();

          for (DocumentSnapshot doc : docs) {
            Product product = documentToProduct(doc);
            if (product != null) {
              products.add(product);
            } else {
              Log.e(TAG, "Bo qua document khong doc duoc: " + doc.getId());
            }
          }

          DocumentSnapshot lastVisible = docs.isEmpty() ? null : docs.get(docs.size() - 1);

          // Trả về ít hơn một trang đầy nghĩa là đã chạm đáy collection
          boolean hasMore = docs.size() >= PAGE_SIZE;

          Log.d(TAG, "Tai trang: " + products.size() + " san pham, con nua: " + hasMore);
          listener.onSuccess(new ProductPage(products, lastVisible, hasMore));
        })
        .addOnFailureListener(e -> {
          Log.e(TAG, "Loi tai trang san pham", e);
          listener.onFailure(new Exception(toUserMessage(e)));
        });
  }

  /**
   * Đọc đúng một sản phẩm theo mã.
   *
   * <p>
   * Bản cũ tải cả collection rồi lọc trong bộ nhớ để tìm một sản phẩm — mỗi lần
   * mở chi tiết đơn có bao nhiêu dòng hàng là tốn bấy nhiêu lần quét toàn bộ
   * kho. Đọc thẳng document chỉ tốn đúng một lượt đọc, và còn hoạt động cả với
   * sản phẩm nằm ngoài trang đầu tiên.
   * </p>
   */
  public static void loadProductById(@NonNull String productId,
                                     @NonNull OnSingleProductLoadedListener listener) {
    FirebaseFirestore.getInstance()
        .collection(FIREBASE_COLLECTION)
        .document(productId)
        .get()
        .addOnSuccessListener(doc -> {
          if (!doc.exists()) {
            listener.onFailure(new Exception("Không tìm thấy sản phẩm " + productId));
            return;
          }

          Product product = documentToProduct(doc);
          if (product == null) {
            listener.onFailure(new Exception("Dữ liệu sản phẩm không đọc được"));
            return;
          }
          listener.onSuccess(product);
        })
        .addOnFailureListener(e -> {
          Log.e(TAG, "Loi doc san pham " + productId, e);
          listener.onFailure(new Exception(toUserMessage(e)));
        });
  }

  /** Đổi lỗi Firestore thành câu tiếng Việt hiện được cho người dùng. */
  private static String toUserMessage(Exception e) {
    if (e.getMessage() != null && e.getMessage().contains("offline")) {
      return "Thiết bị đang offline. Vui lòng kết nối mạng và thử lại.";
    }
    return "Không thể kết nối đến máy chủ. Vui lòng kiểm tra kết nối mạng và thử lại.";
  }

  // Kiểm tra xem có nên load lại từ Firebase không
  private static boolean shouldReloadFromFirebase() {
    return productList == null ||
        (System.currentTimeMillis() - lastFirebaseLoadTime) > FIREBASE_CACHE_DURATION;
  }

  // Load products từ Firebase
  public static void loadProductsFromFirebase(OnProductsLoadedListener listener) {
    // Nếu đang loading thì đợi
    if (isLoadingFromFirebase) {
      Log.d(TAG, "Already loading from Firebase, please wait...");
      return;
    }

    // Nếu có cache và chưa hết hạn thì dùng cache
    if (!shouldReloadFromFirebase() && productList != null && !productList.isEmpty()) {
      Log.d(TAG, "Using cached Firebase data (" + productList.size() + " products)");
      listener.onSuccess(new ArrayList<>(productList));
      return;
    }

    isLoadingFromFirebase = true;
    FirebaseFirestore db = FirebaseFirestore.getInstance();

    Log.d(TAG, "Loading products from Firebase PhoneDB collection...");
    Log.d(TAG, "Firebase instance: " + db.toString());

    db.collection(FIREBASE_COLLECTION)
        .get()
        .addOnSuccessListener(queryDocumentSnapshots -> {
          List<Product> firebaseProducts = new ArrayList<>();

          Log.d(TAG, "Firebase query successful. Documents count: " + queryDocumentSnapshots.size());

          for (DocumentSnapshot doc : queryDocumentSnapshots) {
            try {
              // Log raw data from Firebase for debugging
              Log.d(TAG, "Raw Firebase document ID: " + doc.getId());
              Log.d(TAG, "Raw Firebase data: " + doc.getData());

              Product product = documentToProduct(doc);
              if (product != null) {
                firebaseProducts.add(product);
                Log.d(TAG, "Loaded product: ID=" + product.getId() + ", Name=" + product.getName() +
                    ", DocID=" + doc.getId() + ", Brand=" + product.getBrand() +
                    ", HasVariants=" + product.isHasVariants());
              } else {
                Log.e(TAG, "Failed to convert document to Product object. Document ID: " + doc.getId());
              }
            } catch (Exception e) {
              Log.e(TAG, "Error parsing document " + doc.getId(), e);
              Log.e(TAG, "Document data: " + doc.getData());
            }
          }

          // Cập nhật static list với dữ liệu từ Firebase
          productList = firebaseProducts;
          lastFirebaseLoadTime = System.currentTimeMillis();
          isLoadingFromFirebase = false;

          Log.d(TAG, "Successfully loaded " + firebaseProducts.size() + " products from Firebase");

          // Chỉ dùng dữ liệu Firebase - nếu Firebase trống thì báo lỗi
          if (firebaseProducts.isEmpty()) {
            Log.w(TAG, "No products found in Firebase database");
            listener.onFailure(new Exception("Không tìm thấy sản phẩm nào trên hệ thống. Vui lòng thử lại sau."));
          } else {
            listener.onSuccess(new ArrayList<>(firebaseProducts));
          }
        })
        .addOnFailureListener(e -> {
          Log.e(TAG, "Error loading products from Firebase", e);
          isLoadingFromFirebase = false;

          // Chỉ trả về lỗi thực tế, không có fallback
          String errorMessage = "Không thể kết nối đến máy chủ. Vui lòng kiểm tra kết nối mạng và thử lại.";
          if (e.getMessage() != null && e.getMessage().contains("offline")) {
            errorMessage = "Thiết bị đang offline. Vui lòng kết nối mạng và thử lại.";
          }

          listener.onFailure(new Exception(errorMessage));
        });
  }

  // Clear cache để force reload từ Firebase
  public static void clearCache() {
    productList = null;
    lastFirebaseLoadTime = 0;
    isLoadingFromFirebase = false;
    Log.d(TAG, "ProductData cache cleared");
  }

  // Force refresh từ Firebase
  public static void forceRefreshFromFirebase(OnProductsLoadedListener listener) {
    clearCache();
    loadProductsFromFirebase(listener);
  }

  // Helper method to convert Firestore document to Product object
  private static Product documentToProduct(DocumentSnapshot doc) {
    try {
      Product product = new Product();

      // Set document ID as product ID
      String documentId = doc.getId();
      product.setId(documentId);

      // Set all other fields from document
      product.setName(doc.getString("name"));
      product.setPrice(doc.getString("price"));
      product.setImageUrl(doc.getString("imageUrl"));
      product.setDescription(doc.getString("description"));
      product.setCategory(doc.getString("category"));
      product.setBrand(doc.getString("brand"));
      product.setSpecScreen(doc.getString("specScreen"));
      product.setSpecProcessor(doc.getString("specProcessor"));
      product.setSpecRam(doc.getString("specRam"));
      product.setSpecStorage(doc.getString("specStorage"));

      // Handle nullable boolean fields
      Boolean isFeatured = doc.getBoolean("isFeatured");
      if (isFeatured != null) {
        product.setFeatured(isFeatured);
      }

      Boolean isBestDeal = doc.getBoolean("isBestDeal");
      if (isBestDeal != null) {
        product.setBestDeal(isBestDeal);
      }

      Boolean hasVariants = doc.getBoolean("hasVariants");
      if (hasVariants != null) {
        product.setHasVariants(hasVariants);
      }

      // Handle numeric fields
      Long stockQuantity = doc.getLong("stockQuantity");
      if (stockQuantity != null) {
        product.setStockQuantity(stockQuantity.intValue());
      }

      Long imageResourceId = doc.getLong("imageResourceId");
      if (imageResourceId != null) {
        product.setImageResourceId(imageResourceId.intValue());
      }

      // Ưu tiên field priceVnd đã migrate trên Firestore; nếu document cũ chưa có
      // thì suy ra từ chuỗi price (setPrice() ở trên đã tự parse sẵn)
      Long priceVnd = doc.getLong("priceVnd");
      if (priceVnd != null) {
        product.setPriceVnd(priceVnd);
      }

      // Điểm đánh giá. Trước phase 6.3 hai field này bị bỏ quên ở đây dù
      // ReviewRepositoryImpl vẫn ghi đều lên Firestore, nên mọi màn hình đều
      // hiện 0 sao và bộ lọc "đánh giá tối thiểu" lọc sạch cả kho.
      Double averageRating = doc.getDouble("averageRating");
      if (averageRating != null) {
        product.setAverageRating(averageRating.floatValue());
      }

      Long totalReviews = doc.getLong("totalReviews");
      if (totalReviews != null) {
        product.setTotalReviews(totalReviews.intValue());
      }

      // Ngày đăng và số đã bán — hai cột dữ liệu cho sắp xếp ở màn tìm kiếm.
      // Sản phẩm cũ không có thì để null/0, SearchEngine tự xử lý.
      product.setCreatedAt(doc.getDate("createdAt"));

      Long soldCount = doc.getLong("soldCount");
      if (soldCount != null) {
        product.setSoldCount(soldCount);
      }

      // Danh sách ảnh (phase 3.1). Sản phẩm cũ chưa có field này thì bỏ qua,
      // getAllImageUrls() sẽ tự lùi về imageUrl đơn.
      Object imageUrlsObj = doc.get("imageUrls");
      if (imageUrlsObj instanceof List) {
        List<String> urls = new ArrayList<>();
        for (Object item : (List<?>) imageUrlsObj) {
          if (item instanceof String && !((String) item).trim().isEmpty()) {
            urls.add((String) item);
          }
        }
        if (!urls.isEmpty()) {
          product.setImageUrls(urls);
        }
      }

      return product;
    } catch (Exception e) {
      Log.e(TAG, "Error converting document to Product: " + doc.getId(), e);
      return null;
    }
  }
}