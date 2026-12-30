package cn.poria.common.excel.annotation;

import cn.poria.common.excel.handler.DefaultAnalysisEventListener;
import cn.poria.common.excel.handler.ListAnalysisEventListener;

import java.lang.annotation.*;

/**
 * 标在 Controller 的行数据列表参数上，可配置上传字段、表头行数和读取监听器。
 *
 * @author L.cm
 * @date 2021/4/16
 */
@Documented
@Target({ ElementType.PARAMETER })
@Retention(RetentionPolicy.RUNTIME)
public @interface RequestExcel {

	/**
	 * 上传文件的表单字段名。
	 */
	String fileName() default "file";

	/**
	 * 每次导入使用的读取监听器。
	 */
	Class<? extends ListAnalysisEventListener<?>> readListener() default DefaultAnalysisEventListener.class;

	/**
	 * 是否跳过空行，默认保留。
	 */
	boolean ignoreEmptyRow() default false;

	/**
	 * 表头占用的行数，设为 0 时从第一行开始读取数据。
	 */
	int headRowNumber() default 1;

}
