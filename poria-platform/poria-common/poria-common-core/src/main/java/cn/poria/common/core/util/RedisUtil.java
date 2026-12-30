package cn.poria.common.core.util;

import org.springframework.data.redis.core.RedisTemplate;

import java.util.Collection;

/**
 * 使用项目的 RedisTemplate 读写 Hash，键和字段名使用字符串序列化。
 */
public class RedisUtil {

    public static RedisTemplate<String, Object> redisTemplate = SpringContextHolder.getBean("redisTemplate");

    public static void pushHash(String key, String field, Object value) {
        redisTemplate.opsForHash().put(key, field, value);
    }

    public static void removeHash(String key, String field) {
        redisTemplate.opsForHash().delete(key, field);
    }

    public static Collection<Object> hashSet(String key) {
        return redisTemplate.opsForHash().values(key);
    }
}
