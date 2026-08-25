package com.example.phoneshopapp.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Trạng thái của một màn hình đang lấy dữ liệu.
 *
 * <p>
 * Trước đây mỗi màn tự giữ hai biến rời nhau: {@code isLoading} và
 * {@code errorMessage}. Hai biến rời thì tồn tại những tổ hợp vô nghĩa — vừa
 * đang tải vừa có lỗi, hoặc hết tải mà không có dữ liệu cũng không có lỗi, và
 * người dùng nhìn thấy một màn hình trắng không biết vì sao. Gộp lại thành một
 * giá trị duy nhất thì mỗi lúc màn hình chỉ ở đúng một trạng thái.
 * </p>
 *
 * <p>
 * Cố ý KHÔNG dùng {@code sealed}: lớp niêm phong sinh thuộc tính
 * {@code PermittedSubclasses} trong file class, thứ mà chuỗi công cụ Android
 * không cần và chỉ làm khó việc rút gọn code ở phase 7.1.
 * </p>
 *
 * @param <T> kiểu dữ liệu khi tải thành công
 */
public abstract class UiState<T> {

    private UiState() {
        // Chỉ bốn lớp con bên dưới, không cho khai báo trạng thái thứ năm ở ngoài
    }

    /** Đang tải, chưa có gì để hiện. */
    public static final class Loading<T> extends UiState<T> {
        private Loading() {
        }
    }

    /** Tải xong và có dữ liệu. */
    public static final class Success<T> extends UiState<T> {
        private final T data;

        private Success(@NonNull T data) {
            this.data = data;
        }

        @NonNull
        public T getData() {
            return data;
        }
    }

    /**
     * Tải xong nhưng không có gì.
     *
     * <p>
     * Tách khỏi {@link Success} với danh sách rỗng vì hai thứ này hiện khác nhau:
     * rỗng thì cần một màn hình giải thích và một nút hành động, còn danh sách
     * rỗng lặng lẽ chỉ để lại khoảng trắng.
     * </p>
     */
    public static final class Empty<T> extends UiState<T> {
        private Empty() {
        }
    }

    /** Tải hỏng, kèm câu giải thích cho người dùng. */
    public static final class Error<T> extends UiState<T> {
        private final String message;

        private Error(@Nullable String message) {
            this.message = message;
        }

        @Nullable
        public String getMessage() {
            return message;
        }
    }

    @NonNull
    public static <T> UiState<T> loading() {
        return new Loading<>();
    }

    @NonNull
    public static <T> UiState<T> success(@NonNull T data) {
        return new Success<>(data);
    }

    @NonNull
    public static <T> UiState<T> empty() {
        return new Empty<>();
    }

    @NonNull
    public static <T> UiState<T> error(@Nullable String message) {
        return new Error<>(message);
    }

    public boolean isLoading() {
        return this instanceof Loading;
    }

    /** Dữ liệu nếu đang ở trạng thái thành công, ngược lại null. */
    @Nullable
    public T dataOrNull() {
        return this instanceof Success ? ((Success<T>) this).getData() : null;
    }

    /** Câu báo lỗi nếu đang ở trạng thái lỗi, ngược lại null. */
    @Nullable
    public String errorOrNull() {
        return this instanceof Error ? ((Error<T>) this).getMessage() : null;
    }
}
