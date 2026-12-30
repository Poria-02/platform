package cn.poria.common.core.requestlock;

import cn.hutool.core.util.StrUtil;
import cn.poria.common.core.config.RedissonConfig;
import cn.poria.common.core.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.core.StandardReflectionParameterNameDiscoverer;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;

/**
 * 解析请求锁的键表达式，通过 Redisson 获取锁并在方法执行结束后释放。
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
@AutoConfigureAfter(RedissonConfig.class)
@ConditionalOnBean(RedissonClient.class)
public class RequestLockAspect {

    private final ExpressionParser parser = new SpelExpressionParser();
    private final ParameterNameDiscoverer parameterNames = new StandardReflectionParameterNameDiscoverer();
    private final RedissonClient redissonClient;

    @Around("@annotation(requestLock)")
    public Object invoked(ProceedingJoinPoint point, RequestLock requestLock) throws Throwable {
        Method method = ((MethodSignature) point.getSignature()).getMethod();
        MethodBasedEvaluationContext context = new MethodBasedEvaluationContext(
                point.getTarget(), method, point.getArgs(), parameterNames);
        String key = parser.parseExpression(requestLock.key()).getValue(context, String.class);
        if (StrUtil.isBlank(key)) {
            throw new ServiceException("无法处理当前请求");
        }

        RLock lock = redissonClient.getLock(key);
        if (!lock.tryLock(requestLock.waitTime(), requestLock.leaseTime(), TimeUnit.SECONDS)) {
            throw new ServiceException("当前已有正在处理的请求,请稍后再试");
        }
        try {
            return point.proceed();
        } catch (Exception e) {
            log.info("请求锁内的方法执行失败", e);
            throw new ServiceException(e.getMessage());
        } finally {
            // 业务耗时可能超过租期，此时锁可能已由其他请求持有。
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }
}
