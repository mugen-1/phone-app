package com.example.phoneshopapp;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.Espresso.pressBack;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.action.ViewActions.closeSoftKeyboard;
import static androidx.test.espresso.action.ViewActions.replaceText;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.contrib.RecyclerViewActions.actionOnItemAtPosition;
import static androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom;
import static androidx.test.espresso.matcher.ViewMatchers.isDescendantOfA;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static org.hamcrest.Matchers.allOf;

import android.os.Bundle;
import android.os.SystemClock;
import android.widget.EditText;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.LargeTest;
import androidx.test.platform.app.InstrumentationRegistry;

import org.hamcrest.Matcher;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * Đi hết luồng mua hàng trên máy thật: đăng nhập → mở sản phẩm → thêm giỏ →
 * đặt đơn COD → màn thành công.
 *
 * <p>
 * <b>Test này chạy trên THIẾT BỊ, không phải JVM</b>, và nó nói chuyện với
 * Firestore thật của project. Muốn chạy phải có đủ:
 * </p>
 * <ul>
 *   <li>một máy thật hoặc máy ảo đang cắm, có mạng;</li>
 *   <li>một tài khoản demo đã đăng ký, <b>đã lưu sẵn ít nhất một địa chỉ giao
 *       hàng</b> — không có địa chỉ thì màn đặt hàng chặn ngay từ đầu;</li>
 *   <li>dữ liệu sản phẩm đã seed (xem {@code scripts/seed-products.js}).</li>
 * </ul>
 *
 * <p>
 * Tài khoản truyền vào bằng tham số dòng lệnh chứ KHÔNG viết trong code — mật
 * khẩu nằm trong repo là mật khẩu đã lộ:
 * </p>
 * <pre>
 * ./gradlew connectedDebugAndroidTest \
 *   -Pandroid.testInstrumentationRunnerArguments.demoEmail=demo@example.com \
 *   -Pandroid.testInstrumentationRunnerArguments.demoPassword=matkhau
 * </pre>
 *
 * <p>
 * Thiếu tham số thì test tự BỎ QUA (skip) chứ không báo đỏ: một test không chạy
 * được vì thiếu cấu hình mà lại hiện màu đỏ sẽ khiến người ta quen với việc bỏ
 * qua màu đỏ.
 * </p>
 */
@LargeTest
@RunWith(AndroidJUnit4.class)
public class PurchaseFlowTest {

    /** Firestore đi qua mạng thật nên mọi bước chờ đều tính bằng giây. */
    private static final long TIMEOUT_MS = 20_000L;
    private static final long POLL_MS = 250L;

    @Test
    public void muaHangBangCod_hienManDatHangThanhCong() {
        Bundle args = InstrumentationRegistry.getArguments();
        String email = args.getString("demoEmail");
        String password = args.getString("demoPassword");

        Assume.assumeTrue(
                "Bo qua: chua truyen demoEmail/demoPassword, xem javadoc cua lop nay",
                email != null && !email.isEmpty() && password != null && !password.isEmpty());

        try (ActivityScenario<LoginActivity> scenario =
                     ActivityScenario.launch(LoginActivity.class)) {

            dangNhap(email, password);
            moSanPhamDauTien();
            chonPhienBanNeuCo();
            themVaoGio();
            moGioHang();
            datHangCod();

            // Màn thành công hiện mã đơn vừa tạo
            waitFor(allOf(withId(R.id.textOrderId), isDisplayed()));
        }
    }

    // -------------------------------------------------------------------------
    // Từng bước
    // -------------------------------------------------------------------------

    private void dangNhap(String email, String password) {
        // Ô nhập nằm trong TextInputLayout và không có id riêng, nên phải tìm
        // theo quan hệ cha con thay vì withId
        onView(oNhapTrong(R.id.emailLayout)).perform(replaceText(email), closeSoftKeyboard());
        onView(oNhapTrong(R.id.passwordLayout)).perform(replaceText(password), closeSoftKeyboard());
        onView(withId(R.id.loginButton)).perform(click());

        waitFor(allOf(withId(R.id.recyclerPopularProducts), isDisplayed()));
    }

    private void moSanPhamDauTien() {
        onView(withId(R.id.recyclerPopularProducts))
                .perform(actionOnItemAtPosition(0, click()));

        waitFor(allOf(withId(R.id.btnAddToCart), isDisplayed()));
    }

    /**
     * Sản phẩm có biến thể thì phải chọn màu và dung lượng trước khi thêm giỏ.
     * Sản phẩm không có thì bỏ qua bước này.
     */
    private void chonPhienBanNeuCo() {
        chonPhanTuDauNeuHien(R.id.recyclerColorVariants);
        chonPhanTuDauNeuHien(R.id.recyclerStorageVariants);
    }

    private void themVaoGio() {
        onView(withId(R.id.btnAddToCart)).perform(click());
    }

    private void moGioHang() {
        // Quay về Trang chủ rồi bấm tab Giỏ hàng ở thanh dưới
        pressBack();
        waitFor(allOf(withId(R.id.navigation_cart), isDisplayed()));

        onView(withId(R.id.navigation_cart)).perform(click());
        waitFor(allOf(withId(R.id.btnCheckout), isDisplayed()));
    }

    private void datHangCod() {
        onView(withId(R.id.btnCheckout)).perform(click());
        waitFor(allOf(withId(R.id.btnPlaceOrder), isDisplayed()));

        onView(withId(R.id.radioCOD)).perform(click());
        onView(withId(R.id.btnPlaceOrder)).perform(click());
    }

    // -------------------------------------------------------------------------
    // Tiện ích
    // -------------------------------------------------------------------------

    /** Ô nhập thật nằm bên trong một TextInputLayout. */
    private static Matcher<android.view.View> oNhapTrong(int layoutId) {
        return allOf(isDescendantOfA(withId(layoutId)), isAssignableFrom(EditText.class));
    }

    /**
     * Chờ tới khi một view xuất hiện, tối đa {@value #TIMEOUT_MS} mili giây.
     *
     * <p>
     * Dò lại theo chu kỳ chứ không ngủ một khoảng cố định: dữ liệu về sau 300 mili
     * giây hay sau 8 giây đều tuỳ đường mạng, đặt cứng một con số thì hoặc test
     * chậm oan hoặc đỏ oan.
     * </p>
     */
    private static void waitFor(Matcher<android.view.View> matcher) {
        long deadline = SystemClock.uptimeMillis() + TIMEOUT_MS;
        Throwable last = null;

        while (SystemClock.uptimeMillis() < deadline) {
            try {
                onView(matcher).check(matches(isDisplayed()));
                return;
            } catch (Throwable t) {
                last = t;
                SystemClock.sleep(POLL_MS);
            }
        }
        throw new AssertionError("Cho qua " + TIMEOUT_MS + "ms van khong thay: " + matcher, last);
    }

    /** Bấm phần tử đầu của một danh sách, bỏ qua nếu danh sách không hiện. */
    private static void chonPhanTuDauNeuHien(int recyclerId) {
        try {
            onView(withId(recyclerId)).check(matches(isDisplayed()));
        } catch (Throwable notShown) {
            return;
        }

        try {
            onView(withId(recyclerId))
                    .perform(actionOnItemAtPosition(0, click()));
        } catch (RuntimeException emptyList) {
            // Danh sách hiện nhưng chưa có phần tử nào — không phải lỗi của luồng mua
        }
    }
}
