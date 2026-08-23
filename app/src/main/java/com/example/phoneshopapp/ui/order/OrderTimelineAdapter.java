package com.example.phoneshopapp.ui.order;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.phoneshopapp.R;
import com.example.phoneshopapp.models.OrderStatus;
import com.example.phoneshopapp.models.StatusHistory;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Timeline dọc thể hiện đơn hàng đã đi qua những mốc nào.
 *
 * <p>
 * Đơn bình thường luôn hiện đủ bốn mốc {@code PENDING → CONFIRMED → SHIPPING →
 * DELIVERED}, kể cả những mốc chưa tới — người mua nhìn vào biết còn bao nhiêu
 * bước nữa mới nhận được hàng. Mốc chưa tới để xám và không có thời gian.
 * </p>
 *
 * <p>
 * Đơn đã huỷ thì bỏ hẳn các mốc chưa đi qua và kết thúc ở {@code CANCELLED}, vì
 * hiện "Đang giao hàng" mờ mờ bên dưới một đơn đã huỷ là gây hiểu nhầm.
 * </p>
 */
public class OrderTimelineAdapter extends RecyclerView.Adapter<OrderTimelineAdapter.ViewHolder> {

    /** Luồng đi bình thường của một đơn. */
    private static final List<OrderStatus> NORMAL_FLOW = Arrays.asList(
            OrderStatus.PENDING,
            OrderStatus.CONFIRMED,
            OrderStatus.SHIPPING,
            OrderStatus.DELIVERED);

    private static final int STATE_DONE = 0;
    private static final int STATE_CURRENT = 1;
    private static final int STATE_FUTURE = 2;

    private final List<Step> steps = new ArrayList<>();
    private final SimpleDateFormat timeFormat =
            new SimpleDateFormat("HH:mm dd/MM/yyyy", Locale.getDefault());

    /** Một mốc đã dựng xong, sẵn sàng vẽ. */
    private static class Step {
        OrderStatus status;
        Date timestamp;
        String note;
        int state;
    }

    /**
     * Dựng lại timeline từ đơn hàng.
     *
     * @param history      lịch sử trạng thái lấy từ Firestore, có thể null
     * @param currentStatus trạng thái hiện tại của đơn
     */
    public void setOrder(@Nullable List<StatusHistory> history, @Nullable OrderStatus currentStatus) {
        steps.clear();

        if (currentStatus == null) {
            notifyDataSetChanged();
            return;
        }

        if (currentStatus == OrderStatus.CANCELLED) {
            buildCancelledFlow(history);
        } else {
            buildNormalFlow(history, currentStatus);
        }

        notifyDataSetChanged();
    }

    /** Đơn đã huỷ: chỉ hiện đúng những mốc thật sự đã xảy ra. */
    private void buildCancelledFlow(@Nullable List<StatusHistory> history) {
        if (history == null || history.isEmpty()) {
            Step only = new Step();
            only.status = OrderStatus.CANCELLED;
            only.state = STATE_CURRENT;
            steps.add(only);
            return;
        }

        for (int i = 0; i < history.size(); i++) {
            StatusHistory entry = history.get(i);
            if (entry.getStatus() == null) {
                continue;
            }

            Step step = new Step();
            step.status = entry.getStatus();
            step.timestamp = entry.getTimestamp();
            step.note = entry.getNote();
            step.state = (i == history.size() - 1) ? STATE_CURRENT : STATE_DONE;
            steps.add(step);
        }
    }

    /** Đơn đang chạy: hiện đủ bốn mốc, mốc chưa tới để xám. */
    private void buildNormalFlow(@Nullable List<StatusHistory> history,
                                 @NonNull OrderStatus currentStatus) {
        int currentIndex = NORMAL_FLOW.indexOf(currentStatus);
        if (currentIndex < 0) {
            currentIndex = 0;
        }

        for (int i = 0; i < NORMAL_FLOW.size(); i++) {
            OrderStatus status = NORMAL_FLOW.get(i);

            Step step = new Step();
            step.status = status;

            StatusHistory entry = findEntry(history, status);
            if (entry != null) {
                step.timestamp = entry.getTimestamp();
                step.note = entry.getNote();
            }

            if (i < currentIndex) {
                step.state = STATE_DONE;
            } else if (i == currentIndex) {
                step.state = STATE_CURRENT;
            } else {
                step.state = STATE_FUTURE;
            }

            steps.add(step);
        }
    }

