package com.smartshop.modules.user.service;

import com.smartshop.modules.user.config.EmailChangeProperties;
import com.smartshop.modules.user.repository.EmailChangeRequestRepository;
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
public class EmailChangeMailService {

    private static final Logger log = LoggerFactory.getLogger(EmailChangeMailService.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final EmailChangeProperties properties;
    private final EmailChangeRequestRepository requestRepository;
    private final TransactionTemplate requiresNewTxTemplate;

    public EmailChangeMailService(
        ObjectProvider<JavaMailSender> mailSenderProvider,
        EmailChangeProperties properties,
        EmailChangeRequestRepository requestRepository,
        PlatformTransactionManager transactionManager
    ) {
        this.mailSenderProvider = mailSenderProvider;
        this.properties = properties;
        this.requestRepository = requestRepository;
        this.requiresNewTxTemplate = new TransactionTemplate(transactionManager);
        this.requiresNewTxTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public boolean isMailReady() {
        return properties.isEnabled() && mailSenderProvider.getIfAvailable() != null;
    }

    @Async("mailTaskExecutor")
    public void sendEmailChangeVerificationEmail(
        Long requestId,
        String newEmail,
        String fullName,
        String confirmLink
    ) {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (!properties.isEnabled() || mailSender == null) {
            log.warn("Email change verification skipped for requestId={}: mail service is disabled or unconfigured", requestId);
            markRequestFailed(requestId);
            return;
        }

        try {
            sendHtmlEmail(
                mailSender,
                newEmail,
                "SmartShop - Xác nhận thay đổi địa chỉ email",
                buildConfirmHtml(fullName, newEmail, confirmLink)
            );
        } catch (MessagingException | MailException ex) {
            log.error("Failed to send email change verification for requestId={}: {}", requestId, ex.getMessage());
            markRequestFailed(requestId);
        }
    }

    @Async("mailTaskExecutor")
    public void sendEmailChangedNotifications(String oldEmail, String newEmail, String fullName) {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (!properties.isEnabled() || mailSender == null) {
            log.warn("Email change security notice skipped: mail service is disabled or unconfigured");
            return;
        }

        try {
            sendHtmlEmail(
                mailSender,
                oldEmail,
                "SmartShop - Cảnh báo bảo mật: Email tài khoản đã được thay đổi",
                buildOldEmailSecurityNoticeHtml(fullName, newEmail)
            );
        } catch (MessagingException | MailException ex) {
            log.error("Failed to send email change security notice to previous email: {}", ex.getMessage());
        }

        try {
            sendHtmlEmail(
                mailSender,
                newEmail,
                "SmartShop - Thay đổi địa chỉ email thành công",
                buildNewEmailSuccessHtml(fullName, newEmail)
            );
        } catch (MessagingException | MailException ex) {
            log.error("Failed to send email change confirmation notice to new email: {}", ex.getMessage());
        }
    }

    public void markRequestFailed(Long requestId) {
        if (requestId == null) {
            return;
        }
        try {
            requiresNewTxTemplate.executeWithoutResult(status ->
                requestRepository.markRequestFailedIfPending(requestId, LocalDateTime.now())
            );
        } catch (Exception ex) {
            log.error("Failed to mark undelivered email change requestId={} as FAILED: {}", requestId, ex.getMessage());
        }
    }

    private void sendHtmlEmail(JavaMailSender mailSender, String toEmail, String subject, String htmlBody)
        throws MessagingException {
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, "UTF-8");
        helper.setFrom(properties.getFrom());
        helper.setTo(toEmail);
        helper.setSubject(subject);
        helper.setText(htmlBody, true);
        mailSender.send(message);
    }

    private String buildConfirmHtml(String fullName, String newEmail, String confirmLink) {
        String safeName = HtmlUtils.htmlEscape(fullName != null && !fullName.isBlank() ? fullName : "bạn");
        String safeNewEmail = HtmlUtils.htmlEscape(newEmail);
        String safeLink = HtmlUtils.htmlEscape(confirmLink);
        long expireMinutes = properties.getExpireMinutes();

        return """
            <div style="font-family: Arial, sans-serif; line-height: 1.6; color: #0f172a; max-width: 560px; margin: 0 auto;">
              <h2 style="color: #1d4ed8;">SmartShop - Xác nhận thay đổi email</h2>
              <p>Xin chào %s,</p>
              <p>Bạn vừa yêu cầu đổi email tài khoản SmartShop sang địa chỉ <strong>%s</strong>.</p>
              <p style="margin: 24px 0;">
                <a href="%s" style="background-color: #2563eb; color: #ffffff; padding: 12px 20px; text-decoration: none; border-radius: 8px; font-weight: 600;">
                  Xác nhận email mới
                </a>
              </p>
              <p>Liên kết này có hiệu lực trong <strong>%d phút</strong> và chỉ sử dụng được một lần.</p>
              <p>Nếu bạn không thực hiện yêu cầu này, vui lòng bỏ qua email này.</p>
            </div>
            """.formatted(safeName, safeNewEmail, safeLink, expireMinutes);
    }

    private String buildOldEmailSecurityNoticeHtml(String fullName, String newEmail) {
        String safeName = HtmlUtils.htmlEscape(fullName != null && !fullName.isBlank() ? fullName : "bạn");
        String safeNewEmail = HtmlUtils.htmlEscape(newEmail);

        return """
            <div style="font-family: Arial, sans-serif; line-height: 1.6; color: #0f172a; max-width: 560px; margin: 0 auto;">
              <h2 style="color: #dc2626;">SmartShop - Cảnh báo bảo mật</h2>
              <p>Xin chào %s,</p>
              <p>Email đăng nhập của tài khoản SmartShop của bạn vừa được thay đổi sang địa chỉ <strong>%s</strong>.</p>
              <p>Tất cả phiên đăng nhập trước đó đã bị vô hiệu hóa để bảo vệ tài khoản.</p>
              <p>Nếu bạn không thực hiện thay đổi này, vui lòng liên hệ quản trị viên ngay lập tức.</p>
            </div>
            """.formatted(safeName, safeNewEmail);
    }

    private String buildNewEmailSuccessHtml(String fullName, String newEmail) {
        String safeName = HtmlUtils.htmlEscape(fullName != null && !fullName.isBlank() ? fullName : "bạn");
        String safeNewEmail = HtmlUtils.htmlEscape(newEmail);

        return """
            <div style="font-family: Arial, sans-serif; line-height: 1.6; color: #0f172a; max-width: 560px; margin: 0 auto;">
              <h2 style="color: #16a34a;">SmartShop - Thay đổi email thành công</h2>
              <p>Xin chào %s,</p>
              <p>Địa chỉ email <strong>%s</strong> đã được xác nhận và trở thành email đăng nhập chính thức của bạn.</p>
              <p>Vui lòng đăng nhập lại bằng email mới để tiếp tục sử dụng SmartShop.</p>
            </div>
            """.formatted(safeName, safeNewEmail);
    }
}
