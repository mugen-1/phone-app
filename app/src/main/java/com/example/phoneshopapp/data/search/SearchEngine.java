package com.example.phoneshopapp.data.search;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.phoneshopapp.Product;
import com.example.phoneshopapp.utils.VietnameseTextUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Lọc, chấm điểm và sắp xếp kết quả tìm kiếm — toàn bộ chạy tại máy.
 *
 * <p>
 * Vì sao không đẩy sang Firestore: Firestore không có tìm kiếm toàn văn, không
 * bỏ dấu, và chỉ cho một field mang bộ lọc khoảng giá trị trong một truy vấn.
 * Ghép "tên chứa từ khoá + khoảng giá + nhiều thương hiệu + đánh giá tối thiểu"
 * thành truy vấn thì hoặc phải mua dịch vụ tìm kiếm ngoài, hoặc phải dựng cả
 * loạt composite index rồi vẫn không bỏ dấu được.
 * </p>
 *
 * <p>
 * Đổi lại, {@link SearchRepository} kéo một lần danh mục sản phẩm về máy rồi mọi
 * thao tác gõ phím, đổi bộ lọc, đổi cách sắp xếp đều tính tại chỗ: không tốn
 * thêm lượt đọc nào và kết quả hiện ra tức thì. Với quy mô một cửa hàng demo
 * (hàng chục tới vài trăm sản phẩm) đây là đánh đổi đúng; kho lớn tới hàng chục
 * nghìn mặt hàng thì mới cần tới dịch vụ tìm kiếm riêng.
 * </p>
 *
 * <p>
 * Lớp thuần tính toán, không giữ trạng thái nào.
 * </p>
 */
public final class SearchEngine {

    /** Trả lời "sản phẩm này còn bao nhiêu hàng" — tồn kho thật nằm ở biến thể. */
    public interface StockResolver {
        int stockOf(@NonNull Product product);
    }

    // Thang điểm liên quan: khớp ở tên đáng giá hơn nhiều so với khớp ở mô tả
    private static final int SCORE_EXACT_NAME = 1000;
    private static final int SCORE_NAME_PREFIX = 500;
    private static final int SCORE_NAME_WORD = 300;
    private static final int SCORE_NAME_CONTAINS = 200;
    private static final int SCORE_BRAND = 120;
    private static final int SCORE_CATEGORY = 60;
    private static final int SCORE_DESCRIPTION = 20;

    private SearchEngine() {
        // Lớp tiện ích
    }

    /**
     * Chạy một lượt tìm kiếm.
     *
     * @param corpus toàn bộ sản phẩm đã tải về máy
     * @param query  từ khoá người dùng gõ, có thể rỗng
     * @param filter bộ lọc đang áp
     * @param stock  nguồn tra tồn kho, null khi chưa tải xong biến thể
     * @return danh sách đã lọc và sắp xếp
     */
    @NonNull
    public static List<Product> run(@NonNull List<Product> corpus,
                                    @Nullable String query,
                                    @NonNull SearchFilter filter,
                                    @Nullable StockResolver stock) {
        List<String> tokens = VietnameseTextUtils.tokenize(query);

        List<Product> matched = new ArrayList<>();
        for (Product product : corpus) {
            if (product == null) {
                continue;
            }
            if (!tokens.isEmpty() && scoreOf(product, tokens) <= 0) {
                continue;
            }
            if (!passesFilter(product, filter, stock)) {
                continue;
            }
            matched.add(product);
        }

        sort(matched, tokens, filter.getSortOption());
        return matched;
    }

