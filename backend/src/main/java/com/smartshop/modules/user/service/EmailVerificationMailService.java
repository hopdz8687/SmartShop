package com.smartshop.modules.user.service;

import com.smartshop.modules.user.config.EmailVerificationProperties;
import com.smartshop.modules.user.repository.EmailVerificationTokenRepository;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.util.HtmlUtils;

import java.time.LocalDateTime;

@Service
public class EmailVerificationMailService {

    private static final Logger log = LoggerFactory.getLogger(EmailVerificationMailService.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final EmailVerificationProperties properties;
    private final EmailVerificationTokenRepository tokenRepository;
    private final TransactionTemplate requiresNewTxTemplate;

    public EmailVerificationMailService(
        ObjectProvider<JavaMailSender> mailSenderProvider,
        EmailVerificationProperties properties,
        EmailVerificationTokenRepository tokenRepository,
        PlatformTransactionManager transactionManager
    ) {
        this.mailSenderProvider = mailSenderProvider;
        this.properties = properties;
        this.tokenRepository = tokenRepository;
        this.requiresNewTxTemplate = new TransactionTemplate(transactionManager);
        this.requiresNewTxTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public boolean isMailReady() {
        return properties.isEnabled() && mailSenderProvider.getIfAvailable() != null;
    }

    @Async("mailTaskExecutor")
    public void sendVerificationEmail(Long tokenId, String toEmail, String fullName, String verifyLink) {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (!properties.isEnabled() || mailSender == null) {
            log.warn("Email verification skipped for tokenId={}: mail service is disabled or unconfigured", tokenId);
            invalidateFailedToken(tokenId);
            return;
        }

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, "UTF-8");
            helper.setFrom(properties.getFrom());
            helper.setTo(toEmail);
            helper.setSubject("SmartShop - Xác minh địa chỉ email");
            helper.setText(buildEmailHtml(fullName, verifyLink), true);
            mailSender.send(message);
        } catch (MessagingException | MailException ex) {
            log.error("Failed to send verification email for tokenId={}: {}", tokenId, ex.getMessage());
            invalidateFailedToken(tokenId);
        }
    }

    public void invalidateFailedToken(Long tokenId) {
        if (tokenId == null) {
            return;
        }
        try {
            requiresNewTxTemplate.executeWithoutResult(status ->
                tokenRepository.markTokenAsUsedByIdIfUnused(tokenId, LocalDateTime.now())
            );
        } catch (Exception ex) {
            log.error("Failed to invalidate undelivered email verification tokenId={}: {}", tokenId, ex.getMessage());
        }
    }

    private String buildEmailHtml(String fullName, String verifyLink) {
        String safeName = HtmlUtils.htmlEscape(fullName != null && !fullName.isBlank() ? fullName : "bạn");
        String safeLink = HtmlUtils.htmlEscape(verifyLink);
        long expireMinutes = properties.getExpireMinutes();

        return """
            <div style="font-family: Arial, sans-serif; line-height: 1.6; color: #0f172a; max-width: 560px; margin: 0 auto;">
              <h2 style="color: #1d4ed8;">SmartShop - Xác minh địa chỉ email</h2>
              <p>Xin chào %s,</p>
              <p>Vui lòng nhấn vào nút bên dưới để xác minh địa chỉ email cho tài khoản SmartShop của bạn.</p>
              <p style="margin: 24px 0;">
                <a href="%s" style="background-color: #2563eb; color: #ffffff; padding: 12px 20px; text-decoration: none; border-radius: 8px; font-weight: 600;">
                  Xác minh email
                </a>
              </p>
              <p>Liên kết này có hiệu lực trong <strong>%d phút</strong> và chỉ sử dụng được một lần.</p>
              <p>Nếu bạn không thực hiện yêu cầu này, vui lòng bỏ qua email này.</p>
            </div>
            """.formatted(safeName, safeLink, expireMinutes);
    }
}
