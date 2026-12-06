package com.smartshop.modules.auth.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.modules.auth.config.PasswordResetProperties;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

@Service
public class PasswordResetMailService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetMailService.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final PasswordResetProperties properties;

    public PasswordResetMailService(
        ObjectProvider<JavaMailSender> mailSenderProvider,
        PasswordResetProperties properties
    ) {
        this.mailSenderProvider = mailSenderProvider;
        this.properties = properties;
    }

    public boolean isMailReady() {
        return properties.isEnabled() && mailSenderProvider.getIfAvailable() != null;
    }

    public void sendResetPasswordEmail(String toEmail, String fullName, String resetLink) {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (!properties.isEnabled() || mailSender == null) {
            log.warn("Password reset email requested while mail service is disabled or unconfigured");
            throw new BusinessException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "PASSWORD_RESET_UNAVAILABLE",
                "Password reset email service is currently unavailable"
            );
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, "UTF-8");
            helper.setFrom(properties.getFrom());
            helper.setTo(toEmail);
            helper.setSubject("SmartShop - Đặt lại mật khẩu");
            helper.setText(buildEmailHtml(fullName, resetLink), true);
            mailSender.send(message);
        } catch (MessagingException | MailException ex) {
            log.error("Failed to send password reset email: {}", ex.getMessage());
            throw new BusinessException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "EMAIL_DELIVERY_FAILED",
                "Unable to send password reset email at this time"
            );
        }
    }

    private String buildEmailHtml(String fullName, String resetLink) {
        String safeName = HtmlUtils.htmlEscape(fullName != null && !fullName.isBlank() ? fullName : "bạn");
        String safeLink = HtmlUtils.htmlEscape(resetLink);
        long expireMinutes = properties.getExpireMinutes();

        return """
            <div style="font-family: Arial, sans-serif; line-height: 1.6; color: #0f172a; max-width: 560px; margin: 0 auto;">
              <h2 style="color: #1d4ed8;">SmartShop - Đặt lại mật khẩu</h2>
              <p>Xin chào %s,</p>
              <p>Chúng tôi nhận được yêu cầu đặt lại mật khẩu cho tài khoản SmartShop của bạn.</p>
              <p style="margin: 24px 0;">
                <a href="%s" style="background-color: #2563eb; color: #ffffff; padding: 12px 20px; text-decoration: none; border-radius: 8px; font-weight: 600;">
                  Đặt lại mật khẩu
                </a>
              </p>
              <p>Liên kết này có hiệu lực trong <strong>%d phút</strong> và chỉ sử dụng được một lần.</p>
              <p>Nếu bạn không thực hiện yêu cầu này, vui lòng bỏ qua email này.</p>
            </div>
            """.formatted(safeName, safeLink, expireMinutes);
    }
}
