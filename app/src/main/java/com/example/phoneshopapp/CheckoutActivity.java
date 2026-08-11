package com.example.phoneshopapp;

import com.example.phoneshopapp.utils.CurrencyUtils;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.LinearLayout;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.example.phoneshopapp.adapters.CheckoutItemsAdapter;
import com.example.phoneshopapp.data.cart.CartManager;
import com.example.phoneshopapp.data.remote.FunctionsClient;
import com.example.phoneshopapp.dialogs.AddAddressDialog;
import com.example.phoneshopapp.managers.AddressManager;
import com.example.phoneshopapp.models.*;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textview.MaterialTextView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class CheckoutActivity extends AppCompatActivity {

    private static final String TAG = "CheckoutActivity";
    private static final int REQUEST_ADD_ADDRESS = 1001;

    // UI Components
    private MaterialToolbar toolbar;
    private RecyclerView recyclerViewCheckoutItems;
    private MaterialTextView textTotalItems, textSubtotal, textShippingFee, textTotal, textDiscount;
    private LinearLayout layoutDiscount;
    private TextInputEditText editTextFullName, editTextPhone, editTextEmail, editTextNote, editTextDiscountCode;
    private Spinner spinnerAddress;
    private MaterialButton btnAddAddress, btnPlaceOrder, btnBack, btnApplyDiscount;
    private RadioGroup radioGroupPayment;

    // Data
    private CheckoutItemsAdapter checkoutAdapter;
    private CartManager cartManager;
    private List<CartItem> cartItems;
    private List<Address> userAddresses;
    private Address selectedAddress;
    private PaymentMethod selectedPaymentMethod = PaymentMethod.COD;

    // Chi de hien thi uoc tinh trong luc chon hang.
    // Con so that do server tinh va tra ve trong response cua createOrder.
    private long shippingFee = 30000; // Phi ship co dinh (VND)
    private long discountAmount = 0;

    // Mã đã áp thành công, gửi kèm khi đặt hàng để server trừ lượt.
    // null = chưa áp mã nào.
    private String appliedVoucherCode = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_checkout);

        initViews();
        setupToolbar();
        setupRecyclerView();
        setupPaymentMethods();
        setupClickListeners();

        // Initialize managers
        cartManager = CartManager.getInstance();
        cartManager.initialize(this);

        // Check if user is logged in
        UserManager userManager = UserManager.getInstance(this);
        if (!userManager.isLoggedIn()) {
            Toast.makeText(this, "Vui lòng đăng nhập để tiếp tục", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        loadUserInfo();
        loadCartData();
        loadUserAddresses(); // Mock for now
    }

    private void initViews() {
        toolbar = findViewById(R.id.toolbar);
        recyclerViewCheckoutItems = findViewById(R.id.recyclerViewCheckoutItems);
        textTotalItems = findViewById(R.id.textTotalItems);
        textSubtotal = findViewById(R.id.textSubtotal);
        textShippingFee = findViewById(R.id.textShippingFee);
        textTotal = findViewById(R.id.textTotal);
        layoutDiscount = findViewById(R.id.layoutDiscount);
        textDiscount = findViewById(R.id.textDiscount);
        editTextFullName = findViewById(R.id.editTextFullName);
        editTextPhone = findViewById(R.id.editTextPhone);
        editTextEmail = findViewById(R.id.editTextEmail);
        editTextNote = findViewById(R.id.editTextNote);
        spinnerAddress = findViewById(R.id.spinnerAddress);
        btnAddAddress = findViewById(R.id.btnAddAddress);
        btnPlaceOrder = findViewById(R.id.btnPlaceOrder);
        btnBack = findViewById(R.id.btnBack);
        radioGroupPayment = findViewById(R.id.radioGroupPayment);
        editTextDiscountCode = findViewById(R.id.editTextDiscountCode);
        btnApplyDiscount = findViewById(R.id.btnApplyDiscount);
    }

    private void setupToolbar() {
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setDisplayShowHomeEnabled(true);
        }

        toolbar.setNavigationOnClickListener(v -> onBackPressed());
    }

    private void setupRecyclerView() {
        checkoutAdapter = new CheckoutItemsAdapter();
        recyclerViewCheckoutItems.setLayoutManager(new LinearLayoutManager(this));
        recyclerViewCheckoutItems.setAdapter(checkoutAdapter);
    }

    private void setupPaymentMethods() {
        radioGroupPayment.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == R.id.radioCOD) {
                selectedPaymentMethod = PaymentMethod.COD;
            } else if (checkedId == R.id.radioBankTransfer) {
                selectedPaymentMethod = PaymentMethod.BANK_TRANSFER;
            } else if (checkedId == R.id.radioEWallet) {
                selectedPaymentMethod = PaymentMethod.EWALLET;
            }
        });
    }

    private void setupClickListeners() {
        btnAddAddress.setOnClickListener(v -> {
            android.util.Log.d("CheckoutActivity", "Add Address button clicked");
            showAddAddressDialog();
        });

        btnBack.setOnClickListener(v -> onBackPressed());

        btnPlaceOrder.setOnClickListener(v -> processOrder());

        btnApplyDiscount.setOnClickListener(v -> applyVoucher());
    }

    /**
     * Áp mã giảm giá qua Cloud Function validateVoucher.
     *
     * <p>
     * Toàn bộ việc kiểm tra mã nằm ở server: còn hạn không, còn lượt không, đơn
     * đã đạt giá trị tối thiểu chưa, có đúng ngành hàng không. Client chỉ gửi mã
     * và danh sách sản phẩm, rồi nhận về số tiền được giảm.
     * </p>
     *
     * <p>
     * {@code discountAmount} chỉ được gán từ phản hồi của server — không có
     * đường nào để client tự đặt số tiền giảm.
     * </p>
     */
    private void applyVoucher() {
        String code = editTextDiscountCode.getText() != null
                ? editTextDiscountCode.getText().toString().trim() : "";

        if (code.isEmpty()) {
            Toast.makeText(this, R.string.voucher_empty_code, Toast.LENGTH_SHORT).show();
            return;
        }

        if (cartItems == null || cartItems.isEmpty()) {
            Toast.makeText(this, R.string.voucher_empty_cart, Toast.LENGTH_SHORT).show();
            return;
        }

        btnApplyDiscount.setEnabled(false);
        btnApplyDiscount.setText(getString(R.string.voucher_checking));

        Map<String, Object> payload = new HashMap<>();
        payload.put("code", code);
        payload.put("items", buildVoucherItemsPayload());

        FunctionsClient.getInstance()
                .call("validateVoucher", payload)
                .addOnSuccessListener(this::onValidateVoucherSuccess)
                .addOnFailureListener(this::onValidateVoucherFailure);
    }

    /** Danh sách sản phẩm gửi lên để server tự tra giá. Không kèm giá. */
    private List<Map<String, Object>> buildVoucherItemsPayload() {
        List<Map<String, Object>> items = new ArrayList<>();
        for (CartItem item : cartItems) {
            Map<String, Object> line = new HashMap<>();
            line.put("productId", item.getProductId());
            line.put("variantId", item.getVariantId());
            line.put("quantity", item.getQuantity());
            items.add(line);
        }
        return items;
    }

    private void onValidateVoucherSuccess(Object result) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            resetApplyDiscountButton();

            Map<?, ?> data = (result instanceof Map) ? (Map<?, ?>) result : null;
            if (data == null) {
                Toast.makeText(this, R.string.checkout_error_unknown, Toast.LENGTH_LONG).show();
                return;
            }

            boolean valid = Boolean.TRUE.equals(data.get("valid"));
            String message = data.get("message") != null ? String.valueOf(data.get("message")) : "";

            if (valid) {
                // Số tiền giảm CHỈ lấy từ server
                discountAmount = data.get("discountVnd") instanceof Number
                        ? ((Number) data.get("discountVnd")).longValue() : 0L;
                appliedVoucherCode = editTextDiscountCode.getText().toString().trim().toUpperCase();
            } else {
                discountAmount = 0;
                appliedVoucherCode = null;
            }

            updatePricingSummary();
            Toast.makeText(this, message, Toast.LENGTH_LONG).show();
        });
    }

    private void onValidateVoucherFailure(Exception e) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            // Ghi mã lỗi gốc ra log, chỉ hiện thông báo tiếng Việt cho người dùng
            android.util.Log.e(TAG, "validateVoucher that bai", e);
            resetApplyDiscountButton();
            discountAmount = 0;
            appliedVoucherCode = null;
            updatePricingSummary();
            Toast.makeText(this, FunctionsClient.toVietnameseMessage(e), Toast.LENGTH_LONG).show();
        });
    }

    private void resetApplyDiscountButton() {
        btnApplyDiscount.setEnabled(true);
        btnApplyDiscount.setText(getString(R.string.voucher_apply));
    }

    private void loadUserInfo() {
        UserManager userManager = UserManager.getInstance(this);
        if (userManager.isLoggedIn()) {
            // Auto-fill user information
            editTextEmail.setText(userManager.getUserEmail());
            editTextFullName.setText(userManager.getDisplayName());
            // Phone will be filled from selected address
        }
    }

    private void loadCartData() {
        cartManager = CartManager.getInstance();
        cartManager.initialize(this);

        // Get selected item IDs from Intent
        Intent intent = getIntent();
        ArrayList<String> selectedItemIds = null;
        if (intent != null) {
            selectedItemIds = intent.getStringArrayListExtra("SELECTED_ITEM_IDS");
        }

        if (selectedItemIds == null || selectedItemIds.isEmpty()) {
            android.util.Log.w("CheckoutActivity", "No selected items in Intent, fallback to getSelectedItems()");
            // Fallback: try to get selected items from CartManager (may not work if session lost)
            cartItems = cartManager.getSelectedItems();
        } else {
            android.util.Log.d("CheckoutActivity", "Loading " + selectedItemIds.size() + " items from Intent");
            // Filter cart items by IDs passed from CartActivity
            List<CartItem> allCartItems = cartManager.getCartItems();
            cartItems = new ArrayList<>();
            for (CartItem item : allCartItems) {
                if (item.getId() != null && selectedItemIds.contains(item.getId())) {
                    cartItems.add(item);
                    android.util.Log.d("CheckoutActivity", "  Added item: " + item.getProductName() + " (id=" + item.getId() + ")");
                }
            }
        }

        if (cartItems.isEmpty()) {
            Toast.makeText(this, "Vui lòng chọn sản phẩm để thanh toán", Toast.LENGTH_SHORT).show();
            android.util.Log.e("CheckoutActivity", "No cart items to checkout!");
            finish();
            return;
        }

        android.util.Log.d("CheckoutActivity", "✅ Loaded " + cartItems.size() + " items for checkout");
        checkoutAdapter.updateItems(convertCartItemsToOrderItems(cartItems));
        updatePricingSummary();
    }

    /**
     * Đổi danh sách giỏ hàng sang OrderItem để hiển thị trên màn checkout.
     *
     * <p>
     * Chỉ dùng cho phần hiển thị. Danh sách này KHÔNG được gửi lên server —
     * server tự tra giá từ Firestore theo productId và variantId.
     * </p>
     */
    private List<OrderItem> convertCartItemsToOrderItems(List<CartItem> cartItems) {
        List<OrderItem> orderItems = new ArrayList<>();
        for (CartItem cartItem : cartItems) {
            orderItems.add(OrderItem.fromCartItem(cartItem));
        }
        return orderItems;
    }

    private void loadUserAddresses() {
        AddressManager addressManager = AddressManager.getInstance(this);
        addressManager.getUserAddresses(new com.example.phoneshopapp.repositories.callbacks.AddressesCallback() {
            @Override
            public void onSuccess(java.util.List<com.example.phoneshopapp.models.Address> addresses) {
                userAddresses = addresses;
                setupAddressSpinner();
            }

            @Override
            public void onError(String error) {
                // If no addresses or error, show empty list
                userAddresses = new java.util.ArrayList<>();
                setupAddressSpinner();
                android.util.Log.e("CheckoutActivity", "Error loading addresses: " + error);
            }
        });
    }

    private void setupAddressSpinner() {
        List<String> addressNames = new ArrayList<>();

        if (userAddresses == null || userAddresses.isEmpty()) {
            addressNames.add("Chưa có địa chỉ - Vui lòng thêm địa chỉ mới");
        } else {
            for (Address address : userAddresses) {
                String displayText = address.getAddressName() + " - " + address.getRecipientName();
                if (address.getFullAddress() != null && !address.getFullAddress().isEmpty()) {
                    displayText += " - " + address.getFullAddress();
                }
                addressNames.add(displayText);
            }
        }

        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, addressNames);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerAddress.setAdapter(adapter);

        // Add spinner selection listener
        spinnerAddress.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (position < userAddresses.size()) {
                    selectedAddress = userAddresses.get(position);
                    // Auto-fill phone number from selected address
                    if (selectedAddress.getPhone() != null && !selectedAddress.getPhone().isEmpty()) {
                        editTextPhone.setText(selectedAddress.getPhone());
                    }
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        // Set default address if available
        for (int i = 0; i < userAddresses.size(); i++) {
            if (userAddresses.get(i).isDefault()) {
                spinnerAddress.setSelection(i);
                selectedAddress = userAddresses.get(i);
                if (selectedAddress.getPhone() != null && !selectedAddress.getPhone().isEmpty()) {
                    editTextPhone.setText(selectedAddress.getPhone());
                }
                break;
            }
        }
    }

    private void updatePricingSummary() {
        if (cartItems == null || cartItems.isEmpty()) {
            return;
        }

        int totalItems = 0;
        long subtotal = 0;

        for (CartItem item : cartItems) {
            totalItems += item.getQuantity();
            subtotal += item.getProductPriceVnd() * item.getQuantity();
        }

        long total = subtotal + shippingFee - discountAmount;

        textTotalItems.setText(String.format("%d sản phẩm", totalItems));
        textSubtotal.setText(CurrencyUtils.formatVnd(subtotal));
        textShippingFee.setText(CurrencyUtils.formatVnd(shippingFee));
        textTotal.setText(CurrencyUtils.formatVnd(total));

        if (discountAmount > 0) {
            layoutDiscount.setVisibility(View.VISIBLE);
            textDiscount.setText(CurrencyUtils.formatVndNegative(discountAmount));
        } else {
            layoutDiscount.setVisibility(View.GONE);
        }
    }

    /**
     * Đặt hàng qua Cloud Function createOrder.
     *
     * <p>
     * Client chỉ gửi lên mã sản phẩm, mã biến thể và số lượng. Giá, phí ship và
     * tổng tiền đều do server tự tra và tự tính — con số hiển thị ở màn này chỉ
     * là ước tính, số cuối cùng lấy từ phản hồi của server.
     * </p>
     */
    private void processOrder() {
        if (!validateOrderInfo()) {
            return;
        }

        // Show loading
        btnPlaceOrder.setEnabled(false);
        btnPlaceOrder.setText(getString(R.string.checkout_processing));

        FunctionsClient.getInstance()
                .call("createOrder", buildCreateOrderPayload())
                .addOnSuccessListener(this::onCreateOrderSuccess)
                .addOnFailureListener(this::onCreateOrderFailure);
    }

    /**
     * Dựng payload gửi lên server. KHÔNG kèm giá hay tổng tiền.
     */
    private Map<String, Object> buildCreateOrderPayload() {
        List<Map<String, Object>> items = new ArrayList<>();
        for (CartItem item : cartItems) {
            Map<String, Object> line = new HashMap<>();
            line.put("productId", item.getProductId());
            line.put("variantId", item.getVariantId());
            line.put("quantity", item.getQuantity());
            items.add(line);
        }

        Map<String, Object> customer = new HashMap<>();
        customer.put("fullName", editTextFullName.getText().toString().trim());
        customer.put("phone", editTextPhone.getText().toString().trim());
        customer.put("email", editTextEmail.getText().toString().trim());
        customer.put("note", editTextNote.getText() != null
                ? editTextNote.getText().toString().trim() : "");

        Map<String, Object> payload = new HashMap<>();
        payload.put("items", items);
        payload.put("addressId", selectedAddress.getAddressId());
        payload.put("paymentMethod", selectedPaymentMethod.name());
        // Server validate LẠI mã này trong transaction, không tin kết quả xem trước
        payload.put("voucherCode", appliedVoucherCode);
        payload.put("customer", customer);
        return payload;
    }

    private void onCreateOrderSuccess(Object result) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }

            Map<?, ?> data = (result instanceof Map) ? (Map<?, ?>) result : null;
            if (data == null || data.get("orderId") == null) {
                resetPlaceOrderButton();
                Toast.makeText(this, R.string.checkout_error_unknown, Toast.LENGTH_LONG).show();
                return;
            }

            String orderId = String.valueOf(data.get("orderId"));
            // Tổng tiền lấy từ server, không dùng số client tự tính
            long total = data.get("total") instanceof Number
                    ? ((Number) data.get("total")).longValue() : 0L;

            android.util.Log.d(TAG, "createOrder OK: " + orderId + " total=" + total);

            // Giỏ hàng đã được server xoá, làm mới lại phía client cho khớp
            cartManager.refreshCart();

            navigateToOrderSuccess(orderId, total);
        });
    }

    private void onCreateOrderFailure(Exception e) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            // Ghi mã lỗi gốc ra log, chỉ hiện thông báo tiếng Việt cho người dùng
            android.util.Log.e(TAG, "createOrder that bai", e);
            resetPlaceOrderButton();
            Toast.makeText(this, FunctionsClient.toVietnameseMessage(e), Toast.LENGTH_LONG).show();
        });
    }

    private void resetPlaceOrderButton() {
        btnPlaceOrder.setEnabled(true);
        btnPlaceOrder.setText(getString(R.string.checkout_place_order));
    }



    /**
     * Sang màn hình đặt hàng thành công.
     *
     * @param orderId mã đơn do server sinh
     * @param totalVnd tổng tiền do server tính, không phải số client tự cộng
     */
    private void navigateToOrderSuccess(String orderId, long totalVnd) {
        Intent intent = new Intent(this, OrderSuccessActivity.class);
        intent.putExtra("order_id", orderId);
        intent.putExtra("total_amount", totalVnd);
        startActivity(intent);
        finish();
    }

    private boolean validateOrderInfo() {
        // Validate customer info
        if (editTextFullName.getText() == null || editTextFullName.getText().toString().trim().isEmpty()) {
            editTextFullName.setError("Vui lòng nhập họ tên");
            return false;
        }

        if (editTextPhone.getText() == null || editTextPhone.getText().toString().trim().isEmpty()) {
            editTextPhone.setError("Vui lòng nhập số điện thoại");
            return false;
        }

        if (editTextEmail.getText() == null || editTextEmail.getText().toString().trim().isEmpty()) {
            editTextEmail.setError("Vui lòng nhập email");
            return false;
        }

        // Validate address
        if (selectedAddress == null) {
            Toast.makeText(this, "Vui lòng chọn địa chỉ giao hàng", Toast.LENGTH_SHORT).show();
            return false;
        }

        // Validate cart - must have selected items
        if (cartItems == null || cartItems.isEmpty()) {
            Toast.makeText(this, "Không có sản phẩm nào được chọn", Toast.LENGTH_SHORT).show();
            return false;
        }

        return true;
    }






    // Mock data methods for demo
    private List<CartItem> createMockCartItems() {
        List<CartItem> items = new ArrayList<>();

        // Create mock CartItems using the correct constructor
        CartItem item1 = new CartItem();
        item1.setProductId("1");
        item1.setProductName("iPhone 15 Pro Max 256GB");
        item1.setProductPriceVnd(29990000L);
        item1.setQuantity(1);
        item1.setProductImageUrl("https://example.com/iphone.jpg");
        items.add(item1);

        CartItem item2 = new CartItem();
        item2.setProductId("2");
        item2.setProductName("Samsung Galaxy S24 Ultra");
        item2.setProductPriceVnd(24990000L);
        item2.setQuantity(1);
        item2.setProductImageUrl("https://example.com/samsung.jpg");
        items.add(item2);

        return items;
    }

    @Override
    public boolean onSupportNavigateUp() {
        onBackPressed();
        return true;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == REQUEST_ADD_ADDRESS && resultCode == RESULT_OK) {
            // Refresh address list
            loadUserAddresses();
            Toast.makeText(this, "Địa chỉ đã được cập nhật", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onBackPressed() {
        super.onBackPressed();
        finish();
    }

    private void showAddAddressDialog() {
        AddAddressDialog dialog = new AddAddressDialog(this, new AddAddressDialog.OnAddressAddedListener() {
            @Override
            public void onAddressAdded() {
                // Refresh address list when new address is added
                loadUserAddresses();
            }

            @Override
            public void onAddressCancelled() {
                // Do nothing when cancelled
            }
        });

        dialog.show();
    }
}