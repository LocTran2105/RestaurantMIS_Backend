package com.oose.restaurant_mis.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
        @NotBlank(message = "Link khôi phục không hợp lệ hoặc đã hết hạn.") String token,
        @NotBlank(message = "Vui lòng nhập mật khẩu mới!")
        @Size(min = 6, message = "Mật khẩu phải có ít nhất 6 ký tự!") String password) {
}
