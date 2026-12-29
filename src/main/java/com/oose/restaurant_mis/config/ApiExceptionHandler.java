package com.oose.restaurant_mis.config;

import com.oose.restaurant_mis.dto.MessageResponse;
import com.oose.restaurant_mis.service.ai.AiException;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Trả lỗi validation của các request JSON (@Valid @RequestBody) dưới dạng {"message": "..."}. */
@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(AiException.class)
    public ResponseEntity<MessageResponse> handleAi(AiException e) {
        return ResponseEntity.status(e.getStatus()).body(new MessageResponse(e.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<MessageResponse> handleValidation(MethodArgumentNotValidException e) {
        FieldError error = e.getBindingResult().getFieldError();
        String message = error != null ? error.getDefaultMessage() : "Dữ liệu không hợp lệ!";
        return ResponseEntity.badRequest().body(new MessageResponse(message));
    }
}
