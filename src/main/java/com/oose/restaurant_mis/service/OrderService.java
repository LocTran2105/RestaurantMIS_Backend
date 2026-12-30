package com.oose.restaurant_mis.service;

import com.oose.restaurant_mis.controller.CustomerOrderController.CartItemDto;
import com.oose.restaurant_mis.entity.*;
import com.oose.restaurant_mis.enums.*;
import com.oose.restaurant_mis.repository.*;
import jakarta.transaction.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class OrderService {
    public static final int MAX_QUANTITY = 99;
    private static final int MAX_NOTE_LENGTH = 255; // order_details.note
    @Autowired private OrderRepository orderRepository;
    @Autowired private OrderDetailRepository detailRepository;
    @Autowired private MenuItemRepository itemRepository;
    @Autowired private DiningTableRepository tableRepository;
    @Autowired private DiscountRepository discountRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private ReservationRepository reservationRepository;
    @Autowired private org.springframework.messaging.simp.SimpMessagingTemplate messagingTemplate;
    @Autowired private PaymentRepository paymentRepository;

    public Page<Order> getOrdersPage(int page, int size) {
        return orderRepository.findAll(PageRequest.of(page, size, Sort.by("createdAt").descending()));
    }

    public Order getById(Integer id) {
        return orderRepository.findById(id).orElse(new Order());
    }

    public void save(Order order) {
        if (order.getOrderId() == null) {
            order.setCreatedAt(LocalDateTime.now());
        }
        orderRepository.save(order);
    }

    @Transactional
    public void delete(Integer id) {
        List<OrderDetail> details = detailRepository.findByOrder_OrderId(id);
        if (details != null && !details.isEmpty()) {
            detailRepository.deleteAll(details);
        }
        orderRepository.deleteById(id);
    }

    /** Khách gửi cả giỏ hàng: một món không hợp lệ thì không món nào được thêm, để gửi lại không bị trùng. */
    @Transactional
    public void addItemsToOrder(Integer orderId, Map<Integer, CartItemDto> cart) {
        cart.forEach((itemId, line) -> addItemToOrder(orderId, itemId, line.getQuantity(), line.getNote()));
    }

    @Transactional
    public void addItemToOrder(Integer orderId, Integer itemId, Integer quantity) {
        addItemToOrder(orderId, itemId, quantity, null);
    }

    @Transactional
    public void addItemToOrder(Integer orderId, Integer itemId, Integer quantity, String note) {
        InputValidator.requireRange(quantity, "Số lượng mỗi lần thêm", 1, MAX_QUANTITY);

        Order order = getOpenOrder(orderId);

        if (order.getCustomerName() == null || order.getCustomerName().trim().isEmpty()) {
            throw new RuntimeException("Bạn không thể thêm món nếu chưa mở menu cho khách.");
        }

        MenuItem item = itemRepository.findById(itemId)
                .orElseThrow(() -> new RuntimeException("Món ăn này không có trong thực đơn!"));
        if (!Boolean.TRUE.equals(item.getIsAvailable())) {
            throw new RuntimeException("Món " + item.getName() + " hiện đang tạm hết hàng!");
        }

        // 🔥 FIX Ở ĐÂY
        OrderDetail detail = detailRepository
                .findFirstByOrder_OrderIdAndMenuItem_ItemIdAndServedStatus(
                        orderId, itemId, ServedStatus.PENDING
                );
        String mergedNote = detail == null ? note : joinNotes(detail.getNote(), note);
        if (mergedNote != null && mergedNote.length() > MAX_NOTE_LENGTH) detail = null; // Ghi chú gộp quá dài thì tách dòng

        if (detail != null) {
            // 👉 Gộp món chưa làm
            detail.setQuantity(detail.getQuantity() + quantity);

            detail.setNote(mergedNote);
        } else {
            // 👉 Tạo dòng mới nếu đã SERVED hoặc chưa có
            detail = new OrderDetail();
            detail.setOrder(order);
            detail.setMenuItem(item);
            detail.setQuantity(quantity);
            detail.setUnitPrice(item.getPrice());
            detail.setNote(note);
            detail.setServedStatus(ServedStatus.PENDING);
        }

        detailRepository.save(detail);
        recalculateTotal(orderId);
    }

    private static String joinNotes(String current, String added) {
        if (added == null || added.isBlank()) return current;
        return current == null || current.isBlank() ? added : current + "; " + added;
    }

    @Transactional
    public void removeItemFromOrder(Integer detailId, Integer quantityToRemove) {
        OrderDetail detail = detailRepository.findById(detailId).orElseThrow(() -> new RuntimeException("Không tìm thấy món!"));
        Order order = detail.getOrder();

        getOpenOrder(order.getOrderId()); // Hóa đơn đã đóng thì không được sửa

        // CHẶN HỦY MÓN ĐÃ PHỤC VỤ
        if (detail.getServedStatus() == ServedStatus.SERVED) {
            throw new RuntimeException("Món này đã được bếp nấu xong và phục vụ, không thể hủy!");
        }

        // Không truyền số lượng nghĩa là hủy cả dòng món
        if (quantityToRemove != null) {
            InputValidator.requireRange(quantityToRemove, "Số lượng hủy", 1, detail.getQuantity());
        }
        if (quantityToRemove != null && quantityToRemove < detail.getQuantity()) {
            detail.setQuantity(detail.getQuantity() - quantityToRemove);
            detailRepository.save(detail);
        } else {
            detailRepository.delete(detail);
        }

        recalculateTotal(order.getOrderId());
    }

    public void recalculateTotal(Integer orderId) {
        Order order = orderRepository.findById(orderId).get();
        List<OrderDetail> details = detailRepository.findByOrder_OrderId(orderId);

        double total = details.stream()
                .mapToDouble(d -> d.getUnitPrice() * d.getQuantity())
                .sum();

        if (total > InputValidator.MAX_MONEY) {
            throw new RuntimeException("Tổng tiền hóa đơn không được vượt quá 99.999.999đ!");
        }
        order.setTotalAmount(total);

        // Mã đã được kiểm tra lúc áp dụng, nên vẫn giữ nếu sau đó hết hạn trong khi khách còn ngồi
        if (order.getDiscount() != null) {
            double pct = order.getDiscount().getDiscountPercent();
            order.setFinalAmount(total * (1 - pct/100));
        } else {
            order.setFinalAmount(total);
        }
        orderRepository.save(order);
    }

    @Transactional
    public void createOrderFromTable(Integer tableId) {
        DiningTable table = tableRepository.findById(tableId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy bàn!"));
        if (findActiveOrderByTable(tableId) != null) {
            throw new RuntimeException("Bàn này đang có hóa đơn mở!");
        }

        Reservation activeRes = reservationRepository
                .findTopByTable_TableIdAndStatusOrderByCreatedAtDesc(tableId, ReservationStatus.CONFIRMED);

        Order order = new Order();
        order.setTable(table);
        order.setCreatedAt(LocalDateTime.now());
        order.setStatus(OrderStatus.OPEN);
        order.setTotalAmount(0.0);
        order.setFinalAmount(0.0);

        if (activeRes != null) {
            activeRes.setStatus(ReservationStatus.DONE);
            reservationRepository.save(activeRes);
            order.setCustomerName(activeRes.getCustomerName());
        }

        orderRepository.save(order);

        table.setStatus(TableStatus.OCCUPIED);
        tableRepository.save(table);
    }

    public Order findActiveOrderByTable(Integer tableId) {
        return orderRepository.findFirstByTable_TableIdAndStatusInOrderByCreatedAtDesc(
                tableId,
                List.of(OrderStatus.OPEN, OrderStatus.PENDING_PAYMENT)
        );
    }

    public List<OrderDetail> getOrderDetails(Integer orderId) {
        return detailRepository.findByOrder_OrderId(orderId);
    }

    /** Admin chọn mã giảm giá và thanh toán trong một lần. */
    @Transactional
    public void payOrder(Integer orderId, Integer discountId, String methodStr, Integer staffId) {
        applyDiscountToOrder(orderId, discountId);
        payOrder(orderId, methodStr, staffId);
    }

    @Transactional
    public void payOrder(Integer orderId, String methodStr, Integer staffId) {
        Order order = getOpenOrder(orderId);

        // Xét tổng tiền món: mã giảm 100% vẫn thanh toán được với số tiền 0đ
        if (order.getTotalAmount() == null || order.getTotalAmount() <= 0) {
            throw new RuntimeException("Không có khoản tiền cần thanh toán! Nếu khách không dùng bữa, vui lòng Hủy hóa đơn.");
        }

        List<OrderDetail> details = detailRepository.findByOrder_OrderId(orderId);
        boolean hasUnservedItems = details.stream()
                .anyMatch(d -> d.getServedStatus() != ServedStatus.SERVED);

        if (hasUnservedItems) {
            throw new RuntimeException("Không thể thanh toán! Hóa đơn này vẫn còn món chưa được Đầu bếp phục vụ xong.");
        }
        // [CODE MỚI]: Tìm User và lưu vào order.staff
        User staff = userRepository.findById(staffId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy nhân viên!"));
        order.setStaff(staff);
        order.setStatus(OrderStatus.PAID);
        order.setClosedAt(LocalDateTime.now());
        orderRepository.save(order);

        if (order.getTable() != null) {
            DiningTable table = order.getTable();
            table.setStatus(TableStatus.EMPTY);
            tableRepository.save(table);
        }

        Payment payment = new Payment();
        payment.setOrder(order);
        payment.setAmountPaid(order.getFinalAmount());

        try {
            PaymentMethod method = PaymentMethod.valueOf(methodStr);
            payment.setPaymentMethod(method);
        } catch (IllegalArgumentException e) {
            throw new RuntimeException("Phương thức thanh toán không hợp lệ: " + methodStr);
        }

        if (PaymentMethod.TRANSFER.name().equals(methodStr)) {
            payment.setTransactionCode("TRX" + System.currentTimeMillis());
        }

        paymentRepository.save(payment);
        sendAfterCommit("/topic/order/" + orderId, "PAID_SUCCESS");
    }

    private Order getOpenOrder(Integer orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy đơn hàng"));
        if (order.getStatus() != OrderStatus.OPEN && order.getStatus() != OrderStatus.PENDING_PAYMENT) {
            throw new RuntimeException("Hóa đơn này đã thanh toán hoặc đã hủy!");
        }
        return order;
    }

    public Order getOrderById(Integer orderId) {
        return orderRepository.findById(orderId).orElse(null);
    }

    /** Nội dung hóa đơn tại thời điểm gọi, kèm danh sách món, để ghi vào nhật ký hệ thống. */
    public Map<String, Object> auditView(Integer orderId) {
        Order order = orderRepository.findById(orderId).orElse(null);
        if (order == null) return null;

        Discount discount = order.getDiscount();
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("table", order.getTable().getTableName());
        view.put("customerName", order.getCustomerName());
        view.put("status", order.getStatus());
        view.put("items", detailRepository.findByOrder_OrderId(orderId).stream()
                .map(d -> d.getMenuItem().getName() + " × " + d.getQuantity()).toList());
        view.put("totalAmount", order.getTotalAmount());
        view.put("discount", discount == null ? null : discount.getName() + " (" + discount.getDiscountPercent() + "%)");
        view.put("finalAmount", order.getFinalAmount());
        return view;
    }

    @Transactional
    public void applyDiscountToOrder(Integer orderId, Integer discountId) {
        Order order = getOpenOrder(orderId);

        if (discountId == null || discountId <= 0) {
            order.setDiscount(null);
        } else if (order.getDiscount() == null || !discountId.equals(order.getDiscount().getDiscountId())) {
            Discount discount = discountRepository.findById(discountId)
                    .orElseThrow(() -> new RuntimeException("Mã giảm giá không tồn tại"));
            if (!discount.isUsableAt(LocalDateTime.now())) {
                throw new RuntimeException("Mã giảm giá \"" + discount.getName() + "\" đã hết hạn, chưa đến ngày áp dụng hoặc đang tắt!");
            }
            order.setDiscount(discount);
        }

        orderRepository.save(order);
        recalculateTotal(orderId);
    }

    public List<OrderDetail> getKitchenOrders() {
        List<OrderDetail> details = detailRepository.findByServedStatusInOrderByOrderDetailIdAsc(
                List.of(ServedStatus.PENDING, ServedStatus.COOKING)
        );
        return details.stream().filter(d -> d.getOrder() != null).toList();
    }

    @Transactional
    public void updateItemStatus(Integer detailId, ServedStatus newStatus) {
        OrderDetail detail = detailRepository.findById(detailId)
                .orElseThrow(() -> new RuntimeException("Không tìm thấy món ăn"));
        getOpenOrder(detail.getOrder().getOrderId()); // Hóa đơn đã đóng thì không được sửa

        detail.setServedStatus(newStatus);
        detailRepository.save(detail);

        sendAfterCommit("/topic/order/" + detail.getOrder().getOrderId(), "ITEM_STATUS_UPDATED");
    }

    /** Client tải lại dữ liệu ngay khi nhận thông báo, nên chỉ gửi khi transaction đã commit. */
    private void sendAfterCommit(String topic, String message) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                messagingTemplate.convertAndSend(topic, message);
            }
        });
    }

    public Page<Order> searchOrders(String keyword, OrderStatus status, java.time.LocalDate date, int page, int size) {
        LocalDateTime startOfDay = (date != null) ? date.atStartOfDay() : null;
        LocalDateTime endOfDay = (date != null) ? date.atTime(java.time.LocalTime.MAX) : null;

        PageRequest pageRequest = PageRequest.of(page, size, Sort.by("createdAt").descending());
        return orderRepository.searchOrders(keyword, status, startOfDay, endOfDay, pageRequest);
    }
    @Transactional
    public void cancelOrder(Integer orderId, Integer staffId) {
        Order order = getOpenOrder(orderId);

        List<OrderDetail> details = detailRepository.findByOrder_OrderId(orderId);
        if (details != null && !details.isEmpty()) {
            throw new RuntimeException("Không thể hủy hóa đơn đang có món. Vui lòng xóa hết các món trước khi hủy!");
        }

        // [CẬP NHẬT]: Lưu người hủy hóa đơn
        if (staffId != null) {
            User staff = userRepository.findById(staffId).orElse(null);
            if (staff != null) {
                order.setStaff(staff);
            }
        }

        order.setStatus(OrderStatus.CANCELLED);
        order.setClosedAt(LocalDateTime.now());
        orderRepository.save(order);

        if (order.getTable() != null) {
            DiningTable table = order.getTable();
            table.setStatus(TableStatus.EMPTY);
            tableRepository.save(table);
        }
    }
}