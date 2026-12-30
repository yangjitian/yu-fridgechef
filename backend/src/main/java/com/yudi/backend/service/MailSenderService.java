package com.yudi.backend.service;

import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.config.AppProperties;
import com.yudi.backend.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 统一防退信邮件发送组件（支持演练模式、保留域名免退信跳过及强/弱一致发信策略）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MailSenderService {

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final AppProperties appProperties;

    @Value("${spring.mail.username:}")
    private String mailFrom;

    /**
     * 强一致发信（如验证码）：若配置未就绪或投递失败，记录 ERROR 日志并抛出 {@link ErrorCode#SERVICE_UNAVAILABLE}。
     */
    public void sendStrict(String to, String subject, String text) {
        String email = to == null ? "" : to.trim().toLowerCase(Locale.ROOT);
        String maskedEmail = appProperties.getMail().maskEmail(email);

        if (shouldSkipSmtp(email)) {
            log.info("邮件防退信跳过真实 SMTP（演练或保留测试域）：to={}, subject={}, dryRun={}",
                    maskedEmail, subject, appProperties.getMail().isDryRun());
            return;
        }

        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null || !StringUtils.hasText(mailFrom)) {
            log.error("邮件发送服务未配置，无法向 {} 发送邮件：subject={}", maskedEmail, subject);
            throw new BusinessException(ErrorCode.SERVICE_UNAVAILABLE, "邮件服务暂不可用，请联系管理员配置发件箱");
        }

        try {
            sendSimpleMail(mailSender, email, subject, text);
            log.info("邮件发送成功：to={}, subject={}", maskedEmail, subject);
        } catch (Exception e) {
            log.error("邮件发送失败：to={}, subject={}", maskedEmail, subject, e);
            throw new BusinessException(ErrorCode.SERVICE_UNAVAILABLE, "邮件发送失败，请稍后重试", e);
        }
    }

    /**
     * 弱一致发信（如定时临期提醒）：任一收件人失败仅记日志并隔离异常，绝不向外抛出。
     *
     * @return {@code true} 表示成功投递或命中防退信日志演练，{@code false} 表示跳过或发送失败
     */
    public boolean sendBestEffort(String to, String subject, String text) {
        if (!StringUtils.hasText(to)) {
            return false;
        }
        String email = to.trim().toLowerCase(Locale.ROOT);
        String maskedEmail = appProperties.getMail().maskEmail(email);

        if (shouldSkipSmtp(email)) {
            log.info("临期摘要邮件防退信跳过真实 SMTP：to={}, subject={}, contentLength={}, dryRun={}",
                    maskedEmail, subject, text == null ? 0 : text.length(), appProperties.getMail().isDryRun());
            return true;
        }

        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null || !StringUtils.hasText(mailFrom)) {
            log.warn("邮件服务未就绪，跳过弱一致邮件投递：to={}, subject={}", maskedEmail, subject);
            return false;
        }

        try {
            sendSimpleMail(mailSender, email, subject, text);
            log.info("临期摘要邮件发送成功：to={}, subject={}", maskedEmail, subject);
            return true;
        } catch (Exception e) {
            log.warn("临期摘要邮件发送失败（已隔离，不阻断主流程）：to={}, subject={}, reason={}",
                    maskedEmail, subject, e.getMessage());
            return false;
        }
    }

    /**
     * 批量弱一致发信：对每个去重后的有效收件人独立发信，单人失败不影响其余收件人。
     *
     * @return 至少有一名收件人成功投递或命中演练/保留域名日志记录时返回 {@code true}
     */
    public boolean sendBatchBestEffort(Collection<String> recipients, String subject, String text) {
        if (recipients == null || recipients.isEmpty()) {
            return false;
        }
        Set<String> uniqueEmails = new LinkedHashSet<>();
        for (String email : recipients) {
            if (StringUtils.hasText(email)) {
                uniqueEmails.add(email.trim().toLowerCase(Locale.ROOT));
            }
        }
        boolean anySuccess = false;
        for (String email : uniqueEmails) {
            if (sendBestEffort(email, subject, text)) {
                anySuccess = true;
            }
        }
        return anySuccess;
    }

    private boolean shouldSkipSmtp(String email) {
        AppProperties.Mail mailProps = appProperties.getMail();
        return mailProps.isDryRun()
                || (mailProps.isSkipSmtpForReservedDomains() && mailProps.isReservedTestDomain(email));
    }

    private void sendSimpleMail(JavaMailSender mailSender, String to, String subject, String text) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(mailFrom);
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        mailSender.send(message);
    }
}
