package com.oose.restaurant_mis.service.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.oose.restaurant_mis.controller.CustomerOrderController.CartItemDto;
import com.oose.restaurant_mis.dto.AiChatRequest.Context;
import com.oose.restaurant_mis.dto.AiChatResponse;
import com.oose.restaurant_mis.entity.MenuItem;
import com.oose.restaurant_mis.entity.Order;
import com.oose.restaurant_mis.repository.DiscountRepository;
import com.oose.restaurant_mis.service.CartService;
import com.oose.restaurant_mis.service.MenuItemService;
import com.oose.restaurant_mis.service.OrderService;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.stream.Collectors;

/** Điều phối một lượt trò chuyện: dựng ngữ cảnh, gọi Gemini, chạy công cụ AI yêu cầu, lưu lịch sử. */
@Service
public class AiAssistantService {
    private static final int MAX_ROUNDS = 4;
    /** Mỗi lượt chat giữ một kết nối database trong lúc chờ Gemini, nên phải chừa phần còn lại cho cả nhà hàng (Hikari mặc định 10). */
    private static final int MAX_CONCURRENT_CHATS = 5;

    private final Semaphore slots = new Semaphore(MAX_CONCURRENT_CHATS);
    private final GeminiClient geminiClient;
    private final AiToolService toolService;
    private final AiPromptBuilder promptBuilder;
    private final CartService cartService;
    private final OrderService orderService;
    private final MenuItemService menuItemService;
    private final DiscountRepository discountRepository;
    private final ObjectMapper objectMapper;

    public AiAssistantService(GeminiClient geminiClient, AiToolService toolService, AiPromptBuilder promptBuilder,
                              CartService cartService, OrderService orderService, MenuItemService menuItemService,
                              DiscountRepository discountRepository, ObjectMapper objectMapper) {
        this.geminiClient = geminiClient;
        this.toolService = toolService;
        this.promptBuilder = promptBuilder;
        this.cartService = cartService;
        this.orderService = orderService;
        this.menuItemService = menuItemService;
        this.discountRepository = discountRepository;
        this.objectMapper = objectMapper;
    }

    public AiChatResponse chat(Context context, String message, HttpSession session) {
        if (!slots.tryAcquire()) {
            throw new AiException(HttpStatus.TOO_MANY_REQUESTS, "Trợ lý AI đang phục vụ nhiều khách, vui lòng thử lại sau vài giây!");
        }
        try {
            return doChat(context, message.trim(), session);
        } finally {
            slots.release();
        }
    }

    public void reset(Context context, HttpSession session) { session.removeAttribute(historyKey(context)); }

    private static String historyKey(Context context) { return "aiChat" + context; }

    private AiChatResponse doChat(Context context, String message, HttpSession session) {
        ChatTurn turn = loadTurn(context, session);
        String scope = turn.atTable() ? "ORDER-" + turn.order.getOrderId() : "WEB";
        ChatHistory history = (ChatHistory) session.getAttribute(historyKey(context));
        if (history == null || !history.scope().equals(scope)) history = ChatHistory.empty(scope);

        history.allergies().addAll(AllergyGuard.detect(message));
        turn.allergies = history.allergies();
        turn.customerText = history.turns().stream().map(ChatHistory.Turn::question).collect(Collectors.joining("\n")) + "\n" + message;

        LocalDateTime now = LocalDateTime.now();
        ObjectNode request = objectMapper.createObjectNode();
        addText(request.putObject("systemInstruction"), promptBuilder.build(turn, discountRepository.findValidDiscounts(now), now));
        ArrayNode contents = request.putArray("contents");
        for (ChatHistory.Turn past : history.turns()) {
            addText(contents.addObject().put("role", "user"), past.question());
            addText(contents.addObject().put("role", "model"), past.reply());
        }
        addText(contents.addObject().put("role", "user"), message);
        request.putArray("tools").addObject().set("functionDeclarations", toolService.declarations(turn.atTable()));

        String reply = withAllergyWarning(run(request, contents, turn), message, turn);
        session.setAttribute(historyKey(context), history.with(message, reply));
        return turn.toResponse(reply);
    }

