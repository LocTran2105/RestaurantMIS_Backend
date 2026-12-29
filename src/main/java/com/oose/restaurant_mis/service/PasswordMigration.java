package com.oose.restaurant_mis.service;

import com.oose.restaurant_mis.entity.User;
import com.oose.restaurant_mis.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Băm các mật khẩu còn lưu dạng chữ thường (dữ liệu cũ hoặc dữ liệu mẫu nhập bằng SQL).
 * Chạy mỗi lần khởi động, trước khi server nhận request; tài khoản đã băm được bỏ qua.
 */
@Component
public class PasswordMigration implements SmartInitializingSingleton {
    private static final Logger log = LoggerFactory.getLogger(PasswordMigration.class);

    private final UserRepository userRepository;
    private final PasswordService passwordService;

    public PasswordMigration(UserRepository userRepository, PasswordService passwordService) {
        this.userRepository = userRepository;
        this.passwordService = passwordService;
    }

    @Override
    public void afterSingletonsInstantiated() {
        List<User> legacy = userRepository.findAll().stream()
                .filter(user -> !passwordService.isHashed(user.getPassword())).toList();
        if (legacy.isEmpty()) return;
        legacy.forEach(user -> user.setPassword(passwordService.hashLegacy(user.getPassword())));
        userRepository.saveAll(legacy);
        log.info("Đã mã hóa mật khẩu của {} tài khoản cũ", legacy.size());
    }
}
