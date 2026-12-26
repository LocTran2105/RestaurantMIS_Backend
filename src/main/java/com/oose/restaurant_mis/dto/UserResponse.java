package com.oose.restaurant_mis.dto;

import com.oose.restaurant_mis.entity.User;
import com.oose.restaurant_mis.enums.RoleType;

/** Thông tin người đang đăng nhập, không bao gồm mật khẩu. */
public record UserResponse(Integer userId, String username, String fullName, RoleType role) {

    public static UserResponse of(User user) {
        return new UserResponse(user.getUserId(), user.getUsername(), user.getFullName(), user.getRole());
    }
}
