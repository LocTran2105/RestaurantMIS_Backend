package com.oose.restaurant_mis.controller;

import com.oose.restaurant_mis.dto.AiChatRequest;
import com.oose.restaurant_mis.dto.AiChatResponse;
import com.oose.restaurant_mis.service.ai.AiAssistantService;
import com.oose.restaurant_mis.service.ai.AiRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Trợ lý AI cho khách hàng, không cần đăng nhập nhân viên. */
@RestController
@RequestMapping("/api/ai")
public class AiChatController {
    private final AiAssistantService assistantService;
    private final AiRateLimiter rateLimiter;

    public AiChatController(AiAssistantService assistantService, AiRateLimiter rateLimiter) {
        this.assistantService = assistantService;
        this.rateLimiter = rateLimiter;
    }

    @PostMapping("/chat")
    public AiChatResponse chat(@Valid @RequestBody AiChatRequest body, HttpServletRequest request) {
        // Kiểm tra IP trước khi tạo session, để spam không làm đầy bảng SPRING_SESSION
        rateLimiter.checkIp(request.getRemoteAddr());
        HttpSession session = request.getSession();
        rateLimiter.checkSession(session.getId());
        return assistantService.chat(body.context(), body.message(), session);
    }

    @PostMapping("/reset")
    public ResponseEntity<Void> reset(@RequestParam AiChatRequest.Context context, HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) assistantService.reset(context, session);
        return ResponseEntity.noContent().build();
    }
}
