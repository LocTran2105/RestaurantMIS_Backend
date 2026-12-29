package com.oose.restaurant_mis.service;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;

/** Thông tin chung của nhà hàng. Phải khớp với chân trang ở PublicLayout.jsx bên frontend. */
public final class RestaurantInfo {
    public static final String NAME = "Foodie";
    public static final String ADDRESS = "Số 01 Võ Văn Ngân, Phường Linh Chiểu, TP. Thủ Đức, TP. Hồ Chí Minh";
    public static final String PHONE = "0392286606";
    public static final String OPENING_HOURS = "Thứ 2 - Thứ 6: 10:00 - 22:00; Thứ 7 - Chủ nhật: 09:00 - 23:00";

    private RestaurantInfo() {}

    public static boolean isOpenAt(LocalDateTime time) {
        boolean weekend = time.getDayOfWeek() == DayOfWeek.SATURDAY || time.getDayOfWeek() == DayOfWeek.SUNDAY;
        LocalTime open = LocalTime.of(weekend ? 9 : 10, 0);
        LocalTime close = LocalTime.of(weekend ? 23 : 22, 0);
        return !time.toLocalTime().isBefore(open) && time.toLocalTime().isBefore(close);
    }
}
