package com.oose.restaurant_mis.service.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;

/** Nơi duy nhất gọi Gemini API (generateContent). */
@Component
public class GeminiClient {
    private static final Logger log = LoggerFactory.getLogger(GeminiClient.class);
    private static final String BUSY = "Trợ lý AI đang quá tải, vui lòng thử lại sau ít phút!";

    private static final long RETRY_DELAY_MS = 1000;

    private final RestClient restClient;
    private final AiRateLimiter rateLimiter;
    private final String apiKey;
    private final String model;

    public GeminiClient(@Value("${app.gemini.base-url}") String baseUrl,
                        @Value("${app.gemini.api-key}") String apiKey,
                        @Value("${app.gemini.model}") String model,
                        AiRateLimiter rateLimiter) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(25));
        this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
        this.apiKey = apiKey.trim();
        this.model = model.trim();
        this.rateLimiter = rateLimiter;
    }

    /** @return candidate đầu tiên, hoặc node rỗng nếu Gemini từ chối trả lời */
    public JsonNode generate(ObjectNode request) {
        try {
            return send(request);
        } catch (OverloadedException e) {
            // Google hay trả 503 trong chốc lát, thử lại đúng một lần
            try {
                Thread.sleep(RETRY_DELAY_MS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw e;
            }
            return send(request);
        }
    }

    private static class OverloadedException extends AiException {
        OverloadedException() { super(HttpStatus.SERVICE_UNAVAILABLE, BUSY); }
    }

    private JsonNode send(ObjectNode request) {
        if (apiKey.isEmpty()) {
            throw new AiException(HttpStatus.SERVICE_UNAVAILABLE, "Trợ lý AI chưa được cấu hình!");
        }
        rateLimiter.countGeminiRequest();
        try {
            JsonNode response = restClient.post()
                    .uri("/v1beta/models/{model}:generateContent", model)
                    .header("x-goog-api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(JsonNode.class);
            JsonNode candidate = response == null ? MissingNode.getInstance() : response.path("candidates").path(0);
            String finishReason = candidate.path("finishReason").asText();
            if (!finishReason.equals("STOP")) {
                log.warn("Gemini kết thúc bất thường: finishReason={}, promptFeedback={}", finishReason,
                        response == null ? null : response.path("promptFeedback"));
            }
            return candidate;
        } catch (RestClientResponseException e) {
            int status = e.getStatusCode().value();
            log.error("Gemini trả lỗi {}: {}", status, e.getResponseBodyAsString());
            // 429: hết hạn mức; 5xx: máy chủ Google quá tải. Còn lại là sai key, sai model hoặc sai request
            if (status == 429) throw new AiException(HttpStatus.TOO_MANY_REQUESTS, BUSY);
            if (status >= 500) throw new OverloadedException();
            throw new AiException(HttpStatus.SERVICE_UNAVAILABLE, "Trợ lý AI đang gặp sự cố, vui lòng liên hệ nhân viên!");
        } catch (RestClientException e) {
            log.error("Không gọi được Gemini: {}", String.valueOf(e.getMostSpecificCause()));
            throw new AiException(HttpStatus.SERVICE_UNAVAILABLE, BUSY);
        }
    }
}
