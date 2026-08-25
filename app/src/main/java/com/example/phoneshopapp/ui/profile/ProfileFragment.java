package com.example.phoneshopapp.ui.profile;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Switch;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.appcompat.app.AlertDialog;

import com.example.phoneshopapp.LoginActivity;
import com.example.phoneshopapp.MyOrdersActivity;
import com.example.phoneshopapp.UserManager;
import com.example.phoneshopapp.R;
import com.example.phoneshopapp.databinding.DialogChangePasswordBinding;
import com.example.phoneshopapp.databinding.FragmentProfileBinding;
import com.example.phoneshopapp.utils.PreferencesManager;
import com.example.phoneshopapp.utils.ThemeManager;
import com.example.phoneshopapp.data.auth.AuthRepository;
import com.example.phoneshopapp.data.notification.FcmTokenRepository;
import com.example.phoneshopapp.data.notification.OrderStatusNotifier;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.FirebaseTooManyRequestsException;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthInvalidUserException;
import com.google.firebase.auth.FirebaseAuthWeakPasswordException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;

public class ProfileFragment extends Fragment {
  private static final String TAG = "ProfileFragment";

  // Firebase từ chối mật khẩu ngắn hơn 6 ký tự, chặn sớm ở client cho đỡ tốn một vòng mạng
  private static final int MIN_PASSWORD_LENGTH = 6;

  private FragmentProfileBinding binding;
  private UserManager userManager;
  private PreferencesManager preferencesManager;

  public View onCreateView(@NonNull LayoutInflater inflater,
      ViewGroup container, Bundle savedInstanceState) {
    ProfileViewModel profileViewModel = new ViewModelProvider(this).get(ProfileViewModel.class);

    binding = FragmentProfileBinding.inflate(inflater, container, false);
    View root = binding.getRoot();

    // Initialize managers
    userManager = UserManager.getInstance(getContext());
    preferencesManager = userManager.getPreferencesManager();

    // Setup user info
    setupUserInfo();

    // Setup click listeners
    setupClickListeners();

    return root;
  }

  private void setupUserInfo() {
    // Hiển thị thông tin user từ PreferencesManager qua UserManager
    String displayName = userManager.getDisplayName();
    String displayEmail = userManager.getDisplayEmail();
    String phoneNumber = userManager.getPhoneNumber();
    String role = userManager.getRole();

    binding.textUserName.setText(displayName);
    binding.textUserEmail.setText(displayEmail);
    binding.textUserRole.setText("Vai trò: " + role);

    // Hiển thị phone number nếu có
    if (!phoneNumber.isEmpty()) {
      // Nếu có TextView cho phone trong layout
      // binding.textUserPhone.setText(phoneNumber);
    }

    // Avatar initial: ký tự đầu của tên hiển thị (viết hoa)
    String initial = "?";
    if (displayName != null && displayName.trim().length() > 0) {
      initial = displayName.trim().substring(0, 1).toUpperCase();
    } else if (displayEmail != null && displayEmail.length() > 0) {
      initial = displayEmail.substring(0, 1).toUpperCase();
    }
    binding.textAvatarInitial.setText(initial);

    // Hide Verify Email when already verified
    AuthRepository repo = new AuthRepository();
    FirebaseUser current = repo.getCurrentUser();
    if (current != null && current.isEmailVerified()) {
      binding.layoutVerifyEmail.setVisibility(View.GONE);
    } else {
      binding.layoutVerifyEmail.setVisibility(View.VISIBLE);
    }

    Log.d(TAG, "User info displayed: " + userManager.getUserInfoDebug());
  }

