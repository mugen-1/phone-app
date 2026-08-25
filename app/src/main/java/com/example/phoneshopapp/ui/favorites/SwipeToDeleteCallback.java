package com.example.phoneshopapp.ui.favorites;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.example.phoneshopapp.R;

/**
 * Swipe-to-delete callback for favorites RecyclerView
 * Allows users to swipe left to remove items from favorites
 *
 * <p>
 * Trung tâm thông báo (phase 4.3) dùng lại y nguyên hiệu ứng vuốt này, nên chỗ
 * gọi ngược về adapter đi qua {@link SwipeableAdapter} thay vì gọi thẳng
 * {@code FavoritesAdapter}. Lớp vẫn nằm nguyên trong package favorites để khỏi
 * đụng vào các chỗ đang import.
 * </p>
 */
public class SwipeToDeleteCallback extends ItemTouchHelper.SimpleCallback {

    /** Adapter nào xoá được item theo vị trí thì gắn được hiệu ứng vuốt này. */
    public interface SwipeableAdapter {
        void removeItem(int position);
    }

    private final SwipeableAdapter adapter;
    private Drawable deleteIcon;
    private final ColorDrawable background = new ColorDrawable();

    public SwipeToDeleteCallback(SwipeableAdapter adapter) {
        super(0, ItemTouchHelper.LEFT);
        this.adapter = adapter;
    }

    @Override
    public boolean onMove(@NonNull RecyclerView recyclerView, 
                         @NonNull RecyclerView.ViewHolder viewHolder, 
                         @NonNull RecyclerView.ViewHolder target) {
        return false; // We don't support move
    }

    @Override
    public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
        int position = viewHolder.getAdapterPosition();
        adapter.removeItem(position);
    }

    @Override
    public void onChildDraw(@NonNull Canvas c, @NonNull RecyclerView recyclerView,
                           @NonNull RecyclerView.ViewHolder viewHolder,
                           float dX, float dY, int actionState, boolean isCurrentlyActive) {
        super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive);

        View itemView = viewHolder.itemView;
        int backgroundCornerOffset = 20;

        // Lazy load delete icon
        // Màu nền lấy ở đây chứ không lấy trong constructor: lúc dựng callback
        // chưa có Context nào, mà token màu thì phải tra qua Context mới ra đúng
        // giá trị của chế độ sáng hay tối đang bật.
        if (deleteIcon == null) {
            background.setColor(ContextCompat.getColor(
                itemView.getContext(), com.example.phoneshopapp.R.color.error_container));

            deleteIcon = ContextCompat.getDrawable(itemView.getContext(), 
                android.R.drawable.ic_menu_delete);
            if (deleteIcon != null) {
                deleteIcon.setTint(ContextCompat.getColor(
                    itemView.getContext(), com.example.phoneshopapp.R.color.on_primary));
            }
        }

        int iconMargin = (itemView.getHeight() - (deleteIcon != null ? deleteIcon.getIntrinsicHeight() : 0)) / 2;
        int iconTop = itemView.getTop() + iconMargin;
        int iconBottom = iconTop + (deleteIcon != null ? deleteIcon.getIntrinsicHeight() : 0);

        if (dX < 0) { // Swiping to the left
            int iconLeft = itemView.getRight() - iconMargin - (deleteIcon != null ? deleteIcon.getIntrinsicWidth() : 0);
            int iconRight = itemView.getRight() - iconMargin;
            
            if (deleteIcon != null) {
                deleteIcon.setBounds(iconLeft, iconTop, iconRight, iconBottom);
            }

            background.setBounds(
                itemView.getRight() + ((int) dX) - backgroundCornerOffset,
                itemView.getTop(),
                itemView.getRight(),
                itemView.getBottom()
            );
        } else { // View is unSwiped
            background.setBounds(0, 0, 0, 0);
            if (deleteIcon != null) {
                deleteIcon.setBounds(0, 0, 0, 0);
            }
        }

        background.draw(c);
        if (deleteIcon != null) {
            deleteIcon.draw(c);
        }
    }

    @Override
    public float getSwipeThreshold(@NonNull RecyclerView.ViewHolder viewHolder) {
        return 0.7f; // Require 70% swipe to trigger delete
    }
}
