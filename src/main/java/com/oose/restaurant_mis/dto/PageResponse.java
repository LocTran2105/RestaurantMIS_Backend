package com.oose.restaurant_mis.dto;

import org.springframework.data.domain.Page;

import java.util.List;

/** Cấu trúc JSON ổn định cho dữ liệu phân trang, thay cho việc trả thẳng PageImpl của Spring Data. */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    public static <T> PageResponse<T> of(Page<T> page) {
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
