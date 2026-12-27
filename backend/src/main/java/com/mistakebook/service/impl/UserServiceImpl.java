package com.mistakebook.service.impl;

import com.mistakebook.dto.*;
import com.mistakebook.entity.User;
import com.mistakebook.repository.UserRepository;
import com.mistakebook.service.UserService;
import com.mistakebook.util.JwtUtil;
import com.mistakebook.util.PasswordUtil;
import com.mistakebook.util.RedisService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final JwtUtil jwtUtil;
    private final RedisService redisService;
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @Value("${jwt.expiration:604800000}")
    private long jwtExpiration;

    // Redis key 前缀
    private static final String TOKEN_PREFIX = "token:";

    @Override
    @Transactional
    public UserResponse register(RegisterRequest request) {
        log.info("用户注册: username={}, grade={}, gender={}", 
                request.getUsername(), request.getGrade(), request.getGender());
        
        // 检查用户名是否已存在
        if (userRepository.existsByUsername(request.getUsername())) {
            log.warn("用户名已存在: username={}", request.getUsername());
            throw new RuntimeException("用户名已存在");
        }

        // 解密前端传来的密码
        String rawPassword = PasswordUtil.decryptPassword(request.getPassword());
        log.debug("密码解密完成: username={}", request.getUsername());

        // 创建用户
        User user = new User();
        user.setUsername(request.getUsername());
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setGrade(request.getGrade());
        user.setGender(request.getGender());

        User saved = userRepository.save(user);
        log.info("用户注册成功: id={}, username={}", saved.getId(), saved.getUsername());
        return convertToResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        log.info("用户登录: username={}", request.getUsername());
        
        // 查找用户
        User user = userRepository.findByUsername(request.getUsername())
                .orElseThrow(() -> {
                    log.warn("用户不存在: username={}", request.getUsername());
                    return new RuntimeException("用户名或密码错误");
                });

        // 解密前端传来的密码
        String rawPassword = PasswordUtil.decryptPassword(request.getPassword());
        
        // 验证密码
        if (!passwordEncoder.matches(rawPassword, user.getPassword())) {
            log.warn("密码错误: username={}", request.getUsername());
            throw new RuntimeException("用户名或密码错误");
        }

        // 生成 Token
        String token = jwtUtil.generateToken(user.getId(), user.getUsername());

        // 将 Token 存入 Redis，过期时间与 JWT 一致
        // key 带 token 指纹 → 支持多设备同时在线（原实现只存 token:{userId}，
        // 导致任一设备重新登录会立刻把其他已登录会话挤下线）
        String redisKey = tokenKey(user.getId(), token);
        redisService.set(redisKey, user.getId().toString(), jwtExpiration, TimeUnit.MILLISECONDS);
        log.info("Token已存入Redis: userId={}, redisKey={}", user.getId(), redisKey);

        UserResponse userResponse = convertToResponse(user);
        log.info("用户登录成功: userId={}, username={}", user.getId(), user.getUsername());
        return new LoginResponse(token, userResponse);
    }

    @Override
    public void logout(Long userId, String token) {
        log.info("用户退出登录: userId={}", userId);
        // 仅删除当前会话的 key，其他设备不受影响
        Boolean deleted = redisService.delete(tokenKey(userId, token));
        log.info("Token已从Redis删除: userId={}, deleted={}", userId, deleted);
    }

    @Override
    public void logoutAll(Long userId) {
        long removed = redisService.deleteByPattern(TOKEN_PREFIX + userId + ":*");
        log.info("已退出全部设备: userId={}, removed={}", userId, removed);
    }

    /**
     * 验证 Token 是否有效（在 Redis 中存在）
     */
    public boolean isTokenValid(Long userId, String token) {
        boolean valid = redisService.get(tokenKey(userId, token)) != null;
        log.debug("Token验证: userId={}, valid={}", userId, valid);
        return valid;
    }

    /**
     * Redis 中该会话的 key：token:{userId}:{token哈希前16位}
     * 用 hash 而不是原 token，避免 Redis 里出现明文凭据
     */
    private String tokenKey(Long userId, String token) {
        String digest = sha256Hex(token).substring(0, 16);
        return TOKEN_PREFIX + userId + ":" + digest;
    }

    private String sha256Hex(String raw) {
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] bytes = md.digest(raw.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getUserInfo(Long userId) {
        log.debug("获取用户信息: userId={}", userId);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> {
                    log.error("用户不存在: userId={}", userId);
                    return new RuntimeException("用户不存在");
                });
        return convertToResponse(user);
    }

    private UserResponse convertToResponse(User user) {
        UserResponse response = new UserResponse();
        response.setId(user.getId());
        response.setUsername(user.getUsername());
        response.setGrade(user.getGrade());
        response.setGradeName(UserResponse.gradeToName(user.getGrade()));
        response.setGender(user.getGender());
        response.setGenderName(UserResponse.genderToName(user.getGender()));
        response.setCreateTime(user.getCreateTime());
        return response;
    }
}
