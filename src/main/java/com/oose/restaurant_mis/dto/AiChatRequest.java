package com.oose.restaurant_mis.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AiChatRequest(
        @NotNull(message = "Thiếu ngữ cảnh trò chuyện!") Context context,
        @NotBlank(message = "Vui lòng nhập câu hỏi!")
        @Size(max = 500, message = "Câu hỏi không được dài quá 500 ký tự!") String message) {

    /** WEB: khách xem trang chủ, đặt bàn. TABLE: khách đã đăng nhập bàn, gọi món. */
    public enum Context { WEB, TABLE }
}
