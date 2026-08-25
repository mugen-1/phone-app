package com.example.phoneshopapp.utils;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

/**
 * Gọi tải trang kế tiếp khi người dùng cuộn gần tới đáy danh sách.
 *
 * <p>
 * Nạp trước lúc còn {@value #PREFETCH_DISTANCE} phần tử cuối chứ không đợi chạm
 * đáy: chờ tới lúc hết danh sách mới gọi mạng thì người dùng nhìn thấy một
 * khoảng dừng, còn nạp sớm thì trang sau thường đã về kịp trước khi họ cuộn tới.
 * </p>
 *
 * <p>
 * Việc chặn gọi trùng nằm ở phía {@link Callback#isLoading()} chứ không phải ở
 * đây — chỉ ViewModel mới biết một lệnh tải có đang chạy dở hay không, và cuộn
 * nhanh thì {@code onScrolled} bắn hàng chục lần trong một giây.
 * </p>
 */
public class InfiniteScrollListener extends RecyclerView.OnScrollListener {

    /** Còn bấy nhiêu phần tử cuối thì bắt đầu tải trang sau. */
    public static final int PREFETCH_DISTANCE = 5;

    /** Nguồn trả lời cho câu hỏi "có nên tải nữa không" và nơi nhận lệnh tải. */
    public interface Callback {
        /** Đang có lệnh tải chạy dở hay không. */
        boolean isLoading();

        /** Còn trang sau hay không. */
        boolean hasMore();

        void onLoadMore();
    }

    private final Callback callback;

    public InfiniteScrollListener(@NonNull Callback callback) {
        this.callback = callback;
    }

    @Override
    public void onScrolled(@NonNull RecyclerView recyclerView, int dx, int dy) {
        // Chỉ quan tâm lúc cuộn xuống; cuộn ngược lên không cần nạp thêm
        if (dy <= 0 || callback.isLoading() || !callback.hasMore()) {
            return;
        }

        RecyclerView.LayoutManager manager = recyclerView.getLayoutManager();
        if (!(manager instanceof LinearLayoutManager)) {
            return;
        }

        LinearLayoutManager linear = (LinearLayoutManager) manager;
        int lastVisible = linear.findLastVisibleItemPosition();
        int total = linear.getItemCount();

        if (total > 0 && lastVisible >= total - PREFETCH_DISTANCE) {
            callback.onLoadMore();
        }
    }
}