    /**
     * Tính điểm liên quan giữa sản phẩm và từ khoá.
     *
     * <p>
     * Trả về 0 nghĩa là không khớp. Điều kiện khớp là MỌI tiếng trong từ khoá
     * đều xuất hiện đâu đó — gõ "samsung s24" mà chỉ cần khớp "samsung" thì cả
     * kho Samsung đổ ra, đúng thứ người dùng vừa cố thu hẹp.
     * </p>
     */
    public static int scoreOf(@NonNull Product product, @NonNull List<String> tokens) {
        if (tokens.isEmpty()) {
            return 1;
        }

        String name = VietnameseTextUtils.fold(product.getName());
        String brand = VietnameseTextUtils.fold(product.getBrand());
        String category = VietnameseTextUtils.fold(product.getCategory());
        String description = VietnameseTextUtils.fold(product.getDescription());

        int total = 0;
        for (String token : tokens) {
            int tokenScore = 0;

            if (name.equals(token)) {
                tokenScore = SCORE_EXACT_NAME;
            } else if (name.startsWith(token)) {
                tokenScore = SCORE_NAME_PREFIX;
            } else if (name.contains(" " + token)) {
                // Khớp đầu một tiếng trong tên: "s24" trong "Galaxy S24 Ultra"
                tokenScore = SCORE_NAME_WORD;
            } else if (name.contains(token)) {
                tokenScore = SCORE_NAME_CONTAINS;
            } else if (brand.contains(token)) {
                tokenScore = SCORE_BRAND;
            } else if (category.contains(token)) {
                tokenScore = SCORE_CATEGORY;
            } else if (description.contains(token)) {
                tokenScore = SCORE_DESCRIPTION;
            }

            if (tokenScore == 0) {
                // Thiếu một tiếng là coi như không khớp, dù các tiếng khác trúng hết
                return 0;
            }
            total += tokenScore;
        }
        return total;
    }

    /** Sản phẩm có lọt qua mọi tiêu chí của bộ lọc không. */
    private static boolean passesFilter(@NonNull Product product,
                                        @NonNull SearchFilter filter,
                                        @Nullable StockResolver stock) {
        long price = product.getPriceVnd();
        Long min = filter.getMinPriceVnd();
        Long max = filter.getMaxPriceVnd();

        if (min != null && price < min) {
            return false;
        }
        if (max != null && price > max) {
            return false;
        }

        Set<String> brands = filter.getBrands();
        if (!brands.isEmpty()) {
            boolean brandMatched = false;
            for (String brand : brands) {
                if (VietnameseTextUtils.equalsFolded(brand, product.getBrand())) {
                    brandMatched = true;
                    break;
                }
            }
            if (!brandMatched) {
                return false;
            }
        }

        if (filter.getMinRating() > 0f && product.getAverageRating() < filter.getMinRating()) {
            return false;
        }

        if (filter.getStockOption() != SearchFilter.StockOption.ALL && stock != null) {
            boolean inStock = stock.stockOf(product) > 0;
            if (filter.getStockOption() == SearchFilter.StockOption.IN_STOCK && !inStock) {
                return false;
            }
            if (filter.getStockOption() == SearchFilter.StockOption.OUT_OF_STOCK && inStock) {
                return false;
            }
        }

        return true;
    }

    // -------------------------------------------------------------------------
    // Sắp xếp
    // -------------------------------------------------------------------------

    private static void sort(@NonNull List<Product> products,
                             @NonNull List<String> tokens,
                             @NonNull SortOption option) {
        switch (option) {
            case PRICE_ASC:
                Collections.sort(products, comparePrice(true));
                break;
            case PRICE_DESC:
                Collections.sort(products, comparePrice(false));
                break;
            case NEWEST:
                Collections.sort(products, compareNewest());
                break;
            case BEST_SELLING:
                Collections.sort(products, compareBestSelling(hasAnySoldCount(products)));
                break;
            case RELEVANCE:
            default:
                Collections.sort(products, compareRelevance(tokens));
                break;
        }
    }

    private static Comparator<Product> comparePrice(boolean ascending) {
        return (a, b) -> {
            int result = Long.compare(a.getPriceVnd(), b.getPriceVnd());
            return ascending ? result : -result;
        };
    }

    /**
     * Mới nhất trước.
     *
     * <p>
     * Sản phẩm chưa có {@code createdAt} luôn xếp sau sản phẩm có, bất kể chiều
     * so sánh — coi thiếu ngày là "cũ nhất" thì dữ liệu seed sẽ chen lên đầu khi
     * đảo chiều, mà nó có phải hàng mới đâu.
     * </p>
     */
    private static Comparator<Product> compareNewest() {
        return (a, b) -> {
            Date left = a.getCreatedAt();
            Date right = b.getCreatedAt();

            if (left == null && right == null) {
                return 0;
            }
            if (left == null) {
                return 1;
            }
            if (right == null) {
                return -1;
            }
            return right.compareTo(left);
        };
    }

