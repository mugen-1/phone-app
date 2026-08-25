package com.example.phoneshopapp;

import com.example.phoneshopapp.utils.CurrencyUtils;

import java.util.ArrayList;
import java.util.List;

public class Product {
    private String id; // Changed from int to String to match Firebase
    private String name;
    private String price;
    private long priceVnd; // Giá dạng số nguyên VND, dùng cho mọi phép tính tiền
    private int imageResourceId; // Giữ lại cho compatibility
    private String imageUrl; // Ảnh đại diện, giữ nguyên để không vỡ màn hình cũ
    private List<String> imageUrls = new ArrayList<>(); // Danh sách ảnh, phần tử đầu là ảnh bìa
    private String description;
    private String category;
    private boolean isFeatured;
    private boolean isBestDeal;
    private boolean isFlashSale;
    private String brand; // Thêm thương hiệu
    private int stockQuantity; // Thêm số lượng tồn kho

    // Thông số kỹ thuật
    private String specScreen;
    private String specProcessor;
    private String specRam;
    private String specStorage;

    // Variant flag (hasVariants field from Firebase)
    private boolean hasVariants;
    
    // Review fields
    private float averageRating = 0.0f;  // Rating trung bình
    private int totalReviews = 0;        // Tổng số đánh giá

    /**
     * Thời điểm sản phẩm được đăng, dùng cho sắp xếp "Mới nhất" ở màn tìm kiếm.
     *
     * <p>
     * Null với sản phẩm tạo trước phase 6.3 — những sản phẩm đó xếp xuống cuối
     * khi sắp theo ngày chứ không bị loại khỏi danh sách.
     * </p>
     */
    private java.util.Date createdAt;

    /**
     * Số lượng đã bán, dùng cho sắp xếp "Bán chạy".
     *
     * <p>
     * Chỉ admin hoặc script Admin SDK ghi được field này: {@code firestore.rules}
     * chặn user thường sửa document sản phẩm, trừ đúng hai field điểm đánh giá.
     * Kho chưa có số bán nào thì {@code SearchEngine} tự lùi về xếp theo số lượt
     * đánh giá.
     * </p>
     */
    private long soldCount = 0L;

    // Constructor mặc định (Firebase yêu cầu)
    public Product() {
    }

    // Constructor đầy đủ với imageResourceId và brand, stockQuantity
    public Product(String id, String name, String price, int imageResourceId, String description, String category,
            boolean isFeatured, boolean isBestDeal, boolean isFlashSale, String brand, int stockQuantity) {
        this.id = id;
        this.name = name;
        this.price = price;
        this.priceVnd = CurrencyUtils.parseVndOrDefault(price, 0L);
        this.imageResourceId = imageResourceId;
        this.description = description;
        this.category = category;
        this.isFeatured = isFeatured;
        this.isBestDeal = isBestDeal;
        this.isFlashSale = isFlashSale;
        this.brand = brand;
        this.stockQuantity = stockQuantity;
    }

    // Constructor đầy đủ (backward compatibility)
    public Product(String id, String name, String price, int imageResourceId, String description, String category,
            boolean isFeatured, boolean isBestDeal, boolean isFlashSale) {
        this(id, name, price, imageResourceId, description, category, isFeatured, isBestDeal, isFlashSale, "", 0);
    }

    // Constructor mới với Firebase fields
    public Product(String id, String name, String price, String imageUrl, String description,
            String category, boolean isFeatured, boolean isBestDeal, boolean isFlashSale, String brand, int stockQuantity) {
        this.id = id;
        this.name = name;
        this.price = price;
        this.priceVnd = CurrencyUtils.parseVndOrDefault(price, 0L);
        this.imageUrl = imageUrl;
        this.description = description;
        this.category = category;
        this.isFeatured = isFeatured;
        this.isBestDeal = isBestDeal;
        this.isFlashSale = isFlashSale;
        this.brand = brand;
        this.stockQuantity = stockQuantity;
    }

    // Constructor ngắn gọn (tương thích với code cũ)
    public Product(String name, String price, int imageResourceId) {
        this("", name, price, imageResourceId, "", "Phone", false, false, false);
    }

    // Getters
    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getPrice() {
        return price;
    }

    public long getPriceVnd() {
        return priceVnd;
    }

