package com.example.phoneshopapp.ui.admin;

import android.graphics.Color;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.phoneshopapp.R;
import com.example.phoneshopapp.data.FirestoreCollections;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Lịch sử điều chỉnh tồn kho, đọc từ collection {@code stock_logs}.
 *
 * <p>
 * Chỉ admin đọc được — Firestore Rules chặn user thường. Client hoàn toàn không
 * ghi được vào collection này; mọi bản ghi do Cloud Function {@code adjustStock}
 * tạo ra.
 * </p>
 *
 * <p>
 * Mở thẳng không tham số thì xem toàn bộ; truyền {@link #EXTRA_VARIANT_ID} để
 * lọc theo một phiên bản.
 * </p>
 */
public class StockHistoryActivity extends AppCompatActivity {

    /** Lọc lịch sử theo một phiên bản sản phẩm. Bỏ trống để xem tất cả. */
    public static final String EXTRA_VARIANT_ID = "variant_id";

    private static final String TAG = "StockHistoryActivity";
    private static final String COLLECTION_STOCK_LOGS = FirestoreCollections.STOCK_LOGS;

    /** Số bản ghi tải về mỗi lần, đủ dùng cho việc tra cứu gần đây. */
    private static final int PAGE_SIZE = 100;

    private RecyclerView recycler;
    private TextView textEmpty;
    private ProgressBar progress;
    private StockLogAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_stock_history);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
        }
        toolbar.setNavigationOnClickListener(v -> finish());

        recycler = findViewById(R.id.recyclerStockHistory);
        textEmpty = findViewById(R.id.textHistoryEmpty);
        progress = findViewById(R.id.progressHistory);

        adapter = new StockLogAdapter();
        recycler.setLayoutManager(new LinearLayoutManager(this));
        recycler.setAdapter(adapter);

        loadLogs(getIntent().getStringExtra(EXTRA_VARIANT_ID));
    }

    /**
     * Nạp lịch sử điều chỉnh.
     *
     * @param variantId lọc theo phiên bản, null thì lấy tất cả
     */
    private void loadLogs(String variantId) {
        progress.setVisibility(View.VISIBLE);
        textEmpty.setVisibility(View.GONE);

        Query query = FirebaseFirestore.getInstance().collection(COLLECTION_STOCK_LOGS);

        if (variantId != null && !variantId.trim().isEmpty()) {
            query = query.whereEqualTo("variantId", variantId);
        }

        query.orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(PAGE_SIZE)
                .get()
                .addOnSuccessListener(snapshot -> {
                    progress.setVisibility(View.GONE);

                    List<StockLog> logs = new ArrayList<>();
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        logs.add(StockLog.from(doc));
                    }

                    adapter.submit(logs);
                    textEmpty.setVisibility(logs.isEmpty() ? View.VISIBLE : View.GONE);
                })
                .addOnFailureListener(e -> {
                    progress.setVisibility(View.GONE);
                    Log.e(TAG, "Khong tai duoc lich su kho", e);
                    Toast.makeText(this,
                            getString(R.string.stock_loading_error, String.valueOf(e.getMessage())),
                            Toast.LENGTH_LONG).show();
                });
    }

    /** Một bản ghi lịch sử, đọc thủ công để không phụ thuộc POJO mapping. */
    private static final class StockLog {
        String variantName;
        String reasonLabel;
        String note;
        int delta;
        int before;
        int after;
        Date createdAt;

        static StockLog from(DocumentSnapshot doc) {
            StockLog log = new StockLog();

            // Ưu tiên tên đầy đủ, lùi về tên ngắn rồi mã phiên bản
            log.variantName = firstNonEmpty(
                    doc.getString("variantName"),
                    doc.getString("variantShortName"),
                    doc.getString("variantId"));

            log.reasonLabel = firstNonEmpty(
                    doc.getString("reasonLabel"),
                    doc.getString("reason"),
                    "");

            log.note = doc.getString("note");
            log.delta = readInt(doc, "delta");
            log.before = readInt(doc, "before");
            log.after = readInt(doc, "after");
            log.createdAt = doc.getDate("createdAt");

            return log;
        }

        private static int readInt(DocumentSnapshot doc, String field) {
            Long value = doc.getLong(field);
            return value != null ? value.intValue() : 0;
        }

        private static String firstNonEmpty(String... values) {
            for (String v : values) {
                if (v != null && !v.trim().isEmpty()) {
                    return v;
                }
            }
            return "";
        }
    }

    /** Adapter cho danh sách lịch sử. */
    private static final class StockLogAdapter
            extends RecyclerView.Adapter<StockLogAdapter.LogViewHolder> {

        // Đây là CHỮ trên nền thẻ, không phải nhãn nền màu — nên lấy token chữ
        // để nó sáng lên ở chế độ tối, chứ không phải token khối màu.
        private static final int COLOR_IN_RES = R.color.success;
        private static final int COLOR_OUT_RES = R.color.error;

        private final List<StockLog> logs = new ArrayList<>();
        private final SimpleDateFormat dateFormat =
                new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault());

        void submit(List<StockLog> data) {
            logs.clear();
            if (data != null) {
                logs.addAll(data);
            }
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public LogViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_stock_log, parent, false);
            return new LogViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull LogViewHolder holder, int position) {
            StockLog log = logs.get(position);

            // Dấu + cho nhập thêm giúp phân biệt ngay với dòng bớt đi
            holder.delta.setText((log.delta > 0 ? "+" : "") + log.delta);
            holder.delta.setTextColor(ContextCompat.getColor(
                    holder.itemView.getContext(),
                    log.delta > 0 ? COLOR_IN_RES : COLOR_OUT_RES));

            holder.variant.setText(log.variantName);
            holder.reason.setText(log.reasonLabel);

            boolean hasNote = log.note != null && !log.note.trim().isEmpty();
            holder.note.setVisibility(hasNote ? View.VISIBLE : View.GONE);
            if (hasNote) {
                holder.note.setText(log.note);
            }

            String time = log.createdAt != null ? dateFormat.format(log.createdAt) : "";
            holder.meta.setText(log.before + " → " + log.after + " · " + time);
        }

        @Override
        public int getItemCount() {
            return logs.size();
        }

        static class LogViewHolder extends RecyclerView.ViewHolder {
            final TextView delta;
            final TextView variant;
            final TextView reason;
            final TextView note;
            final TextView meta;

            LogViewHolder(@NonNull View itemView) {
                super(itemView);
                delta = itemView.findViewById(R.id.textDelta);
                variant = itemView.findViewById(R.id.textLogVariant);
                reason = itemView.findViewById(R.id.textLogReason);
                note = itemView.findViewById(R.id.textLogNote);
                meta = itemView.findViewById(R.id.textLogMeta);
            }
        }
    }
}
