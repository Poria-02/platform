package cn.poria.common.core.constant;

import cn.poria.common.core.constant.enums.LoginTypeEnum;

/**
 * 定义菜单、字典、令牌和路由等模块使用的缓存名称、Redis 键和消息主题。
 */
public interface CacheConstants {


	/**
	 * oauth 缓存前缀
	 */
	String PROJECT_OAUTH_ACCESS = "token::access_token";


	/**
	 * 全局缓存，在缓存名称上加上该前缀表示该缓存不区分租户，比如:
	 */
	String GLOBALLY = "gl:";

	/**
	 * 验证码前缀
	 */
	String DEFAULT_CODE_KEY = "DEFAULT_CODE_KEY:";

	/**
	 * 短信验证码发送频率限制
	 */
	String SMS_LIMIT_KEY = "black_limit:";

	/**
	 * 短信发送和登录校验共用的验证码键。
	 */
	static String smsCodeKey(String type, String mobile) {
		return DEFAULT_CODE_KEY + LoginTypeEnum.SMS.getType() + "@" + type + "|" + mobile;
	}

	/**
	 * 菜单信息缓存
	 */
	String MENU_DETAILS = "menu_details";

	/**
	 * 用户信息缓存
	 */
	String USER_DETAILS = "user_details";

	/**
	 * 客户端配置缓存
	 */
	String CLIENT_FLAG = "client_config_flag";

	/**
	 * redis 重新加载客户端信息
	 */
	String CLIENT_REDIS_RELOAD_TOPIC = "upms_redis_client_reload_topic";


	/**
	 * 字典信息缓存
	 */
	String DICT_DETAILS = "dict_details";

	/**
	 * 标签信息缓存
	 */
	String TAG_ITEMS = "tag_items";

	/**
	 * app版本
	 */
	String APP_VERSION = "app_version";

	/**
	 * 广告
	 */
	String BANNER_ITEM = "banner_item";

	/**
	 * 分级字典
	 */
	String TREE_DICT_DETAILS_TREE = "tree_dict_details_tree";
	String TREE_DICT_DETAILS_LIST = "tree_dict_details_list";
	String TREE_DICT_DETAILS_CITY = "tree_dict_details_city";

	/**
	 * oauth 客户端信息
	 */
	String CLIENT_DETAILS_KEY = "oauth:client:details:pkce";

	/**
	 * spring boot admin 事件key
	 */
	String EVENT_KEY = "event_key";

	/**
	 * 路由存放
	 */
	String ROUTE_KEY = "gateway_route_key";

	/**
	 * redis reload 事件
	 */
	String ROUTE_REDIS_RELOAD_TOPIC = "gateway_redis_route_reload_topic";

	/**
	 * 内存reload 时间
	 */
	String ROUTE_JVM_RELOAD_TOPIC = "gateway_jvm_route_reload_topic";

	/**
	 * 参数缓存
	 */
	String PARAMS_DETAILS = "params_details";

	/**
	 * 通用消息模板缓存，五分钟过期
	 */
	String MESSAGE_TEMPLATE = "message_template#5m";

	/**
	 * 租户缓存 (不区分租户)
	 */
	String TENANT_DETAILS = GLOBALLY + "tenant_details";

	String HIS_CONFIG_DETAILS = "hisConfig_details";

}
