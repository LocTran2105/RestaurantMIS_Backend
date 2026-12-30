package com.oose.restaurant_mis.controller;

import com.oose.restaurant_mis.entity.DiningTable;
import com.oose.restaurant_mis.entity.Order;
import com.oose.restaurant_mis.enums.OrderStatus;
import com.oose.restaurant_mis.enums.TableStatus;
import com.oose.restaurant_mis.service.OrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.hamcrest.Matchers.containsStringIgnoringCase;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class CustomerOrderControllerTests {
    @Mock private OrderService orderService;
    @InjectMocks private CustomerOrderController controller;
    private final MockHttpSession session = new MockHttpSession();
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
        Order order = new Order();
        order.setOrderId(105);
        order.setStatus(OrderStatus.OPEN);
        order.setTable(new DiningTable(1, "Bàn 1", "B101", 2, TableStatus.OCCUPIED, null));
        order.setCustomerName("Nguyen Van A");
        when(orderService.getOrderById(105)).thenReturn(order);
    }

    private ResultActions login(String name) throws Exception {
        return mvc.perform(post("/table/api/login").session(session).contentType(MediaType.APPLICATION_JSON)
                .content("{\"customerName\":\"" + name + "\",\"tableCode\":\"B101\",\"orderId\":105}"));
    }

    @Test
    void wrongNameIsRejectedWithoutRevealingTheRealOne() throws Exception {
        login("Nguyen Van B").andExpect(status().isBadRequest())
                .andExpect(content().string(not(containsStringIgnoringCase("Van A"))));
        assertNull(session.getAttribute("customerOrderId"));

        // Trang cũ dùng chung thông báo
        mvc.perform(post("/table/login").session(session)
                        .param("customerName", "Nguyen Van B").param("tableCode", "B101").param("orderId", "105"))
                .andExpect(model().attribute("error", not(containsStringIgnoringCase("Van A"))));
        assertNull(session.getAttribute("customerOrderId"));
    }

    @Test
    void rightNameIgnoresCaseAndSpaces() throws Exception {
        login("nguyen  van a").andExpect(status().isOk());
        assertEquals(105, session.getAttribute("customerOrderId"));
    }
}
