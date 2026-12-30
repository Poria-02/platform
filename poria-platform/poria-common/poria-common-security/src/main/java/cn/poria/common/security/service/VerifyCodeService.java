package cn.poria.common.security.service;

import cn.poria.common.core.constant.CacheConstants;
import cn.poria.common.core.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.redisson.client.codec.StringCodec;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.util.StringUtils;

/**
 * 登录、过期改密和短信发送共用的验证码校验。
 * 使用 StringCodec 读取网关和用户服务以字符串写入的验证码，保留前导零。
 */
@RequiredArgsConstructor
public class VerifyCodeService {

    private static final String INVALID_CODE = "验证码错误或已失效";

    private final RedissonClient redissonClient;

    public void checkVerifyCode(String randomStr, String code) {
        if (!StringUtils.hasText(randomStr) || randomStr.length() > 128 || randomStr.contains("|")
                || code == null || code.length() > 16) {
            throw new BadCredentialsException(INVALID_CODE);
        }
        checkOnce(CacheConstants.DEFAULT_CODE_KEY + randomStr, code);
    }

    public void checkAdminSmsVerifyCode(String mobile, String type, String code) {
        checkOnce(CacheConstants.smsCodeKey(type, mobile), code);
    }

    /** 登录和过期改密只允许尝试一次，输入错误也要重新获取验证码。 */
    private void checkOnce(String key, String code) {
        RBucket<String> bucket = redissonClient.getBucket(key, StringCodec.INSTANCE);
        if (!StringUtils.hasText(code) || !code.equals(bucket.getAndDelete())) {
            throw new BadCredentialsException(INVALID_CODE);
        }
    }

    /** 发短信前仅在图形验证码匹配时删除，输错可以重试。 */
    public void checkImageCodeForSms(String randomStr, String code) {
        String key = CacheConstants.DEFAULT_CODE_KEY + randomStr;
        RBucket<String> bucket = redissonClient.getBucket(key, StringCodec.INSTANCE);
        if (StringUtils.hasLength(code) && bucket.compareAndSet(code, null)) {
            return;
        }
        if (!StringUtils.hasLength(bucket.get())) {
            throw new ServiceException("验证码已发送，五分钟之内不能重复发送！");
        }
        throw new ServiceException("验证码不合法");
    }
}
