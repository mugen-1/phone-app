package com.example.phoneshopapp.ui.notification;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.phoneshopapp.OrderDetailActivity;
import com.example.phoneshopapp.R;
import com.example.phoneshopapp.data.notification.NotificationRepository;
import com.example.phoneshopapp.models.AppNotification;
import com.example.phoneshopapp.ui.favorites.SwipeToDeleteCallback;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.snackbar.Snackbar;

import java.util.List;

/**
 * Trung tâm thông báo: xem lại mọi thông báo đã nhận.
 *
 * <p>
 * Thông báo hệ thống chỉ nằm ở thanh trạng thái tới khi người dùng gạt đi là mất
 * hẳn. Màn này giữ lại bản sao đã ghi ở {@code OrderStatusNotifier}, để mở lại
 * lúc nào cũng được.
 * </p>
 */
public class NotificationCenterActivity extends AppCompatActivity
        implements NotificationAdapter.Listener {

    private static final String TAG = "NotificationCenter";

    /** Còn cách đáy bấy nhiêu dòng thì bắt đầu tải trang kế. */
    private static final int LOAD_MORE_THRESHOLD = 5;

    private final NotificationRepository repository = new NotificationRepository();

    private RecyclerView recyclerView;
    private NotificationAdapter adapter;
    private ProgressBar progressBar;
    private View emptyState;
    private View markAllBar;

    /** Chặn gọi chồng khi người dùng cuộn nhanh. */
    private boolean loading;

    /** Hết dữ liệu thì ngừng bắt sự kiện cuộn. */
    private boolean hasMore = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_notification_center);

        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        recyclerView = findViewById(R.id.recyclerNotifications);
        progressBar = findViewById(R.id.progressNotifications);
        emptyState = findViewById(R.id.layoutEmptyState);
        markAllBar = findViewById(R.id.layoutMarkAllBar);

        MaterialButton btnMarkAllRead = findViewById(R.id.btnMarkAllRead);
        btnMarkAllRead.setOnClickListener(v -> markAllRead());

        setupRecyclerView();
        loadFirstPage();
    }

    private void setupRecyclerView() {
        adapter = new NotificationAdapter(this);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        recyclerView.setAdapter(adapter);

        new ItemTouchHelper(new SwipeToDeleteCallback(adapter)).attachToRecyclerView(recyclerView);

        recyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                if (dy <= 0 || loading || !hasMore) {
                    return;
                }

                LinearLayoutManager manager = (LinearLayoutManager) rv.getLayoutManager();
                if (manager == null) {
                    return;
                }

                int lastVisible = manager.findLastVisibleItemPosition();
                if (lastVisible >= adapter.getItemCount() - LOAD_MORE_THRESHOLD) {
                    loadNextPage();
                }
            }
        });
    }

    private void loadFirstPage() {
        repository.reset();
        adapter.clear();
        hasMore = true;
        loadNextPage();
    }

    private void loadNextPage() {
        if (loading) {
            return;
        }
        loading = true;

        // Chỉ quay vòng tròn ở trang đầu; các trang sau tải ngầm cho đỡ chớp màn hình
        if (adapter.isEmpty()) {
            progressBar.setVisibility(View.VISIBLE);
        }

        repository.loadNextPage(new NotificationRepository.PageCallback() {
            @Override
            public void onSuccess(@NonNull List<AppNotification> items, boolean moreAvailable) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }

                loading = false;
                hasMore = moreAvailable;
                progressBar.setVisibility(View.GONE);

                adapter.addAll(items);
                updateEmptyState();
            }

            @Override
            public void onError(@NonNull Exception e) {
                if (isFinishing() || isDestroyed()) {
                    return;
                }

                loading = false;
                progressBar.setVisibility(View.GONE);

                // Thiếu composite index cũng rơi vào đây, ghi log để còn lần ra
                Log.e(TAG, "Khong tai duoc thong bao", e);
                Toast.makeText(NotificationCenterActivity.this,
                        R.string.notification_load_error, Toast.LENGTH_LONG).show();
                updateEmptyState();
            }
        });
    }

    /** Danh sách rỗng thì hiện empty state; có dòng chưa đọc thì hiện nút đánh dấu. */
    private void updateEmptyState() {
        boolean empty = adapter.isEmpty();
        emptyState.setVisibility(empty ? View.VISIBLE : View.GONE);
        recyclerView.setVisibility(empty ? View.GONE : View.VISIBLE);
        markAllBar.setVisibility(!empty && adapter.hasUnread() ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onNotificationClick(@NonNull AppNotification item) {
        if (!item.isRead()) {
            // Đổi trên màn hình trước rồi mới ghi Firestore: bấm vào là thấy phản
            // hồi ngay, ghi hỏng thì lần mở sau nó tự về lại trạng thái chưa đọc
            adapter.markRead(item);
            updateEmptyState();

            repository.markRead(item.getId())
                    .addOnFailureListener(e -> Log.w(TAG, "Khong danh dau duoc da doc", e));
        }

        String orderId = item.getOrderId();
        if (orderId == null || orderId.trim().isEmpty()) {
            return;
        }

        Intent intent = new Intent(this, OrderDetailActivity.class);
        intent.putExtra("order_id", orderId);
        startActivity(intent);
    }

    @Override
    public void onNotificationSwiped(@NonNull AppNotification item, int position) {
        updateEmptyState();

        // Neo vào content root chứ không vào RecyclerView: xoá dòng cuối cùng là
        // RecyclerView bị ẩn đi, Snackbar gắn vào nó sẽ không hiện ra được
        View anchor = findViewById(android.R.id.content);

        // Chưa xoá trên Firestore ngay: cho người dùng vài giây hoàn tác đã
        Snackbar.make(anchor, R.string.notification_deleted, Snackbar.LENGTH_LONG)
                .setAction(R.string.notification_undo, v -> {
                    adapter.restoreItem(item, position);
                    updateEmptyState();
                })
                .addCallback(new Snackbar.Callback() {
                    @Override
                    public void onDismissed(Snackbar snackbar, int event) {
                        if (event == DISMISS_EVENT_ACTION) {
                            // Người dùng đã bấm Hoàn tác, giữ nguyên bản ghi
                            return;
                        }
                        repository.delete(item.getId())
                                .addOnFailureListener(e -> Log.w(TAG, "Khong xoa duoc thong bao", e));
                    }
                })
                .show();
    }

    private void markAllRead() {
        repository.markAllRead()
                .addOnSuccessListener(unused -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    adapter.markAllReadLocally();
                    updateEmptyState();
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "Khong danh dau tat ca duoc", e);
                    Toast.makeText(this, R.string.notification_mark_all_error,
                            Toast.LENGTH_SHORT).show();
                });
    }
}
