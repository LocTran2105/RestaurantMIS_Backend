package com.oose.restaurant_mis.service;

import java.util.regex.Pattern;

/**
 * Quy tắc kiểm tra dữ liệu nhập dùng chung cho mọi form. Các hàm trả về giá trị đã bỏ khoảng trắng thừa,
 * hoặc ném IllegalArgumentException kèm thông báo hiển thị thẳng cho người dùng.
 */
public final class InputValidator {
    /** Giới hạn của các cột tiền DECIMAL(10,2) */
    public static final double MAX_MONEY = 99_999_999;
    private static final int MAX_EMAIL_LENGTH = 100;
    private static final Pattern PHONE = Pattern.compile("0[0-9]{9,10}");
    private static final Pattern EMAIL = Pattern.compile(
            "[A-Za-z0-9_%+-]+(\\.[A-Za-z0-9_%+-]+)*@([A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?\\.)+[A-Za-z]{2,}");

    private InputValidator() {}

    public static String requireText(String value, String label, int maxLength) {
        String text = optionalText(value, label, maxLength);
        if (text == null) throw new IllegalArgumentException(label + " không được để trống!");
        return text;
    }

    /** Để trống thì trả về null. */
    public static String optionalText(String value, String label, int maxLength) {
        if (value == null || value.isBlank()) return null;
        String text = value.trim();
        if (text.length() > maxLength) {
            throw new IllegalArgumentException(label + " không được dài quá " + maxLength + " ký tự!");
        }
        return text;
    }

    public static void requireRange(Integer value, String label, int min, int max) {
        if (value == null || value < min || value > max) {
            throw new IllegalArgumentException(label + " phải từ " + min + " đến " + max + "!");
        }
    }

    public static String requirePhone(String value) {
        String phone = value == null ? "" : value.trim();
        if (!PHONE.matcher(phone).matches()) {
            throw new IllegalArgumentException("Số điện thoại phải gồm 10-11 chữ số và bắt đầu bằng số 0!");
        }
        return phone;
    }

    public static String requireEmail(String value) {
        String email = value == null ? "" : value.trim();
        if (email.length() > MAX_EMAIL_LENGTH || !EMAIL.matcher(email).matches()) {
            throw new IllegalArgumentException("Email không hợp lệ! Ví dụ đúng: ten@gmail.com");
        }
        return email;
    }
}
