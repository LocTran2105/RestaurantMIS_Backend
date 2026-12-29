package com.oose.restaurant_mis.service;

import com.oose.restaurant_mis.entity.User;
import com.oose.restaurant_mis.enums.RoleType;
import com.oose.restaurant_mis.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StaffServiceTests {
    @Mock private UserRepository users;
    @Mock private AuditService audit;
    @Spy private PasswordService passwords = new PasswordService();
    @InjectMocks private StaffService service;

    private final User admin = user(1, RoleType.ADMIN, "admin01");
    private final User waiter = user(2, RoleType.WAITER, "waiter01");

    private static User user(Integer id, RoleType role, String username) {
        return new User(id, role, username, "123456", "Tên " + username, username + "@foodie.test", null, true, null);
    }

    @BeforeEach
    void setUp() {
        admin.setPassword(passwords.encode("123456"));
        when(users.findById(1)).thenReturn(Optional.of(admin));
        when(users.findById(2)).thenReturn(Optional.of(waiter));
        when(users.save(any())).thenAnswer(call -> {
            User saved = call.getArgument(0);
            if (saved.getUserId() == null) saved.setUserId(9);
            return saved;
        });
    }

    private void assertRejected(String messagePart, Runnable action) {
        String message = assertThrows(IllegalArgumentException.class, action::run).getMessage();
        assertTrue(message.contains(messagePart), message);
        verify(users, never()).save(any());
        verify(users, never()).deleteById(any());
    }

    @Test
    void createsAccountAndStoresEmptyPhoneAsNull() {
        User input = user(null, RoleType.CHEF, "chef02");
        input.setUsername(" chef02 ");
        input.setPhone("  ");
        User saved = service.save(input, admin);
        assertEquals("chef02", saved.getUsername());
        assertNull(saved.getPhone());
        assertNotEquals("123456", saved.getPassword());
        assertTrue(passwords.matches("123456", saved.getPassword()));
        assertTrue(saved.getStatus());
        verify(audit).log(eq(admin), eq("CREATE"), eq("User"), eq(9), isNull(), any());
    }

    @Test
    void rejectsInvalidNewAccounts() {
        User shortPassword = user(null, RoleType.CHEF, "chef02");
        shortPassword.setPassword("123");
        assertRejected("ít nhất 6", () -> service.save(shortPassword, admin));

        assertRejected("Tên đăng nhập", () -> service.save(user(null, RoleType.CHEF, "đầu bếp"), admin));
        assertRejected("chức vụ", () -> service.save(user(null, null, "chef02"), admin));

        User badPhone = user(null, RoleType.CHEF, "chef02");
        badPhone.setPhone("12ab");
        assertRejected("Số điện thoại", () -> service.save(badPhone, admin));

        when(users.existsByUsername("waiter01")).thenReturn(true);
        assertRejected("đã tồn tại", () -> service.save(user(null, RoleType.CHEF, "waiter01"), admin));
    }

    @Test
    void updateKeepsPasswordWhenBlankAndNeverChangesUsername() {
        User input = user(2, RoleType.CHEF, "tenkhac");
        input.setPassword("");
        input.setFullName("Tên mới");
        User saved = service.save(input, admin);
        assertEquals("123456", saved.getPassword());
        assertEquals("waiter01", saved.getUsername());
        assertEquals("Tên mới", saved.getFullName());
        assertEquals(RoleType.CHEF, saved.getRole());
    }

    @Test
    void adminCannotLockDemoteOrDeleteSelf() {
        User locked = user(1, RoleType.ADMIN, "admin01");
        locked.setStatus(false);
        assertRejected("tự khóa", () -> service.save(locked, admin));
        assertRejected("tự đổi chức vụ", () -> service.save(user(1, RoleType.CHEF, "admin01"), admin));
        assertRejected("tự khóa", () -> service.setActive(1, false, admin));
        assertRejected("của chính mình", () -> service.delete(1, admin));
        assertTrue(admin.getStatus());
        assertEquals(RoleType.ADMIN, admin.getRole());
    }

    @Test
    void locksAndUnlocksOthers() {
        assertFalse(service.setActive(2, false, admin).getStatus());
        verify(audit).log(eq(admin), eq("LOCK"), eq("User"), eq(2), any(), any());
        assertTrue(service.setActive(2, true, admin).getStatus());
        verify(audit).log(eq(admin), eq("UNLOCK"), eq("User"), eq(2), any(), any());
    }

    @Test
    void changingPasswordNeedsTheCurrentOne() {
        assertRejected("hiện tại không đúng", () -> service.changePassword(admin, "sai", "matkhaumoi"));
        assertRejected("ít nhất 6", () -> service.changePassword(admin, "123456", "123"));
        assertRejected("phải khác", () -> service.changePassword(admin, "123456", "123456"));
        assertTrue(passwords.matches("matkhaumoi", service.changePassword(admin, "123456", "matkhaumoi").getPassword()));
    }

    @Test
    void profileUpdateRejectsEmailOfAnotherAccount() {
        when(users.existsByEmailAndUserIdNot("waiter01@foodie.test", 1)).thenReturn(true);
        assertRejected("Email đã được sử dụng", () -> service.updateProfile(admin, "Tên", "waiter01@foodie.test", ""));
        assertEquals("admin01@foodie.test", admin.getEmail());
        assertEquals("0901234567", service.updateProfile(admin, "Tên", "moi@foodie.test", "0901234567").getPhone());
    }
}
