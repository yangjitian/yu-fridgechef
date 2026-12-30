package com.yudi.backend.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 应用配置属性映射（区分 {@code application.yml} 非敏感项与 {@code application-local.yml} 敏感项）。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private Cors cors = new Cors();
    private Auth auth = new Auth();
    private Jwt jwt = new Jwt();
    private Mail mail = new Mail();
    private Assets assets = new Assets();

    @Data
    public static class Cors {
        private List<String> allowedOrigins = new ArrayList<>(
                List.of("http://localhost:5175", "http://127.0.0.1:5175")
        );
    }

    @Data
    public static class Auth {
        private long captchaTtlSeconds = 300L;
        private long captchaCooldownSeconds = 60L;
        private int captchaCodeLength = 6;
    }

    @Data
    public static class Jwt {
        /** JWT 签名密钥（由 application-local.yml 提供） */
        private String secret;
        /** 令牌有效期（天），默认 7 天 */
        private long expireDays = 7L;

        public long getExpireSeconds() {
            return Math.max(expireDays, 1L) * 86400L;
        }
    }

    @Data
    public static class Mail {
        /** 是否开启邮件演练模式（仅记日志不走真实 SMTP） */
        private boolean dryRun = false;
        /** 是否对保留测试域名跳过真实 SMTP 投递防退信 */
        private boolean skipSmtpForReservedDomains = true;

        /**
         * 判断是否为本地/保留测试域名（.local / .test / .example / example.* / localhost），
         * 命中时跳过真实 SMTP 发信，仅记录脱敏投递日志防退信。
         */
        public boolean isReservedTestDomain(String email) {
            if (email == null) {
                return false;
            }
            int atIdx = email.lastIndexOf('@');
            if (atIdx < 0 || atIdx == email.length() - 1) {
                return false;
            }
            String domain = email.substring(atIdx + 1).trim().toLowerCase(Locale.ROOT);
            return "example.com".equals(domain)
                    || "example.org".equals(domain)
                    || "example.net".equals(domain)
                    || "localhost".equals(domain)
                    || domain.endsWith(".local")
                    || domain.endsWith(".example")
                    || domain.endsWith(".test")
                    || domain.endsWith(".invalid")
                    || domain.endsWith(".localhost");
        }

        public String maskEmail(String email) {
            if (email == null) {
                return "";
            }
            int atIdx = email.indexOf('@');
            if (atIdx <= 1) {
                return "***" + (atIdx >= 0 ? email.substring(atIdx) : "");
            }
            return email.substring(0, Math.min(2, atIdx)) + "***" + email.substring(atIdx);
        }
    }

    @Data
    public static class Assets {
        /**
         * 静态图片资源基础路径（本地默认 /assets，切换对象存储/CDN 时只需修改此配置）。
         */
        private String baseUrl = "/assets";

        public String normalizedBaseUrl() {
            if (baseUrl == null || baseUrl.isBlank()) {
                return "/assets";
            }
            String trimmed = baseUrl.trim();
            while (trimmed.endsWith("/") && trimmed.length() > 1) {
                trimmed = trimmed.substring(0, trimmed.length() - 1);
            }
            return "/".equals(trimmed) ? "" : trimmed;
        }
    }
}
