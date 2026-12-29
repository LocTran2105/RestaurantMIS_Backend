package com.oose.restaurant_mis.service;

import com.oose.restaurant_mis.entity.MenuItem;
import com.oose.restaurant_mis.entity.Order;
import com.oose.restaurant_mis.enums.OrderStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CartServiceTests {
    private final OrderService orderService = mock(OrderService.class);
    private final MenuItemService menuItemService = mock(MenuItemService.class);
    private final CartService cartService = new CartService(orderService, menuItemService);
    private final MockHttpSession session = new MockHttpSession();
    private final Order order = new Order();

    @BeforeEach
    void setUp() {
        order.setStatus(OrderStatus.OPEN);
        when(orderService.getOrderById(1)).thenReturn(order);
        when(menuItemService.getById(1)).thenReturn(new MenuItem(1, null, "Phở", 50000.0, null, true, null));
        when(menuItemService.getById(2)).thenReturn(new MenuItem(2, null, "Bún", 50000.0, null, false, null));
        when(menuItemService.getById(999)).thenReturn(new MenuItem());
        session.setAttribute("customerOrderId", 1);
    }

    @Test
    void addsRemovesAndNotes() {
        assertEquals("success", cartService.changeQuantity(session, 1, 2));
        cartService.setNote(session, 1, "ít hành");
        assertEquals(2, cartService.getItems(session).get(1).getQuantity());
        assertEquals("ít hành", cartService.getItems(session).get(1).getNote());
        assertEquals("success", cartService.changeQuantity(session, 1, -5));
        assertTrue(cartService.getItems(session).isEmpty());
    }

    @Test
    void rejectsInvalidItemsAndQuantities() {
        assertNotEquals("success", cartService.changeQuantity(session, 999, 1));
        assertNotEquals("success", cartService.changeQuantity(session, 2, 1));
        assertNotEquals("success", cartService.changeQuantity(session, 1, Integer.MAX_VALUE));
        assertTrue(cartService.getItems(session).isEmpty());
    }

    @Test
    void rejectsWhenOrderIsClosedOrWaitingForPayment() {
        order.setStatus(OrderStatus.PENDING_PAYMENT);
        assertNotEquals("success", cartService.changeQuantity(session, 1, 1));
        order.setStatus(OrderStatus.PAID);
        assertNotEquals("success", cartService.changeQuantity(session, 1, 1));
        assertNull(session.getAttribute("customerOrderId"));
    }
}
