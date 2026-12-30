package com.oose.restaurant_mis.controller;

import com.oose.restaurant_mis.enums.ServedStatus;
import com.oose.restaurant_mis.dto.CartChange;
import com.oose.restaurant_mis.dto.TableLoginRequest;
import com.oose.restaurant_mis.dto.MessageResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.http.HttpStatus;
import jakarta.validation.Valid;
import java.util.ArrayList;
import com.oose.restaurant_mis.entity.Order;
import com.oose.restaurant_mis.entity.MenuItem;
import com.oose.restaurant_mis.entity.OrderDetail;
import com.oose.restaurant_mis.enums.OrderStatus;
import com.oose.restaurant_mis.repository.OrderDetailRepository;
import com.oose.restaurant_mis.service.CartService;
import com.oose.restaurant_mis.service.CategoryService;
import com.oose.restaurant_mis.service.DiningTableService;
import com.oose.restaurant_mis.service.InputValidator;
import com.oose.restaurant_mis.service.MenuItemService;
import com.oose.restaurant_mis.service.OrderService;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.io.Serializable;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/table")
public class CustomerOrderController {
    private static final int MAX_CART_CHANGES = 50;
    @Autowired private org.springframework.messaging.simp.SimpMessagingTemplate messagingTemplate;
    @Autowired private OrderService orderService;
    @Autowired private MenuItemService menuItemService;
    @Autowired private CategoryService categoryService;
    @Autowired private CartService cartService;

    public static class CartItemDto implements Serializable {
        private static final long serialVersionUID = 1L;
        private int quantity;
        private String note;

        public CartItemDto(int quantity) {
            this.quantity = quantity;
            this.note = "";
        }
        public int getQuantity() { return quantity; }
        public void setQuantity(int quantity) { this.quantity = quantity; }
        public String getNote() { return note; }
        public void setNote(String note) { this.note = note; }
    }
    @GetMapping("/login")
    public String showLoginForm(HttpSession session) {
        if (session.getAttribute("customerOrderId") != null) return "redirect:/table/menu";
        return "customer/table-login";
    }

    @PostMapping("/login")
    public String processLogin(@RequestParam String customerName, @RequestParam String tableCode, @RequestParam Integer orderId, HttpSession session, Model model) {
        try {
            Order order = loginTable(customerName, tableCode, orderId, session);
            if (order.getStatus().name().equals("PENDING_PAYMENT")) {
                return "redirect:/table/bill";
            }

            return "redirect:/table/menu";
        } catch (TableLoginException e) {
            model.addAttribute("error", e.getMessage());
            return "customer/table-login";
        } catch (Exception e) {
            model.addAttribute("error", "Có lỗi xảy ra, kiểm tra lại thông tin!");
            return "customer/table-login";
        }
    }

    private static class TableLoginException extends RuntimeException {
        TableLoginException(String message) { super(message); }
    }

    // Kiểm tra thông tin khách nhập và lưu vào session. Dùng chung cho trang cũ và API React.
    private Order loginTable(String customerName, String tableCode, Integer orderId, HttpSession session) {
        Order order = orderService.getOrderById(orderId);
        if (order == null || (!order.getStatus().name().equals("OPEN") && !order.getStatus().name().equals("PENDING_PAYMENT"))) {
            throw new TableLoginException("Mã hóa đơn không tồn tại hoặc đã được thanh toán!");
        }
        if (order.getTable() == null || !order.getTable().getTableCode().equalsIgnoreCase(tableCode.trim())) {
            throw new TableLoginException("Mã bàn không chính xác!");
        }

        String inputName;
        try {
            inputName = InputValidator.requireText(customerName, "Tên của bạn", 100);
        } catch (IllegalArgumentException e) {
            throw new TableLoginException(e.getMessage());
        }
        //Xóa sạch toàn bộ khoảng trắng và đưa về in thường để so sánh tuyệt đối
        String existingName = order.getCustomerName() != null ? order.getCustomerName().trim() : "";

        if (!existingName.isEmpty()) {
            String normalizedInput = inputName.replaceAll("\\s+", "").toLowerCase();
            String normalizedExisting = existingName.replaceAll("\\s+", "").toLowerCase();

            if (!normalizedExisting.equals(normalizedInput)) {
                // Tên khách đóng vai trò như mật khẩu của bàn: tuyệt đối không đưa tên đúng vào thông báo
                throw new TableLoginException("Tên không khớp với khách của bàn này! Vui lòng nhập đúng tên đã đặt bàn, hoặc hỏi nhân viên phục vụ.");
            }
        } else {
            order.setCustomerName(inputName);
            orderService.save(order);
        }

        session.setAttribute("customerOrderId", order.getOrderId());
        session.setAttribute("customerName", inputName);
        session.setAttribute("customerTableId", order.getTable().getTableId());
        return order;
    }

    // ===================== API JSON CHO REACT =====================

