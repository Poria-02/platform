package cn.poria.common.excel.processor;

import java.lang.reflect.Method;

/**
 * 约定根据导出方法、实参和名称配置计算文件名的接口。
 *
 * @date 2020/3/29
 */
public interface NameProcessor {

	/**
	 * 解析名称
	 * @param args 拦截器对象
	 * @param method
	 * @param key 表达式
	 * @return
	 */
	String doDetermineName(Object[] args, Method method, String key);

}
