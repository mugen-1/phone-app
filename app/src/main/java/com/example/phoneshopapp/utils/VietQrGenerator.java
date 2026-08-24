package com.example.phoneshopapp.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.Locale;

/**
 * Dựng chuỗi VietQR theo chuẩn EMVCo, chạy hoàn toàn trên máy.
 *
 * <p>
 * Cấu trúc mã VietQR là chuẩn công khai của NAPAS dựa trên EMVCo, nên dựng được
 * ngay tại thiết bị — <b>không gọi API nào, không đăng ký dịch vụ, không tốn
 * phí</b>. Chuỗi sinh ra quét bằng app ngân hàng thật vẫn ra đúng số tài khoản và
 * số tiền.
 * </p>
 *
 * <p>
 * Mã gồm các trường TLV nối nhau, mỗi trường là {@code ID(2) + LENGTH(2) + VALUE}.
 * Bốn ký tự cuối là CRC tính trên toàn bộ chuỗi phía trước, <b>bao gồm cả</b>
 * {@code "6304"} — sai bước này thì app ngân hàng báo mã không hợp lệ.
 * </p>
 */
public final class VietQrGenerator {

    // -------------------------------------------------------------------------
    // ID các trường EMVCo
    // -------------------------------------------------------------------------

    private static final String ID_PAYLOAD_FORMAT = "00";
    private static final String ID_POINT_OF_INITIATION = "01";
    private static final String ID_MERCHANT_ACCOUNT_INFO = "38";
    private static final String ID_TRANSACTION_CURRENCY = "53";
    private static final String ID_TRANSACTION_AMOUNT = "54";
    private static final String ID_COUNTRY_CODE = "58";
    private static final String ID_ADDITIONAL_DATA = "62";
    private static final String ID_CRC = "63";

    /** Trong nhóm 38: mã định danh tổ chức chuyển mạch. */
    private static final String ID_GUID = "00";
    /** Trong nhóm 38: thông tin bên nhận tiền. */
    private static final String ID_BENEFICIARY = "01";
    /** Trong nhóm 38: loại dịch vụ chuyển tiền. */
    private static final String ID_SERVICE_CODE = "02";

    /** Trong nhóm 01 của 38: mã ngân hàng (BIN 6 chữ số). */
    private static final String ID_BANK_BIN = "00";
    /** Trong nhóm 01 của 38: số tài khoản nhận. */
    private static final String ID_ACCOUNT_NUMBER = "01";

    /** Trong nhóm 62: nội dung chuyển khoản. */
    private static final String ID_PURPOSE = "08";

    // -------------------------------------------------------------------------
    // Giá trị cố định
    // -------------------------------------------------------------------------

    private static final String PAYLOAD_FORMAT_VERSION = "01";

    /**
     * Mã "một lần" thay vì "dùng lại nhiều lần".
     *
     * <p>
     * Mã có sẵn số tiền thì bắt buộc là {@code 12}. Để {@code 11} (dùng lại) mà
     * vẫn kèm số tiền là mâu thuẫn, một số app ngân hàng sẽ từ chối.
     * </p>
     */
    private static final String POINT_OF_INITIATION_DYNAMIC = "12";

    /** Mã định danh NAPAS trong hệ thống EMVCo. */
    private static final String NAPAS_GUID = "A000000727";

    /** Chuyển khoản tới số tài khoản (khác với QRIBFTTC là tới số thẻ). */
    private static final String SERVICE_TRANSFER_TO_ACCOUNT = "QRIBFTTA";

    /** 704 là mã ISO 4217 của đồng Việt Nam. */
    private static final String CURRENCY_VND = "704";

    private static final String COUNTRY_VN = "VN";

    /** Nội dung chuyển khoản không được dài hơn, phần thừa bị cắt. */
    private static final int MAX_PURPOSE_LENGTH = 99;

    private VietQrGenerator() {
        // Lớp tiện ích, không cho khởi tạo
    }

    /**
     * Dựng nội dung chuyển khoản chuẩn của shop.
     *
     * <p>
     * Đây là <b>khoá đối soát</b>: admin dò đúng chuỗi này trong sao kê ngân hàng
     * để biết khoản tiền ứng với đơn nào. Đổi mẫu ở đây là hỏng luôn khâu đối
     * soát ở phase 5.4.
     * </p>
     */
    @NonNull
    public static String buildDescription(@NonNull String orderCode) {
        return "PHONESHOP " + orderCode;
    }

