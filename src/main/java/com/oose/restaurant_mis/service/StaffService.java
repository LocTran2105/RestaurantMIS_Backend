package com.oose.restaurant_mis.service;

import com.oose.restaurant_mis.entity.User;
import com.oose.restaurant_mis.enums.RoleType;
import com.oose.restaurant_mis.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

/**
 * Quản lý tài khoản nhân viên. `actor` là admin đang thao tác: admin không được tự khoá, tự xoá
 * hay tự đổi chức vụ, nhờ vậy hệ thống luôn còn ít nhất một admin đăng nhập được.
 * Các thông báo của IllegalArgumentException được hiển thị thẳng cho người dùng.
 */
@Service
public class StaffService {
    @Autowired private UserRepository userRepository;
    @Autowired private AuditService auditService;
    @Autowired private PasswordService passwordService;

    public Page<User> searchStaff(String keyword, RoleType role, Boolean status, int page, int size) {
        return userRepository.searchStaff(keyword, role, status, PageRequest.of(page, size, Sort.by("userId")));
    }

    public User getById(Integer id) {
        return userRepository.findById(id).orElse(new User());
    }

    /** Thêm mới khi không có userId, ngược lại là sửa. Khi sửa: mật khẩu trống nghĩa là giữ nguyên, username không đổi được. */
    public User save(User input, User actor) {
        return input.getUserId() == null ? create(input, actor) : update(input, actor);
    }

    private User create(User input, User actor) {
        String username = trim(input.getUsername());
        if (!username.matches("[A-Za-z0-9._-]{3,50}")) {
            throw new IllegalArgumentException("Tên đăng nhập phải từ 3-50 ký tự, chỉ gồm chữ không dấu, số và . _ -");
        }
        if (isBlank(input.getPassword())) throw new IllegalArgumentException("Vui lòng nhập mật khẩu!");
        String passwordHash = passwordService.encode(input.getPassword());
        checkRole(input.getRole());
        if (userRepository.existsByUsername(username)) {
            throw new IllegalArgumentException("Tên đăng nhập đã tồn tại!");
        }

        User user = new User();
        applyContact(user, input.getFullName(), input.getEmail(), input.getPhone());
        user.setUsername(username);
        user.setPassword(passwordHash);
        user.setRole(input.getRole());
        user.setStatus(!Boolean.FALSE.equals(input.getStatus()));
        user = userRepository.save(user);
        auditService.log(actor, "CREATE", "User", user.getUserId(), null, user);
        return user;
    }

    private User update(User input, User actor) {
        User user = find(input.getUserId());
        User old = copy(user);
        boolean active = input.getStatus() == null ? isActive(user) : input.getStatus();
        checkRole(input.getRole());
        if (isSelf(user, actor)) {
            if (!active) throw new IllegalArgumentException("Bạn không thể tự khóa tài khoản của chính mình!");
            if (input.getRole() != user.getRole()) {
                throw new IllegalArgumentException("Bạn không thể tự đổi chức vụ của chính mình!");
            }
        }
        String newHash = isBlank(input.getPassword()) ? null : passwordService.encode(input.getPassword());

        applyContact(user, input.getFullName(), input.getEmail(), input.getPhone());
        if (newHash != null) user.setPassword(newHash);
        user.setRole(input.getRole());
        user.setStatus(active);
        User saved = saveAndLog(user, old, actor, "UPDATE");
        // Mật khẩu không xuất hiện trong nội dung nhật ký nên ghi thành một dòng riêng
        if (newHash != null) {
            auditService.log(actor, "CHANGE_PASSWORD", "User", saved.getUserId(), null, null);
        }
        return saved;
    }

    /** Khoá hoặc mở khoá. Tài khoản bị khoá mất quyền ngay ở thao tác kế tiếp (xem AuthService.currentUser). */
    public User setActive(Integer id, boolean active, User actor) {
        User user = find(id);
        if (!active && isSelf(user, actor)) {
            throw new IllegalArgumentException("Bạn không thể tự khóa tài khoản của chính mình!");
        }
        if (isActive(user) == active) return user;
        User old = copy(user);
        user.setStatus(active);
        return saveAndLog(user, old, actor, active ? "UNLOCK" : "LOCK");
    }

