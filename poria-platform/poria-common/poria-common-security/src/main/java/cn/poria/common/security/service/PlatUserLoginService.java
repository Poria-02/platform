package cn.poria.common.security.service;

/**
 * 自定义登录渠道扩展点。实现类校验自己的凭据并组装统一身份，授权码和令牌交给授权服务器签发。
 */
public interface PlatUserLoginService {

    String SERVICE_ID = "platUserLoginServiceImplOf";

    PlatUser authenticate(PlatLoginModel model);
}
