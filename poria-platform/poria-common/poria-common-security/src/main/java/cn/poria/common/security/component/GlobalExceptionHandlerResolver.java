package cn.poria.common.security.component;

import cn.hutool.core.util.StrUtil;
import cn.poria.common.core.constant.CommonConstants;
import cn.poria.common.core.exception.ServiceException;
import cn.poria.common.core.util.R;
import cn.poria.common.security.xss.core.XssValidationException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.apache.skywalking.apm.toolkit.trace.TraceContext;
import org.slf4j.MDC;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.HandlerMapping;

import java.util.List;

/** 统一 Spring MVC 的异常响应，业务失败保留原错误码，系统异常只返回追踪信息。 */
@Slf4j
@RestControllerAdvice
@Order
public class GlobalExceptionHandlerResolver {

    @ExceptionHandler(XssValidationException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public R<Void> handleXssValidation() {
        return R.failed(XssValidationException.MESSAGE);
    }

    @ExceptionHandler(ServiceException.class)
    @ResponseStatus(HttpStatus.OK)
    public R<Void> handleServiceException(ServiceException e) {
        int code = e.getCode() == null ? CommonConstants.FAIL : e.getCode();
        return R.restResult(null, code, e.getMessage());
    }

    /** 请求体校验异常也继承 BindException，与表单绑定共用处理逻辑。 */
    @ExceptionHandler(BindException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public R<Void> handleBindException(BindException e) {
        return validationFailure(e.getAllErrors());
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<R<?>> handleMethodValidationException(HandlerMethodValidationException e) {
        // 返回值校验失败属于服务端错误，不能当作请求参数错误。
        if (e.isForReturnValue()) {
            return ResponseEntity.internalServerError().body(handleGlobalException(e));
        }
        return ResponseEntity.badRequest().body(validationFailure(e.getAllErrors()));
    }

    private R<Void> validationFailure(List<? extends MessageSourceResolvable> errors) {
        MessageSourceResolvable first = errors.isEmpty() ? null : errors.getFirst();
        if (first instanceof FieldError field && field.isBindingFailure()) {
            if (field.contains(XssValidationException.class)) {
                return handleXssValidation();
            }
            log.warn("请求参数类型错误，字段 {}", field.getField());
            return R.failed("请求参数类型错误");
        }
        log.warn("请求参数校验失败，错误数 {}", errors.size());
        String message = first == null ? null : first.getDefaultMessage();
        return R.failed(StrUtil.blankToDefault(message, "参数校验失败"));
    }

    @ExceptionHandler({MissingServletRequestParameterException.class, MissingServletRequestPartException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public R<Void> handleMissingParameter(HttpServletRequest request) {
        log.warn("缺少必要请求参数，接口 {}", request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE));
        return R.failed("缺少必要请求参数");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public R<Void> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        if (e.contains(XssValidationException.class)) {
            return handleXssValidation();
        }
        log.warn("请求参数类型错误，参数名 {}", e.getName());
        return R.failed("请求参数类型错误");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public R<Void> handleUnreadableMessage(HttpServletRequest request, HttpMessageNotReadableException e) {
        if (e.contains(XssValidationException.class)) {
            return handleXssValidation();
        }
        log.warn("请求信息解析错误，接口 {}", request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE));
        return R.failed("请求信息解析错误");
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<R<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException e) {
        log.warn("请求方式 {} 不支持", e.getMethod());
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).headers(e.getHeaders()).body(R.failed("请求方式不支持"));
    }

    @ExceptionHandler(AccessDeniedException.class)
    @ResponseStatus(HttpStatus.FORBIDDEN)
    public R<Void> handleAccessDenied() {
        return R.failed("无效的权限");
    }

    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public R<String> handleGlobalException(Exception e) {
        log.error("服务器内部错误", e);
        String traceId = TraceContext.traceId();
        String tid;
        if (StrUtil.isBlank(traceId) || "N/A".equals(traceId)) {
            String mdcId = MDC.get("tid");
            tid = StrUtil.isBlank(mdcId) ? null : "Tid:" + mdcId;
        } else {
            tid = "TID:" + traceId;
        }
//        JSONObject log = JSONUtil.createObj()
//                .set("service", System.getProperty("spring.application.name", "unknown-service"))
//                .set("userId", SecurityUtils.getSId())
//                .set("clientId", SecurityUtils.getUser().getLoginType())
//                .set("errorMsg", e.getMessage())
//                .set("traceId", tid)
//                .set("createTime",new Date())
//                .set("status", 0);
//        KafkaUtil.send(PlatAuthConstant.LOG_SYS_ERROR_LOG_TOPIC, JSONUtil.toJsonStr(log));
        return R.failed(tid, "服务器内部错误");
    }
}
