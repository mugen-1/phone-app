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
import com.example.phoneshopapp.data.config.ShippingConfigRepository;
import com.example.phoneshopapp.data.order.CreateOrderRequest;
import com.example.phoneshopapp.data.order.OrderCore;
import com.example.phoneshopapp.data.order.CreateOrderResult;
import com.example.phoneshopapp.data.order.OrderErrors;
import com.example.phoneshopapp.data.order.OrderServiceProvider;
import com.example.phoneshopapp.ui.payment.PaymentActivity;
import com.example.phoneshopapp.data.order.VoucherResult;
import com.example.phoneshopapp.dialogs.AddAddressDialog;
import com.example.phoneshopapp.managers.AddressManager;
import com.example.phoneshopapp.models.*;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textview.MaterialTextView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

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

    /**
     * Dữ liệu {@code config/shipping} đọc từ Firestore, null khi chưa tải xong.
     *
     * <p>
     * Phải đọc đúng document mà tầng đặt hàng đọc, chứ không ghi cứng phí ship và
     * ngưỡng miễn phí ở tầng giao diện. Null thì {@code OrderCore} lùi về mặc định
     * — đúng bằng cách tầng đặt hàng xử lý khi document chưa tồn tại.
     * </p>
     */
    private java.util.Map<String, Object> shippingConfig = null;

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
        loadShippingConfig();
        loadCartData();
        loadUserAddresses(); // Mock for now
    }

    /**
     * Tải cấu hình phí ship rồi tính lại bảng tiền.
     *
     * <p>
     * Đọc hỏng thì không báo lỗi: {@code OrderCore} lùi về phí mặc định, giống hệt
     * cách tầng đặt hàng xử lý, nên hai bên vẫn ra cùng một con số. Chặn đặt hàng
     * chỉ vì không đọc được một document cấu hình là phản ứng quá tay.
     * </p>
     */
    private void loadShippingConfig() {
        new ShippingConfigRepository().load()
                .addOnSuccessListener(config -> {
                    shippingConfig = config;
                    updatePricingSummary();
                })
                .addOnFailureListener(e -> {
                    android.util.Log.w(TAG, "Khong doc duoc config/shipping, dung phi mac dinh", e);
                    updatePricingSummary();
                });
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
     * Áp mã giảm giá qua tầng {@link com.example.phoneshopapp.data.order.OrderService}.
     *
     * <p>
     * Toàn bộ việc kiểm tra mã nằm ở tầng dưới: còn hạn không, còn lượt không,
     * đơn đã đạt giá trị tối thiểu chưa, có đúng ngành hàng không. Màn hình chỉ
     * gửi mã và danh sách sản phẩm, rồi nhận về số tiền được giảm.
     * </p>
     *
     * <p>
     * Đây chỉ là bước XEM TRƯỚC. Mã sẽ được kiểm tra lại khi đặt đơn vì lượt
     * dùng và hạn sử dụng có thể đã đổi.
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

        OrderServiceProvider.get(this)
                .validateVoucher(code, cartItems)
                .addOnSuccessListener(this::onValidateVoucherSuccess)
                .addOnFailureListener(this::onValidateVoucherFailure);
    }

    private void onValidateVoucherSuccess(VoucherResult result) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            resetApplyDiscountButton();

            if (result == null) {
                Toast.makeText(this, R.string.checkout_error_unknown, Toast.LENGTH_LONG).show();
                return;
            }

            if (result.isValid()) {
                // Số tiền giảm CHỈ lấy từ tầng đặt hàng, không tự tính ở màn hình
                discountAmount = result.getDiscountVnd();
                appliedVoucherCode = editTextDiscountCode.getText().toString().trim().toUpperCase();
            } else {
                discountAmount = 0;
                appliedVoucherCode = null;
            }

            updatePricingSummary();
            Toast.makeText(this, result.getMessage(), Toast.LENGTH_LONG).show();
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
            Toast.makeText(this, OrderErrors.toUserMessage(e), Toast.LENGTH_LONG).show();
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

        // Cùng hàm mà LocalOrderService dùng khi ghi đơn, và cùng nguồn cấu hình
        OrderCore.Totals totals = OrderCore.calcTotals(subtotal, shippingConfig, discountAmount);

        textTotalItems.setText(String.format("%d sản phẩm", totalItems));
        textSubtotal.setText(CurrencyUtils.formatVnd(totals.subtotalVnd));
        textShippingFee.setText(CurrencyUtils.formatVnd(totals.shippingFeeVnd));
        textTotal.setText(CurrencyUtils.formatVnd(totals.totalVnd));

        if (discountAmount > 0) {
            layoutDiscount.setVisibility(View.VISIBLE);
            textDiscount.setText(CurrencyUtils.formatVndNegative(discountAmount));
        } else {
            layoutDiscount.setVisibility(View.GONE);
        }
    }

    /**
     * Đặt hàng qua tầng {@link com.example.phoneshopapp.data.order.OrderService}.
     *
     * <p>
     * Màn hình chỉ gửi mã sản phẩm, mã biến thể và số lượng. Giá, phí ship và
     * tổng tiền đều do tầng dưới tra lại từ Firestore và tự tính — con số hiển
     * thị ở màn này chỉ là ước tính, số cuối cùng lấy từ kết quả trả về.
     * </p>
     */
    private void processOrder() {
        if (!validateOrderInfo()) {
            return;
        }

        // Show loading
        btnPlaceOrder.setEnabled(false);
        btnPlaceOrder.setText(getString(R.string.checkout_processing));

        OrderServiceProvider.get(this)
                .createOrder(buildCreateOrderRequest())
                .addOnSuccessListener(this::onCreateOrderSuccess)
                .addOnFailureListener(this::onCreateOrderFailure);
    }

    /**
     * Dựng dữ liệu đơn. KHÔNG kèm giá hay tổng tiền.
     */
    private CreateOrderRequest buildCreateOrderRequest() {
        List<CreateOrderRequest.Line> items = new ArrayList<>();
        for (CartItem item : cartItems) {
            items.add(new CreateOrderRequest.Line(
                    item.getProductId(), item.getVariantId(), item.getQuantity()));
        }

        CreateOrderRequest.Customer customer = new CreateOrderRequest.Customer(
                editTextFullName.getText().toString().trim(),
                editTextPhone.getText().toString().trim(),
                editTextEmail.getText().toString().trim(),
                editTextNote.getText() != null ? editTextNote.getText().toString().trim() : "");

        // Mã giảm giá được kiểm tra LẠI trong transaction, không tin kết quả xem trước
        return new CreateOrderRequest(items, selectedAddress.getAddressId(),
                selectedPaymentMethod.name(), appliedVoucherCode, customer);
    }

    private void onCreateOrderSuccess(CreateOrderResult result) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }

            if (result == null || result.getOrderId() == null) {
                resetPlaceOrderButton();
                Toast.makeText(this, R.string.checkout_error_unknown, Toast.LENGTH_LONG).show();
                return;
            }

            android.util.Log.d(TAG, "createOrder OK: " + result.getOrderId()
                    + " total=" + result.getTotalVnd());

            // Giỏ hàng đã bị xoá cùng transaction, làm mới lại phía client cho khớp
            cartManager.refreshCart();

            navigateToOrderSuccess(result.getOrderId(), result.getTotalVnd());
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
            Toast.makeText(this, OrderErrors.toUserMessage(e), Toast.LENGTH_LONG).show();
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
    /**
     * Đặt hàng xong thì đi đâu, tuỳ cách trả tiền.
     *
     * <p>
     * COD không phải trả gì lúc này nên vào thẳng màn cảm ơn. Hai cách còn lại
     * phải qua {@code PaymentActivity} — nó tự rẽ tiếp sang màn VietQR hay cổng
     * mô phỏng dựa trên phương thức đã lưu trong đơn.
     * </p>
     */
    private void navigateToOrderSuccess(String orderId, long totalVnd) {
        if (selectedPaymentMethod != PaymentMethod.COD) {
            startActivity(PaymentActivity.intentFor(this, orderId));
            finish();
            return;
        }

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