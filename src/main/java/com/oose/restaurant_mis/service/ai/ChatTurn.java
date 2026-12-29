package com.oose.restaurant_mis.service.ai;

import com.oose.restaurant_mis.controller.CustomerOrderController.CartItemDto;
import com.oose.restaurant_mis.dto.AiChatResponse;
import com.oose.restaurant_mis.dto.CartChange;
import com.oose.restaurant_mis.entity.MenuItem;
import com.oose.restaurant_mis.entity.Order;
import com.oose.restaurant_mis.entity.OrderDetail;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Dữ liệu của một lượt hỏi: những gì khách được thấy (final) và kết quả các công cụ AI đã gọi. */
class ChatTurn {
    /** Món thuộc danh mục đang hoạt động, theo itemId */
    final Map<Integer, MenuItem> menu;
    /** Hóa đơn của bàn, null khi khách chưa đăng nhập bàn */
    final Order order;
    final List<OrderDetail> orderDetails;
    final Map<Integer, CartItemDto> cart;

    /** Mọi điều khách đã tự gõ trong cuộc trò chuyện, để đối chiếu thông tin liên hệ AI đưa ra */
    String customerText = "";
    /** Nhóm chất khách đã báo dị ứng */
    Set<String> allergies = Set.of();

    List<AiChatResponse.Dish> dishes = List.of();
    AiChatResponse.MealPlan mealPlan;
    AiChatResponse.Booking booking;
    final Map<Integer, CartChange> cartChanges = new LinkedHashMap<>();

    ChatTurn(Map<Integer, MenuItem> menu, Order order, List<OrderDetail> orderDetails, Map<Integer, CartItemDto> cart) {
        this.menu = menu;
        this.order = order;
        this.orderDetails = orderDetails;
        this.cart = cart;
    }

    Set<String> conflicts(MenuItem item) { return AllergyGuard.conflicts(item, allergies); }

    boolean atTable() { return order != null; }

    boolean hasResult() {
        return !dishes.isEmpty() || mealPlan != null || booking != null || !cartChanges.isEmpty();
    }

    AiChatResponse toResponse(String reply) {
        // Thực đơn đã có đủ món và giá nên không lặp lại thẻ món
        return new AiChatResponse(reply, mealPlan == null ? dishes : List.of(), mealPlan, booking, new ArrayList<>(cartChanges.values()));
    }
}
