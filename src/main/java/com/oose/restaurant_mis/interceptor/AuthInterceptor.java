package com.oose.restaurant_mis.interceptor;

import java.io.IOException;
import com.oose.restaurant_mis.entity.User;
import com.oose.restaurant_mis.enums.RoleType; // Thêm import RoleType
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import com.oose.restaurant_mis.service.AuthService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class AuthInterceptor implements HandlerInterceptor {

    @Autowired private AuthService authService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        HttpSession session = request.getSession();
        User user = authService.currentUser(session);

        // 1. Kiểm tra nếu chưa đăng nhập, hoặc tài khoản vừa bị khóa
        if (user == null) {
            deny(request, response, HttpServletResponse.SC_UNAUTHORIZED, "Phiên đăng nhập đã hết hạn!", "/auth/login");
            return false;
        }

        // 2. Kiểm tra quyền truy cập (Role-based Authorization)
        String uri = request.getRequestURI();
        RoleType role = user.getRole(); // Lấy trực tiếp Enum RoleType

        // Kiểm tra quyền Admin
        if (uri.startsWith("/admin") && role != RoleType.ADMIN) {
            deny(request, response, HttpServletResponse.SC_FORBIDDEN, "Bạn không có quyền truy cập!", "/auth/login?error=access_denied");
            return false;
        }

        // Kiểm tra quyền Phục vụ
        if (uri.startsWith("/waiter") && role != RoleType.WAITER) {
            deny(request, response, HttpServletResponse.SC_FORBIDDEN, "Bạn không có quyền truy cập!", "/auth/login?error=access_denied");
            return false;
        }

        // (Bổ sung thêm) Kiểm tra quyền Đầu bếp nếu URL bắt đầu bằng /chef
        if (uri.startsWith("/chef") && role != RoleType.CHEF) {
            deny(request, response, HttpServletResponse.SC_FORBIDDEN, "Bạn không có quyền truy cập!", "/auth/login?error=access_denied");
            return false;
        }

        return true; // Cho phép đi tiếp nếu mọi thứ ổn
    }

    // React gửi "Accept: application/json" nên nhận 401/403 dạng JSON; trang Thymeleaf cũ vẫn được redirect như trước
    private void deny(HttpServletRequest request, HttpServletResponse response,
                      int status, String message, String redirectUrl) throws IOException {
        String accept = request.getHeader("Accept");
        if (accept != null && accept.contains("application/json")) {
            response.setStatus(status);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"message\":\"" + message + "\"}");
            return;
        }
        response.sendRedirect(redirectUrl);
    }
}
