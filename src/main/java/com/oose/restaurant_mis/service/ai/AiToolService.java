package com.oose.restaurant_mis.service.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.oose.restaurant_mis.controller.CustomerOrderController.CartItemDto;
import com.oose.restaurant_mis.dto.AiChatResponse;
import com.oose.restaurant_mis.dto.CartChange;
import com.oose.restaurant_mis.entity.MenuItem;
import com.oose.restaurant_mis.enums.OrderStatus;
import com.oose.restaurant_mis.service.CartService;
import com.oose.restaurant_mis.service.ReservationService;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Các hành động AI được phép yêu cầu. Không công cụ nào ghi database: đặt bàn và giỏ hàng chỉ là đề xuất,
 * khách tự bấm gửi. Mọi tham số từ AI đều phải kiểm tra lại, vì AI có thể đưa sai.
 */
@Service
public class AiToolService {
    private static final int MAX_DISHES = 6;
    private static final int MAX_LINES = 20;
    private static final int MAX_QUANTITY = 50;

    private static final String COMMON_TOOLS = """
            {
              "name": "show_dishes",
              "description": "Hiển thị thẻ món ăn (ảnh, giá) dưới câu trả lời. Gọi khi gợi ý hoặc giới thiệu món cụ thể, với đúng những món được nhắc tên trong câu trả lời. Không gọi khi đã dùng suggest_meal_plan. Luôn viết câu trả lời cho khách trong cùng lượt gọi.",
              "parameters": {"type": "object", "properties": {
                "item_ids": {"type": "array", "items": {"type": "integer"}, "description": "Mã món trong THỰC ĐƠN, tối đa 6"}
              }, "required": ["item_ids"]}
            },
            {
              "name": "suggest_meal_plan",
              "description": "Lập thực đơn cho một nhóm khách và tính tổng tiền chính xác. Bắt buộc dùng khi khách nêu số người hoặc ngân sách cho cả bữa. Nếu kết quả vượt ngân sách thì gọi lại với món hoặc số lượng khác.",
              "parameters": {"type": "object", "properties": {
                "items": {"type": "array", "items": {"type": "object", "properties": {
                  "item_id": {"type": "integer"}, "quantity": {"type": "integer"}
                }, "required": ["item_id", "quantity"]}},
                "budget": {"type": "number", "description": "Ngân sách cả nhóm (đồng), bỏ trống nếu khách không nêu"}
              }, "required": ["items"]}
            }""";

    private static final String WEB_TOOLS = """
            {
              "name": "prepare_booking",
              "description": "Điền sẵn form đặt bàn khi khách đã cung cấp ĐỦ ngày, giờ, số khách, họ tên, số điện thoại và email. Khách mở form kiểm tra rồi tự bấm gửi. Công cụ này CHƯA đặt bàn. Gọi lại khi khách muốn sửa thông tin.",
              "parameters": {"type": "object", "properties": {
                "date": {"type": "string", "description": "YYYY-MM-DD"},
                "time": {"type": "string", "description": "HH:mm, 24 giờ"},
                "guest_count": {"type": "integer"},
                "customer_name": {"type": "string", "description": "Họ tên khách tự cung cấp"},
                "phone": {"type": "string", "description": "Số điện thoại khách tự cung cấp, không được tự nghĩ ra"},
                "email": {"type": "string", "description": "Email khách tự cung cấp, không được tự nghĩ ra"},
                "note": {"type": "string", "description": "Yêu cầu đặc biệt của khách, tối đa 255 ký tự"}
              }, "required": ["date", "time", "guest_count", "customer_name", "phone", "email"]}
            }""";

