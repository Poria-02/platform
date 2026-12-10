package cn.poria.auth.utils;

import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Component
public class PwdLockUtil {

    private static final PasswordEncoder ENCODER = new BCryptPasswordEncoder();
    private static final int MAX_FAILURES = 5;
    private static final Duration FAILURE_WINDOW = Duration.ofMinutes(10);
    private static final Duration LOCK_DURATION = Duration.ofHours(8);

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    @Autowired
    private RedissonClient redissonClient;

    public void preProcessing(String cacheKey) {
        readAttempts(cacheKey);
    }

    public void postProcessing(String credentials, String password, String cacheKey) {
        boolean matches = ENCODER.matches(credentials, password);
        RLock lock = redissonClient.getLock(cacheKey + ":update");
        lock.lock();
        try {
            Object attempts = readAttempts(cacheKey);
            if (matches) {
                redisTemplate.delete(cacheKey);
                return;
            }

            long now = redisTemplate.execute((RedisCallback<Long>) connection -> connection.serverCommands().time());
            List<Long> failures = recentFailures(cacheKey, attempts, now);
            failures.add(now);

            if (failures.size() == 1) {
                redisTemplate.opsForValue().set(cacheKey, failures, FAILURE_WINDOW);
            } else {
                boolean locked = failures.size() >= MAX_FAILURES;
                boolean updated = Boolean.TRUE.equals(redisTemplate.opsForValue().setIfPresent(cacheKey,
                        locked ? "true" : failures, locked ? LOCK_DURATION : FAILURE_WINDOW));
                // 读取后若管理员已解锁或记录已到期，只计入当前这一次。
                if (!updated) {
                    redisTemplate.opsForValue().set(cacheKey, List.of(now), FAILURE_WINDOW);
                }
            }
        } finally {
            lock.unlock();
        }
        throw new BadCredentialsException("用户名或密码错误");
    }

    private Object readAttempts(String cacheKey) {
        // multiGet 遇到旧版 Redis 列表返回空值，也能读取原有的锁定标记。
        Object attempts = redisTemplate.opsForValue().multiGet(List.of(cacheKey)).getFirst();
        if ("true".equals(attempts)) {
            throw new BadCredentialsException("用户名或密码错误");
        }
        return attempts;
    }

    private List<Long> recentFailures(String cacheKey, Object attempts, long now) {
        List<?> previous = List.of();
        if (attempts instanceof List<?> timestamps) {
            previous = timestamps;
        } else if (attempts == null) {
            // 上一版在 Redis 列表尾部追加毫秒时间戳；更早的整数计数没有时间信息。
            previous = stringRedisTemplate.opsForList().range(cacheKey, -MAX_FAILURES + 1, -1);
        }
        List<Long> failures = new ArrayList<>(MAX_FAILURES);
        for (Object timestamp : previous) {
            long time = Long.parseLong(timestamp.toString());
            if (time > now - FAILURE_WINDOW.toMillis()) {
                failures.add(time);
            }
        }
        return failures;
    }
}
