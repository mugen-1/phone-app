package com.example.phoneshopapp.ui.home;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.viewpager2.widget.ViewPager2;

import com.example.phoneshopapp.CategoryAdapter;
import com.example.phoneshopapp.FlashSaleAdapter;
import com.example.phoneshopapp.ProductAdapter;
import com.example.phoneshopapp.ProductGridAdapter;
import com.example.phoneshopapp.ProductManager;
import com.example.phoneshopapp.R;
import com.example.phoneshopapp.adapters.BannerAdapter;
import com.example.phoneshopapp.SearchActivity;
import android.content.Intent;

import android.widget.ImageView;
import android.graphics.PorterDuff;

import com.example.phoneshopapp.Product;
import com.example.phoneshopapp.data.notification.NotificationRepository;
import com.example.phoneshopapp.databinding.FragmentHomeBinding;
import com.example.phoneshopapp.models.Banner;
import com.example.phoneshopapp.ui.common.StateViewController;
import com.example.phoneshopapp.ui.notification.NotificationCenterActivity;
import com.example.phoneshopapp.utils.InfiniteScrollListener;
import com.example.phoneshopapp.utils.NetworkMonitor;
import com.example.phoneshopapp.utils.UiState;
import com.google.firebase.firestore.ListenerRegistration;
import androidx.navigation.Navigation;

import java.util.ArrayList;
import java.util.List;

public class HomeFragment extends Fragment {

    private static final String TAG = "HomeFragment";

    private FragmentHomeBinding binding;
    private HomeViewModel homeViewModel;
    private CategoryAdapter categoryAdapter;
    private ProductGridAdapter popularProductsAdapter;
    private ProductAdapter bestDealsAdapter;
    private FlashSaleAdapter flashSaleAdapter;
    private BannerAdapter bannerAdapter;
    private ViewPager2 bannerViewPager;
    private LinearLayout dotsIndicator;
    private Handler bannerHandler;
    private Runnable bannerRunnable;
    private int currentBannerPosition = 0;

    /** Quá số này thì badge hiện "99+" thay vì tràn ra ngoài icon. */
    private static final int MAX_BADGE_COUNT = 99;
    private static final String MAX_BADGE_LABEL = "99+";

    private final NotificationRepository notificationRepository = new NotificationRepository();

    private StateViewController stateView;
    private NetworkMonitor networkMonitor;

    /** Theo dõi số thông báo chưa đọc. Phải gỡ trong onDestroyView. */
    private ListenerRegistration unreadCountListener;

    public View onCreateView(@NonNull LayoutInflater inflater,
            ViewGroup container, Bundle savedInstanceState) {

        Log.d(TAG, "🏠 HomeFragment onCreateView");

        homeViewModel = new ViewModelProvider(this).get(HomeViewModel.class);
        binding = FragmentHomeBinding.inflate(inflater, container, false);
        View root = binding.getRoot();

        stateView = new StateViewController(binding.stateView.getRoot());
        stateView.hide();
        networkMonitor = new NetworkMonitor(requireContext());

        setupUI();
        setupInfiniteScroll();
        observeData();
        observeConnectivity();

        Log.d(TAG, "✅ HomeFragment setup complete");
        return root;
    }

    private void setupUI() {
        View root = binding.getRoot();
        setupBannerSlider(root);
        setupNotificationBell();

        binding.homeSearchView.setOnQueryTextListener(new androidx.appcompat.widget.SearchView.OnQueryTextListener() {
            @Override
            public boolean onQueryTextSubmit(String query) {
                Intent intent = new Intent(getActivity(), SearchActivity.class);
                intent.putExtra(SearchActivity.EXTRA_SEARCH_QUERY, query);
                startActivity(intent);
                return false;
            }

            @Override
            public boolean onQueryTextChange(String newText) {
                return false;
            }
        });

        ImageView searchIcon = binding.homeSearchView.findViewById(androidx.appcompat.R.id.search_mag_icon);
        searchIcon.setColorFilter(getResources().getColor(R.color.text_secondary), android.graphics.PorterDuff.Mode.SRC_IN);

        // Categories RecyclerView
        categoryAdapter = new CategoryAdapter(new ArrayList<>());
        categoryAdapter.setOnCategoryClickListener(category -> {
            Log.d(TAG, "📂 Category clicked: " + category.getName());
            
            // Navigate to Categories (Dashboard) fragment with selected category
            Bundle bundle = new Bundle();
            bundle.putString("CATEGORY_FILTER", category.getName());
            
            try {
                Navigation.findNavController(root).navigate(R.id.navigation_categories, bundle);
            } catch (Exception e) {
                Log.e(TAG, "Navigation error: " + e.getMessage());
            }
        });
        binding.recyclerCategories.setLayoutManager(
                new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false));
        binding.recyclerCategories.setAdapter(categoryAdapter);

