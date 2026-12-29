package com.oose.restaurant_mis.service;

import com.oose.restaurant_mis.dto.ReservationEmail;
import jakarta.mail.BodyPart;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.time.LocalDateTime;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EmailServiceTests {
    private final JavaMailSender mailSender = mock(JavaMailSender.class);
    private EmailService service;

    @BeforeEach
    void setUp() {
        ClassLoaderTemplateResolver resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setCharacterEncoding("UTF-8");
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        Properties properties = new Properties();
        properties.put("mail.from", "nhahang@foodie.test"); // tránh tra tên máy qua DNS khi tạo Message-ID
        Session session = Session.getInstance(properties);
        when(mailSender.createMimeMessage()).thenAnswer(call -> new MimeMessage(session));
        service = new EmailService(mailSender, engine, "nhahang@foodie.test", "Foodie", "http://foodie.test");
    }

    private static ReservationEmail reservation(String email, String name, String note) {
        return new ReservationEmail(12, email, name, LocalDateTime.of(2026, 12, 5, 19, 0), 4, "Bàn 03", note);
    }

    private MimeMessage sent() throws Exception {
        ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(captor.capture());
        captor.getValue().saveChanges();
        return captor.getValue();
    }

    private static String part(Object content, String type) throws Exception {
        if (!(content instanceof Multipart parts)) return null;
        for (int i = 0; i < parts.getCount(); i++) {
            BodyPart body = parts.getBodyPart(i);
            if (body.isMimeType(type)) return (String) body.getContent();
            String nested = part(body.getContent(), type);
            if (nested != null) return nested;
        }
        return null;
    }

    @Test
    void cancellationEmailIsBrandedAndHasBookingDetails() throws Exception {
        service.sendCancellationEmail(reservation("khach@foodie.test", "Lan", null));
        MimeMessage message = sent();
        InternetAddress from = (InternetAddress) message.getFrom()[0];
        assertEquals("Foodie", from.getPersonal());
        assertEquals("nhahang@foodie.test", from.getAddress());
        assertEquals("Foodie đã hủy lượt đặt bàn lúc 19:00 05/12/2026", message.getSubject());

        for (String type : new String[]{"text/html", "text/plain"}) {
            String body = part(message.getContent(), type);
            for (String expected : new String[]{"Chào Lan,", "#12", "19:00, Thứ Bảy 05/12/2026", "4 người", "Bàn 03",
                    "http://foodie.test", RestaurantInfo.PHONE}) {
                assertTrue(body.contains(expected), type + " thiếu " + expected);
            }
        }
    }

    @Test
    void escapesTextTypedByUsers() throws Exception {
        service.sendRejectionEmail(reservation("khach@foodie.test", "<b>Lan</b>", "<script>x</script>"), "<img src=x>");
        String html = part(sent().getContent(), "text/html");
        assertTrue(html.contains("&lt;b&gt;Lan&lt;/b&gt;"));
        assertFalse(html.contains("<script>") || html.contains("<img") || html.contains("<b>Lan"));
        assertFalse(html.contains("Bàn 03"), "Yêu cầu bị từ chối thì không nêu bàn");
    }

    @Test
    void resetEmailLinksToTheToken() throws Exception {
        service.sendResetEmail("nv@foodie.test", "http://foodie.test", "abc-123");
        assertTrue(part(sent().getContent(), "text/html").contains("href=\"http://foodie.test/reset-password?token=abc-123\""));
    }

    @Test
    void skipsMissingAddressAndSurvivesMailServerErrors() {
        service.sendConfirmationEmail(reservation(null, "Lan", null));
        service.sendConfirmationEmail(reservation(" ", "Lan", null));
        verify(mailSender, never()).send(any(MimeMessage.class));

        doThrow(new MailSendException("mất kết nối")).when(mailSender).send(any(MimeMessage.class));
        assertDoesNotThrow(() -> service.sendConfirmationEmail(reservation("khach@foodie.test", "Lan", null)));
    }
}
