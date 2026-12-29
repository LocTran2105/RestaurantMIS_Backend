package com.oose.restaurant_mis.dto;

public record ChangePasswordRequest(String currentPassword, String newPassword) {
}