    /**
     * Dựng chuỗi VietQR hoàn chỉnh.
     *
     * @param bankBin       mã BIN ngân hàng, 6 chữ số (ví dụ 970415 là VietinBank)
     * @param accountNumber số tài khoản nhận tiền
     * @param amountVnd     số tiền VND, phải lớn hơn 0
     * @param description   nội dung chuyển khoản, nên lấy từ {@link #buildDescription}
     * @return chuỗi EMVCo đã kèm CRC, đưa thẳng vào bộ sinh ảnh QR được
     * @throws IllegalArgumentException khi tham số không hợp lệ
     */
    @NonNull
    public static String build(@NonNull String bankBin,
                               @NonNull String accountNumber,
                               long amountVnd,
                               @Nullable String description) {
        requireDigits(bankBin, "bankBin");
        requireDigits(accountNumber, "accountNumber");

        if (amountVnd <= 0) {
            throw new IllegalArgumentException("So tien phai lon hon 0, dang nhan: " + amountVnd);
        }

        // Nhóm 38 lồng hai tầng: 38 chứa 01, mà 01 lại chứa 00 và 01
        String beneficiary = tlv(ID_BANK_BIN, bankBin) + tlv(ID_ACCOUNT_NUMBER, accountNumber);

        String merchantAccountInfo =
                tlv(ID_GUID, NAPAS_GUID)
                        + tlv(ID_BENEFICIARY, beneficiary)
                        + tlv(ID_SERVICE_CODE, SERVICE_TRANSFER_TO_ACCOUNT);

        StringBuilder payload = new StringBuilder();
        payload.append(tlv(ID_PAYLOAD_FORMAT, PAYLOAD_FORMAT_VERSION));
        payload.append(tlv(ID_POINT_OF_INITIATION, POINT_OF_INITIATION_DYNAMIC));
        payload.append(tlv(ID_MERCHANT_ACCOUNT_INFO, merchantAccountInfo));
        payload.append(tlv(ID_TRANSACTION_CURRENCY, CURRENCY_VND));
        payload.append(tlv(ID_TRANSACTION_AMOUNT, String.valueOf(amountVnd)));
        payload.append(tlv(ID_COUNTRY_CODE, COUNTRY_VN));

        String purpose = sanitizeDescription(description);
        if (!purpose.isEmpty()) {
            payload.append(tlv(ID_ADDITIONAL_DATA, tlv(ID_PURPOSE, purpose)));
        }

        // CRC tính TRÊN CẢ "6304", nên phải nối vào trước rồi mới tính
        payload.append(ID_CRC).append("04");
        payload.append(crc16(payload.toString()));

        return payload.toString();
    }

    /**
     * Đóng gói một trường thành {@code ID + LENGTH + VALUE}.
     *
     * <p>
     * Độ dài luôn là hai chữ số nên giá trị không được dài quá 99 ký tự — dài hơn
     * thì phần độ dài tràn sang ký tự thứ ba và cả chuỗi lệch khung.
     * </p>
     */
    @NonNull
    static String tlv(@NonNull String id, @NonNull String value) {
        if (value.length() > 99) {
            throw new IllegalArgumentException(
                    "Gia tri truong " + id + " dai " + value.length() + " ky tu, toi da 99");
        }
        return id + String.format(Locale.US, "%02d", value.length()) + value;
    }

    /**
     * Chuẩn hoá nội dung chuyển khoản.
     *
     * <p>
     * Bỏ dấu tiếng Việt và mọi ký tự lạ: ngân hàng chỉ nhận chữ không dấu, và ký
     * tự nhiều byte còn làm lệch cách đếm độ dài (EMVCo đếm theo ký tự, nhưng
     * nhiều máy quét lại đếm theo byte).
     * </p>
     */
    @NonNull
    static String sanitizeDescription(@Nullable String raw) {
        if (raw == null) {
            return "";
        }

        // Tách dấu ra khỏi chữ cái rồi xoá hẳn phần dấu
        String noAccent = Normalizer.normalize(raw, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .replace('Đ', 'D')
                .replace('đ', 'd');

        String cleaned = noAccent.replaceAll("[^A-Za-z0-9 ]", " ")
                .replaceAll("\\s+", " ")
                .trim();

        if (cleaned.length() > MAX_PURPOSE_LENGTH) {
            cleaned = cleaned.substring(0, MAX_PURPOSE_LENGTH).trim();
        }

        return cleaned;
    }

    /**
     * CRC-16/CCITT-FALSE — đúng biến thể mà VietQR dùng.
     *
     * <p>
     * Tham số: đa thức {@code 0x1021}, giá trị khởi tạo {@code 0xFFFF}, không đảo
     * bit đầu vào lẫn đầu ra, không XOR kết quả. Dùng nhầm biến thể khác của
     * CRC-16 (ví dụ MODBUS hay XMODEM) vẫn ra 4 ký tự hex trông rất hợp lệ, nhưng
     * app ngân hàng sẽ từ chối mã.
     * </p>
     *
     * @return 4 ký tự hex viết hoa
     */
    @NonNull
    static String crc16(@NonNull String input) {
        int crc = 0xFFFF;

        for (byte b : input.getBytes(StandardCharsets.UTF_8)) {
            crc ^= (b & 0xFF) << 8;

            for (int i = 0; i < 8; i++) {
                if ((crc & 0x8000) != 0) {
                    crc = (crc << 1) ^ 0x1021;
                } else {
                    crc <<= 1;
                }
                crc &= 0xFFFF;
            }
        }

        return String.format(Locale.US, "%04X", crc);
    }

    private static void requireDigits(@NonNull String value, @NonNull String name) {
        if (value.trim().isEmpty()) {
            throw new IllegalArgumentException(name + " khong duoc de trong");
        }
        if (!value.matches("\\d+")) {
            throw new IllegalArgumentException(name + " chi duoc chua chu so, dang nhan: " + value);
        }
    }
}
