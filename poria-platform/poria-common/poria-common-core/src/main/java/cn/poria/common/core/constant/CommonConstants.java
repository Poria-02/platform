package cn.poria.common.core.constant;

/**
 * 定义公共响应码、数据状态、请求头及分页参数等共享常量。
 */
public interface CommonConstants {

    /** 请求头中的租户 ID。 */
    String TENANT_ID = "TENANT-ID";

    String SOURCE = "SOURCE";

    /** 请求头中的版本号。 */
    String VERSION = "VERSION";

    Long TENANT_ID_1 = 1L;

    /** 记录已删除。 */
    String STATUS_DEL = "1";

    /** 记录正常。 */
    String STATUS_NORMAL = "0";

    /** 账号已锁定。 */
    String STATUS_LOCK = "9";

    /** 菜单树使用的虚拟根节点 ID。 */
    Long MENU_TREE_ROOT_ID = -1L;

    String UTF8 = "UTF-8";

    /** 接口处理成功。 */
    Integer SUCCESS = 0;

    /** 接口处理失败。 */
    Integer FAIL = 1;

    String CONTENT_TYPE = "application/json; charset=utf-8";

    /** 分页请求的当前页码。 */
    String CURRENT = "current";

    /** 分页请求的每页记录数。 */
    String SIZE = "size";

    /** 网关写入的请求开始时间戳，单位为毫秒。 */
    String REQUEST_START_TIME = "REQUEST-START-TIME";
}
