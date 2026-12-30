package com.yudi.backend.service;

import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.config.AppProperties;
import com.yudi.backend.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class MailSenderServiceTest {

    @Mock
    private ObjectProvider<JavaMailSender> mailSenderProvider;

    @Mock
    private JavaMailSender javaMailSender;

    private AppProperties appProperties;
    private MailSenderService mailSenderService;

    @BeforeEach
    void setUp() {
        appProperties = new AppProperties();
        lenient().when(mailSenderProvider.getIfAvailable()).thenReturn(javaMailSender);
        mailSenderService = new MailSenderService(mailSenderProvider, appProperties);
        ReflectionTestUtils.setField(mailSenderService, "mailFrom", "noreply@fridgechef.local");
    }

    @Test
    void reservedDomainsAndDryRunShouldSkipSmtp() {
        mailSenderService.sendStrict("user@fridgechef.local", "主题", "正文");
        mailSenderService.sendStrict("tester@sub.test", "主题", "正文");
        assertTrue(mailSenderService.sendBestEffort("demo@example.com", "摘要", "正文"));
        verify(javaMailSender, never()).send(any(SimpleMailMessage.class));

        appProperties.getMail().setDryRun(true);
        mailSenderService.sendStrict("realuser@qq.com", "主题", "正文");
        assertTrue(mailSenderService.sendBestEffort("realuser@qq.com", "摘要", "正文"));
        verify(javaMailSender, never()).send(any(SimpleMailMessage.class));
    }

    @Test
    void sendStrictShouldThrowOnFailureWhileBatchBestEffortShouldIsolateRecipientFailure() {
        doAnswer(inv -> {
            SimpleMailMessage msg = inv.getArgument(0);
            String to = msg.getTo() != null && msg.getTo().length > 0 ? msg.getTo()[0] : "";
            if ("bad@qq.com".equals(to)) {
                throw new MailSendException("bounce");
            }
            return null;
        }).when(javaMailSender).send(any(SimpleMailMessage.class));

        BusinessException strictEx = assertThrows(BusinessException.class,
                () -> mailSenderService.sendStrict("bad@qq.com", "验证码", "123456"));
        assertEquals(ErrorCode.SERVICE_UNAVAILABLE.getCode(), strictEx.getCode());

        boolean anySent = mailSenderService.sendBatchBestEffort(
                List.of("bad@qq.com", "good@qq.com"), "临期提醒", "内容");
        assertTrue(anySent);

        ArgumentCaptor<SimpleMailMessage> msgCaptor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(javaMailSender, times(3)).send(msgCaptor.capture());
        assertEquals("good@qq.com", msgCaptor.getAllValues().get(2).getTo()[0]);

        assertFalse(mailSenderService.sendBestEffort("   ", "空收件人", "内容"));
    }
}
