package com.example.phoneshopapp.ui.admin;

import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.phoneshopapp.R;
import com.example.phoneshopapp.data.remote.FunctionsClient;
import com.example.phoneshopapp.utils.CurrencyUtils;
import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.charts.PieChart;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.data.PieData;
import com.github.mikephil.charting.data.PieDataSet;
import com.github.mikephil.charting.data.PieEntry;
import com.github.mikephil.charting.formatter.ValueFormatter;
import com.google.android.material.button.MaterialButtonToggleGroup;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Tab Tổng quan trong màn Quản trị.
 *
 * <p>
 * Đọc số liệu đã gộp sẵn theo ngày qua Cloud Function {@code getDashboardStats}
 * thay vì quét toàn bộ đơn hàng — số đơn tăng dần theo thời gian nên đọc trực
 * tiếp sẽ ngày càng chậm và tốn read quota.
 * </p>
 */
public class DashboardTabFragment extends Fragment {

    private static final String TAG = "DashboardTabFragment";

    private static final int COLOR_REVENUE = Color.parseColor("#2E7D32");
    private static final int COLOR_COMPLETED = Color.parseColor("#2E7D32");
    private static final int COLOR_CANCELLED = Color.parseColor("#C62828");

    private final SimpleDateFormat keyFormat =
            new SimpleDateFormat("yyyy-MM-dd", Locale.US);
    private final SimpleDateFormat labelFormat =
            new SimpleDateFormat("dd/MM", Locale.getDefault());

    private View scrollContent;
    private TextView textEmpty;
    private ProgressBar progress;
    private BarChart chartRevenue;
    private PieChart chartStatus;
    private LinearLayout layoutTopProducts;

    private TextView kpiRevenueValue;
    private TextView kpiOrdersValue;
    private TextView kpiAverageValue;
    private TextView kpiCancelValue;

    private int rangeDays = 7;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        View root = inflater.inflate(R.layout.fragment_dashboard_tab, container, false);

        scrollContent = root.findViewById(R.id.scrollDashboard);
        textEmpty = root.findViewById(R.id.textDashboardEmpty);
        progress = root.findViewById(R.id.progressDashboard);
        chartRevenue = root.findViewById(R.id.chartRevenue);
        chartStatus = root.findViewById(R.id.chartStatus);
        layoutTopProducts = root.findViewById(R.id.layoutTopProducts);

        bindKpiCards(root);
        setupCharts();
        setupRangeToggle(root);

