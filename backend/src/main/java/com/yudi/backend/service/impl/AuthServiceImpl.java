package com.yudi.backend.service.impl;

import cn.hutool.core.util.RandomUtil;
import cn.hutool.crypto.digest.BCrypt;
import cn.hutool.crypto.digest.DigestUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.yudi.backend.common.ErrorCode;
import com.yudi.backend.config.AppProperties;
import com.yudi.backend.dto.auth.ChangePasswordRequest;
import com.yudi.backend.dto.auth.LoginRequest;
import com.yudi.backend.dto.auth.RegisterRequest;
import com.yudi.backend.dto.auth.SendCodeRequest;
import com.yudi.backend.dto.auth.UpdateUserRequest;
import com.yudi.backend.entity.SysUser;
import com.yudi.backend.exception.BusinessException;
import com.yudi.backend.exception.ThrowUtils;
import com.yudi.backend.handler.AuthInterceptor;
import com.yudi.backend.mapper.SysUserMapper;
import com.yudi.backend.service.AuthService;
import com.yudi.backend.service.DietaryProfileService;
import com.yudi.backend.service.MailSenderService;
import com.yudi.backend.util.JwtUtil;
import com.yudi.backend.vo.auth.LoginVO;
import com.yudi.backend.vo.auth.UserVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 用户认证、邮箱验证码与个人资料服务实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private static final String CAPTCHA_CODE_KEY_PREFIX = "auth:captcha:code:";
    private static final String CAPTCHA_COOLDOWN_KEY_PREFIX = "auth:captcha:cooldown:";
    private static final String SCENE_REGISTER = "REGISTER";
    private static final String SCENE_LOGIN = "LOGIN";
    private static final String SCENE_RESET_PASSWORD = "RESET_PASSWORD";
    private static final Set<String> VALID_SCENES = Set.of(SCENE_REGISTER, SCENE_LOGIN, SCENE_RESET_PASSWORD);
    private static final String LOGIN_TYPE_PASSWORD = "PASSWORD";
    private static final String LOGIN_TYPE_EMAIL_CODE = "EMAIL_CODE";
    private static final String ROLE_USER = "USER";
    private static final int STATUS_ACTIVE = 1;

    private final SysUserMapper sysUserMapper;
    private final DietaryProfileService dietaryProfileService;
    private final StringRedisTemplate stringRedisTemplate;
    private final MailSenderService mailSenderService;
    private final JwtUtil jwtUtil;
    private final AppProperties appProperties;

    @Override
    public void sendCode(SendCodeRequest request) {
        ThrowUtils.throwIf(request == null || !StringUtils.hasText(request.email()), ErrorCode.PARAMETER_NULL);
        String email = normalizeEmail(request.email());
        String scene = normalizeScene(request.scene());

        if (SCENE_REGISTER.equals(scene)) {
            Long existingCount = sysUserMapper.selectCount(
                    new LambdaQueryWrapper<SysUser>().eq(SysUser::getEmail, email)
            );
            ThrowUtils.throwIf(existingCount != null && existingCount > 0,
                    ErrorCode.USER_ALREADY_EXISTS, "该邮箱已注册");
        } else {
            SysUser user = sysUserMapper.selectOne(
                    new LambdaQueryWrapper<SysUser>().eq(SysUser::getEmail, email).last("LIMIT 1")
            );
            ThrowUtils.throwIf(user == null, ErrorCode.USER_NOT_FOUND, "该邮箱尚未注册");
            ThrowUtils.throwIf(user.getStatus() == null || user.getStatus() != STATUS_ACTIVE,
                    ErrorCode.ACCOUNT_DISABLED);
        }

        String codeKey = buildCodeKey(scene, email);
        String cooldownKey = buildCooldownKey(scene, email);
        Boolean inCooldown = stringRedisTemplate.hasKey(cooldownKey);
        ThrowUtils.throwIf(Boolean.TRUE.equals(inCooldown), ErrorCode.CAPTCHA_TOO_FREQUENT);

        int codeLength = Math.max(appProperties.getAuth().getCaptchaCodeLength(), 4);
        long ttlSeconds = Math.max(appProperties.getAuth().getCaptchaTtlSeconds(), 60L);
        long cooldownSeconds = Math.max(appProperties.getAuth().getCaptchaCooldownSeconds(), 10L);
        String code = RandomUtil.randomNumbers(codeLength);

        stringRedisTemplate.opsForValue().set(codeKey, code, Duration.ofSeconds(ttlSeconds));
        stringRedisTemplate.opsForValue().set(cooldownKey, "1", Duration.ofSeconds(cooldownSeconds));

        String sceneLabel = resolveSceneLabel(scene);
        String subject = "【Yu-FridgeChef 智能冰箱】" + sceneLabel + "验证码";
        String body = "您好，您正在进行 Yu-FridgeChef 账号" + sceneLabel + "操作，本次验证码为："
                + code + "，有效期 " + (ttlSeconds / 60) + " 分钟。如非本人操作请忽略。";
        try {
            mailSenderService.sendStrict(email, subject, body);
        } catch (BusinessException e) {
            // 发信失败须回滚验证码与冷却键，避免用户被无故锁死冷却期
            rollbackCaptchaKeys(codeKey, cooldownKey);
            throw e;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserVO register(RegisterRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMETER_NULL);
        String username = request.username().trim();
        String email = normalizeEmail(request.email());
        String code = request.code().trim();

        String codeKey = buildCodeKey(SCENE_REGISTER, email);
        verifyEmailCode(codeKey, code);

        Long duplicateCount = sysUserMapper.selectCount(
                new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getUsername, username)
                        .or()
                        .eq(SysUser::getEmail, email)
        );
        ThrowUtils.throwIf(duplicateCount != null && duplicateCount > 0, ErrorCode.USER_ALREADY_EXISTS);

        SysUser user = new SysUser();
        user.setUsername(username);
        user.setEmail(email);
        user.setPasswordHash(BCrypt.hashpw(request.password()));
        user.setNickname(StringUtils.hasText(request.nickname()) ? request.nickname().trim() : username);
        user.setRole(ROLE_USER);
        user.setStatus(STATUS_ACTIVE);

        try {
            int inserted = sysUserMapper.insert(user);
            ThrowUtils.throwIf(inserted <= 0, ErrorCode.OPERATION_FAILED, "注册失败，请稍后重试");
        } catch (DuplicateKeyException e) {
            throw new BusinessException(ErrorCode.USER_ALREADY_EXISTS, ErrorCode.USER_ALREADY_EXISTS.getMessage(), e);
        }

        dietaryProfileService.initDefaultProfile(user.getId());
        stringRedisTemplate.delete(codeKey);
        return UserVO.from(user);
    }

    @Override
    public LoginVO login(LoginRequest request) {
        ThrowUtils.throwIf(request == null || !StringUtils.hasText(request.loginType()), ErrorCode.PARAMETER_NULL);
        String loginType = request.loginType().trim().toUpperCase(Locale.ROOT);

        SysUser user;
        String codeKeyToDelete = null;
        if (LOGIN_TYPE_PASSWORD.equals(loginType)) {
            ThrowUtils.throwIf(!StringUtils.hasText(request.account()) || !StringUtils.hasText(request.password()),
                    ErrorCode.PARAMETER_NULL, "账号和密码不能为空");
            String account = request.account().trim();
            String emailCandidate = account.toLowerCase(Locale.ROOT);
            user = sysUserMapper.selectOne(
                    new LambdaQueryWrapper<SysUser>()
                            .eq(SysUser::getUsername, account)
                            .or()
                            .eq(SysUser::getEmail, emailCandidate)
                            .last("LIMIT 1")
            );
            ThrowUtils.throwIf(user == null || !BCrypt.checkpw(request.password(), user.getPasswordHash()),
                    ErrorCode.PASSWORD_ERROR);
        } else if (LOGIN_TYPE_EMAIL_CODE.equals(loginType)) {
            ThrowUtils.throwIf(!StringUtils.hasText(request.email()) || !StringUtils.hasText(request.code()),
                    ErrorCode.PARAMETER_NULL, "邮箱和验证码不能为空");
            String email = normalizeEmail(request.email());
            codeKeyToDelete = buildCodeKey(SCENE_LOGIN, email);
            verifyEmailCode(codeKeyToDelete, request.code().trim());

            user = sysUserMapper.selectOne(
                    new LambdaQueryWrapper<SysUser>().eq(SysUser::getEmail, email).last("LIMIT 1")
            );
            ThrowUtils.throwIf(user == null, ErrorCode.USER_NOT_FOUND, "该邮箱尚未注册");
        } else {
            ThrowUtils.throwIf(true, ErrorCode.PARAMETER_INVALID, "登录方式仅支持 PASSWORD 或 EMAIL_CODE");
            return null;
        }

        ThrowUtils.throwIf(user.getStatus() == null || user.getStatus() != STATUS_ACTIVE,
                ErrorCode.ACCOUNT_DISABLED);

        if (codeKeyToDelete != null) {
            stringRedisTemplate.delete(codeKeyToDelete);
        }

        String token = jwtUtil.generateToken(user.getId(), user.getUsername(), user.getRole());
        return new LoginVO(token, appProperties.getJwt().getExpireSeconds(), UserVO.from(user));
    }

    @Override
    public void logout(String token) {
        JwtUtil.TokenPayload payload = jwtUtil.parseAndVerify(token);
        if (payload.expiresAt() == null) {
            return;
        }
        long remainingMillis = payload.expiresAt().getTime() - System.currentTimeMillis();
        if (remainingMillis > 0) {
            String blacklistKey = AuthInterceptor.TOKEN_BLACKLIST_KEY_PREFIX + DigestUtil.sha256Hex(token);
            stringRedisTemplate.opsForValue().set(blacklistKey, "1", Duration.ofMillis(remainingMillis));
        }
    }

    @Override
    public UserVO getCurrentUser(Long userId) {
        ThrowUtils.throwIf(userId == null, ErrorCode.NOT_LOGIN);
        SysUser user = sysUserMapper.selectById(userId);
        ThrowUtils.throwIf(user == null, ErrorCode.USER_NOT_FOUND);
        return UserVO.from(user);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserVO updateCurrentUser(Long userId, UpdateUserRequest request) {
        ThrowUtils.throwIf(userId == null, ErrorCode.NOT_LOGIN);
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMETER_NULL);

        SysUser existing = sysUserMapper.selectById(userId);
        ThrowUtils.throwIf(existing == null, ErrorCode.USER_NOT_FOUND);

        SysUser toUpdate = new SysUser();
        toUpdate.setId(userId);
        boolean changed = false;
        if (request.nickname() != null) {
            ThrowUtils.throwIf(request.nickname().isBlank(), ErrorCode.PARAMETER_INVALID, "昵称不能为空白字符");
            toUpdate.setNickname(request.nickname().trim());
            changed = true;
        }
        if (request.avatarUrl() != null) {
            toUpdate.setAvatarUrl(request.avatarUrl().trim());
            changed = true;
        }
        if (changed) {
            int updated = sysUserMapper.updateById(toUpdate);
            ThrowUtils.throwIf(updated <= 0, ErrorCode.OPERATION_FAILED, "更新个人资料失败");
        }
        return UserVO.from(sysUserMapper.selectById(userId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changePassword(Long userId, ChangePasswordRequest request) {
        ThrowUtils.throwIf(userId == null, ErrorCode.NOT_LOGIN);
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMETER_NULL);

        SysUser existing = sysUserMapper.selectById(userId);
        ThrowUtils.throwIf(existing == null, ErrorCode.USER_NOT_FOUND);
        ThrowUtils.throwIf(!BCrypt.checkpw(request.oldPassword(), existing.getPasswordHash()),
                ErrorCode.OLD_PASSWORD_ERROR);
        ThrowUtils.throwIf(request.oldPassword().equals(request.newPassword()),
                ErrorCode.PARAMETER_INVALID, "新密码不能与原密码相同");

        SysUser toUpdate = new SysUser();
        toUpdate.setId(userId);
        toUpdate.setPasswordHash(BCrypt.hashpw(request.newPassword()));
        int updated = sysUserMapper.updateById(toUpdate);
        ThrowUtils.throwIf(updated <= 0, ErrorCode.OPERATION_FAILED, "修改密码失败");
    }

    private void verifyEmailCode(String codeKey, String code) {
        String cachedCode = stringRedisTemplate.opsForValue().get(codeKey);
        ThrowUtils.throwIf(!StringUtils.hasText(cachedCode), ErrorCode.CAPTCHA_EXPIRED);
        ThrowUtils.throwIf(!cachedCode.equals(code), ErrorCode.CAPTCHA_INVALID);
    }

    private void rollbackCaptchaKeys(String codeKey, String cooldownKey) {
        try {
            stringRedisTemplate.delete(List.of(codeKey, cooldownKey));
        } catch (Exception rollbackEx) {
            log.warn("回滚验证码 Redis 键失败：codeKey={}", codeKey, rollbackEx);
        }
    }

    private static String normalizeScene(String rawScene) {
        String scene = rawScene.trim().toUpperCase(Locale.ROOT);
        ThrowUtils.throwIf(!VALID_SCENES.contains(scene),
                ErrorCode.PARAMETER_INVALID, "验证码场景仅支持 REGISTER / LOGIN / RESET_PASSWORD");
        return scene;
    }

    private static String resolveSceneLabel(String scene) {
        return switch (scene) {
            case SCENE_REGISTER -> "注册";
            case SCENE_LOGIN -> "登录";
            case SCENE_RESET_PASSWORD -> "重置密码";
            default -> throw new IllegalStateException("未处理的验证码场景: " + scene);
        };
    }

    private static String buildCodeKey(String scene, String email) {
        return CAPTCHA_CODE_KEY_PREFIX + scene + ":" + email;
    }

    private static String buildCooldownKey(String scene, String email) {
        return CAPTCHA_COOLDOWN_KEY_PREFIX + scene + ":" + email;
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
