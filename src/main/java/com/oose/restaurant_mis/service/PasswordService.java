package com.oose.restaurant_mis.service;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/** Nơi duy nhất tạo và so khớp mật khẩu. Database chỉ lưu chuỗi băm BCrypt, không khôi phục lại mật khẩu gốc được. */
@Service
public class PasswordService {
    private static final int MIN_LENGTH = 6;
    private static final int MAX_BYTES = 72; // Giới hạn của thuật toán BCrypt
    private static final Pattern BCRYPT = Pattern.compile("\\$2[aby]\\$\\d\\d\\$[./A-Za-z0-9]{53}");

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    /** @throws IllegalArgumentException kèm thông báo hiển thị được cho người dùng */
    public String encode(String password) {
        if (password == null || password.isBlank() || password.length() < MIN_LENGTH) {
            throw new IllegalArgumentException("Mật khẩu phải có ít nhất " + MIN_LENGTH + " ký tự!");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) {
            throw new IllegalArgumentException("Mật khẩu quá dài!");
        }
        return encoder.encode(password);
    }

    public boolean matches(String password, String hash) {
        return password != null && isHashed(hash) && encoder.matches(password, hash);
    }

    public boolean isHashed(String value) {
        return value != null && BCRYPT.matcher(value).matches();
    }

    /** Băm mật khẩu cũ có sẵn trong database, không áp dụng quy tắc độ dài tối thiểu của mật khẩu mới. */
    String hashLegacy(String password) {
        return encoder.encode(password);
    }
}
