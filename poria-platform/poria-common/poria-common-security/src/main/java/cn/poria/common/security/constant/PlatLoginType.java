package cn.poria.common.security.constant;

/**
 * 区分管理端、内部调用和小程序等登录渠道。
 *
 * @author zhangchunlei
 * @date 2021年06月05日 12:03 下午
 */
public interface PlatLoginType {

    String ADMIN_PASSWORD = "ADMIN_PWD";

    String PLAT_INNER_DEFAULT = "PLAT_INNER_DEFAULT";

    String USER_PASSWORD = "USER_PWD";

    /** 微信小程序登录。 */
    String MA_USER = "MA_USER";

    /** 微信小程序内部自动登录。 */
    String MA_USER_INNER = "MA_USER_INNER";
}
