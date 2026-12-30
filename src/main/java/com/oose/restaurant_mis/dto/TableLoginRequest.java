package com.oose.restaurant_mis.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record TableLoginRequest(
        @NotBlank(message = "Vui lòng nhập tên của bạn!")
        @Size(max = 100, message = "Tên không được dài quá 100 ký tự!") String customerName,
        @NotBlank(message = "Vui lòng nhập mã bàn!") String tableCode,
        @NotNull(message = "Vui lòng nhập mã hóa đơn!") Integer orderId) {
}
