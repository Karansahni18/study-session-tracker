package com.karan.studysessiontracker.service;

import com.karan.studysessiontracker.config.AppProperties;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;

/**
 * Sends email over SMTP. When no mail server is configured (MAIL_HOST is empty) the message is
 * written to the application log instead, so sign-up and password reset can be tried locally.
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final ObjectProvider<JavaMailSender> mailSender;
    private final String mailHost;
    private final String from;

    public EmailService(ObjectProvider<JavaMailSender> mailSender,
                        @Value("${spring.mail.host:}") String mailHost,
                        @Value("${spring.mail.username:}") String mailUsername,
                        AppProperties properties) {
        this.mailSender = mailSender;
        this.mailHost = mailHost;
        this.from = properties.mail().from().isBlank() ? mailUsername : properties.mail().from();
    }

    public boolean isConfigured() {
        return mailHost != null && !mailHost.isBlank() && mailSender.getIfAvailable() != null;
    }

    /**
     * @param actionUrl the link the message is about; it is the only part logged when mail is not configured
     */
    @Async
    public void send(String to, String subject, String heading, String text, String actionLabel, String actionUrl) {
        if (!isConfigured()) {
            log.info("[mail not configured] To: {} | {} | {}: {}", to, subject, actionLabel, actionUrl);
            return;
        }
        try {
            JavaMailSender sender = mailSender.getObject();
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
            helper.setTo(to);
            helper.setFrom(from);
            helper.setSubject(subject);
            helper.setText(render(heading, text, actionLabel, actionUrl), true);
            sender.send(message);
        } catch (Exception e) {
            // A mail failure must never break the request that triggered it.
            log.warn("Could not send \"{}\" to {}: {}", subject, to, e.getMessage());
        }
    }

    private String render(String heading, String text, String actionLabel, String actionUrl) {
        String button = actionUrl == null ? "" : """
                <p style="margin:28px 0">
                  <a href="%s" style="background:#4f46e5;color:#ffffff;text-decoration:none;padding:12px 22px;border-radius:8px;font-weight:600;display:inline-block">%s</a>
                </p>
                <p style="color:#6b7280;font-size:13px">If the button does not work, copy this link into your browser:<br>%s</p>
                """.formatted(actionUrl, escape(actionLabel), actionUrl);

        return """
                <div style="font-family:Segoe UI,Arial,sans-serif;max-width:520px;margin:0 auto;padding:24px;color:#111827">
                  <h2 style="margin:0 0 12px">%s</h2>
                  <p style="line-height:1.6">%s</p>
                  %s
                  <p style="color:#9ca3af;font-size:12px;margin-top:32px">Study Session Tracker</p>
                </div>
                """.formatted(escape(heading), escape(text), button);
    }

    private static String escape(String value) {
        return value == null ? "" : value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
