package com.example.phoneshopapp.ui.admin;

import android.app.Dialog;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.example.phoneshopapp.R;
import com.example.phoneshopapp.data.payment.PaymentAdminRepository;
import com.example.phoneshopapp.databinding.FragmentPaymentsTabBinding;
import com.example.phoneshopapp.models.PaymentTransaction;
import com.example.phoneshopapp.utils.CurrencyUtils;
import com.google.android.gms.tasks.Task;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.firestore.ListenerRegistration;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Tab Thanh toán trong màn Quản trị: đối soát và chốt các lượt chuyển khoản.
 *
 * <p>
 * Danh sách lấy từ Firestore bằng snapshot listener chứ không phải tải một lần —
 * khách vừa bấm "Tôi đã chuyển khoản" là dòng mới hiện ngay, và dòng vừa duyệt
 * tự biến mất khỏi hàng chờ mà không cần kéo làm mới.
 * </p>
 *
 * <p>
 * Hai bộ lọc (khoảng ngày, mã đơn) chạy <b>tại máy</b> trên danh sách đã tải,
 * không gửi thêm query. Query thêm nghĩa là thêm composite index và thêm lượt
 * đọc tính vào quota Spark, trong khi hàng chờ đối soát của một shop demo chỉ vài
 * chục dòng — lọc tại chỗ vừa nhanh hơn vừa không tốn gì.
 * </p>
 */
public class PaymentsTabFragment extends Fragment implements PaymentReviewAdapter.Listener {

    private static final String TAG = "PaymentsTabFragment";

    private static final SimpleDateFormat DAY_FORMAT =
            new SimpleDateFormat("dd/MM/yyyy", new Locale("vi", "VN"));

    private FragmentPaymentsTabBinding binding;
    private PaymentReviewAdapter adapter;

    private final PaymentAdminRepository repository = new PaymentAdminRepository();

    @Nullable
    private ListenerRegistration registration;

    /** Toàn bộ lượt chờ duyệt tải về, giữ nguyên để lọc tại chỗ. */
    private final List<PaymentTransaction> allPending = new ArrayList<>();

    /** Khoảng ngày đang lọc, {@code null} là không lọc. */
    @Nullable
    private Long filterFromMillis;

    @Nullable
    private Long filterToMillis;