  private void setupClickListeners() {
    // Edit Profile
    binding.layoutEditProfile.setOnClickListener(v -> {
      showEditProfileDialog();
    });

    // Change Password
    binding.layoutChangePassword.setOnClickListener(v -> {
      showChangePasswordDialog();
    });

    // Order History
    binding.layoutOrderHistory.setOnClickListener(v -> {
      Intent intent = new Intent(getActivity(), MyOrdersActivity.class);
      startActivity(intent);
    });

    // My Favorites
    binding.layoutMyFavorites.setOnClickListener(v -> {
      Intent intent = new Intent(getActivity(), com.example.phoneshopapp.ui.favorites.FavoritesActivity.class);
      startActivity(intent);
    });

    // Manage Addresses
    binding.layoutManageAddresses.setOnClickListener(v -> {
      Intent intent = new Intent(getActivity(), com.example.phoneshopapp.ManageAddressesActivity.class);
      startActivity(intent);
    });

    // Notifications
    binding.layoutNotifications.setOnClickListener(v -> {
      showNotificationSettingsDialog();
    });

    // Giao diện Sáng / Tối / Theo hệ thống
    updateThemeSummary();
    binding.layoutThemeMode.setOnClickListener(v -> showThemeModeDialog());

    // Verify Email
    binding.layoutVerifyEmail.setOnClickListener(v -> {
      AuthRepository authRepository = new AuthRepository();
      FirebaseUser current = authRepository.getCurrentUser();
      if (current == null) {
        Toast.makeText(getContext(), "Chưa có người dùng đăng nhập", Toast.LENGTH_SHORT).show();
        return;
      }
      if (current.isEmailVerified()) {
        Toast.makeText(getContext(), "Email đã được xác minh", Toast.LENGTH_SHORT).show();
        return;
      }
      current.sendEmailVerification()
          .addOnSuccessListener(
              unused -> Toast.makeText(getContext(), "Email xác minh đã được gửi", Toast.LENGTH_LONG).show())
          .addOnFailureListener(e -> Toast.makeText(getContext(), e.getMessage(), Toast.LENGTH_LONG).show());
    });

    // Logout
    binding.btnLogout.setOnClickListener(v -> {
      showLogoutConfirmDialog();
    });
  }

  /** Hiện chế độ đang chọn ngay dưới tiêu đề, khỏi phải mở hộp thoại mới biết. */
  private void updateThemeSummary() {
    if (binding == null || getContext() == null) {
      return;
    }
    binding.textThemeModeSummary.setText(getString(R.string.theme_mode_summary,
        getString(ThemeManager.savedLabel(requireContext()))));
  }

  /**
   * Hộp thoại chọn chế độ giao diện.
   *
   * <p>
   * Chọn xong là {@code AppCompatDelegate} tự dựng lại Activity, nên phần tóm tắt
   * bên dưới được cập nhật TRƯỚC khi đổi chế độ — sau đó fragment này đã bị huỷ
   * và {@code binding} là null.
   * </p>
   */
  private void showThemeModeDialog() {
    if (getContext() == null) {
      return;
    }

    String current = PreferencesManager.getInstance(requireContext()).getThemeMode();
    String[] labels = new String[ThemeManager.MODES.length];
    for (int i = 0; i < ThemeManager.MODES.length; i++) {
      labels[i] = getString(ThemeManager.labelOf(ThemeManager.MODES[i]));
    }

    new androidx.appcompat.app.AlertDialog.Builder(requireContext())
        .setTitle(R.string.theme_mode_title)
        .setSingleChoiceItems(labels, ThemeManager.indexOf(current), (dialog, which) -> {
          dialog.dismiss();
          String picked = ThemeManager.MODES[which];
          updateThemeSummary();
          ThemeManager.setMode(requireContext(), picked);
        })
        .setNegativeButton(R.string.action_cancel, null)
        .show();
  }

  private void showNotificationSettingsDialog() {
    if (getContext() == null)
      return;

    View dialogView = LayoutInflater.from(getContext()).inflate(R.layout.dialog_notification_settings, null);

    // Find switches - create if not exist
    Switch switchNotifications = dialogView.findViewById(R.id.switchNotifications);
    Switch switchPushNotifications = dialogView.findViewById(R.id.switchPushNotifications);
    Switch switchEmailNotifications = dialogView.findViewById(R.id.switchEmailNotifications);

    // Set current values
    if (switchNotifications != null) {
      switchNotifications.setChecked(preferencesManager.areNotificationsEnabled());
    }
    if (switchPushNotifications != null) {
      switchPushNotifications.setChecked(preferencesManager.arePushNotificationsEnabled());
    }
    if (switchEmailNotifications != null) {
      switchEmailNotifications.setChecked(preferencesManager.areEmailNotificationsEnabled());
    }

    AlertDialog dialog = new AlertDialog.Builder(requireContext())
        .setTitle("Cài đặt thông báo")
        .setView(dialogView)
        .setPositiveButton("Lưu", (d, which) -> {
          // Save settings
          if (switchNotifications != null) {
            preferencesManager.setNotificationsEnabled(switchNotifications.isChecked());
          }
          if (switchPushNotifications != null) {
            preferencesManager.setPushNotifications(switchPushNotifications.isChecked());
          }
          if (switchEmailNotifications != null) {
            preferencesManager.setEmailNotifications(switchEmailNotifications.isChecked());
          }

          // Bật lại thì đồng bộ token ngay để nhận được thông báo từ lúc này
          if (switchNotifications != null && switchNotifications.isChecked()) {
            FcmTokenRepository.syncCurrentToken();
          }

          Toast.makeText(getContext(), "Đã lưu cài đặt thông báo", Toast.LENGTH_SHORT).show();
        })
        .setNegativeButton("Hủy", null)
        .create();

    dialog.show();
  }