    private static final String TABLE_TOOLS = """
            {
              "name": "update_cart",
              "description": "Thêm, bớt hoặc ghi chú món trong giỏ hàng. CHỈ gọi khi khách yêu cầu rõ ràng. Món vào giỏ chưa được gửi xuống bếp, khách phải tự bấm Gọi món.",
              "parameters": {"type": "object", "properties": {
                "items": {"type": "array", "items": {"type": "object", "properties": {
                  "item_id": {"type": "integer"},
                  "quantity_change": {"type": "integer", "description": "Số phần thêm (dương) hoặc bớt (âm); 0 nếu chỉ sửa ghi chú"},
                  "note": {"type": "string", "description": "Ghi chú cho bếp, ví dụ: ít cay. Bỏ trống nếu khách không yêu cầu"}
                }, "required": ["item_id", "quantity_change"]}}
              }, "required": ["items"]}
            },
            {
              "name": "split_bill",
              "description": "Chia đều tổng hóa đơn hiện tại cho số người.",
              "parameters": {"type": "object", "properties": {"people": {"type": "integer"}}, "required": ["people"]}
            }""";

    private final ReservationService reservationService;
    private final ArrayNode webTools;
    private final ArrayNode tableTools;

    public AiToolService(ReservationService reservationService, ObjectMapper objectMapper) throws JsonProcessingException {
        this.reservationService = reservationService;
        this.webTools = (ArrayNode) objectMapper.readTree("[" + COMMON_TOOLS + "," + WEB_TOOLS + "]");
        this.tableTools = (ArrayNode) objectMapper.readTree("[" + COMMON_TOOLS + "," + TABLE_TOOLS + "]");
    }

    ArrayNode declarations(boolean atTable) { return atTable ? tableTools : webTools; }

    /** Chỉ hiển thị, AI không cần đọc kết quả nên có thể kết thúc ngay nếu đã kèm câu trả lời. */
    boolean isDisplayOnly(String name) { return name.equals("show_dishes"); }

    /** @return kết quả gửi lại cho AI; khi có khóa "error" thì AI phải sửa hoặc hỏi lại khách */
    Map<String, Object> execute(String name, JsonNode args, ChatTurn turn) {
        try {
            // Công cụ chỉ dùng được đúng ngữ cảnh, kể cả khi AI bịa ra lời gọi
            return switch (name) {
                case "show_dishes" -> showDishes(args, turn);
                case "suggest_meal_plan" -> suggestMealPlan(args, turn);
                case "prepare_booking" -> turn.atTable() ? unknownTool() : prepareBooking(args, turn);
                case "update_cart" -> turn.atTable() ? updateCart(args, turn) : unknownTool();
                case "split_bill" -> turn.atTable() ? splitBill(args, turn) : unknownTool();
                default -> unknownTool();
            };
        } catch (IllegalArgumentException e) {
            return Map.of("error", e.getMessage());
        }
    }

    private Map<String, Object> unknownTool() { return Map.of("error", "Công cụ này không dùng được ở đây."); }

    private Map<String, Object> showDishes(JsonNode args, ChatTurn turn) {
        List<AiChatResponse.Dish> dishes = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        for (JsonNode id : args.path("item_ids")) {
            MenuItem item = turn.menu.get(id.asInt());
            if (item == null || !isAvailable(item) || !turn.conflicts(item).isEmpty()) skipped.add(id.asText());
            else if (dishes.size() < MAX_DISHES && dishes.stream().noneMatch(d -> d.itemId().equals(item.getItemId()))) {
                dishes.add(new AiChatResponse.Dish(item.getItemId(), item.getName(), item.getPrice(), item.getImageUrl()));
            }
        }
        if (dishes.isEmpty()) throw new IllegalArgumentException("Không có món nào hợp lệ, còn hàng và phù hợp với dị ứng của khách.");
        turn.dishes = dishes;
        return Map.of("shown", dishes.stream().map(AiChatResponse.Dish::name).toList(), "skipped_ids", skipped);
    }

