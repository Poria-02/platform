package cn.poria.common.core.constant;

/**
 * 定义 OAuth2 授权、令牌、验证码和服务间认证使用的常量。
 */
public interface SecurityConstants {

    /** 刷新令牌使用的授权类型。 */
    String REFRESH_TOKEN = "refresh_token";

    /** 图形验证码有效期，单位为秒。 */
    int CODE_TIME = 60;

    /** 验证码长度。 */
    String CODE_SIZE = "4";

    /** 将角色 ID 转为权限标识时使用的前缀。 */
    String ROLE = "ROLE_";

    String OAUTH_PREFIX = "oauth:";

    /** 内部调用的来源标识值。 */
    String FROM_IN = "Y";

    /** 标识调用来源的请求头名称。 */
    String FROM = "from";

    /** Feign 声明内部调用时使用的完整请求头。 */
    String HEADER_FROM_IN = FROM + "=" + FROM_IN;

    /** 令牌请求路径。 */
    String OAUTH_TOKEN_URL = "/oauth/token";

    /** 短信登录路径。 */
    String SMS_TOKEN_URL = "/mobile/token/sms";

    /** 手机号登录使用的应用标识。 */
    String APP = "app";

    String PLAT = "plat";

    /** 标识使用 BCrypt 的密码编码前缀。 */
    String BCRYPT = "{bcrypt}";

    /** 标识未编码的明文密码。 */
    String NOOP = "{noop}";

    /** 第三方账号登录路径。 */
    String SOCIAL_TOKEN_URL = "/mobile/token/social";

    /** 移动端登录路径匹配规则。 */
    String MOBILE_TOKEN_URL = "/mobile/token/*";

    /** 微信网页授权码换取访问令牌和 OpenID 的地址。 */
    String WX_AUTHORIZATION_CODE_URL = "https://api.weixin.qq.com/sns/oauth2/access_token" +
        "?appid=%s&secret=%s&code=%s&grant_type=authorization_code";

    /** 微信小程序登录凭证换取会话信息的地址。 */
    String MINI_APP_AUTHORIZATION_CODE_URL = "https://api.weixin.qq.com/sns/jscode2session" +
        "?appid=%s&secret=%s&js_code=%s&grant_type=authorization_code";

    /** 码云授权码换取令牌的地址。 */
    String GITEE_AUTHORIZATION_CODE_URL = "https://gitee.com/oauth/token?grant_type=" +
        "authorization_code&code=%S&client_id=%s&redirect_uri=" + "%s&client_secret=%s";

    /** 开源中国授权码换取令牌的地址。 */
    String OSC_AUTHORIZATION_CODE_URL = "https://www.oschina.net/action/openapi/token";

    /** 码云用户信息接口。 */
    String GITEE_USER_INFO_URL = "https://gitee.com/api/v5/user?access_token=%s";

    /** 开源中国用户信息接口。 */
    String OSC_USER_INFO_URL = "https://www.oschina.net/action/openapi/user?access_token=%s&dataType=json";

    /** 客户端查询包含客户端 ID，并为返回的密钥添加 {@code {noop}} 前缀。 */
    String CLIENT_FIELDS = "client_id, CONCAT('{noop}', client_secret) as client_secret, resource_ids, scope, "
        + "authorized_grant_types, web_server_redirect_uri, authorities, access_token_validity, "
        + "refresh_token_validity, additional_information, autoapprove";

    String BASE_FIND_STATEMENT = "select " + CLIENT_FIELDS + " from sys_oauth_client_details";

    /** 按租户和客户端 ID 查询未删除的客户端。 */
    String DEFAULT_SELECT_STATEMENT = BASE_FIND_STATEMENT + " where client_id = ? and del_flag = 0 and tenant_id = %s";

    /** 资源服务器配置的默认 Bean 名称。 */
    String RESOURCE_SERVER_CONFIGURER = "resourceServerConfigurerAdapter";

    /** 客户端凭据授权模式。 */
    String CLIENT_CREDENTIALS = "client_credentials";

    String DETAILS_USER_ID = "id";

    String CLIENT_ID = "clientId";

    String DETAILS_USERNAME = "username";

    String DETAILS_USER = "user_info";

    String DETAILS_PHONE = "phone";

    String DETAILS_AVATAR = "avatar";

    /** 用户类型字段。 */
    String DETAILS_TYPE = "type";

    String DETAILS_DEPT_ID = "deptId";

    String DETAILS_TENANT_ID = "tenantId";

    String DETAILS_LICENSE = "license";

    /** 外部系统判断令牌是否有效的标记。 */
    String ACTIVE = "active";

    String AES = "aes";

    /** 授权码模式下的授权确认页地址。 */
    String CUSTOM_CONSENT_PAGE_URI = "/token/confirm_access";

    //TODO 修改域名
    String PROJECT_LICENSE = "https://poria.cn";

    /** 短信登录请求中的手机号参数名。 */
    String SMS_PARAMETER_NAME = "phone";
}