    /** Ném DataIntegrityViolationException nếu tài khoản đã gắn với hóa đơn, nhật ký... */
    public void delete(Integer id, User actor) {
        User user = find(id);
        if (isSelf(user, actor)) {
            throw new IllegalArgumentException("Bạn không thể xóa tài khoản của chính mình!");
        }
        User old = copy(user);
        userRepository.deleteById(id);
        auditService.log(actor, "DELETE", "User", id, old, null);
    }

    /** Người dùng tự sửa thông tin của mình. */
    public User updateProfile(User actor, String fullName, String email, String phone) {
        User user = find(actor.getUserId());
        User old = copy(user);
        applyContact(user, fullName, email, phone);
        return saveAndLog(user, old, user, "UPDATE_PROFILE");
    }

    public User changePassword(User actor, String currentPassword, String newPassword) {
        User user = find(actor.getUserId());
        if (!passwordService.matches(currentPassword, user.getPassword())) {
            throw new IllegalArgumentException("Mật khẩu hiện tại không đúng!");
        }
        String newHash = passwordService.encode(newPassword);
        if (newPassword.equals(currentPassword)) {
            throw new IllegalArgumentException("Mật khẩu mới phải khác mật khẩu hiện tại!");
        }
        User old = copy(user);
        user.setPassword(newHash);
        return saveAndLog(user, old, user, "CHANGE_PASSWORD");
    }

    private User saveAndLog(User user, User old, User actor, String action) {
        User saved = userRepository.save(user);
        auditService.log(actor, action, "User", saved.getUserId(), old, saved);
        return saved;
    }

    /** Kiểm tra hết rồi mới gán, để lỗi giữa chừng không làm thay đổi `user`. */
    private void applyContact(User user, String fullName, String email, String phone) {
        String newName = trim(fullName);
        String newEmail = trim(email);
        // Cột phone là UNIQUE nên "không có" phải là NULL, chuỗi rỗng chỉ lưu được một lần
        String newPhone = isBlank(phone) ? null : phone.trim();

        if (newName.isEmpty() || newName.length() > 100) throw new IllegalArgumentException("Họ tên không hợp lệ!");
        if (newEmail.length() > 100 || !newEmail.matches("[^@\\s]+@[^@\\s]+")) {
            throw new IllegalArgumentException("Email không hợp lệ!");
        }
        // Số cũ không đúng định dạng vẫn được giữ, chỉ kiểm tra khi thay đổi
        if (newPhone != null && !newPhone.equals(user.getPhone()) && !newPhone.matches("[0-9]{10,11}")) {
            throw new IllegalArgumentException("Số điện thoại phải gồm 10-11 chữ số!");
        }
        Integer id = user.getUserId();
        if (id == null ? userRepository.existsByEmail(newEmail) : userRepository.existsByEmailAndUserIdNot(newEmail, id)) {
            throw new IllegalArgumentException("Email đã được sử dụng!");
        }
        if (newPhone != null
                && (id == null ? userRepository.existsByPhone(newPhone) : userRepository.existsByPhoneAndUserIdNot(newPhone, id))) {
            throw new IllegalArgumentException("Số điện thoại đã được sử dụng!");
        }
        user.setFullName(newName);
        user.setEmail(newEmail);
        user.setPhone(newPhone);
    }

    private User find(Integer id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Tài khoản không còn tồn tại!"));
    }

    private static void checkRole(RoleType role) {
        if (role == null) throw new IllegalArgumentException("Vui lòng chọn chức vụ!");
    }

    private static boolean isSelf(User user, User actor) {
        return user.getUserId().equals(actor.getUserId());
    }

    private static boolean isActive(User user) {
        return Boolean.TRUE.equals(user.getStatus());
    }

    private static User copy(User u) {
        return new User(u.getUserId(), u.getRole(), u.getUsername(), u.getPassword(), u.getFullName(),
                u.getEmail(), u.getPhone(), u.getStatus(), u.getCreatedAt());
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
