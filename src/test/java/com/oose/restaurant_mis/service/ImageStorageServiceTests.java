package com.oose.restaurant_mis.service;

import com.cloudinary.Cloudinary;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Dùng máy chủ giả lập Cloudinary, không gọi ra Internet. */
class ImageStorageServiceTests {
    private static final MockMultipartFile IMAGE = new MockMultipartFile("imageFile", "pho.png", "image/png", "noi-dung-anh".getBytes());

    private HttpServer server;
    private int status;
    private String response;
    private String requestPath;
    private String requestBody;

    @BeforeEach
    void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            requestPath = exchange.getRequestURI().getPath();
            requestBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] body = response.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private ImageStorageService service(String apiKey) {
        return new ImageStorageService(new Cloudinary(Map.of(
                "cloud_name", "demo", "api_key", apiKey, "api_secret", "bi-mat",
                "upload_prefix", "http://127.0.0.1:" + server.getAddress().getPort())));
    }

    @Test
    void returnsSecureUrlAndNeverSendsSecret() {
        status = 200;
        response = "{\"secure_url\":\"https://res.cloudinary.com/demo/image/upload/v1/foodie/menu-items/abc.png\"}";

        assertEquals("https://res.cloudinary.com/demo/image/upload/v1/foodie/menu-items/abc.png", service("123").upload(IMAGE));
        assertTrue(requestPath.endsWith("/demo/image/upload"), requestPath);
        assertTrue(requestBody.contains("foodie/menu-items"));
        assertTrue(requestBody.contains("noi-dung-anh"));
        assertTrue(requestBody.contains("signature"));
        assertFalse(requestBody.contains("bi-mat"));
    }

    @Test
    void reportsRejectedUpload() {
        status = 401;
        response = "{\"error\":{\"message\":\"disabled api_key\"}}";

        ImageUploadException error = assertThrows(ImageUploadException.class, () -> service("123").upload(IMAGE));
        assertTrue(error.getMessage().startsWith("Không tải được ảnh"));
    }

    @Test
    void reportsMissingConfiguration() {
        ImageUploadException error = assertThrows(ImageUploadException.class, () -> service("").upload(IMAGE));
        assertTrue(error.getMessage().startsWith("Chưa cấu hình Cloudinary"));
        assertNull(requestPath);
    }
}
