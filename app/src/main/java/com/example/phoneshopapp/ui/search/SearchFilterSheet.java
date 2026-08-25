package com.example.phoneshopapp.ui.search;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;

import androidx.annotation.NonNull;

import com.example.phoneshopapp.R;
import com.example.phoneshopapp.data.search.SearchFilter;
import com.example.phoneshopapp.data.search.SortOption;
import com.example.phoneshopapp.databinding.SheetSearchFilterBinding;
import com.example.phoneshopapp.utils.CurrencyUtils;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Hộp lọc của màn tìm kiếm.
 *
 * <p>
 * Sửa trên một bản nháp rồi mới trả về khi bấm "Áp dụng": mọi thao tác trong hộp
 * này không đụng gì tới danh sách phía sau cho tới lúc đó, nên đóng hộp giữa
 * chừng là coi như chưa đổi gì.
 * </p>
 */
public final class SearchFilterSheet {

    /** Các mức đánh giá tối thiểu cho người dùng chọn. 0 nghĩa là không lọc. */
    private static final float[] RATING_STEPS = {0f, 3f, 4f, 4.5f};

    /**
     * Đơn vị của thanh trượt giá: 100.000 đồng.
     *
     * <p>
     * {@code RangeSlider} nhận {@code float}, mà {@code float} chỉ biểu diễn
     * chính xác số nguyên tới khoảng 16,7 triệu — kéo thanh trượt theo đơn vị
     * đồng thì tới mốc vài chục triệu giá trị bắt đầu nhảy cóc. Chia cho
     * 100.000 vừa tránh được chuyện đó, vừa cho bước kéo tròn trịa thay vì lẻ
     * tới từng đồng.
     * </p>
     */
    private static final long PRICE_STEP_VND = 100_000L;

    public interface Listener {
        void onFilterApplied(@NonNull SearchFilter filter);
    }

    private SearchFilterSheet() {
        // Chỉ gọi qua show()
    }

    /**
     * Mở hộp lọc.
     *
     * @param current  bộ lọc đang áp, dùng để dựng lại trạng thái các điều khiển
     * @param brands   thương hiệu có thật trong kho
     * @param minVnd   giá thấp nhất trong kho
     * @param maxVnd   giá cao nhất trong kho
     */
    public static void show(@NonNull Context context,
                            @NonNull SearchFilter current,
                            @NonNull List<String> brands,
                            long minVnd,
                            long maxVnd,
                            @NonNull Listener listener) {
        SheetSearchFilterBinding binding =
                SheetSearchFilterBinding.inflate(LayoutInflater.from(context));
        BottomSheetDialog dialog = new BottomSheetDialog(context);
        dialog.setContentView(binding.getRoot());

        boolean priceUsable = setupPriceSlider(context, binding, current, minVnd, maxVnd);
        List<Chip> brandChips = setupBrandChips(context, binding.chipGroupBrand, brands, current);
        setupRatingChips(context, binding.chipGroupRating, current);
        setupStockChips(context, binding.chipGroupStock, current);
        setupSortChips(context, binding.chipGroupSort, current);

        binding.textBrandEmpty.setVisibility(brands.isEmpty() ? View.VISIBLE : View.GONE);

        binding.btnClearFilter.setOnClickListener(v -> {
            // Đưa mọi điều khiển về mặc định, giữ nguyên cách sắp xếp đang chọn:
            // sắp xếp không giấu sản phẩm nào nên không tính là thứ cần "xoá"
            if (priceUsable) {
                binding.sliderPrice.setValues(
                        binding.sliderPrice.getValueFrom(), binding.sliderPrice.getValueTo());
            }
            for (Chip chip : brandChips) {
                chip.setChecked(false);
            }
            checkFirst(binding.chipGroupRating);
            checkFirst(binding.chipGroupStock);
        });

        binding.btnApplyFilter.setOnClickListener(v -> {
            SearchFilter result = buildFilter(binding, brandChips, priceUsable, minVnd, maxVnd);
            listener.onFilterApplied(result);
            dialog.dismiss();
        });

        dialog.show();
    }

