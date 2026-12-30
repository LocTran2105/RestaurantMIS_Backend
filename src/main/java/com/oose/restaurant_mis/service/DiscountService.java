package com.oose.restaurant_mis.service;

import com.oose.restaurant_mis.entity.Discount;
import com.oose.restaurant_mis.entity.User;
import com.oose.restaurant_mis.repository.DiscountRepository;
import jakarta.transaction.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Service
public class DiscountService {
    private static final int MAX_YEARS_AHEAD = 10;
    @Autowired private DiscountRepository discountRepository;
    @Autowired private AuditService auditService;
    public Page<Discount> getDiscountsPage(int page, int size) {
        return discountRepository.findAll(PageRequest.of(page, size));
    }

    public Page<Discount> searchDiscounts(String keyword, LocalDate startDate, LocalDate endDate, Boolean isActive, int page, int size) {
        LocalDateTime start = (startDate != null) ? startDate.atStartOfDay() : null;
        LocalDateTime end = (endDate != null) ? endDate.atTime(LocalTime.MAX) : null;
        return discountRepository.searchDiscounts(keyword, start, end, isActive, PageRequest.of(page, size));
    }

    public Discount getById(Integer id) {
        return discountRepository.findById(id).orElse(new Discount());
    }

    private void validate(Discount discount) {
        boolean isNew = discount.getDiscountId() == null;
        if (!isNew && !discountRepository.existsById(discount.getDiscountId())) {
            throw new IllegalArgumentException("Chương trình giảm giá này không còn tồn tại!");
        }
        discount.setName(InputValidator.requireText(discount.getName(), "Tên chương trình", 100));
        InputValidator.requireRange(discount.getDiscountPercent(), "Phần trăm giảm", 1, 100);
        discount.setDescription(InputValidator.optionalText(discount.getDescription(), "Điều kiện áp dụng", 255));

        LocalDateTime start = discount.getStartTime();
        LocalDateTime end = discount.getEndTime();
        if (start == null || end == null) {
            throw new IllegalArgumentException("Vui lòng chọn ngày bắt đầu và ngày kết thúc!");
        }
        if (!end.isAfter(start)) throw new IllegalArgumentException("Ngày kết thúc phải sau ngày bắt đầu!");
        LocalDateTime now = LocalDateTime.now();
        if (end.isAfter(now.plusYears(MAX_YEARS_AHEAD))) {
            throw new IllegalArgumentException("Ngày kết thúc không được quá " + MAX_YEARS_AHEAD + " năm kể từ hôm nay!");
        }
        // Form điền sẵn giờ hiện tại nên phải trừ hao thời gian nhập. Chương trình đã chạy thì vẫn sửa được
        if (isNew && start.isBefore(now.minusMinutes(15))) {
            throw new IllegalArgumentException("Ngày bắt đầu không được nằm trong quá khứ!");
        }
    }

    /** @throws IllegalArgumentException kèm thông báo hiển thị được cho người dùng */
    @Transactional
    public void save(Discount discount, User admin) {
        validate(discount);
        Object oldValue = null;
        String action = "CREATE";

        // Kiểm tra nếu là cập nhật
        if (discount.getDiscountId() != null) {
            // Lấy dữ liệu cũ từ DB trước khi lưu đè
            oldValue = auditService.snapshot(discountRepository.findById(discount.getDiscountId()).orElse(null));
            action = "UPDATE";
        }

        // Thực hiện lưu
        Discount newValue = discountRepository.save(discount);

        // Ghi vào nhật ký hệ thống
        auditService.log(
                admin,
                action,
                "Discount",
                newValue.getDiscountId(),
                oldValue,
                newValue
        );
    }
    @Transactional
    public void delete(Integer id, User admin) {
        // Lấy dữ liệu trước khi xóa để lưu log (biết đã xóa cái gì)
        Discount oldValue = discountRepository.findById(id).orElse(null);

        discountRepository.deleteById(id);

        // Ghi log hành động xóa
        auditService.log(
                admin,
                "DELETE",
                "Discount",
                id,
                oldValue,
                null // newValue là null vì đối tượng đã bị xóa
        );
    }}