package com.oose.restaurant_mis.controller;

import com.oose.restaurant_mis.dto.ChangePasswordRequest;
import com.oose.restaurant_mis.dto.MessageResponse;
import com.oose.restaurant_mis.dto.ProfileRequest;
import com.oose.restaurant_mis.entity.User;
import com.oose.restaurant_mis.service.AuthService;
import com.oose.restaurant_mis.service.StaffService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Admin tự xem và sửa thông tin của chính mình. */
@RestController
@RequestMapping("/admin/api/profile")
public class ProfileAdminController {

    @Autowired private StaffService staffService;

    @GetMapping
    public User get(@SessionAttribute(AuthService.SESSION_USER) User me) {
        return staffService.getById(me.getUserId());
    }

    @PostMapping
    public User update(@RequestBody ProfileRequest request, @SessionAttribute(AuthService.SESSION_USER) User me,
                       HttpSession session) {
        User saved = staffService.updateProfile(me, request.fullName(), request.email(), request.phone());
        session.setAttribute(AuthService.SESSION_USER, saved);
        return saved;
    }

    /** Các phiên khác của tài khoản này bị đăng xuất vì mật khẩu trong phiên không còn khớp; phiên hiện tại được giữ. */
    @PostMapping("/password")
    public MessageResponse changePassword(@RequestBody ChangePasswordRequest request,
                                          @SessionAttribute(AuthService.SESSION_USER) User me, HttpSession session) {
        User saved = staffService.changePassword(me, request.currentPassword(), request.newPassword());
        session.setAttribute(AuthService.SESSION_USER, saved);
        return new MessageResponse("Đã đổi mật khẩu.");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<MessageResponse> handleInvalid(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(new MessageResponse(e.getMessage()));
    }
}
