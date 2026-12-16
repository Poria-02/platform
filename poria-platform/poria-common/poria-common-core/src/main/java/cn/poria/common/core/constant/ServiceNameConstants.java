package cn.poria.common.core.constant;

/**
 * 统一定义认证、权限、消息和基础服务等模块的调用标识。
 */
public interface ServiceNameConstants {
	/** 认证中心 */
	String AUTH_SERVICE = "${PORIA_auth:http://poria-auth:3000}";

	/** UMPS模块 */
	String UPMS_SERVICE = "${PORIA_UPMS:http://poria-upms:4000}";


	String MESSAGE_SERVICE = "${PORIA_MESSAGE:http://poria-message:8001}";

	String BASE_SERVICE = "${PORIA_BASE:http://poria-base:8002}";

	String LOG_SERVICE = "${PORIA_LOG:http://poria-log:8046}";

	String ALIMA_SERVICE = "${PORIA_ALIMA:http://poria-alima:8034}";

	String CUSTOMER_SERVICE = "${PORIA_CUSTOMER:http://poria-customer:8004}";

	String WXMA_SERVICE = "${PORIA_WXMA:http://poria-wxma:8023}";

	String WXMP_SERVICE = "${PORIA_WXMP:http://poria-wxmp:9994}";

}
