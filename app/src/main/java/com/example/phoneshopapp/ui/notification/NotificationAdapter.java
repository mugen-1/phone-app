package com.example.phoneshopapp.ui.notification;

import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.phoneshopapp.R;
import com.example.phoneshopapp.models.AppNotification;
import com.example.phoneshopapp.ui.favorites.SwipeToDeleteCallback;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Danh sách thông báo trong trung tâm thông báo.
 *
 * <p>
 * Chưa đọc thì nền nhấn nhẹ, tiêu đề in đậm và có chấm tròn màu theo trạng thái
 * đơn. Đã đọc thì về nền trắng, chữ thường, chấm tròn ẩn đi — chỉ dùng
 * {@code INVISIBLE} chứ không {@code GONE} để dòng không bị giật ngang khi đánh
 * dấu đã đọc tại chỗ.
 * </p>
 */
public class NotificationAdapter extends RecyclerView.Adapter<NotificationAdapter.ViewHolder>
        implements SwipeToDeleteCallback.SwipeableAdapter {

    /** Việc cần làm khi người dùng chạm hoặc vuốt một dòng. */
    public interface Listener {
        void onNotificationClick(@NonNull AppNotification item);

        void onNotificationSwiped(@NonNull AppNotification item, int position);
    }

    private final List<AppNotification> items = new ArrayList<>();
    private final Listener listener;
    private final SimpleDateFormat timeFormat =
            new SimpleDateFormat("HH:mm dd/MM/yyyy", Locale.getDefault());

    public NotificationAdapter(@NonNull Listener listener) {
        this.listener = listener;
    }

    /** Nối thêm một trang vào cuối danh sách. */
    public void addAll(@NonNull List<AppNotification> more) {
        if (more.isEmpty()) {
            return;
        }
        int start = items.size();
        items.addAll(more);
        notifyItemRangeInserted(start, more.size());
    }

    /** Xoá sạch để tải lại từ đầu. */
    public void clear() {
        int size = items.size();
        items.clear();
        notifyItemRangeRemoved(0, size);
    }

    public boolean isEmpty() {
        return items.isEmpty();
    }

    /**
     * Đánh dấu đã đọc ngay trên màn hình, không đợi Firestore trả lời.
     *
     * <p>
     * Tìm lại vị trí theo tham chiếu chứ không nhận sẵn chỉ số: vuốt xoá một dòng
     * khác là mọi chỉ số phía dưới đã lệch đi rồi.
     * </p>
     */
    public void markRead(@NonNull AppNotification item) {
        int position = items.indexOf(item);
        if (position < 0) {
            return;
        }
        items.get(position).setRead(true);
        notifyItemChanged(position);
    }

    /** Đánh dấu toàn bộ đã đọc trên màn hình. */
    public void markAllReadLocally() {
        for (AppNotification item : items) {
            item.setRead(true);
        }
        notifyItemRangeChanged(0, items.size());
    }

    /** Có còn dòng nào chưa đọc không, dùng để ẩn hiện nút "đánh dấu tất cả". */
    public boolean hasUnread() {
        for (AppNotification item : items) {
            if (!item.isRead()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Bỏ một dòng khỏi danh sách. Được {@link SwipeToDeleteCallback} gọi khi vuốt.
     *
     * <p>
     * Chỉ đụng vào danh sách trên màn hình rồi báo ra ngoài; việc xoá trên
     * Firestore do Activity làm, để nó còn hiện được Snackbar hoàn tác.
     * </p>
     */
    @Override
    public void removeItem(int position) {
        if (position < 0 || position >= items.size()) {
            return;
        }
        AppNotification item = items.remove(position);
        notifyItemRemoved(position);
        listener.onNotificationSwiped(item, position);
    }

    /** Trả lại một dòng vừa vuốt nhầm về đúng chỗ cũ. */
    public void restoreItem(@NonNull AppNotification item, int position) {
        int safePosition = Math.min(position, items.size());
        items.add(safePosition, item);
        notifyItemInserted(safePosition);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_notification, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(items.get(position));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    class ViewHolder extends RecyclerView.ViewHolder {

        private final View row;
        private final View unreadDot;
        private final TextView title;
        private final TextView body;
        private final TextView time;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            row = itemView.findViewById(R.id.rowNotification);
            unreadDot = itemView.findViewById(R.id.viewUnreadDot);
            title = itemView.findViewById(R.id.textNotificationTitle);
            body = itemView.findViewById(R.id.textNotificationBody);
            time = itemView.findViewById(R.id.textNotificationTime);

            itemView.setOnClickListener(v -> {
                int position = getAdapterPosition();
                if (position != RecyclerView.NO_POSITION) {
                    listener.onNotificationClick(items.get(position));
                }
            });
        }

        void bind(@NonNull AppNotification item) {
            title.setText(item.getTitle());
            body.setText(item.getBody());

            Date createdAt = item.getCreatedAt();
            time.setText(createdAt != null ? timeFormat.format(createdAt) : "");

            boolean unread = !item.isRead();

            unreadDot.setVisibility(unread ? View.VISIBLE : View.INVISIBLE);
            title.setTypeface(null, unread ? Typeface.BOLD : Typeface.NORMAL);
            row.setBackgroundColor(ContextCompat.getColor(
                    row.getContext(),
                    unread ? R.color.notification_unread_bg : R.color.white));

            if (unread) {
                // mutate() bắt buộc: các View cùng inflate từ một drawable resource
                // dùng chung ConstantState, tô màu thẳng sẽ đổi màu cả danh sách
                unreadDot.getBackground().mutate().setTint(ContextCompat.getColor(
                        unreadDot.getContext(), statusColor(item.getStatus())));
            }
        }

        /** Chấm tròn lấy đúng màu trạng thái đang dùng ở màn đơn hàng. */
        private int statusColor(String status) {
            if (status == null) {
                return R.color.primary;
            }
            switch (status) {
                case "CONFIRMED":
                    return R.color.status_confirmed;
                case "SHIPPING":
                    return R.color.status_shipping;
                case "DELIVERED":
                    return R.color.status_delivered;
                case "CANCELLED":
                    return R.color.status_cancelled;
                default:
                    return R.color.primary;
            }
        }
    }
}