        loadStats();
        return root;
    }

    /** Gán nhãn cố định cho 4 thẻ KPI, giá trị điền sau khi có dữ liệu. */
    private void bindKpiCards(View root) {
        kpiRevenueValue = bindKpi(root, R.id.kpiRevenue, R.string.dashboard_kpi_revenue);
        kpiOrdersValue = bindKpi(root, R.id.kpiOrders, R.string.dashboard_kpi_orders);
        kpiAverageValue = bindKpi(root, R.id.kpiAverage, R.string.dashboard_kpi_average);
        kpiCancelValue = bindKpi(root, R.id.kpiCancelRate, R.string.dashboard_kpi_cancel_rate);
    }

    private TextView bindKpi(View root, int cardId, int labelRes) {
        View card = root.findViewById(cardId);
        ((TextView) card.findViewById(R.id.textKpiLabel)).setText(labelRes);
        TextView value = card.findViewById(R.id.textKpiValue);
        value.setText("—");
        return value;
    }

    private void setupRangeToggle(View root) {
        MaterialButtonToggleGroup toggle = root.findViewById(R.id.toggleRange);
        toggle.check(R.id.btnRange7);

        toggle.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) {
                return;
            }
            rangeDays = checkedId == R.id.btnRange30 ? 30 : 7;
            loadStats();
        });
    }

    /** Cấu hình chung cho hai biểu đồ, phần dữ liệu nạp sau. */
    private void setupCharts() {
        chartRevenue.getDescription().setEnabled(false);
        chartRevenue.setDrawGridBackground(false);
        chartRevenue.setScaleEnabled(false);
        chartRevenue.getLegend().setEnabled(false);
        chartRevenue.getAxisRight().setEnabled(false);
        chartRevenue.getAxisLeft().setAxisMinimum(0f);

        XAxis xAxis = chartRevenue.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setDrawGridLines(false);
        xAxis.setGranularity(1f);

        chartStatus.getDescription().setEnabled(false);
        chartStatus.setDrawHoleEnabled(true);
        chartStatus.setHoleRadius(58f);
        chartStatus.setTransparentCircleRadius(62f);
        chartStatus.setEntryLabelColor(Color.WHITE);
        chartStatus.setUsePercentValues(true);
    }

    /** Gọi Cloud Function lấy số liệu trong khoảng ngày đang chọn. */
    private void loadStats() {
        setLoading(true);

        Calendar cal = Calendar.getInstance();
        String to = keyFormat.format(cal.getTime());
        // Khoảng gồm cả ngày hôm nay, nên lùi rangeDays - 1
        cal.add(Calendar.DAY_OF_MONTH, -(rangeDays - 1));
        String from = keyFormat.format(cal.getTime());

        Map<String, Object> payload = new HashMap<>();
        payload.put("from", from);
        payload.put("to", to);

        FunctionsClient.getInstance()
                .call("getDashboardStats", payload)
                .addOnSuccessListener(this::onStatsLoaded)
                .addOnFailureListener(e -> {
                    if (!isAdded()) {
                        return;
                    }
                    setLoading(false);
                    // Ghi mã lỗi gốc ra log, chỉ hiện thông báo tiếng Việt cho người dùng
                    Log.e(TAG, "getDashboardStats that bai", e);
                    showEmpty(true);
                    Toast.makeText(getContext(), FunctionsClient.toVietnameseMessage(e),
                            Toast.LENGTH_LONG).show();
                });
    }

    @SuppressWarnings("unchecked")
    private void onStatsLoaded(Object result) {
        if (!isAdded()) {
            return;
        }
        setLoading(false);

        Map<?, ?> data = (result instanceof Map) ? (Map<?, ?>) result : null;
        if (data == null) {
            showEmpty(true);
            return;
        }

        List<Map<String, Object>> daily = (List<Map<String, Object>>) data.get("daily");
        Map<String, Object> summary = (Map<String, Object>) data.get("summary");

        if (daily == null || summary == null) {
            showEmpty(true);
            return;
        }

        showEmpty(false);
        bindSummary(summary);
        bindRevenueChart(daily);
        bindStatusChart(summary);
        bindTopProducts(summary);
    }

    private void bindSummary(Map<String, Object> summary) {
        long revenue = readLong(summary, "revenueVnd");
        long orders = readLong(summary, "orderCount");
        long average = readLong(summary, "averageOrderVnd");
        double cancelRate = readDouble(summary, "cancelRate");

        kpiRevenueValue.setText(CurrencyUtils.formatVnd(revenue));
        kpiOrdersValue.setText(String.valueOf(orders));
        kpiAverageValue.setText(CurrencyUtils.formatVnd(average));
        kpiCancelValue.setText(String.format(Locale.getDefault(), "%.1f%%", cancelRate * 100));
    }

    private void bindRevenueChart(List<Map<String, Object>> daily) {
        List<BarEntry> entries = new ArrayList<>();
        List<String> labels = new ArrayList<>();

        for (int i = 0; i < daily.size(); i++) {
            Map<String, Object> day = daily.get(i);
            entries.add(new BarEntry(i, readLong(day, "revenueVnd")));
            labels.add(shortLabel(String.valueOf(day.get("date"))));
        }

        BarDataSet dataSet = new BarDataSet(entries, "");
        dataSet.setColor(COLOR_REVENUE);
        dataSet.setDrawValues(false);

        BarData barData = new BarData(dataSet);
        barData.setBarWidth(0.6f);

        chartRevenue.getXAxis().setValueFormatter(new ValueFormatter() {
            @Override
            public String getFormattedValue(float value) {
                int index = Math.round(value);
                return index >= 0 && index < labels.size() ? labels.get(index) : "";
            }
        });

        // Trục tiền hiển thị theo triệu cho gọn, số đầy đủ đã có ở thẻ KPI
        chartRevenue.getAxisLeft().setValueFormatter(new ValueFormatter() {
            @Override
            public String getFormattedValue(float value) {
                if (value >= 1_000_000f) {
                    return String.format(Locale.getDefault(), "%.0ftr", value / 1_000_000f);
                }
                if (value >= 1_000f) {
                    return String.format(Locale.getDefault(), "%.0fk", value / 1_000f);
                }
                return String.valueOf(Math.round(value));
            }
        });

        chartRevenue.setData(barData);
        chartRevenue.invalidate();
    }

    private void bindStatusChart(Map<String, Object> summary) {
        long completed = readLong(summary, "orderCount");
        long cancelled = readLong(summary, "cancelledCount");

        List<PieEntry> entries = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();

        if (completed > 0) {
            entries.add(new PieEntry(completed, getString(R.string.dashboard_legend_completed)));
            colors.add(COLOR_COMPLETED);
        }
        if (cancelled > 0) {
            entries.add(new PieEntry(cancelled, getString(R.string.dashboard_legend_cancelled)));
            colors.add(COLOR_CANCELLED);
        }

        PieDataSet dataSet = new PieDataSet(entries, "");
        dataSet.setColors(colors);
        dataSet.setValueTextColor(Color.WHITE);
        dataSet.setValueTextSize(12f);

        PieData pieData = new PieData(dataSet);
        pieData.setValueFormatter(new ValueFormatter() {
            @Override
            public String getFormattedValue(float value) {
                return String.format(Locale.getDefault(), "%.0f%%", value);
            }
        });

        chartStatus.setData(pieData);
        chartStatus.invalidate();
    }

    @SuppressWarnings("unchecked")
    private void bindTopProducts(Map<String, Object> summary) {
        layoutTopProducts.removeAllViews();

        List<Map<String, Object>> tops = (List<Map<String, Object>>) summary.get("topProducts");
        if (tops == null || tops.isEmpty()) {
            return;
        }

        LayoutInflater inflater = LayoutInflater.from(requireContext());

        for (int i = 0; i < tops.size(); i++) {
            Map<String, Object> product = tops.get(i);

            View row = inflater.inflate(android.R.layout.simple_list_item_2,
                    layoutTopProducts, false);

            TextView title = row.findViewById(android.R.id.text1);
            TextView subtitle = row.findViewById(android.R.id.text2);

            title.setText(getString(R.string.dashboard_top_item, i + 1,
                    String.valueOf(product.get("productName"))));
            title.setTextSize(14f);

            long qty = readLong(product, "quantity");
            long revenue = readLong(product, "revenueVnd");
            subtitle.setText(getString(R.string.dashboard_top_qty, qty)
                    + " · " + CurrencyUtils.formatVnd(revenue));
            subtitle.setTextSize(12f);

            layoutTopProducts.addView(row);
        }
    }

    /** Rút "2026-08-14" thành "14/08" cho nhãn trục ngang. */
    private String shortLabel(String dateKey) {
        try {
            Date date = keyFormat.parse(dateKey);
            return date != null ? labelFormat.format(date) : dateKey;
        } catch (Exception e) {
            return dateKey;
        }
    }

    private long readLong(@Nullable Map<?, ?> map, String key) {
        if (map == null) {
            return 0L;
        }
        Object value = map.get(key);
        return value instanceof Number ? ((Number) value).longValue() : 0L;
    }

    private double readDouble(@Nullable Map<?, ?> map, String key) {
        if (map == null) {
            return 0d;
        }
        Object value = map.get(key);
        return value instanceof Number ? ((Number) value).doubleValue() : 0d;
    }

    private void setLoading(boolean loading) {
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        if (loading) {
            textEmpty.setVisibility(View.GONE);
        }
    }

    private void showEmpty(boolean empty) {
        textEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        scrollContent.setVisibility(empty ? View.GONE : View.VISIBLE);
    }
}