    public int getImageResourceId() {
        return imageResourceId;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    /**
     * Danh sách ảnh sản phẩm. Không bao giờ trả về null để chỗ gọi khỏi phải
     * kiểm tra.
     */
    public List<String> getImageUrls() {
        if (imageUrls == null) {
            imageUrls = new ArrayList<>();
        }
        return imageUrls;
    }

    /**
     * Ảnh bìa, dùng cho danh sách sản phẩm, giỏ hàng, đơn hàng.
     *
     * @return ảnh đầu tiên trong {@code imageUrls}, lùi về {@code imageUrl} nếu
     *         danh sách rỗng. Trả null khi sản phẩm chưa có ảnh nào.
     */
    public String getCoverImageUrl() {
        if (imageUrls != null) {
            for (String url : imageUrls) {
                if (url != null && !url.trim().isEmpty()) {
                    return url;
                }
            }
        }
        return imageUrl;
    }

    /**
     * Toàn bộ ảnh để hiển thị ở màn chi tiết.
     *
     * <p>
     * Gộp {@code imageUrls} và {@code imageUrl}, loại trùng và loại giá trị
     * rỗng. Nhờ vậy sản phẩm cũ chỉ có {@code imageUrl} vẫn hiển thị bình
     * thường, còn sản phẩm mới không bị lặp ảnh bìa hai lần.
     * </p>
     *
     * @return danh sách ảnh đã lọc, có thể rỗng
     */
    public List<String> getAllImageUrls() {
        List<String> result = new ArrayList<>();

        if (imageUrls != null) {
            for (String url : imageUrls) {
                addIfUsable(result, url);
            }
        }
        addIfUsable(result, imageUrl);

        return result;
    }

    /** Thêm url vào danh sách nếu không rỗng và chưa có sẵn. */
    private static void addIfUsable(List<String> target, String url) {
        if (url == null) {
            return;
        }
        String trimmed = url.trim();
        if (!trimmed.isEmpty() && !target.contains(trimmed)) {
            target.add(trimmed);
        }
    }

    public String getDescription() {
        return description;
    }

    public String getCategory() {
        return category;
    }

    public boolean isFeatured() {
        return isFeatured;
    }

    public boolean isBestDeal() {
        return isBestDeal;
    }

    public boolean isFlashSale() {
        return isFlashSale;
    }

    public String getBrand() {
        return brand;
    }

    public int getStockQuantity() {
        return stockQuantity;
    }

    public String getSpecScreen() {
        return specScreen;
    }

    public String getSpecProcessor() {
        return specProcessor;
    }

    public String getSpecRam() {
        return specRam;
    }

    public String getSpecStorage() {
        return specStorage;
    }

    public boolean isHasVariants() {
        return hasVariants;
    }

    // Setters để có thể thay đổi từ code
    public void setId(String id) {
        this.id = id;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setPrice(String price) {
        this.price = price;
        this.priceVnd = CurrencyUtils.parseVndOrDefault(price, 0L);
    }

    public void setPriceVnd(long priceVnd) {
        this.priceVnd = priceVnd;
    }

    public void setImageResourceId(int imageResourceId) {
        this.imageResourceId = imageResourceId;
    }

    public void setImageUrl(String imageUrl) {
        this.imageUrl = imageUrl;
    }

    /**
     * Đặt danh sách ảnh và tự đồng bộ ảnh bìa.
     *
     * <p>
     * {@code imageUrl} luôn được gán bằng phần tử đầu tiên để các màn hình cũ
     * (HomeFragment, SearchActivity, ProductAdapter) vẫn hiển thị đúng mà không
     * phải sửa gì.
     * </p>
     */
    public void setImageUrls(List<String> imageUrls) {
        this.imageUrls = imageUrls != null ? imageUrls : new ArrayList<>();

        if (!this.imageUrls.isEmpty()) {
            this.imageUrl = this.imageUrls.get(0);
        }
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public void setFeatured(boolean featured) {
        isFeatured = featured;
    }

    public void setBestDeal(boolean bestDeal) {
        isBestDeal = bestDeal;
    }

    public void setFlashSale(boolean flashSale) {
        isFlashSale = flashSale;
    }

    public void setBrand(String brand) {
        this.brand = brand;
    }

    public void setStockQuantity(int stockQuantity) {
        this.stockQuantity = stockQuantity;
    }

    public void setSpecScreen(String specScreen) {
        this.specScreen = specScreen;
    }

    public void setSpecProcessor(String specProcessor) {
        this.specProcessor = specProcessor;
    }

    public void setSpecRam(String specRam) {
        this.specRam = specRam;
    }

    public void setSpecStorage(String specStorage) {
        this.specStorage = specStorage;
    }

    public void setHasVariants(boolean hasVariants) {
        this.hasVariants = hasVariants;
    }

    public float getAverageRating() {
        return averageRating;
    }

    public void setAverageRating(float averageRating) {
        this.averageRating = averageRating;
    }

    public int getTotalReviews() {
        return totalReviews;
    }

    public void setTotalReviews(int totalReviews) {
        this.totalReviews = totalReviews;
    }

    public java.util.Date getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(java.util.Date createdAt) {
        this.createdAt = createdAt;
    }

    public long getSoldCount() {
        return soldCount;
    }

    public void setSoldCount(long soldCount) {
        this.soldCount = soldCount;
    }

    // Helper methods for reviews
    public String getFormattedRating() {
        return String.format("%.1f", averageRating);
    }

    public boolean hasReviews() {
        return totalReviews > 0;
    }
}