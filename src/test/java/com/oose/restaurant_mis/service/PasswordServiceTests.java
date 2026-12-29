package com.oose.restaurant_mis.service;

import com.oose.restaurant_mis.entity.User;
import com.oose.restaurant_mis.enums.RoleType;
import com.oose.restaurant_mis.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PasswordServiceTests {
    private final PasswordService service = new PasswordService();

    @Test
    void hashesAndMatches() {
        String hash = service.encode("mật khẩu 1");
        assertTrue(service.isHashed(hash));
        assertNotEquals(hash, service.encode("mật khẩu 1"));
        assertTrue(service.matches("mật khẩu 1", hash));
        assertFalse(service.matches("mật khẩu 2", hash));
        assertFalse(service.matches(null, hash));
        assertFalse(service.matches(hash, hash), "Có được chuỗi băm cũng không đăng nhập được");
        assertFalse(service.matches("123456", "123456"), "Không chấp nhận mật khẩu chưa băm");
    }

    @Test
    void rejectsTooShortOrTooLong() {
        for (String bad : new String[]{null, "", "12345", "       ", "x".repeat(73), "ậ".repeat(30)}) {
            assertThrows(IllegalArgumentException.class, () -> service.encode(bad));
        }
        service.encode("x".repeat(72));
    }

    @Test
    void migrationHashesOnlyPlainPasswords() {
        String hash = service.encode("654321");
        User plain = new User(1, RoleType.ADMIN, "a", "123", "A", "a@foodie.test", null, true, null);
        User hashed = new User(2, RoleType.CHEF, "b", hash, "B", "b@foodie.test", null, true, null);
        UserRepository users = mock(UserRepository.class);
        when(users.findAll()).thenReturn(List.of(plain, hashed));

        PasswordMigration migration = new PasswordMigration(users, service);
        migration.afterSingletonsInstantiated();
        assertTrue(service.matches("123", plain.getPassword()));
        assertEquals(hash, hashed.getPassword());
        verify(users).saveAll(List.of(plain));

        migration.afterSingletonsInstantiated();
        verify(users, times(1)).saveAll(any());
    }
}
