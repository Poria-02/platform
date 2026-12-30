package cn.poria.auth.support.plat;

/**
 * 区分登录失败、账号不存在和密码过期的响应码。
 *
 * @author zhangchunlei
 * @date 2021年07月26日 11:55 上午
 */
public interface LoginErrorCodeConstant {

    int ERROR = 401;

    int USER_NOT_EXIST = 601;

    int ACCOUNT_PWD_EXPIRE = 602;
}
