package com.oose.restaurant_mis.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record TableLoginRequest(
        @NotBlank(message = "Vui lòng nhập tên của bạn!") String customerName,
        @NotBlank(message = "Vui lòng nhập mã bàn!") String tableCode,
        @NotNull(message = "Vui lòng nhập mã hóa đơn!") Integer orderId) {
}