        // Popular Products RecyclerView
        popularProductsAdapter = new ProductGridAdapter(new ArrayList<>());
        binding.recyclerPopularProducts.setLayoutManager(
                new GridLayoutManager(getContext(), 2));
        binding.recyclerPopularProducts.setAdapter(popularProductsAdapter);

        // Best Deals RecyclerView
        bestDealsAdapter = new ProductAdapter(new ArrayList<>());
        binding.recyclerBestDeals.setLayoutManager(
                new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false));
        binding.recyclerBestDeals.setAdapter(bestDealsAdapter);

        // Flash Sale RecyclerView
        flashSaleAdapter = new FlashSaleAdapter(new ArrayList<>());
        binding.recyclerFlashSale.setLayoutManager(
                new LinearLayoutManager(getContext(), LinearLayoutManager.HORIZONTAL, false));
        binding.recyclerFlashSale.setAdapter(flashSaleAdapter);
    }

    private void observeData() {
        // Categories
        homeViewModel.getCategories().observe(getViewLifecycleOwner(), categories -> {
            Log.d(TAG, "📂 Categories updated: " + categories.size());
            categoryAdapter.categoryList = categories;
            categoryAdapter.notifyDataSetChanged();
        });

        // Lưới sản phẩm phổ biến, đi kèm khung xương và màn trạng thái
        homeViewModel.getUiState().observe(getViewLifecycleOwner(), this::renderState);

        homeViewModel.getIsLoadingMore().observe(getViewLifecycleOwner(), loadingMore ->
                binding.progressLoadMore.setVisibility(
                        Boolean.TRUE.equals(loadingMore) ? View.VISIBLE : View.GONE));

        // Best Deals
        homeViewModel.getBestDeals().observe(getViewLifecycleOwner(), products -> {
            Log.d(TAG, "🔥 Best deals updated: " + products.size());
            if (products != null && !products.isEmpty()) {
                bestDealsAdapter.productList = products;
                bestDealsAdapter.notifyDataSetChanged();
                binding.recyclerBestDeals.setVisibility(View.VISIBLE);

                // Log products for debugging
                for (int i = 0; i < Math.min(5, products.size()); i++) {
                    Log.d(TAG, "Deal: " + products.get(i).getName());
                }
            } else {
                // Không có dữ liệu - ẩn RecyclerView
                binding.recyclerBestDeals.setVisibility(View.GONE);
                Log.d(TAG, "No best deals to display");
            }
        });

        // Flash Sale Products
        homeViewModel.getFlashSaleProducts().observe(getViewLifecycleOwner(), products -> {
            Log.d(TAG, "⚡ Flash sale products updated: " + products.size());
            if (products != null && !products.isEmpty()) {
                flashSaleAdapter.productList = products;
                flashSaleAdapter.notifyDataSetChanged();
                binding.recyclerFlashSale.setVisibility(View.VISIBLE);

                // Log products for debugging
                for (int i = 0; i < Math.min(5, products.size()); i++) {
                    Log.d(TAG, "Flash Sale: " + products.get(i).getName());
                }
            } else {
                // Không có dữ liệu - ẩn RecyclerView
                binding.recyclerFlashSale.setVisibility(View.GONE);
                Log.d(TAG, "No flash sale products to display");
            }
        });

    }

    /**
     * Dựng lưới sản phẩm phổ biến theo đúng một trạng thái.
     *
     * <p>
     * Ba lớp — khung xương, lưới, màn trạng thái — luôn được đặt tường minh ở mọi
     * nhánh. Chỉ bật cái cần mà quên tắt cái khác là lỗi cố hữu của kiểu chồng
     * lớp này, và nó lộ ra thành khung xương loang mãi đè lên dữ liệu đã về.
     * </p>
     */
    private void renderState(UiState<List<Product>> state) {
        if (binding == null) {
            return;
        }

        boolean loading = state.isLoading();
        binding.skeletonView.getRoot().setVisibility(loading ? View.VISIBLE : View.GONE);

        if (loading) {
            binding.skeletonView.shimmerSkeleton.startShimmer();
            binding.recyclerPopularProducts.setVisibility(View.GONE);
            stateView.hide();
            return;
        }

        binding.skeletonView.shimmerSkeleton.stopShimmer();

        List<Product> products = state.dataOrNull();
        if (products != null) {
            popularProductsAdapter.productList = products;
            popularProductsAdapter.notifyDataSetChanged();
            binding.recyclerPopularProducts.setVisibility(View.VISIBLE);
            stateView.hide();
            return;
        }

        binding.recyclerPopularProducts.setVisibility(View.GONE);

        String error = state.errorOrNull();
        if (error != null) {
            stateView.show(R.drawable.ic_empty_products,
                    R.string.state_error_title,
                    error,
                    R.string.state_action_retry,
                    v -> homeViewModel.refresh());
        } else {
            stateView.show(R.drawable.ic_empty_products,
                    R.string.state_home_empty_title,
                    getString(R.string.state_home_empty_message),
                    R.string.state_action_retry,
                    v -> homeViewModel.refresh());
        }
    }

    /**
     * Nạp trang sau khi người dùng cuộn gần đáy trang.
     *
     * <p>
     * Không dùng được {@link InfiniteScrollListener} ở đây: các RecyclerView trên
     * trang chủ đều tắt cuộn lồng và cao theo nội dung nên chúng không bao giờ phát
     * sự kiện cuộn — thứ cuộn thật là NestedScrollView bao ngoài.
     * </p>
     */
    private void setupInfiniteScroll() {
        binding.getRoot().setOnScrollChangeListener(
                (androidx.core.widget.NestedScrollView.OnScrollChangeListener)
                        (v, scrollX, scrollY, oldScrollX, oldScrollY) -> {
                    if (scrollY <= oldScrollY || binding == null) {
                        return;
                    }
                    if (homeViewModel.isLoading() || !homeViewModel.hasMore()) {
                        return;
                    }

                    View content = v.getChildAt(0);
                    if (content == null) {
                        return;
                    }

                    // Còn một màn hình nữa là tới đáy thì bắt đầu nạp
                    int remaining = content.getBottom() - (v.getHeight() + scrollY);
                    if (remaining <= v.getHeight()) {
                        homeViewModel.loadNextPage();
                    }
                });
    }

    private void observeConnectivity() {
        networkMonitor.start(online -> {
            if (binding == null) {
                return;
            }
            binding.offlineBanner.setVisibility(online ? View.GONE : View.VISIBLE);
        });
    }

    @Override
    public void onPause() {
        super.onPause();
        stopAutoScroll();
    }

    @Override
    public void onResume() {
        super.onResume();
        // KHÔNG ép tải lại ở đây. Bản cũ gọi force refresh mỗi lần quay về trang
        // chủ, tức là quét cả collection sau mỗi lần chuyển tab — trên Spark plan
        // đó là đường ngắn nhất tới hết quota đọc. Chỉ tải khi thật sự chưa có gì.
        if (!homeViewModel.hasData() && !homeViewModel.isLoading()) {
            Log.d(TAG, "📱 Fragment resumed - chua co du lieu, tai trang dau");
            homeViewModel.refresh();
        }
        
        // Restart auto scroll if banner exists
        if (bannerAdapter != null && bannerAdapter.getItemCount() > 1) {
            setupAutoScroll(bannerAdapter.getItemCount());
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        Log.d(TAG, "🗑️ Fragment destroyed");
        stopAutoScroll();

        // Không gỡ thì Firestore giữ tham chiếu tới binding đã huỷ và gây rò rỉ
        if (unreadCountListener != null) {
            unreadCountListener.remove();
            unreadCountListener = null;
        }

        if (networkMonitor != null) {
            networkMonitor.stop();
        }

        binding = null;
    }

    /**
     * Chuông thông báo kèm số chưa đọc, cập nhật theo thời gian thực.
     *
     * <p>
     * Số chưa đọc phải đổi ngay khi người dùng đọc thông báo ở màn khác hoặc khi
     * có đơn đổi trạng thái, nên dùng snapshot listener chứ không đọc một lần
     * trong {@code onResume()}.
     * </p>
     */
    private void setupNotificationBell() {
        binding.btnNotifications.setOnClickListener(v ->
                startActivity(new Intent(getActivity(), NotificationCenterActivity.class)));

        unreadCountListener = notificationRepository.listenUnreadCount(count -> {
            // Listener vẫn có thể bắn về sau khi view đã huỷ
            if (binding == null) {
                return;
            }

            if (count <= 0) {
                binding.textNotificationBadge.setVisibility(View.GONE);
                return;
            }

            binding.textNotificationBadge.setVisibility(View.VISIBLE);
            binding.textNotificationBadge.setText(
                    count > MAX_BADGE_COUNT ? MAX_BADGE_LABEL : String.valueOf(count));
        });
    }

    /** Tải lại từ trang đầu theo yêu cầu của người dùng. */
    public void refreshData() {
        Log.d(TAG, "🔄 Manual refresh requested");
        homeViewModel.refresh();
    }
    
    private void setupBannerSlider(View root) {
        bannerViewPager = root.findViewById(R.id.viewPagerBanners);
        dotsIndicator = root.findViewById(R.id.dotsIndicator);
        
        // Tạo sample banner data
        List<Banner> banners = createSampleBanners();
        
        // Setup adapter
        bannerAdapter = new BannerAdapter(banners);
        bannerAdapter.setOnBannerClickListener(banner -> {
            Toast.makeText(getContext(), 
                "Banner clicked: " + banner.getTitle(), 
                Toast.LENGTH_SHORT).show();
        });
        
        bannerViewPager.setAdapter(bannerAdapter);
        
        // Setup dots indicator
        setupDotsIndicator(banners.size());
        
        // Setup auto scroll
        setupAutoScroll(banners.size());
        
        // Listen for page changes
        bannerViewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                currentBannerPosition = position;
                updateDotsIndicator(position);
            }
        });
    }
    
    private List<Banner> createSampleBanners() {
        List<Banner> banners = new ArrayList<>();
        
        // Chỉ cần imageResource, các trường khác không còn hiển thị
        banners.add(new Banner(
            "",
            "",
            "",
            R.drawable.banner_iphone16
        ));
        
        banners.add(new Banner(
            "",
            "",
            "",
            R.drawable.banner_galaxy
        ));
        
        banners.add(new Banner(
            "",
            "",
            "",
            R.drawable.banner_phukien
        ));
        
        return banners;
    }
    
    private void setupDotsIndicator(int count) {
        dotsIndicator.removeAllViews();
        
        for (int i = 0; i < count; i++) {
            View dot = new View(getContext());
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                getResources().getDimensionPixelSize(R.dimen.dot_size),
                getResources().getDimensionPixelSize(R.dimen.dot_size)
            );
            params.setMargins(8, 0, 8, 0);
            dot.setLayoutParams(params);
            
            if (i == 0) {
                dot.setBackgroundResource(R.drawable.dot_active);
            } else {
                dot.setBackgroundResource(R.drawable.dot_inactive);
            }
            
            dotsIndicator.addView(dot);
        }
    }
    
    private void updateDotsIndicator(int position) {
        for (int i = 0; i < dotsIndicator.getChildCount(); i++) {
            View dot = dotsIndicator.getChildAt(i);
            if (i == position) {
                dot.setBackgroundResource(R.drawable.dot_active);
            } else {
                dot.setBackgroundResource(R.drawable.dot_inactive);
            }
        }
    }
    
    private void setupAutoScroll(int bannerCount) {
        bannerHandler = new Handler(Looper.getMainLooper());
        bannerRunnable = new Runnable() {
            @Override
            public void run() {
                if (bannerCount > 1) {
                    currentBannerPosition = (currentBannerPosition + 1) % bannerCount;
                    bannerViewPager.setCurrentItem(currentBannerPosition, true);
                    bannerHandler.postDelayed(this, 5000); // Auto scroll every 5 seconds
                }
            }
        };
        bannerHandler.postDelayed(bannerRunnable, 5000);
    }
    
    private void stopAutoScroll() {
        if (bannerHandler != null && bannerRunnable != null) {
            bannerHandler.removeCallbacks(bannerRunnable);
        }
    }
}