    private String searchQuery = "";

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container,
                             Bundle savedInstanceState) {
        binding = FragmentPaymentsTabBinding.inflate(inflater, container, false);

        adapter = new PaymentReviewAdapter(this);
        binding.recyclerPayments.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.recyclerPayments.setAdapter(adapter);

        setupSearch();
        setupDateRange();
        observePending();

        return binding.getRoot();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        // Bắt buộc gỡ: Firestore giữ tham chiếu tới listener, không gỡ là rò rỉ
        // cả fragment mỗi lần admin chuyển tab
        if (registration != null) {
            registration.remove();
            registration = null;
        }
        binding = null;
    }

    // -------------------------------------------------------------------------
    // Tải dữ liệu
    // -------------------------------------------------------------------------

    private void observePending() {
        registration = repository.observePending(new PaymentAdminRepository.PendingListener() {
            @Override
            public void onChanged(@NonNull List<PaymentTransaction> transactions) {
                if (binding == null) {
                    return;
                }
                binding.progressPayments.setVisibility(View.GONE);

                allPending.clear();
                allPending.addAll(transactions);
                applyFilters();

                // Badge đếm TOÀN BỘ hàng chờ, không đếm phần đã lọc — bộ lọc là
                // cách admin thu hẹp tầm nhìn, không phải cách hàng chờ ngắn đi
                if (getParentFragment() instanceof AdminFragment) {
                    ((AdminFragment) getParentFragment())
                            .updatePendingPaymentBadge(allPending.size());
                }
            }

            @Override
            public void onError(@NonNull Exception e) {
                if (binding == null) {
                    return;
                }
                binding.progressPayments.setVisibility(View.GONE);
                Log.e(TAG, "Khong tai duoc hang cho doi soat", e);
                Toast.makeText(getContext(),
                        getString(R.string.payment_admin_load_failed, String.valueOf(e.getMessage())),
                        Toast.LENGTH_LONG).show();
            }
        });
    }

    // -------------------------------------------------------------------------
    // Bộ lọc
    // -------------------------------------------------------------------------

    private void setupSearch() {
        binding.inputSearchOrder.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                searchQuery = s == null ? "" : s.toString().trim().toLowerCase(Locale.ROOT);
                applyFilters();
            }
        });
    }

    private void setupDateRange() {
        binding.btnDateRange.setOnClickListener(v -> showDateRangePicker());

        binding.btnClearDateRange.setOnClickListener(v -> {
            filterFromMillis = null;
            filterToMillis = null;
            binding.btnDateRange.setText(R.string.payment_admin_date_all);
            binding.btnClearDateRange.setVisibility(View.GONE);
            applyFilters();
        });
    }

    private void showDateRangePicker() {
        MaterialDatePicker<androidx.core.util.Pair<Long, Long>> picker =
                MaterialDatePicker.Builder.dateRangePicker()
                        .setTitleText(R.string.payment_admin_date_picker_title)
                        .build();

        picker.addOnPositiveButtonClickListener(selection -> {
            if (binding == null || selection == null
                    || selection.first == null || selection.second == null) {
                return;
            }

            filterFromMillis = startOfLocalDay(selection.first);
            filterToMillis = endOfLocalDay(selection.second);

            binding.btnDateRange.setText(getString(R.string.payment_admin_date_range,
                    DAY_FORMAT.format(new Date(filterFromMillis)),
                    DAY_FORMAT.format(new Date(filterToMillis))));
            binding.btnClearDateRange.setVisibility(View.VISIBLE);
            applyFilters();
        });

        picker.show(getChildFragmentManager(), "payment_date_range");
    }

    /**
     * Lọc tại chỗ theo khoảng ngày và mã đơn, rồi cập nhật cả phần đếm lẫn trạng
     * thái rỗng.
     *
     * <p>
     * Không sắp xếp lại: query đã trả về cũ nhất trước, mà quá hạn theo định nghĩa
     * chính là cũ nhất — sắp xếp thêm lần nữa chỉ tạo cơ hội cho hai chỗ lệch nhau.
     * </p>
     */
    private void applyFilters() {
        if (binding == null) {
            return;
        }

        List<PaymentTransaction> filtered = new ArrayList<>();
        for (PaymentTransaction tx : allPending) {
            if (matchesDateRange(tx) && matchesSearch(tx)) {
                filtered.add(tx);
            }
        }

        adapter.submit(filtered);

        binding.textPendingSummary.setText(getString(
                R.string.payment_admin_summary, filtered.size(), allPending.size()));
        binding.textPaymentsEmpty.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
        binding.textPaymentsEmpty.setText(allPending.isEmpty()
                ? R.string.payment_admin_empty
                : R.string.payment_admin_empty_filtered);
    }

    private boolean matchesDateRange(@NonNull PaymentTransaction tx) {
        if (filterFromMillis == null || filterToMillis == null) {
            return true;
        }

        Date createdAt = tx.getCreatedAt();
        if (createdAt == null) {
            // Thiếu thời gian thì giữ lại: giấu một khoản tiền chờ duyệt vì dữ
            // liệu khuyết còn tệ hơn là hiện thừa một dòng
            return true;
        }

        long millis = createdAt.getTime();
        return millis >= filterFromMillis && millis <= filterToMillis;
    }

    private boolean matchesSearch(@NonNull PaymentTransaction tx) {
        if (searchQuery.isEmpty()) {
            return true;
        }

        String orderId = tx.getOrderId();
        if (orderId != null && orderId.toLowerCase(Locale.ROOT).contains(searchQuery)) {
            return true;
        }

        // Nội dung chuyển khoản chứa luôn mã đơn, admin hay chép nguyên chuỗi từ
        // sao kê ngân hàng dán vào đây
        String ref = tx.getTransactionRef();
        return ref != null && ref.toLowerCase(Locale.ROOT).contains(searchQuery);
    }

    /**
     * Đổi mốc UTC của bộ chọn ngày thành 00:00 giờ địa phương.
     *
     * <p>
     * {@link MaterialDatePicker} luôn trả về nửa đêm theo UTC. Đem so thẳng với
     * {@code createdAt} là lệch đúng bằng múi giờ — ở Việt Nam (UTC+7) thì mọi
     * giao dịch trước 7 giờ sáng sẽ bị xếp nhầm sang ngày hôm trước.
     * </p>
     */
    private static long startOfLocalDay(long utcMillis) {
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.setTimeInMillis(utcMillis);

        Calendar local = Calendar.getInstance();
        local.clear();
        local.set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH),
                0, 0, 0);
        return local.getTimeInMillis();
    }

    /** Cuối ngày địa phương, tính từ mốc UTC của bộ chọn ngày. */
    private static long endOfLocalDay(long utcMillis) {
        return startOfLocalDay(utcMillis) + (24L * 60 * 60 * 1000) - 1;
    }

    // -------------------------------------------------------------------------
    // Thao tác duyệt
    // -------------------------------------------------------------------------

    @Override
    public void onConfirm(@NonNull PaymentTransaction transaction) {
        new AlertDialog.Builder(requireContext())
                .setTitle(R.string.payment_admin_confirm_title)
                .setMessage(getString(R.string.payment_admin_confirm_message,
                        String.valueOf(transaction.getOrderId()),
                        CurrencyUtils.formatVnd(transaction.getAmountVnd())))
                .setPositiveButton(R.string.payment_admin_confirm, (d, w) ->
                        runAction(repository.confirm(transaction.getId()),
                                R.string.payment_admin_confirm_success))
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    @Override
    public void onReject(@NonNull PaymentTransaction transaction) {
        View root = LayoutInflater.from(requireContext())
                .inflate(R.layout.dialog_reject_payment, null);
        TextInputEditText inputReason = root.findViewById(R.id.inputRejectReason);

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle(R.string.payment_admin_reject_title)
                .setView(root)
                .setPositiveButton(R.string.payment_admin_reject, null)
                .setNegativeButton(R.string.action_cancel, null)
                .create();

        // Gắn listener sau khi dialog hiện, nếu không AlertDialog tự đóng ngay cả
        // khi lý do còn trống
        dialog.setOnShowListener(d -> dialog.getButton(Dialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    CharSequence raw = inputReason.getText();
                    String reason = raw == null ? "" : raw.toString().trim();

                    if (reason.isEmpty()) {
                        inputReason.setError(getString(R.string.payment_admin_reject_reason_empty));
                        return;
                    }

                    dialog.dismiss();
                    runAction(repository.reject(transaction.getId(), reason),
                            R.string.payment_admin_reject_success);
                }));

        dialog.show();
    }

    /** Chạy một lệnh duyệt/từ chối, khoá nút trong lúc chờ Firestore trả kết quả. */
    private void runAction(@NonNull Task<Void> task, int successMessageRes) {
        adapter.setProcessing(true);

        task.addOnSuccessListener(unused -> {
            if (binding == null) {
                return;
            }
            adapter.setProcessing(false);
            Toast.makeText(getContext(), successMessageRes, Toast.LENGTH_SHORT).show();
        }).addOnFailureListener(e -> {
            if (binding == null) {
                return;
            }
            adapter.setProcessing(false);
            Log.e(TAG, "Thao tac doi soat that bai", e);
            Toast.makeText(getContext(),
                    getString(R.string.payment_admin_action_failed, String.valueOf(e.getMessage())),
                    Toast.LENGTH_LONG).show();
        });
    }

    // -------------------------------------------------------------------------
    // Xem ảnh chứng từ
    // -------------------------------------------------------------------------

    @Override
    public void onViewProof(@NonNull String imageUrl) {
        View root = LayoutInflater.from(requireContext())
                .inflate(R.layout.dialog_image_preview, null);
        ImageView image = root.findViewById(R.id.imageFullscreen);
        ProgressBar progress = root.findViewById(R.id.progressFullscreen);

        AlertDialog dialog = new AlertDialog.Builder(requireContext(),
                android.R.style.Theme_Black_NoTitleBar_Fullscreen)
                .setView(root)
                .create();

        Glide.with(this)
                .load(imageUrl)
                .listener(new RequestListener<Drawable>() {
                    @Override
                    public boolean onLoadFailed(@Nullable GlideException e, Object model,
                                                Target<Drawable> target, boolean isFirstResource) {
                        progress.setVisibility(View.GONE);
                        Toast.makeText(getContext(), R.string.payment_admin_proof_load_failed,
                                Toast.LENGTH_SHORT).show();
                        return false;
                    }

                    @Override
                    public boolean onResourceReady(Drawable resource, Object model,
                                                   Target<Drawable> target, DataSource dataSource,
                                                   boolean isFirstResource) {
                        progress.setVisibility(View.GONE);
                        return false;
                    }
                })
                .into(image);

        // Bấm bất kỳ đâu để đóng: màn xem ảnh toàn màn hình không có nút nào khác
        root.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }
}
