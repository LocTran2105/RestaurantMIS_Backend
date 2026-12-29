package com.oose.restaurant_mis.dto;

import java.util.List;

/**
 * Câu trả lời của trợ lý AI kèm dữ liệu để hiển thị thành thẻ. Tên món và giá luôn lấy từ database.
 * @param mealPlan    thực đơn gợi ý, null nếu không có
 * @param booking     thông tin đặt bàn đã kiểm tra, chờ khách mở form kiểm tra và tự bấm gửi; null nếu không có
 * @param cartChanges thay đổi giỏ hàng để frontend gửi tới /table/api/cart/apply
 */
public record AiChatResponse(String reply, List<Dish> dishes, MealPlan mealPlan, Booking booking,
                             List<CartChange> cartChanges) {

    public record Dish(Integer itemId, String name, Double price, String imageUrl) {}

    public record PlanItem(Integer itemId, String name, Double price, String imageUrl, int quantity) {}

    public record MealPlan(List<PlanItem> items, double total) {}

    public record Booking(String customerName, String phone, String email, String date, String time,
                          int guestCount, String note) {}
}
