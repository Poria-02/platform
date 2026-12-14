package cn.poria.auth.service;

import cn.poria.common.core.constant.CacheConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.util.List;

/** 一次性消费网关生成的验证码，成功与失败都需要重新获取。 */
@Service
@RequiredArgsConstructor
public class VerifyCodeService {

    private final StringRedisTemplate redisTemplate;

    public void checkVerifyCode(String randomStr, String code) {
        if (!StringUtils.hasText(randomStr) || randomStr.length() > 128 || !StringUtils.hasText(code)
                || !code.equals(consume(CacheConstants.DEFAULT_CODE_KEY + randomStr))) {
            throw new BadCredentialsException("验证码错误或已失效");
        }
    }

    public void checkAdminSmsVerifyCode(String mobile, String type, String code) {
        if (!StringUtils.hasText(code)
                || !code.equals(consume(CacheConstants.smsCodeKey(type, mobile)))) {
            throw new BadCredentialsException("验证码错误或已失效");
        }
    }

    /** 测试环境的 Redis 不支持 GETDEL，用同一个事务读出并删除，避免并发校验重复通过。 */
    private String consume(String key) {
        byte[] encoded = key.getBytes(StandardCharsets.UTF_8);
        return redisTemplate.execute((RedisCallback<String>) connection -> {
            connection.multi();
            connection.stringCommands().get(encoded);
            connection.keyCommands().del(encoded);
            List<Object> result = connection.exec();
            if (result == null || result.size() != 2 || !(result.getFirst() instanceof byte[] value)) {
                return null;
            }
            return new String(value, StandardCharsets.UTF_8);
        });
    }
}
