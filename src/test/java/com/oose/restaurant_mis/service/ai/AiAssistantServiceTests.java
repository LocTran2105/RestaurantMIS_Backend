package com.oose.restaurant_mis.service.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.oose.restaurant_mis.controller.CustomerOrderController.CartItemDto;
import com.oose.restaurant_mis.dto.AiChatRequest.Context;
import com.oose.restaurant_mis.dto.AiChatResponse;
import com.oose.restaurant_mis.dto.CartChange;
import com.oose.restaurant_mis.entity.*;
import com.oose.restaurant_mis.enums.OrderStatus;
import com.oose.restaurant_mis.enums.TableStatus;
import com.oose.restaurant_mis.repository.DiscountRepository;
import com.oose.restaurant_mis.repository.ReservationRepository;
import com.oose.restaurant_mis.service.*;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpSession;

import java.io.ByteArrayOutputStream;
import java.io.ObjectOutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Dùng máy chủ giả lập Gemini, không gọi ra Internet. */
class AiAssistantServiceTests {
    private static final String TOMORROW = LocalDate.now().plusDays(1).toString();

    private final ObjectMapper mapper = new ObjectMapper();
    private final List<JsonNode> requests = new ArrayList<>();
    private final Deque<String> responses = new ArrayDeque<>();
    private int status = 200;
    private int overloadedTimes = 0;
    private String sentKey;
    private HttpServer server;

    private final OrderService orderService = mock(OrderService.class);
    private final MenuItemService menuItemService = mock(MenuItemService.class);
    private final DiscountRepository discountRepository = mock(DiscountRepository.class);
    private final ReservationRepository reservationRepository = mock(ReservationRepository.class);
    private final MockHttpSession session = new MockHttpSession();
    private final Order order = new Order();

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            sentKey = exchange.getRequestHeaders().getFirst("x-goog-api-key");
            requests.add(mapper.readTree(exchange.getRequestBody()));
            if (overloadedTimes-- > 0) {
                exchange.sendResponseHeaders(503, -1);
                exchange.close();
                return;
            }
            byte[] body = (responses.isEmpty() ? "{}" : responses.poll()).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json; charset=UTF-8");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();

        Category hotpot = new Category(1, "Món Lẩu", 1, true);
        MenuItem hidden = new MenuItem(4, new Category(2, "Đã ẩn", 2, false), "Món ẩn", 1000.0, null, true, null);
        when(menuItemService.getAllMenuItems()).thenReturn(List.of(
                new MenuItem(1, hotpot, "Lẩu Thái", 250000.0, null, true, "Chua cay"),
                new MenuItem(2, hotpot, "Cơm trắng", 10000.0, null, true, null),
                new MenuItem(3, hotpot, "Lẩu bò", 200000.0, null, false, null), hidden));

