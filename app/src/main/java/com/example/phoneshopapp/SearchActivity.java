package com.example.phoneshopapp;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.GridLayoutManager;

import com.example.phoneshopapp.data.search.SearchFilter;
import com.example.phoneshopapp.databinding.ActivitySearchBinding;
import com.example.phoneshopapp.ui.common.StateViewController;
import com.example.phoneshopapp.ui.search.SearchFilterSheet;
import com.example.phoneshopapp.ui.search.SearchViewModel;
import com.example.phoneshopapp.utils.InfiniteScrollListener;
import com.example.phoneshopapp.utils.NetworkMonitor;
import com.example.phoneshopapp.utils.PreferencesManager;
import com.example.phoneshopapp.utils.UiState;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;

import java.util.ArrayList;
import java.util.List;

/**
 * Màn tìm kiếm sản phẩm.
 *
 * <p>
 * Bản trước tải nguyên collection sản phẩm rồi lọc bằng
 * {@code name.toLowerCase().contains(text)}: gõ "dien thoai" không ra gì vì tên
 * trên Firestore có dấu, và mỗi lần mở màn là một lần quét cả kho. Giờ danh mục
 * do {@code SearchRepository} kéo về một lần rồi dùng chung, còn việc so khớp đi
 * qua bản bỏ dấu.
 * </p>
 */
public class SearchActivity extends AppCompatActivity {

    /** Tên extra mang từ khoá sang từ trang chủ. */
    public static final String EXTRA_SEARCH_QUERY = "search_query";

    /**
     * Thời gian chờ trước khi thật sự tìm, tính từ phím cuối cùng.
     *
     * <p>
     * Không có nó thì mỗi ký tự gõ ra là một lượt lọc toàn bộ danh mục và một
     * lượt vẽ lại lưới; gõ nhanh sáu ký tự là sáu lần, năm lần trong đó ra kết
     * quả mà người dùng còn chưa kịp nhìn.
     * </p>
     */
    private static final long DEBOUNCE_MS = 300L;

    private static final int GRID_SPAN = 2;

    /** Mã thông báo tạm thời từ ViewModel khi không tải được tồn kho. */
    private static final String MESSAGE_STOCK_FAILED = "stock_failed";

    private ActivitySearchBinding binding;
    private SearchViewModel viewModel;
    private StateViewController stateView;
    private NetworkMonitor networkMonitor;
    private PreferencesManager preferences;

    private ProductGridAdapter resultsAdapter;
    private ProductGridAdapter suggestionsAdapter;

    private final Handler debounceHandler = new Handler(Looper.getMainLooper());
    @Nullable
    private Runnable pendingSearch;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        binding = ActivitySearchBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        viewModel = new ViewModelProvider(this).get(SearchViewModel.class);
        stateView = new StateViewController(binding.stateView.getRoot());
        stateView.hide();
        networkMonitor = new NetworkMonitor(this);
        preferences = PreferencesManager.getInstance(this);

        setupLists();
        setupSearchField();
        setupActions();
        observeData();

