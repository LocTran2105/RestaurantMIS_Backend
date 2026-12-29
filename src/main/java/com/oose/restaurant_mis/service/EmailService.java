package com.oose.restaurant_mis.service;

import com.oose.restaurant_mis.dto.ReservationEmail;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Gửi email cho khách và nhân viên. Mọi email dùng chung khung templates/email/message.html.
 * Gửi ngầm (@Async) nên lỗi gửi chỉ ghi log, không ảnh hưởng thao tác của người dùng.
 */
@Service
public class EmailService {
    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private static final Locale VI = Locale.forLanguageTag("vi-VN");
    private static final DateTimeFormatter FULL_TIME = DateTimeFormatter.ofPattern("HH:mm, EEEE dd/MM/yyyy", VI);
    private static final DateTimeFormatter SHORT_TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");

    /** Màu nhãn trạng thái ở đầu email. */
    public enum Tone {
        SUCCESS("#166534", "#dcfce7"),
        DANGER("#b91c1c", "#fee2e2"),
        INFO("#9a3412", "#ffedd5");

        private final String color;
        private final String background;

        Tone(String color, String background) {
            this.color = color;
            this.background = background;
        }

        public String getColor() { return color; }
        public String getBackground() { return background; }
    }

    public record Mail(String subject, Tone tone, String badge, String title, String greeting, String intro,
                       Map<String, String> details, String buttonText, String buttonUrl, String closing) {
    }

    private final JavaMailSender mailSender;
    private final ITemplateEngine templateEngine;
    private final String fromEmail;
    private final String senderName;
    private final String frontendUrl;

    public EmailService(JavaMailSender mailSender, ITemplateEngine templateEngine,
                        @Value("${app.email.from}") String fromEmail,
                        @Value("${app.email.sender-name}") String senderName,
                        @Value("${app.frontend-url}") String frontendUrl) {
        this.mailSender = mailSender;
        this.templateEngine = templateEngine;
        this.fromEmail = fromEmail;
        this.senderName = senderName;
        this.frontendUrl = frontendUrl;
    }

    /** Admin duyệt yêu cầu đặt bàn. */
    @Async
    public void sendConfirmationEmail(ReservationEmail r) {
        send(r.toEmail(), new Mail(
                "Foodie đã xác nhận bàn của bạn lúc " + shortTime(r.time()),
                Tone.SUCCESS, "Đã xác nhận", "Đặt bàn thành công!",
                greeting(r.customerName()),
                "Foodie đã xác nhận yêu cầu đặt bàn của bạn. Thông tin chi tiết như sau:",
                details(r, true, null),
                null, null,
                "Nếu cần đổi giờ, đổi số khách hoặc hủy bàn, vui lòng gọi hotline " + RestaurantInfo.PHONE
                        + ". Rất hân hạnh được phục vụ bạn!"));
    }

    /** Admin từ chối yêu cầu đặt bàn. */
    @Async
    public void sendRejectionEmail(ReservationEmail r, String reason) {
        send(r.toEmail(), new Mail(
                "Foodie chưa thể nhận đặt bàn lúc " + shortTime(r.time()),
                Tone.DANGER, "Không thể nhận bàn", "Rất tiếc, chúng tôi chưa thể xếp bàn cho bạn",
                greeting(r.customerName()),
                "Foodie xin lỗi vì không thể nhận yêu cầu đặt bàn dưới đây của bạn.",
                details(r, false, reason),
                "Đặt bàn giờ khác", frontendUrl,
                "Bạn có thể chọn khung giờ khác hoặc gọi hotline " + RestaurantInfo.PHONE + " để được hỗ trợ."));
    }

