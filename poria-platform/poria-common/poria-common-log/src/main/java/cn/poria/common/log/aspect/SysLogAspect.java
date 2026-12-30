package cn.poria.common.log.aspect;

import cn.poria.common.log.annotation.SysLog;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/** 记录标注了 @SysLog 的方法耗时，业务返回值和异常原样传递。 */
@Slf4j
@Aspect
@Component
public class SysLogAspect {

    @Around("@annotation(sysLog)")
    public Object around(ProceedingJoinPoint point, SysLog sysLog) throws Throwable {
        long start = System.nanoTime();
        String exception = null;
        try {
            return point.proceed();
        } catch (Throwable ex) {
            exception = ex.getClass().getSimpleName();
            throw ex;
        } finally {
            long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            log.debug("操作={}，方法={}，耗时={}ms，结果={}", sysLog.value(), point.getSignature(),
                    elapsed, exception == null ? "正常返回" : exception);

            // 操作日志暂不投递 Kafka，停用期间不读取和序列化请求参数。
            // cn.poria.common.log.service.SysLog logVo = SysLogUtils.getSysLog();
            // logVo.setTitle(sysLog.value());
            // logVo.setTime(elapsed);
            // logVo.setException(exception);
            // KafkaUtil.send(SysLogConstant.SYS_LOG_KAFKA_TOPIC, JSONUtil.toJsonStr(logVo));
        }
    }
}
