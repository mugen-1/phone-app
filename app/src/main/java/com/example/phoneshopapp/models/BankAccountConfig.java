package com.example.phoneshopapp.models;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.firestore.DocumentSnapshot;

import java.util.HashMap;
import java.util.Map;

/**
 * Tài khoản ngân hàng nhận tiền của shop.
 *
 * <p>
 * Đọc từ document {@code config/bank_account}. <b>Cố tình không hardcode trong
 * code</b>: số tài khoản là thứ đổi theo shop, và nhét vào source thì mỗi lần đổi
 * lại phải build lại app rồi phát hành bản mới.
 * </p>
 */
public class BankAccountConfig {

    /** Id document trong collection {@code config}. */
    public static final String DOC_ID = "bank_account";

    /** Mã BIN ngân hàng đúng 6 chữ số theo quy định của NAPAS. */
    private static final int BANK_BIN_LENGTH = 6;

    private String bankBin;
    private String bankName;
    private String accountNumber;
    private String accountName;

    public BankAccountConfig() {
        // Constructor rỗng
    }

    public BankAccountConfig(@Nullable String bankBin,
                             @Nullable String bankName,
                             @Nullable String accountNumber,
                             @Nullable String accountName) {
        this.bankBin = bankBin;
        this.bankName = bankName;
        this.accountNumber = accountNumber;
        this.accountName = accountName;
    }

    @NonNull
    public static BankAccountConfig fromDocument(@NonNull DocumentSnapshot doc) {
        return new BankAccountConfig(
                doc.getString("bankBin"),
                doc.getString("bankName"),
                doc.getString("accountNumber"),
                doc.getString("accountName"));
    }

    @NonNull
    public Map<String, Object> toMap() {
        Map<String, Object> map = new HashMap<>();
        map.put("bankBin", bankBin);
        map.put("bankName", bankName);
        map.put("accountNumber", accountNumber);
        map.put("accountName", accountName);
        return map;
    }

    @Nullable
    public String getBankBin() { return bankBin; }
    public void setBankBin(String bankBin) { this.bankBin = bankBin; }

    @Nullable
    public String getBankName() { return bankName; }
    public void setBankName(String bankName) { this.bankName = bankName; }

    @Nullable
    public String getAccountNumber() { return accountNumber; }
    public void setAccountNumber(String accountNumber) { this.accountNumber = accountNumber; }

    @Nullable
    public String getAccountName() { return accountName; }
    public void setAccountName(String accountName) { this.accountName = accountName; }

    /**
     * Đủ thông tin để dựng mã VietQR chưa.
     *
     * <p>
     * Chỉ {@code bankBin} và {@code accountNumber} là bắt buộc — hai thứ này đi
     * vào chuỗi QR. Tên ngân hàng và tên chủ tài khoản chỉ để hiện cho người dùng
     * đối chiếu bằng mắt.
     * </p>
     */
    public boolean isUsable() {
        return isValidBankBin(bankBin)
                && accountNumber != null
                && accountNumber.trim().matches("\\d+");
    }

    /** BIN phải đúng 6 chữ số, sai là app ngân hàng không nhận ra ngân hàng nào. */
    public static boolean isValidBankBin(@Nullable String bin) {
        return bin != null && bin.trim().matches("\\d{" + BANK_BIN_LENGTH + "}");
    }
}
