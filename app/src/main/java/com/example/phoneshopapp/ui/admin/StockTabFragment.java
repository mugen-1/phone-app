package com.example.phoneshopapp.ui.admin;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.phoneshopapp.R;
import com.example.phoneshopapp.data.remote.FunctionsClient;
import com.example.phoneshopapp.data.variant.VariantRepository;
import com.example.phoneshopapp.models.ProductVariant;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Tab Kho trong màn Quản trị.
 *
 * <p>
 * Cho admin nhìn tồn kho toàn cửa hàng, lọc nhanh mặt hàng sắp hết hoặc đã hết,
 * và điều chỉnh số lượng. Mọi thay đổi đi qua Cloud Function {@code adjustStock}
 * để việc đọc tồn rồi ghi tồn mới là nguyên tử và có ghi lịch sử.
 * </p>
 */
public class StockTabFragment extends Fragment implements StockAdapter.Listener {

    private static final String TAG = "StockTabFragment";

    /** Nhóm lọc theo mức tồn kho. */
    private enum Filter {
        ALL, LOW, OUT
    }

    private RecyclerView recycler;
    private TextView textEmpty;
    private ProgressBar progress;
    private StockAdapter adapter;

    private final VariantRepository variantRepository = new VariantRepository();

    /** Toàn bộ biến thể tải về, giữ nguyên để lọc tại chỗ không phải gọi lại mạng. */
    private final List<ProductVariant> allVariants = new ArrayList<>();

    private Filter currentFilter = Filter.ALL;

