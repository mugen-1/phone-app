package com.example.phoneshopapp.data.order;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.example.phoneshopapp.BuildConfig;
import com.example.phoneshopapp.data.FirestoreCollections;
import com.example.phoneshopapp.data.config.ShippingConfigRepository;
import com.example.phoneshopapp.models.CartItem;
import com.example.phoneshopapp.utils.PreferencesManager;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Bản chạy hoàn toàn bằng Firestore client SDK, không cần server nào đang bật.
 *
 * <p>
 * <b>Vì sao có lớp này:</b> Cloud Functions bắt buộc Blaze plan. Ở gói Spark,
 * {@link FunctionsOrderService} chỉ chạy được khi có laptop bật emulator kèm
 * theo — nghĩa là app không đặt hàng được trên điện thoại thật. Lớp này port
 * nguyên logic từ {@code functions/lib/orderCore.js} và
 * {@code functions/lib/voucherCore.js} sang chạy trên máy người dùng.
 * </p>
 *
 * <p>
 * <b>Vẫn giữ nguyên nguyên tắc quan trọng nhất:</b> giá LUÔN được đọc từ
 * Firestore ngay bên trong transaction, KHÔNG bao giờ lấy từ giỏ hàng phía
 * client. Con số hiển thị ở màn thanh toán chỉ là ước tính.
 * </p>
 *
 * <p>
 * <b>Đánh đổi đã biết:</b> vì client tự trừ kho và tự cộng lượt voucher nên
 * người dùng có kiến thức có thể can thiệp. Firestore rules siết lại phần nào
 * (chỉ cho đụng đúng field tồn kho) nhưng không loại bỏ hoàn toàn. Xem mục
 * "Kiến trúc và đánh đổi" trong README.
 * </p>
 *
 * <p>
 * <b>Khác biệt so với Admin SDK:</b> client SDK KHÔNG cho chạy query bên trong
 * transaction — chỉ đọc được document theo id. Nên giỏ hàng và số đơn đã đặt
 * phải truy vấn TRƯỚC khi mở transaction. Hệ quả: hai dữ liệu đó không nằm trong
 * phạm vi nguyên tử của transaction, chi tiết ghi ở từng chỗ dùng bên dưới.
 * </p>
 */
public class LocalOrderService implements OrderService {

    private static final String TAG = "LocalOrderService";

    private static final String SEQUENCE_DOC_ID = "counter";
    private static final String REDEMPTIONS_SUBCOL = "redemptions";

    /** Số ngày dự kiến giao hàng, giữ đúng như bản Node. */
    private static final long DELIVERY_DAYS_MS = 3L * 24L * 60L * 60L * 1000L;

    private final FirebaseFirestore db;
    private final FirebaseAuth auth;
    private final Context appContext;

    public LocalOrderService(@NonNull Context context) {
        this(context, FirebaseFirestore.getInstance(), FirebaseAuth.getInstance());
    }

    LocalOrderService(@NonNull Context context, FirebaseFirestore db, FirebaseAuth auth) {
        this.appContext = context.getApplicationContext();
        this.db = db;
        this.auth = auth;
    }

    // -------------------------------------------------------------------------
    // createOrder
    // -------------------------------------------------------------------------