    /** Phục vụ hủy lượt đặt bàn đã xác nhận. */
    @Async
    public void sendCancellationEmail(ReservationEmail r) {
        send(r.toEmail(), new Mail(
                "Foodie đã hủy lượt đặt bàn lúc " + shortTime(r.time()),
                Tone.DANGER, "Đã hủy", "Lượt đặt bàn của bạn đã được hủy",
                greeting(r.customerName()),
                "Foodie xin thông báo lượt đặt bàn dưới đây đã được hủy và bàn không còn được giữ cho bạn.",
                details(r, true, null),
                "Đặt bàn lại", frontendUrl,
                "Nếu bạn không yêu cầu hủy hoặc cần hỗ trợ, vui lòng gọi ngay hotline " + RestaurantInfo.PHONE + "."));
    }

    /** Nhân viên quên mật khẩu. */
    @Async
    public void sendResetEmail(String toEmail, String appUrl, String token) {
        send(toEmail, new Mail(
                "Đặt lại mật khẩu tài khoản Foodie",
                Tone.INFO, "Bảo mật tài khoản", "Đặt lại mật khẩu",
                "Xin chào,",
                "Chúng tôi nhận được yêu cầu đặt lại mật khẩu cho tài khoản Foodie của bạn. Bấm nút bên dưới để tạo mật khẩu mới.",
                Map.of(),
                "Đặt lại mật khẩu", appUrl + "/reset-password?token=" + token,
                "Liên kết hết hạn sau 15 phút và chỉ dùng được một lần. Nếu bạn không yêu cầu, hãy bỏ qua email này."));
    }

    private void send(String toEmail, Mail mail) {
        if (toEmail == null || toEmail.isBlank()) return; // Phục vụ đặt bàn hộ có thể không nhập email
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(fromEmail, senderName);
            helper.setTo(toEmail.trim());
            helper.setSubject(mail.subject());
            helper.setText(toPlainText(mail), toHtml(mail));
            mailSender.send(message);
        } catch (Exception e) {
            log.warn("Không gửi được email \"{}\": {}", mail.title(), NestedExceptionUtils.getMostSpecificCause(e).getMessage());
        }
    }

    private String toHtml(Mail mail) {
        Context context = new Context(VI);
        context.setVariable("mail", mail);
        context.setVariable("restaurant", RestaurantInfo.NAME);
        context.setVariable("address", RestaurantInfo.ADDRESS);
        context.setVariable("phone", RestaurantInfo.PHONE);
        context.setVariable("hours", RestaurantInfo.OPENING_HOURS);
        return templateEngine.process("email/message", context);
    }

    /** Bản chữ thuần cho ứng dụng thư không hiển thị HTML. */
    private static String toPlainText(Mail mail) {
        StringBuilder text = new StringBuilder(mail.greeting()).append("\n\n").append(mail.intro()).append("\n\n");
        mail.details().forEach((label, value) -> text.append("- ").append(label).append(": ").append(value).append('\n'));
        if (!mail.details().isEmpty()) text.append('\n');
        if (mail.buttonUrl() != null) text.append(mail.buttonText()).append(": ").append(mail.buttonUrl()).append("\n\n");
        return text.append(mail.closing()).append("\n\nNhà hàng ").append(RestaurantInfo.NAME)
                .append('\n').append(RestaurantInfo.ADDRESS)
                .append("\nHotline: ").append(RestaurantInfo.PHONE).toString();
    }

    private static Map<String, String> details(ReservationEmail r, boolean showTable, String reason) {
        Map<String, String> rows = new LinkedHashMap<>();
        rows.put("Mã đặt bàn", "#" + r.code());
        rows.put("Thời gian", r.time().format(FULL_TIME));
        rows.put("Số khách", r.guestCount() + " người");
        if (showTable && r.tableName() != null) rows.put("Bàn", r.tableName());
        if (r.note() != null && !r.note().isBlank()) rows.put("Ghi chú", r.note().trim());
        if (reason != null && !reason.isBlank()) rows.put("Lý do", reason.trim());
        return rows;
    }

    private static String greeting(String name) {
        return "Chào " + name + ",";
    }

    private static String shortTime(LocalDateTime time) {
        return time.format(SHORT_TIME);
    }
}