    /** Đang có lệnh điều chỉnh chạy dở — chặn bấm liên tiếp gây sai số. */
    private boolean adjusting = false;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_stock_tab, container, false);

        recycler = root.findViewById(R.id.recyclerStock);
        textEmpty = root.findViewById(R.id.textStockEmpty);
        progress = root.findViewById(R.id.progressStock);

        adapter = new StockAdapter(this);
        recycler.setLayoutManager(new LinearLayoutManager(getContext()));
        recycler.setAdapter(adapter);

        setupFilter(root);

        MaterialButton btnHistory = root.findViewById(R.id.btnStockHistory);
        btnHistory.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), StockHistoryActivity.class)));

        loadStock();
        return root;
    }

    private void setupFilter(View root) {
        MaterialButtonToggleGroup toggle = root.findViewById(R.id.toggleStockFilter);
        toggle.check(R.id.btnFilterAll);

        toggle.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) {
                return;
            }
            if (checkedId == R.id.btnFilterLow) {
                currentFilter = Filter.LOW;
            } else if (checkedId == R.id.btnFilterOut) {
                currentFilter = Filter.OUT;
            } else {
                currentFilter = Filter.ALL;
            }
            applyFilter();
        });
    }

    /** Tải toàn bộ biến thể để tính tồn kho. */
    private void loadStock() {
        setLoading(true);

        variantRepository.loadAllVariants(new VariantRepository.OnVariantsLoadedListener() {
            @Override
            public void onSuccess(List<ProductVariant> variants) {
                if (!isAdded()) {
                    return;
                }
                setLoading(false);

                allVariants.clear();
                allVariants.addAll(variants);

                // Mặt hàng tồn thấp lên đầu — đây là thứ admin cần xử lý trước
                allVariants.sort((a, b) -> Integer.compare(a.getStockQuantity(), b.getStockQuantity()));

                applyFilter();
                notifyLowStockCount();
            }

            @Override
            public void onFailure(Exception e) {
                if (!isAdded()) {
                    return;
                }
                setLoading(false);
                Log.e(TAG, "Khong tai duoc danh sach kho", e);
                Toast.makeText(getContext(),
                        getString(R.string.stock_loading_error, String.valueOf(e.getMessage())),
                        Toast.LENGTH_LONG).show();
            }
        });
    }

    /** Lọc tại chỗ theo nhóm đang chọn. */
    private void applyFilter() {
        List<ProductVariant> filtered = new ArrayList<>();

        for (ProductVariant v : allVariants) {
            int stock = v.getStockQuantity();
            boolean match;

            switch (currentFilter) {
                case LOW:
                    match = stock > 0 && stock <= StockAdapter.LOW_STOCK_THRESHOLD;
                    break;
                case OUT:
                    match = stock <= 0;
                    break;
                default:
                    match = true;
            }

            if (match) {
                filtered.add(v);
            }
        }

        adapter.submit(filtered);
        textEmpty.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
    }

    /** Báo số mặt hàng cần chú ý lên tiêu đề tab. */
    private void notifyLowStockCount() {
        int count = 0;
        for (ProductVariant v : allVariants) {
            if (v.getStockQuantity() <= StockAdapter.LOW_STOCK_THRESHOLD) {
                count++;
            }
        }

        if (getParentFragment() instanceof AdminFragment) {
            ((AdminFragment) getParentFragment()).updateStockBadge(count);
        }
    }

    @Override
    public void onQuickAdjust(@NonNull ProductVariant variant, int delta) {
        // Nút +/- dùng lý do "điều chỉnh thủ công" vì không hỏi lý do
        sendAdjust(variant, delta, "DIEU_CHINH", null);
    }

    @Override
    public void onOpenAdjustDialog(@NonNull ProductVariant variant) {
        StockAdjustDialog.show(requireContext(), variant,
                (delta, reason, note) -> sendAdjust(variant, delta, reason, note));
    }

    /**
     * Gọi Cloud Function điều chỉnh kho.
     *
     * @param variant phiên bản cần đổi
     * @param delta   biến động, âm là bớt
     * @param reason  mã lý do
     * @param note    ghi chú tuỳ chọn
     */
    private void sendAdjust(ProductVariant variant, int delta, String reason, String note) {
        if (adjusting) {
            return;
        }
        adjusting = true;

        Toast.makeText(getContext(), R.string.stock_adjust_processing, Toast.LENGTH_SHORT).show();

        Map<String, Object> payload = new HashMap<>();
        payload.put("variantId", variant.getVariantId());
        payload.put("delta", delta);
        payload.put("reason", reason);
        payload.put("note", note);

        FunctionsClient.getInstance()
                .call("adjustStock", payload)
                .addOnSuccessListener(result -> {
                    adjusting = false;
                    if (!isAdded()) {
                        return;
                    }

                    Map<?, ?> data = (result instanceof Map) ? (Map<?, ?>) result : null;
                    int before = readInt(data, "before", variant.getStockQuantity());
                    int after = readInt(data, "after", variant.getStockQuantity() + delta);

                    // Cập nhật tại chỗ để danh sách phản ánh ngay, khỏi tải lại toàn bộ
                    variant.setStockQuantity(after);
                    applyFilter();
                    notifyLowStockCount();

                    Toast.makeText(getContext(),
                            getString(R.string.stock_adjust_success, before, after),
                            Toast.LENGTH_SHORT).show();
                })
                .addOnFailureListener(e -> {
                    adjusting = false;
                    if (!isAdded()) {
                        return;
                    }
                    // Ghi mã lỗi gốc ra log, chỉ hiện thông báo tiếng Việt cho người dùng
                    Log.e(TAG, "adjustStock that bai", e);
                    Toast.makeText(getContext(), FunctionsClient.toVietnameseMessage(e),
                            Toast.LENGTH_LONG).show();
                });
    }

    private int readInt(@Nullable Map<?, ?> data, String key, int fallback) {
        if (data == null) {
            return fallback;
        }
        Object value = data.get(key);
        return value instanceof Number ? ((Number) value).intValue() : fallback;
    }

    private void setLoading(boolean loading) {
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        if (loading) {
            textEmpty.setVisibility(View.GONE);
        }
    }
}
