package com.oose.restaurant_mis.service.ai;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

/**
 * Chặn việc gọi AI quá nhiều vì endpoint công khai và Gemini tính hạn mức theo lượt gọi.
 * Đếm trong bộ nhớ nên sẽ về 0 khi khởi động lại, và chỉ đúng khi chạy một máy chủ.
 */
@Component
public class AiRateLimiter {
    private static final int PER_SESSION_PER_MINUTE = 10;
    // Khách trong quán thường dùng chung một IP Wi-Fi nên giới hạn theo IP phải rộng hơn
    private static final int PER_IP_PER_MINUTE = 60;

    private final int dailyLimit;
    private final Clock clock;
    private final Map<String, Integer> minuteCounts = new HashMap<>();
    private long minute;
    private LocalDate day;
    private int dayCount;

    @Autowired
    public AiRateLimiter(@Value("${app.ai.daily-request-limit}") int dailyLimit) {
        this(dailyLimit, Clock.systemDefaultZone());
    }

    AiRateLimiter(int dailyLimit, Clock clock) {
        this.dailyLimit = dailyLimit;
        this.clock = clock;
    }

    public void checkIp(String ip) { countInMinute("ip:" + ip, PER_IP_PER_MINUTE); }

    public void checkSession(String sessionId) { countInMinute("session:" + sessionId, PER_SESSION_PER_MINUTE); }

    private synchronized void countInMinute(String key, int limit) {
        long now = clock.millis() / 60_000;
        if (now != minute) {
            minute = now;
            minuteCounts.clear();
        }
        if (minuteCounts.merge(key, 1, Integer::sum) > limit) {
            throw new AiException(HttpStatus.TOO_MANY_REQUESTS, "Bạn gửi hơi nhanh, vui lòng đợi một phút rồi thử lại!");
        }
    }

    /** Gọi trước mỗi lượt gửi tới Gemini. Một câu hỏi có thể tốn nhiều lượt. */
    public synchronized void countGeminiRequest() {
        LocalDate today = LocalDate.now(clock);
        if (!today.equals(day)) {
            day = today;
            dayCount = 0;
        }
        if (dayCount >= dailyLimit) {
            throw new AiException(HttpStatus.TOO_MANY_REQUESTS, "Trợ lý AI đã hết lượt phục vụ hôm nay. Vui lòng liên hệ nhân viên!");
        }
        dayCount++;
    }
}