        applyInitialQuery(getIntent().getStringExtra(EXTRA_SEARCH_QUERY));
    }

    // -------------------------------------------------------------------------
    // Dựng giao diện
    // -------------------------------------------------------------------------

    private void setupLists() {
        resultsAdapter = new ProductGridAdapter(new ArrayList<>());
        binding.recyclerResults.setLayoutManager(new GridLayoutManager(this, GRID_SPAN));
        binding.recyclerResults.setAdapter(resultsAdapter);
        binding.recyclerResults.addOnScrollListener(
                new InfiniteScrollListener(new InfiniteScrollListener.Callback() {
                    @Override
                    public boolean isLoading() {
                        return viewModel.isLoading();
                    }

                    @Override
                    public boolean hasMore() {
                        return viewModel.hasMore();
                    }

                    @Override
                    public void onLoadMore() {
                        if (binding == null) {
                            return;
                        }
                        // Hoãn sang khung hình sau: lệnh này chạy ngay trong lượt
                        // cuộn, mà trang kế tiếp lấy từ bộ nhớ nên adapter sẽ báo
                        // đổi dữ liệu NGAY lập tức — RecyclerView ném lỗi nếu bị
                        // đổi dữ liệu giữa lúc đang tính bố cục
                        binding.recyclerResults.post(() -> viewModel.loadMore());
                    }
                }));

        suggestionsAdapter = new ProductGridAdapter(new ArrayList<>());
        binding.recyclerSuggestions.setLayoutManager(new GridLayoutManager(this, GRID_SPAN));
        binding.recyclerSuggestions.setAdapter(suggestionsAdapter);
    }

    private void setupSearchField() {
        binding.editSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable editable) {
                String text = editable.toString();
                binding.btnClearQuery.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
                scheduleSearch(text);
            }
        });

        binding.editSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                submitQuery(binding.editSearch.getText().toString());
                return true;
            }
            return false;
        });
    }

    private void setupActions() {
        binding.btnBack.setOnClickListener(v -> finish());

        binding.btnClearQuery.setOnClickListener(v -> {
            binding.editSearch.setText("");
            binding.editSearch.requestFocus();
        });

        binding.btnFilter.setOnClickListener(v -> openFilterSheet());

        binding.btnClearHistory.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setMessage(R.string.search_history_clear_confirm)
                .setPositiveButton(R.string.search_history_clear_all, (dialog, which) -> {
                    preferences.clearSearchHistory();
                    renderHistory();
                    Toast.makeText(this, R.string.search_history_cleared, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show());
    }

    private void observeData() {
        viewModel.getUiState().observe(this, this::renderState);

        viewModel.getMatchCount().observe(this, count -> renderResultCount(count != null ? count : 0));

        viewModel.getFilter().observe(this, filter -> {
            renderFilterBadge(filter != null ? filter : SearchFilter.NONE);
            togglePanels();
        });

        viewModel.getSuggestions().observe(this, products -> {
            suggestionsAdapter.filterList(products != null ? products : new ArrayList<>());
        });

        viewModel.getTrendingKeywords().observe(this, this::renderTrending);

        viewModel.getTransientMessage().observe(this, message -> {
            if (MESSAGE_STOCK_FAILED.equals(message)) {
                Toast.makeText(this, R.string.search_stock_load_failed, Toast.LENGTH_LONG).show();
                viewModel.consumeMessage();
            }
        });
    }

    @Override
    protected void onStart() {
        super.onStart();
        renderHistory();
        networkMonitor.start(online ->
                binding.offlineBanner.setVisibility(online ? View.GONE : View.VISIBLE));
    }

    @Override
    protected void onStop() {
        super.onStop();
        networkMonitor.stop();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        cancelPendingSearch();
        binding = null;
    }

    // -------------------------------------------------------------------------
    // Gõ và chống dội
    // -------------------------------------------------------------------------

    /**
     * Hẹn giờ tìm, huỷ lượt hẹn trước đó nếu người dùng còn đang gõ.
     *
     * <p>
     * Đây chính là chỗ "huỷ yêu cầu cũ": danh mục nằm sẵn trong bộ nhớ nên không
     * có lượt gọi mạng nào để huỷ, thứ cần bỏ đi là lượt tính toán đã hẹn cho ký
     * tự trước.
     * </p>
     */
    private void scheduleSearch(String text) {
        cancelPendingSearch();

        pendingSearch = () -> {
            viewModel.setQuery(text);
            resultsAdapter.setHighlightQuery(text);
            togglePanels();
        };
        debounceHandler.postDelayed(pendingSearch, DEBOUNCE_MS);
    }

    private void cancelPendingSearch() {
        if (pendingSearch != null) {
            debounceHandler.removeCallbacks(pendingSearch);
            pendingSearch = null;
        }
    }

    /** Người dùng bấm phím Tìm: chạy ngay, ghi vào lịch sử và thu bàn phím. */
    private void submitQuery(String text) {
        cancelPendingSearch();

        String trimmed = text != null ? text.trim() : "";
        viewModel.setQuery(trimmed);
        resultsAdapter.setHighlightQuery(trimmed);

        if (!trimmed.isEmpty()) {
            preferences.saveSearchKeyword(trimmed);
            renderHistory();
        }

        hideKeyboard();
        togglePanels();
    }

    /** Từ khoá mang sang từ trang chủ: chạy luôn như thể người dùng vừa bấm Tìm. */
    private void applyInitialQuery(@Nullable String query) {
        if (TextUtils.isEmpty(query)) {
            return;
        }

        binding.editSearch.setText(query);
        binding.editSearch.setSelection(query.length());
        submitQuery(query);
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(binding.editSearch.getWindowToken(), 0);
        }
    }

    // -------------------------------------------------------------------------
    // Bộ lọc
    // -------------------------------------------------------------------------

    private void openFilterSheet() {
        if (!viewModel.isCorpusReady()) {
            // Chưa có sản phẩm nào thì cũng chưa có thương hiệu hay khoảng giá để
            // dựng bộ lọc — mở ra chỉ là một hộp trống
            Toast.makeText(this, R.string.state_empty_title, Toast.LENGTH_SHORT).show();
            return;
        }

        SearchFilterSheet.show(this,
                viewModel.currentFilter(),
                viewModel.getAvailableBrands(),
                viewModel.getCorpusMinPrice(),
                viewModel.getCorpusMaxPrice(),
                filter -> viewModel.setFilter(filter));
    }

    private void renderFilterBadge(@NonNull SearchFilter filter) {
        int count = filter.activeCount();
        if (count <= 0) {
            binding.textFilterBadge.setVisibility(View.GONE);
            return;
        }

        binding.textFilterBadge.setVisibility(View.VISIBLE);
        binding.textFilterBadge.setText(String.valueOf(count));
    }

    // -------------------------------------------------------------------------
    // Lịch sử và từ khoá phổ biến
    // -------------------------------------------------------------------------

    private void renderHistory() {
        List<String> history = preferences.getSearchHistory();

        binding.groupHistory.setVisibility(history.isEmpty() ? View.GONE : View.VISIBLE);
        binding.chipGroupHistory.removeAllViews();

        for (String keyword : history) {
            Chip chip = (Chip) LayoutInflater.from(this)
                    .inflate(R.layout.item_search_history_chip, binding.chipGroupHistory, false);
            chip.setText(keyword);
            chip.setCloseIconContentDescription(getString(R.string.search_history_remove));
            chip.setOnClickListener(v -> runKeyword(keyword));
            chip.setOnCloseIconClickListener(v -> {
                preferences.removeSearchKeyword(keyword);
                renderHistory();
            });
            binding.chipGroupHistory.addView(chip);
        }
    }

    private void renderTrending(@Nullable List<String> keywords) {
        boolean hasKeywords = keywords != null && !keywords.isEmpty();

        // Không đọc được document config (khách chưa đăng nhập) thì giấu hẳn dải
        // này đi, không dựng một tiêu đề trống trơn
        binding.textTrendingTitle.setVisibility(hasKeywords ? View.VISIBLE : View.GONE);
        binding.chipGroupTrending.setVisibility(hasKeywords ? View.VISIBLE : View.GONE);
        binding.chipGroupTrending.removeAllViews();

        if (!hasKeywords) {
            return;
        }

        for (String keyword : keywords) {
            ChipGroup group = binding.chipGroupTrending;
            Chip chip = (Chip) LayoutInflater.from(this)
                    .inflate(R.layout.item_search_keyword_chip, group, false);
            chip.setText(keyword);
            chip.setOnClickListener(v -> runKeyword(keyword));
            group.addView(chip);
        }
    }

    /** Bấm một chip gợi ý: đổ vào ô tìm rồi chạy như một lượt tìm thật. */
    private void runKeyword(@NonNull String keyword) {
        binding.editSearch.setText(keyword);
        binding.editSearch.setSelection(keyword.length());
        submitQuery(keyword);
    }

    // -------------------------------------------------------------------------
    // Hiện trạng thái
    // -------------------------------------------------------------------------

    /**
     * Chọn bảng nào được hiện.
     *
     * <p>
     * Ô tìm trống và không có bộ lọc nào thì màn hình chưa có câu hỏi để trả lời,
     * hiện gợi ý sẽ hữu ích hơn là đổ nguyên kho hàng ra.
     * </p>
     */
    private void togglePanels() {
        boolean searching = !viewModel.getQuery().isEmpty() || viewModel.currentFilter().hasAnyFilter();

        binding.panelResults.setVisibility(searching ? View.VISIBLE : View.GONE);
        binding.panelSuggestions.setVisibility(searching ? View.GONE : View.VISIBLE);
    }

    private void renderResultCount(int count) {
        String query = viewModel.getQuery();

        binding.textResultCount.setText(query.isEmpty()
                ? getString(R.string.search_result_count_all, count)
                : getString(R.string.search_result_count, count, query));
    }

    /**
     * Ba lớp — khung xương, lưới kết quả, màn trạng thái — luôn đặt tường minh ở
     * mọi nhánh, giống cách {@code HomeFragment} làm. Bật một lớp mà quên tắt lớp
     * khác là kiểu lỗi hay gặp nhất của bố cục chồng lớp.
     */
    private void renderState(UiState<List<Product>> state) {
        if (binding == null) {
            return;
        }

        boolean loading = state.isLoading();
        binding.skeletonView.getRoot().setVisibility(loading ? View.VISIBLE : View.GONE);

        if (loading) {
            binding.skeletonView.shimmerSkeleton.startShimmer();
            binding.recyclerResults.setVisibility(View.GONE);
            binding.panelEmpty.setVisibility(View.GONE);
            return;
        }

        binding.skeletonView.shimmerSkeleton.stopShimmer();

        List<Product> products = state.dataOrNull();
        if (products != null) {
            resultsAdapter.filterList(products);
            binding.recyclerResults.setVisibility(View.VISIBLE);
            binding.panelEmpty.setVisibility(View.GONE);
            binding.textResultCount.setVisibility(View.VISIBLE);
            return;
        }

        binding.recyclerResults.setVisibility(View.GONE);
        binding.panelEmpty.setVisibility(View.VISIBLE);

        String error = state.errorOrNull();
        if (error != null) {
            binding.textResultCount.setVisibility(View.GONE);
            showSuggestions(false);
            stateView.show(R.drawable.ic_empty_products,
                    R.string.state_error_title,
                    error,
                    R.string.state_action_retry,
                    v -> viewModel.retry());
            return;
        }

        // Không có kết quả: gợi ý vài sản phẩm phổ biến để người dùng còn đường đi
        // tiếp, thay vì một màn hình cụt
        binding.textResultCount.setVisibility(View.VISIBLE);
        showSuggestions(suggestionsAdapter.getItemCount() > 0);

        boolean filtering = viewModel.currentFilter().hasAnyFilter();
        stateView.show(R.drawable.ic_empty_products,
                R.string.search_empty_title,
                getString(R.string.search_empty_message),
                filtering ? R.string.state_action_clear_filters : null,
                filtering ? v -> viewModel.clearFilter() : null);
    }

    private void showSuggestions(boolean visible) {
        binding.textSuggestionsTitle.setVisibility(visible ? View.VISIBLE : View.GONE);
        binding.recyclerSuggestions.setVisibility(visible ? View.VISIBLE : View.GONE);
    }
}
