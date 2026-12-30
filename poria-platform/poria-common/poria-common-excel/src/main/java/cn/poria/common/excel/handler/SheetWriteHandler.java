package cn.poria.common.excel.handler;

import cn.poria.common.excel.annotation.ResponseExcel;

import jakarta.servlet.http.HttpServletResponse;

/**
 * 约定写出处理器支持的数据结构，以及生成下载响应和写入工作表的入口。
 *
 * @date 2020/3/29
 */
public interface SheetWriteHandler {

	/** 是否支持当前导出数据结构。 */
	boolean support(Object data);

	/** 校验工作表配置。 */
	void check(ResponseExcel responseExcel);

	/** 校验配置、设置下载响应并写入数据。 */
	void export(Object data, HttpServletResponse response, ResponseExcel responseExcel);

	/**
	 * 多工作表存在空列表时，使用方法声明的行类型生成表头。已有自定义处理器可沿用原导出方法。
	 */
	default void export(Object data, Class<?> rowType, HttpServletResponse response, ResponseExcel responseExcel) {
		export(data, response, responseExcel);
	}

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

	/** 向已设置好的响应写入工作表。 */
	void write(Object data, HttpServletResponse response, ResponseExcel responseExcel);

}