    @PostMapping("/api/login")
    @ResponseBody
    public ResponseEntity<?> apiLogin(@Valid @RequestBody TableLoginRequest request, HttpSession session) {
        try {
            Order order = loginTable(request.customerName(), request.tableCode(), request.orderId(), session);
            return ResponseEntity.ok(orderSummary(order));
        } catch (TableLoginException e) {
            return ResponseEntity.badRequest().body(new MessageResponse(e.getMessage()));
        }
    }

    @PostMapping("/api/logout")
    @ResponseBody
    public ResponseEntity<Void> apiLogout(HttpSession session) {
        cartService.clearTableSession(session);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/session")
    @ResponseBody
    public ResponseEntity<?> apiSession(HttpSession session) {
        Order order = cartService.findCurrentOrder(session);
        return order == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(orderSummary(order));
    }

    @GetMapping("/api/cart")
    @ResponseBody
    public ResponseEntity<?> apiCart(HttpSession session) {
        if (cartService.findCurrentOrder(session) == null) return noTableSession();

        Map<Integer, CartItemDto> sessionCart = (Map<Integer, CartItemDto>) session.getAttribute("cart");
        List<Map<String, Object>> items = new ArrayList<>();
        double total = 0;
        int count = 0;
        if (sessionCart != null) {
            for (Map.Entry<Integer, CartItemDto> entry : sessionCart.entrySet()) {
                MenuItem item = menuItemService.getById(entry.getKey());
                if (item.getItemId() == null) continue; // Món đã bị xóa khỏi thực đơn
                CartItemDto cartItem = entry.getValue();
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("itemId", item.getItemId());
                map.put("name", item.getName());
                map.put("price", item.getPrice());
                map.put("quantity", cartItem.getQuantity());
                map.put("note", cartItem.getNote());
                items.add(map);
                total += item.getPrice() * cartItem.getQuantity();
                count += cartItem.getQuantity();
            }
        }
        return ResponseEntity.ok(Map.of("items", items, "total", total, "count", count));
    }

    @GetMapping("/api/bill")
    @ResponseBody
    public ResponseEntity<?> apiBill(HttpSession session) {
        Order order = cartService.findCurrentOrder(session);
        if (order == null) return noTableSession();

        List<OrderDetail> details = orderService.getOrderDetails(order.getOrderId());
        Map<String, Object> bill = orderSummary(order);
        bill.put("totalAmount", order.getTotalAmount());
        bill.put("allServed", !details.isEmpty() && details.stream()
                .allMatch(d -> d.getServedStatus() == ServedStatus.SERVED));
        bill.put("items", details.stream().map(d -> {
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("orderDetailId", d.getOrderDetailId());
            map.put("name", d.getMenuItem().getName());
            map.put("unitPrice", d.getUnitPrice());
            map.put("quantity", d.getQuantity());
            map.put("note", d.getNote());
            map.put("servedStatus", d.getServedStatus());
            return map;
        }).toList());
        return ResponseEntity.ok(bill);
    }

    // Chỉ trả những gì khách cần thấy, không trả cả entity Order (có thông tin nhân viên)
    private Map<String, Object> orderSummary(Order order) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("orderId", order.getOrderId());
        map.put("tableName", order.getTable().getTableName());
        map.put("status", order.getStatus());
        return map;
    }

