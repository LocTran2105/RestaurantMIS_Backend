package com.oose.restaurant_mis.service;

import com.oose.restaurant_mis.entity.*;
import com.oose.restaurant_mis.enums.ReservationStatus;
import com.oose.restaurant_mis.enums.TableStatus;
import com.oose.restaurant_mis.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.Optional;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Dữ liệu sai phải bị chặn ở backend, kể cả khi người gọi bỏ qua kiểm tra của trình duyệt. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class InputValidationTests {
    @Mock private CategoryRepository categories;
    @Mock private MenuItemRepository dishes;
    @Mock private DiningTableRepository tables;
    @Mock private DiscountRepository discounts;
    @Mock private ReservationRepository reservations;
    @Mock private AuditService audit;
    @InjectMocks private CategoryService categoryService;
    @InjectMocks private MenuItemService dishService;
    @InjectMocks private DiningTableService tableService;
    @InjectMocks private DiscountService discountService;
    @InjectMocks private ReservationService reservationService;

    private final LocalDateTime now = LocalDateTime.now();
    private final LocalDateTime openTime = LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.MONDAY)).atTime(12, 0);
    private final DiningTable emptyTable = new DiningTable(1, "Bàn 1", "B1", 4, TableStatus.EMPTY, null);

    @BeforeEach
    void setUp() {
        when(categories.existsById(1)).thenReturn(true);
        when(discounts.existsById(1)).thenReturn(true);
        when(discounts.save(any())).thenAnswer(call -> call.getArgument(0));
        when(tables.findById(1)).thenReturn(Optional.of(emptyTable));
    }

    private static void assertInvalid(Runnable action) {
        String message = assertThrows(IllegalArgumentException.class, action::run).getMessage();
        assertTrue(message.endsWith("!") || message.endsWith(".") || message.contains("ten@gmail.com"), message);
    }

    // ---- Email, số điện thoại

    @ParameterizedTest
    @ValueSource(strings = {"an@gmail.com", " an.nguyen+1@mail.hcmute.edu.vn ", "a_b-c%d@x-y.vn", "A1@B2.COM"})
    void acceptsEmails(String email) {
        assertEquals(email.trim(), InputValidator.requireEmail(email));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "an", "an@", "@gmail.com", "an@gmail", "an@gmail.", "an@.com", "an@gmail..com", "a..b@gmail.com",
            ".an@gmail.com", "an.@gmail.com", "an@@gmail.com", "an nguyen@gmail.com", "an@gmail.c", "an@-x.com", "an@gmail.com,b@gmail.com"})
    void rejectsEmails(String email) {
        assertInvalid(() -> InputValidator.requireEmail(email));
    }

    @Test
    void rejectsLongEmailQuickly() {
        assertInvalid(() -> InputValidator.requireEmail("a".repeat(95) + "@x.com"));
        assertTimeoutPreemptively(java.time.Duration.ofSeconds(1),
                () -> assertInvalid(() -> InputValidator.requireEmail("a@" + "a-".repeat(48))));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "090000020", "090000020123", "1900000201", "09000002a1", "+84900000201", "0900 000 201", "-900000201"})
    void rejectsPhones(String phone) {
        assertInvalid(() -> InputValidator.requirePhone(phone));
    }

    @Test
    void acceptsPhones() {
        assertEquals("0900000201", InputValidator.requirePhone(" 0900000201 "));
        assertEquals("02838968641", InputValidator.requirePhone("02838968641"));
    }

    // ---- Loại món, món ăn, bàn

    @Test
    void categoryNeedsName() {
        for (String name : new String[]{null, "", "   ", "x".repeat(101)}) {
            assertInvalid(() -> categoryService.save(new Category(null, name, 0, true)));
        }
        assertInvalid(() -> categoryService.save(new Category(null, "Lẩu", -1, true)));
        assertInvalid(() -> categoryService.save(new Category(99, "Lẩu", 0, true)));
        verify(categories, never()).save(any());

        Category category = new Category(1, "  Lẩu ", null, true);
        categoryService.save(category);
        assertEquals("Lẩu", category.getName());
        assertEquals(0, category.getDisplayOrder());
    }

    private void assertInvalidDish(Consumer<MenuItem> change) {
        MenuItem dish = new MenuItem(null, new Category(1, "Lẩu", 0, true), "Lẩu Thái", 200000.0, null, true, null);
        dishService.validate(dish);
        change.accept(dish);
        assertInvalid(() -> dishService.save(dish));
    }

    @Test
    void dishRules() {
        for (Double price : new Double[]{null, -1.0, 0.0, 0.5, 1000.5, 100_000_000.0, Double.NaN, Double.POSITIVE_INFINITY}) {
            assertInvalidDish(d -> d.setPrice(price));
        }
        assertInvalidDish(d -> d.setName(" "));
        assertInvalidDish(d -> d.setName("x".repeat(151)));
        assertInvalidDish(d -> d.setCategory(null));
        assertInvalidDish(d -> d.setCategory(new Category(99, null, 0, true)));
        assertInvalidDish(d -> d.setSpiceLevel(4));
        assertInvalidDish(d -> d.setServingSize(0));
        assertInvalidDish(d -> d.setIngredients("x".repeat(501)));
        assertInvalidDish(d -> d.setAllergens("x".repeat(256)));
        assertInvalidDish(d -> d.setItemId(99));
        verify(dishes, never()).save(any());
    }

    @Test
    void tableRules() {
        for (Integer capacity : new Integer[]{null, -4, 0, 101}) {
            assertInvalid(() -> tableService.validate(new DiningTable(null, "Bàn 9", "B9", capacity, null, null)));
        }
        assertInvalid(() -> tableService.validate(new DiningTable(null, " ", "B9", 4, null, null)));
        assertInvalid(() -> tableService.validate(new DiningTable(null, "Bàn 9", "", 4, null, null)));
        assertInvalid(() -> tableService.validate(new DiningTable(null, "Bàn 9", "x".repeat(11), 4, null, null)));
        assertInvalid(() -> tableService.validate(new DiningTable(99, "Bàn 9", "B9", 4, null, null)));
        when(tables.existsByTableName("Bàn 1")).thenReturn(true);
        assertInvalid(() -> tableService.validate(new DiningTable(null, "Bàn 1", "B9", 4, null, null)));
        tableService.validate(new DiningTable(null, " Bàn 9 ", " B9 ", 4, null, null));
    }

    // ---- Giảm giá

    private Discount discount(Integer id, Integer percent, LocalDateTime start, LocalDateTime end) {
        return new Discount(id, "Tết", percent, start, end, true);
    }

    @Test
    void discountRules() {
        for (Integer percent : new Integer[]{null, -10, 0, 101}) {
            assertInvalid(() -> discountService.save(discount(null, percent, now, now.plusDays(1)), null));
        }
        assertInvalid(() -> discountService.save(discount(null, 10, now.plusDays(2), now.plusDays(1)), null));
        assertInvalid(() -> discountService.save(discount(null, 10, now.plusDays(1), now.plusDays(1)), null));
        assertInvalid(() -> discountService.save(discount(null, 10, null, now.plusDays(1)), null));
        assertInvalid(() -> discountService.save(discount(null, 10, now, null), null));
        assertInvalid(() -> discountService.save(discount(null, 10, now, now.plusYears(11)), null));
        assertInvalid(() -> discountService.save(discount(null, 10, now.minusDays(1), now.plusDays(1)), null));
        Discount unnamed = discount(null, 10, now, now.plusDays(1));
        unnamed.setName(" ");
        assertInvalid(() -> discountService.save(unnamed, null));
        verify(discounts, never()).save(any());

        discountService.save(discount(null, 1, now, now.plusDays(1)), null);
        discountService.save(discount(1, 100, now.minusDays(5), now.plusDays(1)), null); // đang chạy vẫn sửa được
        verify(discounts, times(2)).save(any());
    }

    // ---- Phục vụ đặt bàn

    private Reservation booking() {
        return new Reservation(77, null, " An ", "0900000201", "", 4, openTime, " ", null, null);
    }

    private void assertInvalidBooking(Consumer<Reservation> change) {
        Reservation booking = booking();
        change.accept(booking);
        assertInvalid(() -> reservationService.saveQuickReservation(1, booking));
    }

    @Test
    void quickReservationRules() {
        assertInvalidBooking(b -> b.setCustomerName(" "));
        assertInvalidBooking(b -> b.setPhone("abc"));
        assertInvalidBooking(b -> b.setEmail("an@gmail"));
        assertInvalidBooking(b -> b.setGuestCount(-2));
        assertInvalidBooking(b -> b.setGuestCount(51));
        assertInvalidBooking(b -> b.setReservationTime(null));
        assertInvalidBooking(b -> b.setReservationTime(openTime.minusYears(1)));
        assertInvalidBooking(b -> b.setReservationTime(openTime.plusYears(2)));
        assertInvalidBooking(b -> b.setReservationTime(openTime.withHour(3)));
        assertInvalidBooking(b -> b.setNote("x".repeat(256)));
        assertInvalid(() -> reservationService.saveQuickReservation(99, booking()));
        verify(reservations, never()).save(any());

        Reservation valid = booking();
        reservationService.saveQuickReservation(1, valid);
        assertNull(valid.getReservationId(), "không được ghi đè phiếu có sẵn");
        assertEquals("An", valid.getCustomerName());
        assertNull(valid.getEmail());
        assertNotNull(valid.getCreatedAt());
        assertEquals(ReservationStatus.CONFIRMED, valid.getStatus());
        assertEquals(TableStatus.RESERVED, emptyTable.getStatus());
        assertInvalid(() -> reservationService.saveQuickReservation(1, booking())); // bàn đã có người đặt
    }

    @Test
    void onlyReservedTablesCanBeReleased() {
        emptyTable.setStatus(TableStatus.OCCUPIED);
        assertThrows(RuntimeException.class, () -> reservationService.cancelReservationByTable(1));
        assertEquals(TableStatus.OCCUPIED, emptyTable.getStatus());
    }
}
