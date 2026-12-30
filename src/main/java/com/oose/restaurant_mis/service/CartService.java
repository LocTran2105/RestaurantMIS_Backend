package com.oose.restaurant_mis.service;

import com.oose.restaurant_mis.controller.CustomerOrderController.CartItemDto;
import com.oose.restaurant_mis.entity.MenuItem;
import com.oose.restaurant_mis.entity.Order;
import com.oose.restaurant_mis.enums.OrderStatus;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

/** Phiên bàn và giỏ hàng của khách, lưu trong session. */
@Service
public class CartService {
    public static final int MAX_QUANTITY = OrderService.MAX_QUANTITY;
    public static final int MAX_NOTE_LENGTH = 200;

    private final OrderService orderService;
    private final MenuItemService menuItemService;

    public CartService(OrderService orderService, MenuItemService menuItemService) {
        this.orderService = orderService;
        this.menuItemService = menuItemService;
    }

    /** Hóa đơn đang mở của khách trong session; hóa đơn đã đóng thì xóa phiên bàn và trả null. */
    public Order findCurrentOrder(HttpSession session) {
        Integer orderId = (Integer) session.getAttribute("customerOrderId");
        if (orderId == null) return null;
        Order order = orderService.getOrderById(orderId);
        if (order == null || (order.getStatus() != OrderStatus.OPEN && order.getStatus() != OrderStatus.PENDING_PAYMENT)) {
            clearTableSession(session);
            return null;
        }
        return order;
    }

    public void clearTableSession(HttpSession session) {
        session.removeAttribute("customerOrderId");
        session.removeAttribute("customerName");
        session.removeAttribute("customerTableId");
        session.removeAttribute("cart");
    }

    @SuppressWarnings("unchecked")
    public Map<Integer, CartItemDto> getItems(HttpSession session) {
        Map<Integer, CartItemDto> cart = (Map<Integer, CartItemDto>) session.getAttribute("cart");
        return cart != null ? cart : new HashMap<>();
    }

    /** @return "success" hoặc thông báo lỗi cho khách */
    public String changeQuantity(HttpSession session, Integer itemId, int quantityChange) {
        Order order = findCurrentOrder(session);
        if (order == null) return "Vui lòng đăng nhập bàn để tiếp tục!";
        if (order.getStatus() == OrderStatus.PENDING_PAYMENT) return "Lỗi: Đã yêu cầu thanh toán, không thể thêm món!";

        if (itemId == null) return "Món ăn này không có trong thực đơn!";
        if (quantityChange > 0) {
            // getById trả về món rỗng (itemId null) khi không tìm thấy
            MenuItem item = menuItemService.getById(itemId);
            if (item.getItemId() == null) return "Món ăn này không có trong thực đơn!";
            if (!Boolean.TRUE.equals(item.getIsAvailable())) {
                return "Món ăn này hiện đang tạm hết hàng, mong bạn thông cảm!";
            }
        }

        Map<Integer, CartItemDto> cart = getItems(session);
        CartItemDto cartItem = cart.getOrDefault(itemId, new CartItemDto(0));
        long quantity = (long) cartItem.getQuantity() + quantityChange;
        if (quantity > MAX_QUANTITY) return "Mỗi món chỉ được gọi tối đa " + MAX_QUANTITY + " phần một lượt!";

        if (quantity <= 0) {
            cart.remove(itemId);
        } else {
            cartItem.setQuantity((int) quantity);
            cart.put(itemId, cartItem);
        }
        session.setAttribute("cart", cart);
        return "success";
    }

    public void setNote(HttpSession session, Integer itemId, String note) {
        Map<Integer, CartItemDto> cart = getItems(session);
        CartItemDto item = cart.get(itemId);
        if (item == null) return;
        item.setNote(note.length() > MAX_NOTE_LENGTH ? note.substring(0, MAX_NOTE_LENGTH) : note);
        session.setAttribute("cart", cart);
    }
}
