package cn.poria.common.security.service;

import lombok.Getter;
import lombok.Setter;

/**
 * 浏览器提交的渠道凭据。flow 对应认证中心保存的授权请求，客户端及权限范围由服务端确定。
 */
@Getter
@Setter
public class PlatLoginModel {

    private String flow;
    private String loginType;
    private String username;
    private String password;
    private String verifyCode;
    private String randomStr;
}
