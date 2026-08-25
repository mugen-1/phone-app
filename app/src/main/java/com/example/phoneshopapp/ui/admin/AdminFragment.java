package com.example.phoneshopapp.ui.admin;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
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

  /** Vị trí tab Kho trong ViewPager, dùng để gắn badge. */
  private static final int STOCK_TAB_INDEX = 3;

  /**
   * Vị trí tab Thanh toán.
   *
   * <p>
   * Đặt cuối cùng chứ không chen vào giữa: các chỉ số phía trên đang được dùng
   * để gắn badge, chèn tab vào giữa là lệch hết.
   * </p>
   */
  private static final int PAYMENTS_TAB_INDEX = 4;

  /**
   * Notification composer trên Firebase Console.
   *
   * <p>
   * Dùng {@code _} thay cho mã project để không phải nhúng mã đó vào source —
   * Console tự chuyển hướng sang project đang đăng nhập.
   * </p>
   */
  private static final String FIREBASE_CONSOLE_MESSAGING_URL =
      "https://console.firebase.google.com/project/_/notification";

  private TabLayout tabLayout;
  private ViewPager2 viewPager;

  @Override
  public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
    View root = inflater.inflate(R.layout.fragment_admin, container, false);

    tabLayout = root.findViewById(R.id.tabLayout);
    // 5 tab không đủ chỗ trên màn hẹp, cho cuộn ngang thay vì bóp chữ
    tabLayout.setTabMode(TabLayout.MODE_SCROLLABLE);
    viewPager = root.findViewById(R.id.viewPager);

    // Setup ViewPager2 with adapter
    // Truyền chính fragment này chứ không phải Activity, để các tab là fragment
    // con của AdminFragment — nhờ vậy StockTabFragment gọi được getParentFragment()
    // và vòng đời tab gắn đúng với vòng đời tab Admin.
    AdminPagerAdapter pagerAdapter = new AdminPagerAdapter(this);
    viewPager.setAdapter(pagerAdapter);

    // Link TabLayout with ViewPager2
    new TabLayoutMediator(tabLayout, viewPager,
        (tab, position) -> {
          switch (position) {
            case 0:
              tab.setText(getString(R.string.dashboard_tab_title));
              break;
            case 1:
              tab.setText("Sản phẩm");
              break;
            case 2:
              tab.setText("Đơn hàng");
              break;
            case 3:
              tab.setText(getString(R.string.stock_tab_title));
              break;
            case 4:
              tab.setText(getString(R.string.payment_admin_tab_title));
              break;
          }
        }).attach();

    setupHealthCheckTrigger(root);
    setupPromoGuide(root);
    setupBankAccountEditor(root);

    return root;
  }

  /**
   * Mở form sửa tài khoản ngân hàng nhận tiền của shop.
   *
   * <p>
   * Số tài khoản nằm ở {@code config/bank_account} trên Firestore chứ không nằm
   * trong code, nên đổi tài khoản không phải build lại app.
   * </p>
   */
  private void setupBankAccountEditor(View root) {
    View button = root.findViewById(R.id.btnBankAccount);
    if (button == null) {
      return;
    }

    button.setOnClickListener(v -> BankAccountDialog.show(requireContext()));
  }

  /**
   * Hướng dẫn admin tự gửi thông báo khuyến mãi qua Firebase Console.
   *
   * <p>
   * Gửi hàng loạt tới nhiều thiết bị bắt buộc phải có tầng server gọi FCM Admin
   * SDK, tức Cloud Functions, tức Blaze plan. Project giữ Spark nên không viết
   * chức năng gửi trong app; đổi lại Notification composer trên Console gửi tay
   * được miễn phí và không giới hạn.
   * </p>
   */
  private void setupPromoGuide(View root) {
    View button = root.findViewById(R.id.btnPromoGuide);
    if (button == null) {
      return;
    }

    button.setOnClickListener(v -> new AlertDialog.Builder(requireContext())
        .setTitle(R.string.admin_promo_title)
        .setMessage(R.string.admin_promo_message)
        .setPositiveButton(R.string.admin_promo_open_console, (d, w) -> openConsole())
        .setNegativeButton(R.string.admin_promo_close, null)
        .show());
  }

  /** Mở Notification composer trên trình duyệt ngoài. */
  private void openConsole() {
    try {
      startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(FIREBASE_CONSOLE_MESSAGING_URL)));
    } catch (ActivityNotFoundException e) {
      // Máy ảo dựng tối giản có thể không cài trình duyệt nào
      Log.w(TAG, "Khong mo duoc Firebase Console", e);
      Toast.makeText(getContext(), R.string.admin_promo_no_browser, Toast.LENGTH_LONG).show();
    }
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
   * Hiển thị số mặt hàng sắp hết ngay trên tiêu đề tab Kho.
   *
   * <p>
   * StockTabFragment gọi lên đây sau mỗi lần tải hoặc điều chỉnh kho, để admin
   * thấy ngay có bao nhiêu mặt hàng cần nhập thêm mà không phải mở tab.
   * </p>
   *
   * @param count số mặt hàng có tồn kho từ ngưỡng cảnh báo trở xuống
   */
  public void updateStockBadge(int count) {
    updateBadge(STOCK_TAB_INDEX, count);
  }

  /**
   * Hiển thị số lượt chuyển khoản đang chờ đối soát ngay trên tiêu đề tab.
   *
   * <p>
   * Đây là hàng đợi có tiền của khách nằm trong đó — admin phải thấy nó còn dài
   * bao nhiêu ngay khi mở màn Quản trị, chứ không phải sau khi nhớ ra mà bấm vào
   * tab.
   * </p>
   *
   * @param count số lượt đang ở trạng thái chờ xác nhận
   */
  public void updatePendingPaymentBadge(int count) {
    updateBadge(PAYMENTS_TAB_INDEX, count);
  }

  /** Gắn hoặc gỡ badge số trên một tab. */
  private void updateBadge(int tabIndex, int count) {
    if (tabLayout == null || tabLayout.getTabCount() <= tabIndex) {
      return;
    }

    com.google.android.material.tabs.TabLayout.Tab tab = tabLayout.getTabAt(tabIndex);
    if (tab == null) {
      return;
    }

    if (count > 0) {
      tab.getOrCreateBadge().setNumber(count);
    } else {
      tab.removeBadge();
    }
  }

  /**
   * Adapter for ViewPager2 to manage Products, Orders and Stock tabs
   */
  private static class AdminPagerAdapter extends FragmentStateAdapter {
    public AdminPagerAdapter(Fragment hostFragment) {
      super(hostFragment);
    }

    @NonNull
    @Override
    public Fragment createFragment(int position) {
      switch (position) {
        case 0:
          return new DashboardTabFragment();
        case 1:
          return new ProductsTabFragment();
        case 2:
          return new OrdersTabFragment();
        case 3:
          return new StockTabFragment();
        case 4:
          return new PaymentsTabFragment();
        default:
          return new DashboardTabFragment();
      }
    }

    @Override
    public int getItemCount() {
      return 5; // Tổng quan, Sản phẩm, Đơn hàng, Kho, Thanh toán
    }
  }
}