    /** Mốc gần nhất ứng với một trạng thái; đơn có thể bị đổi trạng thái nhiều lần. */
    @Nullable
    private StatusHistory findEntry(@Nullable List<StatusHistory> history,
                                    @NonNull OrderStatus status) {
        if (history == null) {
            return null;
        }

        StatusHistory found = null;
        for (StatusHistory entry : history) {
            if (entry.getStatus() == status) {
                found = entry;
            }
        }
        return found;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_order_timeline, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        holder.bind(steps.get(position), position == 0, position == steps.size() - 1);
    }

    @Override
    public void onViewRecycled(@NonNull ViewHolder holder) {
        super.onViewRecycled(holder);
        // Không dừng thì animator chạy mãi trên view đã tái sử dụng cho mốc khác
        holder.stopPulse();
    }

    @Override
    public int getItemCount() {
        return steps.size();
    }

    class ViewHolder extends RecyclerView.ViewHolder {

        private final View lineTop;
        private final View lineBottom;
        private final View dot;
        private final TextView status;
        private final TextView time;
        private final TextView note;

        @Nullable
        private ObjectAnimator pulse;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            lineTop = itemView.findViewById(R.id.lineTop);
            lineBottom = itemView.findViewById(R.id.lineBottom);
            dot = itemView.findViewById(R.id.timelineDot);
            status = itemView.findViewById(R.id.textTimelineStatus);
            time = itemView.findViewById(R.id.textTimelineTime);
            note = itemView.findViewById(R.id.textTimelineNote);
        }

        void bind(@NonNull Step step, boolean isFirst, boolean isLast) {
            stopPulse();

            status.setText(step.status.getDisplayName());

            if (step.timestamp != null) {
                time.setVisibility(View.VISIBLE);
                time.setText(timeFormat.format(step.timestamp));
            } else {
                time.setVisibility(View.GONE);
            }

            if (step.note != null && !step.note.trim().isEmpty()) {
                note.setVisibility(View.VISIBLE);
                note.setText(step.note);
            } else {
                note.setVisibility(View.GONE);
            }

            // Mốc đầu không có đường phía trên, mốc cuối không có đường phía dưới
            lineTop.setVisibility(isFirst ? View.INVISIBLE : View.VISIBLE);
            lineBottom.setVisibility(isLast ? View.INVISIBLE : View.VISIBLE);

            applyState(step);
        }

        private void applyState(@NonNull Step step) {
            int dotColorRes;
            int textColorRes;
            int typeface;

            switch (step.state) {
                case STATE_DONE:
                    dotColorRes = statusColor(step.status);
                    textColorRes = R.color.text_primary;
                    typeface = Typeface.NORMAL;
                    break;
                case STATE_CURRENT:
                    dotColorRes = statusColor(step.status);
                    textColorRes = R.color.text_primary;
                    typeface = Typeface.BOLD;
                    break;
                default:
                    dotColorRes = R.color.text_disabled;
                    textColorRes = R.color.text_disabled;
                    typeface = Typeface.NORMAL;
                    break;
            }

            // mutate() để tô màu chấm này không lan sang các mốc khác dùng chung drawable
            dot.getBackground().mutate().setTint(
                    ContextCompat.getColor(dot.getContext(), dotColorRes));
            status.setTextColor(ContextCompat.getColor(status.getContext(), textColorRes));
            status.setTypeface(null, typeface);

            if (step.state == STATE_CURRENT) {
                startPulse();
            }
        }

        /** Mốc hiện tại phập phồng nhẹ để mắt bắt được ngay đơn đang ở đâu. */
        private void startPulse() {
            pulse = ObjectAnimator.ofPropertyValuesHolder(dot,
                    PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.35f),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.35f));
            pulse.setDuration(700);
            pulse.setRepeatCount(ValueAnimator.INFINITE);
            pulse.setRepeatMode(ValueAnimator.REVERSE);
            pulse.start();
        }

        void stopPulse() {
            if (pulse != null) {
                pulse.cancel();
                pulse = null;
            }
            dot.setScaleX(1f);
            dot.setScaleY(1f);
        }

        private int statusColor(@NonNull OrderStatus status) {
            switch (status) {
                case PENDING:
                    return R.color.status_pending;
                case CONFIRMED:
                    return R.color.status_confirmed;
                case SHIPPING:
                    return R.color.status_shipping;
                case DELIVERED:
                    return R.color.status_delivered;
                case CANCELLED:
                    return R.color.status_cancelled;
                default:
                    return R.color.primary;
            }
        }
    }
}
