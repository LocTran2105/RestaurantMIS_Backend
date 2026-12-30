package com.oose.restaurant_mis.config;

import com.oose.restaurant_mis.dto.MessageResponse;
import com.oose.restaurant_mis.service.ai.AiException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.time.format.DateTimeParseException;
import java.util.Map;

/** Trả lỗi dữ liệu gửi lên (thiếu, sai kiểu, không đạt @Valid) dưới dạng {"message": "..."}. */
@RestControllerAdvice
public class ApiExceptionHandler {
    /** Tên tham số -> tên hiển thị cho người dùng */
    private static final Map<String, String> LABELS = Map.ofEntries(
            Map.entry("price", "Giá bán"), Map.entry("servingSize", "Số người/phần"), Map.entry("spiceLevel", "Độ cay"),
            Map.entry("category.categoryId", "Loại món"), Map.entry("discountPercent", "Phần trăm giảm"),
            Map.entry("startTime", "Ngày bắt đầu"), Map.entry("endTime", "Ngày kết thúc"),
            Map.entry("capacity", "Sức chứa"), Map.entry("role", "Chức vụ"), Map.entry("quantity", "Số lượng"),
            Map.entry("qtyChange", "Số lượng"), Map.entry("guestCount", "Số lượng khách"),
            Map.entry("customerName", "Tên khách hàng"), Map.entry("phone", "Số điện thoại"), Map.entry("email", "Email"),
            Map.entry("reservationTime", "Thời gian đến"), Map.entry("reservationDate", "Ngày đặt"),
            Map.entry("tableId", "Bàn"), Map.entry("tableCode", "Mã bàn"), Map.entry("orderId", "Mã hóa đơn"),
            Map.entry("itemId", "Món ăn"), Map.entry("discountId", "Mã giảm giá"),
            Map.entry("method", "Phương thức thanh toán"), Map.entry("reason", "Lý do từ chối"));

    @ExceptionHandler(AiException.class)
    public ResponseEntity<MessageResponse> handleAi(AiException e) {
        return ResponseEntity.status(e.getStatus()).body(new MessageResponse(e.getMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<MessageResponse> handleValidation(MethodArgumentNotValidException e) {
        FieldError error = e.getBindingResult().getFieldError();
        if (error == null) return badRequest("Dữ liệu không hợp lệ!");
        // Sai kiểu dữ liệu (ví dụ nhập chữ vào ô số): thông báo mặc định của Spring là tiếng Anh
        return badRequest(error.isBindingFailure() ? invalid(error.getField()) : error.getDefaultMessage());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<MessageResponse> handleWrongType(MethodArgumentTypeMismatchException e) {
        return badRequest(invalid(e.getName()));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<MessageResponse> handleMissing(MissingServletRequestParameterException e) {
        String label = LABELS.get(e.getParameterName());
        return badRequest(label == null ? "Thiếu thông tin bắt buộc!" : label + " không được để trống!");
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MissingServletRequestPartException.class})
    public ResponseEntity<MessageResponse> handleUnreadable(Exception e) {
        return badRequest("Dữ liệu gửi lên không hợp lệ!");
    }

    @ExceptionHandler(DateTimeParseException.class)
    public ResponseEntity<MessageResponse> handleDate(DateTimeParseException e) {
        return badRequest("Ngày không hợp lệ!");
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<MessageResponse> handleTooLarge(MaxUploadSizeExceededException e) {
        return badRequest("Ảnh không được lớn hơn 5MB!");
    }

    private static String invalid(String field) {
        return LABELS.getOrDefault(field, "Dữ liệu") + " không hợp lệ!";
    }

    private static ResponseEntity<MessageResponse> badRequest(String message) {
        return ResponseEntity.badRequest().body(new MessageResponse(message));
    }
}