    // -------------------------------------------------------------------------
    // Dựng từng phần
    // -------------------------------------------------------------------------

    /**
     * @return true nếu kho có khoảng giá dùng được cho thanh trượt
     */
    private static boolean setupPriceSlider(@NonNull Context context,
                                            @NonNull SheetSearchFilterBinding binding,
                                            @NonNull SearchFilter current,
                                            long minVnd,
                                            long maxVnd) {
        // Kho trống, hoặc mọi sản phẩm cùng một giá: thanh trượt không có gì để
        // kéo, mà đặt valueFrom == valueTo là RangeSlider ném lỗi ngay
        if (maxVnd <= 0L || maxVnd <= minVnd) {
            binding.sliderPrice.setVisibility(View.GONE);
            binding.textPriceRange.setVisibility(View.GONE);
            return false;
        }

        float from = (float) Math.floor((double) minVnd / PRICE_STEP_VND);
        float to = (float) Math.ceil((double) maxVnd / PRICE_STEP_VND);
        if (to <= from) {
            to = from + 1f;
        }

        binding.sliderPrice.setValueFrom(from);
        binding.sliderPrice.setValueTo(to);
        binding.sliderPrice.setStepSize(1f);

        float selectedFrom = current.getMinPriceVnd() != null
                ? clamp((float) Math.floor((double) current.getMinPriceVnd() / PRICE_STEP_VND), from, to)
                : from;
        float selectedTo = current.getMaxPriceVnd() != null
                ? clamp((float) Math.ceil((double) current.getMaxPriceVnd() / PRICE_STEP_VND), from, to)
                : to;
        if (selectedTo <= selectedFrom) {
            selectedFrom = from;
            selectedTo = to;
        }

        List<Float> values = new ArrayList<>();
        values.add(selectedFrom);
        values.add(selectedTo);
        binding.sliderPrice.setValues(values);

        updatePriceLabel(context, binding);
        binding.sliderPrice.addOnChangeListener(
                (slider, value, fromUser) -> updatePriceLabel(context, binding));
        return true;
    }

    private static void updatePriceLabel(@NonNull Context context,
                                         @NonNull SheetSearchFilterBinding binding) {
        List<Float> values = binding.sliderPrice.getValues();
        if (values.size() < 2) {
            return;
        }

        binding.textPriceRange.setText(context.getString(R.string.search_filter_price_range,
                CurrencyUtils.formatVnd(toVnd(values.get(0))),
                CurrencyUtils.formatVnd(toVnd(values.get(1)))));
    }

    private static List<Chip> setupBrandChips(@NonNull Context context,
                                              @NonNull ChipGroup group,
                                              @NonNull List<String> brands,
                                              @NonNull SearchFilter current) {
        List<Chip> chips = new ArrayList<>();
        group.removeAllViews();

        for (String brand : brands) {
            Chip chip = inflateChip(context, group, brand);
            chip.setChecked(current.getBrands().contains(brand));
            group.addView(chip);
            chips.add(chip);
        }
        return chips;
    }

    private static void setupRatingChips(@NonNull Context context,
                                         @NonNull ChipGroup group,
                                         @NonNull SearchFilter current) {
        group.removeAllViews();

        for (float step : RATING_STEPS) {
            String label = step <= 0f
                    ? context.getString(R.string.search_filter_rating_any)
                    : context.getString(R.string.search_filter_rating_value, formatRating(step));

            Chip chip = inflateChip(context, group, label);
            chip.setTag(step);
            chip.setChecked(Math.abs(current.getMinRating() - step) < 0.01f);
            group.addView(chip);
        }
    }

    private static void setupStockChips(@NonNull Context context,
                                        @NonNull ChipGroup group,
                                        @NonNull SearchFilter current) {
        group.removeAllViews();

        SearchFilter.StockOption[] options = SearchFilter.StockOption.values();
        int[] labels = {
                R.string.search_filter_stock_all,
                R.string.search_filter_stock_in,
                R.string.search_filter_stock_out
        };

        for (int i = 0; i < options.length; i++) {
            Chip chip = inflateChip(context, group, context.getString(labels[i]));
            chip.setTag(options[i]);
            chip.setChecked(current.getStockOption() == options[i]);
            group.addView(chip);
        }
    }

