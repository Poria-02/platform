package cn.poria.common.core.requestlock;

import cn.hutool.core.util.StrUtil;
import cn.poria.common.core.exception.ServiceException;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.core.StandardReflectionParameterNameDiscoverer;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.concurrent.TimeUnit;

/**
 * 解析请求锁的键表达式，通过 Redisson 获取锁并在方法执行结束后释放。
 */
@Slf4j
@Aspect
@Component
@ConditionalOnBean(RedissonClient.class)
public class RequestLockAspect {

    private ExpressionParser parser = new SpelExpressionParser();

    private ParameterNameDiscoverer parameterNameDiscoverer = new StandardReflectionParameterNameDiscoverer();

    @Autowired
    private RedissonClient redissonClient;

    @Around("@annotation(requestLock)")
    public Object invoked(ProceedingJoinPoint point,RequestLock requestLock) throws Throwable {
        Object[] args = point.getArgs();
        Method method = ((MethodSignature) point.getSignature()).getMethod();
        String spel = requestLock.key();
        String[] params = parameterNameDiscoverer.getParameterNames(method);
        EvaluationContext context = new StandardEvaluationContext();
        for (int len = 0; len < params.length; len++) {
            context.setVariable(params[len], args[len]);
        }
        Expression expression = parser.parseExpression(spel);
        String key = expression.getValue(context, String.class);

        if(StrUtil.isBlank(key)){
            throw new ServiceException("无法处理当前请求");
        }

        RLock lock = redissonClient.getLock(key);
        Boolean isLock = lock.tryLock(requestLock.waitTime(),requestLock.leaseTime(),TimeUnit.SECONDS);
        if(!isLock){
            throw new ServiceException("当前已有正在处理的请求,请稍后再试");
        }
        //调用目标方法
        try{
            return point.proceed();
        }catch (Exception e){
        	log.info("异常信息",e);
            throw new ServiceException(e.getMessage());
        }finally {
            //释放锁
            lock.unlock();
        }
    }


}