    /**
     * Bán chạy trước.
     *
     * @param useSoldCount có sản phẩm nào mang số bán thật hay không. Nếu không,
     *                     xếp theo số lượt đánh giá — app chỉ cho đánh giá khi
     *                     đã mua nên đó vẫn là dấu vết của đơn hàng thật, còn
     *                     xếp theo một cột toàn số 0 thì thứ tự thành ngẫu nhiên.
     */
    private static Comparator<Product> compareBestSelling(boolean useSoldCount) {
        return (a, b) -> {
            if (useSoldCount) {
                int bySold = Long.compare(b.getSoldCount(), a.getSoldCount());
                if (bySold != 0) {
                    return bySold;
                }
            }

            int byReviews = Integer.compare(b.getTotalReviews(), a.getTotalReviews());
            if (byReviews != 0) {
                return byReviews;
            }
            return Float.compare(b.getAverageRating(), a.getAverageRating());
        };
    }

    private static Comparator<Product> compareRelevance(@NonNull List<String> tokens) {
        return (a, b) -> {
            int byScore = Integer.compare(scoreOf(b, tokens), scoreOf(a, tokens));
            if (byScore != 0) {
                return byScore;
            }
            // Cùng điểm thì hàng được đánh giá cao lên trước, rồi tới tên cho ổn định
            int byRating = Float.compare(b.getAverageRating(), a.getAverageRating());
            if (byRating != 0) {
                return byRating;
            }
            return safeName(a).compareTo(safeName(b));
        };
    }

    private static boolean hasAnySoldCount(@NonNull List<Product> products) {
        for (Product product : products) {
            if (product.getSoldCount() > 0) {
                return true;
            }
        }
        return false;
    }

    private static String safeName(@NonNull Product product) {
        return product.getName() != null ? product.getName() : "";
    }

    // -------------------------------------------------------------------------
    // Thông tin phụ trợ cho hộp lọc
    // -------------------------------------------------------------------------

    /** Danh sách thương hiệu có thật trong kho, để dựng dải chip lọc. */
    @NonNull
    public static List<String> collectBrands(@NonNull List<Product> corpus) {
        Set<String> seen = new LinkedHashSet<>();
        for (Product product : corpus) {
            String brand = product.getBrand();
            if (brand != null && !brand.trim().isEmpty()) {
                seen.add(brand.trim());
            }
        }

        List<String> brands = new ArrayList<>(seen);
        Collections.sort(brands, String.CASE_INSENSITIVE_ORDER);
        return brands;
    }

    /** Giá thấp nhất trong kho, 0 nếu kho trống. */
    public static long minPrice(@NonNull List<Product> corpus) {
        long min = Long.MAX_VALUE;
        for (Product product : corpus) {
            long price = product.getPriceVnd();
            if (price > 0 && price < min) {
                min = price;
            }
        }
        return min == Long.MAX_VALUE ? 0L : min;
    }

    /** Giá cao nhất trong kho, 0 nếu kho trống. */
    public static long maxPrice(@NonNull List<Product> corpus) {
        long max = 0L;
        for (Product product : corpus) {
            if (product.getPriceVnd() > max) {
                max = product.getPriceVnd();
            }
        }
        return max;
    }

    /**
     * Vài sản phẩm đáng gợi ý khi tìm không ra gì.
     *
     * <p>
     * Ưu tiên hàng được đánh giá nhiều rồi mới tới điểm cao: sản phẩm 5 sao với
     * đúng một lượt đánh giá không tiêu biểu bằng sản phẩm 4,5 sao có năm chục
     * lượt.
     * </p>
     */
    @NonNull
    public static List<Product> popularPicks(@NonNull List<Product> corpus, int limit) {
        List<Product> ranked = new ArrayList<>(corpus);
        Collections.sort(ranked, compareBestSelling(hasAnySoldCount(ranked)));

        if (ranked.size() <= limit) {
            return ranked;
        }
        return new ArrayList<>(ranked.subList(0, limit));
    }
}