    private ResponseEntity<MessageResponse> noTableSession() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(new MessageResponse("Vui lòng đăng nhập bàn để tiếp tục!"));
    }

    // ===================== TRANG THYMELEAF CŨ =====================

    @GetMapping("/menu")
    public String showMenu(@RequestParam(required = false) Integer categoryId,
                           HttpSession session, Model model) {
        Integer orderId = (Integer) session.getAttribute("customerOrderId");
        if (orderId == null) return "redirect:/table/login";

        Order order = orderService.getOrderById(orderId);
        if (order == null || (!order.getStatus().name().equals("OPEN") && !order.getStatus().name().equals("PENDING_PAYMENT"))) {
            cartService.clearTableSession(session);
            return "redirect:/table/login";
        }

        List<MenuItem> allItems = menuItemService.getAllMenuItems();

        if (categoryId != null) {
            allItems = allItems.stream()
                    .filter(item -> item.getCategory().getCategoryId().equals(categoryId))
                    .toList();
        }

        Map<Integer, CartItemDto> sessionCart = (Map<Integer, CartItemDto>) session.getAttribute("cart");
        Map<MenuItem, CartItemDto> cartMap = new LinkedHashMap<>();
        double cartTotal = 0; int cartCount = 0;

        if (sessionCart != null) {
            for (Map.Entry<Integer, CartItemDto> entry : sessionCart.entrySet()) {
                MenuItem item = menuItemService.getById(entry.getKey());
                if (item != null) {
                    cartMap.put(item, entry.getValue());
                    // Lấy số lượng từ object CartItemDto
                    cartTotal += ((Number) item.getPrice()).doubleValue() * entry.getValue().getQuantity();
                    cartCount += entry.getValue().getQuantity();
                }
            }
        }

        model.addAttribute("order", order);
        model.addAttribute("categories", categoryService.getAllCategories());
        model.addAttribute("menuItems", allItems);
        model.addAttribute("currentCategoryId", categoryId);
        model.addAttribute("cartMap", cartMap);
        model.addAttribute("cartTotal", cartTotal);
        model.addAttribute("cartCount", cartCount);
        return "customer/table-menu";
    }

    @PostMapping("/api/cart/update")
    @ResponseBody
    public String updateCart(@RequestParam Integer itemId, @RequestParam int qtyChange, HttpSession session) {
        return cartService.changeQuantity(session, itemId, qtyChange);
    }

    /** Áp dụng các thay đổi giỏ hàng do trợ lý AI đề xuất; trả lỗi riêng cho từng món (error null là thành công). */
    @PostMapping("/api/cart/apply")
    @ResponseBody
    public ResponseEntity<?> applyCartChanges(@RequestBody List<CartChange> changes, HttpSession session) {
        if (cartService.findCurrentOrder(session) == null) return noTableSession();
        if (changes.size() > MAX_CART_CHANGES || changes.contains(null)) {
            return ResponseEntity.badRequest().body(new MessageResponse("Danh sách món không hợp lệ!"));
        }
        List<Map<String, Object>> results = new ArrayList<>();
        for (CartChange change : changes) {
            String result = cartService.changeQuantity(session, change.itemId(), change.quantityChange());
            boolean ok = result.equals("success");
            if (ok && change.note() != null) cartService.setNote(session, change.itemId(), change.note());
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("itemId", change.itemId());
            map.put("error", ok ? null : result);
            results.add(map);
        }
        return ResponseEntity.ok(results);
    }

    @PostMapping("/api/cart/submit")
    @ResponseBody
    public String submitCart(HttpSession session) {
        Order order = cartService.findCurrentOrder(session);
        if (order == null) return "error_session";
        if (order.getStatus() == OrderStatus.PENDING_PAYMENT) return "Bàn đã yêu cầu thanh toán, không thể gọi thêm món!";
        Map<Integer, CartItemDto> cart = cartService.getItems(session);
        if (cart.isEmpty()) return "empty";
        Integer orderId = order.getOrderId();

        try {
            orderService.addItemsToOrder(orderId, cart);

            messagingTemplate.convertAndSend("/topic/kitchen", "NEW_ORDER");
            messagingTemplate.convertAndSend("/topic/order/" + orderId, "CUSTOMER_UPDATE");

            session.removeAttribute("cart");
            return "success";
        } catch (Exception e) { return e.getMessage(); }
    }

    @GetMapping("/bill")
    public String showBill(HttpSession session, Model model) {
        Integer orderId = (Integer) session.getAttribute("customerOrderId");
        if (orderId == null) return "redirect:/table/login";

        Order order = orderService.getOrderById(orderId);
        if (order == null || (!order.getStatus().name().equals("OPEN") && !order.getStatus().name().equals("PENDING_PAYMENT"))) {
            cartService.clearTableSession(session);
            return "redirect:/table/login";
        }
        List<OrderDetail> details = orderService.getOrderDetails(orderId);
        boolean allServed = !details.isEmpty() && details.stream()
                .allMatch(d -> d.getServedStatus().name().equals("SERVED"));
        model.addAttribute("order", order);
        model.addAttribute("orderDetails", orderService.getOrderDetails(orderId));
        model.addAttribute("allServed", allServed);
        return "customer/table-bill";
    }

    @PostMapping("/api/checkout")
    @ResponseBody
    public String requestCheckout(HttpSession session) {
        // Hóa đơn đã thanh toán hoặc đã hủy thì phiên bàn hết hiệu lực, không được chuyển lại thành chờ thanh toán
        Order order = cartService.findCurrentOrder(session);
        if (order == null) return "error_session";
        Integer orderId = order.getOrderId();
        if (order.getStatus() == OrderStatus.PENDING_PAYMENT) return "success";

        if (order.getTotalAmount() == null || order.getTotalAmount() <= 0) {
            return "Chưa có khoản tiền cần thanh toán! Vui lòng gọi món trước khi yêu cầu tính tiền.";
        }
        List<OrderDetail> details = orderService.getOrderDetails(orderId);
        for (OrderDetail detail : details) {
            if (!detail.getServedStatus().name().equals("SERVED")) {
                return "Chưa thể thanh toán! Vui lòng đợi tất cả các món được phục vụ (Hoàn tất) trước khi tính tiền.";
            }
        }
        order.setStatus(OrderStatus.PENDING_PAYMENT);
        orderService.save(order);

        String tableName = order.getTable().getTableName();
        messagingTemplate.convertAndSend("/topic/tables", "CHECKOUT_REQUEST|" + tableName);
        return "success";
    }

    @GetMapping("/logout")
    public String logout(HttpSession session) {
        cartService.clearTableSession(session);
        return "redirect:/table/login";
    }

    @PostMapping("/api/cart/note")
    @ResponseBody
    public String updateCartNote(@RequestParam Integer itemId, @RequestParam String note, HttpSession session) {
        cartService.setNote(session, itemId, note);
        return "success";
    }
}