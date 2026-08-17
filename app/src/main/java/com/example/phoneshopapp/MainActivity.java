package com.example.phoneshopapp;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.navigation.NavController;
import androidx.navigation.Navigation;
import androidx.navigation.ui.NavigationUI;

import com.example.phoneshopapp.data.cart.CartManager;
import com.example.phoneshopapp.data.notification.OrderStatusWatcher;
import com.example.phoneshopapp.databinding.ActivityMainBinding;
import com.example.phoneshopapp.utils.AuthDebugHelper;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.List;

public class MainActivity extends AppCompatActivity implements CartManager.CartUpdateListener {
    private UserManager userManager;

    private ActivityMainBinding binding;
    private ProductManager productManager;
    private CartManager cartManager;

    /** Lắng nghe đơn đổi trạng thái khi app đang mở. Phải gỡ trong onDestroy. */
    private ListenerRegistration orderStatusListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Khởi tạo UserManager
        userManager = UserManager.getInstance(this);
        super.onCreate(savedInstanceState);

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // Khởi tạo ProductManager
        productManager = ProductManager.getInstance();

        // Setup navigation
        NavController navController = Navigation.findNavController(this, R.id.nav_host_fragment_activity_main);
        
        // Ẩn mục Admin nếu không phải admin
        if (!"admin".equalsIgnoreCase(userManager.getRole())) {
            binding.navView.getMenu().findItem(R.id.navigation_admin).setVisible(false);
        }

        // Initialize cart manager
        cartManager = CartManager.getInstance();
        cartManager.initialize(this);
        cartManager.addCartUpdateListener(this);

        // Setup cart navigation
        setupCartNavigation(navController);

        // Initialize cart badge
        updateCartBadge();

        // Đường nhanh báo đổi trạng thái đơn, không phải đợi worker 15 phút
        orderStatusListener = OrderStatusWatcher.start(this);
    }

    private void setupCartNavigation(NavController navController) {
        binding.navView.setOnItemSelectedListener(item -> {
            int itemId = item.getItemId();

            if (itemId == R.id.navigation_cart) {
                // Debug auth state before accessing cart
                AuthDebugHelper.debugAuthState(this);

                // Check if user is logged in before navigating to cart
                if (!AuthDebugHelper.isUserFullyAuthenticated(this)) {
                    Toast.makeText(this, "Vui lòng đăng nhập để xem giỏ hàng", Toast.LENGTH_LONG).show();
                    // Navigate to login
                    Intent loginIntent = new Intent(this, LoginActivity.class);
                    startActivity(loginIntent);
                    return false;
                }

                // Navigate to CartActivity
                Intent intent = new Intent(this, CartActivity.class);
                startActivity(intent);
                // Don't return true vì cart không phải fragment trong bottom nav
                return false;
            } else {
                // Use NavigationUI for fragments - nó tự động sync selection
                return NavigationUI.onNavDestinationSelected(item, navController);
            }
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (cartManager != null) {
            cartManager.removeCartUpdateListener(this);
        }

        // Không gỡ thì Firestore giữ tham chiếu tới Activity và rò rỉ bộ nhớ
        if (orderStatusListener != null) {
            orderStatusListener.remove();
            orderStatusListener = null;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();

        // Debug authentication state
        AuthDebugHelper.debugAuthState(this);

        if (cartManager != null) {
            cartManager.refreshCart();
        }
        updateCartBadge();
    }

    // CartManager.CartUpdateListener implementations
    @Override
    public void onCartUpdated(List<com.example.phoneshopapp.models.CartItem> cartItems) {
        runOnUiThread(() -> {
            updateCartBadge();
        });
    }

    @Override
    public void onCartCountChanged(int count) {
        runOnUiThread(() -> {
            updateCartBadge();
        });
    }

    @Override
    public void onCartError(String message) {
        runOnUiThread(() -> {
            Log.e("MainActivity", "Cart error: " + message);
            Toast.makeText(this, "Lỗi giỏ hàng: " + message, Toast.LENGTH_LONG).show();
        });
    }

    private void updateCartBadge() {
        if (binding == null || cartManager == null)
            return;

        BottomNavigationView nav = binding.navView;
        int count = cartManager.getTotalItemCount();
        var badge = nav.getOrCreateBadge(R.id.navigation_cart);

        if (count > 0) {
            badge.setVisible(true);
            badge.setNumber(count);
        } else {
            badge.clearNumber();
            badge.setVisible(false);
        }
    }
}
