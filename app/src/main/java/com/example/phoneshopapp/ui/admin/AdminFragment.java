package com.example.phoneshopapp.ui.admin;

import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.viewpager2.adapter.FragmentStateAdapter;
import androidx.viewpager2.widget.ViewPager2;
import com.example.phoneshopapp.R;
import com.example.phoneshopapp.data.remote.FunctionsClient;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;

import java.util.Map;

/**
 * Admin Fragment with tabs for Products and Orders management
 */
public class AdminFragment extends Fragment {
  private static final String TAG = "AdminFragment";

  private TabLayout tabLayout;
  private ViewPager2 viewPager;

  @Override
  public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
    View root = inflater.inflate(R.layout.fragment_admin, container, false);

    tabLayout = root.findViewById(R.id.tabLayout);
    viewPager = root.findViewById(R.id.viewPager);

    // Setup ViewPager2 with adapter
    AdminPagerAdapter pagerAdapter = new AdminPagerAdapter(getActivity());
    viewPager.setAdapter(pagerAdapter);

    // Link TabLayout with ViewPager2
    new TabLayoutMediator(tabLayout, viewPager,
        (tab, position) -> {
          switch (position) {
            case 0:
              tab.setText("Sản phẩm");
              break;
            case 1:
              tab.setText("Đơn hàng");
              break;
          }
        }).attach();

    setupHealthCheckTrigger(root);

    return root;
  }

  /**
   * Nút test ẩn: nhấn giữ tiêu đề "Quản lý hệ thống" để gọi callable healthCheck.
   *
   * <p>
   * Chỉ dùng để xác nhận đường dây client → Cloud Functions đã thông. Không có
   * điểm chạm nhìn thấy được nên người dùng thường không bấm nhầm.
   * </p>
   *
   * TẠM THỜI — gỡ ở phase 7.1 cùng với các đoạn code debug khác.
   */
  private void setupHealthCheckTrigger(View root) {
    TextView title = root.findViewById(R.id.textAdminTitle);
    if (title == null) {
      return;
    }

    title.setOnLongClickListener(v -> {
      Toast.makeText(getContext(), R.string.admin_healthcheck_running, Toast.LENGTH_SHORT).show();

      FunctionsClient.getInstance()
          .call("healthCheck")
          .addOnSuccessListener(result -> {
            if (!isAdded()) {
              return;
            }
            Object ts = (result instanceof Map) ? ((Map<?, ?>) result).get("ts") : result;
            Log.d(TAG, "healthCheck OK: " + result);
            Toast.makeText(getContext(),
                getString(R.string.admin_healthcheck_ok, String.valueOf(ts)),
                Toast.LENGTH_LONG).show();
          })
          .addOnFailureListener(e -> {
            if (!isAdded()) {
              return;
            }
            // Ghi mã lỗi gốc ra log, chỉ hiện thông báo tiếng Việt cho người dùng
            Log.e(TAG, "healthCheck that bai", e);
            Toast.makeText(getContext(),
                getString(R.string.admin_healthcheck_failed,
                    FunctionsClient.toVietnameseMessage(e)),
                Toast.LENGTH_LONG).show();
          });

      return true;
    });
  }

  /**
   * Adapter for ViewPager2 to manage Products and Orders tabs
   */
  private static class AdminPagerAdapter extends FragmentStateAdapter {
    public AdminPagerAdapter(FragmentActivity fragmentActivity) {
      super(fragmentActivity);
    }

    @NonNull
    @Override
    public Fragment createFragment(int position) {
      switch (position) {
        case 0:
          return new ProductsTabFragment();
        case 1:
          return new OrdersTabFragment();
        default:
          return new ProductsTabFragment();
      }
    }

    @Override
    public int getItemCount() {
      return 2; // Products and Orders
    }
  }
}
