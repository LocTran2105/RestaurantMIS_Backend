package com.oose.restaurant_mis.controller;

import com.oose.restaurant_mis.dto.*;
import com.oose.restaurant_mis.entity.PasswordReset;
import com.oose.restaurant_mis.entity.User;
import com.oose.restaurant_mis.service.AuthService;
import com.oose.restaurant_mis.service.PasswordResetService;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** API xác thực cho React. Vẫn dùng HttpSession "loggedInUser" như AuthController. */
@RestController
@RequestMapping("/auth/api")
public class AuthApiController {

    private static final String INVALID_TOKEN = "Link khôi phục không hợp lệ hoặc đã hết hạn.";

    @Autowired private AuthService authService;
    @Autowired private PasswordResetService resetService;

    @Value("${app.frontend-url}")
    private String frontendUrl;

    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request, HttpSession session) {
        try {
            User user = authService.authenticate(request.username(), request.password());
            session.setAttribute("loggedInUser", user);
            return ResponseEntity.ok(UserResponse.of(user));
        } catch (RuntimeException e) {
            throw e; // Lỗi hệ thống (vd: mất kết nối DB), không phải sai tài khoản
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new MessageResponse(e.getMessage()));
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpSession session) {
        session.invalidate();
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(HttpSession session) {
        User user = authService.currentUser(session);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(new MessageResponse("Bạn chưa đăng nhập!"));
        }
        return ResponseEntity.ok(UserResponse.of(user));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<MessageResponse> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        if (!resetService.createAndSendResetToken(request.email(), frontendUrl)) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(new MessageResponse("Không tìm thấy tài khoản nào với email này!"));
        }
        return ResponseEntity.ok(new MessageResponse(
                "Link khôi phục mật khẩu đã được gửi đến email của bạn. Vui lòng kiểm tra hộp thư."));
    }

    @GetMapping("/reset-password/validate")
    public ResponseEntity<?> validateResetToken(@RequestParam String token) {
        if (resetService.validateToken(token) == null) {
            return ResponseEntity.badRequest().body(new MessageResponse(INVALID_TOKEN));
        }
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/reset-password")
    public ResponseEntity<MessageResponse> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        PasswordReset reset = resetService.validateToken(request.token());
        if (reset == null) {
            return ResponseEntity.badRequest().body(new MessageResponse(INVALID_TOKEN));
        }
        try {
            resetService.updatePassword(reset, request.password());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(new MessageResponse(e.getMessage()));
        }
        return ResponseEntity.ok(new MessageResponse(
                "Đổi mật khẩu thành công! Bạn có thể đăng nhập ngay bây giờ."));
    }
}
