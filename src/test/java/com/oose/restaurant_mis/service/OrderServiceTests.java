package com.oose.restaurant_mis.service;

import com.oose.restaurant_mis.entity.*;
import com.oose.restaurant_mis.enums.*;
import com.oose.restaurant_mis.repository.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OrderServiceTests {
    private static final int VALID = 1, EXPIRED = 2, UPCOMING = 3, DISABLED = 4, FREE = 5;

    @Mock private OrderRepository orders;
    @Mock private OrderDetailRepository details;
    @Mock private MenuItemRepository items;
    @Mock private DiningTableRepository tables;
    @Mock private DiscountRepository discounts;
    @Mock private UserRepository users;
    @Mock private ReservationRepository reservations;
    @Mock private SimpMessagingTemplate messaging;
    @Mock private PaymentRepository payments;
    @InjectMocks private OrderService service;

    private final Order order = new Order();
    private final OrderDetail detail = new OrderDetail();

    private static Discount discount(int id, int percent, int startDays, int endDays, boolean active) {
        LocalDateTime now = LocalDateTime.now();
        return new Discount(id, "Mã " + id, percent, now.plusDays(startDays), now.plusDays(endDays), active);
    }

    @BeforeEach
    void setUp() {
        TransactionSynchronizationManager.initSynchronization();
        DiningTable table = new DiningTable();
        table.setStatus(TableStatus.OCCUPIED);
        order.setOrderId(10);
        order.setTable(table);
        order.setStatus(OrderStatus.OPEN);
        order.setTotalAmount(200000.0);
        order.setFinalAmount(200000.0);
        detail.setOrder(order);
        detail.setQuantity(2);
        detail.setUnitPrice(100000.0);
        detail.setServedStatus(ServedStatus.SERVED);

        when(orders.findById(10)).thenReturn(Optional.of(order));
        when(details.findByOrder_OrderId(10)).thenReturn(List.of(detail));
        when(users.findById(1)).thenReturn(Optional.of(new User()));
        for (Discount d : List.of(discount(VALID, 10, -1, 1, true), discount(EXPIRED, 20, -5, -1, true),
                discount(UPCOMING, 30, 1, 5, true), discount(DISABLED, 40, -1, 1, false), discount(FREE, 100, -1, 1, true))) {
            when(discounts.findById(d.getDiscountId())).thenReturn(Optional.of(d));
        }
    }

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clearSynchronization();
    }

    private Payment savedPayment() {
        ArgumentCaptor<Payment> saved = ArgumentCaptor.forClass(Payment.class);
        verify(payments).save(saved.capture());
        return saved.getValue();
    }

    @Test
    void adminPaymentIsRecordedWithDiscountAndMethod() {
        service.payOrder(10, VALID, "TRANSFER", 1);

        Payment payment = savedPayment();
        assertSame(order, payment.getOrder());
        assertEquals(180000.0, payment.getAmountPaid());
        assertEquals(PaymentMethod.TRANSFER, payment.getPaymentMethod());
        assertNotNull(payment.getTransactionCode());
        assertEquals(OrderStatus.PAID, order.getStatus());
        assertEquals(TableStatus.EMPTY, order.getTable().getStatus());
    }

    @Test
    void onlyDiscountsInEffectCanBeApplied() {
        service.applyDiscountToOrder(10, VALID);
        assertEquals(180000.0, order.getFinalAmount());

        for (int id : List.of(EXPIRED, UPCOMING, DISABLED)) {
            assertThrows(RuntimeException.class, () -> service.applyDiscountToOrder(10, id));
            assertThrows(RuntimeException.class, () -> service.payOrder(10, id, "CASH", 1));
        }
        assertEquals(VALID, order.getDiscount().getDiscountId());
        assertEquals(OrderStatus.OPEN, order.getStatus());
        verify(payments, never()).save(any());

        service.applyDiscountToOrder(10, null);
        assertNull(order.getDiscount());
        assertEquals(200000.0, order.getFinalAmount());
    }

    @Test
    void discountAppliedInTimeIsKeptAfterItExpires() {
        order.setDiscount(discount(EXPIRED, 20, -5, -1, true));
        service.payOrder(10, EXPIRED, "CASH", 1);
        assertEquals(160000.0, savedPayment().getAmountPaid());
    }

    @Test
    void closedOrdersCannotBePaidOrDiscounted() {
        for (OrderStatus closed : List.of(OrderStatus.PAID, OrderStatus.CANCELLED)) {
            order.setStatus(closed);
            assertThrows(RuntimeException.class, () -> service.payOrder(10, null, "CASH", 1));
            assertThrows(RuntimeException.class, () -> service.payOrder(10, "CASH", 1));
            assertThrows(RuntimeException.class, () -> service.applyDiscountToOrder(10, VALID));
            assertEquals(closed, order.getStatus());
        }
        verify(payments, never()).save(any());
    }

    @Test
    void unservedOrEmptyOrdersCannotBePaidButFullDiscountCan() {
        detail.setServedStatus(ServedStatus.COOKING);
        assertThrows(RuntimeException.class, () -> service.payOrder(10, null, "CASH", 1));
        detail.setServedStatus(ServedStatus.SERVED);
        detail.setQuantity(0);
        assertThrows(RuntimeException.class, () -> service.payOrder(10, null, "CASH", 1));
        verify(payments, never()).save(any());

        detail.setQuantity(2);
        service.payOrder(10, FREE, "CASH", 1);
        assertEquals(0.0, savedPayment().getAmountPaid());
    }
}