    private Map<String, Object> suggestMealPlan(JsonNode args, ChatTurn turn) {
        Map<Integer, Integer> quantities = new LinkedHashMap<>();
        for (JsonNode line : args.path("items")) {
            MenuItem item = findAvailable(turn, line.path("item_id"));
            if (!turn.conflicts(item).isEmpty()) {
                throw new IllegalArgumentException("Khách dị ứng " + String.join(", ", turn.conflicts(item)) + ", không được chọn " + item.getName() + ".");
            }
            int quantity = line.path("quantity").asInt();
            if (quantity < 1) throw new IllegalArgumentException("Số lượng phải lớn hơn 0.");
            if (quantities.merge(item.getItemId(), quantity, Integer::sum) > MAX_QUANTITY) {
                throw new IllegalArgumentException("Mỗi món tối đa " + MAX_QUANTITY + " phần.");
            }
        }
        if (quantities.isEmpty() || quantities.size() > MAX_LINES) {
            throw new IllegalArgumentException("Thực đơn phải có từ 1 đến " + MAX_LINES + " món.");
        }

        List<AiChatResponse.PlanItem> items = new ArrayList<>();
        double total = 0;
        for (Map.Entry<Integer, Integer> entry : quantities.entrySet()) {
            MenuItem item = turn.menu.get(entry.getKey());
            items.add(new AiChatResponse.PlanItem(item.getItemId(), item.getName(), item.getPrice(), item.getImageUrl(), entry.getValue()));
            total += item.getPrice() * entry.getValue();
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("total", total);
        double budget = args.path("budget").asDouble(0);
        if (budget > 0 && total > budget) {
            // Không hiển thị thực đơn vượt ngân sách
            result.put("error", "Vượt ngân sách " + Math.round(total - budget) + " đồng. Hãy chọn lại, hoặc nói rõ với khách nếu không thể.");
            return result;
        }
        turn.mealPlan = new AiChatResponse.MealPlan(items, total);
        if (budget > 0) result.put("remaining_budget", budget - total);
        result.put("status", "Thực đơn và tổng tiền đã hiển thị cho khách.");
        return result;
    }

    private Map<String, Object> prepareBooking(JsonNode args, ChatTurn turn) {
        LocalDate date;
        LocalTime time;
        try {
            date = LocalDate.parse(args.path("date").asText());
            time = LocalTime.parse(args.path("time").asText()).withSecond(0).withNano(0);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Ngày phải dạng YYYY-MM-DD và giờ dạng HH:mm.");
        }
        int guestCount = args.path("guest_count").asInt();
        String note = args.path("note").asText("").trim();
        // Khách trả lời "không có" cho mục ghi chú, AI hay chép nguyên câu đó vào
        if (note.matches("(?iu)(không|ko|k)( có)?( ghi chú)?( gì)?( cả)?[.!]?|none|no|n/a")) note = "";
        reservationService.validateSlot(LocalDateTime.of(date, time), guestCount, note);

        String name = args.path("customer_name").asText("").trim();
        String phone = toLocalPhone(args.path("phone").asText(""));
        String email = args.path("email").asText("").trim();
        reservationService.validateContact(name, phone, email);
        // AI có thể bịa cho đủ tham số, mà sai liên hệ thì nhà hàng không báo được cho khách
        if (!toLocalPhone(turn.customerText).contains(phone.substring(1))) {
            throw new IllegalArgumentException("Khách chưa cung cấp số điện thoại này. Hãy hỏi khách.");
        }
        if (!turn.customerText.toLowerCase().contains(email.toLowerCase())) {
            throw new IllegalArgumentException("Khách chưa cung cấp email này. Hãy hỏi khách.");
        }
        turn.booking = new AiChatResponse.Booking(name, phone, email, date.toString(), time.toString(), guestCount, note);
        return Map.of("status", "Đã điền sẵn toàn bộ form, CHƯA gửi. Mời khách bấm nút \"Kiểm tra và đặt bàn\" ngay bên dưới.");
    }

    /** "+84 392.286.606" -> "0392286606" */
    private static String toLocalPhone(String value) {
        return value.replaceAll("\\+\\s*84", "0").replaceAll("[^0-9]", "").replaceFirst("^00", "0");
    }

    private Map<String, Object> updateCart(JsonNode args, ChatTurn turn) {
        if (turn.order.getStatus() == OrderStatus.PENDING_PAYMENT) {
            throw new IllegalArgumentException("Bàn đã yêu cầu thanh toán nên không thể đổi món. Mời khách gọi nhân viên.");
        }
        // Kiểm tra hết rồi mới ghi nhận, để không có chuyện chỉ áp dụng một nửa yêu cầu
        Map<Integer, CartChange> changes = new LinkedHashMap<>(turn.cartChanges);
        List<String> accepted = new ArrayList<>();
        for (JsonNode line : args.path("items")) {
            int change = line.path("quantity_change").asInt();
            MenuItem item = change > 0 ? findAvailable(turn, line.path("item_id")) : find(turn, line.path("item_id"));
            CartItemDto inCart = turn.cart.get(item.getItemId());
            CartChange pending = changes.get(item.getItemId());
            int current = (inCart == null ? 0 : inCart.getQuantity()) + (pending == null ? 0 : pending.quantityChange());
            if (change <= 0 && current <= 0) throw new IllegalArgumentException("Món " + item.getName() + " không có trong giỏ.");
            if (change > MAX_QUANTITY || current + change > CartService.MAX_QUANTITY) {
                throw new IllegalArgumentException("Số lượng " + item.getName() + " quá lớn, hãy hỏi lại khách.");
            }
            change = Math.max(change, -current);
            String note = line.path("note").asText("").trim();
            if (note.length() > CartService.MAX_NOTE_LENGTH) note = note.substring(0, CartService.MAX_NOTE_LENGTH);
            if (note.isEmpty()) note = pending == null ? null : pending.note();
            changes.put(item.getItemId(), new CartChange(item.getItemId(), item.getName(),
                    change + (pending == null ? 0 : pending.quantityChange()), note));
            accepted.add(item.getName() + ": còn " + (current + change) + " phần trong giỏ"
                    + (change > 0 && !turn.conflicts(item).isEmpty() ? " (CẢNH BÁO khách: có chất khách đã báo dị ứng)" : ""));
        }
        if (accepted.isEmpty()) throw new IllegalArgumentException("Chưa có món nào.");
        if (changes.size() > MAX_LINES) throw new IllegalArgumentException("Mỗi lần chỉ đổi tối đa " + MAX_LINES + " món.");
        turn.cartChanges.clear();
        turn.cartChanges.putAll(changes);
        return Map.of("cart", accepted, "status", "Giỏ hàng đang được cập nhật, CHƯA gửi xuống bếp. Nhắc khách mở giỏ kiểm tra và bấm Gọi món.");
    }

    private Map<String, Object> splitBill(JsonNode args, ChatTurn turn) {
        int people = args.path("people").asInt();
        if (people < 1 || people > 100) throw new IllegalArgumentException("Số người phải từ 1 đến 100.");
        double amount = turn.order.getFinalAmount() == null ? 0 : turn.order.getFinalAmount();
        if (amount <= 0) throw new IllegalArgumentException("Hóa đơn chưa có món nào.");
        return Map.of("bill_total", amount, "people", people, "per_person_rounded_up", Math.ceil(amount / people));
    }

    private MenuItem find(ChatTurn turn, JsonNode id) {
        MenuItem item = turn.menu.get(id.asInt());
        if (item == null) throw new IllegalArgumentException("Không có món mã " + id.asText() + " trong thực đơn.");
        return item;
    }

    private MenuItem findAvailable(ChatTurn turn, JsonNode id) {
        MenuItem item = find(turn, id);
        if (!isAvailable(item)) throw new IllegalArgumentException("Món " + item.getName() + " đang tạm hết.");
        return item;
    }

    private static boolean isAvailable(MenuItem item) { return Boolean.TRUE.equals(item.getIsAvailable()); }
}
