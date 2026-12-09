package cn.poria.common.core.util;

import org.springframework.data.redis.core.RedisTemplate;

import java.util.Collection;

/**
 * 封装 Redis Hash 字段的写入、删除及全部值的读取。
 */
public class RedisUtil {

    public static RedisTemplate redisTemplate = SpringContextHolder.getBean(RedisTemplate.class);

    public static void pushHash(String key, String field, Object value){
        redisTemplate.opsForHash().put(key,field,value);

    }

    public static void removeHash(String key, String field){
        redisTemplate.opsForHash().delete(key,field);
    }

    public static Collection hashSet(String key){
        return redisTemplate.opsForHash().entries(key).values();
    }

}
