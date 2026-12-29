package com.oose.restaurant_mis.dto;

import com.oose.restaurant_mis.entity.Reservation;

import java.time.LocalDateTime;

/** Dữ liệu một lượt đặt bàn cần cho email, chụp lại trước khi chuyển sang luồng gửi thư chạy ngầm. */
public record ReservationEmail(Integer code, String toEmail, String customerName, LocalDateTime time,
                               Integer guestCount, String tableName, String note) {

    public static ReservationEmail of(Reservation r) {
        return new ReservationEmail(r.getReservationId(), r.getEmail(), r.getCustomerName(), r.getReservationTime(),
                r.getGuestCount(), r.getTable() == null ? null : r.getTable().getTableName(), r.getNote());
    }
}