    private ChatTurn loadTurn(Context context, HttpSession session) {
        Map<Integer, MenuItem> menu = new LinkedHashMap<>();
        for (MenuItem item : menuItemService.getAllMenuItems()) {
            if (!Boolean.FALSE.equals(item.getCategory().getIsActive())) menu.put(item.getItemId(), item);
        }
        if (context == Context.WEB) return new ChatTurn(menu, null, List.of(), Map.of());

        // Bàn luôn lấy từ session, không nhận từ client hay từ AI
        Order order = cartService.findCurrentOrder(session);
        if (order == null) throw new AiException(HttpStatus.UNAUTHORIZED, "Vui lòng đăng nhập bàn để tiếp tục!");
        Map<Integer, CartItemDto> cart = cartService.getItems(session);
        return new ChatTurn(menu, order, orderService.getOrderDetails(order.getOrderId()), cart);
    }

    /** Gọi Gemini tới khi có câu trả lời, chạy các công cụ được yêu cầu ở giữa. */
    private String run(ObjectNode request, ArrayNode contents, ChatTurn turn) {
        for (int round = 1; round <= MAX_ROUNDS; round++) {
            if (round == MAX_ROUNDS) {
                // Lượt cuối: buộc trả lời bằng chữ
                request.putObject("toolConfig").putObject("functionCallingConfig").put("mode", "NONE");
            }
            JsonNode content = geminiClient.generate(request).path("content");
            String text = readText(content);

            ArrayNode results = objectMapper.createArrayNode();
            boolean needsAnotherRound = false;
            for (JsonNode part : content.path("parts")) {
                JsonNode call = part.path("functionCall");
                if (call.isMissingNode()) continue;
                String name = call.path("name").asText();
                Map<String, Object> result = toolService.execute(name, call.path("args"), turn);
                ObjectNode response = results.addObject().putObject("functionResponse");
                if (call.hasNonNull("id")) response.put("id", call.path("id").asText());
                response.put("name", name);
                response.set("response", objectMapper.valueToTree(result));
                needsAnotherRound |= !toolService.isDisplayOnly(name) || result.containsKey("error");
            }

            if (results.isEmpty() || (!needsAnotherRound && !text.isEmpty())) {
                return text.isEmpty() ? fallbackReply(turn) : text;
            }
            // Trả nguyên văn lượt của AI vì Gemini 3 bắt buộc giữ đúng thoughtSignature trong từng part
            contents.add(content);
            contents.addObject().put("role", "user").set("parts", results);
        }
        return fallbackReply(turn);
    }

    /** Lưới an toàn cuối: AI nhắc tên món xung đột vì bất kỳ lý do gì thì khách vẫn thấy cảnh báo. */
    private static String withAllergyWarning(String reply, String question, ChatTurn turn) {
        List<String> risky = turn.menu.values().stream()
                .filter(item -> !turn.conflicts(item).isEmpty())
                .map(MenuItem::getName)
                .filter(name -> reply.toLowerCase().contains(name.toLowerCase())
                        || turn.cartChanges.values().stream().anyMatch(c -> c.quantityChange() > 0 && c.name().equals(name)))
                .toList();
        if (risky.isEmpty()) return reply;
        boolean english = question.chars().allMatch(c -> c < 128) && question.matches("(?is).*\\b(the|i|i'm|is|can|what|do|you|my)\\b.*");
        String names = String.join(", ", risky);
        return reply + (english
                ? "\n\n⚠ Allergy warning: " + names + " may contain something you are allergic to."
                : "\n\n⚠ Lưu ý dị ứng: " + names + " có thể chứa chất bạn đã báo dị ứng.");
    }

    private static void addText(ObjectNode content, String text) { content.putArray("parts").addObject().put("text", text); }

    private static String readText(JsonNode content) {
        StringBuilder text = new StringBuilder();
        for (JsonNode part : content.path("parts")) {
            if (!part.path("thought").asBoolean()) text.append(part.path("text").asText(""));
        }
        return text.toString().trim();
    }

    private static String fallbackReply(ChatTurn turn) {
        return turn.hasResult()
                ? "Mình đã chuẩn bị xong, bạn xem bên dưới nhé!"
                : "Xin lỗi, mình chưa trả lời được câu này. Bạn thử hỏi cách khác hoặc gọi nhân viên giúp mình nhé!";
    }
}
