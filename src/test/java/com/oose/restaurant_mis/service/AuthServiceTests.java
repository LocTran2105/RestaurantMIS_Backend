package com.oose.restaurant_mis.service;

import com.oose.restaurant_mis.entity.User;
import com.oose.restaurant_mis.enums.RoleType;
import com.oose.restaurant_mis.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpSession;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTests {
    @Mock private UserRepository users;
    @Mock private AuditService audit;
    @Spy private PasswordService passwords = new PasswordService();
    @InjectMocks private AuthService service;

    private static User waiter(String password, RoleType role, Boolean status) {
        return new User(2, role, "waiter01", password, "Phục vụ", "w@foodie.test", null, status, null);
    }

    private MockHttpSession sessionWithDatabaseUser(User inDatabase) {
        when(users.findById(2)).thenReturn(Optional.ofNullable(inDatabase));
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(AuthService.SESSION_USER, waiter("123456", RoleType.WAITER, true));
        return session;
    }

    private void assertLoggedOut(User inDatabase) {
        MockHttpSession session = sessionWithDatabaseUser(inDatabase);
        assertNull(service.currentUser(session));
        assertTrue(session.isInvalid());
    }

    @Test
    void lockedDeletedOrRepasswordedAccountsLoseTheirSession() {
        assertLoggedOut(waiter("123456", RoleType.WAITER, false));
        assertLoggedOut(null);
        assertLoggedOut(waiter("matkhaumoi", RoleType.WAITER, true));
    }

    @Test
    void roleChangeAppliesToTheOpenSession() {
        MockHttpSession session = sessionWithDatabaseUser(waiter("123456", RoleType.CHEF, true));
        assertEquals(RoleType.CHEF, service.currentUser(session).getRole());
        assertEquals(RoleType.CHEF, ((User) session.getAttribute(AuthService.SESSION_USER)).getRole());
    }

    @Test
    void logsSuccessfulAndFailedLogins() throws Exception {
        User user = waiter(passwords.encode("123456"), RoleType.WAITER, true);
        when(users.findByUsername("waiter01")).thenReturn(user);
        service.authenticate("waiter01", "123456");
        verify(audit).log(user, "LOGIN", "User", 2, null, null);

        assertThrows(Exception.class, () -> service.authenticate("waiter01", "sai"));
        verify(audit).log(null, "LOGIN_FAILED", "User", 2, null, Map.of("username", "waiter01", "reason", "Sai mật khẩu"));

        user.setStatus(false);
        assertThrows(Exception.class, () -> service.authenticate("waiter01", "123456"));
        verify(audit).log(null, "LOGIN_FAILED", "User", 2, null, Map.of("username", "waiter01", "reason", "Tài khoản đang bị khóa"));

        assertThrows(Exception.class, () -> service.authenticate("khongco", "123456"));
        verifyNoMoreInteractions(audit);
    }

    @Test
    void anonymousSessionHasNoUser() {
        assertNull(service.currentUser(new MockHttpSession()));
    }
}
