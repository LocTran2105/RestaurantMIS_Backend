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
        if (guestCount == null || guestCount < 1 || guestCount > MAX_GUESTS) {
            throw new IllegalArgumentException("Số lượng khách phải từ 1 đến " + MAX_GUESTS + "!");
        }
        if (time.isBefore(LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES).plusHours(1))) {
            throw new IllegalArgumentException("Vui lòng đặt bàn trước ít nhất 1 giờ!");
        }
        if (!RestaurantInfo.isOpenAt(time)) {
            throw new IllegalArgumentException("Nhà hàng không mở cửa vào giờ này! Giờ mở cửa: " + RestaurantInfo.OPENING_HOURS + ".");
        }
        if (note != null && note.length() > 255) {
            throw new IllegalArgumentException("Ghi chú không được dài quá 255 ký tự!");
        }
    }

    /** Kiểm tra thông tin liên hệ; dùng chung cho form đặt bàn và trợ lý AI. */
    public void validateContact(String name, String phone, String email) {
        if (name == null || name.isBlank() || name.length() > 100) {
            throw new IllegalArgumentException("Họ tên không hợp lệ!");
        }
        if (phone == null || !phone.matches("[0-9]{10,11}")) {
            throw new IllegalArgumentException("Số điện thoại phải gồm 10-11 chữ số!");
        }
        if (email == null || email.length() > 100 || !email.matches("[^@\\s]+@[^@\\s]+")) {
            throw new IllegalArgumentException("Email không hợp lệ!");
        }
    }

    /** Khách tự đặt bàn: kiểm tra dữ liệu rồi lưu ở trạng thái chờ xác nhận. */
    public void submitReservation(Reservation reservation) {
        validateContact(reservation.getCustomerName(), reservation.getPhone(), reservation.getEmail());
        validateSlot(reservation.getReservationTime(), reservation.getGuestCount(), reservation.getNote());
        savePendingReservation(reservation);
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

    @Transactional
    public void saveQuickReservation(Integer tableId, Reservation res) {
        DiningTable table = diningTableRepository.findById(tableId).orElseThrow();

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
        // 1. Tìm phiếu đặt bàn đang ở trạng thái CONFIRMED (đang giữ bàn) của bàn này
        Reservation res = reservationRepository.findTopByTable_TableIdAndStatusOrderByCreatedAtDesc(
                tableId, ReservationStatus.CONFIRMED);

        if (res != null) {
            // 2. Chuyển trạng thái phiếu đặt sang CANCELLED
            res.setStatus(ReservationStatus.CANCELLED);
            reservationRepository.save(res);
        }

        // 3. Giải phóng bàn: Chuyển trạng thái bàn về EMPTY (Màu xanh)
        DiningTable table = diningTableRepository.findById(tableId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy bàn để giải phóng!"));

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