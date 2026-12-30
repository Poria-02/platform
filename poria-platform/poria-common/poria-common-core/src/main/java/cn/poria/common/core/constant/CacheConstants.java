package cn.poria.common.core.constant;

import cn.poria.common.core.constant.enums.LoginTypeEnum;

/**
 * 定义菜单、字典、令牌和路由等模块使用的缓存名称、Redis 键和消息主题。
 */
public interface CacheConstants {

    /** 访问令牌索引前缀，在线令牌列表按此前缀扫描。 */
    String PROJECT_OAUTH_ACCESS = "token::access_token";

    /** 添加此前缀的缓存由各租户共享。 */
    String GLOBALLY = "gl:";

    /** 图形验证码及短信验证码的公共键前缀。 */
    String DEFAULT_CODE_KEY = "DEFAULT_CODE_KEY:";

    /** 按请求来源限制短信发送频率的键前缀。 */
    String SMS_LIMIT_KEY = "black_limit:";

    /** 短信发送与校验按业务类型和手机号使用同一个键。 */
    static String smsCodeKey(String type, String mobile) {
        return DEFAULT_CODE_KEY + LoginTypeEnum.SMS.getType() + "@" + type + "|" + mobile;
    }

    String MENU_DETAILS = "menu_details";

    String USER_DETAILS = "user_details";

    /** 按客户端 ID 保存扩展配置的键前缀。 */
    String CLIENT_FLAG = "client_config_flag";

    /** 通知 UPMS 重新加载客户端配置。 */
    String CLIENT_REDIS_RELOAD_TOPIC = "upms_redis_client_reload_topic";

    String DICT_DETAILS = "dict_details";

    String TAG_ITEMS = "tag_items";

    String APP_VERSION = "app_version";

    String BANNER_ITEM = "banner_item";

    /** 分级字典的树、列表和城市列表分别缓存。 */
    String TREE_DICT_DETAILS_TREE = "tree_dict_details_tree";
    String TREE_DICT_DETAILS_LIST = "tree_dict_details_list";
    String TREE_DICT_DETAILS_CITY = "tree_dict_details_city";

    /** Spring Boot Admin 的事件键。 */
    String EVENT_KEY = "event_key";

    /** 网关共用的路由快照，按路由 ID 存储。 */
    String ROUTE_KEY = "gateway_route_key";

    /** 通知 UPMS 从数据库重建 Redis 路由快照。 */
    String ROUTE_REDIS_RELOAD_TOPIC = "gateway_redis_route_reload_topic";

    /** 通知网关从 Redis 重新加载本地路由。 */
    String ROUTE_JVM_RELOAD_TOPIC = "gateway_jvm_route_reload_topic";

    String PARAMS_DETAILS = "params_details";

    /** 消息模板缓存，五分钟过期。 */
    String MESSAGE_TEMPLATE = "message_template#5m";

    /** 跨租户共享的租户信息。 */
    String TENANT_DETAILS = GLOBALLY + "tenant_details";

    String HIS_CONFIG_DETAILS = "hisConfig_details";
}
