package com.example.phoneshopapp;

import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.resource.bitmap.CenterCrop;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.example.phoneshopapp.utils.VietnameseTextUtils;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class ProductGridAdapter extends RecyclerView.Adapter<ProductGridAdapter.ProductViewHolder> {

  public List<Product> productList;
  private Context context;

  /**
   * Các tiếng cần tô sáng trong tên sản phẩm, đã bỏ dấu.
   *
   * <p>
   * Rỗng ở mọi màn hình trừ màn tìm kiếm — trang chủ không có từ khoá nào để tô.
   * </p>
   */
  private List<String> highlightTokens = Collections.emptyList();

  public ProductGridAdapter(List<Product> productList) {
    this.productList = productList;
  }

  @NonNull
  @Override
  public ProductViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
    context = parent.getContext();
    View view = LayoutInflater.from(context)
        .inflate(R.layout.item_product_grid, parent, false);
    return new ProductViewHolder(view);
  }

  @Override
  public void onBindViewHolder(@NonNull ProductViewHolder holder, int position) {
    Product product = productList.get(position);

    holder.name.setText(highlightMatches(product.getName()));
    holder.price.setText(product.getPrice());
    bindRating(holder, product);

    // Load image from URL if available, otherwise use resource ID
    if (product.getImageUrl() != null && !product.getImageUrl().isEmpty()) {
      // Load image from Firebase URL using Glide
      Glide.with(context)
          .load(product.getImageUrl())
          .transform(new CenterCrop(), new RoundedCorners(16))
          .placeholder(R.drawable.ic_image_placeholder) // Skeleton placeholder
          .error(R.drawable.ic_image_placeholder) // Error fallback to skeleton
          .into(holder.image);
    } else {
      // Sử dụng ảnh skeleton cho sản phẩm không có URL ảnh
      holder.image.setImageResource(R.drawable.ic_image_placeholder);
    }

    // Click vào sản phẩm để xem chi tiết
    holder.itemView.setOnClickListener(v -> {
      Intent intent = new Intent(context, ProductDetailActivity.class);
      intent.putExtra(ProductDetailActivity.EXTRA_PRODUCT_ID, product.getId());
      context.startActivity(intent);
    });
  }

  @Override
  public int getItemCount() {
    return productList.size();
  }

  // Method để update data từ Firebase
  public void updateData(List<Product> newProductList) {
    this.productList = newProductList;
    notifyDataSetChanged();
  }

  public void filterList(List<Product> filteredList) {
    this.productList = filteredList;
    notifyDataSetChanged();
  }

  /**
   * Đặt từ khoá đang tìm để tô sáng phần khớp trong tên sản phẩm.
   *
   * <p>
   * Tô sáng chứ không chỉ liệt kê kết quả: gõ "s24" mà nhận về mười cái tên dài
   * gần giống nhau thì mắt phải tự dò xem cái nào khớp ở đâu.
   * </p>
   */
  public void setHighlightQuery(String query) {
    this.highlightTokens = VietnameseTextUtils.tokenize(query);
    notifyDataSetChanged();
  }

  /**
   * Tô đậm và đổi màu những đoạn khớp từ khoá.
   *
   * <p>
   * Dò trên bản đã bỏ dấu nhưng tô lên chuỗi gốc — hai chuỗi cùng độ dài (xem
   * {@link VietnameseTextUtils#fold}) nên vị trí dùng chung được.
   * </p>
   */
  private CharSequence highlightMatches(String name) {
    if (name == null) {
      return "";
    }
    if (highlightTokens.isEmpty()) {
      return name;
    }

    SpannableString spannable = new SpannableString(name);
    String folded = VietnameseTextUtils.fold(name);
    int color = ContextCompat.getColor(context, R.color.primary_accent);

    for (String token : highlightTokens) {
      int index = folded.indexOf(token);
      while (index >= 0) {
        int end = index + token.length();
        spannable.setSpan(new ForegroundColorSpan(color), index, end,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        spannable.setSpan(new StyleSpan(Typeface.BOLD), index, end,
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        index = folded.indexOf(token, end);
      }
    }
    return spannable;
  }

  /**
   * Hiện số sao thật của sản phẩm.
   *
   * <p>
   * Trước đây năm ngôi sao và dòng "4.0 (123)" nằm cứng trong layout, sản phẩm
   * nào cũng như nhau. Từ khi màn tìm kiếm có bộ lọc theo đánh giá thì con số
   * giả đó thành ra mâu thuẫn thấy rõ: lọc "4 sao trở lên" mà danh sách vẫn hiện
   * đúng 4 sao cho mọi thứ, kể cả hàng chưa ai đánh giá.
   * </p>
   */
  private void bindRating(@NonNull ProductViewHolder holder, @NonNull Product product) {
    if (holder.ratingRow == null) {
      return;
    }

    if (!product.hasReviews()) {
      holder.ratingRow.setVisibility(View.GONE);
      return;
    }

    holder.ratingRow.setVisibility(View.VISIBLE);

    int filled = Math.round(product.getAverageRating());
    for (int i = 0; i < holder.stars.length; i++) {
      ImageView star = holder.stars[i];
      if (star == null) {
        continue;
      }
      star.setImageResource(i < filled ? R.drawable.ic_star_filled : R.drawable.ic_star_empty);
    }

    holder.rating.setText(product.getFormattedRating());
    holder.reviewCount.setText(String.format(Locale.getDefault(), "(%d)", product.getTotalReviews()));
  }

  static class ProductViewHolder extends RecyclerView.ViewHolder {
    TextView name, price, rating, reviewCount;
    ImageView image;
    LinearLayout ratingRow;
    final ImageView[] stars = new ImageView[5];

    ProductViewHolder(View itemView) {
      super(itemView);
      name = itemView.findViewById(R.id.textProductName);
      price = itemView.findViewById(R.id.textProductPrice);
      image = itemView.findViewById(R.id.imageProduct);

      ratingRow = itemView.findViewById(R.id.layoutRating);
      rating = itemView.findViewById(R.id.textRating);
      reviewCount = itemView.findViewById(R.id.textReviewCount);

      stars[0] = itemView.findViewById(R.id.star1);
      stars[1] = itemView.findViewById(R.id.star2);
      stars[2] = itemView.findViewById(R.id.star3);
      stars[3] = itemView.findViewById(R.id.star4);
      stars[4] = itemView.findViewById(R.id.star5);
    }
  }
}
