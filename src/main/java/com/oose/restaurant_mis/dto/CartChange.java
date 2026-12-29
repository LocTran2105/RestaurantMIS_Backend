package com.oose.restaurant_mis.dto;

/**
 * Một thay đổi giỏ hàng.
 * @param quantityChange số phần thêm (dương) hoặc bớt (âm)
 * @param note           ghi chú mới cho món, null là giữ ghi chú cũ
 */
public record CartChange(Integer itemId, String name, int quantityChange, String note) {
}