        order.setOrderId(15);
        order.setTable(new DiningTable(7, "Bàn 7", "B107", 4, TableStatus.OCCUPIED, "Lầu 1"));
        order.setStatus(OrderStatus.OPEN);
        order.setTotalAmount(100000.0);
        order.setFinalAmount(100000.0);
        when(orderService.getOrderById(15)).thenReturn(order);
    }

    @AfterEach
    void stopServer() { server.stop(0); }

    private AiAssistantService service(String apiKey) throws Exception {
        ReservationService reservationService = new ReservationService();
        GeminiClient client = new GeminiClient("http://127.0.0.1:" + server.getAddress().getPort(), apiKey, "test-model", new AiRateLimiter(100));
        return new AiAssistantService(client, new AiToolService(reservationService, mapper), new AiPromptBuilder(),
                new CartService(orderService, menuItemService), orderService, menuItemService, discountRepository, mapper);
    }

    private AiChatResponse chat(Context context, String message) throws Exception { return service("key").chat(context, message, session); }

    private void geminiSays(String... parts) {
        responses.add("{\"candidates\":[{\"finishReason\":\"STOP\",\"content\":{\"role\":\"model\",\"parts\":[" + String.join(",", parts) + "]}}]}");
    }

    private static String text(String text) { return "{\"text\":\"" + text + "\"}"; }

    private static String call(String name, String args) {
        return "{\"thoughtSignature\":\"sig-" + name + "\",\"functionCall\":{\"id\":\"id-" + name + "\",\"name\":\"" + name + "\",\"args\":" + args + "}}";
    }

    private static String booking(String time, String phone, String email) {
        return call("prepare_booking", "{\"date\":\"" + TOMORROW + "\",\"time\":\"" + time + "\",\"guest_count\":4,\"note\":\"gần cửa sổ\","
                + "\"customer_name\":\"Trần Lan\",\"phone\":\"" + phone + "\",\"email\":\"" + email + "\"}");
    }

    private JsonNode toolResult(int request) {
        JsonNode contents = requests.get(request).path("contents");
        return contents.get(contents.size() - 1).path("parts").get(0).path("functionResponse").path("response");
    }

    private void loginTable() { session.setAttribute("customerOrderId", 15); }

    @Test
    void answersFromMenuInOneRequest() throws Exception {
        geminiSays(text("Nhà hàng có Lẩu Thái ạ"));
        assertEquals("Nhà hàng có Lẩu Thái ạ", chat(Context.WEB, "Có lẩu không?").reply());
        assertEquals(1, requests.size());
        assertEquals("key", sentKey);
        String prompt = requests.get(0).at("/systemInstruction/parts/0/text").asText();
        assertTrue(prompt.contains("1 | Lẩu Thái | Món Lẩu | 250000 | chưa rõ"), prompt);
        assertTrue(prompt.contains("Lẩu bò (TẠM HẾT)"));
        assertFalse(prompt.contains("Món ẩn"));
        assertFalse(prompt.contains("BÀN CỦA KHÁCH"));
    }

    @Test
    void showsDishesWithoutSecondRequestWhenTextIncluded() throws Exception {
        geminiSays(text("Mời bạn thử"), call("show_dishes", "{\"item_ids\":[1,3,999,1]}"));
        AiChatResponse response = chat(Context.WEB, "Gợi ý món");
        assertEquals(1, requests.size());
        assertEquals(List.of(new AiChatResponse.Dish(1, "Lẩu Thái", 250000.0, null)), response.dishes());
    }

    @Test
    void preparesBookingAndEchoesModelTurnUnchanged() throws Exception {
        geminiSays(text("Bạn cho mình xin họ tên, SĐT, email nhé"));
        chat(Context.WEB, "Đặt bàn 4 người tối mai 6 rưỡi, gần cửa sổ");
        geminiSays(booking("18:30", "0901234567", "lan@example.com"));
        geminiSays(text("Mời bạn kiểm tra"));
        AiChatResponse response = chat(Context.WEB, "Trần Lan, +84 901.234.567, Lan@example.com");
        assertEquals(new AiChatResponse.Booking("Trần Lan", "0901234567", "lan@example.com", TOMORROW, "18:30", 4, "gần cửa sổ"), response.booking());
        JsonNode contents = requests.get(2).path("contents");
        assertEquals("sig-prepare_booking", contents.at("/3/parts/0/thoughtSignature").asText());
        assertEquals("id-prepare_booking", contents.at("/4/parts/0/functionResponse/id").asText());
        verifyNoInteractions(reservationRepository);
    }

    @Test
    void doesNotSaveNoNoteAnswerAsNote() throws Exception {
        for (String note : List.of("không có ghi chú", "Không", "không có gì")) {
            geminiSays(booking("18:30", "0901234567", "lan@example.com").replace("gần cửa sổ", note));
            geminiSays(text("Mời bạn kiểm tra"));
            assertEquals("", chat(Context.WEB, "Lan 0901234567 lan@example.com").booking().note());
        }
    }

    @Test
    void rejectsContactDetailsTheCustomerNeverTyped() throws Exception {
        geminiSays(booking("18:30", "0900000000", "lan@example.com"));
        geminiSays(booking("18:30", "0901234567", "khach@example.com"));
        geminiSays(booking("18:30", "", ""));
        geminiSays(text("Bạn cho mình xin số điện thoại nhé"));
        assertNull(chat(Context.WEB, "Đặt 4 người tối mai 18:30, Lan 0901234567 lan@example.com").booking());
        assertTrue(toolResult(1).path("error").asText().contains("chưa cung cấp số điện thoại"));
        assertTrue(toolResult(2).path("error").asText().contains("chưa cung cấp email"));
        assertTrue(toolResult(3).path("error").asText().contains("Số điện thoại"));
    }

    @Test
    void rejectsBookingOutsideOpeningHours() throws Exception {
        geminiSays(booking("03:00", "0901234567", "lan@example.com"));
        geminiSays(text("Giờ đó nhà hàng chưa mở"));
        assertNull(chat(Context.WEB, "Đặt bàn 3h sáng").booking());
        assertTrue(toolResult(1).path("error").asText().contains("không mở cửa"));
    }

    @Test
    void mealPlanTotalIsComputedByServerAndBudgetIsEnforced() throws Exception {
        geminiSays(call("suggest_meal_plan", "{\"items\":[{\"item_id\":1,\"quantity\":3}],\"budget\":600000}"));
        geminiSays(call("show_dishes", "{\"item_ids\":[1]}"), call("suggest_meal_plan", "{\"items\":[{\"item_id\":1,\"quantity\":2},{\"item_id\":2,\"quantity\":4}],\"budget\":600000}"));
        geminiSays(text("Tổng 540.000đ"));
        AiChatResponse response = chat(Context.WEB, "4 người 600k");
        assertTrue(toolResult(1).path("error").asText().contains("150000"));
        assertEquals(540000.0, response.mealPlan().total());
        assertEquals(2, response.mealPlan().items().size());
        assertTrue(response.dishes().isEmpty(), "Không lặp thẻ món khi đã có thực đơn");
    }

    @Test
    void cartChangesAreProposedButSessionCartIsUntouched() throws Exception {
        loginTable();
        geminiSays(call("update_cart", "{\"items\":[{\"item_id\":1,\"quantity_change\":2,\"note\":\"ít cay\"}]}"));
        geminiSays(text("Đã thêm vào giỏ"));
        AiChatResponse response = chat(Context.TABLE, "cho 2 lẩu thái ít cay");
        assertEquals(List.of(new CartChange(1, "Lẩu Thái", 2, "ít cay")), response.cartChanges());
        assertNull(session.getAttribute("cart"));
        assertTrue(requests.get(0).at("/systemInstruction/parts/0/text").asText().contains("BÀN CỦA KHÁCH: Bàn 7"));
    }

    @Test
    void cartRejectsSoldOutUnknownAndMissingItemsAsAWhole() throws Exception {
        loginTable();
        session.setAttribute("cart", new HashMap<>(Map.of(2, new CartItemDto(1))));
        geminiSays(call("update_cart", "{\"items\":[{\"item_id\":1,\"quantity_change\":1},{\"item_id\":3,\"quantity_change\":1}]}"));
        geminiSays(call("update_cart", "{\"items\":[{\"item_id\":999,\"quantity_change\":1}]}"));
        geminiSays(call("update_cart", "{\"items\":[{\"item_id\":1,\"quantity_change\":-1}]}"));
        geminiSays(text("Lẩu bò đang hết ạ"));
        assertTrue(chat(Context.TABLE, "thêm lẩu bò").cartChanges().isEmpty());
        assertTrue(toolResult(1).path("error").asText().contains("tạm hết"));
        assertTrue(toolResult(2).path("error").asText().contains("999"));
        assertTrue(toolResult(3).path("error").asText().contains("không có trong giỏ"));
        assertEquals("NONE", requests.get(3).at("/toolConfig/functionCallingConfig/mode").asText());
    }

    @Test
    void cartIsLockedAfterCheckoutRequest() throws Exception {
        loginTable();
        order.setStatus(OrderStatus.PENDING_PAYMENT);
        geminiSays(call("update_cart", "{\"items\":[{\"item_id\":1,\"quantity_change\":1}]}"));
        geminiSays(text("Không đổi được nữa ạ"));
        assertTrue(chat(Context.TABLE, "thêm lẩu").cartChanges().isEmpty());
    }

    @Test
    void splitsBillFromOrderTotal() throws Exception {
        loginTable();
        geminiSays(call("split_bill", "{\"people\":3}"));
        geminiSays(text("Mỗi người 33.334đ"));
        chat(Context.TABLE, "chia 3");
        assertEquals(33334, toolResult(1).path("per_person_rounded_up").asInt());
    }

    @Test
    void webContextNeverSeesTableDataOrTools() throws Exception {
        loginTable();
        geminiSays(call("update_cart", "{\"items\":[{\"item_id\":1,\"quantity_change\":1}]}"), call("split_bill", "{\"people\":2}"));
        geminiSays(text("Bạn cần đăng nhập bàn"));
        assertTrue(chat(Context.WEB, "thêm lẩu").cartChanges().isEmpty());
        assertFalse(requests.get(0).path("tools").toString().contains("update_cart"));
        assertTrue(toolResult(1).has("error"));
    }

    @Test
    void tableContextRequiresTableSession() {
        AiException error = assertThrows(AiException.class, () -> chat(Context.TABLE, "bill của tôi"));
        assertEquals(HttpStatus.UNAUTHORIZED, error.getStatus());
        assertTrue(requests.isEmpty());
    }

    @Test
    void remembersHistoryButNotAcrossOrders() throws Exception {
        loginTable();
        geminiSays(text("Chào bạn"));
        chat(Context.TABLE, "Xin chào");
        geminiSays(text("Vâng"));
        chat(Context.TABLE, "Tiếp");
        assertEquals("Xin chào", requests.get(1).at("/contents/0/parts/0/text").asText());
        assertEquals(3, requests.get(1).path("contents").size());

        Order next = new Order();
        next.setOrderId(16);
        next.setTable(order.getTable());
        when(orderService.getOrderById(16)).thenReturn(next);
        session.setAttribute("customerOrderId", 16);
        geminiSays(text("Chào khách mới"));
        chat(Context.TABLE, "Hi");
        assertEquals(1, requests.get(2).path("contents").size());
    }

    @Test
    void longestHistoryFitsInSessionColumn() throws Exception {
        ChatHistory history = ChatHistory.empty("WEB");
        for (int i = 0; i < 20; i++) history = history.with("ế".repeat(500), "ế".repeat(5000));
        assertEquals(ChatHistory.MAX_TURNS, history.turns().size());
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) { out.writeObject(history); }
        assertTrue(bytes.size() < 65535, "Kích thước: " + bytes.size());
    }

    @Test
    void reportsMissingKeyAndQuotaWithoutLeakingDetails() throws Exception {
        AiException missing = assertThrows(AiException.class, () -> service(" ").chat(Context.WEB, "hi", session));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, missing.getStatus());
        assertTrue(requests.isEmpty());

        status = 429;
        responses.add("{\"error\":{\"message\":\"quota chi tiet\"}}");
        AiException quota = assertThrows(AiException.class, () -> chat(Context.WEB, "hi"));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, quota.getStatus());
        assertFalse(quota.getMessage().contains("quota"));
    }

    @Test
    void allergyIsRememberedBlockedAndWarnedByCode() throws Exception {
        MenuItem crab = new MenuItem(5, new Category(1, "Khai vị", 1, true), "Súp cua", 45000.0, null, true, null);
        MenuItem rice = new MenuItem(2, crab.getCategory(), "Cơm trắng", 10000.0, null, true, null);
        when(menuItemService.getAllMenuItems()).thenReturn(List.of(crab, rice));

        geminiSays(text("Bạn thử Súp cua nhé"), call("show_dishes", "{\"item_ids\":[5,2]}"));
        AiChatResponse first = chat(Context.WEB, "Tôi dị ứng tôm");
        assertEquals(List.of("Cơm trắng"), first.dishes().stream().map(AiChatResponse.Dish::name).toList());
        assertTrue(first.reply().contains("Lưu ý dị ứng: Súp cua"));

        // Vẫn nhớ sau khi lượt báo dị ứng đã bị cắt khỏi lịch sử
        for (int i = 0; i < ChatHistory.MAX_TURNS; i++) {
            geminiSays(text("Vâng"));
            assertEquals("Vâng", chat(Context.WEB, "câu " + i).reply());
        }
        geminiSays(call("suggest_meal_plan", "{\"items\":[{\"item_id\":5,\"quantity\":1}]}"));
        geminiSays(text("Để mình chọn món khác"));
        assertNull(chat(Context.WEB, "lên thực đơn").mealPlan());
        String prompt = requests.get(requests.size() - 1).at("/systemInstruction/parts/0/text").asText();
        assertTrue(prompt.contains("5 | Súp cua | có Giáp xác"));
        assertFalse(prompt.contains("5 | Súp cua | Khai vị"));
    }

    @Test
    void retriesOnceWhenGeminiIsOverloaded() throws Exception {
        overloadedTimes = 1;
        geminiSays(text("Chào bạn"));
        assertEquals("Chào bạn", chat(Context.WEB, "hi").reply());
        assertEquals(2, requests.size());

        overloadedTimes = 5;
        AiException error = assertThrows(AiException.class, () -> chat(Context.WEB, "hi"));
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, error.getStatus());
        assertEquals(4, requests.size());
    }

    @Test
    void blockedAnswerFallsBackToFriendlyReply() throws Exception {
        responses.add("{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}");
        assertTrue(chat(Context.WEB, "...").reply().startsWith("Xin lỗi"));
    }
}
