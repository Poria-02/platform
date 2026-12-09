package cn.poria.common.excel.handler;

import cn.poria.common.excel.annotation.ResponseExcel;

import jakarta.servlet.http.HttpServletResponse;

/**
 * 约定写出处理器支持的数据结构，以及生成下载响应和写入工作表的入口。
 *
 * @date 2020/3/29
 * <p>
 * sheet 写出处理器
 */
public interface SheetWriteHandler {

	/**
	 * 是否支持
	 * @param obj
	 * @return
	 */
	boolean support(Object obj);

	/**
	 * 校验
	 * @param responseExcel 注解
	 */
	void check(ResponseExcel responseExcel);

	/**
	 * 返回的对象
	 * @param o obj
	 * @param response 输出对象
	 * @param responseExcel 注解
	 */
	void export(Object o, HttpServletResponse response, ResponseExcel responseExcel);

	/**
	 * 处理有明确行类型的空列表导出。
	 * @param rowType 导出行类型
	 * @param response 下载响应
	 * @param responseExcel 导出配置
	 * @return 是否已写入空表
	 */
	default boolean exportEmpty(Class<?> rowType, HttpServletResponse response, ResponseExcel responseExcel) {
		return false;
	}

	/**
	 * 写成对象
	 * @param o obj
	 * @param response 输出对象
	 * @param responseExcel 注解
	 */
	void write(Object o, HttpServletResponse response, ResponseExcel responseExcel);

}
