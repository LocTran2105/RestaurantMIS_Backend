package com.oose.restaurant_mis.controller;

import com.oose.restaurant_mis.dto.MessageResponse;
import com.oose.restaurant_mis.dto.PageResponse;
import com.oose.restaurant_mis.dto.ReservationEmail;
import com.oose.restaurant_mis.entity.DiningTable;
import com.oose.restaurant_mis.entity.Reservation;
import com.oose.restaurant_mis.entity.User;
import com.oose.restaurant_mis.enums.ReservationStatus;
import com.oose.restaurant_mis.enums.TableStatus;
import com.oose.restaurant_mis.service.AuditService;
import com.oose.restaurant_mis.service.AuthService;
import com.oose.restaurant_mis.service.DiningTableService;
import com.oose.restaurant_mis.service.EmailService;
import com.oose.restaurant_mis.service.InputValidator;
import com.oose.restaurant_mis.service.ReservationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@Controller
@RequestMapping("/admin/api/reservations")
public class ReservationAdminController {

    @Autowired private ReservationService reservationService;
    @Autowired private EmailService emailService;
    @Autowired private AuditService auditService;
    @Autowired private DiningTableService tableService;
    @Autowired private SimpMessagingTemplate messagingTemplate;

    @GetMapping
    @ResponseBody
    public PageResponse<Reservation> list(@RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "10") int size,
                                          @RequestParam(required = false) String keyword,
                                          @RequestParam(required = false) String date) {
        LocalDate searchDate = (date != null && !date.trim().isEmpty()) ? LocalDate.parse(date) : null;
        return PageResponse.of(reservationService.searchReservations(keyword, searchDate, page, size));
    }

    @GetMapping("/content")
    public String getContent(@RequestParam(defaultValue = "0") int page,
                             @RequestParam(defaultValue = "10") int size,
                             @RequestParam(required = false) String keyword,
                             @RequestParam(required = false) String date,
                             Model model) {

        LocalDate searchDate = (date != null && !date.trim().isEmpty()) ? LocalDate.parse(date) : null;
        Page<Reservation> reservationPage = reservationService.searchReservations(keyword, searchDate, page, size);

        model.addAttribute("reservationPage", reservationPage);
        model.addAttribute("currentPage", page);
        model.addAttribute("keyword", keyword);
        model.addAttribute("searchDate", date);
        model.addAttribute("tables", tableService.getTablesPage(0, 1000).getContent());

        return "admin/reservations :: content";
    }

    @PostMapping("/accept")
    @ResponseBody
    public ResponseEntity<?> accept(@RequestParam Integer reservationId, @RequestParam Integer tableId,
                                    @SessionAttribute(AuthService.SESSION_USER) User admin) {
        Reservation reservation = findPending(reservationId);
        DiningTable table = tableService.getById(tableId);
        if (table.getTableId() == null) return ResponseEntity.badRequest().body("Bàn này không còn tồn tại!");
        if (table.getStatus() != TableStatus.EMPTY) {
            return ResponseEntity.badRequest().body("⚠️ Bàn này vừa được nhân viên mở hoặc gán cho khách khác! Vui lòng chọn bàn khác.");
        }

        Object before = auditService.snapshot(reservation);
        reservation.setTable(table);
        reservation.setStatus(ReservationStatus.CONFIRMED);
        reservationService.save(reservation);

        table.setStatus(TableStatus.RESERVED);
        tableService.save(table);

        auditService.log(admin, "ACCEPT", "Reservation", reservationId, before, reservation);
        emailService.sendConfirmationEmail(ReservationEmail.of(reservation));

        messagingTemplate.convertAndSend("/topic/tables", "UPDATE_TABLE_MAP");
        messagingTemplate.convertAndSend("/topic/tables", "RESERVATION_CONFIRMED|" + table.getTableName());
        messagingTemplate.convertAndSend("/topic/admin", "RESERVATION_UPDATED");
        return ResponseEntity.ok("success");
    }

    @PostMapping("/reject")
    @ResponseBody
    public String reject(@RequestParam Integer reservationId, @RequestParam String reason,
                         @SessionAttribute(AuthService.SESSION_USER) User admin) {
        reason = InputValidator.requireText(reason, "Lý do từ chối", 500);
        Reservation reservation = findPending(reservationId);
        Object before = auditService.snapshot(reservation);
        reservation.setStatus(ReservationStatus.CANCELLED);
        reservationService.save(reservation);

        auditService.log(admin, "REJECT", "Reservation", reservationId, before,
                auditService.snapshot(reservation).put("reason", reason));
        emailService.sendRejectionEmail(ReservationEmail.of(reservation), reason);
        messagingTemplate.convertAndSend("/topic/admin", "RESERVATION_UPDATED");
        return "success";
    }

    /** Hai admin có thể cùng mở một đơn: đơn đã được xử lý thì không duyệt hay từ chối lần nữa. */
    private Reservation findPending(Integer reservationId) {
        Reservation reservation = reservationService.findById(reservationId);
        if (reservation.getStatus() != ReservationStatus.PENDING) {
            throw new IllegalArgumentException("Yêu cầu đặt bàn này đã được xử lý trước đó!");
        }
        return reservation;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseBody
    public ResponseEntity<MessageResponse> handleInvalid(IllegalArgumentException e) {
        return ResponseEntity.badRequest().body(new MessageResponse(e.getMessage()));
    }

    @GetMapping("/count-pending")
    @ResponseBody
    public long getPendingCount() {
        return reservationService.countPendingReservations();
    }
}