  private void showLogoutConfirmDialog() {
    if (getContext() == null)
      return;

    new AlertDialog.Builder(requireContext())
        .setTitle("Đăng xuất")
        .setMessage("Bạn có chắc chắn muốn đăng xuất không?")
        .setPositiveButton("Đăng xuất", (dialog, which) -> {
          performLogout();
        })
        .setNegativeButton("Hủy", null)
        .show();
  }

  private void performLogout() {
    Toast.makeText(getContext(), "Đang đăng xuất...", Toast.LENGTH_SHORT).show();

    Log.d(TAG, "User logging out: " + userManager.getUserInfoDebug());

    // Gỡ token TRƯỚC khi đăng xuất: sau khi đăng xuất thì rules không cho ghi vào
    // hồ sơ đó nữa, và người đăng nhập sau trên cùng máy sẽ nhận nhầm thông báo
    FcmTokenRepository.removeCurrentToken(() -> {
      if (!isAdded()) {
        return;
      }

      // Sign out from Firebase + clear local
      new AuthRepository().logout();
      userManager.logout();

      // Dọn trạng thái đơn đã ghi nhận, tránh file prefs phình theo từng lần đăng nhập
      OrderStatusNotifier.clear(requireContext());

      // Navigate back to login screen
      Intent intent = new Intent(getActivity(), LoginActivity.class);
      intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
      startActivity(intent);

      if (getActivity() != null) {
        getActivity().finish();
      }
    });
  }

  /**
   * Đổi mật khẩu tại chỗ: nhập mật khẩu cũ để xác nhận rồi đặt mật khẩu mới.
   * Trước đây nút này gửi email đặt lại — vô dụng khi tài khoản đăng ký bằng
   * email không có thật (tài khoản admin tạo bằng scripts/create-admin.js).
   */
  private void showChangePasswordDialog() {
    if (getContext() == null)
      return;

    AuthRepository repo = new AuthRepository();
    FirebaseUser current = repo.getCurrentUser();
    if (current == null || current.getEmail() == null) {
      Toast.makeText(getContext(), R.string.change_password_no_user, Toast.LENGTH_SHORT).show();
      return;
    }

    DialogChangePasswordBinding dialogBinding = DialogChangePasswordBinding.inflate(LayoutInflater.from(getContext()));

    AlertDialog dialog = new AlertDialog.Builder(requireContext())
        .setView(dialogBinding.getRoot())
        // Gán listener null rồi tự nối ở onShow: nút mặc định luôn đóng dialog,
        // làm mất nội dung đã gõ mỗi lần nhập sai
        .setPositiveButton(R.string.change_password_submit, null)
        .setNegativeButton(R.string.change_password_cancel, null)
        .create();

    dialog.setOnShowListener(d -> {
      Button btnSubmit = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
      Button btnCancel = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);

      btnCancel.setOnClickListener(v -> dialog.dismiss());
      btnSubmit.setOnClickListener(v -> {
        String currentPassword = readPassword(dialogBinding.inputCurrentPassword);
        String newPassword = readPassword(dialogBinding.inputNewPassword);
        String confirmPassword = readPassword(dialogBinding.inputConfirmPassword);

        dialogBinding.layoutCurrentPassword.setError(null);
        dialogBinding.layoutNewPassword.setError(null);
        dialogBinding.layoutConfirmPassword.setError(null);

        if (currentPassword.isEmpty()) {
          dialogBinding.layoutCurrentPassword.setError(getString(R.string.change_password_empty_current));
          return;
        }
        if (newPassword.length() < MIN_PASSWORD_LENGTH) {
          dialogBinding.layoutNewPassword.setError(getString(R.string.change_password_too_short));
          return;
        }
        if (newPassword.equals(currentPassword)) {
          dialogBinding.layoutNewPassword.setError(getString(R.string.change_password_same_as_old));
          return;
        }
        if (!newPassword.equals(confirmPassword)) {
          dialogBinding.layoutConfirmPassword.setError(getString(R.string.change_password_not_match));
          return;
        }

        dialogBinding.progressBar.setVisibility(View.VISIBLE);
        btnSubmit.setEnabled(false);
        btnCancel.setEnabled(false);

        repo.changePassword(currentPassword, newPassword)
            .addOnSuccessListener(unused -> {
              if (!isAdded())
                return;
              dialog.dismiss();
              Toast.makeText(getContext(), R.string.change_password_success, Toast.LENGTH_LONG).show();
              Log.d(TAG, "Password changed for uid: " + current.getUid());
            })
            .addOnFailureListener(e -> {
              if (!isAdded())
                return;
              dialogBinding.progressBar.setVisibility(View.GONE);
              btnSubmit.setEnabled(true);
              btnCancel.setEnabled(true);
              showChangePasswordError(dialogBinding, e);
            });
      });
    });

