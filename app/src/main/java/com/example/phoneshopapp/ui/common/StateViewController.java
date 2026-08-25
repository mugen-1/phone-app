package com.example.phoneshopapp.ui.common;

import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.example.phoneshopapp.R;
import com.google.android.material.button.MaterialButton;

/**
 * Điều khiển khối {@code layout_state_view.xml} đã include vào một màn hình.
 *
 * <p>
 * Gom vào một chỗ để hai màn Trang chủ và Sản phẩm hiện trạng thái rỗng và
 * trạng thái lỗi giống hệt nhau. Mỗi màn tự dựng lấy thì chỉ vài tuần sau là
 * mỗi nơi một kiểu chữ, một nút, và một cách gọi cùng một sự việc.
 * </p>
 */
public final class StateViewController {

    private final View root;
    private final ImageView icon;
    private final TextView title;
    private final TextView message;
    private final MaterialButton action;

    public StateViewController(@NonNull View includedRoot) {
        this.root = includedRoot;
        this.icon = includedRoot.findViewById(R.id.imageStateIcon);
        this.title = includedRoot.findViewById(R.id.textStateTitle);
        this.message = includedRoot.findViewById(R.id.textStateMessage);
        this.action = includedRoot.findViewById(R.id.btnStateAction);
    }

    /**
     * Hiện một trạng thái.
     *
     * @param iconRes    hình minh hoạ
     * @param titleRes   chuyện gì đang xảy ra
     * @param messageRes phải làm gì tiếp, null nếu tiêu đề đã đủ
     * @param actionRes  nhãn nút, null nếu không có việc gì để làm
     * @param onAction   việc chạy khi bấm nút
     */
    public void show(@DrawableRes int iconRes,
                     @StringRes int titleRes,
                     @Nullable CharSequence messageRes,
                     @Nullable @StringRes Integer actionRes,
                     @Nullable View.OnClickListener onAction) {
        icon.setImageResource(iconRes);
        title.setText(titleRes);

        boolean hasMessage = messageRes != null && messageRes.length() > 0;
        message.setVisibility(hasMessage ? View.VISIBLE : View.GONE);
        if (hasMessage) {
            message.setText(messageRes);
        }

        boolean hasAction = actionRes != null && onAction != null;
        action.setVisibility(hasAction ? View.VISIBLE : View.GONE);
        if (hasAction) {
            action.setText(actionRes);
            action.setOnClickListener(onAction);
        } else {
            // Gỡ listener cũ, nếu không nút ẩn vẫn giữ hành động của trạng thái trước
            action.setOnClickListener(null);
        }

        root.setVisibility(View.VISIBLE);
    }

    public void hide() {
        root.setVisibility(View.GONE);
    }

    public boolean isVisible() {
        return root.getVisibility() == View.VISIBLE;
    }
}
