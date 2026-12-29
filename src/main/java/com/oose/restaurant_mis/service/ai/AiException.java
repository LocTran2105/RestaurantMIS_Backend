package com.oose.restaurant_mis.service.ai;

import org.springframework.http.HttpStatus;

/** Trợ lý AI không trả lời được; message hiển thị được cho khách. */
public class AiException extends RuntimeException {
    private final HttpStatus status;

    public AiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() { return status; }
}