    @NonNull
    @Override
    public Task<CreateOrderResult> createOrder(@NonNull CreateOrderRequest request) {
        final String uid;
        final List<CreateOrderRequest.Line> lines;
        try {
            uid = requireUid();
            lines = OrderCore.validateInput(request);
        } catch (OrderServiceException e) {
            return Tasks.forException(e);
        }

        final String voucherCode = VoucherCore.normalizeCode(request.getVoucherCode());

        // Client SDK không chạy được query trong transaction nên phải đọc trước:
        //  - giỏ hàng: chỉ cần danh sách document để xoá sau khi đặt xong
        //  - số đơn đã đặt: phục vụ điều kiện firstOrderOnly của voucher
        Task<QuerySnapshot> cartTask = db.collection(FirestoreCollections.CARTS)
                .whereEqualTo("userId", uid)
                .get();

        Task<QuerySnapshot> orderCountTask = voucherCode != null
                ? db.collection(FirestoreCollections.ORDERS).whereEqualTo("userId", uid).get()
                : Tasks.forResult(null);

        return Tasks.whenAllComplete(cartTask, orderCountTask)
                .continueWithTask(ignored -> {
                    if (!cartTask.isSuccessful()) {
                        throw cartTask.getException();
                    }
                    if (!orderCountTask.isSuccessful()) {
                        throw orderCountTask.getException();
                    }

                    List<DocumentReference> cartRefs = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : cartTask.getResult()) {
                        cartRefs.add(doc.getReference());
                    }

                    long userOrderCount = orderCountTask.getResult() != null
                            ? orderCountTask.getResult().size() : 0L;

                    return runCreateOrderTransaction(uid, request, lines, voucherCode,
                            cartRefs, userOrderCount);
                })
                .continueWith(task -> {
                    if (!task.isSuccessful()) {
                        throw unwrap(task.getException());
                    }
                    return task.getResult();
                });
    }

    private Task<CreateOrderResult> runCreateOrderTransaction(
            String uid,
            CreateOrderRequest request,
            List<CreateOrderRequest.Line> lines,
            @Nullable String voucherCode,
            List<DocumentReference> cartRefs,
            long userOrderCount) {

        return db.runTransaction(transaction -> {
            // ================= GIAI ĐOẠN ĐỌC =================
            // Firestore bắt buộc đọc hết trước khi ghi

            Set<String> productIds = new LinkedHashSet<>();
            Set<String> variantIds = new LinkedHashSet<>();
            for (CreateOrderRequest.Line line : lines) {
                productIds.add(line.getProductId());
                if (line.getVariantId() != null) {
                    variantIds.add(line.getVariantId());
                }
            }

            Map<String, Map<String, Object>> productsById = new LinkedHashMap<>();
            for (String id : productIds) {
                productsById.put(id, dataOrNull(transaction.get(
                        db.collection(FirestoreCollections.PHONES).document(id))));
            }

            Map<String, Map<String, Object>> variantsById = new LinkedHashMap<>();
            for (String id : variantIds) {
                variantsById.put(id, dataOrNull(transaction.get(
                        db.collection(FirestoreCollections.PRODUCT_VARIANTS).document(id))));
            }

            Map<String, Object> addressData = dataOrNull(transaction.get(
                    db.collection(FirestoreCollections.ADDRESSES).document(request.getAddressId())));

            Map<String, Object> shippingConfig = dataOrNull(transaction.get(
                    db.collection(FirestoreCollections.CONFIG).document(ShippingConfigRepository.DOC_ID)));

            DocumentReference counterRef = db.collection(FirestoreCollections.ORDER_SEQUENCE)
                    .document(SEQUENCE_DOC_ID);
            Map<String, Object> counterData = dataOrNull(transaction.get(counterRef));

            DocumentReference voucherRef = voucherCode != null
                    ? db.collection(FirestoreCollections.VOUCHERS).document(voucherCode) : null;
            DocumentReference redemptionRef = voucherRef != null
                    ? voucherRef.collection(REDEMPTIONS_SUBCOL).document(uid) : null;

            Map<String, Object> voucherData =
                    voucherRef != null ? dataOrNull(transaction.get(voucherRef)) : null;
            Map<String, Object> redemptionData =
                    redemptionRef != null ? dataOrNull(transaction.get(redemptionRef)) : null;

            // ================= GIAI ĐOẠN TÍNH =================
            // Không chạm Firestore ở đây

            Date now = new Date();

            Long currentSeq = OrderCore.readLongOrNull(counterData, "value");
            long nextSeq = (currentSeq != null ? currentSeq : 0L) + 1L;
            String orderCode = OrderCore.formatOrderCode(nextSeq);

            // Đọc thêm một document nữa để thay cho create() — client SDK không có
            // create(), mà set() thì ghi đè im lặng nếu mã đơn trùng
            DocumentReference orderRef =
                    db.collection(FirestoreCollections.ORDERS).document(orderCode);
            if (transaction.get(orderRef).exists()) {
                throw business("Mã đơn hàng vừa bị trùng. Vui lòng thử lại.");
            }

            if (addressData == null) {
                throw business("Không tìm thấy địa chỉ giao hàng.");
            }
            if (!uid.equals(addressData.get("userId"))) {
                throw business("Địa chỉ giao hàng không thuộc về bạn.");
            }

            List<Map<String, Object>> orderItems = new ArrayList<>();
            List<VoucherCore.Line> voucherLines = new ArrayList<>();
            Map<String, Long> newStockByVariant = new LinkedHashMap<>();
            long subtotalVnd = 0L;

            for (CreateOrderRequest.Line line : lines) {
                Map<String, Object> productData = productsById.get(line.getProductId());
                if (productData == null) {
                    throw business("Sản phẩm trong giỏ không còn tồn tại. "
                            + "Vui lòng kiểm tra lại giỏ hàng.");
                }

                String productName = productData.get("name") != null
                        ? String.valueOf(productData.get("name")) : line.getProductId();

                Map<String, Object> variantData = null;
                if (line.getVariantId() != null) {
                    variantData = variantsById.get(line.getVariantId());
                    if (variantData == null) {
                        throw business("Phiên bản của sản phẩm \"" + productName
                                + "\" không còn tồn tại.");
                    }
                    if (!line.getProductId().equals(variantData.get("productId"))) {
                        throw business("Phiên bản không khớp với sản phẩm \""
                                + productName + "\".");
                    }
                    if (!OrderCore.isVariantAvailable(variantData)) {
                        throw business("Sản phẩm \"" + productName
                                + "\" hiện đang ngừng bán.");
                    }

                    long stock = OrderCore.readVariantStock(variantData);
                    if (stock < line.getQuantity()) {
                        throw business("Sản phẩm \"" + productName + "\" chỉ còn "
                                + stock + " sản phẩm.");
                    }

                    newStockByVariant.put(line.getVariantId(), stock - line.getQuantity());
                }

                long unitPriceVnd;
                try {
                    unitPriceVnd = OrderCore.resolvePriceVnd(variantData, productData, productName);
                } catch (OrderServiceException e) {
                    throw new BusinessRuleException(e);
                }

                long lineTotalVnd = unitPriceVnd * line.getQuantity();
                subtotalVnd += lineTotalVnd;

                Map<String, Object> attrs = OrderCore.readMap(variantData, "attributes");
                Map<String, Object> display = OrderCore.readMap(variantData, "display");

                // Ngành hàng của dòng hàng, dùng đối chiếu applicableCategories của voucher
                voucherLines.add(new VoucherCore.Line(
                        productData.get("category") != null
                                ? String.valueOf(productData.get("category")) : null,
                        lineTotalVnd));

                Map<String, Object> item = new HashMap<>();
                item.put("productId", line.getProductId());
                item.put("productName", productName);
                item.put("price", unitPriceVnd);
                item.put("quantity", line.getQuantity());
                item.put("imageUrl", productData.get("imageUrl"));
                item.put("totalPrice", lineTotalVnd);
                item.put("variantId", line.getVariantId());
                item.put("variantName", readNested(display, "name"));
                item.put("variantShortName", readNested(display, "shortName"));
                item.put("variantColor", readNested(attrs, "color"));
                item.put("variantColorHex", readNested(attrs, "colorHex"));
                item.put("variantRam", readNested(attrs, "ram"));
                item.put("variantStorage", readNested(attrs, "storage"));
                orderItems.add(item);
            }

            // Voucher được kiểm tra LẠI ngay trong transaction. Không tin kết quả
            // validateVoucher gọi trước đó vì lượt dùng hoặc hạn có thể đã đổi.
            long discountVnd = 0L;
            boolean voucherApplied = false;

            if (voucherRef != null) {
                Long redeemed = OrderCore.readLongOrNull(redemptionData, "count");
                VoucherResult result = VoucherCore.evaluateVoucher(
                        voucherData, voucherLines, subtotalVnd,
                        redeemed != null ? redeemed : 0L,
                        userOrderCount, now.getTime());

                if (!result.isValid()) {
                    if (BuildConfig.DEBUG) {
                        Log.i(TAG, "createOrder tu choi voucher: " + result.getReason());
                    }
                    throw business(result.getMessage());
                }

                discountVnd = result.getDiscountVnd();
                voucherApplied = true;
            }

            // Cùng hàm mà màn Thanh toán dùng để hiển thị, nên con số khách thấy
            // trước khi bấm và con số ghi vào đơn không thể lệch nhau
            OrderCore.Totals totals = OrderCore.calcTotals(subtotalVnd, shippingConfig, discountVnd);
            long shippingFeeVnd = totals.shippingFeeVnd;
            long totalVnd = totals.totalVnd;

            Map<String, Object> orderDoc = buildOrderDoc(uid, request, orderCode, orderItems,
                    addressData, subtotalVnd, shippingFeeVnd, discountVnd, totalVnd,
                    voucherCode, now);

            // ================= GIAI ĐOẠN GHI =================

            // Trừ tồn kho từng variant
            for (Map.Entry<String, Long> entry : newStockByVariant.entrySet()) {
                transaction.update(
                        db.collection(FirestoreCollections.PRODUCT_VARIANTS).document(entry.getKey()),
                        "inventory.stockQuantity", entry.getValue());
            }

            // Tăng bộ đếm mã đơn
            Map<String, Object> counterUpdate = new HashMap<>();
            counterUpdate.put("value", nextSeq);
            counterUpdate.put("updatedAt", now);
            transaction.set(counterRef, counterUpdate, com.google.firebase.firestore.SetOptions.merge());

            transaction.set(orderRef, orderDoc);

            // Trừ lượt voucher nguyên tử cùng với việc tạo đơn
            if (voucherApplied) {
                transaction.update(voucherRef, "usedCount", FieldValue.increment(1));

                Map<String, Object> redemption = new HashMap<>();
                redemption.put("uid", uid);
                redemption.put("count", FieldValue.increment(1));
                redemption.put("lastOrderCode", orderCode);
                redemption.put("lastRedeemedAt", now);
                transaction.set(redemptionRef, redemption,
                        com.google.firebase.firestore.SetOptions.merge());
            }

            // Xoá giỏ hàng của user
            for (DocumentReference cartRef : cartRefs) {
                transaction.delete(cartRef);
            }

            return new CreateOrderResult(orderCode, orderCode, totalVnd, discountVnd);
        });
    }

    /** Dựng document đơn hàng, giữ đúng schema mà models/Order.java đọc được. */
    private Map<String, Object> buildOrderDoc(String uid, CreateOrderRequest request,
                                              String orderCode, List<Map<String, Object>> items,
                                              Map<String, Object> addressData,
                                              long subtotalVnd, long shippingFeeVnd,
                                              long discountVnd, long totalVnd,
                                              @Nullable String voucherCode, Date now) {
        CreateOrderRequest.Customer customer = request.getCustomer();

        Map<String, Object> customerInfo = new HashMap<>();
        customerInfo.put("fullName", firstNonEmpty(customer.getFullName(),
                readNested(addressData, "recipientName")));
        customerInfo.put("phone", firstNonEmpty(customer.getPhone(),
                readNested(addressData, "phone")));
        customerInfo.put("email", customer.getEmail());
        customerInfo.put("address", firstNonEmpty(readNested(addressData, "fullAddress"), ""));
        customerInfo.put("note", customer.getNote());

        Map<String, Object> pricing = new HashMap<>();
        pricing.put("subtotal", subtotalVnd);
        pricing.put("shippingFee", shippingFeeVnd);
        pricing.put("discount", discountVnd);
        pricing.put("total", totalVnd);

        Map<String, Object> paymentInfo = new HashMap<>();
        paymentInfo.put("method", request.getPaymentMethod());
        // UNPAID: đơn vừa tạo là chưa trả gì cả. PENDING dành cho lúc đã khởi tạo
        // giao dịch và đang chờ admin đối chiếu sao kê.
        paymentInfo.put("status", "UNPAID");
        paymentInfo.put("paidAt", null);
        paymentInfo.put("transactionId", null);
        paymentInfo.put("transactionRef", null);
        paymentInfo.put("confirmedByAdminUid", null);
        paymentInfo.put("note", null);
        paymentInfo.put("proofImageUrl", null);

        Map<String, Object> firstStatus = new HashMap<>();
        firstStatus.put("status", "PENDING");
        firstStatus.put("timestamp", now);
        firstStatus.put("note", "Đơn hàng được tạo");

        List<Map<String, Object>> statusHistory = new ArrayList<>();
        statusHistory.add(firstStatus);

        Map<String, Object> doc = new HashMap<>();
        doc.put("orderId", orderCode);
        doc.put("orderCode", orderCode);
        doc.put("userId", uid);
        doc.put("customerInfo", customerInfo);
        doc.put("addressId", request.getAddressId());
        doc.put("items", items);
        doc.put("pricing", pricing);
        doc.put("paymentInfo", paymentInfo);
        doc.put("voucherCode", voucherCode);
        doc.put("orderStatus", "PENDING");
        doc.put("statusHistory", statusHistory);
        doc.put("hasReview", false);
        doc.put("reviewId", null);
        doc.put("createdAt", now);
        doc.put("updatedAt", now);
        doc.put("estimatedDelivery", new Date(now.getTime() + DELIVERY_DAYS_MS));
        return doc;
    }

    // -------------------------------------------------------------------------
    // cancelOrder
    // -------------------------------------------------------------------------

    @NonNull
    @Override
    public Task<Void> cancelOrder(@NonNull String orderId) {
        final String uid;
        try {
            uid = requireUid();
        } catch (OrderServiceException e) {
            return Tasks.forException(e);
        }

        if (orderId.trim().isEmpty()) {
            return Tasks.forException(new OrderServiceException("Thiếu mã đơn hàng."));
        }

        return db.runTransaction(transaction -> {
            // ---- ĐỌC ----
            DocumentReference orderRef =
                    db.collection(FirestoreCollections.ORDERS).document(orderId);
            Map<String, Object> orderData = dataOrNull(transaction.get(orderRef));

            Map<String, Object> userData = dataOrNull(transaction.get(
                    db.collection(FirestoreCollections.USERS).document(uid)));
            boolean isAdmin = userData != null && "admin".equals(userData.get("role"));

            try {
                OrderCore.assertCancellable(orderData, uid, isAdmin);
            } catch (OrderServiceException e) {
                throw new BusinessRuleException(e);
            }

            // Cộng dồn số lượng cần hoàn theo từng variant
            Map<String, Long> restoreByVariant = new LinkedHashMap<>();
            for (Map<String, Object> item : readItems(orderData)) {
                Object variantId = item.get("variantId");
                if (variantId == null) {
                    continue;
                }
                Long qty = OrderCore.readLongOrNull(item, "quantity");
                String key = String.valueOf(variantId);
                restoreByVariant.put(key,
                        restoreByVariant.getOrDefault(key, 0L) + (qty != null ? qty : 0L));
            }

            // Đọc tồn kho hiện tại để cộng lại
            Map<String, Long> newStockByVariant = new LinkedHashMap<>();
            for (Map.Entry<String, Long> entry : restoreByVariant.entrySet()) {
                DocumentReference variantRef = db.collection(FirestoreCollections.PRODUCT_VARIANTS)
                        .document(entry.getKey());
                Map<String, Object> variantData = dataOrNull(transaction.get(variantRef));

                if (variantData == null) {
                    // Variant đã bị xoá thì bỏ qua, không hoàn kho vào chỗ không tồn tại
                    if (BuildConfig.DEBUG) {
                        Log.w(TAG, "Bo qua hoan kho vi variant khong con ton tai: "
                                + entry.getKey());
                    }
                    continue;
                }
                newStockByVariant.put(entry.getKey(),
                        OrderCore.readVariantStock(variantData) + entry.getValue());
            }

            // ---- GHI ----
            Date now = new Date();

            for (Map.Entry<String, Long> entry : newStockByVariant.entrySet()) {
                transaction.update(
                        db.collection(FirestoreCollections.PRODUCT_VARIANTS).document(entry.getKey()),
                        "inventory.stockQuantity", entry.getValue());
            }

            Map<String, Object> historyEntry = new HashMap<>();
            historyEntry.put("status", "CANCELLED");
            historyEntry.put("timestamp", now);
            historyEntry.put("note", "Khách hàng huỷ đơn");

            Map<String, Object> updates = new HashMap<>();
            updates.put("orderStatus", "CANCELLED");
            updates.put("updatedAt", now);
            updates.put("statusHistory", FieldValue.arrayUnion(historyEntry));
            transaction.update(orderRef, updates);

            return null;
        }).continueWith(task -> {
            if (!task.isSuccessful()) {
                throw unwrap(task.getException());
            }
            return null;
        });
    }

    // -------------------------------------------------------------------------
    // validateVoucher
    // -------------------------------------------------------------------------

    @NonNull
    @Override
    public Task<VoucherResult> validateVoucher(@Nullable String rawCode,
                                               @NonNull List<CartItem> items) {
        final String uid;
        try {
            uid = requireUid();
        } catch (OrderServiceException e) {
            return Tasks.forException(e);
        }

        String code = VoucherCore.normalizeCode(rawCode);
        if (code == null) {
            return Tasks.forException(new OrderServiceException("Vui lòng nhập mã giảm giá."));
        }
        if (items.isEmpty()) {
            return Tasks.forException(new OrderServiceException("Giỏ hàng đang trống."));
        }

        if (!consumeRateLimitSlot()) {
            return Tasks.forException(new OrderServiceException(
                    "Bạn đã thử quá nhiều mã. Vui lòng đợi ít phút rồi thử lại."));
        }

        // Xem trước không cần nguyên tử: đọc thẳng, không mở transaction
        DocumentReference voucherRef =
                db.collection(FirestoreCollections.VOUCHERS).document(code);

        Task<DocumentSnapshot> voucherTask = voucherRef.get();
        Task<DocumentSnapshot> redemptionTask =
                voucherRef.collection(REDEMPTIONS_SUBCOL).document(uid).get();
        Task<QuerySnapshot> ordersTask =
                db.collection(FirestoreCollections.ORDERS).whereEqualTo("userId", uid).get();

        return resolveLines(items)
                .continueWithTask(linesTask -> {
                    if (!linesTask.isSuccessful()) {
                        throw linesTask.getException();
                    }
                    List<VoucherCore.Line> lines = linesTask.getResult();

                    return Tasks.whenAllComplete(voucherTask, redemptionTask, ordersTask)
                            .continueWith(ignored -> {
                                if (!voucherTask.isSuccessful()) {
                                    throw voucherTask.getException();
                                }

                                long subtotalVnd = 0L;
                                for (VoucherCore.Line line : lines) {
                                    subtotalVnd += line.getLineTotalVnd();
                                }

                                Map<String, Object> voucherData =
                                        dataOrNull(voucherTask.getResult());

                                long redeemedCount = 0L;
                                if (redemptionTask.isSuccessful()) {
                                    Long value = OrderCore.readLongOrNull(
                                            dataOrNull(redemptionTask.getResult()), "count");
                                    redeemedCount = value != null ? value : 0L;
                                }

                                long orderCount = ordersTask.isSuccessful()
                                        ? ordersTask.getResult().size() : 0L;

                                VoucherResult result = VoucherCore.evaluateVoucher(
                                        voucherData, lines, subtotalVnd, redeemedCount,
                                        orderCount, System.currentTimeMillis());

                                if (!result.isValid() && BuildConfig.DEBUG) {
                                    Log.i(TAG, "validateVoucher tu choi: " + result.getReason());
                                }
                                return result;
                            });
                })
                .continueWith(task -> {
                    if (!task.isSuccessful()) {
                        throw unwrap(task.getException());
                    }
                    return task.getResult();
                });
    }

    /**
     * Tra giá THẬT từ Firestore cho từng dòng hàng.
     *
     * <p>
     * Giá và ngành hàng đều đọc từ server, không lấy con số đang có sẵn trong
     * {@link CartItem} — giữ đúng nguyên tắc dù đây chỉ là bước xem trước.
     * </p>
     */
    private Task<List<VoucherCore.Line>> resolveLines(List<CartItem> items) {
        List<Task<?>> reads = new ArrayList<>();
        Map<String, Task<DocumentSnapshot>> productTasks = new LinkedHashMap<>();
        Map<String, Task<DocumentSnapshot>> variantTasks = new LinkedHashMap<>();

        for (CartItem item : items) {
            String productId = item.getProductId();
            if (productId != null && !productTasks.containsKey(productId)) {
                Task<DocumentSnapshot> task =
                        db.collection(FirestoreCollections.PHONES).document(productId).get();
                productTasks.put(productId, task);
                reads.add(task);
            }

            String variantId = item.getVariantId();
            if (variantId != null && !variantId.isEmpty() && !variantTasks.containsKey(variantId)) {
                Task<DocumentSnapshot> task = db.collection(FirestoreCollections.PRODUCT_VARIANTS)
                        .document(variantId).get();
                variantTasks.put(variantId, task);
                reads.add(task);
            }
        }

        return Tasks.whenAllSuccess(reads).continueWith(ignored -> {
            List<VoucherCore.Line> lines = new ArrayList<>();

            for (CartItem item : items) {
                Task<DocumentSnapshot> productTask = productTasks.get(item.getProductId());
                Map<String, Object> productData =
                        productTask != null ? dataOrNull(productTask.getResult()) : null;

                if (productData == null) {
                    throw new OrderServiceException("Sản phẩm trong giỏ không còn tồn tại. "
                            + "Vui lòng kiểm tra lại giỏ hàng.");
                }

                String productName = productData.get("name") != null
                        ? String.valueOf(productData.get("name")) : item.getProductId();

                Task<DocumentSnapshot> variantTask = item.getVariantId() != null
                        ? variantTasks.get(item.getVariantId()) : null;
                Map<String, Object> variantData =
                        variantTask != null ? dataOrNull(variantTask.getResult()) : null;

                long unitPriceVnd =
                        OrderCore.resolvePriceVnd(variantData, productData, productName);

                lines.add(new VoucherCore.Line(
                        productData.get("category") != null
                                ? String.valueOf(productData.get("category")) : null,
                        unitPriceVnd * item.getQuantity()));
            }
            return lines;
        });
    }

    /**
     * Đếm lượt thử mã trong cửa sổ 10 phút, lưu ngay trên máy.
     *
     * <p>
     * <b>Đây là biện pháp YẾU HƠN bản server:</b> bộ đếm nằm trong
     * SharedPreferences của chính người dùng nên xoá dữ liệu app là reset được.
     * Chấp nhận vì không có server nào đáng tin để đếm hộ. Bản
     * {@link FunctionsOrderService} vẫn dùng bộ đếm {@code rate_limits/{uid}}
     * phía server như cũ.
     * </p>
     *
     * @return true nếu còn lượt thử
     */
    private boolean consumeRateLimitSlot() {
        PreferencesManager prefs = PreferencesManager.getInstance(appContext);
        long nowMs = System.currentTimeMillis();

        int count = prefs.getVoucherAttemptCount();
        long windowStartMs = prefs.getVoucherWindowStartMs();

        if (!VoucherCore.isWithinRateLimit(count, windowStartMs, nowMs)) {
            return false;
        }

        // Hết cửa sổ thì bắt đầu đếm lại từ đầu
        if (nowMs - windowStartMs >= VoucherCore.RATE_LIMIT_WINDOW_MS) {
            prefs.saveVoucherAttempt(1, nowMs);
        } else {
            prefs.saveVoucherAttempt(count + 1, windowStartMs);
        }
        return true;
    }

    // -------------------------------------------------------------------------
    // Tiện ích
    // -------------------------------------------------------------------------

    private String requireUid() throws OrderServiceException {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            throw new OrderServiceException("Bạn cần đăng nhập để thực hiện thao tác này.");
        }
        return user.getUid();
    }

    @Nullable
    private Map<String, Object> dataOrNull(@Nullable DocumentSnapshot snap) {
        return snap != null && snap.exists() ? snap.getData() : null;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> readItems(@Nullable Map<String, Object> orderData) {
        Object raw = orderData != null ? orderData.get("items") : null;
        if (!(raw instanceof List)) {
            return new ArrayList<>();
        }

        List<Map<String, Object>> items = new ArrayList<>();
        for (Object element : (List<Object>) raw) {
            if (element instanceof Map) {
                items.add((Map<String, Object>) element);
            }
        }
        return items;
    }

    @Nullable
    private String readNested(@Nullable Map<String, Object> data, String key) {
        Object value = data != null ? data.get(key) : null;
        return value != null ? String.valueOf(value) : null;
    }

    private String firstNonEmpty(@Nullable String first, @Nullable String second) {
        if (first != null && !first.trim().isEmpty()) {
            return first;
        }
        return second != null ? second : "";
    }

    /** Dựng lỗi nghiệp vụ dạng unchecked để ném được từ trong transaction. */
    private static BusinessRuleException business(String userMessage) {
        return new BusinessRuleException(new OrderServiceException(userMessage));
    }

    /**
     * Lấy lại lỗi nghiệp vụ gốc từ chuỗi cause.
     *
     * <p>
     * Transaction chỉ ném được unchecked exception nên lỗi nghiệp vụ bị bọc
     * trong {@link BusinessRuleException}. Mở ra ở đây để phía trên nhận đúng
     * {@link OrderServiceException} kèm câu tiếng Việt.
     * </p>
     */
    private static Exception unwrap(@Nullable Exception e) {
        Throwable cursor = e;
        while (cursor != null) {
            if (cursor instanceof OrderServiceException) {
                return (OrderServiceException) cursor;
            }
            cursor = cursor.getCause();
        }
        return e != null ? e : new OrderServiceException("Đã xảy ra lỗi không xác định.");
    }

    /** Vỏ unchecked để mang lỗi nghiệp vụ ra khỏi thân transaction. */
    private static class BusinessRuleException extends RuntimeException {
        BusinessRuleException(OrderServiceException cause) {
            super(cause);
        }
    }
}
