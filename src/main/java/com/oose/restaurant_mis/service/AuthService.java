package com.oose.restaurant_mis.service;

import com.oose.restaurant_mis.entity.User;
import com.oose.restaurant_mis.repository.UserRepository;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Objects;

@Service
public class AuthService {
    public static final String SESSION_USER = "loggedInUser";

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private AuditService auditService;
    @Autowired
    private PasswordService passwordService;

    public User authenticate(String username, String password) throws Exception {
        // Tìm user trong DB
        User user = userRepository.findByUsername(username);

        // Kiểm tra tồn tại và sai mật khẩu
        if (user == null || !passwordService.matches(password, user.getPassword())) {
            logFailedLogin(user, "Sai mật khẩu");
            throw new Exception("Sai tên đăng nhập hoặc mật khẩu!");
        }

        // Kiểm tra trạng thái khóa
        if (!Boolean.TRUE.equals(user.getStatus())) {
            logFailedLogin(user, "Tài khoản đang bị khóa");
            throw new Exception("Tài khoản này đã bị khóa!");
        }

        // Nếu qua hết các bài kiểm tra thì trả về User
        auditService.log(user, "LOGIN", "User", user.getUserId(), null, null);
        return user;
    }

    /** Không gán người thực hiện vì chưa biết ai đang thử. Tên đăng nhập không tồn tại (user = null) thì bỏ qua. */
    private void logFailedLogin(User user, String reason) {
        if (user == null) return;
        auditService.log(null, "LOGIN_FAILED", "User", user.getUserId(), null,
                Map.of("username", user.getUsername(), "reason", reason));
    }

    /**
     * Người đang đăng nhập, đọc lại từ DB để việc khoá, xoá, đổi chức vụ hay đổi mật khẩu có hiệu lực ngay
     * với phiên đang mở. Trả null (và huỷ phiên) nếu phiên không còn dùng được.
     */
    public User currentUser(HttpSession session) {
        User cached = (User) session.getAttribute(SESSION_USER);
        if (cached == null) return null;

        User user = userRepository.findById(cached.getUserId()).orElse(null);
        if (user == null || !Boolean.TRUE.equals(user.getStatus())
                || !Objects.equals(user.getPassword(), cached.getPassword())) {
            session.invalidate();
            return null;
        }
        // Chỉ ghi lại khi có thay đổi vì mỗi lần setAttribute là một lần ghi bảng SPRING_SESSION
        if (user.getRole() != cached.getRole() || !Objects.equals(user.getFullName(), cached.getFullName())
                || !Objects.equals(user.getEmail(), cached.getEmail()) || !Objects.equals(user.getPhone(), cached.getPhone())) {
            session.setAttribute(SESSION_USER, user);
        }
        return user;
    }
}
