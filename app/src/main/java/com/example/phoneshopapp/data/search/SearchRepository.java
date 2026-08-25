package com.example.phoneshopapp.data.search;

import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.phoneshopapp.Product;
import com.example.phoneshopapp.data.FirestoreCollections;
import com.example.phoneshopapp.data.ProductData;
import com.example.phoneshopapp.data.ProductPage;
import com.example.phoneshopapp.models.ProductVariant;
import com.example.phoneshopapp.data.variant.VariantRepository;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Nguồn dữ liệu cho màn tìm kiếm.
 *
 * <p>
 * Ba thứ, mỗi thứ tải nhiều nhất một lần cho mỗi phiên:
 * </p>
 * <ol>
 *   <li><b>Danh mục sản phẩm</b> — quét theo trang bằng chính
 *       {@link ProductData#loadPage} của phase 6.1, có trần
 *       {@value #MAX_CORPUS} sản phẩm để một kho phình to bất ngờ không kéo theo
 *       hàng nghìn lượt đọc.</li>
 *   <li><b>Từ khoá phổ biến</b> — đúng một document {@code config/trending_keywords},
 *       tức một lượt đọc.</li>
 *   <li><b>Tồn kho theo biến thể</b> — chỉ tải khi người dùng thật sự bật bộ lọc
 *       còn hàng / hết hàng.</li>
 * </ol>
 *
 * <p>
 * Bộ nhớ đệm để ở cấp lớp (static) chứ không theo từng màn: mở tìm kiếm, thoát
 * ra xem một sản phẩm rồi quay lại là chuyện xảy ra liên tục, mỗi lần quét lại
 * cả kho thì Spark plan hết 50.000 lượt đọc trong ngày rất nhanh. Firestore đã
 * bật lưu trữ ngoại tuyến ở {@code PhoneShopApplication} nên ngay cả lần quét
 * sau khi hết hạn đệm phần lớn cũng lấy từ máy.
 * </p>
 */
public final class SearchRepository {

    private static final String TAG = "SearchRepository";

    /**
     * Trần số sản phẩm kéo về máy để tìm kiếm.
     *
     * <p>
     * 300 sản phẩm ~ 15 lượt truy vấn theo trang, thừa sức cho một cửa hàng demo
     * mà vẫn chặn được trường hợp ai đó seed nhầm vài nghìn document.
     * </p>
     */
    private static final int MAX_CORPUS = 300;

    /** Hạn dùng của bộ nhớ đệm: đủ lâu cho một phiên tìm kiếm, đủ ngắn để không ôm giá cũ. */
    private static final long CACHE_TTL_MS = 5 * 60 * 1000L;

    private static final String TRENDING_DOC_ID = "trending_keywords";
    private static final String TRENDING_FIELD = "keywords";

    /** Số từ khoá phổ biến hiện tối đa, tránh dải chip dài lê thê. */
    private static final int MAX_TRENDING = 8;

    @Nullable
    private static List<Product> cachedCorpus;
    private static long cachedCorpusAt;

    @Nullable
    private static Map<String, Integer> cachedStockByProduct;

    @Nullable
    private static List<String> cachedTrending;

    public interface CorpusCallback {
        void onSuccess(@NonNull List<Product> products);

        void onFailure(Exception e);
    }

    /** Từ khoá phổ biến chỉ là trang trí: hỏng thì im lặng trả về rỗng, không báo lỗi. */
    public interface KeywordsCallback {
        void onLoaded(@NonNull List<String> keywords);
    }

    public interface StockCallback {
        void onSuccess(@NonNull Map<String, Integer> stockByProductId);

        void onFailure(Exception e);
    }

    private SearchRepository() {
        // Lớp tiện ích, mọi thứ static vì bộ nhớ đệm dùng chung cả app
    }

    // -------------------------------------------------------------------------
    // Danh mục sản phẩm
    // -------------------------------------------------------------------------

    /** Tải danh mục sản phẩm để tìm kiếm, dùng lại bộ nhớ đệm nếu còn hạn. */
    public static void loadCorpus(@NonNull CorpusCallback callback) {
        if (cachedCorpus != null
                && System.currentTimeMillis() - cachedCorpusAt < CACHE_TTL_MS) {
            Log.d(TAG, "Dung lai danh muc trong bo nho: " + cachedCorpus.size() + " san pham");
            callback.onSuccess(new ArrayList<>(cachedCorpus));
            return;
        }

        List<Product> accumulator = new ArrayList<>();
        fetchNextPage(null, accumulator, callback);
    }

    /** Bỏ đệm để lần tìm kiếm sau lấy dữ liệu mới. */
    public static void invalidate() {
        cachedCorpus = null;
        cachedCorpusAt = 0L;
        cachedStockByProduct = null;
    }

    /**
     * Quét lần lượt từng trang cho tới khi hết hàng hoặc chạm trần.
     *
     * <p>
     * Gọi đệ quy trong callback chứ không bắn song song: trang sau cần con trỏ
     * {@code lastVisible} của trang trước, bắn cùng lúc thì không có con trỏ mà
     * dùng.
     * </p>
     */
    private static void fetchNextPage(@Nullable DocumentSnapshot cursor,
                                      @NonNull List<Product> accumulator,
                                      @NonNull CorpusCallback callback) {
        ProductData.loadPage(cursor, new ProductData.OnPageLoadedListener() {
            @Override
            public void onSuccess(@NonNull ProductPage page) {
                accumulator.addAll(page.getProducts());

                boolean reachedCap = accumulator.size() >= MAX_CORPUS;
                if (reachedCap) {
                    Log.w(TAG, "Cham tran " + MAX_CORPUS
                            + " san pham, ngung quet — ket qua tim kiem co the thieu hang cuoi kho");
                }

                if (page.hasMore() && page.getLastVisible() != null && !reachedCap) {
                    fetchNextPage(page.getLastVisible(), accumulator, callback);
                    return;
                }

                cachedCorpus = new ArrayList<>(accumulator);
                cachedCorpusAt = System.currentTimeMillis();

                Log.d(TAG, "Tai xong danh muc tim kiem: " + accumulator.size() + " san pham");
                callback.onSuccess(new ArrayList<>(accumulator));
            }

            @Override
            public void onFailure(Exception e) {
                // Đã lấy được vài trang thì dùng tạm chỗ đó, còn hơn màn hình trắng
                if (!accumulator.isEmpty()) {
                    Log.w(TAG, "Quet danh muc dut giua chung, dung " + accumulator.size()
                            + " san pham da co", e);
                    callback.onSuccess(new ArrayList<>(accumulator));
                    return;
                }
                callback.onFailure(e);
            }
        });
    }

    // -------------------------------------------------------------------------
    // Từ khoá phổ biến
    // -------------------------------------------------------------------------

    /**
     * Đọc từ khoá phổ biến từ {@code config/trending_keywords}.
     *
     * <p>
     * Một document duy nhất chứa mảng {@code keywords} — đúng một lượt đọc cho
     * cả dải gợi ý. Cách thường thấy là đếm lượt tìm của người dùng rồi xếp
     * hạng, nhưng đếm thì phải ghi Firestore mỗi lần gõ tìm kiếm, tốn quota ghi
     * cho một thứ chỉ để trang trí. Admin tự đặt danh sách này bằng script hoặc
     * ngay trên Firebase Console.
     * </p>
     *
     * <p>
     * {@code firestore.rules} bắt phải đăng nhập mới đọc được {@code config/},
     * nên khách chưa đăng nhập sẽ nhận danh sách rỗng — dải chip tự ẩn, không
     * hiện lỗi.
     * </p>
     */
    public static void loadTrendingKeywords(@NonNull KeywordsCallback callback) {
        if (cachedTrending != null) {
            callback.onLoaded(new ArrayList<>(cachedTrending));
            return;
        }

        FirebaseFirestore.getInstance()
                .collection(FirestoreCollections.CONFIG)
                .document(TRENDING_DOC_ID)
                .get()
                .addOnSuccessListener(doc -> {
                    List<String> keywords = new ArrayList<>();

                    Object raw = doc.exists() ? doc.get(TRENDING_FIELD) : null;
                    if (raw instanceof List) {
                        for (Object item : (List<?>) raw) {
                            if (item instanceof String && !((String) item).trim().isEmpty()) {
                                keywords.add(((String) item).trim());
                            }
                            if (keywords.size() >= MAX_TRENDING) {
                                break;
                            }
                        }
                    }

                    cachedTrending = keywords;
                    callback.onLoaded(new ArrayList<>(keywords));
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "Khong doc duoc tu khoa pho bien, bo qua", e);
                    callback.onLoaded(Collections.emptyList());
                });
    }

    // -------------------------------------------------------------------------
    // Tồn kho
    // -------------------------------------------------------------------------

    /**
     * Tổng tồn kho của từng sản phẩm, cộng từ các biến thể.
     *
     * <p>
     * Phải đi đường vòng qua {@code product_variants} vì từ phase 2 trở đi tồn
     * kho thật nằm ở biến thể; field {@code stockQuantity} trên document sản
     * phẩm bị bỏ lại bằng 0 với mọi sản phẩm admin thêm mới. Lọc theo field đó
     * thì gần như cả kho bị coi là hết hàng.
     * </p>
     *
     * <p>
     * Chỉ gọi khi người dùng thật sự bật bộ lọc còn hàng — không ai bật thì
     * không tốn lượt đọc nào.
     * </p>
     */
    public static void loadStockByProduct(@NonNull StockCallback callback) {
        if (cachedStockByProduct != null) {
            callback.onSuccess(new HashMap<>(cachedStockByProduct));
            return;
        }

        new VariantRepository().loadAllVariants(new VariantRepository.OnVariantsLoadedListener() {
            @Override
            public void onSuccess(List<ProductVariant> variants) {
                Map<String, Integer> totals = new HashMap<>();

                for (ProductVariant variant : variants) {
                    String productId = variant.getProductId();
                    if (productId == null || productId.isEmpty()) {
                        continue;
                    }
                    Integer current = totals.get(productId);
                    totals.put(productId,
                            (current != null ? current : 0) + Math.max(0, variant.getStockQuantity()));
                }

                cachedStockByProduct = totals;
                Log.d(TAG, "Tinh ton kho cho " + totals.size() + " san pham tu bien the");
                callback.onSuccess(new HashMap<>(totals));
            }

            @Override
            public void onFailure(Exception e) {
                Log.e(TAG, "Khong tai duoc bien the de tinh ton kho", e);
                callback.onFailure(e);
            }
        });
    }
}