    private static void setupSortChips(@NonNull Context context,
                                       @NonNull ChipGroup group,
                                       @NonNull SearchFilter current) {
        group.removeAllViews();

        for (SortOption option : SortOption.values()) {
            Chip chip = inflateChip(context, group, context.getString(option.getLabelRes()));
            chip.setTag(option);
            chip.setChecked(current.getSortOption() == option);
            group.addView(chip);
        }
    }

    // -------------------------------------------------------------------------
    // Đọc lại lựa chọn
    // -------------------------------------------------------------------------

    private static SearchFilter buildFilter(@NonNull SheetSearchFilterBinding binding,
                                            @NonNull List<Chip> brandChips,
                                            boolean priceUsable,
                                            long corpusMinVnd,
                                            long corpusMaxVnd) {
        SearchFilter result = SearchFilter.NONE;

        if (priceUsable) {
            List<Float> values = binding.sliderPrice.getValues();
            if (values.size() >= 2) {
                long selectedMin = toVnd(values.get(0));
                long selectedMax = toVnd(values.get(1));

                // Kéo hết cỡ hai đầu nghĩa là không lọc giá — để null cho huy hiệu
                // đếm bộ lọc khỏi sáng lên vì một tiêu chí không loại bỏ gì
                boolean fullRange = selectedMin <= corpusMinVnd && selectedMax >= corpusMaxVnd;
                if (!fullRange) {
                    result = result.withPriceRange(selectedMin, selectedMax);
                }
            }
        }

        Set<String> selectedBrands = new LinkedHashSet<>();
        for (Chip chip : brandChips) {
            if (chip.isChecked()) {
                selectedBrands.add(chip.getText().toString());
            }
        }
        result = result.withBrands(selectedBrands);

        Object rating = checkedTag(binding.chipGroupRating);
        if (rating instanceof Float) {
            result = result.withMinRating((Float) rating);
        }

        Object stock = checkedTag(binding.chipGroupStock);
        if (stock instanceof SearchFilter.StockOption) {
            result = result.withStockOption((SearchFilter.StockOption) stock);
        }

        Object sort = checkedTag(binding.chipGroupSort);
        if (sort instanceof SortOption) {
            result = result.withSortOption((SortOption) sort);
        }

        return result;
    }

    // -------------------------------------------------------------------------
    // Tiện ích
    // -------------------------------------------------------------------------

    private static Chip inflateChip(@NonNull Context context,
                                    @NonNull ChipGroup group,
                                    @NonNull String label) {
        Chip chip = (Chip) LayoutInflater.from(context)
                .inflate(R.layout.item_filter_chip, group, false);
        chip.setId(View.generateViewId());
        chip.setText(label);
        return chip;
    }

    /** Thẻ dữ liệu gắn trên chip đang được chọn của một nhóm chọn một. */
    private static Object checkedTag(@NonNull ChipGroup group) {
        int checkedId = group.getCheckedChipId();
        if (checkedId == View.NO_ID) {
            return null;
        }
        View chip = group.findViewById(checkedId);
        return chip != null ? chip.getTag() : null;
    }

    private static void checkFirst(@NonNull ChipGroup group) {
        if (group.getChildCount() > 0 && group.getChildAt(0) instanceof Chip) {
            ((Chip) group.getChildAt(0)).setChecked(true);
        }
    }

    private static long toVnd(float sliderValue) {
        return (long) sliderValue * PRICE_STEP_VND;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    /** "4" thay vì "4.0", nhưng vẫn giữ "4,5" khi có phần lẻ. */
    private static String formatRating(float rating) {
        if (Math.abs(rating - Math.round(rating)) < 0.01f) {
            return String.valueOf(Math.round(rating));
        }
        return String.format(Locale.getDefault(), "%.1f", rating);
    }
}
