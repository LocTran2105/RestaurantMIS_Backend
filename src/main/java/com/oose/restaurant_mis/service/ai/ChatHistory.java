package com.oose.restaurant_mis.service.ai;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Các lượt trò chuyện gần nhất, lưu trong session. Cột ATTRIBUTE_BYTES của Spring Session là BLOB (64KB)
 * nên phải giới hạn cả số lượt lẫn độ dài.
 * @param allergies nhóm chất khách đã báo dị ứng, giữ suốt cuộc trò chuyện kể cả khi lượt đó đã bị cắt khỏi turns
 * @param scope chủ cuộc trò chuyện (WEB hoặc một hóa đơn), để khách sau ở cùng bàn không thấy lịch sử của khách trước
 */
public record ChatHistory(String scope, ArrayList<Turn> turns, LinkedHashSet<String> allergies) implements Serializable {
    private static final long serialVersionUID = 1L;
    static final int MAX_TURNS = 8;
    static final int MAX_REPLY_LENGTH = 1500;

    public record Turn(String question, String reply) implements Serializable {
        private static final long serialVersionUID = 1L;
    }

    static ChatHistory empty(String scope) { return new ChatHistory(scope, new ArrayList<>(), new LinkedHashSet<>()); }

    ChatHistory with(String question, String reply) {
        String shortReply = reply.length() > MAX_REPLY_LENGTH ? reply.substring(0, MAX_REPLY_LENGTH) : reply;
        List<Turn> all = new ArrayList<>(turns);
        all.add(new Turn(question, shortReply));
        return new ChatHistory(scope, new ArrayList<>(all.subList(Math.max(0, all.size() - MAX_TURNS), all.size())), allergies);
    }
}
