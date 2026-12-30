package com.oose.restaurant_mis.service;

import com.oose.restaurant_mis.entity.DiningTable;
import com.oose.restaurant_mis.entity.Reservation;
import com.oose.restaurant_mis.enums.ReservationSource;
import com.oose.restaurant_mis.enums.ReservationStatus;
import com.oose.restaurant_mis.enums.TableStatus;
import com.oose.restaurant_mis.repository.DiningTableRepository;
import com.oose.restaurant_mis.repository.ReservationRepository;
import jakarta.transaction.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class ReservationService {

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private DiningTableRepository diningTableRepository;

    public static final int MAX_GUESTS = 50;

    /**
     * Kiểm tra thời gian, số khách và ghi chú; dùng chung cho form đặt bàn và trợ lý AI.
     * @throws IllegalArgumentException kèm thông báo hiển thị được cho khách
     */
    public void validateSlot(LocalDateTime time, Integer guestCount, String note) {
        InputValidator.requireRange(guestCount, "Số lượng khách", 1, MAX_GUESTS);
        if (time.isBefore(LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES).plusHours(1))) {
            throw new IllegalArgumentException("Vui lòng đặt bàn trước ít nhất 1 giờ!");
        }
        validateServiceTime(time);
        InputValidator.optionalText(note, "Ghi chú", 255);
    }

    private static void validateServiceTime(LocalDateTime time) {
        if (time.isAfter(LocalDateTime.now().plusYears(1))) {
            throw new IllegalArgumentException("Chỉ nhận đặt bàn trong vòng 1 năm tới!");
        }
        if (!RestaurantInfo.isOpenAt(time)) {
            throw new IllegalArgumentException("Nhà hàng không mở cửa vào giờ này! Giờ mở cửa: " + RestaurantInfo.OPENING_HOURS + ".");
        }
    }

    /** Kiểm tra thông tin liên hệ; dùng chung cho form đặt bàn và trợ lý AI. */
    public void validateContact(String name, String phone, String email) {
        InputValidator.requireText(name, "Họ tên", 100);
        InputValidator.requirePhone(phone);
        InputValidator.requireEmail(email);
    }

    /** Khách tự đặt bàn: kiểm tra dữ liệu rồi lưu ở trạng thái chờ xác nhận. */
    public void submitReservation(Reservation reservation) {
        validateContact(reservation.getCustomerName(), reservation.getPhone(), reservation.getEmail());
        validateSlot(reservation.getReservationTime(), reservation.getGuestCount(), reservation.getNote());
        trimTexts(reservation);
        savePendingReservation(reservation);
    }

    private static void trimTexts(Reservation reservation) {
        reservation.setCustomerName(reservation.getCustomerName().trim());
        reservation.setPhone(reservation.getPhone().trim());
        reservation.setEmail(InputValidator.optionalText(reservation.getEmail(), "Email", 100));
        reservation.setNote(InputValidator.optionalText(reservation.getNote(), "Ghi chú", 255));
    }

    // NEW
    @Transactional
    public void savePendingReservation(Reservation reservation) {
        reservation.setCreatedAt(LocalDateTime.now());
        reservation.setStatus(ReservationStatus.PENDING);
        // Bỏ logic set status của bàn ăn đi, table_id hiện tại đang null
        reservationRepository.save(reservation);
    }

    public List<Reservation> getAll() {
        return reservationRepository.findAllByOrderByCreatedAtDesc();
    }

    // Lấy thông tin đặt bàn theo ID
    public Reservation findById(Integer id) {
        return reservationRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy mã đặt bàn: " + id));
    }

    // Lưu cập nhật Reservation
    @Transactional
    public void save(Reservation reservation) {
        reservationRepository.save(reservation);
    }
    // Lấy thông tin đặt bàn hiện tại của một bàn ăn cụ thể
    public Reservation findActiveReservationByTable(Integer tableId) {
        return reservationRepository.findFirstByTable_TableIdAndStatusOrderByReservationTimeDesc(tableId, ReservationStatus.CONFIRMED);
    }

    /**
     * Phục vụ giữ bàn cho khách gọi điện hoặc đến trực tiếp: không cần báo trước 1 giờ và không bắt buộc có email.
     * @throws IllegalArgumentException kèm thông báo hiển thị được cho người dùng
     */
    @Transactional
    public void saveQuickReservation(Integer tableId, Reservation res) {
        InputValidator.requireText(res.getCustomerName(), "Tên khách hàng", 100);
        InputValidator.requirePhone(res.getPhone());
        if (res.getEmail() != null && !res.getEmail().isBlank()) InputValidator.requireEmail(res.getEmail());
        InputValidator.requireRange(res.getGuestCount(), "Số lượng khách", 1, MAX_GUESTS);
        if (res.getReservationTime() == null) throw new IllegalArgumentException("Vui lòng chọn thời gian đến!");
        // Form điền sẵn giờ hiện tại nên phải trừ hao thời gian nhập
        if (res.getReservationTime().isBefore(LocalDateTime.now().minusMinutes(15))) {
            throw new IllegalArgumentException("Thời gian đến không được nằm trong quá khứ!");
        }
        validateServiceTime(res.getReservationTime());
        trimTexts(res);

        DiningTable table = diningTableRepository.findById(tableId)
                .orElseThrow(() -> new IllegalArgumentException("Bàn này không còn tồn tại!"));
        if (table.getStatus() != TableStatus.EMPTY) {
            throw new IllegalArgumentException("Bàn này đang có khách hoặc đã được đặt trước! Vui lòng chọn bàn khác.");
        }
        res.setReservationId(null); // Luôn tạo phiếu mới, không cho ghi đè phiếu có sẵn
        res.setCreatedAt(LocalDateTime.now());

        res.setStatus(ReservationStatus.CONFIRMED);
        res.setSource(ReservationSource.STAFF);
        res.setTable(table);
        reservationRepository.save(res);

        table.setStatus(TableStatus.RESERVED);
        diningTableRepository.save(table);
    }

    /** Trả về phiếu vừa hủy, hoặc null nếu bàn không có phiếu nào đang giữ. */
    @Transactional
    public Reservation cancelReservationByTable(Integer tableId) {
        DiningTable table = diningTableRepository.findById(tableId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy bàn để giải phóng!"));
        if (table.getStatus() != TableStatus.RESERVED) {
            throw new RuntimeException("Bàn này không có lượt đặt nào đang giữ!");
        }

        // 1. Tìm phiếu đặt bàn đang ở trạng thái CONFIRMED (đang giữ bàn) của bàn này
        Reservation res = reservationRepository.findTopByTable_TableIdAndStatusOrderByCreatedAtDesc(
                tableId, ReservationStatus.CONFIRMED);

        if (res != null) {
            // 2. Chuyển trạng thái phiếu đặt sang CANCELLED
            res.setStatus(ReservationStatus.CANCELLED);
            reservationRepository.save(res);
        }

        // 3. Giải phóng bàn: Chuyển trạng thái bàn về EMPTY (Màu xanh)
        table.setStatus(TableStatus.EMPTY);
        diningTableRepository.save(table);
        return res;
    }

    public Page<Reservation> searchReservations(String keyword, LocalDate date, int page, int size) {
        LocalDateTime startOfDay = (date != null) ? date.atStartOfDay() : null;
        LocalDateTime endOfDay = (date != null) ? date.atTime(LocalTime.MAX) : null;

        // Sắp xếp các đơn mới nhất lên đầu tiên
        PageRequest pageRequest = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return reservationRepository.searchReservations(keyword, startOfDay, endOfDay, pageRequest);
    }
    public long countPendingReservations() {
        return reservationRepository.countByStatus(ReservationStatus.PENDING);
    }
}