    dialog.show();
  }

  /** Không trim mật khẩu: khoảng trắng đầu/cuối vẫn là một phần hợp lệ của mật khẩu. */
  private static String readPassword(TextInputEditText input) {
    return input.getText() == null ? "" : input.getText().toString();
  }

  /** Đổi lỗi Firebase thành câu tiếng Việt, gắn vào đúng ô nhập nếu xác định được nguyên nhân. */
  private void showChangePasswordError(DialogChangePasswordBinding dialogBinding, Exception e) {
    // Phải xét WeakPassword trước: nó là lớp con của InvalidCredentials
    if (e instanceof FirebaseAuthWeakPasswordException) {
      dialogBinding.layoutNewPassword.setError(getString(R.string.change_password_weak));
      return;
    }
    if (e instanceof FirebaseAuthInvalidCredentialsException || e instanceof FirebaseAuthInvalidUserException) {
      dialogBinding.layoutCurrentPassword.setError(getString(R.string.change_password_wrong_current));
      return;
    }
    if (e instanceof FirebaseTooManyRequestsException) {
      Toast.makeText(getContext(), R.string.change_password_too_many_requests, Toast.LENGTH_LONG).show();
      return;
    }
    Toast.makeText(getContext(), getString(R.string.change_password_failed, String.valueOf(e.getMessage())),
        Toast.LENGTH_LONG).show();
  }

  private void showEditProfileDialog() {
    if (getContext() == null)
      return;
    AuthRepository repo = new AuthRepository();
    FirebaseUser current = repo.getCurrentUser();
    if (current == null) {
      Toast.makeText(getContext(), "Chưa có người dùng đăng nhập", Toast.LENGTH_SHORT).show();
      return;
    }

    View dialogView = LayoutInflater.from(getContext()).inflate(R.layout.dialog_edit_profile, null);
    TextView inputFullName = dialogView.findViewById(R.id.inputFullName);
    TextView inputPhone = dialogView.findViewById(R.id.inputPhone);

    // Prefill with existing Firestore values
    repo.fetchUserProfile(current.getUid())
        .addOnSuccessListener(doc -> {
          if (doc != null && doc.exists()) {
            String fullName = doc.getString("fullName");
            String phone = doc.getString("phone");
            if (fullName != null)
              inputFullName.setText(fullName);
            if (phone != null)
              inputPhone.setText(phone);
          }
        });

    AlertDialog dialog = new AlertDialog.Builder(requireContext())
        .setView(dialogView)
        .create();

    Button btnCancel = dialogView.findViewById(R.id.btnCancel);
    Button btnSave = dialogView.findViewById(R.id.btnSave);

    btnCancel.setOnClickListener(v -> dialog.dismiss());
    btnSave.setOnClickListener(v -> {
      String fullName = inputFullName.getText().toString().trim();
      String phone = inputPhone.getText().toString().trim();
      if (fullName.isEmpty()) {
        Toast.makeText(getContext(), "Vui lòng nhập họ và tên", Toast.LENGTH_SHORT).show();
        return;
      }
      // Update Firestore
      repo.updateUserProfile(current.getUid(), fullName, phone)
          .addOnSuccessListener(unused -> {
            // Update local using UserManager enhanced methods
            userManager.setDisplayName(fullName);
            userManager.setPhoneNumber(phone);

            // Update UI
            binding.textUserName.setText(fullName);
            // Update avatar initial
            String initial = fullName.substring(0, 1).toUpperCase();
            binding.textAvatarInitial.setText(initial);

            Toast.makeText(getContext(), "Đã cập nhật hồ sơ", Toast.LENGTH_SHORT).show();
            dialog.dismiss();

            Log.d(TAG, "Profile updated: " + userManager.getUserInfoDebug());
          })
          .addOnFailureListener(e -> Toast.makeText(getContext(), e.getMessage(), Toast.LENGTH_LONG).show());
    });

    dialog.show();
  }

  @Override
  public void onDestroyView() {
    super.onDestroyView();
    binding = null;
  }
}
