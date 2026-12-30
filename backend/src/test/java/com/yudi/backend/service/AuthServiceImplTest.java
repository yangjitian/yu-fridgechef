package com.yudi.backend.service;

import cn.hutool.crypto.digest.BCrypt;
import cn.hutool.crypto.digest.DigestUtil;
import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.config.AppProperties;
import com.yudi.backend.dto.auth.LoginRequest;
import com.yudi.backend.dto.auth.RegisterRequest;
import com.yudi.backend.dto.auth.SendCodeRequest;
import com.yudi.backend.entity.SysUser;
import com.yudi.backend.exception.BusinessException;
import com.yudi.backend.handler.AuthInterceptor;
import com.yudi.backend.mapper.SysUserMapper;
import com.yudi.backend.service.impl.AuthServiceImpl;
import com.yudi.backend.util.JwtUtil;
import com.yudi.backend.vo.auth.LoginVO;
import com.yudi.backend.vo.auth.UserVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock
    private SysUserMapper sysUserMapper;

    @Mock
    private DietaryProfileService dietaryProfileService;

    @Mock
    private StringRedisTemplate stringRedisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private ObjectProvider<JavaMailSender> mailSenderProvider;

    @Mock
    private JavaMailSender javaMailSender;

    private JwtUtil jwtUtil;
    private AuthServiceImpl authService;

    @BeforeEach
    void setUp() {
        AppProperties props = new AppProperties();
        props.getJwt().setSecret("auth-service-test-secret-key-at-least-32-chars");
        props.getJwt().setExpireDays(7L);
        jwtUtil = new JwtUtil(props);

        lenient().when(stringRedisTemplate.opsForValue()).thenReturn(valueOperations);
        MailSenderService mailSenderService = new MailSenderService(mailSenderProvider, props);
        ReflectionTestUtils.setField(mailSenderService, "mailFrom", "noreply@fridgechef.local");
        authService = new AuthServiceImpl(
                sysUserMapper,
                dietaryProfileService,
                stringRedisTemplate,
                mailSenderService,
                jwtUtil,
                props
        );
    }

    @Test
    void sendCodeShouldEnforceCooldownAndSkipSmtpForReservedTestDomain() {
        when(sysUserMapper.selectCount(any())).thenReturn(0L);
        when(stringRedisTemplate.hasKey("auth:captcha:cooldown:REGISTER:alice@fridgechef.local")).thenReturn(true);

        BusinessException freqEx = assertThrows(BusinessException.class,
                () -> authService.sendCode(new SendCodeRequest("alice@fridgechef.local", "REGISTER")));
        assertEquals(ErrorCode.CAPTCHA_TOO_FREQUENT.getCode(), freqEx.getCode());

        when(stringRedisTemplate.hasKey("auth:captcha:cooldown:REGISTER:alice@fridgechef.local")).thenReturn(false);
        authService.sendCode(new SendCodeRequest("alice@fridgechef.local", "REGISTER"));

        verify(valueOperations).set(eq("auth:captcha:code:REGISTER:alice@fridgechef.local"), anyString(), eq(Duration.ofSeconds(300)));
        verify(valueOperations).set("auth:captcha:cooldown:REGISTER:alice@fridgechef.local", "1", Duration.ofSeconds(60));
        verify(mailSenderProvider, never()).getIfAvailable();
    }

    @Test
    void sendCodeShouldRollbackRedisKeysWhenMailFails() {
        when(sysUserMapper.selectCount(any())).thenReturn(0L);
        when(stringRedisTemplate.hasKey("auth:captcha:cooldown:REGISTER:realuser@qq.com")).thenReturn(false);
        when(mailSenderProvider.getIfAvailable()).thenReturn(javaMailSender);
        doThrow(new MailSendException("smtp down")).when(javaMailSender).send(any(SimpleMailMessage.class));

        BusinessException ex = assertThrows(BusinessException.class,
                () -> authService.sendCode(new SendCodeRequest("realuser@qq.com", "REGISTER")));
        assertEquals(ErrorCode.SERVICE_UNAVAILABLE.getCode(), ex.getCode());
        verify(stringRedisTemplate).delete(List.of(
                "auth:captcha:code:REGISTER:realuser@qq.com",
                "auth:captcha:cooldown:REGISTER:realuser@qq.com"
        ));
    }

    @Test
    void registerShouldCreateUserInitProfileAndConsumeCaptcha() {
        when(valueOperations.get("auth:captcha:code:REGISTER:bob@fridgechef.local")).thenReturn("123456");
        when(sysUserMapper.selectCount(any())).thenReturn(0L);
        when(sysUserMapper.insert(any(SysUser.class))).thenAnswer(inv -> {
            SysUser u = inv.getArgument(0);
            u.setId(10L);
            return 1;
        });

        UserVO vo = authService.register(new RegisterRequest(
                "bob", "bob@fridgechef.local", "Secret123", null, "123456"));

        assertEquals(10L, vo.id());
        assertEquals("bob", vo.username());
        assertEquals("bob", vo.nickname());
        assertEquals("USER", vo.role());

        ArgumentCaptor<SysUser> userCaptor = ArgumentCaptor.forClass(SysUser.class);
        verify(sysUserMapper).insert(userCaptor.capture());
        assertTrue(BCrypt.checkpw("Secret123", userCaptor.getValue().getPasswordHash()));
        verify(dietaryProfileService).initDefaultProfile(10L);
        verify(stringRedisTemplate).delete("auth:captcha:code:REGISTER:bob@fridgechef.local");
    }

    @Test
    void loginShouldSupportPasswordAndEmailCodeAndBlockDisabledUser() {
        SysUser user = new SysUser();
        user.setId(21L);
        user.setUsername("dorm_chef");
        user.setEmail("chef@fridgechef.local");
        user.setPasswordHash(BCrypt.hashpw("Pass1234"));
        user.setNickname("小厨");
        user.setRole("USER");
        user.setStatus(1);
        when(sysUserMapper.selectOne(any())).thenReturn(user);

        LoginVO pwdLogin = authService.login(new LoginRequest("PASSWORD", "dorm_chef", "Pass1234", null, null));
        assertNotNull(pwdLogin.token());
        assertEquals("dorm_chef", pwdLogin.user().username());

        BusinessException wrongPwd = assertThrows(BusinessException.class,
                () -> authService.login(new LoginRequest("PASSWORD", "dorm_chef", "WrongPwd", null, null)));
        assertEquals(ErrorCode.PASSWORD_ERROR.getCode(), wrongPwd.getCode());

        when(valueOperations.get("auth:captcha:code:LOGIN:chef@fridgechef.local")).thenReturn("654321");
        LoginVO codeLogin = authService.login(new LoginRequest("EMAIL_CODE", null, null, "chef@fridgechef.local", "654321"));
        assertNotNull(codeLogin.token());
        verify(stringRedisTemplate).delete("auth:captcha:code:LOGIN:chef@fridgechef.local");

        user.setStatus(0);
        BusinessException disabled = assertThrows(BusinessException.class,
                () -> authService.login(new LoginRequest("PASSWORD", "dorm_chef", "Pass1234", null, null)));
        assertEquals(ErrorCode.ACCOUNT_DISABLED.getCode(), disabled.getCode());
    }

    @Test
    void logoutShouldWriteBlacklistWithRemainingTtl() {
        String token = jwtUtil.generateToken(33L, "logout_user", "USER");
        authService.logout(token);

        String expectedKey = AuthInterceptor.TOKEN_BLACKLIST_KEY_PREFIX + DigestUtil.sha256Hex(token);
        verify(valueOperations).set(eq(expectedKey), eq("1"), any(Duration.class));
    }
}
